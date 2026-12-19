package com.example.viewmodel

import android.app.Application
import android.content.Intent
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ai.AiRepository
import com.example.data.ai.PlaceholderAiRepository
import com.example.data.audio.AudioPlaybackState
import com.example.data.audio.AudioPlayerManager
import com.example.data.audio.LiveSpeechState
import com.example.data.audio.TtsEngineManager
import com.example.data.audio.TtsInitStatus
import com.example.data.local.ConversionRecord
import com.example.data.local.HistoryRepository
import com.example.data.local.PreferencesRepository
import com.example.data.local.SuaraNusaDatabase
import com.example.data.local.ThemeMode
import com.example.data.local.UserPreferences
import com.example.data.model.AppLanguage
import com.example.data.model.Mp3Quality
import com.example.data.model.SamplePrompts
import com.example.data.model.SupportedLanguages
import com.example.data.model.VoiceGender
import com.example.data.model.VoiceVibe
import com.example.ui.utils.FormatUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

enum class AppDestination(val route: String) {
    STUDIO("studio"),
    TRANSLATE("translate"),
    HISTORY("history"),
    SETTINGS("settings")
}

enum class HistoryFilter(val label: String) {
    ALL("Semua"),
    FAVORITES("Favorit"),
    OFFLINE("Offline")
}

sealed interface ExportUiState {
    data object Idle : ExportUiState
    data class Exporting(val progress: Float, val statusMessage: String) : ExportUiState
    data class Success(val record: ConversionRecord, val publicPath: String? = null) : ExportUiState
    data class Error(val message: String) : ExportUiState
}

data class StudioUiState(
    val text: String = SamplePrompts.LIST.first().text,
    val title: String = "",
    val language: AppLanguage = SupportedLanguages.DEFAULT,
    val gender: VoiceGender = VoiceGender.FEMALE,
    val vibe: VoiceVibe = VoiceVibe.CERIA,
    val speed: Float = 1.0f,
    val pitch: Float = 1.0f,
    val mp3Quality: Mp3Quality = Mp3Quality.STANDARD,
    val exportState: ExportUiState = ExportUiState.Idle,
    val suggestedVibeNotice: String? = null,
    val languageFallbackWarning: String? = null
) {
    val charCount: Int get() = text.length
    val wordCount: Int get() = FormatUtils.countWords(text)
    val estimatedDurationMs: Long get() = FormatUtils.estimateDurationMs(text, speed)
}

data class TranslateUiState(
    val sourceText: String = "Halo, apa kabar?",
    val translatedText: String = "",
    val sourceLanguage: AppLanguage = SupportedLanguages.findByCode("id"),
    val targetLanguage: AppLanguage = SupportedLanguages.findByCode("jv"),
    val isTranslating: Boolean = false,
    val isPlaceholder: Boolean = false,
    val fromDictionary: Boolean = false,
    val aiNotice: String? = PlaceholderAiRepository.FIREBASE_NOTICE
)

data class HistoryUiState(
    val searchQuery: String = "",
    val filter: HistoryFilter = HistoryFilter.ALL,
    val items: List<ConversionRecord> = emptyList(),
    val totalCount: Int = 0,
    val totalStorageBytes: Long = 0L
)

class SuaraNusaViewModel(application: Application) : AndroidViewModel(application) {

    private val database = SuaraNusaDatabase.getInstance(application)
    private val historyRepository = HistoryRepository(database.conversionDao())
    private val preferencesRepository = PreferencesRepository(application)
    private val aiRepository: AiRepository = PlaceholderAiRepository()
    private val ttsManager = TtsEngineManager(application)
    private val audioPlayer = AudioPlayerManager(viewModelScope)

    val isAiConnected: Boolean = aiRepository.isAiConnected

    val userPreferences: StateFlow<UserPreferences> = preferencesRepository.preferences
        .stateIn(viewModelScope, SharingStarted.Eagerly, UserPreferences())

    val ttsInitStatus: StateFlow<TtsInitStatus> = ttsManager.initStatus
    val liveSpeechState: StateFlow<LiveSpeechState> = ttsManager.liveSpeechState
    val audioPlaybackState: StateFlow<AudioPlaybackState> = audioPlayer.playbackState

