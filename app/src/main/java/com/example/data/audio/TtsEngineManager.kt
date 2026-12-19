package com.example.data.audio

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import androidx.core.content.FileProvider
import com.example.data.model.AppLanguage
import com.example.data.model.VoiceGender
import com.example.data.model.VoiceVibe
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

sealed interface TtsInitStatus {
    data object Initializing : TtsInitStatus
    data class Ready(val voiceCount: Int, val hasIndonesian: Boolean, val installedLocales: Set<String>) : TtsInitStatus
    data class Error(val message: String) : TtsInitStatus
}

data class LiveSpeechState(
    val isSpeaking: Boolean = false,
    val currentChunk: Int = 0,
    val totalChunks: Int = 0,
    val currentSnippet: String = ""
)

data class Mp3ExportResult(
    val file: File,
    val fileSizeBytes: Long,
    val durationMs: Long,
    val chunkCount: Int
)

class TtsEngineManager(private val context: Context) {

    private var tts: TextToSpeech? = null
    private val initDeferred = CompletableDeferred<Boolean>()

    private val _initStatus = MutableStateFlow<TtsInitStatus>(TtsInitStatus.Initializing)
    val initStatus: StateFlow<TtsInitStatus> = _initStatus.asStateFlow()

    private val _liveSpeechState = MutableStateFlow(LiveSpeechState())
    val liveSpeechState: StateFlow<LiveSpeechState> = _liveSpeechState.asStateFlow()

    private var onCompleteCallback: (() -> Unit)? = null
    private var activeChunksCount = 0
    private var completedChunksCount = 0
    private var currentChunkTexts: List<String> = emptyList()
    private val synthesisWaiters = mutableMapOf<String, CompletableDeferred<Result<Unit>>>()

    init {
        initializeEngine()
    }

