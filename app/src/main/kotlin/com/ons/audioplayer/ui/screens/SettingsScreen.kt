package com.ons.audioplayer.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.ons.audioplayer.data.OnsDatabase
import com.ons.audioplayer.data.UserPreferences
import com.ons.audioplayer.model.AppLanguage
import com.ons.audioplayer.model.PlayerLayoutStyle
import com.ons.audioplayer.model.ThemeMode
import com.ons.audioplayer.model.VisualizerStyle
import com.ons.audioplayer.ui.i18n.LocalOnsStrings

@Composable
fun SettingsScreen(
    preferences: UserPreferences,
    importedSources: List<OnsDatabase.ImportedSource>,
    isLiveVisualizer: Boolean,
    hasNotificationPermission: Boolean,
    hasOverlayPermission: Boolean,
    onSelectLanguage: (AppLanguage) -> Unit,
    onSelectTheme: (ThemeMode) -> Unit,
    onSelectPlayerLayout: (PlayerLayoutStyle) -> Unit,
    onSelectVisualizerStyle: (VisualizerStyle) -> Unit,
    onToggleInAppIsland: (Boolean) -> Unit,
    onToggleFloatingIsland: (Boolean) -> Unit,
    onRequestOverlayPermission: () -> Unit,
    onRequestNotificationPermission: () -> Unit,
    onToggleHideShortClips: (Boolean) -> Unit,
    onToggleHideWhatsApp: (Boolean) -> Unit,
    onRescanLibrary: () -> Unit,
    onImportFolder: () -> Unit,
    onRemoveSource: (String) -> Unit,
    onOpenEqualizer: () -> Unit,
    onRequestLiveVisualizerPermission: () -> Unit,
) {
    val strings = LocalOnsStrings.current

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 140.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            Text(strings.settingsTitle, style = MaterialTheme.typography.headlineMedium)
        }

        // Language Selection
        item {
            SettingsCard(title = strings.languageSection) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    FilterChip(
                        selected = preferences.language == AppLanguage.ARABIC,
                        onClick = { onSelectLanguage(AppLanguage.ARABIC) },
                        label = { Text(strings.arabicLabel) },
                        modifier = Modifier.weight(1f),
                    )
                    FilterChip(
                        selected = preferences.language == AppLanguage.ENGLISH,
                        onClick = { onSelectLanguage(AppLanguage.ENGLISH) },
                        label = { Text(strings.englishLabel) },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }

        // Notifications & Dynamic Island
        item {
            SettingsCard(title = strings.dynamicIslandSection) {
                // Notification status
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(strings.notificationsTitle, style = MaterialTheme.typography.titleSmall)
                        Text(
                            text = if (hasNotificationPermission) strings.notificationsGrantedSub else strings.notificationsDeniedSub,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (!hasNotificationPermission) {
                        Spacer(Modifier.width(8.dp))
                        FilledTonalButton(onClick = onRequestNotificationPermission) {
                            Icon(Icons.Rounded.NotificationsActive, null)
                            Spacer(Modifier.width(4.dp))
                            Text(strings.enableNotifications)
                        }
                    }
                }

                HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp))

                // In-app Dynamic Island
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(strings.inAppIslandTitle, style = MaterialTheme.typography.titleSmall)
                        Text(
                            text = strings.inAppIslandSub,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = preferences.inAppIslandEnabled,
                        onCheckedChange = onToggleInAppIsland,
                    )
                }

                HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp))

                // System-wide Floating Dynamic Island
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(strings.floatingIslandTitle, style = MaterialTheme.typography.titleSmall)
                        Text(
                            text = strings.floatingIslandSub,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = preferences.floatingIslandEnabled && hasOverlayPermission,
                        onCheckedChange = { wantEnable ->
                            if (wantEnable && !hasOverlayPermission) {
                                onRequestOverlayPermission()
                            } else {
                                onToggleFloatingIsland(wantEnable)
                            }
                        },
                    )
                }

                if (!hasOverlayPermission) {
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = onRequestOverlayPermission,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(strings.grantOverlayPermission)
                    }
                }
            }
        }

        // Theme Mode
        item {
            SettingsCard(title = strings.themeSection) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    ThemeMode.entries.forEach { mode ->
                        FilterChip(
                            selected = preferences.themeMode == mode,
                            onClick = { onSelectTheme(mode) },
                            label = { Text(strings.label(mode)) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }

        // Now Playing Controls Layout Style (Spacious vs Compact)
        item {
            SettingsCard(title = strings.playerLayoutSection) {
                Text(
                    text = strings.playerLayoutHint,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    PlayerLayoutStyle.entries.forEach { layout ->
                        FilterChip(
                            selected = preferences.playerLayoutStyle == layout,
                            onClick = { onSelectPlayerLayout(layout) },
                            label = { Text(strings.label(layout)) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }

        // Visualizer & Equalizer
        item {
            SettingsCard(title = strings.audioAndVisualSection) {
                Text(
                    text = strings.visualizerStyleLabel,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    VisualizerStyle.entries.forEach { style ->
                        FilterChip(
                            selected = preferences.visualizerStyle == style,
                            onClick = { onSelectVisualizerStyle(style) },
                            label = { Text(strings.label(style)) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    FilledTonalButton(
                        onClick = onOpenEqualizer,
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(Icons.Rounded.Equalizer, null)
                        Spacer(Modifier.width(6.dp))
                        Text(strings.openEqualizer)
                    }
                    if (!isLiveVisualizer) {
                        OutlinedButton(
                            onClick = onRequestLiveVisualizerPermission,
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(Icons.Rounded.GraphicEq, null)
                            Spacer(Modifier.width(6.dp))
                            Text(strings.enableLiveSpectrum)
                        }
                    }
                }
            }
        }

        // Library Options
        item {
            SettingsCard(title = strings.librarySection) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(strings.hideShortClipsTitle, style = MaterialTheme.typography.titleSmall)
                        Text(
                            text = strings.hideShortClipsSub,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = preferences.hideShortClips,
                        onCheckedChange = onToggleHideShortClips,
                    )
                }
                HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(strings.hideWhatsAppTitle, style = MaterialTheme.typography.titleSmall)
                        Text(
                            text = strings.hideWhatsAppSub,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = preferences.hideWhatsAppAudio,
                        onCheckedChange = onToggleHideWhatsApp,
                    )
                }
                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    FilledTonalButton(
                        onClick = onImportFolder,
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(Icons.Rounded.CreateNewFolder, null)
                        Spacer(Modifier.width(6.dp))
                        Text(strings.importFolder)
                    }
                    OutlinedButton(
                        onClick = onRescanLibrary,
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(Icons.Rounded.Refresh, null)
                        Spacer(Modifier.width(6.dp))
                        Text(strings.rescan)
                    }
                }
            }
        }

        // Imported Folders / Files list
        if (importedSources.isNotEmpty()) {
            item {
                Text(
                    text = strings.importedSourcesTitle(importedSources.size),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            items(importedSources, key = { it.uri }) { src ->
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surface,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(src.displayName, style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = if (src.sourceType == "FOLDER") strings.importedFolderType else strings.importedFileType,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        IconButton(onClick = { onRemoveSource(src.uri) }) {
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

        // About Card
        item {
            SettingsCard(title = strings.aboutSection) {
                Text(
                    text = strings.aboutDesc,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = strings.versionLabel,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}

@Composable
private fun SettingsCard(
    title: String,
    content: @Composable () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary,
            )
            Spacer(Modifier.height(10.dp))
            content()
        }
    }
}
