package com.localcine.player.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.localcine.player.R
import kotlinx.coroutines.delay

/**
 * Clean 1-second launch splash with a single subtle diagonal light/shine pass across the
 * rounded-square MyShelf emblem — zero heavy animation libraries.
 */
@Composable
fun MyShelfSplashOverlay() {
    var visible by remember { mutableStateOf(true) }
    val shineProgress = remember { Animatable(-0.6f) }

    LaunchedEffect(Unit) {
        shineProgress.animateTo(
            targetValue = 1.6f,
            animationSpec = tween(durationMillis = 850, easing = FastOutSlowInEasing)
        )
        delay(150L)
        visible = false
    }

    AnimatedVisibility(
        visible = visible,
        exit = fadeOut(animationSpec = tween(160))
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                val shape = RoundedCornerShape(22.dp)
                Box(
                    modifier = Modifier
                        .size(88.dp)
                        .clip(shape)
                        .background(Color(0xFF0A0A0A))
                        .border(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.14f), shape)
                        .drawWithContent {
                            drawContent()
                            val p = shineProgress.value
                            val startX = size.width * p
                            val band = size.width * 0.45f
                            drawRect(
                                brush = Brush.linearGradient(
                                    colors = listOf(
                                        Color.Transparent,
                                        Color.White.copy(alpha = 0.28f),
                                        Color.Transparent
                                    ),
                                    start = Offset(startX - band, 0f),
                                    end = Offset(startX + band, size.height)
                                )
                            )
                        }
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.ic_myshelf_logo),
                        contentDescription = "MyShelf",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }

                Text(
                    text = "MyShelf",
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onBackground
                )
            }
        }
    }
}
