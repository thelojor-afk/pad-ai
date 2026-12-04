package com.letitchessify.offline

import android.content.Intent
import android.provider.Settings
import android.os.Handler
import android.os.Looper
import com.getcapacitor.Plugin
import com.getcapacitor.PluginCall
import com.getcapacitor.PluginMethod
import com.getcapacitor.JSObject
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
        call.resolve(JSObject().put("enabled", ChessTapAccessibilityService.isConnected()))
    }

    @PluginMethod
    fun setSuggestedMove(call: PluginCall) {
        val uci = call.getString("uci")?.lowercase()
        if (uci == null || !uci.matches(Regex("^[a-h][1-8][a-h][1-8][qrbn]?$"))) {
            call.reject("Format langkah catur tidak valid")
            return
        }
        context.getSharedPreferences("chess_automation", 0).edit().putString("suggested_uci", uci).apply()
        call.resolve(JSObject().put("saved", true).put("uci", uci))
    }

    /** Explicit two-tap command. Coordinates are absolute screen pixels. */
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
                if (second) call.resolve(JSObject().put("success", true))
                else call.reject("Ketukan gagal atau dibatalkan")
            }
        }.start()
    }
}
