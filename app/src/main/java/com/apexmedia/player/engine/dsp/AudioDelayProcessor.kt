package com.apexmedia.player.engine.dsp

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.AudioProcessor.AudioFormat
import androidx.media3.common.audio.BaseAudioProcessor
import java.nio.ByteBuffer
import kotlin.math.abs
import kotlin.math.min

/**
 * Sample-accurate Media3 AudioProcessor implementing per-track audio sync delay/advance.
 *
 * - Positive delayMs (> 0): inserts exact zero-padded silence frames so audio is delayed relative to video.
 * - Negative delayMs (< 0): skips leading PCM frames so audio advances relative to video.
 * - Live adjustments mid-playback apply the delta smoothly without restarting ExoPlayer.
 */
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
class AudioDelayProcessor : BaseAudioProcessor() {

    @Volatile
    private var targetDelayMs: Long = 0L

    private var appliedDelayMs: Long = 0L
    private var pendingSilenceBytes: Int = 0
    private var pendingDropBytes: Int = 0
    private var sampleRate: Int = 48_000
    private var channelCount: Int = 2
    private var bytesPerFrame: Int = 4

    @Synchronized
    fun setDelayMs(delayMs: Long) {
        val clamped = delayMs.coerceIn(MIN_DELAY_MS, MAX_DELAY_MS)
        val deltaMs = clamped - appliedDelayMs
        targetDelayMs = clamped
        if (deltaMs > 0L) {
            pendingSilenceBytes += msToBytes(deltaMs)
        } else if (deltaMs < 0L) {
            pendingDropBytes += msToBytes(abs(deltaMs))
        }
        appliedDelayMs = clamped
    }

    fun getDelayMs(): Long = targetDelayMs

    override fun onConfigure(inputAudioFormat: AudioFormat): AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT) {
            throw AudioProcessor.UnhandledAudioFormatException(inputAudioFormat)
        }
        sampleRate = inputAudioFormat.sampleRate.coerceAtLeast(8_000)
        channelCount = inputAudioFormat.channelCount.coerceAtLeast(1)
        bytesPerFrame = channelCount * 2
        recomputePendingFromScratch()
        return inputAudioFormat
    }

    override fun onFlush() {
        recomputePendingFromScratch()
    }

    override fun onReset() {
        pendingSilenceBytes = 0
        pendingDropBytes = 0
    }

    @Synchronized
    private fun recomputePendingFromScratch() {
        appliedDelayMs = targetDelayMs
        if (targetDelayMs > 0L) {
            pendingSilenceBytes = msToBytes(targetDelayMs)
            pendingDropBytes = 0
        } else if (targetDelayMs < 0L) {
            pendingSilenceBytes = 0
            pendingDropBytes = msToBytes(abs(targetDelayMs))
        } else {
            pendingSilenceBytes = 0
            pendingDropBytes = 0
        }
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        if (!inputBuffer.hasRemaining()) return

        // Drop leading audio bytes when negative offset is pending
        if (pendingDropBytes > 0) {
            val toDrop = min(pendingDropBytes, inputBuffer.remaining())
            // Keep frame alignment
            val alignedDrop = (toDrop / bytesPerFrame) * bytesPerFrame
            if (alignedDrop > 0) {
                inputBuffer.position(inputBuffer.position() + alignedDrop)
                pendingDropBytes -= alignedDrop
            }
            if (!inputBuffer.hasRemaining()) return
        }

        val silenceChunk = if (pendingSilenceBytes > 0) {
            val chunk = min(pendingSilenceBytes, MAX_SILENCE_CHUNK_BYTES)
            val alignedChunk = (chunk / bytesPerFrame) * bytesPerFrame
            pendingSilenceBytes -= alignedChunk
            alignedChunk
        } else {
            0
        }

        val inputRemaining = inputBuffer.remaining()
        val out = replaceOutputBuffer(silenceChunk + inputRemaining)

        if (silenceChunk > 0) {
            for (i in 0 until silenceChunk) {
                out.put(0)
            }
        }
        out.put(inputBuffer)
        out.flip()
    }

    internal fun msToBytes(durationMs: Long): Int {
        val frames = (sampleRate.toLong() * durationMs) / 1000L
        return (frames * bytesPerFrame).coerceIn(0L, Int.MAX_VALUE.toLong()).toInt()
    }

    companion object {
        const val MIN_DELAY_MS = -5_000L
        const val MAX_DELAY_MS = 5_000L
        private const val MAX_SILENCE_CHUNK_BYTES = 65_536
    }
}
