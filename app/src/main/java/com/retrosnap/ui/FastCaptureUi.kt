package com.retrosnap.ui

import android.graphics.Bitmap
import android.graphics.Rect
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.retrosnap.model.FilterSettings
import com.retrosnap.ui.theme.RetroPalette
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.sin

internal enum class FastShotStyle { DIGICAM, INSTANT }

internal data class FastShot(
    val id: Long,
    val image: Bitmap?,
    val settings: FilterSettings,
    val style: FastShotStyle,
    val startBounds: Rect?,
    val galleryBounds: Rect?,
    val dateStamp: Boolean,
    val dateText: String,
    val showBrand: Boolean = true
)

/**
 * Two quick, deliberately different rituals:
 * - DIGICAM: digital freeze + scanline, then a fast flight.
 * - INSTANT: film ejection, short white-frame develop, then a fast flight.
 *
 * Both use the frozen preview and never wait for full-resolution JPEG save.
 */
@Composable
internal fun FastCaptureOverlay(
    shot: FastShot,
    onFlyFinished: () -> Unit
) {
    val shutter = remember { Animatable(0f) }
    val scan = remember { Animatable(0f) }
    val develop = remember { Animatable(0f) }
    val fly = remember { Animatable(0f) }
    var visible by remember { mutableStateOf(true) }
    val latestOnFlyFinished by rememberUpdatedState(onFlyFinished)

    LaunchedEffect(shot.id) {
        visible = true
        shutter.snapTo(0f)
        scan.snapTo(0f)
        develop.snapTo(0f)
        fly.snapTo(0f)
        if (shot.style == FastShotStyle.DIGICAM) {
            coroutineScope {
                launch {
                    shutter.animateTo(1f, tween(90, easing = LinearEasing))
                }
                launch {
                    scan.animateTo(1f, tween(96, easing = LinearEasing))
                }
                delay(96)
                fly.animateTo(1f, tween(300, easing = FastOutSlowInEasing))
            }
        } else {
            coroutineScope {
                launch {
                    shutter.animateTo(1f, tween(120, easing = LinearEasing))
                }
                develop.animateTo(1f, tween(470, easing = LinearEasing))
                fly.animateTo(1f, tween(300, easing = FastOutSlowInEasing))
            }
        }
        visible = false
        latestOnFlyFinished()
    }

    if (!visible) return

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val density = LocalDensity.current
        val rootW = with(density) { maxWidth.toPx() }
        val rootH = with(density) { maxHeight.toPx() }
        val start = shot.startBounds
        val fallbackW = if (shot.style == FastShotStyle.INSTANT) {
            rootW * 0.62f
        } else {
            minOf(rootW * 0.82f, rootH * 0.66f)
        }
        val fallbackAspect = if (shot.style == FastShotStyle.INSTANT) 1f else 0.75f
        val cardWpx = start?.width()?.toFloat()?.takeIf { it > 0f } ?: fallbackW
        val cardHpx = start?.height()?.toFloat()?.takeIf { it > 0f }
            ?: (cardWpx / fallbackAspect)
        val cardW = with(density) { cardWpx.toDp() }
        val cardH = with(density) { cardHpx.toDp() }
        val startX = start?.exactCenterX() ?: (rootW / 2f)
        val startY = start?.exactCenterY() ?: (rootH / 2f)
        val fallbackEnd = with(density) {
            Rect(
                24.dp.roundToPx(),
                (rootH - 120.dp.toPx()).toInt(),
                78.dp.roundToPx(),
                (rootH - 66.dp.toPx()).toInt()
            )
        }
        val end = shot.galleryBounds ?: fallbackEnd
        val endX = end.exactCenterX()
        val endY = end.exactCenterY()
        val targetScale = if (cardWpx > 0f && cardHpx > 0f) {
            if (shot.style == FastShotStyle.DIGICAM) {
                minOf(
                    end.width() / cardWpx,
                    end.height() / cardHpx
                ).coerceIn(0.08f, 1f)
            } else {
                (end.width() / cardWpx).coerceIn(0.08f, 1f)
            }
        } else {
            0.2f
        }
        val baseX = startX - rootW / 2f
        val baseY = startY - rootH / 2f
        val p = fly.value
        val scale = 1f + (targetScale - 1f) * p
        val tx = baseX + (endX - startX) * p
        val ty = baseY + (endY - startY) * p
        val shutterBlink = sin(PI.toFloat() * shutter.value).coerceAtLeast(0f)

        Box(
            modifier = Modifier
                .size(cardW, cardH)
                .align(Alignment.Center)
                .graphicsLayer {
                    translationX = tx
                    translationY = ty
                    scaleX = scale
                    scaleY = scale
                    rotationZ = if (shot.style == FastShotStyle.DIGICAM) {
                        -4f * p * (1f - p) * 4f
                    } else {
                        -3f * p * (1f - p) * 4f
                    }
                    transformOrigin = TransformOrigin.Center
                }
                .clip(
                    if (shot.style == FastShotStyle.INSTANT) {
                        RoundedCornerShape(2.dp)
                    } else {
                        RoundedCornerShape(3.dp)
                    }
                )
        ) {
            when (shot.style) {
                FastShotStyle.DIGICAM -> DigitalFlightCard(
                    shot = shot,
                    scan = scan.value,
                    shutter = shutterBlink
                )
                FastShotStyle.INSTANT -> InstantFlightCard(
                    shot = shot,
                    develop = develop.value,
                    shutter = shutterBlink
                )
            }
        }
    }
}

