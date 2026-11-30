package detection

import java.awt.Color
import java.awt.image.BufferedImage

/** Aufruf mit erwarteter Mindestfläche; erlaubt einen zweiten Lauf mit geänderter Datei. */
fun main(args: Array<String>) {
    val expected = args[0].toInt()
    val redExpected = args[1].toBooleanStrict()
    check(RecognitionSettings.minAreaPixels == expected)
    check(minimumComponentArea(100, 100) == expected)
    check(RecognitionSettings.redHueLow in 0.0..30.0)
    val image = BufferedImage(1, 1, BufferedImage.TYPE_INT_RGB)
    image.setRGB(0, 0, Color(255, 180, 180).rgb)
    val redFound = createColorMasks(image).first.getRGB(0, 0) and 0xffffff == 0xffffff
    check(redFound == redExpected)
    println("OK: Mindestfläche $expected Pixel, blasses Rot gefunden: $redFound")
}
