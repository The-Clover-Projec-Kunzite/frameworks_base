package com.android.systemui.volume.dialog.card.ui

import android.graphics.drawable.Drawable
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.android.systemui.common.shared.model.Icon
import com.android.systemui.common.ui.compose.Icon
import com.android.systemui.res.R
import com.android.systemui.volume.dialog.card.domain.VolumeDialogOutputDeviceModel
import com.android.systemui.volume.dialog.card.domain.VolumeDialogCallModel
import com.android.systemui.volume.dialog.card.domain.VolumeDialogPlayerModel

private val GroupGap = 3.dp
internal val VolumeDialogOutputDeviceMinRowHeight = 56.dp
private val RowOuter = 28.dp
private val RowInner = 8.dp
private val RowIcon = 20.dp

@Composable
fun VolumeDialogCardOutputPlayer(
    player: VolumeDialogPlayerModel?,
    call: VolumeDialogCallModel?,
    deviceName: String,
    deviceIcon: Drawable?,
    isConnecting: Boolean,
    onPlayPause: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onSeek: (Long) -> Unit,
    onCustomAction: () -> Unit,
    onHangUp: () -> Unit,
    onOpenCall: () -> Unit,
) {
    if (call != null) {
        VolumeDialogCardCallPlayer(
            model = call,
            deviceName = deviceName,
            deviceIcon = deviceIcon,
            isConnecting = isConnecting,
            onHangUp = onHangUp,
            onOpen = onOpenCall,
        )
    } else {
        VolumeDialogCardPlayer(
            model = player,
            deviceName = deviceName,
            deviceIcon = deviceIcon,
            isConnecting = isConnecting,
            onPlayPause = onPlayPause,
            onPrevious = onPrevious,
            onNext = onNext,
            onSeek = onSeek,
            onCustomAction = onCustomAction,
        )
    }
}

@Composable
fun VolumeDialogCardOutputDevices(
    devices: List<VolumeDialogOutputDeviceModel>,
    onDeviceClick: (String) -> Unit,
    onPairClick: () -> Unit,
) {
    Column(
        modifier =
            Modifier.fillMaxWidth()
                .animateContentSize(VolumeDialogCardMotion.spatial())
                .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(GroupGap),
    ) {
        devices.forEachIndexed { index, device ->
            key(device.id) {
                DeviceRow(
                    device = device,
                    isFirst = index == 0,
                    onClick = { onDeviceClick(device.id) },
                )
            }
        }
        PairRow(isFirst = devices.isEmpty(), onClick = onPairClick)
    }
}

@Composable
private fun DeviceRow(device: VolumeDialogOutputDeviceModel, isFirst: Boolean, onClick: () -> Unit) {
    val colorScheme = MaterialTheme.colorScheme
    val fade = VolumeDialogCardMotion.fade<Color>()
    val container by
        animateColorAsState(
            if (device.isSelected) colorScheme.primary else colorScheme.surfaceContainerHighest,
            fade,
            label = "deviceContainer",
        )
    val content by
        animateColorAsState(
            if (device.isSelected) colorScheme.onPrimary else colorScheme.onSurface,
            fade,
            label = "deviceContent",
        )
    val secondary by
        animateColorAsState(
            if (device.isSelected) colorScheme.onPrimary else colorScheme.onSurfaceVariant,
            fade,
            label = "deviceSecondary",
        )
    val summary =
        if (device.isSelected) {
            listOfNotNull(stringResource(R.string.volume_dialog_card_playing_now), device.summary)
                .joinToString(" · ")
        } else {
            device.summary
        }
    PillRow(
        top = if (device.isSelected || isFirst) RowOuter else RowInner,
        bottom = if (device.isSelected) RowOuter else RowInner,
        container = container,
        enabled = !device.isSelected && !device.isConnecting,
        isSelected = device.isSelected,
        onClick = onClick,
    ) {
        Box(modifier = Modifier.size(RowIcon), contentAlignment = Alignment.Center) {
            if (device.isConnecting) {
                CircularProgressIndicator(
                    modifier = Modifier.size(RowIcon),
                    color = colorScheme.primary,
                    strokeWidth = 2.dp,
                )
            } else if (device.icon != null) {
                Icon(
                    icon = Icon.Loaded(device.icon, null),
                    tint = secondary,
                    modifier = Modifier.size(RowIcon),
                )
            }
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = device.name,
                color = content,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!summary.isNullOrEmpty()) {
                Text(
                    text = summary,
                    color = secondary,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun PairRow(isFirst: Boolean, onClick: () -> Unit) {
    val colorScheme = MaterialTheme.colorScheme
    PillRow(
        top = if (isFirst) RowOuter else RowInner,
        bottom = RowOuter,
        container = colorScheme.surfaceContainerHighest,
        enabled = true,
        isSelected = false,
        onClick = onClick,
    ) {
        Icon(
            icon = Icon.Resource(R.drawable.ic_add, null),
            tint = colorScheme.primary,
            modifier = Modifier.size(RowIcon),
        )
        Text(
            text = stringResource(R.string.volume_dialog_card_connect_device),
            color = colorScheme.primary,
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun PillRow(
    top: Dp,
    bottom: Dp,
    container: Color,
    enabled: Boolean,
    isSelected: Boolean,
    onClick: () -> Unit,
    content: @Composable RowScope.() -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val press = if (isPressed) 0.6f else 1f
    val cornerSpec = VolumeDialogCardMotion.corner<Dp>()
    val topCorner by animateDpAsState(top * press, cornerSpec, label = "rowTop")
    val bottomCorner by animateDpAsState(bottom * press, cornerSpec, label = "rowBottom")
    Row(
        modifier =
            Modifier.fillMaxWidth()
                .heightIn(min = VolumeDialogOutputDeviceMinRowHeight)
                .clip(RoundedCornerShape(topCorner, topCorner, bottomCorner, bottomCorner))
                .background(container)
                .clickable(
                    interactionSource = interactionSource,
                    indication = LocalIndication.current,
                    enabled = enabled,
                    role = Role.Button,
                    onClick = onClick,
                )
                .semantics { selected = isSelected }
                .padding(horizontal = 20.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        content = content,
    )
}
