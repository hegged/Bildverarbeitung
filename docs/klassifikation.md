# Schritt 9 und 10 · Schildklassifikation und Ergebnis

Die hier genannten Winkeltoleranzen sind Ausgangswerte. Die aktuell verwendeten Grenzen stehen in `erkennung.properties` im Projektordner und können im Einstellungsfenster sofort angewendet werden.

## Datenfluss

Die Pipeline führt die Ergebnisse der Farbkomponenten, der Polygonform, der Objektorientierung und der Innenflächenanalyse pro Kandidat zusammen. `classifyCandidate` trifft eine nachvollziehbare Entscheidung; `classifyCandidates` zeichnet die zugeordneten Schilder auf eine Kopie des Originalbildes. Schritt 10 zeigt diese markierte Ansicht und die Anzahl der Zuordnungen. Das Originalbild und die Ausgaben der vorherigen Schritte werden nicht verändert.

## Entscheidungsregeln

| Schildtyp | Erforderliche Hinweise |
| --- | --- |
| STOP | Roter Achteckkandidat und STOP-ähnliche Schrift mit einer passenden Textrichtung aus Schritt 8. |
| Vorfahrt achten | Rotes Dreieck, ungefähr waagerechte obere Grundseite, Spitze nach unten und helle Innenfläche. |
| Vorfahrt | Rotes Dreieck, ungefähr waagerechte untere Grundseite, Spitze nach oben und dunkles Innensymbol. |
| Vorfahrtsstraße | Gelber Viereckkandidat mit gelber Innenfläche, ungefähr quadratischem Begrenzungsrahmen und diagonalen Kanten. Der vollständige Kandidat muss mindestens 4 % der kürzeren Bildkante breit und hoch sein. |

Für die Dreieckskandidaten gilt eine Winkeltoleranz von 15°. Andere Orientierungshypothesen aus Schritt 7 bleiben erhalten; die Klassifikation verwendet lediglich die im Bild ungefähr waagerechte Grundseite als zusätzlichen Hinweis. Fehlt ein erforderliches Merkmal oder widersprechen sich die Hinweise, bleibt der Kandidat **unbestimmt**. Solche Bereiche bekommen im Ergebnis kein Schildlabel.

Bei der Vorfahrtsstraße war die gelbe Fläche in einigen dunklen Fotos korrekt markiert, aber ihr gemessener Anteil lag mit 0,35 beziehungsweise 0,50 unter der bisherigen Grenze 0,60. Die neue Grenze 0,34 erkennt diese Rauten. Die relative Mindestgröße und die Forderung nach einer vollständig im Bild liegenden Raute verhindern, dass kleine oder angeschnittene gelbe Flächen dadurch zu Schildern werden. Beide Grenzwerte stehen in `erkennung.properties` und sind im Einstellungsfenster unter „Wichtige Werte“ erreichbar.

## Prüfung

Der Kotlin-Code wurde übersetzt. Synthetische Tests prüfen alle vier Regeln, widersprüchliche Hinweise, leere Eingaben und unveränderte Quellpixel. Die Tests für die Detailanalyse und die sechs geometrischen Prüfungen aus Schritt 7 liefen weiterhin erfolgreich; bei der älteren Schritt-7-Prüfung wurde nur ihre Erwartung an die inzwischen fertiggestellten Schritte 8 und 9 angepasst.

Bei einem Durchlauf aller zehn Schritte wurden die Markierungen zusätzlich visuell kontrolliert. In `src/data/Verkehrsschilder/Stop1.jpg`, `VorfahrtAchten1.jpg` und `Vorfahrtsstraße1.jpg` wurde jeweils das tatsächlich sichtbare Schild passend markiert. Die Testläufe skalierten große Bilder auf höchstens 700 Pixel Kantenlänge. Die kleineren Beispiele `bva_schilder/bilder/stop1.png`, `achten1.png` und `vorfahrt_str1.png` ergaben mit den strengen Regeln keinen sicheren Treffer. Die Klasse „Vorfahrt“ ist synthetisch geprüft; für eine belastbare Aussage zu echten Bildern fehlt ein geeignet annotiertes Beispiel.

## Grenzen

Die Zuordnung ist eine regelbasierte Heuristik und keine trainierte Erkennung. Sie erbt Fehler der Farbfilterung, Konturvereinfachung und Detailanalyse. Insbesondere sehr kleine, verdeckte, gedrehte oder perspektivisch verzerrte Schilder können unbestimmt bleiben. Das kleine STOP-Schild in `stop1.png` erreicht schon im Schriftvergleich von Schritt 8 keinen Treffer; Schritt 9 erfindet daher keine STOP-Klasse. Für Qualitätskennzahlen wie Trefferquote und Fehlalarmrate braucht es annotierte Sollbilder über mehrere Aufnahmesituationen.
