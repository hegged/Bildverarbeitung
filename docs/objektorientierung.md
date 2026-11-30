# Schritt 7 · Objektorientierung der Schildkandidaten

Die Zahlen in diesem Dokument sind die Ausgangswerte. Die aktuell verwendeten Grenzen stehen zentral in `erkennung.properties`; Änderungen über **Einstellungen → Anwenden** gelten sofort, auch für das aktuell angezeigte Bild.

## Datenfluss

Der JPEG-Loader wertet beim Einlesen die EXIF-Orientierung aus und dreht oder spiegelt das gesamte Bild. Farbfilter, Zusammenhangskomponenten und Polygonanalyse arbeiten anschließend in diesem korrigierten Bildkoordinatensystem. Darin wächst x nach rechts und y nach unten.

Die Pipeline berechnet pro Farbkomponente eine `ShapeAnalysis` mit Formhinweis und geordneten Ecken. Schritt 6 zeichnet diese Daten, Schritt 7 verwendet dieselben Daten für die Objektorientierung. Die Ausschnitte stammen aus den Bounding Boxes im eingelesenen Originalbild. Rahmen, Konturlinien und Beschriftungen entstehen ausschließlich in den Vorschauen. Schritte 8 und 9 sind weiterhin Platzhalter.

## Geometrie

1. Erwartet werden drei Ecken für ein Dreieck, vier für ein Viereck und sieben bis neun für einen Achteck-Formhinweis. Doppelte Ecken werden verworfen. Aus Kreuzprodukten relativ zum ersten Eckpunkt entsteht die vorzeichenbehaftete doppelte Fläche `A₂`. Ihr Vorzeichen beschreibt den Umlaufsinn. Alle übrigen Ecken müssen auf der Innenseite jeder gerichteten Kante liegen. Als Mindestfläche gilt `|A₂| > 0,02 · s²`, wobei `s` die größere Ausdehnung der Ecken in x oder y ist. Die Schwelle entspricht einer Polygonfläche von über 1 % des Quadrats mit Seitenlänge `s`.
2. Für jede Dreieckskante `AB` wird die gegenüberliegende Ecke `C` als Spitze geprüft. Mit den euklidischen Abständen `a = |C − A|` und `b = |C − B|` gilt die Kante als plausible Grundseite, wenn sich die Schenkel um höchstens 8 % relativ zum längeren Schenkel unterscheiden, also `|a − b| / max(a, b) ≤ 0,08`. Eine plausible Kante ergibt eine eindeutige Hypothese. Bei mehreren plausiblen Kanten, etwa bei einem gleichseitigen Dreieck, bleiben alle erhalten. Bei keiner plausiblen Kante ist die Orientierung unbestimmt.
3. Bei Vierecken und Achteck-Formhinweisen bleibt jede beobachtete Kante eine mögliche Grundseite. Ein ideales Quadrat ergibt vier Richtungen im Abstand von 90°, ein reguläres Achteck acht Richtungen im Abstand von 45°. Die gespeicherten Winkel stammen aus den tatsächlich gemessenen Kanten. Ein Achteck-Formhinweis mit sieben oder neun Ecken ergibt entsprechend sieben oder neun Hypothesen.
4. Zu jeder Grundseite mit Kantenvektor `(dx, dy)` gehört die nach innen gerichtete Normale `n = sign(A₂) · (−dy, dx)`. Der Winkel `atan2(nₓ, −nᵧ)` wird in Grad im Bereich `[−180°, 180°)` angegeben. 0° zeigt im Bild nach oben, 90° nach rechts und −180° nach unten. Die Normale definiert bei einem eindeutigen Dreieck die Rotation `−Winkel`, sodass die Grundseite im Ausschnitt waagerecht liegt und die Spitze darüber sichtbar ist.

