# Samsung Keyboard auf HyperOS

**Stand** 2.11.0-dev.5 für das Eingabepaket `com.samsung.android.honeyboard`. Die Deklaration umfasst 5.9.40.75. Für die zwei in den Patchkommentaren genannten Buildfamilien mit Endung 300 und 400 gibt es keine getrennte Auswahl in den Metadaten. Für die Verifikation werden auch der vollständige versionCode und der Hash der eigenen APK benötigt.

## Was bisher passierte

1. `2dd5e1b4` führt die Basis für Nicht-One-UI-Geräte ein, `6b4693ce` ergänzt Android-13-Hilfen, `c6b62566` korrigiert die Fensterkonfiguration für Emoji und Clipboard.
2. `f04f580d` koppelt die Sprachseite an die Basis. Schon vor der ersten Antwort behandelt `Languages.downloadsPossible()` eine abweichende Herstellerangabe als Ausschluss. Der geänderte Wert von `isPreloaded` betrifft die Zeile der Sprachverwaltung. Bei über die Oberfläche nutzbaren Layouts kann dadurch der Downloadknopf entfallen. Das ist ein belegter lokaler Eingriff.
3. `aae5ce9a`, `b6943bdf`, `ff184827` und `62c893f5` bauen SBoard und zusätzliche Optionen auf derselben App auf. `be72231a` passt Feedback an, `dc839d8b` den Sprachdialog und `4ee202ce` den Fensterhintergrund. Keiner liefert eine neue Samsung-Sprachengine.
4. [Issue 202](https://github.com/bearinmindcat/morphe-patches/issues/202) meldet „Predict Language Not Showing on Keyboard.“ Bei der Abfrage lagen keine Logeinträge oder Kommentare vor. [Commit 567a5ec6](https://github.com/bearinmindcat/morphe-patches/commit/567a5ec6f29572090d747d59f84a49787d2a51ba) ergänzt genau zwei Dateien. Der Patch leitet `SharedPreferences.getString` in Methoden mit dem Schlüssel `NEED_TO_DOWNLOAD_SELECTED_LANGUAGES` um. Auch die interne Buchführung kann davon betroffen sein. Er erzeugt keine Modelle, Registrierungen oder nativen Bibliotheken.

## Befunde aus 594075400

Die folgenden Angaben beruhen auf der statischen Analyse der [geprüften APK](TESTING.md#original-apk-594075400). Die Namen verkürzter Klassen gelten nur für diesen Build.

- **Sprachen und Layouts.** Der Katalog führt Deutsch mit leerem Länderfeld unter `0x00100000`, Deutsch (Schweiz) unter `0x00100038`, Englisch (USA) unter `0x00010001` und Englisch (UK) unter `0x00010002`. Die Sprachzeile liest mehrere boolesche Felder vor der Textbeschriftung ein. In dev.2 suchte der Layoutschalter erst hinter der Beschriftung. Dev.3 verfolgt den Aufruf von `StringBuilder.append(boolean)` zurück zur Quelle. In diesem Build betrifft das Feld `m70.a.c` den vorinstallierten Zustand. Der DEX-Test prüft Register 4 und schützt vor einer Verwechslung mit den Nachbarfeldern.
- **Modelle.** In der APK fanden sich keine regulären deutschen oder englischen SwiftKey-Basispakete im erwarteten Format. Eine Emoji-Datei und deutsche Audiodaten belegen keine Wortvorhersage. Die Klasse `o50.u` prüft vorinstallierte Dateien in SwiftKey-Verzeichnissen, unter anderem in `/product/sipdb/`, `/odm/sipdb/` und `/system/T9DB/`. Lokale Downloads sucht sie im privaten Verzeichnis von `Context.getDir("SwiftKey", 0)`. Ein anderes Paket verwendet einen eigenen Speicherbereich.
- **Anforderung.** Der Store-Pfad erzeugt Sprachpaketkennungen für `de`, `en_us` und `en_gb`. Je nach Plattform kann bei DE und EN-US das Suffix `_tf` hinzukommen. Drei Aufrufe verarbeiten Store-Antworten. Die Metadaten enthalten unter anderem `resultCode`, `resultMsg`, `downloadURI` und `signature`. Die Signaturprüfung bleibt erhalten. Der Datenschutzpatch entfernt in diesem Build vier Ausgaben von URL- und XML-Daten. Weitere Netzwerk- oder Diagnosewege des Originals bleiben möglich.
- **Registrierung und Laden.** Der Pfad über `o50.h.q`, `o50.k.w` und `o50.a.j` verarbeitet Pfad und Konfiguration. Der Sprachkatalog verknüpft die ID mit dem Modell. `w40.b` verwendet Microsoft Fluency über `ModelSetDescription.fromFile` und `Session.load`. Die APK enthält `libfluency-java.so` und `libXt9core.so`. Ob passende Dateien auf dem Xiaomi vorliegen, ob sie registriert sind und ob die Sitzung sie akzeptiert, ist offen.
- **Fehler.** Der interne Pfad unterscheidet −10 für Signatur, −14 für Dateipfad, −15 für Kopieren, −16 für Entpacken, −17 für Abbruch, −18 für Dateiinformationen und −19 für Zeitüberschreitung. Eine feste Zuordnung von 1004 zum Modellabruf ist nicht belegt. Bei der nachträglichen Bereinigung prüft dev.3 in beiden erkannten Warteschlangen, ob der betreffende Auftrag noch in der Tabelle steht. Ein Folgetest simuliert einen zweiten Auftrag derselben Sprache.

## Technische Kette

Codepfade beziehen sich auf die [Keyboard-Patches](patches/src/main/kotlin/org/ungoogled/patches/samsungkeyboard) und die [Erweiterung](extensions/samsungkeyboard/src/main/java/org/ungoogled/samsungkeyboard). „Offen“ bezeichnet fehlende Belege aus APK, Originaldienst oder Gerät.

| Stufe | Im Repository nachweisbar | Nächster entscheidender Nachweis |
|---|---|---|
| 1. Sprachen | `misc/LanguageDownloadsPatch.kt` findet die Zeile über `LanguageDownloadItem(language=` und `, isPreloaded=`. `Languages.java` kennt eine Ausnahmeliste für Konvertierungssprachen. | Prüfen, ob DE/EN angeboten werden und ob eine Auswahl nur das Layout umschaltet. |
| 2. Anforderung | Die Methode mit `failed to close session` liefert eine Zeichenkette. Ihre Verbraucher sind laut Quellkommentar Download und Updateprüfungen. `LM_DOWNLOAD_FILE_INFO_ERROR` identifiziert einen Fehlerhandler. | Angebot, Beginn, Ende und Netzwerkfehler getrennt erfassen. Der Hook beobachtet XML und kann Erfolg nicht beweisen. |
| 3. Speicherung | Kein proprietäres Honeyboard-Modell im Fork. Das private SwiftKey-Verzeichnis ist im vorliegenden Build belegt. Paketwechsel ändert den privaten App-Speicher. | Auf einem autorisierten, einsehbaren Teststand Modellname, Größe, Version und Integrität vor und nach dem Download vergleichen. App-Speichergröße allein reicht nicht. Keine erfundenen Pfade oder Zugriffe auf fremde App-Daten. |
| 4. Registrierung | Die Warteliste und das Layoutflag sind keine nachgewiesene Modelldatenbank. | Nachgewiesen vollständige Dateien mit dem internen Katalog und dem aktiven Sprachkennzeichen abgleichen. Nach Neustart wiederholen. |
| 5. Initialisierung | `EnableNonOneUiPatch.kt` passt Manifest, Services, Ressourcen und Frameworkzugriffe an. Es legt keine Samsung-Engine an. | Nach belegter Registrierung prüfen, ob der passende Initialisierer erfolgreich zurückkehrt. |
| 6. JNI und ABI | Keine Keyboard-SO im Repo. Der gemeinsame Patch setzt Bibliotheksanforderungen auf optional. | ARM64-Bibliotheken der APK, native Abhängigkeiten, 16-KiB-Unterstützung, erforderliche Dienste und datensparsame Ladefehler prüfen. Eine optionale Deklaration stellt keine Bibliothek bereit. |
| 7. Wörterbücher | Kein Nachweis für das proprietäre Dateiformat, Verschlüsselung, Signatur oder Import-API. | Geladene Wörterbuchversion auf dem eigenen Galaxy mit derselben App-Buildnummer vergleichen. |
| 8. Wortvorschläge | Samsungs Berechnung fehlt im Fork. Die lokale Alternative wertet Präfix, Wortabstand und bis zu zwei Vorgängerwörter aus. | Samsung-Vorschläge zunächst ohne lokalen Patch messen. Danach offline mit lokalem Patch und denselben Präfixen vergleichen. |
| 9. Rechtschreibkorrektur | Samsungs Auto-Ersetzen hat eigene Einstellungen. Android-Rechtschreibprüfung und Keyboard-Vorschläge können unabhängig arbeiten. | Testwort abschließen, Änderung vor und nach Leertaste erfassen. Die lokale automatische Ersetzung ist separat und standardmäßig aus. |
| 10. Lernen | `Always incognito` verändert den Inkognitotest. `No contacts access` kann Namensvorschläge beeinflussen. Nur die persönliche Zusatzliste speichert bewusst ausgewählte Wörter. | Nur mit einem künstlichen Wort testen. Wiederholungen, Neustart und Inkognito getrennt vergleichen. |

Fehlen nachweislich Daten, beginnt die Untersuchung beim Download. Bei vollständigen Daten ohne passenden Katalogeintrag ist die Registrierung zu prüfen. Sind Katalog und Daten vorhanden, bleiben Initialisierung, JNI und Sprachwahl. Wenn die Engine nachweisbar Kandidaten liefert und sie fehlen, ist die Anzeige gesondert zu prüfen. In der vorliegenden Umgebung lässt sich keine dieser Zustandsdiagnosen dem Xiaomi zuordnen.

## Fehler 1004 und regulärer Download

Die Angabe „deviceId is invalid … registered at Galaxy Store“ stammt aus dem bisherigen Kommentar in `Downloads.java`. Weder 1004 als HTTP-Status noch eine globale Ablehnung jedes Nicht-Samsung-Geräts ist belegt. Auch ein Zusammenhang mit den leeren Seriennummern und Telefonkennungen der Systemzugriffshilfe bleibt offen. Diese IDs bleiben geschützt. Keine Täuschung des Dienstes, kein Entfernen einer Authentifizierungsprüfung und keine Wiederverwendung einer Geräteidentität.

Der neue Standard lässt die originalen Zeilen und Wartelisten unangetastet. `Downloads` unterscheidet eine konkrete XML-Antwort mit genau einem Resultcode 1004 von einem Jobfehler. Es speichert keinen Geräteentscheid und protokolliert weder Antworten noch Eingaben. Ein vorhandenes altes Flag wird ignoriert. Der Fehlerpfad nutzt den zugehörigen Listenbesitzer nur solange er noch derselbe ist. Ein Abbruch mit dem im bisherigen Code als Abbruch definierten Wert −17 wird ausgelassen. Meldungen werden gebündelt. Ohne initialisierten IME-Prozess kann eine Meldung fehlen. Auch ein Hintergrund-Update kann die neutrale 1004-Meldung auslösen.

## Fünf Lösungswege

| Weg | Ergebnis |
|---|---|
| A. Regulärer Dienst | Die lokalen UI-Hindernisse sind standardmäßig entfernt. Für Versuche INTERNET erhalten und `Use bundled typing layouts` sowie `Hide predictive text download prompt` ausschalten. Ob Samsung liefert, bleibt offen. |
| B. Rechtmäßiger Export | Kein gesicherter Export, Format oder Registrierungsweg im Fork. Nur einen offiziell zulässigen Export des eigenen Geräts mit Lizenz, Versionsnachweis und dokumentierter Importmöglichkeit erwägen. Keine privaten Datenbanken übertragen. |
| C. Freie Wörterbücher | 121.544 deutsche und 115.272 englische Wortformen aus Common Voice, igerman98, SCOWL und eigenen Ergänzungen. [Provenienz](patches/src/main/resources/samsungkeyboard/words/NOTICE.txt) und [Generator](tools/words/generate.py). Keine Integration in Samsungs proprietäres Format. |
| D. Lokale Alternative | `Local word completion` ist einzeln wählbar. Tap-to-complete über Android, ohne Modellzugang. Qualität, Abdeckung und UI auf dem Zielgerät sind offen. |
| E. Status | Getrennte DE/EN-Meldungen für Antwort, allgemeinen Fehler, fehlende Listen und Diktat. Die Toolbar oder ein Layoutschalter sind niemals Belege für eine erfolgreich initialisierte Engine. |

## Verhalten der lokalen Ergänzung

[LocalSuggestionsPatch.kt](patches/src/main/kotlin/org/ungoogled/patches/samsungkeyboard/misc/LocalSuggestionsPatch.kt) prüft die Vererbung der IME. Bei erkennbarer eigener Android-Kandidatenansicht bricht der optionale Patch ab. Er leitet sieben IME-Callbacks weiter und erhält geerbte Implementierungen.

### Wechsel in die Einstellungen

Der gemeldete Stacktrace zeigt einen `StackOverflowError` im Schließpfad der vorherigen Vorschau. Android ruft `onFinishInputView` auf. Die lokale Erweiterung ruft über `clear → hide → hideRow` erneut `setCandidatesViewShown(false)` auf. Beim Schließen kann Android dadurch über `hideWindowWithToken → finishViews` wieder in denselben Callback gelangen. Das erklärt den Absturz beim Verlassen der Eingabe. In der Original-XML tragen zwei unterschiedliche Einstellungen für die Vorhersage denselben Titel. Ein kurz sichtbarer Zwischenzustand dieser Liste allein belegt keinen Fehler in der Einstellungsseite.

Dev.4 verwendet keine Steueraufrufe für das Android-Kandidatenfenster. `clear` verwirft den Besitzer vor der Bereinigung. Wiederholte Aufrufe sind wirkungslos. Die Zusatzleiste entfernt nur ihre eigene Ansicht. Der optionale Samsung-Modus verwendet weiterhin das vorhandene `CandidateTableLayout`, solange es frei und sichtbar ist.

In 594075400 belegt das Eingabefenster die gesamte Höhe. Samsung ersetzt die vom Framework berechneten Abstände und legt eine eigene Berührungsregion fest. Damit kann die vorherige Zusatzzeile Platz beanspruchen, ohne sichtbar oder bedienbar zu sein. [SamsungCandidates.java](extensions/samsungkeyboard/src/main/java/org/ungoogled/samsungkeyboard/SamsungCandidates.java) setzt die Leiste jetzt in das bestehende Tastaturfenster. Erst nach der Samsung-Berechnung legt die Erweiterung die Position unmittelbar oberhalb der Tasten fest und ergänzt die Berührungsregion um das sichtbare Rechteck. Fehlt der Platz oder ist die betreffende Region leer, bleibt die Zeile ausgeblendet. Die Wirkung auf HyperOS ist noch zu prüfen.

### Emoji 17

Die vorige Erkennung verlangte eine einzige Methode mit einer exakt geordneten Liste von fünf Versionsnamen und fünf Rückgabestellen. Der gemeldete Abbruch in dev.4 zeigt, dass diese Prüfung im Manager keinen eindeutigen Treffer lieferte. Der konkrete Unterschied zur lokal getesteten Datei ist offen.

Dev.5 verwendet den String-Index für `EMOJI_17_0`. In 594075400 enthalten neun Methoden von `Llc0/a;` die Tabellen für 16 und 17. Der Konstruktor und die statischen Initialisierer von `Lkc0/a;` und `Lkc0/e;` verwenden denselben Versionsabruf `Llc0/c;->a()Ljava/lang/String;`. Die Namen dienen nur zur Beschreibung des Referenzbuilds. Der Patch prüft mindestens acht Kategoriemethoden in einer Klasse sowie einen unabhängigen Tabelleninitialisierer. Nur ein gemeinsamer, parameterloser String-Abruf mit beiden Versionsmarken und einem verfügbaren Register darf verändert werden. Bei fehlender oder mehrdeutiger Zuordnung protokolliert der Patch die Zähler und überspringt die Änderung.

Der [optionale Patch](patches/src/main/kotlin/org/ungoogled/patches/samsungkeyboard/misc/EmojiPickerPatch.kt) erkennt die Versionsauswahl und die dazugehörigen Kategorietabellen. Beim untersuchten Build wählt Samsung ab `SEM_PLATFORM_INT = 170500` die Stufe `EMOJI_17_0`. Der Kompatibilitätswert 140000 führte zur Auswahl von Emoji 15.1. Der Patch ändert nur den Rückgabewert der Emoji-Auswahl. Die übrigen Plattformabfragen bleiben intakt. Acht neue Grundzeichen bzw. Sequenzen aus [Unicode Emoji 17.0](https://www.unicode.org/emoji/charts-17.0/emoji-released.html) wurden im erzeugten DEX nachgewiesen. Varianten mit Hauttönen und die Anzeige beim Empfänger müssen auf Geräten geprüft werden.

### Eingabefelder und Verarbeitung

Der Start der Eingabeansicht sorgt dafür, dass Mikrofon und Bildeinfügen unabhängig von Worttreffern zur Verfügung stehen. Nach einer Auswahländerung wird 35 ms gewartet. Die Wortfunktion untersucht in zulässigen Textfeldern höchstens 96 UTF-16-Einheiten vor dem Cursor und eine dahinter. Passwort-, PIN-, Adress-, URL- und No-Learning-Felder sind ausgeschlossen. Unzutreffend deklarierte Felder bleiben ein Restrisiko.

[CompletionWords.java](extensions/samsungkeyboard/src/main/java/org/ungoogled/samsungkeyboard/CompletionWords.java) indexiert die Listen im Hintergrund nach Wortanfang und Schreibweise. Einfügungen, Löschungen, Ersetzungen und benachbarte Vertauschungen mit einem Bearbeitungsschritt erzeugen Korrekturkandidaten. Die Reihenfolge bevorzugt häufige Wörter. Zwei Großbuchstaben am Wortanfang können bei bekannten häufigen Wörtern korrigiert werden. Die [Kontexttabelle](tools/words/context.py) umfasst 8.568 deutsche und 15.311 englische Kontexte. Die Sprachentscheidung nutzt Wörterbuchtreffer, Kontext, Umlaute und im Zweifel Editor- oder Systemlocale. Ein Sprachwechsel mitten im Satz kann zu Fehlzuordnungen führen.

Für die optionale automatische Korrektur muss ein zuvor beobachtetes Wort am Feldende durch genau ein Leerzeichen abgeschlossen werden. Die Erweiterung prüft Sitzung, Cursorposition und Wort erneut und verwendet ab Android 14 eine einzige `replaceText`-Operation. Der Rückweg über ↶ bleibt nur gültig, solange Wort und Cursor unverändert sind. Bei fehlender Position oder ungeeignetem Editor entfällt die Ersetzung. Eine abgelaufene Bearbeitung wird nicht im nächsten Feld wiederholt.

[PersonalWords.java](extensions/samsungkeyboard/src/main/java/org/ungoogled/samsungkeyboard/PersonalWords.java) speichert bis zu 256 über + gewählte einzelne Wörter in `getNoBackupFilesDir()`. Bestätigte Treffer rücken nach vorne, − entfernt sie. Die Datei enthält weder ganze Sätze noch Editor- oder Paketnamen. Zugriff hat der App-Prozess einschließlich des Originalcodes. Die Kombination mit Always incognito bricht den Patchvorgang ab.

## Spracheingabe, Bilder und weitere Funktionen

Die [Matrix](PATCH_COMPATIBILITY.md) enthält alle Schalter. Samsung Voice Input setzt seinen Dienst voraus. Google Voice Typing hängt von installierten Google-Komponenten und ROM-Einstellungen ab. Der vorhandene Navigationsleistenpatch ändert nur eine Vorbedingung. Die neue Aktion [VoiceActivity](extensions/samsungkeyboard/src/main/java/org/ungoogled/samsungkeyboard/VoiceActivity.java) ergänzt das Android-Auswahlmenü für bearbeitbaren Text. Der Nutzer sieht das Empfängerpaket. Erst nach Freigabe und ausdrücklicher Sprachwahl nutzt die Aktivität `createOnDeviceSpeechRecognizer`. Der gewählte Systemdienst benötigt ein Offline-Paket. Bei fehlender Unterstützung gibt es keinen Cloud-Fallback. Vorschau, Abbruch, Fokusverlust und Timeout begrenzen die Aufnahme. Der bestätigte Text geht an den aufrufenden Editor. Die Mikrofonfreigabe gilt für die ganze App. Der Samsung-Mikrofonknopf bleibt unabhängig.

[KeyboardMic.java](extensions/samsungkeyboard/src/main/java/org/ungoogled/samsungkeyboard/KeyboardMic.java) bietet ein weiteres Mikrofon direkt im IME-Fenster. Erst die Wahl zwischen de-DE und en-US startet den lokalen Dienst. Ohne Offline-Erkennung, bei fehlenden Rechten, einem Verbindungswechsel oder nach Abbruch erfolgt kein Einfügen. Die Vorschau erfordert eine Bestätigung. Dieser Pfad benötigt keinen markierten Text.

[SamsungControls.kt](patches/src/main/kotlin/org/ungoogled/patches/samsungkeyboard/misc/SamsungControls.kt) prüft optional die beiden Startpfade in `MultiModalVoiceComponent`. Der kurze Navigationstipp öffnet nach den Samsung-Vorprüfungen denselben Dialog. Die Stoppaktion für eine bestehende Sitzung bleibt bestehen. Ein verspäteter Aufruf ohne aktive und zulässige Eingabe löst keine Aufnahme aus. Die ältere BeeHive-Taste erscheint in diesem Build durch ein internes Flag deaktiviert. Die Navigationstaste kann auf HyperOS ebenfalls fehlen.

[ClipboardImages.java](extensions/samsungkeyboard/src/main/java/org/ungoogled/samsungkeyboard/ClipboardImages.java) erkennt beim Öffnen und bei Änderungen einen aktuellen einzelnen Bild-Clip. Erst auf Nutzertipp prüft die Erweiterung den MIME-Typ des Providers und übergibt die URI mit befristetem Leserecht über `commitContent`. Empfänger, Leserecht und Aktualität werden erneut geprüft. Temporäre Rechte können vor dem Abruf durch den Empfänger auslaufen.

Das lokale Clipboard verarbeitet Text und HTML, verwirft sensitiv markierte Clips und prüft beim Eigenzugriff Paket und UID. Reine Bild-URIs werden nicht archiviert. Ein gespeicherter Screenshot kann ohne Clipboard-Ereignis entstehen. Ein dauerhafter Verlauf setzt Schema, befristete Leserechte, Löschung und einen getesteten Empfänger für `commitContent` voraus. Es wird kein Fotozugriff angefordert. Keine automatische Galerieüberwachung.

Der Code der Keyboard-Erweiterung enthält keine direkte neue Netzverbindung. `Disable telemetry` betrifft bestimmte Samsung-Messpfade und `No GIF tracking` einzelne Registrierungsaufrufe. GIPHY/Tenor-Suchen, Sticker, Übersetzung, Richtlinien, Cloud- und Galaxy-AI-Dienste der Ziel-App sind damit nicht vollständig erfasst. Selbst bei entzogenem INTERNET bleiben separate Android-Dienste eigenständig. Das Original-APK und die HyperOS-Komponenten sind für eine vollständige Traffic- und SDK-Aussage erforderlich.
