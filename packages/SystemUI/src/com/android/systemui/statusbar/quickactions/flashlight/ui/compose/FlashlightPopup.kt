package com.android.systemui.statusbar.quickactions.flashlight.ui.compose

import android.view.HapticFeedbackConstants
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import com.android.systemui.common.shared.model.ContentDescription
import com.android.systemui.common.shared.model.Icon
import com.android.systemui.common.ui.compose.Icon as StatusBarIcon
import com.android.systemui.res.R
import com.android.systemui.statusbar.quickactions.flashlight.shared.model.FlashlightPopupModel
import com.android.systemui.statusbar.quickactions.popups.shared.model.PopupActionModel
import com.android.systemui.statusbar.quickactions.popups.ui.compose.PopupActionChips
import kotlin.math.roundToInt

private val PopupShape = RoundedCornerShape(28.dp)
private val AccentDark = Color(0xFFFFD166)
private val AccentLight = Color(0xFFD97706)

/** Expanded flashlight card surfaced in the dynamic island. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FlashlightPopup(
    model: FlashlightPopupModel,
    onDismiss: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val accent = if (isSystemInDarkTheme()) AccentDark else AccentLight
    val view = LocalView.current
    var sliderLevel by remember { mutableIntStateOf(model.currentLevel.coerceAtLeast(1)) }

    LaunchedEffect(model.currentLevel) {
        sliderLevel = model.currentLevel.coerceAtLeast(1)
    }

    val displayPercent =
        if (model.onSetStrengthLevel != null && model.maxLevel > 1) {
            ((sliderLevel.toFloat() / model.maxLevel.toFloat()) * 100f)
                .roundToInt()
                .coerceIn(1, 100)
        } else {
            model.levelPercent ?: 100
        }

    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = MaterialTheme.colorScheme.onSurface,
        shape = PopupShape,
        shadowElevation = 12.dp,
        modifier =
            modifier
                .fillMaxWidth()
                .widthIn(max = 396.dp)
                .heightIn(min = 168.dp)
                .padding(horizontal = 10.dp),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                StatusBarIcon(
                    icon =
                        Icon.Resource(
                            resId = R.drawable.ic_dynamic_island_flashlight,
                            contentDescription =
                                ContentDescription.Resource(R.string.quick_settings_flashlight_label),
                        ),
                    modifier = Modifier.size(22.dp),
                    tint = accent,
                )
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = stringResource(R.string.quick_settings_flashlight_label),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = stringResource(R.string.dynamic_island_flashlight_enabled),
                        style = MaterialTheme.typography.bodyMedium,
                        color = LocalContentColor.current.copy(alpha = 0.72f),
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom,
            ) {
                Text(
                    text =
                        stringResource(
                            R.string.quick_settings_flashlight_tile_level_percentage,
                            displayPercent,
                        ),
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    color = accent,
                )
            }

            val onSetLevel = model.onSetStrengthLevel
            if (onSetLevel != null && model.maxLevel > 1) {
                val sliderColors =
                    SliderDefaults.colors(
                        thumbColor = accent,
                        activeTrackColor = accent,
                        inactiveTrackColor = LocalContentColor.current.copy(alpha = 0.14f),
                        activeTickColor = Color.Transparent,
                        inactiveTickColor = Color.Transparent,
                    )
                val interactionSource = remember {
                    androidx.compose.foundation.interaction.MutableInteractionSource()
                }
                Slider(
                    value = sliderLevel.toFloat(),
                    onValueChange = { rawValue ->
                        val nextLevel = rawValue.roundToInt().coerceIn(1, model.maxLevel)
                        if (nextLevel != sliderLevel) {
                            sliderLevel = nextLevel
                            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                            onSetLevel(nextLevel)
                        }
                    },
                    valueRange = 1f..model.maxLevel.toFloat(),
                    steps = (model.maxLevel - 2).coerceAtLeast(0),
                    interactionSource = interactionSource,
                    colors = sliderColors,
                    thumb = {
                        SliderDefaults.Thumb(
                            interactionSource = interactionSource,
                            colors = sliderColors,
                            thumbSize = DpSize(width = 4.dp, height = 28.dp),
                        )
                    },
                    track = { sliderState ->
                        SliderDefaults.Track(
                            sliderState = sliderState,
                            colors = sliderColors,
                            drawStopIndicator = null,
                            thumbTrackGapSize = 6.dp,
                            modifier = Modifier.height(14.dp),
                        )
                    },
                    modifier = Modifier.fillMaxWidth().height(30.dp),
                )
            } else {
                LinearProgressIndicator(
                    progress = { (displayPercent / 100f).coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(50)),
                    color = accent,
                    trackColor = LocalContentColor.current.copy(alpha = 0.14f),
                )
            }

            PopupActionChips(
                actions =
                    listOf(
                        PopupActionModel(
                            label = stringResource(R.string.flashlight_dialog_turn_off),
                            onClick = {
                                onDismiss()
                                model.turnOff()
                            },
                            emphasized = true,
                        )
                    ),
                accent = accent,
            )
        }
    }
}
