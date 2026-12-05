package com.padseai.assistant.accessibility

import android.accessibilityservice.AccessibilityService
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Path
import android.os.Build
import android.speech.tts.TextToSpeech
import android.widget.Toast
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import java.util.Locale

class PadAccessibilityService : AccessibilityService() {
    private var tts: TextToSpeech? = null
    @Volatile private var ttsReady = false

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.getStringExtra("action")) {
                "BACK" -> performGlobalAction(GLOBAL_ACTION_BACK)
                "HOME" -> performGlobalAction(GLOBAL_ACTION_HOME)
                "RECENTS" -> performGlobalAction(GLOBAL_ACTION_RECENTS)
                "NOTIFICATIONS" -> performGlobalAction(GLOBAL_ACTION_NOTIFICATIONS)
                "QUICK_SETTINGS" -> performGlobalAction(GLOBAL_ACTION_QUICK_SETTINGS)
                "SCROLL_DOWN" -> scrollWindow(true)
                "SCROLL_UP" -> scrollWindow(false)
                "READ_SCREEN" -> readVisibleScreen()
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        tts = TextToSpeech(this) { result ->
            if (result == TextToSpeech.SUCCESS) {
                val languageResult = tts?.setLanguage(Locale("id", "ID"))
                ttsReady = languageResult != TextToSpeech.LANG_MISSING_DATA &&
                    languageResult != TextToSpeech.LANG_NOT_SUPPORTED
            }
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        val filter = IntentFilter("com.padseai.assistant.EXECUTE")
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED)
        else {
            @Suppress("DEPRECATION")
            registerReceiver(receiver, filter)
        }
    }

    private fun readVisibleScreen() {
        val root = rootInActiveWindow
        if (root == null) {
            speakStatus("Tidak dapat membaca tampilan aplikasi saat ini.")
            return
        }
        val collected = LinkedHashSet<String>()
        try {
            collectVisibleText(root, collected)
        } finally {
            root.recycle()
        }
        val text = collected.joinToString(". ").take(MAX_SCREEN_TEXT_CHARS)
        if (text.isBlank()) {
            speakStatus("Tidak ditemukan teks yang bisa dibacakan pada layar ini.")
            return
        }
        if (!ttsReady) {
            // Do not silently discard a read request when the Indonesian voice is unavailable.
            android.util.Log.w(TAG, "Indonesian TTS voice is unavailable; screen text was collected but cannot be spoken.")
            return
        }
        tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "pad_ai_screen_read")
    }

    private fun collectVisibleText(node: AccessibilityNodeInfo, output: MutableSet<String>) {
        if (node.isVisibleToUser) {
            node.text?.toString()?.trim()?.takeIf { it.isNotEmpty() && it.length <= MAX_NODE_TEXT_CHARS }?.let(output::add)
            node.contentDescription?.toString()?.trim()
                ?.takeIf { it.isNotEmpty() && it.length <= MAX_NODE_TEXT_CHARS }?.let(output::add)
        }
        for (index in 0 until node.childCount) {
            if (output.sumOf { it.length } >= MAX_SCREEN_TEXT_CHARS) return
            val child = node.getChild(index) ?: continue
            try {
                collectVisibleText(child, output)
            } finally {
                child.recycle()
            }
        }
    }

    private fun speakStatus(message: String) {
        if (ttsReady) tts?.speak(message, TextToSpeech.QUEUE_FLUSH, null, "pad_ai_status")
        else Toast.makeText(this, message, Toast.LENGTH_LONG).show()
    }

    private fun scrollWindow(forward: Boolean) {
        val root = rootInActiveWindow ?: return
        val handled = try {
            scrollNode(root, forward)
        } finally {
            root.recycle()
        }
        if (handled) return
        val path = Path().apply {
            val x = resources.displayMetrics.widthPixels / 2f
            if (forward) {
                moveTo(x, resources.displayMetrics.heightPixels * 0.78f)
                lineTo(x, resources.displayMetrics.heightPixels * 0.28f)
            } else {
                moveTo(x, resources.displayMetrics.heightPixels * 0.28f)
                lineTo(x, resources.displayMetrics.heightPixels * 0.78f)
            }
        }
        val gesture = android.accessibilityservice.GestureDescription.Builder()
            .addStroke(android.accessibilityservice.GestureDescription.StrokeDescription(path, 0, 350)).build()
        dispatchGesture(gesture, null, null)
    }

    private fun scrollNode(node: AccessibilityNodeInfo, forward: Boolean): Boolean {
        if (node.isScrollable) {
            val action = if (forward) AccessibilityNodeInfo.ACTION_SCROLL_FORWARD else AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD
            if (node.performAction(action)) return true
        }
        for (index in 0 until node.childCount) {
            val child = node.getChild(index) ?: continue
            val done = try {
                scrollNode(child, forward)
            } finally {
                child.recycle()
            }
            if (done) return true
        }
        return false
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {}
    override fun onInterrupt() { tts?.stop() }
    override fun onDestroy() {
        try { unregisterReceiver(receiver) } catch (_: Exception) {}
        tts?.stop()
        tts?.shutdown()
        tts = null
        ttsReady = false
        super.onDestroy()
    }

    companion object {
        private const val TAG = "PadAccessibility"
        private const val MAX_SCREEN_TEXT_CHARS = 3500
        private const val MAX_NODE_TEXT_CHARS = 500
    }
}
