/*
 * Copyright (C) 2024 The Android Open Source Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://apache.org
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.android.systemui.statusbar.quickactions.popups.ui.viewmodel

import android.content.Context
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.os.UserHandle
import android.provider.Settings
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.android.systemui.dagger.qualifiers.Application
import com.android.systemui.lifecycle.ExclusiveActivatable
import com.android.systemui.statusbar.policy.KeyguardStateController
import com.android.systemui.statusbar.quickactions.battery.ui.viewmodel.BatteryPopupChipViewModel
import com.android.systemui.statusbar.quickactions.bluetooth.ui.viewmodel.BluetoothPopupChipViewModel
import com.android.systemui.statusbar.quickactions.download.ui.viewmodel.DownloadPopupChipViewModel
import com.android.systemui.statusbar.quickactions.hotspot.ui.viewmodel.HotspotPopupChipViewModel
import com.android.systemui.statusbar.quickactions.vpn.ui.viewmodel.VpnPopupChipViewModel
import com.android.systemui.statusbar.quickactions.dynamicisland.media.ui.viewmodel.MediaControlChipViewModel
import com.android.systemui.statusbar.quickactions.flashlight.ui.viewmodel.FlashlightPopupChipViewModel
import com.android.systemui.statusbar.quickactions.livescore.ui.viewmodel.LiveScorePopupChipViewModel
import com.android.systemui.statusbar.quickactions.popups.StatusBarPopupChips
import com.android.systemui.statusbar.quickactions.popups.ui.model.PopupChipId
import com.android.systemui.statusbar.quickactions.popups.ui.model.PopupChipModel
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

/**
 * View model deciding which system process chips to show in the status bar. Emits a list of
 * PopupChipModels.
 */
