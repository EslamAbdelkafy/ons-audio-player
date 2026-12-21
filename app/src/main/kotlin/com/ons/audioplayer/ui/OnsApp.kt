package com.ons.audioplayer.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.ons.audioplayer.model.MainDestination
import com.ons.audioplayer.model.ThemeMode
import com.ons.audioplayer.model.Track
import com.ons.audioplayer.model.VisualizerStyle
import com.ons.audioplayer.ui.components.AddToPlaylistSheet
import com.ons.audioplayer.ui.components.EqualizerSheet
import com.ons.audioplayer.ui.components.MiniPlayerBar
import com.ons.audioplayer.ui.components.TrackInfoDialog
import com.ons.audioplayer.ui.screens.LibraryScreen
import com.ons.audioplayer.ui.screens.NowPlayingScreen
import com.ons.audioplayer.ui.screens.PlaylistsScreen
import com.ons.audioplayer.ui.screens.SettingsScreen
import com.ons.audioplayer.ui.theme.OnsTheme
import com.ons.audioplayer.viewmodel.OnsViewModel

@Composable
fun OnsApp(viewModel: OnsViewModel = viewModel()) {
    val context = LocalContext.current
    val preferences by viewModel.preferences.collectAsStateWithLifecycle()
    val allTracks by viewModel.allTracks.collectAsStateWithLifecycle()
    val filteredTracks by viewModel.filteredTracks.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val isScanning by viewModel.isScanning.collectAsStateWithLifecycle()
    val playlists by viewModel.playlists.collectAsStateWithLifecycle()
    val importedSources by viewModel.importedSources.collectAsStateWithLifecycle()
    val playerState by viewModel.playerState.collectAsStateWithLifecycle()
    val dynamicAccent by viewModel.dynamicAccentColor.collectAsStateWithLifecycle()
    val statusMessage by viewModel.statusMessage.collectAsStateWithLifecycle()

    val audioPermission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        Manifest.permission.READ_MEDIA_AUDIO
    } else {
        Manifest.permission.READ_EXTERNAL_STORAGE
    }

    var hasAudioPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, audioPermission) == PackageManager.PERMISSION_GRANTED,
        )
    }

    val permissionsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
    ) { results ->
        val grantedAudio = results[audioPermission]
            ?: (ContextCompat.checkSelfPermission(context, audioPermission) == PackageManager.PERMISSION_GRANTED)
        hasAudioPermission = grantedAudio
        if (grantedAudio) {
            viewModel.scanLibrary()
        }
        if (results[Manifest.permission.RECORD_AUDIO] == true) {
            viewModel.onRecordAudioPermissionGranted()
        }
    }

    val recordAudioLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            viewModel.onRecordAudioPermissionGranted()
        }
    }

    val folderPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree(),
    ) { uri ->
        if (uri != null) viewModel.importFolder(uri)
    }

    val filesPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments(),
    ) { uris ->
        if (uris.isNotEmpty()) viewModel.importAudioFiles(uris)
    }

    val lyricsPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) viewModel.importLyricsFileForCurrentTrack(uri)
    }

    LaunchedEffect(Unit) {
        val toRequest = mutableListOf<String>()
        if (!hasAudioPermission) toRequest.add(audioPermission)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            toRequest.add(Manifest.permission.POST_NOTIFICATIONS)
        }
        if (toRequest.isNotEmpty()) {
            permissionsLauncher.launch(toRequest.toTypedArray())
        }
    }

    var destination by remember { mutableStateOf(MainDestination.LIBRARY) }
    var isPlayerExpanded by remember { mutableStateOf(false) }
    var showEqualizer by remember { mutableStateOf(false) }
    var infoTrack by remember { mutableStateOf<Track?>(null) }
    var playlistPickerTrack by remember { mutableStateOf<Track?>(null) }

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(statusMessage) {
        statusMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.clearStatusMessage()
        }
    }

    BackHandler(enabled = isPlayerExpanded) {
        isPlayerExpanded = false
    }

    OnsTheme(
        themeMode = preferences.themeMode,
        dynamicAccentColor = dynamicAccent,
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            Scaffold(
                containerColor = MaterialTheme.colorScheme.background,
                snackbarHost = { SnackbarHost(snackbarHostState) },
                bottomBar = {
                    Column {
                        playerState.currentTrack?.let { current ->
                            MiniPlayerBar(
                                track = current,
                                isPlaying = playerState.isPlaying,
                                positionMs = playerState.positionMs,
                                durationMs = playerState.durationMs,
                                onExpand = { isPlayerExpanded = true },
                                onTogglePlayPause = viewModel::togglePlayPause,
                                onSkipNext = viewModel::skipNext,
                            )
                        }

                        NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                            MainDestination.entries.forEach { dest ->
                                val icon = when (dest) {
                                    MainDestination.LIBRARY -> Icons.Rounded.LibraryMusic
                                    MainDestination.PLAYLISTS -> Icons.AutoMirrored.Rounded.QueueMusic
                                    MainDestination.SETTINGS -> Icons.Rounded.Settings
                                }
                                NavigationBarItem(
                                    selected = destination == dest,
                                    onClick = { destination = dest },
                                    icon = { Icon(icon, contentDescription = dest.labelAr) },
                                    label = { Text(dest.labelAr) },
                                )
                            }
                        }
                    }
                },
            ) { innerPadding ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                ) {
                    when (destination) {
                        MainDestination.LIBRARY -> LibraryScreen(
                            tracks = filteredTracks,
                            currentTrackId = playerState.currentTrack?.id,
                            isPlaying = playerState.isPlaying,
                            isScanning = isScanning,
                            hasAudioPermission = hasAudioPermission,
                            searchQuery = searchQuery,
                            sortOption = preferences.sortOption,
                            themeMode = preferences.themeMode,
                            onSearchChange = viewModel::updateSearchQuery,
                            onSortChange = viewModel::setSortOption,
                            onToggleQuickTheme = {
                                val next = if (preferences.themeMode == ThemeMode.LIGHT) ThemeMode.DARK else ThemeMode.LIGHT
                                viewModel.setThemeMode(next)
                            },
                            onRequestPermission = { permissionsLauncher.launch(arrayOf(audioPermission)) },
                            onRescan = viewModel::scanLibrary,
                            onImportFolder = { folderPickerLauncher.launch(null) },
                            onImportFiles = { filesPickerLauncher.launch(arrayOf("audio/*")) },
                            onPlayQueue = { list, idx -> viewModel.playQueue(list, idx) },
                            onPlayShuffled = { list -> viewModel.playShuffled(list) },
                            onToggleFavorite = viewModel::toggleFavorite,
                            onAddToQueue = viewModel::addToQueue,
                            onAddToPlaylist = { playlistPickerTrack = it },
                            onShowTrackInfo = { infoTrack = it },
                        )

                        MainDestination.PLAYLISTS -> PlaylistsScreen(
                            allTracks = allTracks,
                            playlists = playlists,
                            currentTrackId = playerState.currentTrack?.id,
                            isPlaying = playerState.isPlaying,
                            onCreatePlaylist = viewModel::createPlaylist,
                            onRenamePlaylist = viewModel::renamePlaylist,
                            onDeletePlaylist = viewModel::deletePlaylist,
                            onRemoveTrackFromPlaylist = viewModel::removeTrackFromPlaylist,
                            onPlayQueue = { list, idx -> viewModel.playQueue(list, idx) },
                            onToggleFavorite = viewModel::toggleFavorite,
                            onAddToQueue = viewModel::addToQueue,
                            onAddToPlaylist = { playlistPickerTrack = it },
                            onShowTrackInfo = { infoTrack = it },
                        )

                        MainDestination.SETTINGS -> SettingsScreen(
                            preferences = preferences,
                            importedSources = importedSources,
                            isLiveVisualizer = playerState.isUsingLiveVisualizer,
                            onSelectTheme = viewModel::setThemeMode,
                            onSelectVisualizerStyle = viewModel::setVisualizerStyle,
                            onToggleHideShortClips = viewModel::setHideShortClips,
                            onRescanLibrary = viewModel::scanLibrary,
                            onImportFolder = { folderPickerLauncher.launch(null) },
                            onRemoveSource = viewModel::removeImportedSource,
                            onOpenEqualizer = { showEqualizer = true },
                            onRequestLiveVisualizerPermission = {
                                recordAudioLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            },
                        )
                    }
                }
            }

            // Full-screen Now Playing Overlay
            AnimatedVisibility(
                visible = isPlayerExpanded && playerState.currentTrack != null,
                enter = slideInVertically(initialOffsetY = { it }),
                exit = slideOutVertically(targetOffsetY = { it }),
            ) {
                NowPlayingScreen(
                    state = playerState,
                    visualizerStyle = preferences.visualizerStyle,
                    onCollapse = { isPlayerExpanded = false },
                    onTogglePlayPause = viewModel::togglePlayPause,
                    onSkipNext = viewModel::skipNext,
                    onSkipPrevious = viewModel::skipPrevious,
                    onSeekTo = viewModel::seekTo,
                    onSeekRelative = viewModel::seekRelative,
                    onToggleShuffle = viewModel::toggleShuffle,
                    onCycleRepeat = viewModel::cycleRepeatMode,
                    onToggleFavorite = viewModel::toggleFavorite,
                    onChangeSpeed = viewModel::setPlaybackSpeed,
                    onOpenEqualizer = { showEqualizer = true },
                    onCycleVisualizerStyle = {
                        val entries = VisualizerStyle.entries
                        val next = entries[(entries.indexOf(preferences.visualizerStyle) + 1) % entries.size]
                        viewModel.setVisualizerStyle(next)
                    },
                    onRequestLiveVisualizerPermission = {
                        recordAudioLauncher.launch(Manifest.permission.RECORD_AUDIO)
                    },
                    onSetSleepTimer = viewModel::setSleepTimer,
                    onSaveLyrics = viewModel::saveCustomLyricsForCurrentTrack,
                    onImportLyricsFile = { lyricsPickerLauncher.launch(arrayOf("text/*", "application/octet-stream")) },
                    onJumpToQueueIndex = viewModel::jumpToQueueIndex,
                    onRemoveFromQueue = viewModel::removeFromQueue,
                    onShowTrackInfo = { infoTrack = it },
                )
            }

            // Equalizer Sheet
            if (showEqualizer) {
                EqualizerSheet(
                    state = playerState.equalizer,
                    onToggleEnabled = viewModel::setEqualizerEnabled,
                    onSelectPreset = viewModel::applyEqualizerPreset,
                    onBandChange = viewModel::setEqualizerBand,
                    onBassBoostChange = viewModel::setBassBoost,
                    onDismiss = { showEqualizer = false },
                )
            }

            // ID3 Info Dialog
            infoTrack?.let { track ->
                TrackInfoDialog(
                    track = track,
                    onDismiss = { infoTrack = null },
                )
            }

            // Add to Playlist Sheet
            playlistPickerTrack?.let { track ->
                AddToPlaylistSheet(
                    track = track,
                    playlists = playlists,
                    onSelectPlaylist = { pid -> viewModel.addTrackToPlaylist(pid, track) },
                    onCreatePlaylist = viewModel::createPlaylist,
                    onDismiss = { playlistPickerTrack = null },
                )
            }
        }
    }
}
