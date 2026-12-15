# Deutsches Werksmodell lokal übernehmen

Die Vorschau **2.11.0-dev.7** prüft, ob Honeyboard ein vorhandenes Basismodell als vorinstallierte Sprache einlesen kann. Sie enthält kein Samsung-Modell. Ein erfolgreiches Patchprotokoll belegt den Einbau der Dateien. Ob Samsung das Modell im Flugmodus registriert und deutsche Sätze ergänzt, ist noch offen.

Verwende nur Dateien, die du von deinem eigenen Gerät für diesen Zweck nutzen darfst. ZIP und gepatchte Tastatur enthalten das Modell im Klartext und gehören weder in Git noch in öffentliche Freigaben. Die eigenständige Export-App benötigt keine Android-Berechtigungen, hat keinen Internetzugriff und installiert keine Tastatur.

## Auf dem Galaxy

1. **Deutsch für Honeyboard** (Version 1.1, Dateiname `Honeyboard-DE-Export-1.1.apk`, Paket `org.ungoogled.honeyboardexport`) öffnen. Ein vorhandenes deutsches Layout allein genügt nicht.
2. Bei **Werksdateien gefunden** auf **ZIP speichern** tippen und **Downloads** auf dem Gerät wählen. Die Datei heißt `Honeyboard-DE.zip`. Über USB oder eine direkte lokale Übertragung auf das Xiaomi kopieren. Die Export-App kann danach wieder entfernt werden.
3. Bei **Kein exportierbares Modell** auf **Suchorte anzeigen** tippen. Version 1.1 prüft zuerst die sechs `SwiftKey`-Unterordner und anschließend die sechs übergeordneten Systemordner. Version 1.0 ließ die zweite Gruppe aus. Exportiert werden nur passende Werksdateien `de` und `de.apklm`. Varianten `de_tf` und `de_pp` werden separat gemeldet.
4. **Zugriff verweigert** bedeutet, dass mindestens eine Prüfung am jeweiligen Ort blockiert wurde. Bei **nicht sichtbar** kann Android einen Ordner verbergen oder der Ordner kann fehlen. Auch wenn der Export erfolglos bleibt, kann die Tastatur ein nachgeladenes Modell in ihrem geschützten Speicher verwenden. Das Diagnoseresultat enthält keine Eingaben. ZIP und Modell privat behalten.

Falls die Systemordner für Apps gesperrt sind, kann die [ADB-Variante](../export_german_model.py) mit Python 3 und [Android Platform Tools](https://developer.android.com/tools/releases/platform-tools) dieselben Werksdateien prüfen. Das Galaxy per USB mit dem eigenen PC verbinden, USB-Debugging vorübergehend aktivieren und nur diesen PC bestätigen. Im Ordner mit `adb.exe` und dem Skript unter Windows `py export_german_model.py --adb .\\adb.exe` ausführen. Anschließend USB-Debugging wieder ausschalten. Es wird kein Root-Zugriff angefordert.

## Auf dem Xiaomi

1. Eine zweite funktionierende Tastatur behalten. In Morphe die [Vorschau](../../README.md#patch-quelle-einrichten) aktualisieren und die Samsung-Originaldatei **5.9.40.75, Build 594075400, 134.890.556 Byte** wählen.
2. **Enable non-One UI ROM support** einschalten. Für ein Update den bisherigen Paketnamen und Signierschlüssel beibehalten. **Import German Samsung model** einschalten und über das Zahnrad die lokale ZIP wählen. Der Patch akzeptiert keine gewöhnliche Tastatur-APK, kein Benutzerwörterbuch und keine Store-Downloads.
3. Zur getrennten Prüfung von Samsung **Local word completion**, **Local autocorrect**, **Personal local dictionary**, **On-device keyboard microphone**, **Paste clipboard images**, **Use bundled typing layouts** und **Hide predictive text download prompt** ausschalten. Eine Aktivierung von **Remove internet permission** ist für den Flugmodustest optional.
4. Neu patchen und installieren. Flugmodus einschalten, Tastatur öffnen und **Texterkennung → Deutsch** prüfen. In einer lokalen Notiz „Guten Mor“ tippen. Prüfen, ob Deutsch aktivierbar bleibt, ein Vorschlag eingesetzt werden kann und das nach erneutem Öffnen wieder funktioniert. Einen angebotenen Download oder eine Fehlermeldung als offenen Befund festhalten. Keine persönlichen Eingaben teilen.
5. Ohne passendes Modell **Import German Samsung model** abwählen. Die lokale Wortergänzung funktioniert unabhängig vom Samsung-Dienst. Für die stabilste Anzeige zunächst **Prefer Samsung suggestion bar** ausschalten.

## Selbst bauen

Im Repository mit JDK 21, Linux und den [geprüften Build-Werkzeugen](../../TESTING.md#reproduzierbarer-build) ausführen.

```bash
bash tools/galaxy-export/build.sh "$PWD/build/deps" "$PWD/build/export-unsigned.apk"
apksigner sign --ks /pfad/zum/eigenen.keystore --out build/Honeyboard-DE-Export.apk build/export-unsigned.apk
apksigner verify --verbose build/Honeyboard-DE-Export.apk
```

Der Exporter liest nur die direkte Verzeichnisebene. Bei einer werksseitigen `.apklm` liest er dafür die regulären Daten unter `assets/`. Er unterstützt die im Code genannten statischen Dateiendungen und eine `config.xml` mit numerischer Version. Er prüft Grenzen, Struktur und aufgelöste Pfade. Er kann die Lizenz, die tatsächliche Modellsprache und die Kompatibilität der nativen Engine nicht feststellen. Nur eigene, vertrauenswürdige Exporte verwenden.
