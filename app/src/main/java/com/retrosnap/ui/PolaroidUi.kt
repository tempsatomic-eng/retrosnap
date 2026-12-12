package com.retrosnap.ui

import android.graphics.Bitmap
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
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.retrosnap.R
import com.retrosnap.model.FilterSettings
import com.retrosnap.model.PolaroidFormat
import com.retrosnap.model.PolaroidLayout
import com.retrosnap.ui.theme.RetroPalette
import kotlinx.coroutines.delay

/**
 * Transparent WYSIWYG window plus the physical Polaroid card. The image window
 * is measured in root pixels and handed to GlesCameraPreview, which renders the
 * camera only inside that rectangle. Everything outside is black.
 */
@Composable
internal fun PolaroidViewfinderOverlay(
    format: PolaroidFormat,
    frameEnabled: Boolean,
    dateStamp: Boolean,
    dateText: String,
    brandWatermark: Boolean,
    onDateClick: () -> Unit = {},
    onImageWindowBounds: (Rect) -> Unit
) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val availableW = (maxWidth - 24.dp).coerceAtLeast(0.dp)
        val availableH = (maxHeight - 8.dp).coerceAtLeast(0.dp)
        val imageAspect = format.imageAspect

        val cardAspect = PolaroidLayout.cardAspect(format)
        val cardWidth = if (frameEnabled) {
            minOf(availableW, availableH * cardAspect)
        } else {
            0.dp
        }
        val cardHeight = if (frameEnabled) cardWidth / cardAspect else 0.dp
        val cardLeft = if (frameEnabled) (maxWidth - cardWidth) / 2f else 0.dp
        val cardTop = if (frameEnabled) (maxHeight - cardHeight) / 2f else 0.dp

        val imageWidth = if (frameEnabled) {
            cardWidth * PolaroidLayout.IMAGE_WIDTH_FRACTION
        } else {
            minOf(availableW, availableH * imageAspect)
        }
        val imageHeight = imageWidth / imageAspect
        val sideMargin = if (frameEnabled) cardWidth * PolaroidLayout.SIDE_MARGIN else 0.dp
        val topMargin = if (frameEnabled) cardWidth * PolaroidLayout.TOP_MARGIN else 0.dp
        val bottomMargin = if (frameEnabled) cardWidth * PolaroidLayout.BOTTOM_MARGIN else 0.dp
        val imageLeft = if (frameEnabled) {
            cardLeft + sideMargin
        } else {
            (maxWidth - imageWidth) / 2f
        }
        val imageTop = if (frameEnabled) {
            cardTop + topMargin
        } else {
            (maxHeight - imageHeight) / 2f
        }

        Canvas(Modifier.fillMaxSize()) {
            if (frameEnabled) {
                val paper = Brush.verticalGradient(
                    0f to RetroPalette.PolaroidPaper,
                    1f to RetroPalette.PolaroidPaperDeep,
                    startY = cardTop.toPx(),
                    endY = (cardTop + cardHeight).toPx()
                )
                val leftPx = cardLeft.toPx()
                val topPx = cardTop.toPx()
                val cardWidthPx = cardWidth.toPx()
                val cardHeightPx = cardHeight.toPx()
                val imageLeftPx = imageLeft.toPx()
                val imageTopPx = imageTop.toPx()
                val imageWidthPx = imageWidth.toPx()
                val imageHeightPx = imageHeight.toPx()
                val bottomPx = bottomMargin.toPx()

                drawRect(
                    brush = paper,
                    topLeft = Offset(leftPx, topPx),
                    size = Size(cardWidthPx, topMargin.toPx())
                )
                drawRect(
                    brush = paper,
                    topLeft = Offset(leftPx, imageTopPx),
                    size = Size(sideMargin.toPx(), imageHeightPx)
                )
                drawRect(
                    brush = paper,
                    topLeft = Offset(imageLeftPx + imageWidthPx, imageTopPx),
                    size = Size(sideMargin.toPx(), imageHeightPx)
                )
                drawRect(
                    brush = paper,
                    topLeft = Offset(leftPx, imageTopPx + imageHeightPx),
                    size = Size(cardWidthPx, bottomPx)
                )
                drawRect(
                    color = Color.Black.copy(alpha = 0.15f),
                    topLeft = Offset(leftPx, topPx),
                    size = Size(cardWidthPx, cardHeightPx),
                    style = Stroke(width = 1.dp.toPx())
                )
                drawRect(
                    color = Color.Black.copy(alpha = 0.12f),
                    topLeft = Offset(imageLeftPx, imageTopPx),
                    size = Size(imageWidthPx, imageHeightPx),
                    style = Stroke(width = 1.dp.toPx())
                )
            } else {
                drawRect(
                    color = Color.White.copy(alpha = 0.30f),
                    topLeft = Offset(imageLeft.toPx(), imageTop.toPx()),
                    size = Size(imageWidth.toPx(), imageHeight.toPx()),
                    style = Stroke(width = 1.dp.toPx())
                )
            }
        }

        if (frameEnabled) {
            Row(
                modifier = Modifier
                    .offset(x = imageLeft, y = imageTop + imageHeight)
                    .width(imageWidth)
                    .height(bottomMargin)
                    .padding(horizontal = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                if (brandWatermark) {
                    Text(
                        text = "Polaroid",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 7.5.sp,
                            letterSpacing = 1.1.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        color = RetroPalette.PolaroidInk
                    )
                } else {
                    Spacer(Modifier.weight(1f))
                }
                Text(
                    text = if (dateStamp) dateText else format.label,
                    modifier = Modifier
                        .clickable(enabled = dateStamp, onClick = onDateClick)
                        .padding(horizontal = 2.dp, vertical = 3.dp),
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = if (dateStamp) PolaroidScript else FontFamily.Monospace,
                        fontSize = if (dateStamp) 9.5.sp else 7.5.sp,
                        letterSpacing = if (dateStamp) 0.1.sp else 0.4.sp
                    ),
                    color = RetroPalette.PolaroidInk.copy(
                        alpha = if (dateStamp) 0.92f else 0.52f
                    )
                )
            }
        }

        Box(
            modifier = Modifier
                .offset(x = imageLeft, y = imageTop)
                .size(imageWidth, imageHeight)
                .onGloballyPositioned { coordinates ->
                    val bounds = coordinates.boundsInRoot()
                    onImageWindowBounds(
                        Rect(
                            bounds.left.toInt(),
                            bounds.top.toInt(),
                            bounds.right.toInt(),
                            bounds.bottom.toInt()
                        )
                    )
                },
            contentAlignment = Alignment.BottomEnd
        ) {
            if (!frameEnabled && dateStamp) {
                Text(
                    text = dateText,
                    modifier = Modifier
                        .clickable(onClick = onDateClick)
                        .padding(8.dp),
                    style = MaterialTheme.typography.bodyLarge.copy(
                        fontFamily = PolaroidScript,
                        fontSize = 14.sp,
                        color = Color(0xFFF6E9D1),
                        shadow = Shadow(
                            color = Color.Black.copy(alpha = 0.85f),
                            offset = Offset(0f, 1.5f),
                            blurRadius = 3f
                        )
                    )
                )
            }
        }
    }
}

