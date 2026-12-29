package org.ungoogled.samsungkeyboard;

import org.ungoogled.honeyboardexport.EmojiFontFile;
import org.ungoogled.honeyboardexport.LanguagePackPolicy;

import java.io.*;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.channels.OverlappingFileLockException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.*;
import java.util.*;
import java.util.zip.*;

/**
 * Private snapshots. All names on disk are generated locally. A transaction first
 * checks the complete input, then atomically replaces one small table of contents.
 * No external archive entry is ever resolved as a path.
 */
public final class PackStore {
    public static final String FONT = "emoji.ttf";
    public static final String CATALOG = "honeyboard_manager/languages";
    private static final String MODELS = "assets/honeyboard_de/";
    private static final String EMOJI = "assets/honeyboard_emoji/emoji.ttf";
    private static final long MB = 1024L * 1024L;
    public static final long MAX_INPUT = 512 * MB;
    private static final int MAX_INDEX = 768 * 1024;
    private static final String INVALID = "Die Datei ist unvollständig oder kein unterstütztes Honeyboard-Paket.";
    private static final String LEASE = ".owner";
    // Never open a second channel to a local lease: closing it can release POSIX locks.
    private static final Set<File> ACTIVE = new HashSet<>();
    // Serializes changes of a library here. Its own lease does the same between processes.
    private static final Object LIBRARY = new Object();
    private final File dir;
    private final Set<String> catalog;

    public PackStore(File parent, Set<String> languages) {
        dir = new File(parent, "hb-library-v1");
        catalog = languages;
    }

    private static void require(boolean valid) throws IOException {
        if (!valid) throw new IOException(INVALID);
    }

    private static MessageDigest digest() {
        try { return MessageDigest.getInstance("SHA-256"); }
        catch (NoSuchAlgorithmException e) { throw new AssertionError(e); }
    }

    private static String hex(byte[] value) {
        StringBuilder text = new StringBuilder();
        for (byte b : value) {
            text.append(Character.forDigit((b & 255) >>> 4, 16));
            text.append(Character.forDigit(b & 15, 16));
        }
        return text.toString();
    }

    private static String folder(String name) {
        return name.equals(FONT) ? FONT : name.substring(0, name.indexOf('/'));
    }

    private static String key(String name) {
        return LanguagePackPolicy.base(folder(name));
    }

    private static String leaf(String name) {
        return name.substring(name.indexOf('/') + 1);
    }

    private static void checkName(String path) throws IOException {
        if (FONT.equals(path)) return;
        require(path.contains("/") && path.length() < 280);
        require(folder(path).matches("[a-z]{2,5}(_[a-z]{2})?(_tf)?"));
        require(LanguagePackPolicy.allowed(leaf(path), true));
    }

    private static final class Part {
        final String hash;
        final File file;
        Part(String hash, File file) {
            this.hash = hash;
            this.file = file;
        }
    }

