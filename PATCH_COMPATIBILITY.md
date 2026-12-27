# Samsung Keyboard und SBoard im Morphe Manager

## Auswahl für HyperOS

Für den Vergleich mit der ersten Vorschau ausschließlich **Enable non-One UI ROM support**, **Disable telemetry**, **No GIF tracking** und **Local word completion** wählen. Das gilt bei freiem Paketnamen. Bei einem Signaturkonflikt die getrennte Variante unten verwenden. Alle weiteren Schalter einzeln ergänzen. Die vier neuen Optionen in dev.2 sind ab Werk aus.

Für den ersten Funktionstest eine unveränderte `com.samsung.android.honeyboard`-APK der Version **5.9.40.75** verwenden. Zuerst eine zweite funktionierende Tastatur als Rückfallmöglichkeit behalten. In Morphe die Vorauswahl prüfen und ein Profil wählen.

| Profil | Aktivieren | Zweck und Grenzen |
|---|---|---|
| Minimaler Vergleich | Nur `Enable non-One UI ROM support` | Isoliert die Anpassungen für Android ohne One UI. Nur mit freiem Originalpaket und freien Provider-Namen installierbar. |
| DE/EN im Alltag | `Enable non-One UI ROM support`, `Disable telemetry`, `No GIF tracking`, optional `No contacts access` | Samsung-Design und Originalnamen behalten. Für reguläre Modellversuche Internet zulassen, Hinweise und Download-Schaltflächen sichtbar lassen. |
| Neben einer vorhandenen Installation | Alltagsprofil plus `Change package name` und `Change app name` | Eigenes Paket `org.ungoogled.honeyboard` mit dem Namen „Private Keyboard“. Eigene Einstellungen, Modelle und Verlauf separat kontrollieren. |
| SBoard | Alltagsprofil plus `Build SBoard`, beide `Change …` ausschalten | Eigenes Paket `org.ungoogled.sboard`, Name „SBoard“, eigenes Symbol. Dieselbe Eingabe-App und dieselben Modellvoraussetzungen. |
| Lokale Vervollständigung | Zusätzlich `Local word completion`, bei Bedarf `Use bundled typing layouts` | Ergänzungen, Tippfehler und nächste Wörter in der Zusatzleiste im Tastaturfenster. Die Autokorrektur nach Leerzeichen ist separat wählbar. |
| Layout ohne Modell | Ein Profil oben plus `Use bundled typing layouts` | DE/EN bei fehlendem Modell zum Tippen anbieten. Die Auswahl kann den Downloadknopf ersetzen. |
| Direkten Internetzugriff sperren | Zusätzlich `Remove internet permission` | Für den Offline-Gegentest oder bewusst lokalen Betrieb. Neue Netzwerkdownloads in der Tastatur fallen aus. Andere Apps und Dienste behalten ihre eigenen Rechte. |

Nicht ausdrücklich genannte Extras für den ersten Test ausschalten. `Stop remote updates` separat vergleichen. Für personalisiertes Lernen `Always incognito` ausgeschaltet lassen. Für einen privaten Gegenversuch einschalten und mit erfundenen Testwörtern arbeiten. Keine dieser Kombinationen belegt, dass Samsung ein Modell liefert oder Honeyboard es lädt.

## Zusätzliche Einstellungen bei 594075400

Die Original-APK 5.9.40.75, Build 594075400, setzt Android 13 (API 33) voraus. Für diese Version enthält die Quelle jetzt den Mindestwert. Andere Builds brauchen jeweils einen eigenen Test.

| Patch | Einstellung | Standard | Wirkung |
|---|---|---|---|
| Import Samsung language packs | Language pack ZIP | Leer | Pflichtfeld nur bei aktivem Import. Eigene Honeyboard-Sprachen.zip oder bisherige deutsche ZIP auswählen. |
| Local word completion | Prefer Samsung suggestion bar | Aus | Bindet die lokale Zeile im leeren Samsung-Container ein. Bleibt nach dem Wechsel zur Zusatzleiste bis zum Ende der Eingabesitzung dort. |
| On-device keyboard microphone | Use Samsung navigation microphone | Aus | Lenkt die beiden nachgewiesenen Startpfade der Samsung-Navigationsleiste zum lokalen Sprachdialog. Der Stopp einer laufenden Samsung-Sitzung bleibt erhalten. |

