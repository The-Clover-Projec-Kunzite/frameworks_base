package com.android.systemui.statusbar.quickactions.battery.shared.model

import com.android.systemui.statusbar.quickactions.popups.shared.model.PopupActionModel

/** Popup content for the battery/charging page in the dynamic island. */
data class BatteryPopupModel(
    val level: Int,
    val isCharging: Boolean,
    val isPowerSave: Boolean,
    val title: String,
    val subtitle: String,
    val wattageText: String?,
    val plugSessionId: Int,
    val onOpenSettings: () -> Unit,
    val actions: List<PopupActionModel> = emptyList(),
)
