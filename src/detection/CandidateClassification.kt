package detection

import java.awt.BasicStroke
import java.awt.Color
import java.awt.Font
import java.awt.image.BufferedImage
import kotlin.math.abs
import kotlin.math.hypot

/** Vier gesuchte Schildtypen und der sichere Rückfall auf „unbestimmt“. */
enum class SignType(val label: String, val marker: Color) {
    STOP("STOP", Color.RED),
    GIVE_WAY("Vorfahrt achten", Color.ORANGE),
    PRIORITY("Vorfahrt", Color.CYAN),
    PRIORITY_ROAD("Vorfahrtsstraße", Color.YELLOW),
    UNKNOWN("Unbestimmt", Color.GRAY)
}

/** Ergebnis samt Begründung; so lässt sich eine Zuordnung später nachvollziehen. */
data class ClassifiedCandidate(val detail: DetailAnalysis, val type: SignType, val reason: String)

/** Entscheidungstabelle: Fehlen Hinweise oder widersprechen sie sich, bleibt der Kandidat unbestimmt. */
fun classifyCandidate(detail: DetailAnalysis): ClassifiedCandidate {
    val candidate = detail.orientation.analysis.candidate
    val shape = detail.orientation.analysis.shape
    val hypotheses = detail.orientation.hypotheses
    if (shape == ShapeType.UNKNOWN || hypotheses.isEmpty()) {
        return ClassifiedCandidate(detail, SignType.UNKNOWN, "Form oder Ausrichtung unbestimmt")
    }
    // Bei gut sichtbarer Schrift ist der Vorlagenvergleich die stärkere STOP-Regel.
    if (candidate.color == CandidateColor.RED && shape == ShapeType.OCTAGON &&
        detail.hint == DetailHint.STOP_LIKE && detail.textAngleDegrees != null
    ) return ClassifiedCandidate(detail, SignType.STOP, "rotes Achteck mit STOP-ähnlicher Schrift")

    // Kleine oder verwitterte Schrift kann den Vorlagenvergleich verhindern. Eine zweite,
    // streng begrenzte Regel verlangt daher ein dicht gefülltes rotes Achteck mit heller
    // Innenzeichnung. Bei kleinen Schildern muss diese Zeichnung deutlicher sein.
    if (candidate.color == CandidateColor.RED && shape == ShapeType.OCTAGON &&
        candidate.width >= RecognitionSettings.stopFallbackMinSide &&
        candidate.height >= RecognitionSettings.stopFallbackMinSide &&
        candidate.area.toDouble() / (candidate.width.toLong() * candidate.height) >= RecognitionSettings.stopFallbackMinFill &&
        candidate.width.toDouble() / candidate.height in RecognitionSettings.stopFallbackMinAspect..RecognitionSettings.stopFallbackMaxAspect &&
        detail.lightFraction >= (if (minOf(candidate.width, candidate.height) < RecognitionSettings.stopFallbackSmallSide)
            RecognitionSettings.stopFallbackSmallMinLight else RecognitionSettings.stopFallbackMinLight) &&
        detail.darkFraction <= RecognitionSettings.stopFallbackMaxDark
    ) return ClassifiedCandidate(detail, SignType.STOP, "rotes Achteck mit heller Innenzeichnung; Schrift nicht sicher lesbar")

    if (detail.hint == DetailHint.UNKNOWN) {
        return ClassifiedCandidate(detail, SignType.UNKNOWN, "Innenmerkmale unbestimmt: ${detail.message}")
    }

    if (candidate.color == CandidateColor.RED && shape == ShapeType.TRIANGLE) {
        // Ein Vorfahrt-achten-Schild bleibt auch bei gedrehtem Foto ein leeres
        // rotes Dreieck. Die helle, fast symbolfreie Innenfläche ist hier stärker
        // als die Ausrichtung zur Bildkante.
        if (detail.hint == DetailHint.LIGHT_INTERIOR) {
            return ClassifiedCandidate(detail, SignType.GIVE_WAY, "rotes Dreieck mit heller, nahezu symbolfreier Innenfläche")
        }
        // Das Kreuzungsdreieck braucht dagegen die Spitze oben und eine
        // ausreichend symmetrische Grundseite, damit Warnschilder nicht allein
        // wegen eines dunklen Symbols dazugehören.
        fun legDifference(h: OrientationHypothesis): Double {
            val tip = h.tip ?: return 1.0
            val a = hypot((tip.x - h.baseStart.x).toDouble(), (tip.y - h.baseStart.y).toDouble())
            val b = hypot((tip.x - h.baseEnd.x).toDouble(), (tip.y - h.baseEnd.y).toDouble())
            return abs(a - b) / maxOf(a, b)
        }
        val up = hypotheses.count { abs(it.angleDegrees) <= RecognitionSettings.horizontalTolerance &&
            legDifference(it) <= RecognitionSettings.maxLegDifference } == 1
        if (up && detail.hint == DetailHint.DARK_SYMBOL && hasPriorityCross(detail)) {
            return ClassifiedCandidate(detail, SignType.PRIORITY, "rotes Dreieck mit Spitze nach oben und dunklem Kreuzmuster")
        }
    }

    // Gelb, annähernd quadratisch und diagonale Kanten kennzeichnen die Raute.
    // Eine relative Mindestgröße und vollständige Lage im Bild verhindern, dass
    // winzige gelbe Bildstörungen oder angeschnittene Flächen als Schild gelten.
    val imageSide = minOf(detail.imageWidth, detail.imageHeight)
    val candidateSide = minOf(candidate.width, candidate.height)
    val completeDiamond = candidate.x > 0 && candidate.y > 0 &&
        candidate.x.toLong() + candidate.width < detail.imageWidth &&
        candidate.y.toLong() + candidate.height < detail.imageHeight
    if (candidate.color == CandidateColor.YELLOW && shape == ShapeType.QUADRILATERAL &&
        detail.hint == DetailHint.YELLOW_INTERIOR &&
        imageSide > 0 && candidateSide.toDouble() / imageSide >= RecognitionSettings.diamondMinRelativeSide &&
        completeDiamond &&
        candidate.width.toDouble() / candidate.height in RecognitionSettings.diamondMinAspect..RecognitionSettings.diamondMaxAspect &&
        hypotheses.count { angle ->
            val diagonal = abs(angle.angleDegrees)
            abs(diagonal - 45.0) <= RecognitionSettings.diamondDiagonalTolerance ||
                abs(diagonal - 135.0) <= RecognitionSettings.diamondDiagonalTolerance
        } >= RecognitionSettings.diamondMinDiagonalEdges
    ) return ClassifiedCandidate(detail, SignType.PRIORITY_ROAD, "gelbes, annähernd quadratisches Rautenschild")

    return ClassifiedCandidate(detail, SignType.UNKNOWN, "Farbe, Form, Ausrichtung und Innenmerkmal passen nicht eindeutig zusammen")
}

