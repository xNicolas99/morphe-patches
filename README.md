# Nicolas Keyboard Patches · 2.11.0-dev.8

Experimentelle Vorschau für Morphe Manager mit 38 Patches für Samsung Keyboard. Vier Patchprofile mit der Original-APK 594075400 geprüft. Der erneute Gerätetest steht aus. Keine Samsung-APK oder proprietären Sprachmodelle enthalten.

Unter **Patch-Quellen → Patch-Quelle hinzufügen → Remote** diese vollständige URL eintragen.

```text
https://raw.githubusercontent.com/xNicolas99/morphe-patches/honeyboard-preview/patches-bundle.json
```

[Anleitung und empfohlene Konfiguration](source/README.md) · [Testplan für HyperOS](source/TESTING.md) · [Kompatibilität](source/PATCH_COMPATIBILITY.md) · [Einschränkungen](source/KNOWN_LIMITATIONS.md)

[MPP für den lokalen Import](./patches-2.11.0-dev.8.mpp) · [SHA-256](SHA256SUMS) · [Zugehöriger Quellcode](source) · [Audit](source/FINDINGS.md)

**Neu in dev.8** ist der Import des eigenen deutschen Transformer-Modells. [DE-Sprachtest 1.6](source/tools/galaxy-transfer/README.md) erkannte auf dem Galaxy die zwei Punktdateien und 15 passende Dateien. Die ZIP privat auf das Xiaomi übertragen. Im Manager das Original **5.9.40.75, Build 594075400** auswählen. **Import German Samsung model** nur mit einer eigenen, zulässigen `Honeyboard-DE-TF.zip` oder `Honeyboard-DE.zip` aktivieren. Über das Zahnrad die unveränderte ZIP auswählen. Nur diese selbst gepatchte APK enthält das eigene Modell.

**Für den Offline-Test** eine zweite Tastatur behalten, **Enable non-One UI ROM support** und **Disable telemetry** einschalten. Bei bestehender Installation Paketname und Signierschlüssel beibehalten. Lokale Vorschläge, Autokorrektur und persönliches Wörterbuch für den Test ausschalten. [Test im Flugmodus](source/tools/galaxy-export/README.md#auf-dem-xiaomi). Das Einlesen durch die native Engine auf HyperOS steht noch aus. Der Code 1004 des Samsung-Sprachdienstes kann bei einer Online-Abfrage weiterhin auftreten.

**Ohne ein eigenes Modell** den Import deaktiviert lassen und **Local word completion** einschalten. Für den ersten Test **Prefer Samsung suggestion bar** ausschalten. Nach einem Update der Quelle die Original-APK neu patchen und installieren.

Die Vorschau ist mit Ed25519 signiert. Der öffentliche Schlüsselfingerabdruck ist `9bf7 936e 9d74 9f05`. Vor dem Test eine zweite funktionierende Tastatur behalten. Wortvorschläge, automatische Tippfehlerkorrektur, persönliche Wörter, Offline-Mikrofon und Einfügen kopierter Bilder sind optional. Die Integration der Samsung-Vorschlagsleiste und des Navigationsmikrofons ist separat zuschaltbar. Die originale Samsung-Wortvorhersage setzt weiterhin passende Modelle voraus.

Dieser Fork basiert auf [bearinmind patches](https://github.com/bearinmindcat/morphe-patches). Es gelten die [GPLv3](LICENSE) und [NOTICE](NOTICE). Lizenzangaben zu den Wortlisten stehen [hier](source/patches/src/main/resources/samsungkeyboard/words/NOTICE.txt).
