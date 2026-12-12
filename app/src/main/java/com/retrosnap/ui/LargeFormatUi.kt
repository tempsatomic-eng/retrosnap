package com.retrosnap.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Rect
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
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
import com.retrosnap.model.PlateFormat
import com.retrosnap.model.PlateLayout
import com.retrosnap.ui.theme.RetroPalette
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

/**
 * Full-screen frosted matte with a real hole for the plate window. It sits above
 * the preview and below the controls, so the image itself is never tinted.
 */
@Composable
internal fun GroundGlassBackdrop(window: Rect?) {
    // Do not black out the whole preview for the first frame before the
    // measured window arrives; the overlay will report it next frame.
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
        val shadow = Color(0xE614140F)
        val top = piece.top.coerceIn(0f, size.height)
        val bottom = piece.bottom.coerceIn(0f, size.height)
        val left = piece.left.coerceIn(0f, size.width)
        val right = piece.right.coerceIn(0f, size.width)
        // Four explicit rectangles instead of an even-odd path: the image hole
        // stays transparent on every Compose/GLES combination.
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
                    alpha = 0.075f
                )
                drawRect(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color.Transparent,
                            Color.Black.copy(alpha = 0.55f)
                        ),
                        center = Offset(
                            piece.center.x,
                            piece.center.y
                        ),
                        radius = max(size.width, size.height) * 0.72f
                    )
                )
            }
        }
        grainAndVignette(0f, 0f, size.width, top)
        grainAndVignette(0f, top, left, bottom - top)
        grainAndVignette(right, top, size.width - right, bottom - top)
        grainAndVignette(0f, bottom, size.width, size.height - bottom)

        drawRect(
            color = Color.Black.copy(alpha = 0.55f),
            topLeft = Offset(left, top),
            size = Size((right - left).coerceAtLeast(0f), (bottom - top).coerceAtLeast(0f)),
            style = Stroke(width = 3.dp.toPx())
        )
        drawRect(
            color = RetroPalette.PlateBrass.copy(alpha = 0.28f),
            topLeft = Offset(left, top),
            size = Size((right - left).coerceAtLeast(0f), (bottom - top).coerceAtLeast(0f)),
            style = Stroke(width = 1.dp.toPx())
        )
    }
}

@Composable
internal fun LargeFormatViewfinderOverlay(
    sheet: PlateFormat,
    gridEnabled: Boolean,
    dateStamp: Boolean,
    dateText: String,
    onDateClick: () -> Unit = {},
    onWindowBounds: (Rect) -> Unit
) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val availableW = (maxWidth - 16.dp).coerceAtLeast(0.dp)
        val availableH = (maxHeight - 8.dp).coerceAtLeast(0.dp)
        val imageWidth = minOf(availableW, availableH * sheet.imageAspect)
        val imageHeight = imageWidth / sheet.imageAspect
        val imageLeft = (maxWidth - imageWidth) / 2f
        val imageTop = (maxHeight - imageHeight) / 2f

        Canvas(Modifier.fillMaxSize()) {
            val left = imageLeft.toPx()
            val top = imageTop.toPx()
            val right = left + imageWidth.toPx()
            val bottom = top + imageHeight.toPx()
            drawRect(
                color = RetroPalette.PlateBrass.copy(alpha = 0.72f),
                topLeft = Offset(left, top),
                size = Size(right - left, bottom - top),
                style = Stroke(width = 1.4.dp.toPx())
            )
            drawRect(
                color = Color.Black.copy(alpha = 0.32f),
                topLeft = Offset(left - 2.dp.toPx(), top - 2.dp.toPx()),
                size = Size(
                    right - left + 4.dp.toPx(),
                    bottom - top + 4.dp.toPx()
                ),
                style = Stroke(width = 1.dp.toPx())
            )
            val corner = 13.dp.toPx()
            val cornerColor = RetroPalette.PlateBrass.copy(alpha = 0.85f)
            val cw = 1.5.dp.toPx()
            // corner crop marks
            drawLine(cornerColor, Offset(left, top), Offset(left + corner, top), cw)
            drawLine(cornerColor, Offset(left, top), Offset(left, top + corner), cw)
            drawLine(cornerColor, Offset(right, top), Offset(right - corner, top), cw)
            drawLine(cornerColor, Offset(right, top), Offset(right, top + corner), cw)
            drawLine(cornerColor, Offset(left, bottom), Offset(left + corner, bottom), cw)
            drawLine(cornerColor, Offset(left, bottom), Offset(left, bottom - corner), cw)
            drawLine(cornerColor, Offset(right, bottom), Offset(right - corner, bottom), cw)
            drawLine(cornerColor, Offset(right, bottom), Offset(right, bottom - corner), cw)

            if (gridEnabled) {
                val gridColor = RetroPalette.Cream.copy(alpha = 0.20f)
                PlateLayout.GRID_FRACTIONS.forEach { f ->
                    drawLine(
                        gridColor,
                        Offset(left + (right - left) * f, top),
                        Offset(left + (right - left) * f, bottom),
                        0.6.dp.toPx()
                    )
                    drawLine(
                        gridColor,
                        Offset(left, top + (bottom - top) * f),
                        Offset(right, top + (bottom - top) * f),
                        0.6.dp.toPx()
                    )
                }
                drawLine(
                    RetroPalette.Cream.copy(alpha = 0.11f),
                    Offset(left + (right - left) / 2f, top),
                    Offset(left + (right - left) / 2f, bottom),
                    0.6.dp.toPx()
                )
                drawLine(
                    RetroPalette.Cream.copy(alpha = 0.11f),
                    Offset(left, top + (bottom - top) / 2f),
                    Offset(right, top + (bottom - top) / 2f),
                    0.6.dp.toPx()
                )
            }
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
                PlateDateOverlay(
                    dateText = dateText,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .clickable(onClick = onDateClick)
                        .padding(end = 14.dp, bottom = 12.dp)
                )
            }
        }
    }
}

