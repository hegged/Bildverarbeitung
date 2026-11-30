package display

import detection.ProcessingStage
import detection.processStages
import java.awt.BorderLayout
import java.awt.Dimension
import java.awt.event.ActionEvent
import java.awt.event.KeyEvent
import java.io.File
import javax.swing.AbstractAction
import javax.swing.BorderFactory
import javax.swing.JButton
import javax.swing.JComponent
import javax.swing.JFrame
import javax.swing.JLabel
import javax.swing.JPanel
import javax.swing.JTextArea
import javax.swing.KeyStroke
import javax.swing.SwingWorker

/** Steuert die Bilderfolge und zeigt die im Hintergrund berechneten Schritte an. */
class ProcessingWindow(private val inputDirectory: File, private val imageFiles: List<File>) : JFrame("Bildverarbeitung – Verarbeitungsschritte") {
    private var imageIndex = -1
    private var isBusy = false
    private var processingComplete = false
    private val titleLabel = JLabel("Bilder werden vorbereitet …")
    private val statusText = JTextArea(2, 60).apply {
        isEditable = false
        lineWrap = true
        wrapStyleWord = true
        isFocusable = false
    }
    private val nextImageButton = JButton("Nächstes Bild").apply { isVisible = false }
    private val settingsButton = JButton("Einstellungen")
    private val timeline = TimelinePanel { _, stage ->
        statusText.text = stage.message
        updateNextImageButton()
    }

    init {
        defaultCloseOperation = EXIT_ON_CLOSE
        minimumSize = Dimension(700, 450)
        layout = BorderLayout(10, 10)
        (contentPane as JComponent).border = BorderFactory.createEmptyBorder(12, 12, 12, 12)
        add(JPanel(BorderLayout(8, 0)).apply {
            add(titleLabel, BorderLayout.CENTER)
            add(settingsButton, BorderLayout.EAST)
        }, BorderLayout.NORTH)
        add(timeline, BorderLayout.CENTER)
        add(JPanel(BorderLayout(8, 8)).apply {
            add(statusText, BorderLayout.CENTER)
            add(nextImageButton, BorderLayout.EAST)
        }, BorderLayout.SOUTH)

        nextImageButton.addActionListener { loadNextImage() }
        settingsButton.addActionListener { openSettings() }
        nextImageButton.isFocusable = false
        registerKey(KeyEvent.VK_LEFT, "previousStep") { timeline.showPrevious() }
        registerKey(KeyEvent.VK_RIGHT, "nextStep") { timeline.showNext() }
        registerKey(KeyEvent.VK_SPACE, "advance") {
            if (processingComplete && timeline.isAtLastStage) loadNextImage() else timeline.showNext()
        }
        size = Dimension(1400, 900)
        setLocationRelativeTo(null)
        extendedState = MAXIMIZED_BOTH

        if (imageFiles.isEmpty()) {
            titleLabel.text = "Keine Bilder gefunden"
            statusText.text = "Lege Bilder unter ${inputDirectory.absolutePath} ab. Unterstützt: PNG, JPG, JPEG, BMP, GIF. Arbeitsverzeichnis: Projektordner."
        } else loadNextImage()
    }

    private fun registerKey(keyCode: Int, actionName: String, action: () -> Unit) {
        rootPane.getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW)
            .put(KeyStroke.getKeyStroke(keyCode, 0, true), actionName)
        rootPane.actionMap.put(actionName, object : AbstractAction() {
            override fun actionPerformed(event: ActionEvent) {
                action()
            }
        })
    }

    /** Das nächste Bild darf erst nach dem letzten fertig berechneten Schritt gestartet werden. */
    private fun updateNextImageButton() {
        val atResult = processingComplete && timeline.isAtLastStage
        nextImageButton.isVisible = atResult
        nextImageButton.text = if (imageIndex == imageFiles.lastIndex) "Letztes Bild" else "Nächstes Bild"
        nextImageButton.isEnabled = !isBusy && atResult && imageIndex < imageFiles.lastIndex
    }

    private fun loadNextImage() {
        if (isBusy || imageIndex >= imageFiles.lastIndex) return
        // Nur dieser Pfad rückt in der Dateiliste vor. Eine neue Einstellung nutzt
        // processCurrentImage() direkt und bleibt daher beim angezeigten Bild.
        imageIndex++
        processCurrentImage()
    }

    private fun openSettings() {
        if (isBusy) return
        try {
            // Der Dialog ist modal: Während der Eingabe läuft kein zweiter Bildwechsel.
            SettingsDialog(this) {
                if (imageIndex >= 0) processCurrentImage()
            }.isVisible = true
        } catch (problem: Throwable) {
            val cause = problem.cause ?: problem
            statusText.text = "Einstellungen konnten nicht geöffnet werden: ${cause.message}."
        }
    }

    /** Nutzt denselben Dateieintrag erneut, damit Einstellungsänderungen sofort sichtbar werden. */
    private fun processCurrentImage() {
        // Der Knopf bleibt während des Hintergrundlaufs gesperrt: Ein Durchlauf soll
        // bis zum Ergebnis mit einem unveränderten Satz an Einstellungen rechnen.
        isBusy = true
        settingsButton.isEnabled = false
        processingComplete = false
        timeline.clear()
        nextImageButton.isVisible = false
        val file = imageFiles[imageIndex]
        val imageName = file.relativeTo(inputDirectory).path
        titleLabel.text = "Bild ${imageIndex + 1}/${imageFiles.size}: $imageName"
        statusText.text = "Bild wird geladen …"

        // doInBackground liest und berechnet außerhalb des Swing-Threads, damit die
        // Oberfläche bedienbar bleibt. publish/process übergeben fertige Schritte
        // zurück an den Swing-Thread, der die Zeitleiste aktualisieren darf.
        object : SwingWorker<Unit, ProcessingStage>() {
            override fun doInBackground() {
                val original = loadImage(file)
                processStages(original) { publish(it) }
            }

            override fun process(chunks: MutableList<ProcessingStage>) {
                chunks.forEach(timeline::appendStage)
            }

            override fun done() {
                // done läuft wieder auf dem Swing-Thread. Auch nach einem Fehler kann
                // der Nutzer die Einstellungen öffnen und den Durchlauf wiederholen.
                isBusy = false
                settingsButton.isEnabled = true
                try {
                    get()
                    processingComplete = true
                    updateNextImageButton()
                } catch (exception: Exception) {
                    val cause = exception.cause?.cause ?: exception.cause ?: exception
                    statusText.text = "Fehler bei $imageName: ${cause.message}."
                    nextImageButton.isVisible = imageIndex < imageFiles.lastIndex
                    nextImageButton.isEnabled = imageIndex < imageFiles.lastIndex
                }
            }
        }.execute()
    }
}
