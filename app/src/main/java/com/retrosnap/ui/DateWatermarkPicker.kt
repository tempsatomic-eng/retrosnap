package com.retrosnap.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.retrosnap.model.CaptureMode
import com.retrosnap.ui.theme.RetroPalette
import java.time.LocalDate
import java.time.YearMonth
import kotlin.math.abs

private data class DatePickerStyle(
    val background: Color,
    val panel: Color,
    val accent: Color,
    val text: Color,
    val muted: Color,
    val font: FontFamily,
    val italic: Boolean,
    val numberSize: Int
)

private fun styleFor(mode: CaptureMode): DatePickerStyle = when (mode) {
    CaptureMode.DIGICAM -> DatePickerStyle(
        background = Color.Black.copy(alpha = 0.62f),
        panel = Color(0xFF14140F),
        accent = RetroPalette.Amber,
        text = RetroPalette.Cream,
        muted = RetroPalette.CreamAlpha45,
        font = FontFamily.Monospace,
        italic = false,
        numberSize = 17
    )

    CaptureMode.INSTANT -> DatePickerStyle(
        background = Color.Black.copy(alpha = 0.50f),
        panel = RetroPalette.InstantPaper,
        accent = RetroPalette.MintDeep,
        text = RetroPalette.InstantInk,
        muted = RetroPalette.InstantInk.copy(alpha = 0.42f),
        font = FontFamily.Monospace,
        italic = false,
        numberSize = 17
    )

    CaptureMode.OLD_POLAROID -> DatePickerStyle(
        background = Color.Black.copy(alpha = 0.55f),
        panel = RetroPalette.PolaroidPaper,
        accent = RetroPalette.PolaroidAccent,
        text = RetroPalette.PolaroidInk,
        muted = RetroPalette.PolaroidInk.copy(alpha = 0.42f),
        font = PolaroidScript,
        italic = false,
        numberSize = 21
    )

    CaptureMode.LARGE_FORMAT -> DatePickerStyle(
        background = Color.Black.copy(alpha = 0.62f),
        panel = RetroPalette.PlateGlass,
        accent = RetroPalette.PlateBrass,
        text = RetroPalette.PlateSilver,
        muted = RetroPalette.PlateSilver.copy(alpha = 0.42f),
        font = PlateScript,
        italic = false,
        numberSize = 22
    )

    CaptureMode.TLR_FILM -> DatePickerStyle(
        background = Color.Black.copy(alpha = 0.62f),
        panel = RetroPalette.TlrBlack,
        accent = RetroPalette.TlrChrome,
        text = RetroPalette.Cream,
        muted = RetroPalette.CreamAlpha45,
        font = FontFamily.Serif,
        italic = true,
        numberSize = 18
    )
}

/**
 * Three independent scrollable columns. The typography, colours and paper are
 * taken from the mode's date watermark, so the control feels like part of the
 * frame rather than a generic system dialog.
 */
