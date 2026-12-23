package com.apexmedia.player.engine.dsp

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Equal-power crossfade and sleep-timer fade envelope calculator.
 * Automatically disables crossfade when gapless album continuity or AB-looping is active.
 */
object CrossfadeController {

    private const val SLEEP_FADE_WINDOW_MS = 10_000L

    fun computeEnvelopeGain(
        positionMs: Long,
        durationMs: Long,
        crossfadeSeconds: Int,
        isGaplessConsecutiveAlbumTrack: Boolean,
        isAbLoopActive: Boolean,
        sleepTimerRemainingMs: Long? = null
    ): Float {
        var gain = 1.0f

        if (crossfadeSeconds > 0 && durationMs > 0L && !isGaplessConsecutiveAlbumTrack && !isAbLoopActive) {
            val fadeMs = (crossfadeSeconds * 1000L).coerceAtMost(durationMs / 3L)
            if (fadeMs > 0L) {
                if (positionMs in 0L until fadeMs) {
                    val progress = positionMs.toDouble() / fadeMs.toDouble()
                    gain *= sin(progress * (PI / 2.0)).toFloat().coerceIn(0.05f, 1.0f)
                } else if (positionMs > durationMs - fadeMs && positionMs <= durationMs) {
                    val remaining = (durationMs - positionMs).coerceAtLeast(0L)
                    val progress = remaining.toDouble() / fadeMs.toDouble()
                    gain *= cos((1.0 - progress) * (PI / 2.0)).toFloat().coerceIn(0.05f, 1.0f)
                }
            }
        }

        if (sleepTimerRemainingMs != null && sleepTimerRemainingMs in 0L..SLEEP_FADE_WINDOW_MS) {
            val sleepFactor = (sleepTimerRemainingMs.toFloat() / SLEEP_FADE_WINDOW_MS.toFloat())
                .coerceIn(0.0f, 1.0f)
            gain *= sleepFactor
        }

        return gain.coerceIn(0.0f, 1.0f)
    }
}
