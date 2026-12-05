package com.padseai.assistant.voice

import com.padseai.assistant.OfflineCalculator
import com.padseai.assistant.OfflineDictionary
import com.padseai.assistant.OfflineKnowledge

import org.junit.Assert.assertEquals
import org.junit.Test

class VoiceCommandParserTest {
    @Test fun recognizesOfflineStudyQuestions() {
        val question = VoiceCommandParser.parse("Apa itu fotosintesis")
        assertEquals(VoiceCommandParser.Action.ASK_KNOWLEDGE, question.action)
        assertEquals("fotosintesis", question.targetName)
        assertEquals(true, OfflineKnowledge.answer(question.targetName.orEmpty()).contains("Fotosintesis"))
        assertEquals(true, OfflineKnowledge.answer("mengapa langit biru").contains("hamburan Rayleigh"))
        assertEquals(true, OfflineKnowledge.answer("siklus air").contains("penguapan"))
        assertEquals(true, OfflineKnowledge.answer("phishing").contains("kode OTP"))
        assertEquals(true, OfflineKnowledge.answer("luas lingkaran").contains("π"))
        assertEquals(true, OfflineKnowledge.answer("topik tidak dikenal").contains("belum memiliki ringkasan"))
    }
    @Test fun recognizesOfflineDictionaryCommands() {
        val meaning = VoiceCommandParser.parse("Apa arti rumah")
        assertEquals(VoiceCommandParser.Action.TRANSLATE, meaning.action)
        assertEquals("auto:rumah", meaning.targetName)
        assertEquals("house", OfflineDictionary.lookup(meaning.targetName.orEmpty()))
        assertEquals("good morning", OfflineDictionary.lookup(VoiceCommandParser.parse("Bahasa Inggris selamat pagi").targetName.orEmpty()))
        assertEquals("terima kasih", OfflineDictionary.lookup(VoiceCommandParser.parse("Translate thank you").targetName.orEmpty()))
        assertEquals("beautiful", OfflineDictionary.lookup("id-en:cantik"))
        assertEquals("beautiful", OfflineDictionary.lookup("id-en:cantík"))
        assertEquals("Sunday", OfflineDictionary.lookup("id-en:minggu"))
        assertEquals("week", OfflineDictionary.lookup("id-en:pekan"))
        assertEquals("Monday", OfflineDictionary.lookup("id-en:senin"))
        assertEquals("turn on", OfflineDictionary.lookup("id-en:menyalakan"))
        assertEquals("Kata “qwerty” belum ada di kamus offline. Coba kata lain atau gunakan percakapan AI online.", OfflineDictionary.lookup("auto:qwerty"))
    }
    @Test fun recognizesNaturalIndonesianCommands() {
        assertEquals(VoiceCommandParser.Action.OPEN_YOUTUBE, VoiceCommandParser.parse("Tolong buka YouTube").action)
        assertEquals(VoiceCommandParser.Action.OPEN_YOUTUBE, VoiceCommandParser.parse("Silakan tolong buka YouTube ya").action)
        assertEquals(VoiceCommandParser.Action.OPEN_YOUTUBE, VoiceCommandParser.parse("Coba putar video dong").action)
        assertEquals(VoiceCommandParser.Action.OPEN_BROWSER, VoiceCommandParser.parse("Buka Chrome").action)
        assertEquals(VoiceCommandParser.Action.OPEN_SETTINGS, VoiceCommandParser.parse("Buka setelan").action)
        assertEquals(VoiceCommandParser.Action.BACK, VoiceCommandParser.parse("Kembali").action)
        assertEquals(VoiceCommandParser.Action.HOME, VoiceCommandParser.parse("Ke layar utama").action)
        assertEquals(VoiceCommandParser.Action.SCROLL_DOWN, VoiceCommandParser.parse("Gulir ke bawah").action)
        assertEquals(VoiceCommandParser.Action.SCROLL_UP, VoiceCommandParser.parse("Scroll ke atas").action)
    }

    @Test fun recognizesScreenReadingCommand() {
        assertEquals(VoiceCommandParser.Action.READ_SCREEN, VoiceCommandParser.parse("Bacakan layar").action)
        assertEquals(VoiceCommandParser.Action.READ_SCREEN, VoiceCommandParser.parse("Tolong bacakan isi layar dong").action)
        assertEquals(VoiceCommandParser.Action.UNKNOWN, VoiceCommandParser.parse("jangan bacakan layar").action)
    }

