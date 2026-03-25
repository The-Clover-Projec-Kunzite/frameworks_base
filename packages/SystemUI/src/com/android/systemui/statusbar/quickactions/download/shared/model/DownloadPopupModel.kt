package com.android.systemui.statusbar.quickactions.download.shared.model

import com.android.systemui.statusbar.quickactions.popups.shared.model.PopupActionModel

/** Popup content for active downloads in the dynamic island. */
data class DownloadPopupModel(
    val title: String,
    val subtitle: String,
    val progressPercent: Int?,
    val isIndeterminate: Boolean,
    val onOpenApp: () -> Unit,
    val actions: List<PopupActionModel> = emptyList(),
)
