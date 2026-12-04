# Erkennung anpassen

Alle veränderbaren Grenzwerte stehen in der Datei [`erkennung.properties`](../erkennung.properties) im Projektordner. Im Programm öffnet die Schaltfläche **Einstellungen** einen Reiter mit den wichtigsten Werten und einen Reiter mit der vollständigen Datei. **Anwenden und Bild neu auswerten** prüft und speichert die Werte und verarbeitet dasselbe Bild sofort erneut. Ein Neustart ist dafür nicht nötig. Du kannst die Datei weiterhin extern bearbeiten; wende sie danach im Einstellungsfenster erneut an oder starte das Programm neu. Dezimalzahlen verwenden einen **Punkt**, zum Beispiel `0.15`; die Anteile liegen zwischen 0 und 1. Zeilen mit `#` erklären die Werte. Fehlende, falsch geschriebene oder unplausible Angaben werden mit dem betreffenden Schlüssel als Fehler gemeldet.

Die Datei ist in gemeinsame Schritte und Abschnitte für **rote Schilder**, **STOP**, **rote Dreiecke**, **Vorfahrt achten**, **Vorfahrt** und **Vorfahrtsstraße** gegliedert. Eine Einstellung im gemeinsamen Abschnitt wirkt auf mehrere Schilder; Werte im jeweiligen Schildabschnitt betreffen dessen Farbe, Innenmerkmale oder Klassifikation. Die Reihenfolge und Kommentare ändern die Berechnung nicht.

## Beispiel: Raute in `../src/data/Bilder Sakal & Rahmat/20180423_153226.jpg`

Die gelbe Fläche wird in Schritt 5 gefunden. Mit der früheren Eckentoleranz `0.07` vereinfachte Schritt 6 sie zu **fünf statt vier Ecken**. Mit `shape.corner.tolerance=0.10` sind es vier. Danach wurden bei der früheren Grenze `detail.yellow.brightness.min=0.40` nur etwa **2 %** der Innenpixel als Gelb erkannt; mit `0.35` sind es **43 %**. Beide Werte sind nach dem Vergleich aller 120 Bilder nun gespeichert. Gelbe Warnschilder mit dunklem Symbol werden zusätzlich durch `detail.yellow.interior.dark.max=0.10` begrenzt. Die vollständige Bildauswertung steht in [schildauswertung.md](schildauswertung.md).

## In welcher Reihenfolge einstellen?

Ändere zunächst jeweils **einen** Wert und vergleiche dasselbe Bild vor und nach **Anwenden** in der Zeitleiste. Sonst lässt sich eine Verbesserung schwer zuordnen. Schritt 9 zählt zusätzlich, wie viele Kandidaten wegen Form/Ausrichtung, fehlendem Innenhinweis oder einer nicht passenden Kombination unbestimmt bleiben.

| Problem | Zuerst prüfen | Wirkung und mögliche Nebenwirkung |
| --- | --- | --- |
| Schild fehlt schon in Schritt 2 | `red.*` bzw. `yellow.*` | Weniger Mindest-Sättigung oder -Helligkeit findet blasse bzw. dunkle Farben; mehr Hintergrund wird ebenfalls weiß. |
| Schild ist in Schritt 2 sichtbar, verschwindet in Schritt 5 | `area.min.pixels`, `area.image.divisor` | Kleinere Mindestfläche lässt kleine Regionen durch; sie erhöht auch die Zahl der Störbereiche. Ein **größerer** Divisor senkt die bildgrößenabhängige Mindestfläche. |
| Rand ist unterbrochen oder mit Umgebung verbunden | `morphology.radius` | Ein größerer Radius schließt Lücken, verbindet aber leichter Objekte. Radius 1 bedeutet 3×3. |
| Ecken/Form stimmen in Schritt 6 nicht | `shape.corner.tolerance`, `shape.min.side` | Größere Toleranz entfernt mehr Ecken; sehr große Werte können Achtecke zu Vierecken vereinfachen. |
| Dreiecksausrichtung bleibt offen | `orientation.leg.difference.max`, `classification.horizontal.degrees` | Größere Toleranzen erlauben schrägere oder unregelmäßigere Formen und erhöhen zugleich Fehlzuordnungen. |
| Innenfläche in Schritt 8 wird nicht erkannt | `detail.min.side`, `detail.interior.scale`, die `detail.*.threshold.*`- und `detail.*.interior.*`-Werte | Kleinere Ausschnitte oder großzügigere Farbanteile helfen bei entfernten Schildern; Bildrauschen wird relevanter. |
| STOP-Schrift bleibt unbestimmt | `detail.stop.*`, `detail.stop.fallback.*` | Die Ersatzregel kann bei dichtem rotem Achteck und heller Innenzeichnung auch unscharfe oder kleine Schrift erfassen; sie ist keine Buchstabenerkennung. |
| Gelbes Rautenschild wird nicht klassifiziert | `detail.yellow.brightness.min`, `detail.yellow.interior.min`, `detail.yellow.interior.dark.max`, `classification.diamond.*` | Kleinere Gelb- und Helligkeitsgrenzen helfen dunklen Rauten. Die Dunkelgrenze schließt gelbe Schilder mit schwarzem Symbol aus. Mindestens drei diagonale Kanten müssen zur Raute passen. |
| Rotes Kreuzungsdreieck wird falsch zugeordnet | `detail.priority.cross.*` | Die dunklen Pixel müssen einen Mittelsteg und einen Seitenarm bilden; die Werte sind für kleine oder schmale Schilder getrennt einstellbar. |

Die Datei enthält auch die Einstellungen für die gelbe Innenfarbe, die relative Helligkeitsanalyse und die kleinen hellen Schriftregionen. Ihre Kommentare nennen die Bedeutung direkt am Wert. `src/detection/RecognitionSettings.kt` liest und prüft die Datei; die übrigen Kotlin-Dateien enthalten die Rechenschritte und deren Erläuterung.

## Wichtige Grenze

Ein Grenzwert behebt keinen fehlenden Farbbereich, eine mit dem Hintergrund verschmolzene Kontur oder unleserliche Schrift in jedem Bild. Für Qualitätsvergleiche solltest du Bilder mit bekannten Soll-Schildern verwenden und sowohl richtige Treffer als auch Fehlalarme notieren. Das kleine STOP-Schild in `bva_schilder/bilder/stop1.png` bleibt trotz niedrigerer Mindestfläche unerkannt; eine niedrigere Schriftgrenze allein hilft dort nicht zuverlässig.
