/*
 * Copyright (C) 2024 The Android Open Source Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.android.systemui.volume.dialog.settings.ui.viewmodel

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.drawable.Drawable
import com.android.internal.logging.UiEventLogger
import com.android.systemui.dagger.qualifiers.Application
import com.android.systemui.res.R
import com.android.systemui.volume.dialog.settings.domain.VolumeDialogSettingsButtonInteractor
import com.android.systemui.volume.dialog.ui.VolumeDialogUiEvent
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf

class VolumeDialogSettingsButtonViewModel
@Inject
constructor(
    @Application private val context: Context,
    private val interactor: VolumeDialogSettingsButtonInteractor,
    private val uiEventLogger: UiEventLogger,
) {

    val isVisible = interactor.isVisible

    val isExpanded = interactor.isExpanded

    @SuppressLint("UseCompatLoadingForDrawables")
    val icon: Flow<Drawable> = flowOf(context.getDrawable(R.drawable.ic_volume_unfold_more)!!)

    fun onButtonClicked() {
        interactor.onButtonClicked()
    }

    fun onSettingsClicked() {
        interactor.onSettingsClicked()
        uiEventLogger.log(VolumeDialogUiEvent.VOLUME_DIALOG_SETTINGS_CLICK)
    }
}
