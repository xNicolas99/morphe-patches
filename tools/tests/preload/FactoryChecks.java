package org.ungoogled.honeyboardexport;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

public class FactoryChecks {
    public static void main(String[] args) throws Exception {
        Path work = Path.of(args[0]);
        // A small synthetic raw/language catalog. Unknown identifiers do not become scan targets.
        var ids = java.util.List.of("de","en_us","es","en_gb","fr","ko","abn","gsw_ch","satoc","mnimt",
                "lt","sw","hi","uk","is","et","ga","cy","af","gsw_fr","nrf_je","be","az",
                "bn","vi","nl","ar","tr","pl","ru","fr_fr","pt_br","id","it");
        var pairs = new java.util.ArrayList<String>();
        for (String id : ids) {
            var words = id.split("_");
            String region = words.length > 1 ? words[1].toUpperCase(java.util.Locale.ROOT) : "";
            pairs.add("{\"languageCode\":\"" + words[0] + "\", \"countryCode\":\"" + region + "\"}");
        }
        Path raw = Files.writeString(work.resolve("language.json"), "{\"language\":[" + String.join(",", pairs) + "]}");
        java.util.Set<String> catalog;
        try (var input = Files.newInputStream(raw)) { catalog = LanguagePackPolicy.catalog(input); }
        assert catalog.equals(new java.util.LinkedHashSet<>(ids));
        for (String invalid : java.util.List.of("zz", "de_tf_tf", "../de", "de_pp", "user", "de/..", "de_CH", "en_US"))
            assert !LanguagePackPolicy.supported(invalid, catalog);
        for (String invalid : java.util.List.of("{}", "{\"language\":[{\"languageCode\":\"../x\",\"countryCode\":\"\"}]}")) {
            try {
                LanguagePackPolicy.catalog(new java.io.ByteArrayInputStream(invalid.getBytes()));
                throw new AssertionError("Invalid catalog accepted");
            } catch (java.io.IOException expected) {}
        }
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
        Path prism = Files.createDirectories(work.resolve("prism/sipdb/SwiftKey"));
        Files.createDirectory(prism.resolve("en_us"));
        Files.writeString(prism.resolve("de_CH.apklm"), "not German base");
        Files.writeString(prism.resolve("dynamic.lm"), "private");
        Files.writeString(prism.resolve("unknown.abc"), "never display file contents");
        Files.writeString(prism.resolve("bad\nfile"), "ignored");
        Factory.Scan listed = new Factory.Scan();
        assert Factory.find(listed, prism.getParent().toString()) == null;
        assert listed.inventory().contains("SwiftKey") && listed.inventory().contains("de_CH.apklm");
        assert listed.inventory().contains("en_us") && listed.inventory().contains("unknown.abc");
        assert !listed.inventory().contains("never display") && !listed.inventory().contains("dynamic");
        assert !listed.inventory().contains("bad");
        Files.copy(packed.resolve("de.apklm"), prism.resolve("de-DE.APKLM"));
        Factory.Scan alias = new Factory.Scan();
        Factory fromAlias = Factory.find(alias, prism.getParent().toString());
        assert fromAlias != null && alias.summary().contains("de-DE.APKLM");
        fromAlias.export(Files.newOutputStream(work.resolve("alias.zip")));
        Path base = Files.createDirectories(work.resolve("base/DE_de"));
        Files.writeString(base.resolve("config.xml"), config);
        Files.write(base.resolve("test.lm"), binary);
        assert Factory.find(new Factory.Scan(), base.getParent().toString()) != null;
        assert Factory.systemGerman(prism.resolve("de-DE.APKLM").toFile(), new Factory.Scan()) == null;
        Path links = Files.createDirectory(work.resolve("outside"));
        Files.createSymbolicLink(links.resolve("de"), dir);
        assert Factory.probe(links.toFile(), new Factory.Scan()) == null;
        System.out.println("Factory directory, packed model, personal data and link checks passed");
        // Only the sizes and top-level types observed on a Galaxy. All data is synthetic.
        Path tf = Files.createDirectories(work.resolve("copy/de_tf"));
        Files.writeString(tf.resolve("config.xml"), config + " ".repeat(162 - config.length()));
        for (String extension : new String[]{"config", "first.json", "second.json", "third.json"}) {
            int size = extension.equals("config") ? 982 : 478;
            Files.writeString(tf.resolve(extension.equals("config") ? ".config" : "mock." + extension), "{}" + " ".repeat(size - 2));
        }
        int[] sizes = {7503609, 857977, 168221, 275};
        for (int i = 0; i < sizes.length; i++) {
            Files.write(tf.resolve("sample.lm" + (i == 0 ? "" : i)), new byte[sizes[i]]);
        }
        var emoji = Files.createDirectory(tf.resolve("emoji_search"));
        Files.writeString(emoji.resolve(".config"), "{}" + " ".repeat(694));
        for (String id : new String[]{"first", "second", "third"})
            Files.writeString(emoji.resolve("mock." + id + ".json"), "{}" + " ".repeat(476));
        Files.write(emoji.resolve("sample.lm"), new byte[320000]);
        Files.write(emoji.resolve("other.lm"), new byte[328715]);
        Factory local = Factory.localBase(tf.getParent().toFile(), "de_tf", new StringBuilder());
        local.export(Files.newOutputStream(work.resolve("tf.zip")));
        Path firmware = Files.createDirectory(work.resolve("firmware"));
        Path us = firmware.resolve("en_us_tf");
        try (var files = Files.walk(tf)) {
            for (var entry : files.toList()) Files.copy(entry, us.resolve(tf.relativize(entry)));
        }
        Files.writeString(us.resolve("config.xml"), "<Version>2.0.1</Version>");
        Files.createDirectory(firmware.resolve("de"));
        Files.createDirectory(firmware.resolve("en_gb_tf"));
        Files.createSymbolicLink(firmware.resolve("fr_tf"), us);
        Files.createDirectory(firmware.resolve("not_a_language"));
        Path es = Files.createDirectory(firmware.resolve("es"));
        Files.writeString(es.resolve("config.xml"), config);
        Files.write(es.resolve("spanish.lm"), binary);
        LanguagePacks bundle = LanguagePacks.scan(catalog, tf.getParent().toFile(), firmware.toFile());
        assert bundle.choices.keySet().equals(java.util.Set.of("de","en_us","es"));
        assert bundle.factory.equals(java.util.Set.of("en_us","es"));
        assert bundle.rejected.containsKey("en_gb") && bundle.rejected.containsKey("fr");
        assert !bundle.rejected.containsKey("not_a_language");
        assert bundle.choices.get("de").size() == 9183505;
        Path engine = Files.createDirectories(work.resolve("engines/SwiftKey"));
        Files.createDirectories(engine.resolveSibling("Omron/ja_om"));
        Files.createDirectory(engine.resolveSibling("Xt9"));
        Files.createDirectory(engine.resolveSibling("SOGOUDB"));
        Files.createDirectory(engine.resolve("ko"));
        Files.createDirectory(engine.resolve("bg_tf"));
        Files.createDirectory(engine.resolve("private_words"));
        Files.createSymbolicLink(engine.resolve("lt_tf"), us);
        Files.createSymbolicLink(engine.resolve("pt_tf"), us);
        Files.writeString(engine.resolve("de_pp"), "private");
        LanguagePacks diagnostic = LanguagePacks.scan(catalog, tf.getParent().toFile(), engine.toFile());
        assert diagnostic.choices.keySet().equals(java.util.Set.of("de"));
        assert diagnostic.overview().contains("Koreanisch · Ordner ist leer.");
        assert diagnostic.overview().contains("Japanisch · Omron");
        assert diagnostic.overview().contains("SOGOUDB") && diagnostic.overview().contains("Xt9");
        assert diagnostic.report().contains("Bulgarisch");
        assert diagnostic.rejected.get("lt").contains("Verknüpfter Sprachordner.");
        assert !diagnostic.report().contains("Portugiesisch") && !diagnostic.report().contains("private");
        assert !diagnostic.report().contains(engine.toString());
        assert !diagnostic.overview().contains("private_words");
        System.out.println("Firmware, alternate engines and rejected languages reported without personal filenames");
        bundle.save(java.util.List.of("en_us", "de", "es"), Files.newOutputStream(work.resolve("multi.zip")));
        // The Galaxy reported only top-level types and aggregate sizes. The nested layout is a test case.
        Path ko = Files.createDirectory(firmware.resolve("ko"));
        Files.writeString(ko.resolve("config.xml"), config + " ".repeat(177 - config.length()));
        Files.writeString(ko.resolve(".config"), "{}" + " ".repeat(1831));
        for (String id : new String[]{"first", "second", "third"})
            Files.writeString(ko.resolve("mock." + id + ".json"), "{}" + " ".repeat(358));
        Files.write(ko.resolve("one.lm"), new byte[7000000]);
        Files.write(ko.resolve("two.lm"), new byte[988366]);
        Files.write(ko.resolve("sample.lm2"), new byte[272781]);
        Files.write(ko.resolve("sample.lm3"), new byte[285]);
        Files.write(ko.resolve("sample.vf"), new byte[1932871]);
        Factory korean = Factory.language(firmware.toFile(), "ko", catalog, new StringBuilder());
        assert korean.count() == 10 && korean.size() == 10197393;
        Path search = Files.createDirectory(ko.resolve("emoji_search"));
        Files.writeString(search.resolve(".config"), "{}");
        Files.write(search.resolve("emoji.lm"), binary);
        for (String extra : new String[]{"emoji_search/other.vf", "learned.json", "other.vf", "unsupported.xyz"}) {
            Path file = Files.write(ko.resolve(extra), binary);
            StringBuilder why = new StringBuilder();
            try {
                Factory.language(firmware.toFile(), "ko", catalog, why);
                throw new AssertionError("Unexpected Korean file " + extra);
            } catch (java.io.IOException expected) {
                assert why.toString().contains("In emoji_search") && !why.toString().contains(extra);
            }
            Files.delete(file);
        }
        Path unknown = Files.move(search, ko.resolve("unknown_folder"));
        var rejected = LanguagePacks.scan(catalog, tf.getParent().toFile(), firmware.toFile());
        assert rejected.rejected.get("ko").contains("Im Unterordner") && !rejected.report().contains("unknown_folder");
        assert !rejected.choices.containsKey("ko") && rejected.choices.containsKey("de");
        Files.move(unknown, search);
        for (String name : new String[]{"extra.dat", "emoji_intercept.bin", "emoji_coefficients.zlib", "lex.lm"})
            Files.write(us.resolve(name), new byte[200000]);
        var trio = LanguagePacks.scan(catalog, tf.getParent().toFile(), firmware.toFile());
        assert trio.choices.get("ko").count() == 12 && trio.choices.get("en_us").count() == 19;
        trio.save(java.util.List.of("ko"), Files.newOutputStream(work.resolve("korean.zip")));
        trio.save(java.util.List.of("de","en_us","ko"), Files.newOutputStream(work.resolve("trio.zip")));
        Path many = Files.createDirectory(work.resolve("many"));
        for (String id : java.util.List.of("abn_tf","gsw_ch","satoc_tf","mnimt","lt","sw","hi","uk","is","et","ga","cy","zz")) {
            if (id.endsWith("_tf") || id.equals("gsw_ch")) {
                Path template = id.endsWith("_tf") ? tf : ko;
                try (var files = Files.walk(template)) {
                    for (var entry : files.toList()) Files.copy(entry, many.resolve(id).resolve(template.relativize(entry)));
                }
            } else {
                Path language = Files.createDirectory(many.resolve(id));
                Files.writeString(language.resolve("config.xml"), config);
                Files.write(language.resolve("sample.lm"), binary);
                if (id.equals("mnimt")) {
                    Files.writeString(language.resolve(".config"), "{}");
                    Files.writeString(language.resolve("meta.json"), "{}");
                }
            }
        }
        var batch = LanguagePacks.scan(catalog, many.toFile());
        assert batch.choices.size() == 12 && !batch.choices.containsKey("zz");
        assert !batch.fits(java.util.List.of()) && batch.fits(batch.choices.keySet());
        assert !batch.fits(java.util.List.of("zz")) && !batch.fits(ids);
        batch.save(new java.util.ArrayList<>(batch.choices.keySet()), Files.newOutputStream(work.resolve("catalog.zip")));
        System.out.println("Catalog batch of 12 packs, including 3/5-letter and regional IDs passed");
        // The Galaxy reported file types, not filenames. The unclassified file is
        // represented by a synthetic, explicitly declared extensionless asset.
        Path current = Files.createDirectory(work.resolve("current"));
        for (String id : java.util.List.of("hi","bn","nl","vi","ar","pl","tr","ru","fr_fr","pt_br","id","it")) {
            Path folder = Files.createDirectory(current.resolve(id));
            Files.writeString(folder.resolve("config.xml"), config);
            if (java.util.List.of("ru","fr_fr","pt_br","id","it").contains(id)) {
                Files.write(folder.resolve("mock.lm"), binary);
                continue;
            }
            boolean extra = java.util.List.of("ar","pl","tr").contains(id);
            Files.writeString(folder.resolve(".config"), extra ? "{\"file\":\"table\"}" : "{}");
            for (int i = 0; i < 3; i++) Files.writeString(folder.resolve("data" + i + ".json"), "{}");
            if (extra) {
                Files.write(folder.resolve("table"), binary);
                Files.write(folder.resolve("mock.lm"), binary);
            }
            if (!extra || id.equals("tr")) Files.write(folder.resolve("mock.lm1"), new byte[2048]);
            if (!id.equals("vi")) Files.write(folder.resolve("mock.lm2"), new byte[2048]);
            Files.write(folder.resolve("mock.lm3"), new byte[278]);
            if (!extra || id.equals("tr")) Files.write(folder.resolve("second.lm3"), binary);
            if (id.equals("vi")) Files.write(folder.resolve("third.lm3"), new byte[350]);
            if (id.equals("ar")) {
                Files.write(folder.resolve("mock.bin"), binary);
                Files.write(folder.resolve("mock.vf"), binary);
            }
            if (!id.equals("nl")) {
                var emojiDir = Files.createDirectory(folder.resolve("emoji_search"));
                Files.writeString(emojiDir.resolve(".config"), "{}");
                Files.write(emojiDir.resolve("mock.lm"), binary);
            }
        }
        var combined = LanguagePacks.scan(catalog, current.toFile(), tf.getParent().toFile(), firmware.toFile());
        assert combined.choices.size() == 16 : combined.report();
        combined.save(new java.util.ArrayList<>(combined.choices.keySet()), Files.newOutputStream(work.resolve("batch-legacy.zip")));
        Path declaration = current.resolve("pl/.config");
        Path companion = current.resolve("pl/table");
        for (String wrong : new String[]{"{}", "\"table.lm\"", "\"table2\"", "\"dir/table\"",
                " ".repeat(65536) + "\"table\""}) {
            Files.writeString(declaration, wrong);
            var failure = LanguagePacks.scan(catalog, current.toFile());
            assert failure.rejected.get("pl").contains("nicht in .config bestätigt");
            assert !failure.report().contains("table");
        }
        Files.writeString(declaration, "{\"file\":\"table\"}");
        Files.writeString(companion, "a".repeat(8192));
        assert LanguagePacks.scan(catalog, current.toFile()).rejected.get("pl").contains("Binärprüfung");
        Files.write(companion, "dex\n".getBytes());
        assert LanguagePacks.scan(catalog, current.toFile()).rejected.get("pl").contains("Programm oder Archiv");
        Files.write(companion, binary);
        Path part = current.resolve("hi/second.lm3");
        Files.writeString(part, "words".repeat(4096));
        assert LanguagePacks.scan(catalog, current.toFile()).rejected.get("hi").contains("Kein nummerierter Modellteil");
        Files.write(part, binary);
        // "Sonstige" does not identify a particular suffix. Exercise several
        // synthetic name shapes that 2.4 rejected before checking the .config.
        var examples = java.util.Map.of("ar", "ar_SA.morph-table", "pl", "pl_PL.dictionaryfilter",
                "tr", "tr_TR.İstanbul model-2");
        var roles = java.util.Map.of("ar", "path", "pl", "vocab-filter", "tr", "bloom-filter");
        for (String id : examples.keySet()) {
            Path folder = current.resolve(id);
            String name = examples.get(id);
            Files.move(folder.resolve("table"), folder.resolve(name));
            for (String ref : new String[]{"\"note\":\"" + name + "\"", "\"path\":\"x/" + name + "\"",
                    "\"vocab-filter\":\"" + name + "_other\"", "\"path\":\"wrong\""}) {
                Files.writeString(folder.resolve(".config"), "{" + ref + "}");
                var invalid = LanguagePacks.scan(catalog, current.toFile());
                assert invalid.rejected.get(id).contains("nicht in .config bestätigt") : invalid.report();
                assert !invalid.report().contains(name) && !invalid.overview().contains(name);
            }
            String escaped = name.replace("İ", "\\u0130");
            Files.writeString(folder.resolve(".config"), "{\"models\":[{\"" + roles.get(id) + "\":\"" + escaped + "\"}]}");
        }
        for (String name : java.util.List.of("part.so", "part.db", ".env", "table.apk", "dynamic.morph-table",
                "../table", "x/y.morph-table", "x\\y.morph-table", "x..y.morph-table", "a\nb.morph-table",
                "é".repeat(121), "x".repeat(161), "part. ", " x.morph-table", "table.")) {
            assert !LanguagePackPolicy.companion(name) : name;
        }
        var confirmed = LanguagePacks.scan(catalog, current.toFile(), tf.getParent().toFile(), firmware.toFile());
        assert confirmed.choices.size() == 16 : confirmed.report();
        confirmed.save(new java.util.ArrayList<>(confirmed.choices.keySet()), Files.newOutputStream(work.resolve("batch.zip")));
        // The exporter, the patch and the manager accept the same .config sizes.
        Path large = Files.createDirectories(work.resolve("large/nl"));
        Files.writeString(large.resolve("config.xml"), config);
        Files.writeString(large.resolve(".config"), "{}" + " ".repeat(70000));
        Files.write(large.resolve("mock.lm"), binary);
        LanguagePacks.scan(catalog, large.getParent().toFile()).save(new java.util.ArrayList<>(java.util.List.of("nl")),
                Files.newOutputStream(work.resolve("large-config.zip")));
        System.out.println("Exact .config references, compound suffixes and escaped UTF-8 filenames passed");
        System.out.println("16 packs exported. Numbered-only variants, metadata binding and emoji isolation passed");
        System.out.println("Korean .vf export, nested diagnostics and DE/US/KO selection passed");
        for (var invalid : java.util.List.of(java.util.List.<String>of(), java.util.List.of("de","de"), java.util.List.of("de","fr"))) {
            try {
                bundle.save(invalid, new java.io.ByteArrayOutputStream());
                throw new AssertionError("Wrong selection");
            } catch (java.io.IOException expected) {}
        }
        Files.writeString(es.resolve("learned.json"), "private");
        try {
            bundle.save(java.util.List.of("es"), new java.io.ByteArrayOutputStream());
            throw new AssertionError("Files changed since validation");
        } catch (java.io.IOException expected) {}
        System.out.println("Local DE and firmware US/ES combined, duplicates and personal data rejected");
    }
}
