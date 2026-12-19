package com.example.data.network

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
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
import java.io.InterruptedIOException
import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.SocketException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.security.cert.CertificateException
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import javax.net.ssl.SSLException
import javax.net.ssl.SSLHandshakeException

/**
 * Excepción explícita para conservar el código de estado HTTP real (ej. 403, 429, 502, 503).
 */
class HttpStatusException(
    val code: Int,
    val statusMessage: String,
    val url: String
) : IOException("HTTP $code${if (statusMessage.isNotBlank()) " $statusMessage" else ""} en $url")

/**
 * Cliente HTTP centralizado y tolerante a latencia para TactiQ AI.
 * - Siempre ejecuta la petición directamente sin bloquear por validaciones estrictas de transporte.
 * - Usa Dns.SYSTEM nativo de Android (compatible con Wi-Fi, IPv4/IPv6, NAT64 y datos móviles).
 * - Timeouts amplios (18 s conexión / 20 s lectura y escritura) para evitar falsos timeouts en Wi-Fi.
 * - Registra únicamente cambios reales de la red predeterminada (registerDefaultNetworkCallback)
 *   para no destruir sockets activos ante variaciones de señal Wi-Fi o redes celulares en espera.
 */
object TactiQNetworkClient {

    private const val TAG = "TactiQNetworkClient"

    const val MOBILE_CHROME_USER_AGENT =
        "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/120.0 Mobile Safari/537.36"

    private const val HTTP_DISK_CACHE_BYTES = 25L * 1024L * 1024L // 25 MB
    private const val CONNECT_TIMEOUT_SEC = 18L
    private const val READ_TIMEOUT_SEC = 20L
    private const val WRITE_TIMEOUT_SEC = 20L
    private const val RECOVERY_DEBOUNCE_MS = 6_000L

    /** Refresco en vivo inteligente: 8 s en Wi-Fi, 15 s en datos móviles. */
    const val LIVE_POLL_WIFI_MS = 8_000L
    const val LIVE_POLL_CELLULAR_MS = 15_000L

    private val _isOnWifiFlow = MutableStateFlow(true)
    val isOnWifiFlow: StateFlow<Boolean> = _isOnWifiFlow.asStateFlow()

    private val initialized = AtomicBoolean(false)
    private val transportMonitorRegistered = AtomicBoolean(false)
    private val lastDefaultNetworkHandle = AtomicLong(-1L)
    private val lastRecoveryDispatchMs = AtomicLong(0L)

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
     * Convierte cualquier excepción de red en una etiqueta breve y clara para logs y UI.
     */
    fun formatNetworkErrorReason(throwable: Throwable?): String {
        if (throwable == null) return "Error de red"
        val msg = throwable.message.orEmpty()
        return when (throwable) {
            is HttpStatusException -> "HTTP ${throwable.code}"
            is SocketTimeoutException -> "Timeout"
            is InterruptedIOException -> {
                if (msg.contains("timeout", ignoreCase = true)) "Timeout" else "Interrumpida"
            }
            is UnknownHostException -> "DNS"
            is SSLHandshakeException, is SSLException, is CertificateException -> "SSL"
            is ConnectException -> "Conexión rechazada"
            is NoRouteToHostException -> "Sin ruta"
            is SocketException -> {
                when {
                    msg.contains("reset", ignoreCase = true) -> "Conexión reiniciada"
                    msg.contains("closed", ignoreCase = true) -> "Socket cerrado"
                    else -> "Socket"
                }
            }
            else -> {
                val httpMatch = Regex("""\bHTTP\s*(\d{3})\b""", RegexOption.IGNORE_CASE).find(msg)
                when {
                    httpMatch != null -> "HTTP ${httpMatch.groupValues[1]}"
                    msg.contains("429") -> "HTTP 429"
                    msg.contains("timeout", ignoreCase = true) -> "Timeout"
                    msg.contains("unable to resolve host", ignoreCase = true) -> "DNS"
                    msg.contains("ssl", ignoreCase = true) || msg.contains("cert", ignoreCase = true) -> "SSL"
                    msg.contains("cors", ignoreCase = true) -> "CORS"
                    msg.contains("cancel", ignoreCase = true) -> "Cancelada"
                    msg.isNotBlank() -> msg.take(26).trim()
                    else -> throwable.javaClass.simpleName.take(22)
                }
            }
        }
    }

    /**
     * Interceptor ligero que asegura el encabezado estándar User-Agent.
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
     * NO vacía el pool compartido global para no interrumpir otras peticiones paralelas sanas.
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
                        if (!response.isSuccessful) {
                            Log.w(TAG, "HTTP ${response.code} ${response.message} -> ${baseRequest.url}")
                        }
                        return response
                    }
                    Log.w(
                        TAG,
                        "Reintentando tras HTTP ${response.code} (intento ${attempt + 1}) -> ${baseRequest.url}"
                    )
                    response.close()
                } catch (ioe: IOException) {
                    lastException = ioe
                    val reason = formatNetworkErrorReason(ioe)
                    Log.w(
                        TAG,
                        "Error red [$reason] en ${baseRequest.url.host} (intento ${attempt + 1}): ${ioe.message}"
                    )
                    if (!isIdempotentGet || attempt == maxExtraAttempts || chain.call().isCanceled()) {
                        throw ioe
                    }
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
     * Inicializa la caché HTTP en disco y el monitor de cambios de red de forma idempotente.
     * Llamadas posteriores (desde Widget o ForegroundService) no destruyen clientes en uso.
     */
    fun init(context: Context) {
        val appCtx = context.applicationContext
        appContext = appCtx
        if (!initialized.compareAndSet(false, true)) {
            return
        }
        if (diskCache == null) {
            runCatching {
                val cacheDir = File(appCtx.cacheDir, "tactiq_http_disk_cache")
                diskCache = Cache(cacheDir, HTTP_DISK_CACHE_BYTES)
            }.onFailure {
                Log.w(TAG, "No se pudo inicializar caché HTTP en disco: ${it.message}")
            }
        }
        _isOnWifiFlow.value = isOnWifi(appCtx)
        registerTransportMonitor(appCtx)
    }

