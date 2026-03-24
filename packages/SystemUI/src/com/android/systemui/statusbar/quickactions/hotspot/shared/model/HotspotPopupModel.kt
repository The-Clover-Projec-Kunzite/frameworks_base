package com.android.systemui.statusbar.quickactions.hotspot.shared.model

import com.android.systemui.statusbar.quickactions.popups.shared.model.PopupActionModel

/** Popup content for active Wi-Fi hotspot in the dynamic island. */
data class HotspotPopupModel(
    val ssid: String,
    val statusText: String,
    val connectedDevices: Int,
    val onOpenSettings: () -> Unit,
    val actions: List<PopupActionModel> = emptyList(),
)