    public static final class Snapshot {
        private final TreeMap<String, Part> parts = new TreeMap<>();
        public boolean hasFont() { return parts.containsKey(FONT); }
        public File font() { return hasFont() ? parts.get(FONT).file : null; }
        public boolean isEmpty() { return parts.isEmpty(); }
        public Map<String, Long> sizes() {
            TreeMap<String, Long> out = new TreeMap<>();
            for (Map.Entry<String, Part> e : parts.entrySet()) {
                String group = key(e.getKey());
                out.put(group, out.getOrDefault(group, 0L) + e.getValue().file.length());
            }
            return out;
        }
        private void limits() throws IOException {
            long total = 0;
            int count = 0;
            for (Map.Entry<String, Long> e : sizes().entrySet()) {
                if (FONT.equals(e.getKey())) continue;
                require(e.getValue() <= LanguagePackPolicy.MAX_MODEL);
                total += e.getValue();
                count++;
            }
            if (count > 32 || total > 384 * MB)
                throw new IOException("Bis zu 32 Sprachpakete und 384 MiB sind möglich. Die bisherige Auswahl bleibt erhalten.");
        }
        private byte[] index(boolean includeFont) {
            StringBuilder rows = new StringBuilder("#packs-v1\n");
            for (Map.Entry<String, Part> e : parts.entrySet()) {
                if (!includeFont && FONT.equals(e.getKey())) continue;
                rows.append(e.getValue().hash).append(' ').append(e.getKey()).append('\n');
            }
            return rows.toString().getBytes(StandardCharsets.UTF_8);
        }
        InputStream openModel(String name) throws IOException {
            if ("index".equals(name)) return new ByteArrayInputStream(index(false));
            require(name.matches("[0-9]{1,4}\\.bin"));
            int number = Integer.parseInt(name.substring(0, name.length() - 4));
            for (Map.Entry<String, Part> e : parts.entrySet()) {
                if (!FONT.equals(e.getKey()) && number-- == 0) return new FileInputStream(e.getValue().file);
            }
            throw new IOException(INVALID);
        }
        public void backup(OutputStream stream) throws IOException {
            require(!isEmpty());
            byte[] buf = new byte[65536];
            try (ZipOutputStream zip = new ZipOutputStream(new BufferedOutputStream(stream))) {
                zip.setLevel(1);
                for (Map.Entry<String, Part> e : parts.entrySet()) {
                    zip.putNextEntry(new ZipEntry(e.getKey()));
                    MessageDigest hash = digest();
                    try (InputStream input = new FileInputStream(e.getValue().file)) {
                        for (int n; (n = input.read(buf)) >= 0;) {
                            zip.write(buf, 0, n);
                            hash.update(buf, 0, n);
                        }
                    }
                    require(hex(hash.digest()).equals(e.getValue().hash));
                    zip.closeEntry();
                }
            }
        }
        public boolean same(Snapshot other) { return Arrays.equals(index(true), other.index(true)); }
    }

    private static Map<String,String> index(InputStream in) throws IOException {
        byte[] raw = in.readNBytes(MAX_INDEX + 1);
        require(raw.length <= MAX_INDEX);
        String[] rows = new String(raw, StandardCharsets.UTF_8).split("\n", -1);
        require(rows.length >= 2 && rows.length <= 2051 && "#packs-v1".equals(rows[0]) && rows[rows.length-1].isEmpty());
        Map<String,String> paths = new LinkedHashMap<>();
        for (int i = 1; i < rows.length - 1; i++) {
            String row = rows[i];
            require(row.length() > 65 && row.charAt(64) == ' ' && row.substring(0, 64).matches("[a-f0-9]{64}"));
            String path = row.substring(65);
            checkName(path);
            require(paths.put(path, row.substring(0,64)) == null);
        }
        return paths;
    }

    // null means no manager import yet. An explicitly empty snapshot overrides APK assets.
    public Snapshot current() throws IOException {
        File marker = new File(dir, "current");
        if (!marker.exists()) return null;
        Snapshot s = new Snapshot();
        try (InputStream in = new FileInputStream(marker)) {
            for (Map.Entry<String,String> row : index(in).entrySet()) {
                File f = new File(dir, row.getValue());
                require(f.isFile() && f.length() > 0 && !Files.isSymbolicLink(f.toPath()));
                s.parts.put(row.getKey(), new Part(row.getValue(), f));
            }
        }
        s.limits();
        return s;
    }

