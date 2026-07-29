package com.letitchessify.offline

import android.content.Context
import com.github.bhlangonijr.chesslib.Board
import com.github.bhlangonijr.chesslib.Piece
import com.github.bhlangonijr.chesslib.Side
import com.github.bhlangonijr.chesslib.move.Move
import com.github.bhlangonijr.chesslib.move.MoveList
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min

/**
 * Direct Kotlin port of backend/engine.py.
 *
 * Mirrors StockfishEngine.analyze() line-for-line:
 *  - opens the UCI process fresh in analyze() and closes it after
 *    (matches Python's `with SimpleEngine.popen_uci(...) as engine:` scope)
 *  - uses multipv for top-N moves
 *  - white-POV score used for score bar + eval_cp, matching `score.white()`
 *  - same mate-score-of-0 edge case handling as the Python comments describe
 *  - same cp_to_bar sigmoid mapping
 *
 * SAN generation needs a real chess rules engine (python-chess did this on
 * the Python side). This port uses bhlangonijr/chesslib for board state +
 * SAN -- add to android/app/build.gradle:
 *
 *   repositories { maven { url 'https://jitpack.io' } }
 *   dependencies {
 *       implementation 'com.github.bhlangonijr:chesslib:1.3.3'
 *   }
 *
 * (Check the latest version tag on https://github.com/bhlangonijr/chesslib
 * -- API used below is board.loadFromFen, board.doMove, board.fen,
 * board.sideToMove, and Square.fromValue. If your pulled version's API
 * differs slightly, uciToMove/sanForUciMove are the spots to adjust.)
 */
class StockfishEngine(private val context: Context) {

    // Config -- mirrors StockfishEngine.__init__ defaults. NOTE: main.py's
    // startup() was updated to StockfishEngine(depth=50, move_time=12) --
    // depth ceiling raised from 40 as part of adding the unlimited-analysis
    // toggle (the 12s cap itself is unchanged; only the depth ceiling and
    // the addition of the `unlimited` override below let a user bypass it).
    var depth: Int = 50
    var moveTimeMs: Long = 12000L // Python's move_time=12 seconds

    val path: String by lazy { resolveStockfishPath() }

    fun isAvailable(): Boolean = java.io.File(path).exists()

    /**
     * Mirrors find_stockfish(): the bundled binary lives in jniLibs and gets
     * installed to nativeLibraryDir at install time -- there's no PATH search
     * needed on Android since we control exactly where it ends up.
     */
    private fun resolveStockfishPath(): String {
        return "${context.applicationInfo.nativeLibraryDir}/libstockfish.so"
    }

    data class MoveResult(
        val uci: String,
        val san: String,
        val evalCp: Int?,
        val evalType: String, // "cp" or "mate"
        val mateIn: Int?
    )

    data class AnalysisResult(
        val evalCp: Int,
        val evalType: String,
        val mateIn: Int?,
        val bestMoves: List<MoveResult>,
        val scoreBar: Double
    )

    /**
     * Direct port of StockfishEngine.analyze(fen, turn, num_moves).
     * Opens a fresh UCI process per call, same as the Python `with` block.
     */
    fun analyze(fen: String, numMoves: Int = 3): AnalysisResult {
        val board = Board()
        try {
            board.loadFromFen(fen)
        } catch (e: Exception) {
            throw IllegalArgumentException("Invalid FEN: ${e.message}", e)
        }

        if (!isAvailable()) {
            throw IllegalStateException(
                "Stockfish binary not found at $path -- check it was bundled " +
                "under jniLibs/<abi>/libstockfish.so"
            )
        }

        val process = ProcessBuilder(path).redirectErrorStream(true).start()
        val writer = OutputStreamWriter(process.outputStream)
        val reader = BufferedReader(InputStreamReader(process.inputStream))

        try {
            send(writer, "uci")
            waitForToken(reader, "uciok")

            send(writer, "setoption name MultiPV value $numMoves")

            send(writer, "isready")
            waitForToken(reader, "readyok")

            send(writer, "position fen $fen")
            // Python's Limit(depth=self.depth, time=self.move_time) races both
            // constraints; `go depth D movetime T` mirrors that in UCI.
            send(writer, "go depth $depth movetime $moveTimeMs")

            val pvLines = collectMultiPvInfo(reader, numMoves, board.sideToMove == Side.WHITE)
            return buildResult(pvLines, board, fen, numMoves)
        } finally {
            try {
                send(writer, "quit")
            } catch (e: Exception) {
            }
            process.destroy()
        }
    }

