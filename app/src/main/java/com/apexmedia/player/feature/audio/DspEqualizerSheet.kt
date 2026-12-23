package com.apexmedia.player.feature.audio

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.apexmedia.player.core.model.DspConfig
import com.apexmedia.player.core.model.EqPreset
import com.apexmedia.player.core.model.ReplayGainMode
import com.apexmedia.player.core.model.SleepTimerState
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DspEqualizerContent(
    dspConfig: DspConfig,
    onUpdateDsp: (DspConfig) -> Unit,
    onSelectPreset: (EqPreset) -> Unit,
    onUpdateBand: (Int, Float) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 12.dp)
            .testTag("dsp_equalizer_sheet"),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text("Audio DSP & 10-Band Equalizer", style = MaterialTheme.typography.titleLarge)
                Text(
                    "Real-time biquad EQ, ReplayGain, balance & crossfade",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Switch(
                checked = dspConfig.enabled,
                onCheckedChange = { onUpdateDsp(dspConfig.copy(enabled = it)) },
                modifier = Modifier.testTag("dsp_enable_switch")
            )
        }

        // EQ Presets
        Text("Presets", style = MaterialTheme.typography.titleMedium)
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            EqPreset.entries.forEach { preset ->
                FilterChip(
                    selected = dspConfig.preset == preset,
                    onClick = { onSelectPreset(preset) },
                    label = { Text(preset.label) },
                    modifier = Modifier.testTag("eq_preset_${preset.name}")
                )
            }
        }

        HorizontalDivider()

        // 10-Band Parametric/Graphic Sliders
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("10-Band Graphic EQ (-12 dB to +12 dB)", style = MaterialTheme.typography.titleMedium)
            TextButton(onClick = { onSelectPreset(EqPreset.FLAT) }) {
                Text("Reset")
            }
        }

        dspConfig.bands.forEach { band ->
            val freqLabel = if (band.centerFreqHz >= 1000) {
                "${band.centerFreqHz / 1000} kHz"
            } else {
                "${band.centerFreqHz} Hz"
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = freqLabel,
                    style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.fillMaxWidth(0.18f)
                )
                Slider(
                    value = band.gainDb,
                    onValueChange = { onUpdateBand(band.index, it) },
                    valueRange = -12f..12f,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("eq_band_${band.index}")
                )
                Text(
                    text = "${if (band.gainDb >= 0f) "+" else ""}${((band.gainDb * 10).roundToInt() / 10f)} dB",
                    style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.fillMaxWidth(0.22f)
                )
            }
        }

        HorizontalDivider()

        // Preamp, Bass Boost, Virtualizer, Stereo Balance
        LabeledSlider(
            label = "Preamp",
            valueLabel = "${((dspConfig.preampDb * 10).roundToInt() / 10f)} dB",
            value = dspConfig.preampDb,
            range = -12f..12f,
            onValueChange = { onUpdateDsp(dspConfig.copy(preampDb = it)) }
        )

        LabeledSlider(
            label = "Bass Boost",
            valueLabel = "${dspConfig.bassBoostStrength / 10}%",
            value = dspConfig.bassBoostStrength.toFloat(),
            range = 0f..1000f,
            onValueChange = { onUpdateDsp(dspConfig.copy(enabled = true, bassBoostStrength = it.roundToInt())) }
        )

        LabeledSlider(
            label = "Virtualizer / Surround",
            valueLabel = "${dspConfig.virtualizerStrength / 10}%",
            value = dspConfig.virtualizerStrength.toFloat(),
            range = 0f..1000f,
            onValueChange = { onUpdateDsp(dspConfig.copy(enabled = true, virtualizerStrength = it.roundToInt())) }
        )

        val balanceLabel = when {
            dspConfig.stereoBalance < -0.05f -> "L ${(-dspConfig.stereoBalance * 100).roundToInt()}%"
            dspConfig.stereoBalance > 0.05f -> "R ${(dspConfig.stereoBalance * 100).roundToInt()}%"
            else -> "Center"
        }
        LabeledSlider(
            label = "Stereo Balance",
            valueLabel = balanceLabel,
            value = dspConfig.stereoBalance,
            range = -1f..1f,
            onValueChange = { onUpdateDsp(dspConfig.copy(stereoBalance = it)) }
        )

        LabeledSlider(
            label = "Crossfade",
            valueLabel = if (dspConfig.crossfadeSeconds == 0) "Off (Gapless)" else "${dspConfig.crossfadeSeconds}s",
            value = dspConfig.crossfadeSeconds.toFloat(),
            range = 0f..12f,
            steps = 11,
            onValueChange = { onUpdateDsp(dspConfig.copy(crossfadeSeconds = it.roundToInt())) }
        )

        // ReplayGain Mode
        Text("ReplayGain Normalization", style = MaterialTheme.typography.titleMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ReplayGainMode.entries.forEach { mode ->
                FilterChip(
                    selected = dspConfig.replayGainMode == mode,
                    onClick = { onUpdateDsp(dspConfig.copy(replayGainMode = mode)) },
                    label = { Text(mode.label) }
                )
            }
        }

        Spacer(modifier = Modifier.height(24.dp))
    }
}

@Composable
private fun LabeledSlider(
    label: String,
    valueLabel: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    steps: Int = 0,
    onValueChange: (Float) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(label, style = MaterialTheme.typography.bodyLarge)
            Text(valueLabel, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = range,
            steps = steps
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SleepTimerContent(
    sleepTimer: SleepTimerState,
    onStartTimer: (Int, Boolean) -> Unit,
    onCancelTimer: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(20.dp)
            .testTag("sleep_timer_sheet"),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Sleep Timer", style = MaterialTheme.typography.titleLarge)
        if (sleepTimer.isActive) {
            val statusText = if (sleepTimer.stopAtEndOfTrack) {
                "Stopping at the end of current track"
            } else {
                val mins = (sleepTimer.remainingMs / 60_000L)
                val secs = ((sleepTimer.remainingMs % 60_000L) / 1000L)
                "Fading out in ${mins}m ${secs}s"
            }
            Text(statusText, color = MaterialTheme.colorScheme.primary)
            TextButton(onClick = onCancelTimer) { Text("Cancel Sleep Timer") }
        }
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf(15, 30, 45, 60, 90).forEach { mins ->
                FilterChip(
                    selected = false,
                    onClick = { onStartTimer(mins, false) },
                    label = { Text("${mins} min") }
                )
            }
            FilterChip(
                selected = sleepTimer.stopAtEndOfTrack,
                onClick = { onStartTimer(0, true) },
                label = { Text("End of Track") }
            )
        }
        Spacer(Modifier.height(16.dp))
    }
}
