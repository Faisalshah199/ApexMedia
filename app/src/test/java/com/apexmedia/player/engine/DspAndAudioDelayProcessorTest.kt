package com.apexmedia.player.engine

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import com.apexmedia.player.core.model.DspConfig
import com.apexmedia.player.core.model.EqPreset
import com.apexmedia.player.core.model.ReplayGainMode
import com.apexmedia.player.engine.dsp.ApexDspAudioProcessor
import com.apexmedia.player.engine.dsp.AudioDelayProcessor
import com.apexmedia.player.engine.dsp.CrossfadeController
import com.apexmedia.player.engine.dsp.ReplayGainEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlin.math.sqrt

@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
class DspAndAudioDelayProcessorTest {

    private fun generateStereoSinePcm16(freqHz: Double, sampleRate: Int, frames: Int, amp: Double = 0.25): ShortArray {
        val out = ShortArray(frames * 2)
        for (f in 0 until frames) {
            val s = (sin(2.0 * PI * freqHz * f / sampleRate) * amp * 32767.0).toInt().toShort()
            out[f * 2] = s
            out[f * 2 + 1] = s
        }
        return out
    }

    private fun computeChannelRms(samples: ShortArray, channel: Int): Double {
        var sumSq = 0.0
        var count = 0
        // Skip first 400 frames so IIR filter settles to steady state
        val startFrame = 400
        val totalFrames = samples.size / 2
        for (f in startFrame until totalFrames) {
            val v = samples[f * 2 + channel] / 32768.0
            sumSq += v * v
            count++
        }
        return sqrt(sumSq / count.coerceAtLeast(1))
    }

    @Test
    fun biquadEq_boostsTargetBandAndAttenuatesCutBandMeasurably() {
        val sampleRate = 48_000
        val frames = 4800 // 100ms
        val bassInput = generateStereoSinePcm16(freqHz = 62.0, sampleRate = sampleRate, frames = frames)
        val trebleInput = generateStereoSinePcm16(freqHz = 8000.0, sampleRate = sampleRate, frames = frames)

        val baselineBassRms = computeChannelRms(bassInput, 0)
        val baselineTrebleRms = computeChannelRms(trebleInput, 0)

        val processor = ApexDspAudioProcessor()
        val config = DspConfig(enabled = true)
            .withBandGain(1, +9.0f) // 62 Hz +9 dB
            .withBandGain(8, -9.0f) // 8 kHz -9 dB
        processor.updateConfig(config)

        val bassOut = bassInput.copyOf()
        processor.processPcm16InPlace(bassOut, sampleRate, 2)
        val boostedBassRms = computeChannelRms(bassOut, 0)

        val trebleOut = trebleInput.copyOf()
        processor.processPcm16InPlace(trebleOut, sampleRate, 2)
        val cutTrebleRms = computeChannelRms(trebleOut, 0)

        // +9 dB ~= 2.8x amplitude; -9 dB ~= 0.35x amplitude
        assertTrue("Expected 62Hz boost > 2.0x, got ${boostedBassRms / baselineBassRms}", boostedBassRms > baselineBassRms * 2.0)
        assertTrue("Expected 8kHz cut < 0.5x, got ${cutTrebleRms / baselineTrebleRms}", cutTrebleRms < baselineTrebleRms * 0.5)
    }

    @Test
    fun stereoBalanceAndSoftLimiter_behaveDeterministically() {
        val sampleRate = 48_000
        val samples = generateStereoSinePcm16(1000.0, sampleRate, 2000, amp = 0.5)
        val processor = ApexDspAudioProcessor()

        // Hard pan full left (-1.0f) -> Right channel must be silenced
        processor.updateConfig(DspConfig(enabled = false, stereoBalance = -1.0f))
        val leftPanned = samples.copyOf()
        processor.processPcm16InPlace(leftPanned, sampleRate, 2)
        assertTrue(computeChannelRms(leftPanned, 0) > 0.25)
        assertEquals(0.0, computeChannelRms(leftPanned, 1), 0.001)

        // Overdrive (+12dB preamp on 0.9 amplitude sine) must stay bounded without wraparound glitches
        val hotSamples = generateStereoSinePcm16(1000.0, sampleRate, 1000, amp = 0.9)
        processor.updateConfig(DspConfig(enabled = true, preampDb = 12f, preset = EqPreset.BASS_BOOST))
        processor.processPcm16InPlace(hotSamples, sampleRate, 2)
        val maxAbs = hotSamples.maxOf { abs(it.toInt()) }
        assertTrue("Soft limiter should stay within 16-bit ceiling", maxAbs <= Short.MAX_VALUE)
        assertTrue("Signal should remain strong", maxAbs > 25_000)
    }

