package com.padseai.assistant.voice

import java.text.Normalizer
import java.util.Locale

object VoiceCommandParser {
    enum class Action {
        BACK, HOME, RECENTS, NOTIFICATIONS, QUICK_SETTINGS, SCROLL_DOWN, SCROLL_UP,
        VOLUME_UP, VOLUME_DOWN, MUTE, OPEN_YOUTUBE, OPEN_BROWSER, OPEN_SETTINGS, UNKNOWN
    }
    data class Result(val action: Action, val message: String)

    fun parse(input: String): Result {
        val text = Normalizer.normalize(input.lowercase(Locale("id", "ID")), Normalizer.Form.NFD)
            .replace(Regex("\\p{Mn}+"), "")
            .replace(Regex("[^a-z0-9 ]"), " ")
            .replace(Regex("\\s+"), " ").trim()

        return when {
            text.contains("youtube") || text == "buka video" -> Result(Action.OPEN_YOUTUBE, "Membuka YouTube.")
            text.contains("browser") || text.contains("internet") || text == "buka chrome" -> Result(Action.OPEN_BROWSER, "Membuka browser.")
            text.contains("pengaturan") || text.contains("setting") -> Result(Action.OPEN_SETTINGS, "Membuka pengaturan.")
            text.contains("volume") && (text.contains("naik") || text.contains("besar") || text.contains("keras")) -> Result(Action.VOLUME_UP, "Menaikkan volume.")
            text.contains("volume") && (text.contains("turun") || text.contains("kecil") || text.contains("pelan")) -> Result(Action.VOLUME_DOWN, "Menurunkan volume.")
            text.contains("diamkan") || text.contains("senyap") || text == "mute" -> Result(Action.MUTE, "Mengaktifkan senyap.")
            text.contains("notifikasi") || text == "buka pemberitahuan" -> Result(Action.NOTIFICATIONS, "Membuka panel notifikasi.")
            text.contains("pengaturan cepat") || text.contains("quick settings") -> Result(Action.QUICK_SETTINGS, "Membuka pengaturan cepat.")
            text.contains("aplikasi terakhir") || text.contains("aplikasi recent") || text == "recent" -> Result(Action.RECENTS, "Menampilkan aplikasi terbaru.")
            text == "kembali" || text == "mundur" || text == "balik" -> Result(Action.BACK, "Kembali satu langkah.")
            text.contains("layar utama") || text == "beranda" || text == "ke home" -> Result(Action.HOME, "Kembali ke layar utama.")
            text.contains("scroll bawah") || text.contains("gulir bawah") || text == "turun" -> Result(Action.SCROLL_DOWN, "Menggulir ke bawah.")
            text.contains("scroll atas") || text.contains("gulir atas") || text == "naik" -> Result(Action.SCROLL_UP, "Menggulir ke atas.")
            else -> Result(Action.UNKNOWN, "Perintah belum dikenali. Coba kalimat yang lebih sederhana.")
        }
    }
}
