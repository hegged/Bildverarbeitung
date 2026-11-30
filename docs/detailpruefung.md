# Schritt 8 · Innere Details und STOP-Schrift

Die hier genannten Grenzwerte sind Ausgangswerte. Alle veränderbaren Erkennungswerte stehen in `erkennung.properties` im Projektordner und können im Einstellungsfenster sofort angewendet werden.

## Stand und Datenfluss

Schritt 7 zur Objektorientierung ist auf `master` bereits vorhanden. Die Arbeit an `DetailsAndText.kt` lag lokal als nicht eingecheckte Änderung vor. Schritt 8 ist nun in `Detection.kt` eingebunden: Jeder Formkandidat wird mit seinen Orientierungshypothesen und den Pixeln des eingelesenen Originalbildes an `analyzeDetails` übergeben. Die Analyse verändert das Originalbild nicht. In der Timeline erscheinen ein Überblick und eine begrenzte Auswahl von Ausschnitten samt Detailmasken. Schritt 9 bleibt die noch offene Klassifikation.

## Verfahren

- Die Auswertung beschränkt sich auf die verkleinerte Polygon-Innenfläche; ein Ausschnitt unter 20 × 20 Pixeln oder ohne belastbare Geometrie bleibt unbestimmt.
- Pro Innenfläche werden helle, dunkle und gelbe Pixelanteile geschätzt. Die Helligkeitsgrenzen orientieren sich am 90. Perzentil des jeweiligen Ausschnitts, damit Schatten nicht pauschal als schwarze Symbole gelten.
- Bei roten Achteckkandidaten wird für jede vorhandene Orientierungshypothese ein weißes Schriftmuster mit zwei gerenderten STOP-Vorlagen verglichen. Translation und Größe werden vorher normalisiert. Erst ab einer Ähnlichkeit von 0,78 wird ein „STOP-ähnlicher“ Hinweis vergeben. Dies ist keine OCR und noch keine Schildklasse.
- Die Übersicht zeigt Hinweise und Anzahlen. Die Detailtafel zeigt höchstens 24 der größten Kandidaten; alle Kandidaten gehen in die Anzahlen ein.

## Prüfung und Grenzen

Der Kotlin-Code wurde übersetzt. Synthetische Prüfungen decken helle, dunkle und gelbe Innenflächen, ein deutliches STOP-Muster, leere Kandidatenlisten und unveränderte Quellpixel ab. Die vollständige Verarbeitung lief mit `stop1.png`, `achten1.png`, `vorfahrt_str1.png` und einem EXIF-korrigierten Foto durch alle zehn Schritte.

Das kleine STOP-Schild in `stop1.png` wird zwar als rotes Achteck gefunden, erreicht beim Vorlagenvergleich aber keinen Schrift-Treffer. Schwache Auflösung, weiße Randlinien, Perspektive und Schrifttyp können die Ähnlichkeit stark beeinflussen. Die Schwelle wurde deshalb nicht abgesenkt, um ungesicherte Treffer zu vermeiden. Auch die Hinweise für Innenflächen sind heuristisch; für verlässliche Schildklassen müssen Schritt 9 und Tests mit annotierten Bildern folgen.
