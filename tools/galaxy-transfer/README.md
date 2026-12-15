# DE-Sprachtest für ein eigenes Galaxy

Dies ist ein separater privater Test mit Honeyboard 5.9.40.75, Build 594075400. Auf dem getesteten Galaxy zeigte der Werksdatenexport für Version 5.9.45.6 unter SwiftKey nur `en_us_tf` und `ko`. Die statische Prüfung von Build 594075400 ordnet die deutsche ID `0x00100000` der SwiftKey-Liste zu. Die Xt9-Liste enthält nur die drei chinesischen Varianten HK, CN, TW oder ist leer. Aus der sichtbaren Ordnerliste ergibt sich kein deutsches Basismodell für die Zielversion.

## Auf dem Galaxy

1. **DE-Sprachtest-1.6.apk** auf dem Galaxy installieren. Als Update mit demselben Schlüssel installieren. Die bisherige Kopie bis zum erfolgreichen Export behalten und ihre App-Daten erhalten. Der Paketname bleibt `org.ungoogled.galaxytest`. Bei einer Aufforderung zum Ersetzen der Samsung-Tastatur abbrechen. Die Samsung-Versionsnummer bleibt erhalten. Der neue Startbildschirm zeigt **TEST 1.6**.
2. Bei bereits aktiver Texterkennung **Erneut prüfen** wählen. Nur bei fehlendem Modellordner mit Internetverbindung **Texterkennung öffnen** wählen. Falls **Deutsch** ausgeschaltet ist, einmal einschalten und einen angebotenen Download abwarten. Bei bereits aktivem Schalter die Einstellung belassen. Nur wenn Deutsch fehlt, unten **Eingabesprachen öffnen** und Deutsch auswählen. Beide Eingabedienste der Kopie bleiben deaktiviert.
3. Zurück zum DE-Sprachtest gehen. Falls die Sprachseite abstürzt, die Test-App bei Bedarf neu starten und **Erneut prüfen** wählen. Bei Problemen nur den Bereich **Dateiprüfung** oder **Startdiagnose** als Screenshot teilen. Beim erneuten Öffnen der Sprachseite wird das Ergebnis zurückgesetzt. Der letzte Zahlencode kann auch zu einem anderen Sprachabruf der Testkopie gehören.
4. Bei **Modell gefunden · de** oder **Modell gefunden · de_tf** nur dann **ZIP speichern** wählen, wenn du die Sprachdaten für diesen Zweck verwenden darfst. Lokal in Downloads speichern und privat auf das Xiaomi übertragen. ZIP und Test-APK nicht veröffentlichen. Bei **de_tf** bleibt der andere Ordnername erhalten. Für `Honeyboard-DE-TF.zip` wird dev.8 benötigt. Die Dateinamen unverändert lassen. Bei 1004 oder fehlender Datei ist die Übernahme offen.
5. Die Testkopie kann nach erfolgreicher lokaler Sicherung deinstalliert werden. Dabei werden nur ihre eigenen App-Daten entfernt. Die vorherige App „Deutsch für Honeyboard“ bleibt davon unabhängig.

## Auf dem Xiaomi

Mit dev.8 die Originaldatei 594075400 neu patchen und **Import German Samsung model** für eine passende `Honeyboard-DE.zip` oder `Honeyboard-DE-TF.zip` einschalten. Die [Anleitung](../galaxy-export/README.md) beschreibt den isolierten Test im Flugmodus. Die Geräteprüfung und die Ausführung der nativen Engine stehen noch aus.

## Umfang und Datenschutz

Die Test-App basiert auf einer separat signierten Kopie der vom Nutzer bereitgestellten Samsung-APK. Sie besitzt Netzwerkzugriff für den originalen Samsung-Dienst. Der Patch „Disable telemetry“ schränkt bestimmte Analysedienste ein. Eine vollständige Kontrolle aller Verbindungen der Samsung-App ist damit nicht gewährleistet. Es gibt keine Änderung der Geräteidentität oder der Dienstentscheidung. Die von Samsung ermittelte aufrufende Paketkennung gehört zur Kopie. Dienst oder System können die Kopie ablehnen.

Die Startseite läuft ab Test 1.1 im eigenen Prozess `:report` mit einer einfachen Android-Application. Die Sprachseite läuft weiter im Hauptprozess der Kopie. Für Samsungs Android-Erweiterungen verwendet sie den vorhandenen Adapter für One-UI-Methoden und Felder. Die engere Auswahl lässt die Prüfungen der Anbieter und den Ablauf der Samsung-Anfrage unverändert.

Test 1.2 lässt den Eintrag für `HoneyIndexableSearchProvider` aus dem Manifest der Kopie weg. Diese Komponente versorgt die systemweite Einstellungssuche. Ihr `attachInfo` bricht mit einer `SecurityException` ab, wenn der Anbieter wie in Test 1.1 als privat markiert ist. Die Sprachseiten lassen sich innerhalb der Kopie direkt aufrufen. Die alte Startdiagnose wird beim Update ausgeblendet und beim nächsten Versuch überschrieben.

Test 1.3 öffnet die Samsung-Seite `PredictiveTextSettings` direkt innerhalb der Kopie. Die allgemeinen Einstellungen sind beim Zugriff auf einen Datenanbieter abgestürzt. Der genaue Anbieter lässt sich aus dem vorliegenden Bericht nicht ablesen. Die Seite zur Auswahl der Eingabesprachen listet auch aktive Sprachen. Ihr Eintrag allein belegt kein exportierbares Modell. Beim Einschalten der deutschen Texterkennung beobachtet die Testkopie die vorhandene Samsung-Prüfung `isPreloadedOrDownloadedLanguage` für `0x00100000`. Das Ergebnis und die Entscheidung über einen Download bleiben unverändert.

