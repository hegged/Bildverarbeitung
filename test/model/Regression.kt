package verification

import detection.model.*
import display.loadImage

import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import javax.imageio.ImageIO

/** Erzeugt ein asymmetrisches JPEG mit eigenem APP1-Segment und kontrolliert Drehungen und Spiegelungen pixelgenau. */
fun checkExif(){
    val image=BufferedImage(13,9,BufferedImage.TYPE_INT_RGB)
    for(y in 0 until 9) for(x in 0 until 13) image.setRGB(x,y,(x*18 shl 16) or (y*26 shl 8) or 30)
    val raw=ByteArrayOutputStream().also{ImageIO.write(image,"jpg",it)}.toByteArray()
    val base=ImageIO.read(raw.inputStream())
    val tmp=File.createTempFile("studio-exif-",".jpg")
    try{
        for(o in 1..8){
            val buf=ByteBuffer.allocate(26).order(if(o%2==0) ByteOrder.LITTLE_ENDIAN else ByteOrder.BIG_ENDIAN)
            buf.putShort(if(o%2==0) 0x4949 else 0x4d4d).putShort(42).putInt(8).putShort(1)
            buf.putShort(274).putShort(3).putInt(1).putShort(o.toShort()).putShort(0).putInt(0)
            DataOutputStream(tmp.outputStream()).use{it.write(raw,0,2);it.writeShort(0xffe1);it.writeShort(34);it.writeBytes("Exif\u0000\u0000");it.write(buf.array());it.write(raw,2,raw.size-2)}
            val result=loadImage(tmp)
            check(result.width==if(o>=5) 9 else 13)
            for(y in 0 until result.height) for(x in 0 until result.width){
                val source=when(o){1->x to y;2->12-x to y;3->12-x to 8-y;4->x to 8-y;5->y to x;6->y to 8-x;7->12-y to 8-x;else->12-y to x}
                check(result.getRGB(x,y)==base.getRGB(source.first,source.second))
            }
        }
    }finally{tmp.delete()}
}

/** Führt die öffentliche Erkennung an einem realen Präsentationsbild und an einer Negativaufnahme aus. */
fun checkPhotos(){
    val cfg=Settings()
    for((file,expected) in listOf(File("src/data/Bild_A.png") to Sign.PRIORITY,File("src/data/bilder/ohne1.png") to null)){
        val img=loadImage(file);val f=prepare(Raster(resized(img,cfg.maxSide),cfg))
        val hits=detect(img,f,Search.PYRAMID,Metric.HAUSDORFF)
        if(expected==null) check(hits.isEmpty()){file.name}
        else check(hits.any{it.pose.sign==expected && it.pose.width>img.width*.74}){file.name}
    }
    // Beide Schilder müssen gleichzeitig an getrennten Stellen der Originalaufnahme gemeldet werden.
    val street = loadImage(File("src/data/Bild_B.JPG"))
    val features = prepare(Raster(resized(street, cfg.maxSide), cfg))
    val hits = detect(street, features, Search.PYRAMID, Metric.HAUSDORFF)
    check(hits.size == 2 && hits.any { it.pose.sign == Sign.PRIORITY && it.pose.x / street.width in .40.. .50 } &&
        hits.any { it.pose.sign == Sign.GIVE_WAY && it.pose.x / street.width in .59.. .66 && it.pose.y/street.height in .58.. .68 }) { hits }
    val tmp=File.createTempFile("studio-prefs-",".properties")
    try{val p=Preferences(cfg=Settings(closing=false,stopDice=.59));p.save(tmp);check(Preferences.load(tmp)==p)}finally{tmp.delete()}
}
