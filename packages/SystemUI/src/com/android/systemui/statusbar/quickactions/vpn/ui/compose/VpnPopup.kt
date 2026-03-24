package com.android.systemui.statusbar.quickactions.vpn.ui.compose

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
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.android.systemui.common.shared.model.ContentDescription
import com.android.systemui.common.shared.model.Icon
import com.android.systemui.common.ui.compose.Icon as StatusBarIcon
import com.android.systemui.res.R
import com.android.systemui.statusbar.quickactions.popups.ui.compose.PopupActionChips
import android.os.SystemClock
import android.text.format.DateUtils
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import kotlinx.coroutines.delay
import com.android.systemui.statusbar.quickactions.vpn.shared.model.VpnPopupModel

private val PopupShape = RoundedCornerShape(28.dp)
private val AccentDark = Color(0xFFA78BFA)
private val AccentLight = Color(0xFF7C3AED)
private val WarningDark = Color(0xFFFBBF24)
private val WarningLight = Color(0xFFD97706)

@Composable
fun VpnPopup(
    model: VpnPopupModel,
    onDismiss: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val isDark = isSystemInDarkTheme()
    val accent =
        if (model.isValidated) {
            if (isDark) AccentDark else AccentLight
        } else {
            if (isDark) WarningDark else WarningLight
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
                .heightIn(min = 168.dp)
                .padding(horizontal = 10.dp)
                .clickable { handleOpenSettings() },
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    StatusBarIcon(
                        icon =
                            Icon.Resource(
                                resId = R.drawable.ic_dynamic_island_vpn,
                                contentDescription = ContentDescription.Loaded(model.vpnName),
                            ),
                        modifier = Modifier.size(22.dp),
                        tint = accent,
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = model.vpnName,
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
                val elapsedSeconds by produceState(
                    initialValue = ((SystemClock.elapsedRealtime() - model.connectedSinceElapsedMs).coerceAtLeast(0L)) / 1000L,
                    key1 = model.connectedSinceElapsedMs,
                ) {
                    while (true) {
                        value = ((SystemClock.elapsedRealtime() - model.connectedSinceElapsedMs).coerceAtLeast(0L)) / 1000L
                        delay(1000L)
                    }
                }
                Text(
                    text = DateUtils.formatElapsedTime(elapsedSeconds),
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = accent,
                )
            }
            PopupActionChips(
                actions = dismissibleActions,
                accent = accent,
            )
        }
    }
}
