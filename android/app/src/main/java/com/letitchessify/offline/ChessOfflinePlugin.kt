package com.letitchessify.offline

import android.content.ContentValues
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Base64
import android.util.Log
import com.getcapacitor.JSArray
import com.getcapacitor.JSObject
import com.getcapacitor.Plugin
import com.getcapacitor.PluginCall
import com.getcapacitor.PluginMethod
import com.getcapacitor.annotation.CapacitorPlugin
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Native replacement for backend/main.py's FastAPI endpoints. Every
 * response built here matches main.py's actual return dicts field-for-
 * field (snake_case keys included) so frontend-integration/chessNative.ts
 * can be a true drop-in for the old chess.js -- see that file's own
 * comments for the exact shape each method returns.
 */
@CapacitorPlugin(name = "ChessOffline")
class ChessOfflinePlugin : Plugin() {

    private lateinit var modelRunner: ModelRunner
    private lateinit var stockfish: StockfishEngine

    override fun load() {
        super.load()
        modelRunner = ModelRunner(context)
        stockfish = StockfishEngine(context)
    }

    @PluginMethod
    fun health(call: PluginCall) {
        val result = JSObject()
        result.put("status", "ok")
        result.put("synthetic_classifier_loaded", modelRunner.syntheticClassifierLoaded)
        result.put("physical_classifier_loaded", modelRunner.physicalClassifierLoaded)
        result.put("stockfish_loaded", stockfish.isAvailable())
        call.resolve(result)
    }

    // Mirrors /detect-corners
    @PluginMethod
    fun detectCorners(call: PluginCall) {
        val imageBase64 = call.getString("imageBase64") ?: return call.reject("imageBase64 required")
        val isPhysical = call.getBoolean("isPhysical") ?: false
        val bitmap = modelRunner.downscaleBitmapIfNeeded(decodeBase64(imageBase64))

        CoroutineScope(Dispatchers.Default).launch {
            try {
                val t0 = System.currentTimeMillis()
                val result = if (isPhysical) modelRunner.detectCornersPhysical(bitmap) else modelRunner.detectCornersDigital(bitmap)
                Log.d("ChessOfflinePlugin", "detectCorners (isPhysical=$isPhysical) took ${System.currentTimeMillis() - t0}ms total")

                val out = JSObject()
                out.put("success", result.success)
                out.put("message", result.message)
                out.put("original_image_b64", encodeBase64(bitmap))
                if (result.needsReupload) out.put("needs_reupload", true)
                if (result.needsManual) out.put("needs_manual", true)

                if (result.success) {
                    out.put("is_physical", isPhysical)
                    out.put("corners", cornersToJsArray(result.corners!!))
                    out.put("grid", gridToJsArray(result.grid!!))
                    out.put("tier_used", result.tierUsed)
                    result.cornerConfidence?.let { out.put("corner_confidence", it) }
                    val tOverlay = System.currentTimeMillis()
                    val overlayBitmap = modelRunner.makeDebugOverlayBitmap(bitmap, result.grid)
                    Log.d("ChessOfflinePlugin", "overlay draw + encode took ${System.currentTimeMillis() - tOverlay}ms")
                    out.put("overlay_image_b64", encodeBase64(overlayBitmap))
                }
                call.resolve(out)
            } catch (e: Exception) {
                call.reject("detectCorners failed: ${e.message}", e)
            }
        }
    }

    // Mirrors /refine-corners
    @PluginMethod
    fun refineCorners(call: PluginCall) {
        val imageBase64 = call.getString("imageBase64") ?: return call.reject("imageBase64 required")
        val cornersArr = call.getArray("corners") ?: return call.reject("corners required")
        try {
            val bitmap = modelRunner.downscaleBitmapIfNeeded(decodeBase64(imageBase64))
            val corners = jsArrayOfPairsToCorners(cornersArr)
            val grid = modelRunner.refineCorners(corners)

            val out = JSObject()
            out.put("success", true)
            val n = grid.size - 1
            out.put("corners", cornersToJsArray(listOf(
                grid[0][0].toList(), grid[0][n].toList(), grid[n][n].toList(), grid[n][0].toList()
            )))
            out.put("grid", gridToJsArray(grid))
            val overlayBitmap = modelRunner.makeDebugOverlayBitmap(bitmap, grid)
            out.put("overlay_image_b64", encodeBase64(overlayBitmap))
            call.resolve(out)
        } catch (e: Exception) {
            call.reject("refineCorners failed: ${e.message}", e)
        }
    }

