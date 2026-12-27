package com.thingsplayer.app.data.source

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.thingsplayer.app.data.dao.LyricsDao
import com.thingsplayer.app.data.model.LyricsEntity
import com.thingsplayer.app.data.model.Song
import com.thingsplayer.app.data.network.RetrofitClient

class LyricsSource(private val lyricsDao: LyricsDao) {

    suspend fun getCached(songId: Long): LyricsEntity? = withContext(Dispatchers.IO) {
        lyricsDao.getLyrics(songId)
    }

    suspend fun fetchFromNetwork(song: Song): LyricsEntity? = withContext(Dispatchers.IO) {
        try {
            var rawDuration = song.duration
            if (rawDuration <= 0 && song.path.isNotEmpty()) {
                val mmr = android.media.MediaMetadataRetriever()
                try {
                    mmr.setDataSource(song.path)
                    val durStr = mmr.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_DURATION)
                    if (durStr != null) rawDuration = durStr.toLong()
                } catch (e: Exception) {
                    // Ignore
                } finally {
                    try { mmr.release() } catch (e: Exception) {}
                }
            }

            val durationSeconds = (rawDuration / 1000).toInt()
            val validDuration = if (durationSeconds > 0) durationSeconds else null

            val response = RetrofitClient.api.getLyrics(
                artistName = song.artist,
                trackName = song.title,
                albumName = song.albumName,
                duration = validDuration
            )

            if (response.isSuccessful && response.body() != null) {
                val body = response.body()!!
                val entity = LyricsEntity(
                    songId = song.id,
                    plainLyrics = body.plainLyrics,
                    syncedLyrics = body.syncedLyrics
                )
                lyricsDao.saveLyrics(entity)
                return@withContext entity
            } else {
                return@withContext null
            }
        } catch (e: Exception) {
            e.printStackTrace()
            return@withContext null
        }
    }
}