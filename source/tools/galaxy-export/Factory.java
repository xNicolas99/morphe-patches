package org.ungoogled.honeyboardexport;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.AccessDeniedException;
import java.nio.file.DirectoryStream;
import java.nio.file.DirectoryIteratorException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.Arrays;
import java.util.Enumeration;
import java.util.LinkedHashSet;
import java.util.TreeSet;
import java.util.regex.Pattern;
import java.util.Locale;
import java.util.TreeMap;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;

/** Read-only factory paths from Honeyboard 594075400. Never open private user files or downloaded APKs. */
final class Factory {
    private static final String[] ROOTS = {"/prism/sipdb", "/product/sipdb", "/odm/sipdb",
            "/odm/omc/sipdb", "/system/omc/sipdb", "/system/T9DB"};
    private static final long LIMIT = 96L * 1024 * 1024;
    private static final String BAD = "Das Werksmodell hat ein anderes Format.";
    private static final Pattern BASE_NAME = Pattern.compile(
            "(?i)(?:com\\.sec\\.android\\.lm\\.swiftkey\\.)?de(?:[-_]de)?(?:\\.apklm)?");
    private static final Pattern ALT_NAME = Pattern.compile("(?i)de_(?:tf|pp)(?:\\.apklm)?");
    private static final Pattern DISPLAY_NAME = Pattern.compile("[a-zA-Z0-9_][a-zA-Z0-9._+-]{0,80}");
    private final File source;
    private final boolean packed;
    // Language and region pairs present in Honeyboard 594075400. Match the importer.
    static final String LANGUAGES = "de de_ch en_us en_gb en_au en_ca en_in es es_es es_us es_la es_mx fr fr_ca fr_fr fr_be fr_ch it it_ch nl nl_be pt pt_pt pt_br pl tr ro cs hr hu da nb fi sk sv el uk ru id vi he ar th ko";
    private long size;
    private int count;
    private String pack = "de";
    long size() { return size; }
    int count() { return count; }
    String pack() { return pack; }

    static String base(String folder) {
        return folder.endsWith("_tf") ? folder.substring(0, folder.length() - 3) : folder;
    }

    static boolean supports(String folder) {
        return folder.matches("[a-z]{2}(_[a-z]{2})?(_tf)?") &&
                (" " + LANGUAGES + " ").contains(" " + base(folder) + " ");
    }

    static File[] firmware() {
        File[] dirs = new File[ROOTS.length];
        for (int i = 0; i < ROOTS.length; i++) dirs[i] = new File(ROOTS[i], "SwiftKey");
        return dirs;
    }

    private Factory(File path, boolean packed) {
        this.source = path;
        this.packed = packed;
    }

    static final class Scan {
        private int checked, hidden, denied, empty, unknown;
        private final StringBuilder notes = new StringBuilder();
        private final StringBuilder paths = new StringBuilder();
        private final StringBuilder inventory = new StringBuilder();
        private String success;

        // Only immediate entries from the fixed firmware directories. No user storage, no file contents.
        private void record(File dir, TreeSet<String> names, int count) {
            inventory.append(dir.getPath()).append("  ·  ").append(count).append(count == 1 ? " Eintrag" : " Einträge").append("\n");
            if (!names.isEmpty()) inventory.append(String.join(", ", names)).append("\n");
            if (count > names.size()) inventory.append("Weitere Einträge ausgeblendet.\n");
            inventory.append("\n");
        }

        String inventory() { return inventory.toString().trim(); }

        String summary() {
            if (success != null) return success;
            String result = checked + " Suchorte geprüft\n" +
                    empty + " lesbar, kein passendes DE-Paket\n" +
                    hidden + " nicht sichtbar oder nicht vorhanden\n" +
                    denied + " mit verweigertem Zugriff";
            if (unknown > 0) result += "\n" + unknown + " weitere Lesefehler";
            if (notes.length() > 0) result += "\n\n" + notes.toString().trim();
            return result;
        }

        String details() { return paths.toString().trim(); }
    }

    // Honeyboard 594075400 builds 2 * roots.length entries in to.b.b("SwiftKey/", "").
    // The second half contains the bare roots, in the same order as the first.
    static Factory find(Scan scan) { return find(scan, ROOTS); }

