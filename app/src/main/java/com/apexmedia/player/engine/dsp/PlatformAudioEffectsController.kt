@file:Suppress("DEPRECATION") // Virtualizer remains functional on Android 8-14; guarded via runCatching on API 35+

package com.apexmedia.player.engine.dsp

import android.media.audiofx.BassBoost
import android.media.audiofx.Virtualizer
import androidx.media3.common.C
import com.apexmedia.player.core.model.DspConfig
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Safely manages platform Android AudioEffect instances (BassBoost, Virtualizer)
 * bound to ExoPlayer's audio session ID, gracefully no-oping on devices/environments
 * that do not support hardware audio effects.
 */
@Singleton
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
class PlatformAudioEffectsController @Inject constructor() {

    private var boundSessionId: Int = C.AUDIO_SESSION_ID_UNSET
    private var bassBoost: BassBoost? = null
    private var virtualizer: Virtualizer? = null
    private var latestConfig: DspConfig = DspConfig()

    @Synchronized
    fun attachToAudioSession(audioSessionId: Int) {
        if (audioSessionId == C.AUDIO_SESSION_ID_UNSET || audioSessionId <= 0) return
        if (boundSessionId == audioSessionId) {
            applyConfig(latestConfig)
            return
        }
        release()
        boundSessionId = audioSessionId
        bassBoost = runCatching { BassBoost(0, audioSessionId) }.getOrNull()
        virtualizer = runCatching { Virtualizer(0, audioSessionId) }.getOrNull()
        applyConfig(latestConfig)
    }

    @Synchronized
    fun applyConfig(config: DspConfig) {
        latestConfig = config
        val bassStrength = config.bassBoostStrength.coerceIn(0, 1000).toShort()
        val virtStrength = config.virtualizerStrength.coerceIn(0, 1000).toShort()

        runCatching {
            bassBoost?.let { fx ->
                fx.enabled = config.enabled && bassStrength > 0
                if (fx.strengthSupported) {
                    fx.setStrength(bassStrength)
                }
            }
        }

        runCatching {
            virtualizer?.let { fx ->
                fx.enabled = config.enabled && virtStrength > 0
                if (fx.strengthSupported) {
                    fx.setStrength(virtStrength)
                }
            }
        }
    }

    @Synchronized
    fun release() {
        runCatching { bassBoost?.release() }
        runCatching { virtualizer?.release() }
        bassBoost = null
        virtualizer = null
        boundSessionId = C.AUDIO_SESSION_ID_UNSET
    }
}
