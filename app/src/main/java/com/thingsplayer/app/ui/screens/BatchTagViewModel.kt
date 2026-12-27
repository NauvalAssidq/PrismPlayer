package com.thingsplayer.app.ui.screens

import android.app.Application
import android.media.MediaScannerConnection
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.CreationExtras
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.thingsplayer.app.PrismApplication
import com.thingsplayer.app.data.model.Song
import com.thingsplayer.app.data.repository.GeminiRepository
import com.thingsplayer.app.data.repository.MetadataRepository
import com.thingsplayer.app.data.repository.MusicRepository
import com.thingsplayer.app.data.source.NativeMetadataSource
import com.thingsplayer.app.ui.utils.clearPaletteCache

enum class BatchMethod {
    UNTAGGED_ONLY,
    SELECTIVE,
    AUTO_TAG_ALL
}

sealed class BatchTagEvent {
    data class Success(val updatedCount: Int) : BatchTagEvent()
    data class Error(val message: String) : BatchTagEvent()
}

class BatchTagViewModel(
    application: Application,
    private val repository: MusicRepository,
    private val metadataRepository: MetadataRepository,
    private val geminiRepository: GeminiRepository = GeminiRepository()
) : AndroidViewModel(application) {

    val allSongs: StateFlow<List<Song>> = repository.getAllSongs()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _selectedSongIds = MutableStateFlow<Set<Long>>(emptySet())
    val selectedSongIds: StateFlow<Set<Long>> = _selectedSongIds.asStateFlow()

    private val _activeMethod = MutableStateFlow(BatchMethod.UNTAGGED_ONLY)
    val activeMethod: StateFlow<BatchMethod> = _activeMethod.asStateFlow()

    private val _isProcessing = MutableStateFlow(false)
    val isProcessing: StateFlow<Boolean> = _isProcessing.asStateFlow()

    private val _currentChunkIndex = MutableStateFlow(0)
    val currentChunkIndex: StateFlow<Int> = _currentChunkIndex.asStateFlow()

    private val _totalChunks = MutableStateFlow(0)
    val totalChunks: StateFlow<Int> = _totalChunks.asStateFlow()

    private val _processedCount = MutableStateFlow(0)
    val processedCount: StateFlow<Int> = _processedCount.asStateFlow()

    private val _statusText = MutableStateFlow("")
    val statusText: StateFlow<String> = _statusText.asStateFlow()

    private val _eventChannel = Channel<BatchTagEvent>()
    val events = _eventChannel.receiveAsFlow()

    private val sharedPreferences = application.getSharedPreferences("prism_config", Application.MODE_PRIVATE)

    init {
        viewModelScope.launch {
            allSongs.collect { songs ->
                if (songs.isNotEmpty() && _selectedSongIds.value.isEmpty() && _activeMethod.value == BatchMethod.UNTAGGED_ONLY) {
                    selectUntaggedOnly()
                }
            }
        }
    }

    fun setMethod(method: BatchMethod) {
        _activeMethod.value = method
        when (method) {
            BatchMethod.UNTAGGED_ONLY -> selectUntaggedOnly()
            BatchMethod.AUTO_TAG_ALL -> selectAll()
            BatchMethod.SELECTIVE -> {}
        }
    }

    fun toggleSongSelection(songId: Long) {
        val current = _selectedSongIds.value.toMutableSet()
        if (current.contains(songId)) {
            current.remove(songId)
        } else {
            current.add(songId)
        }
        _selectedSongIds.value = current
        _activeMethod.value = BatchMethod.SELECTIVE
    }

    fun selectAll() {
        _selectedSongIds.value = allSongs.value.map { it.id }.toSet()
    }

    fun selectUntaggedOnly() {
        val untagged = allSongs.value.filter { isSongUntagged(it) }.map { it.id }.toSet()
        _selectedSongIds.value = untagged
    }

    fun clearSelection() {
        _selectedSongIds.value = emptySet()
    }

    fun isSongUntagged(song: Song): Boolean {
        val titleNoisy = song.title.isBlank() || song.title.contains("ytmp3", ignoreCase = true) || song.title.contains("track", ignoreCase = true) || song.title.contains("official video", ignoreCase = true)
        val artistMissing = song.artist.isBlank() || song.artist == "<unknown>" || song.artist.equals("Unknown Artist", ignoreCase = true)
        val albumMissing = song.albumName.isBlank() || song.albumName == "<unknown>"
        return titleNoisy || artistMissing || albumMissing
    }

    fun getGeminiApiKey(): String {
        return sharedPreferences.getString("gemini_api_key", "") ?: ""
    }

    fun saveGeminiApiKey(apiKey: String) {
        sharedPreferences.edit().putString("gemini_api_key", apiKey.trim()).apply()
    }

    fun startBatchAutoTag() {
        if (_isProcessing.value) return
        val apiKey = getGeminiApiKey()
        if (apiKey.isBlank()) {
            viewModelScope.launch {
                _eventChannel.send(BatchTagEvent.Error("GEMINI_API_KEY_REQUIRED"))
            }
            return
        }

        val songsToProcess = allSongs.value.filter { _selectedSongIds.value.contains(it.id) }
        if (songsToProcess.isEmpty()) {
            viewModelScope.launch {
                _eventChannel.send(BatchTagEvent.Error("NO_TRACKS_SELECTED"))
            }
            return
        }

        val systemPrompt = sharedPreferences.getString("gemini_system_prompt", SettingsViewModel.DEFAULT_GEMINI_PROMPT) ?: SettingsViewModel.DEFAULT_GEMINI_PROMPT

        viewModelScope.launch(Dispatchers.IO) {
            _isProcessing.value = true
            _processedCount.value = 0

            val chunkSize = 25
            val chunks = songsToProcess.chunked(chunkSize)
            _totalChunks.value = chunks.size
            var totalUpdated = 0

            for ((index, chunk) in chunks.withIndex()) {
                _currentChunkIndex.value = index + 1
                _statusText.value = "PROCESSING CHUNK ${index + 1}/${chunks.size} (${chunk.size} TRACKS)"

                val result = geminiRepository.batchCurateMetadata(
                    songsChunk = chunk,
                    apiKey = apiKey,
                    systemPrompt = systemPrompt
                )

                result.fold(
                    onSuccess = { metadataResults ->
                        val songMap = chunk.associateBy { it.id }
                        for (meta in metadataResults) {
                            val originalSong = songMap[meta.id] ?: continue
                            val updatedSong = originalSong.copy(
                                title = meta.title.ifBlank { originalSong.title }.trim(),
                                artist = meta.artist.ifBlank { originalSong.artist }.trim(),
                                albumName = meta.album.ifBlank { originalSong.albumName }.trim(),
                                year = if (meta.year > 0) meta.year else originalSong.year,
                                genre = meta.genre.ifBlank { originalSong.genre }.trim(),
                                trackNumber = if (meta.trackNumber > 0) meta.trackNumber else originalSong.trackNumber,
                                dateModified = System.currentTimeMillis() / 1000
                            )

                            try {
                                metadataRepository.writeTags(updatedSong, null)
                            } catch (writeErr: Exception) {
                                android.util.Log.e("BatchTagViewModel", "Physical file tag write skipped: ${writeErr.message}")
                            }

                            try {
                                repository.updateSongIdAndMetadata(originalSong.id, originalSong.id, updatedSong)
                                totalUpdated++
                                _processedCount.value = totalUpdated
                            } catch (dbErr: Exception) {
                                android.util.Log.e("BatchTagViewModel", "Failed updating DB for ${originalSong.title}: ${dbErr.message}")
                            }
                        }

                        val paths = chunk.map { it.path }.toTypedArray()
                        MediaScannerConnection.scanFile(getApplication(), paths, null, null)
                    },
                    onFailure = { err ->
                        android.util.Log.e("BatchTagViewModel", "Chunk ${index + 1} failed: ${err.message}")
                    }
                )
            }

            withContext(Dispatchers.Main) {
                coil.Coil.imageLoader(getApplication()).memoryCache?.clear()
                clearPaletteCache()
            }

            _isProcessing.value = false
            _eventChannel.send(BatchTagEvent.Success(totalUpdated))
        }
    }

    companion object {
        val Factory: ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>, extras: CreationExtras): T {
                val app = checkNotNull(extras[APPLICATION_KEY]) as PrismApplication
                val metadataSource = NativeMetadataSource(app)
                return BatchTagViewModel(app, app.repository, metadataSource) as T
            }
        }
    }
}
