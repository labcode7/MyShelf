package com.localcine.player.ui.navigation

import android.app.Activity
import android.content.pm.ActivityInfo
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.localcine.player.ui.components.MyShelfMotion
import com.localcine.player.ui.components.pressScaleClickable
import com.localcine.player.ui.details.LocalVideoDetailsScreen
import com.localcine.player.ui.details.MovieDetailsScreen
import com.localcine.player.ui.details.ShowDetailsScreen
import com.localcine.player.ui.home.HomeScreen
import com.localcine.player.ui.library.LibraryScreen
import com.localcine.player.ui.player.PlayerScreen
import com.localcine.player.ui.settings.SettingsScreen
import com.localcine.player.ui.theme.LocalMyShelfGlass

sealed class Dest(val route: String) {
    data object Home : Dest("home")
    data object Library : Dest("library")
    data object Settings : Dest("settings")
    data object MovieDetails : Dest("movie/{tmdbId}") {
        fun route(tmdbId: Long) = "movie/$tmdbId"
    }
    data object ShowDetails : Dest("show/{tmdbId}") {
        fun route(tmdbId: Long) = "show/$tmdbId"
    }
    data object LocalVideoDetails : Dest("local_video/{videoId}") {
        fun route(videoId: Long) = "local_video/$videoId"
    }
    data object Player : Dest("player/{videoId}") {
        fun route(videoId: Long) = "player/$videoId"
    }
}

private data class BottomTab(
    val dest: Dest,
    val label: String,
    val icon: ImageVector
)

