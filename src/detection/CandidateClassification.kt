package detection

import java.awt.BasicStroke
import java.awt.Color
import java.awt.Font
import java.awt.image.BufferedImage
import kotlin.math.abs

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
    if (detail.hint == DetailHint.UNKNOWN) {
        return ClassifiedCandidate(detail, SignType.UNKNOWN, "Innenmerkmale unbestimmt: ${detail.message}")
    }
    // STOP braucht zusätzlich einen Schrift-Treffer; ein rotes Achteck allein genügt nicht.
    if (candidate.color == CandidateColor.RED && shape == ShapeType.OCTAGON &&
        detail.hint == DetailHint.STOP_LIKE && detail.textAngleDegrees != null
    ) return ClassifiedCandidate(detail, SignType.STOP, "rotes Achteck mit STOP-ähnlicher Schrift")

    if (candidate.color == CandidateColor.RED && shape == ShapeType.TRIANGLE) {
        // Eine annähernd waagerechte Grundseite trennt hier Spitze oben/unten.
        // Die übrigen Hypothesen aus Schritt 7 werden dadurch nicht gelöscht.
        val up = hypotheses.count { abs(it.angleDegrees) <= RecognitionSettings.horizontalTolerance } == 1
        val down = hypotheses.count { abs(abs(it.angleDegrees) - 180.0) <= RecognitionSettings.horizontalTolerance } == 1
        if (down && !up && detail.hint == DetailHint.LIGHT_INTERIOR) {
            return ClassifiedCandidate(detail, SignType.GIVE_WAY, "rotes Dreieck mit Spitze nach unten und heller Innenfläche")
        }
        if (up && !down && detail.hint == DetailHint.DARK_SYMBOL) {
            return ClassifiedCandidate(detail, SignType.PRIORITY, "rotes Dreieck mit Spitze nach oben und dunklem Symbol")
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
        hypotheses.any { angle ->
            val diagonal = abs(angle.angleDegrees)
            abs(diagonal - 45.0) <= RecognitionSettings.diamondDiagonalTolerance ||
                abs(diagonal - 135.0) <= RecognitionSettings.diamondDiagonalTolerance
        }
    ) return ClassifiedCandidate(detail, SignType.PRIORITY_ROAD, "gelbes, annähernd quadratisches Rautenschild")

    return ClassifiedCandidate(detail, SignType.UNKNOWN, "Farbe, Form, Ausrichtung und Innenmerkmal passen nicht eindeutig zusammen")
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
