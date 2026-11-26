package com.android.systemui.volume.dialog.card.domain

import com.android.systemui.volume.dialog.dagger.scope.VolumeDialogPluginScope
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

@VolumeDialogPluginScope
class VolumeDialogCardInteractor @Inject constructor() {

    private val mutableIsExpanded = MutableStateFlow(false)
    val isExpanded: StateFlow<Boolean> = mutableIsExpanded.asStateFlow()

    private val mutableIsOutputPage = MutableStateFlow(false)
    val isOutputPage: StateFlow<Boolean> = mutableIsOutputPage.asStateFlow()

    private val mutableIsPill = MutableStateFlow(false)
    val isPill: StateFlow<Boolean> = mutableIsPill.asStateFlow()

    fun setExpanded(expanded: Boolean) {
        if (!expanded) mutableIsOutputPage.value = false
        if (expanded) mutableIsPill.value = true
        mutableIsExpanded.value = expanded
    }

    fun setPill(isPill: Boolean) {
        if (!isPill) setExpanded(false)
        mutableIsPill.value = isPill
    }

    fun setOutputPage(isOutputPage: Boolean) {
        mutableIsOutputPage.value = isOutputPage && mutableIsExpanded.value
    }
}
