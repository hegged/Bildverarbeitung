package detection.model

import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.Properties

/**
 * Parameter des Modellvergleichs. [area] ist der Mindestanteil einer Farbkomponente am Arbeitsbild.
 * [maxSide] begrenzt dessen längste Seite. Die Innenprüfung verwendet die Originalaufnahme.
 * Farbwinkel sind in Grad angegeben, Sättigung, Helligkeit und Dice als Anteile.
 */
data class Settings(
    val closing: Boolean = false,
    val area: Double = .00014,
    val stopDice: Double = .53,
    val priorityDice: Double = .77,
    val maxSide: Int = 720,
    val redLow: Float = 332f,
    val redHigh: Float = 22f,
    val yellowLow: Float = 30f,
    val yellowHigh: Float = 67f,
    val saturation: Float = .30f,
    val value: Float = .18f,
    val near: Double = .075,
    val coverage: Double = .67,
    val hausdorff: Double = .115
) {
    init {
        require(area in 0.0..1.0 && stopDice in 0.0..1.0 && priorityDice in 0.0..1.0)
        require(maxSide in 96..1600)
    }
}

/** Speichert die fünf im Fenster einstellbaren Werte für den nächsten Versuch. */
data class Preferences(
    val search: Search = Search.PYRAMID,
    val metric: Metric = Metric.HAUSDORFF,
    val cfg: Settings = Settings()
) {
    fun save(file: File = File("studio.properties")) {
        val fields = Properties().apply {
            setProperty("search", search.name)
            setProperty("metric", metric.name)
            setProperty("closing", cfg.closing.toString())
            setProperty("stopDice", cfg.stopDice.toString())
            setProperty("priorityDice", cfg.priorityDice.toString())
        }
        val tmp = Files.createTempFile(file.absoluteFile.parentFile.toPath(), "studio-", ".tmp")
        try {
            Files.newOutputStream(tmp).use { fields.store(it, "Schilderstudio") }
            Files.move(tmp, file.toPath(), StandardCopyOption.REPLACE_EXISTING)
        } finally {
            Files.deleteIfExists(tmp)
        }
    }

    companion object {
        fun load(file: File = File("studio.properties")): Preferences {
            val fields = Properties().apply { file.inputStream().use(::load) }
            return Preferences(
                Search.valueOf(fields.getProperty("search")),
                Metric.valueOf(fields.getProperty("metric")),
                Settings(
                    closing = fields.getProperty("closing").toBooleanStrict(),
                    stopDice = fields.getProperty("stopDice").toDouble(),
                    priorityDice = fields.getProperty("priorityDice").toDouble()
                )
            )
        }
    }
}
