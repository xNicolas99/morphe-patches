package org.ungoogled.samsungkeyboard;

import java.io.*;
import java.util.*;
import java.util.zip.*;
import java.nio.file.Files;
import org.ungoogled.honeyboardexport.LanguagePackPolicy;

public final class ManagerChecks {
    private static void auditAbandonedTransaction(File root, Set<String> catalog, File backup, String catalogPath)
            throws Exception {
        var library = root.toPath().resolve("hb-library-v1");
        var marker = library.resolve("current");
        byte[] before = Files.readAllBytes(marker);
        File executable = new File(System.getProperty("java.home"), "bin/java");
        Process child = new ProcessBuilder(executable.getPath(), "-ea", "-cp", System.getProperty("java.class.path"),
                ManagerChecks.class.getName(), root.getPath(), catalogPath, backup.getPath(), "--preview")
                .redirectError(ProcessBuilder.Redirect.INHERIT).start();
        PackStore store = new PackStore(root, catalog);
        try {
            if (child.getInputStream().read() != 1) throw new AssertionError("Preview missing");
            File[] held = library.toFile().listFiles(f -> f.getName().startsWith("import-"));
            assert held.length == 1;
            var stale = Files.createTempDirectory(library, "import-");
            Files.createTempFile(stale, "part-", ".tmp");
            var foreign = Files.createTempDirectory(library, "import-");
            var other = Files.createFile(foreign.resolve("other.txt"));
            var external = Files.createTempDirectory(root.toPath(), "external-");
            var externalPart = Files.createTempFile(external, "part-", ".tmp");
            Files.createSymbolicLink(library.resolve("import-123"), external);
            try (PackStore.Change live = store.prepare(backup)) {
                assert !Files.exists(stale);
                assert held[0].isDirectory();
                child.getOutputStream().close(); // Exit without closing the child's Change.
                if (!child.waitFor(10, java.util.concurrent.TimeUnit.SECONDS) || child.exitValue() != 0)
                    throw new AssertionError("Preview did not exit");
                assert held[0].isDirectory();
                new PackStore(root, catalog).cleanAbandonedImports();
                assert !held[0].exists();
                assert Files.exists(other) && Files.exists(externalPart);
                assert Arrays.equals(before, Files.readAllBytes(marker));
                live.incoming.backup(new ByteArrayOutputStream());
                live.apply();
            }
            assert Arrays.equals(before, Files.readAllBytes(marker));
        } finally {
            if (child.isAlive()) child.destroyForcibly();
        }
    }

    private static Set<String> parts(File library) {
        return new TreeSet<>(Arrays.asList(library.list((d, name) -> name.matches("[a-f0-9]{64}"))));
    }

    /** A commit that fails or is killed halfway leaves no unnamed model files behind. */
    private static void auditInterruptedCommit(File root, Set<String> catalog, File input, String catalogPath) throws Exception {
        File parent = Files.createDirectory(root.toPath().resolve("interrupted")).toFile();
        File library = new File(parent, "hb-library-v1");
        PackStore store = new PackStore(parent, catalog);
        // An index that cannot be replaced: the parts are moved, then writing it fails.
        assert new File(library, "current/keep").mkdirs();
        try (PackStore.Change tx = store.prepare(input)) {
            try { tx.restoreDamaged(); throw new AssertionError("Index written over a directory"); }
            catch (IOException expected) {}
        }
        assert parts(library).isEmpty() : parts(library);
        assert new File(library, "current/keep").isDirectory();
        Files.delete(library.toPath().resolve("current/keep"));
        Files.delete(library.toPath().resolve("current"));

        // Without a selection nothing says whose parts these are.
        var orphan = library.toPath().resolve("0".repeat(64));
        Files.write(orphan, new byte[9]);
        store.collectUnused();
        assert Files.exists(orphan);
        try (PackStore.Change tx = store.prepare(input)) { tx.apply(); }
        assert !Files.exists(orphan);
        Set<String> selected = parts(library);
        byte[] index = Files.readAllBytes(library.toPath().resolve("current"));

        Files.write(orphan, new byte[9]);
        File executable = new File(System.getProperty("java.home"), "bin/java");
        Process child = new ProcessBuilder(executable.getPath(), "-ea", "-cp", System.getProperty("java.class.path"),
                ManagerChecks.class.getName(), library.getPath(), catalogPath, input.getPath(), "--hold")
                .redirectError(ProcessBuilder.Redirect.INHERIT).start();
        try {
            if (child.getInputStream().read() != 1) throw new AssertionError("Library not held");
            store.collectUnused();
            assert Files.exists(orphan) : "Deleted during another process's change";
            child.getOutputStream().close();
            if (!child.waitFor(10, java.util.concurrent.TimeUnit.SECONDS)) throw new AssertionError("Holder did not exit");
        } finally {
            if (child.isAlive()) child.destroyForcibly();
        }
        store.collectUnused();
        assert !Files.exists(orphan) && parts(library).equals(selected);
        assert Arrays.equals(index, Files.readAllBytes(library.toPath().resolve("current")));
        Files.write(library.toPath().resolve("current"), new byte[]{1, 2, 3});
        store.collectUnused();
        assert parts(library).equals(selected) : "Parts of an unreadable selection deleted";
        System.out.println("Interrupted commits cleaned up, busy and unreadable libraries kept");
    }

