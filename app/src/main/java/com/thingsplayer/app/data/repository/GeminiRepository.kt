package com.thingsplayer.app.data.repository

import com.google.gson.Gson
import com.google.gson.JsonParser
import com.google.gson.reflect.TypeToken
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.thingsplayer.app.BuildConfig
import com.thingsplayer.app.data.model.GeminiContent
import com.thingsplayer.app.data.model.GeminiPart
import com.thingsplayer.app.data.model.GeminiRequest
import com.thingsplayer.app.data.model.Song
import com.thingsplayer.app.data.network.RetrofitClient

class GeminiRepository {

    suspend fun curateSongs(
        userQuery: String,
        apiKey: String,
        systemPrompt: String,
        allSongs: List<Song>
    ): Result<CuratedPlaylistResult> = withContext(Dispatchers.IO) {
        if (apiKey.isBlank()) {
            return@withContext Result.failure(IllegalStateException("Gemini API key is not configured in Settings."))
        }

        if (allSongs.isEmpty()) {
            return@withContext Result.success(CuratedPlaylistResult(shortenFallbackTitle(userQuery), emptyList()))
        }

        try {
            val compactSongs = allSongs.take(300).map { song ->
                buildMap<String, Any> {
                    put("id", song.id)
                    put("t", song.title.take(45))
                    put("a", song.artist.take(30))
                    if (!song.genre.isNullOrBlank()) put("g", song.genre)
                }
            }
            val songsJson = Gson().toJson(compactSongs)

            val fullPrompt = """
                $systemPrompt

                OUTPUT FORMAT REQUIREMENT:
                Return ONLY a raw JSON object with two fields:
                - "title": a short, catchy playlist title (2 to 4 words, max 30 characters) written in the EXACT same language as the USER VIBE QUERY.
                - "ids": JSON array of matching Song IDs from the library below.
                Example: {"title": "Late Night Drive", "ids": [12, 45, 88]}

                SONG LIBRARY (JSON array: id=ID, t=Title, a=Artist, g=Genre):
                $songsJson

                USER VIBE QUERY:
                $userQuery
            """.trimIndent()

            val request = GeminiRequest(
                contents = listOf(
                    GeminiContent(parts = listOf(GeminiPart(text = fullPrompt)))
                )
            )

            val requestJson = Gson().toJson(request)
            val requestBytes = requestJson.toByteArray(Charsets.UTF_8).size
            val startCpuTimeNanos = android.os.Debug.threadCpuTimeNanos()
            val startTime = System.currentTimeMillis()

            if (BuildConfig.DEBUG) {
                android.util.Log.d("GEMINI_PAYLOAD", "=== GEMINI PLAYLIST REQUEST JSON ===\n$requestJson")
            }

            val response = RetrofitClient.geminiApi.generateContent(apiKey, request)
            val elapsedTime = System.currentTimeMillis() - startTime
            val elapsedCpuMs = (android.os.Debug.threadCpuTimeNanos() - startCpuTimeNanos) / 1_000_000

            val runtime = Runtime.getRuntime()
            val usedHeapMb = (runtime.totalMemory() - runtime.freeMemory()) / (1024.0 * 1024.0)
            val totalHeapMb = runtime.totalMemory() / (1024.0 * 1024.0)
            val maxHeapMb = runtime.maxMemory() / (1024.0 * 1024.0)
            val nativeHeapMb = android.os.Debug.getNativeHeapAllocatedSize() / (1024.0 * 1024.0)

            if (response.isSuccessful && response.body() != null) {
                val responseJson = Gson().toJson(response.body())
                val responseBytes = responseJson.toByteArray(Charsets.UTF_8).size
                val responseText = response.body()?.candidates?.firstOrNull()?.content?.parts?.firstOrNull()?.text ?: ""

                if (BuildConfig.DEBUG) {
                    android.util.Log.d("GEMINI_PAYLOAD", "=== GEMINI PLAYLIST RESPONSE JSON ===\n$responseJson")
                }

                val (aiTitle, matchingIds) = parseCuratedResponse(responseText)

                val songMap = allSongs.associateBy { it.id }
                val curatedList = matchingIds.mapNotNull { songMap[it] }

                val trimmedQuery = userQuery.trim()
                val isPromptShort = trimmedQuery.length <= 24 && trimmedQuery.split(Regex("\\s+")).size <= 3
                val finalTitle = when {
                    isPromptShort -> trimmedQuery
                    !aiTitle.isNullOrBlank() -> aiTitle.trim().take(32)
                    else -> shortenFallbackTitle(trimmedQuery)
                }

                if (BuildConfig.DEBUG) {
                    android.util.Log.i(
                        "NETWORK_LOG",
                        """
                        === NETWORK & RESOURCE PERFORMANCE LOG ===
                        User Query: "$userQuery"
                        Playlist Title: "$finalTitle"
                        Library Subset: ${compactSongs.size} songs
                        TX Data (Request Payload): $requestBytes bytes (${String.format("%.2f", requestBytes / 1024.0)} KB)
                        RX Data (Response Payload): $responseBytes bytes (${String.format("%.2f", responseBytes / 1024.0)} KB)
                        Total Delta Network Usage: ${requestBytes + responseBytes} bytes (${String.format("%.2f", (requestBytes + responseBytes) / 1024.0)} KB)
                        API Response Latency: ${elapsedTime} ms
                        Thread CPU Execution Time: ${elapsedCpuMs} ms
                        JVM Heap RAM Used: ${String.format("%.2f", usedHeapMb)} MB / ${String.format("%.2f", totalHeapMb)} MB (Max: ${String.format("%.2f", maxHeapMb)} MB)
                        Native Heap RAM Allocated: ${String.format("%.2f", nativeHeapMb)} MB
                        Curated Song Match Count: ${curatedList.size} songs
                        ==========================================
                        """.trimIndent()
                    )
                }

                Result.success(CuratedPlaylistResult(title = finalTitle, songs = curatedList))
            } else {
                val errBody = response.errorBody()?.string() ?: ""
                if (BuildConfig.DEBUG) {
                    android.util.Log.e("GEMINI_PAYLOAD", "API Error (${response.code()}): $errBody")
                    android.util.Log.e("NETWORK_LOG", "API Error (${response.code()}): $errBody | Latency: ${elapsedTime}ms | CPU: ${elapsedCpuMs}ms")
                }
                Result.failure(Exception("Gemini error (${response.code()}): $errBody"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun batchCurateMetadata(
        songsChunk: List<Song>,
        apiKey: String,
        systemPrompt: String
    ): Result<List<SongMetadataResult>> = withContext(Dispatchers.IO) {
        if (apiKey.isBlank()) {
            return@withContext Result.failure(IllegalStateException("Gemini API key is not configured in Settings."))
        }
        if (songsChunk.isEmpty()) {
            return@withContext Result.success(emptyList())
        }

        try {
            val compactChunk = songsChunk.map { song ->
                buildMap<String, Any> {
                    put("id", song.id)
                    put("fn", song.path.substringAfterLast('/'))
                    if (song.title.isNotBlank()) put("t", song.title)
                    if (song.artist.isNotBlank() && song.artist != "<unknown>") put("a", song.artist)
                    if (song.albumName.isNotBlank() && song.albumName != "<unknown>") put("alb", song.albumName)
                }
            }
            val chunkJson = Gson().toJson(compactChunk)

            val prompt = """
                $systemPrompt

                TASK: Clean noise (strip ytmp3, [HQ], etc) and infer complete, accurate ID3 tag metadata for each song in the JSON array below.
                Return ONLY a raw JSON array of objects with fields: "id" (number), "title" (string), "artist" (string), "album" (string), "year" (number), "genre" (string), "trackNumber" (number).
                Do NOT include markdown block markers or conversation text.

                INPUT CHUNK:
                $chunkJson
            """.trimIndent()

            val request = GeminiRequest(
                contents = listOf(
                    GeminiContent(parts = listOf(GeminiPart(text = prompt)))
                )
            )

            val requestJson = Gson().toJson(request)
            val requestBytes = requestJson.toByteArray(Charsets.UTF_8).size
            val startCpuTimeNanos = android.os.Debug.threadCpuTimeNanos()
            val startTime = System.currentTimeMillis()

            val response = RetrofitClient.geminiApi.generateContent(apiKey, request)
            val elapsedTime = System.currentTimeMillis() - startTime
            val elapsedCpuMs = (android.os.Debug.threadCpuTimeNanos() - startCpuTimeNanos) / 1_000_000

            val runtime = Runtime.getRuntime()
            val usedHeapMb = (runtime.totalMemory() - runtime.freeMemory()) / (1024.0 * 1024.0)
            val totalHeapMb = runtime.totalMemory() / (1024.0 * 1024.0)
            val maxHeapMb = runtime.maxMemory() / (1024.0 * 1024.0)
            val nativeHeapMb = android.os.Debug.getNativeHeapAllocatedSize() / (1024.0 * 1024.0)

            if (response.isSuccessful && response.body() != null) {
                val responseJson = Gson().toJson(response.body())
                val responseBytes = responseJson.toByteArray(Charsets.UTF_8).size
                val responseText = response.body()?.candidates?.firstOrNull()?.content?.parts?.firstOrNull()?.text ?: ""
                val cleanJson = extractJsonArray(responseText)

                val listType = object : TypeToken<List<SongMetadataResult>>() {}.type
                val results: List<SongMetadataResult> = Gson().fromJson(cleanJson, listType) ?: emptyList()

                if (BuildConfig.DEBUG) {
                    android.util.Log.i(
                        "NETWORK_LOG",
                        """
                        === BATCH AI TAGGING PERFORMANCE LOG ===
                        Chunk Size: ${songsChunk.size} songs
                        TX Data (Request Payload): $requestBytes bytes (${String.format("%.2f", requestBytes / 1024.0)} KB)
                        RX Data (Response Payload): $responseBytes bytes (${String.format("%.2f", responseBytes / 1024.0)} KB)
                        Total Delta Network Usage: ${requestBytes + responseBytes} bytes (${String.format("%.2f", (requestBytes + responseBytes) / 1024.0)} KB)
                        API Response Latency: ${elapsedTime} ms
                        Thread CPU Execution Time: ${elapsedCpuMs} ms
                        JVM Heap RAM Used: ${String.format("%.2f", usedHeapMb)} MB / ${String.format("%.2f", totalHeapMb)} MB (Max: ${String.format("%.2f", maxHeapMb)} MB)
                        Native Heap RAM Allocated: ${String.format("%.2f", nativeHeapMb)} MB
                        Parsed Tags Count: ${results.size} items
                        ========================================
                        """.trimIndent()
                    )
                }

                Result.success(results)
            } else {
                val errBody = response.errorBody()?.string() ?: ""
                if (BuildConfig.DEBUG) {
                    android.util.Log.e("NETWORK_LOG", "Batch API Error (${response.code()}): $errBody")
                }
                Result.failure(Exception("Gemini error (${response.code()}): $errBody"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun parseCuratedResponse(raw: String): Pair<String?, List<Long>> {
        val cleaned = raw.trim()
            .removePrefix("```json")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()

        val objStart = cleaned.indexOf('{')
        val objEnd = cleaned.lastIndexOf('}')
        if (objStart != -1 && objEnd > objStart) {
            try {
                val jsonObj = JsonParser.parseString(cleaned.substring(objStart, objEnd + 1)).asJsonObject
                val title = if (jsonObj.has("title") && !jsonObj.get("title").isJsonNull) {
                    jsonObj.get("title").asString
                } else null
                val idsElement = jsonObj.get("ids")
                val ids = if (idsElement != null && idsElement.isJsonArray) {
                    idsElement.asJsonArray.mapNotNull { runCatching { it.asLong }.getOrNull() }
                } else emptyList()
                return title to ids
            } catch (_: Exception) {
            }
        }

        val cleanArray = extractJsonArray(cleaned)
        val listType = object : TypeToken<List<Long>>() {}.type
        val ids: List<Long> = Gson().fromJson(cleanArray, listType) ?: emptyList()
        return null to ids
    }

    private fun shortenFallbackTitle(prompt: String): String {
        val words = prompt.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
        if (words.isEmpty()) return "AI Playlist"
        val sb = StringBuilder()
        for (word in words.take(4)) {
            val candidate = if (sb.isEmpty()) word else "$sb $word"
            if (candidate.length > 28 && sb.isNotEmpty()) break
            if (sb.isNotEmpty()) sb.append(' ')
            sb.append(word)
        }
        return sb.toString().take(28)
    }

    private fun extractJsonArray(raw: String): String {
        val start = raw.indexOf('[')
        val end = raw.lastIndexOf(']')
        return if (start != -1 && end > start) {
            raw.substring(start, end + 1)
        } else {
            raw.trim().removeSurrounding("```json", "```").removeSurrounding("```", "```").trim()
        }
    }
}

data class CuratedPlaylistResult(
    val title: String,
    val songs: List<Song>
)

data class SongMetadataResult(
    val id: Long,
    val title: String = "",
    val artist: String = "",
    val album: String = "",
    val year: Int = 0,
    val genre: String = "",
    val trackNumber: Int = 0
)