Beide Optionen lassen sich unabhängig schalten. Der separate Schalter „Voice input without navigation bar button“ stellt keinen Erkennungsdienst bereit. Der [Praxistest](TESTING.md) für die Anzeige unter HyperOS steht aus.

## Welche Einträge gehören zusammen?

[SamsungKeyboardConstants.kt](patches/src/main/kotlin/org/ungoogled/patches/samsungkeyboard/SamsungKeyboardConstants.kt) deklariert **ein** Eingabepaket, Dateityp APK, für 5.9.40.75, 5.9.40.48, 5.9.40.12, 5.9.40.11, 5.9.40.6, 5.9.30.97, 5.9.30.95 und 5.9.30.90. Das sind die Zielversionen für die 37 allgemeinen Tastaturpatches. Die Kotlin-Fingerprints müssen zur jeweiligen APK passen. Der Erweiterungs-Build setzt mindestens API 33 voraus. Android 16/17 und ARM64 bleiben auf dem Gerät zu prüfen.

Ab dev.29 geben **Galaxy emoji style**, **Import Samsung language packs**, **Honeyboard Manager** und **Kosmic Shimmer** im Katalog ausschließlich **5.9.40.75 mit `versionCode` 594075400** an. Build 594075300 trägt denselben Versionsnamen und ist für diese vier Patches ungeeignet. Vor dem Patchen die Buildnummer der ausgewählten Original-APK prüfen, auch wenn Morphe die Patches anbietet. Die Prüfungen beim Patchen bleiben aktiv. Eine bestimmte APK-Signatur ist im Katalog nicht vorgegeben.

Im Ausgangskatalog `30489798` (v2.10.4) haben alle **29** Tastaturpatches unterschiedliche Namen und denselben Kompatibilitätsblock. 11 sind ohne Kategorie und 18 unter `SBoard` gruppiert. [Der README-Generator](.github/scripts/generate_patches_readme.py) erzeugt dafür über `APP_BUILDS` bewusst zwei Abschnitte. Die ersten beiden Vorschauen ergänzen zusammen sieben optionale Patches. Dev.3 ergänzt zwei Einstellungen innerhalb dieser Patches. Dev.4 ergänzt die optionale Emoji-Auswahl. Dev.7 ergänzt den optionalen Modellimport. Dev.14 ergänzt die optionale Emoji-Schrift. Dev.15 ergänzt den optionalen Honeyboard Manager. Dev.16 ergänzt Kosmic Shimmer. Damit gibt es 41 Einträge für dasselbe Paket, davon 22 ohne Kategorie und 19 unter SBoard. Neun sind vorausgewählt. `SBoard` ist eine Kategorie. Nur `Build SBoard` baut die eigene App. Die übrigen Einträge der Kategorie sind auch ohne diesen Patch wählbar.

