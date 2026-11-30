package detection

import java.awt.Color
import java.awt.Font
import java.awt.image.BufferedImage
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/** Hinweise aus der Innenfläche; sie werden erst in Schritt 9 zu Schildtypen kombiniert. */
enum class DetailHint(val label: String) {
    LIGHT_INTERIOR("Helle Innenfläche"), DARK_SYMBOL("Dunkles Symbol"),
    YELLOW_INTERIOR("Gelbe Innenfläche"), STOP_LIKE("STOP-ähnliche Schrift"), UNKNOWN("Unbestimmt")
}

/** Messwerte beziehen sich nur auf das Polygoninnere, nicht auf den Hintergrund der Bounding Box. */
data class DetailAnalysis(
    val orientation: CandidateOrientation,
    val hint: DetailHint,
    val lightFraction: Double,
    val darkFraction: Double,
    val yellowFraction: Double,
    val stopSimilarity: Double,
    /** Winkel mit der besten Schriftvorlage; null, wenn kein Vergleich eindeutig genug war. */
    val textAngleDegrees: Double?,
    val sample: BufferedImage,
    val featureMask: BufferedImage,
    val message: String,
    /** Bildgröße für Regeln, die die Schildgröße relativ zum ganzen Foto bewerten. */
    val imageWidth: Int,
    val imageHeight: Int
)

private val SAMPLE_SIZE get() = RecognitionSettings.detailSampleSize
private val INTERIOR_SCALE get() = RecognitionSettings.interiorScale
private val OCTAGON_INTERIOR_SCALE get() = RecognitionSettings.octagonInteriorScale
private val STOP_THRESHOLD get() = RecognitionSettings.stopSimilarityMin

private data class InteriorSample(
    val image: BufferedImage, val inside: BooleanArray,
    val light: BooleanArray, val dark: BooleanArray, val yellow: BooleanArray
)