    private val _currentDestination = MutableStateFlow(AppDestination.STUDIO)
    val currentDestination: StateFlow<AppDestination> = _currentDestination.asStateFlow()

    private val _studioState = MutableStateFlow(StudioUiState())
    val studioState: StateFlow<StudioUiState> = _studioState.asStateFlow()

    private val _translateState = MutableStateFlow(TranslateUiState())
    val translateState: StateFlow<TranslateUiState> = _translateState.asStateFlow()

    private val _historyQuery = MutableStateFlow("")
    private val _historyFilter = MutableStateFlow(HistoryFilter.ALL)

    val historyUiState: StateFlow<HistoryUiState> = combine(
        historyRepository.allRecords,
        _historyQuery,
        _historyFilter
    ) { records, query, filter ->
        val filteredByChip = when (filter) {
            HistoryFilter.ALL -> records
            HistoryFilter.FAVORITES -> records.filter { it.isFavorite }
            HistoryFilter.OFFLINE -> records.filter { it.isOffline }
        }
        val q = query.trim().lowercase()
        val filtered = if (q.isEmpty()) {
            filteredByChip
        } else {
            filteredByChip.filter {
                it.title.lowercase().contains(q) ||
                    it.originalText.lowercase().contains(q) ||
                    it.targetLangName.lowercase().contains(q)
            }
        }
        HistoryUiState(
            searchQuery = query,
            filter = filter,
            items = filtered,
            totalCount = records.size,
            totalStorageBytes = records.sumOf { it.fileSizeBytes }
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), HistoryUiState())

    private val _events = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val events: SharedFlow<String> = _events.asSharedFlow()

    init {
        viewModelScope.launch {
            val saved = preferencesRepository.preferences.first()
            _studioState.update {
                it.copy(
                    gender = saved.defaultGender,
                    vibe = saved.defaultVibe,
                    speed = saved.defaultSpeed,
                    pitch = saved.defaultPitch,
                    mp3Quality = saved.mp3Quality
                )
            }
        }
    }

    fun navigateTo(destination: AppDestination) {
        _currentDestination.value = destination
    }

    // --- Studio Controls ---

    fun updateStudioText(text: String) {
        _studioState.update {
            it.copy(text = text, suggestedVibeNotice = null)
        }
    }

    fun updateStudioTitle(title: String) {
        _studioState.update { it.copy(title = title) }
    }

    fun selectLanguage(language: AppLanguage) {
        val available = ttsManager.isLocaleInstalled(language)
        val warning = if (!available && language.code != "id") {
            "Paket suara offline ${language.nameId} belum terpasang di perangkat. Menggunakan suara terdekat."
        } else {
            null
        }
        _studioState.update { it.copy(language = language, languageFallbackWarning = warning) }
    }

    fun selectGender(gender: VoiceGender) {
        _studioState.update { it.copy(gender = gender) }
        viewModelScope.launch { preferencesRepository.setDefaultGender(gender) }
    }

    fun selectVibe(vibe: VoiceVibe) {
        _studioState.update { it.copy(vibe = vibe, suggestedVibeNotice = null) }
        viewModelScope.launch { preferencesRepository.setDefaultVibe(vibe) }
    }

    fun updateSpeed(speed: Float) {
        val clamped = speed.coerceIn(0.5f, 2.0f)
        _studioState.update { it.copy(speed = clamped) }
    }

    fun updatePitch(pitch: Float) {
        val clamped = pitch.coerceIn(0.5f, 2.0f)
        _studioState.update { it.copy(pitch = clamped) }
    }

    fun resetVoiceTuning() {
        _studioState.update { it.copy(speed = 1.0f, pitch = 1.0f, vibe = VoiceVibe.NETRAL) }
        emitMessage("Kecepatan, nada, dan emosi dikembalikan ke netral.")
    }

    fun applySamplePrompt(text: String, vibe: VoiceVibe) {
        _studioState.update { it.copy(text = text, vibe = vibe, suggestedVibeNotice = null) }
    }

