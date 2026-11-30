package detection

import java.awt.Color
import java.awt.image.BufferedImage

/** Die HSV-Grenzen einer Farbe. Rot nutzt den Übergang von 360° zu 0°. */
private data class MaskCriteria(
    val minimumHue: Double,
    val maximumHue: Double,
    val minimumSaturation: Double,
    val minimumValue: Double,
    val wrapsHue: Boolean
) {
    fun matches(hue: Double, saturation: Double, value: Double): Boolean {
        val matchesHue = if (wrapsHue) {
            hue <= minimumHue || hue >= maximumHue
        } else {
            hue in minimumHue..maximumHue
        }
        return matchesHue && saturation >= minimumSaturation && value >= minimumValue
    }
}

/** Einzelne Rotmaske; Parameter erlauben weiterhin gezielte Experimente im Code. */
fun createRedMask(
    originalImage: BufferedImage,
    minimumHue: Double = RecognitionSettings.redHueLow,
    maximumHue: Double = RecognitionSettings.redHueHigh,
    minimumSaturation: Double = RecognitionSettings.redMinSaturation,
    minimumValue: Double = RecognitionSettings.redMinBrightness
): BufferedImage = createMasks(
    originalImage,
    listOf(MaskCriteria(minimumHue, maximumHue, minimumSaturation, minimumValue, wrapsHue = true))
).single()

/** Einzelne Gelbmaske mit denselben Standardwerten wie die Hauptpipeline. */
fun createYellowMask(
    originalImage: BufferedImage,
    minimumHue: Double = RecognitionSettings.yellowHueMin,
    maximumHue: Double = RecognitionSettings.yellowHueMax,
    minimumSaturation: Double = RecognitionSettings.yellowMinSaturation,
    minimumValue: Double = RecognitionSettings.yellowMinBrightness
): BufferedImage = createMasks(
    originalImage,
    listOf(MaskCriteria(minimumHue, maximumHue, minimumSaturation, minimumValue, wrapsHue = false))
).single()

/** Erzeugt beide Masken in einem Bilddurchlauf; Weiß bedeutet möglicher Farbtreffer. */
fun createColorMasks(originalImage: BufferedImage): Pair<BufferedImage, BufferedImage> {
    val masks = createMasks(
        originalImage,
        listOf(
            MaskCriteria(RecognitionSettings.redHueLow, RecognitionSettings.redHueHigh,
                RecognitionSettings.redMinSaturation, RecognitionSettings.redMinBrightness, wrapsHue = true),
            MaskCriteria(RecognitionSettings.yellowHueMin, RecognitionSettings.yellowHueMax,
                RecognitionSettings.yellowMinSaturation, RecognitionSettings.yellowMinBrightness, wrapsHue = false)
        )
    )
    return masks[0] to masks[1]
}

/** Transparente Pixel bleiben schwarz; RGB wird nur einmal nach HSV umgerechnet. */
private fun createMasks(originalImage: BufferedImage, criteria: List<MaskCriteria>): List<BufferedImage> {
    val masks = criteria.map {
        BufferedImage(originalImage.width, originalImage.height, BufferedImage.TYPE_BYTE_BINARY)
    }
    val hsv = FloatArray(3)

    for (y in 0 until originalImage.height) {
        for (x in 0 until originalImage.width) {
            val argb = originalImage.getRGB(x, y)
            if (argb ushr 24 == 0) continue

            Color.RGBtoHSB(argb ushr 16 and 0xff, argb ushr 8 and 0xff, argb and 0xff, hsv)
            val hue = (hsv[0] * 360.0f).toDouble()
            criteria.forEachIndexed { index, filter ->
                if (filter.matches(hue, hsv[1].toDouble(), hsv[2].toDouble())) {
                    masks[index].setRGB(x, y, Color.WHITE.rgb)
                }
            }
        }
    }
    return masks
}
