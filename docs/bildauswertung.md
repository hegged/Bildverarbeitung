# Auswertung der Testbilder

**Historischer Zwischenstand:** Diese Auswertung benutzte vorläufige Dateinamen-Labels und ältere Grenzwerte. Die aktuelle visuelle Sichtung aller 120 Bilder mit den neuen Messwerten steht in [schildauswertung.md](schildauswertung.md).

## Vorgehen

Alle 120 Bilddateien unter `src/data` wurden mit dem normalen Ladepfad (einschließlich EXIF-Ausrichtung) und der vorhandenen Erkennung in ihrer gespeicherten Auflösung verarbeitet. Bei 87 Bildern deutet der Dateiname auf einen der vier gesuchten Schildtypen oder auf ein Gegenbeispiel hin. Diese Angabe wurde als **vorläufiger Solltyp pro Bild** verwendet. Die anderen 33 Bilder wurden gesondert geprüft; ihre Dateinamen liefern keinen sicheren Solltyp. Die vollständigen Ausgaben stehen in [bildauswertung.csv](bildauswertung.csv).

Die Zählung sagt, ob der erwartete **Typ irgendwo im Bild** ausgegeben wurde. Sie prüft nicht automatisch, ob die Markierung auf dem richtigen Schild liegt oder ob jedes Schild im Bild gefunden wurde. Einzelne zusätzliche STOP-Treffer der Bilder ohne Solltyp wurden visuell geprüft.

## Ergebnis

| Einstellung | Bilder mit erwartetem Typ (von 69) | Davon STOP (von 28) | Gegenbeispiele mit irgendeiner Zuordnung (von 18) |
| --- | ---: | ---: | ---: |
| Vorher, STOP-Grenze 0.78 | 25 | 9 | 7 |
| Gewählt, STOP-Grenze 0.54 | 35 | 19 | 7 |
| Nach Korrektur der Vorfahrtsstraße | 37 | 19 | 7 |

Die zehn durch die erste Abstimmung zusätzlich getroffenen, benannten Bilder sind ausschließlich STOP-Bilder. Auf vier Bildern ohne Solltyp erscheint ebenfalls erstmals STOP; die Bilder zeigen tatsächlich STOP-Schilder. Bei dieser ersten Abstimmung blieben die übrigen Parameter wie zuvor.

## Nachtrag: Vorfahrtsstraße

Die Markierungen für die gelbe Raute in `signs4/vfs_07.jpg` und `Verkehrsschilder/Vorfahrtsstraße2.jpg` waren schon vorhanden. Die Innenprüfung maß jedoch nur 0,35 beziehungsweise 0,50 Gelbanteil und verwarf beide gegen die frühere Grenze 0,60. Mit `detail.yellow.interior.min=0.34` werden beide am tatsächlichen Schild erkannt. Eine neue Mindestgröße von 4 % der kürzeren Bildkante und die Prüfung auf ein vollständig sichtbares Viereck verhindern kleine oder am Rand abgeschnittene Fehlkandidaten.

Bei den 14 anhand des Dateinamens erwarteten Vorfahrtsstraßen-Schildern steigt die Zahl der Bilder mit diesem Typ von 6 auf 8. Auf den übrigen 73 benannten Bildern sinkt die Zahl der fälschlich als Vorfahrtsstraße markierten Bilder von 3 auf 0. Von den 33 Bildern ohne Solltyp erhalten keine zusätzlichen Bilder eine Vorfahrtsstraßen-Zuordnung. Die drei verschwundenen Fehlmarkierungen lagen in `mr/mr/stop_8.jpg`, `signs/false_08.jpg` und `Verkehrsschilder/Stop1.jpg`.

Ein überbelichtetes Schild in `signs4/vfs_06.jpg` bleibt unerkannt, weil die gelbe Farbfläche bereits vor der Innenprüfung zerfällt. Die sehr kleinen Rauten in der Gruppe `bva_schilder` scheitern weiterhin in früheren Schritten. Diese Fälle brauchen eine Verbesserung der Bild- oder Formanalyse; ein noch niedrigerer Gelbanteil allein wäre auf den vorhandenen Gegenbeispielen fehleranfällig.

## Verglichene Einstellungen

- STOP-Ähnlichkeit 0.65, 0.60, 0.55, 0.54, 0.50 und 0.45: 0.50 findet mehr STOP-Bilder, erzeugt aber auf einem Bild mit Vorfahrtsstraße eine falsche STOP-Zuordnung. Bei 0.45 kommt eine weitere falsche Zuordnung auf einem „Vorfahrt achten“-Bild hinzu. 0.54 erhält zwei zusätzliche benannte STOP-Treffer gegenüber 0.55, ohne diese beobachteten Fehler.
- Mindestkante der Detailprüfung 12 statt 20 Pixel: ein zusätzlicher erwarteter Typ, aber auch ein neuer Treffer auf einem Gegenbeispiel und weitere falsche Typen. Deshalb bleibt 20.
- Eckentoleranz 0.08, 0.09 und 0.10 statt 0.07: mehr Treffer, zugleich mehrere zusätzliche falsche Typen. Deshalb bleibt 0.07.
- Mindestfläche 32 statt 64 Pixel und Bildgrößenfaktor 100000 statt 50000: kein zusätzlicher erwarteter Bildtreffer, aber 5557 zusätzliche Kandidaten über 87 Bilder und eine neue falsche STOP-Zuordnung. Deshalb bleiben 64 und 50000.

## Grenzen

Die vorhandene Erkennung verpasst weiterhin viele kleine, unscharfe oder teilweise verdeckte Schilder. Beispielsweise ist das STOP-Schild in `bva_schilder/bilder/stop1.png` nur ungefähr 25 × 36 Pixel groß; der Bereich wird gefunden, aber die Schrift liefert keinen belastbaren Vergleich. Bei sieben der 18 benannten Gegenbeispiele wird weiterhin ein gesuchter Schildtyp ausgegeben. Beides lässt sich durch die getesteten Grenzwerte allein nicht zuverlässig beheben. Für eine belastbare Messung der tatsächlichen Erkennungsqualität wären pro Bild manuell geprüfte Schildpositionen und Typen nötig; die jetzige Auswahl wurde zudem auf denselben Bildern abgestimmt.
