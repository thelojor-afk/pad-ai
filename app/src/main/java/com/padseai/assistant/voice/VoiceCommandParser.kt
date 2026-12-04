package com.padseai.assistant.voice

import java.text.Normalizer
import java.util.Locale

object VoiceCommandParser {
    enum class Action { BACK, HOME, SCROLL_DOWN, SCROLL_UP, OPEN_YOUTUBE, OPEN_BROWSER, OPEN_SETTINGS, UNKNOWN }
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
            text == "kembali" || text == "mundur" || text == "balik" -> Result(Action.BACK, "Kembali satu langkah.")
            text.contains("layar utama") || text == "beranda" || text == "ke home" -> Result(Action.HOME, "Kembali ke layar utama.")
            text.contains("scroll bawah") || text.contains("gulir bawah") || text.contains("turun") -> Result(Action.SCROLL_DOWN, "Menggulir ke bawah.")
            text.contains("scroll atas") || text.contains("gulir atas") || text.contains("naik") -> Result(Action.SCROLL_UP, "Menggulir ke atas.")
            else -> Result(Action.UNKNOWN, "Perintah belum dikenali. Coba kalimat yang lebih sederhana.")
        }
    }
}
