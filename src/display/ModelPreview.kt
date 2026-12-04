package display

import detection.model.Hit
import java.awt.*
import java.awt.image.BufferedImage
import javax.swing.*
import kotlin.math.*
import java.awt.geom.Path2D

/** Zeichnet die aktuelle Verarbeitungsstufe maßstabsgetreu, inklusive gedrehter Modellkonturen. */
class ModelPreview: JPanel(){
    var image:BufferedImage?=null
    var hits:List<Hit> = emptyList()
    init {background=Color(225,232,233); preferredSize=Dimension(620,450)}
    override fun paintComponent(g:Graphics){
        super.paintComponent(g);val img=image ?: return;val gg=g.create() as Graphics2D
        try{
            val scale=min((width-24.0)/img.width,(height-24.0)/img.height).coerceAtLeast(.001)
            gg.translate((width-img.width*scale)/2,(height-img.height*scale)/2)
            gg.scale(scale,scale);gg.setRenderingHint(RenderingHints.KEY_INTERPOLATION,RenderingHints.VALUE_INTERPOLATION_BILINEAR)
            gg.drawImage(img,0,0,null);gg.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON)
            gg.stroke=BasicStroke((3/scale).toFloat())
            for(hit in hits){
                val p=hit.pose; val shape=Path2D.Double(); val a=Math.toRadians(p.angle.toDouble())
                for((i,vertex) in p.sign.vertices.withIndex()){
                    val x=p.x+p.width*(cos(a)*vertex.first-sin(a)*vertex.second)
                    val y=p.y+p.width*(sin(a)*vertex.first+cos(a)*vertex.second)
                    if(i==0) shape.moveTo(x,y) else shape.lineTo(x,y)
                }
                shape.closePath();gg.color=Color(22,226,174);gg.draw(shape)
                gg.font=Font("Dialog",Font.BOLD,max(1,(14/scale).toInt()))
                gg.drawString(p.sign.id.toString(),p.x.toFloat(),p.y.toFloat())
            }
        }finally{gg.dispose()}
    }
}