    static Factory find(Scan scan, String... roots) {
        for (String suffix : new String[]{"/SwiftKey", ""}) {
            for (String root : roots) {
                Factory candidate = probe(new File(root + suffix), scan);
                if (candidate != null) return candidate;
            }
        }
        return null;
    }

    static Factory probe(File dir, Scan scan) {
        scan.checked++;
        scan.paths.append(dir.getPath()).append("  ·  ");
        boolean blocked = false, error = false;
        // A directory may permit a known path even if its listing is denied. Retain the
        // original lookups and only add exact, supported aliases from visible entries.
        LinkedHashSet<String> candidates = new LinkedHashSet<>(Arrays.asList(
                "de", "de.apklm", "de_tf", "de_tf.apklm", "de_pp", "de_pp.apklm"));
        try (DirectoryStream<Path> entries = Files.newDirectoryStream(dir.toPath())) {
            TreeSet<String> visible = new TreeSet<>();
            int count = 0;
            for (Path entry : entries) {
                String name = entry.getFileName().toString();
                count++;
                if (BASE_NAME.matcher(name).matches() || ALT_NAME.matcher(name).matches()) {
                    if (candidates.size() < 32) candidates.add(name);
                }
                if (!DISPLAY_NAME.matcher(name).matches() || name.contains("..")) continue;
                String lower = name.toLowerCase(Locale.ROOT);
                if (lower.contains("dynamic") || lower.contains("learned") || lower.contains("personal")) continue;
                visible.add(name);
                if (visible.size() > 96) visible.pollLast();
            }
            scan.record(dir, visible, count);
        } catch (NoSuchFileException absent) {
            scan.hidden++;
            scan.paths.append("nicht sichtbar\n");
            return null;
        } catch (AccessDeniedException | SecurityException denied) {
            blocked = true;
        } catch (DirectoryIteratorException | IOException other) {
            error = true;
        }
        for (String name : candidates) {
            File path = new File(dir, name);
            boolean archive = name.toLowerCase(Locale.ROOT).endsWith(".apklm");
            try {
                BasicFileAttributes attrs = Files.readAttributes(path.toPath(), BasicFileAttributes.class,
                        LinkOption.NOFOLLOW_LINKS);
                if (attrs.isSymbolicLink() || !(archive ? attrs.isRegularFile() : attrs.isDirectory())) {
                    scan.notes.append(name).append(" hat einen unerwarteten Dateityp.\n");
                    continue;
                }
                if (ALT_NAME.matcher(name).matches()) {
                    scan.notes.append(name).append(" gefunden. Variante noch nicht unterstützt.\n");
                    continue;
                }
                if (!path.canRead()) {
                    blocked = true;
                    continue;
                }
                Factory result = new Factory(path, archive);
                StringBuilder info = new StringBuilder();
                try {
                    result.process(null, info);
                } catch (AccessDeniedException | SecurityException denied) {
                    blocked = true;
                    continue;
                } catch (IOException | RuntimeException unsuitable) {
                    scan.notes.append(name).append(" gefunden. Format oder Inhalt nicht lesbar.\n").append(info);
                    continue;
                }
                scan.success = path.getPath() + "\n" + info.toString().trim();
                scan.paths.append("Treffer\n");
                return result;
            } catch (NoSuchFileException absent) {
                // This candidate is absent or not visible to this process.
            } catch (AccessDeniedException | SecurityException denied) {
                blocked = true;
            } catch (IOException other) {
                error = true;
            }
        }
        if (blocked) {
            scan.denied++;
            scan.paths.append("Zugriff verweigert\n");
        } else if (error) {
            scan.unknown++;
            scan.paths.append("Lesefehler\n");
        } else {
            scan.empty++;
            scan.paths.append("kein passendes Paket\n");
        }
        return null;
    }

    /** Called only for a separately installed, read-only German factory package. */
    static Factory systemGerman(File apk, Scan scan) {
        try {
            String canonical = apk.getCanonicalPath();
            if (!canonical.matches("/(system|system_ext|product|odm|vendor)/(priv-app|app)/.+[.]apk")) return null;
            Factory result = new Factory(new File(canonical), true);
            StringBuilder info = new StringBuilder();
            result.process(null, info);
            scan.success = "Separates deutsches Werkspaket\n" + info.toString().trim();
            return result;
        } catch (IOException | RuntimeException e) {
            scan.notes.append("Separates Werkspaket gefunden. Format oder Inhalt nicht lesbar.\n");
            return null;
        }
    }

