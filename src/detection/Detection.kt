package detection

import java.awt.RenderingHints
import java.awt.image.BufferedImage
import java.util.concurrent.Executors

/** Ein Vorschaubild mit Titel für einen Verarbeitungsschritt. */
data class StageImage(val title: String, val image: BufferedImage)

/** Alle gleichzeitig angezeigten Bilder und die Erklärung einer Timeline-Phase. */
data class ProcessingStage(
    val images: List<StageImage>,
    val message: String
)

/** Führt alle zehn Schritte aus und sendet jede fertige Vorschau sofort an die Timeline. */
fun processStages(original: BufferedImage, onStage: (ProcessingStage) -> Unit) {
    // Rot und Gelb lassen sich unabhängig berechnen; zwei Threads verkürzen diese Phasen.
    val workers = Executors.newFixedThreadPool(2)
    try {
        fun <T> both(red: () -> T, yellow: () -> T): Pair<T, T> {
            val redTask = workers.submit<T> { red() }
            val yellowTask = workers.submit<T> { yellow() }
            try {
                return redTask.get() to yellowTask.get()
            } catch (exception: Exception) {
                redTask.cancel(true)
                yellowTask.cancel(true)
                throw exception
            }
        }

        // Gleiche Quellbilder werden für aufeinanderfolgende Platzhalter nicht erneut skaliert.
        var previousImage: BufferedImage? = null
        var previousThumbnail: BufferedImage? = null
        fun preview(image: BufferedImage): BufferedImage {
            if (image !== previousImage) {
                previousImage = image
                previousThumbnail = thumbnail(image)
            }
            return previousThumbnail!!
        }

        fun publish(message: String, vararg images: StageImage) {
            // Bei zwei Farbbildern entstehen beide Vorschauen parallel.
            val previews = if (images.size == 2) {
                val (red, yellow) = both(
                    { thumbnail(images[0].image) },
                    { thumbnail(images[1].image) }
                )
                listOf(images[0].copy(image = red), images[1].copy(image = yellow))
            } else {
                // Bei einem Bild liefert preview() die schon skalierte Fassung zurück,
                // falls mehrere Schritte dieselbe Bildinstanz als Vorschau verwenden.
                images.map { it.copy(image = preview(it.image)) }
            }
            onStage(ProcessingStage(previews, message))
        }

        publish("Originalbild. Die Farbfilterung beginnt mit Rot und Gelb gemeinsam.", StageImage("1. Original", original))

        val (redMask, yellowMask) = createColorMasks(original)
        publish(
            "HSV-Farbfilter: Rot ${RecognitionSettings.redHueHigh}–360°/0–${RecognitionSettings.redHueLow}°, " +
                "Gelb ${RecognitionSettings.yellowHueMin}–${RecognitionSettings.yellowHueMax}°. Weiß bedeutet Farb-Kandidat.",
            StageImage("2. Farbfilter · Rot", redMask),
            StageImage("2. Farbfilter · Gelb", yellowMask)
        )

        val (dilatedRed, dilatedYellow) = both(
            { dilate(redMask) },
            { dilate(yellowMask) }
        )
        publish(
            "Dilatation: Maximum im ${RecognitionSettings.morphologyRadius * 2 + 1}×" +
                "${RecognitionSettings.morphologyRadius * 2 + 1}-Feld; weiße Bereiche wachsen.",
            StageImage("3. Dilatation · Rot", dilatedRed),
            StageImage("3. Dilatation · Gelb", dilatedYellow)
        )

        val (cleanedRed, cleanedYellow) = both(
            { erode(dilatedRed) },
            { erode(dilatedYellow) }
        )
        publish(
            "Erosion nach Dilatation (Closing): kleine schwarze Lücken schließen sich.",
            StageImage("4. Closing · Rot", cleanedRed),
            StageImage("4. Closing · Gelb", cleanedYellow)
        )

        val minArea = minimumComponentArea(original.width, original.height)
        val (redCandidates, yellowCandidates) = both(
            { findConnectedComponents(cleanedRed, CandidateColor.RED, minArea) },
            { findConnectedComponents(cleanedYellow, CandidateColor.YELLOW, minArea) }
        )
        val (redPreview, yellowPreview) = both(
            { drawCandidateBoxes(original, redCandidates) },
            { drawCandidateBoxes(original, yellowCandidates) }
        )
        publish(
            "8er-Nachbarschaft, mindestens $minArea Pixel: ${redCandidates.size} rote und ${yellowCandidates.size} gelbe Bereiche.",
            StageImage("5. Bereiche · Rot", redPreview),
            StageImage("5. Bereiche · Gelb", yellowPreview)
        )

        val candidates = redCandidates + yellowCandidates
        val result = drawCandidateBoxes(original, candidates)
        val analyses = candidates.map(::analyzeShape)
        val shapeStage = checkContourAndShape(result, analyses)
        publish(shapeStage.message, *shapeStage.images.toTypedArray())

        val orientationStage = orientCandidates(original, analyses)
        publish(orientationStage.message, *orientationStage.images.toTypedArray())

        // Form, Objektorientierung und Innenmerkmale gehören jeweils zum selben Kandidaten.
        val details = analyses.map { analyzeDetails(original, analyzeOrientation(it)) }
        val detailStage = checkDetailsAndText(original, details)
        publish(detailStage.message, *detailStage.images.toTypedArray())

        // Nur Kandidaten mit einer vollständigen, widerspruchsfreien Regel bekommen ein Schildlabel.
        val classified = details.map(::classifyCandidate)
        val classificationStage = classifyCandidates(original, classified)
        publish(classificationStage.message, *classificationStage.images.toTypedArray())
        publish(
            "Ergebnis: ${classified.count { it.type != SignType.UNKNOWN }} von ${classified.size} Kandidaten einem Schildtyp zugeordnet. " +
                "Nur diese Zuordnungen sind markiert; unbestimmte Bereiche bleiben ohne Schildlabel.",
            StageImage("10. Ergebnis · erkannte Schilder", classificationStage.images.single().image)
        )
    } finally {
        workers.shutdownNow()
    }
}

/** Begrenzt nur die Anzeigegröße; die Algorithmen arbeiten zuvor mit den Originalpixeln. */
private fun thumbnail(image: BufferedImage): BufferedImage {
    val scale = minOf(1.0, minOf(1200.0 / image.width, 600.0 / image.height))
    val width = (image.width * scale).toInt().coerceAtLeast(1)
    val height = (image.height * scale).toInt().coerceAtLeast(1)
    val preview = BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB)
    val graphics = preview.createGraphics()
    try {
        graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR)
        graphics.drawImage(image, 0, 0, width, height, null)
    } finally {
        graphics.dispose()
    }
    return preview
}