In der Timeline markieren cyanfarbene Linien die eindeutige Grundseite und die Strecke von deren Mitte zur Spitze. Orange zeigt die plausiblen Kanten und gegebenenfalls die zugehörigen Spitzen. Die Nummer ordnet Bildmarkierung und Ausschnitt einander zu. Ein Winkel über dem Ausschnitt bezeichnet die Lage vor der Korrektur, `n×` die Anzahl der Hypothesen und `?` eine unbestimmte Orientierung. Eindeutige Ausschnitte werden um ihre Mitte gedreht und durch bilineare Interpolation in die Vorschau eingepasst. Die übrigen Ausschnitte behalten ihren Winkel. Bei sehr vielen Kandidaten werden die Kacheln kleiner und ihre Beschriftungen können entfallen.

## Parameter, Alternativen und Grenzen

Die Flächenschwelle und die Schenkeltoleranz sind relative Heuristiken. Sie sind bei gleichförmiger Skalierung stabil und lassen kleine Abweichungen durch Rasterung zu. Perspektive, Beschnitt oder eine mit dem Hintergrund verschmolzene Maske können Seitenlängen und Formhinweis deutlich verändern. Schritt 7 übernimmt die konvexe Hülle und vereinfachten Ecken aus Schritt 6. Eine fehlerhafte Kontur kann somit auch einen geometrisch eindeutigen Winkel für einen falschen Kandidaten liefern.

Die längste Kante allein wäre als Grundseite unsicher. Bei einem hohen gleichschenkligen Dreieck können beide Schenkel länger als die Grundseite sein. Eine Hauptachsenanalyse könnte die dominante Achse eines länglichen Kandidaten liefern. Ihr Vorzeichen wäre ohne Zusatzinformation offen und bei rotationssymmetrischen Formen kann die Hauptachse selbst mehrdeutig sein. Bei gleichseitigen oder stark verzerrten Dreiecken können später innere Symbole oder eine explizite Annahme zur Kameralage helfen. Die Objektgeometrie aus Schritt 7 liefert dafür mögliche Orientierungen im Bild, unabhängig von der bereits angewandten EXIF-Korrektur. Die 2D-Drehung korrigiert keine perspektivische Verzerrung.

## Build und Tests

Projektstand Kotlin/JVM 2.4.10, Sprach- und API-Version 2.4, JVM-Ziel 1.8. Ausgeführt unter Windows mit JDK 21. Die Befehle werden im Repository ausgeführt. Unter Linux oder macOS ist der Klassenpfad mit `:` zu trennen.

```powershell
kotlinc src -jvm-target 1.8 -language-version 2.4 -api-version 2.4 -include-runtime -d out/Bildverarbeitung.jar
kotlinc test -classpath out/Bildverarbeitung.jar -jvm-target 1.8 -language-version 2.4 -api-version 2.4 -d out/Tests.jar
java '-Djava.awt.headless=true' -cp 'out/Bildverarbeitung.jar;out/Tests.jar' detection.CandidateOrientationTestKt `
    src/data/bva_schilder/bilder/achten1.png src/data/bva_schilder/bilder/vorfahrt1.png `
    src/data/bva_schilder/bilder/vorfahrt_str1.png src/data/Verkehrsschilder/Stop1.jpg
```

Der Build und sechs synthetische Prüffunktionen waren erfolgreich. Abgedeckt sind Bildrichtungen und schräge Winkel, Umlaufsinn und Eckreihenfolge, symmetrische und entartete Formen, die unveränderte Pixelquelle, gedrehte und ungedrehte Ausschnitte sowie die Timeline mit leerer Kandidatenliste.

Vier vorhandene Bilder liefen durch alle zehn Timeline-Schritte. Gezählt wurden sämtliche Farbkomponenten des jeweiligen Bildes.

| Bild | Eindeutig | Mehrdeutig | Unbestimmt |
| --- | ---: | ---: | ---: |
| `achten1.png` | 0 | 12 | 32 |
| `vorfahrt1.png` | 1 | 13 | 32 |
| `vorfahrt_str1.png` | 3 | 9 | 16 |
| `Stop1.jpg` | 8 | 37 | 62 |

Die Bildtests prüfen den Pipeline-Durchlauf und die Vorschau. In `achten1.png` erzeugt Schritt 6 beispielsweise keinen Dreieckshinweis. Für eine Bewertung der Erkennungsqualität wären annotierte Sollkonturen und Sollwinkel nötig.
