# MPP für eine eigene Quelle signieren

Die Signatur schützt den Inhalt einer MPP. Der private Schlüssel ist für spätere Updates derselben Quelle erforderlich. Für die Installation der gepatchten APK bleibt der separate Android-Signierschlüssel zuständig. Der [Manager](https://github.com/MorpheApp/morphe-manager/blob/f24edb246f74662b94d78901564cf1b20c24d3ca/app/src/main/java/app/morphe/manager/domain/bundles/PatchBundleSource.kt#L167-L192) prüft beim ersten Import das Feld `public_key` und speichert nach der Installation den verifizierten Schlüssel. Auch eine bisher unsignierte Quelle kann so zur Signierung wechseln. Danach weist der Manager unsignierte oder fremd signierte Aktualisierungen ab, bis der Nutzer dem Wechsel ausdrücklich zustimmt.

## Einmalige Einrichtung

Auf einem vertrauenswürdigen Linux-Rechner Python 3.9 oder höher und das Paket `cryptography` ab Version 40 nutzen. Getestet mit 50.0.0. Die Datei enthält eine **unverschlüsselte** Base64-Darstellung von 32 privaten Ed25519-Bytes, wie sie das [Gradle-Plugin](https://github.com/MorpheApp/morphe-patches-gradle-plugin/blob/bd6d385debf7d0f5870987483a9467dfdb5e176d/src/main/kotlin/app/morphe/patches/gradle/BundleSigning.kt) verwendet. Auf einem verschlüsselten Laufwerk außerhalb des Repositories anlegen und separat verschlüsselt sichern. Weder in Chat oder Protokoll einfügen noch in einen Download-, Artefakt- oder Quellordner kopieren. Für Folgeversionen immer den bestehenden Schlüssel verwenden.

```bash
key="$HOME/.config/nicolas-keyboard/morphe-signing.key"
python3 -B tools/signing/bundle.py keygen "$key"
```

Der Befehl erzeugt das letzte Verzeichnis mit Modus 0700 und die Schlüsseldatei mit Modus 0600. Vorhandene Schlüssel werden nicht überschrieben. Zum Vergleich erscheint der kurze öffentliche Fingerabdruck.

## Manuell nach Build und Review

Die [Buildanleitung](../../TESTING.md) erzeugt eine unsignierte MPP. Die Quellvorlage muss dieselbe Version und eine HTTPS-Adresse mit passendem Dateinamen enthalten. Zum Signieren einen leeren Ausgabeordner wählen. Für Folgeversionen bei beiden Aufrufen zusätzlich `--pin PFAD_ZUR_VERTRAUTEN_VORVERSION.json` verwenden. Dafür eine zuvor gesicherte Quellenkonfiguration mit bekanntem `public_key` heranziehen.

```bash
key="$HOME/.config/nicolas-keyboard/morphe-signing.key"
version=$(python3 -c 'import json; print(json.load(open("patches-bundle.json"))["version"])')
mpp="patches-$version.mpp"
out="build/signed-$version"
python3 -B tools/signing/bundle.py sign --key "$key" --manifest patches-bundle.json \
  --out "$out" "build/portable/$mpp"
python3 -B tools/signing/bundle.py verify --manifest "$out/patches-bundle.json" "$out/$mpp"
(cd "$out" && sha256sum --check SHA256SUMS)
```

Nur den überprüften Inhalt des Ausgabeordners zusammen mit zugehörigem Quellcode, Lizenz und Hinweisen zur Verfügung stellen. Erst die MPP und ihre neue Prüfsumme veröffentlichen. Anschließend die URL im erzeugten JSON auf die unveränderliche Datei setzen und das JSON mit `public_key` veröffentlichen. Die JSON-Datei selbst ist nicht signiert. Beim ersten Import den Fingerabdruck über einen unabhängigen, vertrauenswürdigen Kanal vergleichen. Bei unerwartetem Wechsel der Signatur keine neue Vertrauensentscheidung treffen, bevor der Eigentümer den Wechsel bestätigt.

## Prüfung und Format

[PatchBundleSignature](https://github.com/MorpheApp/morphe-patcher/blob/v2.9.0/src/main/kotlin/app/morphe/patcher/patch/PatchBundleSignature.kt) legt `MorpheSig1`, den Base64-kodierten öffentlichen Schlüssel und die Base64-Signatur als ZIP-Kommentar ab. Ed25519 signiert die ASCII-Bytes von `MorpheSig1` gefolgt von den 32 SHA-256-Bytes der MPP mit leerem Kommentar. Alle Einträge bleiben unverändert. Identische Eingabe und gleicher Schlüssel ergeben identische Ausgabebytes.

```bash
python3 -B tools/signing/test_bundle.py -v
```

Für den zusätzlichen Abgleich mit dem Originalprüfer die Variable `MORPHE_VERIFY_JAR` auf die [Desktop-2.7.0-Datei](https://github.com/MorpheApp/morphe-desktop/releases/download/v2.7.0/morphe-desktop-2.7.0-all.jar) setzen und JDK 21 verwenden. Der Test prüft deren fest hinterlegte SHA-256-Summe vor Ausführung. Alle Tests nutzen ausschließlich kurzlebige Testschlüssel. Sie prüfen unter anderem geänderte Nutzdaten, eine fehlende oder abgeschnittene Signatur, einen anderen Schlüssel und die Übereinstimmung der Versionsnummer.