    @Test fun recognizesDeviceControls() {
        assertEquals(VoiceCommandParser.Action.VOLUME_UP, VoiceCommandParser.parse("Besarkan volume").action)
        assertEquals(VoiceCommandParser.Action.VOLUME_UP, VoiceCommandParser.parse("Tolong naikkan volume").action)
        assertEquals(VoiceCommandParser.Action.VOLUME_UP, VoiceCommandParser.parse("Naikkan suara dong").action)
        assertEquals(VoiceCommandParser.Action.VOLUME_DOWN, VoiceCommandParser.parse("Kecilkan volume").action)
        assertEquals(VoiceCommandParser.Action.VOLUME_DOWN, VoiceCommandParser.parse("Pelankan volume ya").action)
        assertEquals(VoiceCommandParser.Action.MUTE, VoiceCommandParser.parse("Senyapkan").action)
        assertEquals(VoiceCommandParser.Action.UNMUTE, VoiceCommandParser.parse("Bunyikan").action)
        assertEquals(VoiceCommandParser.Action.NOTIFICATIONS, VoiceCommandParser.parse("Buka notifikasi").action)
        assertEquals(VoiceCommandParser.Action.QUICK_SETTINGS, VoiceCommandParser.parse("Buka pengaturan cepat").action)
        assertEquals(VoiceCommandParser.Action.RECENTS, VoiceCommandParser.parse("Tampilkan aplikasi terakhir").action)
    }

    @Test fun rejectsAmbiguousOrNegatedCommands() {
        assertEquals(VoiceCommandParser.Action.UNKNOWN, VoiceCommandParser.parse("jangan buka youtube").action)
        assertEquals(VoiceCommandParser.Action.UNKNOWN, VoiceCommandParser.parse("tolong jangan buka youtube").action)
        assertEquals(VoiceCommandParser.Action.UNKNOWN, VoiceCommandParser.parse("ceritakan sesuatu").action)
        assertEquals(VoiceCommandParser.Action.UNKNOWN, VoiceCommandParser.parse("naik").action)
    }

    @Test fun recognizesExpandedOfflineCommands() {
        assertEquals(VoiceCommandParser.Action.OPEN_CAMERA, VoiceCommandParser.parse("Tolong buka kamera").action)
        assertEquals(VoiceCommandParser.Action.OPEN_GALLERY, VoiceCommandParser.parse("Lihat galeri").action)
        assertEquals(VoiceCommandParser.Action.OPEN_CALCULATOR, VoiceCommandParser.parse("Buka kalkulator").action)
        assertEquals(VoiceCommandParser.Action.OPEN_MAPS, VoiceCommandParser.parse("Buka Google Maps").action)
        assertEquals(VoiceCommandParser.Action.OPEN_WHATSAPP, VoiceCommandParser.parse("Buka WA").action)
        assertEquals(VoiceCommandParser.Action.OPEN_FILES, VoiceCommandParser.parse("Buka pengelola file").action)
        assertEquals(VoiceCommandParser.Action.OPEN_CLOCK, VoiceCommandParser.parse("Buka alarm").action)
        assertEquals(VoiceCommandParser.Action.WIFI_SETTINGS, VoiceCommandParser.parse("Pengaturan Wi-Fi").action)
        assertEquals(VoiceCommandParser.Action.BLUETOOTH_SETTINGS, VoiceCommandParser.parse("Buka Bluetooth").action)
        assertEquals(VoiceCommandParser.Action.DISPLAY_SETTINGS, VoiceCommandParser.parse("Pengaturan layar").action)
        assertEquals(VoiceCommandParser.Action.SOUND_SETTINGS, VoiceCommandParser.parse("Pengaturan suara").action)
        assertEquals(VoiceCommandParser.Action.BATTERY_STATUS, VoiceCommandParser.parse("Cek baterai").action)
        assertEquals(VoiceCommandParser.Action.SHOW_TIME, VoiceCommandParser.parse("Sekarang jam berapa").action)
        assertEquals(VoiceCommandParser.Action.SHOW_DATE, VoiceCommandParser.parse("Hari ini tanggal berapa").action)
        assertEquals(VoiceCommandParser.Action.SHOW_HELP, VoiceCommandParser.parse("Apa yang bisa kamu lakukan").action)
    }

