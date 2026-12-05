package com.padseai.assistant

import java.text.Normalizer
import java.util.Locale

/** Small, curated Indonesian study reference that works without network access. */
object OfflineKnowledge {
    private val answers = mapOf(
        "gravitasi" to "Gravitasi adalah gaya tarik antara benda yang memiliki massa. Gravitasi Bumi membuat benda jatuh ke tanah dan menjaga kita tetap berada di permukaan Bumi.",
        "fotosintesis" to "Fotosintesis adalah proses tumbuhan hijau menggunakan cahaya matahari, air, dan karbon dioksida untuk membuat makanan. Proses ini menghasilkan oksigen.",
        "jantung" to "Jantung adalah organ berotot yang memompa darah ke seluruh tubuh. Darah membawa oksigen dan zat gizi ke sel-sel tubuh.",
        "paru paru" to "Paru-paru adalah organ pernapasan. Di dalam paru-paru, oksigen masuk ke darah dan karbon dioksida dikeluarkan saat kita mengembuskan napas.",
        "matahari" to "Matahari adalah bintang di pusat tata surya. Cahaya dan panasnya menjadi sumber energi utama bagi kehidupan di Bumi.",
        "bumi" to "Bumi adalah planet tempat kita tinggal. Bumi mengelilingi Matahari dan berputar pada porosnya.",
        "bulan" to "Bulan adalah satelit alami Bumi. Bulan tampak bercahaya karena memantulkan cahaya Matahari.",
        "tata surya" to "Tata surya terdiri dari Matahari dan benda-benda langit yang terikat oleh gravitasinya, termasuk delapan planet, satelit, asteroid, dan komet.",
        "planet" to "Planet adalah benda langit yang mengorbit bintang, cukup besar sehingga bentuknya hampir bulat, dan telah membersihkan lingkungan orbit utamanya dari benda seukuran sejenis.",
        "air" to "Air murni tersusun dari molekul H₂O, yaitu dua atom hidrogen dan satu atom oksigen. Air penting bagi makhluk hidup.",
        "atom" to "Atom adalah unit dasar unsur kimia. Atom terdiri dari inti yang berisi proton dan neutron, serta elektron di sekitarnya.",
        "energi" to "Energi adalah kemampuan untuk melakukan kerja atau menyebabkan perubahan. Bentuknya antara lain energi panas, cahaya, gerak, kimia, dan listrik.",
        "listrik" to "Listrik berkaitan dengan keberadaan dan aliran muatan listrik. Arus listrik dapat digunakan untuk menyalakan lampu dan menjalankan perangkat.",
        "magnet" to "Magnet menghasilkan medan magnet dan dapat menarik bahan tertentu seperti besi. Magnet memiliki kutub utara dan selatan.",
        "suhu" to "Suhu menyatakan tingkat panas atau dingin suatu benda. Suhu dapat diukur dengan termometer, misalnya dalam derajat Celsius.",
        "ekosistem" to "Ekosistem adalah hubungan antara makhluk hidup dan lingkungan tak hidup di suatu tempat. Contohnya ekosistem hutan, sungai, dan laut.",
        "demokrasi" to "Demokrasi adalah sistem pemerintahan yang memberi rakyat peran dalam menentukan keputusan publik, antara lain melalui pemilihan umum.",
        "internet" to "Internet adalah jaringan global yang menghubungkan banyak jaringan komputer sehingga perangkat dapat bertukar data dan berkomunikasi.",
        "komputer" to "Komputer adalah perangkat elektronik yang menerima data, mengolahnya berdasarkan instruksi, menyimpan hasil, dan menyajikan informasi.",
        "algoritma" to "Algoritma adalah urutan langkah yang jelas dan terstruktur untuk menyelesaikan masalah atau menjalankan tugas.",
        "kecerdasan buatan" to "Kecerdasan buatan atau AI adalah bidang teknologi yang membuat sistem komputer mampu melakukan tugas seperti mengenali pola, memahami bahasa, dan membantu mengambil keputusan.",
        "kata benda" to "Kata benda adalah kata yang menyebut orang, tempat, benda, atau konsep. Contohnya: guru, sekolah, meja, dan kebahagiaan.",
        "kata kerja" to "Kata kerja adalah kata yang menyatakan tindakan, proses, atau keadaan. Contohnya: membaca, berlari, tumbuh, dan tidur.",
        "segitiga" to "Segitiga adalah bangun datar yang memiliki tiga sisi dan jumlah besar ketiga sudut dalamnya 180 derajat.",
        "persegi" to "Persegi adalah bangun datar dengan empat sisi sama panjang dan empat sudut siku-siku.",
        "pecahan" to "Pecahan menyatakan bagian dari keseluruhan dan ditulis sebagai pembilang di atas penyebut, misalnya 1/2.",
        "air mendidih" to "Pada tekanan udara sekitar 1 atmosfer, air murni mendidih pada suhu sekitar 100 derajat Celsius. Titik didih berubah jika tekanannya berubah.",
        "langit biru" to "Langit tampak biru terutama karena molekul udara lebih kuat menghamburkan cahaya biru dari Matahari dibandingkan cahaya merah. Fenomena ini disebut hamburan Rayleigh."
    )

    private fun normalize(value: String): String =
        Normalizer.normalize(value.lowercase(Locale("id", "ID")), Normalizer.Form.NFD)
            .replace(Regex("""\\p{Mn}+"""), "")
            .replace(Regex("""[^a-z0-9 ]"""), " ")
            .replace(Regex("""\\s+"""), " ")
            .trim()

    fun answer(rawQuestion: String): String {
        val question = normalize(rawQuestion)
        val topic = question.removePrefix("apa itu ").removePrefix("jelaskan ").removePrefix("mengapa ").trim()
        if (topic.isBlank()) return "Sebutkan topik yang ingin dipelajari."
        answers[topic]?.let { return it }
        if (topic == "langit biru" || question == "mengapa langit biru") return answers.getValue("langit biru")
        return "Pengetahuan offline Pad AI belum memiliki ringkasan tentang “$topic”. Coba topik lain atau gunakan percakapan AI online."
    }
}
