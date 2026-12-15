package org.ungoogled.honeyboardexport;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.AccessDeniedException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.Enumeration;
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
    private final File source;

    private Factory(File path) { source = path; }

    static final class Scan {
        private int checked, hidden, denied, empty, unknown;
        private final StringBuilder notes = new StringBuilder();
        private final StringBuilder paths = new StringBuilder();
        private String success;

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
        // A directory can be searchable even when its listing is denied. Try the known
        // factory names individually. Never enumerate app data or record unknown names.
        try (DirectoryStream<Path> ignored = Files.newDirectoryStream(dir.toPath())) {
            // Only check whether Android allows opening this directory.
        } catch (NoSuchFileException absent) {
            scan.hidden++;
            scan.paths.append("nicht sichtbar\n");
            return null;
        } catch (AccessDeniedException | SecurityException denied) {
            blocked = true;
        } catch (IOException other) {
            error = true;
        }
        for (String name : new String[]{"de", "de.apklm", "de_tf", "de_tf.apklm", "de_pp", "de_pp.apklm"}) {
            File path = new File(dir, name);
            try {
                BasicFileAttributes attrs = Files.readAttributes(path.toPath(), BasicFileAttributes.class,
                        LinkOption.NOFOLLOW_LINKS);
                if (attrs.isSymbolicLink() || !(name.endsWith(".apklm") ? attrs.isRegularFile() : attrs.isDirectory())) {
                    scan.notes.append(name).append(" hat einen unerwarteten Dateityp.\n");
                    continue;
                }
                if (name.startsWith("de_")) {
                    scan.notes.append(name).append(" gefunden. Variante noch nicht unterstützt.\n");
                    continue;
                }
                if (!path.canRead()) {
                    blocked = true;
                    continue;
                }
                Factory result = new Factory(path);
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

    void export(OutputStream dest) throws IOException {
        try (ZipOutputStream zip = new ZipOutputStream(dest)) {
            process(zip, new StringBuilder());
        }
    }

    private void process(ZipOutputStream dest, StringBuilder report) throws IOException {
        if (!source.getCanonicalFile().equals(source)) throw new IOException(BAD);
        TreeMap<String, ZipEntry> files = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        boolean packed = source.getName().equals("de.apklm");
        if (packed && (source.length() > LIMIT || !source.isFile())) throw new IOException(BAD);
        try (ZipFile apk = packed ? new ZipFile(source) : null) {
            if (packed) {
                Enumeration<? extends ZipEntry> entries = apk.entries();
                while (entries.hasMoreElements()) {
                    ZipEntry entry = entries.nextElement();
                    String name = entry.getName();
                    if (entry.isDirectory() || !name.startsWith("assets/") ||
                            name.startsWith("assets/origin_lm/") || name.startsWith("assets/small_lm/")) continue;
                    add(files, name.substring(7), entry, report);
                }
            } else {
                String[] names = source.list();
                if (names == null) throw new IOException(BAD);
                for (String name : names) add(files, name, null, report);
            }
            if (!files.keySet().stream().anyMatch("config.xml"::equals) || files.size() < 2) throw new IOException(BAD);
            byte[] buffer = new byte[32768];
            long remaining = LIMIT;
            boolean binary = false;
            for (String name : files.keySet()) {
                File file = new File(source, name);
                if (!packed && (!file.isFile() || !file.getCanonicalFile().equals(file))) throw new IOException(BAD);
                boolean config = name.equals("config.xml");
                ByteArrayOutputStream xml = new ByteArrayOutputStream();
                if (dest != null) dest.putNextEntry(new ZipEntry("de/" + name));
                int total = 0;
                boolean zero = false;
                try (InputStream input = packed ? apk.getInputStream(files.get(name)) : new FileInputStream(file)) {
                    for (int n; (n = input.read(buffer)) != -1;) {
                        remaining -= n;
                        total += n;
                        if (remaining < 0 || (config && total > 65536)) throw new IOException(BAD);
                        if (config) xml.write(buffer, 0, n);
                        else for (int i = 0; i < n && !zero; i++) zero = buffer[i] == 0;
                        if (dest != null) dest.write(buffer, 0, n);
                    }
                }
                if (total == 0) throw new IOException(BAD);
                if (config) {
                    String text = xml.toString("UTF-8");
                    if (text.contains("<!") || !text.matches("(?s).*<Version>[0-9]+(\\.[0-9]+)*</Version>.*"))
                        throw new IOException(BAD);
                }
                binary |= !config && total >= 4096 && zero;
                if (dest != null) dest.closeEntry();
            }
            if (!binary) throw new IOException(BAD);
            report.append(files.size()).append(" Dateien im passenden Format.\n");
        }
    }

    private static void add(TreeMap<String, ZipEntry> files, String name, ZipEntry entry, StringBuilder report) throws IOException {
        String lower = name.toLowerCase(Locale.ROOT);
        if (!name.matches("config\\.xml|[A-Za-z0-9._-]{1,100}\\.(lm|config|bin|dat|model)") ||
                lower.contains("..") || lower.contains("dynamic") || lower.contains("learned") ||
                files.size() >= 64 || files.containsKey(name)) {
            String suffix = name.substring(name.lastIndexOf('.') + 1);
            if (suffix.matches("[a-zA-Z0-9]{1,10}")) report.append("Unbekannte Endung .").append(suffix).append("\n");
            throw new IOException(BAD);
        }
        files.put(name, entry);
    }
}
