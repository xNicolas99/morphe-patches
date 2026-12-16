package org.ungoogled.honeyboardexport;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.zip.ZipFile;

public final class TransferChecks {
    private static void sidecars(Path dir) throws IOException {
        for (String extension : new String[]{"config", "lm1", "lm2", "lm3", "json", "a.json", "b.json"})
            Files.writeString(dir.resolve(extension.equals("config") ? ".config" : "mock." + extension), "{}");
    }

    private static String rejected(Path root, String reason) throws Exception {
        var info = new StringBuilder();
        try {
            Factory.localBase(root.toFile(), "de_tf", info);
            throw new AssertionError("Unexpected export");
        } catch (IOException expected) {
            String report = info.toString();
            assert report.contains(reason) : report;
            assert !report.contains("secret") && !report.contains(root.toString()) : report;
            return report;
        }
    }

    private static void diagnostics(Path work) throws Exception {
        var root = Files.createDirectories(work.resolve("app/SwiftKey"));
        var de = Files.createDirectory(root.resolve("de_tf"));
        rejected(root, "Ordner ist leer");
        var model = de.resolve("secret.lm");
        Files.write(model, new byte[16384]);
        assert rejected(root, "config.xml fehlt").contains("1 × .lm · 16384 B");
        var xml = de.resolve("config.xml");
        Files.writeString(xml, "<Version>10 beta</Version>");
        rejected(root, "Versionsformat");
        Files.writeString(xml, "<Version>1.2</Version>");
        Files.writeString(model, "secret".repeat(1500));
        rejected(root, "Keine .lm-Datei ab 4096 B im Hauptordner enthält ein Nullbyte");
        Files.write(model, new byte[4095]);
        rejected(root, "Größte passende Datei zu klein (4095 B");
        Files.write(model, new byte[16384]);
        rejected(root, "Modellteil fehlt");
        sidecars(de);
        var sub = Files.createDirectory(de.resolve("emoji_search"));
        var extra = Files.writeString(sub.resolve("private.json"), "{}");
        rejected(root, "persönliche Daten");
        Files.delete(extra);
        extra = Files.createSymbolicLink(sub.resolve("words.lm2"), model);
        rejected(root, "Unterordner oder Verweis");
        Files.delete(extra);
        extra = Files.writeString(sub.resolve("secret.unknown"), "{}");
        assert rejected(root, "Unbekannter Dateityp .unknown in emoji_search").contains("1 × .unknown · 2 B");
        Files.delete(extra);
        Files.writeString(sub.resolve("metadata.json"), "{}");
        rejected(root, "Emoji-Suchmodell unvollständig");
        Files.writeString(sub.resolve(".config"), "{}");
        Files.write(sub.resolve("test.lm"), new byte[2048]);
        Files.delete(model);
        Files.write(sub.resolve("test.lm"), new byte[8192]);
        rejected(root, "Keine .lm-Datei im Hauptordner");
        Files.write(model, new byte[4096]);
        Path unusual = Files.writeString(de.resolve("secret file.lm"), "{}");
        rejected(root, "Dateiname mit .lm im Hauptordner unzulässig");
        Files.delete(unusual);
        Path hidden = Files.writeString(de.resolve(".secret"), "{}");
        rejected(root, "Unbekannter Dateityp im Hauptordner · Versteckte Datei");
        Files.delete(hidden);
        var alias = Files.createSymbolicLink(work.resolve("alias"), root.getParent());
        assert Factory.localBase(alias.resolve("SwiftKey").toFile(), "de_tf", new StringBuilder()) != null;
        var other = Files.createDirectory(work.resolve("other"));
        Files.createSymbolicLink(other.resolve("de_tf"), de);
        rejected(other, "Verknüpfter Sprachordner");
        Path symlink = Files.createSymbolicLink(de.resolve("secret.bin"), xml);
        rejected(root, "Unterordner oder Verweis");
        Files.delete(symlink);
        for (String invalid : new String[]{"dynamic.lm", "original.lm", "personal.lm", "user.bin"}) {
            Path file = Files.writeString(de.resolve(invalid), "secret");
            assert !rejected(root, "persönliche Daten").contains(invalid);
            Files.delete(file);
        }
        Files.writeString(de.resolve("secret.abc"), "secret");
        assert rejected(root, "Unbekannter Dateityp .abc im Hauptordner").contains("1 × .abc · 6 B");
        System.out.println("TF format diagnostics, redaction, app aliases and link rejection verified.");
    }

    public static void main(String[] args) throws Exception {
        var root = Path.of(args[0]);
        diagnostics(Files.createDirectory(root.resolve("diagnostics")));
        assert Factory.localBase(root.toFile(), "de", new StringBuilder()) == null;
        for (String id : new String[]{"de", "de_tf"}) {
            var dir = Files.createDirectory(root.resolve(id));
            Files.writeString(dir.resolve("config.xml"), "<Config><Version>3.1</Version></Config>");
            Files.write(dir.resolve("test.lm"), new byte[16384]);
            boolean tf = id.equals("de_tf");
            if (tf) {
                sidecars(dir);
                var nested = Files.createDirectory(dir.resolve("emoji_search"));
                Files.writeString(nested.resolve("x.json"), "{}");
                Files.writeString(nested.resolve(".config"), "{}");
                Files.write(nested.resolve("test.lm"), new byte[2048]);
            }
            Factory files = Factory.localBase(root.toFile(), id, new StringBuilder());
            var target = root.resolve(id + ".zip");
            files.export(Files.newOutputStream(target));
            try (var zip = new ZipFile(target.toFile())) {
                assert zip.size() == (tf ? 12 : 2);
                if (tf) {
                    assert zip.getEntry("de_tf/emoji_search/x.json") != null;
                    assert zip.getEntry("de_tf/.config") != null;
                    assert zip.getEntry("de_tf/emoji_search/.config") != null;
                    assert zip.getEntry("de_tf/mock.lm3") != null;
                }
                assert zip.getEntry(id + "/config.xml") != null;
                assert zip.getEntry(id + "/test.lm").getSize() == 16384;
            }
            Files.write(dir.resolve("dynamic.lm"), new byte[16384]);
            try {
                Factory.localBase(root.toFile(), id, new StringBuilder());
                throw new AssertionError("Learned data accepted");
            } catch (IOException expected) {}
        }
        for (String id : new String[]{"de_pp", "en", "../de", "de/..", "de_CH"}) {
            try {
                Factory.localBase(root.toFile(), id, new StringBuilder());
                throw new AssertionError("Invalid source accepted");
            } catch (IOException expected) {}
        }
        StartupTrace.use(root.toFile());
        StartupTrace.begin();
        DownloadStatus.answer("1");
        assert DownloadStatus.label().equals("Letzte Antwort des Samsung-Sprachdienstes · Code 1");
        DownloadStatus.answer("1004");
        DownloadStatus.failure(-18);
        assert DownloadStatus.label().contains("1004");
        DownloadStatus.answer("0");
        assert DownloadStatus.label().isEmpty();
        DownloadStatus.failure(-10);
        assert DownloadStatus.label().contains("Signatur");
        DownloadStatus.answer("1234secret");
        assert DownloadStatus.label().isEmpty();
        StartupTrace.begin();
        assert DownloadStatus.label().isEmpty();
        System.out.println("Both DE variants isolated, personal files and invalid paths rejected, numeric results verified.");
    }
}
