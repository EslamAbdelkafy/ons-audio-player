package com.ons.audioplayer.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.SubcomposeAsyncImage
import com.ons.audioplayer.model.VisualizerStyle
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun AlbumArtBox(
    artUri: String?,
    contentDescription: String,
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 14.dp,
    iconSize: Dp = 26.dp,
) {
    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary
    val container = MaterialTheme.colorScheme.primaryContainer

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(cornerRadius))
            .background(
                Brush.linearGradient(
                    colors = listOf(
                        container,
                        primary.copy(alpha = 0.28f),
                        secondary.copy(alpha = 0.24f),
                    ),
                ),
            ),
        contentAlignment = Alignment.Center,
    ) {
        if (!artUri.isNullOrBlank()) {
            SubcomposeAsyncImage(
                model = artUri,
                contentDescription = contentDescription,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
                error = { DefaultArtEmblem(iconSize = iconSize, tint = primary) },
                loading = { DefaultArtEmblem(iconSize = iconSize, tint = primary.copy(alpha = 0.6f)) },
            )
        } else {
            DefaultArtEmblem(iconSize = iconSize, tint = primary)
        }
    }
}

@Composable
private fun DefaultArtEmblem(iconSize: Dp, tint: Color) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Icon(
            imageVector = Icons.Rounded.GraphicEq,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(iconSize),
        )
    }
}

@Composable
fun AudioVisualizerCanvas(
    magnitudes: List<Float>,
    style: VisualizerStyle,
    isPlaying: Boolean,
    modifier: Modifier = Modifier,
) {
    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary
    val surfaceVariant = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.14f)

    Canvas(modifier = modifier) {
        val count = magnitudes.size.coerceAtLeast(1)
        when (style) {
            VisualizerStyle.BARS -> {
                val gap = size.width * 0.012f
                val barWidth = ((size.width - gap * (count - 1)) / count).coerceAtLeast(3f)
                val brush = Brush.verticalGradient(
                    colors = listOf(secondary, primary, primary.copy(alpha = 0.45f)),
                )
                for (i in 0 until count) {
                    val mag = magnitudes[i].coerceIn(0.06f, 1.0f)
                    val barHeight = (size.height * mag).coerceAtLeast(6f)
                    val x = i * (barWidth + gap)
                    val y = (size.height - barHeight) / 2f
                    drawRoundRect(
                        brush = if (isPlaying) brush else Brush.verticalGradient(listOf(surfaceVariant, surfaceVariant)),
                        topLeft = Offset(x, y),
                        size = Size(barWidth, barHeight),
                        cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f),
                    )
                }
            }

            VisualizerStyle.WAVE -> {
                val centerY = size.height / 2f
                val stepX = size.width / (count - 1).coerceAtLeast(1)
                val upperPath = Path()
                val lowerPath = Path()

                for (i in 0 until count) {
                    val x = i * stepX
                    val amp = magnitudes[i].coerceIn(0.05f, 1.0f) * (size.height * 0.44f)
                    if (i == 0) {
                        upperPath.moveTo(x, centerY - amp)
                        lowerPath.moveTo(x, centerY + amp)
                    } else {
                        val prevX = (i - 1) * stepX
                        val midX = (prevX + x) / 2f
                        val prevAmp = magnitudes[i - 1].coerceIn(0.05f, 1.0f) * (size.height * 0.44f)
                        upperPath.quadraticTo(prevX, centerY - prevAmp, midX, centerY - (prevAmp + amp) / 2f)
                        lowerPath.quadraticTo(prevX, centerY + prevAmp, midX, centerY + (prevAmp + amp) / 2f)
                    }
                }
                val strokeBrush = Brush.horizontalGradient(listOf(primary, secondary, primary))
                drawPath(
                    path = upperPath,
                    brush = strokeBrush,
                    style = Stroke(width = 4.dp.toPx(), cap = StrokeCap.Round),
                )
                drawPath(
                    path = lowerPath,
                    brush = Brush.horizontalGradient(
                        listOf(primary.copy(alpha = 0.55f), secondary.copy(alpha = 0.55f), primary.copy(alpha = 0.55f)),
                    ),
                    style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round),
                )
            }

            VisualizerStyle.ORBIT -> {
                val center = Offset(size.width / 2f, size.height / 2f)
                val baseRadius = (minOf(size.width, size.height) * 0.28f)
                val maxSpike = (minOf(size.width, size.height) * 0.20f)
                drawCircle(
                    color = primary.copy(alpha = 0.14f),
                    radius = baseRadius,
                    center = center,
                    style = Stroke(width = 2.dp.toPx()),
                )
                for (i in 0 until count) {
                    val angle = (2.0 * PI * i / count) - PI / 2.0
                    val mag = magnitudes[i].coerceIn(0.06f, 1.0f)
                    val startR = baseRadius
                    val endR = baseRadius + (maxSpike * mag)
                    val start = Offset(
                        center.x + (cos(angle) * startR).toFloat(),
                        center.y + (sin(angle) * startR).toFloat(),
                    )
                    val end = Offset(
                        center.x + (cos(angle) * endR).toFloat(),
                        center.y + (sin(angle) * endR).toFloat(),
                    )
                    val barColor = if (i % 3 == 0) secondary else primary
                    drawLine(
                        color = if (isPlaying) barColor else surfaceVariant,
                        start = start,
                        end = end,
                        strokeWidth = 3.5.dp.toPx(),
                        cap = StrokeCap.Round,
                    )
                }
            }
        }
    }
}
