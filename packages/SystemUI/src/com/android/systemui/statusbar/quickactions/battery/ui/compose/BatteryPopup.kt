package com.android.systemui.statusbar.quickactions.battery.ui.compose

import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.ui.unit.dp
import com.android.systemui.common.shared.model.ContentDescription
import com.android.systemui.common.shared.model.Icon
import com.android.systemui.common.ui.compose.Icon as StatusBarIcon
import com.android.systemui.res.R
import com.android.systemui.statusbar.quickactions.battery.shared.model.BatteryPopupModel
import com.android.systemui.statusbar.quickactions.popups.ui.compose.PopupActionChips

private val PopupShape = RoundedCornerShape(28.dp)
private val ChargingAccentDark = Color(0xFF34D399)
private val ChargingAccentLight = Color(0xFF059669)
private val LowBatteryAccentDark = Color(0xFFFF5A5F)
private val LowBatteryAccentLight = Color(0xFFDC2626)

@Composable
fun BatteryPopup(
    model: BatteryPopupModel,
    onDismiss: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val isDark = isSystemInDarkTheme()
    val accent =
        if (model.isCharging) {
            if (isDark) ChargingAccentDark else ChargingAccentLight
        } else {
            if (isDark) LowBatteryAccentDark else LowBatteryAccentLight
        }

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
                            resId = R.drawable.ic_dynamic_island_battery_charging,
                            contentDescription = ContentDescription.Loaded(model.title),
                        ),
                    modifier = Modifier.size(22.dp),
                    tint = accent,
                )
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = model.title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = LocalContentColor.current,
                    )
                    Text(
                        text = model.subtitle,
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
                    text = "${model.level}%",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    color = accent,
                )
                model.wattageText?.let { watts ->
                    Text(
                        text = watts,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = accent.copy(alpha = 0.9f),
                        modifier = Modifier.padding(bottom = 2.dp),
                    )
                }
            }

            LinearProgressIndicator(
                progress = { (model.level / 100f).coerceIn(0f, 1f) },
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
