package com.letitchessify.offline

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import android.content.Context
import org.opencv.core.Mat
import java.nio.FloatBuffer

/**
 * Direct Kotlin port of backend/detection/corner_detector.py.
 *
 * Wraps the YOLOv8n-pose corner detection model (kpt_shape=[4,3]: 4
 * keypoints, each (x, y, visibility)).
 *
 * Training-time keypoint order (kept identical to the Python comment):
 *   kpt 0 - Top-Left, kpt 1 - Top-Right, kpt 2 - Bottom-Left, kpt 3 - Bottom-Right
 * This wrapper re-orders to the pipeline's standard [TL, TR, BR, BL]
 * before returning, exactly like the Python version does.
 *
 * VERIFIED against your actual best.pt, exported and test-run in this
 * session (not guessed): output shape is (1, 17, 8400) for 640 input --
 * 4 box coords (cx,cy,w,h in pixel space, NOT normalized), 1 confidence
 * (already sigmoid-applied, range 0-1, compare directly to threshold --
 * no extra sigmoid() call needed), then 4 keypoints x (x,y,visibility)
 * flattened, visibility also already in 0-1 range. names={0:'chessboard'},
 * kpt_shape=[4,3]. The decoding below matches this exactly.
 */
class CornerDetector(private val context: Context) {

    companion object {
        const val IMGSZ = 640
    }

    data class CornerResult(
        val corners: List<CornerOrdering.Point>?, // [TL, TR, BR, BL] in ORIGINAL image coords, or null
        val confidence: Double
    )

    private val ortEnv = OrtEnvironment.getEnvironment()
    private var session: OrtSession? = null

    /** Mirrors load_corner_model() -- lazy load + cache. */
    private fun ensureLoaded(): OrtSession {
        if (session == null) {
            val bytes = context.assets.open("models/corner_detector.onnx").readBytes()
            session = ortEnv.createSession(bytes)
        }
        return session!!
    }

    /**
     * Direct port of detect_physical_board_corners(img_rgb, weights_path, conf_threshold).
     * @param imgBgr original-resolution image (OpenCV Mat, BGR)
     */
    fun detectPhysicalBoardCorners(imgBgr: Mat, confThreshold: Double = 0.5): CornerResult {
        val sess = ensureLoaded()
        val lb = YoloUtils.letterbox(imgBgr, IMGSZ)
        val nchw = YoloUtils.matToNchwFloat(lb.image)

        val shape = longArrayOf(1, 3, IMGSZ.toLong(), IMGSZ.toLong())
        val inputName = sess.inputNames.iterator().next()
        val inputTensor = OnnxTensor.createTensor(ortEnv, FloatBuffer.wrap(nchw), shape)

        val best: BestPoseCandidate?
        inputTensor.use { tensor ->
            sess.run(mapOf(inputName to tensor)).use { output ->
                @Suppress("UNCHECKED_CAST")
                val raw = output[0].value // expected (1, 17, N) float array structure
                best = findBestPoseCandidate(raw, confThreshold)
            }
        }

        if (best == null) return CornerResult(null, 0.0)

        // best.keypoints are in letterboxed model space -- map back to
        // original image coordinates.
        val kptsOrig = best.keypoints.map { (x, y) -> YoloUtils.unletterboxPoint(x, y, lb) }
        if (kptsOrig.size < 4) return CornerResult(null, 0.0)

        // Training-time order: TL, TR, BL, BR -> reorder to TL, TR, BR, BL
        val tl = kptsOrig[0]; val tr = kptsOrig[1]; val bl = kptsOrig[2]; val br = kptsOrig[3]
        val corners = listOf(
            CornerOrdering.Point(tl.first.toFloat(), tl.second.toFloat()),
            CornerOrdering.Point(tr.first.toFloat(), tr.second.toFloat()),
            CornerOrdering.Point(br.first.toFloat(), br.second.toFloat()),
            CornerOrdering.Point(bl.first.toFloat(), bl.second.toFloat())
        )

        return CornerResult(corners, best.confidence)
    }

    private data class BestPoseCandidate(
        val confidence: Double,
        val keypoints: List<Pair<Double, Double>> // (x, y) in model/letterboxed space
    )

    /**
     * Scans the raw (1, 17, N) output tensor for the highest-confidence
     * detection and extracts its 4 keypoints. Shape verified against the
     * actual exported best.onnx (see class doc). ONNX Runtime Android's
     * Java API returns nested float arrays matching tensor rank for
     * float32 outputs, so Array<Array<FloatArray>> is the correct type
     * for this (1,17,8400) tensor.
     */
    private fun findBestPoseCandidate(raw: Any, confThreshold: Double): BestPoseCandidate? {
        @Suppress("UNCHECKED_CAST")
        val tensor = raw as? Array<Array<FloatArray>> ?: return null
        val channels = tensor[0] // shape (17, N)
        if (channels.size < 17) return null
        val n = channels[0].size

        var bestConf = confThreshold
        var bestIdx = -1
        for (i in 0 until n) {
            val conf = channels[4][i]
            if (conf > bestConf) {
                bestConf = conf.toDouble()
                bestIdx = i
            }
        }
        if (bestIdx == -1) return null

        val keypoints = mutableListOf<Pair<Double, Double>>()
        for (k in 0 until 4) {
            val xIdx = 5 + k * 3
            val yIdx = 5 + k * 3 + 1
            val x = channels[xIdx][bestIdx].toDouble()
            val y = channels[yIdx][bestIdx].toDouble()
            keypoints.add(Pair(x, y))
        }

        return BestPoseCandidate(bestConf, keypoints)
    }
}
