package com.padseai.assistant.voice

import java.text.Normalizer
import java.util.Locale

object VoiceCommandParser {
    enum class Action {
        BACK, HOME, RECENTS, NOTIFICATIONS, QUICK_SETTINGS, SCROLL_DOWN, SCROLL_UP,
        READ_SCREEN, VOLUME_UP, VOLUME_DOWN, MUTE, UNMUTE, CALCULATE, CONVERT_UNITS, SAVE_NOTE, SHOW_NOTES, SET_TIMER, SET_ALARM, TRANSLATE, ASK_KNOWLEDGE,
        OPEN_YOUTUBE, OPEN_BROWSER, OPEN_SETTINGS,
        OPEN_CAMERA, OPEN_GALLERY, OPEN_CALCULATOR, OPEN_MAPS, OPEN_WHATSAPP, OPEN_FILES, OPEN_CLOCK,
        WIFI_SETTINGS, BLUETOOTH_SETTINGS, DISPLAY_SETTINGS, SOUND_SETTINGS,
        BATTERY_STATUS, SHOW_HELP, SHOW_TIME, SHOW_DATE, LIST_APPS, OPEN_APP, SET_VOLUME, UNKNOWN
    }

    data class Result(val action: Action, val message: String, val targetName: String? = null, val targetValue: Int? = null)

