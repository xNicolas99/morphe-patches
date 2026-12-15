# DE-Sprachtest für ein eigenes Galaxy

Dies ist ein separater privater Test mit Honeyboard 5.9.40.75, Build 594075400. Auf dem getesteten Galaxy zeigte der Werksdatenexport für Version 5.9.45.6 unter SwiftKey nur `en_us_tf` und `ko`. Die statische Prüfung von Build 594075400 ordnet die deutsche ID `0x00100000` der SwiftKey-Liste zu. Die Xt9-Liste enthält nur die drei chinesischen Varianten HK, CN, TW oder ist leer. Aus der sichtbaren Ordnerliste ergibt sich kein deutsches Basismodell für die Zielversion.

## Auf dem Galaxy

1. **DE-Sprachtest.apk** auf dem Galaxy als separate App installieren. Paketname `org.ungoogled.galaxytest`. Bei einer Aufforderung zum Ersetzen der Samsung-Tastatur abbrechen. Die Test-App hat einen eigenen Schlüssel und ersetzt weder die Systemtastatur noch die frühere Export-App.
2. **DE-Sprachtest** bei bestehender Internetverbindung starten und **Sprachen öffnen** wählen. Über **Eingabesprachen verwalten** nach Deutsch suchen und in der Testkopie regulär herunterladen. Bei Bedarf über **Einstellungen der Kopie** gehen. Beide Eingabedienste sind in dieser Kopie deaktiviert.
3. Zurück zum DE-Sprachtest gehen. **Erneut prüfen** zeigt den Status. Der letzte beobachtete Zahlencode im Prozess kann auch zu einem anderen Sprachabruf der Testkopie gehören. Keine Gerätekennungen, Eingaben oder kompletten Protokolle weitergeben.
4. Bei **Modell gefunden · de** nur dann **ZIP speichern** wählen, wenn du die Sprachdaten für diesen Zweck verwenden darfst. Lokal in Downloads speichern und privat auf das Xiaomi übertragen. ZIP und Test-APK nicht veröffentlichen. Bei **de_tf** bleibt der andere Ordnername erhalten. Diese ZIP passt noch nicht zu dev.7. Bei 1004 oder fehlender Datei ist die Übernahme offen.
5. Die Testkopie kann nach erfolgreicher lokaler Sicherung deinstalliert werden. Dabei werden nur ihre eigenen App-Daten entfernt. Die vorherige App „Deutsch für Honeyboard“ bleibt davon unabhängig.

## Auf dem Xiaomi

Mit dev.7 die Originaldatei 594075400 neu patchen und **Import German Samsung model** nur für eine passende `Honeyboard-DE.zip` einschalten. Die [Anleitung](../galaxy-export/README.md) beschreibt den isolierten Test im Flugmodus. Die Geräteprüfung und die Ausführung der nativen Engine stehen noch aus.

## Umfang und Datenschutz

Die Test-App basiert auf einer separat signierten Kopie der vom Nutzer bereitgestellten Samsung-APK. Sie besitzt Netzwerkzugriff für den originalen Samsung-Dienst. Der Patch „Disable telemetry“ schränkt bestimmte Analysedienste ein. Eine vollständige Kontrolle aller Verbindungen der Samsung-App ist damit nicht gewährleistet. Es gibt keine Änderung der Geräteidentität oder der Dienstentscheidung. Die von Samsung ermittelte aufrufende Paketkennung gehört zur Kopie. Dienst oder System können die Kopie ablehnen.

Die Zusatzfunktion zeigt ausschließlich numerische Ergebnisse im Arbeitsspeicher. Sie sucht unter dem eigenen Android-Verzeichnis `getDir("SwiftKey", 0)` nach `de` und `de_tf`. Das Verzeichnis der Originaltastatur ist nicht zugänglich. Nur die geprüften statischen Dateiformate können nach Auswahl eines Speicherziels in eine ZIP gelangen. Der Export beansprucht keine Speicherberechtigung. Änderungen der Werksdateisuche in der eigenständigen Export-App sind für diesen Weg nicht erforderlich.

## Lokaler Build

Der JVM-Zusatz ist für den privaten Desktop-Build gedacht. Die öffentliche Morphe-Quelle bleibt unverändert. Benötigt werden die [Build-Werkzeuge](../../TESTING.md#reproduzierbarer-build), die unveränderte signierte dev.7-MPP, das eigene Original und ein eigener Android-Signierschlüssel. Die geprüfte Kombination verwendete den Desktop-Launcher mit Patcher 2.9.1-dev.10. Die Optionen gehören direkt hinter den zugehörigen Patch.

```bash
bash tools/galaxy-transfer/build.sh "$PWD/build/deps" "$PWD/build/test.mpp"
morphe patch --unsigned --exclusive --validate \
  -p "$DEV7" --enable="Change package name" "-O=packageName=org.ungoogled.galaxytest" \
  --enable="Change app name" "-O=appName=DE-Sprachtest" --enable="Disable telemetry" \
  -p "$PWD/build/test.mpp" --enable="Galaxy language test" -o "$PWD/build/unsigned.apk" "$APK"
apksigner sign --ks "$KEYSTORE" --out "$PWD/build/DE-Sprachtest.apk" "$PWD/build/unsigned.apk"
apksigner verify --verbose "$PWD/build/DE-Sprachtest.apk"
ANDROID_JAR="$PWD/build/deps/android-36/android.jar" bash tools/tests/galaxytransfer/run.sh
```
