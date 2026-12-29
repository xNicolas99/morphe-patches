# Fehlercodes für Samsung Keyboard ab dev.16

In **Morphe → Fehlerprotokoll → Technische Details** nach `[HB-` suchen. Auch beim Abbruch in einem abhängigen Patch kann der Code erst unter `Caused by` stehen. Der Code benennt die fehlgeschlagene Prüfung. Der Text dahinter enthält Einzelheiten, zum Beispiel die erkannte Buildnummer, eine fehlende Farbe oder den Namen eines zweiten Designs.

Für Rückfragen genügen Code und Meldung, Patchversion, Buildnummer und gewählte Schalter. ZIP-Dateien, private Speicherpfade und Schlüssel bleiben auf dem eigenen Gerät.

## Paste clipboard images

Beim Patchen erscheint der Code im Morphe-Protokoll. Ab dev.22 in der Tastatur die Überschrift **Zwischenablage** gedrückt halten und zu **Lokale Diagnose** gehen. Die Meldungen gelten für das aktuelle Eingabefeld und enthalten keine Bildinhalte. Samsung übernimmt Bildeinträge asynchron. Die Diagnose kann die tatsächliche Anzeige im Samsung-Raster nicht bestätigen.

| Code | Was wurde erkannt? | Was hilft? |
|---|---|---|
| HB-CL-001 | Der Eintrag für die Anwendung fehlt im Manifest. | Original-APK prüfen. |
| HB-CL-101 / 102 | Kein Bild vorhanden oder als sensibel gekennzeichnet. Die Bilddiagnose erfasst den temporären Knopf für vertraulichen Text nicht. | Ein unkritisches Bild über „Bild kopieren“ testen. |
| HB-CL-103 | Leserecht für das kopierte Bild fehlt. | Bild erneut kopieren und direkt das Chatfeld öffnen. |
| HB-CL-104 / 105 | Format ungeeignet oder Bildquelle nicht erreichbar. | Einzelnes PNG oder JPEG aus einer anderen App testen. |
| HB-CL-106 / 108 | Eingabefeld unterstützt das Format nicht oder die App hat das Bild abgelehnt. | In einem bildfähigen Chatfeld testen. |
| HB-CL-107 | Bild oder Eingabefeld hat gewechselt. | Auswahl im gewünschten Chat wiederholen. |
| HB-CL-109 / 203 | Bild ist bereit oder wurde lokal gespeichert. | Zwischenablage öffnen und im Verlauf das Bild auswählen. |
| HB-CL-201 / 202 | Speichern fehlgeschlagen oder Verlauf voll. | Leserecht, Größe, freien Platz und angeheftete Bilder prüfen. |
| HB-CL-301 | Die Tastatur kann die gespeicherte Ordnerfreigabe nicht mehr nutzen. | Bei „Screenshots automatisch erkennen“ auf „Aus“ tippen und den lokalen Screenshot-Ordner erneut wählen. |
| HB-CL-302 | Die Aufnahme ist noch nicht lesbar. | Speichervorgang abwarten und die Zwischenablage erneut öffnen. |
| HB-CL-303 | Keine aktuelle Aufnahme in der freigegebenen Quelle gefunden. | Im Screenshot-Ordner prüfen, ob der neue Screenshot bereits gespeichert ist. Öffnen der Zwischenablage löst eine neue Prüfung aus. |
| HB-CL-304 | Die Übergabe des Screenshots an Samsung ist ohne gemeldeten Fehler zurückgekehrt. | Die Speicherung im Raster erfolgt asynchron. Fehlt das Bild weiterhin, diesen Code zusammen mit der Patchversion melden. |
| HB-CL-305 | Screenshot erkannt, Übergabe noch offen. | Die Tastatur versucht es bei vorübergehenden Fehlern erneut. Den Verlauf noch einmal öffnen. |
| HB-CL-306 | Weder Fotozugriff noch eine nutzbare Ordnerfreigabe. | Fotozugriff oder die Freigabe des Screenshot-Ordners prüfen. |
| HB-CL-307 | Screenshot-Erkennung deaktiviert. | In den Bildoptionen „Screenshots automatisch erkennen · Aus“ antippen. Ab dev.26 schaltet dies „Screenshot in Zwischenablage“ in der gepatchten Tastatur mit ein. Das geschützte Fenster schließen und einen neuen Test-Screenshot machen. |
| HB-CL-308 | Screenshot erkannt, keine Übergabe vorgesehen. | Der Schalter „Samsung-Zwischenablage“ wirkt nur auf neue Einträge. |
| HB-CL-309 | Eine verwaltete Einstellung blockiert die Änderung oder die Vorgabe konnte nicht geprüft werden. | Bei einem verwalteten Gerät die Vorgaben für die Zwischenablage und die Tastaturleiste prüfen lassen. |
| HB-CL-310 | Android gewährt nur Zugriff auf ausgewählte Fotos. | Bei „Screenshots automatisch erkennen“ auf „Aus“ tippen und nur den lokalen Screenshot-Ordner freigeben. |
| HB-CL-311 | Eine gültige Startzeit für die Erkennung fehlt. | Zum Neustart auf „Aus“ tippen. Außerhalb des Dialogs eine neue Aufnahme machen. |
| HB-CL-312 | Android hat eine Medienabfrage trotz gemeldeter Fotoberechtigung abgelehnt. | Den Zugriff für die aktive Tastatur prüfen und die Zwischenablage erneut öffnen. |
| HB-CL-313 | Der neueste Screenshot ist größer als 12 MiB, hat mehr als 32 Megapixel oder ein unpassendes Format. Die Tastatur überspringt ihn. | Einen kleineren Ausschnitt aufnehmen oder das Bild aus der Galerie teilen. |
| HB-CL-314 | Screenshot übergeben, aber keine Anbieterprüfung in der APK lässt eigene Aufrufe der Tastatur zu. Samsung lehnt das Bild vermutlich ab. | Beim Patchen zusätzlich „Enable non-One UI ROM support“ auswählen. |
| HB-CL-401 | Tastaturfenster nicht verfügbar. | Tastatur erneut öffnen. |

