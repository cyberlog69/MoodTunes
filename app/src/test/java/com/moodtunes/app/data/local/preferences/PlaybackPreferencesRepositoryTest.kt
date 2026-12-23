package com.moodtunes.app.data.local.preferences

import android.net.Uri
import com.moodtunes.app.domain.model.AudioFormat
import com.moodtunes.app.domain.model.Song
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PlaybackPreferencesRepositoryTest {

    private val repository = PlaybackPreferencesRepository(RuntimeEnvironment.getApplication())

    private fun song(id: Long, videoId: String) = Song(
        id = id,
        title = "Track $id",
        artist = "Artist",
        album = "Album",
        duration = 180_000,
        uri = Uri.parse("https://music.youtube.com/watch?v=$videoId"),
        albumArtUri = null,
        isStream = true,
        audioFormat = AudioFormat.STREAM,
        videoId = videoId
    )

    @Test
    fun `saved queue round trips with index position shuffle and repeat`() {
        repository.clearSavedPlaybackQueue()
        val songs = listOf(song(1, "aaaaaaaaaaa"), song(2, "bbbbbbbbbbb"), song(3, "ccccccccccc"))

        repository.savePlaybackQueue(
            songs = songs,
            index = 1,
            positionMs = 42_500L,
            shuffleEnabled = true,
            repeatMode = 2
        )
        val restored = repository.loadPlaybackQueue()

        assertNotNull(restored)
        restored!!.run {
            assertEquals(3, this.songs.size)
            assertEquals(listOf(1L, 2L, 3L), this.songs.map { it.id })
            assertEquals("bbbbbbbbbbb", this.songs[1].videoId)
            assertTrue(this.songs.all { it.isStream })
            assertEquals(1, index)
            assertEquals(42_500L, positionMs)
            assertTrue(shuffleEnabled)
            assertEquals(2, repeatMode)
        }
    }

    @Test
    fun `saving an empty queue clears the snapshot`() {
        repository.savePlaybackQueue(listOf(song(1, "aaaaaaaaaaa")), 0, 0L, false, 0)
        assertNotNull(repository.loadPlaybackQueue())

        repository.savePlaybackQueue(emptyList(), 0, 0L, false, 0)

        assertNull(repository.loadPlaybackQueue())
    }

    @Test
    fun `index is clamped to the saved queue`() {
        repository.savePlaybackQueue(listOf(song(1, "aaaaaaaaaaa"), song(2, "bbbbbbbbbbb")), 99, -10L, false, 0)

        val restored = repository.loadPlaybackQueue()

        assertNotNull(restored)
        assertEquals(1, restored!!.index)
        assertEquals(0L, restored.positionMs)
    }

    @Test
    fun `clear removes the snapshot`() {
        repository.savePlaybackQueue(listOf(song(1, "aaaaaaaaaaa")), 0, 0L, false, 0)
        repository.clearSavedPlaybackQueue()

        assertNull(repository.loadPlaybackQueue())
    }
}