    // Only the separate Galaxy test build calls this with its own Context.getDir("SwiftKey", 0).
    static Factory localBase(File root, String name, StringBuilder info) throws IOException {
        if (!"de".equals(name) && !"de_tf".equals(name)) throw new IOException(BAD);
        return language(root, name, info);
    }

    static Factory language(File root, String name, StringBuilder info) throws IOException {
        if (!supports(name)) throw new IOException(BAD);
        // Android may alias an ancestor of the private app directory. Resolve that
        // ancestor only, never follow a link at the SwiftKey or language boundary.
        if (Files.isSymbolicLink(root.toPath())) throw rejected(info, "Verknüpfter Stammordner.");
        File file = new File(root.getCanonicalFile(), name);
        if (Files.isSymbolicLink(file.toPath())) throw rejected(info, "Verknüpfter Sprachordner.");
        if (!file.isDirectory()) {
            if (file.exists()) throw rejected(info, "Kein Sprachordner.");
            return null;
        }
        Factory result = new Factory(file, false);
        result.pack = name;
        try {
            result.process(null, info);
        } catch (IOException failure) {
            if (info.length() == 0) info.append("Lesefehler.\n");
            try {
                inventory(file, info);
            } catch (IOException | RuntimeException ignored) {
                info.append("Dateiübersicht nicht lesbar.\n");
            }
            throw failure;
        }
        return result;
    }

    private static IOException rejected(StringBuilder report, String reason) {
        report.append(reason).append('\n');
        return new IOException(BAD);
    }

    // No contents, paths or basenames in the diagnostic. Count at most one level of metadata.
    private static void inventory(File dir, StringBuilder report) throws IOException {
        inventory(dir, report, dir.getName().endsWith("_tf") || dir.getName().equals("ko"));
    }

    private static void inventory(File dir, StringBuilder report, boolean nested) throws IOException {
        if (!dir.getCanonicalFile().equals(dir)) return;
        TreeMap<String, long[]> totals = new TreeMap<>();
        File sub = null;
        int count = 0;
        try (DirectoryStream<Path> entries = Files.newDirectoryStream(dir.toPath())) {
            for (Path path : entries) {
                if (count == 64) {
                    report.append("Mehr als 64 Einträge.\n");
                    break;
                }
                count++;
                String name = path.getFileName().toString();
                BasicFileAttributes attr = Files.readAttributes(path, BasicFileAttributes.class, LinkOption.NOFOLLOW_LINKS);
                String type;
                if (attr.isDirectory()) {
                    type = "Unterordner";
                    if (nested && safeFolder(name)) sub = path.toFile();
                }
                else if (!attr.isRegularFile()) type = "Verweis oder Sonderdatei";
                else if (personal(name)) type = "Ausgeschlossene Datei";
                else if (name.equals("config.xml")) type = "config.xml";
                else if (name.equals(".config")) type = ".config (Punktdatei)";
                else {
                    int dot = name.lastIndexOf('.');
                    String extension = dot < 0 ? "" : name.substring(dot + 1);
                    type = extension.matches("[a-zA-Z0-9]{1,10}") ? "." + extension : "Sonstige";
                }
                long[] stats = totals.computeIfAbsent(type, ignored -> new long[2]);
                stats[0]++;
                if (attr.isRegularFile()) stats[1] += attr.size();
            }
        }
        int rows = 0;
        for (String type : totals.keySet()) {
            if (++rows > 12) { report.append("Weitere Dateitypen …\n"); break; }
            long[] stats = totals.get(type);
            report.append(stats[0]).append(" × ").append(type).append(" · ").append(stats[1]).append(" B\n");
        }
        if (sub != null) {
            report.append(sub.getName().equals("emoji_search") ? "In emoji_search\n" : "Im Unterordner\n");
            inventory(sub, report, false);
        }
    }

    private static boolean personal(String name) {
        String lower = name.toLowerCase(Locale.ROOT);
        return lower.contains("dynamic") || lower.contains("learned") || lower.contains("personal")
                || lower.contains("user") || lower.contains("history") || lower.contains("backup")
                || lower.contains("original.lm") || lower.contains("account") || lower.contains("private");
    }