/** Liest die Originalpixel. Mehrdeutige Winkel bleiben erhalten, bis ein Schriftvergleich einen stützt. */
fun analyzeDetails(original: BufferedImage, orientation: CandidateOrientation): DetailAnalysis {
    val analysis = orientation.analysis
    val candidate = analysis.candidate
    fun unknown(message: String): DetailAnalysis {
        val crop = BufferedImage(SAMPLE_SIZE, SAMPLE_SIZE, BufferedImage.TYPE_INT_RGB)
        if (candidate.x >= 0 && candidate.y >= 0 && candidate.width > 0 && candidate.height > 0 &&
            candidate.x.toLong() + candidate.width <= original.width &&
            candidate.y.toLong() + candidate.height <= original.height) {
            val g = crop.createGraphics()
            try {
                val scale = SAMPLE_SIZE.toDouble() / maxOf(candidate.width, candidate.height)
                val width = maxOf(1, (candidate.width * scale).toInt())
                val height = maxOf(1, (candidate.height * scale).toInt())
                val x = (SAMPLE_SIZE - width) / 2
                val y = (SAMPLE_SIZE - height) / 2
                g.drawImage(original, x, y, x + width, y + height, candidate.x, candidate.y,
                    candidate.x + candidate.width, candidate.y + candidate.height, null)
            } finally { g.dispose() }
        }
        return DetailAnalysis(orientation, DetailHint.UNKNOWN, 0.0, 0.0, 0.0, 0.0, null, crop,
            BufferedImage(SAMPLE_SIZE, SAMPLE_SIZE, BufferedImage.TYPE_INT_RGB), message,
            original.width, original.height)
    }
    if (analysis.shape == ShapeType.UNKNOWN || orientation.hypotheses.isEmpty()) {
        return unknown("Keine belastbare Polygongeometrie.")
    }
    if (candidate.width < RecognitionSettings.minDetailSide || candidate.height < RecognitionSettings.minDetailSide) {
        return unknown("Ausschnitt für Details zu klein (< ${RecognitionSettings.minDetailSide} Pixel).")
    }
    if (candidate.x < 0 || candidate.y < 0 ||
        candidate.x.toLong() + candidate.width > original.width ||
        candidate.y.toLong() + candidate.height > original.height) return unknown("Ausschnitt außerhalb des Bildes.")

    val firstAngle = orientation.uniqueHypothesis?.angleDegrees ?: 0.0
    var selected = sampleInterior(original, orientation, firstAngle)
    var bestScore = 0.0
    var bestAngle: Double? = null
    // STOP-Schrift vergleichen wir nur bei einem roten Achteck; andere Formen würden Fehlalarme fördern.
    if (candidate.color == CandidateColor.RED && analysis.shape == ShapeType.OCTAGON) {
        for (hypothesis in orientation.hypotheses) {
            val sample = sampleInterior(original, orientation, hypothesis.angleDegrees)
            val score = stopSimilarity(sample.light, sample.inside)
            if (score > bestScore) {
                bestScore = score
                if (score >= STOP_THRESHOLD) {
                    bestAngle = hypothesis.angleDegrees
                    selected = sample
                }
            }
        }
    }
    val count = selected.inside.count { it }
    if (count < RecognitionSettings.minInteriorPixels) return unknown("Zu wenig auswertbare Innenfläche.")
    val light = selected.light.count { it }.toDouble() / count
    val dark = selected.dark.count { it }.toDouble() / count
    val yellow = selected.yellow.count { it }.toDouble() / count
    val hint = when {
        bestAngle != null -> DetailHint.STOP_LIKE
        // Ein gelbes Warnschild mit schwarzem Symbol kann sonst wie eine Vorfahrtsstraße wirken.
        candidate.color == CandidateColor.YELLOW && yellow >= RecognitionSettings.yellowInteriorMin &&
            dark <= RecognitionSettings.yellowInteriorMaxDark -> DetailHint.YELLOW_INTERIOR
        light >= RecognitionSettings.darkSymbolMinLight &&
            dark in RecognitionSettings.darkSymbolMinDark..RecognitionSettings.darkSymbolMaxDark -> DetailHint.DARK_SYMBOL
        light >= RecognitionSettings.lightInteriorMin && dark < RecognitionSettings.lightInteriorMaxDark -> DetailHint.LIGHT_INTERIOR
        else -> DetailHint.UNKNOWN
    }
    val mask = BufferedImage(SAMPLE_SIZE, SAMPLE_SIZE, BufferedImage.TYPE_INT_RGB)
    for (i in selected.inside.indices) {
        val color = when {
            !selected.inside[i] -> Color(45, 45, 45).rgb
            selected.dark[i] -> Color.CYAN.rgb
            selected.yellow[i] -> Color.YELLOW.rgb
            selected.light[i] -> Color.WHITE.rgb
            else -> Color.BLACK.rgb
        }
        mask.setRGB(i % SAMPLE_SIZE, i / SAMPLE_SIZE, color)
    }
    return DetailAnalysis(orientation, hint, light, dark, yellow, bestScore, bestAngle,
        selected.image, mask, "${hint.label}; STOP-Ähnlichkeit ${(bestScore * 100).toInt()} % (keine OCR).",
        original.width, original.height)
}