## Kosmic Shimmer

| Code | Was wurde erkannt? | Was hilft? |
|---|---|---|
| HB-KS-001 | APK-Metadaten ließen sich nicht lesen. | Original-APK erneut lokal auswählen. |
| HB-KS-002 | Version oder Buildnummer weicht ab. | Samsung Keyboard 5.9.40.75, Build **594075400**, **134.890.556 Byte** aus dem Speicher wählen. Die Variante 594075300 trägt denselben Versionsnamen. |
| HB-KS-003 | Ein anderes Design ändert denselben Hintergrund. | **Pure black theme** und **Frosted glass** ausschalten. |
| HB-KS-010 / 011 / 012 | Design, Leuchtfarbe oder Effekt ungültig. | Am Zahnrad die jeweilige Option erneut wählen. |
| HB-KS-013 | Ungültige Leuchtdauer. | 60 bis 300 ms wählen. Standard ist 140 ms. |
| HB-KS-014 | Die Patchoptionen sind nicht lesbar. | Quelle aktualisieren, Designoptionen zurücksetzen. |
| HB-KS-020 | Fehler beim Verarbeiten von `res/values/colors.xml`. | Originaldatei und freien Speicher prüfen. |
| HB-KS-021 / 022 | Ein Farbname ist doppelt oder Farben fehlen. | Unveränderte Original-APK wählen. Der Fehler nennt ein Beispiel. |
| HB-KS-030 / 031 / 032 | Die Tastenansicht lässt sich nicht lesen, die Klasse fehlt oder ihre Methode ist nicht eindeutig. | Original-Build prüfen, zusätzliche Designpatches abwählen. |
| HB-KS-033 | Die Zeichenroutine hat eine abweichende Struktur. | Unveränderte APK wählen. Bei gleichem Build den Code melden. |
| HB-KS-040 / 041 / 042 | Die Erweiterung ist nicht lesbar, der Aufruf oder die Konfiguration fehlt. | Signierte Quelle neu laden. Doppelte Quellen ausschließen. |
| HB-KS-050 / 051 | Der Aufruf lässt sich nicht einfügen oder die Abschlussprüfung schlägt fehl. | Original-APK und Patchversion prüfen. Falls nötig das Design vorübergehend abwählen. |
| HB-KS-061 | Der Code für die Verfügbarkeit des Menüpunkts „Theme“ weicht ab. | Build 594075400 aus dem Speicher wählen. |
| HB-KS-062 | Der Hinweis zur Theme-Auswahl weicht ab. | Änderungen durch weitere Designpatches ausschließen und die Original-APK prüfen. |
| HB-KS-063 | Die Fokusprüfung der Theme-Seite weicht ab. | Den Original-Build und die Patchversion prüfen. |
| HB-KS-064 | Die Änderung für den Dunkelmodus konnte nicht bestätigt werden. | Die im Protokoll genannte Stelle zusammen mit der Patchversion melden. |
| HB-KS-070 | Die Farbvarianten konnten nicht angelegt werden. | Originaldatei wählen und andere Designpatches ausschließen. |
| HB-KS-071 / 072 | Ein dunkles Samsung-Design fehlt, ist doppelt oder verweist auf zu wenige erwartete Farben. | Build 594075400 verwenden. Den genannten Stil und die Patchversion melden, falls der Fehler bleibt. |
| HB-KS-080 | Die Erweiterung für die Designauswahl fehlt. | Die signierte Patchquelle aktualisieren. |
| HB-KS-081 / 082 | Die Theme-Seite weicht ab oder die Auswahl konnte nicht eingefügt werden. | Original-APK und zusätzliche Designpatches prüfen. |
| HB-KS-083 / 084 | Der Aufbau oder Wechsel der Tastaturfarben weicht ab. | Build 594075400 prüfen. Bei gleichem Build den Code melden. |
| HB-KS-085 / 086 | Die Aktualisierung der offenen Tastatur fehlt oder konnte nicht bestätigt werden. | Patchquelle aktualisieren, Original-Build und Code angeben. |
| HB-KS-092 | Die Grafiken ließen sich nicht schreiben. | Speicherplatz und Lesbarkeit der APK prüfen. |
| HB-KS-093 / 094 | Eine Grafik fehlt oder hat kein gültiges WebP-Format. | Die signierte Quelle aktualisieren und die genannte Datei melden. |
| HB-KS-095 | Ein gleichnamiges Motiv liegt schon in der APK. | Unveränderten Build 594075400 verwenden. |

