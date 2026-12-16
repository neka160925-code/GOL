package com.example.data.network

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import okhttp3.Cache
import okhttp3.CacheControl
import okhttp3.ConnectionPool
import okhttp3.Dispatcher
import okhttp3.Dns
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Response
import java.io.File
import java.io.IOException
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

/**
 * Cliente HTTP centralizado y ligero para TactiQ AI.
 * - Usa Dns.SYSTEM nativo de Android (compatible con redes móviles IPv4/IPv6/NAT64 y Wi-Fi).
 * - Timeouts ágiles: connectTimeout 10 s y readTimeout 12 s.
 * - Encabezado estándar ligero (User-Agent) y Cache-Control: no-cache en partidos en vivo.
 * - Detecta redes medidas / datos móviles (isActiveNetworkMetered) para evitar consultas pesadas
 *   en segundo plano y limpia el pool de conexiones al cambiar de red.
 */
object TactiQNetworkClient {

    private const val TAG = "TactiQNetworkClient"

    const val MOBILE_CHROME_USER_AGENT =
        "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/120.0 Mobile Safari/537.36"

    private const val HTTP_DISK_CACHE_BYTES = 25L * 1024L * 1024L // 25 MB

    /** Refresco en vivo inteligente: 8 s en Wi-Fi, 15 s en datos móviles. */
    const val LIVE_POLL_WIFI_MS = 8_000L
    const val LIVE_POLL_CELLULAR_MS = 15_000L

    private val _isOnWifiFlow = MutableStateFlow(true)
    val isOnWifiFlow: StateFlow<Boolean> = _isOnWifiFlow.asStateFlow()

    private val transportMonitorRegistered = AtomicBoolean(false)
    private val lastNetworkHandle = AtomicLong(-1L)

    @Volatile
    private var appContext: Context? = null

    @Volatile
    private var diskCache: Cache? = null

    private val maintenanceExecutor = Executors.newSingleThreadExecutor { r ->
        Thread(r, "tactiq-net-maint").apply { isDaemon = true }
    }

    private val sharedDispatcher = Dispatcher().apply {
        maxRequests = 64
        maxRequestsPerHost = 24
    }

    private val sharedConnectionPool = ConnectionPool(
        maxIdleConnections = 12,
        keepAliveDuration = 2,
        timeUnit = TimeUnit.MINUTES
    )

    /**
     * Interceptor ligero que únicamente asegura el encabezado estándar User-Agent.
     */
    private class StandardUserAgentInterceptor : Interceptor {
        override fun intercept(chain: Interceptor.Chain): Response {
            val original = chain.request()
            val updated = original.newBuilder()
                .header("User-Agent", MOBILE_CHROME_USER_AGENT)
                .build()
            return chain.proceed(updated)
        }
    }

    /**
     * Un reintento automático ligero para GET idempotentes ante errores transitorios de socket/red.
     */
    private class LightweightRetryInterceptor(
        private val maxExtraAttempts: Int = 1
    ) : Interceptor {
        override fun intercept(chain: Interceptor.Chain): Response {
            val baseRequest = chain.request()
            val isIdempotentGet = baseRequest.method.equals("GET", ignoreCase = true)
            var attempt = 0
            var lastException: IOException? = null

            while (attempt <= maxExtraAttempts) {
                if (chain.call().isCanceled()) {
                    throw IOException("Petición cancelada")
                }
                val activeRequest = if (attempt == 0) {
                    baseRequest
                } else {
                    baseRequest.newBuilder()
                        .cacheControl(CacheControl.FORCE_NETWORK)
                        .header("Cache-Control", "no-cache")
                        .build()
                }
                try {
                    val response = chain.proceed(activeRequest)
                    val isTransientHttp = response.code in setOf(408, 429, 502, 503, 504)
                    if (!isIdempotentGet || !isTransientHttp || attempt == maxExtraAttempts) {
                        return response
                    }
                    response.close()
                } catch (ioe: IOException) {
                    lastException = ioe
                    if (!isIdempotentGet || attempt == maxExtraAttempts || chain.call().isCanceled()) {
                        throw ioe
                    }
                    evictAllConnectionsNow()
                }
                attempt++
            }
            throw lastException ?: IOException("Error de red al conectar con ${baseRequest.url.host}")
        }
    }

