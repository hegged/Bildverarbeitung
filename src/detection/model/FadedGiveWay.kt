package detection.model

import java.awt.Color
import java.awt.image.BufferedImage
import kotlin.math.*

/** Ergänzende Suche über die helle, nach unten schmaler werdende Innenfläche von Zeichen 205. */
internal fun fadedGiveWay(original: BufferedImage, features: Features, metric: Metric, onInspect: (Pose) -> Unit): List<Hit> {
    val r = features.raster
    val pixels = r.image.getRGB(0, 0, r.w, r.h, null, 0, r.w)
    val hsv = FloatArray(3)
    val neutral = BooleanArray(pixels.size) { i ->
        val rgb = pixels[i]
        Color.RGBtoHSB(rgb shr 16 and 255, rgb shr 8 and 255, rgb and 255, hsv)
        hsv[1] < .24 && hsv[2] > .43
    }
    val hits = mutableListOf<Hit>()
    val scale = original.width.toDouble() / r.w
    for (box in regions(neutral, r.w, r.h, r.settings.area)) {
        val width = box.right - box.left + 1
        val height = box.bottom - box.top + 1
        if (width < 10 || height.toDouble() / width !in .48..1.32 ||
            box.pixels.toDouble() / (width * height) !in .32.. .79) continue
        fun rowFraction(fraction: Double): Double {
            val row = box.top + ((height - 1) * fraction).roundToInt()
            return (box.left..box.right).count { neutral[row * r.w + it] }.toDouble() / width
        }
        if (rowFraction(.17) < .68 || rowFraction(.68) > .66) continue
        // Die sichtbare obere Kante bleibt auch bei Gras vor der unteren Spitze ein stabiler Anker.
        val center = (box.left + box.right) * .5
        for (enlargement in listOf(1.25, 1.38, 1.50)) {
            val outer = (width * enlargement).roundToInt()
            val top = box.top - outer * .10
            val y = (top + outer * Sign.GIVE_WAY.ratio * .5).roundToInt()
            val score = Outline(Sign.GIVE_WAY, outer, 0).fit(features.levels.first(), center.roundToInt(), y, metric, r.settings)
            if (score < 0) continue
            val pose = Pose(Sign.GIVE_WAY, center * scale, y * scale, outer * scale, 0, score)
            onInspect(pose)
            val support = fadedBorder(original, pose) ?: continue
            hits += Hit(pose, support, "Helle Dreiecksfläche · warmer Rand an drei Seiten")
        }
    }
    return hits
}

/** Prüft gepaarte Rand- und Innenpunkte auf Originalpixeln. Jede der drei Seiten muss Evidenz liefern. */
private fun fadedBorder(src: BufferedImage, p: Pose): Double? {
    val rim = FloatArray(3)
    val inside = FloatArray(3)
    fun sample(x: Double, y: Double, hsv: FloatArray): Boolean {
        val u = (p.x + x * p.width).roundToInt()
        val v = (p.y + (y - .5) * p.width * p.sign.ratio).roundToInt()
        if (u !in 0 until src.width || v !in 0 until src.height) return false
        val rgb = src.getRGB(u, v)
        Color.RGBtoHSB(rgb shr 16 and 255, rgb shr 8 and 255, rgb and 255, hsv)
        return true
    }
    val counts = IntArray(3)
    for (i in 0 until 12) {
        val x = -.32 + .64 * i / 11
        val y = .17 + .42 * i / 11
        for (side in counts.indices) {
            val direction = if (side == 1) -1 else 1
            val outerX = if (side == 0) x else direction * (.5 * (1 - y) - .035)
            val innerX = if (side == 0) x * .87 else outerX - direction * .11
            val outerY = if (side == 0) .055 else y
            val innerY = if (side == 0) .17 else y
            if (!sample(outerX, outerY, rim) || !sample(innerX, innerY, inside)) continue
            val hue = rim[0] * 360
            if ((hue <= 52 || hue >= 330) && rim[1] >= .16 && rim[2] >= .16 &&
                inside[1] <= .28 && inside[2] >= .43 && rim[1] - inside[1] >= .10 &&
                inside[2] >= rim[2] - .03) counts[side]++
        }
    }
    return if (counts.all { it >= 8 }) counts.sum() / 36.0 else null
}