    private void save(Snapshot s) throws IOException {
        s.limits();
        byte[] rows = s.index(true);
        require(rows.length <= MAX_INDEX);
        File tmp = File.createTempFile("index-", ".tmp", dir);
        try {
            try (FileOutputStream stream = new FileOutputStream(tmp)) {
                stream.write(rows);
                stream.getFD().sync();
            }
            Files.move(tmp.toPath(), new File(dir, "current").toPath(),
                    StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } finally { tmp.delete(); }
    }

    public void remove(String id) throws IOException {
        synchronized (LIBRARY) {
            require(dir.isDirectory());
            try (FileChannel channel = lease(dir); FileLock ignored = channel.lock()) {
                Snapshot s = current();
                require(s != null && s.sizes().containsKey(id));
                s.parts.keySet().removeIf(path -> key(path).equals(id));
                save(s);
                collect(s);
            }
        }
    }

    private void collect(Snapshot keep) {
        HashSet<String> live = new HashSet<>();
        for (Part p : keep.parts.values()) live.add(p.hash);
        File[] list = dir.listFiles();
        if (list != null) for (File f : list)
            if (f.getName().matches("[a-f0-9]{64}") && !live.contains(f.getName())) f.delete();
    }

    // A process killed between moving the parts and writing the index leaves parts no
    // selection names. Without a readable index nothing can tell which parts those are.
    void collectUnused() {
        synchronized (LIBRARY) {
            if (!dir.isDirectory()) return;
            try (FileChannel channel = lease(dir); FileLock lock = channel.tryLock()) {
                Snapshot s = lock == null ? null : current();
                if (s != null) collect(s);
            } catch (IOException | RuntimeException ignored) {
                // Cleanup is optional.
            }
        }
    }

    // A failed download may leave an empty directory. Never replace or write into it.
    static boolean occupied(File file) {
        if (Files.isSymbolicLink(file.toPath())) return true;
        if (!file.exists()) return false;
        String[] entries = file.list();
        return entries == null || entries.length != 0;
    }

    private static FileChannel lease(File folder) throws IOException {
        return FileChannel.open(new File(folder, LEASE).toPath(), StandardOpenOption.CREATE,
                StandardOpenOption.WRITE, LinkOption.NOFOLLOW_LINKS);
    }

    // Both the manager's input ZIP and the preload tree can outlive a killed process.
    // Publish a private inventory only after acquiring the lock. Never infer ownership
    // from a filename or timestamp in the shared cache or no-backup directory.
    static final class Scratch implements AutoCloseable {
        private final File folder;
        private final FileChannel owner;
        final File data;

        Scratch(File parent, List<String> models) throws IOException {
            synchronized (ACTIVE) {
                folder = Files.createTempDirectory(parent.toPath(), "hb-work-").toFile().getCanonicalFile();
                data = new File(folder, models == null ? "input.zip" : "models");
                owner = lease(folder);
                try {
                    require(owner.tryLock() != null);
                    List<String> entries = new ArrayList<>();
                    entries.add("#hb-work-v1");
                    if (models == null) entries.add("input.zip");
                    else for (String line : models) entries.add("models/" + line.substring(65));
                    Files.write(new File(folder, ".entries").toPath(), entries, StandardCharsets.UTF_8,
                            StandardOpenOption.CREATE_NEW);
                    require(models == null ? data.createNewFile() : data.mkdir());
                    ACTIVE.add(folder);
                } catch (IOException | RuntimeException e) {
                    owner.close();
                    new File(folder, ".entries").delete();
                    new File(folder, LEASE).delete();
                    folder.delete();
                    throw e;
                }
            }
        }

        private static void discard(File folder) throws IOException {
            Path root = folder.toPath(), inventory = root.resolve(".entries");
            if (!Files.isRegularFile(inventory, LinkOption.NOFOLLOW_LINKS) || Files.size(inventory) > MAX_INDEX) return;
            List<String> entries = Files.readAllLines(inventory, StandardCharsets.UTF_8);
            if (entries.size() < 2 || entries.size() > 2049 || !"#hb-work-v1".equals(entries.get(0))) return;
            Set<String> files = new HashSet<>(), dirs = new HashSet<>();
            for (String name : entries.subList(1, entries.size())) {
                if (name.length() > 320 || (!name.equals("input.zip") && !name.startsWith("models/"))) return;
                files.add(name);
                for (int i = name.indexOf('/'); i >= 0; i = name.indexOf('/', i + 1)) dirs.add(name.substring(0, i));
            }
            // Validate the entire tree first. Only delete paths actually encountered,
            // never resolve a string read from the inventory against the filesystem.
            ArrayList<Path> owned = new ArrayList<>();
            try (java.util.stream.Stream<Path> walk = Files.walk(root, 4)) {
                Iterator<Path> it = walk.iterator();
                while (it.hasNext()) {
                    Path path = it.next();
                    String name = root.relativize(path).toString();
                    if (name.isEmpty() || name.equals(LEASE) || name.equals(".entries")) continue;
                    if (!(files.contains(name) && Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS))
                            && !(dirs.contains(name) && Files.isDirectory(path, LinkOption.NOFOLLOW_LINKS))) return;
                    owned.add(path);
                }
            }
            for (int i = owned.size() - 1; i >= 0; i--) Files.delete(owned.get(i));
            Files.delete(inventory);
            Files.delete(root.resolve(LEASE));
            Files.delete(root);
        }

        static void clean(File parent) {
            synchronized (ACTIVE) {
                File[] folders = parent.listFiles(f -> f.getName().matches("hb-work--?[0-9]+"));
                if (folders == null) return;
                for (File folder : folders) {
                    try {
                        if (!Files.isDirectory(folder.toPath(), LinkOption.NOFOLLOW_LINKS)
                                || ACTIVE.contains(folder.getCanonicalFile())
                                || !Files.isRegularFile(folder.toPath().resolve(".entries"), LinkOption.NOFOLLOW_LINKS)
                                || !Files.isRegularFile(folder.toPath().resolve(LEASE), LinkOption.NOFOLLOW_LINKS)) continue;
                        try (FileChannel channel = FileChannel.open(folder.toPath().resolve(LEASE),
                                StandardOpenOption.WRITE, LinkOption.NOFOLLOW_LINKS); FileLock lock = channel.tryLock()) {
                            if (lock != null) discard(folder);
                        }
                    } catch (IOException | UncheckedIOException | OverlappingFileLockException | SecurityException ignored) {}
                }
            }
        }

        @Override public void close() {
            synchronized (ACTIVE) {
                if (!ACTIVE.remove(folder)) return;
                try { discard(folder); }
                catch (IOException | UncheckedIOException | SecurityException ignored) {}
                finally { try { owner.close(); } catch (IOException ignored) {} }
            }
        }
    }

