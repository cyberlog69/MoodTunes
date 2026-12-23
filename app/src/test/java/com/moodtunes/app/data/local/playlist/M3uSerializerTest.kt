package com.moodtunes.app.data.local.playlist

import android.net.Uri
import com.moodtunes.app.domain.model.AudioFormat
import com.moodtunes.app.domain.model.Song
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class M3uSerializerTest {

    private fun song(videoId: String, title: String, artist: String, durationMs: Long) = Song(
        id = 1L,
        title = title,
        artist = artist,
        album = "YouTube Music",
        duration = durationMs,
        uri = Uri.parse("https://music.youtube.com/watch?v=$videoId"),
        albumArtUri = null,
        isStream = true,
        audioFormat = AudioFormat.STREAM,
        videoId = videoId
    )

    @Test
    fun `export writes header metadata and watch urls`() {
        val output = M3uSerializer.export(
            "Road Trip",
            listOf(
                song("dQw4w9WgXcQ", "Never Gonna Give You Up", "Rick Astley", 213_000),
                song("abcDEF12345", "Song Two", "", 180_500)
            )
        )

        assertTrue(output.startsWith("#EXTM3U"))
        assertTrue(output.contains("#PLAYLIST:Road Trip"))
        assertTrue(output.contains("#EXTINF:213,Rick Astley - Never Gonna Give You Up"))
        assertTrue(output.contains("https://music.youtube.com/watch?v=dQw4w9WgXcQ"))
        assertTrue(output.contains("#EXTINF:180,Song Two"))
        assertTrue(output.contains("https://music.youtube.com/watch?v=abcDEF12345"))
    }

    @Test
    fun `round trip preserves playlist name tracks and metadata`() {
        val original = listOf(
            song("dQw4w9WgXcQ", "Never Gonna Give You Up", "Rick Astley", 213_000),
            song("abcDEF12345", "Song Two", "Artist Two", 180_500)
        )
        val parsed = M3uSerializer.parse(M3uSerializer.export("Road Trip", original))

        assertEquals("Road Trip", parsed.playlistName)
        assertEquals(0, parsed.skippedEntries)
        assertEquals(2, parsed.songs.size)
        parsed.songs[0].run {
            assertEquals("dQw4w9WgXcQ", videoId)
            assertEquals("Never Gonna Give You Up", title)
            assertEquals("Rick Astley", artist)
            assertEquals(213_000L, duration)
            assertTrue(isStream)
            assertEquals(AudioFormat.STREAM, audioFormat)
        }
        assertEquals("Song Two", parsed.songs[1].title)
        assertEquals("Artist Two", parsed.songs[1].artist)
    }

    @Test
    fun `parse accepts watch youtu be and shorts urls`() {
        val playlist = """
            #EXTM3U
            #EXTINF:100,Artist A - Track A
            https://music.youtube.com/watch?v=aaaaaaaaaaa&list=RD
            #EXTINF:200,Artist B - Track B
            https://youtu.be/bbbbbbbbbbb
            #EXTINF:300,Track C
            https://www.youtube.com/shorts/ccccccccccc
        """.trimIndent()

        val parsed = M3uSerializer.parse(playlist)

        assertEquals(listOf("aaaaaaaaaaa", "bbbbbbbbbbb", "ccccccccccc"), parsed.songs.map { it.videoId })
        assertEquals("Artist B", parsed.songs[1].artist)
        assertEquals("Track B", parsed.songs[1].title)
        assertEquals("Unknown Artist", parsed.songs[2].artist)
        assertEquals("Track C", parsed.songs[2].title)
    }

    @Test
    fun `parse skips non youtube entries and counts them`() {
        val playlist = """
            #EXTM3U
            #EXTINF:10,Local File
            /storage/music/song.mp3
            #EXTINF:20,Stream
            https://example.com/audio.ogg
            #EXTINF:30,Real
            https://music.youtube.com/watch?v=aaaaaaaaaaa
        """.trimIndent()

        val parsed = M3uSerializer.parse(playlist)

        assertEquals(2, parsed.skippedEntries)
        assertEquals(1, parsed.songs.size)
        assertEquals("aaaaaaaaaaa", parsed.songs.single().videoId)
    }

    @Test
    fun `parse deduplicates video ids and handles a leading bom`() {
        val playlist = "\uFEFF#EXTM3U\nhttps://music.youtube.com/watch?v=aaaaaaaaaaa\nhttps://youtu.be/aaaaaaaaaaa\n"

        val parsed = M3uSerializer.parse(playlist)

        assertEquals(1, parsed.songs.size)
        assertEquals(0, parsed.skippedEntries)
    }

    @Test
    fun `entry without extinf falls back to the video id`() {
        val parsed = M3uSerializer.parse("#EXTM3U\nhttps://youtu.be/aaaaaaaaaaa\n")

        val track = parsed.songs.single()
        assertEquals("aaaaaaaaaaa", track.title)
        assertEquals("Unknown Artist", track.artist)
        assertEquals(0L, track.duration)
        assertNull(parsed.playlistName)
        assertFalse(parsed.songs.isEmpty())
    }

    @Test
    fun `utf8 playlist name and metadata survive export import`() {
        val original = listOf(song("aaaaaaaaaaa", "Chánd", "Björk", 200_000))
        val parsed = M3uSerializer.parse(M3uSerializer.export("Viaje ✨", original))

        assertEquals("Viaje ✨", parsed.playlistName)
        assertEquals("Chánd", parsed.songs.single().title)
        assertEquals("Björk", parsed.songs.single().artist)
    }
}
