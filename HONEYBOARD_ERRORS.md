# Fehlercodes für Samsung Keyboard ab dev.16

In **Morphe → Fehlerprotokoll → Technische Details** nach `[HB-` suchen. Auch beim Abbruch in einem abhängigen Patch kann der Code erst unter `Caused by` stehen. Der Code benennt die fehlgeschlagene Prüfung. Der Text dahinter enthält Einzelheiten, zum Beispiel die erkannte Buildnummer, eine fehlende Farbe oder den Namen eines zweiten Designs.

Für Rückfragen genügen Code und Meldung, Patchversion, Buildnummer und gewählte Schalter. ZIP-Dateien, private Speicherpfade und Schlüssel bleiben auf dem eigenen Gerät.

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
