package com.padseai.assistant.voice

import org.junit.Assert.assertEquals
import org.junit.Test

class VoiceCommandParserTest {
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
}
