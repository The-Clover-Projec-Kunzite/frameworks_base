package com.android.systemui.statusbar.quickactions.vpn.shared.model

import com.android.systemui.statusbar.quickactions.popups.shared.model.PopupActionModel

/** Popup content for active VPN connections in the dynamic island. */
data class VpnPopupModel(
    val vpnName: String,
    val statusText: String,
    val isValidated: Boolean,
    val connectedSinceElapsedMs: Long,
    val onOpenSettings: () -> Unit,
    val actions: List<PopupActionModel> = emptyList(),
)
