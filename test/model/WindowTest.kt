package verification

import display.ProcessingWindow
import java.awt.Container
import java.io.File
import javax.swing.*

/** Wechselt während des ersten Ladevorgangs zu Bild B und kontrolliert Schritte und beide Treffer im Fenster. */
fun uiCheck() {
    lateinit var window: ProcessingWindow
    fun components(root: Container): Sequence<java.awt.Component> =
        root.components.asSequence().flatMap { child ->
            sequenceOf(child) + if (child is Container) components(child) else emptySequence()
        }
    SwingUtilities.invokeAndWait {
        val root = File("src/data")
        window = ProcessingWindow(root, photos(root))
        window.isVisible = true
        val gallery = components(window.contentPane).filterIsInstance<JList<*>>().single()
        gallery.setSelectedValue(File(root, "Bild_B.JPG"), true)
    }
    try {
        check(window.awaitTest())
        SwingUtilities.invokeAndWait {
            window.verifyViews()
            val summary = components(window.contentPane).filterIsInstance<JTextArea>().single()
            check(listOf("2 Treffer", "205", "301").all { it in summary.text }) { summary.text }
        }
        println("Bildwechsel, Zeitleiste und beide Ergebnisse erfolgreich geprüft")
    } finally { SwingUtilities.invokeAndWait { window.dispose() } }
}
