package com.localcine.player.ui.player

import android.app.Activity
import android.content.Context
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.graphics.Color as AndroidColor
import android.media.AudioManager
import android.util.TypedValue
import android.view.ViewGroup
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.CaptionStyleCompat
import androidx.media3.ui.PlayerView
import com.localcine.player.ui.components.MyShelfMotion
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.roundToInt

private enum class ActiveGesture { NONE, BRIGHTNESS, VOLUME, SEEK }

@OptIn(UnstableApi::class)
@Composable
fun PlayerScreen(
    isInPipMode: Boolean,
    onEnterPipMode: () -> Unit,
    onPlayNextEpisode: (Long) -> Unit,
    onBack: () -> Unit,
    viewModel: PlayerViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val view = LocalView.current
    val activity = context as? Activity
    val configuration = LocalConfiguration.current
    val isLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE

    LaunchedEffect(Unit) {
        viewModel.nextEpisodeNavigationEvent.collect { nextVideoId ->
            onPlayNextEpisode(nextVideoId)
        }
    }

    var controlsVisible by remember { mutableStateOf(true) }
    var showSubtitleSheet by remember { mutableStateOf(false) }
    var showSpeedTray by remember { mutableStateOf(false) }
    var orientationLocked by remember { mutableStateOf(false) }

    // Gesture-only transient HUD states (NEVER persistent)
    var activeGesture by remember { mutableStateOf(ActiveGesture.NONE) }
    var isHolding2x by remember { mutableStateOf(false) }
    var speedBeforeHold by remember { mutableFloatStateOf(1.0f) }
    var seekPreviewMs by remember { mutableLongStateOf(0L) }
    var seekPreviewForward by remember { mutableStateOf(true) }

    val audioManager = remember { context.getSystemService(Context.AUDIO_SERVICE) as AudioManager }
    val maxVolume = remember { audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1) }
    var volumeFraction by remember {
        mutableFloatStateOf(audioManager.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / maxVolume.toFloat())
    }
    var brightnessFraction by remember {
        mutableFloatStateOf(activity?.window?.attributes?.screenBrightness?.takeIf { it >= 0f } ?: 0.65f)
    }

    // Orientation sensor & lock management
    DisposableEffect(Unit) {
        activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR
        onDispose {
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        }
    }

    // System bars: hidden in full landscape, dark immersive in portrait
    DisposableEffect(isLandscape) {
        val window = activity?.window
        val controller = window?.let { WindowCompat.getInsetsController(it, view) }
        controller?.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        if (isLandscape) {
            controller?.hide(WindowInsetsCompat.Type.systemBars())
        } else {
            controller?.show(WindowInsetsCompat.Type.systemBars())
            controller?.isAppearanceLightStatusBars = false
            controller?.isAppearanceLightNavigationBars = false
        }
        onDispose {
            controller?.show(WindowInsetsCompat.Type.systemBars())
        }
    }

    val toggleOrientationLock: () -> Unit = {
        orientationLocked = !orientationLocked
        activity?.requestedOrientation = if (orientationLocked) {
            if (isLandscape) ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            else ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        } else {
            ActivityInfo.SCREEN_ORIENTATION_SENSOR
        }
    }

    // Auto-hide controls after 4 seconds while playing
    LaunchedEffect(controlsVisible, state.isPlaying, showSubtitleSheet, showSpeedTray) {
        if (controlsVisible && state.isPlaying && !showSubtitleSheet && !showSpeedTray) {
            delay(4_000L)
            controlsVisible = false
        }
    }

    val gestureModifier = Modifier
        .pointerInput(state.playbackSpeed) {
            detectTapGestures(
                onTap = {
                    showSpeedTray = false
                    controlsVisible = !controlsVisible
                },
                onDoubleTap = { offset ->
                    val forward = offset.x >= size.width / 2f
                    val delta = if (forward) 10_000L else -10_000L
                    viewModel.seekRelative(delta)
                    seekPreviewForward = forward
                    seekPreviewMs = (viewModel.uiState.value.positionMs + delta).coerceAtLeast(0L)
                },
                onPress = {
                    val holdJob = kotlinx.coroutines.coroutineScope {
                        // Press-and-hold 2.0x boost handled cleanly on release
                        tryAwaitRelease()
                    }
                    if (isHolding2x) {
                        isHolding2x = false
                        viewModel.setPlaybackSpeed(speedBeforeHold)
                    }
                    holdJob
                },
                onLongPress = {
                    speedBeforeHold = viewModel.uiState.value.playbackSpeed
                    isHolding2x = true
                    viewModel.setPlaybackSpeed(2.0f)
                }
            )
        }
        .pointerInput(Unit) {
            var dragStartX = 0f
            var seekStartPosMs = 0L
            var cumulativeDx = 0f
            detectDragGestures(
                onDragStart = { offset ->
                    dragStartX = offset.x
                    seekStartPosMs = viewModel.uiState.value.positionMs
                    cumulativeDx = 0f
                    activeGesture = ActiveGesture.NONE
                    volumeFraction = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / maxVolume.toFloat()
                },
                onDragEnd = {
                    if (activeGesture == ActiveGesture.SEEK) {
                        viewModel.seekTo(seekPreviewMs)
                    }
                    activeGesture = ActiveGesture.NONE
                },
                onDragCancel = {
                    activeGesture = ActiveGesture.NONE
                },
                onDrag = { change, dragAmount ->
                    change.consume()
                    if (activeGesture == ActiveGesture.NONE) {
                        activeGesture = if (abs(dragAmount.x) > abs(dragAmount.y)) {
                            ActiveGesture.SEEK
                        } else if (dragStartX < size.width / 2f) {
                            ActiveGesture.BRIGHTNESS
                        } else {
                            ActiveGesture.VOLUME
                        }
                    }

                    when (activeGesture) {
                        ActiveGesture.BRIGHTNESS -> {
                            val delta = -dragAmount.y / size.height.coerceAtLeast(1)
                            brightnessFraction = (brightnessFraction + delta).coerceIn(0.05f, 1.0f)
                            activity?.window?.let { win ->
                                val lp = win.attributes
                                lp.screenBrightness = brightnessFraction
                                win.attributes = lp
                            }
                        }

                        ActiveGesture.VOLUME -> {
                            val delta = -dragAmount.y / size.height.coerceAtLeast(1)
                            volumeFraction = (volumeFraction + delta).coerceIn(0f, 1f)
                            val targetIdx = (volumeFraction * maxVolume).roundToInt().coerceIn(0, maxVolume)
                            audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, targetIdx, 0)
                        }

                        ActiveGesture.SEEK -> {
                            cumulativeDx += dragAmount.x
                            val deltaMs = (cumulativeDx * 140f).toLong()
                            val dur = viewModel.uiState.value.durationMs.coerceAtLeast(1L)
                            seekPreviewForward = deltaMs >= 0L
                            seekPreviewMs = (seekStartPosMs + deltaMs).coerceIn(0L, dur)
                        }

                        ActiveGesture.NONE -> Unit
                    }
                }
            )
        }

    val videoSurface: @Composable (Modifier) -> Unit = { mod ->
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    player = viewModel.exoPlayer
                    useController = false
                    keepScreenOn = true
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                }
            },
            update = { playerView ->
                playerView.resizeMode = state.aspectMode.resizeMode
                val bgColor = if (state.subtitleStyle.showBackgroundBox) {
                    val bgAlpha = (state.subtitleStyle.backgroundOpacity * 255).toInt().coerceIn(0, 255)
                    AndroidColor.argb(bgAlpha, 0, 0, 0)
                } else {
                    AndroidColor.TRANSPARENT
                }
                val fgColor = state.subtitleStyle.textColorHex.toInt()
                // Netflix-style upward lift when bottom controls, skip pill, or pause overlay are visible
                val overlayActive = controlsVisible || !state.isPlaying || state.activeSkipSegment != null
                val liftFraction = if (overlayActive && isLandscape) 0.14f else if (overlayActive) 0.08f else 0f
                val effectiveBottomPadding = (state.subtitleStyle.bottomPaddingFraction + liftFraction)
                    .coerceIn(0.02f, 0.42f)

                playerView.subtitleView?.apply {
                    setApplyEmbeddedStyles(false)
                    setApplyEmbeddedFontSizes(false)
                    setFixedTextSize(TypedValue.COMPLEX_UNIT_SP, state.subtitleStyle.fontSizeSp)
                    setBottomPaddingFraction(effectiveBottomPadding)
                    setStyle(
                        CaptionStyleCompat(
                            fgColor,
                            bgColor,
                            AndroidColor.TRANSPARENT,
                            CaptionStyleCompat.EDGE_TYPE_NONE,
                            AndroidColor.TRANSPARENT,
                            null
                        )
                    )
                }
            },
            modifier = mod.then(gestureModifier)
        )
    }

    if (isLandscape || isInPipMode) {
        // FULL LANDSCAPE CINEMA PLAYER (Stitch step 329)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
        ) {
            videoSurface(Modifier.fillMaxSize())

            if (!isInPipMode) {
                // Transient Gesture HUDs (hidden unless actively gesturing)
                if (isHolding2x) {
                    HoldSpeedHudPill(
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = 18.dp)
                    )
                }
                if (activeGesture == ActiveGesture.BRIGHTNESS) {
                    VerticalGestureHudPill(
                        isBrightness = true,
                        percent = (brightnessFraction * 100f).roundToInt(),
                        modifier = Modifier
                            .align(Alignment.CenterStart)
                            .padding(start = 24.dp)
                    )
                }
                if (activeGesture == ActiveGesture.VOLUME) {
                    VerticalGestureHudPill(
                        isBrightness = false,
                        percent = (volumeFraction * 100f).roundToInt(),
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .padding(end = 24.dp)
                    )
                }
                if (activeGesture == ActiveGesture.SEEK) {
                    SeekGestureHudPill(
                        forward = seekPreviewForward,
                        targetMs = seekPreviewMs,
                        modifier = Modifier.align(Alignment.Center)
                    )
                }

                // Floating Top & Bottom Landscape HUD
                AnimatedVisibility(
                    visible = controlsVisible || !state.isPlaying,
                    enter = fadeIn(),
                    exit = fadeOut(),
                    modifier = Modifier.fillMaxSize()
                ) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        PlayerTopHeader(
                            title = state.displayTitle.ifBlank { state.video?.fileName.orEmpty() },
                            subtitleLine = state.subtitleLine,
                            orientationLocked = orientationLocked,
                            isLandscape = true,
                            onBack = onBack,
                            onToggleOrientationLock = toggleOrientationLock,
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .padding(horizontal = 24.dp, vertical = 16.dp)
                        )

                        if (state.isPlaying) {
                            PlayerCenterTransport(
                                isPlaying = true,
                                isLandscape = true,
                                onRewind = { viewModel.seekRelative(-10_000L) },
                                onTogglePlayPause = viewModel::togglePlayPause,
                                onForward = { viewModel.seekRelative(10_000L) },
                                modifier = Modifier.align(Alignment.Center)
                            )
                        } else {
                            CinematicPauseCard(
                                title = state.displayTitle.ifBlank { state.video?.fileName.orEmpty() },
                                subtitleLine = state.subtitleLine,
                                storageLocation = state.storageLocation,
                                backdropUrl = state.pauseBackdropUrl,
                                posterUrl = state.pausePosterUrl,
                                overview = state.pauseOverview,
                                positionMs = state.positionMs,
                                durationMs = state.durationMs,
                                isLandscape = true,
                                onResume = viewModel::togglePlayPause,
                                modifier = Modifier.align(Alignment.Center)
                            )
                        }

                        PlayerBottomControlBar(
                            isLandscape = true,
                            isPlaying = state.isPlaying,
                            positionMs = state.positionMs,
                            durationMs = state.durationMs,
                            playbackSpeed = state.playbackSpeed,
                            showSpeedTray = showSpeedTray,
                            activeSkipSegment = state.activeSkipSegment,
                            autoSkipRemainingSec = state.autoSkipRemainingSec,
                            onSeekTo = viewModel::seekTo,
                            onToggleSpeedTray = { showSpeedTray = !showSpeedTray },
                            onSelectSpeed = {
                                viewModel.setPlaybackSpeed(it)
                                showSpeedTray = false
                            },
                            onCycleAspect = viewModel::cycleAspectMode,
                            onTogglePlayPause = viewModel::togglePlayPause,
                            onOpenSubtitles = { showSubtitleSheet = true },
                            onSkipClick = viewModel::skipActiveSegment,
                            onDismissSkip = viewModel::dismissActiveSegment,
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(horizontal = 24.dp, vertical = 16.dp)
                        )
                    }
                }
            }
        }
    } else {
        // PORTRAIT CINEMA PLAYER (Stitch step 326) — True Film Aspect Stage + Pause Details + Frosted Control Bar
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
                .statusBarsPadding()
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            PlayerTopHeader(
                title = state.displayTitle.ifBlank { state.video?.fileName.orEmpty() },
                subtitleLine = state.subtitleLine,
                orientationLocked = orientationLocked,
                isLandscape = false,
                onBack = onBack,
                onToggleOrientationLock = toggleOrientationLock,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 14.dp)
            )

            // Center Cinema Stage (True Film Aspect Ratio) + Paused Details Card below
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(state.videoAspectRatio.coerceIn(1.2f, 2.4f))
                        .background(Color.Black)
                ) {
                    videoSurface(Modifier.fillMaxSize())

                    if (isHolding2x) {
                        HoldSpeedHudPill(
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .padding(top = 10.dp)
                        )
                    }
                    if (activeGesture == ActiveGesture.BRIGHTNESS) {
                        VerticalGestureHudPill(
                            isBrightness = true,
                            percent = (brightnessFraction * 100f).roundToInt(),
                            modifier = Modifier
                                .align(Alignment.CenterStart)
                                .padding(start = 12.dp)
                        )
                    }
                    if (activeGesture == ActiveGesture.VOLUME) {
                        VerticalGestureHudPill(
                            isBrightness = false,
                            percent = (volumeFraction * 100f).roundToInt(),
                            modifier = Modifier
                                .align(Alignment.CenterEnd)
                                .padding(end = 12.dp)
                        )
                    }
                    if (activeGesture == ActiveGesture.SEEK) {
                        SeekGestureHudPill(
                            forward = seekPreviewForward,
                            targetMs = seekPreviewMs,
                            modifier = Modifier.align(Alignment.Center)
                        )
                    }

                    androidx.compose.animation.AnimatedVisibility(
                        visible = controlsVisible && state.isPlaying,
                        enter = fadeIn(),
                        exit = fadeOut(),
                        modifier = Modifier.align(Alignment.Center)
                    ) {
                        PlayerCenterTransport(
                            isPlaying = true,
                            isLandscape = false,
                            onRewind = { viewModel.seekRelative(-10_000L) },
                            onTogglePlayPause = viewModel::togglePlayPause,
                            onForward = { viewModel.seekRelative(10_000L) }
                        )
                    }
                }

                // Cinematic Pause State Panel below unobstructed 16:9 frame
                AnimatedVisibility(
                    visible = !state.isPlaying,
                    enter = MyShelfMotion.sheetEnter(),
                    exit = MyShelfMotion.sheetExit(),
                    modifier = Modifier.padding(horizontal = 20.dp)
                ) {
                    CinematicPauseCard(
                        title = state.displayTitle.ifBlank { state.video?.fileName.orEmpty() },
                        subtitleLine = state.subtitleLine,
                        storageLocation = state.storageLocation,
                        backdropUrl = state.pauseBackdropUrl,
                        posterUrl = state.pausePosterUrl,
                        overview = state.pauseOverview,
                        positionMs = state.positionMs,
                        durationMs = state.durationMs,
                        isLandscape = false,
                        onResume = viewModel::togglePlayPause
                    )
                }
            }

            PlayerBottomControlBar(
                isLandscape = false,
                isPlaying = state.isPlaying,
                positionMs = state.positionMs,
                durationMs = state.durationMs,
                playbackSpeed = state.playbackSpeed,
                showSpeedTray = showSpeedTray,
                activeSkipSegment = state.activeSkipSegment,
                autoSkipRemainingSec = state.autoSkipRemainingSec,
                onSeekTo = viewModel::seekTo,
                onToggleSpeedTray = { showSpeedTray = !showSpeedTray },
                onSelectSpeed = {
                    viewModel.setPlaybackSpeed(it)
                    showSpeedTray = false
                },
                onCycleAspect = viewModel::cycleAspectMode,
                onTogglePlayPause = viewModel::togglePlayPause,
                onOpenSubtitles = { showSubtitleSheet = true },
                onSkipClick = viewModel::skipActiveSegment,
                onDismissSkip = viewModel::dismissActiveSegment,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 14.dp)
            )
        }
    }

    if (showSubtitleSheet && !isInPipMode) {
        SubtitleSheet(
            localSubtitles = state.localSubtitles,
            onlineCandidates = state.onlineCandidates,
            isSearchingOnline = state.isSearchingOnlineSubtitles,
            searchError = state.subtitleSearchError,
            aiSyncState = state.aiSyncState,
            autoSyncIfOutOfSync = state.autoSyncIfOutOfSync,
            styleConfig = state.subtitleStyle,
            onDismiss = { showSubtitleSheet = false },
            onSelectTrack = viewModel::selectLocalSubtitle,
            onAdjustOffset = viewModel::adjustSubtitleOffset,
            onRunAiSync = viewModel::runAiAutoSync,
            onRevertAiSync = viewModel::revertToOriginalSubtitle,
            onToggleAutoSync = viewModel::setAutoSyncIfOutOfSync,
            onSearchOnline = viewModel::searchOnlineSubtitles,
            onDownloadCandidate = viewModel::downloadAndApplyCandidate,
            onUpdateStyle = viewModel::updateSubtitleStyle,
            onUpdateEditOptions = viewModel::updateSubtitleEditOptions
        )
    }
}