    @Test fun recognizesVolumePercentageCommands() {
        assertEquals(VoiceCommandParser.Action.SET_VOLUME, VoiceCommandParser.parse("Atur volume 50 persen").action)
        assertEquals(50, VoiceCommandParser.parse("Atur volume 50 persen").targetValue)
        assertEquals(VoiceCommandParser.Action.SET_VOLUME, VoiceCommandParser.parse("Volume 100 persen").action)
        assertEquals(0, VoiceCommandParser.parse("Setel volume 0 persen").targetValue)
        assertEquals(VoiceCommandParser.Action.UNKNOWN, VoiceCommandParser.parse("Atur volume 150 persen").action)
    }

    @Test fun recognizesDynamicAppCommands() {
        val open = VoiceCommandParser.parse("Buka aplikasi Spotify")
        assertEquals(VoiceCommandParser.Action.OPEN_APP, open.action)
        assertEquals("spotify", open.targetName)
        assertEquals(VoiceCommandParser.Action.OPEN_APP, VoiceCommandParser.parse("Buka Telegram").action)
        assertEquals(VoiceCommandParser.Action.LIST_APPS, VoiceCommandParser.parse("Daftar aplikasi").action)
        assertEquals(VoiceCommandParser.Action.LIST_APPS, VoiceCommandParser.parse("Aplikasi apa saja").action)
    }

    @Test fun rejectsNegatedCommandsBeforeMatching() {
        assertEquals(VoiceCommandParser.Action.UNKNOWN, VoiceCommandParser.parse("jangan buka kamera").action)
        assertEquals(VoiceCommandParser.Action.UNKNOWN, VoiceCommandParser.parse("tolong jangan buka WhatsApp").action)
        assertEquals(VoiceCommandParser.Action.UNKNOWN, VoiceCommandParser.parse("batalkan buka YouTube").action)
    }


    @Test fun recognizesOfflineMathCommands() {
        val sum = VoiceCommandParser.parse("Hitung 12 tambah 5")
        assertEquals(VoiceCommandParser.Action.CALCULATE, sum.action)
        assertEquals("12 + 5", sum.targetName)
        assertEquals(VoiceCommandParser.Action.CALCULATE, VoiceCommandParser.parse("Hitung 8 kali 4").action)
        assertEquals(VoiceCommandParser.Action.CALCULATE, VoiceCommandParser.parse("Hitung 20 dibagi 5").action)
        assertEquals("2.5 + 1.5", VoiceCommandParser.parse("Hitung 2,5 tambah 1,5").targetName)
        assertEquals("Hasil perhitungan: 4.", OfflineCalculator.evaluate(VoiceCommandParser.parse("Hitung 2,5 tambah 1,5").targetName.orEmpty()))
        assertEquals("Hasil perhitungan: 30.", OfflineCalculator.evaluate(VoiceCommandParser.parse("Hitung 20 persen dari 150").targetName.orEmpty()))
        assertEquals("Hasil perhitungan: 25.", OfflineCalculator.evaluate(VoiceCommandParser.parse("Berapa persen 20 dari 80").targetName.orEmpty()))
        assertEquals(VoiceCommandParser.Action.UNKNOWN, VoiceCommandParser.parse("jangan hitung 2 tambah 2").action)
    }

