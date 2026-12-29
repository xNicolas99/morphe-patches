package org.ungoogled.samsungkeyboard;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Single-worker, explicit additions only. The caller supplies Context.getNoBackupFilesDir(). */
final class PersonalWords {
    private static final int CAPACITY = 256;
    private final File path;
    private List<String> entries = Collections.emptyList();

    PersonalWords(File privateDirectory) throws IOException {
        path = new File(privateDirectory, "local-keyboard-words-v1");
        if (!path.isFile()) return;
        if (path.length() > 32768) throw new IOException("Unexpected personal dictionary size");
        ArrayList<String> initial = new ArrayList<>();
        for (String value : Files.readAllLines(path.toPath(), StandardCharsets.UTF_8)) {
            if (CompletionWords.learnable(value) && !CompletionWords.contains(initial, value)) initial.add(value);
            if (initial.size() == CAPACITY) break;
        }
        entries = Collections.unmodifiableList(initial);
    }

    List<String> entries() {
        return entries;
    }

    void update(String value, boolean add) throws IOException {
        if (!CompletionWords.learnable(value)) throw new IllegalArgumentException("Invalid word");
        ArrayList<String> updated = new ArrayList<>(entries);
        updated.removeIf(value::equalsIgnoreCase);
        if (add) updated.add(0, value);
        if (updated.size() > CAPACITY) updated.remove(CAPACITY);
        store(updated);
    }

    /** Move a used entry to the front. The suggestion follows the typed case, the saved spelling stays. */
    void used(String value) throws IOException {
        for (String saved : entries) {
            if (!saved.equalsIgnoreCase(value)) continue;
            ArrayList<String> updated = new ArrayList<>(entries);
            updated.remove(saved);
            updated.add(0, saved);
            store(updated);
            return;
        }
    }

    private void store(ArrayList<String> updated) throws IOException {
        if (updated.equals(entries)) return;
        File tmp = File.createTempFile("local-words-", ".tmp", path.getParentFile());
        try {
            Files.write(tmp.toPath(), updated, StandardCharsets.UTF_8);
            Files.move(tmp.toPath(), path.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            entries = Collections.unmodifiableList(updated);
        } finally {
            Files.deleteIfExists(tmp.toPath());
        }
    }

    void clear() throws IOException {
        Files.deleteIfExists(path.toPath());
        entries = Collections.emptyList();
    }
}
