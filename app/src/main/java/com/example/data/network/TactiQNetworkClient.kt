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
import okhttp3.ConnectionPool
import okhttp3.Dispatcher
import okhttp3.Dns
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Response
import java.io.File
import java.io.IOException
import java.net.Inet4Address
import java.net.InetAddress
import java.net.UnknownHostException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Cliente HTTP centralizado y resiliente para TactiQ AI.
 * Optimizado para redes móviles (Telcel, AT&T, Movistar, etc.) y Wi-Fi restrictivo:
 * - Encabezados reales de navegador móvil Android 14 / Chrome 120 + Accept: application/json.
 * - DNS personalizado que prioriza IPv4 (Inet4Address) ante fallos de IPv6 en redes celulares.
 * - Timeouts tolerantes (20 s), retryOnConnectionFailure(true) y reintentos con backoff en fallos transitorios.
 * - Caché HTTP en disco + monitor de recuperación de conectividad para reintento silencioso.
 */
object TactiQNetworkClient {

    private const val TAG = "TactiQNetworkClient"

    const val MOBILE_CHROME_USER_AGENT =
        "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/120.0 Mobile Safari/537.36"

    private const val HTTP_DISK_CACHE_BYTES = 25L * 1024L * 1024L // 25 MB
    private const val DNS_FALLBACK_TTL_MS = 5 * 60 * 1000L // 5 min

    /** Refresco en vivo inteligente: 8 s en Wi-Fi, 15 s en datos móviles. */
    const val LIVE_POLL_WIFI_MS = 8_000L
    const val LIVE_POLL_CELLULAR_MS = 15_000L

    private val _isOnWifiFlow = MutableStateFlow(true)
    val isOnWifiFlow: StateFlow<Boolean> = _isOnWifiFlow.asStateFlow()

    private val transportMonitorRegistered = AtomicBoolean(false)

    @Volatile
    private var appContext: Context? = null

    @Volatile
    private var diskCache: Cache? = null

    private val sharedDispatcher = Dispatcher().apply {
        maxRequests = 64
        maxRequestsPerHost = 24
    }

    private val sharedConnectionPool = ConnectionPool(
        maxIdleConnections = 12,
        keepAliveDuration = 5,
        timeUnit = TimeUnit.MINUTES
    )

    /**
     * DNS resiliente que prioriza direcciones IPv4 (Inet4Address) sobre IPv6 para evitar
     * timeouts y bloqueos comunes en redes móviles (NAT64/IPv6 roto) y guarda un respaldo
     * temporal en memoria ante microcortes de DNS celular.
     */
    private object Ipv4FirstDns : Dns {
        private val dnsCache = ConcurrentHashMap<String, Pair<Long, List<InetAddress>>>()

        override fun lookup(hostname: String): List<InetAddress> {
            return try {
                val resolved = Dns.SYSTEM.lookup(hostname)
                if (resolved.isEmpty()) {
                    throw UnknownHostException("Sin direcciones DNS para $hostname")
                }
                val (ipv4, others) = resolved.partition { it is Inet4Address }
                val prioritized = if (ipv4.isNotEmpty()) ipv4 + others else resolved
                dnsCache[hostname] = System.currentTimeMillis() to prioritized
                prioritized
            } catch (e: UnknownHostException) {
                val cached = dnsCache[hostname]
                if (cached != null && (System.currentTimeMillis() - cached.first) <= DNS_FALLBACK_TTL_MS) {
                    Log.w(TAG, "DNS fallback IPv4 usado para $hostname tras microcorte de red")
                    cached.second
                } else {
                    throw e
                }
            }
        }
    }

    /**
     * Interceptor que inyecta encabezados estándar de navegador móvil real para evitar
     * bloqueos por firewalls corporativos o filtros de redes móviles.
     */
    private class BrowserHeadersInterceptor(
        private val defaultAccept: String
    ) : Interceptor {
        override fun intercept(chain: Interceptor.Chain): Response {
            val original = chain.request()
            val builder = original.newBuilder()
                .header("User-Agent", MOBILE_CHROME_USER_AGENT)
                .header("Accept-Language", "es-MX,es;q=0.9,en;q=0.8")
                .header("Connection", "keep-alive")

            if (original.header("Accept").isNullOrBlank()) {
                builder.header("Accept", defaultAccept)
            }
            return chain.proceed(builder.build())
        }
    }

