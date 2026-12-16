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
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.Inet4Address
import java.net.InetAddress
import java.net.URL
import java.net.URLEncoder
import java.net.UnknownHostException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.ThreadFactory
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import javax.net.ssl.HttpsURLConnection

/**
 * Cliente HTTP centralizado y resiliente para TactiQ AI.
 * Optimizado para hotspots compartidos (Windows 192.168.137.x), redes móviles (Telcel, AT&T, Movistar)
 * y cambios Wi-Fi ↔ Datos Móviles:
 * - DNS personalizado estrictamente IPv4 (Inet4Address) con límite de 1.5 s al DNS local y respaldo
 *   directo por UDP:53 y DNS-over-HTTPS (DoH) contra 8.8.8.8 y 1.1.1.1.
 * - Limpieza inmediata del ConnectionPool (evictAll) vía ConnectivityManager.NetworkCallback al
 *   cambiar de red Wi-Fi o datos para eliminar sockets colgados.
 * - Timeouts ágiles (8 s connect / 10 s read) con 1 reintento automático inmediato sin caché.
 */
object TactiQNetworkClient {

    private const val TAG = "TactiQNetworkClient"

    const val MOBILE_CHROME_USER_AGENT =
        "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/120.0 Mobile Safari/537.36"

    private const val HTTP_DISK_CACHE_BYTES = 25L * 1024L * 1024L // 25 MB
    private const val DNS_FRESH_TTL_MS = 90_000L // 90 s caché IPv4 en memoria
    private const val DNS_FALLBACK_TTL_MS = 5 * 60 * 1000L // 5 min respaldo ante microcortes
    private const val LOCAL_DNS_TIMEOUT_MS = 1_500L // Máx 1.5 s para DNS del router/hotspot
    private const val LOCAL_DNS_COOLDOWN_MS = 60_000L // Si DNS local falla, saltar directo a 8.8.8.8/1.1.1.1 por 60 s
    private const val UDP_DNS_TIMEOUT_MS = 1_400
    private const val DOH_CONNECT_TIMEOUT_MS = 2_500
    private const val DOH_READ_TIMEOUT_MS = 2_500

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

