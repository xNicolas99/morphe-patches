package org.ungoogled.honeyboardexport;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.zip.ZipFile;

public final class TransferChecks {
    public static void main(String[] args) throws Exception {
        var root = Path.of(args[0]);
        assert Factory.localBase(root.toFile(), "de", new StringBuilder()) == null;
        for (String id : new String[]{"de", "de_tf"}) {
            var dir = Files.createDirectory(root.resolve(id));
            Files.writeString(dir.resolve("config.xml"), "<Config><Version>3.1</Version></Config>");
            Files.write(dir.resolve("test.lm"), new byte[16384]);
            Factory files = Factory.localBase(root.toFile(), id, new StringBuilder());
            var target = root.resolve(id + ".zip");
            files.export(Files.newOutputStream(target));
            try (var zip = new ZipFile(target.toFile())) {
                assert zip.size() == 2;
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
