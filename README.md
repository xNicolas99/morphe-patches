# Nicolas Keyboard Patches · 2.11.0-dev.6

Experimentelle Vorschau für Morphe Manager mit 37 Patches für Samsung Keyboard. Build 594075400 bestand acht Patchprofile. Der erneute Gerätetest steht aus. Keine Samsung-APK oder proprietären Sprachmodelle enthalten.

Unter **Patch-Quellen → Patch-Quelle hinzufügen → Remote** diese vollständige URL eintragen.

```text
https://raw.githubusercontent.com/xNicolas99/morphe-patches/honeyboard-preview/patches-bundle.json
```

[Anleitung und empfohlene Konfiguration](source/README.md) · [Testplan für HyperOS](source/TESTING.md) · [Kompatibilität](source/PATCH_COMPATIBILITY.md) · [Einschränkungen](source/KNOWN_LIMITATIONS.md)

[MPP für den lokalen Import](./patches-2.11.0-dev.6.mpp) · [SHA-256](SHA256SUMS) · [Zugehöriger Quellcode](source) · [Audit](source/FINDINGS.md)

Dev.6 hält die lokale Vorschlagsleiste beim Tippen und Löschen offen. Sobald Wörter fehlen, lassen sich Satzzeichen antippen. Auf Build 594075400 unterscheiden die Hinweise zu Code 1004 zwischen Sprachdownload und Updateprüfung. Die Samsung-Modelle bleiben vom Dienst abhängig. [Test der Eingabe und Emoji-Darstellung](source/TESTING.md#eingabe-und-darstellung)

Die Vorschau ist mit Ed25519 signiert. Der öffentliche Schlüsselfingerabdruck ist `9bf7 936e 9d74 9f05`. Vor dem Test eine zweite funktionierende Tastatur behalten. Wortvorschläge, automatische Tippfehlerkorrektur, persönliche Wörter, Offline-Mikrofon und Einfügen kopierter Bilder sind optional. Die Integration der Samsung-Vorschlagsleiste und des Navigationsmikrofons ist separat zuschaltbar. Die originale Samsung-Wortvorhersage setzt weiterhin passende Modelle voraus.

Dieser Fork basiert auf [bearinmind patches](https://github.com/bearinmindcat/morphe-patches). Es gelten die [GPLv3](LICENSE) und [NOTICE](NOTICE). Lizenzangaben zu den Wortlisten stehen [hier](source/patches/src/main/resources/samsungkeyboard/words/NOTICE.txt).
