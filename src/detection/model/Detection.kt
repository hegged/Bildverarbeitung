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
    // Gelbe Innenflächen bleiben auch bei verblasstem Außenrand ein verlässlicher Anker.
    // Nur an solchen Regionen wird die Form etwas toleranter geprüft; die Innenfarbe
    // und der helle Rand werden anschließend im Originalbild getrennt kontrolliert.
    val raster = features.raster
    val level = features.levels.first()
    for ((sign, box) in features.seeds) {
        if (sign != Sign.PRIORITY_ROAD) continue
        val w = box.right - box.left + 1
        val h = box.bottom - box.top + 1
        if (w < 7 || h < 7 || w.toDouble()/h !in .45..2.0 || box.pixels > raster.w*raster.h*.08) continue
        val cx = (box.left + box.right) / 2
        val cy = (box.top + box.bottom) / 2
        val checked = HashSet<List<Int>>()
        for (enlargement in listOf(1.7,1.8,2.0,2.3,2.7,3.1,3.5,4.0)) {
            val size = (maxOf(w,h) * enlargement).toInt()
            if (size < 12 || size > maxOf(raster.w,raster.h)*.75) continue
            for (dx in listOf(-.10,0.0,.10)) for (dy in listOf(-.10,0.0,.10)) {
                val x = cx + (size*dx).toInt()
                val y = cy + (size*dy).toInt()
                for (angle in listOf(-10,0,10)) {
                    if (!checked.add(listOf(x,y,size,angle))) continue
                    val score = Outline(sign,size,angle).fit(level,x,y,Metric.SUPPORT,raster.settings.copy(coverage=.50))
                    if (score < .80) continue
                    val native = Pose(sign,x*scale,y*scale,size*scale,angle,score)
                    onInspect(native)
                    inspect(original,native,raster.settings,allowFadedRoad=true)?.let(accepted::add)
                }
            }
        }
    }
    // Rote Flächen liefern einen zweiten Startpunkt, wenn die Rasterform knapp danebenliegt.
    for ((sign, box) in features.seeds) {
        if (sign != Sign.STOP) continue
        val w = box.right - box.left + 1
        val h = box.bottom - box.top + 1
        if (w < 10 || h < 10 || w.toDouble()/h !in .6..1.7 || box.pixels > raster.w*raster.h*.60) continue
        val cx = (box.left + box.right) / 2
        val cy = (box.top + box.bottom) / 2
        val checked = HashSet<List<Int>>()
        val outlines = HashMap<Pair<Int,Int>,Outline>()
        for (enlargement in listOf(.8,.9,1.0,1.1,1.2,1.3,1.4)) {
            val size = (maxOf(w,h) * enlargement).toInt()
            if (size < 14 || size > minOf(raster.w,raster.h)/2) continue
            for (dx in listOf(-.25,-.15,-.05,0.0,.05,.15,.25)) for (dy in listOf(-.25,-.15,-.05,0.0,.05,.15,.25)) {
                val x = cx + (size*dx).toInt()
                val y = cy + (size*dy).toInt()
                for (angle in listOf(-10,0,10)) {
                    if (!checked.add(listOf(x,y,size,angle))) continue
                    val outline = outlines.getOrPut(size to angle) { Outline(sign,size,angle) }
                    val score = outline.fit(level,x,y,Metric.SUPPORT,raster.settings.copy(coverage=.55))
                    if (score < .78) continue
                    val native = Pose(sign,x*scale,y*scale,size*scale,angle,score)
                    onInspect(native)
                    inspect(original,native,raster.settings)?.let(accepted::add)
                }
            }
        }
        // Bei scharfen, aber versetzten STOP-Konturen die Lage pixelweise nachführen.
        if (accepted.none { it.pose.sign == Sign.STOP &&
                kotlin.math.abs(it.pose.x/scale-cx) < w && kotlin.math.abs(it.pose.y/scale-cy) < h }) {
            val base = maxOf(w,h)
            val radius = maxOf(4,base/10)
            val step = maxOf(1,base/55)
            var best: Hit? = null
            for (size in (base*.75).toInt()..(base*1.25).toInt() step step) {
                if (size < 14 || size > maxOf(raster.w,raster.h)*1.25) continue
                val outline = outlines.getOrPut(size to 0) { Outline(sign,size,0) }
                for (y in cy-radius..cy+radius step step) for (x in cx-radius..cx+radius step step) {
                    val score = outline.fit(level,x,y,Metric.SUPPORT,raster.settings.copy(coverage=.55))
                    // Eine dichte rote Fläche mit STOP-Schrift darf eine unterbrochene Außenkante haben.
                    val denseRed = box.pixels.toDouble() / (w * h) >= .50 && size >= 35 &&
                        size <= (base * .85).toInt()
                    if (score < .78 && !denseRed) continue
                    val native = Pose(sign,x*scale,y*scale,size*scale,0,maxOf(score, .78))
                    inspect(original,native,raster.settings)?.let { hit ->
                        if (best == null || hit.detail+score > best!!.detail+best!!.pose.score) best = hit
                    }
                }
            }
            best?.let { accepted.add(it); onInspect(it.pose) }
        }
    }
    // Beim Vorfahrt-Dreieck die schwarze Innenform nahe einer roten Region nachführen.
    for ((sign, box) in features.seeds) {
        if (sign != Sign.PRIORITY) continue
        val w = box.right - box.left + 1
        val h = box.bottom - box.top + 1
        if (w < 7 || h < 6 || w.toDouble()/h !in .5..2.0 || box.pixels > raster.w*raster.h*.35) continue
        val cx = (box.left + box.right) / 2
        val cy = (box.top + box.bottom) / 2
        var best: Hit? = null
        val checked = HashSet<List<Int>>()
        val outlines = HashMap<Pair<Int,Int>,Outline>()
        for (enlargement in listOf(.7,.8,.9,1.0,1.1,1.25,1.4)) {
            val size = (maxOf(w,h)*enlargement).toInt()
            if (size < 12 || size > maxOf(raster.w,raster.h)*1.25) continue
            for (dx in listOf(-.16,-.08,0.0,.08,.16)) for (dy in listOf(-.16,-.08,0.0,.08,.16)) {
                val x = cx + (size*dx).toInt()
                val y = cy + (size*dy).toInt()
                for (angle in listOf(-10,0,10)) {
                    if (!checked.add(listOf(x,y,size,angle))) continue
                    val outline = outlines.getOrPut(size to angle) { Outline(sign,size,angle) }
                    val score = outline.fit(level,x,y,Metric.SUPPORT,raster.settings.copy(coverage=.55))
                    if (score < .78) continue
                    val native = Pose(sign,x*scale,y*scale,size*scale,angle,score)
                    inspect(original,native,raster.settings)?.let { hit ->
                        if (best == null || hit.detail+score > best!!.detail+best!!.pose.score) best = hit
                    }
                }
            }
        }
        best?.let { accepted.add(it); onInspect(it.pose) }
    }
    // Bei großen Dreiecken liegen die besten Pyramidenformen oft einige Pixel neben dem roten Rand.
    // Die rote Gesamtregion liefert Größe und Mitte; Form und Innenfläche bleiben Pflicht.
    for ((sign, box) in features.seeds) {
        if (sign != Sign.GIVE_WAY) continue
        val w = box.right - box.left + 1
        val h = box.bottom - box.top + 1
        if (w < 20 || h < 20 || w.toDouble() / h !in .70..1.45 ||
            box.pixels.toDouble() / (w * h) < .20 || box.pixels > raster.w * raster.h * .25) continue
        val cx = (box.left + box.right) / 2
        val cy = (box.top + box.bottom) / 2
        val outlines = HashMap<Int, Outline>()
        var best: Hit? = null
        for (enlargement in listOf(.95, 1.05, 1.15, 1.25, 1.35)) {
            val size = (maxOf(w, h) * enlargement).toInt()
            for (dx in listOf(-.08, 0.0, .08)) for (dy in listOf(-.08, 0.0, .08)) {
                val x = cx + (size * dx).toInt()
                val y = cy + (size * dy).toInt()
                val score = outlines.getOrPut(size) { Outline(sign, size, 0) }
                    .fit(level, x, y, Metric.SUPPORT, raster.settings.copy(coverage=.55))
                if (score < .78) continue
                val native = Pose(sign, x * scale, y * scale, size * scale, 0, score)
                inspect(original, native, raster.settings)?.let { hit ->
                    if (best == null || hit.detail + score > best!!.detail + best!!.pose.score) best = hit
                }
            }
        }
        best?.let { accepted.add(it); onInspect(it.pose) }
    }
    // Ein teilweise verdeckter roter Rand kann weit von der Formmitte liegen.
    // Nahe Formen werden daher kleinräumig verschoben und in der Größe geprüft.
    val giveWayShapes = poses.filter { it.sign == Sign.GIVE_WAY }
    for ((sign, box) in features.seeds) {
        if (sign != Sign.GIVE_WAY) continue
        val w = box.right - box.left + 1
        val h = box.bottom - box.top + 1
        if (w < 10 || h < 10 || w.toDouble() / h !in .5..2.0 || box.pixels < 60) continue
        val cx = (box.left + box.right) / 2.0
        val cy = (box.top + box.bottom) / 2.0
        if (accepted.any { it.pose.sign == sign &&
                abs(it.pose.x / scale - cx) < it.pose.width / scale * .6 + w &&
                abs(it.pose.y / scale - cy) < it.pose.width / scale * .6 + h }) continue
        var best: Hit? = null
        val outlines = HashMap<Int, Outline>()
        for (shape in giveWayShapes.asSequence().filter {
            abs(it.x - cx) < it.width * .6 + w && abs(it.y - cy) < it.width * .6 + h &&
                it.width.toDouble() / maxOf(w, h) in .65..5.5
        }.take(8)) {
            for (factor in listOf(1.0, 1.15, 1.30)) {
                val size = (shape.width * factor).toInt()
                if (size < 14 || size > maxOf(raster.w, raster.h) / 2) continue
                for (dx in listOf(-.10, 0.0, .10)) for (dy in listOf(-.10, 0.0, .10)) {
                    val x = (shape.x + shape.width * dx).toInt()
                    val y = (shape.y + shape.width * dy).toInt()
                    val score = outlines.getOrPut(size) { Outline(sign, size, 0) }
                        .fit(level, x, y, Metric.SUPPORT, raster.settings.copy(coverage=.55))
                    if (score < .78) continue
                    val native = Pose(sign, x * scale, y * scale, size * scale, 0, score)
                    inspect(original, native, raster.settings)?.let { hit ->
                        if (best == null || hit.detail + score > best!!.detail + best!!.pose.score) best = hit
                    }
                }
            }
        }
        best?.let { accepted.add(it); onInspect(it.pose) }
    }
    accepted += fadedGiveWay(original, features, metric, onInspect)
    return accepted
}

/** Liefert klassifizierte Treffer ohne Mehrfachmeldungen in den Koordinaten der Originalaufnahme. */
fun detect(original: BufferedImage, features: Features, search: Search, metric: Metric): List<Hit> =
    uniqueHits(candidates(original, features, search, metric))
