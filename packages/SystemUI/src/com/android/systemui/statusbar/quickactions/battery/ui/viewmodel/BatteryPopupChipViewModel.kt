package com.android.systemui.statusbar.quickactions.battery.ui.viewmodel

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import androidx.compose.runtime.getValue
import com.android.systemui.common.shared.model.ContentDescription
import com.android.systemui.common.shared.model.Icon
import com.android.systemui.dagger.qualifiers.Application
import com.android.systemui.lifecycle.ExclusiveActivatable
import com.android.systemui.lifecycle.Hydrator
import com.android.systemui.plugins.ActivityStarter
import com.android.systemui.res.R
import com.android.systemui.statusbar.policy.BatteryController
import com.android.systemui.statusbar.quickactions.battery.shared.model.BatteryPopupModel
import com.android.systemui.statusbar.quickactions.popups.shared.DynamicIslandFeatureSettings.BATTERY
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
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map

class BatteryPopupChipViewModel
@AssistedInject
constructor(
    @Application private val context: Context,
    private val batteryController: BatteryController,
    private val activityStarter: ActivityStarter,
) : DynamicIslandChipViewModel, ExclusiveActivatable() {

    private val hydrator = Hydrator("BatteryPopupChipViewModel.hydrator")
    private val batteryManager = context.getSystemService(BatteryManager::class.java)

    override val chip: PopupChipModel by
        hydrator.hydratedStateOf(
            traceName = "chip",
            initialValue = PopupChipModel.Hidden(PopupChipId.Battery),
            source =
                callbackFlow {
                        var level = 100
                        var pluggedIn = false
                        var charging = false
                        var powerSave = batteryController.isPowerSave
                        var voltageMv = 4200
                        var temperatureTenthsC = 0
                        var pluggedType = 0
                        var plugSessionId = 0

                        fun readStickyBatteryDetails(intent: Intent?) {
                            intent ?: return
                            val rawVoltage = intent.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 4200)
                            voltageMv = if (rawVoltage > 100_000) rawVoltage / 1000 else rawVoltage
                            temperatureTenthsC =
                                intent.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0)
                            pluggedType = intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0)
                        }

                        fun emitState() {
                            trySend(
                                BatteryState(
                                    level = level,
                                    isPluggedIn = pluggedIn,
                                    isCharging = charging,
                                    isPowerSave = powerSave,
                                    wattage = readChargingWattage(charging || pluggedIn, voltageMv),
                                    temperatureC =
                                        if (temperatureTenthsC > 0) temperatureTenthsC / 10f else null,
                                    pluggedType = pluggedType,
                                    plugSessionId = plugSessionId,
                                )
                            )
                        }

                        val batteryReceiver =
                            object : BroadcastReceiver() {
                                override fun onReceive(ctx: Context?, intent: Intent?) {
                                    readStickyBatteryDetails(intent)
                                    emitState()
                                }
                            }

                        val callback =
                            object : BatteryController.BatteryStateChangeCallback {
                                override fun onBatteryLevelChanged(
                                    newLevel: Int,
                                    newPluggedIn: Boolean,
                                    newCharging: Boolean,
                                ) {
                                    if (!pluggedIn && newPluggedIn) {
                                        plugSessionId++
                                    }
                                    level = newLevel
                                    pluggedIn = newPluggedIn
                                    charging = newCharging
                                    emitState()
                                }

                                override fun onPowerSaveChanged(isPowerSave: Boolean) {
                                    powerSave = isPowerSave
                                    emitState()
                                }
                            }

                        val stickyIntent =
                            context.registerReceiver(
                                batteryReceiver,
                                IntentFilter(Intent.ACTION_BATTERY_CHANGED),
                            )
                        readStickyBatteryDetails(stickyIntent)
                        batteryController.addCallback(callback)
                        emitState()

                        awaitClose {
                            batteryController.removeCallback(callback)
                            runCatching { context.unregisterReceiver(batteryReceiver) }
                        }
                    }
                    .map(::toPopupChipModel)
                    .combine(observeDynamicIslandFeatureEnabled(context, BATTERY)) { model, enabled ->
                        if (enabled) model else PopupChipModel.Hidden(PopupChipId.Battery)
                    },
        )

    override suspend fun onActivated(): Nothing {
        hydrator.activate()
    }

    private fun toPopupChipModel(state: BatteryState): PopupChipModel {
        val isLowBattery = !state.isPluggedIn && state.level <= 15
        if (!state.isPluggedIn && !isLowBattery) {
            return PopupChipModel.Hidden(PopupChipId.Battery)
        }

        val wattage = state.wattage ?: 0
        val title =
            when {
                state.isPluggedIn && wattage >= 25 ->
                    context.getString(R.string.dynamic_island_battery_turbo_charging)
                state.isPluggedIn && wattage >= 15 ->
                    context.getString(R.string.dynamic_island_battery_fast_charging)
                state.isPluggedIn &&
                    state.pluggedType == BatteryManager.BATTERY_PLUGGED_WIRELESS ->
                    context.getString(R.string.dynamic_island_battery_wireless_charging)
                state.isPluggedIn ->
                    context.getString(R.string.dynamic_island_battery_charging)
                else ->
                    context.getString(R.string.dynamic_island_battery_low)
            }

        val sourceLabel =
            when (state.pluggedType) {
                BatteryManager.BATTERY_PLUGGED_AC -> "AC"
                BatteryManager.BATTERY_PLUGGED_USB -> "USB"
                BatteryManager.BATTERY_PLUGGED_WIRELESS -> "Wireless"
                else -> null
            }

        val subtitle =
            buildList {
                if (state.isPluggedIn && sourceLabel != null) add(sourceLabel)
                state.temperatureC?.let { add(String.format("%.1f°C", it)) }
                if (state.isPowerSave) {
                    add(context.getString(R.string.dynamic_island_battery_saver_active))
                }
            }.joinToString(" • ").ifBlank { "${state.level}%" }

        val onOpenSettings: () -> Unit = {
            activityStarter.postStartActivityDismissingKeyguard(
                Intent(Intent.ACTION_POWER_USAGE_SUMMARY),
                0,
            )
        }

        val model =
            BatteryPopupModel(
                level = state.level,
                isCharging = state.isPluggedIn,
                isPowerSave = state.isPowerSave,
                title = title,
                subtitle = subtitle,
                wattageText = state.wattage?.takeIf { it > 0 && state.isPluggedIn }?.let { "${it}W" },
                plugSessionId = state.plugSessionId,
                onOpenSettings = onOpenSettings,
                actions =
                    listOf(
                        PopupActionModel(
                            label = context.getString(R.string.dynamic_island_open_battery_action),
                            onClick = onOpenSettings,
                            emphasized = true,
                        )
                    ),
            )

        val chipColor =
            if (isLowBattery) ColorsModel.DynamicIslandAlert else ColorsModel.DynamicIsland

        return PopupChipModel.Shown(
            chipId = PopupChipId.Battery,
            icons =
                listOf(
                    ChipIcon(
                        icon =
                            Icon.Resource(
                                resId = R.drawable.ic_dynamic_island_battery_charging,
                                contentDescription = ContentDescription.Loaded(title),
                            ),
                        onClick = onOpenSettings,
                    )
                ),
            chipText = "${state.level}%",
            colors = chipColor,
            contentDescription = "$title ${state.level}%",
            popupContent = PopupContentModel.Battery(model),
        )
    }

    private fun readChargingWattage(active: Boolean, voltageMv: Int): Int? {
        if (!active || batteryManager == null) return null
        val rawCurrent =
            batteryManager.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW)
        if (rawCurrent == Int.MIN_VALUE || rawCurrent == 0) return null

        val absCurrent = abs(rawCurrent).toFloat()
        // Kernels Qualcomm/MTK variam entre µA (> 10000) e mA (< 10000)
        val currentAmps = if (absCurrent > 10_000f) absCurrent / 1_000_000f else absCurrent / 1_000f
        val voltageVolts = (voltageMv.takeIf { it > 0 } ?: 4200) / 1_000f
        val watts = (currentAmps * voltageVolts).roundToInt()
        return watts.takeIf { it in 1..250 }
    }

    @AssistedFactory
    interface Factory {
        fun create(): BatteryPopupChipViewModel
    }
}

private data class BatteryState(
    val level: Int,
    val isPluggedIn: Boolean,
    val isCharging: Boolean,
    val isPowerSave: Boolean,
    val wattage: Int?,
    val temperatureC: Float?,
    val pluggedType: Int,
    val plugSessionId: Int,
)
