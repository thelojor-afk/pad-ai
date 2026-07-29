package com.letitchessify.offline

import android.content.Context
import android.graphics.Bitmap
import org.opencv.android.Utils
import org.opencv.core.Mat
import org.opencv.core.Rect
import org.opencv.imgproc.Imgproc
import kotlin.math.max

/**
 * Orchestrator wiring together CornerDetector, PieceDetector, BoardMapper,
 * Preprocessing, Classifier, ChessFen, and ChessboardGridDetector.
 *
 * Return shapes here are intentionally close to backend/main.py's actual
 * response dicts (DetectResult/ClassifyResult below), not simplified --
 * ChessOfflinePlugin.kt builds its JS-facing JSON directly from these,
 * matching the exact FastAPI contract so frontend-integration/chessNative.ts
 * can be a true drop-in replacement for the old chess.js.
 */
class ModelRunner(private val context: Context) {

    private val cornerDetector = CornerDetector(context)
    private val pieceDetector = PieceDetector(context)
    private val classifier = Classifier(context)

    val cornerModelLoaded: Boolean get() = true
    val pieceModelLoaded: Boolean get() = true
    val syntheticClassifierLoaded: Boolean get() = classifier.isLoaded(isPhysical = false)
    val physicalClassifierLoaded: Boolean get() = classifier.isLoaded(isPhysical = true)

    private fun bitmapToMat(bitmap: Bitmap): Mat {
        val rgba = Mat()
        Utils.bitmapToMat(bitmap, rgba)
        val bgr = Mat()
        Imgproc.cvtColor(rgba, bgr, Imgproc.COLOR_RGBA2BGR)
        rgba.release()
        return bgr
    }

    /**
     * Caps the longer edge at maxDim, applied to the BITMAP (not just
     * internally before detection) so it can run ONCE per request, before
     * original_image_b64 encoding, overlay drawing, AND detection all use
     * the SAME resulting bitmap -- keeping every corner/grid coordinate
     * returned to the frontend consistent with the image dimensions that
     * "original_image_b64" actually represents. (An earlier version of
     * this fix downscaled only inside bitmapToMat, used purely for
     * detection -- that left original_image_b64 at full original
     * resolution while corners/grid were computed in downscaled space, a
     * real coordinate-space mismatch that would have corrupted overlay
     * drawing and any later refineCorners/classify call.)
     *
     * See ChessOfflinePlugin's methods for where this gets called -- right
     * after decoding, before anything else touches the bitmap.
     *
     * WHY THIS EXISTS: a real, confirmed finding -- a raw 4-5MB phone
     * camera photo was both far slower AND produced wrong classification
     * results, compared to the SAME photo sent through Telegram first
     * (which compresses to ~100KB) -- fast and correct on the identical
     * pipeline. Two effects were conflated in that comparison:
     *   1. RESOLUTION: Telegram resizes to ~1280px before compressing. A
     *      raw camera photo is often 2-4x larger, and every CV step (not
     *      just Tier 1's own internal downscale-for-Hough-search) was
     *      doing dramatically more work than necessary against it.
     *   2. NOISE: real sensor grain isn't just cosmetic -- Canny can't
     *      tell "real board line" from "grain that looks like an edge,"
     *      and JPEG re-compression's lossy low-pass effect on fine detail
     *      measurably helped correctness, not just speed. INTER_AREA
     *      downscaling (area-averaging) has a similar implicit smoothing
     *      effect on high-frequency grain.
     * maxDim=1100, paired with encodeBase64's JPEG-quality-70 re-encode
     * (see ChessOfflinePlugin.kt), was tuned empirically against a real
     * 4MB/12MP test photo to land close to ~100KB -- comparable to what
     * Telegram's own compression produced on the same photo (178KB at
     * 960x1280), while staying well above Tier 1's own internal 750px
     * working resolution (so detection quality is unaffected either way)
     * and leaving enough per-square detail for classification (1100px /
     * 8 squares =~ 137px/square before the classifier's own 96px crop).
     */
    fun downscaleBitmapIfNeeded(bitmap: Bitmap, maxDim: Int = 1100): Bitmap {
        val longerEdge = max(bitmap.width, bitmap.height)
        if (longerEdge <= maxDim) return bitmap
        val scale = maxDim.toDouble() / longerEdge
        val newW = Math.round(bitmap.width * scale).toInt()
        val newH = Math.round(bitmap.height * scale).toInt()
        // filter=true -> bilinear, matches a reasonable quality/speed
        // tradeoff; the CV-side INTER_AREA smoothing on downstream Mats
        // still does most of the real noise-reduction work.
        return Bitmap.createScaledBitmap(bitmap, newW, newH, true)
    }