    private static boolean safeFolder(String name) {
        return name.matches("[A-Za-z0-9_-][A-Za-z0-9._+-]{0,63}") && !name.contains("..") && !personal(name);
    }

    private static void collect(TreeMap<String, ZipEntry> files, File dir, boolean extended, boolean korean, String prefix,
                                StringBuilder report) throws IOException {
        if (!dir.getCanonicalFile().equals(dir)) throw rejected(report, "Unerwarteter Ordnerpfad.");
        String[] names = dir.list();
        if (names == null) throw rejected(report, "Ordner nicht lesbar.");
        if (names.length == 0 && prefix.isEmpty()) throw rejected(report, "Ordner ist leer.");
        if (names.length > 65) throw rejected(report, "Dateilimit erreicht.");
        Arrays.sort(names);
        int folders = 0;
        for (String name : names) {
            File child = new File(dir, name);
            BasicFileAttributes attr = Files.readAttributes(child.toPath(), BasicFileAttributes.class,
                    LinkOption.NOFOLLOW_LINKS);
            if (attr.isDirectory() && extended && prefix.isEmpty() && safeFolder(name)) {
                if (!name.equals("emoji_search")) throw rejected(report, "Unbekannter Modellunterordner.");
                if (++folders > 1) throw rejected(report, "Mehrere Modellunterordner.");
                collect(files, child, true, false, name + "/", report);
                continue;
            }
            if (!attr.isRegularFile()) throw rejected(report, "Unterordner oder Verweis im Paket.");
            if (extended && name.endsWith(".json") && attr.size() > 65536)
                throw rejected(report, "JSON-Metadaten größer als 64 KiB.");
            add(files, prefix + name, null, report, extended, korean);
        }
    }

    void export(OutputStream dest) throws IOException {
        try (ZipOutputStream zip = new ZipOutputStream(dest)) {
            process(zip, new StringBuilder());
        }
    }

    void append(ZipOutputStream zip) throws IOException {
        long expected = size;
        int expectedCount = count;
        process(zip, new StringBuilder());
        if (size != expected || count != expectedCount) throw new IOException(BAD);
    }

