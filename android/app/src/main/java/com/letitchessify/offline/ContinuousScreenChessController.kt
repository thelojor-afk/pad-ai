package com.letitchessify.offline

import android.graphics.Bitmap
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Repeated, guarded automation for local/practice boards that explicitly allow it.
 * It only moves after two matching stable observations and stops on uncertain
 * recognition, unsupported promotion, timeout, or the move limit.
 */
class ContinuousScreenChessController(private val service: ChessTapAccessibilityService) {
    private val models by lazy { ModelRunner(service) }
    private val engine by lazy { StockfishEngine(service) }
    private val running = AtomicBoolean(false)
    @Volatile private var cancelled = false

    private data class Position(
        val placement: String,
        val grid: Array<Array<DoubleArray>>,
        val originalWidth: Float,
        val originalHeight: Float,
        val imageWidth: Float,
        val imageHeight: Float
    )

    fun stopAutomation() {
        cancelled = true
    }

    fun start(whiteAtBottom: Boolean, playerWhite: Boolean, maxOwnMoves: Int = 30) {
        if (!running.compareAndSet(false, true)) {
            notify("Otomatisasi sudah berjalan")
            return
        }
        cancelled = false
        Thread {
            try {
                notify("Otomatisasi berulang dimulai. STOP tersedia kapan saja.")
                var position = readStablePosition(whiteAtBottom, null, 5, 1200)
                for (moveNumber in 1..maxOwnMoves) {
                    checkStopped()
                    val turn = if (playerWhite) "w" else "b"
                    val fen = "${position.placement} $turn - - 0 1"
                    val analysis = engine.analyze(fen, 1)
                    checkStopped()
                    val uci = analysis.bestMoves.firstOrNull()?.uci
                        ?: throw IllegalStateException("Tidak ada langkah legal; permainan mungkin selesai")
                    if (uci.length != 4) {
                        throw IllegalStateException("Promosi pion perlu dipilih manual. Otomatisasi dihentikan.")
                    }

                    val from = squareCenter(uci.substring(0, 2), position.grid, whiteAtBottom)
                    val to = squareCenter(uci.substring(2, 4), position.grid, whiteAtBottom)
                    val sx = position.originalWidth / position.imageWidth
                    val sy = position.originalHeight / position.imageHeight
                    checkStopped()
                    if (!service.tap(from.first * sx, from.second * sy)) {
                        throw IllegalStateException("Ketukan kotak asal gagal")
                    }
                    Thread.sleep(220)
                    checkStopped()
                    if (!service.tap(to.first * sx, to.second * sy)) {
                        throw IllegalStateException("Ketukan kotak tujuan gagal")
                    }
                    notify("Langkah $moveNumber: ${uci.uppercase()} • menunggu papan berubah")

                    // First wait for our own move to appear, then wait for the
                    // opponent's reply. Both must be stable across two captures.
                    val afterOurMove = readStablePosition(whiteAtBottom, position.placement, 20, 1000)
                    checkStopped()
                    position = readStablePosition(whiteAtBottom, afterOurMove.placement, 180, 1000)
                    checkStopped()
                }
                notify("Batas $maxOwnMoves langkah tercapai. Otomatisasi selesai.")
            } catch (e: Exception) {
                val message = if (cancelled) "Otomatisasi dihentikan" else "Otomatisasi berhenti: ${e.message ?: "kesalahan"}"
                notify(message)
            } finally {
                running.set(false)
            }
        }.start()
    }

    private fun readStablePosition(
        whiteAtBottom: Boolean,
        differentFrom: String?,
        timeoutSeconds: Int,
        intervalMs: Long
    ): Position {
        val deadline = System.currentTimeMillis() + timeoutSeconds * 1000L
        var previous: Position? = null
        var matching = 0
        while (System.currentTimeMillis() < deadline) {
            checkStopped()
            val current = readPosition(whiteAtBottom)
            if (current.placement != differentFrom) {
                if (previous?.placement == current.placement) {
                    matching++
                } else {
                    matching = 1
                }
                if (matching >= 2) return current
            } else {
                matching = 0
            }
            previous = current
            Thread.sleep(intervalMs)
        }
        throw IllegalStateException(
            if (differentFrom == null) "Papan tidak stabil atau tidak terdeteksi" else "Tidak melihat perubahan papan yang stabil (timeout)"
        )
    }

