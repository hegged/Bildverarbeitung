package display

import detection.RecognitionSettings
import java.awt.BorderLayout
import java.awt.Color
import java.awt.Dimension
import java.awt.Font
import java.awt.GridBagConstraints
import java.awt.GridBagLayout
import java.awt.Insets
import java.io.StringReader
import java.util.Properties
import javax.swing.BorderFactory
import javax.swing.JButton
import javax.swing.JDialog
import javax.swing.JFrame
import javax.swing.JLabel
import javax.swing.JOptionPane
import javax.swing.JPanel
import javax.swing.JScrollPane
import javax.swing.JTabbedPane
import javax.swing.JTextArea
import javax.swing.JTextField

private data class QuickSetting(val key: String, val label: String, val explanation: String)

/** Die häufigsten Regler sind direkt sichtbar; der zweite Reiter enthält alle Werte und Kommentare. */
private val quickSettings = listOf(
    QuickSetting("red.saturation.min", "Rot: Mindestsättigung", "Kleiner erkennt auch blasses Rot."),
    QuickSetting("yellow.saturation.min", "Gelb: Mindestsättigung", "Kleiner erkennt auch blasses Gelb."),
    QuickSetting("morphology.radius", "Lücken schließen: Radius", "1 entspricht einem 3×3-Feld."),
    QuickSetting("area.min.pixels", "Bereiche: Mindestpixel", "Kleiner lässt kleine Schilder und mehr Rauschen durch."),
    QuickSetting("area.image.divisor", "Bereiche: Bildgrößenfaktor", "Größer senkt die Mindestfläche bei großen Bildern."),
    QuickSetting("shape.corner.tolerance", "Form: Eckentoleranz", "Größer entfernt mehr Ecken."),
    QuickSetting("orientation.leg.difference.max", "Dreieck: Schenkeldifferenz", "Größer erlaubt perspektivisch verzerrte Dreiecke."),
    QuickSetting("orientation.give_way.leg.difference.max", "Vorfahrt achten: Schenkel", "Erlaubt auch gedrehte und ungleichmäßige Dreiecke."),
    QuickSetting("detail.min.side", "Details: Mindestkante", "Kleiner prüft auch entfernte Schilder."),
    QuickSetting("detail.stop.similarity.min", "STOP: Schriftähnlichkeit", "Kleiner ist großzügiger, kann aber Fehlalarme erzeugen."),
    QuickSetting("detail.yellow.interior.min", "Raute: Gelbanteil innen", "Kleiner erkennt auch dunklere Rauten."),
    QuickSetting("detail.yellow.brightness.min", "Raute: Mindesthelligkeit", "Kleiner erkennt dunklere gelbe Flächen."),
    QuickSetting("detail.yellow.interior.dark.max", "Raute: dunkle Symbolpixel", "Kleiner schließt gelbe Warnschilder mit Symbol aus."),
    QuickSetting("classification.diamond.min.relative.side", "Raute: Mindestgröße", "Anteil der kürzeren Bildkante, z. B. 0.04."),
    QuickSetting("classification.horizontal.degrees", "Dreieck: Winkeltoleranz", "Größer erlaubt schrägere Grundseiten.")
)

/** Überträgt geänderte Kurzfelder in den vollständigen Dateitext, ohne dessen Kommentare zu entfernen. */
internal fun replaceSettingValues(text: String, changed: Map<String, String>): String {
    var result = text
    for ((key, value) in changed) {
        val line = Regex("(?m)^([ \\t]*${Regex.escape(key)}[ \\t]*=[ \\t]*)([^\\r\\n]*)")
        val match = line.find(result) ?: error("Einstellung '$key' fehlt")
        result = result.replaceRange(match.range, match.groupValues[1] + value.trim())
    }
    return result
}

