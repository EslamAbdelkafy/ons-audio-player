package com.ons.audioplayer.ui.screens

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
import com.ons.audioplayer.ui.components.TrackRow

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
    onAddToPlaylist: (Track) -> Unit,
    onShowTrackInfo: (Track) -> Unit,
) {
    var selectedTab by remember { mutableStateOf(LibraryTab.TRACKS) }
    var selectedGroupTitle by remember { mutableStateOf<String?>(null) }
    var selectedGroupTracks by remember { mutableStateOf<List<Track>>(emptyList()) }
    var sortMenuOpen by remember { mutableStateOf(false) }

    Column(modifier = Modifier.fillMaxSize()) {
        // Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column {
                Text(
                    text = "أُنس",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
                Text(
                    text = "${tracks.size} مقطع صوتي",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onImportFolder) {
                    Icon(Icons.Rounded.CreateNewFolder, contentDescription = "استيراد مجلد")
                }
                IconButton(onClick = onImportFiles) {
                    Icon(Icons.Rounded.AudioFile, contentDescription = "استيراد ملفات MP3")
                }
                IconButton(onClick = onToggleQuickTheme) {
                    Icon(
                        imageVector = if (themeMode == ThemeMode.LIGHT) Icons.Rounded.DarkMode else Icons.Rounded.LightMode,
                        contentDescription = "تبديل المظهر",
                    )
                }
                Box {
                    IconButton(onClick = { sortMenuOpen = true }) {
                        Icon(Icons.AutoMirrored.Rounded.Sort, contentDescription = "فرز")
                    }
                    DropdownMenu(expanded = sortMenuOpen, onDismissRequest = { sortMenuOpen = false }) {
                        SortOption.entries.forEach { option ->
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = option.labelAr,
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

        // Drill-down group view (Folder / Artist / Album)
        if (selectedGroupTitle != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = { selectedGroupTitle = null }) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "رجوع")
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = selectedGroupTitle.orEmpty(),
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "${selectedGroupTracks.size} مقطع",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                FilledTonalButton(onClick = { onPlayShuffled(selectedGroupTracks) }) {
                    Icon(Icons.Rounded.Shuffle, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("عشوائي")
                }
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 140.dp, top = 4.dp),
            ) {
                itemsIndexed(selectedGroupTracks, key = { _, t -> t.id }) { idx, track ->
                    TrackRow(
                        track = track,
                        isCurrent = track.id == currentTrackId,
                        isPlaying = isPlaying,
                        onClick = { onPlayQueue(selectedGroupTracks, idx) },
                        onToggleFavorite = { onToggleFavorite(track) },
                        onAddToQueue = { onAddToQueue(track) },
                        onAddToPlaylist = { onAddToPlaylist(track) },
                        onShowDetails = { onShowTrackInfo(track) },
                    )
                }
            }
            return
        }

        // Search field
        OutlinedTextField(
            value = searchQuery,
            onValueChange = onSearchChange,
            placeholder = { Text("ابحث باسم المقطع أو القارئ أو المجلد...") },
            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
            trailingIcon = {
                if (searchQuery.isNotEmpty()) {
                    IconButton(onClick = { onSearchChange("") }) {
                        Icon(Icons.Rounded.Close, contentDescription = "مسح البحث")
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

        // Category tabs + Quick shuffle
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            items(LibraryTab.entries) { tab ->
                FilterChip(
                    selected = selectedTab == tab,
                    onClick = { selectedTab = tab },
                    label = { Text(tab.labelAr) },
                )
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        if (isScanning && tracks.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    CircularProgressIndicator()
                    Spacer(Modifier.height(12.dp))
                    Text("جاري البحث عن الملفات الصوتية...")
                }
            }
        } else if (!hasAudioPermission && tracks.isEmpty()) {
            EmptyLibraryState(
                title = "السماح بقراءة الملفات الصوتية",
                subtitle = "امنح «أُنس» صلاحية الوصول للصوتيات على جهازك ليقوم بعرض جميع ملفات MP3 تلقائياً، أو استورد مجلداً يدوياً.",
                primaryLabel = "منح الصلاحية",
                onPrimaryClick = onRequestPermission,
                secondaryLabel = "استيراد مجلد يدوياً",
                onSecondaryClick = onImportFolder,
            )
        } else if (tracks.isEmpty()) {
            EmptyLibraryState(
                title = if (searchQuery.isNotBlank()) "لا توجد نتائج للبحث" else "لا توجد ملفات صوتية بعد",
                subtitle = if (searchQuery.isNotBlank()) {
                    "جرّب كلمات بحث أخرى أو امسح مربع البحث."
                } else {
                    "أضف ملفات MP3 على جهازك أو استورد مجلداً كاملاً للبدء بالاستماع."
                },
                primaryLabel = "استيراد مجلد",
                onPrimaryClick = onImportFolder,
                secondaryLabel = "إعادة الفحص",
                onSecondaryClick = onRescan,
            )
        } else {
            when (selectedTab) {
                LibraryTab.TRACKS -> {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(bottom = 140.dp),
                    ) {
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
                                    Text("تشغيل عشوائي")
                                }
                                OutlinedButton(
                                    onClick = onRescan,
                                ) {
                                    Icon(Icons.Rounded.Refresh, null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("تحديث")
                                }
                            }
                        }
                        itemsIndexed(tracks, key = { _, t -> t.id }) { idx, track ->
                            TrackRow(
                                track = track,
                                isCurrent = track.id == currentTrackId,
                                isPlaying = isPlaying,
                                onClick = { onPlayQueue(tracks, idx) },
                                onToggleFavorite = { onToggleFavorite(track) },
                                onAddToQueue = { onAddToQueue(track) },
                                onAddToPlaylist = { onAddToPlaylist(track) },
                                onShowDetails = { onShowTrackInfo(track) },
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
                        onOpenGroup = { name, list ->
                            selectedGroupTitle = name
                            selectedGroupTracks = list
                        },
                    )
                }

                LibraryTab.ARTISTS -> {
                    val artists = remember(tracks) {
                        tracks.groupBy { it.artist }.entries.sortedBy { it.key.lowercase() }
                    }
                    GroupedCollectionList(
                        groups = artists.map { it.key to it.value },
                        icon = Icons.Rounded.Person,
                        onOpenGroup = { name, list ->
                            selectedGroupTitle = name
                            selectedGroupTracks = list
                        },
                    )
                }

                LibraryTab.ALBUMS -> {
                    val albums = remember(tracks) {
                        tracks.groupBy { it.album }.entries.sortedBy { it.key.lowercase() }
                    }
                    GroupedCollectionList(
                        groups = albums.map { it.key to it.value },
                        icon = Icons.Rounded.Album,
                        onOpenGroup = { name, list ->
                            selectedGroupTitle = name
                            selectedGroupTracks = list
                        },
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
    onOpenGroup: (String, List<Track>) -> Unit,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp).let {
            PaddingValues(start = 12.dp, end = 12.dp, top = 6.dp, bottom = 140.dp)
        },
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(groups, key = { it.first }) { (title, list) ->
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .clickable { onOpenGroup(title, list) },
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
                            text = "${list.size} مقطع صوتي",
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
            Button(onClick = onPrimaryClick) {
                Text(primaryLabel)
            }
            OutlinedButton(onClick = onSecondaryClick) {
                Text(secondaryLabel)
            }
        }
    }
}
