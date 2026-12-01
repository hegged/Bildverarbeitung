package detection

import java.awt.Color
import java.awt.image.BufferedImage

fun main() {
    val blank = BufferedImage(120, 120, BufferedImage.TYPE_INT_RGB)
    fun detail(color: CandidateColor, shape: ShapeType, corners: List<PixelPoint>,
               hint: DetailHint, textAngle: Double? = null,
               mask: BufferedImage = blank): DetailAnalysis {
        val left = corners.minOf { it.x }
        val top = corners.minOf { it.y }
        val width = corners.maxOf { it.x } - left + 1
        val height = corners.maxOf { it.y } - top + 1
        val candidate = ConnectedComponent(color, left, top, width, height, 500, corners)
        val orientation = analyzeOrientation(ShapeAnalysis(candidate, shape, corners))
        return DetailAnalysis(orientation, hint, 0.8, 0.1, 0.7,
            if (textAngle == null) 0.0 else 0.9, textAngle, blank, mask, "test", blank.width, blank.height)
    }

    val octagon = listOf(PixelPoint(35, 15), PixelPoint(65, 15), PixelPoint(85, 35), PixelPoint(85, 65),
        PixelPoint(65, 85), PixelPoint(35, 85), PixelPoint(15, 65), PixelPoint(15, 35))
    val downward = listOf(PixelPoint(10, 10), PixelPoint(90, 10), PixelPoint(50, 90))
    val upward = listOf(PixelPoint(50, 10), PixelPoint(90, 90), PixelPoint(10, 90))
    val diamond = listOf(PixelPoint(50, 10), PixelPoint(90, 50), PixelPoint(50, 90), PixelPoint(10, 50))
    val crossMask = BufferedImage(120, 120, BufferedImage.TYPE_INT_RGB)
    val crossGraphics = crossMask.createGraphics()
    try {
        crossGraphics.color = Color.CYAN
        crossGraphics.fillRect(54, 31, 14, 65)
        crossGraphics.fillRect(35, 54, 50, 14)
    } finally { crossGraphics.dispose() }

    val stop = classifyCandidate(detail(CandidateColor.RED, ShapeType.OCTAGON, octagon, DetailHint.STOP_LIKE, 0.0))
    val giveWay = classifyCandidate(detail(CandidateColor.RED, ShapeType.TRIANGLE, downward, DetailHint.LIGHT_INTERIOR))
    val priority = classifyCandidate(detail(CandidateColor.RED, ShapeType.TRIANGLE, upward, DetailHint.DARK_SYMBOL,
        mask = crossMask))
    val priorityRoad = classifyCandidate(detail(CandidateColor.YELLOW, ShapeType.QUADRILATERAL, diamond, DetailHint.YELLOW_INTERIOR))
    check(stop.type == SignType.STOP)
    check(giveWay.type == SignType.GIVE_WAY)
    check(priority.type == SignType.PRIORITY)
    check(priorityRoad.type == SignType.PRIORITY_ROAD)
    // Eine kleine oder vom Bildrand abgeschnittene gelbe Fläche ist keine vollständige Raute.
    val tinyDiamond = listOf(PixelPoint(50, 49), PixelPoint(51, 50), PixelPoint(50, 51), PixelPoint(49, 50))
    check(classifyCandidate(detail(CandidateColor.YELLOW, ShapeType.QUADRILATERAL,
        tinyDiamond, DetailHint.YELLOW_INTERIOR)).type == SignType.UNKNOWN)
    val clippedDiamond = listOf(PixelPoint(20, 0), PixelPoint(40, 20), PixelPoint(20, 40), PixelPoint(0, 20))
    check(classifyCandidate(detail(CandidateColor.YELLOW, ShapeType.QUADRILATERAL,
        clippedDiamond, DetailHint.YELLOW_INTERIOR)).type == SignType.UNKNOWN)
    check(classifyCandidate(detail(CandidateColor.RED, ShapeType.OCTAGON, octagon, DetailHint.UNKNOWN)).type == SignType.UNKNOWN)
    check(classifyCandidate(detail(CandidateColor.YELLOW, ShapeType.OCTAGON, octagon, DetailHint.STOP_LIKE, 0.0)).type == SignType.UNKNOWN)
    check(classifyCandidate(detail(CandidateColor.RED, ShapeType.TRIANGLE, downward, DetailHint.DARK_SYMBOL)).type == SignType.UNKNOWN)
    check(classifyCandidate(detail(CandidateColor.YELLOW, ShapeType.QUADRILATERAL, diamond, DetailHint.LIGHT_INTERIOR)).type == SignType.UNKNOWN)
    val before = blank.getRGB(60, 60)
    val stage = classifyCandidates(blank, listOf(stop, giveWay, priority, priorityRoad))
    check(stage.images.size == 1 && stage.images.single().image !== blank)
    check(blank.getRGB(60, 60) == before)
    check("1 STOP" in stage.message && "0 Unbestimmt" in stage.message)
    check(classifyCandidates(blank, emptyList()).message.contains("0 STOP"))
    println("OK: four sign rules, rejection cases, preview and empty input")
}
