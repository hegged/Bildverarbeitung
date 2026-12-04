# Bildverarbeitung

In IntelliJ den Projektordner öffnen und in **src/Main.kt** das grüne Dreieck neben `main()` anklicken. Alternativ die gespeicherte Kotlin-Startkonfiguration **Bildverarbeitung** wählen. Das Arbeitsverzeichnis ist der Projektordner.

Wähle links ein Foto aus der Galerie. Das Original und die berechneten Verarbeitungsschritte erscheinen als anklickbare Vorschaubilder in der Zeitleiste. Zum gewählten Schritt siehst du die Messwerte. Im Ergebnis verknüpfen nummerierte Konturen die Schilder mit ihrer Einzelauswertung. Unter **Einstellungen** lassen sich Suchverfahren und Parameter vergleichen.

| Wo schaue ich nach? | Aufgabe |
|---|---|
| [Main.kt](src/Main.kt) | Bildeinträge sammeln und das Fenster starten |
| [ProcessingWindow.kt](src/display/ProcessingWindow.kt), [ModelStages.kt](src/display/ModelStages.kt) | Bedienelemente, Hintergrundverarbeitung und Ergebnisdarstellung |
| [ImageLoader.kt](src/display/ImageLoader.kt) | Originalbild laden und entsprechend den EXIF-Daten drehen oder spiegeln |
| [ColourStep.kt](src/detection/model/ColourStep.kt), [Denoise.kt](src/detection/model/Denoise.kt), [ConnectedComponents.kt](src/detection/model/ConnectedComponents.kt) | HSV-Masken, optionales Closing und 8er-Nachbarschaft mit relativer Mindestfläche |
| [Edges.kt](src/detection/model/Edges.kt), [ContourAndShape.kt](src/detection/model/ContourAndShape.kt) | Canny-Kanten und Formvergleich im Raster oder in der Gaußpyramide |
| [DetailsAndText.kt](src/detection/model/DetailsAndText.kt), [FadedGiveWay.kt](src/detection/model/FadedGiveWay.kt) | Innenflächen, verblasste Ränder, STOP-Schrift und Vorfahrtsymbol prüfen |
| [Detection.kt](src/detection/model/Detection.kt), [CandidateClassification.kt](src/detection/model/CandidateClassification.kt) | Verarbeitungsschritte verbinden, Konflikte und doppelte Meldungen behandeln |
| [RecognitionSettings.kt](src/detection/model/RecognitionSettings.kt) | Startwerte und gespeicherte Einstellungen für die Modellmethode |

Die bekannten Klassen unter `src/detection` und ihre Tests stehen weiter für den Vergleich mit der früheren Methode bereit. Das Fenster ruft für die neue Methode `detection.model` auf.

**Prüfen in IntelliJ:** Die Hauptfunktion in [Checks.kt](test/model/Checks.kt) startet die Modelltests. Als Programmargument öffnet `--ui-test` das echte Fenster und prüft die Zeitleiste. `--tune` wiederholt den Parametervergleich. `--evaluate` schreibt die Erkennungen der vier Suchvarianten und `--report` fasst sie zusammen. Messwerte und Grenzen stehen im [Prüfbericht](docs/modellerkennung/BERICHT.md).

Die vier Referenzgrafiken unter `resources/zeichen` stammen aus den veröffentlichten Abbildungen zu Zeichen 205, 206, 301 und 306 der StVO (BGBl. I 2013, Anlagen 2 und 3). Verwendet wurden die Rasterdateien 0520, 0550, 1410 und 1420 aus der [Gesetzessammlung](https://github.com/bundestag/gesetze/tree/77abca2ceea3b7b89ea70afb13b5dd55415eb124/s/stvo_2013). Die Kamerafarbschwellen werden empirisch festgelegt.
