# Samsung Keyboard auf HyperOS

**Stand** 2.11.0-dev.1 für das Eingabepaket `com.samsung.android.honeyboard`. Die Deklaration umfasst 5.9.40.75. Für die zwei in den Patchkommentaren genannten Buildfamilien mit Endung 300 und 400 gibt es keine getrennte Auswahl in den Metadaten. Für die Verifikation werden auch der vollständige versionCode und der Hash der eigenen APK benötigt.

## Was bisher passierte

1. `2dd5e1b4` führt die Basis für Nicht-One-UI-Geräte ein, `6b4693ce` ergänzt Android-13-Hilfen, `c6b62566` korrigiert die Fensterkonfiguration für Emoji und Clipboard.
2. `f04f580d` koppelt die Sprachseite an die Basis. Schon vor der ersten Antwort behandelt `Languages.downloadsPossible()` eine abweichende Herstellerangabe als Ausschluss. Der geänderte Wert von `isPreloaded` betrifft die Zeile der Sprachverwaltung. Bei über die Oberfläche nutzbaren Layouts kann dadurch der Downloadknopf entfallen. Das ist ein belegter lokaler Eingriff.
3. `aae5ce9a`, `b6943bdf`, `ff184827` und `62c893f5` bauen SBoard und zusätzliche Optionen auf derselben App auf. `be72231a` passt Feedback an, `dc839d8b` den Sprachdialog und `4ee202ce` den Fensterhintergrund. Keiner liefert eine neue Samsung-Sprachengine.
4. [Issue 202](https://github.com/bearinmindcat/morphe-patches/issues/202) meldet „Predict Language Not Showing on Keyboard.“ Bei der Abfrage lagen keine Logeinträge oder Kommentare vor. [Commit 567a5ec6](https://github.com/bearinmindcat/morphe-patches/commit/567a5ec6f29572090d747d59f84a49787d2a51ba) ergänzt genau zwei Dateien. Der Patch leitet `SharedPreferences.getString` in Methoden mit dem Schlüssel `NEED_TO_DOWNLOAD_SELECTED_LANGUAGES` um. Auch die interne Buchführung kann davon betroffen sein. Er erzeugt keine Modelle, Registrierungen oder nativen Bibliotheken.

## Technische Kette

Codepfade beziehen sich auf die [Keyboard-Patches](patches/src/main/kotlin/org/ungoogled/patches/samsungkeyboard) und die [Erweiterung](extensions/samsungkeyboard/src/main/java/org/ungoogled/samsungkeyboard). „Offen“ bezeichnet fehlende Belege aus APK, Originaldienst oder Gerät.

| Stufe | Im Repository nachweisbar | Nächster entscheidender Nachweis |
|---|---|---|
| 1. Sprachen | `misc/LanguageDownloadsPatch.kt` findet die Zeile über `LanguageDownloadItem(language=` und `, isPreloaded=`. `Languages.java` kennt eine Ausnahmeliste für Konvertierungssprachen. | Prüfen, ob DE/EN angeboten werden und ob eine Auswahl nur das Layout umschaltet. |
| 2. Anforderung | Die Methode mit `failed to close session` liefert eine Zeichenkette. Ihre Verbraucher sind laut Quellkommentar Download und Updateprüfungen. `LM_DOWNLOAD_FILE_INFO_ERROR` identifiziert einen Fehlerhandler. | Angebot, Beginn, Ende und Netzwerkfehler getrennt erfassen. Der Hook beobachtet XML und kann Erfolg nicht beweisen. |
| 3. Speicherung | Kein Honeyboard-Modell und kein belegter Modellpfad im Fork. Paketwechsel ändert den privaten App-Speicher. | Auf einem autorisierten, einsehbaren Teststand Modellname, Größe, Version und Integrität vor und nach dem Download vergleichen. App-Speichergröße allein reicht nicht. Keine erfundenen Pfade oder Zugriffe auf fremde App-Daten. |
| 4. Registrierung | Die Warteliste und das Layoutflag sind keine nachgewiesene Modelldatenbank. | Nachgewiesen vollständige Dateien mit dem internen Katalog und dem aktiven Sprachkennzeichen abgleichen. Nach Neustart wiederholen. |
| 5. Initialisierung | `EnableNonOneUiPatch.kt` passt Manifest, Services, Ressourcen und Frameworkzugriffe an. Es legt keine Samsung-Engine an. | Nach belegter Registrierung prüfen, ob der passende Initialisierer erfolgreich zurückkehrt. |
| 6. JNI und ABI | Keine Keyboard-SO im Repo. Der gemeinsame Patch setzt Bibliotheksanforderungen auf optional. | ARM64-Bibliotheken der APK, native Abhängigkeiten, 16-KiB-Unterstützung, erforderliche Dienste und datensparsame Ladefehler prüfen. Eine optionale Deklaration stellt keine Bibliothek bereit. |
| 7. Wörterbücher | Kein Nachweis für das proprietäre Dateiformat, Verschlüsselung, Signatur oder Import-API. | Geladene Wörterbuchversion auf dem eigenen Galaxy mit derselben App-Buildnummer vergleichen. |
| 8. Wortvorschläge | Samsungs Berechnung fehlt im Fork. Die neue lokale Alternative arbeitet mit Präfixen und zwei eingebetteten Listen. | Samsung-Vorschläge zunächst ohne lokalen Patch messen. Danach offline mit lokalem Patch und denselben Präfixen vergleichen. |
| 9. Rechtschreibkorrektur | Samsungs Auto-Ersetzen hat eigene Einstellungen. Android-Rechtschreibprüfung und Keyboard-Vorschläge können unabhängig arbeiten. | Testwort abschließen, Änderung vor und nach Leertaste erfassen. Lokale Ergänzung führt niemals eine automatische Korrektur aus. |
| 10. Lernen | `Always incognito` verändert den Inkognitotest. `No contacts access` kann Namensvorschläge beeinflussen. Die lokale Liste lernt nichts. | Nur mit einem künstlichen Wort testen. Wiederholungen, Neustart und Inkognito getrennt vergleichen. |

Fehlen nachweislich Daten, beginnt die Untersuchung beim Download. Bei vollständigen Daten ohne passenden Katalogeintrag ist die Registrierung zu prüfen. Sind Katalog und Daten vorhanden, bleiben Initialisierung, JNI und Sprachwahl. Wenn die Engine nachweisbar Kandidaten liefert und sie fehlen, ist die Anzeige gesondert zu prüfen. In der vorliegenden Umgebung lässt sich keine dieser Zustandsdiagnosen dem Xiaomi zuordnen.

## Fehler 1004 und regulärer Download

Die Angabe „deviceId is invalid … registered at Galaxy Store“ stammt aus dem bisherigen Kommentar in `Downloads.java`. Weder 1004 als HTTP-Status noch eine globale Ablehnung jedes Nicht-Samsung-Geräts ist belegt. Auch ein Zusammenhang mit den leeren Seriennummern und Telefonkennungen der Systemzugriffshilfe bleibt offen. Diese IDs bleiben geschützt. Keine Täuschung des Dienstes, kein Entfernen einer Authentifizierungsprüfung und keine Wiederverwendung einer Geräteidentität.

Der neue Standard lässt die originalen Zeilen und Wartelisten unangetastet. `Downloads` unterscheidet eine konkrete XML-Antwort mit genau einem Resultcode 1004 von einem Jobfehler. Es speichert keinen Geräteentscheid und protokolliert weder Antworten noch Eingaben. Ein vorhandenes altes Flag wird ignoriert. Der Fehlerpfad nutzt den zugehörigen Listenbesitzer nur solange er noch derselbe ist. Ein Abbruch mit dem im bisherigen Code als Abbruch definierten Wert −17 wird ausgelassen. Meldungen werden gebündelt. Ohne initialisierten IME-Prozess kann eine Meldung fehlen. Auch ein Hintergrund-Update kann die neutrale 1004-Meldung auslösen.

## Fünf Lösungswege

| Weg | Ergebnis |
|---|---|
| A. Regulärer Dienst | Die lokalen UI-Hindernisse sind standardmäßig entfernt. Für Versuche INTERNET erhalten und `Use bundled typing layouts` sowie `Hide predictive text download prompt` ausschalten. Ob Samsung liefert, bleibt offen. |
| B. Rechtmäßiger Export | Kein gesicherter Export, Format oder Registrierungsweg im Fork. Nur einen offiziell zulässigen Export des eigenen Geräts mit Lizenz, Versionsnachweis und dokumentierter Importmöglichkeit erwägen. Keine privaten Datenbanken übertragen. |
| C. Freie Wörterbücher | Zwei aus CC0-Sätzen von Mozilla Common Voice abgeleitete Frequenzlisten, 6.479 DE und 8.526 EN. [Provenienz](patches/src/main/resources/samsungkeyboard/words/NOTICE.txt) und [Generator](tools/words/generate.py). Keine Integration in Samsungs proprietäres Format. |
| D. Lokale Alternative | `Local word completion` ist einzeln wählbar. Tap-to-complete über Android, ohne Modellzugang. Qualität, Abdeckung und UI auf dem Zielgerät sind offen. |
| E. Status | Getrennte DE/EN-Meldungen für Antwort, allgemeinen Fehler, fehlende Listen und Diktat. Die Toolbar oder ein Layoutschalter sind niemals Belege für eine erfolgreich initialisierte Engine. |

## Verhalten der lokalen Ergänzung

[LocalSuggestionsPatch.kt](patches/src/main/kotlin/org/ungoogled/patches/samsungkeyboard/misc/LocalSuggestionsPatch.kt) prüft die Vererbung der IME. Bei erkennbarer eigener Android-Kandidatenansicht bricht der optionale Patch ab. Er leitet vier reguläre Framework-Callbacks weiter und erhält geerbte Implementierungen. Die Anzeige nutzt `setCandidatesView`. Eine herstellereigene Vollbildansicht kann die zusätzliche Zeile verdecken oder die Geometrie beeinflussen.

Nach einer Cursoränderung wartet die Erweiterung 65 ms. Sie prüft Eingabetyp, Auswahl, sichtbare IME und aktuelle Verbindung. In normalen Text- und Nachrichtenfeldern liest sie höchstens 31 Zeichen vor und ein Zeichen hinter dem Cursor über `getSurroundingText`. Ab zwei Buchstaben am Wortende sucht sie im Hintergrund bis zu drei Ergänzungen nach Häufigkeit. Die bevorzugte Sprache folgt dem ersten Editor-Sprachhinweis, sonst der Systemlocale. Bei Deutsch gilt zuerst DE, sonst EN. Die zweite Liste füllt freie Plätze. Die interne Honeyboard-Sprachumschaltung kann davon abweichen. Großschreibung des bereits geschriebenen Teils bleibt erhalten.

Beim Antippen werden Verbindung, Generation und Präfix erneut geprüft. Dann wird nur der fehlende Suffix angefügt. Es gibt kein automatisches Löschen, keine persistente Eingabehistorie, kein Netzziel und keine neue Berechtigung. Der Patch ignoriert u. a. Passwort-, PIN-, Adress-, URL- und markierte No-Learning-Felder. Falsch ausgezeichnete vertrauliche Felder kann Android nicht sicher erkennen. `Always incognito` ist ein interner Samsung-Schalter. Wer auch lokale Vorschläge in normalen Feldern ausschließen möchte, lässt den Patch aus.

## Spracheingabe, Bilder und weitere Funktionen

Die [Matrix](PATCH_COMPATIBILITY.md) enthält alle Schalter. Samsung Voice Input setzt seinen Dienst voraus. Google Voice Typing hängt von installierten Google-Komponenten und ROM-Einstellungen ab. Der vorhandene Navigationsleistenpatch ändert nur eine Vorbedingung. Die neue Aktion [VoiceActivity](extensions/samsungkeyboard/src/main/java/org/ungoogled/samsungkeyboard/VoiceActivity.java) ergänzt das Android-Auswahlmenü für bearbeitbaren Text. Der Nutzer sieht das Empfängerpaket. Erst nach Freigabe und ausdrücklicher Sprachwahl nutzt die Aktivität `createOnDeviceSpeechRecognizer`. Der gewählte Systemdienst benötigt ein Offline-Paket. Bei fehlender Unterstützung gibt es keinen Cloud-Fallback. Vorschau, Abbruch, Fokusverlust und Timeout begrenzen die Aufnahme. Der bestätigte Text geht an den aufrufenden Editor. Die Mikrofonfreigabe gilt für die ganze App. Der Samsung-Mikrofonknopf bleibt unabhängig.

Das lokale Clipboard verarbeitet Text und HTML, verwirft sensitiv markierte Clips und prüft beim Eigenzugriff Paket und UID. Reine Bild-URIs werden nicht archiviert. Ein gespeicherter Screenshot kann ohne Clipboard-Ereignis entstehen. Ein dauerhafter Verlauf setzt Schema, befristete Leserechte, Löschung und einen getesteten Empfänger für `commitContent` voraus. Es wird kein Fotozugriff angefordert. Keine automatische Galerieüberwachung.

Der Code der Keyboard-Erweiterung enthält keine direkte neue Netzverbindung. `Disable telemetry` betrifft bestimmte Samsung-Messpfade und `No GIF tracking` einzelne Registrierungsaufrufe. GIPHY/Tenor-Suchen, Sticker, Übersetzung, Richtlinien, Cloud- und Galaxy-AI-Dienste der Ziel-App sind damit nicht vollständig erfasst. Selbst bei entzogenem INTERNET bleiben separate Android-Dienste eigenständig. Das Original-APK und die HyperOS-Komponenten sind für eine vollständige Traffic- und SDK-Aussage erforderlich.
