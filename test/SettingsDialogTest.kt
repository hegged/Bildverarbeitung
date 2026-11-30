package display

import detection.RecognitionSettings
import java.awt.Component
import java.awt.Container
import java.awt.GraphicsEnvironment
import javax.swing.JButton
import javax.swing.JFrame
import javax.swing.JTextField
import javax.swing.SwingUtilities

/** Prüft die Bedienaktion ohne ein Bild verarbeiten zu müssen. */
fun main() {
    if (GraphicsEnvironment.isHeadless()) {
        println("SKIP: keine grafische Umgebung für den Dialogtest")
        return
    }
    fun allComponents(root: Component): Sequence<Component> = sequence {
        yield(root)
        if (root is Container) for (child in root.components) yieldAll(allComponents(child))
    }
    SwingUtilities.invokeAndWait {
        val owner = JFrame()
        var applied = false
        val dialog = SettingsDialog(owner) { applied = true }
        val field = allComponents(dialog).filterIsInstance<JTextField>()
            .single { it.name == "area.min.pixels" }
        field.text = "128"
        allComponents(dialog).filterIsInstance<JTextField>()
            .single { it.name == "detail.yellow.interior.min" }.text = "0.40"
        allComponents(dialog).filterIsInstance<JTextField>()
            .single { it.name == "classification.diamond.min.relative.side" }.text = "0.05"
        val button = allComponents(dialog).filterIsInstance<JButton>()
            .single { it.text == "Anwenden und Bild neu auswerten" }
        button.doClick()
        check(applied)
        check(RecognitionSettings.minAreaPixels == 128)
        check(RecognitionSettings.yellowInteriorMin == 0.40)
        check(RecognitionSettings.diamondMinRelativeSide == 0.05)
        check("area.min.pixels=128" in RecognitionSettings.readText())
        check("detail.yellow.interior.min=0.40" in RecognitionSettings.readText())
        check("classification.diamond.min.relative.side=0.05" in RecognitionSettings.readText())
        owner.dispose()
    }
    println("OK: Schaltfläche übernimmt den Wert und startet den Rückruf")
}
