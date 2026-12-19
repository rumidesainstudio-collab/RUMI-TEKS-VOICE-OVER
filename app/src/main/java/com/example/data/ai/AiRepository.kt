package com.example.data.ai

import com.example.data.model.AppLanguage
import com.example.data.model.VoiceVibe
import kotlinx.coroutines.delay

data class TranslationResult(
    val translatedText: String,
    val isPlaceholder: Boolean,
    val fromOfflineDictionary: Boolean,
    val notice: String? = null
)

data class VibeSuggestionResult(
    val suggestedVibe: VoiceVibe,
    val reason: String,
    val isPlaceholder: Boolean
)

/**
 * Single AI boundary interface for translation and voice-direction features.
 * When Firebase AI Logic is enabled, replace [PlaceholderAiRepository] with a
 * Firebase-backed implementation.
 */
interface AiRepository {
    val isAiConnected: Boolean

    suspend fun translateText(
        text: String,
        sourceLang: AppLanguage,
        targetLang: AppLanguage
    ): TranslationResult

    suspend fun suggestVibe(text: String): VibeSuggestionResult
}

/**
 * Offline placeholder implementation used when Firebase setup has been declined.
 * Provides real sample phrases for common Indonesian expressions across Nusantara,
 * Asian, and European languages, and clearly labeled placeholder responses for
 * arbitrary free-form text.
 */
class PlaceholderAiRepository : AiRepository {
    override val isAiConnected: Boolean = false

    override suspend fun translateText(
        text: String,
        sourceLang: AppLanguage,
        targetLang: AppLanguage
    ): TranslationResult {
        delay(280L)
        val trimmed = text.trim()
        if (trimmed.isEmpty()) {
            return TranslationResult(
                translatedText = "",
                isPlaceholder = false,
                fromOfflineDictionary = false
            )
        }
        if (sourceLang.code == targetLang.code) {
            return TranslationResult(
                translatedText = trimmed,
                isPlaceholder = false,
                fromOfflineDictionary = true,
                notice = "Bahasa sumber dan tujuan sama."
            )
        }

        val normalized = trimmed.lowercase().trimEnd('.', '!', '?')
        val dictEntry = OFFLINE_PHRASE_BOOK.entries.firstOrNull { (key, _) ->
            normalized == key || (normalized.length <= 40 && normalized.contains(key))
        }

        val dictHit = dictEntry?.value?.get(targetLang.code)
        if (dictHit != null && normalized == dictEntry.key) {
            return TranslationResult(
                translatedText = dictHit,
                isPlaceholder = true,
                fromOfflineDictionary = true,
                notice = FIREBASE_NOTICE
            )
        }

        val samplePrefix = dictHit ?: buildSamplePreview(trimmed, targetLang)
        return TranslationResult(
            translatedText = samplePrefix,
            isPlaceholder = true,
            fromOfflineDictionary = dictHit != null,
            notice = FIREBASE_NOTICE
        )
    }

    override suspend fun suggestVibe(text: String): VibeSuggestionResult {
        val lower = text.lowercase()
        val vibe = when {
            lower.contains("selamat datang") || lower.contains("halo") || lower.contains("bahagia") -> VoiceVibe.CERIA
            lower.contains("semangat") || lower.contains("bangkit") || lower.contains("ayo") || lower.contains("berhasil") -> VoiceVibe.SEMANGAT
            lower.contains("pemirsa") || lower.contains("berita") || lower.contains("laporan") || lower.contains("hari ini di") -> VoiceVibe.BERITA
            lower.contains("sedih") || lower.contains("rindu") || lower.contains("kehilangan") || lower.contains("duka") -> VoiceVibe.SEDIH
            lower.contains("tenang") || lower.contains("malam") || lower.contains("damai") || lower.contains("alam") -> VoiceVibe.TENANG
            lower.contains("penting") || lower.contains("perhatian") || lower.contains("resmi") -> VoiceVibe.SERIUS
            lower.contains("sayang") || lower.contains("bisik") || lower.contains("lembut") -> VoiceVibe.LEMBUT
            else -> VoiceVibe.NETRAL
        }
        return VibeSuggestionResult(
            suggestedVibe = vibe,
            reason = "Saran offline (${vibe.label}) — analisis emosi AI penuh memerlukan Firebase.",
            isPlaceholder = true
        )
    }