@Composable
private fun DigitalFlightCard(shot: FastShot, scan: Float, shutter: Float) {
    val filter = remember(shot.settings) { previewColorFilter(shot.settings) }
    Box(
        Modifier
            .fillMaxSize()
            .background(Color(0xFF10110E))
            .border(1.4.dp, RetroPalette.Amber.copy(alpha = 0.88f))
    ) {
        FastFrozenImage(
            image = shot.image,
            settings = shot.settings,
            filter = filter,
            modifier = Modifier.fillMaxSize()
        )
        // A fast CCD-style scan band.
        Canvas(Modifier.fillMaxSize()) {
            val y = scan * size.height
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color.Transparent,
                        RetroPalette.Amber.copy(alpha = 0.20f),
                        Color.Transparent
                    ),
                    startY = y - 18.dp.toPx(),
                    endY = y + 18.dp.toPx()
                ),
                topLeft = Offset(0f, y - 18.dp.toPx()),
                size = Size(size.width, 36.dp.toPx())
            )
            drawLine(
                color = RetroPalette.Amber.copy(alpha = 0.72f),
                start = Offset(0f, y),
                end = Offset(size.width, y),
                strokeWidth = 1.2.dp.toPx()
            )
        }
        Canvas(Modifier.fillMaxSize()) {
            val c = RetroPalette.Amber.copy(alpha = 0.78f)
            val len = 12.dp.toPx()
            val w = 1.5.dp.toPx()
            drawLine(c, Offset(0f, 0f), Offset(len, 0f), w)
            drawLine(c, Offset(0f, 0f), Offset(0f, len), w)
            drawLine(c, Offset(size.width, 0f), Offset(size.width - len, 0f), w)
            drawLine(c, Offset(size.width, 0f), Offset(size.width, len), w)
            drawLine(c, Offset(0f, size.height), Offset(len, size.height), w)
            drawLine(c, Offset(0f, size.height), Offset(0f, size.height - len), w)
            drawLine(c, Offset(size.width, size.height), Offset(size.width - len, size.height), w)
            drawLine(c, Offset(size.width, size.height), Offset(size.width, size.height - len), w)
        }
        if (shutter > 0.001f) {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Color.White.copy(alpha = (shutter * 0.10f).coerceIn(0f, 0.10f)))
            )
        }
        Text(
            text = "DIGICAM",
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(6.dp)
                .background(Color.Black.copy(alpha = 0.38f))
                .padding(horizontal = 4.dp, vertical = 2.dp),
            style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = FontFamily.Monospace,
                fontSize = 7.sp,
                letterSpacing = 0.7.sp,
                fontWeight = FontWeight.Bold
            ),
            color = RetroPalette.Amber
        )
        if (shot.dateStamp) {
            Text(
                text = shot.dateText,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(6.dp)
                    .background(Color.Black.copy(alpha = 0.34f))
                    .padding(horizontal = 4.dp, vertical = 2.dp),
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = FontFamily.Monospace,
                    fontSize = 8.sp,
                    letterSpacing = 0.5.sp
                ),
                color = RetroPalette.DateOrange
            )
        }
    }
}