    /**
     * Direct port of the shared logic in both analyze() and
     * _snapshot_from_lines() -- both build the same result shape from a
     * multipv-index -> PvInfo map, so this is factored out once here and
     * reused by both analyze() and analyzeStream() below.
     */
    private fun buildResult(pvLines: Map<Int, PvInfo>, board: Board, fen: String, numMoves: Int): AnalysisResult {
        if (pvLines.isEmpty()) return emptyResult()
        val primary = pvLines[1] ?: return emptyResult()

        var evalCp: Int
        var evalType = "cp"
        var mateIn: Int? = null

        if (primary.isMate) {
            evalType = "mate"
            mateIn = primary.mateIn
            evalCp = if (mateIn == 0) {
                if (board.sideToMove == Side.WHITE) -10000 else 10000
            } else {
                if (mateIn!! > 0) 10000 else -10000
            }
        } else {
            evalCp = primary.cpWhitePov ?: 0
        }

        val scoreBar = cpToBar(evalCp)

        val bestMoves = mutableListOf<MoveResult>()
        for (i in 1..numMoves) {
            val info = pvLines[i] ?: continue
            val move = info.firstMoveUci ?: continue

            var mvCp: Int? = null
            var mvType = "cp"
            var mvMate: Int? = null

            if (info.isMate) {
                mvType = "mate"
                mvMate = info.mateIn
                mvCp = if (mvMate == 0) {
                    val boardAfter = Board()
                    boardAfter.loadFromFen(fen)
                    applyUciMove(boardAfter, move)
                    if (boardAfter.sideToMove == Side.WHITE) -10000 else 10000
                } else {
                    if (mvMate!! > 0) 10000 else -10000
                }
            } else {
                mvCp = info.cpWhitePov
            }

            val san = sanForUciMove(board, move)

            bestMoves.add(
                MoveResult(
                    uci = move,
                    san = san,
                    evalCp = mvCp,
                    evalType = mvType,
                    mateIn = mvMate?.let { kotlin.math.abs(it) }
                )
            )
        }

        return AnalysisResult(
            evalCp = evalCp,
            evalType = evalType,
            mateIn = mateIn,
            bestMoves = bestMoves,
            scoreBar = scoreBar
        )
    }

    data class StreamUpdate(val result: AnalysisResult, val depth: Int?, val done: Boolean)

    /**
     * Handle returned by analyzeStream() so the caller can cancel an
     * in-flight analysis (matches Python's cancel_event -- here, cancelling
     * destroys the UCI process, which unblocks readLine() with an
     * IOException/EOF that analyzeStream catches and treats as "stop").
     */
    class StreamHandle(private val process: Process) {
        @Volatile var cancelled = false
            private set
        fun cancel() {
            cancelled = true
            process.destroy()
        }
    }

