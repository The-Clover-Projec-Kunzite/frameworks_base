package com.android.systemui.statusbar.quickactions.bluetooth.shared.model

import com.android.systemui.statusbar.quickactions.popups.shared.model.PopupActionModel

/** Popup content for connected Bluetooth devices in the dynamic island. */
data class BluetoothPopupModel(
    val deviceName: String,
    val statusText: String,
    val batteryLevel: Int?,
    val onOpenSettings: () -> Unit,
    val actions: List<PopupActionModel> = emptyList(),
)