    /**
     * Direct port of make_debug_overlay(img, grid) from
     * chessboard_grid_segmentation.py: draws the 9 horizontal + 9 vertical
     * grid lines in green, plus a small red dot at each of the 81
     * intersection points. Takes/returns BGR Mats; caller converts to/from
     * Bitmap at the boundary.
     */
    fun makeDebugOverlay(img: Mat, grid: Array<Array<DoubleArray>>): Mat {
        val vis = img.clone()
        // NOTE: the original Python version used pure green lines, which
        // matched the "make_debug_overlay" reference exactly -- but green
        // is one of the most common chess board theme colors (chess.com's
        // default board is green, exactly like the test photo that
        // surfaced this). Green-on-green is invisible regardless of the
        // logic being correct, so this uses a color unlikely to appear in
        // any board theme (magenta) plus a black outline stroke underneath
        // so the grid stays visible against light OR dark squares either way.
        val outline = org.opencv.core.Scalar(0.0, 0.0, 0.0) // BGR black
        val magenta = org.opencv.core.Scalar(255.0, 0.0, 255.0) // BGR magenta
        val red = org.opencv.core.Scalar(0.0, 0.0, 255.0)
        val n = grid.size // 9

        fun drawLine(pts: List<org.opencv.core.Point>) {
            val mop = org.opencv.core.MatOfPoint(*pts.toTypedArray())
            // Outline first (thicker, black) then the bright line on top
            // (thinner) -- same "halo" trick used for map/diagram labels
            // to stay legible over any background color.
            Imgproc.polylines(vis, listOf(mop), false, outline, 4)
            Imgproc.polylines(vis, listOf(mop), false, magenta, 2)
        }

        // Horizontal lines: grid[i, :, :] -- one polyline per row i
        for (i in 0 until n) {
            drawLine(grid[i].map { org.opencv.core.Point(it[0], it[1]) })
        }
        // Vertical lines: grid[:, j, :] -- one polyline per column j
        for (j in 0 until n) {
            drawLine((0 until n).map { i -> org.opencv.core.Point(grid[i][j][0], grid[i][j][1]) })
        }
        // Intersection dots -- also outlined for the same reason
        for (i in 0 until n) {
            for (j in 0 until n) {
                val (x, y) = grid[i][j]
                val pt = org.opencv.core.Point(x, y)
                Imgproc.circle(vis, pt, 4, outline, -1)
                Imgproc.circle(vis, pt, 2, red, -1)
            }
        }
        return vis
    }

    /** Bitmap-in, Bitmap-out convenience wrapper around makeDebugOverlay for the plugin layer. */
    fun makeDebugOverlayBitmap(bitmap: Bitmap, grid: Array<Array<DoubleArray>>): Bitmap {
        val mat = bitmapToMat(bitmap)
        try {
            val overlay = makeDebugOverlay(mat, grid)
            val rgba = Mat()
            Imgproc.cvtColor(overlay, rgba, Imgproc.COLOR_BGR2RGBA)
            val outBitmap = Bitmap.createBitmap(rgba.cols(), rgba.rows(), Bitmap.Config.ARGB_8888)
            Utils.matToBitmap(rgba, outBitmap)
            overlay.release(); rgba.release()
            return outBitmap
        } finally {
            mat.release()
        }
    }

