package com.android.systemui.volume.dialog.card.ui

import android.media.AudioManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.android.settingslib.volume.domain.interactor.AudioModeInteractor
import com.android.settingslib.volume.domain.interactor.AudioVolumeInteractor
import com.android.settingslib.volume.shared.model.AudioStream
import com.android.systemui.haptics.slider.compose.ui.SliderHapticsViewModel
import com.android.systemui.res.R
import com.android.systemui.volume.dialog.dagger.scope.VolumeDialogScope
import com.android.systemui.volume.dialog.domain.interactor.VolumeDialogStateInteractor
import com.android.systemui.volume.dialog.domain.interactor.VolumeDialogVisibilityInteractor
import com.android.systemui.volume.dialog.sliders.dagger.VolumeDialogSliderComponentCache
import com.android.systemui.volume.dialog.sliders.domain.model.VolumeDialogSliderType
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

private val CARD_STREAMS =
    listOf(
        AudioManager.STREAM_MUSIC,
        AudioManager.STREAM_VOICE_CALL,
        AudioManager.STREAM_RING,
        AudioManager.STREAM_NOTIFICATION,
        AudioManager.STREAM_ALARM,
    )

private val CARD_STREAMS_IN_CALL =
    listOf(
        AudioManager.STREAM_VOICE_CALL,
        AudioManager.STREAM_MUSIC,
        AudioManager.STREAM_RING,
        AudioManager.STREAM_NOTIFICATION,
        AudioManager.STREAM_ALARM,
    )

private data class MuteState(val isMutable: Boolean = false, val isMuted: Boolean = false)

class VolumeDialogCardSliderRows(
    val streams: StateFlow<List<Int>>,
    val row: @Composable (stream: Int, label: String?) -> Unit,
    val column: @Composable (stream: Int) -> Unit,
)

@VolumeDialogScope
class VolumeDialogCardSlidersViewBinder
@Inject
constructor(
    private val stateInteractor: VolumeDialogStateInteractor,
    private val sliderComponentCache: VolumeDialogSliderComponentCache,
    private val hapticsViewModelFactory: SliderHapticsViewModel.Factory,
    private val audioVolumeInteractor: AudioVolumeInteractor,
    private val audioModeInteractor: AudioModeInteractor,
    private val visibilityInteractor: VolumeDialogVisibilityInteractor,
) {

    fun create(scope: CoroutineScope): VolumeDialogCardSliderRows {
        val muteStates: Map<Int, StateFlow<MuteState>> =
            CARD_STREAMS.associateWith { stream ->
                audioVolumeInteractor
                    .getAudioStream(AudioStream(stream))
                    .map { MuteState(isMutable = it.isAffectedByMute, isMuted = it.isMuted) }
                    .distinctUntilChanged()
                    .stateIn(scope, SharingStarted.WhileSubscribed(), MuteState())
            }
        val isRingMuted: StateFlow<Boolean> =
            audioVolumeInteractor
                .getAudioStream(AudioStream(AudioManager.STREAM_RING))
                .map { it.isMuted }
                .distinctUntilChanged()
                .stateIn(scope, SharingStarted.WhileSubscribed(), false)
        val toggleMute: (Int, Boolean) -> Unit = { stream, isMuted ->
            visibilityInteractor.resetDismissTimeout()
            scope.launch { audioVolumeInteractor.setMuted(AudioStream(stream), !isMuted) }
        }
        val streams: StateFlow<List<Int>> =
            combine(stateInteractor.volumeDialogState, audioModeInteractor.isOngoingCall) {
                    state,
                    isInCall ->
                    val order = if (isInCall) CARD_STREAMS_IN_CALL else CARD_STREAMS
                    order.filter { it in state.streamModels }
                }
                .distinctUntilChanged()
                .stateIn(scope, SharingStarted.Eagerly, emptyList())

        val slider: @Composable (Int, Boolean, String?) -> Unit = { stream, isColumn, label ->
            val ringMuted by isRingMuted.collectAsStateWithLifecycle()
            val mute by muteStates.getValue(stream).collectAsStateWithLifecycle()
            val isLocked = stream == AudioManager.STREAM_NOTIFICATION && ringMuted
            val viewModel =
                sliderComponentCache.get(VolumeDialogSliderType.Stream(stream)).sliderViewModel()
            val unavailable =
                if (isLocked) stringResource(R.string.stream_notification_unavailable) else null
            val onIconClick: (() -> Unit)? =
                if (mute.isMutable) {
                    { toggleMute(stream, mute.isMuted) }
                } else {
                    null
                }
            if (isColumn) {
                VolumeDialogCardColumnSlider(
                    viewModel = viewModel,
                    hapticsViewModelFactory = hapticsViewModelFactory,
                    isMuted = mute.isMuted,
                    isLocked = isLocked,
                    unavailableLabel = unavailable,
                    onIconClick = onIconClick,
                )
            } else {
                VolumeDialogCardSlider(
                    viewModel = viewModel,
                    hapticsViewModelFactory = hapticsViewModelFactory,
                    label = label,
                    isMuted = mute.isMuted,
                    isLocked = isLocked,
                    unavailableLabel = unavailable,
                    onIconClick = onIconClick,
                )
            }
        }
        return VolumeDialogCardSliderRows(
            streams = streams,
            row = { stream, label -> slider(stream, false, label) },
            column = { stream -> slider(stream, true, null) },
        )
    }
}
