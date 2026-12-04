package display

import detection.model.*
import java.awt.*
import java.awt.image.BufferedImage
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import javax.swing.*
import javax.swing.border.EmptyBorder
import kotlin.math.*

private val navy=Color(23,40,52)
private val teal=Color(0,104,99)
private val paper=Color(244,247,247)
private val stages=arrayOf("Original","Farbregionen","Canny-Kanten","Ergebnis")

private data class Run(val img:BufferedImage,val f:Features,val hits:List<Hit>,val elapsed:Long)
private fun monochrome(f:Features,color:Boolean):BufferedImage{
    val r=f.raster; val img=BufferedImage(r.w,r.h,BufferedImage.TYPE_INT_RGB)
    val pixels=IntArray(r.w*r.h){when{color && f.red[it]->0xe55454; color && f.yellow[it]->0xf1c94c; !color && f.levels[0].edges[it]->0xe8f5f2;else->0x172834}}
    img.setRGB(0,0,r.w,r.h,pixels,0,r.w);return img
}

/** Desktopansicht. Ein Hintergrund-Worker verarbeitet ein unveränderliches Abbild der gewählten Einstellungen. */
class ProcessingWindow(private val inputDirectory: File, imageFiles: List<File>): JFrame("Schilderstudio"){
    private val photos=imageFiles.toMutableList()
    private val choose=JComboBox(photos.map{it.relativeTo(inputDirectory).invariantSeparatorsPath}.toTypedArray())
    private val search=JComboBox(Search.entries.toTypedArray())
    private val metric=JComboBox(Metric.entries.toTypedArray())
    private val defaults = Preferences()
    private val closing = JCheckBox("Closing (3 × 3)", defaults.cfg.closing)
    private val stage=JComboBox(stages)
    private val preview=ModelPreview()
    private val summary=JTextArea(4,36)
    private val status=JLabel("Bild auswählen und Analyse starten")
    private val go=JButton("Analyse starten")
    private val options=JButton("Einstellungen …")
    private val open=JButton("Bild öffnen …")
    private val stopDice=JSpinner(SpinnerNumberModel(defaults.cfg.stopDice,.01,1.0,.01))
    private val priorityDice=JSpinner(SpinnerNumberModel(defaults.cfg.priorityDice,.01,1.0,.01))
    private var run:Run?=null
    private var worker:SwingWorker<Run,Void>?=null
    private val finished=CountDownLatch(1)
    init {
        defaultCloseOperation=DISPOSE_ON_CLOSE;minimumSize=Dimension(850,580)
        val head=JPanel(BorderLayout()).apply{background=navy;border=EmptyBorder(15,22,15,22)}
        head.add(JLabel("Schilderstudio").apply{foreground=Color.WHITE;font=Font("Inter",Font.BOLD,26)},BorderLayout.WEST)
        head.add(JLabel("Verkehrszeichenerkennung").apply{foreground=Color(181,215,211)},BorderLayout.EAST)
        add(head,BorderLayout.NORTH)
        val sidebar=JPanel().apply{layout=BoxLayout(this,BoxLayout.Y_AXIS);background=paper;border=EmptyBorder(18,16,16,16);preferredSize=Dimension(246,420)}
        fun field(title:String,control:JComponent){
            sidebar.add(JLabel(title).apply{alignmentX=0f;foreground=navy;font=font.deriveFont(Font.BOLD)})
            sidebar.add(Box.createVerticalStrut(4));sidebar.add(control.apply{alignmentX=0f;maximumSize=Dimension(210,30)})
            sidebar.add(Box.createVerticalStrut(12))
        }
        search.selectedItem = defaults.search
        metric.selectedItem = defaults.metric
        closing.isOpaque = false
        field("Präsentationsbild",choose);field("Suchverfahren",search);field("Konturvergleich",metric);field("Farbmaske",closing)
        field("Dice · STOP",stopDice);field("Dice · Vorfahrt",priorityDice)
        sidebar.add(go.apply{background=teal;foreground=Color.WHITE;alignmentX=0f})
        sidebar.add(Box.createVerticalStrut(8));sidebar.add(open.apply{alignmentX=0f});sidebar.add(Box.createVerticalStrut(8));sidebar.add(options.apply{alignmentX=0f});add(sidebar,BorderLayout.WEST)
        val main=JPanel(BorderLayout(8,8)).apply{border=EmptyBorder(12,12,10,14);background=Color.WHITE}
        val row=JPanel(FlowLayout(FlowLayout.LEFT)).apply{isOpaque=false}
        val next=JButton("Weiter →");row.add(JLabel("Verarbeitungsschritt"));row.add(stage);row.add(next)
        main.add(row,BorderLayout.NORTH);main.add(preview,BorderLayout.CENTER)
        summary.isEditable=false;summary.lineWrap=true;summary.wrapStyleWord=true;summary.font=Font("Dialog",Font.PLAIN,14)
        main.add(JScrollPane(summary),BorderLayout.SOUTH);add(main)
        status.border=EmptyBorder(6,16,8,16);add(status,BorderLayout.SOUTH)
        stage.addActionListener{display()};next.addActionListener{stage.selectedIndex=(stage.selectedIndex+1)%stages.size}
        go.addActionListener{if(worker==null) analyze() else worker?.cancel(true)}
        choose.addActionListener{invalidateResult()}
        search.addActionListener{invalidateResult()};metric.addActionListener{invalidateResult()};closing.addActionListener{invalidateResult()}
        stopDice.addChangeListener{invalidateResult()};priorityDice.addChangeListener{invalidateResult()}
        open.addActionListener{val dialog=JFileChooser();if(dialog.showOpenDialog(this)==JFileChooser.APPROVE_OPTION){photos+=dialog.selectedFile;choose.addItem(dialog.selectedFile.name);choose.selectedIndex=photos.lastIndex;analyze()}}
        options.addActionListener{preferencesDialog()}
        pack();setSize(1100,720);setLocationRelativeTo(null)
    }
    private fun preferencesDialog(){
        val action=JOptionPane.showOptionDialog(this,"Welche Einstellungen möchtest du verwenden?","Versuchseinstellungen",JOptionPane.DEFAULT_OPTION,JOptionPane.PLAIN_MESSAGE,null,arrayOf("Speichern","Laden","Startwerte","Schließen"),"Schließen")
        try{
            if(action==0){Preferences(search.selectedItem as Search,metric.selectedItem as Metric,Settings(closing=closing.isSelected,stopDice=(stopDice.value as Number).toDouble(),priorityDice=(priorityDice.value as Number).toDouble())).save();status.text="Einstellungen gespeichert"}
            if(action==1 || action==2){val p=if(action==1) Preferences.load() else Preferences();search.selectedItem=p.search;metric.selectedItem=p.metric;stopDice.value=p.cfg.stopDice;priorityDice.value=p.cfg.priorityDice;closing.isSelected=p.cfg.closing;invalidateResult()}
        }catch(e:Exception){status.text="Einstellungen: "+e.message}
    }
    private fun invalidateResult(){run=null;preview.image=null;preview.hits=emptyList();preview.repaint();summary.text="";status.text="Bereit zur Analyse"}
    internal fun analyze(){
        if(worker!=null || choose.selectedIndex<0) return
        val file=photos[choose.selectedIndex];val mode=search.selectedItem as Search;val measure=metric.selectedItem as Metric
        val cfg=Settings(closing=closing.isSelected,stopDice=(stopDice.value as Number).toDouble(),priorityDice=(priorityDice.value as Number).toDouble())
        val controls=listOf(choose,open,options,search,metric,closing,stopDice,priorityDice)
        controls.forEach{it.isEnabled=false};go.text="Abbrechen";status.text="Analysiere ${file.name} …"
        worker=object:SwingWorker<Run,Void>(){
            override fun doInBackground(): Run {
                val start = System.nanoTime()
                val original = loadImage(file)
                val workingImage = resized(original, cfg.maxSide)
                val features = prepare(Raster(workingImage, cfg))
                val hits = detect(original, features, mode, measure)
                val elapsedMillis = (System.nanoTime() - start) / 1_000_000
                return Run(original, features, hits, elapsedMillis)
            }
            override fun done(){
                try{if(isCancelled){invalidateResult();status.text="Abgebrochen"}else{run=get();stage.selectedIndex=3;display();status.text="${file.name}   ·   ${run!!.elapsed} ms   ·   ${mode.label}"}}
                catch(e:Exception){invalidateResult();status.text="Fehler: "+(e.cause?.message ?: e.message)}
                finally{worker=null;controls.forEach{it.isEnabled=true};go.text="Analyse starten";finished.countDown()}
            }
        }.also{it.execute()}
    }
    private fun display(){
        val data=run ?: return
        preview.image=when(stage.selectedIndex){1->monochrome(data.f,true);2->monochrome(data.f,false);else->data.img}
        preview.hits=if(stage.selectedIndex==3) data.hits else emptyList();preview.repaint()
        summary.text=when(stage.selectedIndex){
            0->"Originalaufnahme nach EXIF-Ausrichtung."
            1->"Rot und Gelb markieren Farbregionen für die ergänzende Formsuche."
            2->"Canny-Kanten aus dem Graubild. An diesen Kanten werden die Modellkonturen geprüft."
            else->data.hits.joinToString("\n"){h->"${h.pose.sign.id}  ${h.pose.sign.label}   ·   ${h.reason}   ·   ${"%.2f".format(h.detail)}"}.ifEmpty{"Keines der vier Zielzeichen erfüllt alle Kriterien."}
        }
    }
    internal fun awaitTest()=finished.await(60,TimeUnit.SECONDS)
    internal fun verifyViews(){check(run!=null){status.text};for(i in stages.indices){stage.selectedIndex=i;check(preview.image!=null && summary.text.isNotBlank())}}
}
