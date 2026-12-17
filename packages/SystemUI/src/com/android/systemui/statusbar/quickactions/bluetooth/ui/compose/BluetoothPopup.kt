package com.android.systemui.statusbar.quickactions.bluetooth.ui.compose

import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.android.systemui.common.shared.model.ContentDescription
import com.android.systemui.common.shared.model.Icon
import com.android.systemui.common.ui.compose.Icon as StatusBarIcon
import com.android.systemui.res.R
import com.android.systemui.statusbar.quickactions.bluetooth.shared.model.BluetoothPopupModel
import com.android.systemui.statusbar.quickactions.popups.ui.compose.PopupActionChips

private val PopupShape = RoundedCornerShape(28.dp)
private val AccentDark = Color(0xFF60A5FA)
private val AccentLight = Color(0xFF2563EB)

@Composable
fun BluetoothPopup(
    model: BluetoothPopupModel,
    onDismiss: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val accent = if (isSystemInDarkTheme()) AccentDark else AccentLight
    val level = model.batteryLevel ?: 100
    val handleOpenSettings: () -> Unit = {
        onDismiss()
        model.onOpenSettings()
    }
    val dismissibleActions =
        model.actions.map { action ->
            action.copy(
                onClick = {
                    onDismiss()
                    action.onClick()
                }
            )
        }

    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = MaterialTheme.colorScheme.onSurface,
        shape = PopupShape,
        shadowElevation = 12.dp,
        modifier =
            modifier
                .fillMaxWidth()
                .widthIn(max = 396.dp)
                .heightIn(min = 168.dp)
                .padding(horizontal = 10.dp)
                .clickable { handleOpenSettings() },
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                StatusBarIcon(
                    icon =
                        Icon.Resource(
                            resId = R.drawable.ic_dynamic_island_bluetooth,
                            contentDescription = ContentDescription.Loaded(model.deviceName),
                        ),
                    modifier = Modifier.size(22.dp),
                    tint = accent,
                )
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = model.deviceName,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = model.statusText,
                        style = MaterialTheme.typography.bodyMedium,
                        color = LocalContentColor.current.copy(alpha = 0.72f),
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom,
            ) {
                Text(
                    text = model.batteryLevel?.let { "$it%" } ?: model.statusText,
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    color = accent,
                )
            }

            LinearProgressIndicator(
                progress = { (level / 100f).coerceIn(0f, 1f) },
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(50)),
                color = accent,
                trackColor = LocalContentColor.current.copy(alpha = 0.14f),
            )

            PopupActionChips(
                actions = dismissibleActions,
                accent = accent,
            )
        }
    }
}
