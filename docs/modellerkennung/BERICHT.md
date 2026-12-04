# Parametervergleich für die Präsentation

Auf den 120 Präsentationsbildern hat die Gaußpyramide mit gerichtetem Hausdorff-Abstand den höchsten gemessenen F1-Wert erreicht. Der Vergleich verwendet 101 einzeln markierte Schildpositionen. Für jedes Schild muss die Klasse stimmen und die Überlappung zwischen Modellbox und Handmarkierung (IoU) mindestens 0,30 betragen. Jede Box wird höchstens einmal zugeordnet. Zusätzliche Meldungen zählen als Fehlalarme. Das Klasseninventar enthält vier weitere kleine oder uneindeutige Schilder ohne Referenzbox. Sie können bei der räumlichen Auswertung keinen Treffer erzielen.

| Einstellung | Korrekt lokalisiert | Zusätzliche Meldungen | Verpasst | Präzision | Trefferquote | F1 |
|---|---:|---:|---:|---:|---:|---:|
| Bisherige Modellparameter, 540 px, Closing an, Dice 0,55 / 0,65 | 65 | 9 | 36 | 87,8 % | 64,4 % | 0,743 |
| Neue Voreinstellung, 720 px, Closing aus, Dice 0,53 / 0,77 | 72 | 6 | 29 | 92,3 % | 71,3 % | 0,804 |

Die Ausgangszeile beschreibt die bisherige **Modellmethode**. Der historische Eckenzähler auf `master` verwendet eine andere Pipeline.

## Welche Werte gelten?

| Schritt | Startwert und Bedeutung |
|---|---|
| Arbeitsbild | Längste Seite bis 720 px, kleine Bilder behalten ihre native Größe |
| Farbfenster | Rot 332–360° oder 0–22°, Gelb 30–67°. Für beide S ≥ 0,30 und V ≥ 0,18 |
| Farbregionen | Closing aus, im Fenster zuschaltbar. 8er-Nachbarschaft, Mindestfläche 0,014 % der Arbeitsbildfläche |
| Form | Gaußpyramide und gerichteter Hausdorff-Abstand; größter tolerierter Modell-Kanten-Abstand 11,5 % der Modellbreite, mit mindestens 1,4 Pixeln Toleranz |
| Detailentscheidung | STOP-Schrift bei Dice ≥ 0,53 und Vorfahrtsymbol bei Dice ≥ 0,77 |

Die etwas niedrigere STOP-Grenze lässt mehr unscharfe Schriften zu. Das Vorfahrtsymbol verlangt eine deutlich bessere Übereinstimmung. Eine einzige gemeinsame Dice-Grenze würde diese beiden Entscheidungen unnötig koppeln. Die tolerantere Randprüfung für ausgewaschene Vorfahrt-gewähren-Zeichen bleibt von den HSV-Grenzen der ersten Suche getrennt.

## Versuchsaufbau

1. **Grobsuche:** 600 Kombinationen aus Bildkante (360, 540, 720 px), Closing an/aus, Raster/Pyramide, Hausdorff/Abdeckung und fünf Grenzwerten je Symbol. Bildvorbereitung und Konturvorschläge werden dort wiederverwendet, wo sie für mehrere Grenzwerte identisch sind. Die binären Detailentscheidungen fallen vor der Zusammenführung von Doppelmeldungen.
2. **Feinsuche:** Weitere Größen und Dice-Grenzen um die beste Variante. Grob- und Feinsuche ergeben zusammen 699 unterschiedliche Kombinationen. Die zugehörigen Rohwerte stehen in [parameter.tsv](parameter.tsv).
3. **Farbe und Fläche:** Beim besten Formvergleich wurden drei feste HSV-Fenster und drei relative Mindestflächen (0,007 %, 0,014 %, 0,028 %) kombiniert. Das Standardfenster mit 0,014 % blieb vorn. Die Kombination mit 0,028 % sparte einen Fehlalarm und verlor einen richtigen Treffer. [Alle neun Messungen](farbvergleich.tsv)

