# Sichtung und Messung aller 120 Bilder

## Bildliste und Messdaten

Ich habe die 120 Bilder aus `src/data` in Kontaktbögen betrachtet und die sichtbaren Zielschilder selbst eingetragen. [schildinventar.csv](schildinventar.csv) enthält für jedes Bild die sichtbaren Typen; mehrere Schilder stehen mehrfach. `KEINE` bedeutet: Im Bild ist nach der Sichtung keines der vier Zielmuster sicher zu sehen. Auffällige Fälle wie kleine, angeschnittene und verblasste Schilder sind dort vermerkt. Einige entfernte Schilder bleiben wegen ihrer geringen Auflösung visuell unsicher.

[schildauswertung.csv](schildauswertung.csv) enthält pro Bild die Ausgabe vor und nach der Anpassung, die Bildgröße, die Mindestfläche und die Kandidatenzahl. [kandidaten-messwerte.csv](kandidaten-messwerte.csv) enthält für **alle 1936 Kandidaten des neuen Laufs** Position, Fläche, Eckenzahl, Form, Hell-/Dunkel-/Gelbanteil, STOP-Ähnlichkeit und Zuordnung. Die Koordinaten beziehen sich auf das EXIF-korrigierte Originalbild. Ein Kandidat ist noch kein bestätigtes Schild; anhand von Bilddatei und Position lässt er sich mit dem Bild vergleichen.

Gemessen wurde jeweils mit dem normalen Ladepfad und den Originalpixeln. „Vorher“ bezeichnet den Wertesatz der Arbeitskopie vor dieser Auswertung. Im Projektordner lagen zwischenzeitlich andere, live gespeicherte Werte; deren separater Lauf ergab 28/38 STOP, 9/24 Vorfahrt achten, 10/11 rote Kreuzungsdreiecke und 3/23 Vorfahrtsstraßen. Vor allem `classification.diamond.diagonal.degrees=0` ließ dort fast keine Rauten passieren. Auf Wunsch wurde anschließend der unten geprüfte Wertesatz übernommen. Die Zahlen zählen einen Typ als Treffer, wenn er **irgendwo im Bild** ausgegeben wurde. Sie belegen daher noch nicht, dass die Markierung auf dem richtigen Schild liegt oder dass bei mehreren Schildern alle gefunden wurden. Die Werte wurden an denselben Bildern ausgewählt und gemessen; eine unabhängige Testserie steht noch aus.

## Ergebnisse nach Schildtyp

| Sichtbarer Typ | Bilder | Treffer vorher | Treffer jetzt | Bilder mit Fehlalarm vorher → jetzt |
| --- | ---: | ---: | ---: | ---: |
| STOP | 38 | 24 | 29 | 0 → 0 |
| Vorfahrt achten | 24 | 7 | 12 | 0 → 0 |
| „Vorfahrt“ (rotes Dreieck mit dunklem Kreuz) | 11 | 9 | 10 | 8 → 14 |
| Vorfahrtsstraße | 23 | 12 | 15 | 2 → 2 |

Die neue Mindestfläche lässt vor allem bei kleinen Bildern mehr Kandidaten zu: insgesamt 1506 → 1936. Das erhöht die Rechenarbeit. Die Bilanz beim roten Kreuzungsdreieck ist **kein eindeutiger Gewinn**, weil die bestehende Prüfung nur einen dunklen Symbolanteil misst. Andere rote Warnschilder mit dunklem Inhalt erfüllen dieselbe Bedingung. Die Klasse heißt im Programm „Vorfahrt“, obwohl das gezeigte Muster ein Kreuzungs-Warnschild ist; die Benennung sollte bei einer späteren fachlichen Überarbeitung geklärt werden.

## Welche Werte für welches Schild entscheidend sind

