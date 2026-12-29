# Tests der Vorschau 2.11.0-dev.30

Stand 29. Dezember 2026. Die neue signierte Quelle heißt **Nicolas Patches**. Installation und Bedienung auf HyperOS stehen aus. Die Ergebnisse zu den vier früheren APK-Profilen beziehen sich auf dev.19.

## Korrekturen in dev.30

Grundlage ist eine Durchsicht aller Patches und Erweiterungen. Für die Korrekturen mit neuen Tests wurde der Fehler zuerst nachgestellt. Einzelne Korrekturen an Dialogen, Manifesten und Bytecode sind nur kompiliert, weil dafür die jeweilige APK fehlt.

Die folgenden Bereiche laufen mit Robolectric auf Android 13 und 15 oder der im Test genannten Version, ohne APK und ohne Konto. `bash tools/check-android.sh build/deps build/robolectric` startet sie gemeinsam. Die Eingaben lädt `python3 -B tools/fetch_test_inputs.py build/robolectric`. In der CI übernimmt das der Job `android`.

| Bereich | Umfang | Ergebnis |
| --- | --- | --- |
| `alltrails` | fortgesetzte Aufzeichnung, GPS-Pausen | 6 von 6 |
| `calendarweather` | Xiaomi Calendar, Honor Calendar, Honor Weather | 16 von 16 |
| `coloroscontacts` | OnePlus Contacts, Clock, Notes, Documents | 14 von 14 |
| `maps` | Orte, Import, Proxy, Waze-Freigabe | 48 von 48 |
| `samsungdata` | Kontakte, Kalender, Galerie, Video, Notizen, Nachrichten | 115 von 115 |
| `samsungsystem` | Good Lock, Routinen, Capture, Finder, Launcher | 50 von 50 |
| `waze` | Freigabe an Maps, Fahrtende, Kamerahinweise | 36 von 36 |
| `xiaominotes` | Abgleich, Import und Sicherung gegen den Testserver | 132 von 132 |

Zusätzlich vergleicht `tools/check.sh` jetzt drei weitere Punkte. `api/ApiCheck.java` sucht Aufrufe, die neuer als die älteste unterstützte Android-Version sind. Begründete Ausnahmen stehen in `api/known.txt`. `coloros_copies.py` vergleicht die gemeinsamen ColorOS-Klassen mit ihrer Vorlage. `renamed_packages.py` prüft Paketnamen in Zusammenhang mit **Change package name**.

Die Tastatur-Tests liefen mit dem synthetischen Ressourcenpaket. `ClipUiTest` bestand 159 von 159, `ManagerUITest` 26 von 26 Durchläufen. Bei `UITest` scheiterte wie bisher nur `realResources` auf beiden API-Stufen, weil der Test die Designs der gepatchten APK lädt.

Auf einem Gerät und mit den Original-APKs wurde nichts davon geprüft. Zuerst die Tastatur, Xiaomi Notes, Google Maps und Waze mit erfundenen Daten testen. Maps und Waze gemeinsam aktualisieren, weil Hinweise zwischen altem und neuem Stand nicht ankommen.

Für die Rückkehr zur vorherigen Version die Original-APK mit dev.29 und demselben Profil erneut patchen und mit demselben App-Schlüssel installieren. Daten bleiben erhalten. Samsung Modes and Routines kann dabei alte Überwachungen behalten, siehe [Grenzen](KNOWN_LIMITATIONS.md).

## Wiederhergestellter Arbeitsstand vom 27. Dezember 2026

Die unveröffentlichten Änderungen wurden aus zwei Diffs auf `888a1c36` wiederhergestellt. Der erste Commit fasst 19 Audit-Commits zusammen, der zweite die zwei Commits zum vertraulichen Einfügen. Die Git-Bäume `725035187b18` und `12e6b5818ba0` entsprechen den Originalen. Mit `SOURCE_DATE_EPOCH=1798011823` entsteht dieselbe MPP wie im ursprünglichen Testbuild, SHA-256 `73a4bdf2c12ada057df7d45890571e3e0804fc0357a7c88bb3153450906f4b38`. Das Paket ist unsigniert und trägt weiterhin die Versionsangabe `2.11.0-dev.29`.

| Prüfung | Öffentliche Basis | Wiederhergestellter Stand |
| --- | --- | --- |
| `tools/check.sh` mit neun synthetischen APK-Profilen | bestanden | bestanden |
| UI-Suite auf API 33 und 35 | 137 von 139 | 165 von 167 |
| `tools/tests/xiaominotes/run.sh` | nicht vorhanden | 28 von 28 |

Für die UI-Suite stand keine gepatchte Samsung-APK bereit. Ein synthetisches Ressourcenpaket lieferte die benötigten Ansichts-IDs und die Beschriftung der Zwischenablage. In beiden Ständen scheitert damit nur `UITest.realResources` auf beiden API-Stufen, weil dieser Test die Designs der gepatchten APK lädt. Die Anwendung auf die echte APK und das Verhalten auf HyperOS wurden in diesem Durchlauf nicht geprüft.

Ohne UTF-8-Locale bricht `tools/check.sh` in `FactoryChecks` am Dateinamen mit `İ` ab. In solchen Umgebungen vorher `export LC_ALL=C.UTF-8` setzen.

Zwei absichtliche Codefehler dienten als Gegenprobe. Ohne die Prüfung vor dem Lesen in `LocalClipboard` scheitert `test_localclipboard.py`. Ohne die Sperrprüfung beim Anzeigen in `ClipPrivatePaste` scheitert `privatePasteRequiresUnlockedDeviceAndOnePlainItem`. Der erneute Abgleich des Clipzeitstempels beim Tippen ist nicht abgedeckt. Er greift, wenn der Clip wechselt, bevor die Benachrichtigung eintrifft. Dafür fehlt ein eigener Test.

## Xiaomi Notes ohne Antwort der Cloud und mit fehlenden Notizen

Zwei Fehler wurden zuerst mit dem lokalen Testserver nachgestellt. Eine Notiz erschien doppelt, wenn die Cloud sie gespeichert hatte und nur die Antwort fehlte. Eine lokal und in der Cloud fehlende Notiz stoppte jeden weiteren Abgleich, auch nach einem Import. Von den elf zuerst ergänzten Testfällen scheiterten sechs mit dem vorherigen Code auf API 33 und 35. Fünf davon zeigen die beiden Fehler, der sechste prüft die neue Vormerkung. Mit der Korrektur und einem weiteren Testfall bestanden alle 52 Durchläufe von `tools/tests/xiaominotes/run.sh`.

Danach folgte derselbe Ablauf für geänderte Notizen. Neun Testfälle kamen zuerst hinzu, sieben davon scheiterten auf API 33 und 35. Der vorherige Code legte nach einer verlorenen Antwort eine Kopie mit „(conflict)“ an, überschrieb eine zurückgenommene Änderung mit der Cloud-Fassung und holte eine gelöschte Notiz zurück. Die beiden übrigen sichern das erneute Senden und einen echten Konflikt ab. Mit der Korrektur und einem weiteren Test für gleiche Texte in zwei Notizen bestehen 72 von 72 Durchläufen. Bilder werden für den Vergleich nicht geladen.

Geprüft werden auch Bearbeiten und Löschen nach dem Abbruch, eine Anfrage, die nie ankam, unvollständig gelesene Cloud-Änderungen, eine fremde Notiz mit anderem Text, eine wiederverwendete lokale Kennung, Ablehnung durch die Cloud und Kontowechsel. Ohne den Vergleich von Kennung, Inhalt oder fehlender Zeile scheitert jeweils der zugehörige Test.

Der Testserver bildet Xiaomis Dienst nur nach. Ob die Cloud Titel und Text unverändert zurückgibt, muss mit einem Testkonto geprüft werden. Dazu eine erfundene Notiz anlegen, während des Abgleichs die Verbindung trennen und nach dem nächsten Abgleich beide Seiten vergleichen. Für die Rückkehr zur vorherigen Version sind keine Datenänderungen nötig. Sie ignoriert die Vormerkungen.

## Vertraulicher Text

Die Tests in `tools/tests/clipboard` und `tools/tests/completion/SessionChecks.java` prüfen die Filterung des Android-Clips, das Einfügen und die Pause der lokalen Wortvorschläge. Die Fälle `privatePaste*` in `ClipUiTest` verwenden den unten beschriebenen UI-Testlauf mit einer lokal gepatchten APK.

Auf dem Gerät nur erfundene Daten verwenden. In einem Testeintrag des Passwortmanagers einen markierten Testtext kopieren und in der gepatchten Tastatur ein leeres Passwortfeld öffnen. In der Leiste darf ausschließlich die Beschriftung „Einfügen“ erscheinen. Das mittige Symbol muss den Verlauf öffnen, ohne Text einzufügen. Bei genügend Platz erscheint die Aktion dort neben der Überschrift. Den Knopf einmal antippen und prüfen, dass genau der Testtext ankommt. Mit einer Zahl mit führender Null wiederholen. Keine sensible Kopie darf im Raster oder als Wortvorschlag erscheinen. Vor dem Tipp die Systemkopie löschen, ersetzen oder 60 Sekunden warten und prüfen, dass der Knopf verschwindet. Anschließend eine gewöhnliche Kopie und einen unkritischen Screenshot testen.

Für die Rückkehr zur vorherigen Version die Original-APK mit dem vorherigen Patchpaket und demselben Profil erneut patchen. Den bisherigen App-Signierschlüssel für das Update verwenden.

## Regressionstests für dev.29

Ausgangsstand `ec4b54be` mit dev.28. Die 117 bisherigen UI-Prüfungen waren grün. Zehn zusätzliche Prüffälle aus der Analyse schlugen jeweils auf API 33 und 35 fehl. Die Regressionstests nutzen nachgestellte Anbieter und Eingabefelder. Ein erfolgreicher Aufruf von Samsungs Anbieter beweist keine Übernahme auf dem Xiaomi.

| Bereich | Erwartetes Ergebnis |
| --- | --- |
| Zugriff und Verlauf | Nach Aus- und Einschalten bleibt die Suche auf den gewählten Ordner beschränkt. Keine Übernahme von Bildern aus ausgeschalteten Zeiträumen. |
| Leiste und Eingabefeld | Nach drei Sekunden Verdeckung kehren Suche und Bildtypprüfung zurück. Eine unveränderte Verbindung behält die passive Vorschau. Bei einer neuen Verbindung wird sie entfernt. Ein Tipp auf die Mitte öffnet den Verlauf. |
| Aufeinanderfolgende Aufnahmen | Unterschiedliche Ordnerdateien mit gleichem Zeitstempel jeweils einmal übernehmen. Die vorherige temporäre Aufnahme bleibt für einen verzögerten Samsung-Lesezugriff höchstens 15 Sekunden verfügbar. Eine dritte Aufnahme verdrängt sie. |
| Paketbestand | Bei beschädigter Auswahl Wiederherstellung bestätigen, Abbruch und Schreibfehler prüfen. Den Prozess während einer Vorschau beenden und verwaiste Dateien bereinigen. Eine noch aktive Vorschau muss bestehen bleiben. |
| Akku | Ohne tatsächlich gezeichneten Effekt kein gültiges Messpaar. Alte Messpaare von der neuen Auswertung trennen. Beide Phasenreihenfolgen prüfen. |
| Katalog und Build | Die vier betroffenen Patches erfordern Build `594075400`. Unerwartete Berechtigungen und Fehler von aapt2 müssen zum Abbruch führen. Fehlende, mehrfache und vertauschte Katalogmarken ablehnen. |

Auf dem Gerät zusätzlich bei geöffneter Tastatur eine Aufnahme machen, die Tastatur länger als drei Sekunden verdecken und in dasselbe leere Feld zurückkehren. In ChatGPT und WhatsApp prüfen, dass ein Tipp auf die Vorschau nur den Verlauf öffnet. Dort zwei schnell hintereinander erstellte Aufnahmen einzeln auswählen. Die tatsächliche Übernahme und das Zeitverhalten auf HyperOS bleiben am Gerät zu prüfen.

## Mittiger Zwischenablageknopf in dev.28

Auf `bdbfa9fd` bestanden die bisherigen 87 Zwischenablage-Prüfungen. Mit der erweiterten Testsuite scheiterten 18 von 95 Durchläufen auf dem alten Stand. Für diesen Vergleich gab es in einer temporären Kopie zwei Adapter für die geänderte Methodensignatur und den früher fehlenden Miniaturzugriff. Die Zahl umfasst auch Prüfungen der internen Ansicht und ist keine Zahl unabhängiger Fehler. Ein weiterer Testschritt reproduzierte in `6960724f`, dass nach dem Wechsel von einem Bild zu Text bei ausgeblendeter Tastatur kurz das alte Bild zurückkehrte. Auf dem ersten sichtbaren Layout darf in diesem Fall nur der Samsung-Knopf erscheinen.