/** Prüft am Detailraster, ob das dunkle Symbol einen Mittelsteg und Seitenarm hat. */
private fun hasPriorityCross(detail: DetailAnalysis): Boolean {
    val mask = detail.featureMask
    fun darkFraction(x0: Int, x1: Int, y0: Int, y1: Int): Double {
        val left = (x0 * mask.width / 96).coerceIn(0, mask.width - 1)
        val right = (x1 * mask.width / 96).coerceIn(left, mask.width - 1)
        val top = (y0 * mask.height / 96).coerceIn(0, mask.height - 1)
        val bottom = (y1 * mask.height / 96).coerceIn(top, mask.height - 1)
        var dark = 0
        for (y in top..bottom) for (x in left..right)
            if ((mask.getRGB(x, y) and 0xffffff) == (Color.CYAN.rgb and 0xffffff)) dark++
        return dark.toDouble() / ((right - left + 1) * (bottom - top + 1))
    }
    val upper = darkFraction(44, 52, 28, 42)
    val lower = darkFraction(44, 52, 56, 70)
    val side = maxOf(darkFraction(29, 42, 44, 54), darkFraction(54, 67, 44, 54))
    val candidate = detail.orientation.analysis.candidate
    val candidateSide = minOf(candidate.width, candidate.height)
    if (candidateSide < RecognitionSettings.priorityMinSide) return false
    if (candidateSide < RecognitionSettings.priorityCrossSmallSide) {
        return upper >= RecognitionSettings.priorityCrossSmallUpperMin &&
            lower >= RecognitionSettings.priorityCrossSmallLowerMin &&
            side >= RecognitionSettings.priorityCrossSmallSideMin
    }
    if (upper < RecognitionSettings.priorityCrossUpperMin) return false
    val narrow = candidate.width.toDouble() / candidate.height < RecognitionSettings.priorityCrossNarrowAspectMax
    return if (narrow) {
        lower >= RecognitionSettings.priorityCrossNarrowLowerMin && side >= RecognitionSettings.priorityCrossNarrowSideMin
    } else {
        lower >= RecognitionSettings.priorityCrossLowerMin && side >= RecognitionSettings.priorityCrossSideMin
    }
}

/** Ergebnisvorschau: Nur zugeordnete Kandidaten werden beschriftet. */
fun classifyCandidates(original: BufferedImage, classified: List<ClassifiedCandidate>): ProcessingStage {
    val result = BufferedImage(original.width, original.height, BufferedImage.TYPE_INT_ARGB)
    val graphics = result.createGraphics()
    try {
        graphics.drawImage(original, 0, 0, null)
        val fontSize = maxOf(14, minOf(original.width, original.height) / 45)
        graphics.font = Font(Font.SANS_SERIF, Font.BOLD, fontSize)
        graphics.stroke = BasicStroke(maxOf(2f, fontSize / 9f))
        for (item in classified) {
            if (item.type == SignType.UNKNOWN) continue
            val box = item.detail.orientation.analysis.candidate
            graphics.color = item.type.marker
            graphics.drawRect(box.x, box.y, box.width - 1, box.height - 1)
            val label = item.type.label
            val labelWidth = graphics.fontMetrics.stringWidth(label) + 8
            val x = box.x.coerceIn(0, maxOf(0, result.width - labelWidth))
            val y = (box.y - fontSize - 6).coerceAtLeast(0)
            graphics.color = Color(0, 0, 0, 210)
            graphics.fillRect(x, y, labelWidth, fontSize + 6)
            graphics.color = item.type.marker
            graphics.drawString(label, x + 4, y + fontSize)
        }
    } finally { graphics.dispose() }
    val counts = SignType.entries.joinToString(", ") { type ->
        "${classified.count { it.type == type }} ${type.label}"
    }
    val withoutGeometry = classified.count { it.type == SignType.UNKNOWN && it.reason.startsWith("Form oder Ausrichtung") }
    val withoutDetails = classified.count { it.type == SignType.UNKNOWN && it.reason.startsWith("Innenmerkmale") }
    val conflicting = classified.count { it.type == SignType.UNKNOWN } - withoutGeometry - withoutDetails
    return ProcessingStage(
        listOf(StageImage("9. Klassifikation", result)),
        "Zuordnung nach Farbe, Form, Ausrichtung und Innenmerkmalen: $counts. " +
            "Unbestimmt: $withoutGeometry ohne Form/Ausrichtung, $withoutDetails ohne Innenhinweis, " +
            "$conflicting mit nicht passender Merkmalskombination."
    )
}
