package detection.model

import kotlin.math.*

/** Schnittfläche durch Vereinigungsfläche der achsenparallelen Modellboxen. */
fun iou(a:Pose,b:Pose):Double{
    val h=a.width*a.sign.ratio;val k=b.width*b.sign.ratio
    val wOverlap=max(0.0,min(a.x+a.width/2,b.x+b.width/2)-max(a.x-a.width/2,b.x-b.width/2))
    val hOverlap=max(0.0,min(a.y+h/2,b.y+k/2)-max(a.y-h/2,b.y-k/2))
    val overlap=wOverlap*hOverlap
    return overlap/(a.width*h+b.width*k-overlap)
}

/** Entfernt mehrdeutige und mehrfach gemeldete Treffer derselben Auswertung. */
internal fun uniqueHits(accepted: List<Hit>): List<Hit> {
    val ranked=accepted.sortedByDescending{it.detail+it.pose.score}
    val kept=mutableListOf<Hit>()
    for(h in ranked){
        if(accepted.any{it.pose.sign!=h.pose.sign && iou(it.pose,h.pose)>.62}) continue
        if(kept.none{it.pose.sign==h.pose.sign && iou(it.pose,h.pose)>.32}) kept+=h
    }
    return kept
}