@Composable
internal fun LargeFormatFocalSelector(
    targetMm: Int,
    actualMm: Int,
    accent: Color,
    enabled: Boolean,
    onSelected: (Int) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically
    ) {
        PlateLayout.FOCAL_STEPS_MM.forEach { mm ->
            val selected = mm == targetMm
            Column(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(if (selected) accent else Color(0xF0161513))
                    .clickable(enabled = enabled) { onSelected(mm) }
                    .padding(horizontal = 12.dp, vertical = 6.dp)
                    .semantics {
                        contentDescription = "Large format lens $mm millimeters"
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
                        text = "≈ $actualMm mm",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 7.sp
                        ),
                        color = RetroPalette.Ink.copy(alpha = 0.62f)
                    )
                }
            }
        }
    }
}

@Composable
internal fun LargeFormatOptionsRow(
    sheet: PlateFormat,
    gridEnabled: Boolean,
    accent: Color,
    enabled: Boolean,
    onSheet: (PlateFormat) -> Unit,
    onToggleGrid: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically
    ) {
        PlateFormat.entries.forEach { option ->
            PlateOptionPill(
                text = option.label,
                selected = option == sheet,
                accent = accent,
                enabled = enabled,
                onClick = { onSheet(option) }
            )
        }
        PlateOptionPill(
            text = if (gridEnabled) "GRID ON" else "GRID OFF",
            selected = gridEnabled,
            accent = accent,
            enabled = enabled,
            onClick = onToggleGrid
        )
    }
}

@Composable
private fun PlateOptionPill(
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
                else Color.Black.copy(alpha = 0.30f)
            )
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 9.dp, vertical = 5.dp)
            .semantics { contentDescription = text }
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 7.6.sp,
                letterSpacing = 0.5.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
            ),
            color = if (selected) accent else RetroPalette.Cream.copy(alpha = 0.72f)
        )
    }
}

internal data class LargeFormatShot(
    val id: Long,
    val image: Bitmap?,
    val settings: FilterSettings,
    val sheet: PlateFormat,
    val windowBounds: Rect?,
    val galleryBounds: Rect?,
    val effectiveFocalMm: Int,
    val dateStamp: Boolean = false,
    val dateText: String = ""
)

/**
 * Magnesium ignition -> darkroom reveal -> mechanical plate extraction.
 * Each shot has its own keyed overlay, so a second shutter press cannot cancel
 * the first plate.
 */
