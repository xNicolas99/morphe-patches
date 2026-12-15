package org.ungoogled.honeyboardexport;

import java.io.File;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.TreeMap;
import java.util.zip.ZipOutputStream;

/** Only scan fixed model directories. Never open a keyboard's private dictionary or an arbitrary path. */
final class LanguagePacks {
    static final int MAX_PACKS = 16;
    static final long MAX_BYTES = 128L * 1024 * 1024;
    final LinkedHashMap<String, Factory> choices = new LinkedHashMap<>();
    final HashSet<String> factory = new HashSet<>();
    final TreeMap<String, String> rejected = new TreeMap<>();

    static LanguagePacks scan(File local, File... firmware) {
        LanguagePacks packs = new LanguagePacks();
        packs.collect(local, false);
        for (File root : firmware) packs.collect(root, true);
        return packs;
    }

    private void collect(File root, boolean preinstalled) {
        String[] names;
        try {
            if (Files.isSymbolicLink(root.toPath())) return;
            names = root.list((dir, name) -> Factory.supports(name));
        } catch (SecurityException denied) { return; }
        if (names == null) return;
        HashSet<String> known = new HashSet<>(Arrays.asList(names));
        // Prefer a complete download over firmware, then Transformer over a legacy duplicate.
        for (String id : Factory.LANGUAGES.split(" ")) {
            if (choices.containsKey(id)) continue;
            for (String folder : new String[]{id + "_tf", id}) {
                if (!known.contains(folder)) continue;
                StringBuilder info = new StringBuilder();
                try {
                    Factory model = Factory.language(root, folder, info);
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

    void save(List<String> codes, OutputStream output) throws IOException {
        if (codes.isEmpty() || codes.size() > MAX_PACKS || new HashSet<>(codes).size() != codes.size())
            throw new IOException();
        ArrayList<Factory> selection = new ArrayList<>();
        long bytes = 0;
        for (String code : codes) {
            Factory item = choices.get(code);
            if (item == null || (bytes += item.size()) > MAX_BYTES) throw new IOException();
            selection.add(item);
        }
        try (ZipOutputStream zip = new ZipOutputStream(output)) {
            for (Factory item : selection) item.append(zip);
        }
    }
}
