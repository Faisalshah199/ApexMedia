package com.apexmedia.player.engine.dsp

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.AudioProcessor.AudioFormat
import androidx.media3.common.audio.BaseAudioProcessor
import com.apexmedia.player.core.model.DspConfig
import com.apexmedia.player.core.model.EqBand
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.nio.ByteBuffer
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tanh

/**
 * Real-time Media3 AudioProcessor providing:
 * - 10-band RBJ biquad Parametric/Graphic EQ
 * - Preamp & ReplayGain normalization
 * - MX Player-style 100%–200% Software Volume Boost with soft tanh peak limiting
 * - Stereo balance & smooth crossfade envelope
 * - Permission-free real-time 24-band Goertzel PCM spectrum analyzer for live UI visualization
 */
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
class ApexDspAudioProcessor : BaseAudioProcessor() {

    private data class BiquadCoeffs(
        val b0: Double,
        val b1: Double,
        val b2: Double,
        val a1: Double,
        val a2: Double
    )

    private class BiquadState {
        var z1: Double = 0.0
        var z2: Double = 0.0
        fun reset() {
            z1 = 0.0
            z2 = 0.0
        }
    }

    @Volatile
    private var config: DspConfig = DspConfig()

    @Volatile
    private var replayGainLinear: Float = 1.0f

    @Volatile
    private var volumeBoostPercent: Int = 100

    @Volatile
    private var targetCrossfadeGain: Float = 1.0f

    private var currentCrossfadeGain: Float = 1.0f

    @Volatile
    private var coeffs: Array<BiquadCoeffs> = emptyArray()

    private var channelStates: Array<Array<BiquadState>> = emptyArray()
    private var configuredSampleRate: Int = 48_000
    private var configuredChannelCount: Int = 2

    // Real-time 24-band PCM spectrum analyzer (no RECORD_AUDIO permission needed!)
    private val _spectrumBands = MutableStateFlow(FloatArray(SPECTRUM_BAND_COUNT))
    val spectrumBands: StateFlow<FloatArray> = _spectrumBands.asStateFlow()

    private val monoAnalysisWindow = DoubleArray(ANALYSIS_WINDOW_SIZE)
    private var monoWindowCursor = 0
    private val smoothedBands = FloatArray(SPECTRUM_BAND_COUNT)
    private var lastSpectrumEmitNs = 0L

    @Synchronized
    fun updateConfig(newConfig: DspConfig) {
        config = newConfig
        rebuildCoefficients(configuredSampleRate)
    }

    fun getConfig(): DspConfig = config

    fun setReplayGainLinear(linearGain: Float) {
        replayGainLinear = linearGain.coerceIn(0.05f, 4.0f)
    }

    /**
     * MX Player-style software volume boost: 100% = unity (1.0x), up to 200% = +8 dB (~2.51x)
     * with soft-clipping protection.
     */
    fun setVolumeBoostPercent(percent: Int) {
        volumeBoostPercent = percent.coerceIn(100, 200)
    }

    fun getVolumeBoostPercent(): Int = volumeBoostPercent

    fun volumeBoostMultiplier(): Float {
        if (volumeBoostPercent <= 100) return 1.0f
        val extraDb = ((volumeBoostPercent - 100) / 100f) * 8.0f
        return ReplayGainEngine.dbToLinear(extraDb)
    }

    fun setCrossfadeGain(gain: Float) {
        targetCrossfadeGain = gain.coerceIn(0.0f, 1.0f)
    }

    fun resetSpectrum() {
        smoothedBands.fill(0f)
        _spectrumBands.value = FloatArray(SPECTRUM_BAND_COUNT)
    }

