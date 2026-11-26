package com.android.systemui.volume.dialog.card.ui

import android.content.res.Configuration
import android.graphics.RectF
import android.graphics.drawable.Drawable
import android.media.AudioManager
import android.view.View
import android.view.ViewGroup
import android.view.ViewTreeObserver
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.android.app.tracing.coroutines.launchInTraced
import com.android.app.tracing.coroutines.launchTraced
import com.android.compose.theme.PlatformTheme
import com.android.settingslib.media.MediaDevice
import com.android.systemui.keyguard.domain.interactor.KeyguardInteractor
import com.android.systemui.plugins.ActivityStarter
import com.android.systemui.res.R
import com.android.systemui.volume.dialog.card.domain.VolumeDialogCardCallInteractor
import com.android.systemui.volume.dialog.card.domain.VolumeDialogCardInteractor
import com.android.systemui.volume.dialog.card.domain.VolumeDialogCardPlayerInteractor
import com.android.systemui.volume.dialog.card.domain.VolumeDialogOutputDevicesInteractor
import com.android.systemui.volume.dialog.dagger.scope.VolumeDialogScope
import com.android.systemui.volume.dialog.domain.interactor.VolumeDialogVisibilityInteractor
import com.android.systemui.volume.dialog.ringer.ui.viewmodel.RingerButtonViewModel
import com.android.systemui.volume.dialog.ringer.ui.viewmodel.RingerViewModelState
import com.android.systemui.volume.dialog.ringer.ui.viewmodel.VolumeDialogRingerDrawerViewModel
import com.android.systemui.volume.dialog.settings.domain.VolumeDialogSettingsButtonInteractor
import com.android.systemui.volume.dialog.settings.ui.viewmodel.VolumeDialogSettingsButtonViewModel
import com.android.systemui.volume.dialog.ui.binder.ViewBinder
import com.android.systemui.volume.dialog.ui.viewmodel.VolumeDialogViewModel
import com.android.systemui.volume.dialog.utils.isVolumeDialogOnLeft
import javax.inject.Inject
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn

private val RINGER_ORDER =
    listOf(
        AudioManager.RINGER_MODE_NORMAL,
        AudioManager.RINGER_MODE_VIBRATE,
        AudioManager.RINGER_MODE_SILENT,
    )

private fun List<RingerButtonViewModel>.inCardOrder(): List<RingerButtonViewModel> =
    sortedBy { RINGER_ORDER.indexOf(it.ringerMode.value) }

