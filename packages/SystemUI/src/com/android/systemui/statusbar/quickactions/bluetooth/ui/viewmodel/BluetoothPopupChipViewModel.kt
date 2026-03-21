package com.android.systemui.statusbar.quickactions.bluetooth.ui.viewmodel

import android.bluetooth.BluetoothDevice
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.provider.Settings
import androidx.compose.runtime.getValue
import com.android.settingslib.bluetooth.CachedBluetoothDevice
import com.android.systemui.common.shared.model.ContentDescription
import com.android.systemui.common.shared.model.Icon
import com.android.systemui.dagger.qualifiers.Application
import com.android.systemui.lifecycle.ExclusiveActivatable
import com.android.systemui.lifecycle.Hydrator
import com.android.systemui.plugins.ActivityStarter
import com.android.systemui.res.R
import com.android.systemui.statusbar.policy.BluetoothController
import com.android.systemui.statusbar.quickactions.bluetooth.shared.model.BluetoothPopupModel
import com.android.systemui.statusbar.quickactions.popups.shared.DynamicIslandFeatureSettings.BLUETOOTH
import com.android.systemui.statusbar.quickactions.popups.shared.DynamicIslandFeatureSettings.observeDynamicIslandFeatureEnabled
import com.android.systemui.statusbar.quickactions.popups.shared.model.PopupActionModel
import com.android.systemui.statusbar.quickactions.popups.ui.model.ChipIcon
import com.android.systemui.statusbar.quickactions.popups.ui.model.ColorsModel
import com.android.systemui.statusbar.quickactions.popups.ui.model.PopupChipId
import com.android.systemui.statusbar.quickactions.popups.ui.model.PopupChipModel
import com.android.systemui.statusbar.quickactions.popups.ui.model.PopupContentModel
import com.android.systemui.statusbar.quickactions.popups.ui.viewmodel.DynamicIslandChipViewModel
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map