    override fun onConfigure(inputAudioFormat: AudioFormat): AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT) {
            throw AudioProcessor.UnhandledAudioFormatException(inputAudioFormat)
        }
        configuredSampleRate = inputAudioFormat.sampleRate.coerceAtLeast(8_000)
        configuredChannelCount = inputAudioFormat.channelCount.coerceAtLeast(1)
        rebuildCoefficients(configuredSampleRate)
        allocateStates(configuredChannelCount)
        return inputAudioFormat
    }

    override fun onFlush() {
        for (ch in channelStates) {
            for (state in ch) {
                state.reset()
            }
        }
        currentCrossfadeGain = targetCrossfadeGain
        monoWindowCursor = 0
        resetSpectrum()
    }

    override fun onReset() {
        channelStates = emptyArray()
        currentCrossfadeGain = 1.0f
        monoWindowCursor = 0
        resetSpectrum()
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining == 0) return

        val outputBuffer = replaceOutputBuffer(remaining)
        val activeConfig = config
        val activeCoeffs = coeffs
        val chCount = configuredChannelCount.coerceAtLeast(1)
        val boostMult = volumeBoostMultiplier()

        val isProcessingNeeded = activeConfig.enabled ||
            replayGainLinear != 1.0f ||
            boostMult != 1.0f ||
            targetCrossfadeGain != 1.0f ||
            currentCrossfadeGain != 1.0f ||
            activeConfig.stereoBalance != 0f ||
            activeConfig.preampDb != 0f

        if (!isProcessingNeeded) {
            // Still tap mono samples lightly for live visualizer without altering audio bytes
            val startPos = inputBuffer.position()
            val frames = remaining / (2 * chCount)
            for (f in 0 until frames step 2) {
                val sampleShort = inputBuffer.getShort(startPos + f * chCount * 2)
                pushAnalysisSample(sampleShort / 32768.0)
            }
            outputBuffer.put(inputBuffer)
            outputBuffer.flip()
            return
        }

        if (channelStates.size != chCount || (chCount > 0 && channelStates[0].size != activeCoeffs.size)) {
            allocateStates(chCount)
        }

        val preampLinear = ReplayGainEngine.dbToLinear(activeConfig.preampDb.coerceIn(-12f, 12f))
        val masterGain = preampLinear * replayGainLinear * boostMult
        val balance = activeConfig.stereoBalance.coerceIn(-1f, 1f)
        val leftBalGain = if (balance > 0f) 1.0f - balance else 1.0f
        val rightBalGain = if (balance < 0f) 1.0f + balance else 1.0f

        val frames = remaining / (2 * chCount)
        val rampStep = if (frames > 0) (targetCrossfadeGain - currentCrossfadeGain) / frames else 0f

        for (f in 0 until frames) {
            val envGain = (currentCrossfadeGain + rampStep * f).coerceIn(0f, 1f)
            var monoAccum = 0.0
            for (ch in 0 until chCount) {
                val rawShort = inputBuffer.short
                var sample = rawShort / 32768.0

                if (activeConfig.enabled && activeCoeffs.isNotEmpty()) {
                    val states = channelStates[ch]
                    for (b in activeCoeffs.indices) {
                        val c = activeCoeffs[b]
                        val st = states[b]
                        val y = c.b0 * sample + st.z1
                        st.z1 = c.b1 * sample - c.a1 * y + st.z2
                        st.z2 = c.b2 * sample - c.a2 * y
                        sample = y
                    }
                }

                val balGain = when {
                    chCount < 2 -> 1.0f
                    ch == 0 -> leftBalGain
                    ch == 1 -> rightBalGain
                    else -> 1.0f
                }

                sample *= (masterGain * balGain * envGain).toDouble()

                // Soft limiter above 0.92 full-scale to keep 200% boost clean and punchy
                val limited = if (sample > 0.92 || sample < -0.92) {
                    tanh(sample)
                } else {
                    sample
                }
                monoAccum += limited

                val outShort = (limited * 32767.0).toInt()
                    .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                    .toShort()
                outputBuffer.putShort(outShort)
            }
            if ((f and 1) == 0) {
                pushAnalysisSample(monoAccum / chCount)
            }
        }

        while (inputBuffer.hasRemaining()) {
            outputBuffer.put(inputBuffer.get())
        }
        currentCrossfadeGain = targetCrossfadeGain
        outputBuffer.flip()
    }

    private fun pushAnalysisSample(sample: Double) {
        monoAnalysisWindow[monoWindowCursor++] = sample
        if (monoWindowCursor >= ANALYSIS_WINDOW_SIZE) {
            monoWindowCursor = 0
            val now = System.nanoTime()
            if (now - lastSpectrumEmitNs >= 28_000_000L) {
                lastSpectrumEmitNs = now
                // Effective sample rate of decimated mono stream is sampleRate / 2
                val bands = computeSpectrum24(monoAnalysisWindow, (configuredSampleRate / 2).coerceAtLeast(8_000))
                for (i in 0 until SPECTRUM_BAND_COUNT) {
                    val prev = smoothedBands[i]
                    val target = bands[i]
                    smoothedBands[i] = if (target > prev) {
                        prev * 0.40f + target * 0.60f
                    } else {
                        prev * 0.78f + target * 0.22f
                    }
                }
                _spectrumBands.value = smoothedBands.copyOf()
            }
        }
    }

    /**
     * Direct deterministic PCM-16 processing utility for offline DSP verification & unit tests.
     */
    fun processPcm16InPlace(samples: ShortArray, sampleRate: Int, channelCount: Int) {
        configuredSampleRate = sampleRate.coerceAtLeast(8_000)
        configuredChannelCount = channelCount.coerceAtLeast(1)
        rebuildCoefficients(configuredSampleRate)
        allocateStates(configuredChannelCount)

        val activeConfig = config
        val activeCoeffs = coeffs
        val preampLinear = ReplayGainEngine.dbToLinear(activeConfig.preampDb.coerceIn(-12f, 12f))
        val masterGain = preampLinear * replayGainLinear * volumeBoostMultiplier() * targetCrossfadeGain
        val balance = activeConfig.stereoBalance.coerceIn(-1f, 1f)
        val leftBalGain = if (balance > 0f) 1.0f - balance else 1.0f
        val rightBalGain = if (balance < 0f) 1.0f + balance else 1.0f

        val frames = samples.size / configuredChannelCount
        for (f in 0 until frames) {
            for (ch in 0 until configuredChannelCount) {
                val idx = f * configuredChannelCount + ch
                var sample = samples[idx] / 32768.0
                if (activeConfig.enabled && activeCoeffs.isNotEmpty()) {
                    val states = channelStates[ch]
                    for (b in activeCoeffs.indices) {
                        val c = activeCoeffs[b]
                        val st = states[b]
                        val y = c.b0 * sample + st.z1
                        st.z1 = c.b1 * sample - c.a1 * y + st.z2
                        st.z2 = c.b2 * sample - c.a2 * y
                        sample = y
                    }
                }
                val balGain = when {
                    configuredChannelCount < 2 -> 1.0f
                    ch == 0 -> leftBalGain
                    ch == 1 -> rightBalGain
                    else -> 1.0f
                }
                sample *= (masterGain * balGain).toDouble()
                val limited = if (sample > 0.92 || sample < -0.92) tanh(sample) else sample
                samples[idx] = (limited * 32767.0).toInt()
                    .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                    .toShort()
            }
        }
    }

    @Synchronized
    private fun rebuildCoefficients(sampleRate: Int) {
        val sr = sampleRate.coerceAtLeast(8_000).toDouble()
        val nyquistLimit = sr * 0.45
        coeffs = config.bands.map { band -> computePeakingCoeffs(band, sr, nyquistLimit) }.toTypedArray()
    }

    private fun allocateStates(channelCount: Int) {
        val bandCount = coeffs.size.coerceAtLeast(config.bands.size)
        channelStates = Array(channelCount) { Array(bandCount) { BiquadState() } }
    }

    private fun computePeakingCoeffs(band: EqBand, sampleRate: Double, maxFreq: Double): BiquadCoeffs {
        val gainDb = band.gainDb.coerceIn(-12f, 12f).toDouble()
        if (gainDb == 0.0) {
            return BiquadCoeffs(b0 = 1.0, b1 = 0.0, b2 = 0.0, a1 = 0.0, a2 = 0.0)
        }
        val freq = band.centerFreqHz.toDouble().coerceIn(20.0, maxFreq)
        val q = band.qFactor.toDouble().coerceIn(0.3, 10.0)
        val a = sqrt(10.0.pow(gainDb / 20.0))
        val omega = 2.0 * PI * freq / sampleRate
        val sinW = sin(omega)
        val cosW = cos(omega)
        val alpha = sinW / (2.0 * q)

        val b0 = 1.0 + alpha * a
        val b1 = -2.0 * cosW
        val b2 = 1.0 - alpha * a
        val a0 = 1.0 + alpha / a
        val a1 = -2.0 * cosW
        val a2 = 1.0 - alpha / a

        return BiquadCoeffs(
            b0 = b0 / a0,
            b1 = b1 / a0,
            b2 = b2 / a0,
            a1 = a1 / a0,
            a2 = a2 / a0
        )
    }

    companion object {
        const val SPECTRUM_BAND_COUNT = 24
        private const val ANALYSIS_WINDOW_SIZE = 256

        // Log-spaced center frequencies from 50 Hz to 10 kHz for musical spectrum bars
        val SPECTRUM_CENTER_FREQS_HZ: DoubleArray = DoubleArray(SPECTRUM_BAND_COUNT) { idx ->
            val minF = 50.0
            val maxF = 10_000.0
            minF * (maxF / minF).pow(idx.toDouble() / (SPECTRUM_BAND_COUNT - 1).toDouble())
        }

        /**
         * Pure Goertzel 24-band spectral magnitude estimator with Hann windowing.
         * Returns normalized magnitudes in [0f, 1f].
         */
        fun computeSpectrum24(window: DoubleArray, effectiveSampleRate: Int): FloatArray {
            val n = window.size
            if (n == 0 || effectiveSampleRate <= 0) return FloatArray(SPECTRUM_BAND_COUNT)
            val nyquist = effectiveSampleRate * 0.48
            val out = FloatArray(SPECTRUM_BAND_COUNT)

            for (b in 0 until SPECTRUM_BAND_COUNT) {
                val freq = SPECTRUM_CENTER_FREQS_HZ[b].coerceAtMost(nyquist)
                val omega = 2.0 * PI * freq / effectiveSampleRate.toDouble()
                val coeff = 2.0 * cos(omega)
                var s0 = 0.0
                var s1 = 0.0
                var s2 = 0.0
                for (i in 0 until n) {
                    val hann = 0.5 * (1.0 - cos(2.0 * PI * i / (n - 1)))
                    s0 = (window[i] * hann) + coeff * s1 - s2
                    s2 = s1
                    s1 = s0
                }
                val power = (s1 * s1 + s2 * s2 - coeff * s1 * s2).coerceAtLeast(0.0)
                val magnitude = sqrt(power) / (n * 0.25)
                // Logarithmic perceptual scaling
                val dbScaled = (ln(1.0 + magnitude * 14.0) / ln(15.0)).toFloat()
                out[b] = dbScaled.coerceIn(0f, 1f)
            }
            return out
        }
    }
}
