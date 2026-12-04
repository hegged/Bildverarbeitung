package verification

import detection.model.*
import display.loadImage
import java.io.File
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import kotlin.math.*

private val folder = File("docs/modellerkennung")
private val stopLimits = listOf(.43, .49, .55, .61, .67)
private val symbolLimits = listOf(.53, .59, .65, .71, .77)
private data class Trial(val size: Int, val close: Boolean, val search: Search, val metric: Metric, val stop: Double, val symbol: Double)
private val trials = buildList {
    for (size in listOf(360, 540, 720)) for (closing in listOf(false, true))
        for (search in Search.entries) for (metric in Metric.entries)
            for (stop in stopLimits) for (symbol in symbolLimits) add(Trial(size, closing, search, metric, stop, symbol))
    // Feinsuche um die stärkste Kombination des groben Gitters.
    for (size in listOf(640, 720, 840, 960))
        for (stop in listOf(.51,.53,.55,.57,.59))
            for (symbol in listOf(.74,.77,.80,.83,.86))
                add(Trial(size,false,Search.PYRAMID,Metric.HAUSDORFF,stop,symbol))
}.distinct()
private data class Count(var tp: Int = 0, var fp: Int = 0, var fn: Int = 0) {
    val f1 get() = 2.0 * tp / max(1, 2*tp + fp + fn)
    fun add(other: Count) { tp += other.tp; fp += other.fp; fn += other.fn }
}
private data class Box(val id: Int, val x: Double, val y: Double, val w: Double, val h: Double)
private fun overlap(a: Box, b: Box): Double {
    val w = max(0.0, min(a.x+a.w/2,b.x+b.w/2)-max(a.x-a.w/2,b.x-b.w/2))
    val h = max(0.0, min(a.y+a.h/2,b.y+b.h/2)-max(a.y-a.h/2,b.y-b.h/2))
    return w*h/(a.w*a.h+b.w*b.h-w*h)
}
private fun count(hits: List<Hit>, truth: List<Box>): Count {
    val left = truth.toMutableList()
    var match = 0
    for ((p) in hits) {
        val found = Box(p.sign.id,p.x,p.y,p.width,p.width*p.sign.ratio)
        val best = left.filter { it.id == found.id }.maxByOrNull { overlap(found,it) } ?: continue
        if (overlap(found,best) >= .30) { left.remove(best); match++ }
    }
    return Count(match,hits.size-match,truth.size-match)
}

/** Vergleicht jede Parameterkombination auf identischen Fotos. Eine lockere Detailgrenze erzeugt
 * einmal die Kandidaten, die strengeren Dice-Grenzen wirken anschließend vor der Dublettenprüfung. */
private fun measure(path: String, rawBoxes: List<List<Int>>): Array<Count> {
    val img = loadImage(File("src/data",path))
    val truth = rawBoxes.map { Box(it[1],it[2]*img.width/150.0,it[3]*img.height/115.0,it[4]*img.width/150.0,it[5]*img.height/115.0) }
    val scores = Array(trials.size) { Count() }
    // Die teuren Schritte je Suchvariante werden für alle Dice-Grenzen gemeinsam berechnet.
    for ((geometry, subset) in trials.withIndex().groupBy { it.value.size to it.value.close }) {
        val (size, closing) = geometry
        val cfg = Settings(maxSide=size,closing=closing,stopDice=stopLimits.first(),priorityDice=symbolLimits.first(),
            area=.00014,redLow=332f,redHigh=22f,yellowLow=30f,yellowHigh=67f,saturation=.30f,value=.18f)
        val features = prepare(Raster(resized(img,size),cfg))
        for ((method, variants) in subset.groupBy { it.value.search to it.value.metric }) {
            val pool = candidates(img,features,method.first,method.second)
            for ((index, trial) in variants) {
                val accepted = pool.filter { h -> when(h.pose.sign) {
                    Sign.STOP -> h.detail >= trial.stop
                    Sign.PRIORITY -> h.detail >= trial.symbol
                    else -> true
                } }
                scores[index] = count(uniqueHits(accepted),truth)
            }
        }
    }
    return scores
}

/** Gruppiert Bildserien für die Kontrollauswertung. Identische Dateien verbinden ihre Serien. */
private fun series(paths: List<String>): List<String> {
    val names = paths.map { p ->
        val dir = p.substringBefore('/',"Einzelbilder")
        if (dir.startsWith("signs")) "signs" else dir
    }
    val parent = names.distinct().associateWith { it }.toMutableMap()
    fun root(name: String): String = if (parent.getValue(name)==name) name else root(parent.getValue(name))
    val seen = mutableMapOf<String,String>()
    for ((i,p) in paths.withIndex()) {
        val sha = MessageDigest.getInstance("SHA-256").digest(File("src/data",p).readBytes()).contentToString()
        val before = seen.putIfAbsent(sha,names[i])
        if (before!=null) parent[root(names[i])] = root(before)
    }
    return names.map { root(it) }
}
private fun best(scores: Array<Count>): Int = trials.indices.maxWith(
    compareBy<Int>{ scores[it].f1 }.thenBy { -scores[it].fp }.thenBy { -trials[it].size }
)
private fun row(trial: Trial, score: Count) = listOf(trial.size,trial.close,trial.search,trial.metric,trial.stop,
    trial.symbol,score.tp,score.fp,score.fn,String.format(Locale.ROOT,"%.5f",score.f1)).joinToString("\t")

