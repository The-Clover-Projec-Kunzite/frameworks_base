package com.android.systemui.volume.dialog.card.domain

import android.graphics.drawable.Drawable
import android.media.RoutingChangeInfo
import com.android.settingslib.media.LocalMediaManager
import com.android.settingslib.media.LocalMediaManager.MediaDeviceState
import com.android.settingslib.media.MediaDevice
import com.android.systemui.dagger.qualifiers.Background
import com.android.systemui.media.controls.util.LocalMediaManagerFactory
import com.android.systemui.volume.dialog.dagger.scope.VolumeDialog
import com.android.systemui.volume.dialog.dagger.scope.VolumeDialogScope
import com.android.systemui.volume.panel.component.mediaoutput.domain.interactor.MediaOutputInteractor
import com.android.systemui.volume.panel.shared.model.filterData
import java.util.concurrent.Executor
import javax.inject.Inject
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class VolumeDialogOutputDeviceModel(
    val id: String,
    val name: String,
    val summary: String?,
    val icon: Drawable?,
    val isSelected: Boolean,
    val isConnecting: Boolean,
)

private data class OutputDevicesSnapshot(
    val devices: List<VolumeDialogOutputDeviceModel>,
    val current: MediaDevice?,
)

@OptIn(ExperimentalCoroutinesApi::class)
@VolumeDialogScope
class VolumeDialogOutputDevicesInteractor
@Inject
constructor(
    @VolumeDialog coroutineScope: CoroutineScope,
    mediaOutputInteractor: MediaOutputInteractor,
    cardInteractor: VolumeDialogCardInteractor,
    private val localMediaManagerFactory: LocalMediaManagerFactory,
    @Background private val backgroundExecutor: Executor,
    @Background private val backgroundCoroutineContext: CoroutineContext,
) {
    private val lock = Any()
    private var activeSession: DeviceSession? = null

    private val snapshot: StateFlow<OutputDevicesSnapshot> =
        flow {
                cardInteractor.isPill.first { it }
                emitAll(mediaOutputInteractor.defaultActiveMediaSession.filterData())
            }
            .map { it?.packageName }
            .distinctUntilChanged()
            .flatMapLatest { packageName ->
                callbackFlow {
                    val manager = localMediaManagerFactory.create(packageName)
                    val session = DeviceSession(manager) { trySend(it) }
                    val callback =
                        object : LocalMediaManager.DeviceCallback {
                            override fun onDeviceListUpdate(devices: MutableList<MediaDevice>) {
                                synchronized(lock) {
                                    session.mediaDevices = devices.toList()
                                    session.publish()
                                }
                            }

                            override fun onSelectedDeviceStateChanged(device: MediaDevice, state: Int) {
                                synchronized(lock) { session.publish() }
                            }

                            override fun onDeviceAttributesChanged() {
                                synchronized(lock) { session.publish() }
                            }

                            override fun onRequestFailed(reason: Int) {
                                synchronized(lock) { session.publish() }
                            }
                        }
                    synchronized(lock) { activeSession = session }
                    manager.registerCallback(callback)
                    synchronized(lock) { session.publish() }
                    var isScanning = false
                    launch {
                        cardInteractor.isOutputPage.collect { isPage ->
                            if (isPage && !isScanning) manager.startScan()
                            if (!isPage && isScanning) manager.stopScan()
                            isScanning = isPage
                        }
                    }
                    awaitClose {
                        synchronized(lock) {
                            if (activeSession === session) activeSession = null
                        }
                        manager.unregisterCallback(callback)
                        manager.stopScan()
                    }
                }
            }
            .flowOn(backgroundCoroutineContext)
            .stateIn(coroutineScope, SharingStarted.Eagerly, OutputDevicesSnapshot(emptyList(), null))

    val devices: StateFlow<List<VolumeDialogOutputDeviceModel>> =
        snapshot
            .map { it.devices }
            .distinctUntilChanged()
            .stateIn(coroutineScope, SharingStarted.Eagerly, emptyList())

    val currentDevice: StateFlow<MediaDevice?> =
        snapshot
            .map { it.current }
            .distinctUntilChanged()
            .stateIn(coroutineScope, SharingStarted.Eagerly, null)

    fun connect(id: String) {
        synchronized(lock) {
            val session = activeSession ?: return
            val device = session.mediaDevices.firstOrNull { it.id == id } ?: return
            device.state = MediaDeviceState.STATE_CONNECTING
            session.publish()
            backgroundExecutor.execute {
                synchronized(lock) {
                    if (activeSession !== session) return@execute
                    session.manager.connectDevice(
                        device,
                        RoutingChangeInfo(
                            RoutingChangeInfo.ENTRY_POINT_SYSTEM_OUTPUT_SWITCHER,
                            device.isSuggestedDevice,
                        ),
                    )
                }
            }
        }
    }

    private class DeviceSession(
        val manager: LocalMediaManager,
        val emit: (OutputDevicesSnapshot) -> Unit,
    ) {
        var mediaDevices: List<MediaDevice> = emptyList()
            set(value) {
                field = value
                val ids = value.mapTo(HashSet()) { it.id }
                icons.keys.retainAll(ids)
            }

        private val icons = HashMap<String, Drawable?>()

        fun publish() {
            val current = manager.currentConnectedDevice
            val selectedId = current?.id
            emit(
                OutputDevicesSnapshot(
                    devices =
                        mediaDevices
                            .map { device ->
                                VolumeDialogOutputDeviceModel(
                                    id = device.id,
                                    name = device.name,
                                    summary = device.summary?.takeIf { it.isNotEmpty() },
                                    icon = icons.getOrPut(device.id) { device.icon },
                                    isSelected = device.id == selectedId,
                                    isConnecting =
                                        device.state == MediaDeviceState.STATE_CONNECTING,
                                )
                            }
                            .sortedByDescending { it.isSelected },
                    current = current,
                )
            )
        }
    }
}
