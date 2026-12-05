package detection.model

import java.awt.Color
import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO
import kotlin.math.*

/** Geometrie und Farbzonen aus dem veröffentlichten Schildbild. Außenraum und dunkle äußere Kontur bleiben frei. */
class Pattern(val sign:Sign,val n:Int){
    val zone=IntArray(n*n)
    init {
        val ref=References.images.getValue(sign)
        val p=FloatArray(3)
        for(i in zone.indices){
            val u=(i%n+.5)/n; val v=(i/n+.5)/n
            val x=u-.5; val y=(v-.5)*sign.ratio
            // Sicherheitsabstand zur Außenkante, damit der weiße Bildhintergrund nicht als weißer Rand zählt.
            val inside=sign.vertices.indices.all{k ->
                val a=sign.vertices[k];val b=sign.vertices[(k+1)%sign.vertices.size]
                val cross=(b.first-a.first)*(y-a.second)-(b.second-a.second)*(x-a.first)
                val center=(b.first-a.first)*(-a.second)-(b.second-a.second)*(-a.first)
                cross*sign(center)>.018*hypot(b.first-a.first,b.second-a.second)
            }
            if(!inside) continue
            hsv(ref.getRGB((u*ref.width).toInt(),(v*ref.height).toInt()),p)
            zone[i]=when {
                p[1]>.32 && (p[0]<.10 || p[0]>.89)->RED
                p[1]>.32 && p[0] in .10f.. .2f->YELLOW
                p[2]<.42 && sign==Sign.PRIORITY && abs(x)<.31 && y>-.25 && y<.36->INK
                p[2]>.6 && p[1]<.35 -> if(sign==Sign.STOP && abs(y)<.23 && abs(x)<.45) INK else WHITE
                else -> 0
            }
        }
    }
    companion object { const val RED=1; const val WHITE=2; const val YELLOW=3; const val INK=4 }
}

object References {
    val images=Sign.entries.associateWith { s -> ImageIO.read(File("resources/zeichen",s.id.toString()+".jpg")) ?: error("Fehlende Normabbildung " + s.id) }
    private val cache=java.util.concurrent.ConcurrentHashMap<Pair<Sign,Int>,Pattern>()
    fun pattern(s:Sign,n:Int)=cache.computeIfAbsent(s to n){Pattern(s,n)}
}

private fun hsv(pixel:Int,p:FloatArray){Color.RGBtoHSB(pixel ushr 16 and 255,pixel ushr 8 and 255,pixel and 255,p)}

/** Dice misst die Flächenüberschneidung. Zwei leere Masken liefern hier keine positive Symbolevidenz. */
fun dice(intersection:Int,observed:Int,reference:Int)=if(reference==0 || observed==0) 0.0 else 2.0*intersection/(observed+reference)

/** Prüft den gesamten Modellbereich im Original. Helligkeitsschwellen richten sich nach dem lokalen 90%-Quantil.
 * Eine spätere Variante könnte pro Pixel eine eigene lokale Schwelle statt eines Werts pro Schild verwenden.
 */
