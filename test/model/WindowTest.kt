package verification

import display.ProcessingWindow
import java.io.File
import javax.swing.SwingUtilities

/** Startet die echte Oberfläche und durchläuft nach einer Hintergrundanalyse alle vier Ansichten. */
fun uiCheck(){
    lateinit var ui:ProcessingWindow
    SwingUtilities.invokeAndWait{ui=ProcessingWindow(File("src/data"), listOf(File("src/data/Bild_A.png")));ui.isVisible=true;ui.analyze()}
    try{check(ui.awaitTest());SwingUtilities.invokeAndWait{ui.verifyViews()};println("UI-Prüfung erfolgreich")}
    finally{SwingUtilities.invokeAndWait{ui.dispose()}}
}
