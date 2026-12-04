package display

import detection.ProcessingStage
import detection.StageImage
import detection.model.*
import java.awt.BasicStroke
import java.awt.Color
import java.awt.RenderingHints
import java.awt.geom.Path2D
import java.awt.image.BufferedImage
import kotlin.math.*

/** Visualisiert die Daten des aktuellen Modelllaufs. Pose-Koordinaten beziehen sich auf das ausgerichtete Original. */
internal fun modelStages(
    original: BufferedImage, features: Features, search: Search, metric: Metric,
    publish: (ProcessingStage) -> Unit
) {
    val r = features.raster
    fun stage(name: String, image: BufferedImage, message: String) =
        publish(ProcessingStage(listOf(StageImage(name, image)), message))
    fun mask(bits: BooleanArray, w: Int, h: Int): BufferedImage {
        val image = BufferedImage(w, h, BufferedImage.TYPE_INT_RGB)
        image.setRGB(0, 0, w, h, IntArray(bits.size) { if (bits[it]) 0xfff8ec else 0x15242b }, 0, w)
        return image
    }
    fun masks(name: String, red: BooleanArray, yellow: BooleanArray, message: String) {
        publish(ProcessingStage(listOf(StageImage("$name · Rot", mask(red, r.w, r.h)),
            StageImage("$name · Gelb", mask(yellow, r.w, r.h))), message))
    }
    masks("HSV-Masken", r.red, r.yellow, "Helle Pixel erfüllen die HSV-Grenzen. Rot: ${r.red.count { it }} Pixel. Gelb: ${r.yellow.count { it }} Pixel.")
    if (r.settings.closing) masks("Closing", features.red, features.yellow, "Closing mit einem 3 × 3-Strukturelement schließt kleine Lücken in beiden Masken.")
    val families = features.seeds.distinctBy { (sign, box) -> (sign == Sign.PRIORITY_ROAD) to box }
    val regionsImage = copyPreview(r.image)
    val g = regionsImage.createGraphics()
    try {
        for ((sign, box) in families) {
            g.color = if (sign == Sign.PRIORITY_ROAD) Color.YELLOW else Color(255, 91, 91)
            g.drawRect(box.left, box.top, box.right - box.left, box.bottom - box.top)
        }
    } finally { g.dispose() }
    stage("Farbregionen", regionsImage, "${families.size} zusammenhängende Regionen mit 8-Nachbarschaft erreichen die Mindestfläche von ${ceil(r.settings.area*r.w*r.h).toInt()} Pixeln im Arbeitsbild. Die Formsuche kann weitere Stellen finden.")
    val levels = if (search == Search.PYRAMID) features.levels.reversed() else features.levels.take(1)
    for (level in levels) stage("Canny · ${level.w} × ${level.h}", mask(level.edges, level.w, level.h),
        "${level.edges.count { it }} Kantenpixel auf ${level.w} × ${level.h} Pixeln. ${metric.label} vergleicht die Modellkontur mit diesen Kanten.")
    val inspected = mutableListOf<Pose>()
    val accepted = candidates(original, features, search, metric, inspected::add)
    val hits = uniqueHits(accepted)
    val counts = Sign.entries.joinToString("\n") { sign ->
        "${sign.id}  ${sign.label}: ${inspected.count { it.sign == sign }} geprüft · ${accepted.count { it.pose.sign == sign }} innen bestätigt · ${hits.count { it.pose.sign == sign }} gemeldet"
    }
    val top = Sign.entries.flatMap { sign -> inspected.filter { it.sign == sign }.sortedByDescending { it.score }.take(3) }
    stage("Formkandidaten", overlay(r.image, original.width, top.map { it to it.sign.id.toString() }, Color.ORANGE),
        "Bis zu drei der am besten passenden geprüften Konturen je Typ sind eingezeichnet. Eine Kontur allein ist noch kein Treffer.\n$counts")
    // Im Original ausschneiden: Das kleine Zeichen im Hintergrund wäre im Arbeitsbild kaum lesbar.
    for ((index, hit) in hits.withIndex()) {
        val pose = hit.pose
        val margin = pose.width * .72
        val left = floor(pose.x - margin).toInt().coerceIn(0, original.width - 1)
        val topEdge = floor(pose.y - margin).toInt().coerceIn(0, original.height - 1)
        val right = ceil(pose.x + margin).toInt().coerceIn(left + 1, original.width)
        val bottom = ceil(pose.y + margin).toInt().coerceIn(topEdge + 1, original.height)
        val crop = original.getSubimage(left, topEdge, right - left, bottom - topEdge)
        val name = "Treffer ${index+1} (${pose.sign.id})"
        publish(ProcessingStage(listOf(StageImage("$name · Bildausschnitt", crop),
            StageImage("$name · Normzeichen", References.images.getValue(pose.sign))),
            "${pose.sign.label} · Mittelpunkt (${pose.x.roundToInt()}, ${pose.y.roundToInt()}), Modellbreite ${pose.width.roundToInt()} px im Original. " +
                "Konturwert %.2f. ${hit.reason}: %.2f.".format(pose.score, hit.detail)))
    }
    val rows = hits.mapIndexed { i, h ->
        "${i+1} · ${h.pose.sign.id} ${h.pose.sign.label}   |   Kontur %.2f   |   ${h.reason}: %.2f".format(h.pose.score, h.detail)
    }
    stage("Ergebnis", overlay(r.image, original.width, hits.mapIndexed { i, h -> h.pose to "${i+1} · ${h.pose.sign.id}" }, Color(72,255,190)),
        if (hits.isEmpty()) "Kein Zielzeichen bestätigt.\n$counts" else "${hits.size} Treffer nach Zusammenführen überlappender Konturen.\n" + rows.joinToString("\n"))
}

private fun copyPreview(source: BufferedImage): BufferedImage {
    val image = BufferedImage(source.width, source.height, BufferedImage.TYPE_INT_RGB)
    val g = image.createGraphics()
    try { g.drawImage(source, 0, 0, null) } finally { g.dispose() }
    return image
}

/** Zeichnet Modellgrenzen und die zugehörigen Kennungen in das Koordinatensystem der Vorschau. */
private fun overlay(source: BufferedImage, originalWidth: Int, poses: List<Pair<Pose,String>>, color: Color): BufferedImage {
    val image = copyPreview(source)
    val scale = image.width.toDouble() / originalWidth
    val g = image.createGraphics()
    try {
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
        g.stroke = BasicStroke(3f)
        g.font = g.font.deriveFont(java.awt.Font.BOLD, 17f)
        for ((p, label) in poses) {
            val a = Math.toRadians(p.angle.toDouble())
            val path = Path2D.Double()
            for ((i, v) in p.sign.vertices.withIndex()) {
                val x = scale * (p.x + p.width * (cos(a)*v.first - sin(a)*v.second))
                val y = scale * (p.y + p.width * (sin(a)*v.first + cos(a)*v.second))
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            path.closePath()
            g.color = color
            g.draw(path)
            val x = path.bounds.x.coerceIn(0, max(0, image.width - g.fontMetrics.stringWidth(label) - 6))
            val y = (path.bounds.y - 2).coerceIn(min(22, image.height), image.height)
            g.color = Color(14,32,41)
            g.fillRect(x, y - 20, g.fontMetrics.stringWidth(label) + 6, 21)
            g.color = color
            g.drawString(label, x + 3, y - 2)
        }
    } finally { g.dispose() }
    return image
}
