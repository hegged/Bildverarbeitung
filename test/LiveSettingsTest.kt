package detection

import display.replaceSettingValues

/** Wird mit einer Kopie der Konfigurationsdatei gestartet, damit das Projekt unverändert bleibt. */
fun main() {
    val original = RecognitionSettings.readText()
    val changed = replaceSettingValues(original, mapOf("area.min.pixels" to "128"))
    check("# Einstellungen" in changed)
    RecognitionSettings.applyText(changed)
    check(RecognitionSettings.minAreaPixels == 128)
    check(minimumComponentArea(100, 100) == 128)
    check("area.min.pixels=128" in RecognitionSettings.readText())

    val invalid = replaceSettingValues(changed, mapOf("area.min.pixels" to "falsch"))
    check(runCatching { RecognitionSettings.applyText(invalid) }.isFailure)
    check(RecognitionSettings.minAreaPixels == 128)
    check(RecognitionSettings.readText() == changed)
    println("OK: live übernommen, gespeichert und ungültige Änderung verworfen")
}
