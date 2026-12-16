package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.InstallMobile
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.GitHubAppUpdateInfo
import com.example.ui.theme.BorderSubtle
import com.example.ui.theme.CarbonElevated
import com.example.ui.theme.CarbonSurface
import com.example.ui.theme.PitchObsidian
import com.example.ui.theme.TacticalCyan
import com.example.ui.theme.TacticalCyanContainer
import com.example.ui.theme.TurfEmerald
import com.example.ui.theme.TurfEmeraldContainer
import com.example.ui.theme.cyberPitchBorderBrush
import com.example.update.ApkDownloadProgress
import com.example.update.ApkDownloadStage
import java.util.Locale

@Composable
fun AppUpdateDialog(
    updateInfo: GitHubAppUpdateInfo,
    installedVersion: String,
    downloadProgress: ApkDownloadProgress = ApkDownloadProgress(),
    isDownloading: Boolean = false,
    onUpdateNowClick: () -> Unit,
    onInstallDownloadedClick: () -> Unit,
    onOpenInBrowserClick: () -> Unit,
    onDismissClick: () -> Unit
) {
    val haptics = LocalHapticFeedback.current
    val effectiveIsDownloading = isDownloading || downloadProgress.stage == ApkDownloadStage.DOWNLOADING
    val isReadyOrNeedsPerm = !effectiveIsDownloading && (
        downloadProgress.stage == ApkDownloadStage.READY_TO_INSTALL ||
            downloadProgress.stage == ApkDownloadStage.PERMISSION_REQUIRED
        )

    Dialog(
        onDismissRequest = onDismissClick,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .testTag("app_update_dialog"),
            shape = RoundedCornerShape(22.dp),
            color = CarbonSurface,
            border = BorderStroke(1.5.dp, cyberPitchBorderBrush(0.85f)),
            tonalElevation = 8.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(
                                Brush.linearGradient(
                                    colors = listOf(
                                        TurfEmerald.copy(alpha = 0.22f),
                                        TacticalCyan.copy(alpha = 0.22f)
                                    )
                                )
                            )
                            .border(1.dp, TurfEmerald.copy(alpha = 0.7f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.SystemUpdate,
                            contentDescription = "Actualización disponible",
                            tint = TurfEmerald,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "ACTUALIZACIÓN DISPONIBLE",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold),
                            color = TacticalCyan
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = "Nueva versión de TactiQ AI",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Spacer(Modifier.height(14.dp))

                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    color = CarbonElevated,
                    border = BorderStroke(1.dp, TacticalCyan.copy(alpha = 0.45f))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Versión disponible",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(Modifier.height(2.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = updateInfo.tagName,
                                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold),
                                    color = TurfEmerald
                                )
                                if (updateInfo.apkSizeMbDisplay.isNotBlank()) {
                                    Spacer(Modifier.width(8.dp))
                                    Surface(
                                        shape = RoundedCornerShape(999.dp),
                                        color = TacticalCyanContainer,
                                        border = BorderStroke(1.dp, TacticalCyan.copy(alpha = 0.45f))
                                    ) {
                                        Text(
                                            text = updateInfo.apkSizeMbDisplay,
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                            color = TacticalCyan,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                            }
                        }

                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = PitchObsidian,
                            border = BorderStroke(1.dp, BorderSubtle)
                        ) {
                            Column(
                                horizontalAlignment = Alignment.End,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            ) {
                                Text(
                                    text = "Actual",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = if (installedVersion.startsWith("v", ignoreCase = true)) {
                                        installedVersion
                                    } else {
                                        "v$installedVersion"
                                    },
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }

                if (updateInfo.releaseNotes.isNotBlank()) {
                    Spacer(Modifier.height(12.dp))
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        color = PitchObsidian,
                        border = BorderStroke(1.dp, BorderSubtle)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 120.dp)
                                .verticalScroll(rememberScrollState())
                                .padding(12.dp)
                        ) {
                            Text(
                                text = "Novedades (${updateInfo.releaseTitle})",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = TacticalCyan
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = updateInfo.releaseNotes,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                Spacer(Modifier.height(12.dp))

                when (downloadProgress.stage) {
                    ApkDownloadStage.DOWNLOADING -> {
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("app_update_progress_card"),
                            shape = RoundedCornerShape(12.dp),
                            color = PitchObsidian,
                            border = BorderStroke(1.dp, TurfEmerald.copy(alpha = 0.55f))
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Descargando ${updateInfo.apkFileName.ifBlank { "app-debug.apk" }}",
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                        color = TurfEmerald,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    if (downloadProgress.totalBytes > 0L) {
                                        Spacer(Modifier.width(8.dp))
                                        Text(
                                            text = "${downloadProgress.percentInt}%",
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold),
                                            color = TacticalCyan
                                        )
                                    }
                                }
                                Spacer(Modifier.height(8.dp))
                                if (downloadProgress.totalBytes > 0L) {
                                    LinearProgressIndicator(
                                        progress = { downloadProgress.progressFraction },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(7.dp)
                                            .clip(RoundedCornerShape(999.dp)),
                                        color = TurfEmerald,
                                        trackColor = CarbonElevated,
                                        strokeCap = StrokeCap.Round
                                    )
                                    Spacer(Modifier.height(6.dp))
                                    Text(
                                        text = "${formatMb(downloadProgress.downloadedBytes)} / ${formatMb(downloadProgress.totalBytes)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                } else {
                                    LinearProgressIndicator(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(7.dp)
                                            .clip(RoundedCornerShape(999.dp)),
                                        color = TurfEmerald,
                                        trackColor = CarbonElevated,
                                        strokeCap = StrokeCap.Round
                                    )
                                    Spacer(Modifier.height(6.dp))
                                    Text(
                                        text = "Iniciando descarga directa con DownloadManager...",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }

                    ApkDownloadStage.READY_TO_INSTALL -> {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            color = TurfEmeraldContainer,
                            border = BorderStroke(1.dp, TurfEmerald.copy(alpha = 0.7f))
                        ) {
                            Text(
                                text = "Descarga completada. Si no se abrió automáticamente, pulsa 'Instalar APK'.",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = TurfEmerald,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }

                    ApkDownloadStage.PERMISSION_REQUIRED -> {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            color = TacticalCyanContainer,
                            border = BorderStroke(1.dp, TacticalCyan.copy(alpha = 0.7f))
                        ) {
                            Text(
                                text = "Activa 'Permitir desde esta fuente' en Ajustes y luego pulsa 'Instalar APK' para actualizar.",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = TacticalCyan,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }

                    ApkDownloadStage.FAILED -> {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.error.copy(alpha = 0.14f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.65f))
                        ) {
                            Text(
                                text = downloadProgress.errorMessage.ifBlank {
                                    "Error al descargar el APK. Puedes reintentar o usar el botón de navegador."
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }

                    ApkDownloadStage.IDLE -> {
                        Text(
                            text = "Se descargará ${updateInfo.apkFileName.ifBlank { "app-debug.apk" }} directamente dentro de la app y se abrirá el instalador de Android.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Spacer(Modifier.height(14.dp))

                Button(
                    onClick = {
                        if (effectiveIsDownloading) return@Button
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        if (isReadyOrNeedsPerm) {
                            onInstallDownloadedClick()
                        } else {
                            onUpdateNowClick()
                        }
                    },
                    enabled = !effectiveIsDownloading,
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = TurfEmerald,
                        contentColor = PitchObsidian,
                        disabledContainerColor = TurfEmerald.copy(alpha = 0.45f),
                        disabledContentColor = PitchObsidian
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("app_update_now_btn")
                ) {
                    if (effectiveIsDownloading) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            color = PitchObsidian,
                            strokeWidth = 2.dp
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = if (downloadProgress.totalBytes > 0L) {
                                "Descargando (${downloadProgress.percentInt}%)..."
                            } else {
                                "Descargando..."
                            },
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.ExtraBold)
                        )
                    } else if (isReadyOrNeedsPerm) {
                        Icon(
                            imageVector = Icons.Default.InstallMobile,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "Instalar APK",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.ExtraBold)
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Default.Download,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "Actualizar Ahora",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.ExtraBold)
                        )
                    }
                }

                Spacer(Modifier.height(8.dp))

                OutlinedButton(
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onOpenInBrowserClick()
                    },
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, TacticalCyan.copy(alpha = 0.55f)),
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = TacticalCyan
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("app_update_browser_btn")
                ) {
                    Icon(
                        imageVector = Icons.Default.OpenInBrowser,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "Abrir descarga en navegador",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold)
                    )
                }

                Spacer(Modifier.height(4.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onDismissClick()
                        },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("app_update_later_btn")
                    ) {
                        Text(
                            text = if (effectiveIsDownloading) "Seguir en segundo plano" else "Más tarde",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

private fun formatMb(bytes: Long): String {
    if (bytes <= 0L) return "0.0 MB"
    return String.format(Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0))
}
