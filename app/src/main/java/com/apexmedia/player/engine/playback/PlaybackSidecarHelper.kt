package com.apexmedia.player.engine.playback

import android.content.Context
import android.net.Uri
import androidx.media3.common.C
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Tracks
import com.apexmedia.player.core.common.DispatcherProvider
import com.apexmedia.player.core.diagnostics.AppDiagnosticsLog
import com.apexmedia.player.core.model.AudioTrackInfo
import com.apexmedia.player.core.model.MediaBookmark
import com.apexmedia.player.core.model.MediaChapter
import com.apexmedia.player.core.model.MediaItem
import com.apexmedia.player.core.model.MediaType
import com.apexmedia.player.core.model.SeriesSkipRule
import com.apexmedia.player.core.model.SubtitleEncoding
import com.apexmedia.player.core.model.SubtitleTrackInfo
import com.apexmedia.player.core.model.TrackPreferences
import com.apexmedia.player.data.repository.MediaLibraryRepository
import com.apexmedia.player.engine.lyrics.LyricsDocument
import com.apexmedia.player.engine.subtitle.ParsedSubtitles
import com.apexmedia.player.engine.subtitle.SubtitleParserEngine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import androidx.media3.common.MediaItem as Media3MediaItem

internal data class ParsedTracksSnapshot(
    val audioTracks: List<AudioTrackInfo>,
    val selectedAudioTrackId: String?,
    val embeddedSubtitles: List<SubtitleTrackInfo>,
    val videoFrameRate: Float,
    val videoCodecName: String,
    val videoBitrateKbps: Int,
    val audioCodecName: String,
    val audioChannelCount: Int,
    val audioSampleRateHz: Int
)

internal data class LoadedSidecarBundle(
    val prefs: TrackPreferences,
    val bookmarks: List<MediaBookmark>,
    val externalSubTracks: List<SubtitleTrackInfo>,
    val lyrics: LyricsDocument?,
    val chapters: List<MediaChapter>,
    val skipRule: SeriesSkipRule?,
    val upNextCandidate: MediaItem?,
    val isAudiobookMode: Boolean
)

