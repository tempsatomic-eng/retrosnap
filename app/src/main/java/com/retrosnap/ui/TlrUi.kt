package com.retrosnap.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Rect
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect as ComposeRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.retrosnap.R
import com.retrosnap.model.FilterSettings
import com.retrosnap.model.TlrFormat
import com.retrosnap.model.TlrLayout
import com.retrosnap.ui.theme.RetroPalette
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** Dark TLR hood around the true frame, distinct from the plate ground glass. */
@Composable
internal fun TlrHoodBackdrop(window: Rect?) {
    if (window == null) return
    val context = LocalContext.current
    val grain = remember {
        BitmapFactory.decodeResource(context.resources, R.drawable.filter_grain)
            .asImageBitmap()
    }
    Canvas(Modifier.fillMaxSize()) {
        val piece = window?.let {
            ComposeRect(
                it.left.toFloat(),
                it.top.toFloat(),
                it.right.toFloat(),
                it.bottom.toFloat()
            )
        } ?: return@Canvas
        val shadow = Color(0xF20B0C0A)
        val top = piece.top.coerceIn(0f, size.height)
        val bottom = piece.bottom.coerceIn(0f, size.height)
        val left = piece.left.coerceIn(0f, size.width)
        val right = piece.right.coerceIn(0f, size.width)
        drawRect(shadow, topLeft = Offset.Zero, size = Size(size.width, top))
        drawRect(
            shadow,
            topLeft = Offset(0f, top),
            size = Size(left, (bottom - top).coerceAtLeast(0f))
        )
        drawRect(
            shadow,
            topLeft = Offset(right, top),
            size = Size((size.width - right).coerceAtLeast(0f), (bottom - top).coerceAtLeast(0f))
        )
        drawRect(
            shadow,
            topLeft = Offset(0f, bottom),
            size = Size(size.width, (size.height - bottom).coerceAtLeast(0f))
        )

        fun DrawScope.grainAndVignette(x: Float, y: Float, w: Float, h: Float) {
            if (w <= 0f || h <= 0f) return
            clipRect(x, y, x + w, y + h) {
                drawImage(
                    image = grain,
                    dstOffset = IntOffset.Zero,
                    dstSize = IntSize(size.width.toInt(), size.height.toInt()),
                    alpha = 0.055f
                )
                drawRect(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color.Transparent,
                            Color.Black.copy(alpha = 0.62f)
                        ),
                        center = Offset(piece.center.x, piece.center.y),
                        radius = maxOf(size.width, size.height) * 0.68f
                    )
                )
            }
        }
        grainAndVignette(0f, 0f, size.width, top)
        grainAndVignette(0f, top, left, bottom - top)
        grainAndVignette(right, top, size.width - right, bottom - top)
        grainAndVignette(0f, bottom, size.width, size.height - bottom)

        drawRect(
            color = Color.Black.copy(alpha = 0.48f),
            topLeft = Offset(left - 2.dp.toPx(), top - 2.dp.toPx()),
            size = Size(
                (right - left + 4.dp.toPx()).coerceAtLeast(0f),
                (bottom - top + 4.dp.toPx()).coerceAtLeast(0f)
            ),
            style = Stroke(width = 1.dp.toPx())
        )
        drawCircle(
            color = RetroPalette.TlrRed.copy(alpha = 0.92f),
            radius = 2.3.dp.toPx(),
            center = Offset(
                (left - 6.dp.toPx()).coerceAtLeast(4.dp.toPx()),
                top + 8.dp.toPx()
            )
        )
    }
}

