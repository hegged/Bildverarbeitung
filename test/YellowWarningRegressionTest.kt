package detection

import display.loadImage
import java.io.File

/** Die dunkle echte Raute und ein gelbes Warnschild mit Symbol unterscheiden. */
fun main() {
    fun types(path: String): Set<SignType> {
        val image = loadImage(File("src/data/$path"))
        val mask = erode(dilate(createYellowMask(image)))
        return findConnectedComponents(mask, CandidateColor.YELLOW, minimumComponentArea(image.width, image.height))
            .map { classifyCandidate(analyzeDetails(image, analyzeOrientation(analyzeShape(it)))).type }.toSet()
    }
    check(SignType.PRIORITY_ROAD in types("Bilder Sakal  Rahmat/Bilder Sakal & Rahmat/20180423_153226.jpg"))
    check(SignType.PRIORITY_ROAD !in types("Bilder Sakal  Rahmat/Bilder Sakal & Rahmat/images (4).jpg"))
    println("OK: dunkle Vorfahrtsstraße erkannt, gelbes Warnschild abgelehnt")
}
