# Arbeitsanleitung für Nicolas Patches

Gilt für dieses Repository. Die Sammlung erweitert Android-Apps über Morphe. Die App-Namen, Paketnamen und Zielversionen stehen im [README](README.md#unterstützte-apps).

## Projektstand

<!-- PROJECT_STATE_START -->
- `2.11.0-dev.30` · 281 Patches für 89 Android-Pakete und 83 Erweiterungsmodule.
- CI mit Java 21, Gradle 9.9.4 und Morphe Patcher 2.0.0.
- Workflows in `.github/workflows/` · open_pull_request.yml, release.yml, sync-morphe-dev.yml
- Testbereiche in `tools/tests/` · alltrails, api, calendarweather, clamp, clipboard, coloroscontacts, completion, emoji, galaxytransfer, kosmic, languages, manager, maps, png, preload, samsung, samsungdata, samsungsystem, sboard, voice, waze, weather, xiaominotes
<!-- PROJECT_STATE_END -->

## Wo gehört die Änderung hin?

- **Patchauswahl, Optionen und Kompatibilität** liegen in `patches/src/main/kotlin/org/ungoogled/patches/`. Vor Änderungen Zielpaket, Build und Abhängigkeiten prüfen. Den bestehenden Patch erweitern, wenn es dieselbe Funktion ist.
- **Verhalten auf Android** liegt in `extensions/<modul>/`. Für Samsung Keyboard die Übergänge zwischen Patch, Erweiterung und Samsung-Ansichten gemeinsam prüfen. [Kompatibilität](PATCH_COMPATIBILITY.md), [Fehlercodes](HONEYBOARD_ERRORS.md) und [Grenzen](KNOWN_LIMITATIONS.md) bei Änderungen nachziehen.
- **Build und Tests** stehen in `tools/` und [TESTING.md](TESTING.md). Den passenden Testbereich wählen und einen Test für den tatsächlich beobachteten Fehler ergänzen.
- **Morphe-Quelle** wird aus `patches-bundle.json` geladen. `patches-list.json` kommt aus dem Build. Hinweise zur Signatur stehen in [tools/signing](tools/signing/README.md).

## Morphe-Vorabversionen

- Die bestehende Remote-URL bleibt auf `main/patches-bundle.json`. In `CHANGELOG.md` die aktuelle Version zuerst im Format `## 2.11.0-dev.30 (2026-12-29)` eintragen. Für jede betroffene App einen eigenen Listenpunkt mit ihrem vollständigen Namen aus `patches-list.json` schreiben. Nur tatsächlich geänderte Apps nennen. `python3 -B .github/scripts/test_project_docs.py` prüft die Überschrift und mindestens eine App.
- Nach einem Push auf `main` prüft `sync-morphe-dev.yml` App-Hinweise, Datumsfolge, Version, feste Download-URL und Signatur der tatsächlich heruntergeladenen MPP und setzt `dev` auf denselben Commit. Bei Fehlern bleibt dev unverändert. Mit `python3 -B tools/signing/test_bundle.py` auch beschädigte Artefakte prüfen. Der Job läuft unabhängig vom Android-Build. `dev` ist ein Spiegel für Morphe. Änderungen über Arbeitsbranches nach `main` bringen. Nennt `gradle.properties` eine neuere Version als `patches-bundle.json`, wartet der Job auf die Veröffentlichung durch `release.yml`.
- Für eine Veröffentlichung die Version in `gradle.properties`, `patches-list.json` und `CHANGELOG.md` erhöhen und `patches-bundle.json` unverändert lassen. Nach dem Merge auf `main` baut, testet und signiert `release.yml` mit dem Secret `MORPHE_SIGNING_KEY` der Umgebung `morphe-signing`. Danach legt `tools/signing/publish.py` die MPP auf `honeyboard-preview` ab, prüft den öffentlichen Download und stellt erst dann die Quelle auf `main` und `dev` um. Den Schlüssel nie in anderen Jobs verwenden. Mit `python3 -B tools/signing/test_publish.py` prüfen.
- Nach der Veröffentlichung die Commit-IDs und die ausgelieferten Dateien `patches-bundle.json` und `CHANGELOG.md` auf `main` und `dev` vergleichen. Bei Bedarf **Sync Morphe dev channel** auf `main` erneut starten. Bei abweichenden eigenen Commits auf `dev` die Unterschiede zuerst prüfen. Kein Force-Push.

## Ablauf pro Änderung

1. `git status -sb` prüfen, fremde Änderungen bewahren und auf einem eigenen Branch arbeiten. Vorher den betroffenen Test als Vergleich ausführen. Kleine, getrennte Commits erstellen.
2. Beim Ersetzen einer Funktion auch Aufrufe, alte Beschriftungen in allen Sprachen, Optionen, Ressourcen, Listener, gespeicherte Einstellungen und Hinweise durchsuchen. Vorhandene Nutzerdaten und explizite Abschaltungen erhalten. Bei einem Fehler den Rückweg zur vorherigen Version dokumentieren.
3. Bei Oberflächenänderungen leeren und befüllten Zustand, App-Wechsel, wiederholtes Öffnen und Schließen sowie verspätete Ergebnisse prüfen. Ansichten, Ränder, Höhe und Listener müssen anschließend dem Ausgangszustand entsprechen. Für Samsung Keyboard die folgenden Prüfungen einbeziehen.
4. Das gebaute MPP und den ausgewählten Patchsatz prüfen. Tests mit simulierten Ansichten, Tests der gepatchten APK und echte Gerätetests im Ergebnis klar unterscheiden. Fehlende Testvoraussetzungen nennen. Keine privaten APKs, Bilder, Sprachpakete, Eingaben oder Schlüssel ins Repository übernehmen.
5. Vor Abschluss `git diff --check` und die folgenden Prüfungen ausführen. Keine Tests abschwächen. Push, Merge und Veröffentlichung nur im beauftragten Umfang durchführen. Bei einer Freigabe [Signatur](tools/signing/README.md), Prüfsumme, Versionsnummer und die Quellen auf `main`, `dev` und `honeyboard-preview` kontrollieren.

## Samsung Keyboard prüfen

Die Android-Klassen liegen unter `extensions/samsungkeyboard/src/main/java/org/ungoogled/samsungkeyboard/`. Für die Zwischenablage die Fälle in `tools/tests/clipboard/ClipUiTest.java` ergänzen und mit der unten genannten UI-Suite ausführen.

- **Quellen und Pausen.** In `ClipShelf`, `ClipPicker` und `ClipStore` die gewählte Quelle getrennt von der Lesefreigabe behandeln. Beim Abschalten der automatischen Erkennung die Ordnerfreigabe zurückgeben. Beim Wiedereinschalten im Ordnermodus auch mit Fotozugriff die Ordnerwahl öffnen. Nach Abbruch bleibt die Erkennung aus. Entzogene und vom Anbieter abgelehnte Freigaben separat prüfen. Den Zugriff nie automatisch auf die Fotobibliothek erweitern. Den Aufnahmeschutz des Bilderdialogs beibehalten.
- **Vertraulicher Text.** `LocalClipboard` muss `EXTRA_IS_SENSITIVE` vor dem Lesen und erneut am tatsächlichen Clip prüfen. Nur die zeitlich begrenzte Aktion in `ClipPrivatePaste` darf nach einem ausdrücklichen Tipp den aktuellen vertraulichen Klartext einfügen. Kein Text in Vorschau, Verlauf, Protokoll oder Wörterbuch. Den mittigen Verlaufsknopf und die Bildfreigaben unverändert lassen. Mit `ClipUiTest.privatePaste*` auf API 33 und 35 Gerätesperre, Ablauf, Wechsel des Clips und des Eingabefelds sowie den Rückbau der Leiste prüfen. Nur synthetische Testinhalte verwenden.
- **Samsung-Verlauf.** Die Samsung-Einstellung nur bei bewusster Auswahl ändern. Den ausgeschalteten Schalter mit erteiltem Fotozugriff sowie das Umschalten bei geöffneter und geschlossener Tastatur testen. Außerhalb einer sichtbaren, zulässigen Eingabesitzung darf der Prozess nur Einstellungen beobachten. Nach einer Pause keine alten Kopien oder Aufnahmen nachtragen, auch bei später Veröffentlichung oder Prozessneustart. Bei unbekannter Zeit auf eine neue Kopie warten. Den ersten neuen Clip genau einmal übergeben. Das private Archiv separat prüfen.
- **Sichtbarkeit und Zeitstempel.** In `ClipScreens` nach kurzer und längerer Verdeckung desselben Felds eine ausstehende Suche einmal nachholen. Eine zunächst leere MediaStore-Antwort ohne zweite Meldung sowie eine Rückkehr nach mehr als drei Sekunden testen. Nach Sitzungsende dürfen keine Abfragen starten. Im gewählten Ordner zwei Dokumente mit demselben Zeitstempel und wechselnder Reihenfolge prüfen. Die Dokumentkennung zur Unterscheidung verwenden, den ursprünglichen Zeitpunkt für Pausen und Ablauf erhalten. Keine Dateinamen protokollieren.
- **Verbindung und Bildtyp.** In `ClipboardImages` und `ClipBridge` mit verzögerter oder ersetzter Eingabeverbindung, blockierter Medienabfrage und unterbrochener Übergabe testen. Endet die Bildtypprüfung bei verdeckter Tastatur, den Clip beim Wiederanzeigen desselben zulässigen Felds erneut prüfen. Alte Antworten nach Clip- oder Feldwechsel verwerfen. Passwortfelder, sensible Clips, entzogene Rechte und doppelte Rückrufe separat testen.
- **Vorschau und Berührung.** Bilder gehören ins native Samsung-Raster. Keine zusätzlichen Zeilen, permanenten Schaltflächen oder reservierten Randflächen einfügen. Samsung-Vorschläge freihalten. `ClipInline` ist rein visuell. Ein Tipp auf Rahmen oder äußeres Element des mittigen Knopfs öffnet genau einmal den Verlauf. Erst die Wahl im Verlauf darf einfügen. Beim Auffrischen desselben Bildes Ansicht und Bild erhalten. Auch beim Eingabeneustart mit gleicher Verbindung nur die geprüfte passive Anzeige erhalten. Mit und ohne zwischenzeitlichen Clipwechsel sowie bei Feldwechsel testen.
- **Verzögertes Lesen.** Ohne privates Archiv höchstens eine zuvor an Samsung übergebene Miniatur innerhalb des Speicherlimits für maximal 15 Sekunden zusätzlich lesbar halten. Zwei schnelle Aufnahmen, verspätetes Öffnen, Ablauf, Widerruf und Speichergrenze prüfen. Samsung kann bei erfolgreicher Übergabe `null` zurückgeben. `HB-CL-304` bestätigt lediglich den Aufruf. Die Speicherung im Raster muss am Gerät gesondert geprüft werden.

- **Serien und Neustart.** In `ClipScreens` eine stumme Ordnerquelle, die Rückkehr ohne Benachrichtigung, schnelle Serien mit gemischten Zeitstempeln und einen fehlgeschlagenen Übergabeversuch prüfen. Bis zu fünf aktuelle Einträge aus einer Abfrage in zeitlicher Reihenfolge anbieten. Keine älteren Einzelbilder beim ersten Öffnen nachladen. Nur bei eindeutig gleichem Feld, gleicher Verbindung und identischem Bild die passive Vorschau übertragen. Ein anderes Feld, Passwort, eine neue Verbindung oder ein anderer Clip muss sie verwerfen.

Bei Änderungen am Manager oder Design zusätzlich die passenden Bereiche in `tools/tests/` prüfen.

- **Wiederherstellung.** In `HoneyboardManager` und `PackStore` einen unlesbaren Bestand nur nach Prüfung der Sicherung und ausdrücklicher Bestätigung vollständig ersetzen. Bis zum atomaren Wechsel die bisherige Auswahl schützen. Intakte Bestände beim Import wie bisher zusammenführen. Mit `manager/ui/ManagerUITest.java` Abbruch, fehlerhafte Sicherung, Speicherfehler und erneutes Öffnen prüfen.
- **Importverzeichnisse.** In `PackStore` nur eigene verwaiste Importdateien aufräumen, wenn die bisherige Dateisperre frei ist und die Bereinigung die exklusive Sperre selbst erwerben kann. Bei Unsicherheit alles stehen lassen. Mit `manager/ManagerChecks.java` parallel aktive Importe, fremde Verzeichnisse und unveränderten Paketindex prüfen.
- **Modellkopien.** In `GermanPreload` nur eigene `hb-preload`-Ordner löschen, wenn die exklusive Sperre auf `hb-preload.lock` frei ist, der Ordner im letzten Lauf nicht verwendet wurde und Samsung jede enthaltene Sprache aus einem neueren Ordner übernommen hat. Bei Unsicherheit alles stehen lassen. Mit `preload/PreloadChecks.java` und `manager/ui/ManagerUITest.java` prüfen.
- **Akkuvergleich.** In `KosmicMeter` nur Vergleiche mit tatsächlich gezeichneter Bewegung oder gezeichnetem Effekt in der Effektphase werten. Alte Vergleiche getrennt ausweisen. Keine Eingaben, Tasten oder App-Namen speichern. Mit `kosmic/UITest.java` beide Phasenfolgen, „Still“ ohne Tastendruck, gezeichnete Effekte, Laden und Helligkeitswechsel prüfen. Die Differenz bezieht sich auf den Verbrauch des gesamten Geräts. Eine Hochrechnung setzt mindestens drei geeignete Vergleiche voraus. Wenig Aktivität und ältere Messwerte dürfen die Hochrechnung nicht beeinflussen.

## Xiaomi Notes prüfen

Den Zwei-Wege-Abgleich in `extensions/xiaominotes/.../micloud` bei fehlender lokaler Datenbank oder Zuordnung anhalten. Nur eine explizite lokale Löschmarkierung darf einen Cloud-Papierkorbauftrag auslösen. Rein lokale Medien auch bei älteren Zuordnungen schützen. Unbekannte Cloud-Formate dürfen keine Fortschreibung auslösen. Mehrdeutige Schreibfehler nie im selben Durchlauf wiederholen. Eine neue oder geänderte Notiz ohne eindeutige Antwort bleibt in `State` vorgemerkt, ausschließlich mit Prüfsummen. Sie darf erst nach vollständig gelesenen Cloud-Änderungen ohne passende Notiz erneut gesendet werden. Bei der Zuordnung lokale Kennung und Erstellzeit vergleichen und keinen lokalen Text überschreiben. Vorhandene Zeilen nur über `NotesStore.replaceNote` ersetzen. Der Vergleich läuft in der Schreibtransaktion von Room. Solange `OpenNotes` eine geöffnete Notiz meldet, keine vorhandene Notiz ersetzen. Zuordnungen fehlender lokaler Notizen nur im ausdrücklich gestarteten Import nach vollständiger Cloud-Liste entfernen, ohne Schreibzugriff auf die Cloud. Mit `bash tools/tests/xiaominotes/run.sh "$ANDROID_JAR" "$ROBO_DEPS" "$ROBO_PLATFORM"` auf API 33 und 35 gegen synthetische Daten und den lokalen Testserver prüfen.

## Andere Apps prüfen

- **Batches.** In `ProviderCalls` und `Calendars` (Samsung- und OnePlus-Apps) einen Batch als Ganzes senden. Einzeln nur, wenn `BatchOperation` ihn nicht sicher zerlegen kann, und dann die neu angelegten Zeilen bei einem Fehler zurücknehmen. Einen Batch mit erlaubter Pause nie zweimal senden. Mit `samsungdata` und `coloroscontacts` prüfen.
- **Maps und Waze.** Hinweise nur zwischen Apps mit gleicher Signatur oder nach ausdrücklicher Freigabe austauschen. Eigene Anfragen in Maps nur über `Net` senden, damit ein eingeschalteter Proxy nicht umgangen wird. Mit `waze` und `maps` prüfen.
- **Ältere Android-Versionen.** `tools/tests/api/ApiCheck.java` meldet Aufrufe, die neuer als `minSdk` des Moduls sind und keine Versionsprüfung enthalten. Den Aufruf absichern. Nur nachweislich sichere Stellen mit Begründung in `known.txt` eintragen.
- **Kopien.** Die ColorOS-Klassen in 13 Modulen und die Umbenennung von Paketen mit `tools/tests/coloros_copies.py` und `tools/tests/renamed_packages.py` abgleichen.

Die Android-Testbereiche ohne APK gemeinsam mit `tools/check-android.sh` ausführen. Eingaben stehen in [TESTING.md](TESTING.md).

## Patchkatalog und Buildprüfungen

- In `SamsungKeyboardConstants.kt` die vier in [PATCH_COMPATIBILITY.md](PATCH_COMPATIBILITY.md) genannten Patches auf 5.9.40.75, Build 594075400, begrenzen. Laufzeitprüfungen erhalten. Mit `tools/tests/catalog.py` am gebauten Katalog die vier Ziele und alle übrigen Tastaturziele getrennt prüfen. Für Änderungen an den Zielen auch die Builds 594075300 und 594075400 vergleichen.
- In `tools/check.sh` den erfolgreichen Abschluss von `aapt2 dump permissions` vor der Auswertung sicherstellen. Mit leerer Ausgabe, einer angeforderten Berechtigung und einem Werkzeugfehler prüfen. Nur die erfolgreiche Ausgabe ohne Berechtigung darf bestehen.
- In `.github/scripts/generate_patches_readme.py` die Zielversionen aller Patches je App und Kategorie berücksichtigen. Patchnamen als Text ausgeben, solange eigene Linkziele fehlen. Genau ein geordnetes Paar `PATCHES_START` und `PATCHES_END` verlangen. Mit `python3 -B .github/scripts/test_project_docs.py` auch `EXPANDED`, fehlende, doppelte und vertauschte Markierungen im Schreib- und Prüfmodus testen.

## Build und Prüfung

Alle Jobs im öffentlichen Repository werden ausschließlich auf GitHub-gehosteten Runnern ausgeführt. Keine eigenen Maschinen zuordnen. In `.github/workflows/release.yml` für `verify` und `draft` nur feste Ubuntu-Runner verwenden. Die Workflow-Prüfung in `.github/scripts/test_project_docs.py` und den tatsächlichen Runner im GitHub-Protokoll kontrollieren. Eigene Builds nur in einem getrennten privaten Repository mit Eigentümerprüfung.

Aus dem Projektstamm in einer Linux-Buildumgebung mit der oben genannten Java-Version ausführen. Für spätere Durchläufe können die bereits geprüften Werkzeuge in `build/deps` weiterverwendet werden.

```bash
./gradlew --version
python3 -B tools/fetch_build_inputs.py build/deps --linux-tests
export SOURCE_DATE_EPOCH=$(git log -1 --format=%ct)
python3 -B tools/build_portable.py --deps build/deps
bash tools/check.sh build/deps
python3 -B tools/fetch_test_inputs.py build/robolectric
bash tools/check-android.sh build/deps build/robolectric
```

Bei Tastaturänderungen zusätzlich `bash tools/tests/kosmic/run-ui.sh "$APK" "$ANDROID_JAR" "$ROBO_DEPS" "$ROBO_PLATFORM" "$OUT"` mit lokaler Test-APK und den in [TESTING.md](TESTING.md) beschriebenen Eingaben verwenden.

## Diese Anleitung mitpflegen

Bei grundlegenden Änderungen an Architektur, Build, Tests, Berechtigungen, UI-Verhalten oder Veröffentlichung im selben Änderungssatz die betroffenen Anweisungen hier ergänzen oder ersetzen. Beschreibe jeweils den zuständigen Pfad, die geltende Regel und eine konkrete Prüfung. Veraltete Anweisungen entfernen. Versionshistorie gehört in den vorhandenen [Changelog](CHANGELOG.md).

Nach Änderungen am Katalog, an Modulen oder an der Werkzeugkonfiguration den folgenden Befehl ausführen. Er aktualisiert den Projektstand hier und die App-Übersicht samt Patchdetails im README. Manuelle Hinweise außerhalb der markierten Abschnitte bleiben erhalten.

```bash
python3 -B .github/scripts/generate_patches_readme.py xNicolas99/morphe-patches main
```

Mit `--check` prüft derselbe Befehl ohne Schreibzugriff auf die Dokumente. Die CI meldet Abweichungen. Bei neuen maßgeblichen Datenquellen auch `.github/scripts/project_docs.py` und den zugehörigen Test anpassen.
