package com.retrosnap.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.retrosnap.R
import com.retrosnap.ui.theme.RetroPalette

internal val PlateScript = FontFamily(Font(R.font.great_vibes_regular))
internal val PolaroidScript = FontFamily(Font(R.font.homemade_apple_regular))

@Composable
internal fun WatermarkBrandPill(
    label: String,
    enabled: Boolean,
    accent: Color,
    enabledControl: Boolean,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(
                if (enabled) accent.copy(alpha = 0.18f)
                else Color.Black.copy(alpha = 0.28f)
            )
            .clickable(enabled = enabledControl, onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 5.dp)
            .semantics {
                contentDescription = if (enabled) {
                    "$label watermark on. Tap to hide"
                } else {
                    "$label watermark off. Tap to show"
                }
            }
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 7.2.sp,
                letterSpacing = 0.55.sp,
                fontWeight = if (enabled) FontWeight.Bold else FontWeight.Medium
            ),
            color = if (enabled) accent else RetroPalette.Cream.copy(alpha = 0.70f)
        )
    }
}

@Composable
internal fun InstantOptionsRow(
    brandEnabled: Boolean,
    accent: Color,
    enabled: Boolean,
    onToggleBrand: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        WatermarkBrandPill(
            label = "INSTAX",
            enabled = brandEnabled,
            accent = accent,
            enabledControl = enabled,
            onClick = onToggleBrand
        )
    }
}

@Composable
internal fun PlateDateOverlay(
    dateText: String,
    modifier: Modifier = Modifier
) {
    Text(
        text = dateText,
        modifier = modifier.graphicsLayer { rotationZ = -4f },
        style = MaterialTheme.typography.bodyLarge.copy(
            fontFamily = PlateScript,
            fontSize = 18.sp,
            color = RetroPalette.PlateSilver.copy(alpha = 0.86f),
            shadow = Shadow(
                color = Color.Black.copy(alpha = 0.55f),
                offset = androidx.compose.ui.geometry.Offset(0f, 2f),
                blurRadius = 4f
            )
        ),
        maxLines = 1
    )
}

@Composable
internal fun TlrDateOverlay(
    dateText: String,
    modifier: Modifier = Modifier
) {
    Text(
        text = dateText,
        modifier = modifier,
        style = MaterialTheme.typography.labelSmall.copy(
            fontFamily = FontFamily.Serif,
            fontStyle = FontStyle.Italic,
            fontSize = 8.sp,
            letterSpacing = 0.5.sp,
            color = RetroPalette.TlrChrome.copy(alpha = 0.84f),
            shadow = Shadow(
                color = Color.Black.copy(alpha = 0.60f),
                offset = androidx.compose.ui.geometry.Offset(0f, 1f),
                blurRadius = 2f
            )
        ),
        maxLines = 1
    )
}
