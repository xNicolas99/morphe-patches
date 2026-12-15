# Nicolas Keyboard Patches · 2.11.0-dev.14

Experimentelle Vorschau für Morphe Manager mit 39 Patches für Samsung Keyboard. Drei Patchprofile mit der Original-APK 594075400 geprüft. Der erneute Gerätetest steht aus. Das Paket enthält weder die Samsung-APK noch Emoji-Schriften oder Sprachmodelle.

Unter **Patch-Quellen → Patch-Quelle hinzufügen → Remote** diese vollständige URL eintragen.

```text
https://raw.githubusercontent.com/xNicolas99/morphe-patches/honeyboard-preview/patches-bundle.json
```

[Anleitung und empfohlene Konfiguration](source/README.md) · [Testplan für HyperOS](source/TESTING.md) · [Kompatibilität](source/PATCH_COMPATIBILITY.md) · [Einschränkungen](source/KNOWN_LIMITATIONS.md)

[MPP für den lokalen Import](./patches-2.11.0-dev.14.mpp) · [SHA-256](SHA256SUMS) · [Zugehöriger Quellcode](source) · [Audit](source/FINDINGS.md)

**Galaxy emoji style** verwendet deine eigene Emoji-Schrift im Raster und in den Vorschaufenstern der Tastatur. Mit [Galaxy-Emojis](source/tools/galaxy-emoji/README.md) die Vorschau auf dem Galaxy prüfen, **Emoji-ZIP speichern** wählen und `Honeyboard-Emojis.zip` unverändert auf das Xiaomi übertragen. In Morphe den neuen Patch einschalten und die ZIP unter **Emoji font ZIP** wählen. Die Sprach-ZIP bleibt separat. Für den Emoji-17-Katalog zusätzlich **Emoji 17 picker** einschalten. Andere Apps und Empfänger bestimmen weiterhin selbst, wie die eingegebenen Zeichen aussehen. Die Schrift und die gepatchte Tastatur privat aufbewahren.

**Sprachpakete.** In [Sprachpakete 2.5](source/tools/galaxy-transfer/README.md) die gewünschten vorhandenen SwiftKey-Modelle markieren oder **Alle auswählen** nutzen. Bis zu 16 Pakete und zusammen höchstens 128 MiB vor dem Packen sind möglich. In Morphe das unveränderte Original **5.9.40.75, Build 594075400, 134.890.556 Byte** ausdrücklich aus dem Gerätespeicher auswählen. Der bisherige Patch **Import German Samsung model** heißt jetzt **Import Samsung language packs**. Über das Zahnrad unter **Language pack ZIP** die unveränderte ZIP aus [Sprachpakete](source/tools/galaxy-transfer/README.md) auswählen. Auch `Honeyboard-DE-TF.zip` oder `Honeyboard-DE.zip` funktionieren weiter. Die Sprach-ZIP und die selbst gepatchte APK enthalten die Modelle. Beides privat halten.

**Für den Offline-Test** eine zweite Tastatur behalten, **Enable non-One UI ROM support** und **Disable telemetry** einschalten. Bei bestehender Installation Paketname und Signierschlüssel beibehalten. Lokale Vorschläge, Autokorrektur und persönliches Wörterbuch für den Test ausschalten. [Test im Flugmodus](source/tools/galaxy-export/README.md#auf-dem-xiaomi). Das Einlesen durch die native Engine auf HyperOS steht noch aus. Der Code 1004 des Samsung-Sprachdienstes kann bei einer Online-Abfrage weiterhin auftreten.

**Ohne ein eigenes Modell** den Import deaktiviert lassen und **Local word completion** einschalten. Für den ersten Test **Prefer Samsung suggestion bar** ausschalten. Nach einem Update der Quelle die Original-APK neu patchen und installieren.

Die Vorschau ist mit Ed25519 signiert. Der öffentliche Schlüsselfingerabdruck ist `9bf7 936e 9d74 9f05`. Vor dem Test eine zweite funktionierende Tastatur behalten. Wortvorschläge, automatische Tippfehlerkorrektur, persönliche Wörter, Offline-Mikrofon und Einfügen kopierter Bilder sind optional. Die Integration der Samsung-Vorschlagsleiste und des Navigationsmikrofons ist separat zuschaltbar. Die originale Samsung-Wortvorhersage setzt weiterhin passende Modelle voraus.

Dieser Fork basiert auf [bearinmind patches](https://github.com/bearinmindcat/morphe-patches). Es gelten die [GPLv3](LICENSE) und [NOTICE](NOTICE). Lizenzangaben zu den Wortlisten stehen [hier](source/patches/src/main/resources/samsungkeyboard/words/NOTICE.txt).
