package detection.model

import kotlin.math.*

/** Modellkoordinaten relativ zur Breite. Der Ursprung liegt in der Mitte des umschließenden Rechtecks. */
enum class Sign(val id:Int,val label:String,val ratio:Double,val vertices:List<Pair<Double,Double>>) {
    GIVE_WAY(205,"Vorfahrt gewähren",.866,listOf(-.5 to -.433,.5 to -.433,0.0 to .433)),
    STOP(206,"Halt / STOP",1.0,(0..7).map { val a=Math.toRadians(22.5+45*it); .5*cos(a)/cos(Math.PI/8) to .5*sin(a)/cos(Math.PI/8) }),
    PRIORITY(301,"Vorfahrt",.866,listOf(0.0 to -.433,.5 to .433,-.5 to .433)),
    PRIORITY_ROAD(306,"Vorfahrtstraße",1.0,listOf(0.0 to -.5,.5 to 0.0,0.0 to .5,-.5 to 0.0))
}
enum class Search(val label:String){ GRID("Raster"), PYRAMID("Gaußpyramide"); override fun toString()=label }
enum class Metric(val label:String){ SUPPORT("Kantenabdeckung"), HAUSDORFF("Gerichteter Hausdorff"); override fun toString()=label }
data class Pose(val sign:Sign,val x:Double,val y:Double,val width:Double,val angle:Int,val score:Double)
data class Hit(val pose:Pose,val detail:Double,val reason:String)
data class Features(val raster:Raster,val red:BooleanArray,val yellow:BooleanArray,val seeds:List<Pair<Sign,Region>>,val levels:List<Level>)

/** Ein Koordinatensystem der Suche. [factor] rechnet Koordinaten zurück ins Arbeitsbild. */
class Level(val w:Int,val h:Int,val factor:Int,gray:FloatArray){
    val edges=canny(gray,w,h)
    val d=distances(edges,w,h)
}

private const val POINTS=8
/** Sieben bis acht innere Stützstellen je Seite meiden die gerundeten Modell-Ecken. */
internal class Outline(sign:Sign,val size:Int,val angle:Int){
    val sides=sign.vertices.size
    val dx=IntArray(sides*POINTS); val dy=IntArray(dx.size)
    init {
        val a=Math.toRadians(angle.toDouble()); val c=cos(a); val s=sin(a)
        for(i in dx.indices){
            val side=i/POINTS; val t=(i%POINTS+.5)/POINTS
            val p=sign.vertices[side]; val q=sign.vertices[(side+1)%sides]
            val x=(1-t)*p.first+t*q.first; val y=(1-t)*p.second+t*q.second
            dx[i]=(size*(c*x-s*y)).roundToInt(); dy[i]=(size*(s*x+c*y)).roundToInt()
        }
    }

    /** Ungültige Modellpunkte zählen als fehlende Kanten. Abdeckung prüft zusätzlich jede einzelne Seite. */
    fun fit(l:Level,x:Int,y:Int,m:Metric,cfg:Settings):Double{
        var worst=0.0; var count=0; var sideCount=0; var total=0.0
        val radius=max(1.2,size*cfg.near)
        for(i in dx.indices){
            val u=x+dx[i]; val v=y+dy[i]
            val dist=if(u in 0 until l.w && v in 0 until l.h) l.d[v*l.w+u].toDouble() else size.toDouble()
            worst=max(worst,dist)
            if(m==Metric.HAUSDORFF && worst>max(1.4,cfg.hausdorff*size)) return -1.0
            if(dist<=radius){count++;sideCount++}
            total+=min(dist/size,.5)
            if(i%POINTS==POINTS-1){if(m==Metric.SUPPORT && sideCount<3) return -1.0; sideCount=0}
        }
        val support=count.toDouble()/dx.size
        if(m==Metric.SUPPORT && support<cfg.coverage) return -1.0
        // Der Mittelabstand löst Gleichstände bei nahezu vollständiger Abdeckung auf.
        return if(m==Metric.HAUSDORFF) 1-worst/size else support-.25*total/dx.size
    }
}

