package com.thingsplayer.app.data.source

import android.content.Context
import android.provider.MediaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.thingsplayer.app.data.model.FolderItem
import com.thingsplayer.app.data.model.Song
import java.io.File

class SystemAudioSource(private val context: Context) {

    suspend fun scanAndFetchSongs(folderPaths: List<String>): List<Song> = withContext(Dispatchers.IO) {
        val authorizedPaths = folderPaths.map { it.trimEnd('/') }
        val genreMap = fetchGenreMap()
        val songsFound = mutableListOf<Song>()

        val projection = arrayOf(
            MediaStore.Audio.Media._ID, MediaStore.Audio.Media.DATA, MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST, MediaStore.Audio.Media.ALBUM, MediaStore.Audio.Media.ALBUM_ID,
            MediaStore.Audio.Media.DURATION, MediaStore.Audio.Media.DATE_ADDED, MediaStore.Audio.Media.YEAR,
            MediaStore.Audio.Media.TRACK, MediaStore.Audio.Media.DATE_MODIFIED
        )

        try {
            context.contentResolver.query(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, projection, null, null, null)?.use { c ->
                val idCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
                val pathCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media.DATA)
                val titleCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
                val artistCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
                val albumCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
                val albumIdCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM_ID)
                val durCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
                val dateCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media.DATE_ADDED)
                val yearCol = c.getColumnIndex(MediaStore.Audio.Media.YEAR)
                val trackCol = c.getColumnIndex(MediaStore.Audio.Media.TRACK)
                val dateModCol = c.getColumnIndex(MediaStore.Audio.Media.DATE_MODIFIED)

                val audioExtensions = setOf("mp3", "m4a", "flac", "wav", "opus", "ogg", "aac")

                while (c.moveToNext()) {
                    val path = c.getString(pathCol) ?: continue
                    val duration = c.getLong(durCol)
                    val isInside = authorizedPaths.any { path.startsWith(it) }
                    val isAudio = path.substringAfterLast('.', "").lowercase() in audioExtensions

                    if (isInside && isAudio && duration >= 0) {
                        val id = c.getLong(idCol)
                        songsFound.add(
                            Song(
                                id = id,
                                title = c.getString(titleCol) ?: File(path).nameWithoutExtension,
                                artist = c.getString(artistCol).let { if (it == "<unknown>") "Unknown Artist" else it } ?: "Unknown Artist",
                                albumName = c.getString(albumCol) ?: "Unknown Album",
                                albumId = c.getLong(albumIdCol),
                                duration = duration,
                                path = path,
                                folderName = File(path).parentFile?.name ?: "Unknown",
                                dateAdded = c.getLong(dateCol),
                                songArtUri = android.content.ContentUris.withAppendedId(android.net.Uri.parse("content://media/external/audio/albumart"), c.getLong(albumIdCol)).toString(),
                                year = if (yearCol != -1) c.getInt(yearCol) else 0,
                                trackNumber = if (trackCol != -1) c.getInt(trackCol) else 0,
                                dateModified = c.getLong(dateModCol),
                                genre = genreMap[id] ?: "Unknown"
                            )
                        )
                    }
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }

