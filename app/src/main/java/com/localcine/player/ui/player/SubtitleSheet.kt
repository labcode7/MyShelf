package com.localcine.player.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.localcine.player.domain.model.AiSyncState
import com.localcine.player.domain.model.LocalSubtitleTrack
import com.localcine.player.domain.model.SubtitleCandidate
import com.localcine.player.domain.model.SubtitleStyleConfig
import com.localcine.player.ui.components.FrostedGlassCard
import com.localcine.player.ui.components.FrostedGlassPill
import com.localcine.player.ui.components.FrostedIconButton
import com.localcine.player.ui.components.PrimaryGlassButton
import com.localcine.player.ui.components.pressScaleClickable
import com.localcine.player.ui.theme.LocalMyShelfGlass
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SubtitleSheet(
    localSubtitles: List<LocalSubtitleTrack>,
    onlineCandidates: List<SubtitleCandidate>,
    isSearchingOnline: Boolean,
    searchError: String?,
    aiSyncState: AiSyncState,
    autoSyncIfOutOfSync: Boolean,
    styleConfig: SubtitleStyleConfig,
    onDismiss: () -> Unit,
    onSelectTrack: (Long?) -> Unit,
    onAdjustOffset: (Long, Long, Boolean) -> Unit,
    onRunAiSync: (Long) -> Unit,
    onRevertAiSync: (Long) -> Unit,
    onToggleAutoSync: (Boolean) -> Unit,
    onSearchOnline: () -> Unit,
    onDownloadCandidate: (SubtitleCandidate) -> Unit,
    onUpdateStyle: (Float, Float) -> Unit,
    onUpdateEditOptions: (Float, Boolean, Long) -> Unit = { _, _, _ -> }
) {
    val activeTrack = localSubtitles.firstOrNull { it.isActive }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val glass = LocalMyShelfGlass.current
    var showTrackPicker by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        if (onlineCandidates.isEmpty() && !isSearchingOnline) {
            onSearchOnline()
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.94f),
        dragHandle = {
            Box(
                modifier = Modifier
                    .padding(top = 12.dp, bottom = 6.dp)
                    .width(40.dp)
                    .height(4.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.28f))
            )
        }
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 620.dp),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 6.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            // Header
            item(key = "header") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Subtitles & AI Sync",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    FrostedIconButton(onClick = onDismiss) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Close sheet",
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            // 1. Active Track Selector
            item(key = "active_track") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Active Track",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FrostedGlassCard(
                        shape = RoundedCornerShape(16.dp),
                        borderColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.24f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .pressScaleClickable(pressedScale = 0.98f) {
                                showTrackPicker = !showTrackPicker
                            }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.CheckCircle,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.size(20.dp)
                                )
                                Column {
                                    Text(
                                        text = activeTrack?.label ?: "Off (No Subtitles)",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = if (activeTrack != null) {
                                            "Local .${activeTrack.format} • ${if (activeTrack.isAiSynced) "AI Synced" else activeTrack.source.displayName}"
                                        } else {
                                            "Tap to choose a local track"
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.onSurface)
                                    .padding(horizontal = 10.dp, vertical = 4.dp)
                            ) {
                                Text(
                                    text = if (activeTrack != null) "Active" else "Off",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.surface
                                )
                            }
                        }
                    }

                    if (showTrackPicker) {
                        FrostedGlassCard(
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .pressScaleClickable {
                                            onSelectTrack(null)
                                            showTrackPicker = false
                                        }
                                        .padding(horizontal = 14.dp, vertical = 12.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text("Off (No Subtitles)", style = MaterialTheme.typography.bodyMedium)
                                    if (activeTrack == null) {
                                        Icon(Icons.Default.CheckCircle, null, modifier = Modifier.size(18.dp))
                                    }
                                }
                                localSubtitles.forEach { track ->
                                    HorizontalDivider(color = glass.glassBorder, thickness = 0.6.dp)
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .pressScaleClickable {
                                                onSelectTrack(track.id)
                                                showTrackPicker = false
                                            }
                                            .padding(horizontal = 14.dp, vertical = 12.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = track.label,
                                            style = MaterialTheme.typography.bodyMedium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                        if (track.isActive) {
                                            Icon(Icons.Default.CheckCircle, null, modifier = Modifier.size(18.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 2. AI Auto-Sync & Fine Timing Offset Card
            item(key = "ai_sync_card") {
                val offsetSec = (activeTrack?.offsetMs ?: 0L) / 1000.0
                val offsetFormatted = String.format(Locale.US, "%+.1fs", offsetSec)
                val statusText = when (aiSyncState) {
                    is AiSyncState.Running -> aiSyncState.stage
                    is AiSyncState.Success -> aiSyncState.result.summary
                    is AiSyncState.Error -> aiSyncState.message
                    AiSyncState.Idle -> when {
                        activeTrack == null -> "Select a subtitle track to enable AI Sync"
                        activeTrack.isAiSynced -> "Aligned to local audio"
                        activeTrack.offsetMs != 0L -> "Manual offset $offsetFormatted"
                        else -> "Align cues to spoken local audio"
                    }
                }

                FrostedGlassCard(
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Text(
                                    text = "AI Audio Sync",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = statusText,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            Spacer(modifier = Modifier.width(10.dp))

                            PrimaryGlassButton(
                                onClick = { activeTrack?.let { onRunAiSync(it.id) } },
                                enabled = activeTrack != null && aiSyncState !is AiSyncState.Running,
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 9.dp)
                            ) {
                                if (aiSyncState is AiSyncState.Running) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(14.dp),
                                        strokeWidth = 2.dp,
                                        color = MaterialTheme.colorScheme.surface
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Default.AutoFixHigh,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.surface,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                                Text(
                                    text = "AI Auto-Sync",
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.surface
                                )
                            }
                        }

                        HorizontalDivider(color = glass.glassBorder, thickness = 0.8.dp)

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                FrostedGlassPill(
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                    onClick = { activeTrack?.let { onAdjustOffset(it.id, -100L, false) } }
                                ) {
                                    Text(
                                        text = "-0.1s",
                                        style = MaterialTheme.typography.labelMedium.copy(fontFamily = FontFamily.Monospace),
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                                Text(
                                    text = offsetFormatted,
                                    style = MaterialTheme.typography.labelLarge.copy(fontFamily = FontFamily.Monospace),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.padding(horizontal = 4.dp)
                                )
                                FrostedGlassPill(
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                    onClick = { activeTrack?.let { onAdjustOffset(it.id, 100L, false) } }
                                ) {
                                    Text(
                                        text = "+0.1s",
                                        style = MaterialTheme.typography.labelMedium.copy(fontFamily = FontFamily.Monospace),
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                modifier = Modifier.pressScaleClickable {
                                    if (activeTrack != null) {
                                        if (activeTrack.isAiSynced && activeTrack.originalBackupPath != null) {
                                            onRevertAiSync(activeTrack.id)
                                        } else {
                                            onAdjustOffset(activeTrack.id, 0L, true)
                                        }
                                    }
                                }
                            ) {
                                Icon(
                                    imageVector = Icons.Default.History,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(15.dp)
                                )
                                Text(
                                    text = "Revert Original",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            // 3. Multi-Source Search Results
            item(key = "search_header") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Multi-Source Search",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.pressScaleClickable(enabled = !isSearchingOnline, onClick = onSearchOnline)
                    ) {
                        if (isSearchingOnline) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(13.dp),
                                strokeWidth = 1.8.dp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Default.Search,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                        Text(
                            text = if (isSearchingOnline) "Searching…" else "4 Sources",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            if (onlineCandidates.isNotEmpty()) {
                item(key = "candidates_card") {
                    FrostedGlassCard(
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column {
                            onlineCandidates.take(10).forEachIndexed { idx, candidate ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 12.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(5.dp)
                                    ) {
                                        Text(
                                            text = candidate.releaseName,
                                            style = MaterialTheme.typography.labelLarge,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .clip(CircleShape)
                                                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                                    .border(1.dp, glass.glassBorder, CircleShape)
                                                    .padding(horizontal = 8.dp, vertical = 2.dp)
                                            ) {
                                                Text(
                                                    text = candidate.source.displayName,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurface
                                                )
                                            }
                                            Text(
                                                text = buildString {
                                                    append(candidate.languageLabel)
                                                    if (candidate.isHashMatched) append(" • Hash Match")
                                                },
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                    Spacer(modifier = Modifier.width(8.dp))
                                    FrostedIconButton(
                                        size = 36.dp,
                                        onClick = { onDownloadCandidate(candidate) }
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Download,
                                            contentDescription = "Download subtitle",
                                            tint = MaterialTheme.colorScheme.onSurface,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                                if (idx < onlineCandidates.take(10).lastIndex) {
                                    HorizontalDivider(color = glass.glassBorder, thickness = 0.7.dp)
                                }
                            }
                        }
                    }
                }
            } else if (!searchError.isNullOrBlank()) {
                item(key = "search_err") {
                    Text(
                        text = searchError,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // 4. Text Size & Subtitle Edit Controls (High-Contrast Stitch Fidelity)
            item(key = "text_size") {
                val pillBorder = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.24f)
                val pillBg = MaterialTheme.colorScheme.surfaceContainerHigh
                FrostedGlassCard(
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Text Size",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                listOf("Small" to 16f, "Medium" to 20f, "Large" to 26f).forEach { (label, sp) ->
                                    val selected = kotlin.math.abs(styleConfig.fontSizeSp - sp) < 2.5f
                                    FrostedGlassPill(
                                        containerColor = if (selected) MaterialTheme.colorScheme.onSurface else pillBg,
                                        borderColor = pillBorder,
                                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 7.dp),
                                        onClick = { onUpdateStyle(sp, styleConfig.backgroundOpacity) }
                                    ) {
                                        Text(
                                            text = label,
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                            color = if (selected) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Position",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                FrostedGlassPill(
                                    containerColor = pillBg,
                                    borderColor = pillBorder,
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 7.dp),
                                    onClick = {
                                        onUpdateEditOptions(
                                            (styleConfig.bottomPaddingFraction - 0.025f).coerceIn(0.02f, 0.28f),
                                            styleConfig.showBackgroundBox,
                                            styleConfig.textColorHex
                                        )
                                    }
                                ) { Text("Down", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold), color = MaterialTheme.colorScheme.onSurface) }
                                FrostedGlassPill(
                                    containerColor = pillBg,
                                    borderColor = pillBorder,
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 7.dp),
                                    onClick = {
                                        onUpdateEditOptions(
                                            0.08f,
                                            styleConfig.showBackgroundBox,
                                            styleConfig.textColorHex
                                        )
                                    }
                                ) { Text("Reset", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold), color = MaterialTheme.colorScheme.onSurface) }
                                FrostedGlassPill(
                                    containerColor = pillBg,
                                    borderColor = pillBorder,
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 7.dp),
                                    onClick = {
                                        onUpdateEditOptions(
                                            (styleConfig.bottomPaddingFraction + 0.025f).coerceIn(0.02f, 0.28f),
                                            styleConfig.showBackgroundBox,
                                            styleConfig.textColorHex
                                        )
                                    }
                                ) { Text("Up", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold), color = MaterialTheme.colorScheme.onSurface) }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Background Box",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            FrostedGlassPill(
                                containerColor = if (styleConfig.showBackgroundBox) MaterialTheme.colorScheme.onSurface else pillBg,
                                borderColor = pillBorder,
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 7.dp),
                                onClick = {
                                    onUpdateEditOptions(
                                        styleConfig.bottomPaddingFraction,
                                        !styleConfig.showBackgroundBox,
                                        styleConfig.textColorHex
                                    )
                                }
                            ) {
                                Text(
                                    text = if (styleConfig.showBackgroundBox) "Dark Box On" else "Box Off",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = if (styleConfig.showBackgroundBox) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Text Color",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                listOf(
                                    Triple("White", 0xFFFFFFFFL, Color(0xFFFFFFFF)),
                                    Triple("Yellow", 0xFFFFD60AL, Color(0xFFFFD60A)),
                                    Triple("Cyan", 0xFF64D2FFL, Color(0xFF64D2FF))
                                ).forEach { (label, hex, dotColor) ->
                                    val selected = styleConfig.textColorHex == hex
                                    FrostedGlassPill(
                                        containerColor = if (selected) MaterialTheme.colorScheme.onSurface else pillBg,
                                        borderColor = pillBorder,
                                        contentPadding = PaddingValues(horizontal = 11.dp, vertical = 7.dp),
                                        onClick = {
                                            onUpdateEditOptions(
                                                styleConfig.bottomPaddingFraction,
                                                styleConfig.showBackgroundBox,
                                                hex
                                            )
                                        }
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(10.dp)
                                                .clip(CircleShape)
                                                .background(dotColor)
                                                .border(0.8.dp, Color.Black.copy(alpha = 0.35f), CircleShape)
                                        )
                                        Text(
                                            text = label,
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                            color = if (selected) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.onSurface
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
}
