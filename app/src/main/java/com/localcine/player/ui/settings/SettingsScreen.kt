package com.localcine.player.ui.settings

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BlurOn
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Contrast
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.localcine.player.domain.model.ApiRenewalAlert
import com.localcine.player.domain.model.GlassIntensity
import com.localcine.player.domain.model.SubtitleSource
import com.localcine.player.domain.model.ThemeMode
import com.localcine.player.ui.components.FrostedGlassCard
import com.localcine.player.ui.components.FrostedGlassPill
import com.localcine.player.ui.components.MyShelfBrandIcon
import com.localcine.player.ui.components.MyShelfMotion
import com.localcine.player.ui.components.PrimaryGlassButton
import com.localcine.player.ui.components.pressScaleClickable
import com.localcine.player.ui.theme.LocalMyShelfGlass
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val s = state.settings
    val glass = LocalMyShelfGlass.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var renewingAlert by remember { mutableStateOf<ApiRenewalAlert?>(null) }
    var showFoldersDialog by remember { mutableStateOf(false) }
    var showLanguageDialog by remember { mutableStateOf(false) }
    var showTraktDialog by remember { mutableStateOf(false) }

    val folderPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { treeUri ->
        if (treeUri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    treeUri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
            viewModel.addLocalFolder(treeUri)
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 112.dp),
        verticalArrangement = Arrangement.spacedBy(22.dp)
    ) {
        // Header: Rounded-Square MyShelf logo + "Settings" + "100% Local" pill
        item(key = "header") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Settings",
                    style = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onBackground
                )

                FrostedGlassPill {
                    Text(
                        text = "100% Local",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }

        // Conditional API Renewal Alert Card — shown ONLY when a service actually fails!
        state.apiAlerts.firstOrNull()?.let { alert ->
            item(key = "api_renewal_alert") {
                FrostedGlassCard(
                    shape = RoundedCornerShape(18.dp),
                    containerColor = glass.warningContainer,
                    borderColor = glass.warning.copy(alpha = 0.55f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Warning,
                                contentDescription = null,
                                tint = glass.warning,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = "API Renewal Alert",
                                style = MaterialTheme.typography.titleMedium,
                                color = glass.onWarningContainer
                            )
                        }
                        Text(
                            text = alert.message,
                            style = MaterialTheme.typography.bodyMedium,
                            color = glass.onWarningContainer.copy(alpha = 0.9f)
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(glass.warning)
                                    .pressScaleClickable { renewingAlert = alert }
                                    .padding(horizontal = 16.dp, vertical = 8.dp)
                            ) {
                                Text(
                                    text = "Update API Key",
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = glass.onWarning
                                )
                            }
                            TextButton(onClick = { viewModel.dismissApiAlert(alert.service) }) {
                                Text("Dismiss", color = glass.onWarningContainer)
                            }
                        }
                    }
                }
            }
        }

        // Group 1: Local Library & Scanning
        item(key = "group_library") {
            SettingsGroup(title = "Local Library & Scanning") {
                SettingsRowItem(
                    icon = Icons.Default.Folder,
                    title = "Local Folders",
                    subtitle = "${s.localFolderUris.size} custom • Phone & SD Card",
                    onClick = { showFoldersDialog = true },
                    trailing = {
                        Icon(
                            imageVector = Icons.Default.ChevronRight,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                )
                HorizontalDivider(color = glass.glassBorder, thickness = 0.7.dp)
                SettingsRowItem(
                    icon = Icons.Default.Sync,
                    title = "Auto-Scan on Launch",
                    subtitle = "Index new local videos in background",
                    trailing = {
                        Switch(
                            checked = s.autoScanOnLaunch,
                            onCheckedChange = viewModel::setAutoScanOnLaunch
                        )
                    }
                )
                HorizontalDivider(color = glass.glassBorder, thickness = 0.7.dp)
                SettingsRowItem(
                    icon = Icons.Default.Folder,
                    title = "Scan Selected Folders Only",
                    subtitle = "Skip full-device scan when folders are picked",
                    trailing = {
                        Switch(
                            checked = s.scanSelectedFoldersOnly,
                            onCheckedChange = viewModel::setScanSelectedFoldersOnly
                        )
                    }
                )
            }
        }

        // Group 2: Subtitles & AI Sync
        item(key = "group_subtitles") {
            val langDisplay = s.subtitleLanguagePriority.joinToString(", ") {
                when (it.lowercase()) {
                    "ar" -> "Arabic"
                    "en" -> "English"
                    "fr" -> "French"
                    "es" -> "Spanish"
                    else -> it.uppercase()
                }
            }
            SettingsGroup(title = "Subtitles & AI Sync") {
                SettingsRowItem(
                    icon = Icons.Default.Subtitles,
                    title = "Preferred Language",
                    subtitle = "$langDisplay (${s.enabledSubtitleProviders.size} sources)",
                    onClick = { showLanguageDialog = true },
                    trailing = {
                        Icon(
                            imageVector = Icons.Default.ChevronRight,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                )
                HorizontalDivider(color = glass.glassBorder, thickness = 0.7.dp)
                SettingsRowItem(
                    icon = Icons.Default.GraphicEq,
                    title = "On-Device AI Auto-Sync",
                    subtitle = "Match audio track automatically",
                    trailing = {
                        Switch(
                            checked = s.autoSyncIfOutOfSync,
                            onCheckedChange = viewModel::setAutoSyncOnPlay
                        )
                    }
                )
            }
        }

        // Group 3: Trakt & Playback
        item(key = "group_trakt") {
            val traktSub = if (state.traktAuth.isConnected) {
                "Connected${state.traktAuth.username?.let { " as @$it" } ?: ""} • Scrobble local plays"
            } else {
                "Connect account to scrobble local plays"
            }
            SettingsGroup(title = "Trakt & Playback") {
                SettingsRowItem(
                    icon = Icons.Default.CheckCircle,
                    title = "Trakt",
                    subtitle = traktSub,
                    onClick = { showTraktDialog = true },
                    trailing = {
                        Icon(
                            imageVector = Icons.Default.ChevronRight,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                )
                HorizontalDivider(color = glass.glassBorder, thickness = 0.7.dp)
                SettingsRowItem(
                    icon = Icons.Default.FastForward,
                    title = "Skip Intro / Credits",
                    subtitle = "Show frosted skip pill during playback",
                    trailing = {
                        Switch(
                            checked = s.skipButtonsEnabled,
                            onCheckedChange = {
                                viewModel.updateSkipBehavior(it, s.autoSkipEnabled, s.autoPlayNextEpisodeAfterCredits)
                            }
                        )
                    }
                )
            }
        }

        // Group 4: Appearance
        item(key = "group_appearance") {
            SettingsGroup(title = "Appearance") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Contrast,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = "Theme Mode",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surfaceContainerLow)
                            .border(1.dp, glass.glassBorder, CircleShape)
                            .padding(4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        ThemeMode.entries.forEach { mode ->
                            val selected = mode == s.themeMode
                            val bg by animateColorAsState(
                                targetValue = if (selected) MaterialTheme.colorScheme.onSurface else Color.Transparent,
                                animationSpec = tween(MyShelfMotion.STATE_CHANGE_MS),
                                label = "theme_bg"
                            )
                            val fg by animateColorAsState(
                                targetValue = if (selected) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.onSurfaceVariant,
                                animationSpec = tween(MyShelfMotion.STATE_CHANGE_MS),
                                label = "theme_fg"
                            )
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(CircleShape)
                                    .background(bg)
                                    .pressScaleClickable {
                                        viewModel.updateThemeAndGlass(mode, s.glassIntensity)
                                    }
                                    .padding(vertical = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = mode.label,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = fg
                                )
                            }
                        }
                    }
                }

                HorizontalDivider(color = glass.glassBorder, thickness = 0.7.dp)

                SettingsRowItem(
                    icon = Icons.Default.BlurOn,
                    title = "Glass Intensity",
                    subtitle = s.glassIntensity.label,
                    onClick = {
                        val next = if (s.glassIntensity == GlassIntensity.FROSTED) {
                            GlassIntensity.CLEAR
                        } else {
                            GlassIntensity.FROSTED
                        }
                        viewModel.updateThemeAndGlass(s.themeMode, next)
                    },
                    trailing = {
                        FrostedGlassPill(contentPadding = PaddingValues(horizontal = 12.dp, vertical = 5.dp)) {
                            Text(
                                text = s.glassIntensity.label,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                )
            }
        }
    }

    // Failure-Only API Key Renewal Dialog
    renewingAlert?.let { alert ->
        var primaryInput by remember(alert.service) { mutableStateOf("") }
        var secondaryInput by remember(alert.service) { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { renewingAlert = null },
            title = { Text("Update ${alert.service.displayName} Key") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = alert.message,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = primaryInput,
                        onValueChange = { primaryInput = it },
                        label = { Text(alert.service.keyLabel) },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    alert.service.secondaryLabel?.let { secLabel ->
                        OutlinedTextField(
                            value = secondaryInput,
                            onValueChange = { secondaryInput = it },
                            label = { Text(secLabel) },
                            visualTransformation = PasswordVisualTransformation(),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (primaryInput.isNotBlank()) {
                            viewModel.renewApiKey(alert.service, primaryInput, secondaryInput)
                            renewingAlert = null
                        }
                    }
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { renewingAlert = null }) { Text("Cancel") }
            }
        )
    }

    // Local Folders Dialog
    if (showFoldersDialog) {
        AlertDialog(
            onDismissRequest = { showFoldersDialog = false },
            title = { Text("Local Folders") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "MyShelf scans device storage via MediaStore plus any local folders you pick below.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    s.localFolderUris.forEach { uri ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = android.net.Uri.decode(uri).substringAfterLast(':').ifBlank { uri },
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(onClick = { viewModel.removeLocalFolder(uri) }) {
                                Icon(Icons.Default.Delete, contentDescription = "Remove")
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { folderPicker.launch(null) }) { Text("Add Folder") }
            },
            dismissButton = {
                TextButton(onClick = { showFoldersDialog = false }) { Text("Done") }
            }
        )
    }

    // Preferred Language & Subtitle Providers Dialog
    if (showLanguageDialog) {
        AlertDialog(
            onDismissRequest = { showLanguageDialog = false },
            title = { Text("Subtitle Preferences") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("Arabic First" to listOf("ar", "en"), "English First" to listOf("en", "ar")).forEach { (label, langs) ->
                            val selected = s.subtitleLanguagePriority.firstOrNull() == langs.first()
                            FrostedGlassPill(
                                containerColor = if (selected) MaterialTheme.colorScheme.onSurface else null,
                                onClick = { viewModel.updateSubtitleLanguagePriority(langs) }
                            ) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (selected) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                    listOf(
                        SubtitleSource.OPENSUBTITLES,
                        SubtitleSource.SUBDL,
                        SubtitleSource.PODNAPISI,
                        SubtitleSource.YIFY
                    ).forEach { source ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(source.displayName, style = MaterialTheme.typography.bodyMedium)
                            Switch(
                                checked = source in s.enabledSubtitleProviders,
                                onCheckedChange = { viewModel.toggleSubtitleProvider(source, it) }
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showLanguageDialog = false }) { Text("Done") }
            }
        )
    }

    // Trakt Account Dialog
    if (showTraktDialog) {
        AlertDialog(
            onDismissRequest = { showTraktDialog = false },
            title = { Text("Trakt.tv") },
            text = {
                Text(
                    text = if (state.traktAuth.isConnected) {
                        "Connected${state.traktAuth.username?.let { " as @$it" } ?: ""}. ${state.pendingTraktQueueCount} offline plays queued."
                    } else {
                        "Connect your Trakt.tv account to automatically scrobble local plays and mark watched episodes."
                    }
                )
            },
            confirmButton = {
                if (!state.traktAuth.isConnected) {
                    TextButton(
                        onClick = {
                            showTraktDialog = false
                            scope.launch {
                                viewModel.buildTraktAuthorizeUrl().onSuccess { url ->
                                    context.startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse(url)))
                                }
                            }
                        }
                    ) { Text("Connect Trakt") }
                } else {
                    TextButton(
                        onClick = {
                            viewModel.syncPendingTraktQueue()
                            showTraktDialog = false
                        }
                    ) { Text("Sync Now") }
                }
            },
            dismissButton = {
                if (state.traktAuth.isConnected) {
                    TextButton(
                        onClick = {
                            viewModel.disconnectTrakt()
                            showTraktDialog = false
                        }
                    ) { Text("Disconnect") }
                } else {
                    TextButton(onClick = { showTraktDialog = false }) { Text("Cancel") }
                }
            }
        )
    }
}

@Composable
private fun SettingsGroup(
    title: String,
    content: @Composable () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 4.dp)
        )
        FrostedGlassCard(modifier = Modifier.fillMaxWidth()) {
            Column { content() }
        }
    }
}

@Composable
private fun SettingsRowItem(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: (() -> Unit)? = null,
    trailing: @Composable () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .let { if (onClick != null) it.pressScaleClickable(pressedScale = 0.98f, onClick = onClick) else it }
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.size(20.dp)
        )
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        trailing()
    }
}
