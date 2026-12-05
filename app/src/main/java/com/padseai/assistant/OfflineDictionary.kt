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
        "depan" to "front", "belakang" to "behind", "dalam" to "inside", "luar" to "outside",
        "senin" to "Monday", "selasa" to "Tuesday", "rabu" to "Wednesday", "kamis" to "Thursday",
        "jumat" to "Friday", "sabtu" to "Saturday", "minggu" to "Sunday",
        "januari" to "January", "februari" to "February", "maret" to "March", "april" to "April",
        "mei" to "May", "juni" to "June", "juli" to "July", "agustus" to "August",
        "september" to "September", "oktober" to "October", "november" to "November", "desember" to "December",
        "apel" to "apple", "pisang" to "banana", "jeruk" to "orange", "mangga" to "mango",
        "ayam" to "chicken", "daging" to "meat", "telur" to "egg", "garam" to "salt",
        "gula" to "sugar", "minyak" to "oil", "keju" to "cheese", "kentang" to "potato",
        "bawang" to "onion", "tomat" to "tomato", "cabai" to "chili", "ikan laut" to "sea fish",
        "laut" to "sea", "sungai" to "river", "gunung" to "mountain", "pantai" to "beach",
        "hutan" to "forest", "pohon" to "tree", "bunga" to "flower", "daun" to "leaf",
        "tanah" to "soil", "langit" to "sky", "awan" to "cloud", "hujan" to "rain",
        "angin" to "wind", "badai" to "storm", "cuaca" to "weather", "api unggun" to "campfire",
        "lengan" to "arm", "jari" to "finger", "gigi" to "tooth", "rambut" to "hair",
        "kulit" to "skin", "darah" to "blood", "tulang" to "bone", "perut" to "stomach",
        "punggung" to "back", "leher" to "neck", "bahu" to "shoulder", "lutut" to "knee",
        "sehat" to "healthy", "sakit" to "sick", "kuat" to "strong", "lemah" to "weak",
        "bersih" to "clean", "kotor" to "dirty", "rapi" to "neat", "sibuk" to "busy",
        "tenang" to "calm", "ramah" to "friendly", "jujur" to "honest", "pintar" to "smart",
        "bodoh" to "foolish", "penting" to "important", "mungkin" to "maybe", "selalu" to "always",
        "sering" to "often", "jarang" to "rarely", "kadang kadang" to "sometimes", "bersama" to "together",
        "sendiri" to "alone", "mulai" to "begin", "berhenti" to "stop", "datang" to "come",
        "pergi" to "go", "pulang" to "go home", "membuka" to "open", "menutup" to "close",
        "mencari" to "search", "menemukan" to "find", "memahami" to "understand", "mengingat" to "remember",
        "melupakan" to "forget", "bertanya" to "ask", "menjawab" to "answer", "memilih" to "choose",
        "membuat" to "make", "memperbaiki" to "repair", "menggunakan" to "use", "mengirim" to "send",
        "menerima" to "receive", "membayar" to "pay", "menunggu" to "wait", "bermain" to "play",
        "menang" to "win", "kalah" to "lose", "membawa" to "bring", "memberi" to "give",
        "mengambil" to "take", "menyimpan" to "save", "menyalakan" to "turn on", "mematikan" to "turn off",
        "perpustakaan" to "library", "pasar" to "market", "rumah sakit" to "hospital", "kantor" to "office",
        "masjid" to "mosque", "bandara" to "airport", "stasiun" to "station", "toko" to "shop",
        "uang tunai" to "cash", "rekening" to "account", "pekerjaan" to "job", "perjalanan" to "journey",
        "pertanyaan" to "question", "jawaban" to "answer", "pelajaran" to "lesson", "pengetahuan" to "knowledge"
    )

    private val enToId = idToEn.entries.associate { (id, en) -> en.lowercase(Locale.ROOT) to id }

    private fun normalize(value: String): String =
        Normalizer.normalize(value.lowercase(Locale("id", "ID")), Normalizer.Form.NFD)
            .replace(Regex("""\p{Mn}+"""), "")
            .replace(Regex("""[^a-z0-9 ]"""), " ")
            .replace(Regex("""\s+"""), " ")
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