@Composable
internal fun DateWatermarkPicker(
    mode: CaptureMode,
    initialDate: LocalDate,
    onApply: (LocalDate?) -> Unit,
    onDismiss: () -> Unit
) {
    val style = remember(mode) { styleFor(mode) }
    val today = remember { LocalDate.now() }
    var day by remember { mutableIntStateOf(initialDate.dayOfMonth) }
    var month by remember { mutableIntStateOf(initialDate.monthValue) }
    var year by remember { mutableIntStateOf(initialDate.year) }
    val maxDay = remember(month, year) { YearMonth.of(year, month).lengthOfMonth() }
    LaunchedEffect(maxDay) {
        if (day > maxDay) day = maxDay
    }

    val days = (1..maxDay).toList()
    val months = (1..12).toList()
    val currentYear = today.year
    val years = (1900..currentYear + 1).toList()

    Dialog(
        // Back/outside means "keep what I scrolled to"; the explicit
        // ОТМЕНА button is the only discard path.
        onDismissRequest = {
            onApply(LocalDate.of(year, month, day))
        },
        properties = DialogProperties(
            dismissOnBackPress = true,
            dismissOnClickOutside = true,
            usePlatformDefaultWidth = false
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(style.background)
                .clickable(onClick = onDismiss),
            contentAlignment = Alignment.Center
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth(0.92f)
                    .widthIn(max = 370.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(style.panel)
                    .border(
                        1.dp,
                        style.accent.copy(alpha = 0.55f),
                        RoundedCornerShape(16.dp)
                    )
                    .padding(horizontal = 16.dp, vertical = 14.dp)
            ) {
                Text(
                    text = "ДАТА ВОДЯНОГО ЗНАКА",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = FontFamily.Monospace,
                        fontSize = 9.sp,
                        letterSpacing = 1.4.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    color = style.muted
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "%02d.%02d.%04d".format(day, month, year),
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontFamily = style.font,
                        fontStyle = if (style.italic) FontStyle.Italic else FontStyle.Normal,
                        fontSize = if (style.font == PlateScript) 28.sp else 20.sp,
                        fontWeight = FontWeight.Normal
                    ),
                    color = style.accent
                )
                Spacer(Modifier.height(10.dp))

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(172.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    DateColumn(
                        values = days,
                        selected = day,
                        style = style,
                        modifier = Modifier.weight(1f),
                        onSelected = { day = it }
                    )
                    DateColumn(
                        values = months,
                        selected = month,
                        style = style,
                        modifier = Modifier.weight(1f),
                        onSelected = { month = it }
                    )
                    DateColumn(
                        values = years,
                        selected = year,
                        style = style,
                        modifier = Modifier.weight(1f),
                        onSelected = { year = it }
                    )
                }

                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    PickerAction(
                        text = "СЕГОДНЯ",
                        color = style.muted,
                        onClick = { onApply(null) }
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        PickerAction(
                            text = "ОТМЕНА",
                            color = style.muted,
                            onClick = onDismiss
                        )
                        PickerAction(
                            text = "ПРИМЕНИТЬ",
                            color = style.accent,
                            onClick = {
                                onApply(LocalDate.of(year, month, day))
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DateColumn(
    values: List<Int>,
    selected: Int,
    style: DatePickerStyle,
    modifier: Modifier,
    onSelected: (Int) -> Unit
) {
    val selectedIndex = values.indexOf(selected).coerceAtLeast(0)
    val state = rememberLazyListState(
        initialFirstVisibleItemIndex = selectedIndex
    )
    val scope = rememberCoroutineScope()
    val flingBehavior = rememberSnapFlingBehavior(state)
    val centerIndex by remember(values) {
        derivedStateOf {
            val info = state.layoutInfo
            val viewportCenter =
                (info.viewportStartOffset + info.viewportEndOffset) / 2
            info.visibleItemsInfo.minByOrNull { item ->
                abs(item.offset + item.size / 2 - viewportCenter)
            }?.index?.coerceIn(values.indices) ?: selectedIndex
        }
    }
    LaunchedEffect(centerIndex) {
        if (!state.isScrollInProgress) {
            val value = values[centerIndex]
            if (value != selected) onSelected(value)
        }
    }
    Box(
        modifier = modifier
            .fillMaxHeight()
            .clip(RoundedCornerShape(10.dp))
            .background(style.accent.copy(alpha = 0.05f))
    ) {
        LazyColumn(
            state = state,
            flingBehavior = flingBehavior,
            modifier = Modifier.fillMaxSize(),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(vertical = 60.dp)
        ) {
            items(values) { value ->
                val isSelected = value == selected
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(36.dp)
                        .padding(horizontal = 3.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(
                            if (isSelected) style.accent.copy(alpha = 0.20f)
                            else Color.Transparent
                        )
                        .clickable {
                            onSelected(value)
                            scope.launch {
                                state.animateScrollToItem(
                                    values.indexOf(value).coerceAtLeast(0)
                                )
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = value.toString().padStart(2, '0'),
                        style = MaterialTheme.typography.bodyLarge.copy(
                            fontFamily = style.font,
                            fontStyle = if (style.italic) FontStyle.Italic else FontStyle.Normal,
                            fontSize = style.numberSize.sp,
                            fontWeight = if (isSelected) {
                                FontWeight.Bold
                            } else {
                                FontWeight.Normal
                            }
                        ),
                        color = if (isSelected) style.accent else style.text.copy(alpha = 0.70f)
                    )
                }
            }
        }
        // A quiet centre line makes the wheel readable on all backgrounds.
        Box(
            Modifier
                .align(Alignment.Center)
                .fillMaxWidth()
                .height(1.dp)
                .background(style.accent.copy(alpha = 0.22f))
        )
    }
}

@Composable
private fun PickerAction(
    text: String,
    color: Color,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .clickable(onClick = onClick)
            .padding(horizontal = 9.dp, vertical = 8.dp)
            .semantics { contentDescription = text },
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = FontFamily.Monospace,
                fontSize = 8.5.sp,
                letterSpacing = 0.5.sp,
                fontWeight = FontWeight.Bold
            ),
            color = color
        )
    }
}