    void cleanAbandonedImports() {
        synchronized (ACTIVE) {
            File[] folders = dir.listFiles(f -> f.getName().matches("import--?[0-9]+"));
            if (folders == null) return;
            for (File folder : folders) {
                if (!Files.isDirectory(folder.toPath(), LinkOption.NOFOLLOW_LINKS)) continue;
                try {
                    if (ACTIVE.contains(folder.getCanonicalFile())) continue;
                    File[] parts = folder.listFiles(f -> !f.getName().equals(LEASE));
                    // A newly created directory has no parts until its owner holds the lock.
                    if (parts == null || parts.length == 0) continue;
                    boolean recognized = true;
                    for (File part : parts) {
                        if (!part.getName().matches("part--?[0-9]+\\.tmp") ||
                                !Files.isRegularFile(part.toPath(), LinkOption.NOFOLLOW_LINKS)) {
                            recognized = false;
                            break;
                        }
                    }
                    if (!recognized) continue;
                    try (FileChannel channel = lease(folder); FileLock lock = channel.tryLock()) {
                        if (lock == null) continue;
                        for (File part : parts) part.delete();
                        new File(folder, LEASE).delete();
                        folder.delete();
                    }
                } catch (IOException | OverlappingFileLockException | SecurityException ignored) {
                    // Cleanup is optional. Leave inaccessible or busy transactions alone.
                }
            }
        }
    }