/** Dreht den Ausschnitt gedanklich auf eine quadratische Abtastfläche und misst nur innerhalb des Polygons. */
private fun sampleInterior(original: BufferedImage, orientation: CandidateOrientation, angle: Double): InteriorSample {
    val candidate = orientation.analysis.candidate
    val corners = orientation.analysis.corners
    val centerX = corners.map { it.x.toDouble() }.average()
    val centerY = corners.map { it.y.toDouble() }.average()
    // STOP-Buchstaben reichen weiter an den Rand als das Innere eines rot umrandeten Dreiecks.
    val interiorScale = if (orientation.analysis.shape == ShapeType.OCTAGON) OCTAGON_INTERIOR_SCALE else INTERIOR_SCALE
    val polygon = java.awt.geom.Path2D.Double()
    corners.forEachIndexed { index, p ->
        val x = centerX + (p.x - centerX) * interiorScale
        val y = centerY + (p.y - centerY) * interiorScale
        if (index == 0) polygon.moveTo(x, y) else polygon.lineTo(x, y)
    }
    polygon.closePath()
    val radians = Math.toRadians(angle)
    val c = cos(radians)
    val s = sin(radians)
    // Das quadratische Zielraster erhält das Seitenverhältnis des gedrehten Ausschnitts.
    val side = maxOf(abs(c) * candidate.width + abs(s) * candidate.height,
        abs(s) * candidate.width + abs(c) * candidate.height)
    val boxCenterX = candidate.x + candidate.width / 2.0
    val boxCenterY = candidate.y + candidate.height / 2.0
    val image = BufferedImage(SAMPLE_SIZE, SAMPLE_SIZE, BufferedImage.TYPE_INT_RGB)
    val inside = BooleanArray(SAMPLE_SIZE * SAMPLE_SIZE)
    val light = BooleanArray(inside.size)
    val dark = BooleanArray(inside.size)
    val yellow = BooleanArray(inside.size)
    val hsv = FloatArray(3)
    val brightness = FloatArray(inside.size)
    val saturation = FloatArray(inside.size)
    val histogram = IntArray(256)
    for (y in 0 until SAMPLE_SIZE) for (x in 0 until SAMPLE_SIZE) {
        val dx = ((x + 0.5) / SAMPLE_SIZE - 0.5) * side
        val dy = ((y + 0.5) / SAMPLE_SIZE - 0.5) * side
        // Rückwärtsabbildung: Jedes Zielpixel findet seine Quelle, ohne Löcher im Raster.
        val sourceX = boxCenterX + c * dx - s * dy
        val sourceY = boxCenterY + s * dx + c * dy
        val i = y * SAMPLE_SIZE + x
        if (sourceX < 0 || sourceY < 0 || sourceX >= original.width || sourceY >= original.height ||
            !polygon.contains(sourceX, sourceY)) continue
        val rgb = original.getRGB(sourceX.toInt(), sourceY.toInt())
        val r = (rgb shr 16) and 255
        val g = (rgb shr 8) and 255
        val b = rgb and 255
        Color.RGBtoHSB(r, g, b, hsv)
        inside[i] = true
        image.setRGB(x, y, rgb)
        brightness[i] = hsv[2]
        saturation[i] = hsv[1]
        histogram[maxOf(r, g, b)]++
        yellow[i] = (hsv[0] * 360).toDouble() in RecognitionSettings.detailYellowHueMin..RecognitionSettings.detailYellowHueMax &&
            hsv[1].toDouble() >= RecognitionSettings.detailYellowMinSaturation &&
            hsv[2].toDouble() >= RecognitionSettings.detailYellowMinBrightness
    }
    // Ein Perzentil statt des Maximums macht die Schwelle robuster gegen einzelne Lichtreflexe.
    val target = (inside.count { it } * RecognitionSettings.brightnessPercentile).toInt().coerceAtLeast(1)
    var accumulated = 0
    val brightReference = histogram.indices.firstOrNull {
        accumulated += histogram[it]
        accumulated >= target
    }?.div(255.0) ?: 1.0
    val lightThreshold = maxOf(RecognitionSettings.lightThresholdFloor,
        brightReference * RecognitionSettings.lightThresholdFactor)
    val darkThreshold = minOf(RecognitionSettings.darkThresholdCeiling,
        brightReference * RecognitionSettings.darkThresholdFactor)
    for (i in inside.indices) if (inside[i]) {
        light[i] = saturation[i].toDouble() <= RecognitionSettings.lightMaxSaturation &&
            brightness[i].toDouble() >= lightThreshold
        dark[i] = brightness[i].toDouble() <= darkThreshold
    }
    return InteriorSample(image, inside, light, dark, yellow)
}

