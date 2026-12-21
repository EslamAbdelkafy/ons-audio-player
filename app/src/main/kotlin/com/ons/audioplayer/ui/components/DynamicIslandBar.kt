package com.ons.audioplayer.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.OpenInFull
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ons.audioplayer.model.Track
import com.ons.audioplayer.model.VisualizerStyle
import com.ons.audioplayer.ui.i18n.LocalOnsStrings

private val IslandBlack = Color(0xFF070B0D)
private val IslandBorder = Color(0xFF2DD4BF)

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun DynamicIslandPill(
    track: Track,
    isPlaying: Boolean,
    positionMs: Long,
    durationMs: Long,
    magnitudes: List<Float>,
    onTogglePlayPause: () -> Unit,
    onSkipNext: () -> Unit,
    onSkipPrevious: () -> Unit,
    onOpenFullPlayer: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val strings = LocalOnsStrings.current
    var expanded by remember { mutableStateOf(false) }
    val progress = if (durationMs > 0L) (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f

    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 6.dp, bottom = 2.dp),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            shape = RoundedCornerShape(if (expanded) 26.dp else 50.dp),
            color = IslandBlack,
            shadowElevation = 10.dp,
            modifier = Modifier
                .animateContentSize(
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioMediumBouncy,
                        stiffness = Spring.StiffnessMediumLow,
                    ),
                )
                .border(
                    width = 1.dp,
                    color = IslandBorder.copy(alpha = if (isPlaying) 0.55f else 0.25f),
                    shape = RoundedCornerShape(if (expanded) 26.dp else 50.dp),
                )
                .clip(RoundedCornerShape(if (expanded) 26.dp else 50.dp))
                .clickable { expanded = !expanded },
        ) {
            AnimatedContent(targetState = expanded, label = "dynamic_island") { isExp ->
                if (!isExp) {
                    // Compact Dynamic Island capsule
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        AlbumArtBox(
                            artUri = track.albumArtUri,
                            contentDescription = track.title,
                            modifier = Modifier.size(24.dp),
                            cornerRadius = 12.dp,
                            iconSize = 14.dp,
                        )
                        Text(
                            text = track.title,
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.width(120.dp),
                        )
                        AudioVisualizerCanvas(
                            magnitudes = magnitudes.take(8),
                            style = VisualizerStyle.BARS,
                            isPlaying = isPlaying,
                            modifier = Modifier
                                .width(34.dp)
                                .height(16.dp),
                        )
                    }
                } else {
                    // Expanded interactive Dynamic Island
                    Column(
                        modifier = Modifier
                            .fillMaxWidth(0.92f)
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            AlbumArtBox(
                                artUri = track.albumArtUri,
                                contentDescription = track.title,
                                modifier = Modifier.size(46.dp),
                                cornerRadius = 14.dp,
                                iconSize = 22.dp,
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = track.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    modifier = Modifier.basicMarquee(),
                                )
                                Text(
                                    text = track.artist,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color(0xFFA2B5B2),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            IconButton(
                                onClick = {
                                    expanded = false
                                    onOpenFullPlayer()
                                },
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.OpenInFull,
                                    contentDescription = strings.dynamicIslandOpenApp,
                                    tint = IslandBorder,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }

                        Spacer(Modifier.height(10.dp))

                        LinearProgressIndicator(
                            progress = { progress },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(3.dp)
                                .clip(RoundedCornerShape(2.dp)),
                            color = IslandBorder,
                            trackColor = Color.White.copy(alpha = 0.16f),
                        )

                        Spacer(Modifier.height(6.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            IconButton(onClick = onSkipPrevious) {
                                Icon(Icons.Rounded.SkipPrevious, contentDescription = null, tint = Color.White)
                            }
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(IslandBorder)
                                    .clickable(onClick = onTogglePlayPause),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                    contentDescription = null,
                                    tint = IslandBlack,
                                )
                            }
                            IconButton(onClick = onSkipNext) {
                                Icon(Icons.Rounded.SkipNext, contentDescription = null, tint = Color.White)
                            }
                        }
                    }
                }
            }
        }
    }
}
