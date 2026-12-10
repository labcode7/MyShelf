package com.localcine.player.ui.library

import android.Manifest
import android.content.Intent
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.localcine.player.domain.model.LibraryGridItem
import com.localcine.player.domain.model.LibraryItemKind
import com.localcine.player.domain.model.LocalFolderGroup
import com.localcine.player.ui.components.FrostedGlassCard
import com.localcine.player.ui.components.FrostedGlassPill
import com.localcine.player.ui.components.FrostedIconButton
import com.localcine.player.ui.components.MyShelfMotion
import com.localcine.player.ui.components.PrimaryGlassButton
import com.localcine.player.ui.components.StitchPosterCard
import com.localcine.player.ui.components.pressScaleClickable
import com.localcine.player.ui.theme.LocalMyShelfGlass
import java.util.Locale

@Composable
fun LibraryScreen(
    onPlayVideo: (Long) -> Unit,
    onOpenMovieDetails: (Long) -> Unit,
    onOpenShowDetails: (Long) -> Unit,
    onOpenLocalVideoDetails: (Long) -> Unit,
    viewModel: LibraryViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var showSearchBar by remember { mutableStateOf(false) }

    val multiPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        viewModel.refreshPermissionState()
        if (results.values.any { it }) {
            viewModel.scanLibrary()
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

    val triggerScanOrPermission: () -> Unit = {
        if (state.hasMediaPermission) {
            viewModel.scanLibrary()
        } else {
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
    }

    val openItem: (LibraryGridItem) -> Unit = { item ->
        when {
            item.tmdbId != null && item.kind == LibraryItemKind.MOVIE -> onOpenMovieDetails(item.tmdbId)
            item.tmdbId != null && item.kind == LibraryItemKind.SHOW -> onOpenShowDetails(item.tmdbId)
            else -> onOpenLocalVideoDetails(item.primaryVideoId)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
    ) {
        // Header: "Local Library" + circular frosted Search button
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Local Library",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground
            )
            FrostedIconButton(
                onClick = {
                    showSearchBar = !showSearchBar
                    if (!showSearchBar) viewModel.setQuery("")
                }
            ) {
                Icon(
                    imageVector = if (showSearchBar) Icons.Default.Close else Icons.Default.Search,
                    contentDescription = "Search local library",
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        AnimatedVisibility(
            visible = showSearchBar,
            enter = MyShelfMotion.sheetEnter(),
            exit = MyShelfMotion.sheetExit()
        ) {
            OutlinedTextField(
                value = state.query,
                onValueChange = viewModel::setQuery,
                placeholder = { Text("Search movies, shows, or files…") },
                singleLine = true,
                shape = CircleShape,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 12.dp)
            )
        }

        // Glassy Status & Scan Action Card
        LibraryScanStatusCard(
            state = state,
            onScanClick = triggerScanOrPermission,
            onFoldersClick = {
                if (state.segment == LibrarySegment.FOLDERS) {
                    folderPickerLauncher.launch(null)
                } else {
                    viewModel.setSegment(LibrarySegment.FOLDERS)
                }
            },
            modifier = Modifier.padding(horizontal = 20.dp)
        )

        Spacer(modifier = Modifier.height(14.dp))

        // 4-Way Segmented Frosted Pill Control: All | Movies | TV Shows | Folders
        LibrarySegmentedBar(
            selected = state.segment,
            onSelect = viewModel::setSegment,
            modifier = Modifier.padding(horizontal = 20.dp)
        )

        Spacer(modifier = Modifier.height(12.dp))

        if (state.segment == LibrarySegment.FOLDERS && state.selectedFolderKey == null) {
            FoldersListPanel(
                folders = state.folders,
                onSelectFolder = { viewModel.selectFolder(it.key) },
                onAddFolder = { folderPickerLauncher.launch(null) }
            )
        } else {
            // Quick Filter / Sort Pills
            LazyRow(
                contentPadding = PaddingValues(horizontal = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (state.selectedFolderKey != null) {
                    val folderName = state.folders.firstOrNull { it.key == state.selectedFolderKey }?.folderName ?: "Folder"
                    item(key = "active_folder") {
                        FrostedGlassPill(
                            containerColor = MaterialTheme.colorScheme.onSurface,
                            onClick = { viewModel.selectFolder(null) }
                        ) {
                            Text(
                                text = folderName,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.surface
                            )
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Clear folder filter",
                                tint = MaterialTheme.colorScheme.surface,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                }
                item(key = "sort_pill") {
                    FrostedGlassPill(onClick = viewModel::cycleSort) {
                        Icon(
                            imageVector = Icons.Default.Tune,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = state.sort.label,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
                item(key = "4k_pill") {
                    FilterTogglePill(
                        label = "4K HDR",
                        selected = state.filter4kHdr,
                        onClick = viewModel::toggle4kHdr
                    )
                }
                item(key = "unwatched_pill") {
                    FilterTogglePill(
                        label = "Unwatched",
                        selected = state.filterUnwatched,
                        onClick = viewModel::toggleUnwatched
                    )
                }
                items(state.availableGenres, key = { "genre_$it" }) { genre ->
                    val selected = state.selectedGenre.equals(genre, ignoreCase = true)
                    FrostedGlassPill(
                        containerColor = if (selected) MaterialTheme.colorScheme.onSurface else null,
                        onClick = { viewModel.toggleGenre(genre) }
                    ) {
                        Text(
                            text = genre,
                            style = MaterialTheme.typography.labelMedium,
                            color = if (selected) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (selected) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Clear $genre filter",
                                tint = MaterialTheme.colorScheme.surface,
                                modifier = Modifier.size(13.dp)
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            if (state.items.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (state.scanState.isScanning) {
                            "Scanning local storage…"
                        } else {
                            "No local videos found yet. Tap Scan Device or add a folder."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(3),
                    contentPadding = PaddingValues(
                        start = 20.dp,
                        end = 20.dp,
                        top = 4.dp,
                        bottom = 112.dp
                    ),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(state.items, key = { it.key }) { item ->
                        StitchPosterCard(
                            title = item.title,
                            posterUrl = item.posterUrl,
                            fallbackFrameUrl = item.backdropUrl,
                            rating = item.rating,
                            onClick = { openItem(item) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LibraryScanStatusCard(
    state: LibraryUiState,
    onScanClick: () -> Unit,
    onFoldersClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val scan = state.scanState
    FrostedGlassCard(modifier = modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    if (scan.isScanning) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Default.CheckCircle,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Text(
                        text = if (scan.isScanning) {
                            "Scanning device… ${scan.discoveredCount} found"
                        } else {
                            "${state.totalVideos} Local Videos Ready"
                        },
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                val timeLabel = formatLastScanned(scan.lastScannedAtMs)
                if (timeLabel != null) {
                    Text(
                        text = timeLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (scan.isScanning) {
                LinearProgressIndicator(
                    color = MaterialTheme.colorScheme.onSurface,
                    trackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.14f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp)
                        .clip(CircleShape)
                )
            }

            val sizeText = formatBytesGb(state.totalBytes)
            val subInfo = buildString {
                append("Phone Storage & SD Card • $sizeText indexed")
                if (scan.isEnrichingMetadata) append(" • Updating artwork…")
            }
            Text(
                text = subInfo,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                PrimaryGlassButton(
                    onClick = onScanClick,
                    enabled = !scan.isScanning,
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 9.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Refresh,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "Scan Device",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.surface
                    )
                }

                FrostedGlassPill(
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 9.dp),
                    onClick = onFoldersClick
                ) {
                    Icon(
                        imageVector = Icons.Default.Folder,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "Folders",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }
    }
}

@Composable
private fun LibrarySegmentedBar(
    selected: LibrarySegment,
    onSelect: (LibrarySegment) -> Unit,
    modifier: Modifier = Modifier
) {
    val glass = LocalMyShelfGlass.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(CircleShape)
            .background(glass.glassSurface)
            .border(1.dp, glass.glassBorder, CircleShape)
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        LibrarySegment.entries.forEach { seg ->
            val isSelected = seg == selected
            val bg by animateColorAsState(
                targetValue = if (isSelected) MaterialTheme.colorScheme.onSurface else Color.Transparent,
                animationSpec = tween(MyShelfMotion.STATE_CHANGE_MS),
                label = "seg_bg"
            )
            val fg by animateColorAsState(
                targetValue = if (isSelected) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.onSurfaceVariant,
                animationSpec = tween(MyShelfMotion.STATE_CHANGE_MS),
                label = "seg_fg"
            )
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(CircleShape)
                    .background(bg)
                    .pressScaleClickable(pressedScale = 0.96f) { onSelect(seg) }
                    .padding(vertical = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = seg.label,
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium
                    ),
                    color = fg,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun FilterTogglePill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    val bg = if (selected) MaterialTheme.colorScheme.onSurface else null
    val fg = if (selected) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.onSurfaceVariant
    FrostedGlassPill(containerColor = bg, onClick = onClick) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = fg
        )
    }
}

@Composable
private fun FoldersListPanel(
    folders: List<LocalFolderGroup>,
    onSelectFolder: (LocalFolderGroup) -> Unit,
    onAddFolder: () -> Unit
) {
    LazyColumn(
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 112.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        items(folders, key = { it.key }) { folder ->
            FrostedGlassCard(
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .pressScaleClickable(pressedScale = 0.98f) { onSelectFolder(folder) }
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Folder,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(22.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${folder.folderName} (${folder.storageLocation})",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${folder.pathDisplay} • ${folder.videoCount} files • ${formatBytesGb(folder.totalBytes)}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Icon(
                        imageVector = Icons.Default.ChevronRight,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        item(key = "add_saf_folder") {
            FrostedGlassCard(
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .pressScaleClickable(pressedScale = 0.98f, onClick = onAddFolder)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Add Local Folder (Internal or SD Card)",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }
    }
}

private fun formatBytesGb(bytes: Long): String {
    if (bytes <= 0L) return "0 GB"
    val gb = bytes / (1024.0 * 1024.0 * 1024.0)
    return if (gb >= 0.1) String.format(Locale.US, "%.1f GB", gb)
    else "${(bytes / (1024L * 1024L)).coerceAtLeast(1L)} MB"
}

private fun formatLastScanned(ts: Long?): String? {
    if (ts == null) return null
    val diffMin = ((System.currentTimeMillis() - ts) / 60_000L).coerceAtLeast(0L)
    return when {
        diffMin < 1L -> "Just now"
        diffMin < 60L -> "${diffMin}m ago"
        else -> "${diffMin / 60L}h ago"
    }
}