@Composable
internal fun TlrViewfinderOverlay(
    format: TlrFormat,
    gridEnabled: Boolean,
    dateStamp: Boolean,
    dateText: String,
    onDateClick: () -> Unit = {},
    onWindowBounds: (Rect) -> Unit
) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val availableW = (maxWidth - 16.dp).coerceAtLeast(0.dp)
        val availableH = (maxHeight - 8.dp).coerceAtLeast(0.dp)
        val imageWidth = minOf(availableW, availableH * format.imageAspect)
        val imageHeight = imageWidth / format.imageAspect
        val imageLeft = (maxWidth - imageWidth) / 2f
        val imageTop = (maxHeight - imageHeight) / 2f

        Canvas(Modifier.fillMaxSize()) {
            val left = imageLeft.toPx()
            val top = imageTop.toPx()
            val right = left + imageWidth.toPx()
            val bottom = top + imageHeight.toPx()
            val chrome = RetroPalette.TlrChrome.copy(alpha = 0.82f)
            drawRect(
                color = chrome,
                topLeft = Offset(left, top),
                size = Size(right - left, bottom - top),
                style = Stroke(width = 1.4.dp.toPx())
            )
            drawRect(
                color = chrome.copy(alpha = 0.24f),
                topLeft = Offset(left + 2.dp.toPx(), top + 2.dp.toPx()),
                size = Size(
                    right - left - 4.dp.toPx(),
                    bottom - top - 4.dp.toPx()
                ),
                style = Stroke(width = 0.8.dp.toPx())
            )
            // Microprism focusing circle in the centre of the matte screen.
            drawCircle(
                color = RetroPalette.Cream.copy(alpha = 0.10f),
                radius = 15.dp.toPx(),
                center = Offset((left + right) / 2f, (top + bottom) / 2f),
                style = Stroke(width = 0.7.dp.toPx())
            )
            if (gridEnabled) {
                val gridColor = RetroPalette.TlrChrome.copy(alpha = 0.22f)
                TlrLayout.GRID_FRACTIONS.forEach { f ->
                    drawLine(
                        gridColor,
                        Offset(left + (right - left) * f, top),
                        Offset(left + (right - left) * f, bottom),
                        0.55.dp.toPx()
                    )
                    drawLine(
                        gridColor,
                        Offset(left, top + (bottom - top) * f),
                        Offset(right, top + (bottom - top) * f),
                        0.55.dp.toPx()
                    )
                }
                drawLine(
                    RetroPalette.Cream.copy(alpha = 0.11f),
                    Offset((left + right) / 2f, top),
                    Offset((left + right) / 2f, bottom),
                    0.55.dp.toPx()
                )
                drawLine(
                    RetroPalette.Cream.copy(alpha = 0.11f),
                    Offset(left, (top + bottom) / 2f),
                    Offset(right, (top + bottom) / 2f),
                    0.55.dp.toPx()
                )
            }
            val corner = 12.dp.toPx()
            val cw = 1.6.dp.toPx()
            val cornerColor = RetroPalette.TlrChrome.copy(alpha = 0.9f)
            drawLine(cornerColor, Offset(left, top), Offset(left + corner, top), cw)
            drawLine(cornerColor, Offset(left, top), Offset(left, top + corner), cw)
            drawLine(cornerColor, Offset(right, top), Offset(right - corner, top), cw)
            drawLine(cornerColor, Offset(right, top), Offset(right, top + corner), cw)
            drawLine(cornerColor, Offset(left, bottom), Offset(left + corner, bottom), cw)
            drawLine(cornerColor, Offset(left, bottom), Offset(left, bottom - corner), cw)
            drawLine(cornerColor, Offset(right, bottom), Offset(right - corner, bottom), cw)
            drawLine(cornerColor, Offset(right, bottom), Offset(right, bottom - corner), cw)
        }

        Box(
            modifier = Modifier
                .offset(x = imageLeft, y = imageTop)
                .size(imageWidth, imageHeight)
                .onGloballyPositioned { coordinates ->
                    val b = coordinates.boundsInRoot()
                    onWindowBounds(
                        Rect(
                            b.left.toInt(),
                            b.top.toInt(),
                            b.right.toInt(),
                            b.bottom.toInt()
                        )
                    )
                }
        )

        if (dateStamp) {
            Box(
                modifier = Modifier
                    .offset(x = imageLeft, y = imageTop)
                    .size(imageWidth, imageHeight)
            ) {
                TlrDateOverlay(
                    dateText = dateText,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .clickable(onClick = onDateClick)
                        .padding(end = 12.dp, bottom = 10.dp)
                )
            }
        }
    }
}

