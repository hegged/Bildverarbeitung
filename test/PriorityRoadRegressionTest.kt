package detection

import display.loadImage
import java.io.File

/** Prüft reale Rauten und Gegenbeispiele an den gespeicherten Originalpixeln. */
fun main() {
    fun classified(path: String): List<ClassifiedCandidate> {
        val image = loadImage(File("src/data/$path"))
        val yellow = createYellowMask(image)
        val candidates = findConnectedComponents(
            erode(dilate(yellow)), CandidateColor.YELLOW,
            minimumComponentArea(image.width, image.height)
        )
        return candidates.map { candidate ->
            classifyCandidate(analyzeDetails(image, analyzeOrientation(analyzeShape(candidate))))
        }
    }

    // Diese beiden Schilder waren in Schritt 5 und 6 vorhanden, scheiterten aber
    // bisher an der zu hohen Gelb-Anteilsgrenze in Schritt 8.
    val road7 = classified("signs4/vfs_07.jpg")
    check(road7.any { it.type == SignType.PRIORITY_ROAD &&
        it.detail.orientation.analysis.candidate.x in 1200..1300 &&
        it.detail.orientation.analysis.candidate.y in 1400..1500 })
    val street2 = classified("Verkehrsschilder/Vorfahrtsstraße2.jpg")
    check(street2.any { it.type == SignType.PRIORITY_ROAD &&
        it.detail.orientation.analysis.candidate.x in 1600..1700 &&
        it.detail.orientation.analysis.candidate.y in 1250..1350 })

    // Diese kleinen oder angeschnittenen gelben Flächen sollen keinen Schildtyp bekommen.
    for (path in listOf("mr/mr/stop_8.jpg", "signs/false_08.jpg", "Verkehrsschilder/Stop1.jpg")) {
        check(classified(path).none { it.type == SignType.PRIORITY_ROAD }) { "Falsche Raute in $path" }
    }
    println("OK: zwei echte Vorfahrtsstraßen, drei Gegenbeispiele")
}
