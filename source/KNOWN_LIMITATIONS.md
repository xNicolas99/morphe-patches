# Grenzen der Vorschau 2.11.0-dev.1

## Vor dem Einsatz

Eine Tastatur kann hochsensible Daten verarbeiten. Die Vorschau zuerst mit einer zweiten aktivierten Tastatur und erfundenen Testdaten ausprobieren. Bei Abstürzen, falschen Ersetzungen, verschwundenen Dialogen oder sichtbaren Vorschlägen in sensiblen Feldern zur bisherigen Tastatur wechseln und die Test-IME deaktivieren. Keine vertraulichen Ausschnitte, unbearbeiteten Protokolle oder Signierschlüssel teilen.

| Offener Punkt | Was zur Entscheidung fehlt |
|---|---|
| Patchbarkeit der Zielversion | Rechtmäßig bezogene vollständige Original-APK 5.9.40.75, SHA-256, versionCode, Signatur und ARM64-Bibliotheken. Bei den in den Kommentaren erwähnten Varianten 300 und 400 sind beide separat nötig. Ein Split ohne Ressourcen und Bibliotheken genügt nicht. Weitere Katalogversionen sind ebenfalls ungetestet. |
| HyperOS 4 / Android 17 | Installation auf dem Xiaomi 18 Pro Max und Vergleich mit Android 16 bzw. einem weiteren ROM. SDK-Kompilierung prüft weder OEM-Dienste noch versteckte APIs, 16-KiB-Laufzeit, Gestenleiste oder Hintergrundregeln. |
| Samsung-Vorhersage, Autokorrektur und Lernen | Nachweis von Angebot, Download, Dateien, Registrierung und Engine-Start. 1004 ist als konkreter XML-Code erkennbar. Seine allgemeine Bedeutung und die Ursache auf dem Xiaomi sind unbekannt. Die Samsung-Dienste und Lizenzbedingungen bestimmen die Nutzbarkeit. Kein proprietärer Importweg wurde nachgewiesen. |
| Lokale Wortergänzung | Begrenzter DE/EN-Wortschatz ohne Satzkontext, automatische Ersetzung, Nutzermodell oder Garantie der richtigen Sprache. Ein Editor kann falsche Feldtypen melden, keine Umgebung liefern oder Callbacks unterdrücken. IME-Eigenansichten können die Kandidatenzeile verdecken oder das Patchen verhindern. Dann den Zusatz abwählen. |
| Diktat | Der Editor muss ein Auswahlmenü für bearbeitbaren Text anbieten. Benötigt lokale Erkennung und ein passendes Offline-Sprachpaket. Mikrofonrechte gelten für die gesamte App. Verhalten und Datenschutz des installierten Systemdiensts müssen separat geprüft werden. Der Samsung-Mikrofonknopf erhält dadurch keine neue Funktion. |
| Screenshots und Bilder | Die lokale Brücke deckt Text und HTML ab. Bild-URI, Leserecht, Ablauf der Freigabe und das private Verlaufsschema sind ungeklärt. Es gibt keine automatische Screenshot-Übernahme. Sensitiv markierte Clips werden ausgelassen. Unmarkierter Text kann weiterhin im App-Verlauf landen. |
| Onlinefunktionen | GIF-Suche und Abruf, Übersetzung, AI, Cloud, Sticker und Updates hängen von externen Anbietern ab. Sichtbarkeit und Verfügbarkeit sind getrennt zu prüfen. Die enthaltenen Datenschutzpatches erfassen einzelne Aufrufpfade. Eine vollständige SDK- und Verkehrsanalyse setzt die Original-APK und eine autorisierte Laufzeitmessung mit Testdaten voraus. |
| Andere Apps | Der Katalog und alle Erweiterungen wurden gebaut. Geräteverhalten, fremde Firmware, native Gallery-Modelle und mögliche Seiteneffekte gemeinsam genutzter Helfer benötigen jeweils eigene App-Tests. Der Audit ist keine Sicherheitszertifizierung. |
| Quelle und Updates | Experimentelles, separat gehostetes und nicht kryptografisch signiertes Bundle. Die Prüfsumme schützt vor Übertragungsfehlern. Sie authentifiziert keine Quelle, die selbst verändert werden könnte. Der Manager muss das Patcher-Format unterstützen. Eine neue APK benötigt für ein Update denselben Paketnamen und Schlüssel sowie einen zulässigen Versionscode. Die Cloud-CI und ein Release wurden nicht ausgeführt. |

Siehe [Prüfplan](TESTING.md), [Ursachenanalyse](HONEYBOARD_ANALYSIS.md) und [Befunde](FINDINGS.md) für die einzelnen Nachweise.
