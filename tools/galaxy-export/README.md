# Deutsches Werksmodell lokal übernehmen

Die Vorschau **2.11.0-dev.11** prüft, ob Honeyboard ein vorhandenes Basismodell als vorinstallierte Sprache einlesen kann. Sie enthält kein Samsung-Modell. Ein erfolgreiches Patchprotokoll belegt den Einbau der Dateien. Ob Samsung das Modell im Flugmodus registriert und deutsche Sätze ergänzt, ist noch offen.

Verwende nur Dateien, die du von deinem eigenen Gerät für diesen Zweck nutzen darfst. ZIP und gepatchte Tastatur enthalten das Modell im Klartext und gehören weder in Git noch in öffentliche Freigaben. Die eigenständige Export-App benötigt keine Android-Berechtigungen, hat keinen Internetzugriff und installiert keine Tastatur.

## Separate Testkopie auf dem Galaxy

Bei `de_tf` in der **Testkopie** zur [Anleitung für Sprachpakete](../galaxy-transfer/README.md) wechseln. Die folgenden Schritte für Werksdateien sind dann entbehrlich. Der Testkopie steht der reguläre Samsung-Sprachdienst zur Verfügung. Beide Varianten verwenden unten dieselbe Importoption.

## Werksdateien auf dem Galaxy

1. **Deutsch für Honeyboard** (Version 1.2, Dateiname `Honeyboard-DE-Export-1.2.apk`, Paket `org.ungoogled.honeyboardexport`) öffnen. Ein vorhandenes deutsches Layout allein genügt nicht.
2. Bei **Werksdateien gefunden** auf **ZIP speichern** tippen und **Downloads** auf dem Gerät wählen. Die Datei heißt `Honeyboard-DE.zip`. Über USB oder eine direkte lokale Übertragung auf das Xiaomi kopieren. Die Export-App kann danach wieder entfernt werden.
3. Bei **Kein exportierbares Modell** die angezeigte Liste der Werksdateien prüfen. Die App zeigt bis zu 96 einfache Namen je lesbarem Systemordner an. Sie liest dafür nur die erste Ebene. Die Zahl der Einträge schließt ausgeblendete Namen ein. Persönliche App-Ordner werden nicht durchsucht. Unter **Suchorte anzeigen** stehen die Einzelbefunde. Die App prüft wie die Original-APK zuerst die sechs `SwiftKey`-Unterordner und anschließend die sechs übergeordneten Systemordner.
4. **Zugriff verweigert** bedeutet, dass mindestens eine Prüfung am jeweiligen Ort blockiert wurde. Bei **nicht sichtbar** kann Android einen Ordner verbergen oder der Ordner kann fehlen. Auch wenn der Export erfolglos bleibt, kann die Tastatur ein nachgeladenes Modell in ihrem geschützten Speicher verwenden. Das Diagnoseresultat enthält keine Eingaben. ZIP und Modell privat behalten.

Seit Version 1.2 erkennt die App auch Schreibweisen wie `DE`, `de-DE`, `de_DE` oder `com.sec.android.lm.swiftkey.de` mit und ohne `.apklm`. Sie prüft weiterhin Struktur, Version und Binärdaten. Die Zuordnung nach dem Dateinamen ist eine Annahme. Der Export an sich belegt weder Sprache noch Verwendbarkeit. Varianten wie `de_CH`, `de_tf` und `de_pp` werden nicht als normales deutsches Basismodell exportiert.

Die App fragt über Android genau die Tastatur `com.samsung.android.honeyboard` und die zwei Paketnamen `com.sec.android.lm.swiftkey.de` und `com.sec.android.lm.swiftkey.de_tf` ab. Ob das Galaxy Sprachpakete separat installiert, ist unbekannt. Die App prüft zusätzlich die öffentlichen Assets eines separaten deutschen Systempakets, wenn es im Werkszustand auf einer unterstützten Systempartition liegt. Nachträgliche Downloads im geschützten Speicher bleiben unzugänglich.