    public final class Change implements AutoCloseable {
        public final Snapshot incoming = new Snapshot();
        private final File work;
        private final FileChannel owner;
        private Change() throws IOException {
            require(dir.isDirectory() || dir.mkdirs());
            cleanAbandonedImports();
            synchronized (ACTIVE) {
                work = Files.createTempDirectory(dir.toPath(), "import-").toFile().getCanonicalFile();
                owner = lease(work);
                try {
                    require(owner.tryLock() != null);
                    ACTIVE.add(work);
                } catch (IOException | RuntimeException e) {
                    owner.close();
                    throw e;
                }
            }
        }
        public void apply() throws IOException {
            commit(false);
        }
        // Only after the manager has confirmed a *replacement* of an unreadable library.
        void restoreDamaged() throws IOException {
            commit(true);
        }
        private Snapshot base(boolean restore) throws IOException {
            Snapshot existing;
            try {
                existing = current();
            } catch (IOException damaged) {
                if (!restore) throw damaged;
                return new Snapshot();
            }
            // A different activity may already have repaired the selection during preview.
            require(!restore);
            return existing == null ? new Snapshot() : existing;
        }
        private void commit(boolean restore) throws IOException {
            synchronized (LIBRARY) {
                require(!incoming.isEmpty() && work.isDirectory());
                try (FileChannel channel = lease(dir); FileLock ignored = channel.lock()) {
                    Snapshot combined = base(restore);
                    final Set<String> updates = incoming.sizes().keySet();
                    combined.parts.keySet().removeIf(path -> updates.contains(key(path)));
                    combined.parts.putAll(incoming.parts);
                    combined.limits();
                    move(combined);
                    collect(combined);
                }
            }
        }
        // On failure only take back parts that were not there before. A damaged library
        // keeps everything it had.
        private void move(Snapshot combined) throws IOException {
            List<File> added = new ArrayList<>();
            boolean saved = false;
            try {
                for (Part p : incoming.parts.values()) {
                    File target = new File(dir, p.hash);
                    boolean known = Files.exists(target.toPath(), LinkOption.NOFOLLOW_LINKS);
                    Files.move(p.file.toPath(), target.toPath(),
                            StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
                    if (!known) added.add(target);
                }
                save(combined);
                saved = true;
            } finally {
                if (!saved) for (File f : added) f.delete();
            }
        }
        @Override public void close() {
            synchronized (ACTIVE) {
                if (!ACTIVE.remove(work)) return;
                try {
                    File[] files = work.listFiles();
                    if (files != null) for (File f : files) f.delete();
                    work.delete();
                } finally {
                    try { owner.close(); } catch (IOException ignored) {}
                }
            }
        }
    }

    /** Reads only our public asset entries from a previously patched APK. Never runs its code. */
    public static boolean embedded(ZipFile zip) {
        return zip.getEntry("AndroidManifest.xml") != null &&
                (zip.getEntry(MODELS + "index") != null || zip.getEntry(EMOJI) != null);
    }

    public Change prepare(File file) throws IOException {
        require(file.isFile() && file.length() > 0 && file.length() <= MAX_INPUT);
        Change change = new Change();
        try {
            try (ZipFile zip = new ZipFile(file)) { unpack(zip, change); }
            return change;
        } catch (IOException | RuntimeException e) {
            change.close();
            throw e;
        }
    }