    private fun buildSamplePreview(text: String, targetLang: AppLanguage): String {
        val sampleLine = SAMPLE_GREETINGS[targetLang.code]
            ?: "Sample translation preview (${targetLang.nameId})"
        return "[Contoh Terjemahan Offline → ${targetLang.nameId}]\n$sampleLine\n\n(Teks asli: ${text.take(120)}${if (text.length > 120) "…" else ""})"
    }

    companion object {
        const val FIREBASE_NOTICE =
            "Fitur AI (terjemahan penuh & suara neural) memerlukan Firebase. Saat ini menampilkan contoh respons offline."

        private val SAMPLE_GREETINGS: Map<String, String> = mapOf(
            "id" to "Halo, selamat datang di SuaraNusa. Semoga harimu menyenangkan!",
            "jv" to "Sugeng rawuh ing SuaraNusa. Mugi dinten panjenengan tansah rahayu lan bungah!",
            "su" to "Wilujeng sumping di SuaraNusa. Mugia dinten anjeun pinuh ku kabagjaan!",
            "ms" to "Helo, selamat datang ke SuaraNusa. Semoga hari anda menyeronokkan!",
            "en-US" to "Hello, welcome to SuaraNusa. Wishing you a wonderful day ahead!",
            "en-GB" to "Hello, welcome to SuaraNusa. I hope you have a lovely day!",
            "ja" to "こんにちは、SuaraNusaへようこそ。素敵な一日をお過ごしください。",
            "ko" to "안녕하세요, SuaraNusa에 오신 것을 환영합니다. 좋은 하루 보내세요!",
            "zh" to "你好，欢迎来到 SuaraNusa。祝你今天愉快！",
            "ar" to "مرحبًا بكم في SuaraNusa. أتمنى لكم يومًا سعيدًا!",
            "hi" to "नमस्ते, SuaraNusa में आपका स्वागत है। आपका दिन शुभ हो!",
            "th" to "สวัสดี ยินดีต้อนรับสู่ SuaraNusa ขอให้เป็นวันที่ดีนะ!",
            "vi" to "Xin chào, chào mừng bạn đến với SuaraNusa. Chúc bạn một ngày tốt lành!",
            "tl" to "Kumusta, maligayang pagdating sa SuaraNusa. Magandang araw sa iyo!",
            "tr" to "Merhaba, SuaraNusa'ya hoş geldiniz. Harika bir gün dilerim!",
            "fr" to "Bonjour, bienvenue sur SuaraNusa. Je vous souhaite une excellente journée !",
            "de" to "Hallo, willkommen bei SuaraNusa. Ich wünsche Ihnen einen wunderbaren Tag!",
            "es" to "Hola, bienvenido a SuaraNusa. ¡Te deseo un día maravilloso!",
            "it" to "Ciao, benvenuto su SuaraNusa. Ti auguro una splendida giornata!",
            "pt" to "Olá, bem-vindo ao SuaraNusa. Desejo um ótimo dia!",
            "nl" to "Hallo, welkom bij SuaraNusa. Ik wens je een fijne dag!",
            "ru" to "Привет, добро пожаловать в SuaraNusa. Желаю вам прекрасного дня!",
            "pl" to "Cześć, witamy w SuaraNusa. Życzę wspaniałego dnia!",
            "sv" to "Hej, välkommen till SuaraNusa. Ha en underbar dag!",
            "el" to "Γεια σας, καλώς ήρθατε στο SuaraNusa. Καλή σας μέρα!",
            "uk" to "Вітаємо у SuaraNusa. Бажаємо чудового дня!"
        )

        val QUICK_PHRASES = listOf(
            "Halo, apa kabar?",
            "Selamat pagi",
            "Terima kasih banyak",
            "Selamat datang",
            "Sampai jumpa lagi",
            "Apa yang bisa saya bantu?"
        )

        private val OFFLINE_PHRASE_BOOK: Map<String, Map<String, String>> = mapOf(
            "halo, apa kabar" to mapOf(
                "jv" to "Halo, pripun kabare? Mugi tansah pinaringan sehat.",
                "su" to "Halo, kumaha damang? Mugia sehat salamina.",
                "ms" to "Helo, apa khabar?",
                "en-US" to "Hello, how are you?",
                "en-GB" to "Hello, how are you doing?",
                "ja" to "こんにちは、お元気ですか？",
                "ko" to "안녕하세요, 잘 지내세요?",
                "zh" to "你好，你最近怎么样？",
                "ar" to "مرحبًا، كيف حالك؟",
                "hi" to "नमस्ते, आप कैसे हैं?",
                "th" to "สวัสดี สบายดีไหม",
                "vi" to "Xin chào, bạn khỏe không?",
                "tl" to "Kumusta, kumusta ka na?",
                "tr" to "Merhaba, nasılsın?",
                "fr" to "Bonjour, comment allez-vous ?",
                "de" to "Hallo, wie geht es dir?",
                "es" to "Hola, ¿cómo estás?",
                "it" to "Ciao, come stai?",
                "pt" to "Olá, tudo bem?",
                "nl" to "Hallo, hoe gaat het?",
                "ru" to "Привет, как дела?",
                "pl" to "Cześć, jak się masz?",
                "sv" to "Hej, hur mår du?",
                "el" to "Γεια σου, τι κάνεις;",
                "uk" to "Привіт, як справи?"
            ),
            "selamat pagi" to mapOf(
                "jv" to "Sugeng enjang!",
                "su" to "Wilujeng énjing!",
                "ms" to "Selamat pagi!",
                "en-US" to "Good morning!",
                "en-GB" to "Good morning!",
                "ja" to "おはようございます。",
                "ko" to "좋은 아침이에요!",
                "zh" to "早上好！",
                "ar" to "صباح الخير!",
                "hi" to "सुप्रभात!",
                "th" to "สวัสดีตอนเช้า",
                "vi" to "Chào buổi sáng!",
                "tl" to "Magandang umaga!",
                "tr" to "Günaydın!",
                "fr" to "Bonjour !",
                "de" to "Guten Morgen!",
                "es" to "¡Buenos días!",
                "it" to "Buongiorno!",
                "pt" to "Bom dia!",
                "nl" to "Goedemorgen!",
                "ru" to "Доброе утро!",
                "pl" to "Dzień dobry!",
                "sv" to "God morgon!",
                "el" to "Καλημέρα!",
                "uk" to "Доброго ранку!"
            ),
            "terima kasih banyak" to mapOf(
                "jv" to "Matur nuwun sanget.",
                "su" to "Hatur nuhun pisan.",
                "ms" to "Terima kasih banyak.",
                "en-US" to "Thank you very much!",
                "en-GB" to "Thank you very much indeed!",
                "ja" to "本当にありがとうございます。",
                "ko" to "정말 감사합니다.",
                "zh" to "非常感谢！",
                "ar" to "شكرًا جزيلاً!",
                "hi" to "बहुत बहुत धन्यवाद!",
                "th" to "ขอบคุณมากครับ",
                "vi" to "Cảm ơn bạn rất nhiều!",
                "tl" to "Maraming salamat!",
                "tr" to "Çok teşekkür ederim!",
                "fr" to "Merci beaucoup !",
                "de" to "Vielen Dank!",
                "es" to "¡Muchas gracias!",
                "it" to "Grazie mille!",
                "pt" to "Muito obrigado!",
                "nl" to "Hartelijk dank!",
                "ru" to "Большое спасибо!",
                "pl" to "Dziękuję bardzo!",
                "sv" to "Tack så mycket!",
                "el" to "Ευχαριστώ πολύ!",
                "uk" to "Дуже дякую!"
            ),
            "selamat datang" to mapOf(
                "jv" to "Sugeng rawuh!",
                "su" to "Wilujeng sumping!",
                "ms" to "Selamat datang!",
                "en-US" to "Welcome!",
                "en-GB" to "Welcome!",
                "ja" to "ようこそ！",
                "ko" to "환영합니다!",
                "zh" to "欢迎！",
                "ar" to "أهلاً وسهلاً!",
                "hi" to "आपका स्वागत है!",
                "th" to "ยินดีต้อนรับ",
                "vi" to "Chào mừng!",
                "tl" to "Maligayang pagdating!",
                "tr" to "Hoş geldiniz!",
                "fr" to "Bienvenue !",
                "de" to "Willkommen!",
                "es" to "¡Bienvenido!",
                "it" to "Benvenuto!",
                "pt" to "Bem-vindo!",
                "nl" to "Welkom!",
                "ru" to "Добро пожаловать!",
                "pl" to "Witamy!",
                "sv" to "Välkommen!",
                "el" to "Καλώς ήρθατε!",
                "uk" to "Ласкаво просимо!"
            ),
            "sampai jumpa lagi" to mapOf(
                "jv" to "Ngantos pepanggihan malih.",
                "su" to "Dugi ka patepang deui.",
                "ms" to "Jumpa lagi!",
                "en-US" to "See you again soon!",
                "en-GB" to "See you again!",
                "ja" to "また会いましょう！",
                "ko" to "다음에 또 만나요!",
                "zh" to "再见，下次见！",
                "ar" to "إلى اللقاء قريبًا!",
                "hi" to "फिर मिलेंगे!",
                "th" to "แล้วพบกันใหม่นะ",
                "vi" to "Hẹn gặp lại bạn!",
                "tl" to "Hanggang sa muli!",
                "tr" to "Tekrar görüşmek üzere!",
                "fr" to "À bientôt !",
                "de" to "Bis bald!",
                "es" to "¡Hasta pronto!",
                "it" to "A presto!",
                "pt" to "Até logo!",
                "nl" to "Tot ziens!",
                "ru" to "До скорой встречи!",
                "pl" to "Do zobaczenia!",
                "sv" to "Vi ses snart!",
                "el" to "Τα λέμε σύντομα!",
                "uk" to "До зустрічі!"
            ),
            "apa yang bisa saya bantu" to mapOf(
                "jv" to "Wonten ingkang saged kula rencangi?",
                "su" to "Aya naon anu tiasa abdi bantosan?",
                "ms" to "Apa yang boleh saya bantu?",
                "en-US" to "How can I help you?",
                "en-GB" to "How may I help you?",
                "ja" to "何かお手伝いできますか？",
                "ko" to "무엇을 도와드릴까요?",
                "zh" to "请问有什么可以帮到您？",
                "ar" to "كيف يمكنني مساعدتك؟",
                "hi" to "मैं आपकी क्या मदद कर सकता हूँ?",
                "th" to "มีอะไรให้ฉันช่วยไหม",
                "vi" to "Tôi có thể giúp gì cho bạn?",
                "tl" to "Paano kita matutulungan?",
                "tr" to "Size nasıl yardımcı olabilirim?",
                "fr" to "Comment puis-je vous aider ?",
                "de" to "Wie kann ich Ihnen helfen?",
                "es" to "¿En qué puedo ayudarte?",
                "it" to "Come posso aiutarti?",
                "pt" to "Como posso ajudar?",
                "nl" to "Hoe kan ik je helpen?",
                "ru" to "Чем я могу вам помочь?",
                "pl" to "W czym mogę pomóc?",
                "sv" to "Hur kan jag hjälpa dig?",
                "el" to "Πώς μπορώ να σας βοηθήσω;",
                "uk" to "Чим я можу допомогти?"
            )
        )
    }
}
