package com.localcine.player.ui.player

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BrightnessHigh
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PauseCircle
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.ScreenLockLandscape
import androidx.compose.material.icons.filled.ScreenLockPortrait
import androidx.compose.material.icons.filled.ScreenRotation
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.localcine.player.domain.model.SkipSegment
import com.localcine.player.ui.components.MyShelfMotion
import com.localcine.player.ui.components.pressScaleClickable
import java.util.Locale

private val PlayerGlassBg = Color(0xFF1C1C1E).copy(alpha = 0.78f)
private val PlayerGlassElevated = Color(0xFF2C2C2E).copy(alpha = 0.84f)
private val PlayerGlassBorder = Color.White.copy(alpha = 0.16f)

@Composable
fun PlayerTopHeader(
    title: String,
    subtitleLine: String,
    orientationLocked: Boolean,
    isLandscape: Boolean,
    onBack: () -> Unit,
    onToggleOrientationLock: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.weight(1f)
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(PlayerGlassBg)
                    .border(1.dp, PlayerGlassBorder, CircleShape)
                    .pressScaleClickable(pressedScale = 0.92f, onClick = onBack),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Exit player",
                    tint = Color.White,
                    modifier = Modifier.size(20.dp)
                )
            }

            Column(modifier = Modifier.weight(1f)) {
                if (subtitleLine.isNotBlank()) {
                    Text(
                        text = subtitleLine.uppercase(Locale.US),
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.72f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Spacer(modifier = Modifier.width(10.dp))

        // Dedicated Orientation Lock Toggle (Locked / Auto) — NO 16:9 badge
        val lockBg = if (orientationLocked) Color.White.copy(alpha = 0.92f) else PlayerGlassBg
        val lockFg = if (orientationLocked) Color(0xFF0A0A0A) else Color.White
        val lockIcon = when {
            !orientationLocked -> Icons.Default.ScreenRotation
            isLandscape -> Icons.Default.ScreenLockLandscape
            else -> Icons.Default.ScreenLockPortrait
        }

        Row(
            modifier = Modifier
                .clip(CircleShape)
                .background(lockBg)
                .border(1.dp, Color.White.copy(alpha = if (orientationLocked) 0.4f else 0.16f), CircleShape)
                .pressScaleClickable(onClick = onToggleOrientationLock)
                .padding(horizontal = 12.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = lockIcon,
                contentDescription = "Lock screen orientation",
                tint = lockFg,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = if (orientationLocked) "Locked" else "Auto",
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                color = lockFg
            )
        }
    }
}

@Composable
fun PlayerCenterTransport(
    isPlaying: Boolean,
    isLandscape: Boolean,
    onRewind: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onForward: () -> Unit,
    modifier: Modifier = Modifier
) {
    val sideSize = if (isLandscape) 48.dp else 44.dp
    val mainSize = if (isLandscape) 64.dp else 56.dp
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(if (isLandscape) 36.dp else 28.dp)
    ) {
        Box(
            modifier = Modifier
                .size(sideSize)
                .clip(CircleShape)
                .background(PlayerGlassBg)
                .border(1.dp, PlayerGlassBorder, CircleShape)
                .pressScaleClickable(pressedScale = 0.9f, onClick = onRewind),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Default.Replay10, contentDescription = "Rewind 10s", tint = Color.White, modifier = Modifier.size(26.dp))
        }

        Box(
            modifier = Modifier
                .size(mainSize)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.92f))
                .border(1.dp, Color.White.copy(alpha = 0.4f), CircleShape)
                .pressScaleClickable(pressedScale = 0.92f, onClick = onTogglePlayPause),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                contentDescription = if (isPlaying) "Pause" else "Play",
                tint = Color(0xFF0A0A0A),
                modifier = Modifier.size(32.dp)
            )
        }

        Box(
            modifier = Modifier
                .size(sideSize)
                .clip(CircleShape)
                .background(PlayerGlassBg)
                .border(1.dp, PlayerGlassBorder, CircleShape)
                .pressScaleClickable(pressedScale = 0.9f, onClick = onForward),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Default.Forward10, contentDescription = "Forward 10s", tint = Color.White, modifier = Modifier.size(26.dp))
        }
    }
}