@Composable
internal fun PolaroidFocalSelector(
    selectedMm: Int,
    accent: Color,
    enabled: Boolean,
    onSelected: (Int) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically
    ) {
        PolaroidLayout.FOCAL_STEPS_MM.forEach { mm ->
            val selected = mm == selectedMm
            Column(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(if (selected) accent else Color(0xF0161513))
                    .clickable(enabled = enabled) { onSelected(mm) }
                    .padding(horizontal = 13.dp, vertical = 6.dp)
                    .semantics {
                        contentDescription = "Polaroid focal length $mm millimeters"
                    },
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = com.retrosnap.model.FocalMagnification.label(mm),
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.2.sp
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
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PolaroidOptionsRow(
    format: PolaroidFormat,
    frameEnabled: Boolean,
    brandWatermark: Boolean,
    accent: Color,
    enabled: Boolean,
    onFormat: (PolaroidFormat) -> Unit,
    onToggleFrame: () -> Unit,
    onToggleBrand: () -> Unit
) {
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        PolaroidFormat.entries.forEach { option ->
            val selected = option == format
            PolaroidOptionPill(
                text = option.label,
                selected = selected,
                accent = accent,
                enabled = enabled,
                onClick = { onFormat(option) }
            )
        }
        PolaroidOptionPill(
            text = if (frameEnabled) "FRAME ON" else "FRAME OFF",
            selected = frameEnabled,
            accent = accent,
            enabled = enabled,
            onClick = onToggleFrame
        )
        WatermarkBrandPill(
            label = "POLAROID",
            enabled = brandWatermark,
            accent = accent,
            enabledControl = enabled,
            onClick = onToggleBrand
        )
    }
}

@Composable
private fun PolaroidOptionPill(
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
                if (selected) accent.copy(alpha = 0.16f)
                else Color.Black.copy(alpha = 0.28f)
            )
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 9.dp, vertical = 5.dp)
            .semantics { contentDescription = text }
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 7.6.sp,
                letterSpacing = 0.6.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
            ),
            color = if (selected) accent else RetroPalette.Cream.copy(alpha = 0.70f)
        )
    }
}

