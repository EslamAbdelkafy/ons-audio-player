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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.ons.audioplayer.model.Playlist
import com.ons.audioplayer.model.Track
import com.ons.audioplayer.ui.components.TrackRow
import com.ons.audioplayer.ui.theme.RoseFavorite

private sealed interface OpenedPlaylist {
    data class Smart(val title: String, val key: String) : OpenedPlaylist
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
    onPlayQueue: (List<Track>, Int) -> Unit,
    onToggleFavorite: (Track) -> Unit,
    onAddToQueue: (Track) -> Unit,
    onAddToPlaylist: (Track) -> Unit,
    onShowTrackInfo: (Track) -> Unit,
) {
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

    if (showCreateDialog) {
        PlaylistNameDialog(
            title = "إنشاء قائمة استماع جديدة",
            initialName = "",
            confirmLabel = "إنشاء",
            onConfirm = {
                onCreatePlaylist(it)
                showCreateDialog = false
            },
            onDismiss = { showCreateDialog = false },
        )
    }

    renamingPlaylist?.let { pl ->
        PlaylistNameDialog(
            title = "إعادة تسمية القائمة",
            initialName = pl.name,
            confirmLabel = "حفظ",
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
                "favorites" -> Triple(target.title, favoriteTracks, null)
                "most_played" -> Triple(target.title, mostPlayedTracks, null)
                else -> Triple(target.title, recentlyPlayedTracks, null)
            }
            is OpenedPlaylist.Custom -> {
                val pl = playlists.firstOrNull { it.id == target.playlistId }
                val resolved = pl?.trackIds?.mapNotNull { tracksById[it] }.orEmpty()
                Triple(pl?.name ?: "قائمة", resolved, pl?.id)
            }
        }

        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = { opened = null }) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "رجوع")
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(title, style = MaterialTheme.typography.titleLarge)
                    Text(
                        text = "${list.size} مقطع صوتي",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (list.isNotEmpty()) {
                    FilledTonalButton(onClick = { onPlayQueue(list, 0) }) {
                        Icon(Icons.Rounded.PlayArrow, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("تشغيل الكل")
                    }
                }
            }

            if (list.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        text = "هذه القائمة فارغة حالياً",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 140.dp),
                ) {
                    itemsIndexed(list, key = { _, t -> t.id }) { idx, track ->
                        TrackRow(
                            track = track,
                            isCurrent = track.id == currentTrackId,
                            isPlaying = isPlaying,
                            onClick = { onPlayQueue(list, idx) },
                            onToggleFavorite = { onToggleFavorite(track) },
                            onAddToQueue = { onAddToQueue(track) },
                            onAddToPlaylist = { onAddToPlaylist(track) },
                            onShowDetails = { onShowTrackInfo(track) },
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
                Text("قوائم الاستماع", style = MaterialTheme.typography.headlineMedium)
                FilledTonalButton(onClick = { showCreateDialog = true }) {
                    Icon(Icons.Rounded.Add, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("قائمة جديدة")
                }
            }
        }

        item {
            Text(
                text = "قوائم ذكية",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
            )
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                SmartPlaylistCard(
                    title = "المفضلة",
                    count = favoriteTracks.size,
                    icon = Icons.Rounded.Favorite,
                    accent = RoseFavorite,
                    onClick = { opened = OpenedPlaylist.Smart("المفضلة", "favorites") },
                    modifier = Modifier.weight(1f),
                )
                SmartPlaylistCard(
                    title = "الأكثر استماعاً",
                    count = mostPlayedTracks.size,
                    icon = Icons.AutoMirrored.Rounded.TrendingUp,
                    accent = MaterialTheme.colorScheme.primary,
                    onClick = { opened = OpenedPlaylist.Smart("الأكثر استماعاً", "most_played") },
                    modifier = Modifier.weight(1f),
                )
                SmartPlaylistCard(
                    title = "استمعت مؤخراً",
                    count = recentlyPlayedTracks.size,
                    icon = Icons.Rounded.History,
                    accent = MaterialTheme.colorScheme.secondary,
                    onClick = { opened = OpenedPlaylist.Smart("استمعت مؤخراً", "recent") },
                    modifier = Modifier.weight(1f),
                )
            }
        }

        item {
            Spacer(Modifier.height(4.dp))
            Text(
                text = "قوائمك المخصصة (${playlists.size})",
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
                        Text("لا توجد قوائم مخصصة بعد", style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = "أنشئ قوائم مخصصة لتلاوات الفجر، الدروس العلمية، أو الأناشيد.",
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
                                text = "${playlist.trackIds.size} مقطع",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        IconButton(onClick = { renamingPlaylist = playlist }) {
                            Icon(Icons.Rounded.Edit, contentDescription = "تعديل الاسم")
                        }
                        IconButton(onClick = { onDeletePlaylist(playlist.id) }) {
                            Icon(
                                Icons.Rounded.Delete,
                                contentDescription = "حذف القائمة",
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
                text = "$count مقطع",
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
    var text by remember { mutableStateOf(initialName) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, fontWeight = FontWeight.Bold) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                placeholder = { Text("اسم القائمة (مثلاً: تلاوات هادئة)") },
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
            TextButton(onClick = onDismiss) { Text("إلغاء") }
        },
    )
}