    /**
     * Direct port of make_mosaic() from chessboard_grid_segmentation.py --
     * assembles all 64 cropped cells into one grid image. This version
     * shows the PREPROCESSED (grayscale, background-normalized, CLAHE'd)
     * crops rather than the raw color ones, since that's exactly what
     * Classifier.classifyBatch actually receives -- the most direct
     * possible diagnostic for "grid looks right but classification is
     * wrong": if a square's crop looks visibly wrong/misaligned/shifted
     * here, the bug is upstream of the classifier (slicing/preprocessing);
     * if every crop looks correct and clean but the label is still wrong,
     * the bug is in the classifier/model itself, not the pipeline around it.
     */
    fun makeDigitalPreprocessMosaic(bitmap: Bitmap, grid: Array<Array<DoubleArray>>, cellPx: Int = 96, pad: Int = 2): Bitmap {
        val mat = bitmapToMat(bitmap)
        try {
            val gridPoints = Array(grid.size) { i -> Array(grid[i].size) { j -> ChessboardGridDetector.GridPoint(grid[i][j][0].toFloat(), grid[i][j][1].toFloat()) } }
            val cells = ChessboardGridDetector.sliceSquares(mat, gridPoints, cellPx)

            val mosaicSize = 8 * (cellPx + pad) + pad
            val mosaic = Mat(mosaicSize, mosaicSize, org.opencv.core.CvType.CV_8UC3, org.opencv.core.Scalar(255.0, 255.0, 255.0))

            for (i in 0 until 8) {
                for (j in 0 until 8) {
                    val fileIdx = j
                    val rankIdx = 7 - i
                    val cellMat = cells.getValue(Pair(i, j))
                    val preprocessed = Preprocessing.preprocessSyntheticCrop(cellMat, fileIdx, rankIdx)
                    val preprocessedBgr = Mat()
                    Imgproc.cvtColor(preprocessed, preprocessedBgr, Imgproc.COLOR_GRAY2BGR)

                    val y0 = pad + i * (cellPx + pad)
                    val x0 = pad + j * (cellPx + pad)
                    val roi = Mat(mosaic, org.opencv.core.Rect(x0, y0, cellPx, cellPx))
                    preprocessedBgr.copyTo(roi)

                    preprocessed.release(); preprocessedBgr.release()
                }
            }
            cells.values.forEach { it.release() }

            val rgba = Mat()
            Imgproc.cvtColor(mosaic, rgba, Imgproc.COLOR_BGR2RGBA)
            val outBitmap = Bitmap.createBitmap(mosaicSize, mosaicSize, Bitmap.Config.ARGB_8888)
            Utils.matToBitmap(rgba, outBitmap)
            mosaic.release(); rgba.release()
            return outBitmap
        } finally {
            mat.release()
        }
    }

    // ── /detect-corners ──────────────────────────────────────────────────

    data class DetectResult(
        val success: Boolean,
        val corners: List<List<Double>>? = null,   // [[x,y],[x,y],[x,y],[x,y]]
        val grid: Array<Array<DoubleArray>>? = null, // (9,9,2)
        val tierUsed: String? = null,
        val cornerConfidence: Double? = null,
        val needsReupload: Boolean = false,
        val needsManual: Boolean = false,
        val message: String
    )

    private fun gridToDoubleArray(grid: Array<Array<ChessboardGridDetector.GridPoint>>): Array<Array<DoubleArray>> =
        Array(grid.size) { i -> Array(grid[i].size) { j -> doubleArrayOf(grid[i][j].x.toDouble(), grid[i][j].y.toDouble()) } }

    private fun outerCorners(grid: Array<Array<DoubleArray>>): List<List<Double>> {
        val n = grid.size - 1
        return listOf(
            grid[0][0].toList(), grid[0][n].toList(), grid[n][n].toList(), grid[n][0].toList()
        )
    }

    /**
     * Mirrors /detect-corners for is_physical=true: YOLOv8n-pose corner
     * detection, then grid_from_corners (no edge-peak refinement -- see
     * refine_grid()'s docstring on why that's skipped for photos).
     */
    fun detectCornersPhysical(bitmap: Bitmap): DetectResult {
        val mat = bitmapToMat(bitmap)
        try {
            val result = cornerDetector.detectPhysicalBoardCorners(mat)
            val corners = result.corners
            if (corners == null) {
                return DetectResult(
                    success = false, needsReupload = true,
                    message = "Could not detect board corners. Retake photo with full board visible and well-lit."
                )
            }
            val grid = ChessboardGridDetector.gridFromCorners(corners)
            val gridArr = gridToDoubleArray(grid)
            return DetectResult(
                success = true,
                corners = outerCorners(gridArr),
                grid = gridArr,
                tierUsed = "yolov8n-pose",
                cornerConfidence = result.confidence,
                message = "Grid detected. Confirm or drag corners to adjust."
            )
        } finally {
            mat.release()
        }
    }