@Composable
internal fun TlrFocalSelector(
    targetMm: Int,
    actualMm: Int,
    accent: Color,
    enabled: Boolean,
    onSelected: (Int) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically
    ) {
        com.retrosnap.model.TlrLayout.FOCAL_STEPS_MM.forEach { mm ->
            val selected = mm == targetMm
            Column(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(if (selected) accent else Color(0xF0161513))
                    .clickable(enabled = enabled) { onSelected(mm) }
                    .padding(horizontal = 11.dp, vertical = 6.dp)
                    .semantics {
                        contentDescription = "TLR lens $mm millimeters"
                    },
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = com.retrosnap.model.FocalMagnification.label(mm),
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.1.sp
                    ),
                    color = if (selected) RetroPalette.Ink else RetroPalette.Cream
                )
                Text(
                    text = "$mm mm",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 8.sp,
                        letterSpacing = 0.2.sp
                    ),
                    color = if (selected) {
                        RetroPalette.Ink.copy(alpha = 0.72f)
                    } else {
                        RetroPalette.Cream.copy(alpha = 0.6f)
                    }
                )
                if (selected && actualMm != targetMm) {
                    Text(
                        text = "≈ $actualMm",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 7.sp),
                        color = RetroPalette.Ink.copy(alpha = 0.62f)
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TlrOptionsRow(
    format: TlrFormat,
    gridEnabled: Boolean,
    lightLeakEnabled: Boolean,
    paperEnabled: Boolean,
    accent: Color,
    enabled: Boolean,
    onFormat: (TlrFormat) -> Unit,
    onToggleGrid: () -> Unit,
    onToggleLeak: () -> Unit,
    onTogglePaper: () -> Unit
) {
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        TlrFormat.entries.forEach { option ->
            TlrPill(
                text = option.label,
                selected = option == format,
                accent = accent,
                enabled = enabled,
                onClick = { onFormat(option) }
            )
        }
        TlrPill(
            text = "GRID",
            selected = gridEnabled,
            accent = accent,
            enabled = enabled,
            onClick = onToggleGrid
        )
        TlrPill(
            text = "LEAK",
            selected = lightLeakEnabled,
            accent = accent,
            enabled = enabled,
            onClick = onToggleLeak
        )
        TlrPill(
            text = "PAPER",
            selected = paperEnabled,
            accent = accent,
            enabled = enabled,
            onClick = onTogglePaper
        )
    }
}

@Composable
private fun TlrPill(
    text: String,
    selected: Boolean,
    accent: Color,
    enabled: Boolean,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(
                if (selected) accent.copy(alpha = 0.18f)
                else Color.Black.copy(alpha = 0.32f)
            )
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 7.dp, vertical = 4.dp)
            .semantics { contentDescription = text }
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 7.2.sp,
                letterSpacing = 0.35.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
            ),
            color = if (selected) accent else RetroPalette.Cream.copy(alpha = 0.72f)
        )
    }
}

internal data class TlrShot(
    val id: Long,
    val image: Bitmap?,
    val settings: FilterSettings,
    val format: TlrFormat,
    val windowBounds: Rect?,
    val galleryBounds: Rect?,
    val effectiveFocalMm: Int,
    val dateStamp: Boolean = false,
    val dateText: String = ""
)

/**
 * Fast central-shutter blink, then a short flight into the gallery thumbnail.
 * No chemical develop, no magnesium smoke.
 */
