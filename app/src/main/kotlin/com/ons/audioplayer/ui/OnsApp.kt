package com.ons.audioplayer.ui

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.ons.audioplayer.model.MainDestination
import com.ons.audioplayer.model.ThemeMode
import com.ons.audioplayer.model.Track
import com.ons.audioplayer.model.VisualizerStyle
import com.ons.audioplayer.ui.components.AddToPlaylistSheet
import com.ons.audioplayer.ui.components.DeleteConfirmDialog
import com.ons.audioplayer.ui.components.DynamicIslandPill
import com.ons.audioplayer.ui.components.EditTrackDialog
import com.ons.audioplayer.ui.components.EqualizerSheet
import com.ons.audioplayer.ui.components.MiniPlayerBar
import com.ons.audioplayer.ui.components.TrackInfoDialog
import com.ons.audioplayer.ui.i18n.LocalOnsStrings
import com.ons.audioplayer.ui.screens.LibraryScreen
import com.ons.audioplayer.ui.screens.NowPlayingScreen
import com.ons.audioplayer.ui.screens.PlaylistsScreen
import com.ons.audioplayer.ui.screens.SettingsScreen
import com.ons.audioplayer.ui.theme.OnsTheme
import com.ons.audioplayer.viewmodel.OnsViewModel
import com.ons.audioplayer.viewmodel.PendingFileAction