| Schild | Erforderliche Messung | Gewählter Wert | Beobachtung |
| --- | --- | --- | --- |
| Alle | Mindestfläche einer roten/gelben Region | `area.min.pixels=100`, zusätzlich `Bildpixel/5000` | In kleinen Straßenbildern war die alte feste Untergrenze 748 oft größer als das ganze Schild. |
| Alle Formen | Abstand, bis zu dem benachbarte Konturecken entfallen | `shape.corner.tolerance=0.10` | Die dunkle Raute in Bild 3 wird so zu einem Viereck statt zu fünf Ecken. |
| STOP | Ähnlichkeit heller Innenpixel zur STOP-Vorlage | `detail.stop.similarity.min=0.50` | Mehrere Grenzfälle um 0,52 passieren nun; Geometrie und Schriftregion müssen trotzdem passen. |
| Vorfahrt achten / rotes Kreuzungsdreieck | zulässiger Unterschied der Dreiecksschenkel | `orientation.leg.difference.max=0.20` | Ein verzerrtes Dreieck in Bild 92 hat nur noch eine plausible, schräg liegende Grundseite bei 0,08; 0,20 ermöglicht die richtige Spitze. |
| Vorfahrt achten | heller Innenanteil und dunkler Rest | `detail.light.interior.min=0.80`, `detail.light.interior.dark.max=0.03` | In mehreren kleinen Bildern entsteht weiterhin kein stabiler roter Dreiecksrand. |
| Rotes Kreuzungsdreieck | heller Grund und dunkles Symbol | `detail.dark.symbol.light.min=0.40`, Dunkelanteil `0.03..0.45` | Der Anteil allein unterscheidet Kreuz, Arbeiter, X und andere Symbole nicht zuverlässig. |
| Vorfahrtsstraße | gelbe Innenpixel: Mindesthelligkeit und Mindestanteil | `detail.yellow.brightness.min=0.35`, `detail.yellow.interior.min=0.34` | Bild 3 steigt bei der Helligkeitsgrenze 0,40 → 0,35 von etwa 2 % auf 43 % Gelbanteil. |
| Vorfahrtsstraße | maximaler Anteil dunkler Symbolpixel | `detail.yellow.interior.dark.max=0.10` | Das gelbe Warnschild in Bild 18 hatte 23 % dunkle Innenpixel und wird nun abgelehnt. |
| Vorfahrtsstraße | relative Größe und Rautenform | `classification.diamond.min.relative.side=0.04`, Winkelabweichung `15°` | Sehr kleine, schiefe, verdeckte oder am Rand abgeschnittene Rauten bleiben teils unerkannt. |

Die übrigen Grenzwerte stehen mit Erklärung im passenden Schildabschnitt von [erkennung.properties](../erkennung.properties). Die Schaltfläche **Einstellungen** erlaubt die Live-Anpassung; die drei für diese Auswertung zentralen Innen-/Dreieckswerte sind auch im Reiter „Wichtige Werte“ sichtbar.

## Codeprüfung und verbleibende Grenzen

- **Behoben:** Gelbanteil allein ließ andere gelbe Rauten mit dunklem Symbol als Vorfahrtsstraße passieren. Die Innenprüfung berücksichtigt jetzt zusätzlich `detail.yellow.interior.dark.max`. Der Ladepfad und die übrige Verarbeitung bleiben erhalten.
- **Festgestellt:** `area.min.pixels` wirkte bei kleinen Bildern überproportional streng. Die Untergrenze ist nun 100. In großen Bildern gilt weiter die bildgrößenabhängige Grenze.
- **Festgestellt:** Die bisherige Schenkeltoleranz 0,08 verwarf perspektivisch verzerrte Vorfahrt-achten-Dreiecke vor der Klassifikation. 0,20 hilft diesen Bildern, lässt aber mehr andere Warn-Dreiecke durch.
- **Weiter offen:** Die „Vorfahrt“-Klasse prüft kein konkretes Kreuzsymbol. Eine weitere bloße Grenzwertsenkung wäre angesichts der 14 Fehlalarmbilder nicht sinnvoll; dafür braucht es eine Symbolformprüfung oder einen trainierten Klassifikator.
- **Weiter offen:** Kleine STOP-Schilder wie `bva_schilder/bilder/stop1.png` und blasse/verdeckt gelbe Rauten wie `signs4/vfs_06.jpg` bleiben unerkannt. Bei manchen STOP-Bildern erscheint zwar ein rotes Achteck, aber keine ausreichend ähnliche Schriftregion. Abgeschnittene Rauten werden durch die Vollständigkeitsregel bewusst nicht zugeordnet.

Die frühere [bildauswertung.md](bildauswertung.md) verwendete Dateinamen als vorläufige Sollangabe und andere Einstellungen. Ihre Zahlen sind historisch und nicht mit dieser Sichtung gleichzusetzen.
