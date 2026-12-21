package com.ons.audioplayer.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.scrollBy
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckBox
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.ons.audioplayer.model.Playlist
import com.ons.audioplayer.model.Track
import com.ons.audioplayer.ui.components.MultiSelectActionBar
import com.ons.audioplayer.ui.components.TrackRow
import com.ons.audioplayer.ui.i18n.LocalOnsStrings
import com.ons.audioplayer.ui.theme.RoseFavorite
import kotlinx.coroutines.launch

private sealed interface OpenedPlaylist {
    data class Smart(val key: String) : OpenedPlaylist
    data class Custom(val playlistId: Long) : OpenedPlaylist
}

@Composable
fun PlaylistsScreen(
    allTracks: List<Track>,
    playlists: List<Playlist>,
    currentTrackId: String?,
    isPlaying: Boolean,
    onCreatePlaylist: (String) -> Unit,
    onRenamePlaylist: (Long, String) -> Unit,
    onDeletePlaylist: (Long) -> Unit,
    onRemoveTrackFromPlaylist: (Long, String) -> Unit,
    onReorderPlaylistTracks: (Long, List<String>) -> Unit,
    onPlayQueue: (List<Track>, Int) -> Unit,
    onToggleFavorite: (Track) -> Unit,
    onAddToQueue: (Track) -> Unit,
    onAddTracksToQueue: (List<Track>) -> Unit,
    onAddTracksToPlaylist: (List<Track>) -> Unit,
    onShowTrackInfo: (Track) -> Unit,
    onEditTrack: (Track) -> Unit,
    onDeleteTracks: (List<Track>) -> Unit,
) {
    val strings = LocalOnsStrings.current
    val tracksById = remember(allTracks) { allTracks.associateBy { it.id } }
    val favoriteTracks = remember(allTracks) { allTracks.filter { it.isFavorite } }
    val mostPlayedTracks = remember(allTracks) {
        allTracks.filter { it.playCount > 0 }.sortedByDescending { it.playCount }.take(30)
    }
    val recentlyPlayedTracks = remember(allTracks) {
        allTracks.filter { it.lastPlayedAt > 0L }.sortedByDescending { it.lastPlayedAt }.take(30)
    }

    var opened by remember { mutableStateOf<OpenedPlaylist?>(null) }
    var showCreateDialog by remember { mutableStateOf(false) }
    var renamingPlaylist by remember { mutableStateOf<Playlist?>(null) }
    var selectionMode by remember { mutableStateOf(false) }
    var selectedIds by remember { mutableStateOf<Set<String>>(emptySet()) }

    fun exitSelection() {
        selectionMode = false
        selectedIds = emptySet()
    }

    BackHandler(enabled = selectionMode || opened != null) {
        when {
            selectionMode -> exitSelection()
            opened != null -> opened = null
        }
    }

    if (showCreateDialog) {
        PlaylistNameDialog(
            title = strings.createPlaylistTitle,
            initialName = "",
            confirmLabel = strings.create,
            onConfirm = {
                onCreatePlaylist(it)
                showCreateDialog = false
            },
            onDismiss = { showCreateDialog = false },
        )
    }

    renamingPlaylist?.let { pl ->
        PlaylistNameDialog(
            title = strings.renamePlaylistTitle,
            initialName = pl.name,
            confirmLabel = strings.save,
            onConfirm = {
                onRenamePlaylist(pl.id, it)
                renamingPlaylist = null
            },
            onDismiss = { renamingPlaylist = null },
        )
    }

    opened?.let { target ->
        val (title, list, customId) = when (target) {
            is OpenedPlaylist.Smart -> when (target.key) {
                "favorites" -> Triple(strings.favorites, favoriteTracks, null)
                "most_played" -> Triple(strings.mostPlayed, mostPlayedTracks, null)
                else -> Triple(strings.recentlyPlayed, recentlyPlayedTracks, null)
            }
            is OpenedPlaylist.Custom -> {
                val pl = playlists.firstOrNull { it.id == target.playlistId }
                val resolved = pl?.trackIds?.mapNotNull { tracksById[it] }.orEmpty()
                Triple(pl?.name ?: strings.playlistsTitle, resolved, pl?.id)
            }
        }

        val workingTracks = remember(customId) { mutableStateListOf<Track>() }
        var draggedTrackId by remember(customId) { mutableStateOf<String?>(null) }
        var draggedOffsetY by remember(customId) { mutableFloatStateOf(0f) }

        LaunchedEffect(list, draggedTrackId) {
            if (draggedTrackId == null) {
                workingTracks.clear()
                workingTracks.addAll(list)
            }
        }

        val displayTracks = if (customId != null && workingTracks.isNotEmpty()) workingTracks else list

        Column(modifier = Modifier.fillMaxSize()) {
            if (selectionMode) {
                val selectedTracks = remember(list, selectedIds) { list.filter { it.id in selectedIds } }
                MultiSelectActionBar(
                    selectedCount = selectedTracks.size,
                    onSelectAll = { selectedIds = list.map { it.id }.toSet() },
                    onClearSelection = { exitSelection() },
                    onAddSelectedToPlaylist = {
                        if (selectedTracks.isNotEmpty()) {
                            onAddTracksToPlaylist(selectedTracks)
                            exitSelection()
                        }
                    },
                    onAddSelectedToQueue = {
                        if (selectedTracks.isNotEmpty()) {
                            onAddTracksToQueue(selectedTracks)
                            exitSelection()
                        }
                    },
                    onPlaySelected = {
                        if (selectedTracks.isNotEmpty()) {
                            onPlayQueue(selectedTracks, 0)
                            exitSelection()
                        }
                    },
                    onDeleteSelected = {
                        if (selectedTracks.isNotEmpty()) {
                            onDeleteTracks(selectedTracks)
                            exitSelection()
                        }
                    },
                )
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = { opened = null }) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = strings.back)
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(title, style = MaterialTheme.typography.titleLarge)
                        Text(
                            text = strings.audioFilesCount(list.size),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (list.isNotEmpty()) {
                        IconButton(onClick = { selectionMode = true }) {
                            Icon(Icons.Rounded.CheckBox, contentDescription = strings.selectMode)
                        }
                        FilledTonalButton(onClick = { onPlayQueue(displayTracks.toList(), 0) }) {
                            Icon(Icons.Rounded.PlayArrow, null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(strings.playAll)
                        }
                    }
                }
            }

            if (list.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        text = strings.playlistEmpty,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                val listState = rememberLazyListState()
                val scope = rememberCoroutineScope()
                val haptics = LocalHapticFeedback.current

                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 140.dp),
                ) {
                    itemsIndexed(displayTracks, key = { _, t -> t.id }) { idx, track ->
                        val isDraggingThis = draggedTrackId == track.id
                        TrackRow(
                            track = track,
                            isCurrent = track.id == currentTrackId,
                            isPlaying = isPlaying,
                            selectionMode = selectionMode,
                            isSelected = track.id in selectedIds,
                            isDragging = isDraggingThis,
                            modifier = Modifier
                                .zIndex(if (isDraggingThis) 2f else 0f)
                                .graphicsLayer {
                                    translationY = if (isDraggingThis) draggedOffsetY else 0f
                                    scaleX = if (isDraggingThis) 1.02f else 1f
                                    scaleY = if (isDraggingThis) 1.02f else 1f
                                    shadowElevation = if (isDraggingThis) 16f else 0f
                                },
                            leadingDragHandle = if (customId != null && !selectionMode) {
                                {
                                    Box(
                                        modifier = Modifier
                                            .size(36.dp)
                                            .pointerInput(track.id, customId) {
                                                detectDragGestures(
                                                    onDragStart = {
                                                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                                        draggedTrackId = track.id
                                                        draggedOffsetY = 0f
                                                    },
                                                    onDragEnd = {
                                                        val finalIds = workingTracks.map { it.id }
                                                        draggedTrackId = null
                                                        draggedOffsetY = 0f
                                                        onReorderPlaylistTracks(customId, finalIds)
                                                    },
                                                    onDragCancel = {
                                                        val finalIds = workingTracks.map { it.id }
                                                        draggedTrackId = null
                                                        draggedOffsetY = 0f
                                                        onReorderPlaylistTracks(customId, finalIds)
                                                    },
                                                    onDrag = { change, dragAmount ->
                                                        change.consume()
                                                        draggedOffsetY += dragAmount.y

                                                        val curIdx = workingTracks.indexOfFirst { it.id == track.id }
                                                        if (curIdx == -1) return@detectDragGestures
                                                        val visible = listState.layoutInfo.visibleItemsInfo
                                                        val curInfo = visible.firstOrNull { it.key == track.id }
                                                            ?: return@detectDragGestures
                                                        val curCenter = curInfo.offset + (curInfo.size / 2f) + draggedOffsetY

                                                        if (draggedOffsetY < 0f && curIdx > 0) {
                                                            val prevInfo = visible.firstOrNull { it.index == curIdx - 1 }
                                                            if (prevInfo != null && curCenter < prevInfo.offset + prevInfo.size / 2f) {
                                                                val moved = workingTracks.removeAt(curIdx)
                                                                workingTracks.add(curIdx - 1, moved)
                                                                draggedOffsetY += prevInfo.size
                                                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                            }
                                                        } else if (draggedOffsetY > 0f && curIdx < workingTracks.lastIndex) {
                                                            val nextInfo = visible.firstOrNull { it.index == curIdx + 1 }
                                                            if (nextInfo != null && curCenter > nextInfo.offset + nextInfo.size / 2f) {
                                                                val moved = workingTracks.removeAt(curIdx)
                                                                workingTracks.add(curIdx + 1, moved)
                                                                draggedOffsetY -= nextInfo.size
                                                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                            }
                                                        }

                                                        // Gentle auto-scroll near top or bottom of viewport
                                                        val viewportStart = listState.layoutInfo.viewportStartOffset
                                                        val viewportEnd = listState.layoutInfo.viewportEndOffset
                                                        if (curCenter < viewportStart + 110f) {
                                                            scope.launch { listState.scrollBy(-18f) }
                                                        } else if (curCenter > viewportEnd - 150f) {
                                                            scope.launch { listState.scrollBy(18f) }
                                                        }
                                                    },
                                                )
                                            },
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.DragHandle,
                                            contentDescription = null,
                                            tint = if (isDraggingThis) {
                                                MaterialTheme.colorScheme.primary
                                            } else {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            },
                                        )
                                    }
                                }
                            } else {
                                null
                            },
                            onClick = {
                                if (selectionMode) {
                                    val next = if (track.id in selectedIds) selectedIds - track.id else selectedIds + track.id
                                    selectedIds = next
                                    if (next.isEmpty()) selectionMode = false
                                } else {
                                    val currentIndex = displayTracks.indexOfFirst { it.id == track.id }.coerceAtLeast(0)
                                    onPlayQueue(displayTracks.toList(), currentIndex)
                                }
                            },
                            onLongClick = {
                                selectionMode = true
                                selectedIds = selectedIds + track.id
                            },
                            onToggleFavorite = { onToggleFavorite(track) },
                            onAddToQueue = { onAddToQueue(track) },
                            onAddToPlaylist = { onAddTracksToPlaylist(listOf(track)) },
                            onShowDetails = { onShowTrackInfo(track) },
                            onEditTrack = { onEditTrack(track) },
                            onDeleteTrack = { onDeleteTracks(listOf(track)) },
                            extraRemoveAction = customId?.let { pid ->
                                { onRemoveTrackFromPlaylist(pid, track.id) }
                            },
                        )
                    }
                }
            }
        }
        return
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 140.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(strings.playlistsTitle, style = MaterialTheme.typography.headlineMedium)
                FilledTonalButton(onClick = { showCreateDialog = true }) {
                    Icon(Icons.Rounded.Add, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(strings.newPlaylist)
                }
            }
        }

        item {
            Text(
                text = strings.smartPlaylists,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
            )
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                SmartPlaylistCard(
                    title = strings.favorites,
                    count = favoriteTracks.size,
                    icon = Icons.Rounded.Favorite,
                    accent = RoseFavorite,
                    onClick = { opened = OpenedPlaylist.Smart("favorites") },
                    modifier = Modifier.weight(1f),
                )
                SmartPlaylistCard(
                    title = strings.mostPlayed,
                    count = mostPlayedTracks.size,
                    icon = Icons.AutoMirrored.Rounded.TrendingUp,
                    accent = MaterialTheme.colorScheme.primary,
                    onClick = { opened = OpenedPlaylist.Smart("most_played") },
                    modifier = Modifier.weight(1f),
                )
                SmartPlaylistCard(
                    title = strings.recentlyPlayed,
                    count = recentlyPlayedTracks.size,
                    icon = Icons.Rounded.History,
                    accent = MaterialTheme.colorScheme.secondary,
                    onClick = { opened = OpenedPlaylist.Smart("recent") },
                    modifier = Modifier.weight(1f),
                )
            }
        }

        item {
            Spacer(Modifier.height(4.dp))
            Text(
                text = strings.customPlaylists(playlists.size),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
            )
        }

        if (playlists.isEmpty()) {
            item {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surface,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.PlaylistPlay,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(36.dp),
                        )
                        Text(strings.noCustomPlaylists, style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = strings.noCustomPlaylistsSub,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        } else {
            items(playlists, key = { it.id }) { playlist ->
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .clickable { opened = OpenedPlaylist.Custom(playlist.id) },
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 1.dp,
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier.size(46.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.PlaylistPlay,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                )
                            }
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(playlist.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            Text(
                                text = strings.tracksCount(playlist.trackIds.size),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        IconButton(onClick = { renamingPlaylist = playlist }) {
                            Icon(Icons.Rounded.Edit, contentDescription = strings.renamePlaylistTitle)
                        }
                        IconButton(onClick = { onDeletePlaylist(playlist.id) }) {
                            Icon(
                                Icons.Rounded.Delete,
                                contentDescription = strings.delete,
                                tint = MaterialTheme.colorScheme.error,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SmartPlaylistCard(
    title: String,
    count: Int,
    icon: ImageVector,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val strings = LocalOnsStrings.current
    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 2.dp,
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = accent.copy(alpha = 0.16f),
                modifier = Modifier.size(36.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(20.dp))
                }
            }
            Text(title, style = MaterialTheme.typography.labelLarge, maxLines = 1)
            Text(
                text = strings.tracksCount(count),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun PlaylistNameDialog(
    title: String,
    initialName: String,
    confirmLabel: String,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val strings = LocalOnsStrings.current
    var text by remember { mutableStateOf(initialName) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, fontWeight = FontWeight.Bold) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                placeholder = { Text(strings.playlistNameHint) },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
            )
        },
        confirmButton = {
            Button(
                onClick = { if (text.isNotBlank()) onConfirm(text.trim()) },
                enabled = text.isNotBlank(),
            ) {
                Text(confirmLabel)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(strings.cancel) }
        },
    )
}
