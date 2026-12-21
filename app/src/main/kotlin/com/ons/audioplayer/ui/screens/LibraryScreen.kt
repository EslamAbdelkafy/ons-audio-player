package com.ons.audioplayer.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.CheckBox
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ons.audioplayer.model.LibraryTab
import com.ons.audioplayer.model.SortOption
import com.ons.audioplayer.model.ThemeMode
import com.ons.audioplayer.model.Track
import com.ons.audioplayer.ui.components.MultiSelectActionBar
import com.ons.audioplayer.ui.components.TrackRow
import com.ons.audioplayer.ui.i18n.LocalOnsStrings

@Composable
fun LibraryScreen(
    tracks: List<Track>,
    currentTrackId: String?,
    isPlaying: Boolean,
    isScanning: Boolean,
    hasAudioPermission: Boolean,
    searchQuery: String,
    sortOption: SortOption,
    themeMode: ThemeMode,
    onSearchChange: (String) -> Unit,
    onSortChange: (SortOption) -> Unit,
    onToggleQuickTheme: () -> Unit,
    onRequestPermission: () -> Unit,
    onRescan: () -> Unit,
    onImportFolder: () -> Unit,
    onImportFiles: () -> Unit,
    onPlayQueue: (List<Track>, Int) -> Unit,
    onPlayShuffled: (List<Track>) -> Unit,
    onToggleFavorite: (Track) -> Unit,
    onAddToQueue: (Track) -> Unit,
    onAddTracksToQueue: (List<Track>) -> Unit,
    onAddTracksToPlaylist: (List<Track>) -> Unit,
    onShowTrackInfo: (Track) -> Unit,
    onEditTrack: (Track) -> Unit,
    onDeleteTracks: (List<Track>) -> Unit,
) {
    val strings = LocalOnsStrings.current
    var selectedTab by remember { mutableStateOf(LibraryTab.TRACKS) }
    var selectedGroupKey by remember { mutableStateOf<Pair<LibraryTab, String>?>(null) }
    var sortMenuOpen by remember { mutableStateOf(false) }

    // Multi-select state
    var selectionMode by remember { mutableStateOf(false) }
    var selectedIds by remember { mutableStateOf<Set<String>>(emptySet()) }

    val activeGroupTracks = remember(tracks, selectedGroupKey, strings) {
        val (tab, key) = selectedGroupKey ?: return@remember emptyList()
        when (tab) {
            LibraryTab.FOLDERS -> tracks.filter { it.folderName == key }
            LibraryTab.ARTISTS -> tracks.filter { strings.displayArtist(it.artist) == key }
            LibraryTab.ALBUMS -> tracks.filter { strings.displayAlbum(it.album) == key }
            LibraryTab.TRACKS -> tracks
        }
    }

    val visibleTracksForSelection = if (selectedGroupKey != null) activeGroupTracks else tracks

    fun exitSelection() {
        selectionMode = false
        selectedIds = emptySet()
    }

    fun toggleTrackSelected(trackId: String) {
        val next = if (trackId in selectedIds) selectedIds - trackId else selectedIds + trackId
        selectedIds = next
        if (next.isEmpty()) selectionMode = false
    }

    // Proper hierarchical back handling inside Library
    BackHandler(enabled = selectionMode || selectedGroupKey != null || searchQuery.isNotEmpty() || selectedTab != LibraryTab.TRACKS) {
        when {
            selectionMode -> exitSelection()
            selectedGroupKey != null -> selectedGroupKey = null
            searchQuery.isNotEmpty() -> onSearchChange("")
            selectedTab != LibraryTab.TRACKS -> selectedTab = LibraryTab.TRACKS
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        if (selectionMode) {
            val selectedTracks = remember(visibleTracksForSelection, selectedIds) {
                visibleTracksForSelection.filter { it.id in selectedIds }
            }
            MultiSelectActionBar(
                selectedCount = selectedTracks.size,
                onSelectAll = { selectedIds = visibleTracksForSelection.map { it.id }.toSet() },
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
            // Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text(
                        text = strings.appName,
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        text = strings.audioFilesCount(tracks.size),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (tracks.isNotEmpty()) {
                        IconButton(
                            onClick = {
                                selectionMode = true
                                selectedIds = emptySet()
                            },
                        ) {
                            Icon(Icons.Rounded.CheckBox, contentDescription = strings.selectMode)
                        }
                    }
                    IconButton(onClick = onImportFolder) {
                        Icon(Icons.Rounded.CreateNewFolder, contentDescription = strings.importFolder)
                    }
                    IconButton(onClick = onImportFiles) {
                        Icon(Icons.Rounded.AudioFile, contentDescription = strings.importFiles)
                    }
                    IconButton(onClick = onToggleQuickTheme) {
                        Icon(
                            imageVector = if (themeMode == ThemeMode.LIGHT) Icons.Rounded.DarkMode else Icons.Rounded.LightMode,
                            contentDescription = strings.themeSection,
                        )
                    }
                    Box {
                        IconButton(onClick = { sortMenuOpen = true }) {
                            Icon(Icons.AutoMirrored.Rounded.Sort, contentDescription = strings.sortTitle)
                        }
                        DropdownMenu(expanded = sortMenuOpen, onDismissRequest = { sortMenuOpen = false }) {
                            SortOption.entries.forEach { option ->
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = strings.label(option),
                                            fontWeight = if (option == sortOption) FontWeight.Bold else FontWeight.Normal,
                                            color = if (option == sortOption) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                        )
                                    },
                                    onClick = {
                                        sortMenuOpen = false
                                        onSortChange(option)
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }

        // Drill-down group view (Folder / Artist / Album)
        selectedGroupKey?.let { (_, groupTitle) ->
            if (!selectionMode) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = { selectedGroupKey = null }) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = strings.back)
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = groupTitle,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = strings.tracksCount(activeGroupTracks.size),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    IconButton(onClick = { selectionMode = true }) {
                        Icon(Icons.Rounded.CheckBox, contentDescription = strings.selectMode)
                    }
                    FilledTonalButton(onClick = { onPlayShuffled(activeGroupTracks) }) {
                        Icon(Icons.Rounded.Shuffle, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(strings.shufflePlay)
                    }
                }
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 140.dp, top = 4.dp),
            ) {
                itemsIndexed(activeGroupTracks, key = { _, t -> t.id }) { idx, track ->
                    TrackRow(
                        track = track,
                        isCurrent = track.id == currentTrackId,
                        isPlaying = isPlaying,
                        selectionMode = selectionMode,
                        isSelected = track.id in selectedIds,
                        onClick = {
                            if (selectionMode) {
                                toggleTrackSelected(track.id)
                            } else {
                                onPlayQueue(activeGroupTracks, idx)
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
                    )
                }
            }
            return
        }

        // Search field
        OutlinedTextField(
            value = searchQuery,
            onValueChange = onSearchChange,
            placeholder = { Text(strings.searchPlaceholder) },
            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
            trailingIcon = {
                if (searchQuery.isNotEmpty()) {
                    IconButton(onClick = { onSearchChange("") }) {
                        Icon(Icons.Rounded.Close, contentDescription = null)
                    }
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
        )

        Spacer(modifier = Modifier.height(10.dp))

        // Category tabs
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            items(LibraryTab.entries) { tab ->
                FilterChip(
                    selected = selectedTab == tab,
                    onClick = {
                        exitSelection()
                        selectedTab = tab
                    },
                    label = { Text(strings.label(tab)) },
                )
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        if (isScanning && tracks.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        } else if (!hasAudioPermission && tracks.isEmpty()) {
            EmptyLibraryState(
                title = strings.permissionTitle,
                subtitle = strings.permissionSubtitle,
                primaryLabel = strings.grantPermission,
                onPrimaryClick = onRequestPermission,
                secondaryLabel = strings.importFolderManual,
                onSecondaryClick = onImportFolder,
            )
        } else if (tracks.isEmpty()) {
            EmptyLibraryState(
                title = if (searchQuery.isNotBlank()) strings.noSearchResults else strings.noAudioYet,
                subtitle = if (searchQuery.isNotBlank()) strings.noSearchResultsSub else strings.noAudioYetSub,
                primaryLabel = strings.importFolder,
                onPrimaryClick = onImportFolder,
                secondaryLabel = strings.rescan,
                onSecondaryClick = onRescan,
            )
        } else {
            when (selectedTab) {
                LibraryTab.TRACKS -> {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(bottom = 140.dp),
                    ) {
                        if (!selectionMode) {
                            item {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 6.dp),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    FilledTonalButton(
                                        onClick = { onPlayShuffled(tracks) },
                                        modifier = Modifier.weight(1f),
                                    ) {
                                        Icon(Icons.Rounded.Shuffle, null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text(strings.shufflePlay)
                                    }
                                    OutlinedButton(onClick = onRescan) {
                                        Icon(Icons.Rounded.Refresh, null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text(strings.refresh)
                                    }
                                }
                            }
                        }
                        itemsIndexed(tracks, key = { _, t -> t.id }) { idx, track ->
                            TrackRow(
                                track = track,
                                isCurrent = track.id == currentTrackId,
                                isPlaying = isPlaying,
                                selectionMode = selectionMode,
                                isSelected = track.id in selectedIds,
                                onClick = {
                                    if (selectionMode) {
                                        toggleTrackSelected(track.id)
                                    } else {
                                        onPlayQueue(tracks, idx)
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
                            )
                        }
                    }
                }

                LibraryTab.FOLDERS -> {
                    val folders = remember(tracks) {
                        tracks.groupBy { it.folderName }.entries.sortedBy { it.key.lowercase() }
                    }
                    GroupedCollectionList(
                        groups = folders.map { it.key to it.value },
                        icon = Icons.Rounded.Folder,
                        onOpenGroup = { name -> selectedGroupKey = LibraryTab.FOLDERS to name },
                    )
                }

                LibraryTab.ARTISTS -> {
                    val artists = remember(tracks, strings) {
                        tracks.groupBy { strings.displayArtist(it.artist) }.entries.sortedBy { it.key.lowercase() }
                    }
                    GroupedCollectionList(
                        groups = artists.map { it.key to it.value },
                        icon = Icons.Rounded.Person,
                        onOpenGroup = { name -> selectedGroupKey = LibraryTab.ARTISTS to name },
                    )
                }

                LibraryTab.ALBUMS -> {
                    val albums = remember(tracks, strings) {
                        tracks.groupBy { strings.displayAlbum(it.album) }.entries.sortedBy { it.key.lowercase() }
                    }
                    GroupedCollectionList(
                        groups = albums.map { it.key to it.value },
                        icon = Icons.Rounded.Album,
                        onOpenGroup = { name -> selectedGroupKey = LibraryTab.ALBUMS to name },
                    )
                }
            }
        }
    }
}

@Composable
private fun GroupedCollectionList(
    groups: List<Pair<String, List<Track>>>,
    icon: ImageVector,
    onOpenGroup: (String) -> Unit,
) {
    val strings = LocalOnsStrings.current
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 6.dp, bottom = 140.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(groups, key = { it.first }) { (title, list) ->
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .clickable { onOpenGroup(title) },
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 1.dp,
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.size(46.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = icon,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = strings.audioFilesCount(list.size),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyLibraryState(
    title: String,
    subtitle: String,
    primaryLabel: String,
    onPrimaryClick: () -> Unit,
    secondaryLabel: String,
    onSecondaryClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(28.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f),
                modifier = Modifier.size(76.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.LibraryMusic,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(38.dp),
                    )
                }
            }
            Text(title, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(4.dp))
            Button(onClick = onPrimaryClick) { Text(primaryLabel) }
            OutlinedButton(onClick = onSecondaryClick) { Text(secondaryLabel) }
        }
    }
}
