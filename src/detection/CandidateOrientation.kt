package detection

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot

private const val MAX_LEG_DIFFERENCE = 0.08
private const val MIN_RELATIVE_AREA = 0.02

data class OrientationHypothesis(
    val baseStart: PixelPoint,
    val baseEnd: PixelPoint,
    val tip: PixelPoint?,
    /** Clockwise angle of the inward base normal from image up, in [-180, 180). */
    val angleDegrees: Double
)

data class CandidateOrientation(val analysis: ShapeAnalysis, val hypotheses: List<OrientationHypothesis>) {
    val uniqueHypothesis: OrientationHypothesis? get() = hypotheses.singleOrNull()
}

/** Finds possible bases of the simplified convex polygon in EXIF-corrected image coordinates. */
fun analyzeOrientation(analysis: ShapeAnalysis): CandidateOrientation {
    val corners = analysis.corners
    val validCount = when (analysis.shape) {
        ShapeType.TRIANGLE -> corners.size == 3
        ShapeType.QUADRILATERAL -> corners.size == 4
        ShapeType.OCTAGON -> corners.size in 7..9
        ShapeType.UNKNOWN -> false
    }
    if (!validCount || corners.distinct().size != corners.size) {
        return CandidateOrientation(analysis, emptyList())
    }

    val origin = corners.first()
    val signedAreaTwice = (1 until corners.lastIndex).sumOf { cross(origin, corners[it], corners[it + 1]) }
    val span = maxOf(
        corners.maxOf { it.x }.toDouble() - corners.minOf { it.x },
        corners.maxOf { it.y }.toDouble() - corners.minOf { it.y }
    )
    val winding = if (signedAreaTwice > 0) 1 else -1
    if (abs(signedAreaTwice) <= MIN_RELATIVE_AREA * span * span) {
        return CandidateOrientation(analysis, emptyList())
    }
    // Every other corner must be on the inside of each directed edge.
    val convex = corners.indices.all { index ->
        val next = (index + 1) % corners.size
        corners.indices.all { other ->
            other == index || other == next || cross(corners[index], corners[next], corners[other]) * winding > 0
        }
    }
    if (!convex) return CandidateOrientation(analysis, emptyList())

    val hypotheses = corners.indices.mapNotNull { index ->
        val start = corners[index]
        val end = corners[(index + 1) % corners.size]
        val tip = if (analysis.shape == ShapeType.TRIANGLE) corners[(index + 2) % 3] else null
        if (tip != null) {
            val firstLeg = distance(tip, start)
            val secondLeg = distance(tip, end)
            if (abs(firstLeg - secondLeg) / maxOf(firstLeg, secondLeg) > MAX_LEG_DIFFERENCE) {
                return@mapNotNull null
            }
        }

        val inwardX = (start.y.toDouble() - end.y) * winding
        val inwardY = (end.x.toDouble() - start.x) * winding
        val degrees = Math.toDegrees(atan2(inwardX, -inwardY))
        OrientationHypothesis(start, end, tip, if (degrees == 180.0) -180.0 else degrees)
    }
    return CandidateOrientation(analysis, hypotheses)
}

private fun cross(origin: PixelPoint, first: PixelPoint, second: PixelPoint): Double =
    (first.x.toDouble() - origin.x) * (second.y.toDouble() - origin.y) -
        (first.y.toDouble() - origin.y) * (second.x.toDouble() - origin.x)

private fun distance(first: PixelPoint, second: PixelPoint): Double =
    hypot(first.x.toDouble() - second.x, first.y.toDouble() - second.y)
