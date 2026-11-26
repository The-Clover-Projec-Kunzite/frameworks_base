package com.android.systemui.volume.dialog.utils

import android.content.Context
import android.os.UserHandle
import android.provider.Settings
import android.view.Gravity
import com.android.internal.util.VolumePanelPositionSettings
import com.android.systemui.res.R

fun Context.isVolumeDialogOnLeft(): Boolean {
    val position =
        Settings.Secure.getIntForUser(
            contentResolver,
            VolumePanelPositionSettings.KEY,
            VolumePanelPositionSettings.DEVICE_DEFAULT,
            UserHandle.USER_CURRENT,
        )
    when (position) {
        VolumePanelPositionSettings.LEFT -> return true
        VolumePanelPositionSettings.RIGHT -> return false
    }
    val gravity =
        Gravity.getAbsoluteGravity(
            resources.getInteger(R.integer.volume_dialog_gravity),
            resources.configuration.layoutDirection,
        )
    return (gravity and Gravity.HORIZONTAL_GRAVITY_MASK) == Gravity.LEFT
}
