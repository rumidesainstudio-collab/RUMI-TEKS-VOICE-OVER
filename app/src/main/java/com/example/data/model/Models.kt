package com.example.data.model

import androidx.compose.ui.graphics.Color
import com.example.ui.theme.VibeBerita
import com.example.ui.theme.VibeCeria
import com.example.ui.theme.VibeLembut
import com.example.ui.theme.VibeNetral
import com.example.ui.theme.VibeSedih
import com.example.ui.theme.VibeSemangat
import com.example.ui.theme.VibeSerius
import com.example.ui.theme.VibeTenang

enum class VoiceGender(
    val id: String,
    val label: String,
    val personaName: String,
    val subtitle: String,
    val basePitchMultiplier: Float,
    val baseSpeedMultiplier: Float
) {
    FEMALE(
        id = "FEMALE",
        label = "Wanita",
        personaName = "Nadia",
        subtitle = "Hangat, jernih & ekspresif",
        basePitchMultiplier = 1.08f,
        baseSpeedMultiplier = 1.0f
    ),
    MALE(
        id = "MALE",
        label = "Pria",
        personaName = "Arga",
        subtitle = "Mantap, rendah & berwibawa",
        basePitchMultiplier = 0.80f,
        baseSpeedMultiplier = 0.96f
    );

    companion object {
        fun fromId(id: String): VoiceGender = entries.firstOrNull { it.id == id } ?: FEMALE
    }
}

enum class VoiceVibe(
    val id: String,
    val label: String,
    val description: String,
    val pitchDelta: Float,
    val speedDelta: Float,
    val accentColor: Color
) {
    NETRAL("NETRAL", "Netral", "Alami & seimbang", 0.0f, 0.0f, VibeNetral),
    CERIA("CERIA", "Ceria", "Ramah & berenergi", 0.14f, 0.08f, VibeCeria),
    SEMANGAT("SEMANGAT", "Semangat", "Lantang & penuh motivasi", 0.10f, 0.16f, VibeSemangat),
    TENANG("TENANG", "Tenang", "Santai & menenangkan", -0.06f, -0.14f, VibeTenang),
    SEDIH("SEDIH", "Sedih", "Mendalam & melankolis", -0.12f, -0.18f, VibeSedih),
    SERIUS("SERIUS", "Serius", "Tegas & profesional", -0.10f, -0.06f, VibeSerius),
    LEMBUT("LEMBUT", "Lembut", "Pelan & intim", 0.04f, -0.16f, VibeLembut),
    BERITA("BERITA", "Berita", "Jelas & ritmis ala penyiar", -0.03f, 0.06f, VibeBerita);

    companion object {
        fun fromId(id: String): VoiceVibe = entries.firstOrNull { it.id == id } ?: NETRAL
    }
}

enum class LanguageRegion(val label: String) {
    NUSANTARA("Nusantara"),
    ASIA("Asia"),
    EROPA("Eropa")
}

data class AppLanguage(
    val code: String,
    val localeTag: String,
    val fallbackLocaleTag: String,
    val nameId: String,
    val nativeName: String,
    val region: LanguageRegion,
    val flagEmoji: String
)

