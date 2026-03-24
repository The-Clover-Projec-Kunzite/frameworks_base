package com.android.systemui.statusbar.quickactions.vpn.ui.viewmodel

import android.content.Context
import android.content.Intent
import android.os.SystemClock
import android.provider.Settings
import androidx.compose.runtime.getValue
import com.android.systemui.common.shared.model.ContentDescription
import com.android.systemui.common.shared.model.Icon
import com.android.systemui.dagger.qualifiers.Application
import com.android.systemui.lifecycle.ExclusiveActivatable
import com.android.systemui.lifecycle.Hydrator
import com.android.systemui.plugins.ActivityStarter
import com.android.systemui.res.R
import com.android.systemui.statusbar.policy.SecurityController
import com.android.systemui.statusbar.quickactions.popups.shared.DynamicIslandFeatureSettings.VPN
import com.android.systemui.statusbar.quickactions.popups.shared.DynamicIslandFeatureSettings.observeDynamicIslandFeatureEnabled
import com.android.systemui.statusbar.quickactions.popups.shared.model.PopupActionModel
import com.android.systemui.statusbar.quickactions.popups.ui.model.ChipIcon
import com.android.systemui.statusbar.quickactions.popups.ui.model.ColorsModel
import com.android.systemui.statusbar.quickactions.popups.ui.model.PopupChipId
import com.android.systemui.statusbar.quickactions.popups.ui.model.PopupChipModel
import com.android.systemui.statusbar.quickactions.popups.ui.model.PopupContentModel
import com.android.systemui.statusbar.quickactions.popups.ui.viewmodel.DynamicIslandChipViewModel
import com.android.systemui.statusbar.quickactions.vpn.shared.model.VpnPopupModel
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map

class VpnPopupChipViewModel
@AssistedInject
constructor(
    @Application private val context: Context,
    private val securityController: SecurityController,
    private val activityStarter: ActivityStarter,
) : DynamicIslandChipViewModel, ExclusiveActivatable() {

    private val hydrator = Hydrator("VpnPopupChipViewModel.hydrator")

    override val chip: PopupChipModel by
        hydrator.hydratedStateOf(
            traceName = "chip",
            initialValue = PopupChipModel.Hidden(PopupChipId.Vpn),
            source =
                callbackFlow<ActiveVpnState?> {
                        var connectedSinceMs: Long? = null

                        fun readVpnState(): ActiveVpnState? {
                            if (!securityController.isVpnEnabled) {
                                connectedSinceMs = null
                                return null
                            }

                            val since = connectedSinceMs ?: SystemClock.elapsedRealtime().also {
                                connectedSinceMs = it
                            }

                            val name =
                                securityController.primaryVpnName?.takeIf { it.isNotBlank() }
                                    ?: securityController.workProfileVpnName?.takeIf { it.isNotBlank() }
                                    ?: context.getString(R.string.dynamic_island_vpn_short)

                            return ActiveVpnState(
                                name = name,
                                isValidated = securityController.isVpnValidated,
                                connectedSinceElapsedMs = since,
                            )
                        }

                        val callback =
                            object : SecurityController.SecurityControllerCallback {
                                override fun onStateChanged() {
                                    trySend(readVpnState())
                                }
                            }

                        securityController.addCallback(callback)
                        trySend(readVpnState())

                        awaitClose {
                            securityController.removeCallback(callback)
                        }
                    }
                    .map(::toPopupChipModel)
                    .combine(observeDynamicIslandFeatureEnabled(context, VPN)) { model, enabled ->
                        if (enabled) model else PopupChipModel.Hidden(PopupChipId.Vpn)
                    },
        )

    override suspend fun onActivated(): Nothing {
        hydrator.activate()
    }

    private fun toPopupChipModel(state: ActiveVpnState?): PopupChipModel {
        if (state == null) {
            return PopupChipModel.Hidden(PopupChipId.Vpn)
        }

        val statusText =
            if (state.isValidated) {
                context.getString(R.string.dynamic_island_vpn_connected)
            } else {
                context.getString(R.string.dynamic_island_vpn_unvalidated)
            }

        val onOpenSettings: () -> Unit = {
            activityStarter.postStartActivityDismissingKeyguard(
                Intent(Settings.ACTION_VPN_SETTINGS),
                0,
            )
        }

        val actions =
            listOf(
                PopupActionModel(
                    label = context.getString(R.string.dynamic_island_vpn_disconnect),
                    onClick = { securityController.disconnectPrimaryVpn() },
                    emphasized = true,
                ),
                PopupActionModel(
                    label = context.getString(R.string.dynamic_island_open_vpn_action),
                    onClick = onOpenSettings,
                    emphasized = false,
                ),
            )

        val model =
            VpnPopupModel(
                vpnName = state.name,
                statusText = statusText,
                isValidated = state.isValidated,
                connectedSinceElapsedMs = state.connectedSinceElapsedMs,
                onOpenSettings = onOpenSettings,
                actions = actions,
            )

        return PopupChipModel.Shown(
            chipId = PopupChipId.Vpn,
            icons =
                listOf(
                    ChipIcon(
                        icon =
                            Icon.Resource(
                                resId = R.drawable.ic_dynamic_island_vpn,
                                contentDescription = ContentDescription.Loaded(state.name),
                            ),
                        onClick = onOpenSettings,
                    )
                ),
            chipText = context.getString(R.string.dynamic_island_vpn_short),
            colors = ColorsModel.DynamicIsland,
            contentDescription = "${state.name} $statusText",
            popupContent = PopupContentModel.Vpn(model),
        )
    }

    @AssistedFactory
    interface Factory {
        fun create(): VpnPopupChipViewModel
    }
}

private data class ActiveVpnState(
    val name: String,
    val isValidated: Boolean,
    val connectedSinceElapsedMs: Long,
)
