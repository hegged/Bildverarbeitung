package verification

import detection.model.*
import display.loadImage

import java.io.File
import java.util.Locale
import kotlin.math.*

private data class Mark(val id:Int,val x:Double,val y:Double,val w:Double,val h:Double)
private fun overlap(a:Mark,b:Mark):Double {
    val dx=max(0.0,min(a.x+a.w/2,b.x+b.w/2)-max(a.x-a.w/2,b.x-b.w/2))
    val dy=max(0.0,min(a.y+a.h/2,b.y+b.h/2)-max(a.y-a.h/2,b.y-b.h/2))
    return dx*dy/(a.w*a.h+b.w*b.h-dx*dy)
}
private data class Counts(var tp:Int=0,var fp:Int=0,var fn:Int=0,var box:Int=0,var located:Int=0,var neg:Int=0,val ms:MutableList<Long> = mutableListOf())
/** Ordnet Vorhersagen je Bild, Klasse und Referenzbox höchstens einmal zu. IoU ≥ 0,30 toleriert grobe Handmarkierungen. */
fun report(input:File):String {
    val labels=File("docs/modellerkennung/reference.tsv").readLines().map{it.split('\t')}
    val index=labels.mapIndexed{i,p->p.first() to i}.toMap()
    val boxes=File("docs/modellerkennung/boxes.tsv").readLines().drop(1).filter{it.isNotBlank()}.map{it.split('\t').map(String::toInt)}.groupBy{it[0]-1}
    val dims=HashMap<String,Pair<Int,Int>>()
    val groups=linkedMapOf<String,Counts>()
    val lines=input.readLines().drop(1); require(lines.size==labels.size*4)
    for(line in lines){
        val s=line.split('\t');val idx=index.getValue(s[0]);val group=groups.getOrPut(s[1]+" / "+s[2]){Counts()}
        val (w,h)=dims.getOrPut(s[0]){loadImage(File("src/data",s[0])).let{it.width to it.height}}
        val truth=labels[idx][1].split(";").filter{it!="KEINE"}
        val result=s[4].split(";").filter{it!="KEINE"}
        val correct=Sign.entries.sumOf{type->min(truth.count{it==type.name},result.count{it==type.name})}
        group.tp+=correct;group.fp+=result.size-correct;group.fn+=truth.size-correct
        if(truth.isEmpty() && result.isNotEmpty()) group.neg++
        group.ms+=s[5].toLong()
        val actual=boxes[idx].orEmpty().map{Mark(it[1],it[2]*w/150.0,it[3]*h/115.0,it[4]*w/150.0,it[5]*h/115.0)}.toMutableList()
        group.located+=actual.size
        for(item in s.getOrElse(6){""}.split(';').filter{it.isNotBlank()}){
            val p=item.split(' ');val type=Sign.entries.single{it.id==p[0].toInt()};val width=p[3].toDouble()
            val found=Mark(type.id,p[1].toDouble(),p[2].toDouble(),width,width*type.ratio)
            val best=actual.filter{it.id==found.id}.maxByOrNull{overlap(it,found)}
            if(best!=null && overlap(best,found)>=.30){group.box++;actual.remove(best)}
        }
    }
    return buildString{
        appendLine("| Suche / Maß | Richtige Klasse¹ | Zusätzliche Meldungen¹ | Fehlend¹ | Boxentreffer² | Negativbilder mit Alarm | Median Suchzeit |")
        appendLine("|---|---:|---:|---:|---:|---:|---:|")
        for((name,g) in groups) appendLine("| $name | ${g.tp} | ${g.fp} | ${g.fn} | ${g.box}/${g.located} | ${g.neg} | ${g.ms.sorted()[g.ms.size/2]} ms |")
    }
}