@Composable
private fun InstantFlightCard(shot: FastShot, develop: Float, shutter: Float) {
    val filter = remember(shot.settings) { previewColorFilter(shot.settings) }
    Box(
        Modifier
            .fillMaxSize()
            .background(RetroPalette.InstantPaper)
    ) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val side = maxWidth * 0.0675f
            val top = maxHeight * 0.045f
            val bottom = maxHeight * 0.09f
            Box(
                Modifier
                    .fillMaxSize()
                    .padding(start = side, top = top, end = side, bottom = bottom)
                    .background(Color(0xFF1A1A16))
            ) {
                FastFrozenImage(
                    image = shot.image,
                    settings = shot.settings,
                    filter = filter,
                    modifier = Modifier.fillMaxSize()
                )
                // White negative-to-positive development veil.
                if (develop < 0.995f) {
                    Box(
                        Modifier
                            .fillMaxSize()
                            .background(
                                Color.White.copy(
                                    alpha = ((1f - develop) * 0.88f).coerceIn(0f, 0.88f)
                                )
                            )
                    )
                }
                if (shutter > 0.001f) {
                    Box(
                        Modifier
                            .fillMaxSize()
                            .background(Color.White.copy(alpha = (shutter * 0.08f).coerceIn(0f, 0.08f)))
                    )
                }
            }
            // Mint develop edge.
            Canvas(Modifier.fillMaxSize()) {
                val y = top.toPx() + (maxHeight - top - bottom).toPx() * develop
                drawLine(
                    color = RetroPalette.Mint.copy(alpha = (1f - develop) * 0.65f),
                    start = Offset(side.toPx(), y),
                    end = Offset(size.width - side.toPx(), y),
                    strokeWidth = 1.2.dp.toPx()
                )
            }
            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(
                        start = maxWidth * 0.0675f,
                        end = maxWidth * 0.0675f,
                        bottom = maxHeight * 0.030f
                    ),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom
            ) {
                if (shot.showBrand) {
                    Text(
                        text = "Instax",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 7.5.sp,
                            letterSpacing = 1.1.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        color = RetroPalette.InstantInk
                    )
                } else {
                    Spacer(Modifier.weight(1f))
                }
                Text(
                    text = if (shot.dateStamp) shot.dateText else "",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 7.5.sp,
                        letterSpacing = 0.4.sp
                    ),
                    color = RetroPalette.InstantInk.copy(
                        alpha = if (shot.dateStamp) 0.86f else 0.48f
                    )
                )
            }
        }
    }
}


@Composable
private fun FastFrozenImage(
    image: Bitmap?,
    settings: FilterSettings,
    filter: androidx.compose.ui.graphics.ColorFilter?,
    modifier: Modifier = Modifier
) {
    Box(modifier) {
        if (image != null) {
            Image(
                bitmap = image.asImageBitmap(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                colorFilter = filter,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Box(Modifier.fillMaxSize().background(Color(0xFF20211B)))
        }
        if (settings.grain > 0.01f) {
            Image(
                painter = painterResource(com.retrosnap.R.drawable.filter_grain),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .alpha((settings.grain * 0.26f).coerceIn(0f, 0.30f))
            )
        }
        if (settings.vignette > 0.01f) {
            Canvas(Modifier.fillMaxSize()) {
                drawRect(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color.Transparent,
                            Color.Black.copy(
                                alpha = (settings.vignette * 0.70f).coerceIn(0f, 0.70f)
                            )
                        ),
                        center = center,
                        radius = maxOf(size.width, size.height) * 0.70f
                    )
                )
            }
        }
        if (settings.plateTexture > 0.01f) {
            Image(
                painter = painterResource(com.retrosnap.R.drawable.filter_grain),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .alpha((settings.plateTexture * 0.18f).coerceIn(0f, 0.20f))
            )
        }
        if (settings.lightLeak > 0.01f) {
            Canvas(Modifier.fillMaxSize()) {
                drawRect(
                    brush = Brush.linearGradient(
                        colors = listOf(
                            Color(0xFFFF8A32).copy(
                                alpha = (settings.lightLeak * 0.40f).coerceIn(0f, 0.40f)
                            ),
                            Color.Transparent
                        ),
                        start = Offset(0f, 0f),
                        end = Offset(size.width * 0.72f, size.height)
                    )
                )
            }
        }
    }
}
