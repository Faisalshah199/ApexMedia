package com.apexmedia.player.engine.dsp

import com.apexmedia.player.core.model.ReplayGainMode
import kotlin.math.pow

data class ReplayGainInfo(
    val trackGainDb: Float? = null,
    val albumGainDb: Float? = null,
    val trackPeak: Float? = null,
    val albumPeak: Float? = null
)

object ReplayGainEngine {

    private val DB_REGEX = Regex("""([+-]?\d+(?:\.\d+)?)\s*(?:dB)?""", RegexOption.IGNORE_CASE)

    fun parseTags(tags: Map<String, String>): ReplayGainInfo {
        val normalized = tags.entries.associate { (k, v) -> k.trim().uppercase() to v.trim() }
        return ReplayGainInfo(
            trackGainDb = parseDb(normalized["REPLAYGAIN_TRACK_GAIN"] ?: normalized["TXXX:REPLAYGAIN_TRACK_GAIN"]),
            albumGainDb = parseDb(normalized["REPLAYGAIN_ALBUM_GAIN"] ?: normalized["TXXX:REPLAYGAIN_ALBUM_GAIN"]),
            trackPeak = parsePeak(normalized["REPLAYGAIN_TRACK_PEAK"] ?: normalized["TXXX:REPLAYGAIN_TRACK_PEAK"]),
            albumPeak = parsePeak(normalized["REPLAYGAIN_ALBUM_PEAK"] ?: normalized["TXXX:REPLAYGAIN_ALBUM_PEAK"])
        )
    }

    fun parseDb(raw: String?): Float? {
        if (raw.isNullOrBlank()) return null
        val match = DB_REGEX.find(raw.trim()) ?: return null
        return match.groupValues[1].toFloatOrNull()?.coerceIn(-30f, 30f)
    }

    fun parsePeak(raw: String?): Float? {
        if (raw.isNullOrBlank()) return null
        return raw.trim().toFloatOrNull()?.takeIf { it > 0f && it <= 4.0f }
    }

    /**
     * Computes linear amplitude multiplier with anti-clipping peak limiter.
     */
    fun computeLinearGain(
        mode: ReplayGainMode,
        info: ReplayGainInfo?,
        preampDb: Float = 0f,
        preventClipping: Boolean = true
    ): Float {
        if (mode == ReplayGainMode.OFF || info == null) {
            return dbToLinear(preampDb.coerceIn(-15f, 15f))
        }
        val gainDb = when (mode) {
            ReplayGainMode.TRACK -> info.trackGainDb ?: info.albumGainDb ?: 0f
            ReplayGainMode.ALBUM -> info.albumGainDb ?: info.trackGainDb ?: 0f
            ReplayGainMode.OFF -> 0f
        }
        val peak = when (mode) {
            ReplayGainMode.TRACK -> info.trackPeak ?: info.albumPeak
            ReplayGainMode.ALBUM -> info.albumPeak ?: info.trackPeak
            ReplayGainMode.OFF -> null
        }

        val totalDb = (gainDb + preampDb).coerceIn(-30f, 24f)
        var linear = dbToLinear(totalDb)

        if (preventClipping && peak != null && peak > 0f && linear * peak > 1.0f) {
            linear = (1.0f / peak).coerceIn(0.01f, linear)
        }
        return linear
    }

    fun dbToLinear(db: Float): Float = 10.0.pow(db.toDouble() / 20.0).toFloat()
}
