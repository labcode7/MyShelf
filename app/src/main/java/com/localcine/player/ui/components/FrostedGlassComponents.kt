package com.localcine.player.ui.components

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.localcine.player.R
import com.localcine.player.ui.theme.LocalMyShelfGlass

object MyShelfMotion {
    val EnterEasing = CubicBezierEasing(0.2f, 0f, 0f, 1f)
    val ExitEasing = CubicBezierEasing(0.3f, 0f, 1f, 1f)
    const val STATE_CHANGE_MS = 120
    const val SURFACE_ENTER_MS = 280
    const val SURFACE_EXIT_MS = 180

    fun screenEnter(): EnterTransition =
        fadeIn(animationSpec = tween(SURFACE_ENTER_MS, easing = EnterEasing)) +
            scaleIn(initialScale = 0.985f, animationSpec = tween(SURFACE_ENTER_MS, easing = EnterEasing))

    fun screenExit(): ExitTransition =
        fadeOut(animationSpec = tween(SURFACE_EXIT_MS, easing = ExitEasing))

    fun sheetEnter(): EnterTransition =
        fadeIn(animationSpec = tween(SURFACE_ENTER_MS, easing = EnterEasing)) +
            slideInVertically(animationSpec = tween(SURFACE_ENTER_MS, easing = EnterEasing)) { it / 6 }

    fun sheetExit(): ExitTransition =
        fadeOut(animationSpec = tween(SURFACE_EXIT_MS, easing = ExitEasing)) +
            slideOutVertically(animationSpec = tween(SURFACE_EXIT_MS, easing = ExitEasing)) { it / 6 }
}

fun Modifier.pressScaleClickable(
    pressedScale: Float = 0.96f,
    enabled: Boolean = true,
    onClick: () -> Unit
): Modifier = composed {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed && enabled) pressedScale else 1f,
        animationSpec = tween(durationMillis = MyShelfMotion.STATE_CHANGE_MS),
        label = "press_scale"
    )
    this
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .clickable(
            interactionSource = interactionSource,
            indication = null,
            enabled = enabled,
            onClick = onClick
        )
}

/**
 * MyShelf header logo rendered cleanly as a Rounded Square (squircle) — never clipped into a circle.
 */
@Composable
fun MyShelfBrandIcon(
    size: Dp = 32.dp,
    modifier: Modifier = Modifier
) {
    val glass = LocalMyShelfGlass.current
    val shape = RoundedCornerShape(9.dp)
    Box(
        modifier = modifier
            .size(size)
            .clip(shape)
            .background(Color(0xFF0A0A0A))
            .border(1.dp, glass.glassBorder, shape),
        contentAlignment = Alignment.Center
    ) {
        Image(
            painter = painterResource(id = R.drawable.ic_myshelf_logo),
            contentDescription = "MyShelf",
            contentScale = ContentScale.Crop,
            modifier = Modifier.matchParentSize()
        )
    }
}

@Composable
fun FrostedGlassCard(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(18.dp),
    containerColor: Color? = null,
    borderColor: Color? = null,
    content: @Composable () -> Unit
) {
    val glass = LocalMyShelfGlass.current
    Surface(
        color = containerColor ?: glass.glassSurface,
        shape = shape,
        border = BorderStroke(1.dp, borderColor ?: glass.glassBorder),
        modifier = modifier
    ) {
        content()
    }
}

@Composable
fun FrostedGlassPill(
    modifier: Modifier = Modifier,
    containerColor: Color? = null,
    borderColor: Color? = null,
    contentPadding: PaddingValues = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
    onClick: (() -> Unit)? = null,
    content: @Composable RowScope.() -> Unit
) {
    val glass = LocalMyShelfGlass.current
    val baseMod = modifier
        .clip(CircleShape)
        .background(containerColor ?: glass.glassSurface)
        .border(1.dp, borderColor ?: glass.glassBorder, CircleShape)
        .let { if (onClick != null) it.pressScaleClickable(onClick = onClick) else it }
        .padding(contentPadding)

    Row(
        modifier = baseMod,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        content = content
    )
}

@Composable
fun PrimaryGlassButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    contentPadding: PaddingValues = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
    content: @Composable RowScope.() -> Unit
) {
    val bg = MaterialTheme.colorScheme.onSurface.copy(alpha = if (enabled) 0.92f else 0.4f)
    val border = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.28f)
    Row(
        modifier = modifier
            .clip(CircleShape)
            .background(bg)
            .border(1.dp, border, CircleShape)
            .pressScaleClickable(enabled = enabled, onClick = onClick)
            .padding(contentPadding),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        content = content
    )
}

@Composable
fun FrostedIconButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 40.dp,
    containerColor: Color? = null,
    content: @Composable () -> Unit
) {
    val glass = LocalMyShelfGlass.current
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(containerColor ?: glass.glassSurface)
            .border(1.dp, glass.glassBorder, CircleShape)
            .pressScaleClickable(pressedScale = 0.92f, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        content()
    }
}