    /**
     * Reintentos automáticos ligeros para peticiones GET idempotentes ante errores de red
     * transitorios (microcortes 4G/5G, cambio de antena o respuestas 429/502/503/504).
     */
    private class TransientNetworkRetryInterceptor(
        private val maxExtraAttempts: Int = 2
    ) : Interceptor {
        override fun intercept(chain: Interceptor.Chain): Response {
            val request = chain.request()
            val isIdempotentGet = request.method.equals("GET", ignoreCase = true)
            var attempt = 0
            var lastException: IOException? = null

            while (attempt <= maxExtraAttempts) {
                if (chain.call().isCanceled()) {
                    throw IOException("Petición cancelada")
                }
                try {
                    val response = chain.proceed(request)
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
                }
                attempt++
                val backoffMs = if (attempt == 1) 350L else 900L
                try {
                    Thread.sleep(backoffMs)
                } catch (_: InterruptedException) {
                    Thread.currentThread().interrupt()
                    throw lastException ?: IOException("Reintento interrumpido")
                }
            }
            throw lastException ?: IOException("Error de red al conectar con ${request.url.host}")
        }
    }

    @Volatile
    private var _apiClient: OkHttpClient? = null

    @Volatile
    private var _rssClient: OkHttpClient? = null

    @Volatile
    private var _imageClient: OkHttpClient? = null

    /**
     * Inicializa la caché HTTP en disco y el contexto de red al arrancar la aplicación.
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
        // Reiniciar instancias perezosas si fueron creadas antes de init() para adjuntar diskCache
        synchronized(this) {
            _apiClient = null
            _rssClient = null
            _imageClient = null
        }
        _isOnWifiFlow.value = isOnWifi(appCtx)
        registerTransportMonitor(appCtx)
    }

    private fun registerTransportMonitor(ctx: Context) {
        if (!transportMonitorRegistered.compareAndSet(false, true)) return
        val cm = ctx.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                _isOnWifiFlow.value = isOnWifi(ctx)
            }

            override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
                val wifiOrEthernet = networkCapabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                    networkCapabilities.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
                val cellularOnly = networkCapabilities.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) &&
                    !wifiOrEthernet
                _isOnWifiFlow.value = !cellularOnly
            }

            override fun onLost(network: Network) {
                _isOnWifiFlow.value = isOnWifi(ctx)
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

    private fun buildBaseBuilder(defaultAccept: String, maxExtraRetries: Int): OkHttpClient.Builder {
        return OkHttpClient.Builder()
            .dispatcher(sharedDispatcher)
            .connectionPool(sharedConnectionPool)
            .dns(Ipv4FirstDns)
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .writeTimeout(20, TimeUnit.SECONDS)
            .callTimeout(35, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .followRedirects(true)
            .followSslRedirects(true)
            .addInterceptor(BrowserHeadersInterceptor(defaultAccept))
            .addInterceptor(TransientNetworkRetryInterceptor(maxExtraAttempts = maxExtraRetries))
            .apply {
                diskCache?.let { cache(it) }
            }
    }

    /** Cliente principal para APIs JSON (ESPN, GitHub Releases, etc.). */
    val apiClient: OkHttpClient
        get() = _apiClient ?: synchronized(this) {
            _apiClient ?: buildBaseBuilder(
                defaultAccept = "application/json",
                maxExtraRetries = 2
            ).build().also { _apiClient = it }
        }

    /** Cliente optimizado para feeds RSS XML de ESPN con el mismo pool y DNS IPv4. */
    val rssClient: OkHttpClient
        get() = _rssClient ?: synchronized(this) {
            _rssClient ?: buildBaseBuilder(
                defaultAccept = "application/rss+xml, application/xml, text/xml, */*",
                maxExtraRetries = 1
            ).build().also { _rssClient = it }
        }

    /** Cliente para escudos y fotos de jugadores en Coil con DNS IPv4 y encabezados de navegador. */
    val imageClient: OkHttpClient
        get() = _imageClient ?: synchronized(this) {
            _imageClient ?: buildBaseBuilder(
                defaultAccept = "image/avif,image/webp,image/apng,image/*,*/*;q=0.8",
                maxExtraRetries = 1
            ).build().also { _imageClient = it }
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
     * Detecta si la conexión activa es Wi-Fi/Ethernet (true) o Datos Móviles (false).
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
        val wifi = isOnWifi(context)
        if (_isOnWifiFlow.value != wifi) {
            _isOnWifiFlow.value = wifi
        }
        return if (wifi) LIVE_POLL_WIFI_MS else LIVE_POLL_CELLULAR_MS
    }

    /**
     * Registra un listener liviano que dispara [onRecovered] cuando se recupera o cambia
     * la conectividad (Wi-Fi ↔ datos móviles), devolviendo una acción para desregistrarlo.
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
                    // Evita disparar doble carga en el registro inicial cuando ya había red
                    return
                }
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
