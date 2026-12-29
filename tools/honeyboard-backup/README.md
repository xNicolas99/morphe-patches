# Honeyboard Sicherung 1.0

Mit dieser Android-App kannst du die Sprachmodelle und die Emoji-Schrift deiner **bisherigen gepatchten Tastatur** gemeinsam sichern. Voraussetzung ist Samsung Keyboard 5.9.40.75, Build 594075400, mit eingebetteten Paketen, beispielsweise aus dev.14. Die Sicherung läuft auf dem Gerät mit der gepatchten Tastatur. Android 13 oder höher ist erforderlich.

## Vor dem ersten Update

1. Die bisherige Tastatur installiert lassen. Die Installations-ZIP der Hilfs-App entpacken und die APK installieren. **Honeyboard Sicherung** im App-Menü öffnen.
2. Die App sucht die gepatchte Tastatur bei den installierten Eingabemethoden. Bei mehreren Treffern oder fehlendem Zugriff **Gepatchte APK auswählen** und die bisherige gepatchte APK öffnen. Die originale Samsung-APK enthält deine hinzugefügten Pakete nicht.
3. Die Liste kontrollieren. Fehlende Sprachen oder Schriften separat mit den Galaxy-Helfern [Sprachpakete](../galaxy-transfer/README.md) und [Galaxy-Emojis](../galaxy-emoji/README.md) sichern, solange das Galaxy verfügbar ist.
4. **Sicherung speichern** antippen und einen lokalen Speicherort wählen, beispielsweise Downloads. Auf **Sicherung geprüft** warten. Die App öffnet die gespeicherte ZIP erneut und vergleicht die Dateinamen und SHA-256-Prüfsummen mit der Auswahl. Wenn der Speicheranbieter kein erneutes Öffnen erlaubt, einen lokalen Ordner verwenden.
5. Die geprüfte `Honeyboard-Sicherung.zip`, die bisherigen Exporte, die funktionierende APK und den Morphe-Signierschlüssel privat sichern. Die Prüfung umfasst die angezeigten Pakete. Sie kann weder ausgelassene Sprachen ergänzen noch die Vorhersage auf dem Zielgerät prüfen.

## Umstieg auf Honeyboard Manager

1. Eine zweite funktionierende Tastatur behalten. In Morphe mit Quelle ab **2.11.0-dev.15** die unveränderte APK **Build 594075400, 134.890.556 Byte** ausdrücklich aus dem Speicher wählen. Die bisherige Paketumbenennung und denselben Signierschlüssel verwenden.
2. **Honeyboard Manager** aktivieren. Wenn du die Sicherung verwendest, **Galaxy emoji style** und **Import Samsung language packs** abwählen. Die übrigen funktionierenden Einstellungen einschließlich **Emoji 17 picker** beibehalten. Als Update installieren. Bei einem Konflikt die alte Tastatur installiert lassen und Paketnamen und Signierschlüssel prüfen.
3. Das neue Symbol **Honeyboard Manager** im App-Menü öffnen. Unter **Pakete importieren** die unveränderte `Honeyboard-Sicherung.zip` wählen. Die Vorschau prüfen und **Importieren** bestätigen. Alternativ die bisherigen Galaxy-Exporte einzeln oder die bisherige gepatchte APK auswählen. Bei der Übernahme ersetzt der Manager nur die angezeigten Sprachen bzw. die Schrift. Weitere ZIPs lassen sich danach ergänzen.
4. Gerät neu starten, gewünschte Eingabesprachen und Texterkennung prüfen, offline tippen und Emoji-Raster vergleichen. Die Ziel-App bestimmt die Darstellung der eingegebenen Zeichen. Eine erneute Anfrage an den Samsung-Sprachdienst kann weiter fehlschlagen.
5. Für spätere Updates **Honeyboard Manager** aktiviert lassen. Bei gleichem Paketnamen und Signierschlüssel bleiben die Daten im App-Speicher erhalten. Nach einer Änderung der Auswahl eine neue Sicherung anlegen.

Wenn die beiden bisherigen Importschalter beim ersten Patch mit Manager aktiv bleiben, liest er beim ersten Öffnen die eingebetteten Pakete der **neu installierten** APK ein. Das funktioniert, solange noch keine Auswahl gespeichert wurde. Scheitert die Übernahme, etwa bei vollem Speicher, bietet der Manager **Erneut prüfen** und den normalen Import an. Für spätere Änderungen den Import im Manager verwenden. Das Entfernen eines Pakets aus der Auswahl löscht weder die alte APK noch Exporte, Samsung-Downloads oder bereits registrierte Modelle. Einen früheren, für die Tastatur bereitgestellten Modellordner entfernt sie bei einem späteren Start, wenn ihn kein Prozess mehr verwendet und Samsung alle Sprachen darin aus einem neueren Ordner übernommen hat. Der Ordner einer aus der Auswahl entfernten Sprache bleibt deshalb erhalten.

## Daten und Grenzen

Die Hilfs-App fordert keine Berechtigungen an. Sie liest das Sprachverzeichnis der APK und nur die vom Patch eingebetteten Pakete. Sie hat keinen Zugriff auf die privaten Daten der Tastatur. Der Export enthält keine Chats, gelernten Wörter, Konten oder Einstellungen. Die ZIP ist unverschlüsselt. Behandle sie und die gepatchte APK als privat. Nur eigene, vertrauenswürdige und zur Nutzung freigegebene Dateien öffnen. Die Formatprüfung ist kein Herkunftsnachweis.

Die Hilfs-App hält beim Prüfen temporäre Dateien im eigenen Cache. Nach erfolgreicher Sicherung kann sie entfernt werden. Der integrierte Manager speichert seine Auswahl in einem separaten, vom automatischen Android-Backup ausgenommenen Verzeichnis der Tastatur. Der Manager fügt keine Berechtigungen hinzu. Bei Deinstallation oder Löschen der Tastaturdaten ist zur Wiederherstellung die separate Sicherung erforderlich.

Pro Galaxy-Export gelten weiterhin 16 Pakete und zusammen 128 MiB. Der Manager kann mehrere Exporte bis insgesamt 32 unterstützte Sprachmodelle und 384 MiB plus eine Emoji-Schrift bis 96 MiB zusammenführen. Für die temporären Prüfkopien und das Bereitstellen der Modelle wird zusätzlich freier Speicher benötigt. Der Manager lädt keine Sprachen herunter. Er greift weder in Samsungs Downloadordner noch in die Systemschrift ein.

## Bauen

```bash
bash tools/honeyboard-backup/build.sh /pfad/zu/build-inputs /absoluter/pfad/unsigned.apk
```

Der Eingabeordner enthält `android-36/android.jar`, `aapt2` und `r8.jar`. Benötigt werden außerdem JDK 17 oder neuer und Python 3. Die erzeugte APK vor einer Installation mit dem eigenen Android-Schlüssel signieren.