/** Verschiebung und Größe der Schrift werden vor dem binären Dice-Vergleich normalisiert. */
internal fun normalizeDetailMask(mask: BooleanArray, width: Int, height: Int): BooleanArray? {
    require(width > 0 && height > 0 && mask.size == width * height)
    var left = width; var right = -1; var top = height; var bottom = -1
    for (i in mask.indices) if (mask[i]) {
        left = minOf(left, i % width); right = maxOf(right, i % width)
        top = minOf(top, i / width); bottom = maxOf(bottom, i / width)
    }
    if (right < left) return null
    return BooleanArray(64 * 32) { i ->
        val x = left + ((i % 64 + 0.5) * (right - left + 1) / 64).toInt().coerceAtMost(right - left)
        val y = top + ((i / 64 + 0.5) * (bottom - top + 1) / 32).toInt().coerceAtMost(bottom - top)
        mask[y * width + x]
    }
}

/** Zwei lokal gerenderte Schriftvorlagen; das ist ein einfacher Mustervergleich, keine OCR. */
private val stopTemplates: List<BooleanArray> by lazy {
    listOf(Font.SANS_SERIF, Font.MONOSPACED).map { family ->
        val image = BufferedImage(220, 80, BufferedImage.TYPE_INT_RGB)
        val g = image.createGraphics()
        try {
            g.color = Color.WHITE
            g.font = Font(family, Font.BOLD, 60)
            g.drawString("STOP", 2, 62)
        } finally { g.dispose() }
        val mask = BooleanArray(image.width * image.height) { i ->
            image.getRGB(i % image.width, i / image.width) and 0xffffff != 0
        }
        normalizeDetailMask(mask, image.width, image.height)!!
    }
}

/** Entfernt einzelne helle Flecken, damit sie den Schriftkasten nicht vergrößern. */
private fun removeSmallLightRegions(mask: BooleanArray): BooleanArray {
    val minArea = maxOf(RecognitionSettings.stopMinRegionPixels,
        mask.count { it } / RecognitionSettings.stopRegionDivisor)
    val visited = BooleanArray(mask.size)
    val result = BooleanArray(mask.size)
    val queue = IntArray(mask.size)
    for (start in mask.indices) {
        if (!mask[start] || visited[start]) continue
        var head = 0
        var tail = 1
        queue[0] = start
        visited[start] = true
        while (head < tail) {
            val pixel = queue[head++]
            val x = pixel % SAMPLE_SIZE
            val y = pixel / SAMPLE_SIZE
            for (ny in maxOf(0, y - 1)..minOf(SAMPLE_SIZE - 1, y + 1)) {
                for (nx in maxOf(0, x - 1)..minOf(SAMPLE_SIZE - 1, x + 1)) {
                    val next = ny * SAMPLE_SIZE + nx
                    if (mask[next] && !visited[next]) {
                        visited[next] = true
                        queue[tail++] = next
                    }
                }
            }
        }
        if (tail >= minArea) for (i in 0 until tail) result[queue[i]] = true
    }
    return result
}

/** Prüft Mindestmenge, Anteil und Seitenverhältnis, bevor die STOP-Vorlage verglichen wird. */
private fun stopSimilarity(rawLight: BooleanArray, inside: BooleanArray): Double {
    // Kleine Reflexe sollen den normalisierten Schriftkasten nicht verzerren.
    val light = removeSmallLightRegions(rawLight)
    val count = light.count { it }
    val interiorCount = inside.count { it }
    if (count < RecognitionSettings.stopMinWhitePixels || interiorCount == 0 ||
        count.toDouble() / interiorCount !in RecognitionSettings.stopMinWhiteFraction..RecognitionSettings.stopMaxWhiteFraction
    ) return 0.0
    val positions = light.indices.filter { light[it] }
    val width = positions.maxOf { it % SAMPLE_SIZE } - positions.minOf { it % SAMPLE_SIZE } + 1
    val height = positions.maxOf { it / SAMPLE_SIZE } - positions.minOf { it / SAMPLE_SIZE } + 1
    if (height < RecognitionSettings.stopMinTextHeight ||
        width.toDouble() / height !in RecognitionSettings.stopMinTextAspect..RecognitionSettings.stopMaxTextAspect
    ) return 0.0
    val normalized = normalizeDetailMask(light, SAMPLE_SIZE, SAMPLE_SIZE) ?: return 0.0
    return stopTemplates.maxOf { template ->
        val intersection = normalized.indices.count { normalized[it] && template[it] }
        2.0 * intersection / (normalized.count { it } + template.count { it })
    }
}

