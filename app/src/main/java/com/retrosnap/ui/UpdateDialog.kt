package com.retrosnap.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.retrosnap.update.UpdateInfo
import com.retrosnap.ui.theme.RetroPalette

@Composable
internal fun UpdateDialog(
    update: UpdateInfo,
    currentVersion: String,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(RetroPalette.Ink, RoundedCornerShape(14.dp))
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "ДОСТУПНО ОБНОВЛЕНИЕ",
                style = MaterialTheme.typography.labelMedium.copy(
                    fontFamily = FontFamily.Monospace,
                    color = RetroPalette.Amber,
                    fontSize = 10.sp,
                    letterSpacing = 1.sp
                )
            )
            Text(
                text = "RetroSnap ${update.version}",
                style = MaterialTheme.typography.headlineSmall.copy(
                    fontFamily = FontFamily.Serif,
                    fontWeight = FontWeight.Bold,
                    color = RetroPalette.Cream
                )
            )
            Text(
                text = "Установлена версия $currentVersion. Новая версия доступна на GitHub.",
                style = MaterialTheme.typography.bodySmall,
                color = RetroPalette.Cream.copy(alpha = 0.72f)
            )
            if (update.notes.isNotBlank()) {
                Text(
                    text = update.notes.take(420),
                    style = MaterialTheme.typography.bodySmall,
                    color = RetroPalette.Cream.copy(alpha = 0.55f)
                )
            }
            Spacer(Modifier.height(2.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(onClick = onDismiss) {
                    Text("ПОЗЖЕ", color = RetroPalette.Cream.copy(alpha = 0.65f))
                }
                Button(
                    onClick = {
                        val url = update.apkUrl ?: update.releaseUrl
                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                        onDismiss()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = RetroPalette.Amber,
                        contentColor = RetroPalette.Ink
                    )
                ) {
                    Text("СКАЧАТЬ", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