@Composable
fun OnsApp(viewModel: OnsViewModel = viewModel()) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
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
    val pendingFileAction by viewModel.pendingFileAction.collectAsStateWithLifecycle()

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

    var hasNotificationPermission by remember {
        mutableStateOf(
            Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED,
        )
    }

    var hasOverlayPermission by remember {
        mutableStateOf(Settings.canDrawOverlays(context))
    }

    // Re-check permissions when returning from Android System Settings (Overlay / Notifications)
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasAudioPermission = ContextCompat.checkSelfPermission(context, audioPermission) == PackageManager.PERMISSION_GRANTED
                hasNotificationPermission = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                    ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
                val overlayNow = Settings.canDrawOverlays(context)
                if (overlayNow && !hasOverlayPermission) {
                    viewModel.setFloatingIslandEnabled(true)
                }
                hasOverlayPermission = overlayNow
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val permissionsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
    ) { results ->
        val grantedAudio = results[audioPermission]
            ?: (ContextCompat.checkSelfPermission(context, audioPermission) == PackageManager.PERMISSION_GRANTED)
        hasAudioPermission = grantedAudio
        if (grantedAudio) viewModel.scanLibrary()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            hasNotificationPermission = results[Manifest.permission.POST_NOTIFICATIONS]
                ?: (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED)
        }
        if (results[Manifest.permission.RECORD_AUDIO] == true) {
            viewModel.onRecordAudioPermissionGranted()
        }
    }

    val recordAudioLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) viewModel.onRecordAudioPermissionGranted()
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

    // Android 11+ MediaStore Write / Delete consent launcher
    val intentSenderLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult(),
    ) { result ->
        viewModel.onFileConsentResult(result.resultCode == Activity.RESULT_OK)
    }

    LaunchedEffect(pendingFileAction) {
        val action = pendingFileAction ?: return@LaunchedEffect
        val sender = when (action) {
            is PendingFileAction.Delete -> action.intentSender
            is PendingFileAction.Edit -> action.intentSender
        }
        runCatching {
            intentSenderLauncher.launch(IntentSenderRequest.Builder(sender).build())
        }.onFailure {
            viewModel.onFileConsentResult(false)
        }
    }

    LaunchedEffect(Unit) {
        val toRequest = mutableListOf<String>()
        if (!hasAudioPermission) toRequest.add(audioPermission)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !hasNotificationPermission) {
            toRequest.add(Manifest.permission.POST_NOTIFICATIONS)
        }
        if (toRequest.isNotEmpty()) {
            permissionsLauncher.launch(toRequest.toTypedArray())
        }
    }

    // Full navigation history stack for bottom tabs so Back always steps to the previous screen
    val backStack = remember { mutableStateListOf(MainDestination.LIBRARY) }
    val currentDestination = backStack.lastOrNull() ?: MainDestination.LIBRARY

    fun navigateTo(dest: MainDestination) {
        if (dest == currentDestination) return
        backStack.remove(dest)
        backStack.add(dest)
    }

    var isPlayerExpanded by remember { mutableStateOf(false) }
    var showEqualizer by remember { mutableStateOf(false) }
    var infoTrack by remember { mutableStateOf<Track?>(null) }
    var editingTrack by remember { mutableStateOf<Track?>(null) }
    var deletingTracks by remember { mutableStateOf<List<Track>?>(null) }
    var playlistPickerTracks by remember { mutableStateOf<List<Track>?>(null) }
    var lastBackPressTime by remember { mutableLongStateOf(0L) }

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(statusMessage) {
        statusMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.clearStatusMessage()
        }
    }

    OnsTheme(
        language = preferences.language,
        themeMode = preferences.themeMode,
        dynamicAccentColor = dynamicAccent,
    ) {
        val strings = LocalOnsStrings.current

        // Root Back Handler: step back through overlays -> tab history -> double-back confirmation
        BackHandler(enabled = true) {
            when {
                showEqualizer -> showEqualizer = false
                infoTrack != null -> infoTrack = null
                editingTrack != null -> editingTrack = null
                deletingTracks != null -> deletingTracks = null
                playlistPickerTracks != null -> playlistPickerTracks = null
                isPlayerExpanded -> isPlayerExpanded = false
                backStack.size > 1 -> backStack.removeAt(backStack.lastIndex)
                currentDestination != MainDestination.LIBRARY -> {
                    backStack.clear()
                    backStack.add(MainDestination.LIBRARY)
                }
                else -> {
                    val now = System.currentTimeMillis()
                    if (now - lastBackPressTime < 2_000L) {
                        (context as? Activity)?.finish()
                    } else {
                        lastBackPressTime = now
                        viewModel.showTransientMessage(strings.pressBackAgainToExit)
                    }
                }
            }
        }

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
                                    selected = currentDestination == dest,
                                    onClick = { navigateTo(dest) },
                                    icon = { Icon(icon, contentDescription = strings.label(dest)) },
                                    label = { Text(strings.label(dest)) },
                                )
                            }
                        }
                    }
                },
            ) { innerPadding ->
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                ) {
                    // In-App Dynamic Island Pill
                    val activeTrack = playerState.currentTrack
                    if (preferences.inAppIslandEnabled && activeTrack != null && !isPlayerExpanded) {
                        DynamicIslandPill(
                            track = activeTrack,
                            isPlaying = playerState.isPlaying,
                            positionMs = playerState.positionMs,
                            durationMs = playerState.durationMs,
                            magnitudes = playerState.visualizerMagnitudes,
                            onTogglePlayPause = viewModel::togglePlayPause,
                            onSkipNext = viewModel::skipNext,
                            onSkipPrevious = viewModel::skipPrevious,
                            onOpenFullPlayer = { isPlayerExpanded = true },
                        )
                    }

                    Box(modifier = Modifier.weight(1f)) {
                        when (currentDestination) {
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
                                onAddTracksToQueue = viewModel::addTracksToQueue,
                                onAddTracksToPlaylist = { playlistPickerTracks = it },
                                onShowTrackInfo = { infoTrack = it },
                                onEditTrack = { editingTrack = it },
                                onDeleteTracks = { deletingTracks = it },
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
                                onAddTracksToQueue = viewModel::addTracksToQueue,
                                onAddTracksToPlaylist = { playlistPickerTracks = it },
                                onShowTrackInfo = { infoTrack = it },
                                onEditTrack = { editingTrack = it },
                                onDeleteTracks = { deletingTracks = it },
                            )

                            MainDestination.SETTINGS -> SettingsScreen(
                                preferences = preferences,
                                importedSources = importedSources,
                                isLiveVisualizer = playerState.isUsingLiveVisualizer,
                                hasNotificationPermission = hasNotificationPermission,
                                hasOverlayPermission = hasOverlayPermission,
                                onSelectLanguage = viewModel::setLanguage,
                                onSelectTheme = viewModel::setThemeMode,
                                onSelectPlayerLayout = viewModel::setPlayerLayoutStyle,
                                onSelectVisualizerStyle = viewModel::setVisualizerStyle,
                                onToggleInAppIsland = viewModel::setInAppIslandEnabled,
                                onToggleFloatingIsland = viewModel::setFloatingIslandEnabled,
                                onRequestOverlayPermission = {
                                    val intent = Intent(
                                        Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                        Uri.parse("package:${context.packageName}"),
                                    )
                                    runCatching { context.startActivity(intent) }
                                },
                                onRequestNotificationPermission = {
                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                        permissionsLauncher.launch(arrayOf(Manifest.permission.POST_NOTIFICATIONS))
                                    } else {
                                        val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                                            putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                                        }
                                        runCatching { context.startActivity(intent) }
                                    }
                                },
                                onToggleHideShortClips = viewModel::setHideShortClips,
                                onToggleHideWhatsApp = viewModel::setHideWhatsAppAudio,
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
                    layoutStyle = preferences.playerLayoutStyle,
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
                    onEditTrack = { editingTrack = it },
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

            // Rename & Edit File Dialog
            editingTrack?.let { track ->
                EditTrackDialog(
                    track = track,
                    onSave = { fileName, title, artist, album ->
                        editingTrack = null
                        viewModel.editTrackMetadataAndRename(track, fileName, title, artist, album)
                    },
                    onDismiss = { editingTrack = null },
                )
            }

            // Delete Confirmation Dialog
            deletingTracks?.let { targets ->
                DeleteConfirmDialog(
                    tracks = targets,
                    onConfirm = {
                        deletingTracks = null
                        viewModel.deleteTracks(targets)
                    },
                    onDismiss = { deletingTracks = null },
                )
            }

            // Add 1 or Multiple Tracks to Playlist Sheet
            playlistPickerTracks?.let { targets ->
                AddToPlaylistSheet(
                    tracks = targets,
                    playlists = playlists,
                    onSelectPlaylist = { pid -> viewModel.addTracksToPlaylist(pid, targets) },
                    onCreatePlaylist = viewModel::createPlaylist,
                    onDismiss = { playlistPickerTracks = null },
                )
            }
        }
    }
}