    /**
     * Limpia el pool de conexiones inactivas de OkHttp al cambiar realmente de red predeterminada.
     */
    fun evictAllConnectionsAsync() {
        maintenanceExecutor.execute {
            runCatching { sharedConnectionPool.evictAll() }
        }
    }

    private fun updateWifiFlowFromCaps(caps: NetworkCapabilities?) {
        if (caps == null) return
        val hasWifiOrEthernet = caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
        val hasCellular = caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)
        val newIsWifi = hasWifiOrEthernet || !hasCellular
        if (_isOnWifiFlow.value != newIsWifi) {
            _isOnWifiFlow.value = newIsWifi
        }
    }

    /**
     * Usa registerDefaultNetworkCallback para escuchar únicamente la red activa real del sistema,
     * evitando falsos eventos de interfaces secundarias en Wi-Fi y bucles de reconexión.
     */
    private fun registerTransportMonitor(ctx: Context) {
        if (!transportMonitorRegistered.compareAndSet(false, true)) return
        val cm = ctx.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                val handle = runCatching { network.networkHandle }.getOrDefault(-1L)
                val prev = lastDefaultNetworkHandle.getAndSet(handle)
                updateWifiFlowFromCaps(runCatching { cm.getNetworkCapabilities(network) }.getOrNull())
                if (prev != -1L && handle != -1L && prev != handle) {
                    Log.d(TAG, "Cambio real de red predeterminada ($prev -> $handle); limpiando pool inactivo")
                    evictAllConnectionsAsync()
                }
            }

            override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
                updateWifiFlowFromCaps(networkCapabilities)
            }

            override fun onLost(network: Network) {
                val handle = runCatching { network.networkHandle }.getOrDefault(-1L)
                if (handle != -1L && lastDefaultNetworkHandle.get() == handle) {
                    _isOnWifiFlow.value = isOnWifi(ctx)
                }
            }
        }
        runCatching {
            cm.registerDefaultNetworkCallback(callback)
        }.onFailure {
            transportMonitorRegistered.set(false)
            Log.w(TAG, "No se pudo registrar monitor de red predeterminada: ${it.message}")
        }
    }

    private fun buildBaseBuilder(maxExtraRetries: Int): OkHttpClient.Builder {
        return OkHttpClient.Builder()
            .dispatcher(sharedDispatcher)
            .connectionPool(sharedConnectionPool)
            .dns(Dns.SYSTEM)
            .connectTimeout(CONNECT_TIMEOUT_SEC, TimeUnit.SECONDS)
            .readTimeout(READ_TIMEOUT_SEC, TimeUnit.SECONDS)
            .writeTimeout(WRITE_TIMEOUT_SEC, TimeUnit.SECONDS)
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
     * Comprobación estrictamente informativa/no bloqueante.
     * La app siempre intenta la petición HTTP directamente para evitar falsos bloqueos en Wi-Fi.
     */
    fun isNetworkAvailable(context: Context? = appContext): Boolean {
        val ctx = context ?: return true
        return runCatching {
            val cm = ctx.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                ?: return@runCatching true
            val network = cm.activeNetwork ?: return@runCatching true
            val caps = cm.getNetworkCapabilities(network) ?: return@runCatching true
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        }.getOrDefault(true)
    }

    /**
     * Informa si Android clasifica la conexión actual como medida (uso meramente informativo).
     */
    fun isMeteredNetwork(context: Context? = appContext): Boolean {
        val ctx = context ?: return !_isOnWifiFlow.value
        return runCatching {
            val cm = ctx.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                ?: return@runCatching false
            cm.isActiveNetworkMetered
        }.getOrDefault(false)
    }

    /**
     * Detecta si la red predeterminada usa Wi-Fi/Ethernet (solo para etiqueta informativa e intervalo).
     */
    fun isOnWifi(context: Context? = appContext): Boolean {
        val ctx = context ?: return _isOnWifiFlow.value
        return runCatching {
            val cm = ctx.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                ?: return@runCatching true
            val network = cm.activeNetwork ?: return@runCatching true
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
     * Registra un listener usando registerDefaultNetworkCallback con debounce para disparar
     * [onRecovered] únicamente cuando cambia de verdad la red predeterminada del dispositivo.
     */
    fun registerNetworkRecoveryCallback(
        context: Context? = appContext,
        onRecovered: () -> Unit
    ): () -> Unit {
        val ctx = context ?: return {}
        val cm = ctx.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return {}
        val lastHandle = AtomicLong(-1L)
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                val handle = runCatching { network.networkHandle }.getOrDefault(-1L)
                val prev = lastHandle.getAndSet(handle)
                if (prev == -1L || (handle != -1L && prev == handle)) {
                    return
                }
                val now = System.currentTimeMillis()
                val lastDispatch = lastRecoveryDispatchMs.get()
                if (now - lastDispatch < RECOVERY_DEBOUNCE_MS) {
                    return
                }
                lastRecoveryDispatchMs.set(now)
                evictAllConnectionsAsync()
                onRecovered()
            }
        }
        val registered = runCatching {
            cm.registerDefaultNetworkCallback(callback)
            true
        }.getOrDefault(false)

        return {
            if (registered) {
                runCatching { cm.unregisterNetworkCallback(callback) }
            }
        }
    }
}