    private void process(ZipOutputStream dest, StringBuilder report) throws IOException {
        if (!source.getCanonicalFile().equals(source)) throw rejected(report, "Unerwarteter Ordnerpfad.");
        TreeMap<String, ZipEntry> files = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        if (packed && (source.length() > LIMIT || !source.isFile())) throw new IOException(BAD);
        // The Korean firmware package can use .vf instead of the usual TF layout.
        // Do not change validation for flat packs, including older Korean packages.
        boolean korean = false;
        if (!packed && pack.equals("ko")) {
            String[] vf = source.list((dir, name) -> name.endsWith(".vf"));
            if (vf == null) throw rejected(report, "Ordner nicht lesbar.");
            if (vf.length > 1) throw rejected(report, "Mehrere .vf-Dateien.");
            korean = vf.length == 1;
        }
        boolean extended = !packed && (pack.endsWith("_tf") || korean);
        try (ZipFile apk = packed ? new ZipFile(source) : null) {
            if (packed) {
                Enumeration<? extends ZipEntry> entries = apk.entries();
                while (entries.hasMoreElements()) {
                    ZipEntry entry = entries.nextElement();
                    String name = entry.getName();
                    if (entry.isDirectory() || !name.startsWith("assets/") ||
                            name.startsWith("assets/origin_lm/") || name.startsWith("assets/small_lm/")) continue;
                    add(files, name.substring(7), entry, report, false, false);
                }
            } else {
                collect(files, source, extended, korean, "", report);
            }
            if (!files.keySet().stream().anyMatch("config.xml"::equals)) throw rejected(report, "config.xml fehlt.");
            if (files.size() < 2) throw rejected(report, "Nur config.xml vorhanden.");
            byte[] buffer = new byte[32768];
            long remaining = LIMIT;
            boolean binary = false;
            for (String name : files.keySet()) {
                File file = new File(source, name);
                if (!packed && (!file.isFile() || !file.getCanonicalFile().equals(file))) throw new IOException(BAD);
                boolean config = name.equals("config.xml");
                ByteArrayOutputStream xml = new ByteArrayOutputStream();
                if (dest != null) dest.putNextEntry(new ZipEntry((pack + "/") + name));
                int total = 0;
                boolean zero = false;
                try (InputStream input = packed ? apk.getInputStream(files.get(name)) : new FileInputStream(file)) {
                    for (int n; (n = input.read(buffer)) != -1;) {
                        remaining -= n;
                        total += n;
                        if (remaining < 0) throw rejected(report, "Paket größer als 96 MiB.");
                        if (config && total > 65536) throw rejected(report, "config.xml größer als 64 KiB.");
                        if (config) xml.write(buffer, 0, n);
                        else for (int i = 0; i < n && !zero; i++) zero = buffer[i] == 0;
                        if (dest != null) dest.write(buffer, 0, n);
                    }
                }
                if (total == 0) throw rejected(report, config ? "config.xml ist leer." : "Leere Modelldatei.");
                if (config) {
                    String text = xml.toString("UTF-8");
                    if (text.contains("<!")) throw rejected(report, "XML enthält eine Deklaration oder einen Kommentar.");
                    if (!text.contains("<Version>")) throw rejected(report, "Versionselement fehlt in config.xml.");
                    if (!text.matches("(?s).*<Version>\\s*[0-9]+(\\.[0-9]+)*\\s*</Version>.*"))
                        throw rejected(report, "Abweichendes Versionsformat in config.xml.");
                }
                binary |= !config && total >= 4096 && zero && (!extended
                        || name.endsWith(".lm") && name.indexOf('/') < 0);
                if (dest != null) dest.closeEntry();
            }
            if (!binary) throw rejected(report, "Keine Binärdatei ab 4096 B mit Nullbyte.");
            if (extended) {
                if (korean && (files.keySet().stream().noneMatch(".config"::equals)
                        || files.keySet().stream().filter(n -> n.indexOf('/') < 0 && n.endsWith(".lm")).count() < 2
                        || files.keySet().stream().filter(n -> n.endsWith(".vf")).count() != 1))
                    throw rejected(report, "Koreanisches Paket unvollständig. .config, zwei .lm und eine .vf erforderlich.");
                for (String suffix : new String[]{".config", ".lm", korean ? ".vf" : ".lm1", ".lm2", ".lm3", ".json"}) {
                    if (files.keySet().stream().noneMatch(n -> n.indexOf('/') < 0 && n.endsWith(suffix)))
                        throw rejected(report, "Modellteil fehlt · " + suffix);
                }
                if (files.keySet().stream().anyMatch(n -> n.startsWith("emoji_search/"))
                        && (!files.keySet().stream().anyMatch("emoji_search/.config"::equals)
                        || files.keySet().stream().noneMatch(n -> n.startsWith("emoji_search/") && n.endsWith(".lm"))))
                    throw rejected(report, "Emoji-Suchmodell unvollständig.");
                if (files.keySet().stream().anyMatch(".config"::equals)) report.append(".config im Hauptordner erkannt.\n");
                if (files.keySet().stream().anyMatch("emoji_search/.config"::equals)) report.append("emoji_search mit .config erkannt.\n");
            }
            size = LIMIT - remaining;
            count = files.size();
            report.append(files.size()).append(" Dateien im passenden Format.\n");
        }
    }

    private static void add(TreeMap<String, ZipEntry> files, String name, ZipEntry entry, StringBuilder report,
                            boolean extended, boolean korean) throws IOException {
        String lower = name.toLowerCase(Locale.ROOT);
        if (personal(name)) throw rejected(report, "Mögliche persönliche Daten ausgeschlossen.");
        if (files.size() >= 64) throw rejected(report, "Dateilimit erreicht.");
        if (files.containsKey(name)) throw rejected(report, "Doppelter Dateiname.");
        String pattern = extended ? "(?:emoji_search/)?(?:\\.config|[A-Za-z0-9._+-]{1,100}\\.(lm[123]?|config|bin|dat|model|json|zlib))"
                : "[A-Za-z0-9._-]{1,100}\\.(lm|config|bin|dat|model)";
        boolean vf = korean && name.matches("[A-Za-z0-9._+-]{0,100}\\.vf");
        if ((!name.equals("config.xml") && !name.equals(".config") && !name.matches(pattern) && !vf) || lower.contains(".."))
            throw rejected(report, "Unbekannter Dateityp oder unzulässiger Name.");
        files.put(name, entry);
    }
}
