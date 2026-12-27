package org.ungoogled.samsungkeyboard;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;

public class PreloadChecks {
    private static void interruptedStage(Path work, Path assets) throws Exception {
        Path parent = Files.createDirectory(work.resolve("interrupt"));
        Path foreign = Files.createDirectory(parent.resolve("hb-work-123"));
        Path external = Files.writeString(work.resolve("outside.txt"), "preserve");
        Files.createSymbolicLink(foreign.resolve("input.zip"), external);
        Files.createFile(foreign.resolve(".owner"));
        Files.writeString(foreign.resolve(".entries"), "#hb-work-v1\ninput.zip\n");
        Path legacy = Files.writeString(parent.resolve("hb-456.zip"), "unknown");
        var executable = Path.of(System.getProperty("java.home"), "bin", "java");
        Process child = new ProcessBuilder(executable.toString(), "-ea", "-cp", System.getProperty("java.class.path"),
                PreloadChecks.class.getName(), work.toString(), "interrupt").redirectError(ProcessBuilder.Redirect.INHERIT).start();
        try {
            if (child.getInputStream().read() != 1) throw new AssertionError("Missing staging process");
            try (var own = new PackStore.Scratch(parent.toFile(), null)) {
                var unfinished = parent.toFile().listFiles(f -> f.getName().startsWith("hb-work-")
                        && !f.equals(foreign.toFile()) && !f.equals(own.data.getParentFile()));
                assert unfinished.length == 2;
                PackStore.Scratch.clean(parent.toFile());
                for (var dir : unfinished) assert dir.exists();
                child.getOutputStream().close();
                if (!child.waitFor(10, java.util.concurrent.TimeUnit.SECONDS) || child.exitValue() != 0)
                    throw new AssertionError("Staging process did not exit");
                for (var dir : unfinished) assert dir.exists();
                var installed = GermanPreload.stage(parent.toFile(), name -> Files.newInputStream(assets.resolve(name)));
                assert installed.isDirectory() && own.data.isFile();
                for (var dir : unfinished) assert !dir.exists();
                assert Files.isSymbolicLink(foreign.resolve("input.zip")) && Files.exists(external) && Files.exists(legacy);
                assert Files.exists(foreign.resolve(".entries"));
            }
        } finally {
            if (child.isAlive()) child.destroyForcibly();
        }
    }

