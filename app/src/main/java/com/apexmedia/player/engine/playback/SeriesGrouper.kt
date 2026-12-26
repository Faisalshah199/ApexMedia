package com.apexmedia.player.engine.playback

import com.apexmedia.player.core.model.MediaItem
import com.apexmedia.player.core.model.SeriesGroup

data class ParsedEpisodeInfo(
    val seriesTitle: String,
    val season: Int,
    val episode: Int
)

/**
 * Pure-Kotlin regex grouper detecting TV series / anime / course episodes
 * (`S01E02`, `1x04`, `Ep 12`, `Episode 05`, `Part 2`) for Smart Series Grouping
 * and automatic "Up Next in 5s" binge-watching resolution.
 */
object SeriesGrouper {

    private val SXXEXX_REGEX = Regex("""(?i)(.*?)[._\-\s]*S(\d{1,2})\s*E(\d{1,3})\b""")
    private val NXNN_REGEX = Regex("""(?i)(.*?)[._\-\s]*(\d{1,2})x(\d{1,3})\b""")
    private val EPISODE_REGEX = Regex("""(?i)(.*?)[._\-\s]*(?:Episode|Ep|Part|Pt)[._\-\s#]*(\d{1,3})\b""")

    fun parseEpisode(item: MediaItem): ParsedEpisodeInfo? {
        val cleanName = item.title.ifBlank { item.displayName.substringBeforeLast('.') }
        SXXEXX_REGEX.find(cleanName)?.let { m ->
            val rawSeries = normalizeTitle(m.groupValues[1], item.folderName)
            val season = m.groupValues[2].toIntOrNull() ?: 1
            val ep = m.groupValues[3].toIntOrNull() ?: return@let
            return ParsedEpisodeInfo(seriesTitle = rawSeries, season = season, episode = ep)
        }
        NXNN_REGEX.find(cleanName)?.let { m ->
            val rawSeries = normalizeTitle(m.groupValues[1], item.folderName)
            val season = m.groupValues[2].toIntOrNull() ?: 1
            val ep = m.groupValues[3].toIntOrNull() ?: return@let
            return ParsedEpisodeInfo(seriesTitle = rawSeries, season = season, episode = ep)
        }
        EPISODE_REGEX.find(cleanName)?.let { m ->
            val rawSeries = normalizeTitle(m.groupValues[1], item.folderName)
            val ep = m.groupValues[2].toIntOrNull() ?: return@let
            return ParsedEpisodeInfo(seriesTitle = rawSeries, season = 1, episode = ep)
        }
        return null
    }

    fun groupVideosIntoSeries(videos: List<MediaItem>): List<SeriesGroup> {
        val grouped = LinkedHashMap<String, MutableList<Pair<MediaItem, ParsedEpisodeInfo>>>()

        for (video in videos) {
            val info = parseEpisode(video) ?: continue
            val key = info.seriesTitle.lowercase()
            grouped.getOrPut(key) { mutableListOf() }.add(video to info)
        }

        return grouped.values
            .filter { it.size >= 2 }
            .map { entries ->
                val sorted = entries.sortedWith(
                    compareBy<Pair<MediaItem, ParsedEpisodeInfo>> { it.second.season }
                        .thenBy { it.second.episode }
                        .thenBy { it.first.title.lowercase() }
                )
                val episodes = sorted.map { it.first }
                val watchedCount = episodes.count { it.isCompleted }
                val nextUp = episodes.firstOrNull { !it.isCompleted } ?: episodes.first()
                SeriesGroup(
                    seriesTitle = sorted.first().second.seriesTitle,
                    folderPath = episodes.first().folderPath,
                    episodes = episodes,
                    watchedCount = watchedCount,
                    nextUpEpisode = nextUp
                )
            }
            .sortedBy { it.seriesTitle.lowercase() }
    }

    /**
     * Resolves the next sequential episode for "Up Next in 5s" auto-play.
     */
    fun findNextEpisode(current: MediaItem, candidates: List<MediaItem>): MediaItem? {
        val currentInfo = parseEpisode(current)
        if (currentInfo != null) {
            val sameSeries = candidates
                .mapNotNull { item -> parseEpisode(item)?.let { item to it } }
                .filter { (_, info) -> info.seriesTitle.equals(currentInfo.seriesTitle, ignoreCase = true) }
                .sortedWith(compareBy<Pair<MediaItem, ParsedEpisodeInfo>> { it.second.season }.thenBy { it.second.episode })
            val idx = sameSeries.indexOfFirst { it.first.id == current.id }
            return if (idx >= 0 && idx + 1 < sameSeries.size) sameSeries[idx + 1].first else null
        }
        // Fallback for non-series videos: next video in the same folder alphabetically
        val sameFolder = candidates
            .filter { it.folderPath == current.folderPath }
            .sortedBy { it.title.lowercase() }
        val fIdx = sameFolder.indexOfFirst { it.id == current.id }
        return if (fIdx >= 0 && fIdx + 1 < sameFolder.size) sameFolder[fIdx + 1] else null
    }

    fun folderRuleKeyFor(item: MediaItem): String {
        val ep = parseEpisode(item)
        return when {
            ep != null -> "series:${ep.seriesTitle.lowercase()}"
            item.folderPath.isNotBlank() -> "folder:${item.folderPath}"
            else -> "item:${item.id}"
        }
    }

    private fun normalizeTitle(raw: String, folderFallback: String): String {
        val cleaned = raw
            .replace('.', ' ')
            .replace('_', ' ')
            .replace('-', ' ')
            .replace(Regex("""\s+"""), " ")
            .trim()
        return cleaned.ifBlank { folderFallback.ifBlank { "Series" } }
    }
}
