package detection

import java.awt.BasicStroke
import java.awt.Color
import java.awt.Font
import java.awt.Graphics2D
import java.awt.RenderingHints
import java.awt.geom.Line2D
import java.awt.image.BufferedImage
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/** Schritt 7: Grundseiten und mögliche Winkel über dem unveränderten Original anzeigen. */
fun orientCandidates(original: BufferedImage, analyses: List<ShapeAnalysis>): ProcessingStage {
    val orientations = analyses.map(::analyzeOrientation)
    val overview = drawCandidateBoxes(original, analyses.map { it.candidate })
    val graphics = overview.createGraphics()
    try {
        // Cyan bedeutet eine eindeutige Grundseite, Orange mehrere mögliche Grundseiten.
        val fontSize = maxOf(14, minOf(overview.width, overview.height) / 35)
        graphics.font = Font(Font.SANS_SERIF, Font.BOLD, fontSize)
        graphics.stroke = BasicStroke(maxOf(2f, fontSize / 8f))
        graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
        orientations.forEachIndexed { index, orientation ->
            graphics.color = if (orientation.uniqueHypothesis != null) Color.CYAN else Color.ORANGE
            for (hypothesis in orientation.hypotheses) {
                val (start, end, tip) = hypothesis
                graphics.drawLine(start.x, start.y, end.x, end.y)
                if (tip != null) {
                    graphics.draw(Line2D.Double(
                        (start.x.toDouble() + end.x) / 2, (start.y.toDouble() + end.y) / 2,
                        tip.x.toDouble(), tip.y.toDouble()
                    ))
                }
            }
            val candidate = orientation.analysis.candidate
            val label = "${index + 1}"
            val labelWidth = graphics.fontMetrics.stringWidth(label) + 6
            val x = candidate.x.coerceIn(0, maxOf(0, overview.width - labelWidth))
            val y = (candidate.y - fontSize - 4).coerceAtLeast(0)
            graphics.color = Color(0, 0, 0, 210)
            graphics.fillRect(x, y, labelWidth, fontSize + 4)
            graphics.color = Color.WHITE
            graphics.drawString(label, x + 3, y + fontSize)
        }
    } finally {
        graphics.dispose()
    }

    val images = listOf(StageImage("7. Ausrichtung der Kandidaten · Grundseiten und Spitzen im Bild", overview))
    if (orientations.isEmpty()) return ProcessingStage(images, "Keine Schildkandidaten für die Objektorientierung.")

    val unique = orientations.count { it.uniqueHypothesis != null }
    val ambiguous = orientations.count { it.hypotheses.size > 1 }
    val unknown = orientations.size - unique - ambiguous
    return ProcessingStage(
        images + StageImage("7. Ausrichtung der Kandidaten · Ausschnitte", drawOrientationCrops(original, orientations)),
        "Objektorientierung: $unique eindeutig, $ambiguous mehrdeutig, $unknown unbestimmt. " +
            "Cyan markiert eine eindeutige Grundseite, Orange mögliche Grundseiten. " +
            "Ein Winkel beschreibt die Ausgangslage im Bild (0° = oben, positiv = im Uhrzeigersinn)."
    )
}

/** Baut eine Kachelübersicht; nur eindeutig ausgerichtete Kandidaten werden gedreht. */
private fun drawOrientationCrops(original: BufferedImage, orientations: List<CandidateOrientation>): BufferedImage {
    val columns = ceil(sqrt(orientations.size.toDouble())).toInt()
    val rows = (orientations.lastIndex / columns) + 1
    val tileWidth = (560 / columns).coerceAtLeast(1)
    val tileHeight = (560 / rows).coerceAtLeast(1)
    val sheet = BufferedImage(columns * tileWidth, rows * tileHeight, BufferedImage.TYPE_INT_RGB)
    val graphics = sheet.createGraphics()
    try {
        // Jeder Ausschnitt kommt aus dem Original und wird nur für die Vorschau gedreht.
        graphics.color = Color(30, 30, 30)
        graphics.fillRect(0, 0, sheet.width, sheet.height)
        graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR)
        graphics.font = Font(Font.SANS_SERIF, Font.PLAIN, 12)
        orientations.forEachIndexed { index, orientation ->
            val x = index % columns * tileWidth
            val y = index / columns * tileHeight
            val candidate = orientation.analysis.candidate
            val crop = original.getSubimage(candidate.x, candidate.y, candidate.width, candidate.height)
            val angle = orientation.uniqueHypothesis?.angleDegrees
            val correction = -Math.toRadians(angle ?: 0.0)
            val rotatedWidth = abs(cos(correction)) * crop.width + abs(sin(correction)) * crop.height
            val rotatedHeight = abs(sin(correction)) * crop.width + abs(cos(correction)) * crop.height
            val labelHeight = if (tileWidth >= 46 && tileHeight >= 32) 18 else 0
            val scale = minOf(tileWidth / rotatedWidth, (tileHeight - labelHeight) / rotatedHeight)
            val tile = graphics.create() as Graphics2D
            try {
                tile.clipRect(x, y + labelHeight, tileWidth, tileHeight - labelHeight)
                tile.translate(x + tileWidth / 2.0, y + (tileHeight + labelHeight) / 2.0)
                tile.scale(scale, scale)
                tile.rotate(correction)
                tile.translate(-crop.width / 2.0, -crop.height / 2.0)
                tile.drawImage(crop, 0, 0, null)
            } finally {
                tile.dispose()
            }
            if (labelHeight > 0) {
                val label = when {
                    angle != null -> "${angle.roundToInt()}°"
                    orientation.hypotheses.isEmpty() -> "?"
                    else -> "${orientation.hypotheses.size}×"
                }
                graphics.color = Color.WHITE
                graphics.drawString("${index + 1} · $label", x + 2, y + 13)
            }
        }
    } finally {
        graphics.dispose()
    }
    return sheet
}
