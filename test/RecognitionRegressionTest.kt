package detection

import display.loadImage
import java.io.File

/** Echte Grenzfälle und Gegenbeispiele aus der Bildsammlung. */
fun main() {
    fun signs(path: String): Set<SignType> {
        val image = loadImage(File("src/data/$path"))
        val (red, yellow) = createColorMasks(image)
        val minArea = minimumComponentArea(image.width, image.height)
        val candidates = findConnectedComponents(erode(dilate(red)), CandidateColor.RED, minArea) +
            findConnectedComponents(erode(dilate(yellow)), CandidateColor.YELLOW, minArea)
        return candidates.map { classifyCandidate(analyzeDetails(image, analyzeOrientation(analyzeShape(it)))).type }.toSet()
    }
    check(SignType.STOP in signs("bva_schilder/bilder/stop1.png"))
    check(SignType.GIVE_WAY in signs("mr/mr/vorfahrt_gewaehren.jpg"))
    check(SignType.PRIORITY in signs("Bilder Sakal  Rahmat/Bilder Sakal & Rahmat/Download.png"))
    check(SignType.PRIORITY !in signs("signs/false_07.jpg"))
    check(SignType.PRIORITY_ROAD !in signs("Verkehrsschilder/VorfahrtAchten1.jpg"))
    println("OK: kleines STOP, gedrehtes Dreieck und Kreuz erkannt; Warnschilder abgelehnt")
}