Test 1.4 unterscheidet leere Ordner, nicht unterstützte Dateitypen, Konfigurationsfehler und fehlende Binärdaten. Die lokale Dateiprüfung zeigt bei Ablehnung eine begrenzte Übersicht aus Dateitypen, Anzahl und Größe. Sie zeigt keine Modellinhalte oder persönlichen Wörter. Android kann über mehrere Pfade auf den übergeordneten App-Ordner verweisen. Die Prüfung löst diesen Pfad auf und lehnt symbolische Links am SwiftKey-Ordner, am Sprachordner und an einzelnen Dateien weiterhin ab.

Test 1.5 unterstützt bei `de_tf` auch die Modellteile `.lm1`, `.lm2` und `.lm3`, JSON-Metadaten bis 64 KiB pro Datei und einen Unterordner mit zugelassenen Dateitypen. Auf dem Testgerät hatte die vorherige Prüfung diese Struktur abgewiesen. Die Kopie hat keine aktive Eingabemethode. Persönliche Dateinamen, Links und tiefere Verzeichnisse werden abgewiesen. Bei Problemen zeigt die App auch die Dateitypen aus einem Unterordner. Die Prüfung der Struktur belegt keine erfolgreiche Vorhersage.

Test 1.6 erkennt den exakten Dateinamen `.config` sowohl direkt unter `de_tf` als auch in `emoji_search`. Nur dieser Modellunterordner ist zugelassen. Das Galaxy bestätigte beide Punktdateien und 15 passende Dateien. Die Freigabe der Speichertaste zeigt eine erfolgreiche Strukturprüfung. Sie belegt weder das Speichern selbst noch die Funktionsfähigkeit der nativen Vorhersage.

Die Diagnose speichert für einen Versuch die Startzeit, gegebenenfalls das Ja/Nein-Ergebnis der deutschen Modellprüfung, einen numerischen Ergebniscode und gegebenenfalls den letzten Java-Fehler im privaten Ordner ohne Datensicherung. Zugelassen sind Startphase, Fehlerklasse und höchstens sieben Methoden mit Zeilennummern. Meldungstexte, Dateinamen und Eingaben werden ausgelassen. Android erhält den Fehler wie gewohnt. Steht kein Java-Bericht zur Verfügung, kann Android für den eigenen Hauptprozess einen Beendigungsgrund liefern. Die Anzeige berücksichtigt einen Versuch höchstens 24 Stunden. Der nächste Aufruf der Sprachseite oder der Einstellungen überschreibt die Daten. Die Diagnose wird weder versendet noch mit dem Modell exportiert.

Der Export sucht unter dem eigenen Android-Verzeichnis `getDir("SwiftKey", 0)` nach `de` und `de_tf`. Das Verzeichnis der Originaltastatur ist nicht zugänglich. Nur die geprüften statischen Dateiformate können nach Auswahl eines Speicherziels in eine ZIP gelangen. Der Export beansprucht keine Speicherberechtigung.

## Inhalt der ZIP

Die ZIP enthält die zugelassenen Dateien aus dem eigenen deutschen Sprachordner der separaten Kopie. Dazu gehören die Konfiguration, das Wortmodell, JSON-Dateien sowie bei diesem Paket die Emoji-Suche. Der Export enthält keine zusätzliche Diagnose. Die Inhalte der Modellteile und Metadaten werden unverändert kopiert. Die Prüfung nach Namen, Größe und Dateityp ist keine Anonymisierung. Der Export hat keinen Zugriff auf den privaten Ordner der Systemtastatur. Lokal in Downloads speichern und privat übertragen. Die ZIP und die daraus erzeugte Tastatur-APK mit dem eingebetteten Modell nicht veröffentlichen.

## Lokaler Build

Der JVM-Zusatz ist für den privaten Desktop-Build gedacht. Die öffentliche Morphe-Quelle bleibt unverändert. Benötigt werden die [Build-Werkzeuge](../../TESTING.md#reproduzierbarer-build), die unveränderte signierte dev.7-MPP, das eigene Original und ein eigener Android-Signierschlüssel. Die geprüfte Kombination verwendete den Desktop-Launcher mit Patcher 2.9.1-dev.10. Die Optionen gehören direkt hinter den zugehörigen Patch.

```bash
bash tools/galaxy-transfer/build.sh "$PWD/build/deps" "$PWD/build/test.mpp"
morphe patch --unsigned --exclusive --validate \
  -p "$DEV7" --enable="Change package name" "-O=packageName=org.ungoogled.galaxytest" \
  --enable="Change app name" "-O=appName=DE-Sprachtest" --enable="Disable telemetry" \
  -p "$PWD/build/test.mpp" --enable="Galaxy language test" -o "$PWD/build/unsigned.apk" "$APK"
apksigner sign --ks "$KEYSTORE" --out "$PWD/build/DE-Sprachtest-1.6.apk" "$PWD/build/unsigned.apk"
apksigner verify --verbose "$PWD/build/DE-Sprachtest-1.6.apk"
python3 tools/tests/galaxytransfer/verify_apk.py "$PWD/build/deps/aapt2" "$PWD/build/DE-Sprachtest-1.6.apk"
ANDROID_JAR="$PWD/build/deps/android-36/android.jar" bash tools/tests/galaxytransfer/run.sh
```
