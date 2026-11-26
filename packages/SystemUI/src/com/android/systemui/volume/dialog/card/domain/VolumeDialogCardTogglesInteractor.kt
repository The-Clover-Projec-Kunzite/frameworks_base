package com.android.systemui.volume.dialog.card.domain

import android.bluetooth.BluetoothProfile
import android.media.AudioDeviceAttributes
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.media.Spatializer
import com.android.settingslib.bluetooth.CachedBluetoothDevice
import com.android.settingslib.bluetooth.devicesettings.DeviceSettingId
import com.android.settingslib.bluetooth.devicesettings.data.repository.DeviceSettingRepository
import com.android.settingslib.bluetooth.devicesettings.shared.model.DeviceSettingModel
import com.android.settingslib.bluetooth.devicesettings.shared.model.DeviceSettingStateModel
import com.android.settingslib.flags.Flags
import com.android.settingslib.media.BluetoothMediaDevice
import com.android.settingslib.media.MediaDevice
import com.android.settingslib.media.MediaDevice.MediaDeviceType
import com.android.settingslib.media.domain.interactor.SpatializerInteractor
import com.android.settingslib.volume.data.repository.AudioRepository
import com.android.systemui.dagger.qualifiers.Background
import com.android.systemui.dagger.qualifiers.Main
import com.android.systemui.volume.dialog.dagger.scope.VolumeDialog
import com.android.systemui.volume.dialog.dagger.scope.VolumeDialogScope
import java.util.concurrent.Executor
import javax.inject.Inject
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class VolumeDialogSpatialMode {
    Off,
    On,
    HeadTracking,
}

data class VolumeDialogSpatialModel(
    val mode: VolumeDialogSpatialMode,
    val hasHeadTracking: Boolean,
)