[ClipUiTest](tools/tests/clipboard/ClipUiTest.java) schickt Berührungen durch nachgebildete Samsung-Ansichten auf API 33 und 35. In dev.27 hat das Vorschaubild den Tipp abgefangen. In dev.28 muss der Samsung-Rahmen oder das äußere Bedienelement genau einmal reagieren. Ein Tipp auf die Leiste darf kein Bild einfügen. Wiederholte Aktualisierungen dürfen bei derselben Aufnahme weder die Ansicht noch das dargestellte Bild austauschen. Die Tests prüfen außerdem eine verspätete Beschriftung, das Einblenden der Leiste, kurzzeitiges Ausblenden der Tastatur, Ablauf der Vorschau, Verbindungswechsel und die erste Medienmeldung ohne künstliche Wartezeit.

Mit der signierten MPP ließen sich die beiden bisherigen Profile auf Samsung Keyboard 5.9.40.75, Build 594075400, anwenden. `Build594075400` und `KeyboardHooks` bestätigten die Optionen. Mit den APK-Ressourcen bestanden alle 117 simulierten Prüfungen im Profil mit 14 Patches, darunter alle 95 für die Zwischenablage. Mit dem zweiten Profil aus acht Patches bestanden ebenfalls alle 95 Zwischenablage-Prüfungen. Die DEX-Prüfung beider APKs zeigte die beiden Samsung-Klickzuweisungen in `BeeItemBindingImpl`. In `ClipInline` entfielen die Verweise auf `setOnClickListener`, `performClick` und `quick`. Beide Profile haben dieselben Berechtigungen wie in dev.27 und die 46 nativen Bibliotheken entsprechen bytegenau dem Original. Von den 83 Erweiterungen änderte sich nur `samsungkeyboard.mpe`.

**Gerätetest auf Xiaomi mit HyperOS**

1. Die unveränderte Original-APK mit dev.28 und dem bisherigen Profil einschließlich **Paste clipboard images** patchen. Mit demselben App-Schlüssel als Update installieren. Freigaben und Daten beibehalten.
2. In einem leeren Chatfeld in ChatGPT und WhatsApp einmal ohne Bild und einmal mit frischem Screenshot auf die Mitte des Zwischenablageknopfs tippen. Jeweils muss sich nur der Verlauf öffnen. Erst die Auswahl einer Kachel darf ein Bild an die App übergeben. Mit einem kopierten Bild wiederholen.
3. Bei sichtbarer Leiste auf einen Wechsel zwischen Miniatur und Originalsymbol achten. Tastatur kurz schließen, wieder öffnen, Text eingeben und löschen. Keine zusätzliche Zeile oder Randkachel, keine verdeckten Wortvorschläge. Die Zeit bis Android das Bild freigibt, kann je nach Gerät variieren.
4. Zum Rückvergleich dieselbe Original-APK mit dev.27 und denselben Optionen patchen. Vorsicht beim Tippen auf die alte Vorschau, da sie ein Bild direkt einfügen kann.

## Screenshot-Erkennung in dev.27

Am Ausgangsstand `4fee67b2` bestanden die 68 bisherigen Robolectric-Prüfungen zur Zwischenablage. Zehn zusätzliche Tests ergeben 19 weitere Durchläufe. Den Teilzugriff auf ausgewählte Fotos simulieren wir nur auf API 35. Mit dem Code aus dev.26 scheiterten 15 von 87 Durchläufen. Mit dev.27 bestanden 87 von 87. Beim Profil mit 14 Patches bestanden einschließlich Design und Manager 109 Prüfungen. Die 87 Prüfungen der Zwischenablage bestanden auch mit dem zweiten Profil aus acht Patches.

[ClipUiTest](tools/tests/clipboard/ClipUiTest.java) prüft den Wechsel des Samsung-Schalters im selben Eingabefeld, zwischen zwei Sitzungen und vor dem ersten Öffnen der Tastatur. Die Tests simulieren entzogene Freigaben, einen ablehnenden Ordneranbieter, einen vorübergehend blockierten Medienzugriff, einen ungültigen Startzeitpunkt und abweichende gespeicherte Einstellungen. Der lokale Testanbieter protokolliert die Übergabe. Die tatsächliche Anzeige im Samsung-Raster muss auf dem Gerät geprüft werden.

Beide Profile ließen sich mit der signierten MPP auf Samsung Keyboard 5.9.40.75, Build 594075400, anwenden. `Build594075400` und `KeyboardHooks` prüften das Profil mit Honeyboard Manager, Emoji 17 und Kosmic Shimmer sowie das Profil mit Samsung-Leiste und Mikrofon. Beim Manager-Profil erwartet `Build594075400` die Optionen `privacy manager preload emoji row`. Die Android-Berechtigungen entsprechen jeweils dev.26. Die 46 nativen Bibliotheken stimmen bytegenau mit dem Original überein. Im Paket änderten sich das Manifest und von 83 Erweiterungen nur `samsungkeyboard.mpe`.

**Gerätetest auf Xiaomi mit HyperOS**

1. Mit `Paste clipboard images` neu patchen und als Update mit demselben App-Signierschlüssel installieren. Bei vorhandener, aktiver Freigabe nichts neu einstellen.
2. Außerhalb des geschützten Bilderdialogs einen neutralen Screenshot erstellen. In ChatGPT und WhatsApp Vorschau und Samsung-Verlauf prüfen. Die Tastaturleiste behält ihre Höhe. Die Vorschau gehört nur auf den mittigen Zwischenablageknopf.
3. In Samsungs Tastatureinstellungen „Screenshot in Zwischenablage“ ausschalten, einen Test-Screenshot aufnehmen und wieder einschalten. Die Aufnahme aus der Pause darf weder in der Vorschau noch als neuer Verlaufseintrag auftauchen. Danach eine neue Aufnahme prüfen.
4. Bei einer entzogenen Ordnerfreigabe muss **Aus** mit `HB-CL-301` erscheinen. Abbrechen der Ordnerwahl darf keine Suche in der Fotobibliothek auslösen. Nach erneuter Freigabe nur neue Aufnahmen prüfen.

Für einen Rückvergleich die Original-APK mit dev.26, denselben Optionen und demselben App-Signierschlüssel patchen. Die Pause in den Samsung-Einstellungen ist in dieser älteren Version kein zuverlässiger Ausschluss für Aufnahmen.

## Screenshot-Schalter in dev.26

Vor der Änderung bestanden 80 Robolectric-Tests. Die beiden neuen Prüfungen des sichtbaren Schalters und die Ordnerauswahl scheiterten gegen dev.25 jeweils auf API 33 und 35. Ein gespeichertes „Aus“ für `SETTINGS_SAVE_SCREENSHOTS_TO_CLIPBOARD` blieb selbst bei erteiltem Fotozugriff und nach einem Tipp auf „Screenshots automatisch erkennen“ wirksam. Die bisherige Bestätigung bei Ordnerauswahl konnte Erfolg anzeigen, obwohl die Erkennung ausgeschaltet blieb.

[ClipUiTest](tools/tests/clipboard/ClipUiTest.java) stellt diese Fälle mit lokalen Testbildern nach. Das Öffnen des Dialogs allein darf keine Einstellung ändern. Nach dem Einschalten muss die Anzeige „An“ lauten. Eine ältere Aufnahme muss ausgeschlossen bleiben und erst eine neue Aufnahme darf die Vorschau und den Testanbieter erreichen. Ausschalten, erneutes Öffnen, Wiedereinschalten, geschütztes Fenster, abgebrochene Ordnerwahl, fehlendes Leserecht, beibehaltene Ordnerfreigabe und verwaltete Einschränkungen werden getrennt geprüft.

Mit der signierten MPP von dev.26 bestanden 90 Tests auf API 33 und 35, darunter 68 für die Zwischenablage. Mit dem zweiten Profil bestanden die 68 Zwischenablage-Tests ebenfalls. Beide Profile ließen sich mit Morphe Desktop auf Samsung Keyboard 5.9.40.75, Build 594075400, anwenden. `Build594075400` und `KeyboardHooks` bestätigten die erwarteten Optionen in beiden APKs. Die neuen Methoden zur Synchronisierung der Schalter sind in beiden DEX-Ausgaben vorhanden. Die Android-Berechtigungen sind pro Profil identisch zu dev.25, die 46 nativen Bibliotheken entsprechen dem Original. Nur `samsungkeyboard.mpe` hat sich unter den 83 Erweiterungen geändert.