/**
 * Full-bleed cinematic Pause overlay (NOT boxed inside a small card/frame):
 * Sits seamlessly over the cinema scene with a smooth dark gradient scrim, bold display title,
 * episode/metadata, and Resume pill while keeping the compact seek/progress bar interactive below.
 */
@Composable
fun CinematicPauseCard(
    title: String,
    subtitleLine: String,
    storageLocation: String,
    backdropUrl: String? = null,
    posterUrl: String? = null,
    overview: String = "",
    positionMs: Long,
    durationMs: Long,
    isLandscape: Boolean,
    onResume: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(modifier = modifier.fillMaxWidth()) {
        if (!backdropUrl.isNullOrBlank()) {
            AsyncImage(
                model = backdropUrl,
                contentDescription = title,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .matchParentSize()
            )
        }
        Box(
            modifier = Modifier
                .matchParentSize()
                .background(
                    Brush.verticalGradient(
                        0.0f to Color.Black.copy(alpha = 0.45f),
                        0.5f to Color.Black.copy(alpha = 0.72f),
                        1.0f to Color.Black.copy(alpha = 0.92f)
                    )
                )
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    horizontal = if (isLandscape) 32.dp else 20.dp,
                    vertical = if (isLandscape) 18.dp else 16.dp
                ),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.Bottom
        ) {
            if (!posterUrl.isNullOrBlank()) {
                val pShape = RoundedCornerShape(12.dp)
                AsyncImage(
                    model = posterUrl,
                    contentDescription = title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .width(if (isLandscape) 72.dp else 64.dp)
                        .aspectRatio(2f / 3f)
                        .clip(pShape)
                        .border(1.dp, Color.White.copy(alpha = 0.2f), pShape)
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = "PAUSED • ${formatPlaybackTime(positionMs)} / ${formatPlaybackTime(durationMs)} • $storageLocation",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.78f),
                    maxLines = 1
                )
                Text(
                    text = title,
                    style = if (isLandscape) MaterialTheme.typography.headlineMedium else MaterialTheme.typography.titleLarge,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (subtitleLine.isNotBlank()) {
                    Text(
                        text = subtitleLine,
                        style = MaterialTheme.typography.labelMedium,
                        color = Color.White.copy(alpha = 0.82f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (overview.isNotBlank()) {
                    Text(
                        text = overview,
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.72f),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.94f))
                        .pressScaleClickable(onClick = onResume)
                        .padding(horizontal = 20.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(Icons.Default.PlayArrow, null, tint = Color(0xFF0A0A0A), modifier = Modifier.size(18.dp))
                    Text(
                        text = "Resume",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = Color(0xFF0A0A0A)
                    )
                }
            }
        }
    }
}

@Composable
fun PlayerBottomControlBar(
    isLandscape: Boolean,
    isPlaying: Boolean,
    positionMs: Long,
    durationMs: Long,
    playbackSpeed: Float,
    showSpeedTray: Boolean,
    activeSkipSegment: SkipSegment?,
    autoSkipRemainingSec: Int?,
    onSeekTo: (Long) -> Unit,
    onToggleSpeedTray: () -> Unit,
    onSelectSpeed: (Float) -> Unit,
    onCycleAspect: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onOpenSubtitles: () -> Unit,
    onSkipClick: () -> Unit,
    onDismissSkip: () -> Unit,
    modifier: Modifier = Modifier
) {
    val safeDuration = durationMs.coerceAtLeast(1L)
    val remainingMs = (durationMs - positionMs).coerceAtLeast(0L)

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Floating Speed Tray & Skip Pill row aligned End
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AnimatedVisibility(
                visible = showSpeedTray,
                enter = MyShelfMotion.sheetEnter(),
                exit = MyShelfMotion.sheetExit()
            ) {
                Row(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(PlayerGlassBg)
                        .border(1.dp, PlayerGlassBorder, CircleShape)
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    listOf(0.5f, 1.0f, 1.25f, 1.5f, 2.0f).forEach { spd ->
                        val selected = kotlin.math.abs(playbackSpeed - spd) < 0.05f
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(if (selected) Color.White else Color.Transparent)
                                .pressScaleClickable { onSelectSpeed(spd) }
                                .padding(horizontal = 10.dp, vertical = 5.dp)
                        ) {
                            Text(
                                text = "${spd}x",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                color = if (selected) Color(0xFF0A0A0A) else Color.White.copy(alpha = 0.78f)
                            )
                        }
                    }
                }
            }

            if (activeSkipSegment != null) {
                Row(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(PlayerGlassBg)
                        .border(1.dp, Color.White.copy(alpha = 0.22f), CircleShape)
                        .pressScaleClickable(onClick = onSkipClick)
                        .padding(start = 14.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Default.FastForward, null, tint = Color.White, modifier = Modifier.size(16.dp))
                    val skipText = if (autoSkipRemainingSec != null) {
                        "${activeSkipSegment.type.displayLabel} • ${autoSkipRemainingSec}s"
                    } else {
                        activeSkipSegment.type.displayLabel
                    }
                    Text(
                        text = skipText,
                        style = MaterialTheme.typography.labelMedium,
                        color = Color.White
                    )
                    Box(
                        modifier = Modifier
                            .size(24.dp)
                            .clip(CircleShape)
                            .background(PlayerGlassElevated)
                            .pressScaleClickable(onClick = onDismissSkip),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Default.Close, "Dismiss", tint = Color.White.copy(alpha = 0.8f), modifier = Modifier.size(14.dp))
                    }
                }
            }
        }

        // Main Frosted Control Bar
        val barShape = RoundedCornerShape(20.dp)
        if (isLandscape) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(barShape)
                    .background(PlayerGlassBg)
                    .border(1.dp, PlayerGlassBorder, barShape)
                    .padding(horizontal = 14.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                CompactAiSubtitleButton(onClick = onOpenSubtitles)

                Text(
                    text = formatPlaybackTime(positionMs),
                    style = MaterialTheme.typography.labelMedium.copy(fontFamily = FontFamily.Monospace),
                    color = Color.White
                )
                Slider(
                    value = positionMs.coerceIn(0L, safeDuration).toFloat(),
                    onValueChange = { onSeekTo(it.toLong()) },
                    valueRange = 0f..safeDuration.toFloat(),
                    colors = SliderDefaults.colors(
                        thumbColor = Color.White,
                        activeTrackColor = Color.White,
                        inactiveTrackColor = Color.White.copy(alpha = 0.22f)
                    ),
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = "-${formatPlaybackTime(remainingMs)}",
                    style = MaterialTheme.typography.labelMedium.copy(fontFamily = FontFamily.Monospace),
                    color = Color.White.copy(alpha = 0.72f)
                )

                RightQuickActions(
                    playbackSpeed = playbackSpeed,
                    isPlaying = isPlaying,
                    onToggleSpeedTray = onToggleSpeedTray,
                    onCycleAspect = onCycleAspect,
                    onTogglePlayPause = onTogglePlayPause
                )
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(barShape)
                    .background(PlayerGlassBg)
                    .border(1.dp, PlayerGlassBorder, barShape)
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Slider(
                        value = positionMs.coerceIn(0L, safeDuration).toFloat(),
                        onValueChange = { onSeekTo(it.toLong()) },
                        valueRange = 0f..safeDuration.toFloat(),
                        colors = SliderDefaults.colors(
                            thumbColor = Color.White,
                            activeTrackColor = Color.White,
                            inactiveTrackColor = Color.White.copy(alpha = 0.22f)
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = formatPlaybackTime(positionMs),
                            style = MaterialTheme.typography.labelMedium.copy(fontFamily = FontFamily.Monospace),
                            color = Color.White
                        )
                        Text(
                            text = "-${formatPlaybackTime(remainingMs)}",
                            style = MaterialTheme.typography.labelMedium.copy(fontFamily = FontFamily.Monospace),
                            color = Color.White.copy(alpha = 0.72f)
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CompactAiSubtitleButton(onClick = onOpenSubtitles)
                    RightQuickActions(
                        playbackSpeed = playbackSpeed,
                        isPlaying = isPlaying,
                        onToggleSpeedTray = onToggleSpeedTray,
                        onCycleAspect = onCycleAspect,
                        onTogglePlayPause = onTogglePlayPause
                    )
                }
            }
        }
    }
}

