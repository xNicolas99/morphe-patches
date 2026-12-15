# Umsetzung und nächste Prüfschritte

## Stand der achten Vorschau

Die Erweiterungen in dev.11 betreffen nur die Tastatur und die Bereitstellung des Bundles. Die lokale Vorhersage berücksichtigt zwei Vorgängerwörter. Autokorrektur, persönliches Wörterbuch, ein direktes Mikrofon und das Einfügen kopierter Bilder sind einzeln wählbar. Die MPP ist signiert. Die [Original-APK 594075400](TESTING.md#original-apk-594075400) wurde gepatcht. Dev.4 beseitigt die rekursive Schließfolge und bietet Emoji 17 separat an. Dev.5 prüft die gemeinsamen Aufrufe der Emoji-Tabellen und meldet das Ergebnis beim Patchen. Dev.6 stabilisiert die lokale Vorschlagszeile und unterscheidet die Anfragen beim Code 1004. Dev.7 ergänzt den privaten Import eines deutschen Werksmodells und hält die Vorschlagsleiste beim Neustart eines Textfelds offen. Dev.8 ergänzt den privaten Import für die auf einem Galaxy beobachtete Struktur von `de_tf`. Dev.9 prüft den APK-Build vor der ZIP und unterstützt mehrere Sprachpakete in einem Export. Dev.10 ergänzt die koreanische Paketvariante mit einer .vf-Datei. Dev.11 nutzt den Sprachkatalog der Eingabe-APK sowie eine gemeinsame Strukturprüfung für Export und Import. Die native Vorhersage auf dem Zielgerät bleibt separat zu prüfen. Die Anbindung von Samsungs Leiste und Navigationsmikrofon ist optional. Die sichtbare Funktion und die selbstständige Übernahme von Screenshots auf HyperOS sind ungeklärt.

## Erledigter Entwicklungsumfang

| Schritt | Entscheidung | Prüfkriterium |
|---|---|---|
| 1. Vergleichsstand | Inventar zu `30489798`, Baseline mit getrenntem Buildverzeichnis und fixierten Werkzeugen. | 269 öffentliche Patches, 83 Erweiterungen, unveränderter Baseline-Katalog und zweimal identischer Hash. |
| 2. Samsung-Download | In der Basiskompatibilität nur die Fehlerbehandlung belassen. Layout-Freischaltung und Eingriff in die Warteliste getrennt abwählbar. XML-Resultate, Abbruch und Jobfehler trennen. | Keine vorweggenommene Ablehnung und kein neues persistentes Sperrflag. Regressionstests für XML, Präferenzen und Listenbesitzer. |
| 3. Lokale Ergänzung | Freie, reproduzierbare Wortlisten und Zusatzleiste im Tastaturfenster als eigener Patch. Keine Überschreibung der internen Samsung-Formate. | DE/EN-Treffer, Feldeinschränkungen, automatische Ersetzungen nur nach zusätzlicher Auswahl, Ressourcen nur bei Auswahl. |
| 4. Spracheingabe | Eigener Einstieg über Android-Textauswahl. Erkennungsdienst lokal, Mikrofon und Ergebnis nur auf Nutzeraktion. | Manifest, Paketabfrage und DEX geprüft. Gerätefreigabe erst nach Tests von Abbruch, Berechtigungsentzug und Flugmodus. |
| 5. Kompatibilität | Änderungen an Paketnamen, Sprüngen, Parametern, Fensterwechsel und Clipboard auf die identifizierten Pfade beschränken. Weitere Korrekturen nach [Befund](FINDINGS.md). | JVM- und Bytecode-Prüfungen sowie Manifestchecks für Originalpaket, separates Paket und SBoard. |
| 6. Verteilung | Fork-Metadaten, reproduzierbare MPP, lesende Build-Jobs und separater Vorschauzweig. | Hash, Struktur, CLI-Laden, Patchgraph und Abgleich mit der [Matrix](PATCH_COMPATIBILITY.md). Kein automatischer Stable-Release. |

## Prüfreihenfolge vor einer Freigabe

1. **Echte APK zuerst.** Den Test mit dem Minimalprofil bei Verfügbarkeit für die Variante mit Endung 300 wiederholen. Fingerprints und Ressourcenziele bei Abweichungen einzeln nachweisen. Schlägt eine Prüfung fehl, die betreffende Version neu bewerten. Keine generelle Abschwächung von Treffermengen.
2. **Samsung-Sprachpfad isolieren.** Ohne lokale Ergänzung zuerst Modellanforderung, dann Speicherung, Registrierung, Initialisierung und Kandidatenanzeige getrennt messen. Bei belegter Dienstablehnung die Diagnose offen anzeigen. Ohne dokumentierte Nutzungsrechte und einen kompatiblen Importpfad keine Übernahme aus privatem Samsung-Speicher.
3. **Lokale Funktionen auf dem Gerät.** Callback-Reihenfolge, Kandidatenleiste, Sichtbarkeit, Auswahl, Erkennung und Timeout in mehreren Editoren testen. Bei Auswirkungen auf fremde Eingabefelder oder bei falscher Ersetzung die jeweilige Option nicht freigeben. Den Wechsel der Leiste bei neu eintreffenden Samsung-Kandidaten und den Stopp einer bereits laufenden Samsung-Spracherkennung gesondert prüfen.
4. **Clipboard.** Einen künstlichen Bild-Clip und einen normalen Screenshot getrennt prüfen. Erst nach Nachweis von URI-Berechtigung, unterstütztem Format, Löschverhalten und Empfängerunterstützung über einen optionalen Bildpfad entscheiden. Keinen allgemeinen Fotozugriff hinzufügen.
5. **Gemeinsame Komponenten.** Für jede geänderte App den Negativ- und Positivfall aus FINDINGS wiederholen. Auf API 36 und 37 auch Energieverbrauch, Speicher, Berechtigungsentzug, Start nach Update und Respektierung der Einwilligung prüfen.
6. **Freigabe.** Nach bestandenem Gerätetest, Lizenz- und Datenschutzreview Versionsnummer, Katalog, Datum, Hash und Quellcode gemeinsam aktualisieren. Nur eine ausdrücklich gewählte dev-Version auf dem Zweig `dev` kann im manuellen Workflow einen Entwurf erzeugen. Den Entwurf und seine Assets vor Veröffentlichung separat prüfen. Für Stable ist eine eigene Entscheidung erforderlich.

## Rückweg

Die Vorschau lässt `main` unverändert. Bei einem Fehler die Quelle deaktivieren, zur bisherigen IME wechseln und eine bekannte funktionierende Kombination aus der Original-APK herstellen. Die App-Daten verschiedener Pakete bleiben getrennt. Vor einem notwendigen Wechsel des Signierschlüssels die Verlustgefahr für persönliche Wörter und Verlauf berücksichtigen. Keine automatische Löschung, Migration oder Herabstufung.