    @Volatile
    private var _apiClient: OkHttpClient? = null

    @Volatile
    private var _rssClient: OkHttpClient? = null

    @Volatile
    private var _imageClient: OkHttpClient? = null

    /**
     * Inicializa la caché HTTP en disco y el monitor de cambios de red al arrancar la aplicación.
     */
    fun init(context: Context) {
        val appCtx = context.applicationContext
        appContext = appCtx
        if (diskCache == null) {
            runCatching {
                val cacheDir = File(appCtx.cacheDir, "tactiq_http_disk_cache")
                diskCache = Cache(cacheDir, HTTP_DISK_CACHE_BYTES)
            }.onFailure {
                Log.w(TAG, "No se pudo inicializar caché HTTP en disco: ${it.message}")
            }
        }
        synchronized(this) {
            _apiClient = null
            _rssClient = null
            _imageClient = null
        }
        _isOnWifiFlow.value = isOnWifi(appCtx)
        registerTransportMonitor(appCtx)
    }

    /**
     * Limpia el pool de conexiones de OkHttp para evitar sockets colgados al cambiar de red.
     */
    fun evictAllConnectionsAsync() {
        maintenanceExecutor.execute {
            evictAllConnectionsNow()
        }
    }

    private fun evictAllConnectionsNow() {
        runCatching { sharedConnectionPool.evictAll() }
        runCatching { _apiClient?.connectionPool?.evictAll() }
        runCatching { _rssClient?.connectionPool?.evictAll() }
        runCatching { _imageClient?.connectionPool?.evictAll() }
    }

    private fun registerTransportMonitor(ctx: Context) {
        if (!transportMonitorRegistered.compareAndSet(false, true)) return
        val cm = ctx.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                val handle = runCatching { network.networkHandle }.getOrDefault(-1L)
                val prev = lastNetworkHandle.getAndSet(handle)
                _isOnWifiFlow.value = isOnWifi(ctx)
                if (prev != -1L && prev != handle) {
                    evictAllConnectionsAsync()
                }
            }

