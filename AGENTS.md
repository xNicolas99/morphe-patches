# Arbeitsanleitung für Nicolas Patches

Gilt für dieses Repository. Die Sammlung erweitert Android-Apps über Morphe. Die App-Namen, Paketnamen und Zielversionen stehen im [README](README.md#unterstützte-apps).

## Projektstand

<!-- PROJECT_STATE_START -->
- `2.11.0-dev.28` · 281 Patches für 89 Android-Pakete und 83 Erweiterungsmodule.
- CI mit Java 21, Gradle 9.9.4 und Morphe Patcher 2.0.0.
- Workflows in `.github/workflows/` · open_pull_request.yml, release.yml
- Testbereiche in `tools/tests/` · clamp, clipboard, completion, emoji, galaxytransfer, kosmic, languages, manager, png, preload, samsung, sboard, voice, weather
<!-- PROJECT_STATE_END -->

## Wo gehört die Änderung hin?

- **Patchauswahl, Optionen und Kompatibilität** liegen in `patches/src/main/kotlin/org/ungoogled/patches/`. Vor Änderungen Zielpaket, Build und Abhängigkeiten prüfen. Den bestehenden Patch erweitern, wenn es dieselbe Funktion ist.
- **Verhalten auf Android** liegt in `extensions/<modul>/`. Für Samsung Keyboard die Übergänge zwischen Patch, Erweiterung und Samsung-Ansichten gemeinsam prüfen. [Kompatibilität](PATCH_COMPATIBILITY.md), [Fehlercodes](HONEYBOARD_ERRORS.md) und [Grenzen](KNOWN_LIMITATIONS.md) bei Änderungen nachziehen.
- **Build und Tests** stehen in `tools/` und [TESTING.md](TESTING.md). Den passenden Testbereich wählen und einen Test für den tatsächlich beobachteten Fehler ergänzen.
- **Morphe-Quelle** wird aus `patches-bundle.json` geladen. `patches-list.json` kommt aus dem Build. Hinweise zur Signatur stehen in [tools/signing](tools/signing/README.md).

## Ablauf pro Änderung

1. `git status -sb` prüfen, fremde Änderungen bewahren und auf einem eigenen Branch arbeiten. Vorher den betroffenen Test als Vergleich ausführen. Kleine, getrennte Commits erstellen.
2. Beim Ersetzen einer Funktion auch Aufrufe, alte Beschriftungen in allen Sprachen, Optionen, Ressourcen, Listener, gespeicherte Einstellungen und Hinweise durchsuchen. Vorhandene Nutzerdaten und explizite Abschaltungen erhalten. Bei einem Fehler den Rückweg zur vorherigen Version dokumentieren.
3. Bei Oberflächenänderungen leeren und befüllten Zustand, App-Wechsel, wiederholtes Öffnen und Schließen sowie verspätete Ergebnisse prüfen. Ansichten, Ränder, Höhe und Listener müssen anschließend dem Ausgangszustand entsprechen. In der Samsung-Zwischenablage gehören Bilder ins native Raster. Keine zusätzlichen Zeilen oder permanenten Schaltflächen einfügen. Die Miniatur in `ClipInline` ist rein visuell. Ein Tipp auf den mittigen Zwischenablageknopf öffnet immer den Samsung-Verlauf. Nur die Auswahl im Verlauf darf einfügen. In `ClipUiTest` Berührungen über Rahmen und äußeres Element prüfen. Beim Auffrischen desselben Bildes müssen die Ansicht und das Bild erhalten bleiben. Auch kurzzeitiges Ausblenden mit und ohne Clipwechsel und einen Wechsel des Eingabefelds testen. Keine Randfläche reservieren oder Samsung-Vorschläge verdecken. Passwortfelder, sensible Clips und verweigerte Rechte separat testen. Bei Änderungen an der Screenshot-Erkennung in `ClipScreens.java` mit `tools/tests/clipboard/ClipUiTest.java` auch eine zunächst leere MediaStore-Antwort ohne zweite Meldung, gleiche Zeitstempel und kurzzeitiges Ausblenden prüfen. Nach Ende der Sitzung dürfen keine neuen Abfragen starten. Bei Änderungen am App-Wechsel in `ClipboardImages.java` und `ClipBridge.java` mit verzögerter oder ersetzter Eingabeverbindung, blockierter Medienabfrage und unterbrochener Übergabe testen. Beim Samsung-Anbieter kann eine erfolgreiche Übergabe `null` zurückgeben. Die Speicherung im Raster muss am Gerät gesondert geprüft werden. Bei Änderungen am Schalter in `ClipShelf`, `ClipPicker` und `ClipStore` mit `ClipUiTest` auch den Zustand „Samsung-Schalter aus, Fotozugriff erteilt“ und die abgebrochene Ordnerauswahl prüfen. Die Samsung-Einstellung nur bei einer bewussten Auswahl ändern. Den Aufnahmeschutz des Bilderdialogs beibehalten. Änderungen am Samsung-Schalter mit geöffneter und geschlossener Tastatur prüfen. Der Prozess darf dabei nur Einstellungen beobachten. Medienabfragen gehören in eine sichtbare, zulässige Eingabesitzung. Aufnahmen aus einer Pause überspringen. Entzogene und vom Anbieter abgelehnte Ordnerfreigaben getrennt testen und den Zugriff nie automatisch auf die Fotobibliothek erweitern.
4. Das gebaute MPP und den ausgewählten Patchsatz prüfen. Tests mit simulierten Ansichten, Tests der gepatchten APK und echte Gerätetests im Ergebnis klar unterscheiden. Fehlende Testvoraussetzungen nennen. Keine privaten APKs, Bilder, Sprachpakete, Eingaben oder Schlüssel ins Repository übernehmen.
5. Vor Abschluss `git diff --check` und die folgenden Prüfungen ausführen. Keine Tests abschwächen. Push, Merge und Veröffentlichung nur im beauftragten Umfang durchführen. Bei einer Freigabe [Signatur](tools/signing/README.md), Prüfsumme, Versionsnummer und beide veröffentlichten Quellen kontrollieren.

## Build und Prüfung

In `.github/workflows/release.yml` läuft `verify` bei Pushes und manuellen Starts auf `main` im Original-Repository auf dem Debian-Runner mit dem Label `morphe-patches`. Pull Requests, andere Branches, Tags und der Job `draft` bleiben auf GitHub-gehosteten Runnern. Zum Test den Workflow auf `main` ohne `draft_version` starten. Im Protokoll den Runner und das Artefakt `morphe-bundle` prüfen. Der Entwurfsjob muss übersprungen werden.

Aus dem Projektstamm in einer Linux-Buildumgebung mit der oben genannten Java-Version ausführen. Für spätere Durchläufe können die bereits geprüften Werkzeuge in `build/deps` weiterverwendet werden.

```bash
./gradlew --version
python3 -B tools/fetch_build_inputs.py build/deps --linux-tests
export SOURCE_DATE_EPOCH=$(git log -1 --format=%ct)
python3 -B tools/build_portable.py --deps build/deps
bash tools/check.sh build/deps
```

Bei Tastaturänderungen zusätzlich `bash tools/tests/kosmic/run-ui.sh "$APK" "$ANDROID_JAR" "$ROBO_DEPS" "$ROBO_PLATFORM" "$OUT"` mit lokaler Test-APK und den in [TESTING.md](TESTING.md) beschriebenen Eingaben verwenden.

## Diese Anleitung mitpflegen

Bei grundlegenden Änderungen an Architektur, Build, Tests, Berechtigungen, UI-Verhalten oder Veröffentlichung im selben Änderungssatz die betroffenen Anweisungen hier ergänzen oder ersetzen. Beschreibe jeweils den zuständigen Pfad, die geltende Regel und eine konkrete Prüfung. Veraltete Anweisungen entfernen. Versionshistorie gehört in den vorhandenen [Changelog](CHANGELOG.md).

Nach Änderungen am Katalog, an Modulen oder an der Werkzeugkonfiguration den folgenden Befehl ausführen. Er aktualisiert den Projektstand hier und die App-Übersicht samt Patchdetails im README. Manuelle Hinweise außerhalb der markierten Abschnitte bleiben erhalten.

```bash
python3 -B .github/scripts/generate_patches_readme.py xNicolas99/morphe-patches main
```

Mit `--check` prüft derselbe Befehl ohne Schreibzugriff auf die Dokumente. Die CI meldet Abweichungen. Bei neuen maßgeblichen Datenquellen auch `.github/scripts/project_docs.py` und den zugehörigen Test anpassen.
