package com.thingsplayer.app.data.repository

import android.content.Context
import kotlinx.coroutines.flow.Flow
import com.thingsplayer.app.data.dao.LyricsDao
import com.thingsplayer.app.data.dao.SongDao
import com.thingsplayer.app.data.model.Album
import com.thingsplayer.app.data.model.LyricsEntity
import com.thingsplayer.app.data.model.PlayHistory
import com.thingsplayer.app.data.model.Song
import com.thingsplayer.app.data.source.LocalLibrarySource
import com.thingsplayer.app.data.source.LyricsSource
import com.thingsplayer.app.data.source.SystemAudioSource
import com.thingsplayer.app.data.model.FolderItem


class MusicRepository(
    private val context: Context,
    private val songDao: SongDao,
    private val lyricsDao: LyricsDao
) {
    private val systemSource = SystemAudioSource(context)
    private val localSource = LocalLibrarySource(songDao)
    private val lyricsSource = LyricsSource(lyricsDao)

    fun getAllSongs(): Flow<List<Song>> = localSource.getAllSongs()

    suspend fun importSongsFromFolders(folderPaths: List<String>) {
        val songs = systemSource.scanAndFetchSongs(folderPaths)
        localSource.refreshLibrary(songs)
    }

    fun getAlbums(): Flow<List<Album>> = localSource.getAlbumsStream()

    fun getQuickPlaySongs(): Flow<List<Song>> = localSource.getRecentSongs()

    fun getRecentlyPlayedSongs(limit: Int = 20): Flow<List<Song>> = localSource.getRecentlyPlayedSongs(limit)

    fun getTotalListeningHours(): Flow<Float> = localSource.getListeningHours()

    fun getTopGenre(): Flow<String> = localSource.getTopGenreDescription()

    suspend fun recordPlay(song: Song) {
        try {
            if (localSource.getSongById(song.id) == null) {
                localSource.insertSongs(listOf(song))
            }
            val history = PlayHistory(
                songId = song.id,
                artistName = song.artist,
                playDuration = song.duration,
                timestamp = System.currentTimeMillis()
            )
            localSource.logPlay(history)
        } catch (e: Exception) {
            android.util.Log.e("MusicRepository", "Failed to record play history for song ID ${song.id}: ${e.message}")
        }
    }

    // Individual Song Operations

    fun getSongsByAlbum(albumId: Long): Flow<List<Song>> = localSource.getSongsByAlbum(albumId)
    suspend fun updateSong(song: Song) = localSource.updateSong(song)
    suspend fun getSongById(id: Long): Song? {
        return localSource.getSongById(id) ?: systemSource.fetchSingleSongFromSystem(id)
    }

    fun getSongsByAlbumName(name: String): Flow<List<Song>> = localSource.getSongsByAlbumName(name)

    suspend fun updateSongIdAndMetadata(oldId: Long, finalId: Long, updatedSong: Song) {
        val timestamp = System.currentTimeMillis()
        val rawUri = updatedSong.songArtUri?.split("?")?.get(0)
            ?: "content://media/external/audio/media/$finalId/albumart"
        val finalSong = updatedSong.copy(
            id = finalId,
            songArtUri = "$rawUri?t=$timestamp"
        )
        localSource.replaceSongEntry(oldId, finalSong)
    }

    suspend fun getCachedLyrics(songId: Long): LyricsEntity? = lyricsSource.getCached(songId)

    suspend fun fetchLyrics(song: Song): LyricsEntity? = lyricsSource.fetchFromNetwork(song)

    suspend fun scanAudioFolders(): List<FolderItem> {
        return systemSource.scanAudioFolders()
    }
}