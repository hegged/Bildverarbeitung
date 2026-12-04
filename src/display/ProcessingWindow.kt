package display

import detection.ProcessingStage
import detection.StageImage
import detection.model.*
import java.awt.*
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import javax.swing.*
import javax.swing.border.EmptyBorder

/** Verbindet Bildauswahl, Modellanalyse und die schrittweise aktualisierte Zeitleiste auf dem Swing-Thread. */
class ProcessingWindow(private val inputDirectory: File, imageFiles: List<File>) : JFrame("Schilderstudio") {
    private val headingColor = Color(23, 55, 62)
    private val photos = PhotoGallery(inputDirectory, imageFiles)
    private val title = JLabel("Bild auswählen")
    private val status = JLabel("Bereit")
    private val summary = JTextArea(4, 56).apply {
        isEditable = false
        lineWrap = true
        wrapStyleWord = true
        border = EmptyBorder(6, 8, 6, 8)
    }
    private val timeline = TimelinePanel { _, stage -> summary.text = stage.message; summary.caretPosition = 0 }
    private var prefs = Preferences()
    private var worker: SwingWorker<Long, ProcessingStage>? = null
    private var lastError: String? = null
    private var finished = CountDownLatch(1)
    private val cancel = JButton("Abbrechen").apply { isEnabled = false }

    init {
        defaultCloseOperation = DISPOSE_ON_CLOSE
        minimumSize = Dimension(820, 600)
        val gallery = JPanel(BorderLayout(0, 6)).apply {
            border = EmptyBorder(12, 8, 8, 4)
            add(JLabel("Bilder (${imageFiles.size})").also { label ->
                photos.model.addListDataListener(object : javax.swing.event.ListDataListener {
                    override fun intervalAdded(e: javax.swing.event.ListDataEvent) { label.text = "Bilder (${photos.model.size})" }
                    override fun intervalRemoved(e: javax.swing.event.ListDataEvent) = intervalAdded(e)
                    override fun contentsChanged(e: javax.swing.event.ListDataEvent) = intervalAdded(e)
                })
            }, BorderLayout.NORTH)
            add(JScrollPane(photos))
            add(JButton("Bild öffnen …").apply { addActionListener {
                val dialog = JFileChooser(inputDirectory)
                if (dialog.showOpenDialog(this@ProcessingWindow) == JFileChooser.APPROVE_OPTION) photos.addFile(dialog.selectedFile)
            } }, BorderLayout.SOUTH)
        }
        val toolbar = JPanel(FlowLayout(FlowLayout.RIGHT)).apply {
            add(JButton("Einstellungen …").apply { addActionListener { settingsDialog() } })
            add(JButton("Neu auswerten").apply { addActionListener { analyze() } })
            add(cancel)
        }
        title.font = title.font.deriveFont(Font.BOLD, 20f)
        title.foreground = Color.WHITE
        toolbar.isOpaque = false
        val detail = JPanel(BorderLayout(0, 5)).apply {
            border = EmptyBorder(10, 8, 8, 12)
            add(JPanel(BorderLayout()).apply {
                background = headingColor
                border = EmptyBorder(4, 12, 4, 6)
                add(title); add(toolbar, BorderLayout.EAST)
            }, BorderLayout.NORTH)
            add(timeline)
            add(JScrollPane(summary).apply { border = BorderFactory.createTitledBorder("Auswertung des gewählten Schritts") }, BorderLayout.SOUTH)
        }
        add(JSplitPane(JSplitPane.HORIZONTAL_SPLIT, gallery, detail).apply { dividerLocation = 224 })
        add(status.apply { border = EmptyBorder(3, 12, 6, 8) }, BorderLayout.SOUTH)
        photos.addListSelectionListener { if (!it.valueIsAdjusting) analyze() }
        cancel.addActionListener { worker?.cancel(true) }
        setSize(1220, 820)
        setLocationRelativeTo(null)
        if (imageFiles.isNotEmpty()) photos.selectedIndex = 0
    }