    @Test
    fun replayGainEngine_parsesTagsAndPreventsClipping() {
        val info = ReplayGainEngine.parseTags(
            mapOf(
                "REPLAYGAIN_TRACK_GAIN" to "+6.0 dB",
                "REPLAYGAIN_TRACK_PEAK" to "0.80",
                "REPLAYGAIN_ALBUM_GAIN" to "-3.0 dB",
                "REPLAYGAIN_ALBUM_PEAK" to "0.95"
            )
        )
        assertEquals(6.0f, info.trackGainDb)
        assertEquals(0.80f, info.trackPeak)
        assertEquals(-3.0f, info.albumGainDb)

        // +6 dB = 1.995x linear, but peak=0.80 -> 1.995 * 0.80 = 1.596 > 1.0 -> limited to 1 / 0.80 = 1.25
        val limitedTrackGain = ReplayGainEngine.computeLinearGain(ReplayGainMode.TRACK, info, preampDb = 0f, preventClipping = true)
        assertEquals(1.25f, limitedTrackGain, 0.01f)

        // Album gain -3 dB ~= 0.708x (no clipping)
        val albumGain = ReplayGainEngine.computeLinearGain(ReplayGainMode.ALBUM, info, preampDb = 0f, preventClipping = true)
        assertEquals(0.708f, albumGain, 0.01f)

        // Off mode returns unity (1.0)
        val offGain = ReplayGainEngine.computeLinearGain(ReplayGainMode.OFF, info, preampDb = 0f)
        assertEquals(1.0f, offGain, 0.001f)
    }

    @Test
    fun audioDelayProcessor_insertsExactSilenceForPositiveDelayAndDropsExactBytesForNegativeDelay() {
        val format = AudioProcessor.AudioFormat(48_000, 2, C.ENCODING_PCM_16BIT)
        val delayProcessor = AudioDelayProcessor()

        // +100ms at 48kHz stereo 16-bit = 4800 frames * 4 bytes = 19,200 bytes of leading silence
        delayProcessor.setDelayMs(100L)
        delayProcessor.configure(format)
        delayProcessor.flush()

        val inputBytes = ByteArray(4000) { 0x2A }
        val inBuf = ByteBuffer.wrap(inputBytes).order(ByteOrder.nativeOrder())
        delayProcessor.queueInput(inBuf)
        val outBuf = delayProcessor.output
        assertEquals(19_200 + 4000, outBuf.remaining())
        for (i in 0 until 19_200) {
            assertEquals("Leading delay byte $i must be zero silence", 0.toByte(), outBuf.get())
        }
        assertEquals(0x2A.toByte(), outBuf.get())

        // -50ms at 48kHz stereo 16-bit = 2400 frames * 4 bytes = 9,600 bytes dropped
        delayProcessor.setDelayMs(-50L)
        delayProcessor.flush()
        val negInput = ByteArray(12_000) { idx -> if (idx < 9_600) 0x11 else 0x55 }
        delayProcessor.queueInput(ByteBuffer.wrap(negInput).order(ByteOrder.nativeOrder()))
        val negOut = delayProcessor.output
        assertEquals(2_400, negOut.remaining())
        assertEquals(0x55.toByte(), negOut.get())
    }

