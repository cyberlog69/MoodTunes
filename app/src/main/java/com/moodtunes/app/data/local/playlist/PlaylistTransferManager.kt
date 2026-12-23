package com.moodtunes.app.data.local.playlist

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.moodtunes.app.domain.repository.IPlaylistRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

data class M3uImportResult(
    val playlistId: Long? = null,
    val playlistName: String? = null,
    val importedTracks: Int = 0,
    val skippedEntries: Int = 0
) {
    val succeeded: Boolean get() = playlistId != null && importedTracks > 0
}

/** Exports and imports user playlists as M3U files through the Storage Access Framework. */
@Singleton
class PlaylistTransferManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val playlistRepository: IPlaylistRepository
) {

    suspend fun exportPlaylistM3u(playlistId: Long, uri: Uri): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val playlist = playlistRepository.getPlaylist(playlistId).first() ?: return@runCatching false
            if (playlist.songs.isEmpty()) return@runCatching false
            val content = M3uSerializer.export(playlist.name, playlist.songs)
            context.contentResolver.openOutputStream(uri, "w")?.use { out ->
                out.write(content.toByteArray(Charsets.UTF_8))
            } ?: return@runCatching false
            true
        }.getOrDefault(false)
    }

    suspend fun importM3u(uri: Uri): M3uImportResult = withContext(Dispatchers.IO) {
        runCatching {
            val text = context.contentResolver.openInputStream(uri)?.use { input ->
                input.readBytes().toString(Charsets.UTF_8)
            } ?: return@runCatching M3uImportResult()

            val parsed = M3uSerializer.parse(text)
            if (parsed.songs.isEmpty()) {
                return@runCatching M3uImportResult(skippedEntries = parsed.skippedEntries)
            }

            val name = parsed.playlistName
                ?: displayName(uri)?.substringBeforeLast('.')?.takeIf { it.isNotBlank() }
                ?: "Imported Playlist"

            val playlistId = playlistRepository.createPlaylist(name)
            playlistRepository.replacePlaylistSongs(playlistId, parsed.songs)
            M3uImportResult(
                playlistId = playlistId,
                playlistName = name,
                importedTracks = parsed.songs.size,
                skippedEntries = parsed.skippedEntries
            )
        }.getOrDefault(M3uImportResult())
    }

    private fun displayName(uri: Uri): String? = runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
    }.getOrNull()
}
