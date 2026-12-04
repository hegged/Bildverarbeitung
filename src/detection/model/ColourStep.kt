package detection.model

import java.awt.Color
import java.awt.RenderingHints
import java.awt.image.BufferedImage




import kotlin.math.*

/** Erhält das Seitenverhältnis. Die Originalaufnahme bleibt für die Innenprüfung verfügbar. */
fun resized(src: BufferedImage, longest: Int): BufferedImage {
    val scale = min(1.0,longest.toDouble()/max(src.width,src.height))
    if (scale == 1.0) return src
    val out = BufferedImage(max(1,(src.width*scale).roundToInt()),max(1,(src.height*scale).roundToInt()),BufferedImage.TYPE_INT_RGB)
    val g=out.createGraphics()
    try { g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR); g.drawImage(src,0,0,out.width,out.height,null) } finally { g.dispose() }
    return out
}

/** Arbeitsraster für Farbregionen und die davon unabhängige Grauwert-Kantensuche. */
class Raster(val image:BufferedImage,val settings:Settings) {
    val w=image.width
    val h=image.height
    val gray=FloatArray(w*h)
    val red=BooleanArray(w*h)
    val yellow=BooleanArray(w*h)
    init {
        val hsv=FloatArray(3)
        val pixels=image.getRGB(0,0,w,h,null,0,w)
        for(i in pixels.indices){
            val p=pixels[i]; val r=p ushr 16 and 255; val g=p ushr 8 and 255; val b=p and 255
            gray[i]=.299f*r+.587f*g+.114f*b
            Color.RGBtoHSB(r,g,b,hsv)
            if(hsv[1]<settings.saturation || hsv[2]<settings.value) continue
            val hue=hsv[0]*360
            red[i]=hue>=settings.redLow || hue<=settings.redHigh
            yellow[i]=hue in settings.yellowLow..settings.yellowHigh
        }
    }
}
