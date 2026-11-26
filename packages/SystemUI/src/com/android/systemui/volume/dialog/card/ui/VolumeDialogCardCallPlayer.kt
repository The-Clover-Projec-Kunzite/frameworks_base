package com.android.systemui.volume.dialog.card.ui

import android.graphics.drawable.Drawable
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.center
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.android.compose.ui.graphics.painter.rememberDrawablePainter
import com.android.systemui.res.R
import com.android.systemui.volume.dialog.card.domain.VolumeDialogCallModel
import kotlinx.coroutines.delay
import kotlin.math.max

@Composable
fun VolumeDialogCardCallPlayer(
    model: VolumeDialogCallModel,
    deviceName: String,
    deviceIcon: Drawable?,
    isConnecting: Boolean,
    onHangUp: () -> Unit,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val primary = model.colors?.primary ?: MaterialTheme.colorScheme.primary
    val onPrimary = model.colors?.onPrimary ?: MaterialTheme.colorScheme.onPrimary
    val background = model.colors?.background ?: MaterialTheme.colorScheme.surfaceContainerHighest
    val content = if (model.photo != null) Color.White else MaterialTheme.colorScheme.onSurface
    var now by remember(model.startTimeMs) { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(model.startTimeMs) {
        while (true) {
            now = System.currentTimeMillis()
            delay(1000)
        }
    }
    val seconds = ((now - model.startTimeMs).coerceAtLeast(0L)) / 1000
    val duration = "%d:%02d".format(seconds / 60, seconds % 60)

    Box(modifier.fillMaxWidth().height(128.dp).clip(RoundedCornerShape(16.dp)).clickable(onClick = onOpen)) {
        val photo = model.photo
        if (photo == null) {
            Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surfaceContainerHighest))
        } else {
            Image(remember(photo) { photo.asImageBitmap() }, null, Modifier.fillMaxSize().drawWithCache {
                val scrim = Brush.radialGradient(0f to background.copy(alpha = .65f), 1f to background.copy(alpha = .75f), center = size.center, radius = max(size.width, size.height) / 2f)
                onDrawWithContent {
                    drawContent()
                    drawRect(scrim)
                }
            }, contentScale = ContentScale.Crop)
        }
        Column(Modifier.fillMaxSize()) {
            Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 16.dp), verticalAlignment = Alignment.Top) {
                Icon(painterResource(R.drawable.ic_call), model.appLabel.toString(), Modifier.size(24.dp), tint = primary)
                Spacer(Modifier.weight(1f))
                Row(Modifier.fillMaxWidth(.4f).height(24.dp).clip(RoundedCornerShape(12.dp)).background(primary).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (isConnecting) {
                        CircularProgressIndicator(Modifier.size(12.dp), color = onPrimary, strokeWidth = 2.dp)
                    } else if (deviceIcon != null) {
                        Icon(rememberDrawablePainter(deviceIcon), null, Modifier.size(16.dp), tint = onPrimary)
                    }
                    Text(deviceName, color = onPrimary, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            Spacer(Modifier.weight(1f))
            Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(model.name, color = content, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(stringResource(R.string.volume_dialog_card_ongoing_call, duration), color = content, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Box(Modifier.width(72.dp).height(48.dp).clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.error).clickable(onClick = onHangUp), contentAlignment = Alignment.Center) {
                    Icon(painterResource(R.drawable.ic_volume_card_call_end), stringResource(R.string.volume_dialog_card_end_call), Modifier.size(24.dp), tint = MaterialTheme.colorScheme.onError)
                }
            }
        }
    }
}
