import display.ProcessingWindow
import java.io.File
import javax.swing.SwingUtilities

/** Startpunkt: Bilder im Projektordner finden und die Swing-Oberfläche öffnen. */
fun main() {
    val inputDirectory = File("src/data")
    val supportedExtensions = setOf("png", "jpg", "jpeg", "bmp", "gif")
    // Nur unterstützte Bildformate sammeln; die Sortierung macht die Reihenfolge reproduzierbar.
    val imageFiles = if (inputDirectory.isDirectory) {
        inputDirectory.walkTopDown().filter { it.isFile && it.extension.lowercase() in supportedExtensions }
            .sortedBy { it.relativeTo(inputDirectory).path.lowercase() }.toList()
    } else emptyList()

    // Swing-Komponenten müssen auf dem Event-Dispatch-Thread erstellt werden.
    SwingUtilities.invokeLater {
        ProcessingWindow(inputDirectory, imageFiles).isVisible = true
    }
}
