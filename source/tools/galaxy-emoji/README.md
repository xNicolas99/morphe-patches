# Galaxy-Emojis 1.0

Diese kleine Android-App zeigt dir die Emoji-Schrift deines Galaxy. Mit einer eigenen, für diesen Zweck nutzbaren Schrift kannst du das Raster in der Samsung-Tastatur auf einem zweiten Gerät anpassen. Du kannst die Darstellung zuerst auf dem Galaxy vergleichen. Der Test auf echter Hardware steht noch aus.

## Auf dem Galaxy

1. Die Hilfs-App **Galaxy-Emojis** installieren und öffnen. Sie benötigt Android 12 oder neuer. Eine ZIP mit der Installationsdatei zuerst entpacken. Die App hat ein eigenes Symbol und benötigt weder eine aktivierte Tastatur noch eine Anmeldung.
2. Die Vorschau mit der Tastatur vergleichen, insbesondere 😀, 😁, 🫠, 🥺 und 🥹. Falls die Vorschau anders aussieht, den Export überspringen.
3. **Emoji-ZIP speichern** wählen, lokal in Downloads speichern und `Honeyboard-Emojis.zip` unverändert auf das zweite Gerät übertragen. Bei einer Fehlermeldung reicht der Text der Meldung.

## Auf dem Xiaomi

1. In Morphe Manager die Patchquelle auf **2.11.0-dev.14** oder neuer aktualisieren und die unveränderte Samsung-APK **5.9.40.75, Build 594075400, 134.890.556 Byte** aus dem Speicher wählen.
2. Die bisherige Patchauswahl beibehalten. Im neuen Patch **Galaxy emoji style** über das Zahnrad unter **Emoji font ZIP** die Datei `Honeyboard-Emojis.zip` auswählen. **Emoji 17 picker** aktiviert zusätzlich den neueren Katalog. Unter **Import Samsung language packs** bleibt die separate Sprach-ZIP ausgewählt.
3. Patchen, mit demselben Paketnamen und demselben Schlüssel als Update installieren. Eine zweite Tastatur als Reserve behalten. Im Bericht auf `Galaxy emoji font embedded` achten.
4. Eine neue Notiz öffnen. Das Emoji-Raster, den langen Druck auf ein Handzeichen und die Vorschau mit dem Galaxy vergleichen. Anschließend die eingegebenen Zeichen in der Notiz prüfen. Darstellung in der Notiz, in Messengern oder auf anderen Geräten kann abweichen.

Für die Rückkehr zur Systemdarstellung **Galaxy emoji style** abwählen, das Original mit den übrigen Optionen erneut patchen und als Update installieren.

## Grenzen und Privatsphäre

- Die App verwendet die Android-Schriftauswahl für das feste Zeichen 😀. Wenn die Datei darüber nicht verfügbar ist, prüft sie öffentlich sichtbare Systemschriften mit „emoji“ im Namen. Es gibt keinen Zugriff auf Tastaturdaten, Nachrichten, persönliche Wörterbücher oder Kontakte. Die App fordert keine Berechtigungen an.
- Die ZIP enthält genau eine Datei `emoji.ttf`. Der Export unterstützt einzelne OpenType-Farbschriften mit einer passenden Zeichentabelle bis 96 MiB. Schriftsammlungen und fehlende oder unlesbare Schriften werden übersprungen. Nur eigene vertrauenswürdige Exporte verwenden. Die Strukturprüfung ist kein Echtheitsnachweis.
- Ein Dateianbieter im Android-Speicherdialog kann selbst Daten synchronisieren. Die Schrift-ZIP und die selbst gepatchte APK enthalten die Schrift und gehören in deinen privaten Speicher. Der öffentliche Patch enthält keine Samsung-Schrift.
- Ein fehlendes Symbol kann aus der Systemschrift stammen oder als Kästchen erscheinen. Die Schrift des Systems, die Buchstabentasten und die Unicode-Eingabe bleiben unverändert.

## Selbst bauen

Nach dem [Einrichten der Werkzeuge](../../README.md) mit einem JDK 21 im Suchpfad aus dem Projektordner starten.

```sh
bash tools/galaxy-emoji/build.sh /pfad/zu/deps /tmp/galaxy-emoji-unsigned.apk
```

Der Ausgabeweg muss neu sein. Die APK vor der Installation mit einem eigenen Android-Schlüssel signieren. Die App hat die Paketkennung `org.ungoogled.honeyboardemoji`.
