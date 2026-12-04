package com.letitchessify.offline

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.app.AlertDialog
import android.content.Intent
import android.graphics.Path
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.os.Handler
import android.os.Build
import android.os.Looper
import android.text.InputType
import android.view.Gravity
import android.view.Display
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** Floating controls and user-confirmed gesture bridge for local/practice boards. */
class ChessTapAccessibilityService : AccessibilityService() {
    private var windowManager: WindowManager? = null
    private var bubble: View? = null
    private var panel: View? = null
    private var expanded = false
    private var orientationWhite = true
    private var turnWhite = true
    @Volatile private var stopActiveAutomation: (() -> Unit)? = null

    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit
    override fun onInterrupt() = Unit

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        showBubble()
    }

    override fun onDestroy() {
        removeOverlay()
        if (instance === this) instance = null
        super.onDestroy()
    }

    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()

    private fun overlayParams(width: Int, height: Int) = WindowManager.LayoutParams(
        width, height, WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
        PixelFormat.TRANSLUCENT
    ).apply { gravity = Gravity.TOP or Gravity.START; x = dp(16); y = dp(180) }

    private fun showBubble() {
        if (bubble != null) return
        val chip = TextView(this).apply {
            text = "♟"
            textSize = 25f
            gravity = Gravity.CENTER
            setTextColor(0xFFFFFFFF.toInt())
            setBackgroundColor(0xFF246B45.toInt())
            elevation = dp(8).toFloat()
            contentDescription = "Pad SE Chess AI - buka kontrol"
        }
        bubble = chip
        val params = overlayParams(dp(54), dp(54)).apply {
            flags = flags or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
        }
        windowManager?.addView(chip, params)
        chip.setOnTouchListener(object : View.OnTouchListener {
            var startX = 0; var startY = 0; var downX = 0f; var downY = 0f; var dragged = false
            override fun onTouch(v: View, event: MotionEvent): Boolean {
                val lp = v.layoutParams as WindowManager.LayoutParams
                when (event.action) {
                    MotionEvent.ACTION_DOWN -> {
                        startX = lp.x; startY = lp.y; downX = event.rawX; downY = event.rawY; dragged = false
                        return true
                    }
                    MotionEvent.ACTION_MOVE -> {
                        val dx = (event.rawX - downX).toInt(); val dy = (event.rawY - downY).toInt()
                        if (kotlin.math.abs(dx) + kotlin.math.abs(dy) > dp(6)) dragged = true
                        lp.x = startX + dx; lp.y = startY + dy
                        windowManager?.updateViewLayout(v, lp)
                        return true
                    }
                    MotionEvent.ACTION_UP -> { if (!dragged) togglePanel(); return true }
                }
                return false
            }
        })
    }

    private fun togglePanel() {
        if (expanded) { hidePanel(); return }
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(10), dp(12), dp(10))
            setBackgroundColor(0xEE18251D.toInt())
            elevation = dp(10).toFloat()
        }
        val guide = TextView(this).apply {
            text = "Atur X/Y sudut kiri-atas dan ukuran papan dalam piksel layar. Pastikan area papan berbentuk persegi."
            textSize = 10f; setTextColor(0xFFB9C9BC.toInt()); setPadding(0, 0, 0, dp(6))
        }
        val heading = TextView(this).apply {
            text = "PAD SE CHESS AI"
            textSize = 13f; typeface = Typeface.DEFAULT_BOLD
            setTextColor(0xFFFFFFFF.toInt()); setPadding(0, 0, 0, dp(6))
        }
        val move = TextView(this).apply {
            text = "Langkah Stockfish: " + (suggestedMove() ?: "belum ada")
            textSize = 12f; setTextColor(0xFFFFD180.toInt()); setPadding(0, 0, 0, dp(6))
        }
        val xInput = numberField("X kiri papan (px)", "40")
        val yInput = numberField("Y atas papan (px)", "200")
        val sizeInput = numberField("Ukuran papan (px)", "600")
        val orientation = Button(this).apply {
            text = if (orientationWhite) "Orientasi: Putih di bawah" else "Orientasi: Hitam di bawah"
            setOnClickListener {
                orientationWhite = !orientationWhite
                text = if (orientationWhite) "Orientasi: Putih di bawah" else "Orientasi: Hitam di bawah"
            }
        }
        val turn = Button(this).apply {
            text = if (turnWhite) "Giliran: Putih" else "Giliran: Hitam"
            setOnClickListener {
                turnWhite = !turnWhite
                text = if (turnWhite) "Giliran: Putih" else "Giliran: Hitam"
            }
        }
        val execute = Button(this).apply {
            text = "JALANKAN LANGKAH"
            setOnClickListener {
                val uci = suggestedMove()
                val left = xInput.text.toString().toFloatOrNull()
                val top = yInput.text.toString().toFloatOrNull()
                val size = sizeInput.text.toString().toFloatOrNull()
                if (uci == null || left == null || top == null || size == null || size !in 160f..3000f || left < 0 || top < 0) {
                    Toast.makeText(this@ChessTapAccessibilityService, "Isi koordinat dan kirim langkah dari analisis terlebih dahulu", Toast.LENGTH_LONG).showAsAccessibilityOverlay()
                    return@setOnClickListener
                }
                val points = movePoints(uci, left, top, size, orientationWhite)
                AlertDialog.Builder(this@ChessTapAccessibilityService)
                    .setTitle("Konfirmasi langkah")
                    .setMessage("Langkah $uci akan mengetuk dua kotak pada area papan yang kamu atur. Gunakan hanya pada papan latihan lokal atau aplikasi yang mengizinkan otomatisasi.")
                    .setNegativeButton("BATAL", null)
                    .setPositiveButton("KONFIRMASI & TAP") { _, _ ->
                        Thread {
                            val first = tap(points[0], points[1])
                            if (first) Thread.sleep(180)
                            val second = first && tap(points[2], points[3])
                            Handler(Looper.getMainLooper()).post {
                                Toast.makeText(this@ChessTapAccessibilityService,
                                    if (second) "Langkah $uci dikirim" else "Ketukan gagal", Toast.LENGTH_SHORT).showAsAccessibilityOverlay()
                            }
                        }.start()
                    }.showAsAccessibilityOverlay()
            }
        }
        val auto = Button(this).apply {
            text = "DETEKSI + JALANKAN OTOMATIS"
            setOnClickListener {
                val side = if (turnWhite) "Putih" else "Hitam"
                val bottom = if (orientationWhite) "Putih" else "Hitam"
                AlertDialog.Builder(this@ChessTapAccessibilityService)
                    .setTitle("Deteksi dan jalankan")
                    .setMessage("Orientasi: $bottom di bawah. Giliran: $side. Aplikasi akan membaca layar, mengenali papan, memeriksa posisi, menganalisis Stockfish, lalu mengetuk satu langkah. Pastikan pilihan benar. Gunakan hanya pada papan latihan atau aplikasi yang mengizinkan otomasi.")
                    .setNegativeButton("BATAL", null)
                    .setPositiveButton("MULAI") { _, _ ->
                        val controller = ScreenChessController(this@ChessTapAccessibilityService)
                        stopActiveAutomation = { controller.stopAutomation() }
                        controller.detectAndPlay(orientationWhite, turnWhite)
                    }
                    .showAsAccessibilityOverlay()
            }
        }
        val repeatAuto = Button(this).apply {
            text = "MAIN OTOMATIS BERULANG"
            setOnClickListener {
                val side = if (turnWhite) "Putih" else "Hitam"
                val bottom = if (orientationWhite) "Putih" else "Hitam"
                AlertDialog.Builder(this@ChessTapAccessibilityService)
                    .setTitle("Mode otomatis berulang")
                    .setMessage("Orientasi: $bottom di bawah. Sisi yang dimainkan: $side. Mulai hanya saat giliran sisi ini. Aplikasi akan menjalankan maksimal 30 langkah, menunggu langkah lawan, dan berhenti jika papan tidak terbaca yakin atau tidak berubah. Gunakan hanya pada papan latihan lokal atau aplikasi yang secara jelas mengizinkan otomatisasi.")
                    .setNegativeButton("BATAL", null)
                    .setPositiveButton("MULAI") { _, _ ->
                        val controller = ContinuousScreenChessController(this@ChessTapAccessibilityService)
                        stopActiveAutomation = { controller.stopAutomation() }
                        controller.start(orientationWhite, turnWhite, 30)
                    }
                    .showAsAccessibilityOverlay()
            }
        }
        val open = Button(this).apply {
            text = "BUKA APLIKASI"
            setOnClickListener {
                val launch = packageManager.getLaunchIntentForPackage(packageName)
                launch?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                if (launch != null) startActivity(launch)
                hidePanel()
            }
        }
        val stop = Button(this).apply {
            text = "STOP OTOMATISASI"
            setOnClickListener {
                stopActiveAutomation?.invoke()
                stopActiveAutomation = null
                Toast.makeText(this@ChessTapAccessibilityService, "Perintah berhenti dikirim", Toast.LENGTH_SHORT).showAsAccessibilityOverlay()
                hidePanel()
            }
        }
        box.addView(heading); box.addView(guide); box.addView(move)
        box.addView(xInput); box.addView(yInput); box.addView(sizeInput)
        box.addView(orientation); box.addView(turn); box.addView(execute); box.addView(auto); box.addView(repeatAuto); box.addView(open); box.addView(stop)
        panel = box
        val params = overlayParams(dp(260), WindowManager.LayoutParams.WRAP_CONTENT).apply {
            x = dp(78)
            flags = WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
            softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
        }
        windowManager?.addView(box, params)
        expanded = true
    }

    fun requestScreenCapture(callback: (Bitmap?, String?) -> Unit) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            callback(null, "Deteksi layar otomatis membutuhkan Android 11 atau lebih baru")
            return
        }
        try {
            takeScreenshot(Display.DEFAULT_DISPLAY, mainExecutor, object : TakeScreenshotCallback {
                override fun onSuccess(screenshot: ScreenshotResult) {
                    try {
                        val buffer = screenshot.hardwareBuffer
                        val hardwareBitmap = Bitmap.wrapHardwareBuffer(buffer, screenshot.colorSpace)
                        val softwareBitmap = hardwareBitmap?.copy(Bitmap.Config.ARGB_8888, false)
                        hardwareBitmap?.recycle()
                        buffer.close()
                        callback(softwareBitmap, if (softwareBitmap == null) "Gagal membaca hasil screenshot" else null)
                    } catch (e: Exception) {
                        callback(null, "Gagal memproses screenshot: ${e.message}")
                    }
                }

                override fun onFailure(errorCode: Int) {
                    callback(null, "Android menolak screenshot (kode $errorCode)")
                }
            })
        } catch (e: Exception) {
            callback(null, "Screenshot tidak tersedia: ${e.message}")
        }
    }

    /** Show confirmation dialogs using the accessibility overlay window token. */
    private fun AlertDialog.Builder.showAsAccessibilityOverlay(): AlertDialog {
        val dialog = create()
        dialog.window?.setType(WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY)
        dialog.show()
        return dialog
    }

    private fun numberField(hintText: String, initial: String) = EditText(this).apply {
        hint = hintText; setText(initial); textSize = 13f
        inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL
        setSingleLine(true); setTextColor(0xFFFFFFFF.toInt()); setHintTextColor(0xFFB0B0B0.toInt())
    }

    private fun suggestedMove(): String? =
        getSharedPreferences("chess_automation", 0).getString("suggested_uci", null)

    private fun movePoints(uci: String, left: Float, top: Float, size: Float, white: Boolean): FloatArray {
        fun center(square: String): Pair<Float, Float> {
            val file = square[0] - 'a'
            val rank = square[1] - '1'
            val col = if (white) file else 7 - file
            val row = if (white) 7 - rank else rank
            val cell = size / 8f
            return Pair(left + (col + 0.5f) * cell, top + (row + 0.5f) * cell)
        }
        val from = center(uci.substring(0, 2)); val to = center(uci.substring(2, 4))
        return floatArrayOf(from.first, from.second, to.first, to.second)
    }

    private fun hidePanel() {
        panel?.let { try { windowManager?.removeView(it) } catch (_: Exception) {} }
        panel = null; expanded = false
    }

    private fun removeOverlay() {
        hidePanel()
        bubble?.let { try { windowManager?.removeView(it) } catch (_: Exception) {} }
        bubble = null
    }

    fun tap(x: Float, y: Float): Boolean {
        if (x < 0f || y < 0f) return false
        val path = Path().apply { moveTo(x, y) }
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0, 70)).build()
        val latch = CountDownLatch(1)
        var completed = false
        val accepted = dispatchGesture(gesture, object : GestureResultCallback() {
            override fun onCompleted(gestureDescription: GestureDescription?) { completed = true; latch.countDown() }
            override fun onCancelled(gestureDescription: GestureDescription?) { latch.countDown() }
        }, null)
        if (!accepted) return false
        latch.await(1200, TimeUnit.MILLISECONDS)
        return completed
    }

    companion object {
        @Volatile private var instance: ChessTapAccessibilityService? = null
        fun isConnected() = instance != null
        fun captureScreen(callback: (Bitmap?, String?) -> Unit) {
            val service = instance
            if (service == null) callback(null, "Aktifkan layanan Aksesibilitas Pad SE Chess AI terlebih dahulu")
            else service.requestScreenCapture(callback)
        }
        fun tapAt(x: Float, y: Float) = instance?.tap(x, y) ?: false
    }
}