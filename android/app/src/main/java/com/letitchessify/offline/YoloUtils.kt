package com.letitchessify.offline

import org.opencv.core.Mat
import org.opencv.core.Scalar
import org.opencv.core.Size
import org.opencv.imgproc.Imgproc
import kotlin.math.max
import kotlin.math.min

/**
 * Shared helpers for both YOLO models (corner_detector.py, piece_detector.py).
 *
 * IMPORTANT CONTEXT: in the Python backend, `ultralytics.YOLO(...).predict()`
 * does a LOT invisibly -- letterbox resize + padding, normalization, NMS,
 * and (for pose models) keypoint decoding, all matched to exactly how the
 * model was trained/exported. Once you export to ONNX and run via
 * ONNX Runtime Mobile, none of that happens for you automatically -- this
 * file reimplements the pieces that matter. Treat this as a strong
 * starting point, not a guaranteed byte-exact match: after exporting your
 * .pt to .onnx, print the output tensor's actual shape (e.g. via Netron,
 * https://netron.app, opening the .onnx file) and confirm it matches the
 * assumptions in decodeDetections/decodePose below -- Ultralytics' export
 * layout has changed slightly across versions.
 */
object YoloUtils {

    data class LetterboxResult(
        val image: Mat,      // padded + resized, ready for the model
        val scale: Double,   // scale factor applied to original image
        val padX: Double,    // horizontal padding added (per side)
        val padY: Double     // vertical padding added (per side)
    )

    /**
     * Matches Ultralytics' default letterbox preprocessing: resize keeping
     * aspect ratio so the longer side == targetSize, pad the shorter side
     * with gray (114,114,114) to reach a square targetSize x targetSize.
     */
    fun letterbox(src: Mat, targetSize: Int = 640): LetterboxResult {
        val h = src.rows()
        val w = src.cols()
        val scale = min(targetSize.toDouble() / h, targetSize.toDouble() / w)
        val newW = (w * scale).toInt()
        val newH = (h * scale).toInt()

        val resized = Mat()
        Imgproc.resize(src, resized, Size(newW.toDouble(), newH.toDouble()))

        val padX = (targetSize - newW) / 2.0
        val padY = (targetSize - newH) / 2.0

        val padded = Mat()
        org.opencv.core.Core.copyMakeBorder(
            resized, padded,
            Math.floor(padY).toInt(), Math.ceil(padY).toInt(),
            Math.floor(padX).toInt(), Math.ceil(padX).toInt(),
            org.opencv.core.Core.BORDER_CONSTANT,
            Scalar(114.0, 114.0, 114.0)
        )
        resized.release()

        return LetterboxResult(padded, scale, padX, padY)
    }

    /** Undo letterbox scaling/padding to map a model-space point back to original image coords. */
    fun unletterboxPoint(x: Double, y: Double, result: LetterboxResult): Pair<Double, Double> {
        val origX = (x - result.padX) / result.scale
        val origY = (y - result.padY) / result.scale
        return Pair(origX, origY)
    }

    /** Converts an OpenCV Mat (BGR, 8-bit, targetSize x targetSize) into an NCHW float32 array, normalized to [0,1]. */
    fun matToNchwFloat(img: Mat): FloatArray {
        val h = img.rows()
        val w = img.cols()
        val out = FloatArray(3 * h * w)
        // Read the entire 640x640x3 image in ONE JNI call instead of one
        // per pixel (409,600 individual crossings per call otherwise) --
        // this function runs on every corner-detection and every piece-
        // detection call, so this cost was recurring on every single
        // detect/classify action, not just as a rare fallback.
        val flat = ByteArray(h * w * 3)
        img.get(0, 0, flat)

        // NCHW layout: channel-major. OpenCV Mats are BGR; YOLO/Ultralytics
        // expects RGB -- swap channel order here.
        val rPlane = FloatArray(h * w)
        val gPlane = FloatArray(h * w)
        val bPlane = FloatArray(h * w)
        for (y in 0 until h) {
            for (x in 0 until w) {
                val base = (y * w + x) * 3
                val b = (flat[base].toInt() and 0xFF) / 255.0f
                val g = (flat[base + 1].toInt() and 0xFF) / 255.0f
                val r = (flat[base + 2].toInt() and 0xFF) / 255.0f
                val flatIdx = y * w + x
                rPlane[flatIdx] = r
                gPlane[flatIdx] = g
                bPlane[flatIdx] = b
            }
        }
        System.arraycopy(rPlane, 0, out, 0, h * w)
        System.arraycopy(gPlane, 0, out, h * w, h * w)
        System.arraycopy(bPlane, 0, out, 2 * h * w, h * w)
        return out
    }

    data class Detection(
        val xmin: Double, val ymin: Double, val xmax: Double, val ymax: Double,
        val confidence: Double,
        val keypoints: List<Pair<Double, Double>>? = null // for pose models
    )

    /**
     * Greedy NMS -- matches Ultralytics' default IoU threshold (0.7 for
     * detect models is actually their NMS default in predict(); the conf
     * threshold is passed in separately, applied by the caller before NMS).
     */
    fun nms(detections: List<Detection>, iouThreshold: Double = 0.7): List<Detection> {
        val sorted = detections.sortedByDescending { it.confidence }.toMutableList()
        val keep = mutableListOf<Detection>()
        while (sorted.isNotEmpty()) {
            val best = sorted.removeAt(0)
            keep.add(best)
            sorted.removeAll { iou(best, it) > iouThreshold }
        }
        return keep
    }

    private fun iou(a: Detection, b: Detection): Double {
        val interXMin = max(a.xmin, b.xmin)
        val interYMin = max(a.ymin, b.ymin)
        val interXMax = min(a.xmax, b.xmax)
        val interYMax = min(a.ymax, b.ymax)
        val interArea = max(0.0, interXMax - interXMin) * max(0.0, interYMax - interYMin)
        val areaA = (a.xmax - a.xmin) * (a.ymax - a.ymin)
        val areaB = (b.xmax - b.xmin) * (b.ymax - b.ymin)
        val union = areaA + areaB - interArea
        return if (union <= 0.0) 0.0 else interArea / union
    }
}