    @Test
    fun crossfadeController_handlesFadeCurvesGaplessBypassAbLoopBypassAndSleepFade() {
        val dur = 180_000L
        // Active 6s crossfade: fade-in at 3s (~0.707 equal power), full at 30s, fade-out at 177s (~0.707)
        val fadeIn = CrossfadeController.computeEnvelopeGain(3_000L, dur, 6, isGaplessConsecutiveAlbumTrack = false, isAbLoopActive = false)
        val mid = CrossfadeController.computeEnvelopeGain(30_000L, dur, 6, isGaplessConsecutiveAlbumTrack = false, isAbLoopActive = false)
        val fadeOut = CrossfadeController.computeEnvelopeGain(177_000L, dur, 6, isGaplessConsecutiveAlbumTrack = false, isAbLoopActive = false)
        assertEquals(0.707f, fadeIn, 0.03f)
        assertEquals(1.0f, mid, 0.001f)
        assertEquals(0.707f, fadeOut, 0.03f)

        // Gapless album continuity bypasses crossfade -> 1.0 even at 178s
        val gapless = CrossfadeController.computeEnvelopeGain(178_000L, dur, 6, isGaplessConsecutiveAlbumTrack = true, isAbLoopActive = false)
        assertEquals(1.0f, gapless, 0.001f)

        // AB Loop bypasses crossfade -> 1.0
        val abLoop = CrossfadeController.computeEnvelopeGain(1_000L, dur, 6, isGaplessConsecutiveAlbumTrack = false, isAbLoopActive = true)
        assertEquals(1.0f, abLoop, 0.001f)

        // Sleep timer final 10s linear fade -> at 5s remaining = 0.5x
        val sleepMid = CrossfadeController.computeEnvelopeGain(
            positionMs = 60_000L,
            durationMs = dur,
            crossfadeSeconds = 0,
            isGaplessConsecutiveAlbumTrack = false,
            isAbLoopActive = false,
            sleepTimerRemainingMs = 5_000L
        )
        assertEquals(0.5f, sleepMid, 0.01f)
    }

    @Test
    fun volumeBoost200Percent_amplifiesQuietSignalAndSoftLimitsPeaks() {
        val sampleRate = 48_000
        val quietInput = generateStereoSinePcm16(freqHz = 440.0, sampleRate = sampleRate, frames = 2400, amp = 0.15)
        val baseRms = computeChannelRms(quietInput, 0)

        val processor = ApexDspAudioProcessor()
        processor.setVolumeBoostPercent(200)
        val boosted = quietInput.copyOf()
        processor.processPcm16InPlace(boosted, sampleRate, 2)
        val boostedRms = computeChannelRms(boosted, 0)

        // 200% (+8 dB ~= 2.51x) should clearly boost quiet audio by > 2.0x RMS without clipping
        assertTrue("Expected 200% boost > 2.0x RMS, got ${boostedRms / baseRms}", boostedRms > baseRms * 2.0)

        // Overdriven hot input at 200% stays strictly bounded inside 16-bit PCM range
        val hotInput = generateStereoSinePcm16(freqHz = 440.0, sampleRate = sampleRate, frames = 1000, amp = 0.85)
        processor.processPcm16InPlace(hotInput, sampleRate, 2)
        val peak = hotInput.maxOf { abs(it.toInt()) }
        assertTrue(peak <= Short.MAX_VALUE)
    }

    @Test
    fun pcmSpectrumAnalyzer24Band_discriminatesLowBassVsHighTrebleFrequencies() {
        val effectiveRate = 24_000
        val windowSize = 256

        // Low 120 Hz sine wave -> energy must concentrate in low bands (0..5) vs high bands (18..23)
        val bassWindow = DoubleArray(windowSize) { i -> sin(2.0 * PI * 120.0 * i / effectiveRate) }
        val bassSpectrum = ApexDspAudioProcessor.computeSpectrum24(bassWindow, effectiveRate)
        val bassLowEnergy = bassSpectrum.slice(0..5).average()
        val bassHighEnergy = bassSpectrum.slice(18..23).average()
        assertTrue("Expected bass bands ($bassLowEnergy) >> treble bands ($bassHighEnergy)", bassLowEnergy > bassHighEnergy * 3.0)

        // High 6500 Hz sine wave -> energy must concentrate in high bands (18..23) vs low bands (0..5)
        val trebleWindow = DoubleArray(windowSize) { i -> sin(2.0 * PI * 6500.0 * i / effectiveRate) }
        val trebleSpectrum = ApexDspAudioProcessor.computeSpectrum24(trebleWindow, effectiveRate)
        val trebleLowEnergy = trebleSpectrum.slice(0..5).average()
        val trebleHighEnergy = trebleSpectrum.slice(18..23).average()
        assertTrue("Expected treble bands ($trebleHighEnergy) >> bass bands ($trebleLowEnergy)", trebleHighEnergy > trebleLowEnergy * 3.0)
    }
}
