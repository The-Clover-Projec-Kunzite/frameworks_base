package com.android.systemui.volume.dialog.card.ui

import android.content.Context
import com.android.settingslib.bluetooth.devicesettings.shared.model.DeviceSettingModel
import com.android.systemui.bluetooth.devicesettings.shared.model.toSysUiIcon
import com.android.systemui.common.shared.model.Icon
import com.android.systemui.res.R
import com.android.systemui.volume.dialog.captions.domain.VolumeDialogCaptionsButtonInteractor
import com.android.systemui.volume.dialog.card.domain.VolumeDialogCardTogglesInteractor
import com.android.systemui.volume.dialog.card.domain.VolumeDialogSpatialMode
import com.android.systemui.volume.dialog.card.domain.VolumeDialogSpatialModel
import com.android.systemui.volume.dialog.dagger.scope.VolumeDialogScope
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

@VolumeDialogScope
class VolumeDialogCardTogglesViewBinder
@Inject
constructor(
    private val togglesInteractor: VolumeDialogCardTogglesInteractor,
    private val captionsInteractor: VolumeDialogCaptionsButtonInteractor,
) {

    fun create(scope: CoroutineScope, context: Context): StateFlow<List<VolumeDialogCardToggleModel>> =
        combine(
                togglesInteractor.spatial,
                togglesInteractor.anc,
                captionsInteractor.isVisible,
                captionsInteractor.isEnabled,
            ) { spatial, anc, captionsVisible, captionsOn ->
                listOfNotNull(
                    spatial?.let { spatialToggle(context, it) },
                    anc?.let { ancToggle(context, it) },
                    if (captionsVisible) captionsToggle(context, captionsOn) else null,
                )
            }
            .stateIn(scope, SharingStarted.Eagerly, emptyList())

    private fun spatialToggle(
        context: Context,
        model: VolumeDialogSpatialModel,
    ): VolumeDialogCardToggleModel {
        val icon: Int
        val label: Int
        val state: Int
        when (model.mode) {
            VolumeDialogSpatialMode.Off -> {
                icon = R.drawable.ic_spatial_audio_off
                label = R.string.volume_dialog_card_spatial
                state = R.string.volume_panel_spatial_audio_off
            }
            VolumeDialogSpatialMode.On -> {
                icon = R.drawable.ic_spatial_audio
                label = R.string.volume_dialog_card_spatial
                state = R.string.volume_panel_spatial_audio_fixed
            }
            VolumeDialogSpatialMode.HeadTracking -> {
                icon = R.drawable.ic_head_tracking
                label = R.string.volume_dialog_card_head_tracking
                state = R.string.volume_panel_spatial_audio_tracking
            }
        }
        return VolumeDialogCardToggleModel(
            key = "spatial",
            icon = Icon.Resource(icon, null),
            label = context.getString(label),
            contentDescription = context.getString(R.string.volume_panel_spatial_audio_title),
            isOn = model.mode != VolumeDialogSpatialMode.Off,
            isEnabled = true,
            isSwitch = !model.hasHeadTracking,
            stateDescription = if (model.hasHeadTracking) context.getString(state) else null,
            onClick = togglesInteractor::cycleSpatial,
        )
    }

    private fun ancToggle(context: Context, setting: DeviceSettingModel): VolumeDialogCardToggleModel? =
        when (setting) {
            is DeviceSettingModel.ActionSwitchPreference ->
                VolumeDialogCardToggleModel(
                    key = "anc",
                    icon =
                        setting.icon?.toSysUiIcon(context, null)
                            ?: Icon.Resource(R.drawable.ic_mic_noise_cancel_high, null),
                    label = setting.title,
                    contentDescription = setting.title,
                    isOn = setting.switchState?.checked == true,
                    isEnabled = setting.isAllowedChangingState,
                    isSwitch = true,
                    stateDescription = null,
                    onClick = togglesInteractor::cycleAnc,
                )
            is DeviceSettingModel.MultiTogglePreference -> {
                val selected = setting.toggles.getOrNull(setting.state.selectedIndex)
                VolumeDialogCardToggleModel(
                    key = "anc",
                    icon =
                        selected?.icon?.toSysUiIcon(context, null)
                            ?: Icon.Resource(R.drawable.ic_mic_noise_cancel_high, null),
                    label = selected?.label ?: setting.title,
                    contentDescription = setting.title,
                    isOn = setting.isActive,
                    isEnabled = setting.isAllowedChangingState && setting.toggles.isNotEmpty(),
                    isSwitch = false,
                    stateDescription = selected?.label,
                    onClick = togglesInteractor::cycleAnc,
                )
            }
            else -> null
        }

    private fun captionsToggle(context: Context, isOn: Boolean): VolumeDialogCardToggleModel =
        VolumeDialogCardToggleModel(
            key = VolumeDialogCardCaptionsKey,
            icon =
                Icon.Resource(
                    if (isOn) {
                        R.drawable.ic_volume_odi_captions
                    } else {
                        R.drawable.ic_volume_odi_captions_disabled
                    },
                    null,
                ),
            label = context.getString(R.string.volume_dialog_card_captions),
            contentDescription = context.getString(R.string.volume_panel_captioning_title),
            isOn = isOn,
            isEnabled = true,
            isSwitch = true,
            stateDescription = null,
            onClick = captionsInteractor::onButtonClicked,
        )
}
