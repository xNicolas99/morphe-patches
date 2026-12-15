package org.ungoogled.samsungkeyboard;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;

public class PreloadChecks {
    public static void main(String[] args) throws Exception {
        Path work = Path.of(args[0]);
        Path assets = work.resolve("assets");
        var parent = Files.createDirectory(work.resolve("private")).toFile();
        GermanPreload.Assets source = name -> Files.newInputStream(assets.resolve(name));
        for (String bad : new String[]{"1.bin", "index"}) {
            Path file = assets.resolve(bad);
            byte[] original = Files.readAllBytes(file);
            Files.writeString(file, "../escape");
            try {
                GermanPreload.stage(parent, source);
                throw new AssertionError("Corrupt asset accepted");
            } catch (IOException expected) {
                assert parent.list().length == 0;
            } finally {
                Files.write(file, original);
            }
        }
        var root = GermanPreload.stage(parent, source);
        assert parent.list().length == 1;
        for (String file : new String[]{"de/test.lm", "de/config.xml"}) {
            assert Arrays.equals(Files.readAllBytes(root.toPath().resolve(file)), Files.readAllBytes(work.resolve("dir").resolve(file)));
        }
        assert GermanPreload.stage(parent, name -> {
            assert name.equals("index");
            return source.open(name);
        }).equals(root);
        assert parent.list().length == 1;
        System.out.println("Staged identical files, rejected corrupt data, reused private directory");
    }
}