    fun suggestVibeForCurrentText() {
        val text = _studioState.value.text.trim()
        if (text.isEmpty()) {
            emitMessage("Tulis teks dulu untuk mendeteksi emosi.")
            return
        }
        viewModelScope.launch {
            val result = aiRepository.suggestVibe(text)
            _studioState.update {
                it.copy(
                    vibe = result.suggestedVibe,
                    suggestedVibeNotice = result.reason
                )
            }
        }
    }

    fun importTextFromUri(uri: Uri) {
        viewModelScope.launch {
            try {
                val content = withContext(Dispatchers.IO) {
                    getApplication<Application>().contentResolver.openInputStream(uri)?.use { stream ->
                        stream.bufferedReader(Charsets.UTF_8).readText()
                    }.orEmpty()
                }
                if (content.isNotBlank()) {
                    _studioState.update { it.copy(text = content) }
                    emitMessage("Berhasil mengimpor ${FormatUtils.countWords(content)} kata dari file teks.")
                } else {
                    emitMessage("File teks kosong.")
                }
            } catch (e: Exception) {
                emitMessage("Gagal membaca file: ${e.localizedMessage ?: "error"}")
            }
        }
    }

    fun toggleLiveSpeech() {
        if (liveSpeechState.value.isSpeaking) {
            ttsManager.stop()
            return
        }
        val state = _studioState.value
        if (state.text.isBlank()) {
            emitMessage("Masukkan teks yang ingin diubah menjadi suara.")
            return
        }
        audioPlayer.stop()
        viewModelScope.launch {
            val result = ttsManager.speakUnlimited(
                text = state.text,
                language = state.language,
                gender = state.gender,
                vibe = state.vibe,
                speed = state.speed,
                pitch = state.pitch,
                offlineOnly = userPreferences.value.offlineMode
            )
            result.onFailure {
                emitMessage(it.localizedMessage ?: "Gagal memutar suara.")
            }
        }
    }

    fun stopAllAudio() {
        ttsManager.stop()
        audioPlayer.stop()
    }

    fun exportStudioToMp3(alsoCopyToPublicMusic: Boolean = true) {
        val state = _studioState.value
        if (state.text.isBlank()) {
            emitMessage("Masukkan teks terlebih dahulu sebelum menyimpan MP3.")
            return
        }
        if (state.exportState is ExportUiState.Exporting) return

        ttsManager.stop()
        audioPlayer.stop()
        val effectiveTitle = state.title.trim().ifBlank { FormatUtils.buildTitleFromText(state.text) }
        val prefs = userPreferences.value

        viewModelScope.launch {
            _studioState.update { it.copy(exportState = ExportUiState.Exporting(0.05f, "Menyiapkan mesin suara...")) }

            val result = ttsManager.synthesizeToMp3(
                text = state.text,
                title = effectiveTitle,
                language = state.language,
                gender = state.gender,
                vibe = state.vibe,
                speed = state.speed,
                pitch = state.pitch,
                bitrateKbps = prefs.mp3Quality.kbps,
                offlineOnly = prefs.offlineMode,
                onProgress = { progress, message ->
                    _studioState.update {
                        it.copy(exportState = ExportUiState.Exporting(progress, message))
                    }
                }
            )

            result.fold(
                onSuccess = { exported ->
                    val record = ConversionRecord(
                        title = effectiveTitle,
                        originalText = state.text,
                        spokenText = state.text,
                        sourceLangCode = state.language.code,
                        targetLangCode = state.language.code,
                        targetLangName = state.language.nameId,
                        voiceGenderId = state.gender.id,
                        vibeId = state.vibe.id,
                        speed = state.speed,
                        pitch = state.pitch,
                        bitrateKbps = prefs.mp3Quality.kbps,
                        charCount = state.charCount,
                        wordCount = state.wordCount,
                        durationMs = exported.durationMs,
                        audioFilePath = exported.file.absolutePath,
                        fileSizeBytes = exported.fileSizeBytes,
                        isOffline = prefs.offlineMode
                    )
                    val insertedId = if (prefs.autoSaveToHistory) {
                        historyRepository.save(record)
                    } else 0L

                    val publicPath = if (alsoCopyToPublicMusic) {
                        ttsManager.exportMp3ToPublicMusic(exported.file).getOrNull()
                    } else null

                    val savedRecord = record.copy(id = insertedId)
                    _studioState.update {
                        it.copy(exportState = ExportUiState.Success(savedRecord, publicPath))
                    }
                    emitMessage(
                        if (publicPath != null) "MP3 tersimpan di $publicPath"
                        else "MP3 berhasil dibuat & masuk ke Riwayat."
                    )
                },
                onFailure = { err ->
                    val msg = err.localizedMessage ?: "Gagal menyimpan file MP3."
                    _studioState.update { it.copy(exportState = ExportUiState.Error(msg)) }
                    emitMessage(msg)
                }
            )
        }
    }

