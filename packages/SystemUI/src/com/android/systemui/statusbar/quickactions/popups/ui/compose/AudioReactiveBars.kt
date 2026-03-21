/*
 * Copyright (C) 2026 The Android Open Source Project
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

package com.android.systemui.statusbar.quickactions.popups.ui.compose

import android.media.audiofx.Visualizer
import android.os.Handler
import android.os.Looper
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.sqrt

private val DefaultReactiveLevels = floatArrayOf(0.30f, 0.45f, 0.60f, 0.45f, 0.30f)
private val BarEnvelope = floatArrayOf(0.55f, 0.80f, 1.0f, 0.80f, 0.55f)

@Composable
fun AudioReactiveBars(
    isPlaying: Boolean,
    color: Color,
    modifier: Modifier = Modifier,
    barWidth: Dp = 2.dp,
    maxBarHeight: Dp = 14.dp,
    spacing: Dp = 2.dp,
    startPadding: Dp = 0.dp,
    barAlignment: Alignment = Alignment.BottomCenter,
) {
    val levels = remember {
        mutableStateListOf(
            DefaultReactiveLevels[0],
            DefaultReactiveLevels[1],
            DefaultReactiveLevels[2],
            DefaultReactiveLevels[3],
            DefaultReactiveLevels[4],
        )
    }
    val mainHandler = remember { Handler(Looper.getMainLooper()) }

    DisposableEffect(isPlaying) {
        if (!isPlaying) {
            DefaultReactiveLevels.forEachIndexed { index, level -> levels[index] = level }
            onDispose {}
        } else {
            var visualizer: Visualizer? = null
            val listener =
                object : Visualizer.OnDataCaptureListener {
                    override fun onWaveFormDataCapture(
                        visualizer: Visualizer?,
                        waveform: ByteArray?,
                        samplingRate: Int,
                    ) {
                        val safeWaveform = waveform ?: return
                        if (safeWaveform.isEmpty()) return

                        val fifth = safeWaveform.size / 5
                        val newLevels =
                            floatArrayOf(
                                safeWaveform.windowEnergy(0, fifth),
                                safeWaveform.windowEnergy(fifth, fifth * 2),
                                safeWaveform.windowEnergy(fifth * 2, fifth * 3),
                                safeWaveform.windowEnergy(fifth * 3, fifth * 4),
                                safeWaveform.windowEnergy(fifth * 4, safeWaveform.size),
                            )

                        mainHandler.post {
                            for (index in newLevels.indices) {
                                levels[index] =
                                    (levels[index] * 0.65f + newLevels[index] * 0.35f)
                                        .coerceIn(0.1f, 1f)
                            }
                        }
                    }

                    override fun onFftDataCapture(
                        visualizer: Visualizer?,
                        fft: ByteArray?,
                        samplingRate: Int,
                    ) = Unit
                }

            runCatching {
                    visualizer =
                        Visualizer(0).apply {
                            val captureSizes = Visualizer.getCaptureSizeRange()
                            captureSize = captureSizes[1].coerceAtMost(256)
                            setDataCaptureListener(
                                listener,
                                Visualizer.getMaxCaptureRate() / 2,
                                true,
                                false,
                            )
                            enabled = true
                        }
                }
                .onFailure {
                    DefaultReactiveLevels.forEachIndexed { index, level -> levels[index] = level }
                }

            onDispose {
                runCatching { visualizer?.enabled = false }
                runCatching { visualizer?.release() }
            }
        }
    }

    Row(
        modifier = modifier.padding(start = startPadding),
        horizontalArrangement = Arrangement.spacedBy(spacing),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        repeat(levels.size) { index ->
            Box(
                modifier = Modifier.size(width = barWidth, height = maxBarHeight),
                contentAlignment = barAlignment,
            ) {
                Box(
                    modifier =
                        Modifier.size(
                                width = barWidth,
                                height =
                                    maxBarHeight *
                                        (levels[index] * BarEnvelope[index]).coerceIn(0.2f, 1f),
                            )
                            .clip(RoundedCornerShape(50))
                            .background(color)
                )
            }
        }
    }
}

private fun ByteArray.windowEnergy(start: Int, end: Int): Float {
    if (start >= end || start < 0 || end > size) return 0.1f

    var sum = 0f
    var count = 0
    for (index in start until end) {
        val normalized = abs(this[index].toInt()) / 128f
        sum += normalized * normalized
        count++
    }

    if (count == 0) return 0.1f
    return sqrt(sum / count).coerceIn(0.1f, 1f)
}