@Composable
internal fun TlrCaptureOverlay(
    shot: TlrShot,
    onShake: (Float, Float) -> Unit,
    onFlyFinished: () -> Unit
) {
    val shutter = remember { Animatable(0f) }
    val fly = remember { Animatable(0f) }
    var visible by remember { mutableStateOf(false) }
    val density = LocalDensity.current
    val shakePx = with(density) { 1.6.dp.toPx() }
    val latestOnFlyFinished by rememberUpdatedState(onFlyFinished)

    LaunchedEffect(shot.id) {
        visible = true
        shutter.snapTo(0f)
        fly.snapTo(0f)
        coroutineScope {
            launch {
                val start = System.nanoTime()
                while (true) {
                    val elapsed = (System.nanoTime() - start) / 1_000_000_000f
                    if (elapsed >= 0.09f) break
                    val decay = 1f - elapsed / 0.09f
                    onShake(
                        sin(elapsed * 70f) * shakePx * decay,
                        cos(elapsed * 53f) * shakePx * 0.6f * decay
                    )
                    withFrameNanos { }
                }
                onShake(0f, 0f)
            }
            launch {
                shutter.animateTo(1f, tween(110, easing = LinearEasing))
            }
            delay(70)
            fly.animateTo(1f, tween(300, easing = FastOutSlowInEasing))
        }
        visible = false
        latestOnFlyFinished()
    }

    DisposableEffect(shot.id) {
        onDispose { onShake(0f, 0f) }
    }

    if (!visible) return

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val rootW = with(density) { maxWidth.toPx() }
        val rootH = with(density) { maxHeight.toPx() }
        val window = shot.windowBounds
        val cardWpx = window?.width()?.toFloat() ?: (rootW * 0.68f)
        val cardHpx = window?.height()?.toFloat() ?: (cardWpx / shot.format.imageAspect)
        val cardW = with(density) { cardWpx.toDp() }
        val cardH = with(density) { cardHpx.toDp() }
        val startX = window?.exactCenterX() ?: (rootW / 2f)
        val startY = window?.exactCenterY() ?: (rootH / 2f)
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
        val targetScale = if (cardWpx > 0f) {
            (end.width() / cardWpx).coerceIn(0.10f, 1f)
        } else {
            0.2f
        }
        val baseX = startX - rootW / 2f
        val baseY = startY - rootH / 2f
        val p = fly.value
        val scale = 1f + (targetScale - 1f) * p
        val tx = baseX + (endX - startX) * p
        val ty = baseY + (endY - startY) * p
        val shutterClosure = sin(PI.toFloat() * shutter.value).coerceAtLeast(0f)

        Box(
            modifier = Modifier
                .size(cardW, cardH)
                .align(Alignment.Center)
                .graphicsLayer {
                    translationX = tx
                    translationY = ty
                    scaleX = scale
                    scaleY = scale
                    rotationZ = -6f * p
                    transformOrigin = TransformOrigin.Center
                }
                .clip(RoundedCornerShape(3.dp))
        ) {
            TlrFrame(
                shot = shot,
                shutterClosure = shutterClosure
            )
        }
    }
}

@Composable
private fun TlrFrame(shot: TlrShot, shutterClosure: Float) {
    val filter = remember(shot.settings) { previewColorFilter(shot.settings) }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0B0B09))
    ) {
        val image = shot.image
        if (image != null) {
            Image(
                bitmap = image.asImageBitmap(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                colorFilter = filter,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Color(0xFF20211C))
            )
        }
        // Quick central-shutter black-out, not a chemical reveal.
        if (shutterClosure > 0.001f) {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(
                        Color.Black.copy(
                            alpha = (shutterClosure * 0.88f).coerceIn(0f, 0.88f)
                        )
                    )
            )
        }
        if (shot.settings.plateTexture > 0.01f) {
            Image(
                painter = painterResource(R.drawable.filter_grain),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .alpha((shot.settings.plateTexture * 0.22f).coerceIn(0f, 0.25f))
            )
        }
        if (shot.settings.lightLeak > 0.001f) {
            Canvas(Modifier.fillMaxSize()) {
                drawRect(
                    brush = Brush.linearGradient(
                        colors = listOf(
                            Color(0xFFFF8A32).copy(
                                alpha = (shot.settings.lightLeak * 0.45f)
                                    .coerceIn(0f, 0.45f)
                            ),
                            Color.Transparent
                        ),
                        start = Offset(0f, 0f),
                        end = Offset(size.width * 0.72f, size.height)
                    )
                )
            }
        }
        // Chrome rim is an overlay; the image stays full-bleed so the flight
        // starts at exactly the measured WYSIWYG window.
        Box(
            Modifier
                .fillMaxSize()
                .border(1.7.dp, RetroPalette.TlrChrome.copy(alpha = 0.86f))
        )
        Box(
            Modifier
                .fillMaxSize()
                .padding(3.dp)
                .border(1.dp, Color.Black.copy(alpha = 0.30f))
        )
        Text(
            text = "TLR · ${shot.format.label} · ${shot.effectiveFocalMm} MM",
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(5.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(Color.Black.copy(alpha = 0.32f))
                .padding(horizontal = 4.dp, vertical = 2.dp),
            style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = FontFamily.Monospace,
                fontSize = 7.sp,
                letterSpacing = 0.6.sp
            ),
            color = RetroPalette.TlrChrome.copy(alpha = 0.9f)
        )

        if (shot.dateStamp) {
            TlrDateOverlay(
                dateText = shot.dateText,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 10.dp, bottom = 8.dp)
            )
        }
    }
}