    public static void main(String[] args) throws Exception {
        Path work = Path.of(args[0]);
        Path assets = work.resolve("assets");
        if (args.length > 1) {
            var parent = work.resolve("interrupt").toFile();
            var zip = new PackStore.Scratch(parent, null);
            Files.writeString(zip.data.toPath(), "archive");
            GermanPreload.stage(parent, name -> {
                if (name.equals("1.bin")) {
                    System.out.write(1);
                    System.out.flush();
                    System.in.read();
                    java.lang.ref.Reference.reachabilityFence(zip);
                    System.exit(0); // Simulate process death before either close() runs.
                }
                return Files.newInputStream(assets.resolve(name));
            });
            throw new AssertionError("Did not reach second part");
        }
        interruptedStage(work, assets);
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
        var tfAssets = work.resolve("tf-assets");
        GermanPreload.Assets tfSource = name -> Files.newInputStream(tfAssets.resolve(name));
        var tfRoot = GermanPreload.stage(parent, tfSource);
        assert !root.equals(tfRoot);
        assert !tfRoot.toPath().resolve("de").toFile().exists();
        try (var files = Files.walk(work.resolve("copy"))) {
            for (var file : files.filter(Files::isRegularFile).toList()) {
                assert Files.mismatch(file, tfRoot.toPath().resolve(work.resolve("copy").relativize(file))) == -1;
            }
        }
        String path = GermanPreload.supply(tfRoot);
        assert GermanPreload.locale(path, "de_tf", "de_tf").equals("de");
        assert GermanPreload.locale(path, "de_tf", "de").equals("de");
        assert GermanPreload.locale(path, "de_tf", "de_CH").equals("de_CH");
        assert GermanPreload.locale(path, "en_us_tf", "en_us_tf").equals("en_us_tf");
        assert GermanPreload.locale("/prism/", "de_tf", "de_tf").equals("de_tf");
        assert GermanPreload.locale(null, "de_tf", "de_tf").equals("de_tf");
        GermanPreload.supply(root);
        assert GermanPreload.locale(path, "de_tf", "de_tf").equals("de_tf");
        assert GermanPreload.stage(parent, tfSource).equals(tfRoot);
        var index = tfAssets.resolve("index");
        String good = Files.readString(index);
        assert good.startsWith("#packs-v1\n");
        for (var bad : new String[]{"../more.json", "a/b/more.json", "/more.json", "a\\more.json", "x/.",
                "a\u0000b", "é".repeat(121), "x".repeat(161), "test\nx", " x", "x ", "a.", "emoji_search/x y"}) {
            Files.writeString(index, good.replace("emoji_search/mock.first.json", bad));
            try {
                GermanPreload.stage(parent, tfSource);
                throw new AssertionError("Unexpected path " + bad);
            } catch (IOException expected) {
                assert parent.list().length == 2;
            }
        }
        Files.writeString(index, good);
        var pathCheck = Files.createDirectory(work.resolve("empty"));
        assert !GermanPreload.occupied(pathCheck.toFile());
        Files.writeString(pathCheck.resolve("data"), "original");
        assert GermanPreload.occupied(pathCheck.toFile());
        var cache = tfRoot.toPath().resolve("de_tf/emoji_search/sample.lm");
        Files.write(cache, new byte[]{1});
        var recovered = GermanPreload.stage(parent, tfSource);
        assert !recovered.equals(tfRoot);
        assert Files.size(cache) == 1;
        assert Files.size(recovered.toPath().resolve("de_tf/emoji_search/sample.lm")) == 320000;
        assert GermanPreload.stage(parent, tfSource).equals(recovered);
        var cachedConfig = recovered.toPath().resolve("de_tf/.config");
        Files.write(cachedConfig, new byte[982]);
        try {
            GermanPreload.stage(parent, tfSource);
            throw new AssertionError("Corrupt recovery copy accepted");
        } catch (IOException expected) {
            assert parent.list().length == 3;
        }
        GermanPreload.Assets multi = name -> Files.newInputStream(work.resolve("multi-assets").resolve(name));
        var all = GermanPreload.stage(parent, multi);
        String supplied = GermanPreload.supply(all);
        assert all.list().length == 3;
        assert GermanPreload.locale(supplied, "en_us_tf", "en_us_tf").equals("en_us");
        assert GermanPreload.locale(supplied, "de_tf", "de_tf").equals("de");
        assert GermanPreload.locale(supplied, "fr_tf", "fr_tf").equals("fr_tf");
        assert GermanPreload.locale(supplied, "es", "es").equals("es");
        assert Files.readString(all.toPath().resolve("en_us_tf/config.xml")).equals("<Version>2.0.1</Version>");
        assert Files.size(all.toPath().resolve("de_tf/emoji_search/.config")) == 696;
        var downloaded = Files.createDirectory(work.resolve("existing"));
        Files.writeString(Files.createDirectory(downloaded.resolve("de")).resolve("other"), "existing");
        Files.createDirectory(downloaded.resolve("es"));
        var only = GermanPreload.stage(parent, multi, downloaded.toFile());
        assert only.list().length == 2 && !only.toPath().resolve("de_tf").toFile().exists();
        assert Files.mismatch(only.toPath().resolve("en_us_tf/config.xml"), all.toPath().resolve("en_us_tf/config.xml")) == -1;
        assert Files.readString(downloaded.resolve("de/other")).equals("existing");
        Files.writeString(downloaded.resolve("es/config.xml"), "existing");
        Files.writeString(Files.createDirectory(downloaded.resolve("en_us_tf")).resolve("other"), "existing");
        assert GermanPreload.stage(parent, multi, downloaded.toFile()) == null;
        var trio = GermanPreload.stage(parent, name -> Files.newInputStream(work.resolve("trio-assets").resolve(name)));
        assert trio.list().length == 3;
        String pathTrio = GermanPreload.supply(trio);
        assert GermanPreload.locale(pathTrio, "ko", "ko").equals("ko");
        assert GermanPreload.locale(pathTrio, "en_us_tf", "en_us_tf").equals("en_us");
        assert GermanPreload.locale(pathTrio, "de_tf", "de_tf").equals("de");
        for (String folder : new String[]{"ko", "de_tf", "en_us_tf"}) {
            Path original = work.resolve(folder.equals("de_tf") ? "copy" : "firmware").resolve(folder);
            try (var files = Files.walk(original)) {
                for (Path file : files.filter(Files::isRegularFile).toList()) {
                    assert Files.mismatch(file, trio.toPath().resolve(folder).resolve(original.relativize(file))) == -1;
                }
            }
        }
        System.out.println("Korean, German and US English models staged byte for byte");
        var many = GermanPreload.stage(parent, name -> Files.newInputStream(work.resolve("catalog-assets").resolve(name)));
        assert many.list().length == 12;
        String batchPath = GermanPreload.supply(many);
        assert GermanPreload.locale(batchPath, "abn_tf", "abn_tf").equals("abn");
        assert GermanPreload.locale(batchPath, "satoc_tf", "satoc_tf").equals("satoc");
        assert GermanPreload.locale(batchPath, "gsw_ch", "gsw_ch").equals("gsw_ch");
        assert GermanPreload.locale("/prism/", "abn_tf", "abn_tf").equals("abn_tf");
        assert Files.size(many.toPath().resolve("gsw_ch/sample.vf")) == 1932871;
        assert Files.size(many.toPath().resolve("mnimt/meta.json")) == 2;
        assert !Files.exists(many.toPath().resolve("zz"));
        System.out.println("Catalog packs staged without losing region codes or mixing models");
        var current = GermanPreload.stage(parent, name -> Files.newInputStream(work.resolve("batch-assets").resolve(name)));
        assert current.list().length == 16;
        try (var files = Files.walk(work.resolve("current"))) {
            for (Path original : files.filter(Files::isRegularFile).toList()) {
                Path copy = current.toPath().resolve(work.resolve("current").relativize(original));
                assert Files.mismatch(original, copy) == -1 : copy;
            }
        }
        System.out.println("All 16 language folders staged with numbered parts and declared companion files intact");
        System.out.println("Multi-language staging, region lookup and per-language download precedence passed");
        System.out.println("TF model parts and nested metadata preserved. Locale mapping restricted to staged de_tf.");
    }
}
