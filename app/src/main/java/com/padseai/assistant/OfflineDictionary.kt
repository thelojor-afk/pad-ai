package com.padseai.assistant

import java.text.Normalizer
import java.util.Locale

/**
 * Small curated bilingual dictionary. It is intentionally local and does not call a network service.
 * Query formats: auto:word, id-en:word, en-id:word.
 */
object OfflineDictionary {
    private val idToEn = mapOf(
        "aku" to "I", "saya" to "I", "kamu" to "you", "anda" to "you", "dia" to "he or she",
        "kami" to "we", "kita" to "we", "mereka" to "they", "ini" to "this", "itu" to "that",
        "apa" to "what", "siapa" to "who", "kapan" to "when", "dimana" to "where", "mengapa" to "why",
        "bagaimana" to "how", "ya" to "yes", "tidak" to "no", "bukan" to "not", "tolong" to "please",
        "terima kasih" to "thank you", "sama sama" to "you are welcome", "selamat pagi" to "good morning",
        "selamat siang" to "good afternoon", "selamat malam" to "good evening", "sampai jumpa" to "see you",
        "halo" to "hello", "hai" to "hi", "maaf" to "sorry", "permisi" to "excuse me",
        "makan" to "eat", "minum" to "drink", "tidur" to "sleep", "berjalan" to "walk",
        "berlari" to "run", "membaca" to "read", "menulis" to "write", "berbicara" to "speak",
        "mendengar" to "listen", "melihat" to "see", "belajar" to "study", "bekerja" to "work",
        "membeli" to "buy", "menjual" to "sell", "membantu" to "help", "mencintai" to "love",
        "suka" to "like", "ingin" to "want", "butuh" to "need", "tahu" to "know",
        "rumah" to "house", "sekolah" to "school", "buku" to "book", "meja" to "table",
        "kursi" to "chair", "pintu" to "door", "jendela" to "window", "jalan" to "road",
        "mobil" to "car", "motor" to "motorcycle", "sepeda" to "bicycle", "telepon" to "phone",
        "komputer" to "computer", "tablet" to "tablet", "air" to "water", "api" to "fire",
        "makanan" to "food", "nasi" to "rice", "roti" to "bread", "susu" to "milk",
        "kopi" to "coffee", "teh" to "tea", "buah" to "fruit", "sayur" to "vegetable",
        "besar" to "big", "kecil" to "small", "panjang" to "long", "pendek" to "short",
        "tinggi" to "tall", "rendah" to "low", "cepat" to "fast", "lambat" to "slow",
        "baik" to "good", "buruk" to "bad", "bagus" to "nice", "cantik" to "beautiful",
        "jelek" to "ugly", "mudah" to "easy", "sulit" to "difficult", "baru" to "new",
        "lama" to "old", "panas" to "hot", "dingin" to "cold", "senang" to "happy",
        "sedih" to "sad", "marah" to "angry", "takut" to "afraid", "lelah" to "tired",
        "hari" to "day", "malam" to "night", "pagi" to "morning", "siang" to "afternoon",
        "kemarin" to "yesterday", "besok" to "tomorrow", "sekarang" to "now", "nanti" to "later",
        "waktu" to "time", "hari ini" to "today", "minggu" to "week", "bulan" to "month",
        "tahun" to "year", "satu" to "one", "dua" to "two", "tiga" to "three",
        "empat" to "four", "lima" to "five", "enam" to "six", "tujuh" to "seven",
        "delapan" to "eight", "sembilan" to "nine", "sepuluh" to "ten",
        "keluarga" to "family", "ayah" to "father", "ibu" to "mother", "anak" to "child",
        "teman" to "friend", "guru" to "teacher", "murid" to "student", "dokter" to "doctor",
        "kucing" to "cat", "anjing" to "dog", "burung" to "bird", "ikan" to "fish",
        "mata" to "eye", "telinga" to "ear", "hidung" to "nose", "mulut" to "mouth",
        "tangan" to "hand", "kaki" to "foot", "kepala" to "head", "hati" to "heart",
        "merah" to "red", "biru" to "blue", "hijau" to "green", "kuning" to "yellow",
        "hitam" to "black", "putih" to "white", "satu" to "one", "uang" to "money",
        "harga" to "price", "gratis" to "free", "mahal" to "expensive", "murah" to "cheap",
        "kanan" to "right", "kiri" to "left", "atas" to "above", "bawah" to "below",
        "depan" to "front", "belakang" to "behind", "dalam" to "inside", "luar" to "outside"
    )

    private val enToId = idToEn.entries.associate { (id, en) -> en.lowercase(Locale.ROOT) to id }

    private fun normalize(value: String): String =
        Normalizer.normalize(value.lowercase(Locale("id", "ID")), Normalizer.Form.NFD)
            .replace(Regex("""\\p{Mn}+"""), "")
            .replace(Regex("""[^a-z0-9 ]"""), " ")
            .replace(Regex("""\\s+"""), " ")
            .trim()

    fun lookup(rawQuery: String): String {
        val separator = rawQuery.indexOf(':')
        val mode = if (separator > 0) rawQuery.substring(0, separator) else "auto"
        val query = normalize(if (separator > 0) rawQuery.substring(separator + 1) else rawQuery)
        if (query.isBlank()) return "Sebutkan kata atau frasa yang ingin diterjemahkan."
        val result = when (mode) {
            "id-en" -> translate(query, idToEn)
            "en-id" -> translate(query, enToId)
            else -> translate(query, idToEn) ?: translate(query, enToId)
        }
        return if (result == null) {
            "Kata “$query” belum ada di kamus offline. Coba kata lain atau gunakan percakapan AI online."
        } else result
    }

    private fun translate(query: String, dictionary: Map<String, String>): String? {
        dictionary[query]?.let { return it }
        val words = query.split(' ')
        if (words.size < 2) return null
        val translated = words.map { dictionary[it] ?: return null }
        return translated.joinToString(" ")
    }
}