    public static void main(String[] args) throws Exception {
        File root = new File(args[0]);
        if (args.length > 3 && "--hold".equals(args[3])) {
            try (var channel = java.nio.channels.FileChannel.open(root.toPath().resolve(".owner"),
                    java.nio.file.StandardOpenOption.CREATE, java.nio.file.StandardOpenOption.WRITE);
                 var lock = channel.lock()) {
                System.out.write(1);
                System.out.flush();
                System.in.read();
                assert lock.isValid();
            }
            return;
        }
        Set<String> catalog;
        try (FileInputStream in = new FileInputStream(args[1])) { catalog = LanguagePackPolicy.catalog(in); }
        PackStore store = new PackStore(root, catalog);
        if ("--preview".equals(args[3])) {
            PackStore.Change preview = store.prepare(new File(args[2]));
            System.out.write(1);
            System.out.flush();
            System.in.read();
            java.lang.ref.Reference.reachabilityFence(preview);
            return;
        }
        File saved = new File(root, "Honeyboard-Sicherung.zip");
        boolean device = args.length > 4;
        File first = new File(args[2]);
        try (PackStore.Change tx = store.prepare(first)) {
            System.out.println("Source " + tx.incoming.sizes());
            assert tx.incoming.hasFont() == device;
            try (FileOutputStream stream = new FileOutputStream(saved)) { tx.incoming.backup(stream); }
            try (PackStore.Change check = store.prepare(saved)) { assert check.incoming.same(tx.incoming); }
            tx.apply();
        }
        PackStore.Snapshot original = store.current();
        if (!device) {
            auditAbandonedTransaction(root, catalog, saved, args[1]);
            auditInterruptedCommit(root, catalog, saved, args[1]);
            // The same archive the exporter wrote and the patch accepts.
            try (PackStore.Change large = store.prepare(new File(root, "large-config.zip"))) {
                assert large.incoming.sizes().keySet().equals(Set.of("nl"));
            }
        }
        String id = original.sizes().keySet().iterator().next();
        store.remove(id);
        assert !store.current().sizes().containsKey(id);
        try (PackStore.Change restore = store.prepare(saved)) { restore.apply(); }
        assert new PackStore(root,catalog).current().same(original);
        try (PackStore.Change extra = store.prepare(new File(args[3]))) { extra.apply(); }
        System.out.println("Merged " + store.current().sizes());
        if (device) {
            assert store.current().hasFont();
            assert Arrays.equals(Files.readAllBytes(store.current().font().toPath()), Files.readAllBytes(new File(args[4]).toPath()));
            store.remove(PackStore.FONT);
            assert !store.current().hasFont();
            try (PackStore.Change change = store.prepare(new File(args[5]))) { change.apply(); }
            assert store.current().hasFont();
        }
        // Combine two independent batches. The 33rd language must fail atomically.
        Set<String> missing = new LinkedHashSet<>(catalog);
        missing.removeAll(store.current().sizes().keySet());
        missing.remove("emoji");
        Iterator<String> additional = missing.iterator();
        int remaining = 32 - store.current().sizes().size() + (store.current().hasFont() ? 1 : 0);
        for (int count : new int[]{remaining, 1}) {
            File archive = new File(root, "more.zip");
            try (ZipOutputStream zip = new ZipOutputStream(new FileOutputStream(archive))) {
                for (int i = 0; i < count; i++) {
                    String prefix = additional.next() + "/";
                    zip.putNextEntry(new ZipEntry(prefix + "config.xml"));
                    zip.write("<Version>1</Version>".getBytes(java.nio.charset.StandardCharsets.UTF_8));
                    zip.closeEntry();
                    zip.putNextEntry(new ZipEntry(prefix + "model.lm"));
                    zip.write(new byte[5000]);
                    zip.closeEntry();
                }
            }
            PackStore.Snapshot before = store.current();
            try (PackStore.Change tx = store.prepare(archive)) {
                if (count > 1) tx.apply();
                else {
                    try { tx.apply(); throw new AssertionError("33rd language accepted"); }
                    catch (IOException expected) { assert before.same(store.current()); }
                }
            }
        }
        PackStore.Snapshot intact = store.current();
        assert intact.sizes().size() == 32 + (intact.hasFont() ? 1 : 0);
        try (FileOutputStream stream = new FileOutputStream(saved)) { intact.backup(stream); }
        try (PackStore.Change check = store.prepare(saved)) { assert check.incoming.same(intact); }
        File preload = GermanPreload.stage(root, intact::openModel);
        assert preload.isDirectory() && !new File(preload, PackStore.FONT).exists();
        assert preload.list().length == intact.sizes().size() - (intact.hasFont() ? 1 : 0);
        for (File folder : preload.listFiles()) assert new File(folder, "config.xml").isFile();
        for (String invalid : new String[]{"../outside", "de_tf/dynamic.lm", "emoji.ttf", "de_tf/config.xml", "app.apk", "AndroidManifest.xml"}) {
            File bad = new File(root,"bad.zip");
            try (ZipOutputStream zip = new ZipOutputStream(new FileOutputStream(bad))) {
                zip.putNextEntry(new ZipEntry(invalid)); zip.write(new byte[5000]); zip.closeEntry();
            }
            try (PackStore.Change ignored = store.prepare(bad)) { throw new AssertionError(invalid); }
            catch (IOException expected) {}
            assert intact.same(store.current());
        }
        try (PackStore.Change cancel = store.prepare(first)) { assert !cancel.incoming.isEmpty(); }
        assert intact.same(store.current());
        for (String item : intact.sizes().keySet()) store.remove(item);
        assert store.current().isEmpty();
        System.out.println("Backup, merge, delete, cancellation, restore, input validation and reopening passed");
    }
}
