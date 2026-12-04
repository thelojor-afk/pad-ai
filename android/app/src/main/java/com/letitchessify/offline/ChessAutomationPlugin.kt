package com.letitchessify.offline

import android.content.Intent
import android.provider.Settings
import android.os.Handler
import android.os.Looper
import com.getcapacitor.Plugin
import com.getcapacitor.PluginCall
import com.getcapacitor.PluginMethod
import com.getcapacitor.annotation.CapacitorPlugin

@CapacitorPlugin(name = "ChessAutomation")
class ChessAutomationPlugin : Plugin() {
    @PluginMethod
    fun openAccessibilitySettings(call: PluginCall) {
        try {
            val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
            call.resolve()
        } catch (e: Exception) {
            call.reject("Tidak dapat membuka pengaturan Aksesibilitas: ${e.message}", e)
        }
    }

    @PluginMethod
    fun accessibilityStatus(call: PluginCall) {
        call.resolve(com.getcapacitor.JSObject().apply {
            put("enabled", ChessTapAccessibilityService.isConnected())
        })
    }

    /** Sends two explicit taps only after the user requests a move. */
    @PluginMethod
    fun tapMove(call: PluginCall) {
        val fromX = call.getDouble("fromX")?.toFloat()
        val fromY = call.getDouble("fromY")?.toFloat()
        val toX = call.getDouble("toX")?.toFloat()
        val toY = call.getDouble("toY")?.toFloat()
        if (fromX == null || fromY == null || toX == null || toY == null) {
            call.reject("Koordinat langkah belum lengkap")
            return
        }
        if (!ChessTapAccessibilityService.isConnected()) {
            call.reject("Aktifkan layanan Aksesibilitas Pad SE Chess AI terlebih dahulu")
            return
        }
        Thread {
            val first = ChessTapAccessibilityService.tapAt(fromX, fromY)
            if (first) Thread.sleep(180)
            val second = first && ChessTapAccessibilityService.tapAt(toX, toY)
            Handler(Looper.getMainLooper()).post {
                if (second) call.resolve(com.getcapacitor.JSObject().put("success", true))
                else call.reject("Ketukan gagal atau dibatalkan")
            }
        }.start()
    }
}