class DynamicIslandChipsViewModel
@AssistedInject
constructor(
    @Application private val context: Context,
    mediaControlChipFactory: MediaControlChipViewModel.Factory,
    liveScoreChipFactory: LiveScorePopupChipViewModel.Factory,
    flashlightChipFactory: FlashlightPopupChipViewModel.Factory,
    batteryChipFactory: BatteryPopupChipViewModel.Factory,
    bluetoothChipFactory: BluetoothPopupChipViewModel.Factory,
    vpnChipFactory: VpnPopupChipViewModel.Factory,
    hotspotChipFactory: HotspotPopupChipViewModel.Factory,
    downloadChipFactory: DownloadPopupChipViewModel.Factory,
    private val keyguardStateController: KeyguardStateController,
) : ExclusiveActivatable() {

    private val mediaControlChip by lazy { mediaControlChipFactory.create() }
    private val liveScoreChip by lazy { liveScoreChipFactory.create() }
    private val flashlightChip by lazy { flashlightChipFactory.create() }
    private val batteryChip by lazy { batteryChipFactory.create() }
    private val bluetoothChip by lazy { bluetoothChipFactory.create() }
    private val vpnChip by lazy { vpnChipFactory.create() }
    private val hotspotChip by lazy { hotspotChipFactory.create() }
    private val downloadChip by lazy { downloadChipFactory.create() }
    private var isDynamicIslandEnabled by mutableStateOf(readDynamicIslandEnabled())
    private var isKeyguardShowing by mutableStateOf(keyguardStateController.isShowing)
    private val keyguardCallback =
        object : KeyguardStateController.Callback {
            override fun onKeyguardShowingChanged() {
                val showing = keyguardStateController.isShowing
                isKeyguardShowing = showing
                if (showing) {
                    currentShownPopupChipId = null
                }
            }
        }
    private val dynamicIslandObserver =
        object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                isDynamicIslandEnabled = readDynamicIslandEnabled()
                if (!isDynamicIslandEnabled) {
                    currentShownPopupChipId = null
                }
            }
        }

    /** The ID of the current chip that is showing its popup, or `null` if no chip is shown. */
    private var currentShownPopupChipId by mutableStateOf<PopupChipId?>(null)

    private val incomingPopupChipBundle: PopupChipBundle by derivedStateOf {
        PopupChipBundle(
            media = mediaControlChip.chip,
            liveScore = liveScoreChip.chip,
            flashlight = flashlightChip.chip,
            battery = batteryChip.chip,
            bluetooth = bluetoothChip.chip,
            vpn = vpnChip.chip,
            hotspot = hotspotChip.chip,
            download = downloadChip.chip,
        )
    }

    val shownPopupChips: List<PopupChipModel.Shown> by derivedStateOf {
        if (!isDynamicIslandEnabled || isKeyguardShowing) {
            currentShownPopupChipId = null
            return@derivedStateOf emptyList()
        }

        val bundle = incomingPopupChipBundle
        val candidateChips =
            if (StatusBarPopupChips.isEnabled) {
                listOfNotNull(
                    bundle.battery,
                    bundle.media,
                    bundle.bluetooth,
                    bundle.vpn,
                    bundle.hotspot,
                    bundle.download,
                    bundle.liveScore,
                    bundle.flashlight,
                )
            } else {
                // Keep media ticker available even when popup chips modernization is disabled.
                listOfNotNull(
                    bundle.battery,
                    bundle.media,
                    bundle.bluetooth,
                    bundle.vpn,
                    bundle.hotspot,
                    bundle.download,
                    bundle.liveScore,
                    bundle.flashlight,
                )
            }

        val visibleChips = candidateChips.filterIsInstance<PopupChipModel.Shown>()
        if (currentShownPopupChipId != null &&
            visibleChips.none { it.chipId == currentShownPopupChipId }
        ) {
            currentShownPopupChipId = null
        }

        visibleChips.map { chip ->
            chip.copy(
                isPopupShown = chip.chipId == currentShownPopupChipId,
                showPopup = { currentShownPopupChipId = chip.chipId },
                hidePopup = { currentShownPopupChipId = null },
            )
        }
    }

    override suspend fun onActivated(): Nothing {
        coroutineScope {
            context.contentResolver.registerContentObserver(
                Settings.System.getUriFor(
                    Settings.System.STATUS_BAR_SHOW_DYNAMIC_ISLAND
                ),
                false,
                dynamicIslandObserver,
                UserHandle.USER_ALL,
            )
            dynamicIslandObserver.onChange(false)
            isKeyguardShowing = keyguardStateController.isShowing
            if (isKeyguardShowing) {
                currentShownPopupChipId = null
            }
            keyguardStateController.addCallback(keyguardCallback)
            launch { mediaControlChip.activate() }
            launch { liveScoreChip.activate() }
            launch { flashlightChip.activate() }
            launch { batteryChip.activate() }
            launch { bluetoothChip.activate() }
            launch { vpnChip.activate() }
            launch { hotspotChip.activate() }
            launch { downloadChip.activate() }
            try {
                awaitCancellation()
            } finally {
                keyguardStateController.removeCallback(keyguardCallback)
                context.contentResolver.unregisterContentObserver(dynamicIslandObserver)
            }
        }
    }

    private data class PopupChipBundle(
        val media: PopupChipModel = PopupChipModel.Hidden(chipId = PopupChipId.MediaControl),
        val liveScore: PopupChipModel = PopupChipModel.Hidden(chipId = PopupChipId.LiveScore),
        val flashlight: PopupChipModel = PopupChipModel.Hidden(chipId = PopupChipId.Flashlight),
        val battery: PopupChipModel = PopupChipModel.Hidden(chipId = PopupChipId.Battery),
        val bluetooth: PopupChipModel = PopupChipModel.Hidden(chipId = PopupChipId.Bluetooth),
        val vpn: PopupChipModel = PopupChipModel.Hidden(chipId = PopupChipId.Vpn),
        val hotspot: PopupChipModel = PopupChipModel.Hidden(chipId = PopupChipId.Hotspot),
        val download: PopupChipModel = PopupChipModel.Hidden(chipId = PopupChipId.Download),
    )

    private fun readDynamicIslandEnabled(): Boolean {
        return Settings.System.getIntForUser(
            context.contentResolver,
            Settings.System.STATUS_BAR_SHOW_DYNAMIC_ISLAND,
            0,
            UserHandle.USER_CURRENT,
        ) != 0
    }

    @AssistedFactory
    interface Factory {
        fun create(): DynamicIslandChipsViewModel
    }
}