    private val dnsExecutor = Executors.newCachedThreadPool(
        object : ThreadFactory {
            private val seq = AtomicInteger(1)
            override fun newThread(r: Runnable): Thread =
                Thread(r, "tactiq-dns-${seq.getAndIncrement()}").apply { isDaemon = true }
        }
    )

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
     * DNS personalizado estrictamente IPv4 (solo Inet4Address):
     * 1) Intenta el DNS local del sistema con timeout estricto de 1.5 s (evita bloqueos en hotspots
     *    de Windows 192.168.137.x cuyo DNS relay se queda colgado o falla con IPv6).
     * 2) Si tarda más de 1.5 s, falla o no devuelve IPv4, consulta directamente 8.8.8.8 y 1.1.1.1
     *    por UDP puerto 53 (registro A) y, si UDP está bloqueado, por DNS-over-HTTPS (DoH) directo a IP.
     */
    private object Ipv4DirectFallbackDns : Dns {
        private val dnsCache = ConcurrentHashMap<String, Pair<Long, List<InetAddress>>>()
        private val localDnsDegradedUntilMs = AtomicLong(0L)
        private val udpTransactionId = AtomicInteger(0x1A2B)
        private val ipv4Regex = Regex("^(\\d{1,3}\\.){3}\\d{1,3}$")

        fun onNetworkChanged() {
            localDnsDegradedUntilMs.set(0L)
            dnsCache.clear()
        }

        override fun lookup(hostname: String): List<InetAddress> {
            val cleanHost = hostname.trim()
            if (cleanHost.isEmpty()) {
                throw UnknownHostException("Hostname vacío")
            }

            // Si ya es una literal IPv4 (ej. 8.8.8.8 / 1.1.1.1), resolver directamente sin bucle DNS
            if (ipv4Regex.matches(cleanHost)) {
                val addr = InetAddress.getByName(cleanHost)
                if (addr is Inet4Address) return listOf(addr)
            }

            val now = System.currentTimeMillis()
            val cached = dnsCache[cleanHost]
            if (cached != null && (now - cached.first) <= DNS_FRESH_TTL_MS && cached.second.isNotEmpty()) {
                return cached.second
            }

            // 1) Intentar DNS local del sistema con límite estricto de 1.5 s (solo si no está degradado)
            val skipLocal = now < localDnsDegradedUntilMs.get()
            if (!skipLocal) {
                val localIpv4 = lookupSystemIpv4WithTimeout(cleanHost, LOCAL_DNS_TIMEOUT_MS)
                if (localIpv4.isNotEmpty()) {
                    dnsCache[cleanHost] = System.currentTimeMillis() to localIpv4
                    return localIpv4
                }
                localDnsDegradedUntilMs.set(System.currentTimeMillis() + LOCAL_DNS_COOLDOWN_MS)
                Log.w(TAG, "DNS local lento (>1.5s) o sin IPv4 para $cleanHost; usando 8.8.8.8 / 1.1.1.1")
            }

            // 2) Respaldo directo por UDP:53 a 8.8.8.8 y 1.1.1.1 (registro A / IPv4)
            val udpIpv4 = lookupPublicUdpIpv4(cleanHost)
            if (udpIpv4.isNotEmpty()) {
                dnsCache[cleanHost] = System.currentTimeMillis() to udpIpv4
                return udpIpv4
            }

            // 3) Respaldo directo por DoH (HTTPS sobre IP literal 8.8.8.8 / 1.1.1.1) si UDP:53 está bloqueado
            val dohIpv4 = lookupPublicDohIpv4(cleanHost)
            if (dohIpv4.isNotEmpty()) {
                dnsCache[cleanHost] = System.currentTimeMillis() to dohIpv4
                return dohIpv4
            }

            // 4) Reintento rápido de DNS local si anteriormente estaba en cooldown
            if (skipLocal) {
                val retryLocal = lookupSystemIpv4WithTimeout(cleanHost, LOCAL_DNS_TIMEOUT_MS)
                if (retryLocal.isNotEmpty()) {
                    localDnsDegradedUntilMs.set(0L)
                    dnsCache[cleanHost] = System.currentTimeMillis() to retryLocal
                    return retryLocal
                }
            }

            // 5) Último recurso: caché IPv4 reciente (hasta 5 min) ante microcorte
            if (cached != null && (System.currentTimeMillis() - cached.first) <= DNS_FALLBACK_TTL_MS && cached.second.isNotEmpty()) {
                Log.w(TAG, "Usando caché IPv4 de respaldo para $cleanHost")
                return cached.second
            }

            throw UnknownHostException("No se pudo resolver dirección IPv4 para $cleanHost")
        }

        private fun lookupSystemIpv4WithTimeout(hostname: String, timeoutMs: Long): List<InetAddress> {
            val future = dnsExecutor.submit<List<InetAddress>> {
                try {
                    Dns.SYSTEM.lookup(hostname).filterIsInstance<Inet4Address>()
                } catch (_: Exception) {
                    emptyList()
                }
            }
            return try {
                future.get(timeoutMs, TimeUnit.MILLISECONDS)
            } catch (_: TimeoutException) {
                future.cancel(true)
                emptyList()
            } catch (_: Exception) {
                future.cancel(true)
                emptyList()
            }
        }

        private fun lookupPublicUdpIpv4(hostname: String): List<InetAddress> {
            val servers = listOf("8.8.8.8", "1.1.1.1")
            for (serverIp in servers) {
                val resolved = queryUdpARecords(hostname, serverIp)
                if (resolved.isNotEmpty()) {
                    Log.i(TAG, "DNS UDP $serverIp resolvió $hostname -> ${resolved.first().hostAddress}")
                    return resolved
                }
            }
            return emptyList()
        }

        private fun queryUdpARecords(hostname: String, dnsServerIp: String): List<InetAddress> {
            var socket: DatagramSocket? = null
            return try {
                val txId = udpTransactionId.incrementAndGet() and 0xFFFF
                val query = buildDnsAQueryPacket(hostname, txId)
                socket = DatagramSocket().apply {
                    soTimeout = UDP_DNS_TIMEOUT_MS
                }
                val serverAddr = InetAddress.getByAddress(parseIpv4Bytes(dnsServerIp) ?: return emptyList())
                val sendPacket = DatagramPacket(query, query.size, serverAddr, 53)
                socket.send(sendPacket)

                val recvBuf = ByteArray(512)
                val recvPacket = DatagramPacket(recvBuf, recvBuf.size)
                socket.receive(recvPacket)

                parseDnsAResponse(hostname, recvBuf, recvPacket.length, txId)
            } catch (e: Exception) {
                Log.d(TAG, "DNS UDP $dnsServerIp falló para $hostname: ${e.message}")
                emptyList()
            } finally {
                runCatching { socket?.close() }
            }
        }

        private fun buildDnsAQueryPacket(hostname: String, txId: Int): ByteArray {
            val out = ByteArrayOutputStream(64)
            // Header (12 bytes): ID, Flags (0x0100 = standard query, recursion desired), QDCOUNT=1
            out.write((txId ushr 8) and 0xFF)
            out.write(txId and 0xFF)
            out.write(0x01)
            out.write(0x00)
            out.write(0x00); out.write(0x01) // QDCOUNT = 1
            out.write(0x00); out.write(0x00) // ANCOUNT = 0
            out.write(0x00); out.write(0x00) // NSCOUNT = 0
            out.write(0x00); out.write(0x00) // ARCOUNT = 0

            // QNAME
            hostname.trimEnd('.').split('.').forEach { label ->
                val bytes = label.toByteArray(Charsets.US_ASCII)
                out.write(bytes.size and 0xFF)
                out.write(bytes)
            }
            out.write(0x00) // Fin de nombre
            out.write(0x00); out.write(0x01) // QTYPE = A (1)
            out.write(0x00); out.write(0x01) // QCLASS = IN (1)
            return out.toByteArray()
        }

        private fun parseDnsAResponse(
            hostname: String,
            data: ByteArray,
            length: Int,
            expectedTxId: Int
        ): List<InetAddress> {
            if (length < 12) return emptyList()
            val rxId = ((data[0].toInt() and 0xFF) shl 8) or (data[1].toInt() and 0xFF)
            if (rxId != expectedTxId) return emptyList()
            val rcode = data[3].toInt() and 0x0F
            if (rcode != 0) return emptyList()

            val qdCount = ((data[4].toInt() and 0xFF) shl 8) or (data[5].toInt() and 0xFF)
            val anCount = ((data[6].toInt() and 0xFF) shl 8) or (data[7].toInt() and 0xFF)
            if (anCount <= 0) return emptyList()

            var offset = 12
            // Saltar sección Question
            repeat(qdCount) {
                offset = skipDnsName(data, length, offset)
                if (offset < 0 || offset + 4 > length) return emptyList()
                offset += 4 // QTYPE + QCLASS
            }

            val results = mutableListOf<InetAddress>()
            repeat(anCount) {
                offset = skipDnsName(data, length, offset)
                if (offset < 0 || offset + 10 > length) return results
                val rrType = ((data[offset].toInt() and 0xFF) shl 8) or (data[offset + 1].toInt() and 0xFF)
                val rrClass = ((data[offset + 2].toInt() and 0xFF) shl 8) or (data[offset + 3].toInt() and 0xFF)
                // TTL son bytes offset+4..offset+7
                val rdLength = ((data[offset + 8].toInt() and 0xFF) shl 8) or (data[offset + 9].toInt() and 0xFF)
                offset += 10
                if (offset + rdLength > length) return results

                if (rrType == 1 && rrClass == 1 && rdLength == 4) {
                    val ipBytes = byteArrayOf(
                        data[offset],
                        data[offset + 1],
                        data[offset + 2],
                        data[offset + 3]
                    )
                    runCatching {
                        val addr = InetAddress.getByAddress(hostname, ipBytes)
                        if (addr is Inet4Address) results.add(addr)
                    }
                }
                offset += rdLength
            }
            return results
        }

        private fun skipDnsName(data: ByteArray, length: Int, startOffset: Int): Int {
            var pos = startOffset
            var guard = 0
            while (pos < length && guard++ < 64) {
                val len = data[pos].toInt() and 0xFF
                if (len == 0) return pos + 1
                if ((len and 0xC0) == 0xC0) {
                    // Puntero de compresión de 2 bytes
                    return if (pos + 2 <= length) pos + 2 else -1
                }
                pos += 1 + len
            }
            return -1
        }

        private fun lookupPublicDohIpv4(hostname: String): List<InetAddress> {
            val encoded = runCatching { URLEncoder.encode(hostname, "UTF-8") }.getOrDefault(hostname)
            val endpoints = listOf(
                "https://8.8.8.8/resolve?name=$encoded&type=A",
                "https://1.1.1.1/dns-query?name=$encoded&type=A"
            )
            for (endpoint in endpoints) {
                val resolved = queryDohEndpoint(hostname, endpoint)
                if (resolved.isNotEmpty()) {
                    Log.i(TAG, "DoH ($endpoint) resolvió $hostname -> ${resolved.first().hostAddress}")
                    return resolved
                }
            }
            return emptyList()
        }

        private fun queryDohEndpoint(hostname: String, endpointUrl: String): List<InetAddress> {
            var conn: HttpsURLConnection? = null
            return try {
                conn = (URL(endpointUrl).openConnection() as HttpsURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = DOH_CONNECT_TIMEOUT_MS
                    readTimeout = DOH_READ_TIMEOUT_MS
                    useCaches = false
                    setRequestProperty("Accept", "application/dns-json")
                    setRequestProperty("User-Agent", MOBILE_CHROME_USER_AGENT)
                }
                if (conn.responseCode != 200) return emptyList()
                val body = conn.inputStream.bufferedReader().use { it.readText() }
                val json = JSONObject(body)
                val answers = json.optJSONArray("Answer") ?: return emptyList()
                val list = mutableListOf<InetAddress>()
                for (i in 0 until answers.length()) {
                    val item = answers.optJSONObject(i) ?: continue
                    if (item.optInt("type") == 1) {
                        val ipStr = item.optString("data").trim()
                        val bytes = parseIpv4Bytes(ipStr) ?: continue
                        val addr = InetAddress.getByAddress(hostname, bytes)
                        if (addr is Inet4Address) list.add(addr)
                    }
                }
                list
            } catch (e: Exception) {
                Log.d(TAG, "DoH falló ($endpointUrl) para $hostname: ${e.message}")
                emptyList()
            } finally {
                runCatching { conn?.disconnect() }
            }
        }

        private fun parseIpv4Bytes(ip: String): ByteArray? {
            val parts = ip.split('.')
            if (parts.size != 4) return null
            val bytes = ByteArray(4)
            for (i in 0..3) {
                val v = parts[i].toIntOrNull() ?: return null
                if (v !in 0..255) return null
                bytes[i] = v.toByte()
            }
            return bytes
        }
    }

    /**
     * Interceptor que inyecta encabezados estándar de navegador móvil real para evitar
     * bloqueos por firewalls corporativos, hotspots compartidos o filtros de redes móviles.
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
     * Reintento automático inmediato (1 reintento sin caché) para peticiones GET idempotentes.
     * Si ocurre un error de socket/timeout (común en hotspots de Windows o cambio de red),
     * limpia el pool de conexiones antes de reintentar sin caché para abrir un socket nuevo.
     */
    private class TransientNetworkRetryInterceptor(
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
                    // Reintento inmediato sin caché para evitar respuestas o sockets congelados
                    baseRequest.newBuilder()
                        .cacheControl(CacheControl.FORCE_NETWORK)
                        .header("Cache-Control", "no-cache, no-store, must-revalidate")
                        .header("Pragma", "no-cache")
                        .header("Connection", "close")
                        .build()
                }
                try {
                    val response = chain.proceed(activeRequest)
                    val isTransientHttp = response.code in setOf(408, 429, 500, 502, 503, 504)
                    if (!isIdempotentGet || !isTransientHttp || attempt == maxExtraAttempts) {
                        return response
                    }
                    response.close()
                } catch (ioe: IOException) {
                    lastException = ioe
                    if (!isIdempotentGet || attempt == maxExtraAttempts || chain.call().isCanceled()) {
                        throw ioe
                    }
                    // Evitar reutilizar un socket muerto del hotspot/red previa en el reintento inmediato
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
        // Reiniciar instancias perezosas si fueron creadas antes de init() para adjuntar diskCache
        synchronized(this) {
            _apiClient = null
            _rssClient = null
            _imageClient = null
        }
        _isOnWifiFlow.value = isOnWifi(appCtx)
        registerTransportMonitor(appCtx)
    }

    /**
     * Limpia inmediatamente el pool de conexiones de OkHttp para cerrar sockets colgados
     * tras cambios de Wi-Fi, hotspot compartido o red móvil.
     */
    fun evictAllConnectionsAsync(resetDns: Boolean = false) {
        if (resetDns) {
            Ipv4DirectFallbackDns.onNetworkChanged()
        }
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
                    Log.i(TAG, "Cambio de red detectado (onAvailable); limpiando connectionPool y caché DNS")
                }
                evictAllConnectionsAsync(resetDns = true)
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
                    Log.i(TAG, "Cambio de transporte Wi-Fi/Datos detectado; ejecutando connectionPool.evictAll()")
                    evictAllConnectionsAsync(resetDns = true)
                }
            }

            override fun onLost(network: Network) {
                _isOnWifiFlow.value = isOnWifi(ctx)
                Log.i(TAG, "Red perdida (onLost); limpiando connectionPool para evitar sockets colgados")
                evictAllConnectionsAsync(resetDns = true)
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
            .dns(Ipv4DirectFallbackDns)
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(10, TimeUnit.SECONDS)
            .writeTimeout(10, TimeUnit.SECONDS)
            .callTimeout(22, TimeUnit.SECONDS)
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
                maxExtraRetries = 1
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
     * Registra un listener liviano que limpia conexiones colgadas y dispara [onRecovered]
     * cuando se recupera o cambia la conectividad (Wi-Fi ↔ datos móviles / hotspot),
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
                    // Evita disparar doble carga en el registro inicial cuando ya había red
                    return
                }
                evictAllConnectionsAsync(resetDns = true)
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