**Test auf dem Gerät** · In der gepatchten Tastatur die Zwischenablage öffnen, die Überschrift gedrückt halten und bei „Screenshots automatisch erkennen · Aus“ einmal tippen. Prüfen, ob „An“ auch nach erneutem Öffnen erscheint. Das Fenster schließen und außerhalb davon einen neutralen Screenshot machen. In ChatGPT und WhatsApp den Verlauf prüfen. Der Bilderdialog selbst ist durch `FLAG_SECURE` geschützt. Für eine Rückmeldung genügt der [Diagnosecode](HONEYBOARD_ERRORS.md#paste-clipboard-images). Der Gerätetest auf HyperOS steht aus. Zur Rückkehr die originale APK mit dev.25 und denselben Optionen und demselben App-Signierschlüssel patchen.

## App-Wechsel und Zwischenablage in dev.25

Alle 58 bisherigen Robolectric-Tests bestanden vor der Änderung. Gegen dev.24 scheiterten sieben zusätzliche Abläufe auf API 33 und 35. Zwei weitere Tests zeigten vor der Änderung an der Leiste, dass der Verlauf beim Öffnen nicht nachprüfte und die Miniatur in reinen Textfeldern fehlte. Mit dev.25 bestanden alle 80 Tests, darunter 58 zur Zwischenablage.

[ClipUiTest](tools/tests/clipboard/ClipUiTest.java) stellt den Wechsel zwischen Chatfeldern mit lokal erzeugten Bildern, simulierten Android-Anbietern und Android-Ressourcen der gepatchten Tastatur nach. Es wurden keine privaten Nachrichten oder Screenshots verwendet.

- Eine verspätete Editorinformation, ein Clipwechsel bei ausgeblendeter Tastatur mit verspäteter Verbindung und eine ersetzte Eingabeverbindung dürfen die Suche nicht verhindern. Nach dem Schließen oder im Passwortfeld darf eine verspätete Verbindung keinen Zugriff starten.
- Ein nach 100 ms neu gestarteter Editor darf die Suche nicht dauerhaft verschieben. Auch wenn eine ältere Aufnahme sofort gefunden wird, muss die Nachprüfung eine anschließend sichtbare neue Aufnahme erfassen.
- Beim Wechsel muss die alte blockierte Providerabfrage abbrechen können. Eine fehlgeschlagene Übergabe darf im nächsten geeigneten Feld nachgeholt werden. Eine erfolgreiche Übergabe mit Rückgabe `null` darf keinen doppelten Eintrag auslösen. Bei abgeschaltetem Verlauf gibt es keine nachträgliche Übertragung.
- Das Öffnen des Samsung-Verlaufs nach Ablauf der kurzen Nachprüfungen muss eine neue Suche auslösen. Eine Layoutänderung bei bereits geöffnetem Verlauf darf das nicht wiederholen. In einem Textfeld ohne Bildannahme öffnet die mittige Miniatur nur den Verlauf.
- Die Diagnose unterscheidet fehlenden Zugang, explizite Abschaltung, fehlende Aufnahme, lokale Erkennung, eine offene Übergabe und den fehlerfrei zurückgekehrten Aufruf des Samsung-Anbieters. Der Status enthält keine Bilddaten, Pfade oder App-Namen.

Morphe Desktop hat die signierte MPP auf die originale Samsung-Tastatur 5.9.40.75, Build 594075400, mit beiden Profilen aus dev.24 angewendet. Die Berechtigungen blieben gegenüber dem jeweiligen Vorgängerprofil unverändert. `Build594075400` und `KeyboardHooks` bestätigten die Eingabemethoden und die erwarteten Optionen in beiden APKs. Alle 46 nativen Bibliotheken entsprechen dem Original. Die einzige geänderte Erweiterung der MPP ist `samsungkeyboard.mpe`.

**Gerätetest auf HyperOS steht aus.** Einen neutralen Screenshot aufnehmen, direkt ins Chatfeld von ChatGPT wechseln, den Verlauf öffnen und denselben Eintrag in WhatsApp prüfen. Bei fehlendem Bild die Überschrift **Zwischenablage** gedrückt halten und unter **Lokale Diagnose** den aktuellen Code auslesen. Ein zweiter Test mit bereits sichtbarer Tastatur deckt die Benachrichtigung beim Speichern ab. Die Testdoubles bestätigen weder die tatsächlichen Feldmerkmale der Apps noch die asynchrone Speicherung durch Samsung. Für die Rückkehr zur vorherigen Version dieselbe Original-APK mit dev.24, denselben Optionen und demselben App-Signierschlüssel patchen.

## Zuverlässigkeit der Screenshot-Erkennung in dev.24

Die 46 bisherigen Robolectric-Tests bestanden vor der Änderung. Gegen den unveränderten dev.23-Code scheiterten sieben Szenarien aus [ClipUiTest](tools/tests/clipboard/ClipUiTest.java) jeweils auf API 33 und 35. Mit dev.24 bestanden alle 58 Tests, darunter 36 zur Zwischenablage. Die Tests verwenden synthetische Bilder, simulierte Android-Anbieter und nachgebildete Ansichten mit den Ressourcen der gepatchten APK.

- Die erste MediaStore-Abfrage liefert keine Zeile. Nach dem Speichern kommt keine zweite Meldung. Die nächste kurze Abfrage muss sowohl den Samsung-Anbieter erreichen als auch die Schnellvorschau bereitstellen.
- Mehrere Änderungsmeldungen dürfen eine anstehende Prüfung nicht laufend verschieben. Ohne weitere Meldungen enden die kurzen Nachprüfungen. Nach dem Schließen darf keine weitere Abfrage starten.
- Bei kurzzeitig unsichtbarer Tastatur pausiert die Abfrage. Sie darf nur im selben zulässigen Eingabefeld fortgesetzt werden.
- Gleiche Aufnahmezeit und höhere MediaStore-ID kennzeichnen eine weitere Aufnahme. Wiederholte Zeilen und ältere Aufnahmen werden verworfen.
- Füllen angeheftete Bilder das Zusatzarchiv, bleibt die zeitlich begrenzte Vorschau bei ausreichendem Speicherplatz möglich. Pins bleiben erhalten.
- Leere, sichtbare Container in der Vorschlagsleiste geben die mittige Vorschau frei. Ein sichtbarer Vorschlag oder Hinweis hat Vorrang.
- Während des Aktualisierens darf ein Tipp auf die überholte Vorschau kein altes Bild einfügen. Die gezielte Auswahl desselben Bildes im Verlauf bleibt möglich.

Mit Morphe Desktop wurde die signierte MPP auf Samsung Keyboard 5.9.40.75, Build 594075400, angewendet. Das bisherige Profil mit 14 Patches und das weiter unten dokumentierte Profil mit acht Patches und aktivierter Samsung-Vorschlagsleiste bestanden die Prüfungen `Build594075400` und `KeyboardHooks`. Die Android-Berechtigungen im 14-Patch-Profil entsprechen dev.23. Von 83 Erweiterungen hat sich nur `samsungkeyboard.mpe` geändert. Auch im zweiten Profil bestanden alle 36 Zwischenablage-Tests. Beide APKs enthalten die aktualisierte MediaStore-Prüfung, den mittigen Symbolrahmen und die Übergabe an Samsungs Anbieter. Alle 46 nativen Bibliotheken entsprechen bytegenau der Original-APK.

Auf HyperOS muss insbesondere geprüft werden, wann MediaStore die Aufnahme freigibt und ob Samsung das asynchron übergebene Bild im Raster speichert. Zur Rückkehr die originale APK mit derselben Auswahl und der signierten MPP von dev.23 erneut patchen. Den bisherigen Signierschlüssel der App beibehalten.

## Zwischenablage ohne Seitenkachel in dev.23

Das bisherige Profil mit 14 Patches ließ sich erneut auf Build 594075400 anwenden. Die angeforderten Android-Berechtigungen blieben gegenüber dev.22 unverändert. Von den 83 Erweiterungen der signierten MPP hat sich nur die Samsung-Tastatur geändert. In der lokal erzeugten APK enthält die Erweiterung den Verweis auf den vorhandenen Symbolrahmen und weiterhin die Übergabe an Samsungs Verlauf. Der frühere Randabstand `appliedEnd` ist entfallen.

Vorher liefen 44 Robolectric-Tests erfolgreich. Die neuen Prüfungen der Vorschau scheiterten mit dem alten `ClipInline` in drei Fällen auf jeweils zwei simulierten Android-Versionen. Mit dev.23 bestanden alle 46 Tests auf API 33 und 35, darunter 24 zur Zwischenablage. [ClipUiTest](tools/tests/clipboard/ClipUiTest.java) verwendet Ressourcen der gepatchten APK in nachgebildeten Ansichten. Geprüft werden unveränderte Leistenbreite und Ränder, Vorrang für Samsung-Vorschläge, verschobene und umbenannte Knöpfe, langer Druck auf die Miniatur, wiederholte Wechsel zum Verlauf, Schreibrichtung von rechts nach links und verspätete Ergebnisse beim Schließen. Die Darstellung in einem echten WhatsApp-Chat auf HyperOS steht noch aus.

## Native Zwischenablage in dev.22

Das bisherige Profil mit 14 Patches ließ sich mit der signierten MPP auf Samsung Keyboard 5.9.40.75, Build 594075400, anwenden. Die angeforderten Android-Berechtigungen sind identisch zu dev.21. Die umbenannte APK enthält den Samsung-Provider unter der neuen Paket-ID. Die APK blieb unsigniert. Alle 44 Robolectric-Tests auf API 33 und 35 bestanden, davon 22 für die Zwischenablage. Als Vergleich bestanden vor der Änderung 40 Tests. Neun synthetische APK-Profile bestanden die Prüfung.

[ClipUiTest](tools/tests/clipboard/ClipUiTest.java) nutzt nachgebildete Ansichten sowie lokale Testanbieter für MediaStore und den Samsung-Verlauf. Die Tests prüfen unter anderem wiederholte Wechsel zwischen Tastatur und Raster, leeren und befüllten Verlauf, Rückbau der Abstände und Listener, doppelte Einträge, das Abschalten der Erkennung sowie alte, gelöschte oder unvollständige Aufnahmen. Der Samsung-Testanbieter gibt wie der untersuchte Build nach Annahme eines Auftrags `null` zurück. Die Anzeige im echten Samsung-Raster und die Übergabe an eine Chat-App auf HyperOS sind offen.

[Der Katalogtest](tools/tests/catalog.py) prüft in der gebauten Erweiterung den neuen Übergabepfad sowie Reste beider alten Bedienelemente auf Deutsch und Englisch. Die Dokumentationsprüfung meldet veraltete Anweisungen, Katalogdaten und automatisch ermittelte Projektdaten. Bei Bedarf `python3 -B .github/scripts/generate_patches_readme.py xNicolas99/morphe-patches main` ausführen. `--check` prüft nur.

## Bilder in der Samsung-Leiste in dev.21 (historisch)

Die signierte MPP ließ sich mit denselben 14 Patches auf Build 594075400 anwenden. Die APK fordert dieselben Android-Berechtigungen wie dev.20. Der Test für **Paste clipboard images** ohne lokale Wortergänzung prüft, dass beim Starten, Kopieren und Tippen die Android-Inset-Werte unverändert bleiben und keine eigene Zeile entsteht.

Alle 40 Robolectric-Tests auf API 33 und 35 bestanden. Die Oberflächentests nutzen die IDs der gepatchten APK in nachgebildeten Samsung-Ansichten. Sie prüfen den Wechsel zwischen Werkzeug- und Vorschlagsleiste, die ursprüngliche Leistenhöhe, die Vorschauen im leeren und gefüllten Zwischenablagefeld sowie den Ordnerhinweis auf Xiaomi. Auf dem Gerät ein Bild kopieren und im gleichen Chat die Zwischenablage öffnen. Das Bild muss auch bei deaktiviertem Verlauf erscheinen. Nach der Ordnerfreigabe einen Screenshot aufnehmen und prüfen, dass die neuere Miniatur direkt in der Leiste erscheint. Erst Antippen darf in ein kompatibles Feld einfügen.

## Patch-Quelle und Tasteneffekt in dev.20

Mit der signierten MPP ließ sich die Samsung-Tastatur 5.9.40.75 (Build 594075400) mit 14 ausgewählten Patches einschließlich **Kosmic Shimmer** und **Paste clipboard images** neu bauen. Die 34 Robolectric-Tests auf API 33 und 35 bestanden. Die Test-APK blieb unsigniert und wurde auf keinem Gerät installiert.

Die JSON-Dateien auf `main` und `honeyboard-preview` müssen dieselbe Version, denselben öffentlichen Schlüssel und dieselbe feste Download-Adresse enthalten. Nach dem Download muss [die Signaturprüfung](tools/signing/README.md) mit der vorherigen Quelle als `--pin` bestehen. Der [Katalogtest](tools/tests/catalog.py) prüft den Paketnamen im MPP-Manifest und die Zuordnung aller Patches.

Der [Tastentest](tools/tests/kosmic/UITest.java) prüft wiederverwendete Tastengrafiken, einen Größenwechsel während des Nachleuchtens und das Verschwinden der Taste. Auf dem Gerät Buchstaben, Zahlen, Umschalt-, Lösch- und Leertaste mit Flächenlicht und Rand schnell hintereinander antippen. Der Rand darf keine Beschriftung überdecken.

## Bildverlauf und Screenshot-Erkennung

[ImageChecks](tools/tests/clipboard/ImageChecks.java) prüft in `tools/check.sh` unter anderem die Erkennung allgemeiner URIs, zwei begrenzte Wiederholungen, gesperrte Eingabefelder und den Wechsel der Vorschlagsleiste während eines Fingertipps. Die APK-Tests vergleichen die Manifest-Einträge mit und ohne Bildpatch und mit umbenanntem Paket.

[ClipUiTest](tools/tests/clipboard/ClipUiTest.java) läuft über `tools/tests/kosmic/run-ui.sh` auf API 33 und 35. Künstliche Bilder und ein lokaler Testanbieter prüfen Menü, Speicherdauer, Anheften, Löschen, die Aufnahme eines kopierten Bildes in einem reinen Textfeld und die Auswahl der jüngsten passenden Aufnahme. Der Test für den Zwischenablagenwechsel setzt den in Robolectric als Geräte-Laufzeit gelieferten Zeitstempel entsprechend [Androids ClipboardService](https://github.com/aosp-mirror/platform_frameworks_base/blob/main/services/core/java/com/android/server/clipboard/ClipboardService.java#L1039) auf die Systemzeit. Der echte Android-Ordnerdialog, HyperOS und die Übernahme durch eine externe Chat-App bleiben Gerätetests.

## Animation und Akku in dev.19

[EnergyChecks](tools/tests/kosmic/EnergyChecks.java) prüft beide Reihenfolgen mit synthetischen Zählerwerten, ungültige Samples, Streuung und Profilwechsel. Die Farbprüfung kontrolliert die Lesbarkeit der primären Schrift auf dem RGB-Druckzustand. Die MPP enthält 19 eigene WebP-Grafiken. Nur eine mit Kosmic Shimmer gepatchte Tastatur erhält diese Dateien.

[UITest](tools/tests/kosmic/UITest.java) mit [lokalem Testskript](tools/tests/kosmic/run-ui.sh) verwendet JUnit 4.13.2 und Robolectric 4.14.1 mit nativen Android-Grafiken, API 33 und 35. Für die isolierte Kopie der Erweiterung ersetzt das Testskript den leeren Rückgabewert in `Kosmic.configuration()` durch den Startwert `0x2a8c`. Mit `-Dapk=/pfad/zur/gepatchten.apk` lädt der Test die Ressourcen einer selbst gepatchten Tastatur. Geprüft werden 174 abgeleitete Stile pro API, die vier Einstellungsseiten, die Vorschau, die Reaktion auf einen Tastendruck und das Stoppen der Animation. Simulierte Akkuwerte prüfen das Umschalten, Wiederholen, Löschen, die Unterbrechung sowie fehlende Daten. Das ist keine Verbrauchsmessung auf einem physischen Gerät.

**Auf dem Xiaomi prüfen**. Bei aktiviertem Dark Mode die Designs Blutmond und Bonbon wählen. Die Tasten mit einer sehr hellen und sehr dunklen Leuchtfarbe testen. Mit **5 s** prüfen, dass der Hintergrund nach dem Tippen anhält. In einer Notiz im Hoch- und Querformat auf Beschriftungen, ruhige Tastaturhöhe und die Reaktion nach dem Ausblenden achten. Bei eingeschaltetem Android-Energiesparen dürfen keine Animationen laufen. Danach bei konstanter Helligkeit den [Akkuvergleich](README.md#mehrverbrauch-vergleichen) mindestens dreimal durchführen.

## Tastendesign in dev.18

Die Palettenprüfung deckt 351 Kombinationen samt Speicherung, Wiederherstellung und Rückfall auf Startwerte ab. Der [Test der Bedienelemente](tools/tests/kosmic/DesignControlsChecks.java) prüft in den fertigen APKs die Aufrufe auf der Theme-Seite, beim Erstellen und beim Wechsel des Tastaturdesigns sowie für die Aktualisierung einer offenen Tastatur. Alle vier Profile und die Original-APK bestanden die Prüfung.

Unter Robolectric mit API 33 und 35 wurden die Bedienelemente auf Deutsch bei 360 dp Breite im Nachtmodus geprüft. Der Test umfasst das einmalige Einfügen, die Auswahl, die Vorschautasten, den Regler, das erneute Laden und das Zurücksetzen. Aus der gepatchten APK wurden für alle 54 Kombinationen aus Basisdesign, Palette, Leuchtfarbe und Effekt die Farben von Tastenfläche, gedrückter Taste, Schrift und Hintergrund aufgelöst. Sieben andere Basisdesigns behielten ihre Kennungen. Diese Simulation führt den Samsung-Eingabedienst selbst nicht aus.

**Auf dem Gerät prüfen**. Bei aktiviertem Dark Mode unter **Theme → Dunkel → Tastendesign** die Option **Deep Purple** antippen, Türkis und **Nur Rand** wählen, die Dauer ändern und die QWERTZ-Vorschau testen. **Tastatur anzeigen** öffnen und das Ergebnis in einer leeren Notiz prüfen. Nach einem Neustart die Auswahl kontrollieren. Mit **Ganz dunkel** wiederholen und die Morphe-Startwerte wiederherstellen.

## Theme-Auswahl im Dark Mode in dev.17

Der [Test für die Theme-Auswahl](tools/tests/kosmic/ThemePickerChecks.java) liest die fertigen DEX-Dateien und prüft für den Tag- und Nachtmodus die Verzweigungen am Menüpunkt, am Hinweistext und beim Fokuswechsel. In den drei Profilen mit Kosmic Shimmer aus dem folgenden Abschnitt sind diese drei Sperren aufgehoben. In der Original-APK und im Profil ohne Kosmic Shimmer bleiben sie bestehen. Acht weitere Abfragen derselben Nachtmodus-Funktion übernehmen weiterhin das ursprüngliche Ergebnis. Die vier Profile wurden neu gebaut und ihre Signaturen geprüft.

Für eine lokale Wiederholung mit einer selbst gepatchten APK von Build 594075400 unter Linux die folgenden Befehle verwenden. Für die Original-APK oder das Profil ohne Kosmic Shimmer das letzte Argument durch `stock` ersetzen.

```bash
javac --release 17 -cp build/deps/desktop119.jar -d build/theme-test tools/tests/kosmic/ThemePickerChecks.java
java -cp build/theme-test:build/deps/desktop119.jar ThemePickerChecks "$APK" kosmic
javac --release 17 -cp build/deps/desktop119.jar -d build/theme-test tools/tests/kosmic/DesignControlsChecks.java
java -cp build/theme-test:build/deps/desktop119.jar DesignControlsChecks "$APK" kosmic
```

**Noch auf dem Gerät prüfen**. Android-Dark-Mode eingeschaltet lassen. Mit der gepatchten Tastatur als aktueller Eingabemethode unter **Theme** nacheinander **Dunkel** und **Ganz dunkel** auswählen. Nach dem Wechsel in eine leere Notiz und zurück sollten die Tastaturfarben erhalten bleiben und sich das Menü weiterhin öffnen lassen. Den gleichen Ablauf nach einem Neustart wiederholen.

## Kosmic Shimmer in dev.16

Die [Palettenprüfung](tools/tests/kosmic/KosmicChecks.java) umfasst 351 Kombinationen. Die Hauptbeschriftungen der Buchstaben-, Ziffern- und Funktionstasten haben bei den geprüften Farbwerten ein Kontrastverhältnis von mindestens 7 zu 1. Die [Simulation](tools/tests/kosmic/render.py) führt die Java-Methode mit Testobjekten aus. Sie prüft unter anderem 80 erneute Tastendrücke, Freigabe und Abbruch, ausbleibende Animation, unbekannte Hintergründe und die Deaktivierung des Patches. Der Renderer kompiliert gegen API 36 und 37.

| Original-APK 594075400 mit signierter MPP | Geprüfte Ausgabe |
|---|---|
| 14 Schalter mit Honeyboard Manager | Kosmic Shimmer, komplette Taste, Eisblau, 140 ms. |
| 16 Schalter mit Manager und beiden ZIP-Importen | Deep Purple, nur Rand, Türkis, 80 ms. Drei synthetische Sprachpakete und Noto Color Emoji blieben bytegleich. |
| 6 Schalter mit Emoji 17 und entfernter Internetberechtigung | Klare Nacht, komplette Taste, Flieder, 300 ms. |
| 13 Schalter mit Manager, Design abgewählt | Keine Änderung der Farbwerte, kein Aufruf der Kosmic-Zeichenroutine. Gleiche Berechtigungen wie beim ersten Profil. |

Alle vier APKs ließen sich neu bauen und signieren. Die v2-Signatur wurde verifiziert. Die 46 nativen Bibliotheken entsprachen dem Original. Die drei aktiven Varianten änderten jeweils 76 dunkle Farbwerte und fügten nach dem Setzen des Hintergrunds genau einen Aufruf in `KeyViewBindingImpl.executeBindings` ein. Die kodierten Einstellungen entsprachen der Auswahl. Die MPP enthält keine der Testschriften, APKs oder Sprachmodelle.

Gezielte Abbrüche mit der Original-APK betrafen Pure black theme und Frosted glass (jeweils HB-KS-003), eine Dauer von 500 ms (HB-KS-013) und ein Testarchiv mit einer APK als Emoji-Schrift (HB-EM-006) oder Sprachpaket (HB-ZP-002). Weitere [Tests mit künstlichen APKs](tools/tests/completion/fixture.py) prüfen den falschen Build (HB-KS-002) und fehlende Farben (HB-KS-022).

**Gerätetest auf HyperOS**. Mit einer zweiten aktivierten Tastatur als Rückfall eine leere Notiz öffnen. In „Dunkel“ und „Ganz dunkel“ Buchstaben, Ziffern, Umschalt-, Leer- und Löschtaste antippen und halten. Schnell zwischen Tasten wechseln. Auf dunkle Schrift bei heller Fläche, verschwindenden Rand und eine stabile Höhe der Vorschläge achten. Anschließend den hellen Modus, deaktivierte Systemanimationen und die vorhandenen Sprachpakete und Emoji-Schrift prüfen.

## Honeyboard Manager in dev.15

Die eigenständige App [Honeyboard Sicherung](tools/honeyboard-backup/README.md) und die neue Manager-Oberfläche wurden gegen API 36 und 37 kompiliert. Das signierte Installationspaket der Hilfs-App enthält keine Berechtigungen. Der [Dateitest](tools/tests/manager/ManagerChecks.java) prüft in einem temporären Verzeichnis Sicherung und erneutes Einlesen, Abbruch, Auswahl nach erneutem Öffnen, Überschreiben, die Grenze bei 32 Sprachen, einen abgewiesenen 33. Eintrag, den Übergang zum Preload-Verzeichnis, ungültige Archive und das Entfernen aller Pakete. Ein zusätzlicher Durchlauf verwendete die lokal gepatchte dev.14-Test-APK mit künstlichen Modellen und Noto Color Emoji. Die gespeicherte Schrift entsprach dem Original.

Die signierte MPP ließ sich auf die Original-APK 594075400 anwenden. Alle drei Varianten bestanden Signaturprüfung, Überprüfung der Eingriffe im Bytecode sowie Vergleich aller 46 nativen Bibliotheken. Die Manager-Varianten enthalten einen Launcher-Eintrag, 751 Sprachkennungen und keine zusätzlichen Berechtigungen. Die Kennungen sagen nichts über die Anzahl vorhandener Modelle aus.

| Lokales Testprofil | Beobachtung |
|---|---|
| 13 Schalter mit Manager | Keine Sprach- oder Schriftdatei im Patchdialog erforderlich. Beide Anbindungen und das Startsymbol vorhanden. |
| 15 Schalter mit Manager und beiden Dateiimporten | Die drei Testmodelle und die Testschrift stimmen bytegenau mit den Vorlagen überein. Jede Anbindung erscheint einmal. |
| 14 Schalter mit beiden Dateiimporten | Bestehendes Profil ohne Manager und ohne dessen Katalogmarker. Beide Importe unverändert. |

**Gerätetest offen.** Vor dem ersten Update die bisherige gepatchte APK sichern. In der Hilfs-App die Erkennung der installierten Tastatur, die manuelle APK-Auswahl und das erneute Öffnen der geschriebenen ZIP prüfen. Nach einem Update mit gleicher Signatur den Manager öffnen, die Sicherung importieren und neu starten. Offline Vorschläge und Schrift vergleichen. Danach ein weiteres Update mit aktivem Manager ohne ZIP-Optionen installieren und die Auswahl erneut kontrollieren. Für die Kombination mit beiden alten Importen die automatische Übernahme beim ersten Öffnen separat prüfen. Beim Löschen die Auswahl im Manager und bereits bei Samsung registrierte Sprachen getrennt bewerten.

## Private Emoji-Schrift in dev.14

Die [Hilfs-App](tools/galaxy-emoji/README.md) wurde mit API 36 gebaut, signiert und mit dem Android-APK-Prüfer kontrolliert. Ihr Manifest enthält keine Berechtigungen. Der [Dateitest](tools/tests/emoji/EmojiFontCheck.java) prüft unter anderem die ZIP-Struktur, unzulässige Pfade, die Farbschrifttabellen und die Zuordnung für 😀. Export und Import mit einer lokal installierten Noto Color Emoji (11.260.748 Byte) ergaben die gleiche Prüfsumme. Eine Sprach-ZIP im Schriftfeld führte im Patcher zum erwarteten Abbruch.

Mit der Original-APK 594075400 wurden drei Profile geprüft. Das signierte 14-Patch-Profil enthält **Galaxy emoji style**, **Emoji 17 picker** und drei synthetische Sprachpakete. Weitere Durchläufe testeten die Schrift ohne Katalogwechsel und die bisherige Kombination mit Sprachpaketen ohne Schriftimport. Die [DEX-Prüfung](tools/tests/completion/Build594075400.java) prüft mit dem Argument `style` die vier Aufrufe für Raster, Sprechblase, vergrößerte Vorschau und Varianten. Die Sprachmodelle und die Testschrift wurden beim Einbetten bytegenau verglichen. Das veröffentlichte Patchpaket enthält keine dieser Dateien.

**Gerätetest offen.** Vorschau auf dem Galaxy mit dem Original vergleichen. Auf dem Xiaomi die [Schritte für die Emoji-Schrift](tools/galaxy-emoji/README.md#auf-dem-xiaomi) durchführen. Raster, Suche, zuletzt verwendete Emojis, Hauttöne, Drehung und längeres Scrollen prüfen. In einer leeren Notiz die Zeichenfolge 🥺🥹 vergleichen. Ein anderer Zeichenstil im Textfeld ist möglich. Bei einem Fehler nur die Statusmeldung und die Buildnummer weitergeben.

## Konfigurationsverweise und Dateinamen in dev.13

Auf dem Galaxy meldete 2.4 für Arabisch, Polnisch und Türkisch „Unbekannter Dateityp oder Name im Hauptordner“. Die echten Dateinamen sind unbekannt. Für die [Nachstellung](tools/tests/preload/FactoryChecks.java) wurden drei Beispiele konstruiert. Sie decken eine zusammengesetzte Endung, eine lange Endung und einen Dateinamen mit Leerzeichen und einem in JSON maskierten türkischen Zeichen ab. Mit der Prüfung aus 2.4 entstehen die drei beobachteten Ablehnungen. Die Prüfung aus 2.5 erlaubt die Beispiele bei passendem Konfigurationsverweis.

Getestet wurden die unveränderte Bereitstellung aus einer ZIP mit 16 Paketen, die bisherige ZIP-Variante und Ablehnungen bei verändertem oder fehlendem Verweis, falschem Feld, zusätzlichen Dateien, Verzeichniswechsel, fehlerhaftem Inhalt und ungültigen Indexzeilen. Die ursprüngliche APK sowie die signierte Galaxy-Testkopie 2.5 lieferten jeweils 751 Sprachkennungen. Die Signatur der Testkopie entspricht 2.4.

Für die Original-APK 594075400 mit Patcher 2.9.1-dev.10 wurden vier Profile geprüft. Die gemeinsame ZIP mit 16 Sprachen und die Auswahl aus Deutsch, Englisch und Koreanisch nutzen je 13 Patches. Ein weiteres Profil enthält nur das deutsche Transformer-Modell mit deaktiviertem Internetzugriff. Das Profil ohne Import enthält 12 Patches und wurde zusätzlich signiert. Alle Modelldateien sind künstlich. Die Prüfung auf den beiden Geräten steht aus.

## Nummerierte Modellteile und Zusatzdateien in dev.12

Der [Testaufbau](tools/tests/preload/FactoryChecks.java) enthält 16 Sprachen in einer ZIP. Die gemeldeten Typen für Bengalisch, Hindi, Niederländisch und Vietnamesisch werden durch nummerierte Teile ohne separate `.lm` nachgebildet. Für Arabisch, Polnisch und Türkisch stand in der Übersicht „Sonstige“. Hier simuliert der Test eine einzelne Binärdatei ohne Endung, deren Name in der `.config` steht. Das ist eine Hypothese. Namen und Inhalte der echten Dateien sind unbekannt. Das Beispiel prüft zusätzlich die Kombination mit bisherigen Modellen. Die Dateien werden nach dem Import im privaten Zielverzeichnis byteweise verglichen.

Die Tests verwerfen eine fehlende `.lm2` bei nur zwei `.lm3`, unbestätigte Zusatzdateien, verwechslungsfähige Namen, Text statt Modelldaten, Programmdateien sowie Verweise und Pfadwechsel. Ein binäres Emoji-Modell darf die fehlende Hauptdatei nicht ersetzen. Für die Größenprüfung wurden die künstlichen Dateien auf insgesamt 128 MiB erweitert. Dieser Export war mit 16 Paketen und 137 Einträgen möglich. Ein weiteres Byte sperrte die Auswahl.

Der Katalog der Original-APK und die Galaxy-Kopie 2.4 stimmten bei 751 Kennungen überein. Alle synthetischen Testordner konnten in 47 Gruppen exportiert werden. Die Signatur der Galaxy-App entspricht 2.3. Beide Eingabedienste bleiben deaktiviert.

Morphe Patcher 2.9.1-dev.10 wurde mit der Original-APK 594075400 in sechs Profilen geprüft. Die gemeinsame ZIP mit 16 Paketen ergänzt die fünf Profile aus dev.11. Die Geräteprüfung der echten Pakete einschließlich der Freigabe durch Samsungs native Engine steht aus.

## Samsung-Katalog und gemeinsame Paketprüfung in dev.11

Der Katalog der unveränderten APK 594075400 und der separat signierten Galaxy-Testkopie 2.3 lieferte dieselben 751 Kennungen. Die Ressourcenprüfung bestätigte die Zuordnung von `raw/language`. Mit künstlichen Modellordnern zu allen Kennungen wurden 47 Exportgruppen mit bis zu 16 Sprachen geprüft. Das ist ein Test der Zuordnung von Ordnernamen, keine Aussage über verfügbare Samsung-Modelle.

[Die Regressionstests](tools/tests/preload/run.sh) verwenden einen kleinen eigenen Testkatalog und ein Archiv mit zwölf Paketen. Sie decken regionale Kürzel, drei- und fünfbuchstabige Kennungen, unbekannte Kennungen, einen Ordner mit Metadaten und die bisher an Koreanisch gebundene Variante unter einer anderen Kennung ab. Der private Zielordner behält die Region und lässt belegte Downloads unangetastet. SDK 36 und 37 wurden für die Java-Tests verwendet. Ein Lauf auf einem physischen Gerät mit dieser Version steht aus.

Die Original-APK 594075400 bestand mit Morphe Patcher 2.9.1-dev.10 fünf Profile. Eine ZIP mit zwölf Paketen, eine ZIP mit Deutsch, US-Englisch und Koreanisch sowie die bisherigen Exporte `de_tf` und `de` wurden jeweils mit künstlichen Modelldaten geprüft. Die eingebetteten Dateien stimmten bytegenau mit den Eingaben überein. Das fünfte Profil ohne Import enthielt keine Modelldateien und bestand die Signaturprüfung. In allen fünf Fällen wurden der Patchbericht, das Manifest, die DEX-Verweise und die 46 unveränderten nativen Bibliotheken geprüft. Eine fehlende ZIP und eine als Sprachpaket gewählte Tastatur-APK führten wie erwartet zum Abbruch.

## Koreanisches SwiftKey-Modell in dev.10

Die [Testdaten](tools/tests/preload/FactoryChecks.java) bilden die gemeldeten zehn Dateien im koreanischen Hauptordner mit exakt 10.197.393 Byte nach. Auf dem Gerät waren nur die Summen pro Dateityp sichtbar. Einzelgrößen innerhalb eines Typs und die Inhalte sind künstlich. Der Test verwendet beispielhaft `emoji_search` mit zwei weiteren Dateien. Bei einem unbekannten Unterordner wird das Paket abgewiesen. Die Übersicht enthält dann die Dateitypen im Unterordner. Ein Verweis, zusätzliche oder verschobene `.vf`-Dateien, unvollständige Modelle, private Namen und zu große JSON-Dateien dürfen nicht übernommen werden.

Die Testkopie wurde für SDK 36 und 37 geprüft und mit unverändertem Manifest und demselben Schlüssel wie 2.1 erstellt. Für den zuvor beobachteten Aufbau reproduzierte Version 2.1 die Fehlermeldung. 2.2 akzeptierte das synthetische Paket. Die drei Ordner `ko`, `de_tf` und `en_us_tf` blieben bei der Bereitstellung getrennt, alle 46 Testdateien stimmten bytegenau überein. Das echte koreanische Paket lag für den Test nicht vor.

Mit der Original-APK 594075400 und Patcher 2.9.1-dev.10 wurden die fünf unten beschriebenen Profile aus dev.9 wiederholt. Hinzu kamen das Fünferprofil mit dem koreanischen Testpaket und das Dreizehnerprofil mit drei Paketen. Alle sieben Ergebnisse bestanden die Prüfung von Patchbericht, Manifest, DEX-Verweisen, eingebetteten Dateien und den 46 unveränderten nativen Bibliotheken. Das Zwölferprofil ohne Sprachmodell bestand die Signaturprüfung. Eine fehlende ZIP und eine versehentlich als Sprache gewählte APK führten wie erwartet zum Abbruch.

## APK-Auswahl und gemeinsame Sprachpakete in dev.9

Eine künstliche APK mit dem Versionsnamen 5.9.40.75 und dem Buildcode 1 reproduzierte in dev.8 den Abbruch in `GermanPreloadPatch.kt:30`. Die absichtlich ungültige Sprach-ZIP wurde dabei noch nicht geöffnet. [Der Regressionstest](tools/tests/completion/fixture.py) verlangt in dev.9 die Meldung `Selected APK build 1.` mit der Referenzgröße und prüft, dass keine Ausgabe entsteht.

Die Original-APK mit Build 594075400 bestand mit Patcher 2.9.1-dev.10 fünf Profile. Das Zwölferprofil ohne Sprachmodell bestand auch die Signaturprüfung. Ein weiteres Profil ergänzt dazu den Import des synthetischen `de_tf`. Zwei Fünferprofile mit entfernter Internetberechtigung prüfen `de_tf` allein und gemeinsam mit `en_us_tf` und `es`. Das Viererprofil prüft den bisherigen flachen Export `de`. Die 46 nativen Bibliotheken und alle Modelldateien entsprachen jeweils dem Eingabestand. Verzeichnis, Sprachzuordnung und Registrierungsdiagnose waren nur bei eingeschaltetem Import im Scanner aktiv. Eine fehlende ZIP und eine irrtümlich gewählte Tastatur-APK wurden abgewiesen.

Der [lokale Test](tools/tests/preload/run.sh) überprüft Auswahl, Größen, Ablehnung persönlicher Dateien, Index, Dateihashes und die Zuordnung regionaler Sprachkennungen. Ein belegter Downloadordner verhindert nur die Übernahme der betreffenden Sprache. Der Screenshot von Sprachpakete 2.0 bestätigt die Erkennung von Deutsch und Englisch (USA) auf einem Galaxy. Die echten Modelle blieben auf dem Gerät. Die Übernahme auf dem Xiaomi steht aus.

### Sprachpakete 2.1

Die Tests mit SDK 36 und 37 prüfen die Trennung von Testkopie und Systemtastatur. Eine künstliche Werksstruktur enthält einen leeren koreanischen Modellordner, ein weiteres Sprachkürzel, einen Verweis, einen privaten Ordner und Verzeichnisse für drei andere Engines. Die Übersicht erklärt die Ablehnung, ohne private Dateinamen oder Pfade zu nennen. Die privat signierte APK verwendet denselben Schlüssel und dieselben Manifest-Einträge wie Version 2.0. Die Bedienung auf dem Galaxy ist noch nicht geprüft.

Ein weiterer Patchtest verwendet die veröffentlichte dev.9-MPP mit einer synthetischen ZIP aus 15 deutschen und 19 US-englischen Dateien entsprechend den beobachteten Dateianzahlen. Das Profil enthält die beiden Namensoptionen, den Telemetriepatch, die Nicht-One-UI-Unterstützung, Emoji 17 und den Paketimport. Beide Pakete waren bytegenau eingebettet. Alle 46 nativen Bibliotheken blieben unverändert.

## Deutsches Transformer-Modell in dev.8

Ein Galaxy mit dem DE-Sprachtest 1.6 bestätigte beide Punktdateien und 15 passende Dateien. Die [Exportprüfung](tools/tests/galaxytransfer/run.sh) verwendet die SDKs 36 und 37. Der [Importtest](tools/tests/preload/run.sh) rekonstruiert die neun Dateien des Hauptordners und sechs Dateien unter `emoji_search` mit künstlichen Inhalten. Die Größen ergeben zusammen 9.183.505 Bytes. Die beiden `.config` mit 982 und 696 Bytes bleiben getrennt. Auch gleich große, beschädigte Dateien und eine abgeschnittene Kopie werden bei der erneuten Bereitstellung erkannt. Geprüft werden beide Ordnernamen, die unveränderte Zuordnung der Inhalte, die eingeschränkte Sprachzuordnung, unvollständige Modelle, private Dateinamen, Pfadwechsel, Mischarchive, fehlerhafte Indexeinträge und zu große JSON-Dateien.

Im Test mit der Original-APK 594075400 und Patcher 2.9.1-dev.10 bestanden vier Profile. Das Zwölferprofil ohne Import wurde zusätzlich signiert. Zwei Varianten mit synthetischem Transformer-Modell verwendeten 13 Patches sowie fünf Patches einschließlich entfernter Internetberechtigung. Der bisherige flache Export wurde mit vier Patches geprüft. Alle 46 nativen Bibliotheken blieben unverändert. Die DEX-Prüfung bestätigte die richtigen Register für Verzeichnis, Sprachzuordnung und Registrierungsdiagnose. Die eingebetteten Dateien entsprachen dem jeweiligen Export bytegenau. Ohne Import waren keine Modelldateien eingebettet. Eine fehlende ZIP und eine versehentlich als ZIP ausgewählte Tastatur-APK wurden abgewiesen.

Der Gerätetest ist getrennt erforderlich. Mit eigenem [Export aus der Galaxy-Testkopie](tools/galaxy-transfer/README.md) das [Xiaomi-Profil](tools/galaxy-export/README.md#auf-dem-xiaomi) im Flugmodus testen. Währenddessen alle lokalen Vorschlagspatches ausschalten. Auswahl von Deutsch, sichtbare deutsche Vorschläge, Einsetzen eines Vorschlags und erneutes Öffnen getrennt prüfen. Die Anzeige eines aktiven Schalters allein reicht nicht aus.

## Restart und deutsches Werksmodell in dev.7

**Erneutes Starten der Texteingabe.** [SessionChecks](tools/tests/completion/SessionChecks.java) simuliert mit echten Wortlisten, dass eine Textauswahl bereits vor der ersten Wortabfrage gemeldet wird. Bei 80 aufeinanderfolgenden Neustarts mit zeitweise fehlender Textverbindung bleibt die Zeile im selben Container und die obere Grenze bei 452 statt 500 Testpixeln. Die Prüfung umfasst die Zwischenzustände vor und nach dem Start der Eingabeansicht. Ein Passwortfeld oder das Schließen der Tastatur entfernt die Zeile. Die Android-Ansichten sind simuliert. Auf HyperOS in einem leeren Chatentwurf schnell „Tasta“, Leerzeichen, Korrektur und Zurücklöschen wiederholen. Auf die Höhe des Chatverlaufs und die Zeile über den Symbolen achten. **Prefer Samsung suggestion bar** zunächst ausschalten.

**Werksmodell.** [Tests des Imports](tools/tests/preload/run.sh) verwenden ausschließlich künstliche Binärdaten. Verzeichnis, Werksarchiv und ADB-Werkzeug lieferten denselben Inhalt. Falsche Sprache im Ordnernamen, Pfadwechsel, nutzerbezogene Daten, reine Wortlisten, doppelte Namen, zu kleine oder beschädigte Dateien und ungültige Konfigurationen wurden verworfen. Die vorbereitete Kopie wurde nach korrekter SHA-256-Prüfung erneut verwendet. Die eigenständige Android-App ließ sich mit API 36 kompilieren und mit APK-Signaturschema v2 und v3 verifizieren. Das Manifest fordert keine Berechtigungen an.

**Originaldatei 594075400.** Mit Patcher 2.9.1-dev.10 wurden drei Profile geprüft. Das Zwölferprofil aus dev.6 wurde erneut gepatcht und lokal signiert. Bei den zwei weiteren Profilen war der Import aktiv, einmal zusätzlich zu diesen zwölf Patches und einmal nur mit Paketumbenennung, Datenschutz, Nicht-One-UI-Unterstützung und entfernter Internetberechtigung. Die extrahierten Testdateien stimmten bytegenau mit dem Export überein. Ohne ausgewählten Import fehlten diese Assets. Ein fehlender Wert für `germanModel` und die versehentliche Auswahl der vollständigen Tastatur-APK führten erwartungsgemäß zum Abbruch. Die DEX-Prüfung kontrolliert die Register des Eingabeneustarts und des optionalen Aufrufs in der Sprachsuche. [Anleitung für den noch ausstehenden Gerätetest](tools/galaxy-export/README.md). Kein echtes deutsches Samsung-Modell, keine Ausführung der nativen Engine.

## Eingabe und Darstellung

**Prüfung mit dev.6.** Die nachgestellte Auswahl umfasst Always use GIPHY, Change app name, Change package name, Disable telemetry, Emoji 17 picker, Enable non-One UI ROM support, Local autocorrect, Local word completion, No GIF tracking, Paste clipboard images, Personal local dictionary und Stop remote updates. Mit dem Quellstand des Patchers 2.9.1-dev.10 wurden die APK gepatcht, neu aufgebaut und lokal signiert. Die v2-Signatur wurde überprüft. Die APK enthält die INTERNET-Berechtigung.

- Alle acht Profile bestanden ZIP-, Manifest-, Wortlisten-, Bibliotheks- und DEX-Prüfungen. Hinzu kamen das bisherige Dreizehnerprofil mit Mikrofon und Internetentzug, dieses Profil mit beiden Samsung-Optionen, Minimalprofil, Viererprofil, Layout, erweiterte Samsung-Optionen und 36 Patches einschließlich SBoard. Die Kombination aus Inkognito und persönlichem Wörterbuch wurde abgelehnt.
- [SessionChecks.java](tools/tests/completion/SessionChecks.java) führt die echten Java-Einstiegspunkte und die Wortsuche mit einem simulierten Eingabefeld aus. Die Zeile hielt ihre Höhe bei Präfixen, Leerzeichen, Satzzeichen, Löschen, fehlendem Kontext und markiertem Text. Ein veralteter Tastendruck wurde verworfen. Ein aktueller Druck auf das Fragezeichen fügte es ein. Bei Sitzungsende und in einem Passwortfeld gab es keine Zeile. [Der Oberflächentest](tools/tests/completion/candidates.py) prüfte zusätzlich 1.000 Wechsel zwischen einer belegten Zeile und dem Wartezustand.
- Der DEX-Test auf 594075400 prüft die beiden benachbarten Zeichen 🥺 und 🥹, neun Kategorien, acht neue Grundzeichen bzw. Sequenzen und die Zuordnung der drei Dienstaufrufe zu einem Download und zwei Updateprüfungen. Simulierte XML-Antworten prüfen Mehrdeutigkeit, die Wiederholungssperre und den Ausschluss von Servertext. Es gab keinen Live-Test gegen den Samsung-Dienst.

**Auf dem Xiaomi wiederholen.** Die Originaldatei mit 134.890.556 Byte ausdrücklich auswählen. Eine weitere Datei mit demselben Versionsnamen und 120.399.015 Byte lieferte auf dem Gerät keinen bestätigten Emoji-17-Treffer. Den Schalter **Prefer Samsung suggestion bar** zunächst auslassen. In einem normalen Feld „T“, „Tasta“, ein Leerzeichen und ein Satzzeichen tippen und wieder löschen. Die Eingabezeile sollte sich dabei nicht verschieben. Die Samsung-Einstellung **Texterkennung → Deutsch** kann für die lokale Wortergänzung ausgeschaltet bleiben.

Zum Emoji-Vergleich 🥺 und 🥹 in der Reihenfolge antippen und die Zeichen aus dem Chatentwurf in eine lokale Notiz kopieren. Das gewünschte Ergebnis ist dieselbe Zeichenfolge. Zeichnungen und Farben dürfen abweichen. Bei 1004 genügt der Wortlaut der kurzen Meldung. Keine privaten Eingaben, Gerätekennungen oder kompletten Serverantworten teilen.

## Emoji 17 im Manager

Mit 13 Patches brach dev.4 unter Morphe Manager 2.12.0-dev.2 auf Android 17 mit `No unique Samsung Emoji 17 catalog selector` ab. Auch mit dem [Quellstand des verwendeten Patchers 2.9.1-dev.10](https://github.com/MorpheApp/morphe-patcher/tree/3f33f1698695fe8906c60a7aa7d8ffaf356aaa2f) ließ sich dieser Abbruch am Rechner mit Build 594075400 nicht reproduzieren. Für den Vergleich wurden die Kotlin-Quellen mit ARSCLib `07bc67108b` kompiliert und über Morphe Desktop 2.7.0 geladen. Das ist ein JVM-Test ohne Android-Laufzeit.

Mit dev.5 bestand die gleiche Auswahl aus zwölf Patches und **Emoji 17 picker** diesen Test. Der Prüfcode kontrollierte die aktivierte Rückgabe direkt im erzeugten DEX. Bei einem eigenen Test im Manager die bestehende Quelle auf dev.5 aktualisieren, dieselbe Original-APK auswählen und im Patchprotokoll nach einer dieser Meldungen suchen.

| Meldung | Bedeutung |
|---|---|
| `Emoji 17 enabled. Verified 9 categories` | Ergebnis auf 594075400. Anschließend die Emoji-Auswahl auf dem Gerät testen. |
| `Emoji 17 skipped` | Der Patch ließ die Samsung-Auswahl unverändert. Die Zeile enthält die Zahl der Kategorien, gemeinsamen Aufrufe und bestätigten Treffer. Für die Diagnose genügen diese Zeile und die APK-Buildnummer. |

Eine synthetische APK mit einer umbenannten Methode, zwei Versionsmarken und einer zweiten, unpassenden Methode reproduziert die Fehlermeldung unter dev.4. Dev.5 ändert nur den gemeinsamen Abruf. Zwei weitere Tests decken mehrdeutige und fehlende Tabellen ab. Bei beiden bleibt die Auswahl unverändert und die lokale Wortvervollständigung wird gepatcht. Die Diagnose entsteht im Patcher und erfasst keine Tastatureingaben.

## Wechsel in die Einstellungen

**Rückmeldung zu dev.3.** Der Wechsel über das Zahnrad löste einen `StackOverflowError` aus. Die Zusatzzeile blieb beim Tippen leer. Die [Ursachenanalyse](HONEYBOARD_ANALYSIS.md#wechsel-in-die-einstellungen) erläutert den beobachteten Aufrufpfad und den vermuteten Darstellungsfehler.

**Prüfung mit dev.5.** Die nachgestellte Auswahl umfasst Always use GIPHY, Change app name, Change package name, Disable telemetry, Enable non-One UI ROM support, Local autocorrect, Local word completion, No GIF tracking, On-device keyboard microphone, Personal local dictionary, Remove internet permission und Stop remote updates. Die Unteroptionen wurden zunächst mit ihren Standardwerten getestet.

- Das Zwölferprofil wurde mit der Original-APK gepatcht. Mit dem zusätzlichen Patch **Emoji 17 picker** wurden Wiederaufbau, lokale Testsignatur und APK-Signaturprüfung abgeschlossen. Auch der gemeinsame Test mit beiden Samsung-Unteroptionen gelang.
- Insgesamt bestanden acht Profile die Prüfung von ZIP, Manifest, eingebetteten Wortlisten, nativen Bibliotheken und DEX. Hinzu kamen das Minimalprofil, das Viererprofil, das Layoutprofil, beide Samsung-Optionen im erweiterten Profil und ein Belastungstest mit 36 Patches einschließlich SBoard. Die absichtlich gewählte Kombination aus persönlichem Wörterbuch und Inkognito wurde wie erwartet abgelehnt.
- Der DEX-Test vergleicht den unveränderten und den aktivierten Emoji-Selektor. Er prüft neun Kategoriemethoden und die acht neuen Grundzeichen bzw. Sequenzen einschließlich Ballett, Orca und Posaune. Schrift und Wiedergabe auf dem Telefon sind offen.
- Der Test verwirft Kandidatenfenster-Aufrufe aus den beiden lokalen Leistenklassen. Er prüft außerdem, dass die Korrektur der Abstände der Samsung-Berechnung folgt. Der isolierte JVM-Test durchlief 1.000 Zyklen mit wiederholtem Schließen, prüfte die Berührungsgrenzen und simulierte fehlenden Platz und eine belegte Samsung-Leiste.

**Auf dem Xiaomi wiederholen.** Mit einer zweiten aktivierten Tastatur als Rückfall eine leere Notiz öffnen. „Tasta“ eingeben, den Vorschlag „Tastatur“ antippen und die Mikrofontaste prüfen. Das Zahnrad mehrmals öffnen, zurückwechseln, das Eingabefeld wechseln und die Tastatur ausblenden. Die Zeile darf dabei weder Platz reservieren noch unsichtbar Berührungen übernehmen. Anschließend die Emoji-Auswahl öffnen, nach Orca, Posaune und Schatztruhe in den passenden Kategorien suchen und sie in die Notiz einfügen. Mit einer weiteren App vergleichen. Bei erneutem Absturz reichen die Fehlerklasse und die obersten Aufrufzeilen aus dem Android-Fehlerdialog. Persönliche Feldinhalte und komplette Geräteprotokolle sind unnötig.

## Original-APK 594075400

Samsung Keyboard `com.samsung.android.honeyboard` 5.9.40.75, versionCode 594075400, ARM64, minSdk 33 und targetSdk 36. 134.890.556 Byte, vier DEX-Dateien. Die ZIP-Prüfung und die Prüfung der APK-Signatur (v3) bestanden. Die Signaturprüfung bestätigt die Integrität der Eingabe. Ein zusätzlicher Abgleich mit einem unabhängigen Samsung-Zertifikat erfolgte nicht.

```text
SHA-256  6a011ff31270a53dcc53b891009956a13f4de1ba3d271a6ca4316a6215fae840
```

### Vergleichsstand dev.3

Morphe Desktop 2.7.0 mit Patcher 2.9.0, signierte MPP, explizite Auswahl mit `--exclusive --validate`. In dev.2 schlug das Layoutprofil am früh gelesenen Feld `isPreloaded` fehl. Die Warnung zum fehlenden Mindest-SDK entfällt in dev.3. Alle folgenden Profile konnten mit dev.3 vollständig gepatcht und wieder aufgebaut werden.

| Profil | Auswahl | Ergebnis |
|---|---|---|
| Minimal | Nur Enable non-One UI ROM support | Bestanden |
| Empfohlen | Minimal, Disable telemetry, No GIF tracking, Local word completion | Bestanden, lokal mit temporärem Testschlüssel signiert und per apksig (v2) verifiziert |
| Erweitert | Empfohlen, Local autocorrect, Personal local dictionary, On-device keyboard microphone, Paste clipboard images | Bestanden |
| Zweitpaket | Erweitert, Change package name, Change app name | Bestanden, org.ungoogled.honeyboard |
| SBoard | Erweitert, Build SBoard, Remove internet permission | Bestanden, org.ungoogled.sboard |
| Layout | Empfohlen, Use bundled typing layouts, Hide predictive text download prompt, Remove internet permission | Bestanden, richtige Spracheigenschaft geprüft |
| Vorauswahl | Die neun Katalogvorgaben explizit aktiviert | Bestanden, Zweitpaket |
| Beide Samsung-Optionen | Erweitert mit beiden neuen Einstellungen | Bestanden, beide Startpfade umgeleitet und Stopp erhalten |
| Nur Samsung-Leiste | Empfohlen mit Prefer Samsung suggestion bar und Change package name | Bestanden |
| Nur Samsung-Mikrofon | Minimal, On-device keyboard microphone mit Use Samsung navigation microphone, Remove internet permission | Bestanden |
| Inkognito | Empfohlen und Always incognito | Bestanden |
| Belastungstest | Alle 35 Patches außer Always incognito, beide neuen Unteroptionen aus | Bestanden, keine Empfehlung für den Alltag |

Der zusätzliche Negativtest aus Minimalprofil, Always incognito und Personal local dictionary wurde mit der erwarteten Konfliktmeldung abgewiesen. Die CLI konnte ihre separate Online-Updateprüfung in der Testumgebung nicht abschließen. Sie nutzte die lokale Version.

Alle zwölf Ergebnisse bestanden die Prüfung von ZIP, Paketname, Internetberechtigung, einmaliger Mikrofondeklaration, optionalen Wortlisten und DEX-Hooks. Schon die Original-APK fordert Mikrofonzugriff an. Die 46 nativen Bibliotheken blieben jeweils bytegleich. Beim signierten Viererprofil und beim Original waren alle unkomprimierten Bibliotheken im ZIP auf 16 KiB ausgerichtet. Die ELF-Segmente haben eine Ausrichtung von mindestens 16 KiB. Ein erfolgreicher Start auf einem Gerät mit 16-KiB-Speicherseiten bleibt zu prüfen.

### Wiederholung mit dev.14

Beispiel für die lokale Wiederholung mit einer eigenen APK und einer separat geprüften MPP. Die temporären Testdateien gehören außerhalb des Repositories. Für jede Option `-O` hinter dem zugehörigen Patchnamen angeben.

```bash
work=$(mktemp -d)
java -jar "$MORPHE_CLI" patch --exclusive --validate --unsigned -p "$MPP" \
  --enable="Enable non-One UI ROM support" --enable="Disable telemetry" --enable="No GIF tracking" \
  --enable="Local word completion" -O=preferSamsungBar=true \
  --enable="On-device keyboard microphone" -O=samsungNavigationMic=true \
  --enable="Local autocorrect" --enable="Personal local dictionary" --enable="Paste clipboard images" \
  -r "$work/report.json" -o "$work/test.apk" "$APK"
javac -cp build/deps/desktop119.jar -d "$work" tools/tests/completion/{Build594075400,KeyboardHooks}.java
java -cp "$work:build/deps/desktop119.jar" Build594075400 "$work/test.apk" privacy bar mic row
java -cp "$work:build/deps/desktop119.jar" KeyboardHooks "$work/test.apk" useWords useImages useMic usePersonal useAuto
```

[Build594075400.java](tools/tests/completion/Build594075400.java) ist speziell für diesen Build. Für die Layout-Option zusätzlich `layout` übergeben und für den privaten DE-Import zusätzlich `preload` und bei aktiviertem Emoji-17-Patch `emoji` ergänzen. Für **Galaxy emoji style** in Morphe zusätzlich `--enable="Galaxy emoji style" "-O=galaxyEmoji=$FONT_ZIP"` und für die DEX-Prüfung `style` angeben. [Der JVM-Test](tools/tests/completion/candidates.py) simuliert freie und belegte Ansichten, einen zu schmalen Bereich und das Schließen während des Wechsels.

## Reproduzierbarer Build

Linux x86_64, Bash, Python 3.11, vollständiges JDK 21, Gradle-Wrapper 9.9.4. Die Downloads erfordern einmalig Zugriff auf Gradle, die Android-SDK- und Maven-Server, Maven Central und die öffentliche Desktop-Veröffentlichung. Die Skripte prüfen feste SHA-256-Werte. Ein privates, sauberes Cacheverzeichnis verwenden. Im Verzeichnis mit `gradlew` ausführen.

```bash
./gradlew --version
python3 -B tools/fetch_build_inputs.py build/deps --linux-tests
export SOURCE_DATE_EPOCH=$(git log -1 --format=%ct)
python3 -B tools/build_portable.py --deps build/deps
tools/check.sh build/deps
python3 -B tools/build_portable.py --deps build/deps --cache build/cache2 --out build/check2
cmp build/portable/patches-2.11.0-dev.30.mpp build/check2/patches-2.11.0-dev.30.mpp
(cd build/portable && sha256sum patches-*.mpp > SHA256SUMS)
python3 -B tools/words/generate.py --check
python3 -B tools/words/context.py --check
```

Die letzten beiden Befehle prüfen Wörterbücher und Kontextmodell anhand der festgelegten öffentlichen Eingaben. Für eine Offline-Prüfung zusätzlich `--data PFAD_ZU_DATEN` angeben. Die Archivnamen und Hashes stehen in den Generatoren. Der normale Build nutzt die versionierten Wortlisten. Die plattformabhängigen Testwerkzeuge sind für Linux ausgelegt.

Die herkömmliche Baseline mit `./gradlew --no-daemon clean build :patches:generatePatchesList` blieb bei der Auflösung von `app.morphe.patches:2.0.0` hängen bzw. brach ab. Nach Korrektur des lokalen Proxyzugriffs war die Gradle-Distribution prüfbar, die Plugin-Quelle weiter nicht verfügbar. Der alternative Build nutzt den Kotlin-Compiler aus Gradle, Patcher 2.0.0 aus Morphe Desktop 1.19.0, Android SDK 36, Java-Ziel 17 für Erweiterungen, JVM-Ziel 11 für Patches und D8 aus R8 9.6.1. Die Werkzeugdateien sind keine Bestandteile der MPP. Eine Gleichheit mit einem offiziellen Plugin-Build wurde nicht geprüft.

Für die Baseline aus einem Git-Checkout mit Historie nach dem Bezug der Werkzeuge die unveränderten Quellen separat auspacken.

```bash
mkdir -p build/base-src
git archive 3048979858531dd662506982dfe0a441fce189ce | tar -x -C build/base-src
python3 -B tools/build_portable.py --root build/base-src --deps build/deps \
  --cache build/cache-base --out build/base --epoch 1796057457
```

## Ergebnisse auf dem Build-Rechner

| Prüfung | Beobachtung |
|---|---|
| Baseline 2.10.4 | Zwei identische MPPs, je 11.395.560 Byte, 269 Patches, 29 für Honeyboard, zehn vorausgewählt. Katalog entspricht dem Ausgangsstand. |
| Vorschau | Die unsignierte MPP von dev.29 umfasst 13.913.951 Byte. Der Build nutzt Temurin 21.0.13+9 und den lokalen Erweiterungscache. Die signierte MPP von dev.29 hat 13.914.095 Byte. 83 MPE-Dateien, JVM-Klassen, Ressourcen, Lizenztexte und `classes.dex`. ZIP- und DEX-Struktur geprüft. |
| Katalog und Patcher | Morphe Desktop 1.19.0 und 2.7.0 listen die Tastaturpatches. 281 öffentliche Patches für 89 Pakete. 41 für dasselbe Honeyboard-Paket, neun vorausgewählt. Keine doppelten Namen pro Paket oder Optionsschlüssel pro Patch. Graph mit 926 Objekten und 839 Kanten ohne Zyklen. |
| Java/Kotlin | Kompilation aller Erweiterungen, separate Kompilation von Emoji-Helfer und Schriftanbindung gegen API 36 und 37. Hinweise zu veralteten APIs und Kotlin-Warnungen bleiben. 1.372 Clamp-Vergleiche, Cache, PNG-Transparenz, Account-Ziele, Samsung-Felder, Provider-Logs und SBoard-Auswahl bestanden. |
| Sprachfunktionen | XML- und Fehlerpfade, Präferenzen, Besitzerwechsel, Voice-Fingerprint und Manifest bestanden. 121.544 DE- und 115.272 EN-Einträge sowie 23.879 Kontexte reproduziert. Einfügen, Vertauschen, Löschen, Ersatz, gemischte Großschreibung, Sprachschätzung, Speicherung und Entfernung persönlicher Wörter und Voraussetzungen der Korrektur geprüft. Umlaut, Großschreibung, zweite Sprache, Auswahl, unbekannte Wörter und gesperrte Feldtypen bestanden. |
| Zwischenablage | Simulierte Zugriffe inklusive erneuter Registrierung, Providerfehler, MIME-Typ, HTML, UID und vertraulicher Clips bestanden. Testdoubles für Bildfreigabe, fehlende Rechte, manipulierte MIME-Angaben, Clipwechsel, falsche Zielverbindung und abgelehntes Einfügen. Keine echte Screenshot- oder URI-Freigabe. |
| Buildkonfiguration | JSON und Workflow-Syntax geprüft, actionlint 1.7.9 ohne ShellCheck bestanden. GitHub-Runner und manueller Release-Entwurf ausstehend. |

```text
090eb14f17b540e8af107da6538fbcbd13ad2bdfd1eb819a93af7619e8b49d29  patches-2.10.4.mpp
54c9a419267796f7428d794cca1b46df9cfd21a05d216af6833a85e6e83ae950  patches-2.11.0-dev.14.mpp (vor der Signatur)
59a594c01f381b1c49257036d2a91c517b6177903f156100a00c7209ea9f6adc  patches-2.11.0-dev.14.mpp (signiert)
22ffb07647e1db6a1d8869fa2044901d858823902f1f93ea539ee1dace2ea926  patches-2.11.0-dev.15.mpp (vor der Signatur)
a05796472f47fac835388b448ce67799ab23a02668a1a10790a31b286abc5037  patches-2.11.0-dev.15.mpp (signiert)
d5cf1c8c153a012c9135e7da69802bdcae0e87d6a36d0676a29197ad02c9ec7f  patches-2.11.0-dev.16.mpp (vor der Signatur)
243f5118c988baa73c68b8c0b04afce9dcbadb1c53007003a4d97ba338a7e95b  patches-2.11.0-dev.16.mpp (signiert)
c5a0f6d46a8e06cf30508497041a1c621e7f6060c6b45339a4268d02a8866ec1  patches-2.11.0-dev.17.mpp (vor der Signatur)
932e823d9be4416cacea65c5e957ede37000a163069297a45399bf1bd6fa5f2c  patches-2.11.0-dev.17.mpp (signiert)
2871da55a82406ea36b53b02cc199da392ace9bf707c44cb08b90f4b14bfbbc9  patches-2.11.0-dev.18.mpp (vor der Signatur)
32685ed78dac4cbba75445d7c43845fbf4f61f8e63c46517164ecb79f6640f9b  patches-2.11.0-dev.18.mpp (signiert)
5272f491141167e8905d689edd6a8b9af34e53a38ce5e8683977154c8413858b  patches-2.11.0-dev.19.mpp (vor der Signatur)
99564687bcec55b70c81f8a738d19914da174d28cd5b1721bbdf41ebb32666b5  patches-2.11.0-dev.19.mpp (signiert)
308d751fc36108ace75b190d5e1452c33e02291d005d82817598c3ba7144ece2  patches-2.11.0-dev.20.mpp (vor der Signatur)
5e3288d0f0800a7f0d2e8e60734779486315ad2b7976db2fb7a9e1774ac8406b  patches-2.11.0-dev.20.mpp (signiert)
7df7489b2347b4bcec482876f17219554966317d8e483814fa9797fd4032db73  patches-2.11.0-dev.21.mpp (vor der Signatur)
b4753c04be0bd9f3f0e8d588294a1c7ebd73cbfd46999448a85522cbe1dbf313  patches-2.11.0-dev.21.mpp (signiert)
7af88c5aad85faebd830aa77183a403f3272cabe7ab5550feb95b9c9b7ab0372  patches-2.11.0-dev.22.mpp (vor der Signatur)
decf370a4dc5a461103f0beef071693c59afcacc4e4e6deda3885258eaee932b  patches-2.11.0-dev.22.mpp (signiert)
7b87c96dcac3fd3e89b9963a4c843f106d680ff0bc2f2d922b4a676752765992  patches-2.11.0-dev.23.mpp (vor der Signatur)
0b2d32e1274d66f0a3fb73687c198eb4c6fcaf328d74db1976da4390c9d3a7c8  patches-2.11.0-dev.23.mpp (signiert)
02edf35fc24d19939eff3a831fcbfcdfe09885cb611c3e80b6636be7c958cf9e  patches-2.11.0-dev.24.mpp (vor der Signatur)
b9741e74973718b48f46c015f06c32fd26aa91682b055cf8937de09e42c209de  patches-2.11.0-dev.24.mpp (signiert)
df35fb89338a1a5631e9a3a478e3933dcec34df9caa0b685add40a4b3ed44b65  patches-2.11.0-dev.25.mpp (vor der Signatur)
67af48be21802636f7c2a7a07fbe59e025bde71b9ae2ee9d6776178fda9da7fc  patches-2.11.0-dev.25.mpp (signiert)
2a407c60b1971dd2c3d89c543e60d600276b057536d33e01ac885d25877c0d09  patches-2.11.0-dev.26.mpp (vor der Signatur)
74ed76334f370b97022b31308dc400a98d3b10a08632e3347729375dccb25269  patches-2.11.0-dev.26.mpp (signiert)
89201cea0e3321f86e89976800b93e219049522fc9e47b8db2155a03b0272fbd  patches-2.11.0-dev.27.mpp (vor der Signatur)
f8d0d110309c5b55a00bb523cb12a3839e43ee0fca29c68698e6f7d6fdeca272  patches-2.11.0-dev.27.mpp (signiert)
099d436ab1ec9816c795f399a175553b7092dd900b4ec32733d260d9b423f622  patches-2.11.0-dev.28.mpp (vor der Signatur)
35393394de75d6b3d63eaae65152adfeeda6738ab619746e547617f77abf0173  patches-2.11.0-dev.28.mpp (signiert)
3d648601d87cbb72edd6fbf1a0a29dba9ae38554df175f318e2d98410b78eada  patches-2.11.0-dev.29.mpp (vor der Signatur)
62b03e78b6123220b7fa4eddac75a7dee47e021cd2e7ef13730b474800832490  patches-2.11.0-dev.29.mpp (signiert)
```

Die [Signierprüfung](tools/signing/README.md) nutzt `MORPHE_VERIFY_JAR` mit Morphe Desktop 2.7.0. Vier Tests einschließlich abweichender Schlüssel und Manipulation bestanden. Zusätzlich bestätigte der echte Prüfer der Patcher-Version 2.9.0 die signierte Vorschau und wies eine Kopie mit einem veränderten Byte zurück. Fingerabdruck des öffentlichen Schlüssels `9bf7 936e 9d74 9f05`. Folgebuilds mit demselben privaten Schlüssel signieren. Die CI erstellt zunächst die unsignierte Datei.

[Der APK-Test](tools/tests/completion/fixture.py) erstellt zur Laufzeit eine kleine Eingabe-APK mit dem Testpaketnamen, führt den echten Patcher aus und kontrolliert unter anderem Manifest, Provider, Assets und DEX. [KeyboardHooks.java](tools/tests/completion/KeyboardHooks.java) liest die erzeugten DEX-Dateien und prüft je nach Auswahl alle sieben IME-Callbacks und deren jeweilige Anzahl sowie die tatsächlich gesetzten Schalter. Die erzeugten Test-APKs sind unsigniert und nur für die Prüfung bestimmt.

| Erzeugte Variante | Gewählte Optionen | Automatisches Ergebnis |
|---|---|---|
| Originalname | Lokale Ergänzung | Bestanden, beide Listen eingebettet |
| Originalname | Diktat und Internetentzug | Bestanden, Mikrofon und Textaktion vorhanden, beide Internetdeklarationen entfernt |
| Originalname | Autokorrektur und persönliches Wörterbuch | Bestanden, Wortlisten und IME-Abhängigkeit aktiv |
| Originalname | Nur Tastaturmikrofon | Bestanden, ohne Textauswahlaktion oder Wörterbücher |
| Originalname | Bildaktion und Internetentzug | Bestanden, ohne Mikrofon und Wörterbücher |
| Originalname | Alle vier Extras, Wortvervollständigung, Textauswahldiktat und Internetentzug | Bestanden, keine doppelten Mikrofonrechte oder IME-Callbacks |
| Originalname | Layout, Hinweisunterdrückung, lokale Ergänzung und Internetentzug | Bestanden |
| Neues Paket | Paketwechsel, lokale Ergänzung und Diktat | Bestanden, `org.ungoogled.honeyboard` |
| SBoard | Build SBoard, beide Namensänderungen, lokale Ergänzung, alle vier Extras, Diktat und Internetentzug | Bestanden, `org.ungoogled.sboard` hat Vorrang |
| Nur Non-One-UI | Keine Samsung-SPR-Ressourcen in der Test-APK | Erwarteter Abbruch wegen SPR. Das echte Minimalprofil bestand separat. |

## Manueller Testplan für dev.14 auf dem Xiaomi

Zielgerät ist das Xiaomi 18 Pro Max mit HyperOS 4, Android 17 und ARM64. Kein Root, entsperrter Bootloader oder Shizuku erforderlich. Nach Möglichkeit dieselben Schritte auf einem zweiten ROM und Android 16 wiederholen.

1. **Vorbereitung.** Eine zweite funktionierende IME aktiviert lassen. Manager-Version, ROM-Build, Android-Sicherheitsstand, APK-Version 5.9.40.75, vollständigen versionCode, SHA-256, ABI und Bundle-Version festhalten. Nur unveränderte, rechtmäßig bezogene vollständige APKs verwenden. Nie die bereits gepatchte Ausgabe erneut als Eingabe wählen. Mehrere verfügbare versionCodes getrennt dokumentieren.
2. **Quelle.** [Vorschau](README.md#patch-quelle-einrichten) als Remote-Quelle eintragen. Erwartet sind die Version oben und 38 Patchnamen für Honeyboard. Für diese App nacheinander nur Fork, nur Upstream, beide und wieder nur Fork aktivieren. Quelle und Paket je Karte festhalten. Keinen parallelen lokalen Import aktiv lassen. Bei einer Warnung über einen geänderten Schlüssel oder eine gesperrte Quelle abbrechen und die Herkunft klären.
3. **Minimalprofil.** Vorauswahl vollständig abwählen. Nur `Enable non-One UI ROM support` anwenden. Patchfehler mit Patchname und bereinigter Fehlerklasse festhalten. Nur bei freiem Paketnamen und freien Authorities installieren. Tastatur aktivieren, auswählen, in zwei Offline-Editoren tippen, IME wechseln, Gerät neu starten, Einstellungen und Toolbar prüfen. Ein nicht erreichbarer Editor oder ein Absturz ist ein Fehler.
4. **Varianten.** Mit derselben Original-APK das [Zweitpaket und SBoard](PATCH_COMPATIBILITY.md) einzeln bauen. Paketname, Label, Icon, Provider und unabhängige Einstellungen prüfen. Erst danach die absichtliche Kombination SBoard plus beide Namensoptionen testen. SBoard muss Vorrang haben. Signaturkonflikte im Originalpaket durch eine getrennte Variante vermeiden. Keine bestehende App ungefragt deinstallieren.
5. **Reguläre Sprachdaten.** Im Minimalprofil ohne lokale Option und mit INTERNET die Sprachenverwaltung öffnen. DE allein, EN allein und beide aktiv versuchen. Pro Sprache Angebot, Schaltfläche, Beginn, Ende, Fehlermeldung, Zustand nach Neustart und erneuten Versuch protokollieren. Ohne Netz starten, anschließend Netz wieder einschalten und erneut testen. Bei 1004 nur Code und Zeitpunkt festhalten. Ein nutzbares Layout oder eine geschlossene Meldung reicht nie als Erfolgsbeleg.
6. **Engine.** Intelligente Texteingabe und danach Auto-Ersetzen getrennt aktivieren. In normalen Textfeldern Präfixe, vollständige Wörter, einen Tippfehler vor und nach Leertaste sowie ein erfundenes Benutzerwort nach Neustart prüfen. Android-Rechtschreibmarkierungen separat vermerken. DE/EN per Leertaste wechseln. Ein vorhandenes Modell im Flugmodus erneut testen. Mit einem berechtigten Samsung-Referenzgerät und gleichem Build vergleichen. Ohne direkten Nachweis Dateien, Registrierung oder JNI-Status als unbekannt markieren.
7. **Schalter isolieren.** Das Alltagsprofil mit dem Minimalprofil vergleichen. Jeweils nur einen weiteren Schalter ändern und Schritte 5–6 wiederholen. Prüfen, wie sich `Stop remote updates`, `Always incognito`, `Hide Galaxy AI`, `No contacts access`, `Use bundled typing layouts` und die Hinweisunterdrückung auswirken. Mit `Remove internet permission` dürfen keine direkten neuen Downloads der App funktionieren. Für ein Profil ohne vorhandene Daten eine eigene Testinstallation verwenden.
8. **Lokale Wortergänzung.** Separat mit `Local word completion` und ohne INTERNET bauen. Flugmodus aktivieren. Im normalen Feld mit DE-Hinweis „Tasta“ und „schö“, mit EN-Hinweis „hel“ testen. Erwartet werden unter den Kandidaten „Tastatur“, „schön“ und „hello“. Nur der fehlende Teil darf nach Antippen hinzukommen. Ein einzelnes „T“ darf Vorschläge liefern. Markierter Text, Wortmitte, E-Mail, URL, PIN, Passwort und Felder ohne Lernfreigabe dürfen keine lokalen Wortvorschläge erhalten. Schnell zwischen Feldern wechseln, löschen, rotieren und schließen. Keine veralteten Treffer oder überdeckten Tasten zulassen.
9. **Diktat.** Mit der optionalen Diktatfunktion einen harmlosen Platzhalter markieren und im Textmenü „Offline dictation“ wählen. Zielpaket prüfen. Mikrofon zuerst verweigern, dann freigeben, Sprache erneut antippen. DE und en-US mit lokalen Paketen im Flugmodus prüfen. Nur die bestätigte Vorschau darf den Platzhalter ersetzen. Abbruch, Fokusverlust, 30 Sekunden Timeout, fehlendes Sprachpaket und fehlender Dienst dürfen keine automatische Online-Anfrage oder Ersetzung auslösen. In einem zweiten Editor und schreibgeschützt prüfen. Samsung- und Google-Eingabe sowie Navigationsleistenpatch getrennt erfassen.
10. **Clipboard.** IME aktivieren. Text A, HTML mit gleichem Text, markiert sensiblen Test-Clip und erneut A kopieren. Verlauf, Einfügen und Löschung prüfen. Einen Screenshot nur speichern, dann im Bildbetrachter bewusst ein Bild kopieren. Android-Clip, Bild-URI, erreichbaren Empfänger und Honeyboard-Verlauf getrennt bewerten. Bilder in einem bildfähigen Editor und einem Nur-Text-Feld testen. Sensible Clips dürfen nicht im lokalen Verlauf erscheinen. Für Bilder ist keine neue Archivierung implementiert.
11. **Bedienung.** Helles und dunkles Theme, Größenlimits, Einhandmodus, Floating, Querformat, Gestenleiste, Haptik und mindestens zehn IME-Wechsel prüfen. Emoji und Verlauf durchscrollen. Toolbar, GIF-Suche mit einem neutralen Begriff, Sticker, Übersetzung und Galaxy AI bei erlaubtem und entzogenem Internet gesondert bewerten. Keine echten Chats oder vertraulichen Suchbegriffe verwenden.
12. **Update und Rückweg.** Pro Paket mit demselben privaten Schlüssel und zulässigem versionCode ein Testupdate aus der Original-APK herstellen. Einstellungen, Sprachen und Berechtigungen kontrollieren. Zur Ersatz-IME wechseln, die Test-IME deaktivieren und erneut aktivieren. Keine Schlüssel weitergeben. Bei Datenverlust, ungewollter Aufnahme, Eingaben in Logs oder einem Startfehler den Test abbrechen.

### Zusätzliche Abnahme auf dem Gerät

- **Samsung-Vorschlagsleiste.** Mit und ohne neue Option testen. Bei leerem Bereich tippen, dann Samsung-Kandidaten, Einmalcodes, geteilte Ansicht und Rotation prüfen. Es darf höchstens eine lokale Zeile erscheinen. Bei belegtem Bereich muss die lokale Zeile ausweichen. Nach Feldwechsel dürfen keine alten Vorschläge bleiben.
- **Samsung-Mikrofon.** Falls die Navigationstaste verfügbar ist, kurz tippen. Vor der Sprachauswahl darf keine Aufnahme starten. Prüfen, ob ein anderweitig gestartetes Diktat noch gestoppt werden kann. Bei ausgeblendeter Taste das zusätzliche Symbol verwenden.

- **Sprache und Korrektur.** Nach „Ich gehe heute “ und „thank you “ auf „Abend“ und „very“ prüfen. Im normalen Feld „HAllo“ und „Tastaur“ erst ohne, dann mit `Local autocorrect` schreiben. Mit aktiviertem Patch kurz vor der Leertaste warten. „Hallo “ und „Tastatur “ sowie die Wiederherstellung des Originals über ↶ kontrollieren. Bei einer Auswahl, einem eingefügten Satz oder einem Cursorwechsel darf keine alte Änderung übernommen werden. Auto-Ersetzen von Samsung für diesen Vergleich ausschalten.
- **Persönliche Wörter.** Ein erfundenes einzelnes Wort mit + speichern. Nach Neustart Ergänzung aus dem Präfix prüfen. Mit − wieder löschen. Ohne explizite Auswahl darf das neue Wort nicht in der persönlichen Liste stehen. Bei gleichzeitiger Auswahl von Always incognito und persönlichem Wörterbuch wird ein Patchfehler erwartet.
- **Tastaturmikrofon.** Ohne Textauswahl über das neue Symbol in der Zusatzleiste testen. Bei verweigerter Freigabe den Weg zu den Systemeinstellungen prüfen. Vor der Sprachwahl darf keine Aufnahme erfolgen. Nach Bestätigung muss der Text im ursprünglichen Feld erscheinen. Verbindungswechsel, Fokusverlust und Timeout prüfen. Der Originalknopf bleibt unabhängig.
- **Bilder.** Mit `Paste clipboard images` ein einzelnes zum Lesen freigegebenes PNG kopieren, über das Bildsymbol den Verlauf öffnen und das PNG darin auswählen. Ohne Leserecht, bei Clipwechsel während des Einfügens, abgelaufenem Clip und in reinen Textfeldern muss die Übernahme ausbleiben. Im leeren und gefüllten Raster genau einen neuen Eintrag prüfen. Auch ohne aktive Wortvorschläge dürfen keine zusätzlichen Schaltflächen, Zeilen oder Abstände entstehen. In Passwortfeldern dürfen keine Bildaktionen erscheinen.
- **Bildverlauf.** Die Überschrift **Zwischenablage** gedrückt halten und das Zusatzarchiv aktivieren. Neue Testbilder kopieren, Verlauf erneut öffnen, Vorschau antippen und Empfänger prüfen. Ein Bild anheften und fünf weitere mit Limit 5 kopieren. Das angeheftete Bild bleibt. Nach zweifach bestätigtem Ausschalten muss der Verlauf leer sein.
- **Screenshots.** Update mit vorhandenem Fotozugriff installieren. Ohne weitere Einrichtung einen neuen Test-Screenshot aufnehmen und in ein Chatfeld wechseln. Der Verlauf muss einen Bildeintrag enthalten. Mit bereits offener Tastatur wiederholen und zwei Screenshots kurz hintereinander machen. Das neueste Bild muss erscheinen. Mit belegtem Zusatzarchiv die Pins prüfen. Die Leiste bleibt in voller Breite. Bei mittigem Zwischenablageknopf ohne Samsung-Vorschlag die Miniatur prüfen, bei seitlichem Knopf und während der Wortvorschläge jede zusätzliche Miniatur ausschließen. Antippen der Miniatur öffnet nur den Verlauf. Erst die Auswahl im Verlauf darf einfügen. Nach fünf Minuten muss die Schnellvorschau verschwinden. Samsung-Eintrag unabhängig löschen. Mit verweigertem Fotozugriff, optionaler Ordnerfreigabe und expliziter Abschaltung wiederholen. Keine alte Vorschau nach dem Wechsel in ein Passwortfeld.

### Protokoll pro Versuch

| ROM / APK-Hash / versionCode | Paket / Profil / Quelle | Netz / Sprache | Erwartung | Beobachtung / Fehlerklasse | Ergebnis |
|---|---|---|---|---|---|
| offen | offen | offen | siehe Schritt | keine personenbezogenen Daten | ausstehend |

Nur lokale, bereinigte Testergebnisse verwenden. Keine Gerätekennungen, Tokens, Modellinhalte, Tastatureingaben, Rohprotokolle oder privaten Datenbanken veröffentlichen.