@Composable
private fun CompactAiSubtitleButton(onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.92f))
            .border(1.dp, Color.White.copy(alpha = 0.35f), CircleShape)
            .pressScaleClickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Icon(Icons.Default.Subtitles, contentDescription = "Subtitles and AI Sync", tint = Color(0xFF0A0A0A), modifier = Modifier.size(16.dp))
        Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = Color(0xFF0A0A0A), modifier = Modifier.size(13.dp))
        Text(
            text = "AI Sync",
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
            color = Color(0xFF0A0A0A)
        )
    }
}

@Composable
private fun RightQuickActions(
    playbackSpeed: Float,
    isPlaying: Boolean,
    onToggleSpeedTray: () -> Unit,
    onCycleAspect: () -> Unit,
    onTogglePlayPause: () -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(
            modifier = Modifier
                .clip(CircleShape)
                .background(PlayerGlassElevated)
                .border(1.dp, PlayerGlassBorder, CircleShape)
                .pressScaleClickable(onClick = onToggleSpeedTray)
                .padding(horizontal = 10.dp, vertical = 7.dp)
        ) {
            Text(
                text = "${playbackSpeed}x",
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                color = Color.White
            )
        }
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(CircleShape)
                .background(PlayerGlassElevated)
                .border(1.dp, PlayerGlassBorder, CircleShape)
                .pressScaleClickable(onClick = onCycleAspect),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Default.AspectRatio, contentDescription = "Aspect ratio", tint = Color.White, modifier = Modifier.size(17.dp))
        }
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(CircleShape)
                .background(PlayerGlassElevated)
                .border(1.dp, PlayerGlassBorder, CircleShape)
                .pressScaleClickable(onClick = onTogglePlayPause),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = if (isPlaying) Icons.Default.PauseCircle else Icons.Default.PlayCircle,
                contentDescription = if (isPlaying) "Pause" else "Play",
                tint = Color.White,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
