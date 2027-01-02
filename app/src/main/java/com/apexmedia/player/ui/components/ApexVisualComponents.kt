package com.apexmedia.player.ui.components

import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.apexmedia.player.core.model.MediaItem
import com.apexmedia.player.core.model.MediaType
import com.apexmedia.player.core.model.VisualizerStyle
import com.apexmedia.player.engine.playback.MediaMetadataExtractor
import com.apexmedia.player.ui.theme.GlassBorder
import com.apexmedia.player.ui.theme.GlassDark
import com.apexmedia.player.ui.theme.SkyAccent
import com.apexmedia.player.ui.theme.VioletAccent
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

/**
 * Pure-Kotlin fast dominant vibrant color extractor for artwork-adaptive cinema gradients.
 */
object AdaptivePaletteExtractor {

    fun extractAccentColor(bitmap: Bitmap?, fallback: Color = SkyAccent): Color {
        if (bitmap == null || bitmap.width <= 0 || bitmap.height <= 0) return fallback
        return runCatching {
            val stepX = (bitmap.width / 12).coerceAtLeast(1)
            val stepY = (bitmap.height / 12).coerceAtLeast(1)
            val hsv = FloatArray(3)
            var bestScore = -1f
            var bestColor = AndroidColor.rgb(56, 189, 248)

            var y = 0
            while (y < bitmap.height) {
                var x = 0
                while (x < bitmap.width) {
                    val pixel = bitmap.getPixel(x, y)
                    AndroidColor.colorToHSV(pixel, hsv)
                    val sat = hsv[1]
                    val value = hsv[2]
                    if (value in 0.22f..0.95f && sat > 0.18f) {
                        val score = sat * 0.7f + (1f - kotlin.math.abs(value - 0.65f)) * 0.3f
                        if (score > bestScore) {
                            bestScore = score
                            bestColor = pixel
                        }
                    }
                    x += stepX
                }
                y += stepY
            }
            if (bestScore < 0f) fallback else Color(bestColor)
        }.getOrDefault(fallback)
    }
}

/**
 * Asynchronously loads and caches real video frame thumbnails or embedded album art
 * with a rich cinema gradient fallback when unavailable.
 */
@Composable
fun AsyncMediaThumbnail(
    item: MediaItem,
    metadataExtractor: MediaMetadataExtractor?,
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 12.dp,
    iconSize: Dp = 28.dp
) {
    val initialCached = androidx.compose.runtime.remember(item.id, metadataExtractor) {
        metadataExtractor?.getCachedCardThumbnail(item.id)
    }
    var bitmap by androidx.compose.runtime.remember(item.id, initialCached) {
        androidx.compose.runtime.mutableStateOf(initialCached)
    }
    var wasColdLoaded by androidx.compose.runtime.remember(item.id) {
        androidx.compose.runtime.mutableStateOf(false)
    }
    androidx.compose.runtime.LaunchedEffect(item.id, metadataExtractor) {
        if (bitmap == null && metadataExtractor != null) {
            val loaded = metadataExtractor.extractCardThumbnail(item)
            if (loaded != null) {
                wasColdLoaded = true
                bitmap = loaded
            }
        }
    }
    val imageAlpha by androidx.compose.animation.core.animateFloatAsState(
        targetValue = if (bitmap != null) 1f else 0f,
        animationSpec = tween(durationMillis = if (wasColdLoaded) 160 else 0),
        label = "thumb_alpha"
    )

    val shape = RoundedCornerShape(cornerRadius)
    val placeholderGradient = androidx.compose.runtime.remember(item.mediaType) {
        if (item.mediaType == MediaType.VIDEO) {
            Brush.linearGradient(listOf(Color(0xFF0E1B31), Color(0xFF1A2D4D), Color(0xFF0B1324)))
        } else {
            Brush.linearGradient(listOf(Color(0xFF1B1538), Color(0xFF281D52), Color(0xFF0F172A)))
        }
    }

    Box(
        modifier = modifier
            .clip(shape)
            .background(placeholderGradient),
        contentAlignment = Alignment.Center
    ) {
        val loaded = bitmap
        if (loaded != null) {
            Image(
                bitmap = loaded.asImageBitmap(),
                contentDescription = item.title,
                contentScale = ContentScale.Crop,
                alpha = imageAlpha,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Icon(
                imageVector = if (item.mediaType == MediaType.VIDEO) Icons.Default.Movie else Icons.Default.MusicNote,
                contentDescription = item.title,
                tint = if (item.mediaType == MediaType.VIDEO) SkyAccent.copy(alpha = 0.85f) else VioletAccent.copy(alpha = 0.9f),
                modifier = Modifier.size(iconSize)
            )
        }
    }
}

@Composable
fun GlassBadge(
    text: String,
    modifier: Modifier = Modifier,
    tint: Color = Color.White,
    containerColor: Color = GlassDark,
    icon: ImageVector? = null,
    onClick: (() -> Unit)? = null
) {
    Surface(
        modifier = if (onClick != null) modifier.clickable(onClick = onClick) else modifier,
        shape = RoundedCornerShape(50),
        color = containerColor,
        border = BorderStroke(0.8.dp, GlassBorder)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            if (icon != null) {
                Icon(icon, contentDescription = text, tint = tint, modifier = Modifier.size(14.dp))
            }
            Text(
                text = text,
                style = MaterialTheme.typography.labelSmall,
                color = tint
            )
        }
    }
}

