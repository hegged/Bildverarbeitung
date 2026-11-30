package detection

import display.loadImage
import java.awt.Color
import java.awt.image.BufferedImage
import java.io.File
import kotlin.math.abs

fun main(images: Array<String>) {
    val tests = listOf(
        ::triangleRotationsPreserveTheBaseAndTip,
        ::ambiguousPolygonsKeepAllPlausibleBases,
        ::unknownAndDegeneratePolygonsHaveNoAngle,
        ::stepSevenRotatesAPristineCrop,
        ::stepSevenKeepsAmbiguousCropUnrotated,
        ::stepSevenHandlesNoCandidates
    )
    for (test in tests) {
        test()
        println("OK ${test.name}")
    }
    for (path in images) {
        val stages = runPipeline(loadImage(File(path)))
        val step = stages[6]
        check(step.images.size == 2) { "$path: Erwartet wurden Schildkandidaten." }
        println("OK $path | ${stages[5].message} | ${step.message}")
    }
}

private fun triangleRotationsPreserveTheBaseAndTip() {
    val upright = listOf(PixelPoint(0, -80), PixelPoint(30, 0), PixelPoint(-30, 0))
    var corners = upright
    for (angle in listOf(0.0, 90.0, -180.0, -90.0)) {
        val translated = corners.map { PixelPoint(it.x * 3 + 400, it.y * 3 + 400) }
        for (ordered in listOf(translated, translated.asReversed(), translated.drop(1) + translated.first())) {
            val hypothesis = orientation(ShapeType.TRIANGLE, ordered).uniqueHypothesis
                ?: error("Eine Grundseite erwartet bei $angle Grad")
            check(hypothesis.tip == translated[0])
            check(setOf(hypothesis.baseStart, hypothesis.baseEnd) == translated.drop(1).toSet())
            checkAngle(hypothesis.angleDegrees, angle)
        }
        corners = corners.map { PixelPoint(-it.y, it.x) }
    }
    val tilted = listOf(PixelPoint(40, -40), PixelPoint(20, 20), PixelPoint(-20, -20))
    checkAngle(orientation(ShapeType.TRIANGLE, tilted).uniqueHypothesis!!.angleDegrees, 45.0)
}

private fun ambiguousPolygonsKeepAllPlausibleBases() {
    val equilateral = listOf(PixelPoint(0, -87), PixelPoint(50, 0), PixelPoint(-50, 0))
    val triangle = orientation(ShapeType.TRIANGLE, equilateral)
    check(triangle.uniqueHypothesis == null && triangle.hypotheses.size == 3)
    check(triangle.hypotheses.map { it.tip }.toSet() == equilateral.toSet())

    val rectangle = listOf(PixelPoint(0, 0), PixelPoint(120, 0), PixelPoint(120, 60), PixelPoint(0, 60))
    val quadrilateral = orientation(ShapeType.QUADRILATERAL, rectangle)
    check(quadrilateral.uniqueHypothesis == null)
    check(quadrilateral.hypotheses.map { it.angleDegrees }.toSet() == setOf(-180.0, -90.0, 0.0, 90.0))

    val eightCorners = listOf(
        PixelPoint(30, 0), PixelPoint(70, 0), PixelPoint(100, 30), PixelPoint(100, 70),
        PixelPoint(70, 100), PixelPoint(30, 100), PixelPoint(0, 70), PixelPoint(0, 30)
    )
    val octagon = orientation(ShapeType.OCTAGON, eightCorners)
    check(octagon.uniqueHypothesis == null)
    check(octagon.hypotheses.map { it.angleDegrees }.sorted() == (-180 until 180 step 45).map(Int::toDouble))
    check(orientation(ShapeType.OCTAGON, eightCorners.dropLast(1)).hypotheses.size == 7)
    val clippedCorner = listOf(PixelPoint(10, 22), PixelPoint(17, 10))
    check(orientation(ShapeType.OCTAGON, eightCorners.dropLast(1) + clippedCorner).hypotheses.size == 9)
}

