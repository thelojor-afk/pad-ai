package com.letitchessify.offline

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.Intent
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** Floating controls and gesture bridge for user-confirmed local/practice moves. */
class ChessTapAccessibilityService : AccessibilityService() {
    private var windowManager: WindowManager? = null
    private var bubble: View? = null
    private var panel: View? = null
    private var expanded = false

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
            setOnClickListener { togglePanel() }
        }
        bubble = chip
        val params = overlayParams(dp(54), dp(54)).apply {
            flags = flags or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
        }
        windowManager?.addView(chip, params)
        chip.setOnTouchListener(object : View.OnTouchListener {
            var startX = 0
            var startY = 0
            var downX = 0f
            var downY = 0f
            var dragged = false
            override fun onTouch(v: View, event: MotionEvent): Boolean {
                val lp = v.layoutParams as WindowManager.LayoutParams
                when (event.action) {
                    MotionEvent.ACTION_DOWN -> {
                        startX = lp.x; startY = lp.y
                        downX = event.rawX; downY = event.rawY
                        dragged = false
                        return true
                    }
                    MotionEvent.ACTION_MOVE -> {
                        val dx = (event.rawX - downX).toInt()
                        val dy = (event.rawY - downY).toInt()
                        if (kotlin.math.abs(dx) + kotlin.math.abs(dy) > dp(6)) dragged = true
                        lp.x = startX + dx; lp.y = startY + dy
                        windowManager?.updateViewLayout(v, lp)
                        return true
                    }
                    MotionEvent.ACTION_UP -> {
                        if (!dragged) togglePanel()
                        return true
                    }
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
        val heading = TextView(this).apply {
            text = "PAD SE CHESS AI"
            textSize = 13f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(0xFFFFFFFF.toInt())
            setPadding(0, 0, 0, dp(8))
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
            text = "STOP / TUTUP"
            setOnClickListener { hidePanel() }
        }
        box.addView(heading)
        box.addView(open)
        box.addView(stop)
        panel = box
        val params = overlayParams(dp(220), WindowManager.LayoutParams.WRAP_CONTENT).apply {
            x = dp(78)
            flags = flags or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
        }
        windowManager?.addView(box, params)
        expanded = true
    }

    private fun hidePanel() {
        panel?.let { try { windowManager?.removeView(it) } catch (_: Exception) {} }
        panel = null
        expanded = false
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
            .addStroke(GestureDescription.StrokeDescription(path, 0, 70))
            .build()
        val latch = CountDownLatch(1)
        var completed = false
        val accepted = dispatchGesture(gesture, object : GestureResultCallback() {
            override fun onCompleted(gestureDescription: GestureDescription?) {
                completed = true
                latch.countDown()
            }
            override fun onCancelled(gestureDescription: GestureDescription?) {
                latch.countDown()
            }
        }, null)
        if (!accepted) return false
        latch.await(1200, TimeUnit.MILLISECONDS)
        return completed
    }

    companion object {
        @Volatile private var instance: ChessTapAccessibilityService? = null
        fun isConnected() = instance != null
        fun tapAt(x: Float, y: Float) = instance?.tap(x, y) ?: false
    }
}