fun parameterSearch() {
    val paths = File(folder,"reference.tsv").readLines().map { it.substringBefore('\t') }
    val boxes = File(folder,"boxes.tsv").readLines().drop(1).filter { it.isNotBlank() }
        .map { it.split('\t').map(String::toInt) }.groupBy { it.first()-1 }
    check(paths.size==120 && boxes.values.sumOf { it.size }==101)
    val groups = series(paths)
    val sums = groups.distinct().associateWith { Array(trials.size) { Count() } }
    val pool = Executors.newFixedThreadPool(3)
    try {
        val jobs = paths.mapIndexed { i,p -> pool.submit(Callable { measure(p,boxes[i].orEmpty()) }) }
        jobs.forEachIndexed { i,job ->
            val result = job.get()
            val series = sums.getValue(groups[i])
            result.indices.forEach { series[it].add(result[it]) }
            if ((i+1)%10==0) println("Parametervergleich: ${i+1}/${paths.size}")
        }
    } finally { pool.shutdownNow() }
    val totals = Array(trials.size) { i -> Count().also { c -> sums.values.forEach { c.add(it[i]) } } }
    val header = "Bildkante\tClosing\tSuche\tKontur\tSTOP\t301\tTP\tFP\tFN\tF1"
    File(folder,"parameter.tsv").printWriter().use { out ->
        out.println(header)
        trials.indices.sortedByDescending { totals[it].f1 }.forEach { out.println(row(trials[it],totals[it])) }
    }
    File(folder,"serienkontrolle.tsv").printWriter().use { out ->
        out.println("Ausgelassene Serie\t"+header)
        for ((group,held) in sums) {
            val train = Array(trials.size) { i -> Count().also { c -> sums.filterKeys { it!=group }.values.forEach { c.add(it[i]) } } }
            val choice = best(train)
            out.println(group+"\t"+row(trials[choice],held[choice]))
        }
    }
    val winner = best(totals)
    println("Beste Einstellung: "+row(trials[winner],totals[winner]))
}

/** Vergleicht drei feste HSV-Fenster und drei relative Mindestflächen mit der besten Formsuche.
 * Jeder Wert ist ein Anteil beziehungsweise ein Winkel in Grad; die Formsuche läuft auch bei leerer Farbmaske. */
fun colorSearch() {
    val first = File(folder, "parameter.tsv").readLines().drop(1).map { it.split('\t') }
        .sortedWith(compareByDescending<List<String>> { it[9].toDouble() }.thenBy { it[7].toInt() }.thenBy { it[0].toInt() }).first()
    val search = Search.entries.single { it.label == first[2] }
    val metric = Metric.entries.single { it.label == first[3] }
    val base = Settings(maxSide = first[0].toInt(), closing = first[1].toBooleanStrict(),
        stopDice = first[4].toDouble(), priorityDice = first[5].toDouble(),
        redLow=332f,redHigh=22f,yellowLow=30f,yellowHigh=67f,saturation=.30f,value=.18f)
    val windows = listOf("Standard" to base,
        "Breit" to base.copy(redLow=326f,redHigh=30f,yellowLow=28f,yellowHigh=72f,saturation=.22f,value=.14f),
        "Eng" to base.copy(redLow=340f,redHigh=16f,yellowLow=34f,yellowHigh=62f,saturation=.39f,value=.22f))
    val settings = windows.flatMap { (name,cfg) -> listOf(.00007,.00014,.00028).map { name to cfg.copy(area=it) } }
    val boxes = File(folder,"boxes.tsv").readLines().drop(1).filter { it.isNotBlank() }
        .map { it.split('\t').map(String::toInt) }.groupBy { it.first()-1 }
    val paths = File(folder,"reference.tsv").readLines().map { it.substringBefore('\t') }
    val sums = Array(settings.size){Count()}
    val workers = Executors.newFixedThreadPool(3)
    try {
        val jobs = paths.mapIndexed { i,p -> workers.submit(Callable {
            val img = loadImage(File("src/data",p))
            val truth = boxes[i].orEmpty().map { Box(it[1],it[2]*img.width/150.0,it[3]*img.height/115.0,it[4]*img.width/150.0,it[5]*img.height/115.0) }
            val small = resized(img,base.maxSide)
            settings.map { (_,cfg) -> count(detect(img,prepare(Raster(small,cfg)),search,metric),truth) }
        }) }
        jobs.forEachIndexed { i,job ->
            job.get().forEachIndexed { j,score -> sums[j].add(score) }
            if ((i+1)%30==0) println("Farbvergleich: ${i+1}/120")
        }
    } finally { workers.shutdownNow() }
    // Bei identischem Ergebnis erhält der jeweils bisherige Farb- und Flächenwert Vorrang.
    val ranked = settings.indices.sortedWith(compareByDescending<Int>{sums[it].f1}
        .thenBy { sums[it].fp }.thenBy { settings[it].first!="Standard" }.thenBy { settings[it].second.area!=.00014 })
    File(folder,"farbvergleich.tsv").printWriter().use { out ->
        out.println("Fenster\tFlaeche\tRotAb\tRotBis\tGelbAb\tGelbBis\tSMin\tVMin\tTP\tFP\tFN\tF1")
        for (i in ranked) {
            val (name,cfg) = settings[i]; val c=sums[i]
            out.println(listOf(name,cfg.area,cfg.redLow,cfg.redHigh,cfg.yellowLow,cfg.yellowHigh,
                cfg.saturation,cfg.value,c.tp,c.fp,c.fn,String.format(Locale.ROOT,"%.5f",c.f1)).joinToString("\t"))
        }
    }
}