            override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
                val wifiOrEthernet = networkCapabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                    networkCapabilities.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
                val cellularOnly = networkCapabilities.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) &&
                    !wifiOrEthernet
                val newIsWifi = !cellularOnly
                val changedTransport = _isOnWifiFlow.value != newIsWifi
                _isOnWifiFlow.value = newIsWifi

                val handle = runCatching { network.networkHandle }.getOrDefault(-1L)
                val prev = lastNetworkHandle.get()
                if (changedTransport || (handle != -1L && prev != -1L && prev != handle)) {
                    lastNetworkHandle.set(handle)
                    evictAllConnectionsAsync()
                }
            }

            override fun onLost(network: Network) {
                _isOnWifiFlow.value = isOnWifi(ctx)
                evictAllConnectionsAsync()
            }
        }
        runCatching {
            val request = NetworkRequest.Builder()
                .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                .build()
            cm.registerNetworkCallback(request, callback)
        }.onFailure {
            transportMonitorRegistered.set(false)
            Log.w(TAG, "No se pudo registrar monitor de Wi-Fi/Datos: ${it.message}")
        }
    }

    private fun buildBaseBuilder(maxExtraRetries: Int): OkHttpClient.Builder {
        return OkHttpClient.Builder()
            .dispatcher(sharedDispatcher)
            .connectionPool(sharedConnectionPool)
            .dns(Dns.SYSTEM)
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(12, TimeUnit.SECONDS)
            .writeTimeout(12, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .followRedirects(true)
            .followSslRedirects(true)
            .addInterceptor(StandardUserAgentInterceptor())
            .addInterceptor(LightweightRetryInterceptor(maxExtraAttempts = maxExtraRetries))
            .apply {
                diskCache?.let { cache(it) }
            }
    }

    /** Cliente principal para APIs JSON (ESPN, GitHub Releases, etc.). */
    val apiClient: OkHttpClient
        get() = _apiClient ?: synchronized(this) {
            _apiClient ?: buildBaseBuilder(maxExtraRetries = 1).build().also { _apiClient = it }
        }

    /** Cliente ligero para feeds RSS XML de ESPN. */
    val rssClient: OkHttpClient
        get() = _rssClient ?: synchronized(this) {
            _rssClient ?: buildBaseBuilder(maxExtraRetries = 1).build().also { _rssClient = it }
        }

    /** Cliente para escudos y fotos de jugadores en Coil y notificaciones. */
    val imageClient: OkHttpClient
        get() = _imageClient ?: synchronized(this) {
            _imageClient ?: buildBaseBuilder(maxExtraRetries = 1).build().also { _imageClient = it }
        }

    /**
     * Comprueba si el dispositivo reporta conectividad activa (Wi-Fi o datos móviles).
     */
    fun isNetworkAvailable(context: Context? = appContext): Boolean {
        val ctx = context ?: return true
        return runCatching {
            val cm = ctx.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                ?: return@runCatching true
            val network = cm.activeNetwork ?: return@runCatching false
            val caps = cm.getNetworkCapabilities(network) ?: return@runCatching false
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                (caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                    caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) ||
                    caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) ||
                    caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN))
        }.getOrDefault(true)
    }

    /**
     * Detecta si la red activa es medida (datos móviles o hotspot medido) usando
     * ConnectivityManager.isActiveNetworkMetered para evitar cargas pesadas en segundo plano.
     */
    fun isMeteredNetwork(context: Context? = appContext): Boolean {
        val ctx = context ?: return !_isOnWifiFlow.value
        return runCatching {
            val cm = ctx.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                ?: return@runCatching !_isOnWifiFlow.value
            cm.isActiveNetworkMetered
        }.getOrDefault(!_isOnWifiFlow.value)
    }

    /**
     * Detecta si la conexión activa es Wi-Fi/Ethernet no medida (true) o Datos Móviles (false).
     */
    fun isOnWifi(context: Context? = appContext): Boolean {
        val ctx = context ?: return _isOnWifiFlow.value
        return runCatching {
            val cm = ctx.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                ?: return@runCatching true
            val network = cm.activeNetwork ?: return@runCatching false
            val caps = cm.getNetworkCapabilities(network) ?: return@runCatching true
            val hasWifiOrEthernet = caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
            if (hasWifiOrEthernet) true
            else !caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)
        }.getOrDefault(true)
    }

    /**
     * Intervalo de refresco inteligente en vivo: 8 s en Wi-Fi y 15 s en datos móviles.
     */
    fun livePollIntervalMs(context: Context? = appContext): Long {
        val wifi = isOnWifi(context) && !isMeteredNetwork(context)
        if (_isOnWifiFlow.value != wifi) {
            _isOnWifiFlow.value = wifi
        }
        return if (wifi) LIVE_POLL_WIFI_MS else LIVE_POLL_CELLULAR_MS
    }

    /**
     * Registra un listener liviano que limpia conexiones colgadas y dispara [onRecovered]
     * cuando se recupera o cambia la conectividad (Wi-Fi ↔ datos móviles),
     * devolviendo una acción para desregistrarlo.
     */
    fun registerNetworkRecoveryCallback(
        context: Context? = appContext,
        onRecovered: () -> Unit
    ): () -> Unit {
        val ctx = context ?: return {}
        val cm = ctx.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return {}
        val sawInitialNetwork = AtomicBoolean(false)
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                if (sawInitialNetwork.compareAndSet(false, true)) {
                    return
                }
                evictAllConnectionsAsync()
                onRecovered()
            }
        }
        val registered = runCatching {
            val request = NetworkRequest.Builder()
                .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                .build()
            cm.registerNetworkCallback(request, callback)
            true
        }.getOrDefault(false)

        return {
            if (registered) {
                runCatching { cm.unregisterNetworkCallback(callback) }
            }
        }
    }
}