    /** Zeigt den gespeicherten oder neu gewählten Parametersatz und wertet das Bild nach Übernahme erneut aus. */
    private fun settingsDialog() {
        val search = JComboBox(Search.entries.toTypedArray())
        val metric = JComboBox(Metric.entries.toTypedArray())
        val closing = JCheckBox("3 × 3")
        fun dice() = JSpinner(SpinnerNumberModel(.5, .01, 1.0, .01))
        val stop = dice()
        val priority = dice()
        fun populate(p: Preferences) {
            search.selectedItem = p.search
            metric.selectedItem = p.metric
            closing.isSelected = p.cfg.closing
            stop.value = p.cfg.stopDice
            priority.value = p.cfg.priorityDice
        }
        populate(prefs)
        val panel = JPanel(GridLayout(0, 2, 8, 6))
        for ((label, field) in listOf("Suchverfahren" to search, "Konturvergleich" to metric, "Closing" to closing,
            "Dice · STOP" to stop, "Dice · Vorfahrt" to priority)) { panel.add(JLabel(label)); panel.add(field) }
        panel.add(JButton("Laden").apply { addActionListener {
            runCatching { populate(Preferences.load()) }.onFailure { JOptionPane.showMessageDialog(panel, it.message) }
        } })
        panel.add(JButton("Startwerte").apply { addActionListener { populate(Preferences()) } })
        val result = JOptionPane.showOptionDialog(this, panel, "Erkennung einstellen", JOptionPane.DEFAULT_OPTION,
            JOptionPane.PLAIN_MESSAGE, null, arrayOf("Übernehmen", "Speichern und übernehmen", "Abbrechen"), "Übernehmen")
        if (result !in 0..1) return
        prefs = Preferences(search.selectedItem as Search, metric.selectedItem as Metric,
            prefs.cfg.copy(closing = closing.isSelected, stopDice = (stop.value as Number).toDouble(), priorityDice = (priority.value as Number).toDouble()))
        if (result == 1) runCatching { prefs.save() }.onFailure { JOptionPane.showMessageDialog(this, it.message) }
        analyze()
    }

    /** Publiziert das Original sofort nach dem Laden. Nur der Worker des ausgewählten Bildes darf die Ansicht ändern. */
    internal fun analyze() {
        val file = photos.selectedValue ?: return
        worker?.cancel(true)
        val settings = prefs
        finished = CountDownLatch(1)
        lastError = null
        timeline.clear()
        title.text = file.name
        title.toolTipText = file.absolutePath
        status.text = "Lade ${file.path}"
        summary.text = ""
        cancel.isEnabled = true
        worker = object : SwingWorker<Long, ProcessingStage>() {
            override fun doInBackground(): Long {
                val start = System.nanoTime()
                val image = loadImage(file)
                if (isCancelled) return 0
                val working = resized(image, settings.cfg.maxSide)
                publish(ProcessingStage(listOf(StageImage("Original", image)),
                    "${file.path}  ·  ${image.width} × ${image.height} Pixel nach EXIF-Ausrichtung. Arbeitsbild: ${working.width} × ${working.height} Pixel."))
                val features = prepare(Raster(working, settings.cfg))
                modelStages(image, features, settings.search, settings.metric) { stage ->
                    if (isCancelled) throw InterruptedException()
                    publish(stage)
                }
                return (System.nanoTime() - start) / 1_000_000
            }
            override fun process(chunks: List<ProcessingStage>) {
                if (worker !== this || isCancelled) return
                for (stage in chunks) timeline.appendStage(stage)
            }
            override fun done() {
                if (worker !== this) return
                try {
                    status.text = if (isCancelled) "Analyse abgebrochen · ${file.name}" else
                        "${file.path}   ·   ${settings.search.label}   ·   ${settings.metric.label}   ·   ${get()} ms"
                } catch (e: Exception) {
                    lastError = e.cause?.message ?: e.message
                    status.text = "Fehler bei ${file.name}: $lastError"
                } finally {
                    cancel.isEnabled = false
                    finished.countDown()
                }
            }
        }.also { it.execute() }
    }

    override fun dispose() {
        worker?.cancel(true)
        photos.stopLoading()
        super.dispose()
    }

    internal fun awaitTest() = finished.await(60, TimeUnit.SECONDS)
    internal fun verifyViews() {
        check(lastError == null && timeline.stageCount >= 6) { status.text }
        for (i in 0 until timeline.stageCount) { timeline.showStage(i); check(summary.text.isNotBlank()) }
    }
}