        return@withContext songsFound
    }

    suspend fun fetchSingleSongFromSystem(songId: Long): Song? = withContext(Dispatchers.IO) {
        val projection = arrayOf(
            MediaStore.Audio.Media._ID, MediaStore.Audio.Media.TITLE, MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.ALBUM, MediaStore.Audio.Media.ALBUM_ID, MediaStore.Audio.Media.DURATION,
            MediaStore.Audio.Media.DATA, MediaStore.Audio.Media.DATE_ADDED, MediaStore.Audio.Media.YEAR,
            MediaStore.Audio.Media.TRACK, MediaStore.Audio.Media.DATE_MODIFIED
        )

        try {
            context.contentResolver.query(
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                projection,
                "${MediaStore.Audio.Media._ID} = ?",
                arrayOf(songId.toString()),
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val path = cursor.getString(cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DATA))
                    val albumId = cursor.getLong(cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM_ID))
                    val genre = fetchGenreForSingleSong(songId)

                    return@use Song(
                        id = songId,
                        title = cursor.getString(cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)),
                        artist = cursor.getString(cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)) ?: "Unknown Artist",
                        albumName = cursor.getString(cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)) ?: "Unknown Album",
                        albumId = albumId,
                        duration = cursor.getLong(cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)),
                        path = path,
                        folderName = File(path).parentFile?.name ?: "Unknown",
                        dateAdded = cursor.getLong(cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DATE_ADDED)),
                        songArtUri = android.content.ContentUris.withAppendedId(android.net.Uri.parse("content://media/external/audio/albumart"), albumId).toString(),
                        year = cursor.runCatching { getInt(getColumnIndexOrThrow(MediaStore.Audio.Media.YEAR)) }.getOrElse { 0 },
                        trackNumber = cursor.runCatching { getInt(getColumnIndexOrThrow(MediaStore.Audio.Media.TRACK)) }.getOrElse { 0 },
                        dateModified = cursor.getLong(cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DATE_MODIFIED)),
                        genre = genre
                    )
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
        return@withContext null
    }

    private suspend fun fetchGenreMap(): Map<Long, String> = withContext(Dispatchers.IO) {
        val map = HashMap<Long, String>()
        try {
            val genreProjection = arrayOf(MediaStore.Audio.Genres._ID, MediaStore.Audio.Genres.NAME)
            context.contentResolver.query(MediaStore.Audio.Genres.EXTERNAL_CONTENT_URI, genreProjection, null, null, null)?.use { c ->
                val idCol = c.getColumnIndexOrThrow(MediaStore.Audio.Genres._ID)
                val nameCol = c.getColumnIndexOrThrow(MediaStore.Audio.Genres.NAME)
                while (c.moveToNext()) {
                    val genreId = c.getLong(idCol)
                    val genreName = c.getString(nameCol) ?: continue
                    val membersUri = MediaStore.Audio.Genres.Members.getContentUri("external", genreId)
                    context.contentResolver.query(membersUri, arrayOf(MediaStore.Audio.Media._ID), null, null, null)?.use { mc ->
                        val mIdCol = mc.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
                        while (mc.moveToNext()) {
                            map[mc.getLong(mIdCol)] = genreName
                        }
                    }
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
        map
    }

    private suspend fun fetchGenreForSingleSong(songId: Long): String = withContext(Dispatchers.IO) {
        try {
            val genreUri = MediaStore.Audio.Genres.EXTERNAL_CONTENT_URI
            context.contentResolver.query(genreUri, arrayOf(MediaStore.Audio.Genres._ID, MediaStore.Audio.Genres.NAME), null, null, null)?.use { genreCursor ->
                while (genreCursor.moveToNext()) {
                    val genreId = genreCursor.getLong(0)
                    val genreName = genreCursor.getString(1)
                    val membersUri = MediaStore.Audio.Genres.Members.getContentUri("external", genreId)
                    context.contentResolver.query(membersUri, arrayOf(MediaStore.Audio.Media._ID), "${MediaStore.Audio.Media._ID} = ?", arrayOf(songId.toString()), null)?.use {
                        if (it.moveToFirst()) return@withContext genreName
                    }
                }
            }
        } catch (e: Exception) { }
        "Unknown"
    }

    suspend fun scanAudioFolders(): List<FolderItem> {
        return withContext(Dispatchers.IO) {
            val folderMap = mutableMapOf<String, Int>()
            val projection = arrayOf(MediaStore.Audio.Media.DATA)
            val selection = "${MediaStore.Audio.Media.MIME_TYPE} LIKE 'audio/%' AND ${MediaStore.Audio.Media.DURATION} >= 10000"
            try {
                context.contentResolver.query(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, projection, selection, null, null)?.use { cursor ->
                    val pathCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DATA)
                    while (cursor.moveToNext()) {
                        val fullPath = cursor.getString(pathCol)
                        if (!fullPath.isNullOrEmpty() && File(fullPath).exists()) {
                            File(fullPath).parentFile?.absolutePath?.let { folderMap[it] = folderMap.getOrDefault(it, 0) + 1 }
                        }
                    }
                }
            } catch (e: Exception) {
                e.printStackTrace()
            }
            folderMap.map { (path, count) ->
                val name = File(path).name
                val isImportant = name.contains("Music", true) || name.contains("Download", true) || count > 5
                FolderItem(name, path, count, isImportant)
            }.sortedByDescending { it.count }
        }
    }
}