/**
 * Extracted helper owning track metadata parsing, external/sidecar subtitle loading,
 * MP4/MKV chapters, lyrics, series up-next discovery, and Media3 item mapping so
 * [PlaybackController] stays modular and focused on playback transport & audio focus.
 */
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
internal class PlaybackSidecarHelper(
    private val context: Context,
    private val repository: MediaLibraryRepository,
    private val metadataExtractor: MediaMetadataExtractor,
    private val dispatchers: DispatcherProvider
) {

    fun parseTracks(tracks: Tracks, current: PlaybackSnapshot): ParsedTracksSnapshot {
        val audioList = ArrayList<AudioTrackInfo>()
        val embeddedSubs = ArrayList<SubtitleTrackInfo>()
        var detectedFrameRate = current.videoFrameRate
        var detectedVideoCodec = current.videoCodecName
        var detectedVideoBitrateKbps = current.videoBitrateKbps
        var detectedAudioCodec = current.audioCodecName
        var detectedAudioChannels = current.audioChannelCount
        var detectedAudioSampleRate = current.audioSampleRateHz
        val existingDelays = current.audioDelayByTrackMs

        tracks.groups.forEachIndexed { groupIdx, group ->
            for (trackIdx in 0 until group.length) {
                val format = group.getTrackFormat(trackIdx)
                val selected = group.isTrackSelected(trackIdx)
                when (group.type) {
                    C.TRACK_TYPE_VIDEO -> {
                        if (selected || detectedVideoCodec.isEmpty()) {
                            if (format.frameRate > 0f) detectedFrameRate = format.frameRate
                            val mime = format.sampleMimeType?.substringAfter('/')?.uppercase().orEmpty()
                            detectedVideoCodec = format.codecs?.takeIf { it.isNotBlank() }?.let { "$mime ($it)" } ?: mime
                            if (format.bitrate > 0) detectedVideoBitrateKbps = format.bitrate / 1000
                        }
                    }

                    C.TRACK_TYPE_AUDIO -> {
                        val id = format.id ?: "audio_${groupIdx}_$trackIdx"
                        val lang = format.language?.uppercase() ?: "UND"
                        val label = format.label ?: "$lang (${format.channelCount}ch ${format.sampleMimeType?.substringAfter('/') ?: ""})"
                        if (selected || detectedAudioCodec.isEmpty()) {
                            detectedAudioCodec = format.sampleMimeType?.substringAfter('/')?.uppercase() ?: "AUDIO"
                            if (format.channelCount > 0) detectedAudioChannels = format.channelCount
                            if (format.sampleRate > 0) detectedAudioSampleRate = format.sampleRate
                        }
                        audioList.add(
                            AudioTrackInfo(
                                id = id,
                                groupIndex = groupIdx,
                                trackIndex = trackIdx,
                                label = label.trim(),
                                language = lang,
                                codec = format.sampleMimeType ?: "audio",
                                channelCount = format.channelCount.coerceAtLeast(1),
                                sampleRate = format.sampleRate.coerceAtLeast(0),
                                isSelected = selected,
                                delayMs = existingDelays[id] ?: 0L
                            )
                        )
                    }

                    C.TRACK_TYPE_TEXT -> {
                        val id = format.id ?: "sub_${groupIdx}_$trackIdx"
                        val lang = format.language?.uppercase() ?: "UND"
                        val label = format.label ?: "Embedded $lang #${embeddedSubs.size + 1}"
                        embeddedSubs.add(
                            SubtitleTrackInfo(
                                id = id,
                                groupIndex = groupIdx,
                                trackIndex = trackIdx,
                                label = label,
                                language = lang,
                                format = format.sampleMimeType?.substringAfter('/') ?: "text",
                                isExternal = false,
                                isSelected = selected && current.externalSubtitles == null
                            )
                        )
                    }
                }
            }
        }

        val selectedAudio = audioList.firstOrNull { it.isSelected }?.id ?: audioList.firstOrNull()?.id
        return ParsedTracksSnapshot(
            audioTracks = audioList,
            selectedAudioTrackId = selectedAudio,
            embeddedSubtitles = embeddedSubs,
            videoFrameRate = detectedFrameRate,
            videoCodecName = detectedVideoCodec,
            videoBitrateKbps = detectedVideoBitrateKbps,
            audioCodecName = detectedAudioCodec,
            audioChannelCount = detectedAudioChannels,
            audioSampleRateHz = detectedAudioSampleRate
        )
    }

    suspend fun loadSidecarsFor(
        item: MediaItem,
        queue: List<MediaItem>,
        currentIndex: Int,
        audiobookAutoModeSetting: Boolean
    ): LoadedSidecarBundle {
        val prefs = repository.getTrackPreferences(item.id)
        val bookmarks = repository.getBookmarksForMedia(item.id)
        val adjacentSubs = repository.findAdjacentSubtitles(item)
        val externalTracks = adjacentSubs.map { (name, uri) ->
            SubtitleTrackInfo(
                id = "ext_${uri.toString().hashCode()}",
                groupIndex = -1,
                trackIndex = -1,
                label = name,
                language = "EXT",
                format = name.substringAfterLast('.', "SRT").uppercase(),
                isExternal = true,
                externalUri = uri.toString(),
                isSelected = false
            )
        }
        val lyricsDoc = if (item.mediaType == MediaType.AUDIO) {
            metadataExtractor.loadLyricsForMedia(item)
        } else null

        val chapters = withContext(dispatchers.io) {
            try {
                ChapterParserEngine.parseFromUri(context, item.uri, item.durationMs)
            } catch (err: Throwable) {
                AppDiagnosticsLog.record("Chapters", "Chapter parse failed for ${item.displayName}", err)
                emptyList()
            }
        }
        val skipRule = if (item.mediaType == MediaType.VIDEO) {
            repository.getSeriesSkipRule(SeriesGrouper.folderRuleKeyFor(item))
        } else null

        val upNext = if (item.mediaType == MediaType.VIDEO) {
            queue.getOrNull(currentIndex + 1) ?: try {
                val allVideos = repository.observeVideos(includeHidden = false).first()
                SeriesGrouper.findNextEpisode(item, allVideos)
            } catch (err: Throwable) {
                AppDiagnosticsLog.record("SeriesUpNext", "Failed discovering next episode", err)
                null
            }
        } else null

        val autoAudiobook = audiobookAutoModeSetting && QueueMath.isAudiobookCandidate(item)

        return LoadedSidecarBundle(
            prefs = prefs,
            bookmarks = bookmarks,
            externalSubTracks = externalTracks,
            lyrics = lyricsDoc,
            chapters = chapters,
            skipRule = skipRule,
            upNextCandidate = upNext,
            isAudiobookMode = autoAudiobook
        )
    }

    suspend fun parseExternalSubtitle(
        uri: Uri,
        label: String,
        encoding: SubtitleEncoding
    ): Pair<SubtitleTrackInfo, ParsedSubtitles>? = withContext(dispatchers.io) {
        val bytes = try {
            context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
        } catch (err: Throwable) {
            AppDiagnosticsLog.record("Subtitles", "Failed reading external subtitle $label", err)
            null
        } ?: return@withContext null

        val parsed = SubtitleParserEngine.parse(bytes, filename = label, encoding = encoding)
        val extId = "ext_${uri.toString().hashCode()}"
        val extTrack = SubtitleTrackInfo(
            id = extId,
            groupIndex = -1,
            trackIndex = -1,
            label = label,
            language = parsed.detectedCharset,
            format = parsed.format.name,
            isExternal = true,
            externalUri = uri.toString(),
            isSelected = true
        )
        extTrack to parsed
    }

    fun toMedia3Item(item: MediaItem): Media3MediaItem {
        val artwork = item.artworkUri?.let {
            try {
                Uri.parse(it)
            } catch (_: Throwable) {
                null
            }
        }
        val metadata = MediaMetadata.Builder()
            .setTitle(item.title)
            .setArtist(item.artist)
            .setAlbumTitle(item.album)
            .setGenre(item.genre)
            .setTrackNumber(item.trackNumber.takeIf { it > 0 })
            .setRecordingYear(item.year.takeIf { it > 0 })
            .setArtworkUri(artwork)
            .setIsBrowsable(false)
            .setIsPlayable(true)
            .build()

        return Media3MediaItem.Builder()
            .setMediaId(item.id)
            .setUri(Uri.parse(item.uri))
            .setMimeType(item.mimeType.takeIf { it.isNotBlank() })
            .setMediaMetadata(metadata)
            .build()
    }
}