    private fun initializeEngine() {
        try {
            tts = TextToSpeech(context.applicationContext) { status ->
                if (status == TextToSpeech.SUCCESS) {
                    val engine = tts
                    if (engine != null) {
                        engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                            override fun onStart(utteranceId: String?) {
                                if (utteranceId != null && utteranceId.startsWith("play_")) {
                                    val idx = utteranceId.removePrefix("play_").substringBefore("_").toIntOrNull() ?: 0
                                    _liveSpeechState.value = LiveSpeechState(
                                        isSpeaking = true,
                                        currentChunk = idx + 1,
                                        totalChunks = activeChunksCount,
                                        currentSnippet = currentChunkTexts.getOrNull(idx).orEmpty().take(72)
                                    )
                                }
                            }

                            override fun onDone(utteranceId: String?) {
                                if (utteranceId == null) return
                                if (utteranceId.startsWith("syn_")) {
                                    synthesisWaiters.remove(utteranceId)?.complete(Result.success(Unit))
                                } else if (utteranceId.startsWith("play_")) {
                                    completedChunksCount++
                                    if (completedChunksCount >= activeChunksCount) {
                                        _liveSpeechState.value = LiveSpeechState()
                                        onCompleteCallback?.invoke()
                                    }
                                }
                            }

                            @Deprecated("Deprecated in Java")
                            override fun onError(utteranceId: String?) {
                                handleError(utteranceId, "Terjadi kesalahan saat memproses suara.")
                            }

                            override fun onError(utteranceId: String?, errorCode: Int) {
                                handleError(utteranceId, "Gagal sintesis suara (kode $errorCode).")
                            }

                            private fun handleError(utteranceId: String?, msg: String) {
                                if (utteranceId == null) return
                                if (utteranceId.startsWith("syn_")) {
                                    synthesisWaiters.remove(utteranceId)?.complete(Result.failure(IllegalStateException(msg)))
                                } else if (utteranceId.startsWith("play_")) {
                                    _liveSpeechState.value = LiveSpeechState()
                                    onCompleteCallback?.invoke()
                                }
                            }

                            override fun onStop(utteranceId: String?, interrupted: Boolean) {
                                if (utteranceId != null && utteranceId.startsWith("syn_")) {
                                    synthesisWaiters.remove(utteranceId)?.complete(
                                        Result.failure(IllegalStateException("Proses dibatalkan."))
                                    )
                                }
                            }
                        })

                        val indonesianLocale = Locale.forLanguageTag("id-ID")
                        val langResult = engine.isLanguageAvailable(indonesianLocale)
                        val voices = try { engine.voices.orEmpty() } catch (_: Exception) { emptySet() }
                        val locales = voices.map { it.locale.toLanguageTag() }.toSet()
                        val hasId = langResult >= TextToSpeech.LANG_AVAILABLE ||
                            locales.any { it.startsWith("id", ignoreCase = true) }
                        _initStatus.value = TtsInitStatus.Ready(
                            voiceCount = voices.size,
                            hasIndonesian = hasId,
                            installedLocales = locales
                        )
                        initDeferred.complete(true)
                    }
                } else {
                    _initStatus.value = TtsInitStatus.Error(
                        "Mesin suara perangkat belum siap. Pastikan layanan Text-to-Speech aktif."
                    )
                    initDeferred.complete(false)
                }
            }
        } catch (e: Exception) {
            _initStatus.value = TtsInitStatus.Error(
                e.localizedMessage ?: "Tidak dapat menginisialisasi Text-to-Speech."
            )
            initDeferred.complete(false)
        }
    }

    fun getAvailableVoicesSummary(): List<String> {
        val engine = tts ?: return emptyList()
        return try {
            engine.voices.orEmpty()
                .sortedBy { it.locale.displayName }
                .map { "${it.locale.displayLanguage} (${it.locale.toLanguageTag()}) • ${it.name}" }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun isLocaleInstalled(language: AppLanguage): Boolean {
        val engine = tts ?: return false
        return try {
            val res = engine.isLanguageAvailable(Locale.forLanguageTag(language.localeTag))
            res >= TextToSpeech.LANG_AVAILABLE
        } catch (_: Exception) {
            false
        }
    }

    private fun applyVoiceParameters(
        engine: TextToSpeech,
        language: AppLanguage,
        gender: VoiceGender,
        vibe: VoiceVibe,
        userSpeed: Float,
        userPitch: Float,
        offlineOnly: Boolean
    ): Boolean {
        val targetLocale = Locale.forLanguageTag(language.localeTag)
        val fallbackLocale = Locale.forLanguageTag(language.fallbackLocaleTag)
        val available = engine.isLanguageAvailable(targetLocale)
        val selectedLocale = when {
            available >= TextToSpeech.LANG_AVAILABLE -> targetLocale
            engine.isLanguageAvailable(fallbackLocale) >= TextToSpeech.LANG_AVAILABLE -> fallbackLocale
            else -> Locale.getDefault()
        }

        engine.language = selectedLocale

        val candidateVoice = selectBestVoice(engine, selectedLocale, gender, offlineOnly)
        if (candidateVoice != null) {
            try {
                engine.voice = candidateVoice
            } catch (_: Exception) {
                // Keep default locale voice
            }
        }

        // Acoustic gender + vibe modulation (noticeable even when device only installs 1 voice per locale)
        val hasDistinctGenderVoice = candidateVoice != null && detectGenderFromVoiceName(candidateVoice.name) == gender
        val genderPitchFactor = if (hasDistinctGenderVoice) 1.0f else gender.basePitchMultiplier
        val finalPitch = (userPitch * genderPitchFactor + vibe.pitchDelta).coerceIn(0.55f, 1.85f)
        val finalSpeed = (userSpeed * gender.baseSpeedMultiplier + vibe.speedDelta).coerceIn(0.5f, 2.0f)

        engine.setPitch(finalPitch)
        engine.setSpeechRate(finalSpeed)

        return selectedLocale.language == targetLocale.language
    }

    private fun selectBestVoice(
        engine: TextToSpeech,
        locale: Locale,
        gender: VoiceGender,
        offlineOnly: Boolean
    ): Voice? {
        val allVoices = try { engine.voices.orEmpty() } catch (_: Exception) { return null }
        val langVoices = allVoices.filter {
            it.locale.language.equals(locale.language, ignoreCase = true) &&
                (!offlineOnly || !it.isNetworkConnectionRequired)
        }.ifEmpty {
            allVoices.filter { it.locale.language.equals(locale.language, ignoreCase = true) }
        }
        if (langVoices.isEmpty()) return null

        val genderMatched = langVoices.firstOrNull { detectGenderFromVoiceName(it.name) == gender }
        if (genderMatched != null) return genderMatched

        // Sort deterministically so Male/Female always prefer opposite voices if multiple exist
        val sorted = langVoices.sortedBy { it.name }
        return if (gender == VoiceGender.FEMALE) sorted.first() else sorted.last()
    }

    private fun detectGenderFromVoiceName(name: String): VoiceGender? {
        val lower = name.lowercase(Locale.ROOT)
        return when {
            lower.contains("female") || lower.contains("woman") || lower.contains("wanita") ||
                lower.contains("dfz") || lower.contains("idc") || lower.contains("sfg") ||
                lower.contains("afm") || lower.contains("tpf") || lower.contains("fis") -> VoiceGender.FEMALE
            lower.contains("male") && !lower.contains("female") || lower.contains("man") && !lower.contains("woman") ||
                lower.contains("pria") || lower.contains("ide") || lower.contains("iom") ||
                lower.contains("iol") || lower.contains("iog") || lower.contains("tpd") -> VoiceGender.MALE
            else -> null
        }
    }

    suspend fun speakUnlimited(
        text: String,
        language: AppLanguage,
        gender: VoiceGender,
        vibe: VoiceVibe,
        speed: Float,
        pitch: Float,
        offlineOnly: Boolean,
        onComplete: () -> Unit = {}
    ): Result<Boolean> {
        val ready = initDeferred.await()
        val engine = tts
        if (!ready || engine == null) {
            return Result.failure(IllegalStateException("Mesin Text-to-Speech perangkat belum tersedia."))
        }
        val cleanText = applyVibeProsody(text.trim(), vibe)
        if (cleanText.isEmpty()) {
            return Result.failure(IllegalArgumentException("Masukkan teks terlebih dahulu."))
        }

        stop()
        val exactLocaleMatched = applyVoiceParameters(engine, language, gender, vibe, speed, pitch, offlineOnly)

        val chunks = splitIntoChunks(cleanText, maxChunkSize = 2600)
        currentChunkTexts = chunks
        activeChunksCount = chunks.size
        completedChunksCount = 0
        onCompleteCallback = onComplete

        _liveSpeechState.value = LiveSpeechState(
            isSpeaking = true,
            currentChunk = 1,
            totalChunks = chunks.size,
            currentSnippet = chunks.firstOrNull().orEmpty().take(72)
        )

        val sessionTag = UUID.randomUUID().toString().take(6)
        chunks.forEachIndexed { index, chunk ->
            val queueMode = if (index == 0) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD
            engine.speak(chunk, queueMode, null, "play_${index}_$sessionTag")
        }
        return Result.success(exactLocaleMatched)
    }

    fun stop() {
        tts?.stop()
        activeChunksCount = 0
        completedChunksCount = 0
        _liveSpeechState.value = LiveSpeechState()
    }

    suspend fun synthesizeToMp3(
        text: String,
        title: String,
        language: AppLanguage,
        gender: VoiceGender,
        vibe: VoiceVibe,
        speed: Float,
        pitch: Float,
        bitrateKbps: Int,
        offlineOnly: Boolean,
        onProgress: (Float, String) -> Unit = { _, _ -> }
    ): Result<Mp3ExportResult> = withContext(Dispatchers.IO) {
        val ready = initDeferred.await()
        val engine = tts
        if (!ready || engine == null) {
            return@withContext Result.failure(IllegalStateException("Mesin TTS belum siap."))
        }
        val cleanText = applyVibeProsody(text.trim(), vibe)
        if (cleanText.isEmpty()) {
            return@withContext Result.failure(IllegalArgumentException("Teks tidak boleh kosong."))
        }

        val tempDir = File(context.cacheDir, "audio_tmp").apply { mkdirs() }
        val outputDir = File(context.filesDir, "audio").apply { mkdirs() }
        val wavFiles = mutableListOf<File>()

        try {
            withContext(Dispatchers.Main) {
                engine.stop()
                applyVoiceParameters(engine, language, gender, vibe, speed, pitch, offlineOnly)
            }

            val chunks = splitIntoChunks(cleanText, maxChunkSize = 2400)
            chunks.forEachIndexed { idx, chunk ->
                onProgress(
                    (idx.toFloat() / chunks.size.toFloat()) * 0.65f,
                    "Mensintesis bagian ${idx + 1}/${chunks.size}..."
                )
                val utteranceId = "syn_${idx}_${UUID.randomUUID().toString().take(8)}"
                val wavFile = File(tempDir, "$utteranceId.wav")
                val deferred = CompletableDeferred<Result<Unit>>()
                synthesisWaiters[utteranceId] = deferred

                val queued = withContext(Dispatchers.Main) {
                    engine.synthesizeToFile(chunk, null, wavFile, utteranceId)
                }
                if (queued != TextToSpeech.SUCCESS) {
                    synthesisWaiters.remove(utteranceId)
                    return@withContext Result.failure(IllegalStateException("Gagal membuat audio WAV sementara."))
                }
                val result = deferred.await()
                if (result.isFailure) {
                    return@withContext Result.failure(result.exceptionOrNull() ?: IllegalStateException("Sintesis gagal."))
                }
                if (wavFile.exists() && wavFile.length() > 44L) {
                    wavFiles.add(wavFile)
                }
            }

            if (wavFiles.isEmpty()) {
                return@withContext Result.failure(IllegalStateException("File audio hasil sintesis kosong."))
            }

            val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            val safeTitle = title.replace(Regex("[^a-zA-Z0-9_-]"), "_").take(24).ifBlank { "audio" }
            val mp3File = File(outputDir, "SuaraNusa_${safeTitle}_$stamp.mp3")

            onProgress(0.70f, "Mengodekan ke format MP3 ($bitrateKbps kbps)...")
            val pauseMs = when (vibe) {
                VoiceVibe.TENANG, VoiceVibe.SEDIH, VoiceVibe.LEMBUT -> 360
                VoiceVibe.BERITA, VoiceVibe.SERIUS -> 250
                VoiceVibe.SEMANGAT, VoiceVibe.CERIA -> 180
                VoiceVibe.NETRAL -> 220
            }

            val durationMs = WavToMp3Encoder.encodeWavChunksToMp3(
                wavFiles = wavFiles,
                outputMp3 = mp3File,
                bitrateKbps = bitrateKbps,
                pauseMsBetweenChunks = pauseMs,
                title = title,
                onProgress = { encodeProgress ->
                    onProgress(0.70f + encodeProgress * 0.30f, "Menyimpan file MP3...")
                }
            )

            Result.success(
                Mp3ExportResult(
                    file = mp3File,
                    fileSizeBytes = mp3File.length(),
                    durationMs = durationMs,
                    chunkCount = chunks.size
                )
            )
        } catch (e: Exception) {
            Result.failure(e)
        } finally {
            wavFiles.forEach { it.delete() }
        }
    }

    /**
     * Copies a generated MP3 into public Music/SuaraNusa using MediaStore (zero permissions on API 29+).
     */
    suspend fun exportMp3ToPublicMusic(mp3File: File): Result<String> = withContext(Dispatchers.IO) {
        if (!mp3File.exists()) {
            return@withContext Result.failure(IllegalStateException("File MP3 tidak ditemukan."))
        }
        try {
            val fileName = mp3File.name
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Audio.Media.DISPLAY_NAME, fileName)
                    put(MediaStore.Audio.Media.MIME_TYPE, "audio/mpeg")
                    put(MediaStore.Audio.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MUSIC}/SuaraNusa")
                    put(MediaStore.Audio.Media.IS_PENDING, 1)
                }
                val resolver = context.contentResolver
                val uri = resolver.insert(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, values)
                    ?: return@withContext Result.failure(IllegalStateException("Gagal membuat entri MediaStore."))
                resolver.openOutputStream(uri)?.use { out ->
                    FileInputStream(mp3File).use { input -> input.copyTo(out) }
                }
                values.clear()
                values.put(MediaStore.Audio.Media.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
                Result.success("Music/SuaraNusa/$fileName")
            } else {
                @Suppress("DEPRECATION")
                val dir = File(
                    Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MUSIC),
                    "SuaraNusa"
                ).apply { mkdirs() }
                val dest = File(dir, fileName)
                FileInputStream(mp3File).use { input ->
                    FileOutputStream(dest).use { out -> input.copyTo(out) }
                }
                Result.success(dest.absolutePath)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun shareMp3File(mp3File: File) {
        if (!mp3File.exists()) return
        val uri: Uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            mp3File
        )
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "audio/mpeg"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val chooser = Intent.createChooser(shareIntent, "Bagikan audio MP3").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(chooser)
    }

    fun openSystemTtsSettings() {
        val intent = Intent("com.android.settings.TTS_SETTINGS").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
    }

    fun release() {
        tts?.stop()
        tts?.shutdown()
        tts = null
    }

    private fun applyVibeProsody(text: String, vibe: VoiceVibe): String {
        return when (vibe) {
            VoiceVibe.TENANG, VoiceVibe.SEDIH, VoiceVibe.LEMBUT ->
                text.replace(Regex(",\\s+"), ", ... ").replace(Regex("\\.\\s+"), ". ... ")
            VoiceVibe.BERITA, VoiceVibe.SERIUS ->
                text.replace(Regex("\\s*;\\s*"), ". ")
            else -> text
        }
    }

    companion object {
        /**
         * Splits unlimited-length text into safe TTS chunks without slicing words mid-syllable.
         */
        fun splitIntoChunks(text: String, maxChunkSize: Int = 2600): List<String> {
            val trimmed = text.trim()
            if (trimmed.length <= maxChunkSize) return listOf(trimmed)

            val result = mutableListOf<String>()
            val paragraphs = trimmed.split(Regex("\\n+"))
            val buffer = StringBuilder()

            fun flushBuffer() {
                val content = buffer.toString().trim()
                if (content.isNotEmpty()) result.add(content)
                buffer.clear()
            }

            for (para in paragraphs) {
                val cleanPara = para.trim()
                if (cleanPara.isEmpty()) continue
                if (cleanPara.length <= maxChunkSize) {
                    if (buffer.isNotEmpty() && buffer.length + cleanPara.length + 1 > maxChunkSize) {
                        flushBuffer()
                    }
                    if (buffer.isNotEmpty()) buffer.append(" ")
                    buffer.append(cleanPara)
                } else {
                    flushBuffer()
                    val sentences = cleanPara.split(Regex("(?<=[.!?])\\s+"))
                    for (sentence in sentences) {
                        if (sentence.length <= maxChunkSize) {
                            if (buffer.isNotEmpty() && buffer.length + sentence.length + 1 > maxChunkSize) {
                                flushBuffer()
                            }
                            if (buffer.isNotEmpty()) buffer.append(" ")
                            buffer.append(sentence)
                        } else {
                            flushBuffer()
                            val words = sentence.split(Regex("\\s+"))
                            for (word in words) {
                                if (buffer.isNotEmpty() && buffer.length + word.length + 1 > maxChunkSize) {
                                    flushBuffer()
                                }
                                if (buffer.isNotEmpty()) buffer.append(" ")
                                buffer.append(word)
                            }
                        }
                    }
                    flushBuffer()
                }
            }
            flushBuffer()
            return if (result.isEmpty()) listOf(trimmed.take(maxChunkSize)) else result
        }
    }
}