fun VerticalGestureHudPill(
    isBrightness: Boolean,
    percent: Int,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(CircleShape)
            .background(PlayerGlassBg)
            .border(1.dp, Color.White.copy(alpha = 0.2f), CircleShape)
            .padding(horizontal = 9.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(
            imageVector = if (isBrightness) Icons.Default.BrightnessHigh else Icons.Default.VolumeUp,
            contentDescription = null,
            tint = Color.White,
            modifier = Modifier.size(16.dp)
        )
        Box(
            modifier = Modifier
                .width(4.dp)
                .height(74.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.2f)),
            contentAlignment = Alignment.BottomCenter
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight((percent / 100f).coerceIn(0f, 1f))
                    .clip(CircleShape)
                    .background(Color.White)
            )
        }
        Text(
            text = "$percent%",
            style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
            color = Color.White
        )
    }
}

@Composable
fun SeekGestureHudPill(
    forward: Boolean,
    targetMs: Long,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .clip(CircleShape)
            .background(PlayerGlassBg)
            .border(1.dp, Color.White.copy(alpha = 0.2f), CircleShape)
            .padding(horizontal = 18.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(
            imageVector = if (forward) Icons.Default.Forward10 else Icons.Default.Replay10,
            contentDescription = null,
            tint = Color.White,
            modifier = Modifier.size(20.dp)
        )
        Text(
            text = formatPlaybackTime(targetMs),
            style = MaterialTheme.typography.titleMedium.copy(fontFamily = FontFamily.Monospace),
            color = Color.White
        )
    }
}

@Composable
fun HoldSpeedHudPill(modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .clip(CircleShape)
            .background(PlayerGlassBg)
            .border(1.dp, Color.White.copy(alpha = 0.2f), CircleShape)
            .padding(horizontal = 14.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Icon(Icons.Default.FastForward, null, tint = Color.White, modifier = Modifier.size(16.dp))
        Text(
            text = "2.0x",
            style = MaterialTheme.typography.labelMedium.copy(fontFamily = FontFamily.Monospace),
            color = Color.White
        )
    }
}

fun formatPlaybackTime(ms: Long): String {
    val totalSeconds = (ms / 1000L).coerceAtLeast(0L)
    val hours = totalSeconds / 3600L
    val minutes = (totalSeconds % 3600L) / 60L
    val seconds = totalSeconds % 60L
    return if (hours > 0L) {
        String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format(Locale.US, "%02d:%02d", minutes, seconds)
    }
}
