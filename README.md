# Nicolas Keyboard Patches · 2.11.0-dev.19

Experimentelle Vorschau mit 41 Schaltern für Samsung Keyboard. Die Quelle enthält weder eine Samsung-APK noch Emoji-Schriften oder Sprachmodelle. Vier Profile wurden mit Build 594075400 gepatcht und signiert. Der Gerätetest der Theme-Auswahl steht aus.

Unter **Patch-Quellen → Patch-Quelle hinzufügen → Remote** die vollständige URL eintragen.

```text
https://raw.githubusercontent.com/xNicolas99/morphe-patches/honeyboard-preview/patches-bundle.json
```

[Anleitung](source/README.md) · [Testplan für HyperOS](source/TESTING.md) · [Kompatibilität](source/PATCH_COMPATIBILITY.md) · [Einschränkungen](source/KNOWN_LIMITATIONS.md)

[MPP für den lokalen Import](./patches-2.11.0-dev.19.mpp) · [SHA-256](SHA256SUMS) · [Quellcode](source) · [Audit](source/FINDINGS.md)

## Kosmic Shimmer in dev.19

**Der Android-Dark-Mode kann anbleiben.** Bei aktivem Kosmic Shimmer ist die Theme-Auswahl auch im Dunkelmodus verfügbar. Dazu muss die gepatchte Tastatur als aktuelle Eingabemethode ausgewählt sein. In den Tastatureinstellungen unter **Theme** die Variante **Dunkel** oder **Ganz dunkel** wählen. Unter den vier Samsung-Kacheln erscheint **Tastendesign**. Dort Design und Leuchteffekt wählen und die Vorschautasten antippen. Die Tastatur speichert die Auswahl automatisch auf dem Gerät. Für weitere Wechsel ist kein erneutes Patchen nötig.

**Kosmic Shimmer** ist optional und standardmäßig aus. Vor dem Update eine Sicherung der funktionierenden Tastatur und der Sprach- und Emoji-Dateien behalten. Die unveränderte Original-APK **5.9.40.75, Build 594075400, 134.890.556 Byte** aus dem Speicher wählen. Die bisherige Patchauswahl für Tastatur, Sprachen und Emojis beibehalten, **Pure black theme** und **Frosted glass** abwählen. **Kosmic Shimmer** einschalten. Das Zahnrad in Morphe legt nur die Startwerte fest.

| Startwert in Morphe | Standard | Alternativen |
|---|---|---|
| Design | Kosmic Shimmer mit violettem Farbverlauf | Deep Purple mit matten Tasten oder Klare Nacht mit stärkerem Rand |
| Leuchtfarbe | Eisblau | Türkis oder Flieder |
| Leuchteffekt | Ganze Taste | Nur Rand oder Aus |
| Leuchtdauer des Randes | 140 ms ab Tastendruck | 60 bis 300 ms in Schritten von 20 ms |

Mit demselben Paketnamen und demselben Schlüssel als Update installieren. In der Samsung-Tastatur **Dunkel** oder **Ganz dunkel** wählen. Die Tastenfläche folgt dem Druck. Der Rand blendet ab dem Antippen aus. Mit **Auf Morphe-Startwerte zurücksetzen** lässt sich die ursprüngliche Auswahl wiederherstellen. Die bisherigen Galaxy-Exporte lassen sich wiederverwenden. Bei einem Abbruch unter **Technische Details** nach `[HB-` suchen und den [Fehlercode nachschlagen](source/HONEYBOARD_ERRORS.md).

### Direkt in der Tastatur

- **Design** bietet Kosmic Shimmer, Deep Purple, Klare Nacht, Gothic, Sakura, Tiefsee, Blutmond, Irrlicht, Bonbon und Mokka. Die Vorschau gibt keinen Text ein. Die Einstellungen werden pro Design gespeichert.
- **Motive** kombiniert elf Hintergründe oder eine ruhige Fläche mit dem gewählten Design. Stärke und Tastendeckkraft sind einstellbar. Für Sonne, Mond, Quallen und Burg gibt es einen Größenregler. Katze, Bär und Fledermaus folgen dem Tastendruck. Bei Bonbon und Mokka lassen sich die Verzierungen ausschalten.
- **RGB** bietet ein Farbfeld, je einen Regler für Rot, Grün und Blau von 0 bis 255 sowie den Hexwert. Beim Tippen sind Licht, Rand, Funkeln, Welle, Blüten, Blasen oder ein Herz möglich. **Aus** deaktiviert das Tastenlicht.
- **Akku** zeigt die sichtbare Zeit der Tastatur und die Laufzeit der Hintergrundbewegung für die aktuelle Auswahl. Nach der letzten Berührung pausiert der Hintergrund standardmäßig nach zehn Sekunden. Alternativ sind fünf oder dreißig Sekunden, eine Minute, **Nie** oder **Still** möglich. Ausblenden, Bildschirm aus und Android-Energiesparen haben Vorrang. Für minimale Bewegung **Still**, **RGB → Aus** und **Motive → Ohne** wählen.

