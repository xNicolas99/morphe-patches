# Sprachpakete für das eigene Galaxy

Mit **Sprachpakete 2.5** lassen sich mehrere eigene Modelle in einem Arbeitsgang für Morphe exportieren. Die App ist ein Update der separaten Testkopie **DE-Sprachtest** auf Basis von Honeyboard 5.9.40.75, Build 594075400. Für eine vorhandene deutsche ZIP aus 1.6 genügt der [Import auf dem Xiaomi](../galaxy-export/README.md#auf-dem-xiaomi).

## Auf dem Galaxy

1. Das Archiv mit **Sprachpakete-2.5.apk** entpacken und die APK als Update der Testkopie installieren. Vorhandene App-Daten behalten. Der Paketname bleibt `org.ungoogled.galaxytest`. Bei einer Aufforderung zum Ersetzen der originalen Samsung-Tastatur abbrechen. Die beiden Eingabedienste der Testkopie bleiben deaktiviert.
2. **Sprachpakete** öffnen. Bei Bedarf **Erneut prüfen** antippen. Auf dem getesteten Galaxy zeigte die App Deutsch aus der Testkopie mit 15 Dateien und Englisch (USA) aus den Werksdaten mit 19 Dateien. Die Anzahl kann von Gerät zu Gerät abweichen. Die gewünschten Pakete ankreuzen oder **Alle auswählen** antippen. **Auswahl aufheben** entfernt die Häkchen. Deutsch ist bei Verfügbarkeit vorausgewählt.
3. Fehlt eine Sprache, in der Testkopie **Eingabesprachen öffnen** und die gewünschte Sprache aktivieren. Dann unter **Texterkennung öffnen** für diese Sprache einen angebotenen Download abwarten. Bereits aktive Schalter eingeschaltet lassen. Zurück in die Übersicht wechseln. Ein aktives Layout oder ein Schalter garantiert kein exportierbares Vorhersagemodell.
4. **Auswahl speichern** antippen. Wenn du die Pakete für diesen Zweck verwenden darfst, die Datei `Honeyboard-Sprachen.zip` lokal speichern und privat auf das Xiaomi übertragen. Die ZIP geschlossen lassen. Wenn sich die Auswahl ändert, die gewünschten Pakete zusammen neu exportieren, die Original-APK einmal mit dieser ZIP patchen und als Update installieren.

## Auf dem Xiaomi

Mit dev.13 die unveränderte Originaldatei 594075400 (134.890.556 Byte) aus dem Gerätespeicher auswählen. **Import Samsung language packs** einschalten. Über das Zahnrad unter **Language pack ZIP** die gemeinsame `Honeyboard-Sprachen.zip` oder die vorhandene deutsche `Honeyboard-DE.zip` bzw. `Honeyboard-DE-TF.zip` auswählen. Die [Anleitung](../galaxy-export/README.md#auf-dem-xiaomi) beschreibt den isolierten Test im Flugmodus. Die Geräteprüfung und die Ausführung der nativen Engine stehen noch aus.

## Welche Pakete erscheinen?

Der Exporter sucht nach unterstützten SwiftKey-Modellen in seinem eigenen `getDir("SwiftKey", 0)` und in sechs festen Werksverzeichnissen. Das Modell der Testkopie hat Vorrang vor den Werksdaten. Bei mehreren passenden Varianten aus derselben Quelle wird die Transformer-Variante bevorzugt. Eine Sprache erscheint höchstens einmal. Die ZIP enthält bis zu 16 Pakete mit jeweils höchstens 96 MiB und zusammen höchstens 128 MiB vor dem Packen.

Ab 2.3 kommt die Liste möglicher Kennungen aus der Samsung-Tastatur. Die Meldung unter **Modellprüfung anzeigen** enthält die Anzahl der Kennungen im Katalog. In Build 594075400 sind es 751. Die Übersicht enthält nur vorhandene, lesbare und geprüfte Pakete. Für eine neue Sprache mit bekanntem SwiftKey-Format brauchst du kein eigenes Update. Neue Dateiformate können eine weitere Anpassung erfordern.

Die App lädt keine fehlenden Sprachen automatisch herunter. Das Gerät muss für die jeweilige Sprache passende Dateien bereitstellen. Samsung verwendet mehrere Engines. Beispielsweise sucht Build 594075400 über `to.b.d()` nach `Omron/ja_om/` für Japanisch, während die SwiftKey-Suche über `to.b.g()` läuft. Werksordner anderer Engines sind vom Export ausgenommen. Wenn die Strukturprüfung eine erkannte Sprache ablehnt, zeigt die App einen Hinweis in der Übersicht.

## Zusatzdateien ab Version 2.5

„Sonstige“ konnte in der alten Übersicht eine Datei ohne Endung oder eine Datei mit ungewöhnlicher Endung bedeuten. 2.5 prüft auch lange und zusammengesetzte Endungen anhand von Dateiverweisen in der `.config`. Zulässige Namen bleiben beim Import unverändert. Die App beschreibt abgelehnte Namen in der Modellprüfung, ohne sie vollständig anzuzeigen.

Wer beim Update noch „1 ausgewählt“ sieht, kann über **Alle auswählen** die verfügbaren Modelle markieren. Vor dem Speichern die angezeigte Anzahl und Größe prüfen. Einzelne abgelehnte Pakete verhindern den Export der anderen Sprachen nicht.

## Nummerierte Modelle ab Version 2.4

Die Übersicht von Version 2.3 meldete für Bengalisch, Hindi, Niederländisch und Vietnamesisch eine fehlende Binärdatei. Bei einem passenden Satz nummerierter Teile prüft 2.4 auch die Dateien mit den Endungen `.lm1`, `.lm2` und `.lm3`. Mindestens ein geeigneter Teil muss 4096 Byte oder größer sein und ein Nullbyte enthalten. Dateien unter `emoji_search` zählen dafür nicht.

Bei Arabisch, Polnisch und Türkisch war eine Datei als „Sonstige“ zusammengefasst. Der genaue Name ist daraus nicht erkennbar. Hat eine einzelne Zusatzdatei einen zulässigen Namen, muss die zugehörige `.config` den Namen enthalten und die Datei die Binärprüfung bestehen. Die App meldet eine fehlende Bestätigung direkt im Paket. Eine andere Endung kann weitere Arbeit erfordern.

Für eine erneute Prüfung bleiben die Testkopie und alle Downloads installiert. Aktualisiere die App und tippe **Erneut prüfen**. Ein separat angezeigter Dienstcode bezieht sich auf den letzten Aufruf der Samsung-Einstellungen. Der Code lässt sich keiner bestimmten Sprache zuordnen. Weitere Informationen stehen unter **Modellprüfung anzeigen**. Der Bericht enthält Dateitypen und Größen. Die private ZIP wird für Rückmeldungen nicht benötigt.

## Koreanisch ab Version 2.2

In 2.1 fehlten bei der Prüfung des Ordners `ko` mehrere benötigte Formate. Das Galaxy meldete eine Punktdatei, drei JSON-Dateien, zwei `.lm`, eine `.lm2`, eine `.lm3`, eine `.vf` sowie `config.xml`. Für diesen Aufbau ist keine `.lm1` nötig. Nach Version 2.2 gab es eine positive Rückmeldung für Koreanisch. Die unveränderte ZIP mit dieser Variante benötigt mindestens **dev.10** auf dem Xiaomi.

Wie bei den Transformer-Paketen ist ausschließlich `emoji_search` mit eigener `.config` und mindestens einer `.lm` zugelassen. Bei einem abweichenden Format bleiben andere passende Pakete auswählbar. Unter **Modellprüfung anzeigen** steht dann eine Übersicht der Dateitypen und Größen. Für die Fehlersuche reicht der Abschnitt zur betroffenen Sprache. Keine ZIP weitergeben.

## Modellprüfung ab Version 2.1

Eine abgewiesene Sprache erscheint mit dem ersten Grund unter der Auswahl. **Modellprüfung anzeigen** öffnet die Details. Die Prüfung unterscheidet den eigenen SwiftKey-Ordner, die lesbaren Werksordner und einen abgewiesenen Modellordner. Die Übersicht erkennt weitere zweistellige ISO-Sprachkennungen außerhalb der Exportliste und zeigt deren Sprachbezeichnungen an. Sie gibt keine beliebigen Ordnernamen aus. Für `Omron/ja_om`, `Xt9` und `SOGOUDB` wird nur geprüft, ob der betreffende Werksordner sichtbar ist. Seine Existenz ist kein Beleg für ein vollständiges Sprachpaket.

Ein Beispiel aus den Gerätetests umfasst vier aktive Eingabesprachen, sieben Einträge in der Liste heruntergeladener Sprachen und zwei exportierbare Modelle. Für Deutsch und Englisch genügt die gemeinsame ZIP aus Version 2.0. Der koreanische Schalter war aktiv, die erweiterte Prüfung zeigte die zusätzliche Paketvariante. Japanisch nutzt in diesem Build einen eigenen Omron-Pfad.

## Umfang und Datenschutz

Die Test-App basiert auf einer separat signierten Kopie der vom Nutzer bereitgestellten Samsung-APK. Sie besitzt Netzwerkzugriff für den originalen Samsung-Dienst. Der Patch „Disable telemetry“ schränkt bestimmte Analysedienste ein. Eine vollständige Kontrolle aller Verbindungen der Samsung-App ist damit nicht gewährleistet. Es gibt keine Änderung der Geräteidentität oder der Dienstentscheidung. Die von Samsung ermittelte aufrufende Paketkennung gehört zur Kopie. Dienst oder System können die Kopie ablehnen.

Die Startseite läuft ab Test 1.1 im eigenen Prozess `:report` mit einer einfachen Android-Application. Die Sprachseite läuft weiter im Hauptprozess der Kopie. Für Samsungs Android-Erweiterungen verwendet sie den vorhandenen Adapter für One-UI-Methoden und Felder. Die engere Auswahl lässt die Prüfungen der Anbieter und den Ablauf der Samsung-Anfrage unverändert.

Test 1.2 lässt den Eintrag für `HoneyIndexableSearchProvider` aus dem Manifest der Kopie weg. Diese Komponente versorgt die systemweite Einstellungssuche. Ihr `attachInfo` bricht mit einer `SecurityException` ab, wenn der Anbieter wie in Test 1.1 als privat markiert ist. Die Sprachseiten lassen sich innerhalb der Kopie direkt aufrufen. Die alte Startdiagnose wird beim Update ausgeblendet und beim nächsten Versuch überschrieben.

Test 1.3 öffnet die Samsung-Seite `PredictiveTextSettings` direkt innerhalb der Kopie. Die allgemeinen Einstellungen sind beim Zugriff auf einen Datenanbieter abgestürzt. Der genaue Anbieter lässt sich aus dem vorliegenden Bericht nicht ablesen. Die Seite zur Auswahl der Eingabesprachen listet auch aktive Sprachen. Ihr Eintrag allein belegt kein exportierbares Modell. Beim Einschalten der deutschen Texterkennung beobachtet die Testkopie die vorhandene Samsung-Prüfung `isPreloadedOrDownloadedLanguage` für `0x00100000`. Das Ergebnis und die Entscheidung über einen Download bleiben unverändert.

Test 1.4 unterscheidet leere Ordner, nicht unterstützte Dateitypen, Konfigurationsfehler und fehlende Binärdaten. Die lokale Dateiprüfung zeigt bei Ablehnung eine begrenzte Übersicht aus Dateitypen, Anzahl und Größe. Sie zeigt keine Modellinhalte oder persönlichen Wörter. Android kann über mehrere Pfade auf den übergeordneten App-Ordner verweisen. Die Prüfung löst diesen Pfad auf und lehnt symbolische Links am SwiftKey-Ordner, am Sprachordner und an einzelnen Dateien weiterhin ab.

Test 1.5 unterstützt bei `de_tf` auch die Modellteile `.lm1`, `.lm2` und `.lm3`, JSON-Metadaten bis 64 KiB pro Datei und einen Unterordner mit zugelassenen Dateitypen. Auf dem Testgerät hatte die vorherige Prüfung diese Struktur abgewiesen. Die Kopie hat keine aktive Eingabemethode. Persönliche Dateinamen, Links und tiefere Verzeichnisse werden abgewiesen. Bei Problemen zeigt die App auch die Dateitypen aus einem Unterordner. Die Prüfung der Struktur belegt keine erfolgreiche Vorhersage.

Test 1.6 erkennt den exakten Dateinamen `.config` sowohl direkt unter `de_tf` als auch in `emoji_search`. Nur dieser Modellunterordner ist zugelassen. Das Galaxy bestätigte beide Punktdateien und 15 passende Dateien. Die Freigabe der Speichertaste zeigt eine erfolgreiche Strukturprüfung. Sie belegt weder das Speichern selbst noch die Funktionsfähigkeit der nativen Vorhersage.

Die Diagnose speichert für einen Versuch die Startzeit, gegebenenfalls das Ja/Nein-Ergebnis der deutschen Modellprüfung, einen numerischen Ergebniscode und gegebenenfalls den letzten Java-Fehler im privaten Ordner ohne Datensicherung. Zugelassen sind Startphase, Fehlerklasse und höchstens sieben Methoden mit Zeilennummern. Meldungstexte, Dateinamen und Eingaben werden ausgelassen. Android erhält den Fehler wie gewohnt. Steht kein Java-Bericht zur Verfügung, kann Android für den eigenen Hauptprozess einen Beendigungsgrund liefern. Die Anzeige berücksichtigt einen Versuch höchstens 24 Stunden. Der nächste Aufruf der Sprachseite oder der Einstellungen überschreibt die Daten. Die Diagnose wird weder versendet noch mit dem Modell exportiert.

Das Verzeichnis der Originaltastatur ist nicht zugänglich. Nur die geprüften statischen Dateiformate können nach Auswahl eines Speicherziels in eine ZIP gelangen. Der Export beansprucht keine Speicherberechtigung.

## Inhalt der ZIP

Die ZIP enthält die zugelassenen Dateien aus den ausgewählten Sprachordnern der Testkopie und der Werksdaten. Dazu gehören die Konfiguration, das Wortmodell, JSON-Dateien sowie je nach Paket die Emoji-Suche. Der Export enthält keine zusätzliche Diagnose. Die Inhalte der Modellteile und Metadaten werden unverändert kopiert. Die Prüfung nach Namen, Größe und Dateityp ist keine Anonymisierung. Der Export hat keinen Zugriff auf den privaten Ordner der Systemtastatur. Lokal in Downloads speichern und privat übertragen. Die ZIP und die daraus erzeugte Tastatur-APK mit dem eingebetteten Modell nicht veröffentlichen.

## Lokaler Build

Der JVM-Zusatz ist für den privaten Desktop-Build gedacht. Die öffentliche Morphe-Quelle bleibt unverändert. Benötigt werden die [Build-Werkzeuge](../../TESTING.md#reproduzierbarer-build), die unveränderte signierte dev.7-MPP, das eigene Original und ein eigener Android-Signierschlüssel. Die geprüfte Kombination verwendete den Desktop-Launcher mit Patcher 2.9.1-dev.10. Die Optionen gehören direkt hinter den zugehörigen Patch.

```bash
bash tools/galaxy-transfer/build.sh "$PWD/build/deps" "$PWD/build/test.mpp"
morphe patch --unsigned --exclusive --validate \
  -p "$DEV7" --enable="Change package name" "-O=packageName=org.ungoogled.galaxytest" \
  --enable="Change app name" "-O=appName=Sprachpakete" --enable="Disable telemetry" \
  -p "$PWD/build/test.mpp" --enable="Galaxy language test" -o "$PWD/build/unsigned.apk" "$APK"
apksigner sign --ks "$KEYSTORE" --out "$PWD/build/Sprachpakete-2.5.apk" "$PWD/build/unsigned.apk"
apksigner verify --verbose "$PWD/build/Sprachpakete-2.5.apk"
python3 tools/tests/galaxytransfer/verify_apk.py "$PWD/build/deps/aapt2" "$PWD/build/Sprachpakete-2.5.apk"
ANDROID_JAR="$PWD/build/deps/android-36/android.jar" bash tools/tests/galaxytransfer/run.sh
```
