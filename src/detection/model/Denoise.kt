package detection.model

import kotlin.math.*

/** Morphologisches Closing mit quadratischem 3×3-Element; außerhalb des Bildes liegt Hintergrund. */
fun close(mask:BooleanArray,w:Int,h:Int):BooleanArray {
    fun pass(a:BooleanArray,dilate:Boolean)=BooleanArray(a.size){ i ->
        val x=i%w; val y=i/w
        for(dy in -1..1) for(dx in -1..1){
            val u=x+dx; val v=y+dy
            val on=u in 0 until w && v in 0 until h && a[v*w+u]
            if(on==dilate) return@BooleanArray dilate
        }
        !dilate
    }
    return pass(pass(mask,true),false)
}
