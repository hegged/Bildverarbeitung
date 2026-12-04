package detection.model

import java.awt.image.BufferedImage
import kotlin.math.abs
import kotlin.math.min

/** Bereitet die Farbvorschläge und die davon unabhängige Kantenpyramide für dieselbe Aufnahme vor. */
fun prepare(raster: Raster): Features {
    fun cleaned(mask: BooleanArray) =
        if (raster.settings.closing) close(mask, raster.w, raster.h) else mask

    val red = cleaned(raster.red)
    val yellow = cleaned(raster.yellow)
    val seeds = mutableListOf<Pair<Sign, Region>>()
    fun suggest(mask: BooleanArray, vararg signs: Sign) {
        for (region in regions(mask, raster.w, raster.h, raster.settings.area))
            for (sign in signs) seeds.add(sign to region)
    }
    suggest(red, Sign.STOP, Sign.PRIORITY, Sign.GIVE_WAY)
    suggest(yellow, Sign.PRIORITY_ROAD)
    return Features(raster, red, yellow, seeds, pyramid(raster))
}

private fun pyramid(raster: Raster): List<Level> {
    var width = raster.w
    var height = raster.h
    var gray = raster.gray
    val levels = mutableListOf(Level(width, height, 1, gray))

    while (min(width, height) >= 100 && levels.size < 3) {
        val smooth = blur(gray, width, height)
        val oldWidth = width
        width = (width + 1) / 2
        height = (height + 1) / 2
        // Vor dem Halbieren glätten. Bei ungeraden Seiten bleibt der letzte Abtastpunkt erhalten.
        gray = FloatArray(width * height) { (smooth[(it / width * 2) * oldWidth + it % width * 2]) }
        levels.add(Level(width, height, levels.last().factor * 2, gray))
    }
    return levels
}

private fun isNearRegion(pose: Pose, box: Region): Boolean {
    val width = box.right - box.left + 1
    val centerX = (box.left + box.right) * .5
    val centerY = (box.top + box.bottom) * .5
    return abs(pose.x - centerX) < width * .28 &&
        abs(pose.y - centerY) < width * .28 && pose.width / width in .72..2.12
}

/** Prüft die Innenfläche jeder ausgewählten Form auf den EXIF-korrigierten Originalpixeln. */
internal fun candidates(original: BufferedImage, features: Features, search: Search, metric: Metric, onInspect: (Pose) -> Unit = {}): List<Hit> {
    val scale = original.width.toDouble() / features.raster.w
    val poses = proposals(features, search, metric)
    val accepted = mutableListOf<Hit>()
    for (sign in Sign.entries) {
        val shapes = poses.filter { it.sign == sign }
        val nearColor = features.seeds.asSequence().filter { it.first == sign }.flatMap { (_, box) ->
            shapes.asSequence().filter { isNearRegion(it, box) }.take(16)
        }
        // Zusätzlich bis zu 90 unabhängige Formvorschläge prüfen, auch wenn die HSV-Maske leer ist.
        for (pose in (nearColor + shapes.asSequence().take(90)).distinct()) {
            val native = pose.copy(x = pose.x * scale, y = pose.y * scale, width = pose.width * scale)
            onInspect(native)
            inspect(original, native, features.raster.settings)?.let(accepted::add)
        }
    }
    accepted += fadedGiveWay(original, features, metric, onInspect)
    return accepted
}

/** Liefert klassifizierte Treffer ohne Mehrfachmeldungen in den Koordinaten der Originalaufnahme. */
fun detect(original: BufferedImage, features: Features, search: Search, metric: Metric): List<Hit> =
    uniqueHits(candidates(original, features, search, metric))