    /**
     * Direct port of analyze_stream() + _snapshot_from_lines(): runs one
     * UCI search and invokes onUpdate() once per depth's completed multipv
     * sweep (not once per raw "info" line -- a full sweep at one depth is
     * only truly complete when multipv=1 of the NEXT depth arrives, same
     * reasoning as the Python docstring: emitting on every line 1 update
     * mixes a fresh #1 move with stale #2/#3 moves from the previous
     * depth). onUpdate is called on the SAME thread analyzeStream() runs
     * on -- call this from a background thread/coroutine, never the main
     * thread, since it blocks on process I/O throughout.
     *
     * Returns a StreamHandle immediately-ish (after starting the process)
     * so the caller who launched this on a background thread can still
     * reach in and cancel it from elsewhere; the function itself keeps
     * running (blocking) until the search completes or is cancelled.
     * unlimited: if true, ignores moveTimeMs entirely and searches purely
     * to `depth` (the configured ceiling), however long that takes --
     * mirrors analyze_stream()'s unlimited param exactly, including the
     * expectation that the CALLER cancels the search themselves (via the
     * returned StreamHandle) when the user moves to a new position, since
     * there's no time-based exit to end it otherwise.
     */
    fun analyzeStream(fen: String, numMoves: Int = 3, unlimited: Boolean = false, onHandleReady: (StreamHandle) -> Unit, onUpdate: (StreamUpdate) -> Unit) {
        val board = Board()
        try {
            board.loadFromFen(fen)
        } catch (e: Exception) {
            throw IllegalArgumentException("Invalid FEN: ${e.message}", e)
        }

        if (!isAvailable()) {
            throw IllegalStateException("Stockfish binary not found at $path")
        }

        val process = ProcessBuilder(path).redirectErrorStream(true).start()
        val handle = StreamHandle(process)
        onHandleReady(handle)

        val writer = OutputStreamWriter(process.outputStream)
        val reader = BufferedReader(InputStreamReader(process.inputStream))

        try {
            send(writer, "uci")
            waitForToken(reader, "uciok")
            send(writer, "setoption name MultiPV value $numMoves")
            send(writer, "isready")
            waitForToken(reader, "readyok")
            send(writer, "position fen $fen")
            // Mirrors Python's `limit = Limit(depth=self.depth, time=move_time)
            // if move_time else Limit(depth=self.depth)` -- movetime is
            // omitted from the UCI command entirely when unlimited, not
            // just set to a huge number, matching a genuine depth-only
            // search with no time bound.
            if (unlimited) {
                send(writer, "go depth $depth")
            } else {
                send(writer, "go depth $depth movetime $moveTimeMs")
            }

            val pendingLines = mutableMapOf<Int, PvInfo>()
            var pendingDepth: Int? = null

            while (!handle.cancelled) {
                val line = try {
                    reader.readLine()
                } catch (e: Exception) {
                    break // process destroyed by cancel() -- stop reading
                } ?: break

                if (line.startsWith("bestmove")) break
                if (!line.startsWith("info")) continue
                if (!line.contains(" pv ")) continue

                val info = parseInfoLine(line, numMoves, board.sideToMove == Side.WHITE) ?: continue
                val pvIndex = info.second
                val pvInfo = info.first

                if (pvIndex == 1 && pendingLines.isNotEmpty()) {
                    // Line 1 of a new depth arriving means the previous
                    // depth's sweep just finished -- flush it now.
                    val snapshot = buildResult(pendingLines, board, fen, numMoves)
                    onUpdate(StreamUpdate(snapshot, pendingDepth, done = false))
                    pendingLines.clear()
                }

                pendingLines[pvIndex] = pvInfo
                pendingDepth = pvInfo.depth
            }

            if (!handle.cancelled && pendingLines.isNotEmpty()) {
                val final = buildResult(pendingLines, board, fen, numMoves)
                onUpdate(StreamUpdate(final, pendingDepth, done = true))
            }
        } finally {
            try { send(writer, "quit") } catch (e: Exception) { }
            process.destroy()
        }
    }

    /**
     * Parses a single "info ... multipv N ... score ... pv move ..." line
     * into (PvInfo, multipvIndex), or null if not a scored pv line.
     *
     * FIXED: UCI's "score cp" is always reported from the perspective of
     * whoever's turn it is to move IN THE ANALYZED POSITION -- not always
     * White's. This function used to store that value directly with no
     * sign conversion at all, which was correct exactly when analyzing a
     * White-to-move position and backwards for Black-to-move -- meaning
     * the eval bar's sign flipped every single ply while stepping through
     * a game (White-to-move, Black-to-move, White-to-move, ...), since
     * that alternation is exactly what determines whether the missing
     * negation mattered. sideToMoveIsWhite must reflect the ACTUAL side
     * to move in the position being analysed (from the loaded board),
     * not be assumed.
     */
    private fun parseInfoLine(line: String, numMoves: Int, sideToMoveIsWhite: Boolean): Pair<PvInfo, Int>? {
        val tokens = line.trim().split(Regex("\\s+"))
        var multipvIdx = 1
        var idx = 0
        var cpVal: Int? = null
        var mateVal: Int? = null
        var firstMove: String? = null
        var depthVal: Int? = null

        while (idx < tokens.size) {
            when (tokens[idx]) {
                "depth" -> { depthVal = tokens.getOrNull(idx + 1)?.toIntOrNull(); idx += 2 }
                "multipv" -> { multipvIdx = tokens.getOrNull(idx + 1)?.toIntOrNull() ?: 1; idx += 2 }
                "score" -> {
                    val kind = tokens.getOrNull(idx + 1)
                    val value = tokens.getOrNull(idx + 2)?.toIntOrNull()
                    if (kind == "cp") cpVal = value
                    if (kind == "mate") mateVal = value
                    idx += 3
                }
                "pv" -> { firstMove = tokens.getOrNull(idx + 1); idx = tokens.size }
                else -> idx += 1
            }
        }
        if (multipvIdx > numMoves) return null

        val info = PvInfo()
        info.firstMoveUci = firstMove
        info.depth = depthVal
        if (mateVal != null) {
            info.isMate = true
            // Mate score sign has the SAME side-to-move-relative convention
            // as cp -- also needs converting to white-POV here, not just
            // in the mate_in==0 special case buildResult() already handles.
            info.mateIn = if (sideToMoveIsWhite) mateVal else -mateVal
        } else if (cpVal != null) {
            info.isMate = false
            info.cpWhitePov = if (sideToMoveIsWhite) cpVal else -cpVal
        }
        return Pair(info, multipvIdx)
    }

