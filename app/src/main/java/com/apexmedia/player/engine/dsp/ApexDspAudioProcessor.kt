package com.apexmedia.player.engine.dsp

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.AudioProcessor.AudioFormat
import androidx.media3.common.audio.BaseAudioProcessor
import com.apexmedia.player.core.model.DspConfig
import com.apexmedia.player.core.model.EqBand
import java.nio.ByteBuffer
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tanh

/**
 * Real-time Media3 AudioProcessor providing a 10-band biquad Parametric/Graphic EQ,
 * preamp, ReplayGain scaling, stereo balance, smooth crossfade envelope, and soft peak limiter.
 *
 * Uses RBJ Audio EQ Cookbook peaking biquad filters (Direct Form II Transposed) so DSP behavior
 * is consistent across all Android OEMs and deterministically verifiable on PCM buffers.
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
    private var targetCrossfadeGain: Float = 1.0f

    private var currentCrossfadeGain: Float = 1.0f

    @Volatile
    private var coeffs: Array<BiquadCoeffs> = emptyArray()

    private var channelStates: Array<Array<BiquadState>> = emptyArray()
    private var configuredSampleRate: Int = 48_000
    private var configuredChannelCount: Int = 2

    @Synchronized
    fun updateConfig(newConfig: DspConfig) {
        config = newConfig
        rebuildCoefficients(configuredSampleRate)
    }

    fun getConfig(): DspConfig = config

    fun setReplayGainLinear(linearGain: Float) {
        replayGainLinear = linearGain.coerceIn(0.05f, 4.0f)
    }

    fun setCrossfadeGain(gain: Float) {
        targetCrossfadeGain = gain.coerceIn(0.0f, 1.0f)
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
    }

    override fun onReset() {
        channelStates = emptyArray()
        currentCrossfadeGain = 1.0f
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining == 0) return

        val outputBuffer = replaceOutputBuffer(remaining)
        val activeConfig = config
        val activeCoeffs = coeffs
        val chCount = configuredChannelCount.coerceAtLeast(1)

        val isBypassed = !activeConfig.enabled &&
            replayGainLinear == 1.0f &&
            targetCrossfadeGain == 1.0f &&
            currentCrossfadeGain == 1.0f &&
            activeConfig.stereoBalance == 0f &&
            activeConfig.preampDb == 0f

        if (isBypassed) {
            outputBuffer.put(inputBuffer)
            outputBuffer.flip()
            return
        }

        if (channelStates.size != chCount || (chCount > 0 && channelStates[0].size != activeCoeffs.size)) {
            allocateStates(chCount)
        }

        val preampLinear = ReplayGainEngine.dbToLinear(activeConfig.preampDb.coerceIn(-12f, 12f))
        val masterGain = preampLinear * replayGainLinear
        val balance = activeConfig.stereoBalance.coerceIn(-1f, 1f)
        val leftBalGain = if (balance > 0f) 1.0f - balance else 1.0f
        val rightBalGain = if (balance < 0f) 1.0f + balance else 1.0f

        val frames = remaining / (2 * chCount)
        val rampStep = if (frames > 0) (targetCrossfadeGain - currentCrossfadeGain) / frames else 0f

        for (f in 0 until frames) {
            val envGain = (currentCrossfadeGain + rampStep * f).coerceIn(0f, 1f)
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

                // Soft limiter above 0.95 full-scale to prevent harsh digital clipping
                val limited = if (sample > 0.95 || sample < -0.95) {
                    tanh(sample)
                } else {
                    sample
                }

                val outShort = (limited * 32767.0).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
                outputBuffer.putShort(outShort)
            }
        }

        // Copy any trailing partial-frame bytes untouched if present
        while (inputBuffer.hasRemaining()) {
            outputBuffer.put(inputBuffer.get())
        }
        currentCrossfadeGain = targetCrossfadeGain
        outputBuffer.flip()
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
        val masterGain = preampLinear * replayGainLinear * targetCrossfadeGain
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
                val limited = if (sample > 0.95 || sample < -0.95) tanh(sample) else sample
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
}
