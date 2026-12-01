package detection

import java.io.File
import java.io.StringReader
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.Properties

/**
 * Alle veränderbaren Erkennungswerte kommen aus der Datei `erkennung.properties` im Projektordner.
 * Änderungen aus dem Einstellungsfenster werden geprüft, gespeichert und sofort übernommen.
 * Fehlende, unbekannte oder unplausible Werte führen zu einer Meldung mit dem betroffenen Schlüssel.
 */
object RecognitionSettings {
    // Ein Test kann eine eigene Datei wählen; im Programm liegt sie im Projektordner.
    private val source = File(System.getProperty("bildverarbeitung.settings") ?: "erkennung.properties")
    // Der komplette geprüfte Wertesatz wird gemeinsam ausgetauscht. So liest kein Aufruf
    // eine Mischung aus alten und neuen Einstellungen. Erst beim ersten Zugriff wird geprüft,
    // damit das Einstellungsfenster auch eine fehlerhafte Datei noch zur Korrektur öffnen kann.
    @Volatile private var currentSnapshot: Snapshot? = null
    private val active: Snapshot get() {
        currentSnapshot?.let { return it }
        synchronized(this) {
            return currentSnapshot ?: Snapshot(readText()).also { currentSnapshot = it }
        }
    }

    /** Liest den ursprünglichen Text samt Kommentaren für den Reiter „Alle Werte“. */
    fun readText(): String {
        require(source.isFile) { "Einstellungsdatei fehlt: ${source.absolutePath}" }
        return source.readText(Charsets.UTF_8)
    }

