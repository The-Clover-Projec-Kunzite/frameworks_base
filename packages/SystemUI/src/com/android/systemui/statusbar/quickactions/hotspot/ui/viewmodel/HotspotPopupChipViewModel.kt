package com.android.systemui.statusbar.quickactions.hotspot.ui.viewmodel

import android.content.Context
import android.content.Intent
import android.net.wifi.WifiManager
import android.provider.Settings
import androidx.compose.runtime.getValue
import com.android.systemui.common.shared.model.ContentDescription
import com.android.systemui.common.shared.model.Icon
import com.android.systemui.dagger.qualifiers.Application
import com.android.systemui.lifecycle.ExclusiveActivatable
import com.android.systemui.lifecycle.Hydrator
import com.android.systemui.plugins.ActivityStarter
import com.android.systemui.res.R
import com.android.systemui.statusbar.policy.HotspotController
import com.android.systemui.statusbar.quickactions.hotspot.shared.model.HotspotPopupModel
import com.android.systemui.statusbar.quickactions.popups.shared.DynamicIslandFeatureSettings.HOTSPOT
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

class HotspotPopupChipViewModel
@AssistedInject
constructor(
    @Application private val context: Context,
    private val hotspotController: HotspotController,
    private val activityStarter: ActivityStarter,
) : DynamicIslandChipViewModel, ExclusiveActivatable() {

    private val hydrator = Hydrator("HotspotPopupChipViewModel.hydrator")

    override val chip: PopupChipModel by
        hydrator.hydratedStateOf(
            traceName = "chip",
            initialValue = PopupChipModel.Hidden(PopupChipId.Hotspot),
            source =
                callbackFlow<ActiveHotspotState?> {
                        fun readSsid(): String {
                            val wifiManager = context.getSystemService(WifiManager::class.java)
                            val configured =
                                runCatching {
                                    @Suppress("DEPRECATION")
                                    wifiManager?.softApConfiguration?.ssid
                                }.getOrNull()
                            return configured?.takeIf { it.isNotBlank() }
                                ?: context.getString(R.string.dynamic_island_hotspot_title)
                        }

                        fun buildState(enabled: Boolean, numDevices: Int): ActiveHotspotState? {
                            if (!enabled) return null
                            return ActiveHotspotState(
                                ssid = readSsid(),
                                connectedDevices = numDevices.coerceAtLeast(0),
                            )
                        }

                        val callback =
                            object : HotspotController.Callback {
                                override fun onHotspotChanged(enabled: Boolean, numDevices: Int) {
                                    trySend(buildState(enabled, numDevices))
                                }
                            }

                        hotspotController.addCallback(callback)
                        trySend(
                            buildState(
                                hotspotController.isHotspotEnabled,
                                hotspotController.numConnectedDevices,
                            )
                        )

                        awaitClose {
                            hotspotController.removeCallback(callback)
                        }
                    }
                    .map(::toPopupChipModel)
                    .combine(observeDynamicIslandFeatureEnabled(context, HOTSPOT)) { model, enabled ->
                        if (enabled) model else PopupChipModel.Hidden(PopupChipId.Hotspot)
                    },
        )

    override suspend fun onActivated(): Nothing {
        hydrator.activate()
    }

    private fun toPopupChipModel(state: ActiveHotspotState?): PopupChipModel {
        if (state == null) {
            return PopupChipModel.Hidden(PopupChipId.Hotspot)
        }

        val statusText =
            when (state.connectedDevices) {
                0 -> context.getString(R.string.dynamic_island_hotspot_no_devices)
                1 -> context.getString(R.string.dynamic_island_hotspot_one_device)
                else ->
                    context.getString(
                        R.string.dynamic_island_hotspot_many_devices,
                        state.connectedDevices,
                    )
            }

        val onOpenSettings: () -> Unit = {
            activityStarter.postStartActivityDismissingKeyguard(
                Intent(Settings.ACTION_TETHER_SETTINGS),
                0,
            )
        }

        val actions =
            listOf(
                PopupActionModel(
                    label = context.getString(R.string.dynamic_island_hotspot_turn_off),
                    onClick = { hotspotController.setHotspotEnabled(false) },
                    emphasized = true,
                ),
                PopupActionModel(
                    label = context.getString(R.string.dynamic_island_open_hotspot_action),
                    onClick = onOpenSettings,
                    emphasized = false,
                ),
            )

        val model =
            HotspotPopupModel(
                ssid = state.ssid,
                statusText = statusText,
                connectedDevices = state.connectedDevices,
                onOpenSettings = onOpenSettings,
                actions = actions,
            )

        return PopupChipModel.Shown(
            chipId = PopupChipId.Hotspot,
            icons =
                listOf(
                    ChipIcon(
                        icon =
                            Icon.Resource(
                                resId = R.drawable.ic_dynamic_island_hotspot,
                                contentDescription = ContentDescription.Loaded(state.ssid),
                            ),
                        onClick = onOpenSettings,
                    )
                ),
            chipText = state.connectedDevices.toString(),
            colors = ColorsModel.DynamicIsland,
            contentDescription = "${state.ssid} $statusText",
            popupContent = PopupContentModel.Hotspot(model),
        )
    }

    @AssistedFactory
    interface Factory {
        fun create(): HotspotPopupChipViewModel
    }
}

private data class ActiveHotspotState(
    val ssid: String,
    val connectedDevices: Int,
)