    // UCI info-line parsing

    private data class PvInfo(
        var isMate: Boolean = false,
        var mateIn: Int? = null,
        var cpWhitePov: Int? = null,
        var firstMoveUci: String? = null,
        var depth: Int? = null
    )

    /**
     * Reads "info ... multipv N ... score (cp X | mate X) ... pv move1 ..."
     * lines until "bestmove", keeping the latest line seen per multipv index.
     */
    private fun collectMultiPvInfo(reader: BufferedReader, numMoves: Int, sideToMoveIsWhite: Boolean): Map<Int, PvInfo> {
        val results = mutableMapOf<Int, PvInfo>()
        var line: String?
        while (true) {
            line = reader.readLine() ?: break
            if (line.startsWith("bestmove")) break
            if (!line.startsWith("info")) continue
            if (!line.contains(" pv ")) continue

            val parsed = parseInfoLine(line, numMoves, sideToMoveIsWhite) ?: continue
            results[parsed.second] = parsed.first
        }
        return results
    }

    // Helpers

    private fun send(writer: OutputStreamWriter, cmd: String) {
        writer.write("$cmd\n")
        writer.flush()
    }

    private fun waitForToken(reader: BufferedReader, token: String) {
        var line: String?
        while (true) {
            line = reader.readLine() ?: break
            if (line.contains(token)) return
        }
    }

    private fun applyUciMove(board: Board, uciMove: String) {
        val move = uciToMove(board, uciMove)
        board.doMove(move)
    }

    private fun uciToMove(board: Board, uciMove: String): Move {
        val from = uciMove.substring(0, 2)
        val to = uciMove.substring(2, 4)
        val fromSq = com.github.bhlangonijr.chesslib.Square.fromValue(from.uppercase())
        val toSq = com.github.bhlangonijr.chesslib.Square.fromValue(to.uppercase())

        // 5-char UCI moves (e.g. "e7e8q") carry a promotion piece as the
        // final character. This was previously silently dropped -- Move
        // was always constructed with just (from, to), producing a plain
        // non-promotion Move for what the engine actually reported as a
        // promotion, which is an invalid/incorrect Move object downstream.
        if (uciMove.length >= 5) {
            val isWhite = board.sideToMove == Side.WHITE
            val promotionPiece = when (uciMove[4].lowercaseChar()) {
                'q' -> if (isWhite) Piece.WHITE_QUEEN else Piece.BLACK_QUEEN
                'r' -> if (isWhite) Piece.WHITE_ROOK else Piece.BLACK_ROOK
                'b' -> if (isWhite) Piece.WHITE_BISHOP else Piece.BLACK_BISHOP
                'n' -> if (isWhite) Piece.WHITE_KNIGHT else Piece.BLACK_KNIGHT
                else -> Piece.NONE
            }
            return Move(fromSq, toSq, promotionPiece)
        }

        return Move(fromSq, toSq)
    }

    /**
     * Mirrors `board.san(move)` with the `except: san = move.uci()` fallback.
     *
     * chesslib's Move.getSan() only ever returns a non-null SAN when the
     * Move came from parsing a PGN -- it's not populated for a Move built
     * programmatically from a UCI string like the one above. Building a
     * MoveList from the current position, adding the move, and reading
     * back toSanArray() is what actually generates SAN correctly.
     */
    private fun sanForUciMove(board: Board, uciMove: String): String {
        return try {
            val moveList = MoveList(board.fen)
            val move = uciToMove(board, uciMove)
            moveList.add(move)
            val sanArray = moveList.toSanArray()
            sanArray[sanArray.size - 1]
        } catch (e: Exception) {
            uciMove
        }
    }

    /**
     * Direct port of cp_to_bar(): sigmoid mapping to [-1.0, 1.0].
     */
    private fun cpToBar(cp: Int?): Double {
        if (cp == null) return 0.0
        val clamped = max(-10000, min(10000, cp))
        return 2.0 / (1.0 + exp(-clamped / 400.0)) - 1.0
    }

    private fun emptyResult() = AnalysisResult(
        evalCp = 0,
        evalType = "cp",
        mateIn = null,
        bestMoves = emptyList(),
        scoreBar = 0.0
    )
}