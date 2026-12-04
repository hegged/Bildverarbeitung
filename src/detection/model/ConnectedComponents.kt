package detection.model

import kotlin.math.*

data class Region(val left:Int,val top:Int,val right:Int,val bottom:Int,val pixels:Int)

/** Flutet jede 8-zusammenhängende Komponente genau einmal. Die Flächengrenze zählt gesetzte Maskenpixel. */
fun regions(mask:BooleanArray,w:Int,h:Int,area:Double):List<Region>{
    val seen=BooleanArray(mask.size); val q=IntArray(mask.size); val result=mutableListOf<Region>()
    for(i in mask.indices){
        if(!mask[i] || seen[i]) continue
        var head=0; var tail=1; q[0]=i; seen[i]=true
        var l=w; var r=0; var t=h; var b=0
        while(head<tail){
            val p=q[head++]; val x=p%w; val y=p/w
            l=min(l,x); r=max(r,x); t=min(t,y); b=max(b,y)
            for(v in max(0,y-1)..min(h-1,y+1)) for(u in max(0,x-1)..min(w-1,x+1)){
                val n=v*w+u
                if(mask[n] && !seen[n]){seen[n]=true; q[tail++]=n}
            }
        }
        if(tail>=area*w*h) result+=Region(l,t,r,b,tail)
    }
    return result
}