@VolumeDialogScope
class VolumeDialogCardTogglesInteractor
@Inject
constructor(
    @VolumeDialog private val coroutineScope: CoroutineScope,
    @Background private val backgroundCoroutineContext: CoroutineContext,
    devicesInteractor: VolumeDialogOutputDevicesInteractor,
    private val spatializerInteractor: SpatializerInteractor,
    private val audioRepository: AudioRepository,
    private val deviceSettingRepository: DeviceSettingRepository,
    private val spatializer: Spatializer,
    @Main private val mainExecutor: Executor,
) {

    private val changes = MutableSharedFlow<Unit>()

    private val currentDevice: StateFlow<MediaDevice?> = devicesInteractor.currentDevice

    private val attributes: StateFlow<AudioDeviceAttributes?> =
        currentDevice
            .map { it?.toAudioDeviceAttributes() }
            .stateIn(coroutineScope, SharingStarted.Eagerly, null)

    private val spatializerChanges: Flow<Unit> = callbackFlow {
        val stateListener =
            object : Spatializer.OnSpatializerStateChangedListener {
                override fun onSpatializerEnabledChanged(spat: Spatializer, enabled: Boolean) {
                    trySend(Unit)
                }

                override fun onSpatializerAvailableChanged(spat: Spatializer, available: Boolean) {
                    trySend(Unit)
                }
            }
        val trackerListener = Spatializer.OnHeadTrackerAvailableListener { _, _ -> trySend(Unit) }
        spatializer.addOnSpatializerStateChangedListener(mainExecutor, stateListener)
        spatializer.addOnHeadTrackerAvailableListener(mainExecutor, trackerListener)
        awaitClose {
            spatializer.removeOnSpatializerStateChangedListener(stateListener)
            spatializer.removeOnHeadTrackerAvailableListener(trackerListener)
        }
    }

    val spatial: StateFlow<VolumeDialogSpatialModel?> =
        attributes
            .flatMapLatest { attributes ->
                if (attributes == null) {
                    flowOf(null)
                } else {
                    merge(changes, spatializerChanges)
                        .onStart { emit(Unit) }
                        .map { spatialFor(attributes) }
                }
            }
            .stateIn(coroutineScope, SharingStarted.Eagerly, null)

    val anc: StateFlow<DeviceSettingModel?> =
        currentDevice
            .flatMapLatest { device ->
                if (device is BluetoothMediaDevice) {
                    deviceSettingRepository.getDeviceSetting(
                        device.cachedDevice,
                        DeviceSettingId.DEVICE_SETTING_ID_ANC,
                    )
                } else {
                    flowOf(null)
                }
            }
            .map { setting ->
                setting?.takeIf {
                    it is DeviceSettingModel.ActionSwitchPreference ||
                        it is DeviceSettingModel.MultiTogglePreference
                }
            }
            .stateIn(coroutineScope, SharingStarted.Eagerly, null)

    fun cycleSpatial() {
        val current = spatial.value ?: return
        val attributes = attributes.value ?: return
        val next =
            when (current.mode) {
                VolumeDialogSpatialMode.Off -> VolumeDialogSpatialMode.On
                VolumeDialogSpatialMode.On ->
                    if (current.hasHeadTracking) {
                        VolumeDialogSpatialMode.HeadTracking
                    } else {
                        VolumeDialogSpatialMode.Off
                    }
                VolumeDialogSpatialMode.HeadTracking -> VolumeDialogSpatialMode.Off
            }
        coroutineScope.launch {
            spatializerInteractor.setSpatialAudioEnabled(
                attributes,
                next != VolumeDialogSpatialMode.Off,
            )
            spatializerInteractor.setHeadTrackingEnabled(
                attributes,
                next == VolumeDialogSpatialMode.HeadTracking,
            )
            changes.emit(Unit)
        }
    }

    fun cycleAnc() {
        when (val setting = anc.value) {
            is DeviceSettingModel.ActionSwitchPreference -> {
                if (!setting.isAllowedChangingState) return
                setting.updateState?.invoke(
                    DeviceSettingStateModel.ActionSwitchPreferenceState(
                        setting.switchState?.checked != true
                    )
                )
            }
            is DeviceSettingModel.MultiTogglePreference -> {
                if (!setting.isAllowedChangingState || setting.toggles.isEmpty()) return
                setting.updateState(
                    DeviceSettingStateModel.MultiTogglePreferenceState(
                        (setting.state.selectedIndex + 1) % setting.toggles.size
                    )
                )
            }
            else -> {}
        }
    }

    private suspend fun spatialFor(attributes: AudioDeviceAttributes): VolumeDialogSpatialModel? {
        if (!spatializerInteractor.isSpatialAudioAvailable(attributes)) return null
        val hasHeadTracking = spatializerInteractor.isHeadTrackingAvailable(attributes)
        val mode =
            when {
                !spatializerInteractor.isSpatialAudioEnabled(attributes) ->
                    VolumeDialogSpatialMode.Off
                hasHeadTracking && spatializerInteractor.isHeadTrackingEnabled(attributes) ->
                    VolumeDialogSpatialMode.HeadTracking
                else -> VolumeDialogSpatialMode.On
            }
        return VolumeDialogSpatialModel(mode, hasHeadTracking)
    }

    private suspend fun MediaDevice.toAudioDeviceAttributes(): AudioDeviceAttributes? =
        when {
            this is BluetoothMediaDevice -> bluetoothAttributes(cachedDevice)
            deviceType == MediaDeviceType.TYPE_PHONE_DEVICE -> builtinSpeaker
            else -> null
        }

    private suspend fun bluetoothAttributes(device: CachedBluetoothDevice): AudioDeviceAttributes? {
        if (!Flags.enableDeterminingSpatialAudioAttributesByProfile()) {
            return listOf(
                    AudioDeviceInfo.TYPE_BLE_HEADSET,
                    AudioDeviceInfo.TYPE_BLE_SPEAKER,
                    AudioDeviceInfo.TYPE_BLE_BROADCAST,
                    AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
                    AudioDeviceInfo.TYPE_HEARING_AID,
                )
                .map { AudioDeviceAttributes(AudioDeviceAttributes.ROLE_OUTPUT, it, device.address) }
                .firstOrNull { spatializerInteractor.isSpatialAudioAvailable(it) }
        }
        return withContext(backgroundCoroutineContext) {
            val profile =
                device.profiles.firstOrNull {
                    it.profileId in audioProfiles && it.isEnabled(device.device)
                } ?: return@withContext null
            val type =
                when (profile.profileId) {
                    BluetoothProfile.A2DP -> AudioDeviceInfo.TYPE_BLUETOOTH_A2DP
                    BluetoothProfile.LE_AUDIO ->
                        if (
                            audioRepository.getBluetoothAudioDeviceCategory(device.address) ==
                                AudioManager.AUDIO_DEVICE_CATEGORY_SPEAKER
                        ) {
                            AudioDeviceInfo.TYPE_BLE_SPEAKER
                        } else {
                            AudioDeviceInfo.TYPE_BLE_HEADSET
                        }
                    BluetoothProfile.HEARING_AID -> AudioDeviceInfo.TYPE_HEARING_AID
                    else -> return@withContext null
                }
            AudioDeviceAttributes(AudioDeviceAttributes.ROLE_OUTPUT, type, device.address)
        }
    }

    private companion object {
        val builtinSpeaker =
            AudioDeviceAttributes(
                AudioDeviceAttributes.ROLE_OUTPUT,
                AudioDeviceInfo.TYPE_BUILTIN_SPEAKER,
                "",
            )
        val audioProfiles =
            setOf(BluetoothProfile.A2DP, BluetoothProfile.LE_AUDIO, BluetoothProfile.HEARING_AID)
    }
}