    /**
     * Mirrors /detect-corners for is_physical=false: the full 5-tier
     * cascade (ChessboardGridDetector.findBoardGridRobust).
     */
    fun detectCornersDigital(bitmap: Bitmap): DetectResult {
        val mat = bitmapToMat(bitmap)
        try {
            val result = ChessboardGridDetector.findBoardGridRobust(mat)
            if (result == null) {
                return DetectResult(
                    success = false, needsManual = true,
                    message = "Could not detect chessboard automatically."
                )
            }
            val gridArr = gridToDoubleArray(result.grid)
            return DetectResult(
                success = true,
                corners = outerCorners(gridArr),
                grid = gridArr,
                tierUsed = result.tierName,
                cornerConfidence = result.score,
                message = "Grid detected. Confirm or drag corners to adjust."
            )
        } finally {
            mat.release()
        }
    }

    /**
     * Mirrors /refine-corners: honors user-adjusted corners exactly via a
     * single full-projective homography, no edge-peak snapping (matches
     * refine_corners_endpoint's docstring -- that snapping is only for the
     * *automatic* first pass, never for a position the user just set).
     */
    fun refineCorners(corners: List<CornerOrdering.Point>): Array<Array<DoubleArray>> {
        val ordered = CornerOrdering.orderCorners(corners)
        val grid = ChessboardGridDetector.gridFromCorners(ordered)
        return gridToDoubleArray(grid)
    }

    // ── /classify ─────────────────────────────────────────────────────────

    data class SquareResult(val label: String, val confidence: Double, val detectorConfidence: Double? = null)

    data class ClassifyResult(
        val fen: String,
        val warnings: List<String>,
        val squareLabels: Map<String, String>,       // square name -> label
        val confidences: Map<String, Double>,          // square name -> confidence
        val lowConfidenceSquares: List<Map<String, Any>>,
        val cornerDetectionConfidence: Double? = null
    )

    private fun squareName(sqIdx: Int): String {
        val file = sqIdx % 8
        val rank = sqIdx / 8
        return "${'a' + file}${rank + 1}"
    }

    private fun buildClassifyResult(results: Map<Int, SquareResult>, isPhysical: Boolean, cornerConfidence: Double?): ClassifyResult {
        // Fill all 64 squares -- missing entries are implicitly Empty,
        // matching build_classify_response's full chess.SQUARES loop.
        val allLabels = mutableMapOf<Int, SquareResult>()
        for (sq in 0..63) {
            allLabels[sq] = results[sq] ?: SquareResult("Empty", 1.0, 0.0)
        }

        val labelsForFen = allLabels.mapValues { it.value.label }
        val (fen, warnings) = ChessFen.labelsToFen(labelsForFen, "w")

        val lowThr = 0.75
        val lowConf = mutableListOf<Map<String, Any>>()
        for ((sq, r) in allLabels) {
            if (r.label == "Empty") continue
            if (isPhysical) {
                val detConf = r.detectorConfidence ?: 1.0
                if (r.confidence < lowThr || detConf < 0.5) {
                    lowConf.add(mapOf("square" to squareName(sq), "label" to r.label, "cnn_confidence" to r.confidence, "detector_confidence" to detConf))
                }
            } else {
                if (r.confidence < lowThr) {
                    lowConf.add(mapOf("square" to squareName(sq), "label" to r.label, "confidence" to r.confidence))
                }
            }
        }

        return ClassifyResult(
            fen = fen,
            warnings = warnings,
            squareLabels = allLabels.entries.associate { (sq, r) -> squareName(sq) to r.label },
            confidences = allLabels.entries.associate { (sq, r) -> squareName(sq) to r.confidence },
            lowConfidenceSquares = lowConf,
            cornerDetectionConfidence = if (isPhysical) cornerConfidence else null
        )
    }