F1 gewichtet Präzision und Trefferquote gleich. Bei Gleichstand entscheiden zuerst weniger Fehlalarme und dann die kleinere Arbeitsbildkante. Die Abstimmung erfasst die genannten Parameter. Weitere Werte wie die Canny-Schwellen blieben fest.

## Wie belastbar ist das Ergebnis?

Zur Kontrolle wurde jeweils eine von sieben Bildserien bei der Parameterwahl ausgelassen. Die Auswahl auf den übrigen Serien ergab auf den jeweils ausgelassenen Bildern insgesamt **69 Treffer, 8 zusätzliche Meldungen und 32 verpasste Schilder** (F1 0,775). Die Serie `bva_schilder` blieb mit 7 von 15 lokalisierten Schildern besonders schwierig. Fotos aus den `signs`-Ordnern zählen gemeinsam als Serie. Gruppen mit bytegleichen Kopien werden zusammengeführt. [Ergebnisse je Serie](serienkontrolle.tsv)

Diese Kontrolle nutzt denselben Präsentationsbestand. Auch die Grenzen der Feinsuche wurden anhand dieses Bestands gewählt. Die Werte beschreiben die untersuchten Fotos; Aufnahmen aus einer neuen Quelle können andere Ergebnisse liefern. [Bildinventar](reference.tsv) · [Referenzboxen](boxes.tsv) · [Ergebnisse je Bild und Suchvariante](results.tsv)

## Kontrolllauf vor der ergänzenden Suche über die helle Dreiecksfläche

Nach dem Setzen der Startwerte lief die reguläre Erkennung für alle vier Kombinationen aus Konturmaß und Suche auf allen 120 Bildern. Die Standardvariante meldete insgesamt 78 Schilder. Innerhalb desselben Bildes ergeben sich, nur nach Klasse und Anzahl gezählt, folgende Werte:

| Typ | Erwartet | Klasse richtig | Zusätzliche Meldungen |
|---|---:|---:|---:|
| STOP (206) | 44 | 29 | 4 |
| Vorfahrt (301) | 12 | 10 | 1 |
| Vorfahrtstraße (306) | 23 | 17 | 0 |
| Vorfahrt gewähren (205) | 26 | 16 | 1 |

Bei STOP fehlen 15 der 44 Einträge. Kleine oder unscharfe Schriften bleiben damit ein wichtiger Fall für die nächste Verbesserung. Der räumliche Vergleich oben ist strenger als die klassenweise Zählung und verwendet die 101 lokalisierten Referenzen.

Im Kontrolllauf bestätigten sich die **72 von 101 Boxentreffer**. Der Median für Suche und Innenprüfung betrug bei der Voreinstellung 68 ms pro Bild. Einlesen und gemeinsame Kantenvorbereitung sind darin nicht enthalten.

## Kontrolllauf mit ergänzender Suche für Zeichen 205

Bei einem hellen, nach unten schmaler werdenden Innenbereich prüft die Suche die Dreieckskontur im Canny-Bild. Danach vergleicht sie im Original auf allen drei Seiten warme Randpixel mit benachbarten Innenpixeln. So kann auch ein bräunlicher Rand bei teilweise verdeckter Spitze zur Erkennung beitragen.

Auf denselben 120 Fotos erreicht die Standardvariante jetzt 74 von 101 räumlich zugeordneten Referenzboxen, bei 6 zusätzlichen Meldungen und 27 verpassten Boxen. Zuvor waren es 72 zugeordnete Boxen. Auf Bild B melden alle vier Suchvarianten Zeichen 301 und Zeichen 205 an getrennten Positionen. Der Vergleich nutzt den Entwicklungsbestand. Die [Ergebnisse je Bild](results.tsv) enthalten den aktualisierten Lauf.