    private fun readPosition(whiteAtBottom: Boolean): Position {
        checkStopped()
        val screenshot = captureScreenshot()
        var scaled: Bitmap? = null
        try {
            val originalWidth = screenshot.width.toFloat()
            val originalHeight = screenshot.height.toFloat()
            val processed = models.downscaleBitmapIfNeeded(screenshot)
            scaled = processed
            val detected = models.detectCornersDigital(processed)
            if (!detected.success || detected.grid == null) {
                throw IllegalStateException(detected.message)
            }
            val classified = models.classifyBoardDigital(processed, detected.grid)
            if (classified.lowConfidenceSquares.isNotEmpty()) {
                throw IllegalStateException("Ada ${classified.lowConfidenceSquares.size} kotak yang tidak dikenali dengan yakin")
            }
            if (classified.warnings.isNotEmpty()) {
                throw IllegalStateException("Posisi papan meragukan: ${classified.warnings.joinToString("; ")}")
            }
            val rawPlacement = classified.fen.substringBefore(' ')
            val placement = if (whiteAtBottom) rawPlacement else rotatePlacement(rawPlacement)
            return Position(
                placement = placement,
                grid = detected.grid,
                originalWidth = originalWidth,
                originalHeight = originalHeight,
                imageWidth = processed.width.toFloat(),
                imageHeight = processed.height.toFloat()
            )
        } finally {
            if (scaled != null && scaled !== screenshot && !scaled.isRecycled) scaled.recycle()
            if (!screenshot.isRecycled) screenshot.recycle()
        }
    }

    private fun captureScreenshot(): Bitmap {
        val latch = CountDownLatch(1)
        var result: Bitmap? = null
        var error: String? = null
        ChessTapAccessibilityService.captureScreen { bitmap, message ->
            result = bitmap
            error = message
            latch.countDown()
        }
        if (!latch.await(12, TimeUnit.SECONDS)) {
            throw IllegalStateException("Waktu pengambilan screenshot habis")
        }
        return result ?: throw IllegalStateException(error ?: "Screenshot tidak tersedia")
    }

    private fun rotatePlacement(placement: String): String {
        val rows = placement.split("/")
        if (rows.size != 8) throw IllegalStateException("Format posisi papan tidak valid")
        val expanded = rows.map { row ->
            buildList {
                row.forEach { ch -> if (ch.isDigit()) repeat(ch.digitToInt()) { add('.') } else add(ch) }
            }
        }
        return expanded.asReversed().map { row ->
            val out = StringBuilder()
            var empty = 0
            row.asReversed().forEach { piece ->
                if (piece == '.') empty++ else {
                    if (empty > 0) { out.append(empty); empty = 0 }
                    out.append(piece)
                }
            }
            if (empty > 0) out.append(empty)
            out.toString()
        }.joinToString("/")
    }

    private fun squareCenter(square: String, grid: Array<Array<DoubleArray>>, whiteAtBottom: Boolean): Pair<Float, Float> {
        val file = square[0] - 'a'
        val rank = square[1].digitToInt() - 1
        val col = if (whiteAtBottom) file else 7 - file
        val row = if (whiteAtBottom) 7 - rank else rank
        val p1 = grid[row][col]
        val p2 = grid[row][col + 1]
        val p3 = grid[row + 1][col + 1]
        val p4 = grid[row + 1][col]
        return Pair(
            ((p1[0] + p2[0] + p3[0] + p4[0]) / 4.0).toFloat(),
            ((p1[1] + p2[1] + p3[1] + p4[1]) / 4.0).toFloat()
        )
    }

    private fun checkStopped() {
        if (cancelled || Thread.currentThread().isInterrupted) {
            throw InterruptedException("STOP diminta")
        }
    }

    private fun notify(message: String) {
        Handler(Looper.getMainLooper()).post {
            Toast.makeText(service, message, Toast.LENGTH_LONG).show()
        }
    }
}