    fun dismissExportBanner() {
        _studioState.update { it.copy(exportState = ExportUiState.Idle) }
    }

    // --- Translation Controls ---

    fun updateTranslateInput(text: String) {
        _translateState.update { it.copy(sourceText = text) }
    }

    fun selectSourceLanguage(lang: AppLanguage) {
        _translateState.update { it.copy(sourceLanguage = lang) }
    }

    fun selectTargetLanguage(lang: AppLanguage) {
        _translateState.update { it.copy(targetLanguage = lang) }
    }

    fun swapTranslateLanguages() {
        _translateState.update {
            it.copy(
                sourceLanguage = it.targetLanguage,
                targetLanguage = it.sourceLanguage,
                sourceText = if (it.translatedText.isNotBlank() && !it.translatedText.startsWith("[")) {
                    it.translatedText
                } else it.sourceText,
                translatedText = ""
            )
        }
    }

    fun performTranslation() {
        val current = _translateState.value
        if (current.sourceText.isBlank()) {
            emitMessage("Ketik teks yang ingin diterjemahkan.")
            return
        }
        viewModelScope.launch {
            _translateState.update { it.copy(isTranslating = true) }
            val result = aiRepository.translateText(
                text = current.sourceText,
                sourceLang = current.sourceLanguage,
                targetLang = current.targetLanguage
            )
            _translateState.update {
                it.copy(
                    translatedText = result.translatedText,
                    isTranslating = false,
                    isPlaceholder = result.isPlaceholder,
                    fromDictionary = result.fromOfflineDictionary,
                    aiNotice = result.notice ?: PlaceholderAiRepository.FIREBASE_NOTICE
                )
            }
        }
    }

    fun sendTranslationToStudio() {
        val tState = _translateState.value
        val output = tState.translatedText.trim()
        if (output.isEmpty()) {
            emitMessage("Terjemahkan teks terlebih dahulu.")
            return
        }
        val cleanText = cleanPreviewPrefix(output)
        selectLanguage(tState.targetLanguage)
        _studioState.update {
            it.copy(
                text = cleanText,
                title = "Terjemahan ${tState.targetLanguage.nameId}"
            )
        }
        _currentDestination.value = AppDestination.STUDIO
        emitMessage("Teks dikirim ke Studio dengan bahasa ${tState.targetLanguage.nameId}.")
    }

    fun speakTranslationNow() {
        val tState = _translateState.value
        val output = cleanPreviewPrefix(tState.translatedText.ifBlank { tState.sourceText })
        if (output.isBlank()) {
            emitMessage("Tidak ada teks untuk dibacakan.")
            return
        }
        audioPlayer.stop()
        val sState = _studioState.value
        viewModelScope.launch {
            ttsManager.speakUnlimited(
                text = output,
                language = if (tState.translatedText.isNotBlank()) tState.targetLanguage else tState.sourceLanguage,
                gender = sState.gender,
                vibe = sState.vibe,
                speed = sState.speed,
                pitch = sState.pitch,
                offlineOnly = userPreferences.value.offlineMode
            ).onFailure {
                emitMessage(it.localizedMessage ?: "Gagal memutar suara terjemahan.")
            }
        }
    }

    private fun cleanPreviewPrefix(text: String): String {
        val lines = text.lines()
        return if (lines.firstOrNull()?.startsWith("[Contoh") == true && lines.size >= 2) {
            lines[1].trim()
        } else {
            text.trim()
        }
    }

    // --- History & Audio Playback ---

    fun updateHistoryQuery(query: String) {
        _historyQuery.value = query
    }

    fun selectHistoryFilter(filter: HistoryFilter) {
        _historyFilter.value = filter
    }

