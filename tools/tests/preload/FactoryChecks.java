package org.ungoogled.honeyboardexport;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

public class FactoryChecks {
    public static void main(String[] args) throws Exception {
        Path work = Path.of(args[0]);
        Path dir = Files.createDirectories(work.resolve("dir/de"));
        byte[] binary = new byte[16384];
        binary[0] = 5;
        String config = "<Config><Version>1.3.8</Version></Config>";
        Files.writeString(dir.resolve("config.xml"), config);
        Files.write(dir.resolve("test.lm"), binary);
        Factory first = Factory.probe(dir.getParent().toFile(), new Factory.Scan());
        assert first != null;
        Factory.Scan twelve = new Factory.Scan();
        String[] noFolders = new String[6];
        for (int i = 0; i < noFolders.length; i++) noFolders[i] = work.resolve("absent" + i).toString();
        assert Factory.find(twelve, noFolders) == null;
        assert twelve.summary().contains("12 Suchorte") && twelve.details().lines().count() == 12;
        Factory.Scan bare = new Factory.Scan();
        assert Factory.find(bare, work.resolve("absent").toString(), work.resolve("dir").toString()) != null;
        assert bare.summary().contains("/dir/de");
        assert bare.details().indexOf("/dir/SwiftKey") < bare.details().indexOf("/absent  ·");
        Path indirect = Files.createDirectories(work.resolve("other/SwiftKey/de"));
        Files.writeString(indirect.resolve("config.xml"), config);
        Files.write(indirect.resolve("test.lm"), binary);
        Factory.Scan priority = new Factory.Scan();
        assert Factory.find(priority, work.resolve("dir").toString(), work.resolve("other").toString()) != null;
        assert priority.summary().contains("other/SwiftKey/de");
        Path blocked = Files.createDirectory(work.resolve("blocked"));
        Path variant = Files.createDirectories(work.resolve("variant/de_pp"));
        Factory.Scan errors = new Factory.Scan();
        var mode = Files.getPosixFilePermissions(blocked);
        try {
            Files.setPosixFilePermissions(blocked, java.util.Set.of());
            assert Factory.find(errors, blocked.toString(), variant.getParent().toString(),
                    work.resolve("absent").toString()) == null;
            assert errors.summary().contains("6 Suchorte");
            assert errors.summary().contains("de_pp gefunden");
            assert errors.details().contains("nicht sichtbar");
            if (!Files.isReadable(blocked)) assert errors.details().contains("Zugriff verweigert");
        } finally {
            Files.setPosixFilePermissions(blocked, mode);
        }
        System.out.println(errors.summary());
        first.export(Files.newOutputStream(work.resolve("export.zip")));
        Files.write(dir.resolve("dynamic.lm"), binary);
        assert Factory.probe(dir.getParent().toFile(), new Factory.Scan()) == null;
        Path packed = Files.createDirectory(work.resolve("packed"));
        try (ZipOutputStream zip = new ZipOutputStream(Files.newOutputStream(packed.resolve("de.apklm")))) {
            zip.putNextEntry(new ZipEntry("assets/config.xml"));
            zip.write(config.getBytes());
            zip.putNextEntry(new ZipEntry("assets/test.lm"));
            zip.write(binary);
            zip.putNextEntry(new ZipEntry("assets/small_lm/unused.dat"));
            zip.write(42);
        }
        Factory second = Factory.probe(packed.toFile(), new Factory.Scan());
        assert second != null;
        second.export(Files.newOutputStream(work.resolve("factory.zip")));
        Path links = Files.createDirectory(work.resolve("outside"));
        Files.createSymbolicLink(links.resolve("de"), dir);
        assert Factory.probe(links.toFile(), new Factory.Scan()) == null;
        System.out.println("Factory directory, packed model, personal data and link checks passed");
    }
}
