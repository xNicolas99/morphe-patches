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
        Factory first = Factory.probe(dir.getParent().toFile(), new StringBuilder());
        assert first != null;
        first.export(Files.newOutputStream(work.resolve("export.zip")));
        Files.write(dir.resolve("dynamic.lm"), binary);
        assert Factory.probe(dir.getParent().toFile(), new StringBuilder()) == null;
        Path packed = Files.createDirectory(work.resolve("packed"));
        try (ZipOutputStream zip = new ZipOutputStream(Files.newOutputStream(packed.resolve("de.apklm")))) {
            zip.putNextEntry(new ZipEntry("assets/config.xml"));
            zip.write(config.getBytes());
            zip.putNextEntry(new ZipEntry("assets/test.lm"));
            zip.write(binary);
            zip.putNextEntry(new ZipEntry("assets/small_lm/unused.dat"));
            zip.write(42);
        }
        Factory second = Factory.probe(packed.toFile(), new StringBuilder());
        assert second != null;
        second.export(Files.newOutputStream(work.resolve("factory.zip")));
        Path links = Files.createDirectory(work.resolve("outside"));
        Files.createSymbolicLink(links.resolve("de"), dir);
        assert Factory.probe(links.toFile(), new StringBuilder()) == null;
        System.out.println("Factory directory, packed model, personal data and link checks passed");
    }
}