@Composable
fun GlassCircleAction(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = Color.White,
    size: Dp = 42.dp,
    iconSize: Dp = 20.dp,
    active: Boolean = false
) {
    Surface(
        onClick = onClick,
        modifier = modifier.size(size),
        shape = CircleShape,
        color = if (active) SkyAccent.copy(alpha = 0.25f) else GlassDark,
        border = BorderStroke(1.dp, if (active) SkyAccent else GlassBorder)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = if (active) SkyAccent else tint,
                modifier = Modifier.size(iconSize)
            )
        }
    }
}

/**
 * Real-time 24-band audio spectrum visualizer driven by ApexDspAudioProcessor PCM telemetry
 * (zero RECORD_AUDIO permission required). Supports 3 visual styles: BARS, MIRROR_WAVE, RADIAL_PULSE.
 */
@Composable
fun AudioSpectrumVisualizer(
    bands: FloatArray,
    isPlaying: Boolean,
    style: VisualizerStyle,
    accentColor: Color,
    secondaryColor: Color = VioletAccent,
    modifier: Modifier = Modifier
) {
    val hasLiveEnergy = bands.any { it > 0.02f }
    val phase = if (isPlaying && !hasLiveEnergy) {
        val infiniteTransition = rememberInfiniteTransition(label = "visualizer_pulse")
        val anim by infiniteTransition.animateFloat(
            initialValue = 0f,
            targetValue = (2.0 * PI).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 2200, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "phase"
        )
        anim
    } else {
        0f
    }

    Canvas(modifier = modifier) {
        val count = bands.size.coerceAtLeast(16)

        // Blend real PCM spectrum bands with subtle harmonic motion if playing an empty/synthetic test source
        val effective = FloatArray(count) { i ->
            val raw = bands.getOrElse(i) { 0f }
            when {
                !isPlaying -> 0.05f
                hasLiveEnergy -> max(raw, 0.06f)
                else -> {
                    val wave = (0.35f + 0.30f * sin(phase + i * 0.45f) + 0.18f * cos(phase * 1.7f - i * 0.25f))
                    wave.coerceIn(0.08f, 0.92f)
                }
            }
        }

        val brush = Brush.verticalGradient(listOf(accentColor, secondaryColor))

        when (style) {
            VisualizerStyle.BARS -> {
                val gap = size.width * 0.014f
                val barWidth = ((size.width - gap * (count - 1)) / count).coerceAtLeast(3f)
                for (i in 0 until count) {
                    val h = (effective[i] * size.height).coerceAtLeast(4f)
                    val x = i * (barWidth + gap)
                    val top = size.height - h
                    drawRoundRect(
                        brush = brush,
                        topLeft = Offset(x, top),
                        size = Size(barWidth, h),
                        cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f)
                    )
                    // Floating peak-cap dot
                    drawCircle(
                        color = Color.White.copy(alpha = 0.85f),
                        radius = (barWidth * 0.28f).coerceAtLeast(2f),
                        center = Offset(x + barWidth / 2f, (top - 5f).coerceAtLeast(3f))
                    )
                }
            }

            VisualizerStyle.MIRROR_WAVE -> {
                val gap = size.width * 0.015f
                val barWidth = ((size.width - gap * (count - 1)) / count).coerceAtLeast(3f)
                val centerY = size.height / 2f
                for (i in 0 until count) {
                    val halfH = (effective[i] * centerY * 0.92f).coerceAtLeast(3f)
                    val x = i * (barWidth + gap)
                    drawRoundRect(
                        brush = Brush.verticalGradient(listOf(accentColor, Color.White, secondaryColor)),
                        topLeft = Offset(x, centerY - halfH),
                        size = Size(barWidth, halfH * 2f),
                        cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f)
                    )
                }
            }

            VisualizerStyle.RADIAL_PULSE -> {
                val center = Offset(size.width / 2f, size.height / 2f)
                val baseRadius = minOf(size.width, size.height) * 0.24f
                val maxExtend = minOf(size.width, size.height) * 0.24f
                drawCircle(
                    color = accentColor.copy(alpha = 0.14f),
                    radius = baseRadius * (1.0f + effective.take(4).average().toFloat() * 0.35f),
                    center = center
                )
                for (i in 0 until count) {
                    val angle = (2.0 * PI * i / count) - PI / 2.0
                    val mag = effective[i]
                    val start = Offset(
                        center.x + (cos(angle) * baseRadius).toFloat(),
                        center.y + (sin(angle) * baseRadius).toFloat()
                    )
                    val end = Offset(
                        center.x + (cos(angle) * (baseRadius + maxExtend * mag)).toFloat(),
                        center.y + (sin(angle) * (baseRadius + maxExtend * mag)).toFloat()
                    )
                    drawLine(
                        color = if (i % 2 == 0) accentColor else secondaryColor,
                        start = start,
                        end = end,
                        strokeWidth = 5f
                    )
                }
            }
        }
    }
}
