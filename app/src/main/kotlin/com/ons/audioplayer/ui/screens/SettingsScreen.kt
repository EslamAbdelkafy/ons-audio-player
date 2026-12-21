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
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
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
import com.ons.audioplayer.model.ThemeMode
import com.ons.audioplayer.model.VisualizerStyle

@Composable
fun SettingsScreen(
    preferences: UserPreferences,
    importedSources: List<OnsDatabase.ImportedSource>,
    isLiveVisualizer: Boolean,
    onSelectTheme: (ThemeMode) -> Unit,
    onSelectVisualizerStyle: (VisualizerStyle) -> Unit,
    onToggleHideShortClips: (Boolean) -> Unit,
    onRescanLibrary: () -> Unit,
    onImportFolder: () -> Unit,
    onRemoveSource: (String) -> Unit,
    onOpenEqualizer: () -> Unit,
    onRequestLiveVisualizerPermission: () -> Unit,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 140.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            Text("الإعدادات", style = MaterialTheme.typography.headlineMedium)
        }

        // Theme Mode
        item {
            SettingsCard(title = "المظهر (الوضع الليلي والنهاري)") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    ThemeMode.entries.forEach { mode ->
                        FilterChip(
                            selected = preferences.themeMode == mode,
                            onClick = { onSelectTheme(mode) },
                            label = {
                                Text(
                                    text = when (mode) {
                                        ThemeMode.DARK -> "ليلي"
                                        ThemeMode.LIGHT -> "نهاري"
                                        ThemeMode.SYSTEM -> "تلقائي"
                                    },
                                )
                            },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }

        // Visualizer & Equalizer
        item {
            SettingsCard(title = "الصوت والمؤثرات البصرية") {
                Text(
                    text = "نمط المؤثر البصري (Visualizer)",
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
                            label = { Text(style.labelAr) },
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
                        Text("فتح المعادل")
                    }
                    if (!isLiveVisualizer) {
                        OutlinedButton(
                            onClick = onRequestLiveVisualizerPermission,
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(Icons.Rounded.GraphicEq, null)
                            Spacer(Modifier.width(6.dp))
                            Text("تفعيل الطيف الحي")
                        }
                    }
                }
            }
        }

        // Library Options
        item {
            SettingsCard(title = "المكتبة الصوتية") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("إخفاء المقاطع القصيرة جداً", style = MaterialTheme.typography.titleSmall)
                        Text(
                            text = "إخفاء الملفات الأقل من 15 ثانية (مثل نغمات الإشعارات)",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = preferences.hideShortClips,
                        onCheckedChange = onToggleHideShortClips,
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
                        Text("استيراد مجلد")
                    }
                    OutlinedButton(
                        onClick = onRescanLibrary,
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(Icons.Rounded.Refresh, null)
                        Spacer(Modifier.width(6.dp))
                        Text("إعادة الفحص")
                    }
                }
            }
        }

        // Imported Folders / Files list
        if (importedSources.isNotEmpty()) {
            item {
                Text(
                    text = "المجلدات والملفات المستوردة (${importedSources.size})",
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
                                text = if (src.sourceType == "FOLDER") "مجلد مستورد" else "ملف صوتي مستورد",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        IconButton(onClick = { onRemoveSource(src.uri) }) {
                            Icon(
                                Icons.Rounded.Delete,
                                contentDescription = "إزالة المصدر",
                                tint = MaterialTheme.colorScheme.error,
                            )
                        }
                    }
                }
            }
        }

        // About Card
        item {
            SettingsCard(title = "عن تطبيق أُنس") {
                Text(
                    text = "أُنس — مشغّل صوتيات وملفات MP3 عصري وهادئ لأندرويد، يدعم التشغيل بالخلفية، قوائم الاستماع، قراءة بيانات ID3، الكلمات المتزامنة (.lrc)، معادل الصوت بـ 5 ترددات، وتغيير سرعة التشغيل.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "الإصدار 1.0.0",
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
