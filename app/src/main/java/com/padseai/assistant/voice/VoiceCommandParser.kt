package com.padseai.assistant.voice

import java.text.Normalizer
import java.util.Locale

object VoiceCommandParser {
    enum class Action {
        BACK, HOME, RECENTS, NOTIFICATIONS, QUICK_SETTINGS, SCROLL_DOWN, SCROLL_UP,
        READ_SCREEN, VOLUME_UP, VOLUME_DOWN, MUTE, UNMUTE, OPEN_YOUTUBE, OPEN_BROWSER, OPEN_SETTINGS, UNKNOWN
    }

    data class Result(val action: Action, val message: String)

    fun parse(input: String): Result {
        var text = Normalizer.normalize(input.lowercase(Locale("id", "ID")), Normalizer.Form.NFD)
            .replace(Regex("""\p{Mn}+"""), "")
            .replace(Regex("[^a-z0-9 ]"), " ")
            .replace(Regex("""\s+"""), " ")
            .trim()

        var changed: Boolean
        do {
            changed = false
            for (prefix in listOf("tolong ", "silakan ", "coba ", "mohon ")) {
                if (text.startsWith(prefix)) {
                    text = text.removePrefix(prefix).trim()
                    changed = true
                    break
                }
            }
        } while (changed)
        text = text.removeSuffix(" dong").removeSuffix(" ya").trim()

        return when {
            text in setOf("bacakan layar", "bacakan isi layar", "baca layar", "baca isi layar", "bacakan halaman") ->
                Result(Action.READ_SCREEN, "Membacakan teks yang terlihat di layar.")
            text.matches(Regex("(buka|jalankan|putar) (youtube|video)")) ->
                Result(Action.OPEN_YOUTUBE, "Membuka YouTube.")
            text.matches(Regex("(buka|jalankan) (browser|chrome|internet)")) ->
                Result(Action.OPEN_BROWSER, "Membuka browser.")
            text == "buka pengaturan cepat" || text == "tampilkan pengaturan cepat" || text == "quick settings" ->
                Result(Action.QUICK_SETTINGS, "Membuka pengaturan cepat.")
            text == "buka pengaturan" || text == "buka setelan" || text == "buka setting" ->
                Result(Action.OPEN_SETTINGS, "Membuka pengaturan.")
            text in setOf("naikkan volume", "besarkan volume", "keraskan suara", "volume naik", "volume tambah", "naikkan suara", "besarkan suara") ->
                Result(Action.VOLUME_UP, "Menaikkan volume.")
            text in setOf("turunkan volume", "kecilkan volume", "pelankan suara", "volume turun", "volume kurang", "kecilkan suara", "pelankan volume") ->
                Result(Action.VOLUME_DOWN, "Menurunkan volume.")
            text in setOf("senyapkan", "diamkan", "matikan suara", "matikan volume", "suara mati", "mute") ->
                Result(Action.MUTE, "Mengaktifkan senyap.")
            text in setOf("bunyikan", "hidupkan suara", "aktifkan suara", "nyalakan suara", "unmute") ->
                Result(Action.UNMUTE, "Mengaktifkan suara kembali.")
            text in setOf("buka notifikasi", "tampilkan notifikasi", "buka pemberitahuan") ->
                Result(Action.NOTIFICATIONS, "Membuka panel notifikasi.")
            text in setOf("tampilkan aplikasi terakhir", "buka aplikasi terakhir", "aplikasi terakhir", "recent apps") ->
                Result(Action.RECENTS, "Menampilkan aplikasi terbaru.")
            text in setOf("kembali", "mundur", "balik", "kembali satu langkah") ->
                Result(Action.BACK, "Kembali satu langkah.")
            text in setOf("ke layar utama", "layar utama", "beranda", "ke home", "pulang") ->
                Result(Action.HOME, "Kembali ke layar utama.")
            text in setOf("scroll bawah", "scroll ke bawah", "gulir bawah", "gulir ke bawah", "turun halaman") ->
                Result(Action.SCROLL_DOWN, "Menggulir ke bawah.")
            text in setOf("scroll atas", "scroll ke atas", "gulir atas", "gulir ke atas", "naik halaman") ->
                Result(Action.SCROLL_UP, "Menggulir ke atas.")
            else -> Result(Action.UNKNOWN, "Perintah belum dikenali. Coba ucapkan perintah yang tersedia.")
        }
    }
}