    /**
     * DEBUG ONLY -- not part of the original Python API contract. Returns a
     * mosaic image of all 64 squares as the classifier actually sees them
     * (post-slice, post-preprocess, pre-resize), for diagnosing "grid looks
     * right but classification is wrong" -- if any square's crop looks
     * visibly wrong here, the bug is in slicing/preprocessing; if crops all
     * look clean and correctly-cropped but labels are still wrong, the bug
     * is in the model/classifier step itself.
     */
    @PluginMethod
    fun debugPreprocessMosaic(call: PluginCall) {
        val imageBase64 = call.getString("imageBase64") ?: return call.reject("imageBase64 required")
        val gridArr = call.getArray("grid") ?: return call.reject("grid required")
        val bitmap = modelRunner.downscaleBitmapIfNeeded(decodeBase64(imageBase64))

        CoroutineScope(Dispatchers.Default).launch {
            try {
                val grid = jsArrayToGrid(gridArr)
                val mosaicBitmap = modelRunner.makeDigitalPreprocessMosaic(bitmap, grid)
                val out = JSObject()
                out.put("success", true)
                out.put("mosaic_image_b64", encodeBase64(mosaicBitmap))
                call.resolve(out)
            } catch (e: Exception) {
                call.reject("debugPreprocessMosaic failed: ${e.message}", e)
            }
        }
    }

    // Mirrors /classify
    @PluginMethod
    fun classify(call: PluginCall) {
        val imageBase64 = call.getString("imageBase64") ?: return call.reject("imageBase64 required")
        val isPhysical = call.getBoolean("isPhysical") ?: false
        val gridArr = call.getArray("grid") ?: return call.reject("grid required")
        val bitmap = modelRunner.downscaleBitmapIfNeeded(decodeBase64(imageBase64))

        CoroutineScope(Dispatchers.Default).launch {
            try {
                val grid = jsArrayToGrid(gridArr)
                val t0 = System.currentTimeMillis()
                val result = modelRunner.classifyBoard(bitmap, grid, isPhysical)
                Log.d("ChessOfflinePlugin", "classify (isPhysical=$isPhysical) took ${System.currentTimeMillis() - t0}ms total")

                val out = JSObject()
                out.put("success", true)
                out.put("is_physical", isPhysical)
                out.put("fen", result.fen)
                out.put("warnings", stringListToJsArray(result.warnings))

                val squareLabelsObj = JSObject()
                result.squareLabels.forEach { (sq, label) -> squareLabelsObj.put(sq, label) }
                out.put("square_labels", squareLabelsObj)

                val confidencesObj = JSObject()
                result.confidences.forEach { (sq, conf) -> confidencesObj.put(sq, conf) }
                out.put("confidences", confidencesObj)

                val lowConfArr = JSArray()
                result.lowConfidenceSquares.forEach { entry ->
                    val obj = JSObject()
                    entry.forEach { (k, v) -> obj.put(k, v) }
                    lowConfArr.put(obj)
                }
                out.put("low_confidence_squares", lowConfArr)

                result.cornerDetectionConfidence?.let { out.put("corner_detection_confidence", it) }

                call.resolve(out)
            } catch (e: Exception) {
                call.reject("classify failed: ${e.message}", e)
            }
        }
    }