    @Test fun recognizesOfflineAlarmCommands() {
        val morning = VoiceCommandParser.parse("Atur alarm jam 6 pagi")
        assertEquals(VoiceCommandParser.Action.SET_ALARM, morning.action)
        assertEquals(360, morning.targetValue)
        assertEquals(VoiceCommandParser.Action.SET_ALARM, VoiceCommandParser.parse("Alarm pukul 18:30").action)
        assertEquals(1110, VoiceCommandParser.parse("Alarm pukul 18:30").targetValue)
        assertEquals(0, VoiceCommandParser.parse("Pasang alarm jam 12 malam").targetValue)
        assertEquals(720, VoiceCommandParser.parse("Pasang alarm jam 12 siang").targetValue)
        assertEquals(VoiceCommandParser.Action.UNKNOWN, VoiceCommandParser.parse("Alarm pukul 18:90").action)
        assertEquals(VoiceCommandParser.Action.UNKNOWN, VoiceCommandParser.parse("Atur alarm jam 25").action)
        assertEquals(VoiceCommandParser.Action.UNKNOWN, VoiceCommandParser.parse("Jangan atur alarm jam 6 pagi").action)
    }
    @Test fun recognizesOfflineTimerCommands() {
        val timer = VoiceCommandParser.parse("Atur timer 5 menit")
        assertEquals(VoiceCommandParser.Action.SET_TIMER, timer.action)
        assertEquals(300, timer.targetValue)
        assertEquals(VoiceCommandParser.Action.SET_TIMER, VoiceCommandParser.parse("Timer 30 detik").action)
        assertEquals(3600, VoiceCommandParser.parse("Pasang timer 1 jam").targetValue)
        assertEquals(VoiceCommandParser.Action.UNKNOWN, VoiceCommandParser.parse("Timer 0 detik").action)
        assertEquals(VoiceCommandParser.Action.UNKNOWN, VoiceCommandParser.parse("Jangan atur timer 5 menit").action)
    }

    @Test fun recognizesOfflineNoteCommands() {
        val save = VoiceCommandParser.parse("Catat belanja besok pagi")
        assertEquals(VoiceCommandParser.Action.SAVE_NOTE, save.action)
        assertEquals("belanja besok pagi", save.targetName)
        assertEquals(VoiceCommandParser.Action.SHOW_NOTES, VoiceCommandParser.parse("Baca catatan").action)
        assertEquals(VoiceCommandParser.Action.SHOW_NOTES, VoiceCommandParser.parse("Tampilkan catatan").action)
        assertEquals(VoiceCommandParser.Action.UNKNOWN, VoiceCommandParser.parse("Jangan catat ini").action)
    }

    @Test fun recognizesOfflineUnitConversions() {
        val parsed = VoiceCommandParser.parse("Konversi 5 km ke meter")
        assertEquals(VoiceCommandParser.Action.CONVERT_UNITS, parsed.action)
        assertEquals("5 km ke meter", parsed.targetName)
        assertEquals("1.5 km ke meter", VoiceCommandParser.parse("Konversi 1,5 km ke meter").targetName)
        assertEquals(VoiceCommandParser.Action.CONVERT_UNITS, VoiceCommandParser.parse("Ubah 100 cm menjadi meter").action)
        assertEquals(VoiceCommandParser.Action.UNKNOWN, VoiceCommandParser.parse("jangan konversi 5 km ke meter").action)
    }

    @Test fun convertsCommonUnitsOffline() {
        assertEquals("5.0 km = 5000 meter.", com.padseai.assistant.OfflineCalculator.convert("5 km ke meter"))
        assertEquals("100.0 cm = 1 meter.", com.padseai.assistant.OfflineCalculator.convert("100 cm menjadi meter"))
        assertEquals("0.0 Celsius = 32 Fahrenheit.", com.padseai.assistant.OfflineCalculator.convert("0 c ke f"))
        assertEquals("1.0 hari = 24 jam.", com.padseai.assistant.OfflineCalculator.convert("1 hari ke jam"))
        assertEquals("Kedua satuan harus berasal dari jenis yang sama.", com.padseai.assistant.OfflineCalculator.convert("5 km ke kg"))
    }

    @Test fun evaluatesMathOfflineWithOperatorPrecedence() {
        assertEquals("Hasil perhitungan: 17.", OfflineCalculator.evaluate("12 + 5"))
        assertEquals("Hasil perhitungan: 32.", OfflineCalculator.evaluate("8 * 4"))
        assertEquals("Hasil perhitungan: 4.", OfflineCalculator.evaluate("20 / 5"))
        assertEquals("Hasil perhitungan: 14.", OfflineCalculator.evaluate("2 + 3 * 4"))
        assertEquals("Format hitungan tidak valid atau pembagian dengan nol. Contoh: 'hitung 12 tambah 5'.", OfflineCalculator.evaluate("5 / 0"))
    }
}
