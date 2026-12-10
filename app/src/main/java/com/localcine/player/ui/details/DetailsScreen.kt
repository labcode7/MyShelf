package com.localcine.player.ui.details

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.SdCard
import androidx.compose.material.icons.filled.Smartphone
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.localcine.player.domain.model.CastMember
import com.localcine.player.domain.model.EpisodeItem
import com.localcine.player.domain.model.LocalVideoItem
import com.localcine.player.ui.components.FrostedGlassCard
import com.localcine.player.ui.components.FrostedGlassPill
import com.localcine.player.ui.components.FrostedIconButton
import com.localcine.player.ui.components.PrimaryGlassButton
import com.localcine.player.ui.components.formatRemainingShort
import com.localcine.player.ui.components.pressScaleClickable
import com.localcine.player.ui.theme.LocalMyShelfGlass
import java.util.Locale

@Composable
fun MovieDetailsScreen(
    onBack: () -> Unit,
    onPlayVideo: (Long) -> Unit,
    viewModel: MovieDetailsViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val movie = state.movie
    var showFixMatch by remember { mutableStateOf(false) }

    if (movie == null) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background),
            contentAlignment = Alignment.Center
        ) {
            Text("Loading details…", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        return
    }

    val metaLine = listOfNotNull(
        movie.releaseYear?.toString(),
        movie.runtimeMinutes?.let { formatRuntimeFull(it) },
        movie.localVideo.parsed.quality
    ).joinToString(" • ")

    val playLabel = if (movie.localVideo.lastPositionMs > 5_000L && !movie.localVideo.isWatchedTrakt) {
        "Resume • ${formatRemainingShort(movie.localVideo.remainingMs)}"
    } else {
        "Play"
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .navigationBarsPadding(),
        contentPadding = PaddingValues(bottom = 36.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        item(key = "header") {
            StitchDetailsHeader(
                title = movie.title,
                metaLine = metaLine,
                backdropUrl = movie.backdropUrl, // Strictly wide backdrop, NEVER poster duplicate
                posterUrl = movie.posterUrl,
                rating = movie.voteAverage,
                imdbRating = movie.imdbRating,
                rottenTomatoesScore = movie.rottenTomatoesScore,
                storageLocation = movie.localVideo.storageLocation,
                isWatched = movie.localVideo.isWatchedTrakt,
                onBack = onBack,
                onToggleWatched = viewModel::toggleWatched
            )
        }

        item(key = "body") {
            Column(
                modifier = Modifier.padding(horizontal = 20.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                if (movie.genres.isNotEmpty()) {
                    GenrePillsRow(movie.genres)
                }

                PrimaryGlassButton(
                    onClick = { onPlayVideo(movie.localVideo.id) },
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(vertical = 14.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.PlayArrow,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.size(22.dp)
                    )
                    Text(
                        text = playLabel,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.surface
                    )
                }

                if (movie.overview.isNotBlank()) {
                    Text(
                        text = movie.overview,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${movie.localVideo.fileName} • ${formatSize(movie.localVideo.fileSizeBytes)}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    FrostedGlassPill(
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        onClick = { showFixMatch = true }
                    ) {
                        Text("Fix Match", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurface)
                    }
                }
            }
        }

        if (!movie.trailerYoutubeKey.isNullOrBlank()) {
            item(key = "trailer") {
                StitchTrailerPartition(
                    youtubeKey = movie.trailerYoutubeKey,
                    trailerTitle = movie.trailerTitle ?: "${movie.title} — Official Trailer"
                )
            }
        }

        if (movie.cast.isNotEmpty()) {
            item(key = "cast") {
                StitchCastStrip(movie.cast)
            }
        }
    }

    if (showFixMatch) {
        FixMatchDialog(
            initialQuery = movie.title,
            results = state.fixMatchResults,
            isSearching = state.isSearchingFixMatch,
            onSearch = viewModel::searchFixMatch,
            onSelect = { cand ->
                showFixMatch = false
                viewModel.applyFixMatch(cand, onBack)
            },
            onUnmatch = {
                showFixMatch = false
                viewModel.unmatchCurrentMovie(onBack)
            },
            onDismiss = { showFixMatch = false }
        )
    }
}

@Composable
fun ShowDetailsScreen(
    onBack: () -> Unit,
    onPlayVideo: (Long) -> Unit,
    viewModel: ShowDetailsViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val show = state.show
    var showFixMatch by remember { mutableStateOf(false) }

    if (show == null) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background),
            contentAlignment = Alignment.Center
        ) {
            Text("Loading details…", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        return
    }

    val nextEp = state.nextPlayableEpisode
    val isAllWatched = show.availableEpisodeCount > 0 && show.watchedEpisodeCount >= show.availableEpisodeCount
    val metaLine = listOfNotNull(
        show.firstAirYear?.toString(),
        "${show.seasons.size.coerceAtLeast(1)} Season${if (show.seasons.size == 1) "" else "s"}",
        "${show.availableEpisodeCount} Local Ep"
    ).joinToString(" • ")

    val playLabel = if (nextEp != null) {
        val code = "S%02d E%02d".format(nextEp.seasonNumber, nextEp.episodeNumber)
        val lv = nextEp.localVideo
        if (lv != null && lv.lastPositionMs > 5_000L && !lv.isWatchedTrakt) {
            "Play $code • ${formatRemainingShort(lv.remainingMs)}"
        } else {
            "Play $code"
        }
    } else "Play"

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .navigationBarsPadding(),
        contentPadding = PaddingValues(bottom = 36.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        item(key = "header") {
            StitchDetailsHeader(
                title = show.name,
                metaLine = metaLine,
                backdropUrl = show.backdropUrl,
                posterUrl = show.posterUrl,
                rating = show.voteAverage,
                imdbRating = show.imdbRating,
                rottenTomatoesScore = show.rottenTomatoesScore,
                storageLocation = nextEp?.localVideo?.storageLocation ?: LocalVideoItem.STORAGE_DEVICE,
                isWatched = isAllWatched,
                onBack = onBack,
                onToggleWatched = {
                    nextEp?.localVideo?.let { viewModel.toggleEpisodeWatched(it.id, it.isWatchedTrakt) }
                }
            )
        }

        item(key = "body") {
            Column(
                modifier = Modifier.padding(horizontal = 20.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                if (show.genres.isNotEmpty()) {
                    GenrePillsRow(show.genres)
                }

                if (nextEp?.localVideo != null) {
                    PrimaryGlassButton(
                        onClick = { onPlayVideo(nextEp.localVideo.id) },
                        modifier = Modifier.fillMaxWidth(),
                        contentPadding = PaddingValues(vertical = 14.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.PlayArrow,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.surface,
                            modifier = Modifier.size(22.dp)
                        )
                        Text(
                            text = playLabel,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.surface
                        )
                    }
                }

                if (show.overview.isNotBlank()) {
                    Text(
                        text = show.overview,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                FrostedGlassPill(
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    onClick = { showFixMatch = true }
                ) {
                    Text("Fix Match / Unmatch", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurface)
                }
            }
        }

        if (!show.trailerYoutubeKey.isNullOrBlank()) {
            item(key = "trailer") {
                StitchTrailerPartition(
                    youtubeKey = show.trailerYoutubeKey,
                    trailerTitle = show.trailerTitle ?: "${show.name} — Official Trailer"
                )
            }
        }

        if (show.cast.isNotEmpty()) {
            item(key = "cast") {
                StitchCastStrip(show.cast)
            }
        }

        // Episodes Section with inline Season selector pill
        item(key = "episodes_section") {
            Column(
                modifier = Modifier.padding(horizontal = 20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Episodes",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    if (state.seasons.isNotEmpty()) {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(state.seasons) { season ->
                                val selected = season == state.selectedSeason
                                FrostedGlassPill(
                                    containerColor = if (selected) MaterialTheme.colorScheme.onSurface else null,
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                    onClick = { viewModel.selectSeason(season) }
                                ) {
                                    Text(
                                        text = "Season $season",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (selected) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }

                FrostedGlassCard(modifier = Modifier.fillMaxWidth()) {
                    Column {
                        state.episodesInSelectedSeason.forEachIndexed { idx, ep ->
                            StitchEpisodeRow(
                                episode = ep,
                                onPlay = { ep.localVideo?.let { onPlayVideo(it.id) } },
                                onToggleWatched = {
                                    ep.localVideo?.let { viewModel.toggleEpisodeWatched(it.id, it.isWatchedTrakt) }
                                }
                            )
                            if (idx < state.episodesInSelectedSeason.lastIndex) {
                                HorizontalDivider(
                                    color = LocalMyShelfGlass.current.glassBorder,
                                    thickness = 0.8.dp
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showFixMatch) {
        FixMatchDialog(
            initialQuery = show.name,
            results = state.fixMatchResults,
            isSearching = state.isSearchingFixMatch,
            onSearch = viewModel::searchFixMatch,
            onSelect = { cand ->
                showFixMatch = false
                viewModel.applyFixMatch(cand, onBack)
            },
            onUnmatch = {
                showFixMatch = false
                viewModel.unmatchCurrentShow(onBack)
            },
            onDismiss = { showFixMatch = false }
        )
    }
}

@Composable
fun LocalVideoDetailsScreen(
    onBack: () -> Unit,
    onPlayVideo: (Long) -> Unit,
    viewModel: LocalVideoDetailsViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val video = state.video
    var showManualMatchDialog by remember { mutableStateOf(false) }
    var manualQuery by remember(video?.id) { mutableStateOf(video?.displayTitle.orEmpty()) }

    if (video == null) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background),
            contentAlignment = Alignment.Center
        ) {
            Text("Loading local video…", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        return
    }

    val metaLine = listOfNotNull(
        video.parsed.year?.toString(),
        (video.durationMs / 60_000L).toInt().takeIf { it > 0 }?.let { formatRuntimeFull(it) },
        video.parsed.quality
    ).joinToString(" • ")

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .navigationBarsPadding(),
        contentPadding = PaddingValues(bottom = 36.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        item(key = "header") {
            StitchDetailsHeader(
                title = video.displayTitle,
                metaLine = metaLine.ifBlank { video.storageLocation },
                backdropUrl = video.localFrameUrl,
                posterUrl = null,
                rating = 0.0,
                storageLocation = video.storageLocation,
                isWatched = video.isWatchedTrakt,
                onBack = onBack,
                onToggleWatched = viewModel::toggleWatched
            )
        }

        item(key = "body") {
            Column(
                modifier = Modifier.padding(horizontal = 20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                PrimaryGlassButton(
                    onClick = { onPlayVideo(video.id) },
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(vertical = 14.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.PlayArrow,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.size(22.dp)
                    )
                    Text(
                        text = if (video.lastPositionMs > 5_000L && !video.isWatchedTrakt) {
                            "Resume • ${formatRemainingShort(video.remainingMs)}"
                        } else "Play Local Video",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.surface
                    )
                }

                FrostedGlassCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text("Local File & Manual Override", style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = video.fileName,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "${video.storageLocation} • ${video.folderName ?: "Local Storage"} • ${formatSize(video.fileSizeBytes)}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FrostedGlassPill(onClick = { showManualMatchDialog = true }) {
                                Text("Match Movie / Show", style = MaterialTheme.typography.labelMedium)
                            }
                            FrostedGlassPill(onClick = { viewModel.markAsNotMedia(onBack) }) {
                                Text("Not a Movie / Show", style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showManualMatchDialog) {
        AlertDialog(
            onDismissRequest = { showManualMatchDialog = false },
            title = { Text("Manual Match (TMDb)") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = manualQuery,
                        onValueChange = { manualQuery = it },
                        label = { Text("Movie or TV Show title") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    state.manualSearchResults.forEach { cand ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .pressScaleClickable {
                                    viewModel.applyManualMatch(cand)
                                    showManualMatchDialog = false
                                    onBack()
                                }
                                .padding(vertical = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "${cand.title}${cand.year?.let { " ($it)" } ?: ""}",
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.weight(1f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = if (cand.mediaType == com.localcine.player.domain.model.MediaType.EPISODE) "TV" else "Movie",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { viewModel.searchManualMatch(manualQuery) }) {
                    Text(if (state.isSearchingManual) "Searching…" else "Search")
                }
            },
            dismissButton = {
                TextButton(onClick = { showManualMatchDialog = false }) { Text("Close") }
            }
        )
    }
}

@Composable
private fun StitchDetailsHeader(
    title: String,
    metaLine: String,
    backdropUrl: String?,
    posterUrl: String?,
    rating: Double,
    imdbRating: String? = null,
    rottenTomatoesScore: String? = null,
    storageLocation: String,
    isWatched: Boolean,
    onBack: () -> Unit,
    onToggleWatched: () -> Unit
) {
    val glass = LocalMyShelfGlass.current
    val isSd = storageLocation == LocalVideoItem.STORAGE_SD

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(330.dp)
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
    ) {
        // Dedicated wide backdrop ONLY — never duplicate portrait poster
        if (!backdropUrl.isNullOrBlank()) {
            AsyncImage(
                model = backdropUrl,
                contentDescription = title,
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

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0.0f to Color.Black.copy(alpha = 0.52f),
                        0.45f to Color.Transparent,
                        1.0f to MaterialTheme.colorScheme.background
                    )
                )
        )

        // Top Floating Controls: Back + Trakt Watched Toggle Pill
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 20.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            FrostedIconButton(
                onClick = onBack,
                containerColor = Color(0xFF1C1C1E).copy(alpha = 0.72f)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Back",
                    tint = Color.White,
                    modifier = Modifier.size(20.dp)
                )
            }

            FrostedGlassPill(
                containerColor = if (isWatched) Color.White.copy(alpha = 0.92f) else Color(0xFF1C1C1E).copy(alpha = 0.72f),
                borderColor = Color.White.copy(alpha = 0.2f),
                onClick = onToggleWatched
            ) {
                Icon(
                    imageVector = if (isWatched) Icons.Default.CheckCircle else Icons.Default.RadioButtonUnchecked,
                    contentDescription = null,
                    tint = if (isWatched) Color(0xFF0A0A0A) else Color.White,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = if (isWatched) "Trakt Watched" else "Mark Watched",
                    style = MaterialTheme.typography.labelMedium,
                    color = if (isWatched) Color(0xFF0A0A0A) else Color.White
                )
            }
        }

        // Foreground Poster (112.dp 2:3) + Title & Pills
        Row(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 10.dp),
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            val posterShape = RoundedCornerShape(16.dp)
            Box(
                modifier = Modifier
                    .width(112.dp)
                    .aspectRatio(2f / 3f)
                    .clip(posterShape)
                    .background(MaterialTheme.colorScheme.surfaceContainer)
                    .border(1.dp, glass.glassBorder, posterShape),
                contentAlignment = Alignment.Center
            ) {
                if (!posterUrl.isNullOrBlank()) {
                    AsyncImage(
                        model = posterUrl,
                        contentDescription = title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Icon(
                        imageVector = Icons.Default.Movie,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                        modifier = Modifier.size(32.dp)
                    )
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                if (metaLine.isNotBlank()) {
                    Text(
                        text = metaLine,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (!imdbRating.isNullOrBlank()) {
                        item {
                            FrostedGlassPill(contentPadding = PaddingValues(horizontal = 9.dp, vertical = 4.dp)) {
                                Text("IMDb $imdbRating", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurface)
                            }
                        }
                    } else if (rating > 0.0) {
                        item {
                            FrostedGlassPill(contentPadding = PaddingValues(horizontal = 9.dp, vertical = 4.dp)) {
                                Icon(Icons.Default.Star, null, tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(12.dp))
                                Text(String.format(Locale.US, "%.1f", rating), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurface)
                            }
                        }
                    }
                    if (!rottenTomatoesScore.isNullOrBlank()) {
                        item {
                            FrostedGlassPill(contentPadding = PaddingValues(horizontal = 9.dp, vertical = 4.dp)) {
                                Text("RT $rottenTomatoesScore", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurface)
                            }
                        }
                    }
                    item {
                        FrostedGlassPill(contentPadding = PaddingValues(horizontal = 9.dp, vertical = 4.dp)) {
                            Icon(
                                imageVector = if (isSd) Icons.Default.SdCard else Icons.Default.Smartphone,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(12.dp)
                            )
                            Text(if (isSd) "SD Card" else "Local", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurface)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StitchTrailerPartition(
    youtubeKey: String,
    trailerTitle: String
) {
    val context = LocalContext.current
    val glass = LocalMyShelfGlass.current
    val shape = RoundedCornerShape(18.dp)
    val thumbUrl = "https://img.youtube.com/vi/$youtubeKey/hqdefault.jpg"

    Column(
        modifier = Modifier.padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = "Trailer",
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onBackground
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .clip(shape)
                .background(MaterialTheme.colorScheme.surfaceContainer)
                .border(1.dp, glass.glassBorder, shape)
                .pressScaleClickable(pressedScale = 0.98f) {
                    val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com/watch?v=$youtubeKey"))
                    runCatching { context.startActivity(intent) }
                }
        ) {
            AsyncImage(
                model = thumbUrl,
                contentDescription = trailerTitle,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            listOf(Color.Transparent, Color.Black.copy(alpha = 0.72f))
                        )
                    )
            )
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(54.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.9f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.PlayArrow,
                    contentDescription = "Play Trailer",
                    tint = Color(0xFF0A0A0A),
                    modifier = Modifier.size(30.dp)
                )
            }
            Text(
                text = trailerTitle,
                style = MaterialTheme.typography.labelLarge,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(horizontal = 14.dp, vertical = 12.dp)
            )
        }
    }
}

@Composable
private fun GenrePillsRow(genres: List<String>) {
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(genres) { genre ->
            FrostedGlassPill(contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)) {
                Text(
                    text = genre,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
}

/**
 * Stitch Cast Strip: horizontal frosted pills with compact 36.dp circular actor thumbnail
 * on the left + Actor Name & Character Name stacked on the right.
 */
@Composable
private fun StitchCastStrip(cast: List<CastMember>) {
    val glass = LocalMyShelfGlass.current
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            text = "Cast",
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.padding(horizontal = 20.dp)
        )
        LazyRow(
            contentPadding = PaddingValues(horizontal = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(cast, key = { it.id }) { member ->
                Row(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(glass.glassSurface)
                        .border(1.dp, glass.glassBorder, CircleShape)
                        .padding(start = 6.dp, end = 14.dp, top = 6.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                        contentAlignment = Alignment.Center
                    ) {
                        if (!member.profilePath.isNullOrBlank()) {
                            AsyncImage(
                                model = member.profilePath,
                                contentDescription = member.name,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Text(
                                text = member.name.take(1).uppercase(),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Column {
                        Text(
                            text = member.name,
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Medium),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1
                        )
                        if (member.character.isNotBlank()) {
                            Text(
                                text = member.character,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StitchEpisodeRow(
    episode: EpisodeItem,
    onPlay: () -> Unit,
    onToggleWatched: () -> Unit
) {
    val localVideo = episode.localVideo
    val subLine = buildList {
        episode.runtimeMinutes?.let { add("${it}m") }
        if (localVideo != null) {
            if (localVideo.lastPositionMs > 5_000L && !localVideo.isWatchedTrakt) {
                add(formatRemainingShort(localVideo.remainingMs))
            }
            add("${localVideo.storageLocation} (${formatSize(localVideo.fileSizeBytes)})")
        } else {
            add("Not on device")
        }
    }.joinToString(" • ")

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .pressScaleClickable(pressedScale = 0.98f, enabled = localVideo != null, onClick = onPlay)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(
                text = "E%02d • %s".format(episode.episodeNumber, episode.title),
                style = MaterialTheme.typography.titleMedium,
                color = if (localVideo != null) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subLine,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        if (localVideo != null) {
            Icon(
                imageVector = if (localVideo.isWatchedTrakt) Icons.Default.CheckCircle else Icons.Default.PlayCircle,
                contentDescription = if (localVideo.isWatchedTrakt) "Watched" else "Play episode",
                tint = if (localVideo.isWatchedTrakt) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .size(26.dp)
                    .pressScaleClickable(onClick = onToggleWatched)
            )
        }
    }
}

@Composable
private fun FixMatchDialog(
    initialQuery: String,
    results: List<com.localcine.player.domain.model.TmdbManualSearchCandidate>,
    isSearching: Boolean,
    onSearch: (String) -> Unit,
    onSelect: (com.localcine.player.domain.model.TmdbManualSearchCandidate) -> Unit,
    onUnmatch: () -> Unit,
    onDismiss: () -> Unit
) {
    var query by remember(initialQuery) { mutableStateOf(initialQuery) }
    var hasSearched by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Fix Match / IMDb Link") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    label = { Text("Title, Year, or IMDb link / tt ID") },
                    placeholder = { Text("e.g. Dune 2021 or imdb.com/title/tt1160419") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (isSearching) {
                    Text(
                        text = "Searching TMDb…",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else if (hasSearched && results.isEmpty()) {
                    Text(
                        text = "No results found. Try pasting an IMDb link (e.g. https://www.imdb.com/title/tt...)",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                results.take(6).forEach { cand ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                            .pressScaleClickable { onSelect(cand) }
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (!cand.posterUrl.isNullOrBlank()) {
                            AsyncImage(
                                model = cand.posterUrl,
                                contentDescription = cand.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .width(34.dp)
                                    .aspectRatio(2f / 3f)
                                    .clip(RoundedCornerShape(6.dp))
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = cand.title,
                                style = MaterialTheme.typography.labelLarge,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = listOfNotNull(
                                    cand.year?.toString(),
                                    if (cand.mediaType == com.localcine.player.domain.model.MediaType.EPISODE) "TV Show" else "Movie"
                                ).joinToString(" • "),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            text = "Apply",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    hasSearched = true
                    onSearch(query)
                }
            ) {
                Text(if (isSearching) "Searching…" else "Search")
            }
        },
        dismissButton = {
            Row {
                TextButton(onClick = onUnmatch) { Text("Unmatch") }
                TextButton(onClick = onDismiss) { Text("Close") }
            }
        }
    )
}

private fun formatRuntimeFull(minutes: Int): String {
    val h = minutes / 60
    val m = minutes % 60
    return if (h > 0) "${h}h ${m}m" else "${m}m"
}

private fun formatSize(bytes: Long): String {
    if (bytes <= 0L) return "0 MB"
    val gb = bytes / (1024.0 * 1024.0 * 1024.0)
    return if (gb >= 1.0) String.format(Locale.US, "%.1f GB", gb)
    else "${(bytes / (1024L * 1024L)).coerceAtLeast(1L)} MB"
}