    /** Mirrors classify_digital + classify_from_grid's digital branch. */
    fun classifyBoardDigital(bitmap: Bitmap, grid: Array<Array<DoubleArray>>, turn: String = "w"): ClassifyResult {
        val mat = bitmapToMat(bitmap)
        try {
            val gridPoints = Array(grid.size) { i -> Array(grid[i].size) { j -> ChessboardGridDetector.GridPoint(grid[i][j][0].toFloat(), grid[i][j][1].toFloat()) } }
            val cells = ChessboardGridDetector.sliceSquares(mat, gridPoints, cellPx = 96)

            val cropsForClassifier = mutableMapOf<Int, Mat>()
            for (i in 0 until 8) {
                for (j in 0 until 8) {
                    val fileIdx = j
                    val rankIdx = 7 - i
                    val sqIdx = rankIdx * 8 + fileIdx
                    val cellMat = cells.getValue(Pair(i, j))
                    val preprocessed = Preprocessing.preprocessSyntheticCrop(cellMat, fileIdx, rankIdx)
                    val resized = Preprocessing.resizeToModelInput(preprocessed, 64)
                    cropsForClassifier[sqIdx] = resized
                    preprocessed.release()
                }
            }
            cells.values.forEach { it.release() }

            val classifications = classifier.classifyBatch(cropsForClassifier, isPhysical = false)
            cropsForClassifier.values.forEach { it.release() }

            val results = classifications.mapValues { (_, r) -> SquareResult(r.label, r.confidence.toDouble()) }
            return buildClassifyResult(results, isPhysical = false, cornerConfidence = null)
        } finally {
            mat.release()
        }
    }

    /** Mirrors classify_physical + classify_from_grid's physical branch. */
    fun classifyBoardPhysical(bitmap: Bitmap, grid: Array<Array<DoubleArray>>): ClassifyResult {
        val mat = bitmapToMat(bitmap)
        try {
            val n = grid.size - 1
            val corners = listOf(
                CornerOrdering.Point(grid[0][0][0].toFloat(), grid[0][0][1].toFloat()),
                CornerOrdering.Point(grid[0][n][0].toFloat(), grid[0][n][1].toFloat()),
                CornerOrdering.Point(grid[n][n][0].toFloat(), grid[n][n][1].toFloat()),
                CornerOrdering.Point(grid[n][0][0].toFloat(), grid[n][0][1].toFloat())
            )

            val pieces = pieceDetector.detectPieces(mat)
            if (pieces.isEmpty()) {
                return buildClassifyResult(emptyMap(), isPhysical = true, cornerConfidence = null)
            }

            val assignments = BoardMapper.assignPiecesToSquares(pieces, corners)

            val crops = mutableMapOf<Int, Mat>()
            for ((sqIdx, assignment) in assignments) {
                val bbox = assignment.piece.bbox
                val x = bbox[0].toInt().coerceIn(0, mat.cols() - 1)
                val y = bbox[1].toInt().coerceIn(0, mat.rows() - 1)
                val w = (bbox[2] - bbox[0]).toInt().coerceAtLeast(1).coerceAtMost(mat.cols() - x)
                val h = (bbox[3] - bbox[1]).toInt().coerceAtLeast(1).coerceAtMost(mat.rows() - y)
                val cropRegion = Mat(mat, Rect(x, y, w, h))
                val preprocessed = Preprocessing.preprocessPhysicalCrop(cropRegion)
                val resized = Preprocessing.resizeToModelInput(preprocessed, 64)
                crops[sqIdx] = resized
                cropRegion.release(); preprocessed.release()
            }

            val classifications = classifier.classifyBatch(crops, isPhysical = true)
            crops.values.forEach { it.release() }

            val results = mutableMapOf<Int, SquareResult>()
            for ((sqIdx, assignment) in assignments) {
                val cls = classifications[sqIdx] ?: continue
                results[sqIdx] = SquareResult(cls.label, cls.confidence.toDouble(), assignment.piece.confidence)
            }

            return buildClassifyResult(results, isPhysical = true, cornerConfidence = null)
        } finally {
            mat.release()
        }
    }

    fun classifyBoard(bitmap: Bitmap, grid: Array<Array<DoubleArray>>, isPhysical: Boolean): ClassifyResult {
        return if (isPhysical) classifyBoardPhysical(bitmap, grid) else classifyBoardDigital(bitmap, grid)
    }
}