/** Schritt 8 zeigt Hinweise auf dem Bild sowie ausgewählte Ausschnitte mit Farbmasken. */
fun checkDetailsAndText(original: BufferedImage, details: List<DetailAnalysis>): ProcessingStage {
    val overview = drawCandidateBoxes(original, details.map { it.orientation.analysis.candidate })
    val graphics = overview.createGraphics()
    try {
        graphics.font = Font(Font.SANS_SERIF, Font.BOLD, maxOf(12, minOf(original.width, original.height) / 50))
        details.forEachIndexed { index, detail ->
            val box = detail.orientation.analysis.candidate
            graphics.color = Color.CYAN
            graphics.drawString("${index + 1}: ${detail.hint.label}", box.x, maxOf(graphics.font.size, box.y - 4))
        }
    } finally { graphics.dispose() }
    val images = mutableListOf(StageImage("8. Details und Schrift prüfen", overview))
    if (details.isNotEmpty()) images += StageImage("8. Innenflächen und Detailmasken", drawDetailSheet(details))
    val counts = DetailHint.entries.joinToString(", ") { hint -> "${details.count { it.hint == hint }} ${hint.label}" }
    return ProcessingStage(images, if (details.isEmpty()) "Keine Schildkandidaten für die Detailprüfung." else
        "$counts. Masken: Weiß = hell, Cyan = dunkel, Gelb = gelb. STOP ist ein Vorlagenhinweis, keine OCR oder endgültige Schildklasse.")
}

/** Begrenzt nur die Zahl der angezeigten Kacheln; alle Kandidaten bleiben ausgewertet. */
private fun drawDetailSheet(details: List<DetailAnalysis>): BufferedImage {
    val shown = details.withIndex().sortedByDescending {
        val box = it.value.orientation.analysis.candidate
        box.width.toLong() * box.height
    }.take(24)
    val columns = minOf(4, shown.size)
    val rows = (shown.size + columns - 1) / columns
    val sheet = BufferedImage(columns * 240, rows * 138 + 24, BufferedImage.TYPE_INT_RGB)
    val g = sheet.createGraphics()
    try {
        g.color = Color(30, 30, 30); g.fillRect(0, 0, sheet.width, sheet.height)
        g.font = Font(Font.SANS_SERIF, Font.PLAIN, 12)
        shown.forEachIndexed { tileIndex, (index, detail) ->
            val x = tileIndex % columns * 240
            val y = tileIndex / columns * 138
            g.color = Color.WHITE
            g.drawString("${index + 1}: ${detail.hint.label}", x + 4, y + 15)
            g.drawImage(detail.sample, x + 10, y + 20, null)
            g.drawImage(detail.featureMask, x + 130, y + 20, null)
            val caption = if (detail.message.startsWith(detail.hint.label)) {
                "STOP: ${(detail.stopSimilarity * 100).toInt()} %"
            } else when {
                detail.message.contains("klein") -> "Zu klein für Details"
                else -> "Keine belastbare Innenfläche"
            }
            g.drawString(caption, x + 4, y + 132)
        }
        g.color = Color.WHITE
        g.drawString("Größte Ausschnitte | Masken (${shown.size}/${details.size})", 4, sheet.height - 6)
    } finally { g.dispose() }
    return sheet
}
