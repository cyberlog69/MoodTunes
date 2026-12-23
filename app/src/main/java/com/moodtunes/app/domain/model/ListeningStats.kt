package com.moodtunes.app.domain.model

import java.util.Calendar

/** All-time listening totals derived from the local play history. */
data class ListeningStats(
    val totalPlays: Int = 0,
    val totalListeningMs: Long = 0L,
    val uniqueTracks: Int = 0,
    val uniqueArtists: Int = 0,
    val topArtist: String? = null,
    val topArtistPlays: Int = 0,
    val tracksPlayedThisYear: Int = 0,
    val topTracks: List<Song> = emptyList()
) {
    val hasHistory: Boolean get() = totalPlays > 0

    /** Listening time rendered as "Xh Ym" or "Ym". */
    val formattedListeningTime: String
        get() {
            val totalMinutes = totalListeningMs / 60_000
            val hours = totalMinutes / 60
            val minutes = totalMinutes % 60
            return if (hours > 0) "${hours}h ${minutes}m" else "${minutes}m"
        }
}

object ListeningStatsCalculator {

    fun compute(songs: List<Song>, now: Long = System.currentTimeMillis()): ListeningStats {
        val played = songs.filter { it.playCount > 0 }
        if (played.isEmpty()) return ListeningStats()

        val startOfYear = Calendar.getInstance().apply {
            timeInMillis = now
            set(Calendar.DAY_OF_YEAR, 1)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        val artistPlays = played
            .groupBy { it.artist.ifBlank { "Unknown Artist" } }
            .mapValues { (_, tracks) -> tracks.sumOf { it.playCount } }
        val topArtist = artistPlays.maxByOrNull { it.value }

        return ListeningStats(
            totalPlays = played.sumOf { it.playCount },
            totalListeningMs = played.sumOf { it.playCount.toLong() * it.duration.coerceAtLeast(0L) },
            uniqueTracks = played.size,
            uniqueArtists = artistPlays.size,
            topArtist = topArtist?.key,
            topArtistPlays = topArtist?.value ?: 0,
            tracksPlayedThisYear = played.count { it.lastPlayedAt >= startOfYear },
            topTracks = played
                .sortedWith(compareByDescending<Song> { it.playCount }.thenByDescending { it.lastPlayedAt })
                .take(25)
        )
    }
}