**HB-KS-096** meldet einen Fehler beim Einsetzen der Hintergrundebenen, **HB-KS-097** eine nicht verfügbare Akkustatistik. Tastatur nach dem Entsperren neu öffnen.

Nach der Installation bezeichnet **HB-KS-090** im Android-Protokoll einen Fehler beim Einfügen der Bedienelemente. **HB-KS-091** auf der Theme-Seite meldet, dass die Tastatur die Auswahl nicht speichern konnte. In beiden Fällen die Tastatureinstellungen erneut öffnen. Die App-Daten und privaten Pakete behalten.

## Sprachpakete und Emoji-Schrift

| Code | Bedeutung und nächster Schritt |
|---|---|
| HB-LP-001 / 002 | Die Modellsuche passt nicht zum Build. Die oben genannte Original-APK wählen. Das kann vor der Prüfung des Designs passieren. |
| HB-LP-003 / 004 / 005 | Auswahl der Sprach-ZIP, Samsung-Sprachkatalog oder Dateizugriff prüfen. |
| HB-ZP-001 bis 018 | Die Meldung nennt die abgelehnte Eigenschaft des Spracharchivs. Bei 003 doppelte Sprachen entfernen und höchstens 16 Pakete wählen. Bei 004 die Auswahl auf höchstens 128 MiB vor dem Packen reduzieren und die Einzelgrößen prüfen. Bei 015 die ZIP erneut übertragen. Diese Grenzen gelten für den Import beim Patchen. |
| HB-EM-001 | Die Zeichenroutinen für die Emoji-Vorschau passen nicht zur erwarteten APK. |
| HB-EM-002 bis 005 | Auswahl, Zugriff oder Größe der Emoji-ZIP prüfen. |
| HB-EM-006 | Die gewählte ZIP enthält die Installations-APK des Galaxy-Helfers. Den Export `Honeyboard-Emojis.zip` wählen. |
| HB-EM-007 / 008 | Falscher Inhalt oder defektes Archiv. Für die Schrift eine ZIP mit genau einer `emoji.ttf` wählen. Gemeinsame Sicherungen im Honeyboard Manager einlesen. |
| HB-MG-001 bis 004 | Der Manager konnte Sprachkatalog oder Manifest nicht verarbeiten. Build und Speicherplatz prüfen. |

## Weitere Prüfungen

Die Kürzel UI, SA, PK und AP stehen für die One-UI-Anpassung, Systemzugriffe, Paketnamen und App-Namen. LS, SC, LD und PT betreffen Vorschläge und Spracheinstellungen. GF und PR betreffen GIFs und Datenschutz. SB, SS, SH, SW, FT, FG, VI und VD betreffen SBoard, Darstellung und Spracheingabe. Beispiel für HB-UI-002 ist eine zu kleine Zahl von SPR-Grafiken in der APK.

## Abbruch ohne HB-Code

Die Codes stammen aus den Prüfungen der Tastaturpatches. Morphe kann schon beim Laden von Quelle, Optionen oder APK scheitern. Auch Fehler beim anschließenden DEX- oder Ressourcenbau, bei der Signatur sowie ein von Android beendeter Prozess liegen außerhalb dieser Prüfungen. In solchen Fällen sind die letzte erfolgreiche Phase und die erste konkrete Fehlermeldung im Morphe-Protokoll wichtig. Samsungs Code 1004 beim Sprachdownload gehört zur laufenden Tastatur.
