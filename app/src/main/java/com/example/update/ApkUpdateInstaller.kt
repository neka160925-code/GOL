package com.example.update

import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.database.Cursor
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings
import android.util.Log
import androidx.core.content.FileProvider
import com.example.data.GitHubAppUpdateInfo
import com.example.data.GitHubUpdateRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.FlowCollector
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.isActive
import java.io.File
import java.io.FileInputStream

enum class ApkDownloadStage {
    IDLE,
    DOWNLOADING,
    READY_TO_INSTALL,
    PERMISSION_REQUIRED,
    FAILED
}

data class ApkDownloadProgress(
    val stage: ApkDownloadStage = ApkDownloadStage.IDLE,
    val downloadId: Long = -1L,
    val progressFraction: Float = 0f,
    val downloadedBytes: Long = 0L,
    val totalBytes: Long = 0L,
    val localFilePath: String = "",
    val errorMessage: String = ""
) {
    val percentInt: Int
        get() = (progressFraction * 100f).toInt().coerceIn(0, 100)
}

enum class ApkInstallLaunchResult {
    LAUNCHED,
    NEEDS_UNKNOWN_SOURCES_PERMISSION,
    FILE_MISSING,
    FAILED
}

sealed interface ExistingDownloadInspection {
    data class InProgress(val downloadId: Long) : ExistingDownloadInspection
    data class AlreadyDownloaded(val apkFile: File) : ExistingDownloadInspection
    data object None : ExistingDownloadInspection
}

class ApkUpdateInstaller(private val context: Context) {

    companion object {
        private const val TAG = "ApkUpdateInstaller"
        private const val POLL_DELAY_MS = 350L
        private val enqueueLock = Any()

        fun buildVersionedApkFileName(tagName: String): String {
            val normalized = GitHubUpdateRepository.normalizeVersion(tagName)
                .ifBlank { tagName.trim() }
                .replace(Regex("[^a-zA-Z0-9._-]"), "_")
                .ifBlank { "update" }
            return "tactiq-ai-$normalized.apk"
        }
    }

    private val downloadManager: DownloadManager?
        get() = context.getSystemService(Context.DOWNLOAD_SERVICE) as? DownloadManager

