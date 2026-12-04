package com.padseai.assistant.voice

import org.junit.Assert.assertEquals
import org.junit.Test

class VoiceCommandParserTest {
    @Test fun recognizesNaturalIndonesianCommands() {
        assertEquals(VoiceCommandParser.Action.OPEN_YOUTUBE, VoiceCommandParser.parse("Tolong buka YouTube").action)
        assertEquals(VoiceCommandParser.Action.BACK, VoiceCommandParser.parse("Kembali").action)
        assertEquals(VoiceCommandParser.Action.HOME, VoiceCommandParser.parse("Ke layar utama").action)
        assertEquals(VoiceCommandParser.Action.SCROLL_DOWN, VoiceCommandParser.parse("Gulir ke bawah").action)
        assertEquals(VoiceCommandParser.Action.SCROLL_UP, VoiceCommandParser.parse("Scroll atas").action)
    }

    @Test fun recognizesDeviceControls() {
        assertEquals(VoiceCommandParser.Action.VOLUME_UP, VoiceCommandParser.parse("Besarkan volume").action)
        assertEquals(VoiceCommandParser.Action.VOLUME_DOWN, VoiceCommandParser.parse("Kecilkan volume").action)
        assertEquals(VoiceCommandParser.Action.MUTE, VoiceCommandParser.parse("Senyapkan").action)
        assertEquals(VoiceCommandParser.Action.NOTIFICATIONS, VoiceCommandParser.parse("Buka notifikasi").action)
        assertEquals(VoiceCommandParser.Action.QUICK_SETTINGS, VoiceCommandParser.parse("Buka pengaturan cepat").action)
    }

    @Test fun unknownTextDoesNotTriggerAnAction() {
        assertEquals(VoiceCommandParser.Action.UNKNOWN, VoiceCommandParser.parse("ceritakan sesuatu").action)
    }
}