    // Mirrors /edit-fen
    @PluginMethod
    fun editFen(call: PluginCall) {
        val squareLabelsObj = call.getObject("squareLabels") ?: return call.reject("squareLabels required")
        val turn = call.getString("turn") ?: "w"

        try {
            // squareLabels keys are square NAMES (e.g. "e4"), matching
            // edit_fen's chess.parse_square(k) handling for 2-char keys.
            val squareLabels = mutableMapOf<Int, String>()
            val keys = squareLabelsObj.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                val sqIdx = squareNameToIndex(key) ?: key.toIntOrNull() ?: continue
                squareLabels[sqIdx] = squareLabelsObj.getString(key) ?: continue
            }

            val (fen, warnings) = ChessFen.labelsToFen(squareLabels, turn)
            val out = JSObject()
            out.put("success", true)
            out.put("fen", fen)
            out.put("warnings", stringListToJsArray(warnings))
            call.resolve(out)
        } catch (e: Exception) {
            call.reject("editFen failed: ${e.message}", e)
        }
    }

    // NEW -- genuine "download" for the exported PGN. The previous
    // approach (write to Cache dir, hand off via @capacitor/share) only
    // ever surfaces apps that register as an ACTION_SEND receiver
    // (Telegram, WhatsApp, etc). A plain "save to my device" target
    // generally does NOT register as a share receiver, so it never
    // appeared in that chooser no matter what -- that wasn't a bug in
    // the share call, the share sheet was just never the right
    // mechanism for "download". This writes straight into the public
    // Downloads collection instead, which is what an actual download
    // needs to do.
    @PluginMethod
    fun savePgnToDownloads(call: PluginCall) {
        val fileName = call.getString("fileName") ?: return call.reject("fileName required")
        val content = call.getString("content") ?: return call.reject("content required")

        try {
            val resolver = context.contentResolver
            val uri: Uri?

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                // Android 10+ -- MediaStore's Downloads collection. No
                // WRITE_EXTERNAL_STORAGE permission needed under scoped
                // storage since we're inserting via MediaStore, not
                // touching the filesystem path directly.
                val values = ContentValues().apply {
                    put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                    put(MediaStore.Downloads.MIME_TYPE, "text/plain")
                    put(MediaStore.Downloads.IS_PENDING, 1)
                }
                uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                    ?: return call.reject("Could not create file in Downloads")
                resolver.openOutputStream(uri)?.use { it.write(content.toByteArray(Charsets.UTF_8)) }
                    ?: return call.reject("Could not open output stream")
                values.clear()
                values.put(MediaStore.Downloads.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
            } else {
                // Android 9 and below -- scoped storage doesn't apply, so
                // this needs WRITE_EXTERNAL_STORAGE (maxSdkVersion="28")
                // declared in AndroidManifest.xml. Writes the actual
                // public Downloads directory and scans it in so it shows
                // up immediately in Files apps / over USB, same as
                // anything the system Download Manager saves.
                val downloadsDir = Environment.getExternalStoragePublicDirectory(
                    Environment.DIRECTORY_DOWNLOADS
                )
                if (!downloadsDir.exists()) downloadsDir.mkdirs()
                val file = java.io.File(downloadsDir, fileName)
                file.writeText(content, Charsets.UTF_8)
                MediaScannerConnection.scanFile(
                    context, arrayOf(file.absolutePath), arrayOf("text/plain"), null
                )
                uri = Uri.fromFile(file)
            }

            val out = JSObject()
            out.put("success", true)
            out.put("uri", uri.toString())
            call.resolve(out)
        } catch (e: Exception) {
            call.reject("savePgnToDownloads failed: ${e.message}", e)
        }
    }

    // Live handles for in-flight analyzeStream calls, keyed by the
    // PluginCall's callbackId, so cancelAnalyzeStream can reach in and stop
    // the right one. Mirrors the Python side's per-connection cancel_event
    // (there, one per WebSocket; here, one per callback-style plugin call).
    private val activeStreams = java.util.concurrent.ConcurrentHashMap<String, StockfishEngine.StreamHandle>()

    /**
     * Mirrors /ws/analyze. Capacitor has no WebSocket-to-native concept, so
     * this uses Capacitor's "callback" plugin method pattern instead (the
     * same pattern Geolocation.watchPosition uses): the JS side calls this
     * with a callback function rather than awaiting a single Promise, and
     * this method calls call.resolve() once per depth update instead of
     * once total. See frontend-integration/chessNative.ts's analyzeStream
     * for the JS-side half of this contract.
     *
     * IMPORTANT for the frontend.build.gradle setup: this relies on
     * PluginCall.setKeepAlive(true) keeping the call alive across multiple
     * resolve() calls, which is standard Capacitor Android plugin API --
     * verify against your pulled Capacitor version's PluginCall docs if
     * this doesn't behave as expected, since keepAlive callback methods
     * are a less common pattern than one-shot Promise methods.
     */
    @PluginMethod(returnType = PluginMethod.RETURN_CALLBACK)
    fun analyzeStream(call: PluginCall) {
        val fen = call.getString("fen") ?: return call.reject("fen required")
        val numMoves = (call.getInt("numMoves") ?: 3).coerceAtMost(5)
        val unlimited = call.getBoolean("unlimited") ?: false

        call.setKeepAlive(true)
        val callbackId = call.callbackId

        CoroutineScope(Dispatchers.Default).launch {
            try {
                stockfish.analyzeStream(
                    fen = fen,
                    numMoves = numMoves,
                    unlimited = unlimited,
                    onHandleReady = { handle -> activeStreams[callbackId] = handle },
                    onUpdate = { update ->
                        val out = JSObject()
                        out.put("success", true)
                        out.put("eval_cp", update.result.evalCp)
                        out.put("eval_type", update.result.evalType)
                        out.put("mate_in", update.result.mateIn ?: JSObject.NULL)
                        out.put("depth", update.depth ?: JSObject.NULL)
                        out.put("done", update.done)

                        val movesArr = JSArray()
                        for (m in update.result.bestMoves) {
                            val mObj = JSObject()
                            mObj.put("uci", m.uci)
                            mObj.put("san", m.san)
                            mObj.put("eval_cp", m.evalCp ?: JSObject.NULL)
                            mObj.put("eval_type", m.evalType)
                            mObj.put("mate_in", m.mateIn ?: JSObject.NULL)
                            movesArr.put(mObj)
                        }
                        out.put("best_moves", movesArr)
                        out.put("score_bar", update.result.scoreBar)

                        call.resolve(out)
                        if (update.done) {
                            activeStreams.remove(callbackId)
                            call.setKeepAlive(false)
                        }
                    }
                )
            } catch (e: Exception) {
                val err = JSObject()
                err.put("success", false)
                err.put("error", e.message ?: "Analysis failed")
                call.resolve(err)
                activeStreams.remove(callbackId)
                call.setKeepAlive(false)
            }
        }
    }

    /**
     * Mirrors the disconnect-triggered cancel_event.set() path in
     * ws_analyze -- JS side calls this (with the callbackId returned by
     * the analyzeStream call) when the user navigates away or a newer
     * analysis supersedes this one, same as chessNative.ts's returned
     * stop function.
     */
    @PluginMethod
    fun cancelAnalyzeStream(call: PluginCall) {
        val callbackId = call.getString("callbackId")
        if (callbackId != null) {
            activeStreams.remove(callbackId)?.cancel()
        }
        call.resolve()
    }

    // Mirrors /analyze
    @PluginMethod
    fun analyze(call: PluginCall) {
        val fen = call.getString("fen") ?: return call.reject("fen required")
        val numMoves = (call.getInt("numMoves") ?: 3).coerceAtMost(5)

        CoroutineScope(Dispatchers.Default).launch {
            try {
                val result = stockfish.analyze(fen, numMoves)

                val out = JSObject()
                out.put("success", true)
                out.put("eval_cp", result.evalCp)
                out.put("eval_type", result.evalType)
                result.mateIn?.let { out.put("mate_in", it) } ?: out.put("mate_in", JSObject.NULL)

                val movesArr = JSArray()
                for (m in result.bestMoves) {
                    val mObj = JSObject()
                    mObj.put("uci", m.uci)
                    mObj.put("san", m.san) // falls back to raw UCI until chesslib SAN is wired up, see StockfishEngine.kt
                    mObj.put("eval_cp", m.evalCp ?: JSObject.NULL)
                    mObj.put("eval_type", m.evalType)
                    mObj.put("mate_in", m.mateIn ?: JSObject.NULL)
                    movesArr.put(mObj)
                }
                out.put("best_moves", movesArr)
                out.put("score_bar", result.scoreBar)
                call.resolve(out)
            } catch (e: Exception) {
                call.reject("analyze failed: ${e.message}", e)
            }
        }
    }

    // ── Helpers ──────────────────────────────────────────────────────────

    private fun decodeBase64(base64: String): Bitmap {
        val clean = base64.substringAfter(",", base64)
        val bytes = Base64.decode(clean, Base64.DEFAULT)
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
    }

    private fun encodeBase64(bitmap: Bitmap): String {
        val stream = java.io.ByteArrayOutputStream()
        // Switched from lossless PNG to JPEG-70, paired with
        // ModelRunner.downscaleBitmapIfNeeded's maxDim=1100 -- empirically
        // tuned to land near ~100KB per image (was ~3.3MB as PNG despite
        // the same downscaled resolution, since PNG doesn't discard the
        // fine sensor noise/grain that was inflating file size). This also
        // has a real, confirmed secondary benefit beyond payload size:
        // JPEG's lossy compression suppresses exactly the kind of
        // high-frequency camera grain that was measurably correlated with
        // wrong classification results on a raw/uncompressed test photo --
        // independent of and in addition to the resolution reduction.
        bitmap.compress(Bitmap.CompressFormat.JPEG, 70, stream)
        return Base64.encodeToString(stream.toByteArray(), Base64.NO_WRAP)
    }

    /** [[x,y],[x,y],...] -- matches Python's np.array(...).tolist(), not {x,y} objects. */
    private fun cornersToJsArray(corners: List<List<Double>>): JSArray {
        val arr = JSArray()
        for (c in corners) {
            val pair = JSArray()
            pair.put(c[0]); pair.put(c[1])
            arr.put(pair)
        }
        return arr
    }

    private fun jsArrayOfPairsToCorners(arr: JSArray): List<CornerOrdering.Point> {
        val points = mutableListOf<CornerOrdering.Point>()
        for (i in 0 until arr.length()) {
            val pair = arr.getJSONArray(i)
            points.add(CornerOrdering.Point(pair.getDouble(0).toFloat(), pair.getDouble(1).toFloat()))
        }
        return points
    }

    /** (9,9,2) nested array, matching grid_to_list(grid) = grid.tolist(). */
    private fun gridToJsArray(grid: Array<Array<DoubleArray>>): JSArray {
        val outer = JSArray()
        for (row in grid) {
            val rowArr = JSArray()
            for (pt in row) {
                val ptArr = JSArray()
                ptArr.put(pt[0]); ptArr.put(pt[1])
                rowArr.put(ptArr)
            }
            outer.put(rowArr)
        }
        return outer
    }

    private fun jsArrayToGrid(arr: JSArray): Array<Array<DoubleArray>> {
        val n = arr.length()
        return Array(n) { i ->
            val row = arr.getJSONArray(i)
            Array(row.length()) { j ->
                val pt = row.getJSONArray(j)
                doubleArrayOf(pt.getDouble(0), pt.getDouble(1))
            }
        }
    }

    private fun stringListToJsArray(list: List<String>): JSArray {
        val arr = JSArray()
        list.forEach { arr.put(it) }
        return arr
    }

    /** Mirrors chess.parse_square() for algebraic square names like "e4". */
    private fun squareNameToIndex(name: String): Int? {
        if (name.length != 2) return null
        val file = name[0] - 'a'
        val rank = name[1] - '1'
        if (file !in 0..7 || rank !in 0..7) return null
        return rank * 8 + file
    }
}