@OptIn(ExperimentalCoroutinesApi::class)
@VolumeDialogScope
class VolumeDialogCardPageViewBinder
@Inject
constructor(
    private val cardInteractor: VolumeDialogCardInteractor,
    private val playerInteractor: VolumeDialogCardPlayerInteractor,
    private val callInteractor: VolumeDialogCardCallInteractor,
    private val ringerViewModel: VolumeDialogRingerDrawerViewModel,
    private val keyguardInteractor: KeyguardInteractor,
    private val activityStarter: ActivityStarter,
    private val devicesInteractor: VolumeDialogOutputDevicesInteractor,
    private val settingsInteractor: VolumeDialogSettingsButtonInteractor,
    private val settingsButtonViewModel: VolumeDialogSettingsButtonViewModel,
    private val slidersBinder: VolumeDialogCardSlidersViewBinder,
    private val togglesBinder: VolumeDialogCardTogglesViewBinder,
    private val chipsState: VolumeDialogRingerChipsState,
    private val dialogViewModel: VolumeDialogViewModel,
    private val visibilityInteractor: VolumeDialogVisibilityInteractor,
) : ViewBinder {

    override fun CoroutineScope.bind(view: View) {
        val header: ViewGroup = view.findViewById(R.id.volume_dialog_card_header) ?: return
        val body: ViewGroup = view.requireViewById(R.id.volume_dialog_card_body)
        val context = view.context
        chipsState.isLeft = context.isVolumeDialogOnLeft()
        val sliderRows = slidersBinder.create(this)
        val toggles = togglesBinder.create(this, context)

        val currentDevice: StateFlow<MediaDevice?> = devicesInteractor.currentDevice
        val isCardActive: StateFlow<Boolean> =
            cardInteractor.isPill
                .filter { it }
                .stateIn(this, SharingStarted.Eagerly, false)
        val devices =
            cardInteractor.isOutputPage
                .flatMapLatest { isPage -> if (isPage) devicesInteractor.devices else emptyFlow() }
                .stateIn(this, SharingStarted.Eagerly, emptyList())
        val isLocked: StateFlow<Boolean> =
            combine(keyguardInteractor.isKeyguardShowing, keyguardInteractor.isKeyguardDismissible) {
                    showing,
                    dismissible ->
                    showing && !dismissible
                }
                .stateIn(this, SharingStarted.Eagerly, false)
        val gearLock: View? = view.findViewById(R.id.volume_dialog_card_settings_lock)
        isLocked
            .onEach { locked -> gearLock?.visibility = if (locked) View.VISIBLE else View.GONE }
            .launchInTraced("VDCPVB#gearLock", this)
        val ringerButtons: StateFlow<List<RingerButtonViewModel>> =
            ringerViewModel.ringerViewModel
                .map {
                    (it as? RingerViewModelState.Available)
                        ?.uiModel
                        ?.availableButtons
                        .orEmpty()
                        .inCardOrder()
                }
                .distinctUntilChanged()
                .stateIn(this, SharingStarted.Eagerly, emptyList())
        val ringer: StateFlow<VolumeDialogCardRingerModel?> =
            ringerViewModel.ringerViewModel
                .map { state ->
                    (state as? RingerViewModelState.Available)?.uiModel?.let { model ->
                        val ordered = model.availableButtons.inCardOrder()
                        val current = model.availableButtons.getOrNull(model.currentButtonIndex)
                        VolumeDialogCardRingerModel(
                            buttons =
                                ordered.map {
                                    VolumeDialogCardRingerButton(
                                        icon = it.imageResId,
                                        label = it.contentDescriptionResId,
                                        key = it.ringerMode.value,
                                    )
                                },
                            selectedIndex = ordered.indexOf(current),
                        )
                    }
                }
                .distinctUntilChanged()
                .stateIn(this, SharingStarted.Eagerly, null)
        val pillSurface: View = view.requireViewById(R.id.volume_dialog_background)
        var pillSurfaceTop = (pillSurface.layoutParams as ViewGroup.MarginLayoutParams).topMargin
        var ringerSpread = 0
        fun updatePillSurfaceTop() {
            val params = pillSurface.layoutParams as ViewGroup.MarginLayoutParams
            val top = pillSurfaceTop - ringerSpread
            if (params.topMargin != top) {
                params.topMargin = top
                pillSurface.layoutParams = params
            }
        }
        ringer
            .map { it != null }
            .distinctUntilChanged()
            .onEach { hasRinger ->
                pillSurfaceTop =
                    context.resources.getDimensionPixelSize(
                        if (hasRinger) {
                            R.dimen.volume_dialog_pill_surface_top_margin
                        } else {
                            R.dimen.volume_dialog_pill_surface_top_margin_no_ringer
                        }
                    )
                updatePillSurfaceTop()
            }
            .launchInTraced("VDCPVB#pillSurface", this)
        val openPage = {
            if (isLocked.value) {
                activityStarter.dismissKeyguardThenExecute(
                    {
                        cardInteractor.setOutputPage(true)
                        false
                    },
                    null,
                    false,
                )
            } else {
                cardInteractor.setOutputPage(true)
            }
        }
        val displayName: (MediaDevice?, Boolean) -> String = { device, locked ->
            if (locked && device != null && device.deviceType != MediaDevice.MediaDeviceType.TYPE_PHONE_DEVICE) {
                context.getString(R.string.volume_dialog_card_headphones)
            } else {
                device?.name?.takeIf { it.isNotEmpty() }
                    ?: context.getString(
                        com.android.settingslib.R.string.media_transfer_this_device_name
                    )
            }
        }
        val iconFor: (MediaDevice?) -> Drawable? = { device ->
            device?.icon ?: context.getDrawable(com.android.settingslib.R.drawable.ic_smartphone)
        }

        header.removeAllViews()
        val headerView = ComposeView(context)
        header.addView(headerView, matchParent())
        headerView.setContent {
            PlatformTheme {
                val isActive by isCardActive.collectAsStateWithLifecycle()
                if (!isActive) return@PlatformTheme
                val isPage by cardInteractor.isOutputPage.collectAsStateWithLifecycle()
                val isExpanded by cardInteractor.isExpanded.collectAsStateWithLifecycle()
                val locked by isLocked.collectAsStateWithLifecycle()
                val device by currentDevice.collectAsStateWithLifecycle()
                val deviceIcon = remember(device) { iconFor(device) }
                val ringerModel by ringer.collectAsStateWithLifecycle()
                val isLandscape =
                    LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
                VolumeDialogCardHeader(
                    isPage = isPage,
                    isExpanded = isExpanded,
                    isLocked = locked,
                    isLandscape = isLandscape,
                    deviceName = displayName(device, locked),
                    deviceIcon = deviceIcon,
                    ringer = ringerModel,
                    isRingerOpen = chipsState.isOpen,
                    state = chipsState,
                    onCloseRinger = { chipsState.isOpen = false },
                    onOutputClick = openPage,
                    onBackClick = { cardInteractor.setOutputPage(false) },
                    onSettingsClick = settingsButtonViewModel::onSettingsClicked,
                )
            }
        }

        chipsState.isOpen = false
        val chipsHost: ViewGroup = view.requireViewById(R.id.volume_dialog_ringer_chips)
        val topSection: View = view.requireViewById(R.id.volume_dialog_top_section_container)
        val mainSlider: View = view.requireViewById(R.id.volume_dialog_main_slider_container)
        val chipSize = context.resources.getDimension(R.dimen.volume_dialog_card_action_height)
        val bounds = RectF()
        val touchRect = android.graphics.Rect()
        val touchBounds = RectF()
        val card = view.requireViewById<View>(R.id.volume_dialog_card)
        var bodyViewportHeightPx by mutableIntStateOf(0)
        fun placeChipsHost(frame: Rect, spread: Float) {
            chipsState.frame = frame
            val rounded = spread.roundToInt()
            if (ringerSpread != rounded) {
                ringerSpread = rounded
                updatePillSurfaceTop()
            }
        }
        val hostListener =
            View.OnLayoutChangeListener { host, left, top, _, _, _, _, _, _ ->
                var x = left.toFloat()
                var y = top.toFloat()
                var parentView = host.parent as? View
                while (parentView != null && parentView !== view) {
                    x += parentView.left
                    y += parentView.top
                    parentView = parentView.parent as? View
                }
                val origin = Offset(x, y)
                if (chipsState.hostOrigin != origin) {
                    chipsState.hostOrigin = origin
                    Snapshot.sendApplyNotifications()
                }
            }
        chipsHost.addOnLayoutChangeListener(hostListener)
        chipsHost.removeAllViews()
        val chipsView = ComposeView(context)
        chipsHost.addView(chipsView, matchParent())
        chipsView.setContent {
            PlatformTheme {
                val isPage by cardInteractor.isOutputPage.collectAsStateWithLifecycle()
                val ringerModel by ringer.collectAsStateWithLifecycle()
                VolumeDialogRingerChips(
                    state = chipsState,
                    ringer = ringerModel,
                    isPage = isPage,
                    onFrame = ::placeChipsHost,
                    onSelect = { index ->
                        ringerButtons.value.getOrNull(index)?.let {
                            ringerViewModel.setRingerModeFromCard(it.ringerMode)
                        }
                    },
                )
            }
        }
        val layoutListener =
            ViewTreeObserver.OnGlobalLayoutListener {
                mainSlider.boundsIn(view, bounds)
                val centerX = bounds.centerX()
                topSection.boundsIn(view, bounds)
                val slot =
                    Rect(
                        centerX - chipSize / 2f,
                        bounds.bottom - chipSize,
                        centerX + chipSize / 2f,
                        bounds.bottom,
                    )
                if (chipsState.pillSlot != slot) chipsState.pillSlot = slot
                header.boundsIn(view, bounds)
                val headerRect = Rect(bounds.left, bounds.top, bounds.right, bounds.bottom)
                if (chipsState.header != headerRect) chipsState.header = headerRect
                val margins = card.layoutParams as ViewGroup.MarginLayoutParams
                val verticalPadding =
                    view.paddingTop + view.paddingBottom + card.paddingTop + card.paddingBottom
                val verticalMargins = margins.topMargin + margins.bottomMargin
                bodyViewportHeightPx =
                    (view.height - verticalPadding - verticalMargins - header.height).coerceAtLeast(0)
            }
        view.viewTreeObserver.addOnGlobalLayoutListener(layoutListener)
        launchTraced("VDCPVB#chipsBounds") {
            dialogViewModel.addTouchableRect {
                val frame = chipsState.frame
                if (frame.isEmpty || !chipsHost.isShown || chipsHost.alpha <= 0f) {
                    null
                } else {
                    val origin = chipsState.hostOrigin
                    touchBounds.set(
                        frame.left - origin.x,
                        frame.top - origin.y,
                        frame.right - origin.x,
                        frame.bottom - origin.y,
                    )
                    chipsHost.mapRectFromViewToWindowCoords(touchBounds, false)
                    touchBounds.round(touchRect)
                    touchRect
                }
            }
        }
        launchTraced("VDCPVB#chipsOpen") {
            snapshotFlow { chipsState.isOpen }
                .collect { isOpen -> if (isOpen) visibilityInteractor.resetDismissTimeout() }
        }
        cardInteractor.isExpanded
            .onEach { chipsState.isOpen = false }
            .launchInTraced("VDCPVB#chipsExpanded", this)
        cardInteractor.isPill
            .onEach { if (!it) chipsState.isOpen = false }
            .launchInTraced("VDCPVB#chipsPill", this)
        launchTraced("VDCPVB#chipsLayout") {
            try {
                awaitCancellation()
            } finally {
                view.viewTreeObserver.removeOnGlobalLayoutListener(layoutListener)
                chipsHost.removeOnLayoutChangeListener(hostListener)
            }
        }

        val paneTitle = context.getString(R.string.volume_dialog_card_audio_output)
        cardInteractor.isOutputPage
            .onEach { isPage -> body.accessibilityPaneTitle = if (isPage) paneTitle else null }
            .launchInTraced("VDCPVB#paneTitle", this)
        body.removeAllViews()
        val bodyView = ComposeView(context)
        body.addView(
            bodyView,
            ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
            ),
        )
        bodyView.setContent {
            PlatformTheme {
                val isActive by isCardActive.collectAsStateWithLifecycle()
                if (!isActive) return@PlatformTheme
                val isPage by cardInteractor.isOutputPage.collectAsStateWithLifecycle()
                val streams by sliderRows.streams.collectAsStateWithLifecycle()
                val toggleItems by toggles.collectAsStateWithLifecycle()
                val player by playerInteractor.player.collectAsStateWithLifecycle()
                val call by callInteractor.call.collectAsStateWithLifecycle()
                val device by currentDevice.collectAsStateWithLifecycle()
                val deviceIcon = remember(device) { iconFor(device) }
                val deviceList by devices.collectAsStateWithLifecycle()
                val locked by isLocked.collectAsStateWithLifecycle()
                val deviceName = displayName(device, locked)
                val sharedStream =
                    if (call != null) AudioManager.STREAM_VOICE_CALL else AudioManager.STREAM_MUSIC
                val viewportHeight =
                    if (bodyViewportHeightPx > 0) {
                        with(LocalDensity.current) { bodyViewportHeightPx.toDp() }
                    } else {
                        Dp.Infinity
                    }
                VolumeDialogCardBody(
                    isPage = isPage,
                    streams = streams,
                    sharedStream = sharedStream,
                    hasToggles = toggleItems.isNotEmpty(),
                    viewportHeight = viewportHeight,
                    state = chipsState,
                    row = { stream ->
                        sliderRows.row(
                            stream,
                            if (isPage && stream == sharedStream) deviceName.ifEmpty { null }
                            else null,
                        )
                    },
                    column = { stream -> sliderRows.column(stream) },
                    toggles = { itemLayer ->
                        VolumeDialogCardToggles(
                            toggles =
                                if (chipsState.isLeft) toggleItems.asReversed() else toggleItems,
                            morph = chipsState,
                            itemLayer = itemLayer,
                            onCaptionsPlaced = { chipsState.captionsInToggles = it },
                        )
                    },
                    player = {
                        VolumeDialogCardOutputPlayer(
                            player = player,
                            call = call,
                            deviceName = deviceName,
                            deviceIcon = deviceIcon,
                            isConnecting = deviceList.any { it.isConnecting },
                            onPlayPause = playerInteractor::playPause,
                            onPrevious = playerInteractor::skipPrevious,
                            onNext = playerInteractor::skipNext,
                            onSeek = playerInteractor::seekTo,
                            onCustomAction = playerInteractor::sendCustomAction,
                            onHangUp = callInteractor::hangUp,
                            onOpenCall = callInteractor::openCall,
                        )
                    },
                    devices = {
                        VolumeDialogCardOutputDevices(
                            devices = deviceList,
                            onDeviceClick = devicesInteractor::connect,
                            onPairClick = settingsInteractor::onPairClicked,
                        )
                    },
                )
            }
        }
    }

    private fun View.boundsIn(root: View, out: RectF) {
        var x = left.toFloat()
        var y = top.toFloat()
        var parentView = parent as? View
        while (parentView != null && parentView !== root) {
            x += parentView.left
            y += parentView.top
            parentView = parentView.parent as? View
        }
        out.set(x, y, x + width, y + height)
    }

    private fun matchParent() =
        ViewGroup.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT,
        )
}
