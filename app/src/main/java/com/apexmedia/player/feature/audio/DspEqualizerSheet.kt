package com.apexmedia.player.feature.audio

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.apexmedia.player.core.model.AudioOutputRoute
import com.apexmedia.player.core.model.DspConfig
import com.apexmedia.player.core.model.EqBand
import com.apexmedia.player.core.model.EqPreset
import com.apexmedia.player.core.model.ReplayGainMode
import com.apexmedia.player.core.model.SleepTimerState
import com.apexmedia.player.ui.theme.EmeraldSuccess
import com.apexmedia.player.ui.theme.SkyAccent
import com.apexmedia.player.ui.theme.VioletAccent
import kotlin.math.abs
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DspEqualizerContent(
    dspConfig: DspConfig,
    onUpdateDsp: (DspConfig) -> Unit,
    onSelectPreset: (EqPreset) -> Unit,
    onUpdateBand: (Int, Float) -> Unit,
    modifier: Modifier = Modifier,
    activeOutputRoute: AudioOutputRoute = AudioOutputRoute.SPEAKER,
    activeDeviceProfileLabel: String? = null,
    onSaveProfileForRoute: (AudioOutputRoute) -> Unit = {}
) {
    var selectedBandIndex by remember { mutableIntStateOf(4) }
    val selectedBand = dspConfig.bands.getOrNull(selectedBandIndex)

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
            Column(modifier = Modifier.weight(1f)) {
                Text("Audiophile DSP & Parametric EQ", style = MaterialTheme.typography.titleLarge)
                Text(
                    "Biquad EQ curve, AutoEQ, DRC Night, BS2B Crossfeed & Pitch",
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

        // Per-Device Auto-Switch DSP Profile Strip
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surfaceVariant,
            border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.outline)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Output Route: ${activeOutputRoute.name}", style = MaterialTheme.typography.labelMedium)
                    Text(
                        if (activeDeviceProfileLabel != null) "Auto-switched profile active"
                        else "Save this EQ curve to auto-load on ${activeOutputRoute.name}",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (activeDeviceProfileLabel != null) EmeraldSuccess else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                OutlinedButton(
                    onClick = { onSaveProfileForRoute(activeOutputRoute) },
                    modifier = Modifier.testTag("dsp_save_device_profile_btn")
                ) {
                    Text("Save Route")
                }
            }
        }

        // Interactive Touch-Draggable Parametric EQ Frequency Response Curve Canvas
        ParametricEqCurveCanvas(
            bands = dspConfig.bands,
            selectedBandIndex = selectedBandIndex,
            accentColor = MaterialTheme.colorScheme.primary,
            onSelectAndDragBand = { idx, gainDb ->
                selectedBandIndex = idx
                onUpdateBand(idx, gainDb)
            },
            modifier = Modifier
                .fillMaxWidth()
                .height(168.dp)
                .testTag("parametric_eq_curve_canvas")
        )

        // Selected Band Q-Factor Parametric Control
        if (selectedBand != null) {
            val freqTxt = if (selectedBand.centerFreqHz >= 1000) "${selectedBand.centerFreqHz / 1000} kHz" else "${selectedBand.centerFreqHz} Hz"
            LabeledSlider(
                label = "Selected Band ($freqTxt) Q-Factor",
                valueLabel = "Q ${"%.2f".format(selectedBand.qFactor)}",
                value = selectedBand.qFactor,
                range = 0.4f..6.0f,
                onValueChange = { newQ ->
                    onUpdateDsp(dspConfig.withBandQFactor(selectedBand.index, newQ))
                }
            )
        }

        // EQ & AutoEQ Presets
        Text("Presets & AutoEQ Targets", style = MaterialTheme.typography.titleMedium)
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

        // Pro Audiophile Switches: Movie Night DRC, BS2B Headphone Crossfeed, Skip Silence
        Text("Pro Acoustic Engines", style = MaterialTheme.typography.titleMedium)
        DspSwitchRow(
            title = "Movie Night Mode (DRC Compressor)",
            subtitle = "Boosts quiet whispers & compresses loud explosions smoothly",
            checked = dspConfig.drcNightMode,
            onCheckedChange = { onUpdateDsp(dspConfig.copy(drcNightMode = it)) },
            tag = "dsp_drc_switch"
        )
        DspSwitchRow(
            title = "BS2B Headphone Crossfeed",
            subtitle = "700 Hz opposite-channel blend reduces stereo ear fatigue on headphones",
            checked = dspConfig.headphoneCrossfeed,
            onCheckedChange = { onUpdateDsp(dspConfig.copy(headphoneCrossfeed = it)) },
            tag = "dsp_crossfeed_switch"
        )
        DspSwitchRow(
            title = "Skip Silence (Podcasts & Lectures)",
            subtitle = "Dynamically trims silent pauses without distorting speech",
            checked = dspConfig.skipSilence,
            onCheckedChange = { onUpdateDsp(dspConfig.copy(skipSilence = it)) },
            tag = "dsp_skip_silence_switch"
        )

        // Musician Semitone Pitch Shifter (-12 to +12 semitones)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "Musician Pitch Shift: ${if (dspConfig.pitchSemitones > 0f) "+" else ""}${"%.1f".format(dspConfig.pitchSemitones)} st",
                style = MaterialTheme.typography.bodyLarge
            )
            if (abs(dspConfig.pitchSemitones) > 0.05f) {
                TextButton(onClick = { onUpdateDsp(dspConfig.copy(pitchSemitones = 0f)) }) {
                    Text("Reset 0 st")
                }
            }
        }
        Slider(
            value = dspConfig.pitchSemitones,
            onValueChange = { onUpdateDsp(dspConfig.copy(pitchSemitones = (it * 2f).roundToInt() / 2f)) },
            valueRange = -12f..12f,
            modifier = Modifier.testTag("dsp_pitch_slider")
        )

        HorizontalDivider()

        // 10-Band Precision Sliders
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("10-Band Precision Sliders (-12 to +12 dB)", style = MaterialTheme.typography.titleMedium)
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
                    color = if (band.index == selectedBandIndex) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.fillMaxWidth(0.18f)
                )
                Slider(
                    value = band.gainDb,
                    onValueChange = {
                        selectedBandIndex = band.index
                        onUpdateBand(band.index, it)
                    },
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

        // Preamp, Bass Boost, Virtualizer, Stereo Balance, Crossfade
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
private fun ParametricEqCurveCanvas(
    bands: List<EqBand>,
    selectedBandIndex: Int,
    accentColor: Color,
    onSelectAndDragBand: (Int, Float) -> Unit,
    modifier: Modifier = Modifier
) {
    if (bands.isEmpty()) return
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(Color(0xFF0A0F1A))
            .pointerInput(bands.size) {
                detectTapGestures { offset ->
                    val w = size.width.coerceAtLeast(1).toFloat()
                    val h = size.height.coerceAtLeast(1).toFloat()
                    val padX = 24f
                    val usableW = (w - padX * 2f).coerceAtLeast(1f)
                    val normX = ((offset.x - padX) / usableW).coerceIn(0f, 1f)
                    val idx = (normX * (bands.size - 1)).roundToInt().coerceIn(0, bands.lastIndex)
                    val gainDb = (1f - (offset.y / h).coerceIn(0f, 1f)) * 24f - 12f
                    onSelectAndDragBand(idx, (gainDb * 2f).roundToInt() / 2f)
                }
            }
            .pointerInput(bands.size) {
                detectDragGestures { change, _ ->
                    val w = size.width.coerceAtLeast(1).toFloat()
                    val h = size.height.coerceAtLeast(1).toFloat()
                    val padX = 24f
                    val usableW = (w - padX * 2f).coerceAtLeast(1f)
                    val normX = ((change.position.x - padX) / usableW).coerceIn(0f, 1f)
                    val idx = (normX * (bands.size - 1)).roundToInt().coerceIn(0, bands.lastIndex)
                    val gainDb = (1f - (change.position.y / h).coerceIn(0f, 1f)) * 24f - 12f
                    onSelectAndDragBand(idx, (gainDb * 2f).roundToInt() / 2f)
                }
            }
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val padX = 24f
            val padY = 18f
            val usableW = (w - padX * 2f).coerceAtLeast(1f)
            val usableH = (h - padY * 2f).coerceAtLeast(1f)
            val centerY = padY + usableH / 2f

            // Reference dB grid lines (+6, 0, -6 dB)
            listOf(0.25f, 0.5f, 0.75f).forEach { frac ->
                val y = padY + usableH * frac
                drawLine(
                    color = if (frac == 0.5f) Color.White.copy(alpha = 0.25f) else Color.White.copy(alpha = 0.08f),
                    start = Offset(padX, y),
                    end = Offset(w - padX, y),
                    strokeWidth = if (frac == 0.5f) 1.5f else 1f
                )
            }

            val points = bands.mapIndexed { idx, band ->
                val x = padX + (idx.toFloat() / (bands.size - 1).coerceAtLeast(1)) * usableW
                val normY = 1f - ((band.gainDb.coerceIn(-12f, 12f) + 12f) / 24f)
                val y = padY + normY * usableH
                Offset(x, y)
            }

            val strokePath = Path().apply {
                moveTo(points.first().x, points.first().y)
                for (i in 0 until points.lastIndex) {
                    val p0 = points[i]
                    val p1 = points[i + 1]
                    val midX = (p0.x + p1.x) / 2f
                    cubicTo(midX, p0.y, midX, p1.y, p1.x, p1.y)
                }
            }

            val fillPath = Path().apply {
                addPath(strokePath)
                lineTo(points.last().x, centerY)
                lineTo(points.first().x, centerY)
                close()
            }

            drawPath(
                path = fillPath,
                brush = Brush.verticalGradient(
                    colors = listOf(accentColor.copy(alpha = 0.36f), VioletAccent.copy(alpha = 0.06f))
                )
            )
            drawPath(
                path = strokePath,
                color = accentColor,
                style = Stroke(width = 4.5f, cap = StrokeCap.Round)
            )

            points.forEachIndexed { idx, pt ->
                val isSelected = idx == selectedBandIndex
                drawCircle(
                    color = if (isSelected) Color.White else accentColor,
                    radius = if (isSelected) 9f else 6f,
                    center = pt
                )
                if (isSelected) {
                    drawCircle(
                        color = accentColor.copy(alpha = 0.4f),
                        radius = 16f,
                        center = pt
                    )
                }
            }
        }
        Text(
            text = "Touch & drag curve to sculpt EQ",
            style = MaterialTheme.typography.labelSmall,
            color = Color.White.copy(alpha = 0.55f),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(8.dp)
        )
    }
}

@Composable
private fun DspSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    tag: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(subtitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange, modifier = Modifier.testTag(tag))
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
