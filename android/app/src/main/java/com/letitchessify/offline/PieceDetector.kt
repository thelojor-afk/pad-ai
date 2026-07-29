package com.letitchessify.offline

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import android.content.Context
import org.opencv.core.Mat
import java.nio.FloatBuffer

/**
 * Direct Kotlin port of backend/detection/piece_detector.py.
 *
 * Single-class YOLOv8 piece detector -- bounding boxes only, no piece
 * TYPE (that's the downstream Classifier's job).
 *
 * VERIFIED against your actual best.pt, exported and test-run in this
 * session: output shape is (1, 5, 8400) for 640 input -- 4 box coords
 * (cx,cy,w,h in pixel space, NOT normalized) + 1 confidence (already
 * sigmoid-applied, range 0-1 -- compare directly, no extra sigmoid()
 * needed). names={0:'item'}, single class. The decoding below matches
 * this exactly.
 */
class PieceDetector(private val context: Context) {

    companion object {
        const val IMGSZ = 640 // must match training imgsz, mirrors PIECE_DETECTION_IMGSZ
    }

    private val ortEnv = OrtEnvironment.getEnvironment()
    private var session: OrtSession? = null

    /** Mirrors load_piece_detector() -- lazy load + cache. */
    private fun ensureLoaded(): OrtSession {
        if (session == null) {
            val bytes = context.assets.open("models/piece_detector.onnx").readBytes()
            session = ortEnv.createSession(bytes)
        }
        return session!!
    }

    /**
     * Direct port of detect_pieces(img_rgb, weights_path, conf_threshold).
     * @param imgBgr original-resolution image (OpenCV Mat, BGR)
     * @return list of BoardMapper.Piece, empty if nothing detected
     */
    fun detectPieces(imgBgr: Mat, confThreshold: Double = 0.25): List<BoardMapper.Piece> {
        val sess = ensureLoaded()
        val lb = YoloUtils.letterbox(imgBgr, IMGSZ)
        val nchw = YoloUtils.matToNchwFloat(lb.image)

        val shape = longArrayOf(1, 3, IMGSZ.toLong(), IMGSZ.toLong())
        val inputName = sess.inputNames.iterator().next()
        val inputTensor = OnnxTensor.createTensor(ortEnv, FloatBuffer.wrap(nchw), shape)

        val rawDetections: List<YoloUtils.Detection>
        inputTensor.use { tensor ->
            sess.run(mapOf(inputName to tensor)).use { output ->
                val raw = output[0].value
                rawDetections = decodeSingleClassDetections(raw, confThreshold)
            }
        }

        val kept = YoloUtils.nms(rawDetections, iouThreshold = 0.45)

        return kept.map { d ->
            val (xminOrig, yminOrig) = YoloUtils.unletterboxPoint(d.xmin, d.ymin, lb)
            val (xmaxOrig, ymaxOrig) = YoloUtils.unletterboxPoint(d.xmax, d.ymax, lb)
            val cx = (xminOrig + xmaxOrig) / 2.0
            val cy = (yminOrig + ymaxOrig) / 2.0
            BoardMapper.Piece(
                centerX = cx,
                centerY = cy,
                confidence = d.confidence,
                bbox = doubleArrayOf(xminOrig, yminOrig, xmaxOrig, ymaxOrig)
            )
        }
    }

    /**
     * Decodes the verified (1, 5, 8400) single-class YOLOv8 output: rows
     * 0-3 are cx,cy,w,h (center-form, in model/letterboxed pixel space),
     * row 4 is confidence (already sigmoid-applied).
     */
    private fun decodeSingleClassDetections(raw: Any, confThreshold: Double): List<YoloUtils.Detection> {
        @Suppress("UNCHECKED_CAST")
        val tensor = raw as? Array<Array<FloatArray>> ?: return emptyList()
        val channels = tensor[0] // shape (5, N)
        if (channels.size < 5) return emptyList()
        val n = channels[0].size

        val detections = mutableListOf<YoloUtils.Detection>()
        for (i in 0 until n) {
            val conf = channels[4][i]
            if (conf < confThreshold) continue

            val cx = channels[0][i]
            val cy = channels[1][i]
            val w = channels[2][i]
            val h = channels[3][i]

            detections.add(
                YoloUtils.Detection(
                    xmin = (cx - w / 2.0).toDouble(),
                    ymin = (cy - h / 2.0).toDouble(),
                    xmax = (cx + w / 2.0).toDouble(),
                    ymax = (cy + h / 2.0).toDouble(),
                    confidence = conf.toDouble()
                )
            )
        }
        return detections
    }
}