internal data class PolaroidShotSpec(
    val image: Bitmap?,
    val settings: FilterSettings,
    val format: PolaroidFormat,
    val frameEnabled: Boolean,
    val dateStamp: Boolean,
    val dateText: String,
    val showBrand: Boolean = true
)

internal data class PolaroidTempThumbnail(
    val image: Bitmap,
    val settings: FilterSettings,
    val instantFrame: Boolean = false
)

/**
 * Sequence: white flash (owned by CameraScreen) -> develop -> fly into the
 * gallery thumbnail. It never waits for full-resolution JPEG processing.
 * The visual spec is frozen at shutter time.
 */
@Composable
internal fun PolaroidCaptureOverlay(
    trigger: Int,
    spec: PolaroidShotSpec?,
    startBounds: Rect?,
    galleryBounds: Rect?,
    onFlyFinished: () -> Unit
) {
    val currentSpec = spec ?: return
    val develop = remember { Animatable(0f) }
    val fly = remember { Animatable(0f) }
    var visible by remember { mutableStateOf(false) }
    val latestOnFlyFinished by rememberUpdatedState(onFlyFinished)

    LaunchedEffect(trigger) {
        if (trigger <= 0) {
            visible = false
            return@LaunchedEffect
        }
        visible = true
        develop.snapTo(0f)
        fly.snapTo(0f)
        delay(80)
        develop.animateTo(
            targetValue = 1f,
            animationSpec = tween(850, easing = LinearOutSlowInEasing)
        )
        fly.animateTo(
            targetValue = 1f,
            animationSpec = tween(330, easing = FastOutSlowInEasing)
        )
        visible = false
        latestOnFlyFinished()
    }

    if (!visible) return

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val density = LocalDensity.current
        val cardWidth = minOf(220.dp, maxWidth * 0.62f)
        val imageAspect = currentSpec.format.imageAspect
        val cardAspect = if (currentSpec.frameEnabled) {
            PolaroidLayout.cardAspect(currentSpec.format)
        } else {
            imageAspect
        }
        val cardHeight = cardWidth / cardAspect
        val cardWidthPx = with(density) { cardWidth.toPx() }
        val rootWidthPx = with(density) { maxWidth.toPx() }
        val rootHeightPx = with(density) { maxHeight.toPx() }
        val startX = startBounds?.exactCenterX() ?: (rootWidthPx / 2f)
        val startY = startBounds?.exactCenterY() ?: (rootHeightPx / 2f)
        val fallbackEnd = with(density) {
            Rect(
                24.dp.roundToPx(),
                (rootHeightPx - 120.dp.toPx()).toInt(),
                78.dp.roundToPx(),
                (rootHeightPx - 66.dp.toPx()).toInt()
            )
        }
        val end = galleryBounds ?: fallbackEnd
        val endX = end.exactCenterX()
        val endY = end.exactCenterY()
        val targetScale = if (cardWidthPx > 0f) end.width() / cardWidthPx else 0.25f
        val flyProgress = fly.value
        val baseTranslationX = startX - rootWidthPx / 2f
        val baseTranslationY = startY - rootHeightPx / 2f
        val flyTranslationX = baseTranslationX + (endX - startX) * flyProgress
        val flyTranslationY = baseTranslationY + (endY - startY) * flyProgress
        val scale = 1f + (targetScale - 1f) * flyProgress
        val rotation = -7f * flyProgress
        val developProgress = develop.value

        Box(
            modifier = Modifier
                .size(cardWidth, cardHeight)
                .align(Alignment.Center)
                .graphicsLayer {
                    translationX = flyTranslationX
                    translationY = flyTranslationY
                    scaleX = scale
                    scaleY = scale
                    rotationZ = rotation
                    transformOrigin = TransformOrigin.Center
                }
                .clip(RoundedCornerShape(2.dp))
        ) {
            PolaroidDevelopingCard(
                spec = currentSpec,
                develop = developProgress
            )
        }
    }
}