private fun unknownAndDegeneratePolygonsHaveNoAngle() {
    val scalene = listOf(PixelPoint(0, 0), PixelPoint(100, 0), PixelPoint(22, 25))
    val collinear = listOf(PixelPoint(0, 0), PixelPoint(40, 40), PixelPoint(80, 80))
    val thin = listOf(PixelPoint(0, 0), PixelPoint(200, 0), PixelPoint(100, -1))
    val duplicate = listOf(PixelPoint(0, 0), PixelPoint(100, 0), PixelPoint(0, 0))
    val crossed = listOf(PixelPoint(0, 0), PixelPoint(90, 80), PixelPoint(0, 60), PixelPoint(100, 0))
    check(orientation(ShapeType.UNKNOWN, scalene).hypotheses.isEmpty())
    for (corners in listOf(scalene, collinear, thin, duplicate, emptyList())) {
        check(orientation(ShapeType.TRIANGLE, corners).hypotheses.isEmpty())
    }
    check(orientation(ShapeType.QUADRILATERAL, crossed).hypotheses.isEmpty())
    check(orientation(ShapeType.OCTAGON, crossed).hypotheses.isEmpty())
}

private fun stepSevenRotatesAPristineCrop() {
    val original = BufferedImage(160, 160, BufferedImage.TYPE_INT_RGB)
    val graphics = original.createGraphics()
    try {
        graphics.color = Color.RED
        graphics.fillPolygon(intArrayOf(128, 48, 48), intArrayOf(80, 50, 110), 3)
        graphics.color = Color.BLUE
        graphics.fillRect(98, 76, 8, 8)
    } finally {
        graphics.dispose()
    }

    val before = pixels(original)
    val stages = runPipeline(original)
    val orientationStage = stages[6]
    check(orientationStage.message.contains("1 eindeutig, 0 mehrdeutig, 0 unbestimmt"))
    check(orientationStage.images.size == 2)
    val crops = orientationStage.images[1].image
    // A blue mark near the right-facing tip ends up above the centre after rotating by -90 degrees.
    val blueRows = mutableListOf<Int>()
    for (y in 0 until crops.height) {
        for (x in 0 until crops.width) {
            val rgb = crops.getRGB(x, y) and 0x00ffffff
            check(rgb != (Color.CYAN.rgb and 0x00ffffff)) { "Die Konturvorschau ist im Ausschnitt sichtbar." }
            if (rgb == (Color.BLUE.rgb and 0x00ffffff)) blueRows += y
        }
    }
    check(crops.getRGB(85, 30) == Color.BLACK.rgb) { "Ein Begrenzungsrahmen ist im Ausschnitt sichtbar." }
    check(blueRows.isNotEmpty() && blueRows.average() < crops.height / 2.0 - 40)
    check(pixels(original).contentEquals(before))
}

private fun stepSevenKeepsAmbiguousCropUnrotated() {
    val original = BufferedImage(100, 100, BufferedImage.TYPE_INT_RGB)
    val graphics = original.createGraphics()
    try {
        graphics.color = Color.BLUE
        graphics.fillRect(74, 20, 8, 8)
    } finally {
        graphics.dispose()
    }
    val corners = listOf(PixelPoint(10, 10), PixelPoint(89, 10), PixelPoint(89, 89), PixelPoint(10, 89))
    val candidate = ConnectedComponent(CandidateColor.YELLOW, 10, 10, 80, 80, 1000, corners)
    val stage = orientCandidates(original, listOf(ShapeAnalysis(candidate, ShapeType.QUADRILATERAL, corners)))
    check(stage.message.contains("0 eindeutig, 1 mehrdeutig, 0 unbestimmt"))
    val crop = stage.images[1].image
    check(crop.getRGB(470, 108) == Color.BLUE.rgb)
}

private fun stepSevenHandlesNoCandidates() {
    val empty = BufferedImage(30, 30, BufferedImage.TYPE_INT_RGB)
    val step = runPipeline(empty)[6]
    check(step.images.size == 1 && step.message.startsWith("Keine Schildkandidaten"))
}

private fun orientation(type: ShapeType, corners: List<PixelPoint>): CandidateOrientation {
    val candidate = ConnectedComponent(CandidateColor.RED, 0, 0, 120, 120, 800, corners)
    return analyzeOrientation(ShapeAnalysis(candidate, type, corners))
}

private fun checkAngle(actual: Double, expected: Double) {
    check(abs(actual - expected) < 1e-9) { "Winkel $actual Grad statt $expected Grad" }
}

private fun runPipeline(image: BufferedImage): List<ProcessingStage> {
    val stages = mutableListOf<ProcessingStage>()
    processStages(image) { stages += it }
    check(stages.map { it.images.first().title.substringBefore('.') } == (1..10).map(Int::toString))
    check(stages[7].message.startsWith("TODO") && stages[8].message.startsWith("TODO"))
    return stages
}

private fun pixels(image: BufferedImage): IntArray =
    image.getRGB(0, 0, image.width, image.height, null, 0, image.width)
