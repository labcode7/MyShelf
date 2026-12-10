package com.localcine.player.ui.home

import android.Manifest
import android.content.Intent
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SdCard
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.localcine.player.domain.model.HeroShowcaseItem
import com.localcine.player.domain.model.LocalVideoItem
import com.localcine.player.domain.model.MediaType
import com.localcine.player.ui.components.FrostedGlassCard
import com.localcine.player.ui.components.FrostedGlassPill
import com.localcine.player.ui.components.MyShelfBrandIcon
import com.localcine.player.ui.components.PrimaryGlassButton
import com.localcine.player.ui.components.StitchContinueWatchingCard
import com.localcine.player.ui.components.StitchPosterCard
import com.localcine.player.ui.components.StitchSectionHeader
import com.localcine.player.ui.components.formatRemainingShort
import java.util.Locale

@Composable
fun HomeScreen(
    onPlayVideo: (Long) -> Unit,
    onOpenMovieDetails: (Long) -> Unit,
    onOpenShowDetails: (Long) -> Unit,
    onOpenLocalVideoDetails: (Long) -> Unit,
    onNavigateLibrary: () -> Unit,
    viewModel: HomeViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.onResumeCheckPermission()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val multiPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        viewModel.onResumeCheckPermission()
        if (results.values.any { it }) {
            viewModel.scanNow()
        }
    }

    val folderPickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { treeUri ->
        if (treeUri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    treeUri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
            viewModel.addLocalFolderAndScan(treeUri.toString())
        }
    }

    val requestMediaPermissions: () -> Unit = {
        val perms = when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE -> arrayOf(
                Manifest.permission.READ_MEDIA_VIDEO,
                Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED
            )
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> arrayOf(
                Manifest.permission.READ_MEDIA_VIDEO
            )
            else -> arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
        }
        multiPermissionLauncher.launch(perms)
    }

    val feed = state.feed
    var editingContinueWatching by remember { mutableStateOf(false) }
    val totalMoviesCount = feed.movies.size
    val totalShowsCount = feed.tvShows.size

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(bottom = 112.dp),
        verticalArrangement = Arrangement.spacedBy(28.dp)
    ) {
        item(key = "hero_or_empty") {
            if (feed.heroItem != null) {
                StitchHeroBanner(
                    hero = feed.heroItem,
                    totalLocalCount = state.totalLocalCount,
                    isScanning = state.scanState.isScanning,
                    onLocalBadgeClick = onNavigateLibrary,
                    onPlayClick = { onPlayVideo(feed.heroItem.playVideoId) },
                    onDetailsClick = {
                        val id = feed.heroItem.tmdbId
                        if (id != null) {
                            if (feed.heroItem.mediaType == MediaType.EPISODE) {
                                onOpenShowDetails(id)
                            } else {
                                onOpenMovieDetails(id)
                            }
                        } else {
                            onOpenLocalVideoDetails(feed.heroItem.playVideoId)
                        }
                    }
                )
            } else {
                StitchEmptyHomeHeader(
                    totalLocalCount = state.totalLocalCount,
                    hasPermission = state.hasMediaPermission,
                    isScanning = state.scanState.isScanning,
                    discoveredCount = state.scanState.discoveredCount,
                    onGrantAndScan = {
                        if (state.hasMediaPermission) viewModel.scanNow() else requestMediaPermissions()
                    },
                    onPickFolder = { folderPickerLauncher.launch(null) }
                )
            }
        }

        if (feed.continueWatching.isNotEmpty()) {
            item(key = "cw_section") {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    StitchSectionHeader(
                        title = "Continue Watching",
                        countLabel = if (editingContinueWatching) "Done" else "Edit",
                        onActionClick = { editingContinueWatching = !editingContinueWatching }
                    )
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 20.dp),
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        items(feed.continueWatching, key = { it.video.id }) { cw ->
                            val epPrefix = if (cw.mediaType == MediaType.EPISODE &&
                                cw.video.seasonNumber != null &&
                                cw.video.episodeNumber != null
                            ) {
                                "S%02d E%02d • ".format(cw.video.seasonNumber, cw.video.episodeNumber)
                            } else ""
                            StitchContinueWatchingCard(
                                title = cw.title,
                                progressLabel = "$epPrefix${formatRemainingShort(cw.video.remainingMs)}",
                                posterUrl = cw.posterUrl,
                                fallbackFrameUrl = cw.video.localFrameUrl,
                                storageLocation = cw.video.storageLocation,
                                progressFraction = cw.video.progressFraction,
                                isEditing = editingContinueWatching,
                                onRemove = { viewModel.removeFromContinueWatching(cw.video.id) },
                                onClick = { onPlayVideo(cw.video.id) }
                            )
                        }
                    }
                }
            }
        }

        if (totalMoviesCount > 0) {
            item(key = "movies_section") {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    StitchSectionHeader(
                        title = "Movies",
                        countLabel = "$totalMoviesCount on device",
                        onActionClick = onNavigateLibrary
                    )
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 20.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(feed.movies, key = { "m_${it.localVideo.id}" }) { movie ->
                            StitchPosterCard(
                                title = movie.title,
                                posterUrl = movie.posterUrl,
                                fallbackFrameUrl = movie.localVideo.localFrameUrl,
                                rating = movie.voteAverage,
                                onClick = { onOpenMovieDetails(movie.tmdbId) },
                                modifier = Modifier.width(128.dp)
                            )
                        }
                    }
                }
            }
        }

        if (totalShowsCount > 0) {
            item(key = "shows_section") {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    StitchSectionHeader(
                        title = "TV Shows",
                        countLabel = "$totalShowsCount series",
                        onActionClick = onNavigateLibrary
                    )
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 20.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(feed.tvShows, key = { "s_${it.tmdbId}" }) { show ->
                            StitchPosterCard(
                                title = show.name,
                                posterUrl = show.posterUrl,
                                fallbackFrameUrl = show.backdropUrl,
                                rating = show.voteAverage,
                                onClick = { onOpenShowDetails(show.tmdbId) },
                                modifier = Modifier.width(128.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StitchHeroBanner(
    hero: HeroShowcaseItem,
    totalLocalCount: Int,
    isScanning: Boolean,
    onLocalBadgeClick: () -> Unit,
    onPlayClick: () -> Unit,
    onDetailsClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(430.dp)
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
    ) {
        // Dedicated wide backdrop ONLY (never portrait poster)
        if (!hero.backdropUrl.isNullOrBlank()) {
            AsyncImage(
                model = hero.backdropUrl,
                contentDescription = hero.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                MaterialTheme.colorScheme.surfaceContainerHigh,
                                MaterialTheme.colorScheme.background
                            )
                        )
                    )
            )
        }

        // Smooth top & bottom vignette into background
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0.0f to Color.Black.copy(alpha = 0.52f),
                        0.38f to Color.Transparent,
                        0.72f to MaterialTheme.colorScheme.background.copy(alpha = 0.78f),
                        1.0f to MaterialTheme.colorScheme.background
                    )
                )
        )

        // Top Floating Brand Header (Rounded-Square MyShelf logo + "<N> Local" pill)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 20.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "MyShelf",
                style = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.Bold),
                color = Color.White
            )

            FrostedGlassPill(
                containerColor = Color(0xFF1C1C1E).copy(alpha = 0.72f),
                borderColor = Color.White.copy(alpha = 0.16f),
                onClick = onLocalBadgeClick
            ) {
                if (isScanning) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(14.dp),
                        strokeWidth = 2.dp,
                        color = Color.White
                    )
                } else {
                    Icon(
                        imageVector = Icons.Default.SdCard,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(14.dp)
                    )
                }
                Text(
                    text = "$totalLocalCount Local",
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.White
                )
            }
        }

        // Hero Content Bottom
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (hero.rating != null && hero.rating > 0.0) {
                    Row(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(Color(0xFF1C1C1E).copy(alpha = 0.76f))
                            .border(1.dp, Color.White.copy(alpha = 0.16f), CircleShape)
                            .padding(horizontal = 8.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Star,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(12.dp)
                        )
                        Text(
                            text = String.format(Locale.US, "%.1f", hero.rating),
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White
                        )
                    }
                }
                val metaText = listOfNotNull(
                    hero.year?.toString(),
                    hero.runtimeLabel,
                    hero.qualityLabel
                ).joinToString(" • ")
                if (metaText.isNotBlank()) {
                    Text(
                        text = metaText,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.78f),
                        maxLines = 1
                    )
                }
            }

            Text(
                text = hero.title,
                style = MaterialTheme.typography.displaySmall,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            val storagePrefix = if (hero.storageLocation == LocalVideoItem.STORAGE_SD) {
                "Stored on SD Card"
            } else {
                "On Device"
            }
            val subLine = listOfNotNull(
                storagePrefix,
                hero.genres.take(2).joinToString(", ").takeIf { it.isNotBlank() }
                    ?: hero.subtitle.takeIf { it.isNotBlank() }
            ).joinToString(" • ")
            Text(
                text = subLine,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            Spacer(modifier = Modifier.height(4.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                PrimaryGlassButton(
                    onClick = onPlayClick,
                    contentPadding = PaddingValues(horizontal = 24.dp, vertical = 12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.PlayArrow,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = "Play",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.surface
                    )
                }

                FrostedGlassPill(
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
                    onClick = onDetailsClick
                ) {
                    Icon(
                        imageVector = Icons.Default.Info,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "Details",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Medium),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }
    }
}

@Composable
private fun StitchEmptyHomeHeader(
    totalLocalCount: Int,
    hasPermission: Boolean,
    isScanning: Boolean,
    discoveredCount: Int,
    onGrantAndScan: () -> Unit,
    onPickFolder: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 20.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "MyShelf",
                style = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onBackground
            )
            FrostedGlassPill {
                Icon(
                    imageVector = Icons.Default.SdCard,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(14.dp)
                )
                Text(
                    text = "$totalLocalCount Local",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }

        FrostedGlassCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = if (isScanning) "Scanning Device…" else "100% Local Video Shelf",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = if (isScanning) {
                        "Indexing local phone storage & SD card ($discoveredCount found)…"
                    } else {
                        "Scan videos stored on your phone or SD card. Zero media servers, zero LAN shares, zero ads."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    PrimaryGlassButton(
                        onClick = onGrantAndScan,
                        enabled = !isScanning
                    ) {
                        if (isScanning) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.surface
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Default.Refresh,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.surface,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Text(
                            text = if (hasPermission) "Scan Device" else "Grant & Scan",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.surface
                        )
                    }
                    FrostedGlassPill(
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                        onClick = onPickFolder
                    ) {
                        Icon(
                            imageVector = Icons.Default.FolderOpen,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "Folders",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }
    }
}