    /** Übernimmt einen vollständigen Dateitext; bei einem Fehler bleiben Datei und aktive Werte erhalten. */
    @Synchronized fun applyText(text: String) {
        // Der Konstruktor prüft jeden Schlüssel und zusammengehörige Grenzen vor dem Speichern.
        val next = Snapshot(text)
        val destination = source.absoluteFile.toPath()
        val temporary = Files.createTempFile(destination.parent, "erkennung-", ".tmp")
        try {
            Files.write(temporary, text.toByteArray(Charsets.UTF_8))
            // Die fertige Datei ersetzt die alte möglichst in einem Schritt. Erst wenn das
            // geklappt hat, wird derselbe Wertesatz auch im laufenden Programm sichtbar.
            try {
                Files.move(temporary, destination, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
            } catch (_: java.nio.file.AtomicMoveNotSupportedException) {
                Files.move(temporary, destination, StandardCopyOption.REPLACE_EXISTING)
            }
            currentSnapshot = next
        } finally {
            Files.deleteIfExists(temporary)
        }
    }

    // Diese Getter erhalten die bisherigen Aufrufstellen in den Erkennungsschritten.
    // Jeder Zugriff nimmt den gerade gültigen, vollständig geprüften Snapshot.
    val redHueLow get() = active.redHueLow
    val redHueHigh get() = active.redHueHigh
    val redMinSaturation get() = active.redMinSaturation
    val redMinBrightness get() = active.redMinBrightness
    val yellowHueMin get() = active.yellowHueMin
    val yellowHueMax get() = active.yellowHueMax
    val yellowMinSaturation get() = active.yellowMinSaturation
    val yellowMinBrightness get() = active.yellowMinBrightness
    val morphologyRadius get() = active.morphologyRadius
    val minAreaPixels get() = active.minAreaPixels
    val areaImageDivisor get() = active.areaImageDivisor
    val minShapeSide get() = active.minShapeSide
    val shapeCornerTolerance get() = active.shapeCornerTolerance
    val octagonMinCorners get() = active.octagonMinCorners
    val octagonMaxCorners get() = active.octagonMaxCorners
    val maxLegDifference get() = active.maxLegDifference
    val giveWayMaxLegDifference get() = active.giveWayMaxLegDifference
    val minRelativeArea get() = active.minRelativeArea
    val minDetailSide get() = active.minDetailSide
    val minInteriorPixels get() = active.minInteriorPixels
    val detailSampleSize get() = active.detailSampleSize
    val interiorScale get() = active.interiorScale
    val octagonInteriorScale get() = active.octagonInteriorScale
    val stopSimilarityMin get() = active.stopSimilarityMin
    val stopFallbackMinFill get() = active.stopFallbackMinFill
    val stopFallbackMinLight get() = active.stopFallbackMinLight
    val stopFallbackSmallMinLight get() = active.stopFallbackSmallMinLight
    val stopFallbackSmallSide get() = active.stopFallbackSmallSide
    val stopFallbackMinSide get() = active.stopFallbackMinSide
    val stopFallbackMaxDark get() = active.stopFallbackMaxDark
    val stopFallbackMinAspect get() = active.stopFallbackMinAspect
    val stopFallbackMaxAspect get() = active.stopFallbackMaxAspect
    val detailYellowHueMin get() = active.detailYellowHueMin
    val detailYellowHueMax get() = active.detailYellowHueMax
    val detailYellowMinSaturation get() = active.detailYellowMinSaturation
    val detailYellowMinBrightness get() = active.detailYellowMinBrightness
    val brightnessPercentile get() = active.brightnessPercentile
    val lightThresholdFloor get() = active.lightThresholdFloor
    val lightThresholdFactor get() = active.lightThresholdFactor
    val darkThresholdCeiling get() = active.darkThresholdCeiling
    val darkThresholdFactor get() = active.darkThresholdFactor
    val lightMaxSaturation get() = active.lightMaxSaturation
    val yellowInteriorMin get() = active.yellowInteriorMin
    val yellowInteriorMaxDark get() = active.yellowInteriorMaxDark
    val darkSymbolMinLight get() = active.darkSymbolMinLight
    val darkSymbolMinDark get() = active.darkSymbolMinDark
    val darkSymbolMaxDark get() = active.darkSymbolMaxDark
    val priorityCrossUpperMin get() = active.priorityCrossUpperMin
    val priorityCrossLowerMin get() = active.priorityCrossLowerMin
    val priorityCrossSideMin get() = active.priorityCrossSideMin
    val priorityCrossNarrowAspectMax get() = active.priorityCrossNarrowAspectMax
    val priorityCrossNarrowLowerMin get() = active.priorityCrossNarrowLowerMin
    val priorityCrossNarrowSideMin get() = active.priorityCrossNarrowSideMin
    val priorityMinSide get() = active.priorityMinSide
    val priorityCrossSmallSide get() = active.priorityCrossSmallSide
    val priorityCrossSmallUpperMin get() = active.priorityCrossSmallUpperMin
    val priorityCrossSmallLowerMin get() = active.priorityCrossSmallLowerMin
    val priorityCrossSmallSideMin get() = active.priorityCrossSmallSideMin
    val lightInteriorMin get() = active.lightInteriorMin
    val lightInteriorMaxDark get() = active.lightInteriorMaxDark
    val stopMinWhitePixels get() = active.stopMinWhitePixels
    val stopMinWhiteFraction get() = active.stopMinWhiteFraction
    val stopMaxWhiteFraction get() = active.stopMaxWhiteFraction
    val stopMinTextHeight get() = active.stopMinTextHeight
    val stopMinTextAspect get() = active.stopMinTextAspect
    val stopMaxTextAspect get() = active.stopMaxTextAspect
    val stopMinRegionPixels get() = active.stopMinRegionPixels
    val stopRegionDivisor get() = active.stopRegionDivisor
    val horizontalTolerance get() = active.horizontalTolerance
    val diamondMinAspect get() = active.diamondMinAspect
    val diamondMaxAspect get() = active.diamondMaxAspect
    val diamondDiagonalTolerance get() = active.diamondDiagonalTolerance
    val diamondMinDiagonalEdges get() = active.diamondMinDiagonalEdges
    val diamondMinRelativeSide get() = active.diamondMinRelativeSide

    /** Ein unveränderlicher Wertesatz: Alle Felder werden beim Erzeugen gelesen und geprüft. */
    private class Snapshot(text: String) {
        private val properties = Properties().apply { StringReader(text).use(::load) }
        private val usedKeys = mutableSetOf<String>()

        // Merkt den Namen für die abschließende Prüfung auf Schreibfehler und unbekannte Werte.
        private fun raw(key: String): String {
            usedKeys += key
            return properties.getProperty(key)?.trim()
                ?: error("Einstellung '$key' fehlt in erkennung.properties")
        }

        // Konvertierung und Bereichsprüfung finden genau einmal beim Erzeugen statt.
        private fun decimal(key: String, min: Double, max: Double): Double {
            val value = raw(key).toDoubleOrNull()
                ?: error("Einstellung '$key' muss eine Zahl mit Punkt sein")
            require(value.isFinite() && value in min..max) { "Einstellung '$key' muss zwischen $min und $max liegen" }
            return value
        }

        private fun integer(key: String, min: Int, max: Int): Int {
            val value = raw(key).toIntOrNull() ?: error("Einstellung '$key' muss eine ganze Zahl sein")
            require(value in min..max) { "Einstellung '$key' muss zwischen $min und $max liegen" }
            return value
        }

        val redHueLow = decimal("red.hue.low", 0.0, 360.0)
        val redHueHigh = decimal("red.hue.high", 0.0, 360.0)
        val redMinSaturation = decimal("red.saturation.min", 0.0, 1.0)
        val redMinBrightness = decimal("red.brightness.min", 0.0, 1.0)
        val yellowHueMin = decimal("yellow.hue.min", 0.0, 360.0)
        val yellowHueMax = decimal("yellow.hue.max", 0.0, 360.0)
        val yellowMinSaturation = decimal("yellow.saturation.min", 0.0, 1.0)
        val yellowMinBrightness = decimal("yellow.brightness.min", 0.0, 1.0)
        val morphologyRadius = integer("morphology.radius", 0, 10)
        val minAreaPixels = integer("area.min.pixels", 1, Int.MAX_VALUE)
        val areaImageDivisor = integer("area.image.divisor", 1, Int.MAX_VALUE)
        val minShapeSide = integer("shape.min.side", 1, 1000)
        val shapeCornerTolerance = decimal("shape.corner.tolerance", 0.0, 0.5)
        val octagonMinCorners = integer("shape.octagon.corners.min", 5, 12)
        val octagonMaxCorners = integer("shape.octagon.corners.max", 5, 12)
        val maxLegDifference = decimal("orientation.leg.difference.max", 0.0, 1.0)
        val giveWayMaxLegDifference = decimal("orientation.give_way.leg.difference.max", 0.0, 1.0)
        val minRelativeArea = decimal("orientation.relative.area.min", 0.0, 1.0)
        val minDetailSide = integer("detail.min.side", 1, 1000)
        val minInteriorPixels = integer("detail.min.interior.pixels", 1, Int.MAX_VALUE)
        val detailSampleSize = integer("detail.sample.size", 32, 512)
        val interiorScale = decimal("detail.interior.scale", 0.01, 1.0)
        val octagonInteriorScale = decimal("detail.octagon.interior.scale", 0.01, 1.0)
        val stopSimilarityMin = decimal("detail.stop.similarity.min", 0.0, 1.0)
        val stopFallbackMinFill = decimal("detail.stop.fallback.fill.min", 0.0, 1.0)
        val stopFallbackMinLight = decimal("detail.stop.fallback.light.min", 0.0, 1.0)
        val stopFallbackSmallMinLight = decimal("detail.stop.fallback.small.light.min", 0.0, 1.0)
        val stopFallbackSmallSide = integer("detail.stop.fallback.small.side", 1, 1000)
        val stopFallbackMinSide = integer("detail.stop.fallback.side.min", 1, 1000)
        val stopFallbackMaxDark = decimal("detail.stop.fallback.dark.max", 0.0, 1.0)
        val stopFallbackMinAspect = decimal("detail.stop.fallback.aspect.min", 0.1, 10.0)
        val stopFallbackMaxAspect = decimal("detail.stop.fallback.aspect.max", 0.1, 10.0)
        val detailYellowHueMin = decimal("detail.yellow.hue.min", 0.0, 360.0)
        val detailYellowHueMax = decimal("detail.yellow.hue.max", 0.0, 360.0)
        val detailYellowMinSaturation = decimal("detail.yellow.saturation.min", 0.0, 1.0)
        val detailYellowMinBrightness = decimal("detail.yellow.brightness.min", 0.0, 1.0)
        val brightnessPercentile = decimal("detail.brightness.percentile", 0.01, 1.0)
        val lightThresholdFloor = decimal("detail.light.threshold.floor", 0.0, 1.0)
        val lightThresholdFactor = decimal("detail.light.threshold.factor", 0.0, 1.0)
        val darkThresholdCeiling = decimal("detail.dark.threshold.ceiling", 0.0, 1.0)
        val darkThresholdFactor = decimal("detail.dark.threshold.factor", 0.0, 1.0)
        val lightMaxSaturation = decimal("detail.light.saturation.max", 0.0, 1.0)
        val yellowInteriorMin = decimal("detail.yellow.interior.min", 0.0, 1.0)
        val yellowInteriorMaxDark = decimal("detail.yellow.interior.dark.max", 0.0, 1.0)
        val darkSymbolMinLight = decimal("detail.dark.symbol.light.min", 0.0, 1.0)
        val darkSymbolMinDark = decimal("detail.dark.symbol.dark.min", 0.0, 1.0)
        val darkSymbolMaxDark = decimal("detail.dark.symbol.dark.max", 0.0, 1.0)
        val priorityCrossUpperMin = decimal("detail.priority.cross.upper.min", 0.0, 1.0)
        val priorityCrossLowerMin = decimal("detail.priority.cross.lower.min", 0.0, 1.0)
        val priorityCrossSideMin = decimal("detail.priority.cross.side.min", 0.0, 1.0)
        val priorityCrossNarrowAspectMax = decimal("detail.priority.cross.narrow.aspect.max", 0.1, 10.0)
        val priorityCrossNarrowLowerMin = decimal("detail.priority.cross.narrow.lower.min", 0.0, 1.0)
        val priorityCrossNarrowSideMin = decimal("detail.priority.cross.narrow.side.min", 0.0, 1.0)
        val priorityMinSide = integer("detail.priority.cross.side.pixels.min", 1, 1000)
        val priorityCrossSmallSide = integer("detail.priority.cross.small.side.pixels", 1, 1000)
        val priorityCrossSmallUpperMin = decimal("detail.priority.cross.small.upper.min", 0.0, 1.0)
        val priorityCrossSmallLowerMin = decimal("detail.priority.cross.small.lower.min", 0.0, 1.0)
        val priorityCrossSmallSideMin = decimal("detail.priority.cross.small.arm.min", 0.0, 1.0)
        val lightInteriorMin = decimal("detail.light.interior.min", 0.0, 1.0)
        val lightInteriorMaxDark = decimal("detail.light.interior.dark.max", 0.0, 1.0)
        val stopMinWhitePixels = integer("detail.stop.white.pixels.min", 1, Int.MAX_VALUE)
        val stopMinWhiteFraction = decimal("detail.stop.white.fraction.min", 0.0, 1.0)
        val stopMaxWhiteFraction = decimal("detail.stop.white.fraction.max", 0.0, 1.0)
        val stopMinTextHeight = integer("detail.stop.text.height.min", 1, 512)
        val stopMinTextAspect = decimal("detail.stop.text.aspect.min", 0.1, 20.0)
        val stopMaxTextAspect = decimal("detail.stop.text.aspect.max", 0.1, 20.0)
        val stopMinRegionPixels = integer("detail.stop.region.pixels.min", 1, Int.MAX_VALUE)
        val stopRegionDivisor = integer("detail.stop.region.divisor", 1, Int.MAX_VALUE)
        val horizontalTolerance = decimal("classification.horizontal.degrees", 0.0, 45.0)
        val diamondMinAspect = decimal("classification.diamond.aspect.min", 0.1, 10.0)
        val diamondMaxAspect = decimal("classification.diamond.aspect.max", 0.1, 10.0)
        val diamondDiagonalTolerance = decimal("classification.diamond.diagonal.degrees", 0.0, 45.0)
        val diamondMinDiagonalEdges = integer("classification.diamond.diagonal.edges.min", 1, 4)
        val diamondMinRelativeSide = decimal("classification.diamond.min.relative.side", 0.0, 1.0)

        init {
            // Einzelne Werte können gültig sein, obwohl ein unterer Grenzwert über dem
            // oberen liegt. Diese Beziehungen werden deshalb zusätzlich geprüft.
            require(redHueLow <= redHueHigh && yellowHueMin <= yellowHueMax && detailYellowHueMin <= detailYellowHueMax) {
                "Die unteren Farbton-Grenzen müssen kleiner als die oberen sein"
            }
            require(octagonMinCorners <= octagonMaxCorners && darkSymbolMinDark <= darkSymbolMaxDark &&
                stopMinWhiteFraction <= stopMaxWhiteFraction && stopMinTextAspect <= stopMaxTextAspect &&
                diamondMinAspect <= diamondMaxAspect && stopFallbackMinAspect <= stopFallbackMaxAspect &&
                stopFallbackMinSide < stopFallbackSmallSide && priorityMinSide < priorityCrossSmallSide) {
                "Min-/Max-Grenzen in erkennung.properties sind vertauscht" }
            val unknown = properties.stringPropertyNames() - usedKeys
            require(unknown.isEmpty()) { "Unbekannte Einstellungen in erkennung.properties: ${unknown.joinToString()}" }
        }
    }
}