class BluetoothPopupChipViewModel
@AssistedInject
constructor(
    @Application private val context: Context,
    private val bluetoothController: BluetoothController,
    private val activityStarter: ActivityStarter,
) : DynamicIslandChipViewModel, ExclusiveActivatable() {

    private val hydrator = Hydrator("BluetoothPopupChipViewModel.hydrator")

    override val chip: PopupChipModel by
        hydrator.hydratedStateOf(
            traceName = "chip",
            initialValue = PopupChipModel.Hidden(PopupChipId.Bluetooth),
            source =
                callbackFlow<ConnectedBtState?> {
                        val extraBatteryLevels = mutableMapOf<String, Int>()

                        fun readConnectedDevice(): ConnectedBtState? {
                            if (!bluetoothController.isBluetoothEnabled) return null

                            val connected: List<CachedBluetoothDevice> =
                                bluetoothController.connectedDevices.orEmpty()

                            if (connected.isEmpty() && !bluetoothController.isBluetoothConnected) {
                                return null
                            }

                            if (connected.isEmpty()) {
                                val fallbackName =
                                    bluetoothController.connectedDeviceName?.takeIf { it.isNotBlank() }
                                        ?: "Bluetooth"
                                return ConnectedBtState(
                                    device = null,
                                    name = fallbackName,
                                    batteryLevel = null,
                                    totalConnected = 1,
                                )
                            }

                            fun getBattery(cached: CachedBluetoothDevice): Int? {
                                val fromCached =
                                    cached.batteryLevel.takeIf {
                                        it != BluetoothDevice.BATTERY_LEVEL_UNKNOWN && it in 0..100
                                    }
                                if (fromCached != null) return fromCached
                                val fromDevice =
                                    cached.device.batteryLevel.takeIf {
                                        it != BluetoothDevice.BATTERY_LEVEL_UNKNOWN && it in 0..100
                                    }
                                if (fromDevice != null) return fromDevice
                                return extraBatteryLevels[cached.address]
                            }

                            val primary =
                                connected.firstOrNull { getBattery(it) != null }
                                    ?: connected.first()

                            return ConnectedBtState(
                                device = primary,
                                name = primary.name.ifBlank { "Bluetooth" },
                                batteryLevel = getBattery(primary),
                                totalConnected = connected.size,
                            )
                        }

                        val callback =
                            object : BluetoothController.Callback {
                                override fun onBluetoothStateChange(enabled: Boolean) {
                                    trySend(readConnectedDevice())
                                }

                                override fun onBluetoothDevicesChanged() {
                                    trySend(readConnectedDevice())
                                }
                            }

                        val receiver =
                            object : BroadcastReceiver() {
                                override fun onReceive(ctx: Context?, intent: Intent?) {
                                    if (intent?.action == BluetoothDevice.ACTION_BATTERY_LEVEL_CHANGED) {
                                        val device =
                                            intent.getParcelableExtra(
                                                BluetoothDevice.EXTRA_DEVICE,
                                                BluetoothDevice::class.java,
                                            )
                                        val level =
                                            intent.getIntExtra(
                                                BluetoothDevice.EXTRA_BATTERY_LEVEL,
                                                BluetoothDevice.BATTERY_LEVEL_UNKNOWN,
                                            )
                                        if (device != null && level in 0..100) {
                                            extraBatteryLevels[device.address] = level
                                        }
                                    }
                                    trySend(readConnectedDevice())
                                }
                            }

                        val filter =
                            IntentFilter().apply {
                                addAction(BluetoothDevice.ACTION_BATTERY_LEVEL_CHANGED)
                                addAction(BluetoothDevice.ACTION_ACL_CONNECTED)
                                addAction(BluetoothDevice.ACTION_ACL_DISCONNECTED)
                            }

                        context.registerReceiver(receiver, filter)
                        bluetoothController.addCallback(callback)
                        trySend(readConnectedDevice())

                        awaitClose {
                            bluetoothController.removeCallback(callback)
                            runCatching { context.unregisterReceiver(receiver) }
                        }
                    }
                    .map(::toPopupChipModel)
                    .combine(observeDynamicIslandFeatureEnabled(context, BLUETOOTH)) {
                        model,
                        enabled ->
                        if (enabled) model else PopupChipModel.Hidden(PopupChipId.Bluetooth)
                    },
        )

    override suspend fun onActivated(): Nothing {
        hydrator.activate()
    }

    private fun toPopupChipModel(state: ConnectedBtState?): PopupChipModel {
        if (state == null) {
            return PopupChipModel.Hidden(PopupChipId.Bluetooth)
        }

        val statusText =
            if (state.totalConnected > 1) {
                "${context.getString(R.string.dynamic_island_bluetooth_connected)} (+${state.totalConnected - 1})"
            } else {
                context.getString(R.string.dynamic_island_bluetooth_connected)
            }

        val onOpenSettings: () -> Unit = {
            activityStarter.postStartActivityDismissingKeyguard(
                Intent(Settings.ACTION_BLUETOOTH_SETTINGS),
                0,
            )
        }

        val actions =
            buildList {
                state.device?.let { cachedDevice ->
                    add(
                        PopupActionModel(
                            label = context.getString(R.string.dynamic_island_bluetooth_disconnect),
                            onClick = { cachedDevice.disconnect() },
                            emphasized = true,
                        )
                    )
                }
                add(
                    PopupActionModel(
                        label = context.getString(R.string.dynamic_island_open_bluetooth_action),
                        onClick = onOpenSettings,
                        emphasized = state.device == null,
                    )
                )
            }

        val model =
            BluetoothPopupModel(
                deviceName = state.name,
                statusText = statusText,
                batteryLevel = state.batteryLevel,
                onOpenSettings = onOpenSettings,
                actions = actions,
            )

        val rightChipText =
            state.batteryLevel?.let { "$it%" }
                ?: context.getString(R.string.dynamic_island_bluetooth_short)

        return PopupChipModel.Shown(
            chipId = PopupChipId.Bluetooth,
            icons =
                listOf(
                    ChipIcon(
                        icon =
                            Icon.Resource(
                                resId = R.drawable.ic_dynamic_island_bluetooth,
                                contentDescription = ContentDescription.Loaded(state.name),
                            ),
                        onClick = onOpenSettings,
                    )
                ),
            chipText = rightChipText,
            colors = ColorsModel.DynamicIsland,
            contentDescription = "${state.name} $rightChipText",
            popupContent = PopupContentModel.Bluetooth(model),
        )
    }

    @AssistedFactory
    interface Factory {
        fun create(): BluetoothPopupChipViewModel
    }
}

private data class ConnectedBtState(
    val device: CachedBluetoothDevice?,
    val name: String,
    val batteryLevel: Int?,
    val totalConnected: Int,
)
