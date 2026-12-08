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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.isActive
import java.io.File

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

class ApkUpdateInstaller(private val context: Context) {

    companion object {
        private const val TAG = "ApkUpdateInstaller"
        private const val POLL_DELAY_MS = 350L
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

    fun startDownload(updateInfo: GitHubAppUpdateInfo): Flow<ApkDownloadProgress> = flow {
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

        val safeFileName = updateInfo.apkFileName
            .ifBlank { "app-debug.apk" }
            .replace(Regex("[^a-zA-Z0-9._-]"), "_")
        val targetFile = File(downloadsDir, safeFileName)
        if (targetFile.exists()) {
            runCatching { targetFile.delete() }
        }

        val request = DownloadManager.Request(Uri.parse(apkUrl)).apply {
            setTitle("TactiQ AI ${updateInfo.tagName}")
            setDescription("Descargando $safeFileName...")
            setMimeType("application/vnd.android.package-archive")
            setAllowedOverMetered(true)
            setAllowedOverRoaming(true)
            setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
            setDestinationInExternalFilesDir(context, Environment.DIRECTORY_DOWNLOADS, safeFileName)
        }

        val downloadId = runCatching { dm.enqueue(request) }.getOrElse { err ->
            Log.e(TAG, "DownloadManager enqueue failed", err)
            emit(
                ApkDownloadProgress(
                    stage = ApkDownloadStage.FAILED,
                    errorMessage = err.localizedMessage ?: "No se pudo iniciar DownloadManager."
                )
            )
            return@flow
        }

        emit(
            ApkDownloadProgress(
                stage = ApkDownloadStage.DOWNLOADING,
                downloadId = downloadId,
                totalBytes = updateInfo.apkSizeBytes.coerceAtLeast(0L)
            )
        )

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
    }.flowOn(Dispatchers.IO)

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