    private void unpack(ZipFile zip, Change change) throws IOException {
        Map<String,ZipEntry> entries = new LinkedHashMap<>();
        Map<String,String> expected = Collections.emptyMap();
        if (embedded(zip)) {
            ZipEntry list = zip.getEntry(MODELS + "index");
            if (list != null) {
                try (InputStream input = zip.getInputStream(list)) { expected = index(input); }
                int i = 0;
                for (String path : expected.keySet()) {
                    require(!path.equals(FONT));
                    entries.put(path, zip.getEntry(MODELS + (i++) + ".bin"));
                }
            }
            if (zip.getEntry(EMOJI) != null) entries.put(FONT, zip.getEntry(EMOJI));
        } else {
            if (zip.getEntry("AndroidManifest.xml") != null)
                throw new IOException("Diese APK enthält keine eingebetteten Pakete. Wähle die bisherige gepatchte Tastatur.");
            require(zip.size() <= 2049);
            Enumeration<? extends ZipEntry> files = zip.entries();
            while (files.hasMoreElements()) {
                ZipEntry entry = files.nextElement();
                String name = entry.getName();
                if (name.endsWith(".apk")) throw new IOException("Das ist eine Installations-ZIP. Wähle die Sicherung oder einen Export.");
                checkName(name);
                require(entries.put(name, entry) == null);
            }
        }
        require(entries.size() > 0 && entries.size() <= 2049);
        Set<String> names = new HashSet<>(), ids = new HashSet<>();
        Map<String,List<String>> groups = new TreeMap<>();
        long total = 0;
        for (Map.Entry<String,ZipEntry> pair : entries.entrySet()) {
            String path = pair.getKey();
            ZipEntry entry = pair.getValue();
            require(entry != null && !entry.isDirectory() && entry.getSize() > 0 &&
                    entry.getSize() <= LanguagePackPolicy.MAX_MODEL && names.add(path.toLowerCase(Locale.ROOT)));
            if (FONT.equals(path)) continue;
            total += entry.getSize();
            require(total <= 384 * MB);
            String group = folder(path);
            if (!groups.containsKey(group)) {
                require(ids.add(key(path)) && ids.size() <= 32 && LanguagePackPolicy.supported(group, catalog));
                groups.put(group, new ArrayList<>());
            }
            groups.get(group).add(leaf(path));
            // Same limits as in the patch and the exporters. LanguagePackPolicy.declared bounds what it reads of a .config.
            if (path.endsWith(".json") || path.endsWith("/config.xml"))
                require(entry.getSize() <= 65536);
        }
        Map<String, LanguagePackPolicy.BinaryCheck> probes = new HashMap<>();
        for (Map.Entry<String,List<String>> group : groups.entrySet()) {
            String id = group.getKey();
            List<String> paths = group.getValue();
            require(paths.size() >= 2 && paths.size() <= 64 && LanguagePackPolicy.problem(id, paths) == null);
            probes.put(id, new LanguagePackPolicy.BinaryCheck(id, paths));
        }
        byte[] buffer = new byte[65536];
        for (Map.Entry<String,ZipEntry> pair : entries.entrySet()) {
            String path = pair.getKey();
            ZipEntry entry = pair.getValue();
            File target = File.createTempFile("part-", ".tmp", change.work);
            long count = 0;
            boolean zero = false;
            CRC32 crc = new CRC32();
            MessageDigest hash = digest();
            try (InputStream in = zip.getInputStream(entry); FileOutputStream out = new FileOutputStream(target)) {
                int n;
                while ((n = in.readNBytes(buffer, 0, buffer.length)) != 0) {
                    require(count + n <= entry.getSize());
                    if (count == 0) require(!LanguagePackPolicy.blockedHeader(buffer, n));
                    if (!zero) for (int i = 0; i < n; i++) if (buffer[i] == 0) { zero = true; break; }
                    count += n;
                    hash.update(buffer, 0, n);
                    crc.update(buffer, 0, n);
                    out.write(buffer, 0, n);
                }
                out.getFD().sync();
            }
            require(count == entry.getSize() && crc.getValue() == entry.getCrc());
            String fingerprint = hex(hash.digest());
            if (expected.containsKey(path)) require(fingerprint.equals(expected.get(path)));
            if (path.equals(FONT)) {
                try (FileInputStream in = new FileInputStream(target)) {
                    EmojiFontFile.validate(in.getChannel().map(FileChannel.MapMode.READ_ONLY, 0, count));
                }
            } else {
                probes.get(folder(path)).observe(leaf(path), count, zero);
                if (leaf(path).equals("config.xml")) {
                    String xml = new String(Files.readAllBytes(target.toPath()), StandardCharsets.UTF_8);
                    require(!xml.contains("<!") && xml.matches("(?s).*<Version>\\s*[0-9]+(\\.[0-9]+)*\\s*</Version>.*"));
                }
            }
            change.incoming.parts.put(path, new Part(fingerprint, target));
        }
        change.incoming.limits();
        for (String id : groups.keySet()) {
            require(probes.get(id).problem() == null);
            for (String path : groups.get(id)) if (LanguagePackPolicy.companion(path)) {
                try (InputStream in = new FileInputStream(change.incoming.parts.get(id + "/.config").file)) {
                    require(LanguagePackPolicy.declared(path, in));
                }
            }
        }
    }
}
