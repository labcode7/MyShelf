package com.localcine.player.ui.player

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.localcine.player.domain.model.LocalVideoItem
import com.localcine.player.domain.model.SkipSegment
import com.localcine.player.domain.model.SkipSegmentType
import com.localcine.player.ui.theme.DarkOutlineVariant
import com.localcine.player.ui.theme.DarkSurfaceContainerHigh

@Composable
fun BoxScope.SkipSegmentOverlay(
    segment: SkipSegment?,
    autoSkipRemainingSec: Int?,
    nextEpisode: LocalVideoItem?,
    autoPlayNextEpisode: Boolean,
    controlsVisible: Boolean,
    onSkipClick: () -> Unit,
    onCancelAutoSkip: () -> Unit,
    onDismiss: () -> Unit
) {
    val bottomOffset = if (controlsVisible) 108.dp else 28.dp

    AnimatedVisibility(
        visible = segment != null,
        enter = fadeIn() + slideInVertically { it / 2 },
        exit = fadeOut() + slideOutVertically { it / 2 },
        modifier = Modifier
            .align(Alignment.BottomEnd)
            .padding(end = 20.dp, bottom = bottomOffset)
    ) {
        if (segment != null) {
            val isNextEpAction = segment.type == SkipSegmentType.CREDITS &&
                nextEpisode != null &&
                autoPlayNextEpisode
            val actionLabel = if (isNextEpAction) {
                val s = nextEpisode?.seasonNumber ?: 1
                val e = nextEpisode?.episodeNumber ?: 1
                "Next S%02dE%02d".format(s, e)
            } else {
                segment.type.displayLabel
            }

            Column(
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (segment.type == SkipSegmentType.CREDITS && nextEpisode != null) {
                    Surface(
                        color = DarkSurfaceContainerHigh.copy(alpha = 0.92f),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, DarkOutlineVariant)
                    ) {
                        val s = nextEpisode.seasonNumber ?: 1
                        val e = nextEpisode.episodeNumber ?: 1
                        Text(
                            text = "Up Next: S%02dE%02d • %s".format(s, e, nextEpisode.parsed.title),
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (autoSkipRemainingSec != null) {
                        OutlinedButton(
                            onClick = onCancelAutoSkip,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.4f)),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = Color.Black.copy(alpha = 0.72f),
                                contentColor = Color.White
                            )
                        ) {
                            Icon(Icons.Default.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Cancel (${autoSkipRemainingSec}s)")
                        }
                    }

                    Button(
                        onClick = onSkipClick,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color.White,
                            contentColor = Color.Black
                        )
                    ) {
                        Icon(
                            imageVector = if (isNextEpAction) Icons.Default.SkipNext else Icons.Default.FastForward,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = actionLabel,
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                        )
                    }

                    if (autoSkipRemainingSec == null) {
                        Surface(
                            color = Color.Black.copy(alpha = 0.65f),
                            shape = RoundedCornerShape(12.dp),
                            onClick = onDismiss
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Dismiss skip prompt",
                                tint = Color.White.copy(alpha = 0.8f),
                                modifier = Modifier
                                    .padding(10.dp)
                                    .size(16.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}
