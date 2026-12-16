package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.data.AlertPreferences
import com.example.data.LeagueCategory
import com.example.data.LeagueTeamOption
import com.example.data.SupportedLeagues
import com.example.ui.components.TeamCrest
import com.example.ui.theme.AmberGold
import com.example.ui.theme.BorderSubtle
import com.example.ui.theme.CarbonElevated
import com.example.ui.theme.CarbonSurface
import com.example.ui.theme.LiveCrimson
import com.example.ui.theme.PitchObsidian
import com.example.ui.theme.TacticalCyan
import com.example.ui.theme.TurfEmerald
import com.example.ui.theme.TurfEmeraldContainer
import com.example.ui.theme.cyberPitchBorderBrush
import com.example.viewmodel.AppUpdateUiState

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun FavoritesAlertsScreen(
    prefs: AlertPreferences,
    onBack: () -> Unit,
    onToggleTeam: (LeagueTeamOption) -> Unit,
    onToggleLeague: (String) -> Unit,
    onSetNotificationsEnabled: (Boolean) -> Unit,
    onSetNotifyKickoff: (Boolean) -> Unit,
    onSetNotifyGoals: (Boolean) -> Unit,
    onSetNotifyRedCards: (Boolean) -> Unit,
    onSetNotifyLivePressure: (Boolean) -> Unit = {},
    onSetPressureScopeAllLive: (Boolean) -> Unit = {},
    onSetBackgroundInstantAlerts: (Boolean) -> Unit = {},
    onSetAutoPinFavoriteLiveBar: (Boolean) -> Unit = {},
    onNotificationPermissionGranted: () -> Unit = {},
    onSendTestAlert: () -> Unit,
    appUpdateState: AppUpdateUiState = AppUpdateUiState(),
    onSaveGithubRepoAndCheck: (String) -> Unit = {},
    onCheckUpdateNow: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var selectedCategory by remember { mutableStateOf(LeagueCategory.ALL) }
    var repoInput by remember(appUpdateState.configuredRepo) {
        mutableStateOf(appUpdateState.configuredRepo)
    }
    var permissionGranted by remember {
        mutableStateOf(
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS
                ) == PackageManager.PERMISSION_GRANTED
            } else {
                true
            }
        )
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        permissionGranted = granted
        if (granted) {
            onSetNotificationsEnabled(true)
            onNotificationPermissionGranted()
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .navigationBarsPadding()
    ) {
        TopAppBar(
            title = {
                Column {
                    Text(
                        text = "Favoritos y Alertas",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        text = "${prefs.favoriteTeamIds.size} clubes • ${prefs.favoriteLeagueSlugs.size} ligas",
                        style = MaterialTheme.typography.labelSmall,
                        color = TurfEmerald
                    )
                }
            },
            navigationIcon = {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("favorites_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Volver"
                    )
                }
            },
            colors = TopAppBarDefaults.topAppBarColors(
                containerColor = PitchObsidian,
                titleContentColor = MaterialTheme.colorScheme.onBackground
            )
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Permission prompt for Android 13+
            if (!permissionGranted && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                item(key = "alerts_permission_prompt", contentType = "alerts_permission_prompt") {
                    Surface(
                        shape = MaterialTheme.shapes.large,
                        color = AmberGold.copy(alpha = 0.12f),
                        border = BorderStroke(1.dp, AmberGold.copy(alpha = 0.55f))
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Default.NotificationsActive,
                                    contentDescription = null,
                                    tint = AmberGold
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = "Permiso de Notificaciones Requerido",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = AmberGold
                                )
                            }
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = "Autoriza las notificaciones para recibir avisos locales cuando inicien tus partidos, caigan goles o haya expulsiones.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(Modifier.height(10.dp))
                            Button(
                                onClick = {
                                    permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = AmberGold,
                                    contentColor = PitchObsidian
                                ),
                                modifier = Modifier.testTag("request_notifications_btn")
                            ) {
                                Text("Permitir Notificaciones", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }

            // Local Alert Toggles
            item(key = "alerts_local_toggles", contentType = "alerts_local_toggles") {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = CarbonSurface,
                    border = BorderStroke(1.dp, TurfEmerald.copy(alpha = 0.50f))
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.NotificationsActive,
                                contentDescription = null,
                                tint = TurfEmerald,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "Alertas Locales en Vivo",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                            )
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "Se activan automáticamente cuando tus clubes o ligas favoritas están en juego",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        Spacer(Modifier.height(10.dp))
                        AlertToggleRow(
                            title = "Activar alertas locales",
                            subtitle = "Notificaciones automáticas en segundo plano",
                            checked = prefs.notificationsEnabled,
                            onCheckedChange = { want ->
                                if (want && !permissionGranted && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                    permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                } else {
                                    onSetNotificationsEnabled(want)
                                }
                            },
                            testTag = "switch_alerts_master"
                        )
                        HorizontalDivider(color = BorderSubtle.copy(alpha = 0.6f))
                        AlertToggleRow(
                            title = "Inicio de partido",
                            subtitle = "Aviso cuando el encuentro pasa a EN VIVO",
                            checked = prefs.notifyKickoff,
                            enabled = prefs.notificationsEnabled,
                            onCheckedChange = onSetNotifyKickoff,
                            testTag = "switch_alerts_kickoff"
                        )
                        HorizontalDivider(color = BorderSubtle.copy(alpha = 0.6f))
                        AlertToggleRow(
                            title = "Goles al instante",
                            subtitle = "Alerta cada vez que cambia el marcador",
                            checked = prefs.notifyGoals,
                            enabled = prefs.notificationsEnabled,
                            onCheckedChange = onSetNotifyGoals,
                            testTag = "switch_alerts_goals"
                        )
                        HorizontalDivider(color = BorderSubtle.copy(alpha = 0.6f))
                        AlertToggleRow(
                            title = "Tarjetas rojas",
                            subtitle = "Notificar si ocurre una expulsión en el partido",
                            checked = prefs.notifyRedCards,
                            enabled = prefs.notificationsEnabled,
                            onCheckedChange = onSetNotifyRedCards,
                            testTag = "switch_alerts_redcards"
                        )
                        HorizontalDivider(color = BorderSubtle.copy(alpha = 0.6f))
                        AlertToggleRow(
                            title = "Presión y Ritmo en Vivo",
                            subtitle = "Avisa si un equipo domina (>62% pos. y ≥4 tiros al arco) sin ir ganando o hay 0-0/1-0 con ritmo alto de córners y remates",
                            checked = prefs.notifyLivePressure,
                            enabled = prefs.notificationsEnabled,
                            onCheckedChange = onSetNotifyLivePressure,
                            testTag = "switch_alerts_pressure"
                        )
                        HorizontalDivider(color = BorderSubtle.copy(alpha = 0.6f))
                        AlertToggleRow(
                            title = "Escáner de presión en todos los partidos",
                            subtitle = "Actívalo para detectar oportunidades en vivo incluso fuera de tus favoritos",
                            checked = prefs.pressureScopeAllLive,
                            enabled = prefs.notificationsEnabled && prefs.notifyLivePressure,
                            onCheckedChange = onSetPressureScopeAllLive,
                            testTag = "switch_alerts_pressure_all"
                        )
                        HorizontalDivider(color = BorderSubtle.copy(alpha = 0.6f))
                        AlertToggleRow(
                            title = "Monitor instantáneo en 2° plano",
                            subtitle = "Mantiene sincronización cada 40s para avisar goles, touchdowns, medio tiempo y final con la app cerrada",
                            checked = prefs.backgroundInstantAlerts,
                            enabled = prefs.notificationsEnabled,
                            onCheckedChange = { want ->
                                if (want && !permissionGranted && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                    permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                } else {
                                    onSetBackgroundInstantAlerts(want)
                                }
                            },
                            testTag = "switch_alerts_background"
                        )
                        HorizontalDivider(color = BorderSubtle.copy(alpha = 0.6f))
                        AlertToggleRow(
                            title = "📌 Marcador Fijo automático (⭐ Favoritos)",
                            subtitle = "Fija un marcador oscuro en vivo (actualizado cada 12s) al iniciar un partido de tus equipos favoritos y se cierra 3 min después del final",
                            checked = prefs.autoPinFavoriteLiveBar,
                            enabled = prefs.notificationsEnabled,
                            onCheckedChange = { want ->
                                if (want && !permissionGranted && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                    permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                } else {
                                    onSetAutoPinFavoriteLiveBar(want)
                                }
                            },
                            testTag = "switch_auto_pin_favorite_live_bar"
                        )

                        if (permissionGranted && prefs.notificationsEnabled) {
                            Spacer(Modifier.height(10.dp))
                            OutlinedButton(
                                onClick = onSendTestAlert,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("test_notification_btn")
                            ) {
                                Text("Enviar Notificación de Prueba")
                            }
                        }
                    }
                }
            }

            // Favorite Leagues
            item(key = "alerts_favorite_leagues", contentType = "alerts_favorite_leagues") {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = CarbonSurface,
                    border = BorderStroke(1.dp, TacticalCyan.copy(alpha = 0.50f))
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = "Ligas Favoritas",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "Toca para priorizar torneos en tu lista de partidos y recibir alertas",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(10.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            LeagueCategory.entries.forEach { category ->
                                val catSelected = selectedCategory == category
                                FilterChip(
                                    selected = catSelected,
                                    onClick = { selectedCategory = category },
                                    label = { Text(category.label) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = TacticalCyan.copy(alpha = 0.2f),
                                        selectedLabelColor = TacticalCyan,
                                        containerColor = CarbonElevated,
                                        labelColor = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                )
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            SupportedLeagues.byCategory(selectedCategory).forEach { league ->
                                val selected = league.slug in prefs.favoriteLeagueSlugs
                                FilterChip(
                                    selected = selected,
                                    onClick = { onToggleLeague(league.slug) },
                                    label = { Text(league.shortName) },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Default.Star,
                                            contentDescription = null,
                                            tint = if (selected) AmberGold else MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = TurfEmeraldContainer,
                                        selectedLabelColor = TurfEmerald,
                                        containerColor = CarbonElevated,
                                        labelColor = MaterialTheme.colorScheme.onSurfaceVariant
                                    ),
                                    modifier = Modifier.testTag("fav_league_${league.slug}")
                                )
                            }
                        }
                    }
                }
            }

            // Favorite Teams
            item(key = "alerts_favorite_teams", contentType = "alerts_favorite_teams") {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = CarbonSurface,
                    border = BorderStroke(1.dp, cyberPitchBorderBrush(0.50f))
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = "Equipos Seguidos (${prefs.favoriteTeamsMeta.size})",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                        )
                        Spacer(Modifier.height(4.dp))
                        if (prefs.favoriteTeamsMeta.isEmpty()) {
                            Text(
                                text = "Aún no tienes clubes guardados. Toca la estrella ★ en la tabla de posiciones o dentro del detalle de cualquier partido para seguir a un equipo.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            Spacer(Modifier.height(8.dp))
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                prefs.favoriteTeamsMeta.forEach { team ->
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = CarbonElevated,
                                        border = BorderStroke(0.75.dp, BorderSubtle)
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 12.dp, vertical = 8.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                modifier = Modifier.weight(1f)
                                            ) {
                                                TeamCrest(
                                                    logoUrl = team.logoUrl,
                                                    abbreviation = team.shortName.take(3),
                                                    size = 28.dp,
                                                    accentColor = AmberGold
                                                )
                                                Spacer(Modifier.width(10.dp))
                                                Text(
                                                    text = team.name.ifBlank { team.shortName },
                                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold)
                                                )
                                            }
                                            IconButton(
                                                onClick = { onToggleTeam(team) },
                                                modifier = Modifier.minimumInteractiveComponentSize()
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.DeleteOutline,
                                                    contentDescription = "Quitar de favoritos",
                                                    tint = LiveCrimson
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // App Auto-Update (GitHub Releases)
            item(key = "alerts_github_updater", contentType = "alerts_github_updater") {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = CarbonSurface,
                    border = BorderStroke(1.dp, TacticalCyan.copy(alpha = 0.55f))
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.SystemUpdate,
                                contentDescription = null,
                                tint = TurfEmerald,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "Actualizaciones (GitHub Releases)",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                            )
                        }
                        Spacer(Modifier.height(4.dp))
                        val downloadedSuffix = if (appUpdateState.lastDownloadedTag.isNotBlank()) {
                            " • Última descargada: ${appUpdateState.lastDownloadedTag}"
                        } else ""
                        Text(
                            text = "Versión instalada: v${appUpdateState.installedVersion}$downloadedSuffix",
                            style = MaterialTheme.typography.bodySmall,
                            color = TacticalCyan
                        )
                        Spacer(Modifier.height(10.dp))
                        OutlinedTextField(
                            value = repoInput,
                            onValueChange = { repoInput = it },
                            label = { Text("Endpoint GitHub Releases") },
                            placeholder = { Text("https://github.com/neka160925-code/GOL") },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = CarbonElevated,
                                unfocusedContainerColor = CarbonElevated,
                                focusedBorderColor = TurfEmerald,
                                unfocusedBorderColor = BorderSubtle
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("github_repo_input")
                        )
                        if (appUpdateState.statusMessage.isNotBlank()) {
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = appUpdateState.statusMessage,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(Modifier.height(10.dp))
                        Button(
                            onClick = {
                                val trimmed = repoInput.trim()
                                if (trimmed != appUpdateState.configuredRepo) {
                                    onSaveGithubRepoAndCheck(trimmed)
                                } else {
                                    onCheckUpdateNow()
                                }
                            },
                            enabled = !appUpdateState.isChecking,
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = TurfEmerald,
                                contentColor = PitchObsidian
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("check_github_update_btn")
                        ) {
                            if (appUpdateState.isChecking) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    color = PitchObsidian,
                                    strokeWidth = 2.dp
                                )
                                Spacer(Modifier.width(8.dp))
                                Text("Verificando...", fontWeight = FontWeight.Bold)
                            } else {
                                Icon(
                                    imageVector = Icons.Default.Refresh,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text("Buscar actualizaciones", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }

            item(key = "alerts_bottom_spacer", contentType = "bottom_spacer") { Spacer(Modifier.height(16.dp)) }
        }
    }
}

@Composable
private fun AlertToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    enabled: Boolean = true,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(
            checked = checked,
            enabled = enabled,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = PitchObsidian,
                checkedTrackColor = TurfEmerald,
                uncheckedTrackColor = CarbonElevated
            ),
            modifier = Modifier.testTag(testTag)
        )
    }
}