object SupportedLanguages {
    val ALL: List<AppLanguage> = listOf(
        // Nusantara & Daerah
        AppLanguage("id", "id-ID", "id-ID", "Indonesia", "Bahasa Indonesia", LanguageRegion.NUSANTARA, "ID"),
        AppLanguage("jv", "jv-ID", "id-ID", "Jawa", "Basa Jawa", LanguageRegion.NUSANTARA, "JV"),
        AppLanguage("su", "su-ID", "id-ID", "Sunda", "Basa Sunda", LanguageRegion.NUSANTARA, "SU"),
        AppLanguage("ms", "ms-MY", "id-ID", "Melayu", "Bahasa Melayu", LanguageRegion.NUSANTARA, "MY"),
        // Asia
        AppLanguage("en-US", "en-US", "en-US", "Inggris (AS)", "English (US)", LanguageRegion.EROPA, "US"),
        AppLanguage("en-GB", "en-GB", "en-US", "Inggris (UK)", "English (UK)", LanguageRegion.EROPA, "GB"),
        AppLanguage("ja", "ja-JP", "ja-JP", "Jepang", "日本語", LanguageRegion.ASIA, "JP"),
        AppLanguage("ko", "ko-KR", "ko-KR", "Korea", "한국어", LanguageRegion.ASIA, "KR"),
        AppLanguage("zh", "zh-CN", "zh-CN", "Mandarin", "中文 (简体)", LanguageRegion.ASIA, "CN"),
        AppLanguage("ar", "ar-SA", "ar-SA", "Arab", "العربية", LanguageRegion.ASIA, "SA"),
        AppLanguage("hi", "hi-IN", "hi-IN", "Hindi", "हिन्दी", LanguageRegion.ASIA, "IN"),
        AppLanguage("th", "th-TH", "th-TH", "Thailand", "ไทย", LanguageRegion.ASIA, "TH"),
        AppLanguage("vi", "vi-VN", "vi-VN", "Vietnam", "Tiếng Việt", LanguageRegion.ASIA, "VN"),
        AppLanguage("tl", "fil-PH", "id-ID", "Filipino", "Tagalog", LanguageRegion.ASIA, "PH"),
        AppLanguage("tr", "tr-TR", "tr-TR", "Turki", "Türkçe", LanguageRegion.ASIA, "TR"),
        // Eropa
        AppLanguage("fr", "fr-FR", "fr-FR", "Prancis", "Français", LanguageRegion.EROPA, "FR"),
        AppLanguage("de", "de-DE", "de-DE", "Jerman", "Deutsch", LanguageRegion.EROPA, "DE"),
        AppLanguage("es", "es-ES", "es-ES", "Spanyol", "Español", LanguageRegion.EROPA, "ES"),
        AppLanguage("it", "it-IT", "it-IT", "Italia", "Italiano", LanguageRegion.EROPA, "IT"),
        AppLanguage("pt", "pt-PT", "pt-BR", "Portugis", "Português", LanguageRegion.EROPA, "PT"),
        AppLanguage("nl", "nl-NL", "nl-NL", "Belanda", "Nederlands", LanguageRegion.EROPA, "NL"),
        AppLanguage("ru", "ru-RU", "ru-RU", "Rusia", "Русский", LanguageRegion.EROPA, "RU"),
        AppLanguage("pl", "pl-PL", "pl-PL", "Polandia", "Polski", LanguageRegion.EROPA, "PL"),
        AppLanguage("sv", "sv-SE", "sv-SE", "Swedia", "Svenska", LanguageRegion.EROPA, "SE"),
        AppLanguage("el", "el-GR", "el-GR", "Yunani", "Ελληνικά", LanguageRegion.EROPA, "GR"),
        AppLanguage("uk", "uk-UA", "ru-RU", "Ukraina", "Українська", LanguageRegion.EROPA, "UA")
    )

    val DEFAULT: AppLanguage = ALL.first()

    fun findByCode(code: String): AppLanguage =
        ALL.firstOrNull { it.code.equals(code, ignoreCase = true) } ?: DEFAULT
}

enum class Mp3Quality(val kbps: Int, val label: String, val detail: String) {
    COMPACT(64, "64 kbps", "Hemat ukuran file"),
    STANDARD(128, "128 kbps", "Seimbang & jernih"),
    HIGH(192, "192 kbps", "Kualitas studio");

    companion object {
        fun fromKbps(kbps: Int): Mp3Quality = entries.firstOrNull { it.kbps == kbps } ?: STANDARD
    }
}

data class StudioSampleText(
    val title: String,
    val vibe: VoiceVibe,
    val text: String
)

object SamplePrompts {
    val LIST = listOf(
        StudioSampleText(
            title = "Sapaan Podcast",
            vibe = VoiceVibe.CERIA,
            text = "Halo semuanya! Selamat datang kembali di ruang cerita Nusantara. Hari ini kita akan membahas perjalanan seru menikmati pagi yang hangat dengan secangkir kopi dan semangat baru. Mari kita mulai!"
        ),
        StudioSampleText(
            title = "Narasi Dokumenter",
            vibe = VoiceVibe.TENANG,
            text = "Di antara kabut tipis pegunungan dan deburan ombak samudra, kepulauan Indonesia menyimpan ribuan bahasa dan tradisi yang terus hidup dari generasi ke generasi."
        ),
        StudioSampleText(
            title = "Berita Singkat",
            vibe = VoiceVibe.BERITA,
            text = "Selamat pagi pemirsa. Perkembangan teknologi suara digital kini semakin memudahkan kreator konten di seluruh tanah air untuk memproduksi narasi audio berkualitas tinggi langsung dari ponsel."
        ),
        StudioSampleText(
            title = "Motivasi Pagi",
            vibe = VoiceVibe.SEMANGAT,
            text = "Jangan pernah meremehkan langkah kecil yang kamu ambil hari ini! Konsistensi, keberanian, dan kerja keras akan membawamu jauh melampaui batas yang pernah kamu bayangkan. Terus melangkah maju!"
        )
    )
}