    fun toggleHistoryPlayback(record: ConversionRecord) {
        ttsManager.stop()
        val file = File(record.audioFilePath)
        if (!file.exists()) {
            emitMessage("File MP3 sudah dipindahkan atau dihapus. Memutar lewat mesin TTS...")
            viewModelScope.launch {
                ttsManager.speakUnlimited(
                    text = record.spokenText,
                    language = SupportedLanguages.findByCode(record.targetLangCode),
                    gender = VoiceGender.fromId(record.voiceGenderId),
                    vibe = VoiceVibe.fromId(record.vibeId),
                    speed = record.speed,
                    pitch = record.pitch,
                    offlineOnly = userPreferences.value.offlineMode
                )
            }
            return
        }
        audioPlayer.togglePlay(record.audioFilePath)
    }

    fun seekAudio(positionMs: Int) {
        audioPlayer.seekTo(positionMs)
    }

    fun toggleFavorite(record: ConversionRecord) {
        viewModelScope.launch {
            historyRepository.setFavorite(record.id, !record.isFavorite)
        }
    }

    fun shareRecord(record: ConversionRecord) {
        val file = File(record.audioFilePath)
        if (!file.exists()) {
            emitMessage("File MP3 tidak ditemukan.")
            return
        }
        ttsManager.shareMp3File(file)
    }

    fun exportRecordToMusic(record: ConversionRecord) {
        viewModelScope.launch {
            val result = ttsManager.exportMp3ToPublicMusic(File(record.audioFilePath))
            result.fold(
                onSuccess = { path -> emitMessage("Disalin ke $path") },
                onFailure = { err -> emitMessage(err.localizedMessage ?: "Gagal menyalin MP3.") }
            )
        }
    }

    fun loadRecordIntoStudio(record: ConversionRecord) {
        _studioState.update {
            it.copy(
                text = record.originalText,
                title = record.title,
                language = SupportedLanguages.findByCode(record.targetLangCode),
                gender = VoiceGender.fromId(record.voiceGenderId),
                vibe = VoiceVibe.fromId(record.vibeId),
                speed = record.speed,
                pitch = record.pitch,
                exportState = ExportUiState.Idle
            )
        }
        _currentDestination.value = AppDestination.STUDIO
        emitMessage("Teks & setelan suara dimuat ulang ke Studio.")
    }

    fun deleteRecord(record: ConversionRecord) {
        if (audioPlaybackState.value.activeFilePath == record.audioFilePath) {
            audioPlayer.stop()
        }
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                File(record.audioFilePath).delete()
            }
            historyRepository.delete(record)
            emitMessage("Riwayat dihapus.")
        }
    }

    fun clearAllHistory() {
        audioPlayer.stop()
        viewModelScope.launch {
            val items = historyUiState.value.items
            withContext(Dispatchers.IO) {
                items.forEach { File(it.audioFilePath).delete() }
            }
            historyRepository.clearAll()
            emitMessage("Semua riwayat dibersihkan.")
        }
    }

    // --- Settings ---

    fun setOfflineMode(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setOfflineMode(enabled)
            emitMessage(if (enabled) "Mode Offline diaktifkan." else "Mode Lokal + Preview AI aktif.")
        }
    }

    fun setMp3Quality(quality: Mp3Quality) {
        viewModelScope.launch {
            preferencesRepository.setMp3Quality(quality)
            _studioState.update { it.copy(mp3Quality = quality) }
        }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch {
            preferencesRepository.setThemeMode(mode)
        }
    }

    fun setAutoSaveToHistory(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setAutoSaveToHistory(enabled)
        }
    }

    fun getInstalledVoicesSummary(): List<String> = ttsManager.getAvailableVoicesSummary()

    fun openSystemTtsSettings() {
        ttsManager.openSystemTtsSettings()
    }

    fun openSupport() {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://sociabuzz.com/rumislow/tribe")).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching {
            getApplication<Application>().startActivity(intent)
        }
    }

    private fun emitMessage(message: String) {
        _events.tryEmit(message)
    }

    override fun onCleared() {
        super.onCleared()
        audioPlayer.stop()
        ttsManager.release()
    }
}