@Composable
internal fun LargeFormatCaptureOverlay(
    shot: LargeFormatShot,
    onShake: (Float, Float) -> Unit,
    onExtract: () -> Unit,
    onFlyFinished: () -> Unit
) {
    val flash = remember { Animatable(0f) }
    val smoke = remember { Animatable(0f) }
    val develop = remember { Animatable(0f) }
    val fly = remember { Animatable(0f) }
    var visible by remember { mutableStateOf(false) }
    val density = LocalDensity.current
    val shakeAmp = with(density) { 2.5.dp.toPx() }
    val shakeAmpY = with(density) { 1.8.dp.toPx() }
    val latestOnFlyFinished by rememberUpdatedState(onFlyFinished)
    val latestOnExtract by rememberUpdatedState(onExtract)

    LaunchedEffect(shot.id) {
        visible = true
        flash.snapTo(0f)
        smoke.snapTo(0f)
        develop.snapTo(0f)
        fly.snapTo(0f)
        coroutineScope {
            launch {
                flash.animateTo(
                    1f,
                    androidx.compose.animation.core.keyframes {
                        durationMillis = 300
                        0f at 0
                        0.98f at 10
                        0.98f at 52
                        0.42f at 86
                        0.80f at 112
                        0.55f at 150
                        0.18f at 205
                        0f at 300
                    }
                )
            }
            launch {
                delay(80)
                smoke.animateTo(1f, tween(650, easing = LinearOutSlowInEasing))
            }
            launch {
                val start = System.nanoTime()
                while (true) {
                    val elapsed = (System.nanoTime() - start) / 1_000_000_000f
                    if (elapsed >= 0.18f) break
                    val decay = 1f - elapsed / 0.18f
                    onShake(
                        sin(elapsed * 60f) * shakeAmp * decay,
                        cos(elapsed * 47f) * shakeAmpY * decay
                    )
                    withFrameNanos { }
                }
                onShake(0f, 0f)
            }
            delay(170)
            develop.animateTo(
                1f,
                tween(950, easing = LinearOutSlowInEasing)
            )
            onShake(0f, 0f)
            latestOnExtract()
            fly.animateTo(1f, tween(380, easing = FastOutSlowInEasing))
        }
        visible = false
        latestOnFlyFinished()
    }

    DisposableEffect(shot.id) {
        onDispose { onShake(0f, 0f) }
    }

    if (!visible) return

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val density = LocalDensity.current
        val rootW = with(density) { maxWidth.toPx() }
        val rootH = with(density) { maxHeight.toPx() }
        val window = shot.windowBounds
        val cardWpx = window?.width()?.toFloat() ?: (rootW * 0.68f)
        val cardHpx = window?.height()?.toFloat() ?: (cardWpx / shot.sheet.imageAspect)
        val cardW = with(density) { cardWpx.toDp() }
        val cardH = with(density) { cardHpx.toDp() }
        val recoilOffset = with(density) { 5.dp.toPx() }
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
        val flyP = fly.value
        val recoil = when {
            flyP < 0.2f -> sin(flyP / 0.2f * PI.toFloat() / 2f)
            flyP < 0.45f -> 1f - (flyP - 0.2f) / 0.25f
            else -> 0f
        }
        val scale = (1f - 0.04f * recoil) * (1f + (targetScale - 1f) * flyP)
        val tx = baseX + (endX - startX) * flyP
        val ty = baseY - recoilOffset * recoil + (endY - startY) * flyP
        val rotation = -1.2f * recoil - 9f * flyP

        Box(
            modifier = Modifier
                .size(cardW, cardH)
                .align(Alignment.Center)
                .graphicsLayer {
                    translationX = tx
                    translationY = ty
                    scaleX = scale
                    scaleY = scale
                    rotationZ = rotation
                    transformOrigin = TransformOrigin.Center
                }
                .clip(RoundedCornerShape(2.dp))
        ) {
            PlateDevelopCard(
                shot = shot,
                develop = develop.value
            )
        }

        if (flash.value > 0.001f || smoke.value > 0.001f) {
            Canvas(Modifier.fillMaxSize()) {
                val f = flash.value
                if (f > 0.001f) {
                    drawRect(Color(0xFFFFE7B8).copy(alpha = (f * 0.34f).coerceIn(0f, 0.55f)))
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                Color(0xFFFFF7E4).copy(alpha = (f * 0.95f).coerceIn(0f, 1f)),
                                Color(0xFFFFD36B).copy(alpha = (f * 0.32f).coerceIn(0f, 0.5f)),
                                Color.Transparent
                            ),
                            center = Offset(size.width * 0.46f, size.height * 0.42f),
                            radius = max(size.width, size.height) * 0.90f
                        ),
                        radius = max(size.width, size.height) * 0.90f,
                        center = Offset(size.width * 0.46f, size.height * 0.42f)
                    )
                }
                val s = smoke.value
                if (s > 0.001f) {
                    val fade = sin(s * PI.toFloat()).coerceAtLeast(0f)
                    for (i in 0..2) {
                        val cx = size.width * (0.30f + 0.22f * i) + s * size.width * 0.08f
                        val cy = size.height * 0.54f - s * size.height * 0.18f
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    Color(0xFFD9D0C2).copy(alpha = 0.18f * fade),
                                    Color.Transparent
                                ),
                                center = Offset(cx, cy),
                                radius = size.minDimension * (0.10f + 0.42f * s)
                            ),
                            radius = size.minDimension * (0.10f + 0.42f * s),
                            center = Offset(cx, cy)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PlateDevelopCard(
    shot: LargeFormatShot,
    develop: Float
) {
    val negative = remember {
        ColorFilter.colorMatrix(
            ColorMatrix(
                floatArrayOf(
                    -1f, 0f, 0f, 0f, 255f,
                    0f, -1f, 0f, 0f, 255f,
                    0f, 0f, -1f, 0f, 255f,
                    0f, 0f, 0f, 1f, 0f
                )
            )
        )
    }
    val positive = remember(shot.settings) { previewColorFilter(shot.settings) }
    val image = shot.image

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF17120E))
            .border(1.4.dp, RetroPalette.PlateBrass.copy(alpha = 0.8f))
    ) {
        Box(Modifier.fillMaxSize().padding(3.dp).background(Color(0xFF1E1914))) {
            if (image != null) {
                Image(
                    bitmap = image.asImageBitmap(),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    colorFilter = positive,
                    modifier = Modifier.fillMaxSize()
                )
                if (develop < 0.92f) {
                    Image(
                        bitmap = image.asImageBitmap(),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        colorFilter = negative,
                        modifier = Modifier
                            .fillMaxSize()
                            .alpha(((1f - develop) * 0.55f).coerceIn(0f, 0.55f))
                    )
                }
            } else {
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(Color(0xFF241B13))
                )
            }

            // A wave of dark cells/plates revealing the positive image.
            Canvas(Modifier.fillMaxSize()) {
                val cols = 6
                val rows = 8
                val cw = size.width / cols
                val ch = size.height / rows
                for (row in 0 until rows) {
                    for (col in 0 until cols) {
                        val cx = col.toFloat() / (cols - 1).coerceAtLeast(1)
                        val cy = row.toFloat() / (rows - 1).coerceAtLeast(1)
                        val jitter = ((col * 31 + row * 17 + shot.id.toInt()) % 11) / 110f
                        val start = 0.04f + 0.62f * (0.62f * cx + 0.38f * cy) + jitter
                        val reveal = ((develop - start) / 0.34f).coerceIn(0f, 1f)
                        if (reveal < 0.995f) {
                            drawRect(
                                color = Color(0xFF090705).copy(
                                    alpha = (1f - reveal).coerceIn(0f, 1f) * 0.96f
                                ),
                                topLeft = Offset(col * cw, row * ch),
                                size = Size(cw + 1f, ch + 1f)
                            )
                        }
                    }
                }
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

            Canvas(Modifier.fillMaxSize()) {
                drawRect(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color.Transparent,
                            Color.Black.copy(
                                alpha = (shot.settings.vignette * 0.55f)
                                    .coerceIn(0f, 0.6f)
                            )
                        ),
                        center = center,
                        radius = max(size.width, size.height) * 0.72f
                    )
                )
            }

            if (shot.dateStamp) {
                PlateDateOverlay(
                    dateText = shot.dateText,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(end = 12.dp, bottom = 10.dp)
                )
            }
            Text(
                text = "PLATE ${shot.effectiveFocalMm} MM",
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(5.dp)
                    .alpha((0.18f + 0.82f * develop).coerceIn(0f, 1f)),
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = FontFamily.Monospace,
                    fontSize = 7.sp,
                    letterSpacing = 0.9.sp
                ),
                color = RetroPalette.PlateBrass.copy(alpha = 0.85f)
            )
        }
    }
}
