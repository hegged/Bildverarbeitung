package verification

import detection.model.*
import display.loadImage


import java.io.File
import java.awt.image.BufferedImage

import kotlin.math.*
import kotlin.system.measureTimeMillis

/** Reproduzierbarer Vergleich: identisches Eingabebild und dieselben Farb- und Detailparameter in allen vier Varianten. */
fun evaluate(cfg:Settings){
    val truth=File("docs/modellerkennung/reference.tsv").readLines().associate{val s=it.split('\t');s[0] to s[1]}
    val files=photos(); check(files.size==truth.size)
    File("docs/modellerkennung/results.tsv").bufferedWriter().use { out ->
        out.appendLine("Bild\tSuche\tKontur\tSoll\tIst\tMillisekunden\tPositionen (x y Breite Winkel Detail)")
        for((index,file) in files.withIndex()){
            val path=file.relativeTo(File("src/data")).invariantSeparatorsPath
            val img=loadImage(file);val f=prepare(Raster(resized(img,cfg.maxSide),cfg))
            for(search in Search.entries) for(metric in Metric.entries){
                lateinit var hits:List<Hit>
                val ms=measureTimeMillis{hits=detect(img,f,search,metric)}
                val labels=hits.joinToString(";"){it.pose.sign.name}.ifEmpty{"KEINE"}
                val pos=hits.joinToString(";"){h->h.pose.run{"${sign.id} ${x.roundToInt()} ${y.roundToInt()} ${width.roundToInt()} ${angle} ${"%.3f".format(java.util.Locale.ROOT,h.detail)}"}}
                out.appendLine(listOf(path,search.name,metric.name,truth.getValue(path),labels,ms,pos).joinToString("\t"))
            }
            if(index%10==0) println("Auswertung ${index+1}/${files.size}")
        }
    }
}

/** Prüft Kernoperationen, das Zusammenwirken am amtlichen Muster und die Trennung von Hintergrund. */
fun checks(){
    check(dice(2,3,5)==.5 && dice(0,0,0)==0.0)
    val d=booleanArrayOf(true,false,false,true)
    check(regions(d,2,2,.5).single().pixels==2 && regions(d,2,2,.51).isEmpty())
    val slit=BooleanArray(81){it%9 in 2..6 && it/9 in 2..6 && it!=40}
    check(close(slit,9,9)[40])
    val edge=canny(FloatArray(400){if(it%20<10) 0f else 255f},20,20)
    check(edge.count{it} in 16..40 && edge.indices.filter{edge[it]}.all{it%20 in 8..11})
    val cfg=Settings()
    for(s in Sign.entries){
        val img=References.images.getValue(s)
        val p=Pose(s,img.width*.5,img.height*.5,img.width.toDouble(),0,1.0)
        check(inspect(img,p,cfg)!=null){"Normabbildung abgewiesen: ${s.name}"}
    }
    val blank=BufferedImage(128,96,BufferedImage.TYPE_INT_RGB)
    val f=prepare(Raster(blank,cfg))
    for(method in Search.entries) for(metric in Metric.entries) check(detect(blank,f,method,metric).isEmpty())
    check(photos().size==120)
    checkExif(); checkPhotos(); println("Kernprüfungen erfolgreich")
}

fun main(args:Array<String>){
    when(args.firstOrNull()){
        "--report" -> print(report(File(args.getOrElse(1){"docs/modellerkennung/results.tsv"})))
        "--tune" -> { parameterSearch(); colorSearch() }
        "--color-tune" -> colorSearch()
        "--test" -> checks()
        "--evaluate" -> evaluate(Settings())
        "--ui-test" -> uiCheck()
        null -> checks()
        else -> error("Unbekanntes Prüfargument: " + args[0])
    }
}
fun photos(root:File=File("src/data"))=root.walkTopDown().filter{it.isFile && it.extension.lowercase() in setOf("jpeg","jpg","png")}.sortedBy{it.invariantSeparatorsPath}.toList()
