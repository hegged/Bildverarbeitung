package detection

import java.awt.BasicStroke
import java.awt.Color
import java.awt.Font
import java.awt.image.BufferedImage

fun main() {
    val empty = BooleanArray(12 * 8)
    check(normalizeDetailMask(empty, 12, 8) == null)
    val glyph = BooleanArray(12 * 8)
    glyph[2 * 12 + 3] = true
    glyph[4 * 12 + 7] = true
    check(normalizeDetailMask(glyph, 12, 8)!!.any { it })

    fun detail(color: CandidateColor, shape: ShapeType, fill: Color, darkSymbol: Boolean): DetailAnalysis {
        val image = BufferedImage(120, 120, BufferedImage.TYPE_INT_RGB)
        val graphics = image.createGraphics()
        graphics.color = Color.GRAY
        graphics.fillRect(0, 0, 120, 120)
        graphics.color = fill
        graphics.fillRect(20, 20, 80, 80)
        if (darkSymbol) {
            graphics.color = Color.BLACK
            graphics.fillOval(49, 48, 23, 23)
        }
        graphics.dispose()
        val corners = listOf(PixelPoint(20, 20), PixelPoint(99, 20), PixelPoint(99, 99), PixelPoint(20, 99))
        val component = ConnectedComponent(color, 20, 20, 80, 80, 6400, corners)
        val orientation = analyzeOrientation(ShapeAnalysis(component, shape, corners))
        return analyzeDetails(image, orientation)
    }

    check(detail(CandidateColor.YELLOW, ShapeType.QUADRILATERAL, Color.YELLOW, false).hint == DetailHint.YELLOW_INTERIOR)
    check(detail(CandidateColor.RED, ShapeType.QUADRILATERAL, Color.WHITE, false).hint == DetailHint.LIGHT_INTERIOR)
    check(detail(CandidateColor.RED, ShapeType.QUADRILATERAL, Color.WHITE, true).hint == DetailHint.DARK_SYMBOL)

    val stop = BufferedImage(120, 120, BufferedImage.TYPE_INT_RGB)
    val graphics = stop.createGraphics()
    graphics.color = Color.DARK_GRAY
    graphics.fillRect(0, 0, 120, 120)
    val xs = intArrayOf(42, 78, 98, 98, 78, 42, 22, 22)
    val ys = intArrayOf(20, 20, 40, 78, 98, 98, 78, 40)
    graphics.color = Color.RED
    graphics.fillPolygon(xs, ys, 8)
    graphics.color = Color.WHITE
    graphics.stroke = BasicStroke(3f)
    graphics.drawPolygon(xs, ys, 8)
    graphics.font = Font(Font.SANS_SERIF, Font.BOLD, 22)
    graphics.drawString("STOP", 28, 67)
    graphics.dispose()
    val corners = xs.indices.map { PixelPoint(xs[it], ys[it]) }
    val component = ConnectedComponent(CandidateColor.RED, 22, 20, 77, 79, 4000, corners)
    val originalPixel = stop.getRGB(60, 60)
    val analysis = analyzeDetails(stop, analyzeOrientation(ShapeAnalysis(component, ShapeType.OCTAGON, corners)))
    println("Synthetic STOP: ${analysis.hint}, score ${analysis.stopSimilarity}")
    check(analysis.hint == DetailHint.STOP_LIKE)
    check(analysis.stopSimilarity >= 0.78)
    check(stop.getRGB(60, 60) == originalPixel)
    check(checkDetailsAndText(stop, emptyList()).images.size == 1)
    println("OK: normalized masks and interior hints")
}
