package com.android.systemui.volume.dialog.card.domain

import android.app.WallpaperColors
import android.content.Context
import android.content.theming.ThemeStyle
import android.graphics.Bitmap
import android.graphics.drawable.Drawable
import android.graphics.drawable.Icon
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.PlaybackState
import android.os.SystemClock
import androidx.compose.ui.graphics.Color
import com.android.systemui.dagger.qualifiers.Application
import com.android.systemui.dagger.qualifiers.Background
import com.android.systemui.media.remedia.shared.model.MediaColorScheme
import com.android.systemui.monet.ColorScheme
import com.android.systemui.volume.dialog.dagger.scope.VolumeDialog
import com.android.systemui.volume.dialog.dagger.scope.VolumeDialogScope
import com.android.systemui.volume.panel.component.mediaoutput.domain.interactor.MediaControllerInteractor
import com.android.systemui.volume.panel.component.mediaoutput.domain.interactor.MediaOutputInteractor
import com.android.systemui.volume.panel.component.mediaoutput.shared.model.MediaDeviceSession
import com.android.systemui.volume.panel.shared.model.filterData
import javax.inject.Inject
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn

data class VolumeDialogPlayerModel(
    val controller: MediaController,
    val appLabel: CharSequence,
    val appIcon: Drawable?,
    val title: String?,
    val artist: String?,
    val art: Bitmap?,
    val colors: MediaColorScheme?,
    val isPlaying: Boolean,
    val isBuffering: Boolean,
    val position: Long,
    val positionUpdateTime: Long,
    val speed: Float,
    val duration: Long,
    val canSeek: Boolean,
    val canSkipPrevious: Boolean,
    val canSkipNext: Boolean,
    val customAction: PlaybackState.CustomAction?,
    val customActionIcon: Drawable?,
) {
    fun positionAt(now: Long): Long {
        val base =
            if (isPlaying) {
                position + ((now - positionUpdateTime) * speed).toLong()
            } else {
                position
            }
        return if (duration > 0) base.coerceIn(0L, duration) else base.coerceAtLeast(0L)
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
@VolumeDialogScope
class VolumeDialogCardPlayerInteractor
@Inject
constructor(
    @Application private val context: Context,
    @VolumeDialog coroutineScope: CoroutineScope,
    @Background backgroundCoroutineContext: CoroutineContext,
    mediaOutputInteractor: MediaOutputInteractor,
    private val mediaControllerInteractor: MediaControllerInteractor,
) {

    private var cachedArt: Bitmap? = null
    private var cachedColors: MediaColorScheme? = null

    val player: StateFlow<VolumeDialogPlayerModel?> =
        mediaOutputInteractor.defaultActiveMediaSession
            .filterData()
            .distinctUntilChanged { old, new -> old?.sessionToken == new?.sessionToken }
            .flatMapLatest { session ->
                if (session == null) {
                    flowOf(null)
                } else {
                    val controller = MediaController(context, session.sessionToken)
                    val appIcon = loadAppIcon(session.packageName)
                    mediaControllerInteractor
                        .stateChanges(controller)
                        .map {}
                        .onStart { emit(Unit) }
                        .map { build(controller, session, appIcon) }
                }
            }
            .flowOn(backgroundCoroutineContext)
            .stateIn(coroutineScope, SharingStarted.WhileSubscribed(), null)

    fun playPause() {
        val model = player.value ?: return
        val controls = model.controller.transportControls
        if (model.isPlaying || model.isBuffering) controls.pause() else controls.play()
    }

    fun skipPrevious() {
        player.value?.controller?.transportControls?.skipToPrevious()
    }

    fun skipNext() {
        player.value?.controller?.transportControls?.skipToNext()
    }

    fun seekTo(position: Long) {
        player.value?.controller?.transportControls?.seekTo(position)
    }

    fun sendCustomAction() {
        val model = player.value ?: return
        val action = model.customAction ?: return
        model.controller.transportControls.sendCustomAction(action, action.extras)
    }

    private fun build(
        controller: MediaController,
        session: MediaDeviceSession,
        appIcon: Drawable?,
    ): VolumeDialogPlayerModel {
        val metadata = controller.metadata
        val state = controller.playbackState
        val actions = state?.actions ?: 0L
        val art =
            stableArt(
                metadata?.getBitmap(MediaMetadata.METADATA_KEY_ART)
                    ?: metadata?.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
            )
        val customAction = state?.customActions?.firstOrNull()
        return VolumeDialogPlayerModel(
            controller = controller,
            appLabel = session.appLabel,
            appIcon = appIcon,
            title =
                metadata?.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE)
                    ?: metadata?.getString(MediaMetadata.METADATA_KEY_TITLE),
            artist =
                metadata?.getString(MediaMetadata.METADATA_KEY_ARTIST)
                    ?: metadata?.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST),
            art = art,
            colors = if (art != null) cachedColors else null,
            isPlaying = state?.state == PlaybackState.STATE_PLAYING,
            isBuffering =
                state?.state == PlaybackState.STATE_BUFFERING ||
                    state?.state == PlaybackState.STATE_CONNECTING,
            position = state?.position ?: 0L,
            positionUpdateTime = state?.lastPositionUpdateTime ?: SystemClock.elapsedRealtime(),
            speed = state?.playbackSpeed ?: 1f,
            duration = metadata?.getLong(MediaMetadata.METADATA_KEY_DURATION) ?: 0L,
            canSeek = actions and PlaybackState.ACTION_SEEK_TO != 0L,
            canSkipPrevious = actions and PlaybackState.ACTION_SKIP_TO_PREVIOUS != 0L,
            canSkipNext = actions and PlaybackState.ACTION_SKIP_TO_NEXT != 0L,
            customAction = customAction,
            customActionIcon =
                customAction?.let {
                    runCatching {
                            Icon.createWithResource(controller.packageName, it.icon)
                                .loadDrawable(context)
                        }
                        .getOrNull()
                },
        )
    }

    private fun loadAppIcon(packageName: String): Drawable? =
        runCatching { context.packageManager.getApplicationIcon(packageName) }.getOrNull()

    private fun stableArt(art: Bitmap?): Bitmap? {
        if (art == null) return null
        val cached = cachedArt
        if (cached != null && (cached === art || cached.sameAs(art))) return cached
        cachedArt = art
        cachedColors = colorsFor(art)
        return art
    }

    private fun colorsFor(art: Bitmap): MediaColorScheme? {
        val wallpaperColors = runCatching { WallpaperColors.fromBitmap(art) }.getOrNull()
        return wallpaperColors?.let {
            val scheme = ColorScheme(it, false, ThemeStyle.CONTENT).materialScheme
            MediaColorScheme(
                primary = Color(scheme.getPrimaryFixed()),
                onPrimary = Color(scheme.getOnPrimaryFixed()),
                background = Color(scheme.getOnSurface()),
            )
        }
    }
}
