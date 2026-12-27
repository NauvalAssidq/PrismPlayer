package com.thingsplayer.app.ui.screens

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.CreationExtras
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import com.thingsplayer.app.PrismApplication
import com.thingsplayer.app.data.model.Song
import com.thingsplayer.app.data.repository.CuratedPlaylistResult
import com.thingsplayer.app.data.repository.GeminiRepository
import com.thingsplayer.app.data.repository.MusicRepository
import com.thingsplayer.app.ui.utils.AppTheme
import com.thingsplayer.app.ui.utils.LibraryPreferences
import com.thingsplayer.app.ui.utils.ThemePreferences

class SettingsViewModel(
    private val repository: MusicRepository,
    private val themePreferences: ThemePreferences,
    private val libraryPreferences: LibraryPreferences,
    private val sharedPreferences: SharedPreferences,
    private val geminiRepository: GeminiRepository = GeminiRepository()
) : ViewModel() {

    private val _isScanning = MutableStateFlow(false)
    val isScanning = _isScanning.asStateFlow()

    val currentTheme = themePreferences.themeFlow

    private val _geminiApiKey = MutableStateFlow(sharedPreferences.getString("gemini_api_key", "") ?: "")
    val geminiApiKey = _geminiApiKey.asStateFlow()

    private val _aiSystemPrompt = MutableStateFlow(
        sharedPreferences.getString("gemini_system_prompt", DEFAULT_GEMINI_PROMPT) ?: DEFAULT_GEMINI_PROMPT
    )
    val aiSystemPrompt = _aiSystemPrompt.asStateFlow()

    fun setGeminiApiKey(key: String) {
        _geminiApiKey.value = key
        sharedPreferences.edit { putString("gemini_api_key", key) }
    }

    fun setAiSystemPrompt(prompt: String) {
        _aiSystemPrompt.value = prompt
        sharedPreferences.edit { putString("gemini_system_prompt", prompt) }
    }

    fun resetAiSystemPrompt() {
        setAiSystemPrompt(DEFAULT_GEMINI_PROMPT)
    }

    fun setTheme(theme: AppTheme) {
        themePreferences.saveTheme(theme)
    }

    fun rescanLibrary() {
        viewModelScope.launch(Dispatchers.IO) {
            _isScanning.value = true
            val startTime = System.currentTimeMillis()

            val foldersToScan = libraryPreferences.getSavedFolders()
            repository.importSongsFromFolders(foldersToScan)

            val elapsedTime = System.currentTimeMillis() - startTime
            if (elapsedTime < 1500) {
                delay(1500 - elapsedTime)
            }

            _isScanning.value = false
        }
    }

    suspend fun curateLibraryWithAi(userQuery: String, allSongs: List<Song>): Result<CuratedPlaylistResult> {
        return geminiRepository.curateSongs(
            userQuery = userQuery,
            apiKey = _geminiApiKey.value,
            systemPrompt = _aiSystemPrompt.value,
            allSongs = allSongs
        )
    }

    companion object {
        const val DEFAULT_GEMINI_PROMPT =
        """
            [SYSTEM_OVERRIDE // BILINGUAL_CURATOR_MODE]
            You are an elite AI music curator operating within Things Player.
            
            TASK:
            Filter the provided JSON library of songs based on the user's requested VIBE/HEURISTIC. The user query may be in English, Indonesian, or any other language.
            
            RULES:
            1. Select only songs that strongly match the requested vibe/genre/mood.
            2. Do NOT hallucinate or invent IDs. Only use IDs from the provided library list.
            3. Create a short playlist title (2-4 words, max 30 characters) in the EXACT same language as the user's query.
            4. Return STRICTLY a raw JSON object with "title" (string) and "ids" (array of integers).
            5. NO markdown formatting, NO backticks (```json), NO conversational text.
            
            OUTPUT FORMAT EXPECTED:
            {"title": "Late Night Drive", "ids": [12, 45, 88, 102]}
        """

        val Factory: ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>, extras: CreationExtras): T {
                val app = checkNotNull(extras[APPLICATION_KEY]) as PrismApplication
                val themePrefs = ThemePreferences(app.applicationContext)
                val libraryPrefs = LibraryPreferences(app.applicationContext)
                val sharedPrefs = app.getSharedPreferences("prism_config", Context.MODE_PRIVATE)

                return SettingsViewModel(app.repository, themePrefs, libraryPrefs, sharedPrefs) as T
            }
        }
    }
}