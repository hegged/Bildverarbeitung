package detection.model

import kotlin.math.*

/** Separabler Binomialfilter [1,4,6,4,1]/16 als diskrete Gauß-Glättung mit fortgesetztem Rand. */
fun blur(a:FloatArray,w:Int,h:Int):FloatArray{
    val k=intArrayOf(1,4,6,4,1); val tmp=FloatArray(a.size)
    for(y in 0 until h) for(x in 0 until w) for(d in -2..2) tmp[y*w+x]+=a[y*w+(x+d).coerceIn(0,w-1)]*k[d+2]/16
    return FloatArray(a.size){ i -> var s=0f; for(d in -2..2) s+=tmp[(i/w+d).coerceIn(0,h-1)*w+i%w]*k[d+2]; s/16 }
}

/** Canny: Glättung, Sobelgradient, richtungsabhängige Nichtmaximaunterdrückung und Hysterese mit 8 Nachbarn. */
fun canny(input:FloatArray,w:Int,h:Int,low:Float=35f,high:Float=82f):BooleanArray{
    val a=blur(input,w,h); val mag=FloatArray(a.size); val step=IntArray(a.size)
    for(y in 1 until h-1) for(x in 1 until w-1){
        val i=y*w+x
        val gx=a[i-w+1]+2*a[i+1]+a[i+w+1]-a[i-w-1]-2*a[i-1]-a[i+w-1]
        val gy=a[i+w-1]+2*a[i+w]+a[i+w+1]-a[i-w-1]-2*a[i-w]-a[i-w+1]
        mag[i]=sqrt(gx*gx+gy*gy)
        step[i]=when { abs(gy)<.4142*abs(gx)->1; abs(gx)<.4142*abs(gy)->w; gx*gy>=0->w+1; else->w-1 }
    }
    val weak=BooleanArray(a.size); val edge=BooleanArray(a.size); val q=IntArray(a.size); var tail=0; var head=0
    for(i in mag.indices){
        val s=step[i]; val m=mag[i]
        if(m<low || m<mag[i-s] || m<=mag[i+s]) continue
        weak[i]=true
        if(m>=high){edge[i]=true; q[tail++]=i}
    }
    while(head<tail){val i=q[head++]; for(dy in -1..1) for(dx in -1..1){
        val n=i+dy*w+dx
        if(weak[n] && !edge[n]){edge[n]=true;q[tail++]=n}
    }}
    return edge
}

/** Zwei Chamfer-Durchläufe approximieren die euklidische Entfernung zur nächsten Kante in Pixeln. */
fun distances(edges:BooleanArray,w:Int,h:Int):FloatArray{
    val d=FloatArray(edges.size){if(edges[it]) 0f else 1e5f}
    for(dir in intArrayOf(1,-1)){
        for(j in d.indices){val i=if(dir==1) j else d.lastIndex-j; val x=i%w; val y=i/w
            if(x-dir in 0 until w) d[i]=min(d[i],d[i-dir]+1)
            if(y-dir in 0 until h){
                val k=i-dir*w; d[i]=min(d[i],d[k]+1)
                if(x>0) d[i]=min(d[i],d[k-1]+1.4142f)
                if(x<w-1) d[i]=min(d[i],d[k+1]+1.4142f)
            }
        }
    }; return d
}
