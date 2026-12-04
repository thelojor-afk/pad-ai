package com.letitchessify.offline

import android.os.Handler
import android.os.Looper
import android.widget.Toast
import java.util.concurrent.atomic.AtomicBoolean

/**
 * One-shot automatic screen workflow for permitted local/practice chess boards.
 * It captures the display through the enabled Accessibility service, detects
 * the digital board, classifies all 64 squares, validates confidence, asks
 * Stockfish for a move, then taps the two detected square centers.
 */
class ScreenChessController(private val service: ChessTapAccessibilityService) {
    private val models by lazy { ModelRunner(service) }
    private val engine by lazy { StockfishEngine(service) }
    private val running = AtomicBoolean(false)
    @Volatile private var cancelled = false

    fun stopAutomation() { cancelled = true }

    fun detectAndPlay(whiteAtBottom: Boolean, whiteToMove: Boolean) {
        if (!running.compareAndSet(false, true)) {
            notify("Proses otomatis sedang berjalan")
            return
        }
        cancelled = false
        ChessTapAccessibilityService.captureScreen { screenshot, error ->
            if (screenshot == null) {
                running.set(false)
                notify(error ?: "Gagal mengambil screenshot layar")
                return@captureScreen
            }
            if (cancelled) {
                screenshot.recycle()
                running.set(false)
                notify("Otomatisasi dihentikan")
                return@captureScreen
            }
            Thread {
                try {
                    if (cancelled) return@Thread
                    val originalWidth = screenshot.width.toFloat()
                    val originalHeight = screenshot.height.toFloat()
                    val bitmap = models.downscaleBitmapIfNeeded(screenshot)
                    val detected = models.detectCornersDigital(bitmap)
                    if (!detected.success || detected.grid == null) {
                        notify(detected.message)
                        return@Thread
                    }

                    val classified = models.classifyBoardDigital(bitmap, detected.grid)
                    if (classified.lowConfidenceSquares.isNotEmpty()) {
                        notify("Deteksi belum yakin pada ${classified.lowConfidenceSquares.size} kotak. Tidak ada langkah dijalankan.")
                        return@Thread
                    }
                    if (classified.warnings.isNotEmpty()) {
                        notify("Posisi papan perlu diperiksa: ${classified.warnings.joinToString("; ")}")
                        return@Thread
                    }

                    if (cancelled) { notify("Otomatisasi dihentikan sebelum langkah dijalankan"); return@Thread }
                    val placement = if (whiteAtBottom) classified.fen.substringBefore(' ') else rotatePlacement(classified.fen.substringBefore(' '))
                    val turn = if (whiteToMove) "w" else "b"
                    val fen = "$placement $turn - - 0 1"
                    val analysis = engine.analyze(fen, 1)
                    val uci = analysis.bestMoves.firstOrNull()?.uci
                        ?: throw IllegalStateException("Stockfish tidak menghasilkan langkah")

                    val from = squareCenter(uci.substring(0, 2), detected.grid, whiteAtBottom)
                    val to = squareCenter(uci.substring(2, 4), detected.grid, whiteAtBottom)
                    val sx = originalWidth / bitmap.width.toFloat()
                    val sy = originalHeight / bitmap.height.toFloat()
                    if (cancelled) { notify("Otomatisasi dihentikan sebelum mengetuk"); return@Thread }
                    val tappedFrom = service.tap(from.first * sx, from.second * sy)
                    if (!tappedFrom) throw IllegalStateException("Ketukan kotak asal gagal")
                    Thread.sleep(220)
                    if (cancelled) { notify("Dihentikan setelah memilih kotak asal; tujuan tidak diketuk"); return@Thread }
                    val tappedTo = service.tap(to.first * sx, to.second * sy)
                    if (!tappedTo) throw IllegalStateException("Ketukan kotak tujuan gagal")
                    notify("Terdeteksi otomatis • ${uci.uppercase()} dijalankan")
                } catch (e: Exception) {
                    notify("Auto gagal: ${e.message ?: "kesalahan tidak diketahui"}")
                } finally {
                    screenshot.recycle()
                    running.set(false)
                }
            }.start()
        }
    }


    private fun rotatePlacement(placement: String): String {
        val rows = placement.split("/")
        if (rows.size != 8) throw IllegalStateException("Format papan tidak valid")
        val expanded = rows.map { row ->
            buildList {
                row.forEach { ch ->
                    if (ch.isDigit()) repeat(ch.digitToInt()) { add('.') } else add(ch)
                }
            }
        }
        return expanded.asReversed().map { row ->
            val reversed = row.asReversed()
            val out = StringBuilder()
            var empty = 0
            reversed.forEach { p ->
                if (p == '.') empty++ else {
                    if (empty > 0) { out.append(empty); empty = 0 }
                    out.append(p)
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

    private fun notify(message: String) {
        Handler(Looper.getMainLooper()).post {
            Toast.makeText(service, message, Toast.LENGTH_LONG).show()
        }
    }
}