[Morphe Manager, HomeApps.kt Z. 66–75](https://github.com/MorpheApp/morphe-manager/blob/f24edb246f74662b94d78901564cf1b20c24d3ca/app/src/main/java/app/morphe/manager/ui/viewmodel/HomeApps.kt#L66-L75) beschreibt ausdrücklich die Anzeige eines Pakets in mehreren Quellgruppen. Für mehrere gleichnamige Einträge im Manager zuerst Quelle, Bundle-Version und Eingabepaket vergleichen. Upstream und Fork können beide dieselbe APK anbieten. Die Ansicht mit nur einer aktivierten Quelle und einmal importiertem Bundle erneut prüfen. In der Android-Tastaturliste können dagegen mehrere installierte Pakete dasselbe Label haben. Bei verbleibenden Dubletten Manager-Version, Ansicht und Quellenliste ohne personenbezogene Daten festhalten. Die Ursache der konkreten Anzeige lässt sich aus dem Patch-Repository allein nicht bestimmen.

## Abhängigkeiten

Alle nachfolgenden Tabellen beschreiben den Quellcode. „An“ und „Aus“ beziehen sich auf die **Voreinstellung im Fork**. Gespeicherte Manager-Auswahlen können abweichen. „Erweiterung“ bezeichnet das eingebettete `extensions/samsungkeyboard.mpe`. Ihre Einbindung allein aktiviert keine anderen auswählbaren Patches.

- [Enable non-One UI ROM support](patches/src/main/kotlin/org/ungoogled/patches/samsungkeyboard/misc/EnableNonOneUiPatch.kt) bindet `manifestPatch`, `sprDrawablesPatch`, `oneUiMembersPatch`, `systemAccessPatch`, `android13Patch`, `languageDownloadsPatch` und `swipeSettingsPatch` ein. `oneUiMembersPatch` benötigt selbst `systemAccessPatch`. Das umfasst Manifest und Ressourcen, Samsung-API-Ersatz, Fenster, Zwischenablage, privilegierte Aufrufe, ältere Java-APIs, Downloadfehler und Wischsteuerung. Diese Basis wird auf HyperOS auch mit neuem Paket oder SBoard benötigt.
- [Change package name](patches/src/main/kotlin/org/ungoogled/patches/samsungkeyboard/misc/ChangePackageNamePatch.kt) und [Build SBoard](patches/src/main/kotlin/org/ungoogled/patches/samsungkeyboard/sboard/BuildSBoardPatch.kt) benötigen jeweils `systemAccessPatch`, `android13Patch` und einen eigenen Ressourcenpatch. Beide verschieben eigene Provider, Berechtigungen und zugehörige Zeichenketten. Klassen bleiben im Samsung-Namensraum. Der Kompatibilitätspatch muss separat gewählt werden.
- [Frosted glass](patches/src/main/kotlin/org/ungoogled/patches/samsungkeyboard/sboard/FrostedGlassPatch.kt) benötigt `glassWindowThemePatch`. [On-device dictation for selected text](patches/src/main/kotlin/org/ungoogled/patches/samsungkeyboard/sboard/VoiceDictationPatch.kt) benötigt einen Manifestpatch. Beide binden die Erweiterung ein.
- [Morphe Patcher 2.0.0](https://github.com/MorpheApp/morphe-patcher/blob/8c7ff9f29d4cf6395fcbe42a4ceddd034d71fecf/src/main/kotlin/app/morphe/patcher/Patcher.kt#L88-L148) führt Abhängigkeiten zuerst aus und verwendet das Ergebnis bei wiederholter Anforderung. Die gewählten Patches folgen der Namenssortierung. [SBoardSelection](patches/src/main/kotlin/org/ungoogled/patches/samsungkeyboard/sboard/SBoardSelection.kt) lässt deshalb beide `Change …`-Patches bei gleichzeitigem `Build SBoard` aus. Bei umgekehrter Reihenfolge bricht es mit einer Fehlermeldung ab.

- [Lokale Eingabeoptionen](patches/src/main/kotlin/org/ungoogled/patches/samsungkeyboard/misc/LocalSuggestionsPatch.kt) verwenden eine gemeinsame IME-Anbindung. `Local autocorrect` und `Personal local dictionary` aktivieren auch `Local word completion`. Das Mikrofon und die Bildaktion können unabhängig von den Wortlisten genutzt werden. Das Mikrofon ergänzt den Manifestzugriff auf Aufnahme und Erkennungsdienst. Eine eigene Samsung-Nutzung der Android-Kandidatenansicht führt aus Sicherheitsgründen zum Abbruch dieser Zusatzpatches.

## Samsung Keyboard

| Patch | Standard | Wirkung und Kombinationen |
|---|---|---|
| Always incognito | Aus | Aktiviert den Inkognitotest auch in normalen Feldern. Persönliches Lernen kann entfallen. Allgemeine Vorschläge, Kontakte und Verlauf getrennt prüfen. |
| Always use GIPHY | An | Erweiterung. Setzt GIPHY bei bisherigem Tenor-Vorrang, etwa für Deutsch, an erste Stelle. Tenor kann weiterhin beteiligt sein. Die Suche benötigt Internet. |
| Change app name | An | Nur Manifest-Labels mit Verweis auf `app_name` ändern. Keine eigene App-ID. SBoard-Namen haben Vorrang. |
| Change package name | An | Eigenes Paket, siehe Abhängigkeiten. Daten werden bei einem Paketwechsel nicht automatisch übertragen. |
| Disable telemetry | An | Zielt auf Samsung Analytics, DiagMon, GSIM und je nach Build auf KI-Einwilligung und Suchtextsammlung. Kein direkter Eingriff in Modellanfragen erkennbar. Keine vollständige Netzwerksperre. |
| Kosmic Shimmer | Aus | Nur auf Build 594075400. Zehn Designs für Dunkel und Ganz dunkel. Ab dev.17 bleibt die Theme-Auswahl auch im Android-Dunkelmodus verfügbar. Ab dev.19 sind auch Motive, Begleiter, RGB, Bewegung und Akkuvergleich unter Theme → Tastendesign einstellbar. Beim Akkuvergleich zählen nur Phasenpaare mit tatsächlich gezeichnetem Effekt. Frühere Vergleiche ohne Effektprüfung bleiben getrennt. Pure black theme und Frosted glass abwählen. |
| Honeyboard Manager | Aus | Nur auf Build 594075400. Fügt ein Startsymbol für den privaten Import, die Auswahl und Sicherung von Sprachpaketen und Emoji-Schrift hinzu. Funktioniert ohne die beiden ZIP-Optionen. Bei unlesbarer Auswahl ersetzt „Sicherung wiederherstellen“ nach Prüfung und Bestätigung den gesamten Bestand. Im normalen Import bleiben weitere Pakete erhalten. |
| Galaxy emoji style | Aus | Nur auf Build 594075400. Liest die eigene `Honeyboard-Emojis.zip` für das Raster und die Vorschau. Die Sprach-ZIP bleibt separat. Funktioniert auch ohne **Emoji 17 picker**. |
| Emoji 17 picker | Aus | Aktiviert die in dieser APK vorhandenen Emoji-17-Tabellen in der Samsung-Auswahl. Benötigt eine passende Systemschrift. Bei unklarer Zuordnung bleibt die Standardauswahl erhalten. Im Protokoll nach `Emoji 17 enabled` bzw. `Emoji 17 skipped` suchen. |
| Enable non-One UI ROM support | An | Basis für HyperOS. Die Erweiterung liefert u. a. Ersatz für Samsung-Dienste. Seriennummer und IMEI bleiben bei den abgefangenen Aufrufen leer. Ein serverseitiger Effekt ist offen. |
| Hide predictive text download prompt | Aus | Erweiterung. Kann das Lesen der Warteliste `NEED_TO_DOWNLOAD_SELECTED_LANGUAGES` verändern. Für die Diagnose ausgeschaltet lassen. Im Ausgangskatalog aktiv. |
| Import Samsung language packs | Aus | Nur 594075400. Benötigt die private ZIP aus dem [Werksdatenexport](tools/galaxy-export/README.md) oder [Sprachpakete 2.5](tools/galaxy-transfer/README.md). Wirkt ausschließlich auf die Modellsuche. Kein Modell mitgeliefert. |
| Local word completion | Aus | Erweiterung und Ressourcenpatch `localWords` mit zwei Wortlisten, Lizenztexten und einem Kontextmodell. Zeigt DE/EN ab dem ersten Buchstaben und hält die Zeilenhöhe auch ohne Treffer. Berücksichtigt Tippfehler und die letzten beiden Wörter. Vom Samsung-Download unabhängig. Verweigert den Patch bei erkennbarer eigener Android-Kandidatenansicht. Bei fehlender Callback-Unterstützung deaktivieren. |
| Local autocorrect | Aus | Ab Android 14 nach einem einzelnen neuen Leerzeichen am Feldende. Bei eindeutigem Treffer mit bekannter Cursorposition. Über ↶ rückgängig machen. |
| Personal local dictionary | Aus | Unbekanntes Wort mit + speichern, mit − wieder entfernen. Bis zu 256 private Wörter. `Always incognito` ist damit nicht kombinierbar. |
| On-device keyboard microphone | Aus | Mikrofon direkt in der Zusatzleiste, DE/EN lokal mit Vorschau und Bestätigung. Erfordert den Android-Offline-Dienst und Mikrofonfreigabe. |
| Paste clipboard images | Aus | Temporäre Aktion „Einfügen“ für sensiblen Klartext in Text-, Telefon- und Zahlenfeldern, auch bei Passwörtern. Die Einschränkungen für die Bildfunktionen bleiben bestehen. Bilder im Samsung-Verlauf und Vorschau am mittigen Zwischenablageknopf. Neue Screenshots bei Fotozugriff oder freigegebenem Ordner. Nach Abschalten der automatischen Erkennung im Ordnermodus den Ordner beim Wiedereinschalten erneut bestätigen. In einer Pause des Samsung-Verlaufs entstandene Bilder werden nicht nachgetragen. Der private Verlauf bleibt separat wählbar. |
| No GIF tracking | An | Zielt auf GIPHY-Pingbacks und Tenor-Registrierungsaufrufe. Suchen und Bildabrufe können weiter Netzwerkdaten senden. |
| Remove internet permission | Aus | Entfernt `android.permission.INTERNET`. Direkte Downloads, Online-GIFs und netzabhängige Übersetzung können so nicht funktionieren. Bereits vorhandene lokale Modelle separat prüfen. |
| Show GIFs in every region | Aus | Ändert den regionalen Samsung-Schalter. Anbieter, Erreichbarkeit und Plattformvoraussetzungen bleiben eigenständig. |
| Stop remote updates | An | Schaltet `ScpmReceiver.onReceive` für Samsung-Richtlinien ab. Auswirkungen auf Sperrlisten und Stickerregeln möglich. Kein direkter Aufruf des Sprachdownloaders im Patch. |
| Use bundled typing layouts | Aus | Optionaler Zugriff auf mitgelieferte Layouts. Der Ausgangsstand koppelte die Vorbelegung an die Non-One-UI-Anpassung. Für reguläre Downloads deaktivieren. |

## Kategorie SBoard

| Patch | Standard | Wirkung und Kombinationen |
|---|---|---|
| Bigger size range | Aus | Erweiterung. Höhenlimits für normale, schwebende und einhändige Tastatur auf 80 % des Minimums und 125 % des Maximums setzen. Mit Rotation und Gestenleiste testen. |
| Build SBoard | Aus | Ersetzt Paket, Namen und adaptive Icons. Hat Vorrang vor den normalen Namensoptionen. |
| Faster backspace | Aus | Erweiterung. Halbiert das Wiederholungsintervall mit einer Untergrenze von 10 ms. |
| Faster suggestion animations | Aus | Ändert nur die Animationsklasse der Vorschlagsleiste. Die Berechnung der Vorschläge bleibt unverändert. |
| Frosted glass | Aus | Halbtransparenter Hintergrund. Bei fehlender Fensterunschärfe stärkere Tönung. `Pure black theme` kann dadurch heller erscheinen. |
| Hide Bitmoji and mojitok | Aus | Erweiterung. Ergänzt die Ausschlussliste der Toolbar um beide Stickeranbieter. |
| Hide Galaxy AI | Aus | Verbirgt KI-Schaltflächen, Sticker- und Assistenzoptionen. Kein Nachweis einer Wechselwirkung mit der herkömmlichen Wortvorhersage. |
| Hide Samsung Pass | Aus | Entfernt den Pass-Button. Das Gerät benötigt weiterhin eine eigene kompatible Lösung für Zugangsdaten. |
| Hide Translate | Aus | Entfernt die eigenständigen Übersetzungsbuttons. Verfügbarkeit eines externen Übersetzungsdienstes ungeprüft. |
| Hide new badges | An | Setzt drei Arten von Hinweis-Punkten in Toolbar und Emoji-Tabs auf Größe null. Für visuelle Downloadtests abschalten. |
| Hide store links | Aus | Verbirgt Sticker-Shop und Kontaktzeile. Der Patch adressiert keine Sprachmodell-URL. |
| Hide tips | Aus | Unterdrückt Hilfeblasen, darunter Hinweise zu Auto-Ersetzen. |
| Key vibration length | Aus | Fügt einen Einstellregler für One UI hinzu. Auf HyperOS zunächst Android-Standardhaptik testen. |
| More toolbar buttons | Aus | Erweiterung. Standard 9, angebotene Werte 8/9/10. Erhöht Layoutlimits ab 7. Mit ausgeblendeten Buttons und kleinen Breiten testen. |
| No contacts access | Aus | Entfernt `READ_CONTACTS`. Kontaktvorschläge entfallen möglicherweise unabhängig von Wörterbuch und Sprache. |
| On-device dictation for selected text | Aus | Erweiterung. `PROCESS_TEXT` im Menü für bearbeitbaren markierten Text, `RECORD_AUDIO` und lokale Android-Spracherkennung für de-DE oder en-US. Eigenständiger Einstieg ohne Tastaturwechsel. |
| One-handed keyboard on every phone | An | Erweiterung. Ergänzt eine fehlende Samsung-Richtlinie. Bei verändertem Größenbereich die erreichbaren Tasten und das Rücksetzen testen. |
| Pure black theme | Aus | Setzt drei Hintergrundfarben der dunklen Themes auf Schwarz. System-Dark-Mode und erzwungene Farbanpassungen unter HyperOS getrennt testen. |
| Voice input without navigation bar button | Aus | Ändert die Navigationsleistenprüfung im vorhandenen Sprachdialog. Liefert keinen Erkennungsdienst. Vom lokalen Diktat unabhängig. |

## Funktionsgrenzen für den Vergleich

- **Sprache und Lernen.** Für DE und EN separat Layout, aktive Eingabesprache, Modellstatus, Vorschläge, Auto-Ersetzen und ein erfundenes Benutzerwort nach Neustart prüfen. Kontakte und Inkognitomodus einzeln variieren. Die Anzeige eines Sprachschalters belegt ausschließlich die Auswahlmöglichkeit.
- **Zwischenablage.** Der Ersatz für `semclipboard` verarbeitet Text und zugehöriges HTML. **Paste clipboard images** übergibt lesbare Bilder an den Samsung-Provider. Ein gespeicherter Screenshot muss dazu kein Android-Clip sein. Leserecht, Übergabe an Samsung, Eintrag im Raster und Einfügen in einem bildfähigen Editor getrennt prüfen. Ein Tipp auf den mittigen Zwischenablageknopf muss mit und ohne Miniatur genau einmal den Verlauf öffnen. Erst die Wahl einer Bildkachel im Verlauf darf das Bild einfügen. Sensitiv markierte Clips dürfen nicht im Verlauf erscheinen.
- **Emoji und Feedback.** Die Basis passt Fensterzugriffe für Emoji und Zwischenablage an. Die Java-Kompatibilität betrifft auch lange Listen zuletzt verwendeter Sticker. `Fallbacks.java` stellt den Android-Klick bereit, `SystemAccess.java` hält die Tastenfeedback-Schalter bei verweigerten Systemschreibzugriffen lokal. Darstellung, Haptik und Persistenz nach Neustart bleiben Gerätetests.
- **Installation und Updates.** Jede Variante aus der Original-APK bauen. Für Updates Paketname, Signierschlüssel und zulässigen Versionscode beibehalten. Das neu signierte Originalpaket aktualisiert keine von Samsung anders signierte Installation. Den manuellen Ablauf und die offenen Prüfungen enthält [TESTING.md](TESTING.md).
