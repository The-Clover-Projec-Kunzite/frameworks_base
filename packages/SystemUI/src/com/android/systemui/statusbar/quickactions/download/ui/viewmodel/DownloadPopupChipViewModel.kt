package com.android.systemui.statusbar.quickactions.download.ui.viewmodel

import android.app.Notification
import android.content.Context
import android.content.Intent
import androidx.compose.runtime.getValue
import com.android.systemui.common.shared.model.ContentDescription
import com.android.systemui.common.shared.model.Icon
import com.android.systemui.dagger.qualifiers.Application
import com.android.systemui.lifecycle.ExclusiveActivatable
import com.android.systemui.lifecycle.Hydrator
import com.android.systemui.plugins.ActivityStarter
import com.android.systemui.res.R
import com.android.systemui.statusbar.notification.collection.NotificationEntry
import com.android.systemui.statusbar.notification.collection.notifcollection.CommonNotifCollection
import com.android.systemui.statusbar.notification.collection.notifcollection.NotifCollectionListener
import com.android.systemui.statusbar.quickactions.download.shared.model.DownloadPopupModel
import com.android.systemui.statusbar.quickactions.popups.shared.DynamicIslandFeatureSettings.DOWNLOAD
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

class DownloadPopupChipViewModel
@AssistedInject
constructor(
    @Application private val context: Context,
    private val notifCollection: CommonNotifCollection,
    private val activityStarter: ActivityStarter,
) : DynamicIslandChipViewModel, ExclusiveActivatable() {

    private val hydrator = Hydrator("DownloadPopupChipViewModel.hydrator")

    override val chip: PopupChipModel by
        hydrator.hydratedStateOf(
            traceName = "chip",
            initialValue = PopupChipModel.Hidden(PopupChipId.Download),
            source =
                callbackFlow<ActiveDownloadState?> {
                        fun extractDownload(entry: NotificationEntry): ActiveDownloadState? {
                            val sbn = entry.sbn
                            if (!sbn.isOngoing) return null
                            val pkg = sbn.packageName
                            if (pkg == "com.android.systemui" || pkg == "android") return null

                            val notif = sbn.notification ?: return null
                            if (notif.isMediaNotification()) return null
                            val extras = notif.extras ?: return null
                            if (extras.containsKey(Notification.EXTRA_MEDIA_SESSION)) return null

                            val max = extras.getInt(Notification.EXTRA_PROGRESS_MAX, 0)
                            val progress = extras.getInt(Notification.EXTRA_PROGRESS, -1)
                            val indeterminate =
                                extras.getBoolean(Notification.EXTRA_PROGRESS_INDETERMINATE, false)

                            val hasDeterminateProgress = max > 0 && progress in 0 until max
                            if (!hasDeterminateProgress && !indeterminate) return null

                            val percent =
                                if (hasDeterminateProgress) {
                                    ((progress * 100L) / max).toInt().coerceIn(0, 99)
                                } else {
                                    null
                                }

                            val appLabel =
                                runCatching {
                                    val ai = context.packageManager.getApplicationInfo(pkg, 0)
                                    context.packageManager.getApplicationLabel(ai).toString()
                                }.getOrNull().orEmpty()

                            val rawTitle =
                                extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim()
                                    .orEmpty()
                            val rawText =
                                extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim()
                                    .orEmpty()

                            val displayTitle =
                                rawTitle.ifBlank {
                                    appLabel.ifBlank {
                                        context.getString(R.string.dynamic_island_download_title)
                                    }
                                }

                            val displaySubtitle =
                                when {
                                    appLabel.isNotBlank() &&
                                        rawText.isNotBlank() &&
                                        !rawText.equals(appLabel, ignoreCase = true) ->
                                        "$appLabel • $rawText"
                                    rawText.isNotBlank() -> rawText
                                    appLabel.isNotBlank() &&
                                        !appLabel.equals(displayTitle, ignoreCase = true) ->
                                        appLabel
                                    else -> context.getString(R.string.dynamic_island_download_in_progress)
                                }

                            val notifActions =
                                notif.actions.orEmpty().take(2).mapNotNull { act ->
                                    val label = act.title?.toString()?.trim().orEmpty()
                                    val pi = act.actionIntent
                                    if (label.isBlank() || pi == null) null
                                    else
                                        PopupActionModel(
                                            label = label,
                                            onClick = { runCatching { pi.send() } },
                                            emphasized = false,
                                        )
                                }

                            return ActiveDownloadState(
                                key = entry.key,
                                packageName = pkg,
                                title = displayTitle,
                                subtitle = displaySubtitle,
                                percent = percent,
                                isIndeterminate = indeterminate && !hasDeterminateProgress,
                                contentIntent = notif.contentIntent,
                                actions = notifActions,
                                postTime = sbn.postTime,
                            )
                        }

                        fun readActiveDownload(): ActiveDownloadState? {
                            return notifCollection.allNotifs
                                .mapNotNull(::extractDownload)
                                .maxByOrNull { it.postTime }
                        }

                        val listener =
                            object : NotifCollectionListener {
                                override fun onEntryAdded(entry: NotificationEntry) {
                                    trySend(readActiveDownload())
                                }
                                override fun onEntryUpdated(entry: NotificationEntry) {
                                    trySend(readActiveDownload())
                                }
                                override fun onEntryRemoved(entry: NotificationEntry, reason: Int) {
                                    trySend(readActiveDownload())
                                }
                            }

                        notifCollection.addCollectionListener(listener)
                        trySend(readActiveDownload())

                        awaitClose { notifCollection.removeCollectionListener(listener) }
                    }
                    .map(::toPopupChipModel)
                    .combine(observeDynamicIslandFeatureEnabled(context, DOWNLOAD)) {
                        model,
                        enabled ->
                        if (enabled) model else PopupChipModel.Hidden(PopupChipId.Download)
                    },
        )

    override suspend fun onActivated(): Nothing {
        hydrator.activate()
    }

    private fun toPopupChipModel(state: ActiveDownloadState?): PopupChipModel {
        if (state == null) {
            return PopupChipModel.Hidden(PopupChipId.Download)
        }

        val onOpenApp: () -> Unit = {
            val pi = state.contentIntent
            if (pi != null) {
                activityStarter.postStartActivityDismissingKeyguard(pi)
            } else {
                val launch = context.packageManager.getLaunchIntentForPackage(state.packageName)
                if (launch != null) {
                    launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    activityStarter.postStartActivityDismissingKeyguard(launch, 0)
                }
            }
        }

        val actions =
            buildList {
                add(
                    PopupActionModel(
                        label = context.getString(R.string.dynamic_island_open_download_action),
                        onClick = onOpenApp,
                        emphasized = true,
                    )
                )
                addAll(state.actions)
            }

        val model =
            DownloadPopupModel(
                title = state.title,
                subtitle = state.subtitle,
                progressPercent = state.percent,
                isIndeterminate = state.isIndeterminate,
                onOpenApp = onOpenApp,
                actions = actions,
            )

        val chipPercent = state.percent?.let { "$it%" } ?: "…"

        return PopupChipModel.Shown(
            chipId = PopupChipId.Download,
            icons =
                listOf(
                    ChipIcon(
                        icon =
                            Icon.Resource(
                                resId = R.drawable.ic_dynamic_island_download,
                                contentDescription = ContentDescription.Loaded(state.title),
                            ),
                        onClick = onOpenApp,
                    )
                ),
            chipText = chipPercent,
            colors = ColorsModel.DynamicIsland,
            contentDescription = "${state.title} $chipPercent",
            popupContent = PopupContentModel.Download(model),
        )
    }

    @AssistedFactory
    interface Factory {
        fun create(): DownloadPopupChipViewModel
    }
}

private data class ActiveDownloadState(
    val key: String,
    val packageName: String,
    val title: String,
    val subtitle: String,
    val percent: Int?,
    val isIndeterminate: Boolean,
    val contentIntent: android.app.PendingIntent?,
    val actions: List<PopupActionModel>,
    val postTime: Long,
)