@Composable
fun LocalCineNavHost(
    isInPipMode: Boolean,
    onPlayerScreenActiveChanged: (Boolean) -> Unit,
    onEnterPipMode: () -> Unit
) {
    val navController = rememberNavController()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route
    val activity = LocalContext.current as? Activity

    val isPlayerRoute = currentRoute?.startsWith("player/") == true
    val isTopLevelTab = currentRoute == Dest.Home.route ||
        currentRoute == Dest.Library.route ||
        currentRoute == Dest.Settings.route

    LaunchedEffect(isPlayerRoute) {
        onPlayerScreenActiveChanged(isPlayerRoute)
        // Intentional orientation policy: lock non-player screens to portrait so browsing never rotates sideways
        if (!isPlayerRoute) {
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        }
    }

    val tabs = listOf(
        BottomTab(Dest.Home, "Home", Icons.Default.Home),
        BottomTab(Dest.Library, "Library", Icons.Default.VideoLibrary),
        BottomTab(Dest.Settings, "Settings", Icons.Default.Settings)
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        NavHost(
            navController = navController,
            startDestination = Dest.Home.route,
            enterTransition = { MyShelfMotion.screenEnter() },
            exitTransition = { MyShelfMotion.screenExit() },
            popEnterTransition = { MyShelfMotion.screenEnter() },
            popExitTransition = { MyShelfMotion.screenExit() },
            modifier = Modifier.fillMaxSize()
        ) {
            composable(Dest.Home.route) {
                HomeScreen(
                    onPlayVideo = { videoId -> navController.navigate(Dest.Player.route(videoId)) },
                    onOpenMovieDetails = { tmdbId -> navController.navigate(Dest.MovieDetails.route(tmdbId)) },
                    onOpenShowDetails = { tmdbId -> navController.navigate(Dest.ShowDetails.route(tmdbId)) },
                    onOpenLocalVideoDetails = { videoId -> navController.navigate(Dest.LocalVideoDetails.route(videoId)) },
                    onNavigateLibrary = {
                        navController.navigate(Dest.Library.route) {
                            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                            launchSingleTop = true
                            restoreState = true
                        }
                    }
                )
            }

            composable(Dest.Library.route) {
                LibraryScreen(
                    onPlayVideo = { videoId -> navController.navigate(Dest.Player.route(videoId)) },
                    onOpenMovieDetails = { tmdbId -> navController.navigate(Dest.MovieDetails.route(tmdbId)) },
                    onOpenShowDetails = { tmdbId -> navController.navigate(Dest.ShowDetails.route(tmdbId)) },
                    onOpenLocalVideoDetails = { videoId -> navController.navigate(Dest.LocalVideoDetails.route(videoId)) }
                )
            }

            composable(Dest.Settings.route) {
                SettingsScreen()
            }

            composable(
                route = Dest.MovieDetails.route,
                arguments = listOf(navArgument("tmdbId") { type = NavType.LongType })
            ) {
                MovieDetailsScreen(
                    onBack = { navController.popBackStack() },
                    onPlayVideo = { videoId -> navController.navigate(Dest.Player.route(videoId)) }
                )
            }

            composable(
                route = Dest.ShowDetails.route,
                arguments = listOf(navArgument("tmdbId") { type = NavType.LongType })
            ) {
                ShowDetailsScreen(
                    onBack = { navController.popBackStack() },
                    onPlayVideo = { videoId -> navController.navigate(Dest.Player.route(videoId)) }
                )
            }

            composable(
                route = Dest.LocalVideoDetails.route,
                arguments = listOf(navArgument("videoId") { type = NavType.LongType })
            ) {
                LocalVideoDetailsScreen(
                    onBack = { navController.popBackStack() },
                    onPlayVideo = { videoId -> navController.navigate(Dest.Player.route(videoId)) }
                )
            }

            composable(
                route = Dest.Player.route,
                arguments = listOf(navArgument("videoId") { type = NavType.LongType })
            ) {
                PlayerScreen(
                    isInPipMode = isInPipMode,
                    onEnterPipMode = onEnterPipMode,
                    onPlayNextEpisode = { nextId ->
                        navController.navigate(Dest.Player.route(nextId)) {
                            popUpTo(Dest.Player.route) { inclusive = true }
                        }
                    },
                    onBack = { navController.popBackStack() }
                )
            }
        }

        // Stitch Floating Frosted-Glass 3-Tab Bottom Dock (Home, Library, Settings)
        if (isTopLevelTab && !isInPipMode) {
            FloatingMyShelfDock(
                tabs = tabs,
                currentRoute = currentRoute,
                onSelectTab = { dest ->
                    navController.navigate(dest.route) {
                        popUpTo(navController.graph.findStartDestination().id) {
                            saveState = true
                        }
                        launchSingleTop = true
                        restoreState = true
                    }
                },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 14.dp)
            )
        }
    }
}

@Composable
private fun FloatingMyShelfDock(
    tabs: List<BottomTab>,
    currentRoute: String?,
    onSelectTab: (Dest) -> Unit,
    modifier: Modifier = Modifier
) {
    val glass = LocalMyShelfGlass.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(CircleShape)
            .background(glass.glassSurface)
            .border(1.dp, glass.glassBorder, CircleShape)
            .padding(6.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        tabs.forEach { tab ->
            val selected = currentRoute == tab.dest.route
            val pillBg by animateColorAsState(
                targetValue = if (selected) MaterialTheme.colorScheme.onSurface else Color.Transparent,
                animationSpec = tween(MyShelfMotion.STATE_CHANGE_MS),
                label = "dock_bg"
            )
            val contentTint by animateColorAsState(
                targetValue = if (selected) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.onSurfaceVariant,
                animationSpec = tween(MyShelfMotion.STATE_CHANGE_MS),
                label = "dock_tint"
            )

            Row(
                modifier = Modifier
                    .weight(1f)
                    .clip(CircleShape)
                    .background(pillBg)
                    .pressScaleClickable(pressedScale = 0.95f) { onSelectTab(tab.dest) }
                    .padding(vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = tab.icon,
                    contentDescription = tab.label,
                    tint = contentTint,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = tab.label,
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                    ),
                    color = contentTint,
                    maxLines = 1
                )
            }
        }
    }
}
