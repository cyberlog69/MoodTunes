package com.moodtunes.app.domain.model

import android.net.Uri
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Calendar

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ListeningStatsCalculatorTest {

    private fun song(
        id: Long,
        artist: String,
        durationMs: Long,
        playCount: Int,
        lastPlayedAt: Long = 0L
    ) = Song(
        id = id,
        title = "Track $id",
        artist = artist,
        album = "Album",
        duration = durationMs,
        uri = Uri.parse("content://test/$id"),
        albumArtUri = null,
        playCount = playCount,
        lastPlayedAt = lastPlayedAt
    )

    private fun timestamp(year: Int, month: Int, day: Int): Long =
        Calendar.getInstance().apply {
            set(year, month, day, 12, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

    @Test
    fun `empty history produces empty stats`() {
        val stats = ListeningStatsCalculator.compute(emptyList())

        assertFalse(stats.hasHistory)
        assertEquals(0, stats.totalPlays)
        assertNull(stats.topArtist)
        assertTrue(stats.topTracks.isEmpty())
    }

    @Test
    fun `unplayed songs are ignored`() {
        val stats = ListeningStatsCalculator.compute(
            listOf(song(1, "Someone", 180_000, playCount = 0, lastPlayedAt = 10_000))
        )

        assertFalse(stats.hasHistory)
    }

    @Test
    fun `totals top artist and top tracks are computed`() {
        val now = timestamp(2026, Calendar.JUNE, 15)
        val stats = ListeningStatsCalculator.compute(
            listOf(
                song(1, "Artist A", 200_000, playCount = 3, lastPlayedAt = timestamp(2026, Calendar.MARCH, 1)),
                song(2, "Artist A", 100_000, playCount = 1, lastPlayedAt = timestamp(2026, Calendar.MAY, 1)),
                song(3, "Artist B", 300_000, playCount = 2, lastPlayedAt = timestamp(2025, Calendar.DECEMBER, 1))
            ),
            now = now
        )

        assertTrue(stats.hasHistory)
        assertEquals(6, stats.totalPlays)
        assertEquals(3 * 200_000L + 100_000L + 2 * 300_000L, stats.totalListeningMs)
        assertEquals(3, stats.uniqueTracks)
        assertEquals(2, stats.uniqueArtists)
        assertEquals("Artist A", stats.topArtist)
        assertEquals(4, stats.topArtistPlays)
        assertEquals(2, stats.tracksPlayedThisYear)
        assertEquals(listOf(1L, 3L, 2L), stats.topTracks.map { it.id })
    }

    @Test
    fun `listening time formats hours and minutes`() {
        val stats = ListeningStats(
            totalPlays = 10,
            totalListeningMs = (2 * 60 + 5) * 60_000L
        )

        assertEquals("2h 5m", stats.formattedListeningTime)
        assertEquals("45m", stats.copy(totalListeningMs = 45 * 60_000L).formattedListeningTime)
    }
}
