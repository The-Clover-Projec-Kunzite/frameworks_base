package com.android.systemui.volume.dialog.card.ui

import android.animation.ValueAnimator
import android.content.res.Configuration
import android.graphics.drawable.Drawable
import android.os.SystemClock
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.center
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.android.compose.ui.graphics.painter.rememberDrawablePainter
import com.android.systemui.res.R
import com.android.systemui.volume.dialog.card.domain.VolumeDialogPlayerModel
import kotlin.math.max

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VolumeDialogCardPlayer(
    model: VolumeDialogPlayerModel?,
    deviceName: String,
    deviceIcon: Drawable?,
    isConnecting: Boolean,
    onPlayPause: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onSeek: (Long) -> Unit,
    onCustomAction: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (model == null) {
        Row(
            modifier.fillMaxWidth().heightIn(min = 80.dp).clip(RoundedCornerShape(16.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHighest).padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Icon(painterResource(R.drawable.ic_music_note_off), null, Modifier.size(24.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            Column {
                Text(stringResource(R.string.volume_dialog_card_nothing_playing), color = MaterialTheme.colorScheme.onSurface, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                Text(stringResource(R.string.volume_dialog_card_nothing_playing_summary), color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 14.sp)
            }
        }
        return
    }
    val primary = model.colors?.primary ?: MaterialTheme.colorScheme.primary
    val onPrimary = model.colors?.onPrimary ?: MaterialTheme.colorScheme.onPrimary
    val content = if (model.art != null) Color.White else MaterialTheme.colorScheme.onSurface
    val background = model.colors?.background ?: MaterialTheme.colorScheme.surfaceContainerHighest
    var position by remember(model.controller) { mutableLongStateOf(model.positionAt(SystemClock.elapsedRealtime())) }
    var dragging by remember(model.controller) { mutableStateOf(false) }
    var dragValue by remember(model.controller) { mutableFloatStateOf(0f) }
    LaunchedEffect(model) {
        position = model.positionAt(SystemClock.elapsedRealtime())
        while (model.isPlaying) {
            withFrameMillis { position = model.positionAt(SystemClock.elapsedRealtime()) }
        }
    }
    val progress = { if (dragging) dragValue else if (model.duration > 0) (position.toDouble() / model.duration).toFloat().coerceIn(0f, 1f) else 0f }
    val corner by animateDpAsState(if (model.isPlaying) 16.dp else 24.dp, VolumeDialogCardMotion.corner(), label = "play corner")
    val compact = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    val playerModifier = if (compact) modifier else modifier.heightIn(min = 184.dp)
    val controlsPadding = if (compact) 0.dp else 8.dp
    Box(playerModifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))) {
        Crossfade(
            targetState = model.art,
            label = "art",
            modifier = Modifier.matchParentSize(),
        ) { art ->
            if (art == null) {
                Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surfaceContainerHighest))
            } else {
                Image(remember(art) { art.asImageBitmap() }, null, Modifier.fillMaxSize().drawWithCache {
                    val scrim = Brush.radialGradient(0f to background.copy(alpha = .65f), 1f to background.copy(alpha = .75f), center = size.center, radius = max(size.width, size.height) / 2f)
                    onDrawWithContent {
                        drawContent()
                        drawRect(scrim)
                    }
                }, contentScale = ContentScale.Crop)
            }
        }
        Column(Modifier.fillMaxWidth()) {
            if (!compact) {
                Row(
                    Modifier.fillMaxWidth()
                        .heightIn(min = 64.dp)
                        .padding(start = 16.dp, end = 16.dp, top = 16.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    model.appIcon?.let {
                        Image(
                            rememberDrawablePainter(it),
                            model.appLabel.toString(),
                            Modifier.size(24.dp),
                        )
                    }
                    Spacer(Modifier.weight(1f))
                    Row(
                        Modifier.fillMaxWidth(.4f)
                            .heightIn(min = 24.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(primary)
                            .padding(horizontal = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        if (isConnecting) {
                            CircularProgressIndicator(
                                Modifier.size(12.dp),
                                color = onPrimary,
                                strokeWidth = 2.dp,
                            )
                        } else if (deviceIcon != null) {
                            Icon(
                                rememberDrawablePainter(deviceIcon),
                                null,
                                Modifier.size(16.dp),
                                tint = onPrimary,
                            )
                        }
                        Text(
                            deviceName,
                            color = onPrimary,
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
            Row(
                Modifier.fillMaxWidth()
                    .padding(start = 16.dp, end = 16.dp, top = if (compact) 8.dp else 0.dp)
                    .heightIn(min = 48.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (compact) {
                    model.appIcon?.let {
                        Image(
                            rememberDrawablePainter(it),
                            model.appLabel.toString(),
                            Modifier.size(24.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                    }
                }
                Column(Modifier.weight(1f)) {
                    Text(model.title.orEmpty(), color = content, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(model.artist.orEmpty(), color = content, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Box(Modifier.width(72.dp).height(48.dp).clip(RoundedCornerShape(corner)).background(primary).clickable(onClick = onPlayPause), contentAlignment = Alignment.Center) {
                    if (model.isBuffering) {
                        CircularProgressIndicator(Modifier.size(24.dp), color = onPrimary, strokeWidth = 2.dp)
                    } else {
                        Icon(painterResource(if (model.isPlaying) R.drawable.ic_volume_card_pause else R.drawable.ic_volume_card_play), stringResource(if (model.isPlaying) R.string.controls_media_button_pause else R.string.controls_media_button_play), Modifier.size(24.dp), tint = onPrimary)
                    }
                }
            }
            Row(Modifier.fillMaxWidth().padding(vertical = controlsPadding), verticalAlignment = Alignment.CenterVertically) {
                if (dragging) {
                    Text(formatPlayerTime((dragValue * model.duration).toLong()), Modifier.widthIn(min = 48.dp), color = content, fontSize = 12.sp)
                } else {
                    IconButton(onClick = onPrevious, enabled = model.canSkipPrevious, modifier = Modifier.size(48.dp)) {
                        Icon(painterResource(R.drawable.ic_media_prev), stringResource(R.string.controls_media_button_prev), tint = content.copy(alpha = if (model.canSkipPrevious) 1f else .38f))
                    }
                }
                PlayerSeekBar(progress = progress, onValueChange = { dragging = true; dragValue = it }, onValueChangeFinished = { position = (dragValue * model.duration).toLong(); onSeek(position); dragging = false }, enabled = model.canSeek && model.duration > 0, isPlaying = model.isPlaying, color = content, modifier = Modifier.weight(1f).height(48.dp))
                if (dragging) {
                    Text(formatPlayerTime(model.duration), Modifier.widthIn(min = 48.dp), color = content, fontSize = 12.sp)
                } else {
                    IconButton(onClick = onNext, enabled = model.canSkipNext, modifier = Modifier.size(48.dp)) {
                        Icon(painterResource(R.drawable.ic_media_next), stringResource(R.string.controls_media_button_next), tint = content.copy(alpha = if (model.canSkipNext) 1f else .38f))
                    }
                }
                model.customActionIcon?.let { icon ->
                    IconButton(onClick = onCustomAction, modifier = Modifier.size(48.dp)) {
                        Icon(rememberDrawablePainter(icon), model.customAction?.name?.toString(), tint = content)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PlayerSeekBar(
    progress: () -> Float,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: () -> Unit,
    enabled: Boolean,
    isPlaying: Boolean,
    color: Color,
    modifier: Modifier = Modifier,
) {
    Slider(value = progress(), onValueChange = onValueChange, onValueChangeFinished = onValueChangeFinished, enabled = enabled, modifier = modifier, thumb = {
        Box(Modifier.size(width = 4.dp, height = 16.dp).clip(RoundedCornerShape(2.dp)).background(color))
    }, track = { state ->
        PlayerSeekTrack(state.value, isPlaying, color, Modifier.fillMaxWidth())
    })
}

@Composable
private fun PlayerSeekTrack(progress: Float, playing: Boolean, color: Color, modifier: Modifier = Modifier) {
    val amplitude by animateDpAsState(if (playing) 3.dp else 0.dp, label = "wave amplitude")
    val phase = remember { Animatable(0f) }
    LaunchedEffect(playing) {
        phase.snapTo(0f)
        if (playing && ValueAnimator.areAnimatorsEnabled()) {
            phase.animateTo(1f, infiniteRepeatable(tween(2500, easing = LinearEasing), RepeatMode.Restart))
        }
    }
    val path = remember { Path() }
    Canvas(modifier) {
        val wavelength = 20.dp.toPx()
        val halfWave = wavelength / 2f
        val offset = wavelength * phase.value
        val end = size.width * progress.coerceIn(0f, 1f)
        path.reset()
        var x = 0f
        repeat(((size.width + wavelength) / halfWave).toInt() + 3) { index ->
            val distance = x + halfWave / 2f - offset - end
            val transition = when { distance <= 0f -> 1f; distance < wavelength -> 1f - distance / wavelength; else -> 0f }
            path.relativeQuadraticTo(halfWave / 2f, (if (index % 2 == 0) -1 else 1) * amplitude.toPx() * transition, halfWave, 0f)
            x += halfWave
        }
        translate(left = -offset, top = size.height / 2f) {
            drawLine(color.copy(alpha = .3f), Offset(end + offset, 0f), Offset(size.width + offset, 0f), strokeWidth = 2.dp.toPx(), cap = StrokeCap.Round)
            clipRect(left = offset, top = -6.dp.toPx(), right = end + offset, bottom = 6.dp.toPx()) {
                drawPath(path, color, style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round))
            }
        }
    }
}

private fun formatPlayerTime(time: Long): String {
    val seconds = time.coerceAtLeast(0L) / 1000
    return "%d:%02d".format(seconds / 60, seconds % 60)
}