    fun canRequestPackageInstalls(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.packageManager.canRequestPackageInstalls()
        } else {
            true
        }
    }

    /**
     * Inspecciona sin iniciar descargas si ya existe una descarga en curso (STATUS_RUNNING / STATUS_PENDING)
     * o un archivo APK válido de la misma versión ya descargado en disco.
     */
    fun inspectExistingDownload(
        updateInfo: GitHubAppUpdateInfo,
        savedDownloadId: Long = -1L,
        savedDownloadTag: String = "",
        savedApkPath: String = ""
    ): ExistingDownloadInspection {
        val activeId = findActiveDownloadId(
            savedDownloadId = savedDownloadId,
            savedDownloadTag = savedDownloadTag,
            updateInfo = updateInfo
        )
        if (activeId != null) {
            return ExistingDownloadInspection.InProgress(activeId)
        }
        val existingFile = findExistingDownloadedApk(
            updateInfo = updateInfo,
            savedDownloadId = savedDownloadId,
            savedDownloadTag = savedDownloadTag,
            savedApkPath = savedApkPath
        )
        if (existingFile != null) {
            return ExistingDownloadInspection.AlreadyDownloaded(existingFile)
        }
        return ExistingDownloadInspection.None
    }

    /**
     * Observa el progreso de una descarga ya existente en DownloadManager sin volver a llamar a enqueue().
     */
    fun observeExistingDownload(
        downloadId: Long,
        updateInfo: GitHubAppUpdateInfo
    ): Flow<ApkDownloadProgress> = flow {
        val dm = downloadManager
        val downloadsDir = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
        if (dm == null || downloadsDir == null || downloadId <= 0L) {
            emit(
                ApkDownloadProgress(
                    stage = ApkDownloadStage.IDLE
                )
            )
            return@flow
        }
        val targetFile = File(downloadsDir, buildVersionedApkFileName(updateInfo.tagName))
        pollDownloadProgress(
            dm = dm,
            downloadId = downloadId,
            updateInfo = updateInfo,
            targetFile = targetFile
        )
    }.flowOn(Dispatchers.IO)

    /**
     * Inicia la descarga únicamente si NO existe ya una descarga en curso (STATUS_RUNNING / STATUS_PENDING)
     * ni un archivo APK válido de esta misma versión ya descargado en la carpeta de descargas.
     */
    fun startDownload(
        updateInfo: GitHubAppUpdateInfo,
        savedDownloadId: Long = -1L,
        savedDownloadTag: String = "",
        savedApkPath: String = "",
        onDownloadEnqueued: suspend (Long) -> Unit = {}
    ): Flow<ApkDownloadProgress> = flow {
        val dm = downloadManager
        val apkUrl = updateInfo.apkDownloadUrl.trim()
        if (dm == null || apkUrl.isBlank()) {
            emit(
                ApkDownloadProgress(
                    stage = ApkDownloadStage.FAILED,
                    errorMessage = "URL de descarga del APK no disponible."
                )
            )
            return@flow
        }

        val downloadsDir = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
        if (downloadsDir == null) {
            emit(
                ApkDownloadProgress(
                    stage = ApkDownloadStage.FAILED,
                    errorMessage = "No se pudo acceder al directorio de descargas."
                )
            )
            return@flow
        }
        if (!downloadsDir.exists()) {
            downloadsDir.mkdirs()
        }

        val versionedFileName = buildVersionedApkFileName(updateInfo.tagName)
        val targetFile = File(downloadsDir, versionedFileName)

        var existingValidFile: File? = null
        var activeOrNewDownloadId: Long = -1L
        var enqueueFailureMessage: String? = null

        synchronized(enqueueLock) {
            // 1) Verificar si ya existe una descarga en curso (STATUS_RUNNING / STATUS_PENDING)
            val runningId = findActiveDownloadId(
                savedDownloadId = savedDownloadId,
                savedDownloadTag = savedDownloadTag,
                updateInfo = updateInfo
            )
            if (runningId != null) {
                Log.i(TAG, "Reutilizando descarga activa en DownloadManager (id=$runningId, tag=${updateInfo.tagName})")
                activeOrNewDownloadId = runningId
            } else {
                // 2) Verificar si el APK de esta misma versión ya está descargado y completo
                val alreadyOnDisk = findExistingDownloadedApk(
                    updateInfo = updateInfo,
                    savedDownloadId = savedDownloadId,
                    savedDownloadTag = savedDownloadTag,
                    savedApkPath = savedApkPath
                )
                if (alreadyOnDisk != null) {
                    Log.i(TAG, "APK de versión ${updateInfo.tagName} ya existe en disco: ${alreadyOnDisk.absolutePath}")
                    existingValidFile = alreadyOnDisk
                } else {
                    // 3) Limpiar archivo parcial/corrupto previo o APKs de versiones antiguas antes de encolar
                    if (targetFile.exists()) {
                        runCatching { targetFile.delete() }
                    }
                    cleanupOlderVersionApks(downloadsDir, keepFileName = versionedFileName)

                    val request = DownloadManager.Request(Uri.parse(apkUrl)).apply {
                        setTitle("TactiQ AI ${updateInfo.tagName}")
                        setDescription("Descargando $versionedFileName...")
                        setMimeType("application/vnd.android.package-archive")
                        setAllowedOverMetered(true)
                        setAllowedOverRoaming(true)
                        setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                        setDestinationInExternalFilesDir(context, Environment.DIRECTORY_DOWNLOADS, versionedFileName)
                    }

                    val enqueuedId = runCatching { dm.enqueue(request) }.getOrElse { err ->
                        Log.e(TAG, "DownloadManager enqueue failed", err)
                        enqueueFailureMessage = err.localizedMessage ?: "No se pudo iniciar DownloadManager."
                        -1L
                    }
                    activeOrNewDownloadId = enqueuedId
                }
            }
        }

        val readyFile = existingValidFile
        if (readyFile != null) {
            val size = readyFile.length()
            emit(
                ApkDownloadProgress(
                    stage = ApkDownloadStage.READY_TO_INSTALL,
                    downloadId = -1L,
                    progressFraction = 1f,
                    downloadedBytes = size,
                    totalBytes = size,
                    localFilePath = readyFile.absolutePath
                )
            )
            return@flow
        }

        if (activeOrNewDownloadId <= 0L) {
            emit(
                ApkDownloadProgress(
                    stage = ApkDownloadStage.FAILED,
                    errorMessage = enqueueFailureMessage ?: "No se pudo iniciar DownloadManager."
                )
            )
            return@flow
        }

        onDownloadEnqueued(activeOrNewDownloadId)

        emit(
            ApkDownloadProgress(
                stage = ApkDownloadStage.DOWNLOADING,
                downloadId = activeOrNewDownloadId,
                totalBytes = updateInfo.apkSizeBytes.coerceAtLeast(0L)
            )
        )

        pollDownloadProgress(
            dm = dm,
            downloadId = activeOrNewDownloadId,
            updateInfo = updateInfo,
            targetFile = targetFile
        )
    }.flowOn(Dispatchers.IO)

    private suspend fun FlowCollector<ApkDownloadProgress>.pollDownloadProgress(
        dm: DownloadManager,
        downloadId: Long,
        updateInfo: GitHubAppUpdateInfo,
        targetFile: File
    ) {
        val query = DownloadManager.Query().setFilterById(downloadId)
        while (currentCoroutineContext().isActive) {
            var cursor: Cursor? = null
            var terminalReached = false
            try {
                cursor = dm.query(query)
                if (cursor != null && cursor.moveToFirst()) {
                    val statusIdx = cursor.getColumnIndex(DownloadManager.COLUMN_STATUS)
                    val dlIdx = cursor.getColumnIndex(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR)
                    val totalIdx = cursor.getColumnIndex(DownloadManager.COLUMN_TOTAL_SIZE_BYTES)
                    val uriIdx = cursor.getColumnIndex(DownloadManager.COLUMN_LOCAL_URI)
                    val reasonIdx = cursor.getColumnIndex(DownloadManager.COLUMN_REASON)

                    val status = if (statusIdx >= 0) cursor.getInt(statusIdx) else DownloadManager.STATUS_PENDING
                    val downloaded = if (dlIdx >= 0) cursor.getLong(dlIdx).coerceAtLeast(0L) else 0L
                    val reportedTotal = if (totalIdx >= 0) cursor.getLong(totalIdx) else -1L
                    val effectiveTotal = if (reportedTotal > 0L) reportedTotal else updateInfo.apkSizeBytes.coerceAtLeast(0L)
                    val fraction = if (effectiveTotal > 0L) {
                        (downloaded.toFloat() / effectiveTotal.toFloat()).coerceIn(0f, 1f)
                    } else 0f

                    when (status) {
                        DownloadManager.STATUS_SUCCESSFUL -> {
                            val localUriStr = if (uriIdx >= 0) cursor.getString(uriIdx).orEmpty() else ""
                            val resolvedFile = resolveDownloadedFile(localUriStr, targetFile)
                            emit(
                                ApkDownloadProgress(
                                    stage = ApkDownloadStage.READY_TO_INSTALL,
                                    downloadId = downloadId,
                                    progressFraction = 1f,
                                    downloadedBytes = effectiveTotal.takeIf { it > 0L } ?: downloaded,
                                    totalBytes = effectiveTotal.takeIf { it > 0L } ?: downloaded,
                                    localFilePath = resolvedFile.absolutePath
                                )
                            )
                            terminalReached = true
                        }
                        DownloadManager.STATUS_FAILED -> {
                            val reasonCode = if (reasonIdx >= 0) cursor.getInt(reasonIdx) else 0
                            emit(
                                ApkDownloadProgress(
                                    stage = ApkDownloadStage.FAILED,
                                    downloadId = downloadId,
                                    progressFraction = fraction,
                                    downloadedBytes = downloaded,
                                    totalBytes = effectiveTotal,
                                    errorMessage = mapDownloadErrorReason(reasonCode)
                                )
                            )
                            terminalReached = true
                        }
                        else -> {
                            emit(
                                ApkDownloadProgress(
                                    stage = ApkDownloadStage.DOWNLOADING,
                                    downloadId = downloadId,
                                    progressFraction = fraction,
                                    downloadedBytes = downloaded,
                                    totalBytes = effectiveTotal
                                )
                            )
                        }
                    }
                } else {
                    emit(
                        ApkDownloadProgress(
                            stage = ApkDownloadStage.FAILED,
                            downloadId = downloadId,
                            errorMessage = "La descarga fue cancelada."
                        )
                    )
                    terminalReached = true
                }
            } finally {
                runCatching { cursor?.close() }
            }

            if (terminalReached) break
            delay(POLL_DELAY_MS)
        }
    }

    fun findActiveDownloadId(
        savedDownloadId: Long = -1L,
        savedDownloadTag: String = "",
        updateInfo: GitHubAppUpdateInfo
    ): Long? {
        val dm = downloadManager ?: return null
        val targetNormTag = GitHubUpdateRepository.normalizeVersion(updateInfo.tagName)
        val savedNormTag = GitHubUpdateRepository.normalizeVersion(savedDownloadTag)
        val expectedTitle = "TactiQ AI ${updateInfo.tagName}"
        val expectedUrl = updateInfo.apkDownloadUrl.trim()
        val expectedFileName = buildVersionedApkFileName(updateInfo.tagName)

        // 1) Comprobar primero el downloadId guardado en DataStore si corresponde a esta versión
        if (savedDownloadId > 0L && (savedNormTag.isBlank() || savedNormTag == targetNormTag)) {
            var cursor: Cursor? = null
            try {
                cursor = dm.query(DownloadManager.Query().setFilterById(savedDownloadId))
                if (cursor != null && cursor.moveToFirst()) {
                    val statusIdx = cursor.getColumnIndex(DownloadManager.COLUMN_STATUS)
                    val status = if (statusIdx >= 0) cursor.getInt(statusIdx) else -1
                    if (status == DownloadManager.STATUS_RUNNING ||
                        status == DownloadManager.STATUS_PENDING ||
                        status == DownloadManager.STATUS_PAUSED
                    ) {
                        return savedDownloadId
                    }
                }
            } catch (e: Exception) {
                Log.w(TAG, "Error querying saved downloadId=$savedDownloadId", e)
            } finally {
                runCatching { cursor?.close() }
            }
        }

        // 2) Escanear cualquier descarga activa en DownloadManager que coincida con esta URL/versión
        var activeCursor: Cursor? = null
        try {
            val activeQuery = DownloadManager.Query().setFilterByStatus(
                DownloadManager.STATUS_RUNNING or
                    DownloadManager.STATUS_PENDING or
                    DownloadManager.STATUS_PAUSED
            )
            activeCursor = dm.query(activeQuery)
            if (activeCursor != null && activeCursor.moveToFirst()) {
                val idIdx = activeCursor.getColumnIndex(DownloadManager.COLUMN_ID)
                val uriIdx = activeCursor.getColumnIndex(DownloadManager.COLUMN_URI)
                val titleIdx = activeCursor.getColumnIndex(DownloadManager.COLUMN_TITLE)
                val localUriIdx = activeCursor.getColumnIndex(DownloadManager.COLUMN_LOCAL_URI)

                do {
                    val id = if (idIdx >= 0) activeCursor.getLong(idIdx) else -1L
                    val uri = if (uriIdx >= 0) activeCursor.getString(uriIdx).orEmpty().trim() else ""
                    val title = if (titleIdx >= 0) activeCursor.getString(titleIdx).orEmpty().trim() else ""
                    val localUri = if (localUriIdx >= 0) activeCursor.getString(localUriIdx).orEmpty() else ""

                    val matchesUrl = expectedUrl.isNotBlank() && uri.equals(expectedUrl, ignoreCase = true)
                    val matchesTitle = title.equals(expectedTitle, ignoreCase = true)
                    val matchesFile = localUri.endsWith(expectedFileName, ignoreCase = true)
                    if (id > 0L && (matchesUrl || matchesTitle || matchesFile)) {
                        return id
                    }
                } while (activeCursor.moveToNext())
            }
        } catch (e: Exception) {
            Log.w(TAG, "Error scanning active downloads in DownloadManager", e)
        } finally {
            runCatching { activeCursor?.close() }
        }

        return null
    }

    fun findExistingDownloadedApk(
        updateInfo: GitHubAppUpdateInfo,
        savedDownloadId: Long = -1L,
        savedDownloadTag: String = "",
        savedApkPath: String = ""
    ): File? {
        val downloadsDir = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
        val versionedFileName = buildVersionedApkFileName(updateInfo.tagName)
        val targetNormTag = GitHubUpdateRepository.normalizeVersion(updateInfo.tagName)
        val savedNormTag = GitHubUpdateRepository.normalizeVersion(savedDownloadTag)

        // 1) Verificar el archivo versionado en la carpeta de descargas
        if (downloadsDir != null) {
            val candidate = File(downloadsDir, versionedFileName)
            if (isValidCompleteApk(candidate, updateInfo.apkSizeBytes)) {
                return candidate
            }
        }

        // 2) Verificar ruta guardada en DataStore únicamente si pertenece a la misma versión
        if (savedApkPath.isNotBlank() && savedNormTag.isNotBlank() && savedNormTag == targetNormTag) {
            val savedFile = File(savedApkPath)
            if (isValidCompleteApk(savedFile, updateInfo.apkSizeBytes)) {
                return savedFile
            }
        }

        // 3) Verificar si el downloadId guardado terminó con STATUS_SUCCESSFUL
        val dm = downloadManager
        if (dm != null && savedDownloadId > 0L && savedNormTag.isNotBlank() && savedNormTag == targetNormTag) {
            var cursor: Cursor? = null
            try {
                cursor = dm.query(DownloadManager.Query().setFilterById(savedDownloadId))
                if (cursor != null && cursor.moveToFirst()) {
                    val statusIdx = cursor.getColumnIndex(DownloadManager.COLUMN_STATUS)
                    val uriIdx = cursor.getColumnIndex(DownloadManager.COLUMN_LOCAL_URI)
                    val status = if (statusIdx >= 0) cursor.getInt(statusIdx) else -1
                    if (status == DownloadManager.STATUS_SUCCESSFUL && uriIdx >= 0) {
                        val localUriStr = cursor.getString(uriIdx).orEmpty()
                        val fallback = if (downloadsDir != null) File(downloadsDir, versionedFileName) else File(savedApkPath)
                        val resolved = resolveDownloadedFile(localUriStr, fallback)
                        if (isValidCompleteApk(resolved, updateInfo.apkSizeBytes)) {
                            return resolved
                        }
                    }
                }
            } catch (e: Exception) {
                Log.w(TAG, "Error checking completed downloadId=$savedDownloadId", e)
            } finally {
                runCatching { cursor?.close() }
            }
        }

        return null
    }

    private fun isValidCompleteApk(file: File, expectedSizeBytes: Long): Boolean {
        if (!file.exists() || !file.isFile) return false
        val length = file.length()
        if (length <= 0L) return false
        if (expectedSizeBytes > 0L && length != expectedSizeBytes) return false
        // Verificar firma mágica ZIP/APK ('P', 'K') para descartar páginas HTML o archivos corruptos
        return runCatching {
            FileInputStream(file).use { fis ->
                val b0 = fis.read()
                val b1 = fis.read()
                b0 == 0x50 && b1 == 0x4B
            }
        }.getOrDefault(false)
    }

    private fun cleanupOlderVersionApks(downloadsDir: File, keepFileName: String) {
        runCatching {
            downloadsDir.listFiles()?.forEach { file ->
                val name = file.name
                val isAppApk = name.endsWith(".apk", ignoreCase = true) &&
                    (name.startsWith("tactiq-ai-", ignoreCase = true) ||
                        name.equals("app-debug.apk", ignoreCase = true))
                if (isAppApk && !name.equals(keepFileName, ignoreCase = true)) {
                    file.delete()
                }
            }
        }
    }

    fun launchApkInstaller(apkFilePath: String): ApkInstallLaunchResult {
        val apkFile = File(apkFilePath)
        if (!apkFile.exists() || apkFile.length() <= 0L) {
            return ApkInstallLaunchResult.FILE_MISSING
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !canRequestPackageInstalls()) {
            runCatching {
                val permIntent = Intent(
                    Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:${context.packageName}")
                ).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(permIntent)
            }.onFailure { err ->
                Log.w(TAG, "Unable to open unknown sources settings", err)
            }
            return ApkInstallLaunchResult.NEEDS_UNKNOWN_SOURCES_PERMISSION
        }

        return runCatching {
            val contentUri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                apkFile
            )
            val installIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(contentUri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(installIntent)
            ApkInstallLaunchResult.LAUNCHED
        }.getOrElse { err ->
            Log.e(TAG, "FileProvider install intent failed", err)
            ApkInstallLaunchResult.FAILED
        }
    }

    private fun resolveDownloadedFile(localUriStr: String, fallbackFile: File): File {
        if (localUriStr.startsWith("file://")) {
            val uriPath = runCatching { Uri.parse(localUriStr).path }.getOrNull()
            if (!uriPath.isNullOrBlank()) {
                val f = File(uriPath)
                if (f.exists()) return f
            }
        }
        return fallbackFile
    }

    private fun mapDownloadErrorReason(reason: Int): String = when (reason) {
        DownloadManager.ERROR_INSUFFICIENT_SPACE -> "Espacio insuficiente en el almacenamiento."
        DownloadManager.ERROR_HTTP_DATA_ERROR -> "Error de conexión HTTP al descargar el APK."
        DownloadManager.ERROR_UNHANDLED_HTTP_CODE -> "GitHub respondió un código HTTP inesperado."
        DownloadManager.ERROR_TOO_MANY_REDIRECTS -> "Demasiadas redirecciones al descargar el archivo."
        DownloadManager.ERROR_CANNOT_RESUME -> "No se pudo reanudar la descarga del APK."
        DownloadManager.ERROR_DEVICE_NOT_FOUND -> "Almacenamiento externo no disponible."
        else -> "No se pudo completar la descarga (código $reason). Usa el respaldo en navegador."
    }
}