/** Modaler Editor: Beim Anwenden werden Werte geprüft und das aktuelle Bild neu berechnet. */
class SettingsDialog(owner: JFrame, private val onApplied: () -> Unit) : JDialog(owner, "Erkennung einstellen", true) {
    // Beim Öffnen erhalten beide Reiter denselben Ausgangsstand. Im langen Text bleiben
    // auch Kommentare und selten gebrauchte Werte sichtbar.
    private val initialText = RecognitionSettings.readText()
    private val editor = JTextArea(initialText, 32, 90).apply {
        font = Font(Font.MONOSPACED, Font.PLAIN, 13)
        caretPosition = 0
    }
    private val currentValues = Properties().apply { StringReader(initialText).use(::load) }
    private val quickFields = quickSettings.associate { setting ->
        setting.key to JTextField(currentValues.getProperty(setting.key, ""), 10).apply { name = setting.key }
    }

    init {
        layout = BorderLayout(8, 8)
        (contentPane as JPanel).border = BorderFactory.createEmptyBorder(12, 12, 12, 12)
        val tabs = JTabbedPane()
        tabs.addTab("Wichtige Werte", quickTab())
        tabs.addTab("Alle Werte", JPanel(BorderLayout(0, 8)).apply {
            add(JLabel("Hier kannst du alle Werte und ihre Kommentare bearbeiten. Zahlen mit Punkt schreiben."), BorderLayout.NORTH)
            add(JScrollPane(editor), BorderLayout.CENTER)
        })
        add(tabs, BorderLayout.CENTER)

        val applyButton = JButton("Anwenden und Bild neu auswerten")
        val cancelButton = JButton("Abbrechen")
        applyButton.addActionListener { applyChanges() }
        cancelButton.addActionListener { dispose() }
        add(JPanel(BorderLayout()).apply {
            add(JLabel("Die Änderungen werden gespeichert und gelten sofort für das aktuelle Bild."), BorderLayout.WEST)
            add(JPanel().apply { add(cancelButton); add(applyButton) }, BorderLayout.EAST)
        }, BorderLayout.SOUTH)
        rootPane.defaultButton = applyButton
        preferredSize = Dimension(1050, 650)
        pack()
        setLocationRelativeTo(owner)
    }

    private fun quickTab(): JScrollPane {
        val form = JPanel(GridBagLayout())
        form.border = BorderFactory.createEmptyBorder(12, 12, 12, 12)
        form.add(JLabel("Werte ändern, dann unten anwenden. Dezimalzahlen mit Punkt schreiben (z. B. 0.15)."),
            GridBagConstraints().apply { gridx = 0; gridy = 0; gridwidth = 3; anchor = GridBagConstraints.WEST })
        quickSettings.forEachIndexed { row, setting ->
            fun constraints(column: Int) = GridBagConstraints().apply {
                gridx = column
                gridy = row + 1
                anchor = GridBagConstraints.WEST
                fill = if (column == 2) GridBagConstraints.HORIZONTAL else GridBagConstraints.NONE
                weightx = if (column == 2) 1.0 else 0.0
                insets = Insets(8, 4, 8, 12)
            }
            form.add(JLabel(setting.label), constraints(0))
            form.add(quickFields.getValue(setting.key), constraints(1))
            form.add(JLabel(setting.explanation).apply { foreground = Color.DARK_GRAY }, constraints(2))
        }
        val spacer = GridBagConstraints().apply { gridx = 0; gridy = quickSettings.size + 1; weighty = 1.0 }
        form.add(JLabel(), spacer)
        return JScrollPane(form)
    }

    private fun applyChanges() {
        try {
            // Der lange Text ist die Grundlage. Nur Kurzfelder, die seit dem Öffnen
            // verändert wurden, überschreiben ihren Schlüssel darin. Damit bleiben
            // Änderungen im Reiter „Alle Werte“ bei unberührten Kurzfeldern erhalten.
            val changed = quickFields.filter { (key, field) ->
                field.text.trim() != currentValues.getProperty(key, "").trim()
            }.mapValues { (_, field) -> field.text }
            // Erst alle Werte prüfen und speichern, dann das Fenster schließen.
            RecognitionSettings.applyText(replaceSettingValues(editor.text, changed))
        } catch (problem: Exception) {
            JOptionPane.showMessageDialog(this, problem.message ?: "Einstellungen konnten nicht übernommen werden.",
                "Einstellung prüfen", JOptionPane.ERROR_MESSAGE)
            return
        }
        dispose()
        // Das Hauptfenster startet nun mit denselben Bilddaten eine neue Auswertung.
        onApplied()
    }
}