### Mehrverbrauch vergleichen

Unter **Akku → Vergleich vormerken** starten. Mit mindestens 15 % Akku, abgezogenem Ladekabel und konstanter Helligkeit die Tastatur in einer Notiz öffnen. Vier Minuten lang ähnlich tippen und das Eingabefeld geöffnet lassen. Die Tastatur schaltet nach zwei Minuten zwischen Standbild und den gewählten Animationen um. Das statische Feedback beim Drücken bleibt erhalten. Unter **Akku** die Werte abrufen. Für weitere Vergleiche erneut vormerken. Der nächste vollständige Durchlauf kehrt die Reihenfolge um.

Der [Android-Ladungszähler](https://developer.android.com/reference/android/os/BatteryManager#BATTERY_PROPERTY_CHARGE_COUNTER) erfasst das ganze Gerät. Der Vergleich schätzt die zusätzliche Entladung durch Bewegung in Prozentpunkten pro Stunde. Display, Funk und andere Apps können den Unterschied überdecken. Das Ergebnis gilt für die getestete Nutzung. Negative Werte belegen keine Ersparnis. Bei einem fehlenden oder zu groben Zähler, einem Abbruch oder einer Änderung der Systemhelligkeit kann die Schätzung fehlen. Unter **Android-App-Info öffnen** ist je nach Gerät der von Android erfasste Verbrauch der gesamten Tastatur einsehbar.

Gespeichert werden lokal nur die Konfiguration, summierte Laufzeiten, Vergleichswerte und der Status der Messung. Die Messung speichert keine Eingaben, Tastenpositionen, besuchten Apps oder zeitlichen Verläufe. Die Werte der aktuellen Auswahl lassen sich auf der Akkuseite löschen.

## Honeyboard Manager

1. **Vor dem Update** die eingebetteten Pakete der bisherigen Tastatur mit [Honeyboard Sicherung](source/tools/honeyboard-backup/README.md) sichern. Die geprüfte ZIP, die funktionierende gepatchte APK und die eigenen Galaxy-Exporte privat aufbewahren. Eine zweite funktionierende Tastatur behalten.
2. In Morphe das unveränderte Original **5.9.40.75, Build 594075400, 134.890.556 Byte** ausdrücklich aus dem Speicher wählen. Die funktionierende Konfiguration samt Paketnamen und Signierschlüssel beibehalten. **Honeyboard Manager** aktivieren. Für den Umstieg per Sicherung **Import Samsung language packs** und **Galaxy emoji style** abwählen. Die Tastatur als Update installieren.
3. Das neue Symbol **Honeyboard Manager** öffnen und unter **Pakete importieren** die eigene Sicherung wählen. Alternativ die früheren Galaxy-Exporte oder die bisherige gepatchte APK auswählen. Vorschau prüfen, Import bestätigen und das Gerät neu starten.
4. Über denselben Dialog lassen sich weitere Sprachpakete ergänzen. Der Manager behält die Auswahl bei späteren Updates derselben Installation. Nach Änderungen eine neue Sicherung anlegen. Der Manager kann bis zu 32 Sprachpakete mit insgesamt 384 MiB und eine Emoji-Schrift verwalten.

Unterstützte Modelle lassen sich weiterhin mit [Sprachpakete 2.5](source/tools/galaxy-transfer/README.md) vom eigenen Galaxy exportieren. Die App [Galaxy-Emojis](source/tools/galaxy-emoji/README.md) exportiert die Schrift. Der Manager lädt keine Pakete herunter. Für den Emoji-17-Katalog zusätzlich **Emoji 17 picker** einschalten. Die Empfänger-App entscheidet über das Aussehen eingegebener Zeichen.

Die Vorschau ist mit Ed25519 signiert. Der öffentliche Schlüsselfingerabdruck ist `9bf7 936e 9d74 9f05`.

Dieser Fork basiert auf [bearinmind patches](https://github.com/bearinmindcat/morphe-patches). Es gelten die [GPLv3](LICENSE) und [NOTICE](NOTICE). Lizenzangaben zu den Wortlisten stehen [hier](source/patches/src/main/resources/samsungkeyboard/words/NOTICE.txt).
