package com.letitchessify.offline

import org.opencv.calib3d.Calib3d
import org.opencv.core.Mat
import org.opencv.core.MatOfPoint2f
import org.opencv.core.Point

/**
 * Direct Kotlin port of backend/detection/board_mapper.py.
 *
 * Board coordinate convention (matches python-chess, kept identical here):
 *  - Row 0 = rank 8 (top of board as seen from white's side)
 *  - Col 0 = file a (left side)
 *  - square index = rank * 8 + file  (0=a1 ... 63=h8), matching ChessFen.kt
 *
 * Orientation note: the homography assumes 4 corners ordered
 * [TL, TR, BR, BL] as returned by the corner detector -- "TL" means
 * top-left in the IMAGE, which may not be a8 depending on board
 * orientation. Orientation correction is a frontend "Flip board" concern,
 * not handled here, matching the Python module.
 */
object BoardMapper {

    data class Piece(
        val centerX: Double,
        val centerY: Double,
        val confidence: Double,
        val bbox: DoubleArray, // [xmin, ymin, xmax, ymax]
        val extra: Map<String, Any> = emptyMap() // passthrough fields, e.g. classifier label
    )

    data class SquareAssignment(
        val piece: Piece,
        val boardX: Double,
        val boardY: Double,
        val squareIndex: Int,
        val squareName: String
    )

    /**
     * Direct port of compute_homography(corners_np).
     * corners: [TL, TR, BR, BL] in raw image coordinates.
     * Returns the 3x3 homography Mat (raw image -> 8x8 board space),
     * or null if OpenCV couldn't solve it (mirrors cv2.findHomography
     * returning None for degenerate input).
     */
    fun computeHomography(corners: List<CornerOrdering.Point>): Mat? {
        require(corners.size == 4) { "computeHomography expects exactly 4 corners [TL,TR,BR,BL]" }

        val src = MatOfPoint2f(
            Point(corners[0].x.toDouble(), corners[0].y.toDouble()),
            Point(corners[1].x.toDouble(), corners[1].y.toDouble()),
            Point(corners[2].x.toDouble(), corners[2].y.toDouble()),
            Point(corners[3].x.toDouble(), corners[3].y.toDouble())
        )
        // Destination corners in 8x8 board space -- Option B: map directly
        // to 8x8 space so floor(x)/floor(y) give file/rank with no extra
        // division step (same reasoning as the Python docstring).
        val dst = MatOfPoint2f(
            Point(0.0, 0.0), // TL
            Point(8.0, 0.0), // TR
            Point(8.0, 8.0), // BR
            Point(0.0, 8.0)  // BL
        )

        return try {
            Calib3d.findHomography(src, dst)
        } catch (e: Exception) {
            null
        }
    }

    /**
     * Direct port of transform_point(H, px, py).
     */
    fun transformPoint(homography: Mat, px: Double, py: Double): Pair<Double, Double> {
        val src = MatOfPoint2f(Point(px, py))
        val dst = MatOfPoint2f()
        org.opencv.core.Core.perspectiveTransform(src, dst, homography)
        val p = dst.toArray()[0]
        return Pair(p.x, p.y)
    }

    /**
     * Direct port of center_to_square(bx, by).
     * Clamps to [0,7] for floating point edge cases exactly on the boundary.
     */
    fun centerToSquare(bx: Double, by: Double): Triple<Int, Int, Int> {
        val col = bx.toInt().coerceIn(0, 7) // file a-h = col 0-7
        val row = by.toInt().coerceIn(0, 7) // rank 8-1 = row 0-7

        val rank = 7 - row // row 0 = rank 8 -> rank_idx 7
        val squareIdx = rank * 8 + col // matches ChessFen's 0=a1..63=h8 convention
        return Triple(squareIdx, row, col)
    }

    private fun squareName(squareIdx: Int): String {
        val file = squareIdx % 8
        val rank = squareIdx / 8
        val fileChar = ('a' + file)
        return "$fileChar${rank + 1}"
    }

    /**
     * Direct port of assign_pieces_to_squares(pieces, corners_np).
     *
     * Conflict resolution (Q5 decision, kept identical): if multiple pieces
     * map to the same square, keep the one with the highest confidence.
     *
     * Returns: square index -> SquareAssignment. Squares with no detected
     * piece are absent from the map (treated as Empty downstream, same as
     * the Python version).
     */
    fun assignPiecesToSquares(pieces: List<Piece>, corners: List<CornerOrdering.Point>?): Map<Int, SquareAssignment> {
        if (pieces.isEmpty() || corners == null) return emptyMap()

        val homography = computeHomography(corners) ?: return emptyMap()

        // First pass -- transform all centers, record square assignment
        val candidates = mutableListOf<Pair<Int, SquareAssignment>>()
        for (piece in pieces) {
            val (bx, by) = transformPoint(homography, piece.centerX, piece.centerY)

            // Skip if center lands outside the board (bad detection artifact)
            if (bx < 0.0 || bx > 8.0 || by < 0.0 || by > 8.0) continue

            val (sqIdx, _, _) = centerToSquare(bx, by)
            candidates.add(
                sqIdx to SquareAssignment(
                    piece = piece,
                    boardX = bx,
                    boardY = by,
                    squareIndex = sqIdx,
                    squareName = squareName(sqIdx)
                )
            )
        }

        // Second pass -- resolve conflicts (highest confidence wins per square)
        val squareAssignments = mutableMapOf<Int, SquareAssignment>()
        for ((sqIdx, assignment) in candidates) {
            val existing = squareAssignments[sqIdx]
            if (existing == null || assignment.piece.confidence > existing.piece.confidence) {
                squareAssignments[sqIdx] = assignment
            }
        }

        return squareAssignments
    }
}
