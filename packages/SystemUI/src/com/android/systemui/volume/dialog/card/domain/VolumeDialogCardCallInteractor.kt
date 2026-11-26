package com.android.systemui.volume.dialog.card.domain

import android.app.Notification
import android.app.PendingIntent
import android.app.Person
import android.app.WallpaperColors
import android.content.Context
import android.content.theming.ThemeStyle
import android.graphics.Bitmap
import androidx.compose.ui.graphics.Color
import androidx.core.graphics.drawable.toBitmap
import com.android.systemui.dagger.qualifiers.Application
import com.android.systemui.dagger.qualifiers.Background
import com.android.systemui.media.remedia.shared.model.MediaColorScheme
import com.android.systemui.monet.ColorScheme
import com.android.systemui.plugins.ActivityStarter
import com.android.systemui.statusbar.notification.collection.notifcollection.CommonNotifCollection
import com.android.systemui.statusbar.phone.ongoingcall.domain.interactor.OngoingCallInteractor
import com.android.systemui.statusbar.phone.ongoingcall.shared.model.OngoingCallModel
import com.android.systemui.volume.dialog.dagger.scope.VolumeDialog
import com.android.systemui.volume.dialog.dagger.scope.VolumeDialogScope
import javax.inject.Inject
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.withContext

data class VolumeDialogCallModel(
    val name: String,
    val appLabel: String,
    val startTimeMs: Long,
    val photo: Bitmap?,
    val colors: MediaColorScheme?,
    val hangUpIntent: PendingIntent?,
    val contentIntent: PendingIntent?,
)

@VolumeDialogScope
class VolumeDialogCardCallInteractor
@Inject
constructor(
    @Application private val context: Context,
    @VolumeDialog coroutineScope: CoroutineScope,
    @Background private val backgroundCoroutineContext: CoroutineContext,
    ongoingCallInteractor: OngoingCallInteractor,
    private val notifCollection: CommonNotifCollection,
    private val activityStarter: ActivityStarter,
) {
    private var cachedPhoto: Bitmap? = null
    private var cachedColors: MediaColorScheme? = null

    val call: StateFlow<VolumeDialogCallModel?> =
        ongoingCallInteractor.ongoingCallState
            .map { state ->
                if (state !is OngoingCallModel.InCall) return@map null
                val notification =
                    notifCollection.getEntry(state.notificationKey)?.sbn?.notification
                        ?: return@map null
                withContext(backgroundCoroutineContext) { build(state, notification) }
            }
            .stateIn(coroutineScope, SharingStarted.WhileSubscribed(), null)

    fun hangUp() {
        try {
            call.value?.hangUpIntent?.send()
        } catch (_: PendingIntent.CanceledException) {}
    }

    fun openCall() {
        call.value?.contentIntent?.let { activityStarter.postStartActivityDismissingKeyguard(it) }
    }

    private fun build(
        state: OngoingCallModel.InCall,
        notification: Notification,
    ): VolumeDialogCallModel {
        val extras = notification.extras
        val person = extras.getParcelable(Notification.EXTRA_CALL_PERSON, Person::class.java)
        val photo =
            stablePhoto(
                runCatching {
                    person?.icon?.loadDrawable(context)?.let { drawable ->
                        val width = drawable.intrinsicWidth.coerceAtLeast(1)
                        val height = drawable.intrinsicHeight.coerceAtLeast(1)
                        val scale = minOf(1f, 256f / maxOf(width, height))
                        drawable.toBitmap(
                            (width * scale).toInt().coerceAtLeast(1),
                            (height * scale).toInt().coerceAtLeast(1),
                        )
                    }
                }
                .getOrNull()
            )
        return VolumeDialogCallModel(
            name = (person?.name ?: extras.getCharSequence(Notification.EXTRA_TITLE) ?: state.appName).toString(),
            appLabel = state.appName,
            startTimeMs = state.startTimeMs,
            photo = photo,
            colors = if (photo != null) cachedColors else null,
            hangUpIntent = extras.getParcelable(Notification.EXTRA_HANG_UP_INTENT, PendingIntent::class.java),
            contentIntent = notification.contentIntent,
        )
    }

    private fun stablePhoto(photo: Bitmap?): Bitmap? {
        if (photo == null) return null
        val cached = cachedPhoto
        if (cached != null && (cached === photo || cached.sameAs(photo))) return cached
        cachedPhoto = photo
        cachedColors = colorsFor(photo)
        return photo
    }

    private fun colorsFor(photo: Bitmap): MediaColorScheme? {
        val wallpaperColors = runCatching { WallpaperColors.fromBitmap(photo) }.getOrNull()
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