Ist ADB schon eingerichtet, genügt bei lesbaren PRISM-Ordnern auch `adb shell ls -1 /prism/sipdb/SwiftKey /prism/sipdb` zur Anzeige der Dateinamen.

Falls die Systemordner für Apps gesperrt sind, kann die [ADB-Variante](../export_german_model.py) mit Python 3 und [Android Platform Tools](https://developer.android.com/tools/releases/platform-tools) die Standardnamen `de` und `de.apklm` überprüfen. Das Galaxy per USB mit dem eigenen PC verbinden, USB-Debugging vorübergehend aktivieren und nur diesen PC bestätigen. Im Ordner mit `adb.exe` und dem Skript unter Windows `py export_german_model.py --adb .\\adb.exe` ausführen. Anschließend USB-Debugging wieder ausschalten. Es wird kein Root-Zugriff angefordert.

## Auf dem Xiaomi

1. Eine zweite funktionierende Tastatur behalten. In Morphe die [Vorschau](../../README.md#patch-quelle-einrichten) aktualisieren und die Samsung-Originaldatei **5.9.40.75, Build 594075400, 134.890.556 Byte** direkt aus dem Gerätespeicher wählen. Ein Archiv mit der Original-APK zuerst entpacken.
2. **Enable non-One UI ROM support** einschalten. Für ein Update den bisherigen Paketnamen und Signierschlüssel beibehalten. **Import Samsung language packs** einschalten und über das Zahnrad unter **Language pack ZIP** die unveränderte `Honeyboard-Sprachen.zip`, `Honeyboard-DE-TF.zip` oder `Honeyboard-DE.zip` wählen. Im Protokoll zeigt `Galaxy language packs embedded` die Anzahl der eingebetteten Pakete. Der Patch akzeptiert keine gewöhnliche Tastatur-APK, kein Benutzerwörterbuch und keine direkt heruntergeladenen Store-Archive.
3. Zur getrennten Prüfung von Samsung **Local word completion**, **Local autocorrect**, **Personal local dictionary**, **On-device keyboard microphone**, **Paste clipboard images**, **Use bundled typing layouts** und **Hide predictive text download prompt** ausschalten. Eine Aktivierung von **Remove internet permission** ist für den Flugmodustest optional.
4. Neu patchen und installieren. Flugmodus einschalten, Tastatur öffnen und **Texterkennung → Deutsch** prüfen. In einer lokalen Notiz „Guten Mor“ tippen. Prüfen, ob Deutsch aktivierbar bleibt, ein Vorschlag eingesetzt werden kann und das nach erneutem Öffnen wieder funktioniert. Einen angebotenen Download oder eine Fehlermeldung als offenen Befund festhalten. Keine persönlichen Eingaben teilen.
5. Ohne passendes Modell **Import Samsung language packs** abwählen. Die lokale Wortergänzung funktioniert unabhängig vom Samsung-Dienst. Für die stabilste Anzeige zunächst **Prefer Samsung suggestion bar** ausschalten.

## Selbst bauen

Im Repository mit JDK 21, Linux und den [geprüften Build-Werkzeugen](../../TESTING.md#reproduzierbarer-build) ausführen.

```bash
bash tools/galaxy-export/build.sh "$PWD/build/deps" "$PWD/build/export-unsigned.apk"
apksigner sign --ks /pfad/zum/eigenen.keystore --out build/Honeyboard-DE-Export.apk build/export-unsigned.apk
apksigner verify --verbose build/Honeyboard-DE-Export.apk
```

Der Exporter liest nur die direkte Verzeichnisebene. Bei einer werksseitigen `.apklm` liest er dafür die regulären Daten unter `assets/`. Er unterstützt die im Code genannten statischen Dateiendungen und eine `config.xml` mit numerischer Version. Er prüft Grenzen, Struktur und aufgelöste Pfade. Er kann die Lizenz, die tatsächliche Modellsprache und die Kompatibilität der nativen Engine nicht feststellen. Nur eigene, vertrauenswürdige Exporte verwenden.
