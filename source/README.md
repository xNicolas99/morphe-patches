# Nicolas Patches

**Nicolas Patches** ist eine Sammlung für den [Morphe Manager](https://morphe.software). Damit kannst du unter anderem die Samsung-Tastatur auf Geräten ohne One UI nutzen, Google Maps anpassen und Funktionen in Waze, Gmail und Google Fotos ändern. Das Projekt ist ein unabhängiger Fork von [bearinmind patches](https://github.com/bearinmindcat/morphe-patches).

<!-- APP_SUMMARY_START -->
**281 Patches für 89 Android-Pakete** · Testversion **2.11.0-dev.27** · [App-Übersicht](#unterstützte-apps) · [Patches und Versionen](#patches)
<!-- APP_SUMMARY_END -->

## Patch-Quelle einrichten

**Schon eingerichtet?** Aktualisiere die bisherige Quelle „Nicolas Keyboard Patches“ im Manager. Die alte URL liefert dieselbe signierte Version wie `main`. Eine zweite Quelle ist überflüssig. Ein selbst vergebener Anzeigename kann erhalten bleiben.

**Neue Einrichtung** · [Quelle in Morphe hinzufügen](https://morphe.software/add-source?github=xNicolas99/morphe-patches) oder im Manager unter **Patch-Quellen → Patch-Quelle hinzufügen → Remote** die vollständige URL einfügen.

```text
https://raw.githubusercontent.com/xNicolas99/morphe-patches/main/patches-bundle.json
```

Nach dem Aktualisieren zeigt die Quelle **Nicolas Patches** an. Wähle die gewünschte App und die passenden Patches. Ein Quellenupdate allein aktualisiert keine bereits installierte App.

Für einen lokalen Import die [signierte MPP-Datei](https://raw.githubusercontent.com/xNicolas99/morphe-patches/ed2a503b00927d0a43819f705ecb7671cbbe5820/patches-2.11.0-dev.27.mpp) herunterladen und die [SHA-256-Prüfsumme](https://raw.githubusercontent.com/xNicolas99/morphe-patches/ed2a503b00927d0a43819f705ecb7671cbbe5820/SHA256SUMS) vergleichen. Der öffentliche Ed25519-Fingerabdruck bleibt `9bf7 936e 9d74 9f05`. Bei einem unerwarteten Schlüsselwechsel zuerst die Herkunft prüfen.

## Unterstützte Apps

Neben **Samsung Keyboard**, **Samsung Notes**, **Samsung Gallery** und **Good Lock** enthält die Sammlung Patches für **Xiaomi Gallery**, **HyperOS Launcher**, **OnePlus Camera** und weitere Apps von Honor, Sony, LG, Nothing und anderen Herstellern.

Öffne die Tabelle und suche nach dem App-Namen oder der Paket-ID. Die Anzahl bezeichnet die für dieses Paket angebotenen Patches. Ein Strich bedeutet, dass der Katalog kein Dateiformat nennt. Prüfe vor dem Patchen die [unterstützten App-Versionen und Optionen](#patches). Die Aufnahme in den Katalog garantiert keine Kompatibilität mit jedem Gerät.

<!-- APP_INDEX_START -->
<details><summary>Alle 89 Android-Pakete anzeigen</summary>

| App | Android-Paket | Patches | Format |
|---|---|---:|---|
| AllTrails | `com.alltrails.alltrails` | 9 | APKM |
| ASUS Launcher | `com.asus.launcher` | 1 | APK |
| Gmail | `com.google.android.gm` | 13 | APKM |
| Good Lock | `com.samsung.android.goodlock` | 2 | APK |
| Google Maps | `com.google.android.apps.maps` | 34 | APKM |
| Google Photos | `com.google.android.apps.photos` | 4 | APKM |
| Home Up | `com.samsung.android.app.homestar` | 2 | APK |
| Honor Calculator | `com.hihonor.calculator` | 1 | APK |
| Honor Calendar | `com.hihonor.calendar` | 1 | APK |
| Honor Clock | `com.hihonor.deskclock` | 1 | APK |
| Honor Compass | `com.hihonor.compass` | 1 | APK |
| Honor Files | `com.hihonor.filemanager` | 1 | APK |
| Honor Home | `com.hihonor.android.launcher` | 1 | APK |
| Honor Notes | `com.hihonor.notepad` | 1 | APK |
| Honor Recorder | `com.hihonor.soundrecorder` | 1 | APK |
| Honor Screen recording | `com.hihonor.screenrecorder` | 1 | APK |
| Honor Video Player | `com.hihonor.hnvideoplayer` | 1 | APK |
| Honor Weather | `com.hihonor.android.totemweather` | 1 | APK |
| HyperOS Launcher | `com.miui.home` | 1 | APK |
| LG Gallery | `com.android.gallery3d` | 1 | APK |
| LG Health | `com.lge.lifetracker` | 1 | APK |
| LG QuickMemo+ | `com.lge.qmemoplus` | 1 | APK |
| Moto App Launcher | `com.motorola.launcher3` | 1 | APK |
| Nothing Gallery | `com.nothing.gallery` | 1 | – |
| Nothing Launcher | `com.nothing.launcher` | 1 | APKM |
| Nothing Recorder | `com.nothing.soundrecorder` | 1 | APK |
| Nothing Screenshot | `com.nothing.ntscreenshot` | 1 | APK |
| One Hand Operation + | `com.samsung.android.sidegesturepad` | 2 | APK |
| One UI Home | `com.sec.android.app.launcher` | 2 | APK |
| OnePlus Calculator | `com.oneplus.calculator` | 2 | APK |
| OnePlus Camera | `com.oplus.camera` | 3 | APK |
| OnePlus Clock | `com.oneplus.deskclock` | 2 | APK |
| OnePlus Compass | `com.coloros.compass2` | 2 | APK |
| OnePlus Contacts | `com.android.contacts` | 3 | APK |
| OnePlus Documents | `andes.oplus.documentsreader` | 2 | APK |
| OnePlus Launcher (OxygenOS 11) | `net.oneplus.launcher` | 2 | APK |
| OnePlus My Files | `com.oneplus.filemanager` | 2 | APK |
| OnePlus Notes | `com.oneplus.note` | 2 | APK |
| OnePlus Photos | `com.oneplus.gallery` | 2 | APK |
| OnePlus Recorder | `com.oneplus.soundrecorder` | 2 | APK |
| OnePlus Screen Recording | `com.oplus.screenrecorder` | 2 | APK |
| OnePlus System Launcher | `com.android.launcher` | 2 | APK |
| OnePlus Weather | `net.oneplus.weather` | 2 | APK |
| PdfCraft | `io.github.artcraftandroid.pdfcraft` | 2 | APK |
| Pixel Launcher | `com.google.android.apps.nexuslauncher` | 1 | APK |
| RedMagic Game Space | `cn.nubia.gamelauncher` | 1 | APK |
| Samsung Calculator | `com.sec.android.app.popupcalculator` | 2 | APK |
| Samsung Calendar | `com.samsung.android.calendar` | 2 | APK |
| Samsung Capture | `com.samsung.android.app.smartcapture` | 2 | APK |
| Samsung Clock | `com.sec.android.app.clockpackage` | 2 | APK |
| Samsung Contacts | `com.samsung.android.app.contacts` | 2 | APK |
| Samsung Editor Lite | `com.samsung.app.newtrim` | 2 | APK |
| Samsung Email | `com.samsung.android.email.provider` | 2 | APK |
| Samsung Finder | `com.samsung.android.app.galaxyfinder` | 2 | APK |
| Samsung Gallery | `com.sec.android.gallery3d` | 8 | APK |
| Samsung Health | `com.sec.android.app.shealth` | 1 | APK |
| Samsung Health Monitor | `com.samsung.android.shealthmonitor` | 2 | APK |
| Samsung Internet | `com.sec.android.app.sbrowser` | 6 | APK |
| Samsung Keyboard | `com.samsung.android.honeyboard` | 41 | APK |
| Samsung Messages | `com.samsung.android.messaging` | 1 | APK |
| Samsung Modes and Routines | `com.samsung.android.app.routines` | 2 | APK |
| Samsung Music | `com.sec.android.app.music` | 3 | APK |
| Samsung My Files | `com.sec.android.app.myfiles` | 2 | APK |
| Samsung Notes | `com.samsung.android.app.notes` | 6 | APK |
| Samsung Phone | `com.samsung.android.dialer` | 2 | APK |
| Samsung Photo Editor | `com.sec.android.mimage.photoretouching` | 2 | APK |
| Samsung Reminder | `com.samsung.android.app.reminder` | 2 | APK |
| Samsung Screen Recorder | `com.sec.app.screenrecorder` | 2 | APK |
| Samsung Video Library | `com.samsung.android.videolist` | 4 | APK |
| Samsung Video Player | `com.samsung.android.video` | 2 | APK |
| Samsung Voice Recorder | `com.sec.android.app.voicenote` | 2 | APK |
| Samsung Weather | `com.sec.android.daemonapp` | 2 | APK |
| Sony Album | `com.sonyericsson.album` | 1 | APK |
| Sony Music | `com.sonyericsson.music` | 1 | APK |
| Sound Assistant | `com.samsung.android.soundassistant` | 3 | APK |
| Waze | `com.waze` | 28 | APKM |
| Wonderland | `com.samsung.android.wonderland.wallpaper` | 2 | APK |
| Xiaomi Calendar | `com.android.calendar` | 1 | APK |
| Xiaomi Compass | `com.miui.compass` | 1 | APK |
| Xiaomi Gallery | `com.miui.gallery` | 1 | APK |
| Xiaomi Gallery Editor | `com.miui.mediaeditor` | 1 | APK |
| Xiaomi Notes | `com.miui.notes` | 3 | APK |
| Xiaomi Recorder | `com.android.soundrecorder` | 1 | APK |
| Xiaomi Scanner | `com.xiaomi.scanner` | 1 | APK |
| Xiaomi Screen Recorder | `com.miui.screenrecorder` | 1 | APK |
| Xiaomi Weather | `com.miui.weather2` | 1 | APK |
| Xperia Home | `com.sonymobile.launcher` | 1 | APK |
| Xperia Keyboard | `com.sonyericsson.textinput.uxp` | 1 | APK |
| Yelp | `com.yelp.android` | 4 | APKM |

</details>
<!-- APP_INDEX_END -->

## Samsung Keyboard auf Geräten ohne One UI

**Neu in dev.27** · **Paste clipboard images** prüft, ob die Tastatur den gewählten Screenshot-Ordner noch lesen kann. Bei einer abgelaufenen Freigabe steht die Erkennung auf **Aus**. Halte im Verlauf die Überschrift **Zwischenablage** gedrückt und tippe auf **Screenshots automatisch erkennen · Aus**, um den Ordner erneut auszuwählen. Eine funktionierende Freigabe musst du nicht neu einrichten.

1. Behalte eine funktionierende zweite Tastatur und verwende zuerst nur Testdaten. Der Test auf HyperOS steht aus.
2. Eine rechtmäßig bezogene, unveränderte APK von `com.samsung.android.honeyboard` (5.9.40.75, Build 594075400) auswählen. Die Versionsnummer allein garantiert keine passenden Fingerprints. Vorbelegte und gespeicherte Patches für den ersten Test abwählen. Nur **Enable non-One UI ROM support** einschalten. Bei bestehender Samsung-Installation mit anderer Signatur zusätzlich **Change package name** und **Change app name** verwenden. Für SBoard stattdessen **Build SBoard** mit dem Kompatibilitätspatch kombinieren.
3. Patchen, signieren und installieren. Die neue Tastatur in den Android-Einstellungen unter Tastaturen verwalten aktivieren und auswählen. Der Schlüssel für spätere Updates bleibt privat. Der Test benötigt weder Root noch Shizuku. Ein Update der Quelle ändert eine schon installierte Tastatur erst nach erneutem Patchen der Original-APK und Installation.

### Kosmic Shimmer einrichten

**Der Android-Dark-Mode kann anbleiben.** Bei aktivem Kosmic Shimmer ist die Theme-Auswahl auch im Dunkelmodus verfügbar. Dazu muss die gepatchte Tastatur als aktuelle Eingabemethode ausgewählt sein. In den Tastatureinstellungen unter **Theme** die Variante **Dunkel** oder **Ganz dunkel** wählen. Unter den vier Samsung-Kacheln erscheint **Tastendesign**. Dort Design und Leuchteffekt wählen und die Vorschautasten antippen. Die Tastatur speichert die Auswahl automatisch auf dem Gerät. Für weitere Wechsel ist kein erneutes Patchen nötig.

**Kosmic Shimmer** ist optional und standardmäßig aus. Vor dem Update eine Sicherung der funktionierenden Tastatur und der Sprach- und Emoji-Dateien behalten. Die unveränderte Original-APK **5.9.40.75, Build 594075400, 134.890.556 Byte** aus dem Speicher wählen. Die bisherige Patchauswahl für Tastatur, Sprachen und Emojis beibehalten, **Pure black theme** und **Frosted glass** abwählen. **Kosmic Shimmer** einschalten. Das Zahnrad in Morphe legt nur die Startwerte fest.

| Startwert in Morphe | Standard | Alternativen |
|---|---|---|
| Design | Kosmic Shimmer mit violettem Farbverlauf | Deep Purple mit matten Tasten oder Klare Nacht mit stärkerem Rand |
| Leuchtfarbe | Eisblau | Türkis oder Flieder |
| Leuchteffekt | Ganze Taste | Nur Rand oder Aus |
| Leuchtdauer des Randes | 140 ms ab Tastendruck | 60 bis 300 ms in Schritten von 20 ms |

Mit demselben Paketnamen und demselben Schlüssel als Update installieren. In der Samsung-Tastatur **Dunkel** oder **Ganz dunkel** wählen. Die Tastenfläche folgt dem Druck. Der Rand blendet ab dem Antippen aus. Mit **Auf Morphe-Startwerte zurücksetzen** lässt sich die ursprüngliche Auswahl wiederherstellen. Die bisherigen Galaxy-Exporte lassen sich wiederverwenden. Bei einem Abbruch unter **Technische Details** nach `[HB-` suchen und den [Fehlercode nachschlagen](HONEYBOARD_ERRORS.md).

### Direkt in der Tastatur

- **Design** bietet Kosmic Shimmer, Deep Purple, Klare Nacht, Gothic, Sakura, Tiefsee, Blutmond, Irrlicht, Bonbon und Mokka. Die Vorschau gibt keinen Text ein. Die Einstellungen werden pro Design gespeichert.
- **Motive** kombiniert elf Hintergründe oder eine ruhige Fläche mit dem gewählten Design. Stärke und Tastendeckkraft sind einstellbar. Für Sonne, Mond, Quallen und Burg gibt es einen Größenregler. Katze, Bär und Fledermaus folgen dem Tastendruck. Bei Bonbon und Mokka lassen sich die Verzierungen ausschalten.
- **RGB** bietet ein Farbfeld, je einen Regler für Rot, Grün und Blau von 0 bis 255 sowie den Hexwert. Beim Tippen sind Licht, Rand, Funkeln, Welle, Blüten, Blasen oder ein Herz möglich. **Aus** deaktiviert das Tastenlicht.
- **Akku** zeigt die sichtbare Zeit der Tastatur und die Laufzeit der Hintergrundbewegung für die aktuelle Auswahl. Nach der letzten Berührung pausiert der Hintergrund standardmäßig nach zehn Sekunden. Alternativ sind fünf oder dreißig Sekunden, eine Minute, **Nie** oder **Still** möglich. Ausblenden, Bildschirm aus und Android-Energiesparen haben Vorrang. Für minimale Bewegung **Still**, **RGB → Aus** und **Motive → Ohne** wählen.

### Mehrverbrauch vergleichen

Unter **Akku → Vergleich vormerken** starten. Mit mindestens 15 % Akku, abgezogenem Ladekabel und konstanter Helligkeit die Tastatur in einer Notiz öffnen. Vier Minuten lang ähnlich tippen und das Eingabefeld geöffnet lassen. Die Tastatur schaltet nach zwei Minuten zwischen Standbild und den gewählten Animationen um. Das statische Feedback beim Drücken bleibt erhalten. Unter **Akku** die Werte abrufen. Für weitere Vergleiche erneut vormerken. Der nächste vollständige Durchlauf kehrt die Reihenfolge um.

Der [Android-Ladungszähler](https://developer.android.com/reference/android/os/BatteryManager#BATTERY_PROPERTY_CHARGE_COUNTER) erfasst das ganze Gerät. Der Vergleich schätzt die zusätzliche Entladung durch Bewegung in Prozentpunkten pro Stunde. Display, Funk und andere Apps können den Unterschied überdecken. Das Ergebnis gilt für die getestete Nutzung. Negative Werte belegen keine Ersparnis. Bei einem fehlenden oder zu groben Zähler, einem Abbruch oder einer Änderung der Systemhelligkeit kann die Schätzung fehlen. Unter **Android-App-Info öffnen** ist je nach Gerät der von Android erfasste Verbrauch der gesamten Tastatur einsehbar.

Gespeichert werden lokal nur die Konfiguration, summierte Laufzeiten, Vergleichswerte und der Status der Messung. Die Messung speichert keine Eingaben, Tastenpositionen, besuchten Apps oder zeitlichen Verläufe. Die Werte der aktuellen Auswahl lassen sich auf der Akkuseite löschen.

## Honeyboard Manager seit dev.15

**Vor dem Update** mit [Honeyboard Sicherung](tools/honeyboard-backup/README.md) die eingebetteten Sprachpakete und die Emoji-Schrift der bisherigen gepatchten Tastatur sichern. Liste kontrollieren und auf **Sicherung geprüft** warten. Exporte und APK privat aufbewahren.

**Honeyboard Manager** auf der Original-APK **5.9.40.75, Build 594075400, 134.890.556 Byte** aktivieren. Für den Umstieg per Sicherung die beiden bisherigen ZIP-Importe abwählen. Paketname und Signierschlüssel beibehalten. Nach dem Update im App-Menü **Honeyboard Manager → Pakete importieren** öffnen, die eigene Sicherung wählen, bestätigen und das Gerät neu starten. Die Auswahl bleibt bei weiteren Updates mit aktivem Manager erhalten. Im Manager lassen sich weitere private ZIPs ergänzen, Pakete aus der Auswahl entfernen und eine gemeinsame Sicherung erstellen. Möglich sind bis zu 32 Sprachpakete mit zusammen 384 MiB und eine Emoji-Schrift. Der Manager lädt keine Pakete herunter.

## Bisherige Importoptionen

**Galaxy emoji style** verwendet deine eigene Emoji-Schrift im Raster und in den Vorschaufenstern der Tastatur. Mit [Galaxy-Emojis](tools/galaxy-emoji/README.md) die Vorschau auf dem Galaxy prüfen, **Emoji-ZIP speichern** wählen und `Honeyboard-Emojis.zip` unverändert auf das Xiaomi übertragen. In Morphe den neuen Patch einschalten und die ZIP unter **Emoji font ZIP** wählen. Die Sprach-ZIP bleibt separat. Für den Emoji-17-Katalog zusätzlich **Emoji 17 picker** einschalten. Andere Apps und Empfänger bestimmen weiterhin selbst, wie die eingegebenen Zeichen aussehen. Die Schrift und die gepatchte Tastatur privat aufbewahren.

**Weitere SwiftKey-Varianten.** Für nummerierte Modellteile ohne einzelne `.lm` und für bestätigte Zusatzdateien die [Testkopie 2.5](tools/galaxy-transfer/README.md) als Update installieren und **Erneut prüfen** antippen. Auf dem Xiaomi für die neue ZIP **Import Samsung language packs** ab dev.13 verwenden. Bereits funktionierende Pakete können installiert bleiben.

**Springender Chat.** Bei einem Neustart im aktiven Textfeld verwirft der Patch alte Tasten und Vorschläge, hält aber die bestehende Zeile für lokale Wörter offen. So bleibt ihre Höhe auch bei einer kurz fehlenden Textverbindung erhalten. Die Simulation bestand 80 Neustarts. Ein Gerätetest steht aus.

**Mehrere Sprachen auf einmal.** [Sprachpakete 2.5](tools/galaxy-transfer/README.md) und der Morphe-Import lesen die Sprachkennungen direkt aus der Samsung-APK. Über **Alle auswählen** lassen sich die erkannten SwiftKey-Pakete zusammen speichern. Die gemeinsame ZIP in einem Durchgang patchen. Bis zu 16 Pakete mit zusammen höchstens 128 MiB vor dem Packen sind möglich. Eine bestehende Auswahl braucht nur bei Änderungen einen neuen Export. Die App lädt keine Modelle automatisch herunter.

**Sprachpakete.** Die Original-APK **5.9.40.75, Build 594075400, 134.890.556 Byte** ausdrücklich aus dem Gerätespeicher wählen. Mehrere Builds tragen denselben Versionsnamen. Der bisherige Patch **Import German Samsung model** heißt jetzt **Import Samsung language packs**. Über das Zahnrad unter **Language pack ZIP** die eigene, rechtmäßig nutzbare `Honeyboard-Sprachen.zip` wählen. Ältere Exporte als `Honeyboard-DE.zip` und `Honeyboard-DE-TF.zip` funktionieren weiterhin. Die [Galaxy-Testkopie](tools/galaxy-transfer/README.md) kann mehrere passende Pakete zusammen exportieren. Die ZIP unverändert lassen. Modell-ZIP und gepatchte APK privat aufbewahren. Die [Prüfung im Flugmodus](tools/galaxy-export/README.md#auf-dem-xiaomi) auf HyperOS steht noch aus.

**Ruhige Vorschlagsleiste.** Mit **Local word completion** bleibt die Zeile in geeigneten Textfeldern auf gleicher Höhe. Sie bietet ab dem ersten Buchstaben Wörter an. Wenn keine Wortaktion passt, erscheinen Komma, Fragezeichen und Ausrufezeichen zum Antippen. Während des Ladens oder einer Textauswahl kann kurz „DE · EN“ erscheinen. Für den ersten Test **Prefer Samsung suggestion bar** ausgeschaltet lassen.

**Samsung-Code 1004.** Die lokale Wortergänzung funktioniert auch bei ausgeschaltetem Samsung-Schalter unter **Texterkennung → Deutsch**. Die Meldung betrifft Samsungs eigenen Sprachdienst. Dev.6 unterscheidet beim getesteten Build zwischen Download und Updateprüfung. Eine abgelehnte Gerätekennung wird nur bei ausdrücklichem Hinweis in der Antwort gemeldet. [Details zum Fehler](HONEYBOARD_ANALYSIS.md#fehler-1004-und-regulärer-download).

**Emoji-Darstellung.** Die Auswahl sendet Unicode-Zeichen. Die Grafik für 🥺 kann in WhatsApp anders aussehen als in der Tastatur. Daneben steht ein eigenes Zeichen 🥹. Die [Testanleitung](TESTING.md#eingabe-und-darstellung) erklärt den Vergleich.

Wenn der Manager bei **Emoji 17 picker** mit `No unique Samsung Emoji 17 catalog selector` abgebrochen hat, die bestehende Quelle aktualisieren. Seit dev.5 prüft der Patch, welche Methode die Samsung-Tabellen gemeinsam verwenden. Das [Patchprotokoll](TESTING.md#emoji-17-im-manager) zeigt `Emoji 17 enabled` bei erfolgreicher Aktivierung. Bei `Emoji 17 skipped` bleibt die bisherige Auswahl erhalten und die übrigen Patches können weiterlaufen.

Dev.3 konnte beim Wechsel von der Tastatur in die Einstellungen abstürzen. Seit dev.4 verwaltet die lokale Wortleiste nur noch ihre eigene Ansicht. Sie berücksichtigt den sichtbaren und antippbaren Bereich, den Honeyboard nach der Android-Berechnung festlegt. Die [Testanleitung](TESTING.md#wechsel-in-die-einstellungen) beschreibt, wie sich beide Änderungen überprüfen lassen.

1. Im Manager die Remote-Quelle aktualisieren und die Versionsnummer prüfen.
2. Die unveränderte Samsung-APK mit Buildnummer 594075400 (134.890.556 Byte) aus dem Dateispeicher wählen. Unter 5.9.40.75 kann der Manager auch eine andere Variante gespeichert haben. Bei einem Update der umbenannten App den bisherigen Paketnamen und Signierschlüssel beibehalten, damit persönliche Einstellungen erhalten bleiben können.
3. Für neue Emojis **Emoji 17 picker** zusätzlich auswählen. Der Patch aktiviert Samsungs vorhandene Emoji-17-Auswahl. Er ändert weder die Systemschrift noch die One-UI-Version. Orca, Posaune und Schatztruhe eignen sich zum Testen. Bei fehlenden Zeichen oder Kästchen die Systemschrift und die empfangende App prüfen.
4. Die erzeugte APK als Update installieren. Bis zum Gerätetest eine zweite Tastatur aktiviert lassen.

## Deutsch und Englisch auf HyperOS

Für den ersten Test der lokalen Funktionen in der Patch-Auswahl nur diese vier Optionen einschalten.

- **Enable non-One UI ROM support**
- **Disable telemetry**
- **No GIF tracking**
- **Local word completion**

Bei freiem Paketnamen die Samsung-Namen behalten. Für reguläre Samsung-Downloads Internet erlauben und **Use bundled typing layouts**, **Hide predictive text download prompt**, **Stop remote updates** sowie **Always incognito** ausgeschaltet lassen. Für einen reinen Samsung-Vergleich auch **Local word completion** und alle zugehörigen Extras deaktivieren. Nur wenn DE/EN sonst nicht auswählbar sind, den Layoutschalter getrennt testen.

Die lokale Funktion enthält 121.544 deutsche und 115.272 englische Wortformen. Sie schlägt nach einem Leerzeichen anhand von bis zu zwei vorangegangenen Wörtern ein nächstes Wort vor. Die Sprachauswahl ist eine Schätzung. „Ich gehe heute “ kann „Abend“ liefern. Standardmäßig erscheinen die Vorschläge in einer zusätzlichen Zeile im Tastaturfenster. Samsung benötigt für seine eigene Wortvorhersage weiterhin passende Sprachmodelle.

### Zwei optionale Samsung-Einstellungen

Beide sind beim ersten Test ausgeschaltet. Für einen zweiten Durchgang in Morphe die Einstellungen des jeweiligen Patches öffnen und die Original-APK neu patchen.

- **Local word completion → Prefer Samsung suggestion bar** zeigt die lokalen Vorschläge in Samsungs eigener Leiste, sofern sie sichtbar, breit genug und frei ist. Wenn Samsung selbst Inhalte anzeigt, weicht die lokale Ergänzung für den Rest dieser Eingabesitzung auf die Zusatzleiste aus.
- **On-device keyboard microphone → Use Samsung navigation microphone** öffnet beim Start über das Samsung-Mikrofon der Navigationsleiste den lokalen Diktatdialog. Erst die Wahl einer Sprache startet die Aufnahme. Falls HyperOS die Samsung-Taste ausblendet, bleibt das zusätzliche Mikrofon verfügbar. Der Schalter betrifft weder die Seitentaste noch den langen Druck auf die Leertaste.

Die Bytecode-Prüfung beider Optionen gilt für 594075400. Wenn eine andere APK den erwarteten Aufbau nicht hat, die betroffene Einstellung deaktivieren.

### Weitere Funktionen

| Weitere Option | Ausprobieren |
|---|---|
| Local autocorrect | Ab Android 14 „Tastaur“ oder „HAllo“ im normalen Textfeld tippen und mit einem Leerzeichen abschließen. Für ausgewählte eindeutige Treffer erscheint nach dem Ersetzen eine Schaltfläche ↶ zum Rückgängigmachen. |
| Personal local dictionary | Ein unbekanntes Wort mit **+** speichern und später mit **−** entfernen. Nur ausdrücklich gespeicherte Wörter werden behalten. Nicht mit Always incognito kombinieren. |
| On-device keyboard microphone | Mikrofon in der Zusatzleiste antippen, ggf. in den App-Einstellungen freigeben, Sprache auswählen und die Vorschau bestätigen. Lokaler Android-Erkennungsdienst mit Offline-Sprachpaket erforderlich. |
| Paste clipboard images | Kopierte Bilder und aktuelle Screenshots im Samsung-Verlauf. Mittige Vorschau zum Einfügen antippen oder für den Verlauf gedrückt halten. |

**Bilder auf der Tastatur.** Kopiere ein Bild oder mache einen Screenshot. Liegt der Zwischenablageknopf mittig, kann dort die neueste Vorschau erscheinen. In einem geeigneten Feld fügt Antippen das Bild ein. Nimmt das Feld keine Bilder an, öffnet ein Tipp auf die Screenshot-Vorschau den Samsung-Verlauf, sofern die Tastatur das Bild bereits übergeben hat. Gedrückthalten öffnet ebenfalls den Verlauf. Zeigt Samsung bereits Vorschläge oder liegt der Knopf seitlich, bleibt die Leiste unverändert. Im Verlauf lassen sich lesbare Bilder zusammen mit den Texten verwalten. Samsung speichert eine eigene Kopie. Lösche diese bei Bedarf im normalen Zwischenablageverlauf.

**Screenshots.** Bei sichtbarer Tastatur und erlaubtem Fotozugriff wird der neueste Screenshot aus den üblichen Screenshot-Ordnern angeboten, zum Beispiel `DCIM/Screenshots` auf Xiaomi. Hast du einen Ordner gewählt, bleibt die Suche darauf beschränkt. Wenn du nur einzelne Fotos freigibst, kann die Tastatur neue Screenshots übersehen. Die Schnellvorschau gilt für fünf Minuten. Im Samsung-Verlauf kann das Bild länger bleiben. Auch private Screenshots können erfasst werden. Die Tastatur fügt nur auf Fingertipp ein.

**Wenn ein Screenshot fehlt**, öffne den Verlauf und halte die Überschrift **Zwischenablage** gedrückt. Unter **Lokale Diagnose** bedeutet `HB-CL-303`, dass die Tastatur keine aktuelle Aufnahme gefunden hat. `HB-CL-305` zeigt eine noch offene Übergabe an. Bei `HB-CL-304` hat die Tastatur das Bild an Samsung übergeben. Ob Samsung es im Raster speichert, kann die Tastatur nicht bestätigen. Für die Fehlersuche reicht der [Code](HONEYBOARD_ERRORS.md#paste-clipboard-images).

**Optionen.** Halte in der geöffneten Zwischenablage die Überschrift **Zwischenablage** gedrückt. Hier kannst du neue Bildeinträge im Samsung-Verlauf und die automatische Screenshot-Erkennung getrennt abschalten. Ohne Fotofreigabe lässt sich alternativ ein lokaler Screenshot-Ordner wählen. Der Dialog „Bilder“ schützt seinen Inhalt vor Bildschirmaufnahmen. Für einen Test das Fenster schließen. Die Erkennung erfasst nach erneutem Einschalten nur neue Aufnahmen. Beim Umschalten im Dialog ändert sich auch „Screenshot in Zwischenablage“ in der gepatchten Samsung-Tastatur. Schaltest du die Funktion direkt bei Samsung aus und wieder ein, überspringt die Tastatur Aufnahmen aus der Pause. Eine Abschaltung im Dialog „Bilder“ bleibt wirksam, bis du die Erkennung dort wieder einschaltest. Der zusätzliche private **Bildverlauf** ist standardmäßig aus. Du kannst dort 5, 10 oder 20 Plätze und 1 Stunde, 24 Stunden oder 7 Tage wählen. Angeheftete Bilder belegen einen Platz und bleiben bis zum Löschen. Bestätigtes Ausschalten löscht das Zusatzarchiv einschließlich angehefteter Bilder. Bereits gespeicherte Samsung-Einträge bleiben erhalten.

**Fehlersuche.** Halte die Überschrift **Zwischenablage** gedrückt und gehe zu **Lokale Diagnose**. Bei `HB-CL-103` das Bild erneut kopieren, bei `HB-CL-106` ein bildfähiges Chatfeld auswählen. Die Diagnose speichert keine Inhalte. Die Anzeige im Samsung-Verlauf auf HyperOS steht noch zur Geräteprüfung aus.

Die Zusatzoptionen sind standardmäßig aus. Für einen reinen Offline-Test zusätzlich **Remove internet permission** wählen. Andere Systemdienste behalten ihre eigenen Zugriffsrechte. Die ältere Aktion **On-device dictation for selected text** bleibt separat verfügbar.

[Kompatibilität aller 41 Schalter](PATCH_COMPATIBILITY.md) · [Testplan für Xiaomi](TESTING.md) · [Einschränkungen](KNOWN_LIMITATIONS.md) · [Ursachenanalyse](HONEYBOARD_ANALYSIS.md) · [Audit](FINDINGS.md) · [Umsetzung](IMPLEMENTATION_PLAN.md) · [Änderungen](CHANGELOG.md)

## Patches

<!-- PATCHES_START -->
> **v2.11.0-dev.27**&nbsp;&nbsp;•&nbsp;&nbsp;`main`&nbsp;&nbsp;•&nbsp;&nbsp;281 patches total
<details>
<summary><img src="docs/icons/pin-google.png" width="20" height="20" align="top"> Google Maps&nbsp;&nbsp;-&gt;&nbsp;&nbsp;<img src="docs/icons/pin-ungoogled.png" width="20" height="20" align="top"> Ungoogled Maps&nbsp;&nbsp;•&nbsp;&nbsp;34 patches</summary>
<br>

<p>
<img src="docs/screenshots/com.google.android.apps.maps/1-account-menu.png" width="19%" alt="Account menu" title="Account menu">
<img src="docs/screenshots/com.google.android.apps.maps/2-customization.png" width="19%" alt="Customization" title="Customization">
<img src="docs/screenshots/com.google.android.apps.maps/3-offline-maps.png" width="19%" alt="Offline maps" title="Offline maps">
<img src="docs/screenshots/com.google.android.apps.maps/4-navigation.png" width="19%" alt="Navigation" title="Navigation">
<img src="docs/screenshots/com.google.android.apps.maps/5-navigation-zoomed-out.png" width="19%" alt="Navigation zoomed out" title="Navigation zoomed out">
</p>

**Supported version(s):** 26.44.06.1006895251

| Patch | Description | Options |
|----------|----------------|-----------|
| [120 refresh rate](#120-refresh-rate) | Lifts the 60 Hz limit Maps puts on itself, on the app and on the map, so it can run at your screen's full refresh rate (such as 120 Hz). Uses more battery, most of all while navigating. Off by default: switch it on on the Customization screen. |  |
| [Account sheet cleanup](#account-sheet-cleanup) | Removes the "More from this app" label from the account sheet, and keeps the sheet open when you come back from Settings or Customization or tap "Your profile", instead of dropping back to the map. |  |
| [Add microG-RE support](#add-microg-re-support) | Builds microG Maps, a separate app that signs in to your Google account through microG-RE (MicroG-RE or ReVanced GmsCore). Not for root installs; for original microG, use Add original microG support. |  |
| [Add original microG support](#add-original-microg-support) | Signs in through original microG on ROMs with signature spoofing. Keeps Maps' own package name; allow signature spoofing for it. |  |
| [Any media app](#any-media-app) | Navigation's Default media app (Settings > Navigation) offers every music and podcast app that works with Android Auto, such as Poweramp, also where Google switches media controls off. Spotify connects like the other apps; YouTube Music only connects to Google's own Maps. |  |
| [Avoid Flock cameras](#avoid-flock-cameras) | Steers driving directions around Flock cameras: when Google's route passes one, a camera-free way is worked out with BRouter, an OpenStreetMap router, and Maps asks Google again for a route through it, so Google still times and navigates the trip, and keeps it through reroutes. A detour longer than half again the distance is dropped. Off until turned on in Waze & external data source, with Flock cameras; your route's start and end go to brouter.de. Trips with stops are left as they are. |  |
| [Better offline maps](#better-offline-maps) | Reworks the offline area picker: zooming out really selects more instead of being shrunk to Google's size cap, the box can be resized by dragging its edges and corners, a large area is split into several downloads whose true total size is shown, and areas already downloaded are drawn on the map. Can be turned off on the Customization screen. |  |
| [Black theme](#black-theme) | AMOLED-black theme. Pins Maps' own dark mode and its separate navigation colour scheme, and remaps colour resources, drawable fills and draw-time paints so no surface is left grey. |  |
| [Blue pin](#blue-pin) | Chromium-coloured flat map pin on every in-app product logo and the search bar's leading icon. |  |
| [Bypass Play Services checks](#bypass-play-services-checks) | Makes Maps' bundled Play services signature and availability checks always pass, so it runs re-signed and with Play services disabled or absent, and lets it load tiles, search and routing by sending Google's own package and certificate in the identity headers the Maps backend checks. Where Play services or Android Auto rejects the re-signed app, Maps degrades instead of crashing. Also skips Google's "isn't Play Protect certified" page, and with no Play services at all uses Android's own Cronet so the map still loads. |  |
| [Change app name](#change-app-name) | Sets the launcher and in-app app name. | • App name |
| [Change package name](#change-package-name) | Installs alongside stock Google Maps under its own package name. On by default, because stock Maps comes built into most phones and cannot be replaced by a patched copy. | • Package name |
| [Customization screen](#customization-screen) | Adds a Customization row under Settings on the account sheet and at the top of Settings, with switches for the patches here that can be turned back off inside the app. |  |
| [Flock cameras](#flock-cameras) | Puts Flock and other license plate reader cameras on the map, from OpenStreetMap -- the cameras DeFlock's volunteers map -- and chimes and shows a note when one is coming up ahead. Off until turned on in Waze & external data source, a row on the account sheet, because it downloads the ones near you from an OpenStreetMap server, over the same area as the speed cameras. |  |
| [Follow playing media](#follow-playing-media) | Navigation's media controls show what any app is playing (needs notification access). |  |
| [Hide ads and clutter](#hide-ads-and-clutter) | Hides promoted map pins (on the map, in search results and along a route) and "Sponsored" search results, Gemini's AI summaries ("Know before you go" and the review summary), the row of businesses under an address on its place sheet, the home tab's Explore feed, the Explore / Contribute / You tabs and the share sheet Maps opens on a screenshot. Each can be switched back on on the Customization screen. |  |
| [Legacy icon](#legacy-icon) | Uses the flat multicolour pin Maps had before the 2025 gradient icon as the launcher icon and on the screen Maps opens with. With Add microG-RE support, microG's C sits in the pin's circle. |  |
| [Light map](#light-map) | Adds a Customization switch that keeps the map light while Maps' menus are dark. |  |
| [Location provider toggle](#location-provider-toggle) | Adds a Location source choice to the Customization screen: Android's own location providers, microG-RE's or Google Play services' fused provider. With Android, neither is ever asked for a location. A source that is missing or disabled is never used, so location keeps working without it. Also keeps the network (Wi-Fi/cell) provider registered when no fused provider answers, instead of GPS only, so a fix does not go stale indoors. | • Default to Play services location |
| [Map region](#map-region) | Adds a Customization option to pick the country the map's names and borders are shown for. |  |
| [Media panel can be closed](#media-panel-can-be-closed) | Navigation's media button stays above the media controls, so they can be closed again; the lowered sheet ends right below them and the row of media apps scrolls. |  |
| [Offline saved places](#offline-saved-places) | Save places without a Google account, kept only on the phone: Save opens Maps' own "Place saved" sheet (Want to go, Travel plans, Starred places, Favorites, your own lists, a note), and a "Local saved" row on the account sheet rebuilds Maps' You tab -- your recent places, your lists and labels (Home, Work, your own) -- with export and import (backup file, KML, Google Takeout's saved lists and Saved Places.json, several files or the whole Takeout .zip at once). It also has a Timeline: where the phone has been, grouped into days and visits, kept only on the phone, with GPX export. Recording is off until switched on there; it shows a notification while it runs. With Add microG-RE support, Maps' own Save keeps syncing to your account and Local saved instead copies the account's saved lists to the phone (Pull from Google account). |  |
| [Power saving mode](#power-saving-mode) | Brings the Pixel-only power saving mode to every phone: while driving with navigation, press the power button and Maps shows only key information such as the next turn on a black screen. Turn it on or off in Settings > Navigation > Power saving mode. Pixels that have it built in keep Google's own version unless Power saving mode is turned on in Power Saving Options, a row on the account sheet under Customization, which also has: a navigation button that opens the power saving screen without locking the phone, switching to it by itself when idle, the normal screen near turns, a speedometer on it, a lower frame rate, and its black map in navigation or all over Maps. |  |
| [Proxy](#proxy) | Adds a Proxy screen to Customization that sends Maps' own traffic, map data included, through an HTTP proxy -- for example Orbot's (127.0.0.1:8118) to use Tor. Map data never falls back to a direct connection: if the proxy stops, Maps stops loading. Needs a recent Play services network engine (Cronet); Maps warns when it cannot take the proxy. |  |
| [Rectangle shapes](#rectangle-shapes) | Squares off rounded corners across the UI, including the two round navigation buttons. |  |
| [Remove permissions](#remove-permissions) | Removes permissions that only serve Google-account features or Google's data collection: background location, physical activity, contacts, microphone (voice search stops working), camera (Lens and Live View stop working), car speed, advertising ID, push messages and Google services settings. Left out with Add microG-RE support, whose account features need them. |  |
| [Remove sign-in prompts](#remove-sign-in-prompts) | Removes Google's sign-in prompts: the first-launch "Make it your map" page, the search screen's "Tired of typing?" card and the account sheet's "Sign in" pill. Tapping "Your profile" (or the pill, where it still shows) answers with a "Can't sign in" toast instead of nothing. With Add microG-RE support, which signs in, only the first-launch page and the card go. |  |
| [Remove telemetry](#remove-telemetry) | Points the Firebase Installations and Play services compliance check-ins at an unresolvable host, turns Firebase Analytics off, stops every ad impression and click ping from being sent, and deregisters Google's logging, performance-monitoring, survey and Location History libraries and the on-device federated-learning services. With Add microG-RE support, Firebase Installations and Location History are left alone, so Timeline, account sync and push messages keep working. |  |
| [Review counts in navigation search](#review-counts-in-navigation-search) | Places found while navigating show their review count next to the rating. |  |
| [Speed cameras](#speed-cameras) | Chimes and shows a note when a speed or red light camera is coming up ahead, and puts the cameras on the map, from OpenStreetMap. Off until turned on in Waze & external data source, a row on the account sheet, because it downloads the cameras near you from an OpenStreetMap server -- an area you choose there, about 25 to 175 km across. |  |
| [Speeding chime](#speeding-chime) | Plays a chime when your speed passes the speed limit during navigation, as Waze does. Maps itself only turns its speedometer red. When it chimes is chosen in Waze & external data source, a row on the account sheet. |  |
| [Trim account menu](#trim-account-menu) | Removes Your Timeline, Location sharing, Your data in Maps and Help & feedback from the account sheet. Left out with Add microG-RE support, whose account features need them. |  |
| [Waze alerts](#waze-alerts) | Shows the alerts a Waze on the same phone is tracking -- police to begin with, and any of crashes, hazards, traffic jams, closures and speed cameras -- as pins on the map, with a chime and a note as one comes up ahead. Off until turned on in Waze & external data source. Waze has to be patched with Share alerts with Maps, signed in and open; in the background is enough. |  |
| [Zoom controls in navigation](#zoom-controls-in-navigation) | Adds +, − and reset tiles during turn-by-turn that change the navigation zoom while the camera keeps following the car. |  |

</details>

<details>
<summary><img src="docs/icons/alltrails.png" width="20" height="20" align="top"> AllTrails&nbsp;&nbsp;-&gt;&nbsp;&nbsp;<img src="docs/icons/alltrails-black.png" width="20" height="20" align="top"> AllTrails&nbsp;&nbsp;•&nbsp;&nbsp;9 patches</summary>
<br>

**Supported version(s):** 26.3.20

| Patch | Description | Options |
|----------|----------------|-----------|
| [2D / 3D compass](#2d-3d-compass) | Adds a 2D / 3D compass switch to the Experimental screen. With it on, tapping the compass in navigate mode switches the map between the tilted 3D view and a flat, north-up 2D map the way Google Maps' does, from any state (following you, panned away, paused), and brings the map back to you. The compass shows a single north arrow in 2D, and the next navigation starts in the mode you used last. |  |
| [Better filters](#better-filters) | Adds a Better filters switch to the Experimental screen. With it on, the trail filter's sliders move in finer steps over the same ranges: Rating in 0.1 stars (instead of Any, 3.5, 4 and 4.5), Length in 0.1 mi, Elevation gain in 10 ft, Highest point in 100 ft and Distance away in 1 mi (metric: 0.1 km, 5 m, 50 m, 1 km). |  |
| [Better tracking](#better-tracking) | Adds a Better tracking switch to the Experimental screen. With it on, recordings work the way Gaia GPS records: the phone's GPS directly with every fix delivered live (no Play services batching), fixes worse than 65 m or physically impossible dropped, points kept 3 m apart, no trail-biased smoothing, and elevation converted to sea level and counted in 2 m steps. |  |
| [Black icon](#black-icon) | Uses a white AllTrails logo on black for the launcher icon and the splash screen, instead of green on dark green, so this build is easy to tell apart from the stock app. |  |
| [Change package name](#change-package-name) | Installs alongside stock AllTrails under its own package name. | • Package name |
| [Experimental screen](#experimental-screen) | Adds an Experimental row to your profile's menu, under Edit profile and Share profile, that opens an Experimental screen. |  |
| [Remember filters](#remember-filters) | Adds a Remember filter states switch to the Experimental screen. With it on, the trail filters you set (length, elevation, rating, difficulty, activities, features and the rest, but not Distance away) stay set when you go back to the home screen and after the app restarts, instead of resetting. |  |
| [Remove telemetry](#remove-telemetry) | No analytics, attribution, crash reports, surveys or session replay. | • Keep push notifications |
| [Theme](#theme) | Adds a Theme choice to the Experimental screen: Follow phone, Light, Dark or AMOLED black (dark with pure black backgrounds). AllTrails itself only follows the phone. |  |

</details>

<details>
<summary><img src="docs/icons/gmail.png" width="20" height="20" align="top"> Gmail&nbsp;&nbsp;-&gt;&nbsp;&nbsp;<img src="docs/icons/gmail.png" width="20" height="20" align="top"> Gmail&nbsp;&nbsp;•&nbsp;&nbsp;13 patches</summary>
<br>

**Supported version(s):** 2026.11.02.1012472355.Release

| Patch | Description | Options |
|----------|----------------|-----------|
| [Add microG-RE support](#add-microg-re-support) | Builds microG Gmail, a separate app next to the built-in Gmail that signs in through microG-RE. Not for root installs. | • Keep Gmail's icon and name<br>• Package name<br>• Background sync (minutes) |
| [Black theme](#black-theme) | Pure black dark mode. |  |
| [Block remote images](#block-remote-images) | Loads images in mail only when you tap Show pictures, so tracking pixels don't fire when you open it. |  |
| [Change app name](#change-app-name) | Renames Gmail on the home screen. | • App name |
| [Extra compact list](#extra-compact-list) | Tightens the conversation list (all densities) so more mail fits on screen. | • Square sender pictures |
| [Hide AI](#hide-ai) | Hides Gemini, Help me write, Polish, summaries, the AI inbox and Gemini replies. |  |
| [Hide ads](#hide-ads) | Removes sponsored mail from the inbox, Promotions and Social. |  |
| [Hide upsells](#hide-upsells) | Hides storage nags and Google One, Gemini and Workspace upgrade offers. |  |
| [Mark as read in notifications](#mark-as-read-in-notifications) | Adds Mark as read to new-mail notifications of Exchange, IMAP and POP3 accounts. |  |
| [Remove telemetry](#remove-telemetry) | Stops logging, surveys, promo fetches and link-click tracking. |  |
| [Skip Play Protect screen](#skip-play-protect-screen) | Keeps Gmail working where Google shows "This device isn't Play Protect certified". |  |
| [Strip link trackers](#strip-link-trackers) | Opens links without Google's redirect and without utm and click-tracking parameters. |  |
| [Turn off Smart Compose](#turn-off-smart-compose) | Turns off Smart Compose and Smart Reply, so what you type isn't sent to Google for suggestions. |  |

</details>

<details>
<summary><img src="docs/icons/photos.png" width="20" height="20" align="top"> Google Photos&nbsp;&nbsp;-&gt;&nbsp;&nbsp;<img src="docs/icons/photos.png" width="20" height="20" align="top"> Google Photos&nbsp;&nbsp;•&nbsp;&nbsp;4 patches</summary>
<br>

**Supported version(s):** 8.1.0.1016919706

| Patch | Description | Options |
|----------|----------------|-----------|
| [Add microG-RE support](#add-microg-re-support) | Builds microG Photos, a separate app next to the built-in Photos that signs in through microG-RE. Not for root installs. | • Keep Photos's icon and name<br>• Package name |
| [Hide AI](#hide-ai) | Hides Ask Photos, Gemini, Help me edit, Magic Editor, Remix and the other generative tools. |  |
| [Hide promos](#hide-promos) | Hides Google One storage offers, backup nags, print offers and "try this" promos. |  |
| [Remove telemetry](#remove-telemetry) | Stops Firebase Analytics, logging, surveys and promo fetches. |  |

</details>

<details>
<summary><img src="docs/icons/waze.png" width="20" height="20" align="top"> Waze&nbsp;&nbsp;-&gt;&nbsp;&nbsp;<img src="docs/icons/waze.png" width="20" height="20" align="top"> De-Waze&nbsp;&nbsp;•&nbsp;&nbsp;28 patches</summary>
<br>

**Supported version(s):** 5.27.5.0, 5.27.0.1, 5.26.90.901, 5.26.5.0, 5.24.5.0

| Patch | Description | Options |
|----------|----------------|-----------|
| [Alert distances](#alert-distances) | How early each alert is announced. | • Police<br>• Speed cameras<br>• Hazards<br>• Crashes<br>• Traffic jams<br>• Enforcement zones on streets<br>• Enforcement zones on highways<br>• Enforcement zones on freeways<br>• Blocked lanes<br>• Least distance between two alerts<br>• Reduced speed ahead<br>• Average speed zones |
| [All moods](#all-moods) | Unlocks every mood, beta ones too. |  |
| [Any media app](#any-media-app) | Lets Waze's audio player use any music app that works with Android Auto, and Spotify. |  |
| [Average speed zone bar](#average-speed-zone-bar) | Bar with progress and your average speed in an average speed zone, Android Auto too. Off until switched on. | • Position |
| [Bigger alert pins](#bigger-alert-pins) | Bigger alert pins on the map. | • Pin size (%) |
| [Bigger speedometer](#bigger-speedometer) | Bigger speedometer and speed limit digits. | • Speed digits (dp)<br>• Unit label (dp)<br>• Speed limit sign digits (sp)<br>• Speed limit sign digits, 100 and over (sp) |
| [Change app name](#change-app-name) | Renames Waze. | • App name |
| [Flock cameras](#flock-cameras) | Chime when a Flock camera is ahead, from OpenStreetMap. No map pins or routing. Off until switched on. |  |
| [Full black](#full-black) | True black dark mode for AMOLED screens. | • Black night map |
| [Hide Work shortcut](#hide-work-shortcut) | Removes the Work button when choosing a destination. |  |
| [Hide ads](#hide-ads) | Removes sponsored pins, stop ads and ad tracking. |  |
| [Map skin](#map-skin) | Bigger map labels, a wider arrow and a warm day background. | • Map labels: huge<br>• Map labels: big<br>• Map labels: medium<br>• Map labels: small<br>• Navigation arrow head width<br>• Day map background (hex) |
| [Map theme](#map-theme) | Black or dark grey map by day and night. Menus keep their colours. | • Day map<br>• Night map |
| [Navigation distances](#navigation-distances) | Android Auto heads-up distances and the traffic bar threshold. | • Android Auto heads-up, normal roads (m)<br>• Android Auto heads-up, freeways (m)<br>• Traffic bar: time in traffic (s) |
| [No AI reporting](#no-ai-reporting) | Turns off Gemini voice reporting. |  |
| [No Google Assistant](#no-google-assistant) | Removes Google Assistant from Waze. |  |
| [Open without device location](#open-without-device-location) | Opens Waze with location off and uses it once it is on. Still needs the location permission. |  |
| [Patched YouTube Music](#patched-youtube-music) | Lets Waze's audio player use YouTube Music patched with Morphe or ReVanced. |  |
| [Remove permissions](#remove-permissions) | Removes contacts, calendar, phone, camera and advertising ID access. |  |
| [Remove sign-in prompts](#remove-sign-in-prompts) | Stops Waze's own reminder to register your account. |  |
| [Remove telemetry](#remove-telemetry) | No crash reports, usage stats or performance data. Traffic reporting stays. |  |
| [Report speed limit](#report-speed-limit) | Lets you correct speed limits from the speedometer (unverified). |  |
| [Share alerts with Maps](#share-alerts-with-maps) | Shows Waze alerts in Ungoogled Maps on this phone, which can start Waze for them. Waze must be signed in. |  |
| [Speed camera alerts](#speed-camera-alerts) | Chime when a speed camera is ahead, from OpenStreetMap, in any country. No map pins or routing. Off until switched on. | • Chime |
| [Speed camera sound at any speed](#speed-camera-sound-at-any-speed) | Plays the camera sound even when you are not speeding. |  |
| [Speed cameras everywhere](#speed-cameras-everywhere) | Camera and police alerts in every country. Camera warnings are illegal in some. |  |
| [Speed limit sign](#speed-limit-sign) | One speed limit sign style in every country. | • Sign style |
| [Stay awake in the background](#stay-awake-in-the-background) | Keeps Waze running without a route so its alerts keep reaching Maps. Uses more battery. | • Minutes in the background |

</details>

<details>
<summary><img src="docs/icons/yelp.png" width="20" height="20" align="top"> Yelp&nbsp;&nbsp;-&gt;&nbsp;&nbsp;<img src="docs/icons/yelp.png" width="20" height="20" align="top"> Yelp&nbsp;&nbsp;•&nbsp;&nbsp;4 patches</summary>
<br>

**Supported version(s):** 26.47.0-28264703

| Patch | Description | Options |
|----------|----------------|-----------|
| [Black theme](#black-theme) | Pure black dark mode. |  |
| [Hide ads](#hide-ads) | Removes sponsored results from search, the map, business pages and the home feed. |  |
| [Remove rating and update prompts](#remove-rating-and-update-prompts) | No "rate Yelp" or "update available" prompts. |  |
| [Remove telemetry](#remove-telemetry) | No analytics, attribution, crash reports or advertising ID. |  |

</details>

<details>
<summary><img src="docs/icons/pdfcraft.png" width="20" height="20" align="top"> PdfCraft&nbsp;&nbsp;-&gt;&nbsp;&nbsp;<img src="docs/icons/pdfcraft.png" width="20" height="20" align="top"> PdfCraft&nbsp;&nbsp;•&nbsp;&nbsp;2 patches</summary>
<br>

| Patch | Description | Options |
|----------|----------------|-----------|
| [Change app name](#change-app-name) | Renames PdfCraft on the home screen. | • App name |
| [Custom icon](#custom-icon) | Replaces the launcher icon with a PDF icon or your own image. | • Icon<br>• Your own image<br>• Background<br>• Fill the whole icon |

</details>

<details>
<summary>📱 Launchers&nbsp;&nbsp;•&nbsp;&nbsp;10 apps&nbsp;&nbsp;•&nbsp;&nbsp;13 patches</summary>
<br>
<blockquote>

<details>
<summary><img src="docs/icons/asus-launcher.png" width="20" height="20" align="top"> ASUS Launcher&nbsp;&nbsp;-&gt;&nbsp;&nbsp;<img src="docs/icons/asus-launcher.png" width="20" height="20" align="top"> ASUS Launcher&nbsp;&nbsp;•&nbsp;&nbsp;1 patch</summary>
<br>

**Supported version(s):** 11.0.0.76_240920 — needs Android 13 or newer

| Patch | Description | Options |
|----------|----------------|-----------|
| [Enable non-ZenUI ROM support](#enable-non-zenui-rom-support) | Makes ASUS Launcher usable as a home screen on non-ZenUI ROMs. |  |

</details>

<details>
<summary><img src="docs/icons/honor-home.png" width="20" height="20" align="top"> Honor Home&nbsp;&nbsp;-&gt;&nbsp;&nbsp;<img src="docs/icons/honor-home.png" width="20" height="20" align="top"> Honor Home&nbsp;&nbsp;•&nbsp;&nbsp;1 patch</summary>
<br>

**Supported version(s):** 14.0.0.210 — needs Android 10 or newer

| Patch | Description | Options |
|----------|----------------|-----------|
| [Enable non-MagicOS ROM support](#enable-non-magicos-rom-support) | Makes Honor Home usable as a home screen on non-Honor ROMs. |  |

</details>

<details>
<summary><img src="docs/icons/hyperos-launcher.png" width="20" height="20" align="top"> HyperOS Launcher&nbsp;&nbsp;-&gt;&nbsp;&nbsp;<img src="docs/icons/hyperos-launcher.png" width="20" height="20" align="top"> HyperOS Launcher&nbsp;&nbsp;•&nbsp;&nbsp;1 patch</summary>
<br>

**Supported version(s):** RELEASE-7.50.06.2372-06261924 — needs Android 14 or newer, RELEASE-5.39.40.11727-12151939 — needs Android 13 or newer

| Patch | Description | Options |
|----------|----------------|-----------|
| [Enable non-HyperOS ROM support](#enable-non-hyperos-rom-support) | Makes the HyperOS launcher usable as a home screen on non-Xiaomi ROMs. |  |

</details>

<details>
<summary><img src="docs/icons/moto-launcher.png" width="20" height="20" align="top"> Moto App Launcher&nbsp;&nbsp;-&gt;&nbsp;&nbsp;<img src="docs/icons/moto-launcher.png" width="20" height="20" align="top"> Moto App Launcher&nbsp;&nbsp;•&nbsp;&nbsp;1 patch</summary>
<br>

**Supported version(s):** 15 — needs Android 15 or newer, 13 — needs Android 13 or newer

| Patch | Description | Options |
|----------|----------------|-----------|
| [Enable non-Motorola ROM support](#enable-non-motorola-rom-support) | Makes Moto App Launcher usable as a home screen on non-Motorola ROMs. |  |

</details>

<details>
<summary><img src="docs/icons/nothing-launcher.png" width="20" height="20" align="top"> Nothing Launcher&nbsp;&nbsp;-&gt;&nbsp;&nbsp;<img src="docs/icons/nothing-launcher.png" width="20" height="20" align="top"> Nothing Launcher&nbsp;&nbsp;•&nbsp;&nbsp;1 patch</summary>
<br>

**Supported version(s):** 4.0.20 — needs Android 16 or newer, 3.3.14 — needs Android 15 or newer, 2.2.8 — needs Android 13 or newer

| Patch | Description | Options |
|----------|----------------|-----------|
| [Enable non-Nothing OS ROM support](#enable-non-nothing-os-rom-support) | Makes Nothing Launcher usable as a home screen on non-Nothing OS ROMs. |  |

</details>

<details>
<summary><img src="docs/icons/samsung-one-ui-home.png" width="20" height="20" align="top"> One UI Home&nbsp;&nbsp;-&gt;&nbsp;&nbsp;<img src="docs/icons/samsung-one-ui-home.png" width="20" height="20" align="top"> One UI Home&nbsp;&nbsp;•&nbsp;&nbsp;2 patches</summary>
<br>

**Supported version(s):** 18.0.07.59 — needs Android 15 or newer, 16.0.09.35 — needs Android 13 or newer, 15.1.03.75 — needs Android 13 or newer

| Patch | Description | Options |
|----------|----------------|-----------|
| [Change package name](#change-package-name) | Installs next to Samsung's own One UI Home on Galaxy phones. | • Package name<br>• Home Up package name |
| [Enable non-One UI ROM support](#enable-non-one-ui-rom-support) | Makes One UI Home usable as a home screen on non-One UI ROMs. |  |

</details>

<details>
<summary><img src="docs/icons/oneplus-launcher.png" width="20" height="20" align="top"> OnePlus Launcher (OxygenOS 11)&nbsp;&nbsp;-&gt;&nbsp;&nbsp;<img src="docs/icons/oneplus-launcher.png" width="20" height="20" align="top"> OnePlus Launcher (OxygenOS 11)&nbsp;&nbsp;•&nbsp;&nbsp;2 patches</summary>
<br>

**Supported version(s):** 5.2.66 — needs Android 10 or newer

| Patch | Description | Options |
|----------|----------------|-----------|
| [Enable non-OxygenOS ROM support](#enable-non-oxygenos-rom-support) | Makes the old OxygenOS 11 OnePlus Launcher usable as a home screen on non-OxygenOS ROMs. |  |
| [Remove telemetry](#remove-telemetry) | Stops usage statistics to OPPO's statistics service on OnePlus phones. |  |

</details>

<details>
<summary><img src="docs/icons/coloros-launcher.png" width="20" height="20" align="top"> OnePlus System Launcher&nbsp;&nbsp;-&gt;&nbsp;&nbsp;<img src="docs/icons/coloros-launcher.png" width="20" height="20" align="top"> OnePlus System Launcher&nbsp;&nbsp;•&nbsp;&nbsp;2 patches</summary>
<br>

**Supported version(s):** 16.4.30 — needs Android 13 or newer, 15.6.24 — needs Android 11 or newer

| Patch | Description | Options |
|----------|----------------|-----------|
| [Enable non-ColorOS ROM support](#enable-non-coloros-rom-support) | Makes OnePlus System Launcher usable as a home screen on non-ColorOS ROMs. |  |
| [Remove telemetry](#remove-telemetry) | Stops usage statistics and log uploads to OPPO on OPPO, OnePlus and realme phones. |  |

</details>

<details>
<summary><img src="docs/icons/pixel-launcher.png" width="20" height="20" align="top"> Pixel Launcher&nbsp;&nbsp;-&gt;&nbsp;&nbsp;<img src="docs/icons/pixel-launcher.png" width="20" height="20" align="top"> Pixel Launcher&nbsp;&nbsp;•&nbsp;&nbsp;1 patch</summary>
<br>

| Patch | Description | Options |
|----------|----------------|-----------|
| [Icon pack](#icon-pack) | Adds an icon pack choice to Home settings. Root (mount) install only. |  |

</details>

<details>
<summary><img src="docs/icons/xperia-home.png" width="20" height="20" align="top"> Xperia Home&nbsp;&nbsp;-&gt;&nbsp;&nbsp;<img src="docs/icons/xperia-home.png" width="20" height="20" align="top"> Xperia Home&nbsp;&nbsp;•&nbsp;&nbsp;1 patch</summary>
<br>

**Supported version(s):** 15 — needs Android 15 or newer

| Patch | Description | Options |
|----------|----------------|-----------|
| [Enable non-Xperia ROM support](#enable-non-xperia-rom-support) | Makes Xperia Home usable as a home screen on non-Xperia ROMs. |  |

</details>

</blockquote>
</details>

<details>
<summary>📱 Samsung Apps&nbsp;&nbsp;•&nbsp;&nbsp;32 apps&nbsp;&nbsp;•&nbsp;&nbsp;117 patches</summary>
<br>
<blockquote>

<details>
<summary><img src="docs/icons/samsung-calculator.png" width="20" height="20" align="top"> Samsung Calculator&nbsp;&nbsp;-&gt;&nbsp;&nbsp;<img src="docs/icons/samsung-calculator.png" width="20" height="20" align="top"> Samsung Calculator&nbsp;&nbsp;•&nbsp;&nbsp;2 patches</summary>
<br>

**Supported version(s):** 12.4.00.13 — needs Android 13 or newer

| Patch | Description | Options |
|----------|----------------|-----------|
| [Change package name](#change-package-name) | Installs next to Samsung's own Calculator on Galaxy phones. | • Package name |
| [Enable non-One UI ROM support](#enable-non-one-ui-rom-support) | Makes Samsung Calculator usable on non-One UI ROMs. |  |

</details>

<details>
<summary><img src="docs/icons/samsung-calendar.png" width="20" height="20" align="top"> Samsung Calendar&nbsp;&nbsp;-&gt;&nbsp;&nbsp;<img src="docs/icons/samsung-calendar.png" width="20" height="20" align="top"> Samsung Calendar&nbsp;&nbsp;•&nbsp;&nbsp;2 patches</summary>
<br>

**Supported version(s):** 12.8.01.0 — needs Android 15 or newer, 12.5.06.5 — needs Android 13 or newer

| Patch | Description | Options |
|----------|----------------|-----------|
| [Change package name](#change-package-name) | Installs next to Samsung's own Calendar on Galaxy phones. | • Package name |
| [Enable non-One UI ROM support](#enable-non-one-ui-rom-support) | Makes Samsung Calendar installable and usable on non-One UI ROMs. |  |

</details>

<details>
<summary><img src="docs/icons/samsung-capture.png" width="20" height="20" align="top"> Samsung Capture&nbsp;&nbsp;-&gt;&nbsp;&nbsp;<img src="docs/icons/samsung-capture.png" width="20" height="20" align="top"> Samsung Capture&nbsp;&nbsp;•&nbsp;&nbsp;2 patches</summary>
<br>

**Supported version(s):** 6.2.12 — needs Android 13 or newer

| Patch | Description | Options |
|----------|----------------|-----------|
| [Change package name](#change-package-name) | Installs next to Samsung's own Samsung Capture on Galaxy phones (One UI Core). | • Package name |
| [Enable non-One UI ROM support](#enable-non-one-ui-rom-support) | Makes Samsung Capture's screen recorder and editor usable on non-One UI ROMs. |  |

</details>

<details>
<summary><img src="docs/icons/samsung-clock.png" width="20" height="20" align="top"> Samsung Clock&nbsp;&nbsp;-&gt;&nbsp;&nbsp;<img src="docs/icons/samsung-clock.png" width="20" height="20" align="top"> Samsung Clock&nbsp;&nbsp;•&nbsp;&nbsp;2 patches</summary>
<br>

**Supported version(s):** 12.4.02.38 — needs Android 13 or newer

| Patch | Description | Options |
|----------|----------------|-----------|
| [Change package name](#change-package-name) | Installs next to Samsung's own Clock on Galaxy phones. | • Package name |
| [Enable non-One UI ROM support](#enable-non-one-ui-rom-support) | Makes Samsung Clock installable and usable on non-One UI ROMs. |  |

</details>

<details>
<summary><img src="docs/icons/samsung-contacts.png" width="20" height="20" align="top"> Samsung Contacts&nbsp;&nbsp;-&gt;&nbsp;&nbsp;<img src="docs/icons/samsung-contacts.png" width="20" height="20" align="top"> Samsung Contacts&nbsp;&nbsp;•&nbsp;&nbsp;2 patches</summary>
<br>

**Supported version(s):** 16.3.00.87 — needs Android 13 or newer

| Patch | Description | Options |
|----------|----------------|-----------|
| [Change package name](#change-package-name) | Installs next to Samsung's own Contacts on Galaxy phones. | • Package name<br>• Samsung Phone package name |
| [Enable non-One UI ROM support](#enable-non-one-ui-rom-support) | Makes Samsung Contacts installable and usable on non-One UI ROMs. |  |

</details>

<details>
<summary><img src="docs/icons/samsung-editor-lite.png" width="20" height="20" align="top"> Samsung Editor Lite&nbsp;&nbsp;-&gt;&nbsp;&nbsp;<img src="docs/icons/samsung-editor-lite.png" width="20" height="20" align="top"> Samsung Editor Lite&nbsp;&nbsp;•&nbsp;&nbsp;2 patches</summary>
<br>

**Supported version(s):** 4.0.85.20 — needs Android 13 or newer

| Patch | Description | Options |
|----------|----------------|-----------|
| [Change package name](#change-package-name) | Installs next to Samsung's own Editor Lite on Galaxy phones. | • Package name |
| [Enable non-One UI ROM support](#enable-non-one-ui-rom-support) | Makes Samsung Editor Lite usable on non-One UI ROMs. |  |

</details>

<details>
<summary><img src="docs/icons/samsung-email.png" width="20" height="20" align="top"> Samsung Email&nbsp;&nbsp;-&gt;&nbsp;&nbsp;<img src="docs/icons/samsung-email.png" width="20" height="20" align="top"> Samsung Email&nbsp;&nbsp;•&nbsp;&nbsp;2 patches</summary>
<br>

**Supported version(s):** 6.2.13.1

| Patch | Description | Options |
|----------|----------------|-----------|
| [Change package name](#change-package-name) | Installs next to Samsung's own Email on Galaxy phones. | • Package name |
| [Enable non-One UI ROM support](#enable-non-one-ui-rom-support) | Makes Samsung Email usable on non-One UI ROMs. |  |

</details>

<details>
<summary><img src="docs/icons/samsung-finder.png" width="20" height="20" align="top"> Samsung Finder&nbsp;&nbsp;-&gt;&nbsp;&nbsp;<img src="docs/icons/samsung-finder.png" width="20" height="20" align="top"> Samsung Finder&nbsp;&nbsp;•&nbsp;&nbsp;2 patches</summary>
<br>

**Supported version(s):** 10.2.13.0 — needs Android 10 or newer

| Patch | Description | Options |
|----------|----------------|-----------|
| [Change package name](#change-package-name) | Installs next to Samsung's own Finder on Galaxy phones. | • Package name |
| [Enable non-One UI ROM support](#enable-non-one-ui-rom-support) | Makes Samsung Finder installable and usable on non-One UI ROMs. |  |

</details>

<details>
<summary><img src="docs/icons/samsung-gallery.png" width="20" height="20" align="top"> Samsung Gallery&nbsp;&nbsp;-&gt;&nbsp;&nbsp;<img src="docs/icons/samsung-gallery.png" width="20" height="20" align="top"> Samsung Gallery&nbsp;&nbsp;•&nbsp;&nbsp;8 patches</summary>
<br>

**Supported version(s):** 15.9.01.7

| Patch | Description | Options |
|----------|----------------|-----------|
| [Change package name](#change-package-name) | Installs next to Samsung's own Gallery on Galaxy phones. | • Package name |
| [Disable telemetry](#disable-telemetry) | Turns off Samsung Analytics and crash reports. |  |
| [Enable non-One UI ROM support](#enable-non-one-ui-rom-support) | Makes Samsung Gallery installable and usable on non-One UI ROMs. |  |
| [Extract text](#extract-text) | Brings back Extract text with an on-device text recognizer. |  |
| [Navigation bar tabs](#navigation-bar-tabs) | Adds Videos, Favorites and Recent to the navigation bar. | • Videos<br>• Favorites<br>• Recent |
| [Remove Google services](#remove-google-services) | Turns off Google Maps and Play services location; maps and places are hidden. |  |
| [Search by content](#search-by-content) | Finds photos by what's in them, such as dogs, food or credit cards, with an on-device model. |  |
| [Stop remote updates](#stop-remote-updates) | Ignores policies pushed from Samsung's servers. |  |

</details>

<details>
<summary><img src="docs/icons/samsung-good-lock.png" width="20" height="20" align="top"> Good Lock&nbsp;&nbsp;-&gt;&nbsp;&nbsp;<img src="docs/icons/samsung-good-lock.png" width="20" height="20" align="top"> Good Lock&nbsp;&nbsp;•&nbsp;&nbsp;2 patches</summary>
<br>

**Supported version(s):** 3.0.16.6

| Patch | Description | Options |
|----------|----------------|-----------|
| [Change package name](#change-package-name) | Installs next to Samsung's own Good Lock on Galaxy phones. | • Package name |
| [Enable non-One UI ROM support](#enable-non-one-ui-rom-support) | Runs Good Lock on non-One UI ROMs, listing the modules that work there. |  |

</details>

<details>
<summary><img src="docs/icons/samsung-health.png" width="20" height="20" align="top"> Samsung Health&nbsp;&nbsp;-&gt;&nbsp;&nbsp;<img src="docs/icons/samsung-health.png" width="20" height="20" align="top"> Samsung Health&nbsp;&nbsp;•&nbsp;&nbsp;1 patch</summary>
<br>

**Supported version(s):** 7.1.3.001, 7.00.6.011

| Patch | Description | Options |
|----------|----------------|-----------|
| [Health sharing on non-Samsung phones](#health-sharing-on-non-samsung-phones) | Lets Health data sharing open on non-Samsung phones (experimental, untested with real accounts). |  |

</details>

<details>
<summary><img src="docs/icons/samsung-health-monitor.png" width="20" height="20" align="top"> Samsung Health Monitor&nbsp;&nbsp;-&gt;&nbsp;&nbsp;<img src="docs/icons/samsung-health-monitor.png" width="20" height="20" align="top"> Samsung Health Monitor&nbsp;&nbsp;•&nbsp;&nbsp;2 patches</summary>
<br>

**Supported version(s):** 1.5.3.011

| Patch | Description | Options |
|----------|----------------|-----------|
| [Change package name](#change-package-name) | Installs next to Samsung's own Health Monitor on Galaxy phones. | • Package name |
| [Enable non-One UI ROM support](#enable-non-one-ui-rom-support) | Makes Samsung Health Monitor usable on non-One UI ROMs. |  |

</details>

<details>
<summary><img src="docs/icons/samsung-home-up.png" width="20" height="20" align="top"> Home Up&nbsp;&nbsp;-&gt;&nbsp;&nbsp;<img src="docs/icons/samsung-home-up.png" width="20" height="20" align="top"> Home Up&nbsp;&nbsp;•&nbsp;&nbsp;2 patches</summary>
<br>

**Supported version(s):** 18.0.00.24 — needs Android 16 or newer

| Patch | Description | Options |
|----------|----------------|-----------|
| [Change package name](#change-package-name) | Installs next to Samsung's own Home Up, for the renamed One UI Home. | • Package name<br>• One UI Home package name |
| [Enable non-One UI ROM support](#enable-non-one-ui-rom-support) | Runs Home Up on non-One UI ROMs together with the patched One UI Home. |  |

</details>

<details>
<summary><img src="docs/icons/samsung-internet.png" width="20" height="20" align="top"> Samsung Internet&nbsp;&nbsp;-&gt;&nbsp;&nbsp;<img src="docs/icons/samsung-internet.png" width="20" height="20" align="top"> Samsung Internet&nbsp;&nbsp;•&nbsp;&nbsp;6 patches</summary>
<br>

**Supported version(s):** 31.0.0.79 — needs Android 11 or newer

| Patch | Description | Options |
|----------|----------------|-----------|
| [Hide scrollbar option](#hide-scrollbar-option) | Brings back the setting to hide the scroll bar. |  |
| [Hide update badge](#hide-update-badge) | Removes the update red dot from the menu and Settings. |  |
| [Remove address bar blur](#remove-address-bar-blur) | Solid address and bottom bars instead of the blurred gradient. |  |
| [Remove tab limit](#remove-tab-limit) | Removes the 99-tab limit. |  |
| [Remove telemetry](#remove-telemetry) | Stops Samsung's usage logs, analytics and crash reports, and keeps the app offline until its terms are accepted. |  |
| [Theme color on bottom bar](#theme-color-on-bottom-bar) | The page's theme color also colors the bottom address bar and bottom bar. |  |

</details>

<details>
<summary><img src="docs/icons/samsung-keyboard.png" width="20" height="20" align="top"> Samsung Keyboard&nbsp;&nbsp;-&gt;&nbsp;&nbsp;<img src="docs/icons/samsung-keyboard.png" width="20" height="20" align="top"> Samsung Keyboard&nbsp;&nbsp;•&nbsp;&nbsp;22 patches</summary>
<br>

**Supported version(s):** 5.9.40.75, 5.9.40.48, 5.9.40.12, 5.9.40.11, 5.9.40.6, 5.9.30.97, 5.9.30.95, 5.9.30.90

| Patch | Description | Options |
|----------|----------------|-----------|
| [Always incognito](#always-incognito) | Never learns from what you type. |  |
| [Always use GIPHY](#always-use-giphy) | Shows GIPHY GIFs in every language. |  |
| [Change app name](#change-app-name) | Renames Samsung Keyboard, so the two keyboards can be told apart. | • App name |
| [Change package name](#change-package-name) | Installs next to the system Samsung Keyboard under its own package name. | • Package name |
| [Disable telemetry](#disable-telemetry) | Turns off Samsung Analytics, crash reports and typed-text collection. |  |
| [Emoji 17 picker](#emoji-17-picker) | Selects Samsung’s built-in Emoji 17 tables. Requires a compatible font. Logs a warning and keeps the original picker if the tables cannot be verified. |  |
| [Enable non-One UI ROM support](#enable-non-one-ui-rom-support) | Makes Samsung Keyboard usable on non-One UI ROMs. |  |
| [Galaxy emoji style](#galaxy-emoji-style) | Use your own Galaxy emoji font for the keyboard grid and previews on build 594075400. Other apps render sent emoji independently. | • Emoji font ZIP |
| [Hide predictive text download prompt](#hide-predictive-text-download-prompt) | Hides pending model reads on non-Samsung phones, including internal checks. Leave off for downloads. |  |
| [Honeyboard Manager](#honeyboard-manager) | Manage your own language packs and Galaxy emoji font after installation. Keep them across in-place updates and back them up together. Build 594075400 only. |  |
| [Import Samsung language packs](#import-samsung-language-packs) | Choose the original 134890556-byte APK, build 594075400. Imports Galaxy SwiftKey packs with numbered parts and configuration-based filename checks. No models included. Experimental. | • Language pack ZIP |
| [Kosmic Shimmer](#kosmic-shimmer) | Ten designs, animated backgrounds, RGB key light, companions and battery comparison in Samsung Keyboard → Theme. Build 594075400 only. | • Design<br>• Leuchtfarbe<br>• Leuchteffekt<br>• Leuchtdauer |
| [Local autocorrect](#local-autocorrect) | Corrects selected high-confidence typos after a space on Android 14+. Includes Local word completion. Tap the undo suggestion to revert. |  |
| [Local word completion](#local-word-completion) | Keeps a steady row for German and English suggestions from the first letter. Offers punctuation when no suggestion fits. Works offline. | • Prefer Samsung suggestion bar |
| [No GIF tracking](#no-gif-tracking) | Stops GIPHY and Tenor view and share pings. |  |
| [On-device keyboard microphone](#on-device-keyboard-microphone) | Adds a keyboard microphone for offline German or US English dictation with confirmation. Requires a local speech service and microphone access. | • Use Samsung navigation microphone |
| [Paste clipboard images](#paste-clipboard-images) | Save copied images and recent screenshots in Samsung’s clipboard. Preview them on the central clipboard button when available. Hold the preview for history or the clipboard title for settings. |  |
| [Personal local dictionary](#personal-local-dictionary) | Tap + to save individual words on this device or − to remove them. Includes Local word completion. Incompatible with Always incognito. |  |
| [Remove internet permission](#remove-internet-permission) | Keeps the keyboard offline. GIFs, stickers, translation, AI tools and language downloads stop working. |  |
| [Show GIFs in every region](#show-gifs-in-every-region) | Shows the GIF board where the phone's region turns it off. |  |
| [Stop remote updates](#stop-remote-updates) | Ignores keyboard policies pushed from Samsung's servers. |  |
| [Use bundled typing layouts](#use-bundled-typing-layouts) | Replaces download buttons with layout switches where possible. No prediction models are installed. Leave off to try regular downloads. |  |

</details>

<details>
<summary><img src="docs/icons/samsung-keyboard.png" width="20" height="20" align="top"> Samsung Keyboard&nbsp;&nbsp;-&gt;&nbsp;&nbsp;<img src="docs/icons/sboard.png" width="20" height="20" align="top"> SBoard&nbsp;&nbsp;•&nbsp;&nbsp;19 patches</summary>
<br>

**Supported version(s):** 5.9.40.75, 5.9.40.48, 5.9.40.12, 5.9.40.11, 5.9.40.6, 5.9.30.97, 5.9.30.95, 5.9.30.90

| Patch | Description | Options |
|----------|----------------|-----------|
| [Bigger size range](#bigger-size-range) | Lets the keyboard be resized smaller and taller. |  |
| [Build SBoard](#build-sboard) | Builds SBoard, its own keyboard app with its own name and icon. | • Package name<br>• App name |
| [Faster backspace](#faster-backspace) | Backspace deletes twice as fast at every speed. |  |
| [Faster suggestion animations](#faster-suggestion-animations) | Halves the suggestion bar's animation time. |  |
| [Frosted glass](#frosted-glass) | Makes the keyboard background see-through and blurred. |  |
| [Hide Bitmoji and mojitok](#hide-bitmoji-and-mojitok) | Removes the Bitmoji and mojitok sticker services. |  |
| [Hide Galaxy AI](#hide-galaxy-ai) | Removes Galaxy AI from the toolbar, stickers and settings. |  |
| [Hide Samsung Pass](#hide-samsung-pass) | Removes the Samsung Pass button from the toolbar. |  |
| [Hide Translate](#hide-translate) | Removes the Translate button from the toolbar. |  |
| [Hide new badges](#hide-new-badges) | Removes the "new" dots from the toolbar and emoji tabs. |  |
| [Hide store links](#hide-store-links) | Removes the Galaxy Store sticker button and Contact us. |  |
| [Hide tips](#hide-tips) | Stops the keyboard's pop-up tips. |  |
| [Key vibration length](#key-vibration-length) | Adds a key vibration length slider to Touch feedback (One UI). |  |
| [More toolbar buttons](#more-toolbar-buttons) | Shows more buttons on the toolbar before the ... button. | • Buttons |
| [No contacts access](#no-contacts-access) | Removes the contacts permission (names in suggestions). |  |
| [On-device dictation for selected text](#on-device-dictation-for-selected-text) | Adds an Offline dictation action to the Android text selection menu for German and US English. Requires microphone access and an on-device recognizer. |  |
| [One-handed keyboard on every phone](#one-handed-keyboard-on-every-phone) | Offers the one-handed keyboard mode on every phone. |  |
| [Pure black theme](#pure-black-theme) | Makes the Dark and Solid dark themes pure black. |  |
| [Voice input without navigation bar button](#voice-input-without-navigation-bar-button) | Starts voice input without asking for the keyboard button on the navigation bar. |  |

</details>

<details>
<summary><img src="docs/icons/samsung-messages.png" width="20" height="20" align="top"> Samsung Messages&nbsp;&nbsp;-&gt;&nbsp;&nbsp;<img src="docs/icons/samsung-messages.png" width="20" height="20" align="top"> Samsung Messages&nbsp;&nbsp;•&nbsp;&nbsp;1 patch</summary>
<br>

**Supported version(s):** 16.3.21.1 — needs Android 13 or newer

| Patch | Description | Options |
|----------|----------------|-----------|
| [Enable non-One UI ROM support](#enable-non-one-ui-rom-support) | Makes Samsung Messages installable and usable on non-One UI ROMs. |  |

</details>

<details>
<summary><img src="docs/icons/samsung-modes-and-routines.png" width="20" height="20" align="top"> Samsung Modes and Routines&nbsp;&nbsp;-&gt;&nbsp;&nbsp;<img src="docs/icons/samsung-modes-and-routines.png" width="20" height="20" align="top"> Samsung Modes and Routines&nbsp;&nbsp;•&nbsp;&nbsp;2 patches</summary>
<br>

**Supported version(s):** 5.1.03.1 — needs Android 13 or newer

| Patch | Description | Options |
|----------|----------------|-----------|
| [Change package name](#change-package-name) | Installs next to Samsung's own Modes and Routines on Galaxy phones. | • Package name |
| [Enable non-One UI ROM support](#enable-non-one-ui-rom-support) | Makes Samsung Modes and Routines installable and usable on non-One UI ROMs. |  |

</details>

<details>
<summary><img src="docs/icons/samsung-music.png" width="20" height="20" align="top"> Samsung Music&nbsp;&nbsp;-&gt;&nbsp;&nbsp;<img src="docs/icons/samsung-music.png" width="20" height="20" align="top"> Samsung Music&nbsp;&nbsp;•&nbsp;&nbsp;3 patches</summary>
<br>

**Supported version(s):** 16.2.45.1

| Patch | Description | Options |
|----------|----------------|-----------|
| [Change package name](#change-package-name) | Installs next to Samsung's own Music on Galaxy phones. | • Package name |
| [Enable non-One UI ROM support](#enable-non-one-ui-rom-support) | Makes Samsung Music installable and usable on non-One UI ROMs. |  |
| [Follow system font size](#follow-system-font-size) | Scales Samsung Music's text with the phone's font size. |  |

</details>

<details>
<summary><img src="docs/icons/samsung-my-files.png" width="20" height="20" align="top"> Samsung My Files&nbsp;&nbsp;-&gt;&nbsp;&nbsp;<img src="docs/icons/samsung-my-files.png" width="20" height="20" align="top"> Samsung My Files&nbsp;&nbsp;•&nbsp;&nbsp;2 patches</summary>
<br>

**Supported version(s):** 15.2.03.2 — needs Android 13 or newer

| Patch | Description | Options |
|----------|----------------|-----------|
| [Change package name](#change-package-name) | Installs next to Samsung's own My Files on Galaxy phones. | • Package name |
| [Enable non-One UI ROM support](#enable-non-one-ui-rom-support) | Makes Samsung My Files installable and usable on non-One UI ROMs. |  |

</details>

<details>
<summary><img src="docs/icons/samsung-notes.png" width="20" height="20" align="top"> Samsung Notes&nbsp;&nbsp;-&gt;&nbsp;&nbsp;<img src="docs/icons/samsung-notes.png" width="20" height="20" align="top"> Samsung Notes&nbsp;&nbsp;•&nbsp;&nbsp;6 patches</summary>
<br>

**Supported version(s):** 4.4.48.15

| Patch | Description | Options |
|----------|----------------|-----------|
| [Change package name](#change-package-name) | Installs next to Samsung's own Notes on Galaxy phones. | • Package name |
| [Disable telemetry](#disable-telemetry) | Turns off Samsung Analytics, crash reports, usage surveys and marketing data. |  |
| [Enable non-One UI ROM support](#enable-non-one-ui-rom-support) | Makes Samsung Notes installable and usable on non-One UI ROMs. |  |
| [Import and export notes](#import-and-export-notes) | Adds Import notes and Export notes (.sdocx files) to Settings. |  |
| [Remove Google services](#remove-google-services) | Starts Firebase only for Samsung Cloud sync and removes the Play review prompt and Google Meet sharing. |  |
| [Samsung account sign-in](#samsung-account-sign-in) | Signs in to your Samsung account on Samsung's web page to sync with Samsung Cloud (experimental). |  |

</details>

<details>
<summary><img src="docs/icons/samsung-one-hand-operation.png" width="20" height="20" align="top"> One Hand Operation +&nbsp;&nbsp;-&gt;&nbsp;&nbsp;<img src="docs/icons/samsung-one-hand-operation.png" width="20" height="20" align="top"> One Hand Operation +&nbsp;&nbsp;•&nbsp;&nbsp;2 patches</summary>
<br>

**Supported version(s):** 9.3.13.0 — needs Android 13 or newer

| Patch | Description | Options |
|----------|----------------|-----------|
| [Change package name](#change-package-name) | Installs next to Samsung's own One Hand Operation + on Galaxy phones. | • Package name |
| [Enable non-One UI ROM support](#enable-non-one-ui-rom-support) | Runs One Hand Operation + on non-One UI ROMs through an accessibility service. |  |

</details>

<details>
<summary><img src="docs/icons/samsung-phone.png" width="20" height="20" align="top"> Samsung Phone&nbsp;&nbsp;-&gt;&nbsp;&nbsp;<img src="docs/icons/samsung-phone.png" width="20" height="20" align="top"> Samsung Phone&nbsp;&nbsp;•&nbsp;&nbsp;2 patches</summary>
<br>

**Supported version(s):** 16.3.52.1 — needs Android 13 or newer

| Patch | Description | Options |
|----------|----------------|-----------|
| [Change package name](#change-package-name) | Installs next to Samsung's own Phone on Galaxy phones. | • Package name<br>• Samsung Contacts package name |
| [Enable non-One UI ROM support](#enable-non-one-ui-rom-support) | Runs Samsung Phone on non-One UI ROMs; your default phone app still handles calls. |  |

</details>

<details>
<summary><img src="docs/icons/samsung-photo-editor.png" width="20" height="20" align="top"> Samsung Photo Editor&nbsp;&nbsp;-&gt;&nbsp;&nbsp;<img src="docs/icons/samsung-photo-editor.png" width="20" height="20" align="top"> Samsung Photo Editor&nbsp;&nbsp;•&nbsp;&nbsp;2 patches</summary>
<br>

**Supported version(s):** 3.9.04.6 — needs Android 15 or newer, 3.4.14.63 — needs Android 13 or newer

| Patch | Description | Options |
|----------|----------------|-----------|
| [Change package name](#change-package-name) | Installs next to Samsung's own Photo Editor on Galaxy phones. | • Package name |
| [Enable non-One UI ROM support](#enable-non-one-ui-rom-support) | Makes Samsung Photo Editor installable and usable on non-One UI ROMs. |  |

</details>

<details>
<summary><img src="docs/icons/samsung-reminder.png" width="20" height="20" align="top"> Samsung Reminder&nbsp;&nbsp;-&gt;&nbsp;&nbsp;<img src="docs/icons/samsung-reminder.png" width="20" height="20" align="top"> Samsung Reminder&nbsp;&nbsp;•&nbsp;&nbsp;2 patches</summary>
<br>

**Supported version(s):** 12.8.00.62 — needs Android 13 or newer

| Patch | Description | Options |
|----------|----------------|-----------|
| [Change package name](#change-package-name) | Installs next to Samsung's own Reminder on Galaxy phones. | • Package name |
| [Enable non-One UI ROM support](#enable-non-one-ui-rom-support) | Makes Samsung Reminder installable and usable on non-One UI ROMs. |  |

</details>

<details>
<summary><img src="docs/icons/samsung-screen-recorder.png" width="20" height="20" align="top"> Samsung Screen Recorder&nbsp;&nbsp;-&gt;&nbsp;&nbsp;<img src="docs/icons/samsung-screen-recorder.png" width="20" height="20" align="top"> Samsung Screen Recorder&nbsp;&nbsp;•&nbsp;&nbsp;2 patches</summary>
<br>

**Supported version(s):** 4.0.23

| Patch | Description | Options |
|----------|----------------|-----------|
| [Change package name](#change-package-name) | Installs next to Samsung's own Screen Recorder on Galaxy phones. | • Package name |
| [Enable non-One UI ROM support](#enable-non-one-ui-rom-support) | Makes Samsung Screen Recorder installable and usable on non-One UI ROMs. |  |

</details>

<details>
<summary><img src="docs/icons/samsung-sound-assistant.png" width="20" height="20" align="top"> Sound Assistant&nbsp;&nbsp;-&gt;&nbsp;&nbsp;<img src="docs/icons/samsung-sound-assistant.png" width="20" height="20" align="top"> Sound Assistant&nbsp;&nbsp;•&nbsp;&nbsp;3 patches</summary>
<br>

**Supported version(s):** 8.1.00.6 — needs Android 13 or newer

| Patch | Description | Options |
|----------|----------------|-----------|
| [Change package name](#change-package-name) | Installs next to Samsung's own Sound Assistant on Galaxy phones. | • Package name |
| [Disable telemetry](#disable-telemetry) | Turns off Samsung Analytics and crash reports. |  |
| [Enable non-One UI ROM support](#enable-non-one-ui-rom-support) | Runs Sound Assistant on non-One UI ROMs, where only Individual app volumes work. |  |

</details>

<details>
<summary><img src="docs/icons/samsung-video-library.png" width="20" height="20" align="top"> Samsung Video Library&nbsp;&nbsp;-&gt;&nbsp;&nbsp;<img src="docs/icons/samsung-video-library.png" width="20" height="20" align="top"> Samsung Video Library&nbsp;&nbsp;•&nbsp;&nbsp;4 patches</summary>
<br>

**Supported version(s):** 1.4.22.81 — needs Android 13 or newer

| Patch | Description | Options |
|----------|----------------|-----------|
| [Change package name](#change-package-name) | Installs next to Samsung's own Video Library on Galaxy phones. | • Package name |
| [Disable telemetry](#disable-telemetry) | Turns off Samsung Analytics and crash reports. |  |
| [Enable non-One UI ROM support](#enable-non-one-ui-rom-support) | Makes Samsung Video Library installable on Android 15+ and usable on non-One UI ROMs. |  |
| [Hide end of support notice](#hide-end-of-support-notice) | Removes the notice that Samsung discontinued the app. |  |

</details>

<details>
<summary><img src="docs/icons/samsung-video-player.png" width="20" height="20" align="top"> Samsung Video Player&nbsp;&nbsp;-&gt;&nbsp;&nbsp;<img src="docs/icons/samsung-video-player.png" width="20" height="20" align="top"> Samsung Video Player&nbsp;&nbsp;•&nbsp;&nbsp;2 patches</summary>
<br>

**Supported version(s):** 7.3.47.1 — needs Android 13 or newer

| Patch | Description | Options |
|----------|----------------|-----------|
| [Change package name](#change-package-name) | Installs next to Samsung's own Video Player on Galaxy phones. | • Package name |
| [Enable non-One UI ROM support](#enable-non-one-ui-rom-support) | Makes Samsung Video Player installable and usable on non-One UI ROMs. |  |

</details>

<details>
<summary><img src="docs/icons/samsung-voice-recorder.png" width="20" height="20" align="top"> Samsung Voice Recorder&nbsp;&nbsp;-&gt;&nbsp;&nbsp;<img src="docs/icons/samsung-voice-recorder.png" width="20" height="20" align="top"> Samsung Voice Recorder&nbsp;&nbsp;•&nbsp;&nbsp;2 patches</summary>
<br>

**Supported version(s):** 21.5.91.33 — needs Android 13 or newer

| Patch | Description | Options |
|----------|----------------|-----------|
| [Change package name](#change-package-name) | Installs next to Samsung's own Voice Recorder on Galaxy phones. | • Package name |
| [Enable non-One UI ROM support](#enable-non-one-ui-rom-support) | Makes Samsung Voice Recorder usable on non-One UI ROMs. |  |

</details>

<details>
<summary><img src="docs/icons/samsung-weather.png" width="20" height="20" align="top"> Samsung Weather&nbsp;&nbsp;-&gt;&nbsp;&nbsp;<img src="docs/icons/samsung-weather.png" width="20" height="20" align="top"> Samsung Weather&nbsp;&nbsp;•&nbsp;&nbsp;2 patches</summary>
<br>

**Supported version(s):** 1.7.30.50

| Patch | Description | Options |
|----------|----------------|-----------|
| [Change package name](#change-package-name) | Installs next to Samsung's own Weather on Galaxy phones. | • Package name |
| [Enable non-One UI ROM support](#enable-non-one-ui-rom-support) | Makes Samsung Weather usable on non-One UI ROMs. |  |

</details>

<details>
<summary><img src="docs/icons/samsung-wonderland.png" width="20" height="20" align="top"> Wonderland&nbsp;&nbsp;-&gt;&nbsp;&nbsp;<img src="docs/icons/samsung-wonderland.png" width="20" height="20" align="top"> Wonderland&nbsp;&nbsp;•&nbsp;&nbsp;2 patches</summary>
<br>

**Supported version(s):** 1.6.22

| Patch | Description | Options |
|----------|----------------|-----------|
| [Change package name](#change-package-name) | Installs next to Samsung's own Wonderland on Galaxy phones. | • Package name |
| [Enable non-One UI ROM support](#enable-non-one-ui-rom-support) | Runs Wonderland on non-One UI ROMs. |  |

</details>

</blockquote>
</details>

<details>
<summary>📱 Xiaomi Apps&nbsp;&nbsp;•&nbsp;&nbsp;9 apps&nbsp;&nbsp;•&nbsp;&nbsp;11 patches</summary>
<br>
<blockquote>

<details>
<summary><img src="docs/icons/xiaomi-calendar.png" width="20" height="20" align="top"> Xiaomi Calendar&nbsp;&nbsp;-&gt;&nbsp;&nbsp;<img src="docs/icons/xiaomi-calendar.png" width="20" height="20" align="top"> Xiaomi Calendar&nbsp;&nbsp;•&nbsp;&nbsp;1 patch</summary>
<br>

**Supported version(s):** 18.0.2.0

| Patch | Description | Options |
|----------|----------------|-----------|
| [Enable non-HyperOS ROM support](#enable-non-hyperos-rom-support) | Makes Xiaomi Calendar usable on non-Xiaomi ROMs. |  |

</details>

<details>
<summary><img src="docs/icons/xiaomi-compass.png" width="20" height="20" align="top"> Xiaomi Compass&nbsp;&nbsp;-&gt;&nbsp;&nbsp;<img src="docs/icons/xiaomi-compass.png" width="20" height="20" align="top"> Xiaomi Compass&nbsp;&nbsp;•&nbsp;&nbsp;1 patch</summary>
<br>

**Supported version(s):** 17.1.4.1

| Patch | Description | Options |
|----------|----------------|-----------|
| [Enable non-HyperOS ROM support](#enable-non-hyperos-rom-support) | Makes Xiaomi Compass usable on non-Xiaomi ROMs. |  |

</details>

<details>
<summary><img src="docs/icons/xiaomi-gallery.png" width="20" height="20" align="top"> Xiaomi Gallery&nbsp;&nbsp;-&gt;&nbsp;&nbsp;<img src="docs/icons/xiaomi-gallery.png" width="20" height="20" align="top"> Xiaomi Gallery&nbsp;&nbsp;•&nbsp;&nbsp;1 patch</summary>
<br>

**Supported version(s):** 4.3.1.15-global

| Patch | Description | Options |
|----------|----------------|-----------|
| [Enable non-HyperOS ROM support](#enable-non-hyperos-rom-support) | Makes Xiaomi Gallery installable and usable on non-Xiaomi ROMs. |  |

</details>

<details>
<summary><img src="docs/icons/xiaomi-gallery-editor.png" width="20" height="20" align="top"> Xiaomi Gallery Editor&nbsp;&nbsp;-&gt;&nbsp;&nbsp;<img src="docs/icons/xiaomi-gallery-editor.png" width="20" height="20" align="top"> Xiaomi Gallery Editor&nbsp;&nbsp;•&nbsp;&nbsp;1 patch</summary>
<br>

**Supported version(s):** 2.10.40.4.8-global

| Patch | Description | Options |
|----------|----------------|-----------|
| [Enable non-HyperOS ROM support](#enable-non-hyperos-rom-support) | Makes Xiaomi Gallery Editor installable and usable on non-Xiaomi ROMs. |  |

</details>

<details>
<summary><img src="docs/icons/xiaomi-notes.png" width="20" height="20" align="top"> Xiaomi Notes&nbsp;&nbsp;-&gt;&nbsp;&nbsp;<img src="docs/icons/xiaomi-notes.png" width="20" height="20" align="top"> Xiaomi Notes&nbsp;&nbsp;•&nbsp;&nbsp;3 patches</summary>
<br>

**Supported version(s):** 3.2.7.9

| Patch | Description | Options |
|----------|----------------|-----------|
| [Enable non-HyperOS ROM support](#enable-non-hyperos-rom-support) | Makes Xiaomi Notes installable and usable on non-Xiaomi ROMs. |  |
| [Import MIUI backup](#import-miui-backup) | Adds Import MIUI backup to Settings, for notes from a Xiaomi phone's local backup. |  |
| [Import from Xiaomi Cloud](#import-from-xiaomi-cloud) | Copies your notes from Xiaomi Cloud (i.mi.com) into the app. |  |

</details>

<details>
<summary><img src="docs/icons/xiaomi-recorder.png" width="20" height="20" align="top"> Xiaomi Recorder&nbsp;&nbsp;-&gt;&nbsp;&nbsp;<img src="docs/icons/xiaomi-recorder.png" width="20" height="20" align="top"> Xiaomi Recorder&nbsp;&nbsp;•&nbsp;&nbsp;1 patch</summary>
<br>

**Supported version(s):** 7.7.9

| Patch | Description | Options |
|----------|----------------|-----------|
| [Enable non-HyperOS ROM support](#enable-non-hyperos-rom-support) | Makes Xiaomi Recorder installable and usable on non-Xiaomi ROMs. |  |

</details>

<details>
<summary><img src="docs/icons/xiaomi-scanner.png" width="20" height="20" align="top"> Xiaomi Scanner&nbsp;&nbsp;-&gt;&nbsp;&nbsp;<img src="docs/icons/xiaomi-scanner.png" width="20" height="20" align="top"> Xiaomi Scanner&nbsp;&nbsp;•&nbsp;&nbsp;1 patch</summary>
<br>

**Supported version(s):** 15.9.78

| Patch | Description | Options |
|----------|----------------|-----------|
| [Enable non-HyperOS ROM support](#enable-non-hyperos-rom-support) | Makes Xiaomi Scanner usable on non-Xiaomi ROMs. |  |

</details>

<details>
<summary><img src="docs/icons/xiaomi-screen-recorder.png" width="20" height="20" align="top"> Xiaomi Screen Recorder&nbsp;&nbsp;-&gt;&nbsp;&nbsp;<img src="docs/icons/xiaomi-screen-recorder.png" width="20" height="20" align="top"> Xiaomi Screen Recorder&nbsp;&nbsp;•&nbsp;&nbsp;1 patch</summary>
<br>

**Supported version(s):** 4.16.2.9.1

| Patch | Description | Options |
|----------|----------------|-----------|
| [Enable non-HyperOS ROM support](#enable-non-hyperos-rom-support) | Makes Xiaomi Screen Recorder installable and usable on non-Xiaomi ROMs. |  |

</details>

<details>
<summary><img src="docs/icons/xiaomi-weather.png" width="20" height="20" align="top"> Xiaomi Weather&nbsp;&nbsp;-&gt;&nbsp;&nbsp;<img src="docs/icons/xiaomi-weather.png" width="20" height="20" align="top"> Xiaomi Weather&nbsp;&nbsp;•&nbsp;&nbsp;1 patch</summary>
<br>

**Supported version(s):** G-17.0.3.26

| Patch | Description | Options |
|----------|----------------|-----------|
| [Enable non-HyperOS ROM support](#enable-non-hyperos-rom-support) | Makes Xiaomi Weather usable on non-Xiaomi ROMs. |  |

</details>

</blockquote>
</details>

<details>
<summary>📱 Nothing Apps&nbsp;&nbsp;•&nbsp;&nbsp;3 apps&nbsp;&nbsp;•&nbsp;&nbsp;3 patches</summary>
<br>
<blockquote>

<details>
<summary><img src="docs/icons/nothing-gallery.png" width="20" height="20" align="top"> Nothing Gallery&nbsp;&nbsp;-&gt;&nbsp;&nbsp;<img src="docs/icons/nothing-gallery.png" width="20" height="20" align="top"> Nothing Gallery&nbsp;&nbsp;•&nbsp;&nbsp;1 patch</summary>
<br>

**Supported version(s):** 3.1.4.1030 — needs Android 14 or newer, 3.1.3.1019 — needs Android 14 or newer

| Patch | Description | Options |
|----------|----------------|-----------|
| [Enable non-Nothing OS ROM support](#enable-non-nothing-os-rom-support) | Makes Nothing Gallery usable on non-Nothing OS ROMs. |  |

</details>

<details>
<summary><img src="docs/icons/nothing-recorder.png" width="20" height="20" align="top"> Nothing Recorder&nbsp;&nbsp;-&gt;&nbsp;&nbsp;<img src="docs/icons/nothing-recorder.png" width="20" height="20" align="top"> Nothing Recorder&nbsp;&nbsp;•&nbsp;&nbsp;1 patch</summary>
<br>

**Supported version(s):** 4.0.0 — needs Android 14 or newer

| Patch | Description | Options |
|----------|----------------|-----------|
| [Enable non-Nothing OS ROM support](#enable-non-nothing-os-rom-support) | Makes Nothing Recorder installable and usable on non-Nothing OS ROMs. |  |

</details>

<details>
<summary><img src="docs/icons/nothing-screenshot.png" width="20" height="20" align="top"> Nothing Screenshot&nbsp;&nbsp;-&gt;&nbsp;&nbsp;<img src="docs/icons/nothing-screenshot.png" width="20" height="20" align="top"> Nothing Screenshot&nbsp;&nbsp;•&nbsp;&nbsp;1 patch</summary>
<br>

**Supported version(s):** 14.0.0 — needs Android 14 or newer

| Patch | Description | Options |
|----------|----------------|-----------|
| [Enable non-Nothing OS ROM support](#enable-non-nothing-os-rom-support) | Opens Nothing Screenshot's editor on any image on non-Nothing OS ROMs. |  |

</details>

</blockquote>
</details>

<details>
<summary>📱 Honor Apps&nbsp;&nbsp;•&nbsp;&nbsp;10 apps&nbsp;&nbsp;•&nbsp;&nbsp;10 patches</summary>
<br>
<blockquote>

<details>
<summary><img src="docs/icons/honor-calculator.png" width="20" height="20" align="top"> Honor Calculator&nbsp;&nbsp;-&gt;&nbsp;&nbsp;<img src="docs/icons/honor-calculator.png" width="20" height="20" align="top"> Honor Calculator&nbsp;&nbsp;•&nbsp;&nbsp;1 patch</summary>
<br>

**Supported version(s):** 12.0.1.217

| Patch | Description | Options |
|----------|----------------|-----------|
| [Enable non-MagicOS ROM support](#enable-non-magicos-rom-support) | Makes Honor Calculator usable on non-Honor ROMs. |  |

</details>

<details>
<summary><img src="docs/icons/honor-calendar.png" width="20" height="20" align="top"> Honor Calendar&nbsp;&nbsp;-&gt;&nbsp;&nbsp;<img src="docs/icons/honor-calendar.png" width="20" height="20" align="top"> Honor Calendar&nbsp;&nbsp;•&nbsp;&nbsp;1 patch</summary>
<br>

**Supported version(s):** 13.3.0.345

| Patch | Description | Options |
|----------|----------------|-----------|
| [Enable non-MagicOS ROM support](#enable-non-magicos-rom-support) | Makes Honor Calendar usable on non-Honor ROMs. |  |

</details>

<details>
<summary><img src="docs/icons/honor-clock.png" width="20" height="20" align="top"> Honor Clock&nbsp;&nbsp;-&gt;&nbsp;&nbsp;<img src="docs/icons/honor-clock.png" width="20" height="20" align="top"> Honor Clock&nbsp;&nbsp;•&nbsp;&nbsp;1 patch</summary>
<br>

**Supported version(s):** 12.0.1.196

| Patch | Description | Options |
|----------|----------------|-----------|
| [Enable non-MagicOS ROM support](#enable-non-magicos-rom-support) | Makes Honor Clock usable on non-Honor ROMs. |  |

</details>

<details>
<summary><img src="docs/icons/honor-compass.png" width="20" height="20" align="top"> Honor Compass&nbsp;&nbsp;-&gt;&nbsp;&nbsp;<img src="docs/icons/honor-compass.png" width="20" height="20" align="top"> Honor Compass&nbsp;&nbsp;•&nbsp;&nbsp;1 patch</summary>
<br>

**Supported version(s):** 14.0.1.174

| Patch | Description | Options |
|----------|----------------|-----------|
| [Enable non-MagicOS ROM support](#enable-non-magicos-rom-support) | Makes Honor Compass usable on non-Honor ROMs. |  |

</details>

<details>
<summary><img src="docs/icons/honor-files.png" width="20" height="20" align="top"> Honor Files&nbsp;&nbsp;-&gt;&nbsp;&nbsp;<img src="docs/icons/honor-files.png" width="20" height="20" align="top"> Honor Files&nbsp;&nbsp;•&nbsp;&nbsp;1 patch</summary>
<br>

**Supported version(s):** 10.0.0.641

| Patch | Description | Options |
|----------|----------------|-----------|
| [Enable non-MagicOS ROM support](#enable-non-magicos-rom-support) | Makes Honor Files usable on non-Honor ROMs. |  |

</details>

<details>
<summary><img src="docs/icons/honor-notes.png" width="20" height="20" align="top"> Honor Notes&nbsp;&nbsp;-&gt;&nbsp;&nbsp;<img src="docs/icons/honor-notes.png" width="20" height="20" align="top"> Honor Notes&nbsp;&nbsp;•&nbsp;&nbsp;1 patch</summary>
<br>

**Supported version(s):** 18.0.4.817

| Patch | Description | Options |
|----------|----------------|-----------|
| [Enable non-MagicOS ROM support](#enable-non-magicos-rom-support) | Makes Honor Notes usable on non-Honor ROMs. |  |

</details>

<details>
<summary><img src="docs/icons/honor-recorder.png" width="20" height="20" align="top"> Honor Recorder&nbsp;&nbsp;-&gt;&nbsp;&nbsp;<img src="docs/icons/honor-recorder.png" width="20" height="20" align="top"> Honor Recorder&nbsp;&nbsp;•&nbsp;&nbsp;1 patch</summary>
<br>

**Supported version(s):** 14.0.1.197

| Patch | Description | Options |
|----------|----------------|-----------|
| [Enable non-MagicOS ROM support](#enable-non-magicos-rom-support) | Makes Honor Recorder usable on non-Honor ROMs. |  |

</details>

<details>
<summary><img src="docs/icons/honor-screen-recorder.png" width="20" height="20" align="top"> Honor Screen recording&nbsp;&nbsp;-&gt;&nbsp;&nbsp;<img src="docs/icons/honor-screen-recorder.png" width="20" height="20" align="top"> Honor Screen recording&nbsp;&nbsp;•&nbsp;&nbsp;1 patch</summary>
<br>

**Supported version(s):** 14.0.1.181

| Patch | Description | Options |
|----------|----------------|-----------|
| [Enable non-MagicOS ROM support](#enable-non-magicos-rom-support) | Makes Honor Screen recording usable on non-Honor ROMs. |  |

</details>

<details>
<summary><img src="docs/icons/honor-video-player.png" width="20" height="20" align="top"> Honor Video Player&nbsp;&nbsp;-&gt;&nbsp;&nbsp;<img src="docs/icons/honor-video-player.png" width="20" height="20" align="top"> Honor Video Player&nbsp;&nbsp;•&nbsp;&nbsp;1 patch</summary>
<br>

**Supported version(s):** 8.0.0.032

| Patch | Description | Options |
|----------|----------------|-----------|
| [Enable non-MagicOS ROM support](#enable-non-magicos-rom-support) | Makes Honor Video Player installable and usable on non-Honor ROMs. |  |

</details>

<details>
<summary><img src="docs/icons/honor-weather.png" width="20" height="20" align="top"> Honor Weather&nbsp;&nbsp;-&gt;&nbsp;&nbsp;<img src="docs/icons/honor-weather.png" width="20" height="20" align="top"> Honor Weather&nbsp;&nbsp;•&nbsp;&nbsp;1 patch</summary>
<br>

**Supported version(s):** 18.1.2.311

| Patch | Description | Options |
|----------|----------------|-----------|
| [Enable non-MagicOS ROM support](#enable-non-magicos-rom-support) | Runs Honor Weather on non-Honor phones with forecasts from Open-Meteo. |  |

</details>

</blockquote>
</details>

<details>
<summary>📱 RedMagic Apps&nbsp;&nbsp;•&nbsp;&nbsp;1 app&nbsp;&nbsp;•&nbsp;&nbsp;1 patch</summary>
<br>
<blockquote>

<details>
<summary><img src="docs/icons/redmagic-game-space.png" width="20" height="20" align="top"> RedMagic Game Space&nbsp;&nbsp;-&gt;&nbsp;&nbsp;<img src="docs/icons/redmagic-game-space.png" width="20" height="20" align="top"> RedMagic Game Space&nbsp;&nbsp;•&nbsp;&nbsp;1 patch</summary>
<br>

**Supported version(s):** 15.0.000.001.2512060958

| Patch | Description | Options |
|----------|----------------|-----------|
| [Enable non-RedMagic ROM support](#enable-non-redmagic-rom-support) | Makes RedMagic Game Space usable on non-RedMagic ROMs. |  |

</details>

</blockquote>
</details>

<details>
<summary>📱 LG Apps&nbsp;&nbsp;•&nbsp;&nbsp;3 apps&nbsp;&nbsp;•&nbsp;&nbsp;3 patches</summary>
<br>
<blockquote>

<details>
<summary><img src="docs/icons/lg-gallery.png" width="20" height="20" align="top"> LG Gallery&nbsp;&nbsp;-&gt;&nbsp;&nbsp;<img src="docs/icons/lg-gallery.png" width="20" height="20" align="top"> LG Gallery&nbsp;&nbsp;•&nbsp;&nbsp;1 patch</summary>
<br>

**Supported version(s):** 9.60.32 — needs Android 11 or newer

| Patch | Description | Options |
|----------|----------------|-----------|
| [Enable non-LG ROM support](#enable-non-lg-rom-support) | Makes LG Gallery installable and usable on non-LG ROMs. |  |

</details>

<details>
<summary><img src="docs/icons/lg-health.png" width="20" height="20" align="top"> LG Health&nbsp;&nbsp;-&gt;&nbsp;&nbsp;<img src="docs/icons/lg-health.png" width="20" height="20" align="top"> LG Health&nbsp;&nbsp;•&nbsp;&nbsp;1 patch</summary>
<br>

**Supported version(s):** 5.60.16

| Patch | Description | Options |
|----------|----------------|-----------|
| [Remove telemetry](#remove-telemetry) | Stops the Facebook SDK and Firebase Analytics from contacting their servers. |  |

</details>

<details>
<summary><img src="docs/icons/lg-quickmemo.png" width="20" height="20" align="top"> LG QuickMemo+&nbsp;&nbsp;-&gt;&nbsp;&nbsp;<img src="docs/icons/lg-quickmemo.png" width="20" height="20" align="top"> LG QuickMemo+&nbsp;&nbsp;•&nbsp;&nbsp;1 patch</summary>
<br>

**Supported version(s):** 10.0.30

| Patch | Description | Options |
|----------|----------------|-----------|
| [Enable non-LG ROM support](#enable-non-lg-rom-support) | Makes LG QuickMemo+ installable and usable on non-LG ROMs. |  |

</details>

</blockquote>
</details>

<details>
<summary>📱 ColorOS Apps&nbsp;&nbsp;•&nbsp;&nbsp;12 apps&nbsp;&nbsp;•&nbsp;&nbsp;26 patches</summary>
<br>
<blockquote>

<details>
<summary><img src="docs/icons/coloros-calculator.png" width="20" height="20" align="top"> OnePlus Calculator&nbsp;&nbsp;-&gt;&nbsp;&nbsp;<img src="docs/icons/coloros-calculator.png" width="20" height="20" align="top"> OnePlus Calculator&nbsp;&nbsp;•&nbsp;&nbsp;2 patches</summary>
<br>

**Supported version(s):** 17.0.0

| Patch | Description | Options |
|----------|----------------|-----------|
| [Enable non-ColorOS ROM support](#enable-non-coloros-rom-support) | Makes OnePlus Calculator installable and usable on non-ColorOS ROMs. |  |
| [Remove telemetry](#remove-telemetry) | Stops usage statistics to OPPO's statistics service on OPPO, OnePlus and realme phones. |  |

</details>

<details>
<summary><img src="docs/icons/coloros-camera.png" width="20" height="20" align="top"> OnePlus Camera&nbsp;&nbsp;-&gt;&nbsp;&nbsp;<img src="docs/icons/coloros-camera.png" width="20" height="20" align="top"> OnePlus Camera&nbsp;&nbsp;•&nbsp;&nbsp;3 patches</summary>
<br>

| Patch | Description | Options |
|----------|----------------|-----------|
| [No background running](#no-background-running) | Stops the camera's processing service once photos are saved. Root (mount) install only. |  |
| [Open photos in your gallery app](#open-photos-in-your-gallery-app) | Opens photos in your gallery app when OPPO's gallery is disabled or removed. Root (mount) install only. |  |
| [Remove telemetry](#remove-telemetry) | Stops usage statistics and automatic log reports to OPPO. Root (mount) install only. |  |

</details>

<details>
<summary><img src="docs/icons/coloros-clock.png" width="20" height="20" align="top"> OnePlus Clock&nbsp;&nbsp;-&gt;&nbsp;&nbsp;<img src="docs/icons/coloros-clock.png" width="20" height="20" align="top"> OnePlus Clock&nbsp;&nbsp;•&nbsp;&nbsp;2 patches</summary>
<br>

**Supported version(s):** 16.19.8

| Patch | Description | Options |
|----------|----------------|-----------|
| [Enable non-ColorOS ROM support](#enable-non-coloros-rom-support) | Makes OnePlus Clock installable and usable on non-ColorOS ROMs. |  |
| [Remove telemetry](#remove-telemetry) | Stops usage statistics to OPPO's statistics service on OPPO, OnePlus and realme phones. |  |

</details>

<details>
<summary><img src="docs/icons/coloros-compass.png" width="20" height="20" align="top"> OnePlus Compass&nbsp;&nbsp;-&gt;&nbsp;&nbsp;<img src="docs/icons/coloros-compass.png" width="20" height="20" align="top"> OnePlus Compass&nbsp;&nbsp;•&nbsp;&nbsp;2 patches</summary>
<br>

**Supported version(s):** 17.0.0

| Patch | Description | Options |
|----------|----------------|-----------|
| [Enable non-ColorOS ROM support](#enable-non-coloros-rom-support) | Makes OnePlus Compass installable and usable on non-ColorOS ROMs. |  |
| [Remove telemetry](#remove-telemetry) | Stops usage statistics to OPPO's statistics service on OPPO, OnePlus and realme phones. |  |

</details>

<details>
<summary><img src="docs/icons/coloros-contacts.png" width="20" height="20" align="top"> OnePlus Contacts&nbsp;&nbsp;-&gt;&nbsp;&nbsp;<img src="docs/icons/coloros-contacts.png" width="20" height="20" align="top"> OnePlus Contacts&nbsp;&nbsp;•&nbsp;&nbsp;3 patches</summary>
<br>

**Supported version(s):** 16.80.15 — needs Android 15 or newer

| Patch | Description | Options |
|----------|----------------|-----------|
| [Change package name](#change-package-name) | Installs next to the phone's own Contacts app under its own package name. | • Package name |
| [Enable non-ColorOS ROM support](#enable-non-coloros-rom-support) | Runs OnePlus Contacts on non-ColorOS ROMs; your default phone app still handles calls. |  |
| [Remove telemetry](#remove-telemetry) | Stops usage statistics to OPPO's statistics service on OPPO, OnePlus and realme phones. |  |

</details>

<details>
<summary><img src="docs/icons/coloros-documents.png" width="20" height="20" align="top"> OnePlus Documents&nbsp;&nbsp;-&gt;&nbsp;&nbsp;<img src="docs/icons/coloros-documents.png" width="20" height="20" align="top"> OnePlus Documents&nbsp;&nbsp;•&nbsp;&nbsp;2 patches</summary>
<br>

**Supported version(s):** 17.1.26 — needs Android 15 or newer

| Patch | Description | Options |
|----------|----------------|-----------|
| [Enable non-ColorOS ROM support](#enable-non-coloros-rom-support) | Makes OnePlus Documents installable and usable on non-ColorOS ROMs. |  |
| [Remove telemetry](#remove-telemetry) | Stops usage statistics to OPPO's statistics service on OPPO, OnePlus and realme phones. |  |

</details>

<details>
<summary><img src="docs/icons/coloros-myfiles.png" width="20" height="20" align="top"> OnePlus My Files&nbsp;&nbsp;-&gt;&nbsp;&nbsp;<img src="docs/icons/coloros-myfiles.png" width="20" height="20" align="top"> OnePlus My Files&nbsp;&nbsp;•&nbsp;&nbsp;2 patches</summary>
<br>

**Supported version(s):** 16.12.4

| Patch | Description | Options |
|----------|----------------|-----------|
| [Enable non-ColorOS ROM support](#enable-non-coloros-rom-support) | Makes OnePlus My Files installable and usable on non-ColorOS ROMs. |  |
| [Remove telemetry](#remove-telemetry) | Stops usage statistics to OPPO's statistics service on OPPO, OnePlus and realme phones. |  |

</details>

<details>
<summary><img src="docs/icons/coloros-notes.png" width="20" height="20" align="top"> OnePlus Notes&nbsp;&nbsp;-&gt;&nbsp;&nbsp;<img src="docs/icons/coloros-notes.png" width="20" height="20" align="top"> OnePlus Notes&nbsp;&nbsp;•&nbsp;&nbsp;2 patches</summary>
<br>

**Supported version(s):** 16.6.14

| Patch | Description | Options |
|----------|----------------|-----------|
| [Enable non-ColorOS ROM support](#enable-non-coloros-rom-support) | Makes OnePlus Notes installable and usable on non-ColorOS ROMs. |  |
| [Remove telemetry](#remove-telemetry) | Stops usage statistics to OPPO's statistics service on OPPO, OnePlus and realme phones. |  |

</details>

<details>
<summary><img src="docs/icons/coloros-gallery.png" width="20" height="20" align="top"> OnePlus Photos&nbsp;&nbsp;-&gt;&nbsp;&nbsp;<img src="docs/icons/coloros-gallery.png" width="20" height="20" align="top"> OnePlus Photos&nbsp;&nbsp;•&nbsp;&nbsp;2 patches</summary>
<br>

**Supported version(s):** 16.45.2 — needs Android 13 or newer, 15.33.40 — needs Android 11 or newer

| Patch | Description | Options |
|----------|----------------|-----------|
| [Enable non-ColorOS ROM support](#enable-non-coloros-rom-support) | Makes OnePlus Photos installable and usable on non-ColorOS ROMs. |  |
| [Remove telemetry](#remove-telemetry) | Stops usage statistics to OPPO's statistics service on OPPO, OnePlus and realme phones. |  |

</details>

<details>
<summary><img src="docs/icons/coloros-recorder.png" width="20" height="20" align="top"> OnePlus Recorder&nbsp;&nbsp;-&gt;&nbsp;&nbsp;<img src="docs/icons/coloros-recorder.png" width="20" height="20" align="top"> OnePlus Recorder&nbsp;&nbsp;•&nbsp;&nbsp;2 patches</summary>
<br>

**Supported version(s):** 16.17.6

| Patch | Description | Options |
|----------|----------------|-----------|
| [Enable non-ColorOS ROM support](#enable-non-coloros-rom-support) | Makes OnePlus Recorder installable and usable on non-ColorOS ROMs. |  |
| [Remove telemetry](#remove-telemetry) | Stops usage statistics to OPPO's statistics service on OPPO, OnePlus and realme phones. |  |

</details>

<details>
<summary><img src="docs/icons/coloros-screenrecorder.png" width="20" height="20" align="top"> OnePlus Screen Recording&nbsp;&nbsp;-&gt;&nbsp;&nbsp;<img src="docs/icons/coloros-screenrecorder.png" width="20" height="20" align="top"> OnePlus Screen Recording&nbsp;&nbsp;•&nbsp;&nbsp;2 patches</summary>
<br>

**Supported version(s):** 16.5.12

| Patch | Description | Options |
|----------|----------------|-----------|
| [Enable non-ColorOS ROM support](#enable-non-coloros-rom-support) | Makes OnePlus Screen Recording installable and usable on non-ColorOS ROMs. |  |
| [Remove telemetry](#remove-telemetry) | Stops usage statistics to OPPO's statistics service on OPPO, OnePlus and realme phones. |  |

</details>

<details>
<summary><img src="docs/icons/coloros-weather.png" width="20" height="20" align="top"> OnePlus Weather&nbsp;&nbsp;-&gt;&nbsp;&nbsp;<img src="docs/icons/coloros-weather.png" width="20" height="20" align="top"> OnePlus Weather&nbsp;&nbsp;•&nbsp;&nbsp;2 patches</summary>
<br>

**Supported version(s):** 17.6.30

| Patch | Description | Options |
|----------|----------------|-----------|
| [Enable non-ColorOS ROM support](#enable-non-coloros-rom-support) | Makes OnePlus Weather installable and usable on non-ColorOS ROMs. |  |
| [Remove telemetry](#remove-telemetry) | Stops usage statistics to OPPO's statistics service on OPPO, OnePlus and realme phones. |  |

</details>

</blockquote>
</details>

<details>
<summary>📱 Sony Apps&nbsp;&nbsp;•&nbsp;&nbsp;3 apps&nbsp;&nbsp;•&nbsp;&nbsp;3 patches</summary>
<br>
<blockquote>

<details>
<summary><img src="docs/icons/sony-album.png" width="20" height="20" align="top"> Sony Album&nbsp;&nbsp;-&gt;&nbsp;&nbsp;<img src="docs/icons/sony-album.png" width="20" height="20" align="top"> Sony Album&nbsp;&nbsp;•&nbsp;&nbsp;1 patch</summary>
<br>

**Supported version(s):** 9.9.A.0.20

| Patch | Description | Options |
|----------|----------------|-----------|
| [Enable non-Xperia ROM support](#enable-non-xperia-rom-support) | Makes Sony Album usable on non-Xperia ROMs. |  |

</details>

<details>
<summary><img src="docs/icons/sony-music.png" width="20" height="20" align="top"> Sony Music&nbsp;&nbsp;-&gt;&nbsp;&nbsp;<img src="docs/icons/sony-music.png" width="20" height="20" align="top"> Sony Music&nbsp;&nbsp;•&nbsp;&nbsp;1 patch</summary>
<br>

**Supported version(s):** 9.4.16.A.1.17 — needs Android 11 or newer

| Patch | Description | Options |
|----------|----------------|-----------|
| [Enable non-Xperia ROM support](#enable-non-xperia-rom-support) | Makes Sony Music usable on non-Xperia ROMs. |  |

</details>

<details>
<summary><img src="docs/icons/xperia-keyboard.png" width="20" height="20" align="top"> Xperia Keyboard&nbsp;&nbsp;-&gt;&nbsp;&nbsp;<img src="docs/icons/xperia-keyboard.png" width="20" height="20" align="top"> Xperia Keyboard&nbsp;&nbsp;•&nbsp;&nbsp;1 patch</summary>
<br>

**Supported version(s):** 8.1.A.0.12 — needs Android 4.4 or newer

| Patch | Description | Options |
|----------|----------------|-----------|
| [Enable non-Xperia ROM support](#enable-non-xperia-rom-support) | Makes Xperia Keyboard usable on non-Xperia ROMs. |  |

</details>

</blockquote>
</details>

Can't find an APK in Morphe Manager? See [where to get each APK](docs/APK-SOURCES.md).

<!-- PATCHES_END -->

## Bauen und prüfen

Der [reproduzierbare Build](TESTING.md) verwendet öffentlich beziehbare Werkzeuge mit festen Prüfsummen. Die verbindliche Quelle ist [patches-bundle.json auf main](https://github.com/xNicolas99/morphe-patches/blob/main/patches-bundle.json). Sie verweist auf ein signiertes Paket mit fester Git-Revision. Für eine Veröffentlichung die [Signatur prüfen](tools/signing/README.md) und dieselbe JSON-Datei auch unter `honeyboard-preview` bereitstellen. Ein Code-Merge allein veröffentlicht kein Update.

## Lizenz

[GPLv3](LICENSE) mit [NOTICE](NOTICE). Der Fork ist ein eigenständiges Projekt. Markennamen bezeichnen die jeweiligen Apps und Plattformen. Die [deutschen und englischen Wortlisten](patches/src/main/resources/samsungkeyboard/words/NOTICE.txt) nutzen Mozilla Common Voice (CC0), igerman98 (GPLv3) und SCOWL mit den beiliegenden Lizenzhinweisen. Die Quelle verteilt weder Honeyboard-APKs noch Samsung-Sprachmodelle.
