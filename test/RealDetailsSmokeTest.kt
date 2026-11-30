package detection

import display.loadImage
import java.awt.image.BufferedImage
import java.io.File

fun main(args: Array<String>) {
    for (path in args) {
        val source = loadImage(File(path))
        val scale = minOf(1.0, 700.0 / maxOf(source.width, source.height))
        val image = BufferedImage((source.width * scale).toInt(), (source.height * scale).toInt(), BufferedImage.TYPE_INT_RGB)
        val graphics = image.createGraphics()
        graphics.drawImage(source, 0, 0, image.width, image.height, null)
        graphics.dispose()
        val stages = mutableListOf<ProcessingStage>()
        processStages(image) { stages += it }
        check(stages.size == 10)
        check(stages[7].images.size == 2)
        check("STOP" in stages[7].message)
        check(!stages[8].message.startsWith("TODO"))
        check(stages[9].message.startsWith("Ergebnis:"))
        println("${File(path).name}: ${stages[8].message} ${stages[9].message}")
        val expected = when (File(path).name) {
            "Stop1.jpg" -> "1 STOP"
            "VorfahrtAchten1.jpg" -> "1 Vorfahrt achten"
            "Vorfahrtsstraße1.jpg" -> "1 Vorfahrtsstraße"
            else -> null
        }
        if (expected != null) check(expected in stages[8].message)
        if (File(path).name == "stop1.png") {
            val red = createColorMasks(source).first
            val regions = findConnectedComponents(erode(dilate(red)), CandidateColor.RED)
            val sign = regions.firstOrNull { it.x in 455..470 && it.y in 140..155 }
            check(sign != null)
            val detail = analyzeDetails(source, analyzeOrientation(analyzeShape(sign)))
            println("Stop area: ${sign.area}, shape ${detail.orientation.analysis.shape}, hypotheses ${detail.orientation.hypotheses.size}, hint ${detail.hint}, score ${detail.stopSimilarity}, light ${detail.lightFraction}, dark ${detail.darkFraction}, ${detail.message}")
        }
    }
}
