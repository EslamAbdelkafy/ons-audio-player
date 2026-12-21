package com.ons.audioplayer.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ons.audioplayer.data.LyricsParser
import com.ons.audioplayer.model.PlayerLayoutStyle
import com.ons.audioplayer.model.PlayerUiState
import com.ons.audioplayer.model.RepeatModeUi
import com.ons.audioplayer.model.Track
import com.ons.audioplayer.model.VisualizerStyle
import com.ons.audioplayer.model.formatDuration
import com.ons.audioplayer.ui.components.AlbumArtBox
import com.ons.audioplayer.ui.components.AudioVisualizerCanvas
import com.ons.audioplayer.ui.i18n.LocalOnsStrings
import com.ons.audioplayer.ui.theme.RoseFavorite
import java.util.Locale

private enum class NowPlayingPanel {
    ARTWORK,
    LYRICS,
    QUEUE,
}

@Composable
fun NowPlayingScreen(
    state: PlayerUiState,
    visualizerStyle: VisualizerStyle,
    layoutStyle: PlayerLayoutStyle,
    onCollapse: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSkipNext: () -> Unit,
    onSkipPrevious: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onSeekRelative: (Long) -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onToggleFavorite: (Track) -> Unit,
    onChangeSpeed: (Float) -> Unit,
    onOpenEqualizer: () -> Unit,
    onCycleVisualizerStyle: () -> Unit,
    onRequestLiveVisualizerPermission: () -> Unit,
    onSetSleepTimer: (Int?) -> Unit,
    onSaveLyrics: (String) -> Unit,
    onImportLyricsFile: () -> Unit,
    onJumpToQueueIndex: (Int) -> Unit,
    onRemoveFromQueue: (Int) -> Unit,
    onShowTrackInfo: (Track) -> Unit,
    onEditTrack: (Track) -> Unit,
) {
    val strings = LocalOnsStrings.current
    val track = state.currentTrack ?: return
    var activePanel by remember { mutableStateOf(NowPlayingPanel.ARTWORK) }
    var showSpeedDialog by remember { mutableStateOf(false) }
    var showSleepDialog by remember { mutableStateOf(false) }
    var showLyricsEditor by remember { mutableStateOf(false) }

    var isDraggingSlider by remember { mutableStateOf(false) }
    var sliderPosition by remember { mutableFloatStateOf(0f) }

    // Back inside NowPlaying steps back from Lyrics/Queue -> Artwork -> Collapse
    BackHandler(enabled = true) {
        if (activePanel != NowPlayingPanel.ARTWORK) {
            activePanel = NowPlayingPanel.ARTWORK
        } else {
            onCollapse()
        }
    }

    val durationMs = state.durationMs.coerceAtLeast(1L)
    val displayedPositionMs = if (isDraggingSlider) sliderPosition.toLong() else state.positionMs

    if (showSpeedDialog) {
        SpeedPickerDialog(
            currentSpeed = state.playbackSpeed,
            onSelect = {
                onChangeSpeed(it)
                showSpeedDialog = false
            },
            onDismiss = { showSpeedDialog = false },
        )
    }

    if (showSleepDialog) {
        SleepTimerDialog(
            activeRemainingMs = state.sleepTimerRemainingMs,
            onSelectMinutes = {
                onSetSleepTimer(it)
                showSleepDialog = false
            },
            onDismiss = { showSleepDialog = false },
        )
    }

    if (showLyricsEditor) {
        LyricsEditorDialog(
            initialText = state.lyrics?.rawText.orEmpty(),
            onSave = {
                onSaveLyrics(it)
                showLyricsEditor = false
            },
            onDismiss = { showLyricsEditor = false },
        )
    }

    Surface(
        color = MaterialTheme.colorScheme.background,
        modifier = Modifier
            .fillMaxSize()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {},
            ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // Top bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                IconButton(onClick = onCollapse) {
                    Icon(
                        imageVector = Icons.Rounded.KeyboardArrowDown,
                        contentDescription = strings.back,
                        modifier = Modifier.size(30.dp),
                    )
                }

                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = strings.nowPlayingHeader,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        text = track.folderName,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                Row {
                    IconButton(onClick = { onEditTrack(track) }) {
                        Icon(Icons.Rounded.Edit, contentDescription = strings.editFile)
                    }
                    IconButton(onClick = { onShowTrackInfo(track) }) {
                        Icon(Icons.Rounded.Info, contentDescription = strings.trackDetails)
                    }
                }
            }

            // Panel Switcher (Artwork / Lyrics / Queue)
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(bottom = 10.dp),
            ) {
                NowPlayingPanel.entries.forEach { panel ->
                    val label = when (panel) {
                        NowPlayingPanel.ARTWORK -> strings.panelPlayer
                        NowPlayingPanel.LYRICS -> strings.panelLyrics
                        NowPlayingPanel.QUEUE -> strings.panelQueue
                    }
                    FilterChip(
                        selected = activePanel == panel,
                        onClick = { activePanel = panel },
                        label = { Text(label) },
                    )
                }
            }

            // Center content
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center,
            ) {
                when (activePanel) {
                    NowPlayingPanel.ARTWORK -> {
                        Column(
                            modifier = Modifier.fillMaxSize(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.SpaceEvenly,
                        ) {
                            AlbumArtBox(
                                artUri = track.albumArtUri,
                                contentDescription = track.title,
                                modifier = Modifier
                                    .fillMaxWidth(0.72f)
                                    .aspectRatio(1f),
                                cornerRadius = 28.dp,
                                iconSize = 68.dp,
                            )

                            Surface(
                                shape = RoundedCornerShape(20.dp),
                                color = MaterialTheme.colorScheme.surface,
                                tonalElevation = 2.dp,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(86.dp)
                                    .clip(RoundedCornerShape(20.dp))
                                    .clickable(onClick = onCycleVisualizerStyle),
                            ) {
                                Box(modifier = Modifier.fillMaxSize()) {
                                    AudioVisualizerCanvas(
                                        magnitudes = state.visualizerMagnitudes,
                                        style = visualizerStyle,
                                        isPlaying = state.isPlaying,
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .padding(horizontal = 14.dp, vertical = 10.dp),
                                    )
                                    Row(
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .padding(6.dp),
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.8f),
                                        ) {
                                            Text(
                                                text = strings.label(visualizerStyle),
                                                style = MaterialTheme.typography.labelSmall,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                            )
                                        }
                                        if (!state.isUsingLiveVisualizer) {
                                            Surface(
                                                shape = RoundedCornerShape(8.dp),
                                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.85f),
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(8.dp))
                                                    .clickable(onClick = onRequestLiveVisualizerPermission),
                                            ) {
                                                Text(
                                                    text = strings.liveSpectrum,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    NowPlayingPanel.LYRICS -> {
                        LyricsPanel(
                            state = state,
                            onSeekTo = onSeekTo,
                            onEditLyrics = { showLyricsEditor = true },
                            onImportLyricsFile = onImportLyricsFile,
                        )
                    }

                    NowPlayingPanel.QUEUE -> {
                        QueuePanel(
                            state = state,
                            onJumpToIndex = onJumpToQueueIndex,
                            onRemoveAt = onRemoveFromQueue,
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Track Title & Artist + Favorite
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = track.title,
                        style = MaterialTheme.typography.titleLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "${strings.displayArtist(track.artist)} • ${strings.displayAlbum(track.album)}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                IconButton(onClick = { onToggleFavorite(track) }) {
                    Icon(
                        imageVector = if (track.isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                        contentDescription = strings.favorites,
                        tint = if (track.isFavorite) RoseFavorite else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(26.dp),
                    )
                }
            }

            Slider(
                value = displayedPositionMs.toFloat().coerceIn(0f, durationMs.toFloat()),
                onValueChange = {
                    isDraggingSlider = true
                    sliderPosition = it
                },
                onValueChangeFinished = {
                    onSeekTo(sliderPosition.toLong())
                    isDraggingSlider = false
                },
                valueRange = 0f..durationMs.toFloat(),
                modifier = Modifier.fillMaxWidth(),
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = formatDuration(displayedPositionMs),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = formatDuration(state.durationMs),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Spacer(modifier = Modifier.height(if (layoutStyle == PlayerLayoutStyle.SPACIOUS) 14.dp else 8.dp))

            if (layoutStyle == PlayerLayoutStyle.SPACIOUS) {
                // Spacious, uncluttered layout: 5 large main playback controls with generous spacing
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(
                        onClick = onSkipPrevious,
                        modifier = Modifier.size(52.dp),
                    ) {
                        Icon(
                            Icons.Rounded.SkipPrevious,
                            contentDescription = null,
                            modifier = Modifier.size(38.dp),
                        )
                    }
                    IconButton(
                        onClick = { onSeekRelative(-10_000L) },
                        modifier = Modifier.size(48.dp),
                    ) {
                        Icon(
                            Icons.Rounded.Replay10,
                            contentDescription = null,
                            modifier = Modifier.size(30.dp),
                        )
                    }

                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primary,
                        shadowElevation = 10.dp,
                        modifier = Modifier.size(76.dp),
                    ) {
                        IconButton(onClick = onTogglePlayPause) {
                            Icon(
                                imageVector = if (state.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(40.dp),
                            )
                        }
                    }

                    IconButton(
                        onClick = { onSeekRelative(10_000L) },
                        modifier = Modifier.size(48.dp),
                    ) {
                        Icon(
                            Icons.Rounded.Forward10,
                            contentDescription = null,
                            modifier = Modifier.size(30.dp),
                        )
                    }
                    IconButton(
                        onClick = onSkipNext,
                        modifier = Modifier.size(52.dp),
                    ) {
                        Icon(
                            Icons.Rounded.SkipNext,
                            contentDescription = null,
                            modifier = Modifier.size(38.dp),
                        )
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                // Roomy secondary controls bar (Shuffle, Repeat, Speed, Equalizer, Sleep Timer)
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 2.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 14.dp),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        SpaciousActionButton(
                            icon = Icons.Rounded.Shuffle,
                            label = if (state.shuffleEnabled) "ON" else "OFF",
                            active = state.shuffleEnabled,
                            onClick = onToggleShuffle,
                        )
                        val repeatIcon = when (state.repeatMode) {
                            RepeatModeUi.ONE -> Icons.Rounded.RepeatOne
                            else -> Icons.Rounded.Repeat
                        }
                        SpaciousActionButton(
                            icon = repeatIcon,
                            label = when (state.repeatMode) {
                                RepeatModeUi.OFF -> "—"
                                RepeatModeUi.ALL -> "∞"
                                RepeatModeUi.ONE -> "1"
                            },
                            active = state.repeatMode != RepeatModeUi.OFF,
                            onClick = onCycleRepeat,
                        )
                        SpaciousActionButton(
                            icon = Icons.Rounded.Speed,
                            label = String.format(Locale.US, "%.2gx", state.playbackSpeed),
                            active = state.playbackSpeed != 1.0f,
                            onClick = { showSpeedDialog = true },
                        )
                        SpaciousActionButton(
                            icon = Icons.Rounded.Equalizer,
                            label = strings.equalizerLabel,
                            active = state.equalizer.enabled,
                            onClick = onOpenEqualizer,
                        )
                        SpaciousActionButton(
                            icon = Icons.Rounded.Bedtime,
                            label = state.sleepTimerRemainingMs?.let { formatDuration(it) } ?: strings.sleepTimerLabel,
                            active = state.sleepTimerRemainingMs != null,
                            onClick = { showSleepDialog = true },
                        )
                    }
                }
            } else {
                // Classic Compact Layout
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = onToggleShuffle) {
                        Icon(
                            imageVector = Icons.Rounded.Shuffle,
                            contentDescription = strings.shufflePlay,
                            tint = if (state.shuffleEnabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    IconButton(onClick = onSkipPrevious) {
                        Icon(Icons.Rounded.SkipPrevious, contentDescription = null, modifier = Modifier.size(32.dp))
                    }
                    IconButton(onClick = { onSeekRelative(-10_000L) }) {
                        Icon(Icons.Rounded.Replay10, contentDescription = null)
                    }

                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primary,
                        shadowElevation = 8.dp,
                        modifier = Modifier.size(66.dp),
                    ) {
                        IconButton(onClick = onTogglePlayPause) {
                            Icon(
                                imageVector = if (state.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(34.dp),
                            )
                        }
                    }

                    IconButton(onClick = { onSeekRelative(10_000L) }) {
                        Icon(Icons.Rounded.Forward10, contentDescription = null)
                    }
                    IconButton(onClick = onSkipNext) {
                        Icon(Icons.Rounded.SkipNext, contentDescription = null, modifier = Modifier.size(32.dp))
                    }
                    IconButton(onClick = onCycleRepeat) {
                        val (icon, tint) = when (state.repeatMode) {
                            RepeatModeUi.OFF -> Icons.Rounded.Repeat to MaterialTheme.colorScheme.onSurfaceVariant
                            RepeatModeUi.ALL -> Icons.Rounded.Repeat to MaterialTheme.colorScheme.primary
                            RepeatModeUi.ONE -> Icons.Rounded.RepeatOne to MaterialTheme.colorScheme.primary
                        }
                        Icon(icon, contentDescription = strings.label(state.repeatMode), tint = tint)
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 14.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                ) {
                    UtilityPill(
                        icon = Icons.Rounded.Speed,
                        label = String.format(Locale.US, "%.2gx", state.playbackSpeed),
                        active = state.playbackSpeed != 1.0f,
                        onClick = { showSpeedDialog = true },
                    )
                    UtilityPill(
                        icon = Icons.Rounded.Equalizer,
                        label = strings.equalizerLabel,
                        active = state.equalizer.enabled,
                        onClick = onOpenEqualizer,
                    )
                    UtilityPill(
                        icon = Icons.Rounded.Bedtime,
                        label = state.sleepTimerRemainingMs?.let { formatDuration(it) } ?: strings.sleepTimerLabel,
                        active = state.sleepTimerRemainingMs != null,
                        onClick = { showSleepDialog = true },
                    )
                    UtilityPill(
                        icon = Icons.Rounded.Lyrics,
                        label = strings.lyricsLabel,
                        active = activePanel == NowPlayingPanel.LYRICS,
                        onClick = {
                            activePanel = if (activePanel == NowPlayingPanel.LYRICS) {
                                NowPlayingPanel.ARTWORK
                            } else {
                                NowPlayingPanel.LYRICS
                            }
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun SpaciousActionButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    active: Boolean,
    onClick: () -> Unit,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier
            .clip(RoundedCornerShape(14.dp))
            .background(
                if (active) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f) else Color.Transparent,
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 8.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(22.dp),
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
        )
    }
}

@Composable
private fun UtilityPill(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    active: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (active) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)
        },
        modifier = Modifier
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(16.dp),
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

@Composable
private fun LyricsPanel(
    state: PlayerUiState,
    onSeekTo: (Long) -> Unit,
    onEditLyrics: () -> Unit,
    onImportLyricsFile: () -> Unit,
) {
    val strings = LocalOnsStrings.current
    val lyrics = state.lyrics
    val listState = rememberLazyListState()
    val activeIndex = remember(lyrics, state.positionMs) {
        if (lyrics != null && lyrics.isSynced) {
            LyricsParser.findActiveLineIndex(lyrics.lines, state.positionMs)
        } else {
            -1
        }
    }

    LaunchedEffect(activeIndex) {
        if (activeIndex >= 0) {
            listState.animateScrollToItem((activeIndex - 2).coerceAtLeast(0))
        }
    }

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 2.dp,
        modifier = Modifier.fillMaxSize(),
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = lyrics?.sourceLabel?.let { strings.displayLyricsSource(it) } ?: strings.noLyricsYet,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
                Row {
                    IconButton(onClick = onImportLyricsFile) {
                        Icon(Icons.Rounded.UploadFile, contentDescription = strings.importLrc)
                    }
                    IconButton(onClick = onEditLyrics) {
                        Icon(Icons.Rounded.Edit, contentDescription = strings.editLyricsTitle)
                    }
                }
            }

            if (lyrics == null || lyrics.lines.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(20.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            text = strings.noEmbeddedLyrics,
                            style = MaterialTheme.typography.titleMedium,
                            textAlign = TextAlign.Center,
                        )
                        Text(
                            text = strings.noEmbeddedLyricsSub,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            FilledTonalButton(onClick = onImportLyricsFile) { Text(strings.importLrc) }
                            OutlinedButton(onClick = onEditLyrics) { Text(strings.addText) }
                        }
                    }
                }
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 18.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    itemsIndexed(lyrics.lines) { idx, line ->
                        val isActive = idx == activeIndex
                        Text(
                            text = line.text,
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontSize = if (isActive) 20.sp else 16.sp,
                                lineHeight = 30.sp,
                                fontWeight = if (isActive) FontWeight.Bold else FontWeight.Normal,
                            ),
                            color = when {
                                isActive -> MaterialTheme.colorScheme.primary
                                lyrics.isSynced -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f)
                                else -> MaterialTheme.colorScheme.onSurface
                            },
                            textAlign = TextAlign.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable(enabled = line.timestampMs != null) {
                                    line.timestampMs?.let(onSeekTo)
                                }
                                .padding(vertical = 4.dp, horizontal = 6.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun QueuePanel(
    state: PlayerUiState,
    onJumpToIndex: (Int) -> Unit,
    onRemoveAt: (Int) -> Unit,
) {
    val strings = LocalOnsStrings.current
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 2.dp,
        modifier = Modifier.fillMaxSize(),
    ) {
        if (state.queue.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(strings.queueEmpty, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                itemsIndexed(state.queue) { idx, item ->
                    val isCurrent = idx == state.currentQueueIndex
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (isCurrent) {
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)
                        } else {
                            Color.Transparent
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { onJumpToIndex(idx) },
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (isCurrent) {
                                Icon(
                                    imageVector = Icons.Rounded.GraphicEq,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp),
                                )
                            } else {
                                Text(
                                    text = "${idx + 1}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.width(20.dp),
                                )
                            }
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = item.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = if (isCurrent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = strings.displayArtist(item.artist),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                )
                            }
                            if (!isCurrent) {
                                IconButton(onClick = { onRemoveAt(idx) }) {
                                    Icon(Icons.Rounded.Close, contentDescription = null, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SpeedPickerDialog(
    currentSpeed: Float,
    onSelect: (Float) -> Unit,
    onDismiss: () -> Unit,
) {
    val strings = LocalOnsStrings.current
    val speeds = listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 1.75f, 2.0f)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(strings.playbackSpeedTitle, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = strings.playbackSpeedHint,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                speeds.chunked(3).forEach { row ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        row.forEach { spd ->
                            FilterChip(
                                selected = kotlin.math.abs(currentSpeed - spd) < 0.05f,
                                onClick = { onSelect(spd) },
                                label = { Text(String.format(Locale.US, "%.2gx", spd)) },
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(strings.close) }
        },
    )
}

@Composable
private fun SleepTimerDialog(
    activeRemainingMs: Long?,
    onSelectMinutes: (Int?) -> Unit,
    onDismiss: () -> Unit,
) {
    val strings = LocalOnsStrings.current
    val options = listOf(5, 10, 15, 30, 45, 60)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(strings.sleepTimerTitle, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (activeRemainingMs != null) {
                    Text(
                        text = strings.remainingTime(formatDuration(activeRemainingMs)),
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold,
                    )
                }
                options.chunked(3).forEach { row ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        row.forEach { mins ->
                            FilledTonalButton(
                                onClick = { onSelectMinutes(mins) },
                                modifier = Modifier.weight(1f),
                                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 8.dp),
                            ) {
                                Text(strings.minutesShort(mins))
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (activeRemainingMs != null) {
                TextButton(onClick = { onSelectMinutes(null) }) {
                    Text(strings.cancelTimer, color = MaterialTheme.colorScheme.error)
                }
            }
            TextButton(onClick = onDismiss) { Text(strings.close) }
        },
    )
}

@Composable
private fun LyricsEditorDialog(
    initialText: String,
    onSave: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val strings = LocalOnsStrings.current
    var text by remember { mutableStateOf(initialText) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(strings.editLyricsTitle, fontWeight = FontWeight.Bold) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                placeholder = { Text(strings.editLyricsHint) },
                minLines = 6,
                maxLines = 10,
                shape = RoundedCornerShape(14.dp),
            )
        },
        confirmButton = {
            Button(onClick = { onSave(text) }) { Text(strings.save) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(strings.cancel) }
        },
    )
}
