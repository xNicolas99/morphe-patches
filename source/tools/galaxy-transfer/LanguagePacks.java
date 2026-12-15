package org.ungoogled.honeyboardexport;

import java.io.File;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.Set;
import java.util.Locale;
import java.nio.file.LinkOption;
import java.util.zip.ZipOutputStream;

/** Only scan fixed model directories. Never open a keyboard's private dictionary or an arbitrary path. */
final class LanguagePacks {
    static final int MAX_PACKS = LanguagePackPolicy.MAX_PACKS;
    static final long MAX_BYTES = LanguagePackPolicy.MAX_BYTES;
    final LinkedHashMap<String, Factory> choices = new LinkedHashMap<>();
    final HashSet<String> factory = new HashSet<>();
    final TreeMap<String, String> rejected = new TreeMap<>();
    private final TreeSet<String> otherLanguages = new TreeSet<>();
    private final TreeSet<String> otherEngines = new TreeSet<>();
    private int readableFirmware;
    private boolean readableCopy;

    private final Set<String> catalog;

    private LanguagePacks(Set<String> catalog) {
        this.catalog = catalog;
    }

    static LanguagePacks scan(Set<String> catalog, File local, File... firmware) {
        LanguagePacks packs = new LanguagePacks(catalog);
        packs.collect(local, false);
        for (File root : firmware) {
            packs.collect(root, true);
            if ("SwiftKey".equals(root.getName()) && root.getParentFile() != null)
                packs.engineFolders(root.getParentFile());
        }
        return packs;
    }

    // Only check the presence of the fixed firmware directories. Other engines
    // have their own model formats and are never passed to the ZIP writer.
    private void engineFolders(File parent) {
        try {
            if (Files.isSymbolicLink(parent.toPath())) return;
            File omron = new File(parent, "Omron");
            if (!Files.isSymbolicLink(omron.toPath()) &&
                    Files.isDirectory(new File(omron, "ja_om").toPath(), LinkOption.NOFOLLOW_LINKS))
                otherEngines.add("Japanisch · Omron");
            for (String engine : new String[]{"Xt9", "SOGOUDB"})
                if (Files.isDirectory(new File(parent, engine).toPath(), LinkOption.NOFOLLOW_LINKS))
                    otherEngines.add(engine);
        } catch (SecurityException ignored) {
            // Inaccessible firmware is not proof of an absent language.
        }
    }

    String overview() {
        StringBuilder text = new StringBuilder();
        if (!rejected.isEmpty()) {
            text.append("Erkannt, aber nicht exportierbar\n");
            for (String id : rejected.keySet()) {
                String reason = rejected.get(id).split("\n", 2)[0];
                text.append(label(id)).append(" · ").append(reason).append('\n');
            }
        }
        if (!otherLanguages.isEmpty())
            text.append("Weitere Sprachordner außerhalb der Exportliste · ").append(otherLanguages.size()).append('\n');
        if (!otherEngines.isEmpty())
            text.append("Andere Werksordner · ").append(String.join(", ", otherEngines)).append('\n');
        return text.toString().trim();
    }

    String report() {
        StringBuilder out = new StringBuilder("SwiftKey · Testkopie ");
        out.append(readableCopy ? "lesbar" : "nicht lesbar");
        out.append("\nLesbare SwiftKey-Werksordner · ").append(readableFirmware);
        if (!otherLanguages.isEmpty())
            out.append("\n\nNicht unterstützte Kennungen\n").append(String.join(", ", otherLanguages));
        out.append("\nSprachkennungen im Samsung-Katalog · ").append(catalog.size());
        for (String id : rejected.keySet()) {
            if (out.length() > 4000) {
                out.append("\n\nWeitere Einträge gekürzt.");
                break;
            }
            out.append("\n\n").append(label(id)).append('\n').append(rejected.get(id));
        }
        return out.toString();
    }

    static String label(String code) {
        return Locale.forLanguageTag(code.replace('_', '-')).getDisplayName(Locale.GERMAN);
    }

    private void collect(File root, boolean preinstalled) {
        String[] names;
        try {
            if (Files.isSymbolicLink(root.toPath())) return;
            names = root.list();
        } catch (SecurityException denied) { return; }
        if (names == null) return;
        if (preinstalled) readableFirmware++; else readableCopy = true;
        // Show only ISO language labels outside the allowlist. Do not list or
        // read personal files, and never print unknown directory names.
        HashSet<String> iso = new HashSet<>(Arrays.asList(Locale.getISOLanguages()));
        for (String name : names) {
            if (LanguagePackPolicy.supported(name, catalog) || !name.matches("[a-z]{2}(_[a-z]{2})?(_tf|_pp)?")) continue;
            String code = name.substring(0, 2);
            if (iso.contains(code) && Files.isDirectory(new File(root, name).toPath(), LinkOption.NOFOLLOW_LINKS))
                otherLanguages.add(label(code));
        }
        HashSet<String> known = new HashSet<>(Arrays.asList(names));
        // Prefer a complete download over firmware, then Transformer over a legacy duplicate.
        for (String id : catalog) {
            if (choices.containsKey(id)) continue;
            for (String folder : new String[]{id + "_tf", id}) {
                if (!known.contains(folder)) continue;
                StringBuilder info = new StringBuilder();
                try {
                    Factory model = Factory.language(root, folder, catalog, info);
                    if (model == null) continue;
                    choices.put(id, model);
                    if (preinstalled) factory.add(id);
                    rejected.remove(id);
                    break;
                } catch (IOException | RuntimeException unavailable) {
                    rejected.putIfAbsent(id, info.length() == 0 ? "Nicht lesbar" : info.toString().trim());
                }
            }
        }
    }

    boolean fits(java.util.Collection<String> codes) {
        if (codes.isEmpty() || codes.size() > MAX_PACKS) return false;
        long bytes = 0;
        for (String code : codes) {
            Factory pack = choices.get(code);
            if (pack == null || (bytes += pack.size()) > MAX_BYTES) return false;
        }
        return true;
    }

    void save(List<String> codes, OutputStream output) throws IOException {
        if (!fits(codes) || new HashSet<>(codes).size() != codes.size())
            throw new IOException();
        try (ZipOutputStream zip = new ZipOutputStream(output)) {
            for (String code : codes) choices.get(code).append(zip);
        }
    }
}