/** Rastert Position, Maßstab und Drehwinkel. Die Pyramide verfeinert grobe Hypothesen im Originalraster. */
fun proposals(f:Features,search:Search,metric:Metric):List<Pose>{
    val cfg=f.raster.settings
    val best=HashMap<Long,Pose>()
    for(l in if(search==Search.GRID) f.levels.take(1) else f.levels.reversed()){
        check(!Thread.currentThread().isInterrupted){"Verarbeitung abgebrochen"}
        val cache=HashMap<Triple<Sign,Int,Int>,Outline>()
        fun test(sign:Sign,x:Int,y:Int,size:Int,angle:Int){
            if(size<7 || size>max(l.w,l.h)*1.25 || x !in 0 until l.w || y !in 0 until l.h) return
            val o=cache.getOrPut(Triple(sign,size,angle)){Outline(sign,size,angle)}
            val score=o.fit(l,x,y,metric,cfg)
            if(score<0) return
            val w=size*l.factor; val xx=x*l.factor; val yy=y*l.factor
            // Räumliche Zellen begrenzen ähnliche Hypothesen; Maßstabsbänder halten kleine Nachbarschilder getrennt.
            val cell=max(5,w/4); val band=(ln(w.toDouble())/ln(1.35)).toInt()
            val key=(sign.ordinal.toLong() shl 52) or (band.toLong() shl 40) or ((xx/cell).toLong() shl 20) or (yy/cell).toLong()
            val prev=best[key]
            if(prev==null || score>prev.score) best[key]=Pose(sign,xx.toDouble(),yy.toDouble(),w.toDouble(),angle,score)
        }
        if(l.factor==1){
            for((sign,b) in f.seeds){
                val w=b.right-b.left+1; val h=b.bottom-b.top+1
                if(w<6 || h<5 || w.toDouble()/h !in .43..2.3) continue
                for(scale in (if(sign==Sign.PRIORITY_ROAD) listOf(1.0,1.4,1.65,1.85,2.02) else listOf(.92,1.0,1.12,1.32))) for(angle in listOf(-10,0,10)){
                    val size=(max(w.toDouble(),h/sign.ratio)*scale).roundToInt()
                    test(sign,(b.left+b.right)/2,(b.top+b.bottom)/2,size,angle)
                }
            }
        }
        val inherited=if(search==Search.PYRAMID) best.values.sortedByDescending{it.score}.take(200).toList() else emptyList()
        var size=12
        val maxSize=if(search==Search.PYRAMID && l!=f.levels.last()) 52 else max(l.w,l.h)
        while(size<=maxSize){
            if(Thread.currentThread().isInterrupted) throw InterruptedException()
            val stride=max(3,(size*.17).roundToInt())
            for(sign in Sign.entries) for(angle in listOf(-10,0,10)){
                // Das vorberechnete Punktmuster wird für alle Rasterpositionen dieser Form wiederverwendet.
                val outline=cache.getOrPut(Triple(sign,size,angle)){Outline(sign,size,angle)}
                for(y in size/4 until l.h step stride) for(x in size/4 until l.w step stride){
                    if(outline.fit(l,x,y,metric,cfg)>=0) test(sign,x,y,size,angle)
                }
            }
            size=max(size+1,(size*1.35).roundToInt())
        }
        for(p in inherited){
            val base=(p.width/l.factor).roundToInt(); val step=max(1,base/14)
            for(dx in -1..1) for(dy in -1..1) for(scale in listOf(.91,1.0,1.09))
                test(p.sign,(p.x/l.factor).roundToInt()+dx*step,(p.y/l.factor).roundToInt()+dy*step,(base*scale).roundToInt(),p.angle)
        }
    }
    return best.values.sortedWith(compareByDescending<Pose>{it.score}.thenBy{it.y}.thenBy{it.x})
}