fun inspect(src:BufferedImage,p:Pose,cfg:Settings,allowFadedRoad:Boolean=false):Hit?{
    if(p.sign==Sign.STOP && p.width<20) return null
    if(p.sign==Sign.PRIORITY && p.width<30) return null
    val n=p.width.roundToInt().coerceIn(8,32)
    val pat=References.pattern(p.sign,n)
    val a=Math.toRadians(p.angle.toDouble()); val c=cos(a); val s=sin(a)
    val values=FloatArray(n*n*3); val bins=IntArray(32); val col=FloatArray(3)
    var visible=0; var interior=0
    for(i in pat.zone.indices){
        if(pat.zone[i]==0) continue
        interior++
        val u=((i%n+.5)/n-.5)*p.width; val v=((i/n+.5)/n-.5)*p.width*p.sign.ratio
        val x=(p.x+c*u-s*v).roundToInt(); val y=(p.y+s*u+c*v).roundToInt()
        if(x !in 0 until src.width || y !in 0 until src.height){values[3*i+2]=-1f; continue}
        hsv(src.getRGB(x,y),col); col.copyInto(values,3*i); bins[(col[2]*31).toInt()]++; visible++
    }
    if(visible<interior*.74 || visible==0) return null
    var acc=0; val high=bins.indexOfFirst{acc+=it;acc>=.9*visible}/31.0
    var red=0; var nr=0; var bright=0; var nw=0; var yellow=0; var ny=0; var dark=0; var darkCore=0
    val sectorRed=IntArray(3); val sectorN=IntArray(3)
    var ringValue=0.0; var innerValue=0.0; var innerSat=0.0; var ringSat=0.0; var yellowSat=0.0; var rimYellow=0; var rimWarm=0; var yellowWarm=0; var redStrong=0; var ringYellow=0
    val ink=BooleanArray(n*n)
    for(i in pat.zone.indices){
        val z=pat.zone[i]; val h=values[i*3]*360; val sat=values[i*3+1]; val v=values[i*3+2]
        if(z==0 || v<0) continue
        val light=sat<.39 && v>=max(.14,.66*high)
        val black=v<=max(.10,.51*high)
        if(z==Pattern.RED){
            nr++; ringValue+=v; ringSat+=sat; if ((h<24 || h>333) && sat>.3) redStrong++; if (h in 28f..72f && sat>.24) ringYellow++
            val sector=if(i/n<n*.18) 0 else if(i%n<n/2) 1 else 2
            sectorN[sector]++
            if((h<43 || h>=326) && sat>=.12 && v>=.12){red++;sectorRed[sector]++}
        }
        if(z==Pattern.WHITE){nw++;innerValue+=v;innerSat+=sat;if(h in 28f..72f && sat>.24)rimYellow++;if((h<43 || h>=326) && sat>.22)rimWarm++;if(light)bright++;if(black)dark++}
        if(z==Pattern.YELLOW){ny++;yellowSat+=sat;if(black) darkCore++;if((h<43 || h>=326) && sat>.24)yellowWarm++;if(h in 28f..72f && sat>.24 && v>.13)yellow++}
        ink[i]=if(p.sign==Sign.STOP) light && abs((i/n+.5)/n-.5)<.24 && abs((i%n+.5)/n-.5)<.46 else black && z!=Pattern.RED
    }
    fun ratio(a:Int,b:Int)=a.toDouble()/max(1,b)
    val white=ratio(bright,nw)
    val detail=when(p.sign){
        Sign.GIVE_WAY -> {
            if(white<.78 || ratio(dark,nw)>.045 || ratio(red,nr)<.62 || ratio(redStrong,nr)<.18 || ringSat/max(1,nr)-innerSat/max(1,nw)<.14 || (ratio(redStrong,nr)<.33 && ringValue/max(1,nr)>innerValue/max(1,nw)-.07) || sectorN.indices.any{ratio(sectorRed[it],sectorN[it])<.43} ||
                innerValue/max(1,nw)<ringValue/max(1,nr)-.04) return null
            min(white,ratio(red,nr))
        }
        Sign.PRIORITY_ROAD -> {
            val strict = ratio(darkCore,ny)<=.045 && ratio(yellow,ny)>=.75 && white>=.70 &&
                ratio(rimYellow,nw)<=.23 && ratio(rimWarm,nw)<=.24 && yellowSat/max(1,ny)-innerSat/max(1,nw)>=.19
            val faded = allowFadedRoad && p.width>=40 && ratio(darkCore,ny)<=.12 && ratio(yellow,ny)>=.72 &&
                ratio(yellowWarm,ny)<=.20 && ratio(rimYellow,nw)<=.15 && ratio(rimWarm,nw)<=.15 &&
                innerSat/max(1,nw)<=.20 && yellowSat/max(1,ny)-innerSat/max(1,nw)>=.07
            val marked = allowFadedRoad && p.width>=60 && ratio(darkCore,ny)<=.30 && ratio(yellow,ny)>=.78 && white>=.75 && ratio(rimYellow,nw)<=.15 && yellowSat/max(1,ny)-innerSat/max(1,nw)>=.25
            if(!strict && !faded && !marked) return null
            if(strict) min(white,ratio(yellow,ny)) else ratio(yellow,ny)
        }
        else -> {
            if(p.sign==Sign.PRIORITY && (white<.52 || !((ratio(red,nr)>=.70 && ratio(rimWarm,nw)<=.25) || white>=.85))) return null
            if(p.sign==Sign.STOP && (ratio(red,nr)<.55 || ratio(redStrong,nr)<.35 || ratio(ringYellow,nr)>.20)) return null
            val observed=ink.count{it}; val ref=pat.zone.count{it==Pattern.INK}
            if(ref<3 || observed<3 || observed.toDouble()/ref !in .48..1.9) return null
            var best=0.0
            // Beschränkte Restverschiebung nach äußerer Registrierung; beide Masken besitzen dieselbe native Rastergröße.
            val step=max(1,n/15)
            val cells=pat.zone.indices.filter{pat.zone[it]==Pattern.INK}
            for(scale in listOf(.86,1.0,1.14)) for(deg in listOf(-7,0,7)) {
                val rad=Math.toRadians(deg.toDouble());val cs=cos(rad)*scale;val sn=sin(rad)*scale
                val adjusted=BooleanArray(n*n)
                for(i in cells){val x=i%n-(n-1)*.5;val y=i/n-(n-1)*.5
                    val u=(cs*x-sn*y+(n-1)*.5).roundToInt();val v=(sn*x+cs*y+(n-1)*.5).roundToInt()
                    if(u in 0 until n && v in 0 until n) adjusted[v*n+u]=true
                }
                val points=adjusted.indices.filter{adjusted[it]}; for(dx in -step..step) for(dy in -step..step){
                var mutual=0
                for(i in points){
                    val x=i%n+dx; val y=i/n+dy
                    if(x in 0 until n && y in 0 until n && ink[y*n+x]) mutual++
                }
                best=max(best,dice(mutual,observed,points.size))
                }
            }
            if(best<(if(p.sign==Sign.STOP) cfg.stopDice else cfg.priorityDice)) return null
            best
        }
    }
    val reason=when(p.sign){Sign.STOP->"STOP-Schrift · Dice";Sign.PRIORITY->"Pfeilsymbol · Dice";Sign.GIVE_WAY->"Rot-oranger Rand und helle freie Mitte";Sign.PRIORITY_ROAD->"Gelbe Mitte und heller Rand"}
    return Hit(p,detail,reason)
}
