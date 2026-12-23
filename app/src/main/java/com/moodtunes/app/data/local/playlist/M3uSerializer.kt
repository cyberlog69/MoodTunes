package com.moodtunes.app.data.local.playlist

import android.net.Uri
import com.moodtunes.app.domain.model.AudioFormat
import com.moodtunes.app.domain.model.Song

data class M3uParseResult(
    val playlistName: String? = null,
    val songs: List<Song> = emptyList(),
    val skippedEntries: Int = 0
)

/**
 * Minimal M3U/M3U8 serializer focused on YouTube Music streams.
 *
 * Export writes a standard `#EXTM3U` playlist with `#EXTINF` metadata and a
 * `music.youtube.com/watch?v=` URL per track. Import accepts any YouTube or
 * YouTube Music URL form (`watch?v=`, `youtu.be/`, `/shorts/`) and rebuilds
 * streaming [Song] objects without needing a network lookup. Non-YouTube
 * entries are counted and skipped because YouTube Music is the only source.
 */
object M3uSerializer {

    private val watchRegex = Regex("""[?&]v=([A-Za-z0-9_-]{11})""")
    private val shortRegex = Regex("""(?:youtu\.be/|/shorts/|/live/)([A-Za-z0-9_-]{11})""")

    fun export(playlistName: String, songs: List<Song>): String = buildString {
        appendLine("#EXTM3U")
        if (playlistName.isNotBlank()) {
            appendLine("#PLAYLIST:${playlistName.replace('\n', ' ').trim()}")
        }
        songs.forEach { song ->
            val seconds = (song.duration / 1000).coerceAtLeast(0)
            val artist = song.artist.replace('\n', ' ').trim()
            val title = song.title.replace('\n', ' ').trim()
            val display = if (artist.isNotBlank() && artist != "Unknown Artist") {
                "$artist - $title"
            } else {
                title
            }
            appendLine("#EXTINF:$seconds,$display")
            appendLine(songUrl(song))
        }
    }.trimEnd() + "\n"

    fun parse(text: String): M3uParseResult {
        var playlistName: String? = null
        var pendingDurationSeconds: Long = 0L
        var pendingDisplay: String? = null
        var skipped = 0
        val songs = mutableListOf<Song>()
        val seenVideoIds = mutableSetOf<String>()

        text.removePrefix("\uFEFF").lineSequence().forEach { rawLine ->
            val line = rawLine.trim()
            if (line.isEmpty()) return@forEach
            when {
                line.startsWith("#EXTINF:", ignoreCase = true) -> {
                    val payload = line.substringAfter(':').trim()
                    val commaIndex = payload.indexOf(',')
                    val durationPart = if (commaIndex >= 0) payload.substring(0, commaIndex) else payload
                    pendingDurationSeconds = durationPart.trim().toDoubleOrNull()?.toLong()?.coerceAtLeast(0L) ?: 0L
                    pendingDisplay = if (commaIndex >= 0) payload.substring(commaIndex + 1).trim().takeIf { it.isNotEmpty() } else null
                }
                line.startsWith("#PLAYLIST:", ignoreCase = true) -> {
                    playlistName = line.substringAfter(':').trim().takeIf { it.isNotEmpty() }
                }
                line.startsWith("#") -> Unit
                else -> {
                    val videoId = extractVideoId(line)
                    val durationSeconds = pendingDurationSeconds
                    val display = pendingDisplay
                    pendingDurationSeconds = 0L
                    pendingDisplay = null
                    if (videoId == null) {
                        skipped++
                        return@forEach
                    }
                    if (!seenVideoIds.add(videoId)) return@forEach
                    songs += buildSong(videoId, display, durationSeconds)
                }
            }
        }

        return M3uParseResult(
            playlistName = playlistName,
            songs = songs,
            skippedEntries = skipped
        )
    }

    internal fun extractVideoId(line: String): String? {
        watchRegex.find(line)?.groupValues?.getOrNull(1)?.let { return it }
        shortRegex.find(line)?.groupValues?.getOrNull(1)?.let { return it }
        return null
    }

    private fun songUrl(song: Song): String {
        val videoId = song.videoId?.takeIf { it.isNotBlank() }
        return if (videoId != null) "https://music.youtube.com/watch?v=$videoId" else song.uri.toString()
    }

    private fun buildSong(videoId: String, display: String?, durationSeconds: Long): Song {
        val (artist, title) = parseDisplay(display)
        val stableId = ((videoId.hashCode().toLong() and 0xFFFFFFFFL).coerceAtLeast(1L)) or (1L shl 60)
        return Song(
            id = stableId,
            title = title ?: videoId,
            artist = artist ?: "Unknown Artist",
            album = "YouTube Music",
            duration = durationSeconds * 1000L,
            uri = Uri.parse("https://music.youtube.com/watch?v=$videoId"),
            albumArtUri = null,
            genre = "YouTube Music",
            isStream = true,
            audioFormat = AudioFormat.STREAM,
            videoId = videoId
        )
    }

    private fun parseDisplay(display: String?): Pair<String?, String?> {
        val trimmed = display?.trim().orEmpty()
        if (trimmed.isEmpty()) return null to null
        val separator = trimmed.indexOf(" - ")
        return if (separator > 0) {
            val artist = trimmed.substring(0, separator).trim().takeIf { it.isNotEmpty() }
            val title = trimmed.substring(separator + 3).trim().takeIf { it.isNotEmpty() }
            artist to title
        } else {
            null to trimmed
        }
    }
}