@Composable
private fun PolaroidDevelopingCard(
    spec: PolaroidShotSpec,
    develop: Float
) {
    val image = spec.image
    val settings = spec.settings
    val format = spec.format
    val frameEnabled = spec.frameEnabled
    val dateStamp = spec.dateStamp
    val dateText = spec.dateText
    if (!frameEnabled) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(RetroPalette.SoftBlack)
                .border(1.dp, RetroPalette.Cream.copy(alpha = 0.25f))
        ) {
            DevelopingImage(
                image = image,
                settings = settings,
                develop = develop,
                modifier = Modifier.fillMaxSize()
            )
            if (dateStamp) {
                Text(
                    text = dateText,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(5.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(Color.Black.copy(alpha = 0.22f))
                        .padding(horizontal = 4.dp, vertical = 2.dp)
                        .alpha((0.25f + 0.75f * develop).coerceIn(0f, 1f)),
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = FontFamily.Monospace,
                        fontSize = 7.5.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    color = RetroPalette.DateOrange
                )
            }
        }
        return
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(RetroPalette.PolaroidPaper)
    ) {
        val imageWidth = maxWidth * PolaroidLayout.IMAGE_WIDTH_FRACTION
        val imageHeight = imageWidth / format.imageAspect
        val side = maxWidth * PolaroidLayout.SIDE_MARGIN
        val top = maxWidth * PolaroidLayout.TOP_MARGIN
        val bottom = maxWidth * PolaroidLayout.BOTTOM_MARGIN

        Box(
            modifier = Modifier
                .offset(x = side, y = top)
                .size(imageWidth, imageHeight)
                .background(RetroPalette.SoftBlack)
        ) {
            DevelopingImage(
                image = image,
                settings = settings,
                develop = develop,
                modifier = Modifier.fillMaxSize()
            )
        }

        Row(
            modifier = Modifier
                .offset(x = side, y = top + imageHeight)
                .width(imageWidth)
                .height(bottom)
                .padding(horizontal = 2.dp)
                .alpha((0.25f + 0.75f * develop).coerceIn(0f, 1f)),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            if (spec.showBrand) {
                Text(
                    text = "Polaroid",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 7.sp,
                        letterSpacing = 1.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    color = RetroPalette.PolaroidInk
                )
            } else {
                Spacer(Modifier.weight(1f))
            }
            Text(
                text = if (dateStamp) dateText else format.label,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = if (dateStamp) PolaroidScript else FontFamily.Monospace,
                    fontSize = if (dateStamp) 9.sp else 7.sp
                ),
                color = RetroPalette.PolaroidInk.copy(alpha = 0.8f)
            )
        }
    }
}

@Composable
private fun DevelopingImage(
    image: Bitmap?,
    settings: FilterSettings,
    develop: Float,
    modifier: Modifier = Modifier
) {
    val colorFilter = remember(settings) { previewColorFilter(settings) }
    val imageAlpha = (0.18f + 0.82f * develop).coerceIn(0f, 1f)
    val veil = ((1f - develop) * (1f - develop) * 0.86f).coerceIn(0f, 1f)

    Box(modifier.background(RetroPalette.SoftBlack)) {
        if (image != null) {
            Image(
                bitmap = image.asImageBitmap(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                colorFilter = colorFilter,
                modifier = Modifier
                    .fillMaxSize()
                    .alpha(imageAlpha)
            )
        }
        Box(
            Modifier
                .fillMaxSize()
                .background(Color.White.copy(alpha = veil))
        )
        if (settings.vignette > 0.02f) {
            Canvas(Modifier.fillMaxSize()) {
                drawRect(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color.Transparent,
                            Color.Black.copy(
                                alpha = (settings.vignette * 0.50f).coerceIn(0f, 0.55f)
                            )
                        ),
                        center = Offset(size.width / 2f, size.height / 2f),
                        radius = maxOf(size.width, size.height) * 0.72f
                    )
                )
            }
        }
        val grainAlpha = (settings.grain * 1.8f * develop).coerceIn(0f, 0.45f)
        if (grainAlpha > 0.01f) {
            Image(
                painter = painterResource(R.drawable.filter_grain),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .alpha(grainAlpha)
            )
        }
    }
}