    fun parse(input: String): Result {
        var text = Normalizer.normalize(input.lowercase(Locale("id", "ID")), Normalizer.Form.NFD)
            .replace(Regex("""\p{Mn}+"""), "")
            .replace(Regex("""(?<=\d),(?=\d)"""), "decimalpoint")
            .replace(Regex("""(?<=\d):(?=\d)"""), "timecolon")
            .replace(Regex("[^a-z0-9 ]"), " ")
            .replace(Regex("""(?<=\d)decimalpoint(?=\d)"""), ".")
            .replace(Regex("""(?<=\d)timecolon(?=\d)"""), ":")
            .replace(Regex("""\s+"""), " ")
            .trim()

        // Never execute a command if the user explicitly negates it.
        if (Regex("""(^| )(jangan|tidak|nggak|enggak|bukan|batalkan|urungkan)( |$)""").containsMatchIn(text)) {
            return Result(Action.UNKNOWN, "Perintah dibatalkan atau mengandung penolakan.")
        }

        var changed: Boolean
        do {
            changed = false
            for (prefix in listOf("tolong ", "silakan ", "coba ", "mohon ", "bisa ", " tolong ")) {
                if (text.startsWith(prefix)) {
                    text = text.removePrefix(prefix).trim()
                    changed = true
                    break
                }
            }
        } while (changed)
        text = text.removeSuffix(" dong").removeSuffix(" ya").removeSuffix(" deh").trim()

            Regex("""^(atur|setel|set) volume (\d{1,3}) persen$""").matchEntire(text)?.let { match ->
                val percent = match.groupValues[2].toIntOrNull()
                if (percent != null && percent in 0..100) Result(Action.SET_VOLUME, "Mengatur volume media ke $percent persen.", targetValue = percent)
                else Result(Action.UNKNOWN, "Persentase volume harus antara 0 dan 100.")
        }?.let { return it }
        Regex("""^volume (\d{1,3}) persen$""").matchEntire(text)?.let { match ->
            val percent = match.groupValues[1].toIntOrNull()
            if (percent != null && percent in 0..100) Result(Action.SET_VOLUME, "Mengatur volume media ke $percent persen.", targetValue = percent)
            else Result(Action.UNKNOWN, "Persentase volume harus antara 0 dan 100.")
        }?.let { return it }

        Regex("""^(?:(?:atur|pasang|setel) )?alarm(?: (?:jam|pukul))? (\d{1,2})(?::(\d{2}))?(?: (pagi|siang|sore|malam))?$""").matchEntire(text)?.let { match ->
            val rawHour = match.groupValues[1].toIntOrNull() ?: -1
            val minute = match.groupValues[2].ifBlank { "0" }.toIntOrNull() ?: -1
            val period = match.groupValues[3]
            val validHour = if (period.isBlank()) rawHour in 0..23 else rawHour in 1..12
            if (!validHour || minute !in 0..59) return Result(Action.UNKNOWN, "Waktu alarm tidak valid. Contoh: atur alarm jam 6 pagi atau alarm pukul 18:30.")
            val hour = when (period) {
                "pagi", "malam" -> if (rawHour == 12) 0 else if (period == "malam") rawHour + 12 else rawHour
                "siang", "sore" -> if (rawHour == 12) 12 else rawHour + 12
                else -> rawHour
            }
            val displayTime = String.format(Locale.US, "%02d:%02d", hour, minute)
            return Result(Action.SET_ALARM, "Menyiapkan alarm pada $displayTime.", targetValue = hour * 60 + minute)
        }

        Regex("""^(?:atur |pasang |setel )?timer (\d{1,4}) (detik|menit|jam)$""").matchEntire(text)?.let { match ->
            val amount = match.groupValues[1].toIntOrNull() ?: 0
            val multiplier = when (match.groupValues[2]) { "detik" -> 1; "menit" -> 60; else -> 3600 }
            val seconds = amount * multiplier
            if (seconds in 1..604800) return Result(Action.SET_TIMER, "Membuka timer perangkat.", targetValue = seconds)
            return Result(Action.UNKNOWN, "Durasi timer harus antara 1 detik dan 7 hari.")
        }

        if (text.startsWith("catat ") || text.startsWith("simpan catatan ")) {
            val note = text.removePrefix("catat ").removePrefix("simpan catatan ").trim()
            if (note.isNotBlank()) return Result(Action.SAVE_NOTE, "Menyimpan catatan secara lokal.", note)
        }
        if (text in setOf("baca catatan", "lihat catatan", "tampilkan catatan", "daftar catatan", "buka catatan")) {
            return Result(Action.SHOW_NOTES, "Menampilkan catatan yang tersimpan di perangkat.")
        }

        val conversionText = text.removePrefix("konversi ").removePrefix("ubah ").trim()
        if ((text.startsWith("konversi ") || text.startsWith("ubah ")) &&
            Regex("""^-?\d+(?:\.\d+)?\s+[a-z]+\s+(ke|menjadi)\s+[a-z]+$""").matches(conversionText)) {
            return Result(Action.CONVERT_UNITS, "Mengonversi satuan secara offline.", conversionText)
        }

        Regex("""^hitung (\d+(?:\.\d+)?) persen dari (\d+(?:\.\d+)?)$""").matchEntire(text)?.let { match ->
            return Result(Action.CALCULATE, "Menghitung persentase secara offline.", "${match.groupValues[1]} * ${match.groupValues[2]} / 100")
        }
        Regex("""^berapa persen (\d+(?:\.\d+)?) dari (\d+(?:\.\d+)?)$""").matchEntire(text)?.let { match ->
            return Result(Action.CALCULATE, "Menghitung persentase secara offline.", "${match.groupValues[1]} / ${match.groupValues[2]} * 100")
        }

        val calculation = text.removePrefix("hitung ").trim()
            .replace(Regex("""\btambah\b"""), "+")
            .replace(Regex("""\bditambah\b"""), "+")
            .replace(Regex("""\bkurang\b"""), "-")
            .replace(Regex("""\bdikurangi\b"""), "-")
            .replace(Regex("""\bkali\b"""), "*")
            .replace(Regex("""\bdikali\b"""), "*")
            .replace(Regex("""\bbagi\b"""), "/")
            .replace(Regex("""\bdibagi\b"""), "/")
        if (text.startsWith("hitung ") && calculation.any { it.isDigit() } &&
            calculation.any { it in "+-*/" } &&
            calculation.matches(Regex("""[0-9\s()+*/.,-]+"""))) {
            return Result(Action.CALCULATE, "Menghitung secara offline.", calculation)
        }

        Regex("""^(?:apa itu|jelaskan|mengapa) (.+)$""").matchEntire(text)?.let { match ->
            return Result(Action.ASK_KNOWLEDGE, "Mencari penjelasan di pengetahuan offline.", match.groupValues[1])
        }
        Regex("""^(?:apa arti(?: kata)?|arti(?: kata)?|terjemahkan|translate) (.+)$""").matchEntire(text)?.let { match ->
            return Result(Action.TRANSLATE, "Mencari arti di kamus offline.", "auto:${match.groupValues[1]}")
        }
        Regex("""^bahasa inggris (?:dari )?(.+)$""").matchEntire(text)?.let { match ->
            return Result(Action.TRANSLATE, "Menerjemahkan ke Bahasa Inggris secara offline.", "id-en:${match.groupValues[1]}")
        }
        Regex("""^bahasa indonesia (?:dari )?(.+)$""").matchEntire(text)?.let { match ->
            return Result(Action.TRANSLATE, "Menerjemahkan ke Bahasa Indonesia secara offline.", "en-id:${match.groupValues[1]}")
        }
        return when {
            text in setOf("bantuan", "apa yang bisa kamu lakukan", "perintah apa saja", "fitur offline", "menu bantuan") ->
                Result(Action.SHOW_HELP, "Menampilkan kemampuan offline Pad AI.")
            text in setOf("aplikasi apa saja", "daftar aplikasi", "sebutkan aplikasi", "aplikasi terpasang", "lihat daftar aplikasi") ->
                Result(Action.LIST_APPS, "Mencari aplikasi yang terpasang.")
            text in setOf("jam berapa", "sekarang jam berapa", "berapa waktu sekarang", "tampilkan jam") ->
                Result(Action.SHOW_TIME, "Menampilkan waktu perangkat.")
            text in setOf("tanggal berapa", "hari ini tanggal berapa", "sekarang tanggal berapa", "tampilkan tanggal") ->
                Result(Action.SHOW_DATE, "Menampilkan tanggal perangkat.")
            text in setOf("cek baterai", "berapa baterai", "status baterai", "sisa baterai berapa", "berapa persen baterai") ->
                Result(Action.BATTERY_STATUS, "Memeriksa baterai perangkat.")
            text in setOf("bacakan layar", "bacakan isi layar", "baca layar", "baca isi layar", "bacakan halaman", "bacakan tulisan ini") ->
                Result(Action.READ_SCREEN, "Membacakan teks yang terlihat di layar.")
            text.matches(Regex("(buka|jalankan|putar|mainkan) (youtube|video)")) ->
                Result(Action.OPEN_YOUTUBE, "Membuka YouTube.")
            text.matches(Regex("(buka|jalankan) (browser|chrome|internet|peramban)")) ->
                Result(Action.OPEN_BROWSER, "Membuka browser.")
            text in setOf("buka pengaturan", "buka setelan", "buka setting", "pengaturan perangkat") ->
                Result(Action.OPEN_SETTINGS, "Membuka pengaturan.")
            text in setOf("buka kamera", "jalankan kamera", "ambil foto", "aktifkan kamera") ->
                Result(Action.OPEN_CAMERA, "Membuka kamera.")
            text in setOf("buka galeri", "lihat foto", "buka foto", "tampilkan galeri", "lihat galeri") ->
                Result(Action.OPEN_GALLERY, "Membuka galeri.")
            text in setOf("buka kalkulator", "hitung", "jalankan kalkulator") ->
                Result(Action.OPEN_CALCULATOR, "Membuka kalkulator.")
            text in setOf("buka maps", "buka google maps", "buka peta", "tampilkan peta") ->
                Result(Action.OPEN_MAPS, "Membuka peta.")
            text in setOf("buka whatsapp", "buka wa", "jalankan whatsapp") ->
                Result(Action.OPEN_WHATSAPP, "Membuka WhatsApp.")
            text in setOf("buka file", "buka berkas", "pengelola file", "buka pengelola file", "buka file manager") ->
                Result(Action.OPEN_FILES, "Membuka pengelola file.")
            text in setOf("buka jam", "buka alarm", "atur alarm", "jam alarm") ->
                Result(Action.OPEN_CLOCK, "Membuka aplikasi jam.")
            text in setOf("wifi", "wi fi", "pengaturan wifi", "pengaturan wi fi", "buka wifi", "buka wi fi", "atur wifi", "atur wi fi") ->
                Result(Action.WIFI_SETTINGS, "Membuka pengaturan Wi-Fi.")
            text in setOf("bluetooth", "pengaturan bluetooth", "buka bluetooth", "atur bluetooth") ->
                Result(Action.BLUETOOTH_SETTINGS, "Membuka pengaturan Bluetooth.")
            text in setOf("pengaturan layar", "atur kecerahan", "pengaturan tampilan", "buka tampilan") ->
                Result(Action.DISPLAY_SETTINGS, "Membuka pengaturan tampilan.")
            text in setOf("pengaturan suara", "atur suara", "pengaturan audio") ->
                Result(Action.SOUND_SETTINGS, "Membuka pengaturan suara.")
            text in setOf("buka pengaturan cepat", "tampilkan pengaturan cepat", "quick settings") ->
                Result(Action.QUICK_SETTINGS, "Membuka pengaturan cepat.")
            text in setOf("naikkan volume", "besarkan volume", "keraskan suara", "volume naik", "volume tambah", "naikkan suara", "besarkan suara") ->
                Result(Action.VOLUME_UP, "Menaikkan volume.")
            text in setOf("turunkan volume", "kecilkan volume", "pelankan suara", "volume turun", "volume kurang", "kecilkan suara", "pelankan volume") ->
                Result(Action.VOLUME_DOWN, "Menurunkan volume.")
            text in setOf("senyapkan", "diamkan", "matikan suara", "matikan volume", "suara mati", "mute") ->
                Result(Action.MUTE, "Mengaktifkan senyap.")
            text in setOf("bunyikan", "hidupkan suara", "aktifkan suara", "nyalakan suara", "unmute") ->
                Result(Action.UNMUTE, "Mengaktifkan suara kembali.")
            text in setOf("buka notifikasi", "tampilkan notifikasi", "buka pemberitahuan", "lihat notifikasi") ->
                Result(Action.NOTIFICATIONS, "Membuka panel notifikasi.")
            text in setOf("tampilkan aplikasi terakhir", "buka aplikasi terakhir", "aplikasi terakhir", "recent apps", "aplikasi sebelumnya") ->
                Result(Action.RECENTS, "Menampilkan aplikasi terbaru.")
            text in setOf("kembali", "mundur", "balik", "kembali satu langkah", "tutup halaman ini") ->
                Result(Action.BACK, "Kembali satu langkah.")
            text in setOf("ke layar utama", "layar utama", "beranda", "ke home", "pulang", "kembali ke home") ->
                Result(Action.HOME, "Kembali ke layar utama.")
            text in setOf("scroll bawah", "scroll ke bawah", "gulir bawah", "gulir ke bawah", "turun halaman", "geser ke bawah") ->
                Result(Action.SCROLL_DOWN, "Menggulir ke bawah.")
            text in setOf("scroll atas", "scroll ke atas", "gulir atas", "gulir ke atas", "naik halaman", "geser ke atas") ->
                Result(Action.SCROLL_UP, "Menggulir ke atas.")
            text.matches(Regex("buka aplikasi .+")) -> {
                val name = text.removePrefix("buka aplikasi ").trim()
                Result(Action.OPEN_APP, "Mencari aplikasi $name.", name)
            }
            text.matches(Regex("buka .+")) -> {
                val name = text.removePrefix("buka ").trim()
                Result(Action.OPEN_APP, "Mencari aplikasi $name.", name)
            }
            else -> Result(Action.UNKNOWN, "Perintah belum dikenali. Ucapkan “bantuan” untuk melihat kemampuan offline.")
        }
    }
}
