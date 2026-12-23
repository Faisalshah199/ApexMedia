package com.apexmedia.player.engine.playback

import android.content.Context
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.mediacodec.MediaCodecInfo
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector
import com.apexmedia.player.core.model.DecoderMode
import com.apexmedia.player.engine.dsp.ApexDspAudioProcessor
import com.apexmedia.player.engine.dsp.AudioDelayProcessor

/**
 * Prioritizes software MediaCodec implementations (c2.android.*, OMX.google.*, softwareOnly)
 * when DecoderMode.SOFTWARE is selected, while keeping hardware codecs at the tail as safety net
 * so playback never hard-crashes on devices lacking a software codec for a given MIME type.
 */
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
class SoftwarePrioritizingMediaCodecSelector(
    private val delegate: MediaCodecSelector = MediaCodecSelector.DEFAULT
) : MediaCodecSelector {

    override fun getDecoderInfos(
        mimeType: String,
        requiresSecureDecoder: Boolean,
        requiresTunnelingDecoder: Boolean
    ): MutableList<MediaCodecInfo> {
        val all = delegate.getDecoderInfos(mimeType, requiresSecureDecoder, requiresTunnelingDecoder)
        return prioritizeSoftware(all).toMutableList()
    }

    companion object {
        fun isSoftwareCodecName(name: String): Boolean {
            val lower = name.lowercase()
            return lower.startsWith("c2.android.") ||
                lower.startsWith("omx.google.") ||
                lower.contains(".sw.") ||
                lower.contains("ffmpeg")
        }

        fun prioritizeSoftware(codecs: List<MediaCodecInfo>): List<MediaCodecInfo> {
            val (sw, hw) = codecs.partition { info ->
                info.softwareOnly || isSoftwareCodecName(info.name)
            }
            return sw + hw
        }
    }
}

/**
 * Custom Media3 RenderersFactory uniting:
 * - Hardware MediaCodec acceleration with automatic/manual software fallback
 * - Open-source native FFmpeg audio decoder (org.jellyfin.media3:media3-ffmpeg-decoder)
 * - Custom AudioProcessor chain: AudioDelayProcessor -> ApexDspAudioProcessor
 */
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
class ApexRenderersFactory(
    context: Context,
    val decoderMode: DecoderMode,
    private val audioDelayProcessor: AudioDelayProcessor,
    private val dspAudioProcessor: ApexDspAudioProcessor
) : DefaultRenderersFactory(context) {

    init {
        setEnableDecoderFallback(true)
        when (decoderMode) {
            DecoderMode.AUTO -> {
                setExtensionRendererMode(EXTENSION_RENDERER_MODE_ON)
                setMediaCodecSelector(MediaCodecSelector.DEFAULT)
            }
            DecoderMode.HARDWARE -> {
                setExtensionRendererMode(EXTENSION_RENDERER_MODE_OFF)
                setMediaCodecSelector(MediaCodecSelector.DEFAULT)
            }
            DecoderMode.SOFTWARE -> {
                // Prefer FFmpeg native software audio renderer + software-first video MediaCodec
                setExtensionRendererMode(EXTENSION_RENDERER_MODE_PREFER)
                setMediaCodecSelector(SoftwarePrioritizingMediaCodecSelector())
            }
        }
    }

    override fun buildAudioSink(
        context: Context,
        enableFloatOutput: Boolean,
        enableAudioTrackPlaybackParams: Boolean
    ): AudioSink {
        return DefaultAudioSink.Builder(context)
            .setEnableFloatOutput(false) // Keep 16-bit PCM for deterministic biquad DSP & delay pipeline
            .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
            .setAudioProcessors(arrayOf(audioDelayProcessor, dspAudioProcessor))
            .build()
    }
}
