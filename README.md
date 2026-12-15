# Nicolas Keyboard Patches · 2.11.0-dev.18

Experimentelle Vorschau mit 41 Schaltern für Samsung Keyboard. Die Quelle enthält weder eine Samsung-APK noch Emoji-Schriften oder Sprachmodelle. Vier Profile wurden mit Build 594075400 gepatcht und signiert. Der Gerätetest der Theme-Auswahl steht aus.

Unter **Patch-Quellen → Patch-Quelle hinzufügen → Remote** die vollständige URL eintragen.

```text
https://raw.githubusercontent.com/xNicolas99/morphe-patches/honeyboard-preview/patches-bundle.json
```

[Anleitung](source/README.md) · [Testplan für HyperOS](source/TESTING.md) · [Kompatibilität](source/PATCH_COMPATIBILITY.md) · [Einschränkungen](source/KNOWN_LIMITATIONS.md)

[MPP für den lokalen Import](./patches-2.11.0-dev.18.mpp) · [SHA-256](SHA256SUMS) · [Quellcode](source) · [Audit](source/FINDINGS.md)

## Kosmic Shimmer

**Der Android-Dark-Mode kann anbleiben.** Ab dev.17 bleibt das Theme-Menü bei eingeschaltetem Dark Mode verfügbar. Die gepatchte Tastatur als Eingabemethode aktivieren. Dann unter **Theme** eine der beiden dunklen Varianten wählen. Unter den vier Kacheln steht jetzt **Tastendesign**. Dort Design, Leuchtfarbe, Effekt und Dauer ändern und die Vorschautasten ausprobieren. Die Tastatur speichert die Auswahl automatisch. Nach dem Update ist für Designwechsel kein erneutes Patchen nötig.

Das unveränderte Original **5.9.40.75, Build 594075400, 134.890.556 Byte** aus dem Speicher wählen. Die funktionierende Konfiguration samt Sprach- und Emoji-Optionen beibehalten. **Pure black theme** und **Frosted glass** abwählen und **Kosmic Shimmer** aktivieren. Als Startwerte stehen am Zahnrad drei Designs, drei Leuchtfarben, die Auswahl zwischen ganzer Taste, Rand oder ausgeschaltetem Effekt und 60 bis 300 ms Leuchtdauer zur Wahl.

Paketnamen und Schlüssel beibehalten und als Update installieren. In der Samsung-Tastatur **Dunkel** oder **Ganz dunkel** wählen. Standardmäßig leuchtet die gedrückte Taste eisblau mit dunkler Schrift. Der Rand blendet ab dem Antippen über 140 ms aus. Bei einem Abbruch im Protokoll unter **Technische Details** nach `[HB-` suchen und die [Fehlercodes](source/HONEYBOARD_ERRORS.md) prüfen.

## Honeyboard Manager

1. **Vor dem Update** die eingebetteten Pakete der bisherigen Tastatur mit [Honeyboard Sicherung](source/tools/honeyboard-backup/README.md) sichern. Die geprüfte ZIP, die funktionierende gepatchte APK und die eigenen Galaxy-Exporte privat aufbewahren. Eine zweite funktionierende Tastatur behalten.
2. In Morphe das unveränderte Original **5.9.40.75, Build 594075400, 134.890.556 Byte** ausdrücklich aus dem Speicher wählen. Die funktionierende Konfiguration samt Paketnamen und Signierschlüssel beibehalten. **Honeyboard Manager** aktivieren. Für den Umstieg per Sicherung **Import Samsung language packs** und **Galaxy emoji style** abwählen. Die Tastatur als Update installieren.
3. Das neue Symbol **Honeyboard Manager** öffnen und unter **Pakete importieren** die eigene Sicherung wählen. Alternativ die früheren Galaxy-Exporte oder die bisherige gepatchte APK auswählen. Vorschau prüfen, Import bestätigen und das Gerät neu starten.
4. Über denselben Dialog lassen sich weitere Sprachpakete ergänzen. Der Manager behält die Auswahl bei späteren Updates derselben Installation. Nach Änderungen eine neue Sicherung anlegen. Der Manager kann bis zu 32 Sprachpakete mit insgesamt 384 MiB und eine Emoji-Schrift verwalten.

Unterstützte Modelle lassen sich weiterhin mit [Sprachpakete 2.5](source/tools/galaxy-transfer/README.md) vom eigenen Galaxy exportieren. Die App [Galaxy-Emojis](source/tools/galaxy-emoji/README.md) exportiert die Schrift. Der Manager lädt keine Pakete herunter. Für den Emoji-17-Katalog zusätzlich **Emoji 17 picker** einschalten. Die Empfänger-App entscheidet über das Aussehen eingegebener Zeichen.

Die Vorschau ist mit Ed25519 signiert. Der öffentliche Schlüsselfingerabdruck ist `9bf7 936e 9d74 9f05`.

Dieser Fork basiert auf [bearinmind patches](https://github.com/bearinmindcat/morphe-patches). Es gelten die [GPLv3](LICENSE) und [NOTICE](NOTICE). Lizenzangaben zu den Wortlisten stehen [hier](source/patches/src/main/resources/samsungkeyboard/words/NOTICE.txt).
