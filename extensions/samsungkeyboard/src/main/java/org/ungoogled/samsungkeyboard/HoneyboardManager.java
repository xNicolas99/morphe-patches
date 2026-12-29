package org.ungoogled.samsungkeyboard;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.database.Cursor;
import android.graphics.Insets;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.provider.DocumentsContract;
import android.provider.OpenableColumns;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.io.*;
import java.util.*;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.zip.ZipFile;

/** The launcher never accepts a path or URI via its incoming intent. */
public class HoneyboardManager extends Activity {
    private static final int OPEN = 1, SAVE = 2;
    private static final int BG = 0xff0f1723, PANEL = 0xff1d2c40, BLUE = 0xffa3ceff, TEXT = 0xffe6edf7;
    private static final ExecutorService IO = Executors.newSingleThreadExecutor();
    private LinearLayout body;
    private PackStore store;
    private PackStore.Snapshot active;
    private PackStore.Snapshot requestedBackup;
    private PackStore.Change pending;
    private boolean ready;
    private boolean recovery;
    private boolean restart;
    // The packs embedded in this APK could not be taken over on the first opening.
    private boolean missed;
    // Selected languages for which the keyboard keeps to a Samsung download.
    private List<String> downloaded = Collections.emptyList();

    // Overridden only in the separate, permissionless migration app.
    protected boolean backupOnly() { return false; }
    protected File findKeyboard() throws IOException { return new File(getApplicationInfo().sourceDir); }
    protected PackStore openStore(File apk) throws IOException {
        Set<String> ids = new HashSet<>();
        try (BufferedReader r = new BufferedReader(new InputStreamReader(getAssets().open(PackStore.CATALOG), "UTF-8"))) {
            for (String line; (line = r.readLine()) != null;) ids.add(line);
        }
        if (!ids.contains("de")) throw new IOException();
        return new PackStore(getNoBackupFilesDir(), ids);
    }

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(BG);
        scroll.setOnApplyWindowInsetsListener((v, w) -> {
            Insets i = w.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
            v.setPadding(i.left, i.top, i.right, i.bottom);
            return w;
        });
        body = new LinearLayout(this);
        body.setPadding(dp(22), dp(24), dp(22), dp(28));
        body.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(body);
        setContentView(scroll);
        work("Pakete werden geprüft …", () -> load(findKeyboard()));
    }

    private void load(File apk) throws IOException {
        PackStore.Scratch.clean(getCacheDir());
        PackStore.Scratch.clean(getNoBackupFilesDir());
        PackStore next = openStore(apk);
        next.cleanAbandonedImports();
        if (backupOnly()) {
            PackStore.Change source = next.prepare(apk);
            discard();
            pending = source;
            active = source.incoming;
        } else {
            boolean failed = false;
            try {
                active = next.current();
                if (active == null) {
                    failed = !takeOver(next, apk);
                    active = next.current();
                }
            } catch (IOException unreadable) {
                store = next;
                active = null;
                ready = false;
                recovery = true;
                show("");
                return;
            }
            next.collectUnused();
            missed = failed;
            downloaded = downloads();
        }
        store = next;
        recovery = false;
        ready = true;
        show("");
    }

    // A failure leaves no selection behind. The page then still offers an import and another try.
    private static boolean takeOver(PackStore next, File apk) {
        try (ZipFile zip = new ZipFile(apk)) {
            if (PackStore.embedded(zip)) {
                try (PackStore.Change tx = next.prepare(apk)) { tx.apply(); }
            }
            return true;
        } catch (IOException | RuntimeException e) {
            return false;
        }
    }

    private List<String> downloads() {
        if (backupOnly() || active == null || active.isEmpty()) return Collections.emptyList();
        File folder = getDir("SwiftKey", MODE_PRIVATE);
        List<String> names = new ArrayList<>();
        for (String id : active.sizes().keySet())
            if (!PackStore.FONT.equals(id) && (PackStore.occupied(new File(folder, id)) ||
                    PackStore.occupied(new File(folder, id + "_tf")))) names.add(label(id));
        return names;
    }

    private void discard() {
        if (pending != null) pending.close();
        pending = null;
    }

    @Override protected void onDestroy() {
        IO.execute(this::discard);
        super.onDestroy();
    }

    private interface Task { void run() throws IOException; }
    private void work(String progress, Task task) {
        header();
        text(progress, 17, BLUE);
        IO.execute(() -> {
            try { task.run(); }
            catch (IOException | RuntimeException e) {
                show("Prüfung fehlgeschlagen. Prüfe Datei, Zugriff und freien Speicher. " +
                        (backupOnly() && !ready ? "Wähle die bisherige gepatchte Tastatur als APK." :
                        "Verwende nur deine eigene Sicherung, einen Galaxy-Export oder die bisherige gepatchte APK."));
            }
        });
    }

    private int dp(int value) { return Math.round(value * getResources().getDisplayMetrics().density); }
    private TextView text(String value, int size, int color) {
        TextView t = new TextView(this);
        t.setText(value);
        t.setTextSize(size);
        t.setTextColor(color);
        t.setPadding(0, dp(7), 0, dp(7));
        body.addView(t);
        return t;
    }

    private Button button(String label, boolean main, Runnable action) {
        Button b = new Button(this);
        b.setAllCaps(false);
        b.setText(label);
        b.setTextColor(main ? BG : BLUE);
        b.setTextSize(16);
        b.setMinHeight(dp(52));
        b.setPadding(dp(15), dp(10), dp(15), dp(10));
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(main ? BLUE : PANEL);
        shape.setCornerRadius(dp(26));
        b.setBackground(shape);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.setMargins(0, dp(8), 0, dp(5));
        body.addView(b, lp);
        b.setOnClickListener(v -> action.run());
        return b;
    }

    private void header() {
        body.removeAllViews();
        text(backupOnly() ? "H O N E Y B O A R D     /     1.0" : "H O N E Y B O A R D     /     L O K A L", 12, BLUE);
        text(backupOnly() ? "Sicherung" : "Honeyboard Manager", 28, 0xffffffff).setTypeface(Typeface.DEFAULT_BOLD);
    }

    private static String label(String id) {
        if (PackStore.FONT.equals(id)) return "Galaxy-Emojis";
        String s = Locale.forLanguageTag(id.replace('_','-')).getDisplayName(Locale.GERMAN);
        return s.isEmpty() ? id : s;
    }

    private static String item(Map.Entry<String, Long> row) {
        return label(row.getKey()) + String.format(Locale.GERMAN, "   ·   %.1f MB", row.getValue() / 1000000.0);
    }

    private void show(String status) {
        runOnUiThread(() -> {
            if (isFinishing() || isDestroyed()) return;
            header();
            if (!status.isEmpty()) text(status, 17, status.startsWith("Sicherung geprüft") ? 0xff98e8c2 : 0xffffcf8e);
            boolean filled = active != null && !active.isEmpty();
            if (backupOnly()) {
                text("Nur die eingebetteten Sprachmodelle und die Emoji-Schrift deiner gepatchten Tastatur werden gelesen. Chats und gelernte Wörter bleiben außen vor.", 16, TEXT);
                if (filled) button("Sicherung speichern", true, this::save);
                button("Gepatchte APK auswählen", !filled, this::choose);
            } else if (recovery) {
                text("Die gespeicherte Paketauswahl lässt sich nicht lesen. Du kannst sie erneut prüfen oder aus deiner Sicherung vollständig ersetzen.", 16, TEXT);
                button("Sicherung wiederherstellen", true, this::choose);
                button("Erneut prüfen", false, this::reload);
            } else if (ready) {
                if (missed) text("Die Pakete aus dieser APK wurden noch nicht übernommen. Prüfe den freien Speicher und versuche es erneut. Nach einem eigenen Import übernimmt der Manager sie nicht mehr von selbst.", 16, 0xffffcf8e);
                text("Eigene Sicherung, Galaxy-Export oder bisherige gepatchte APK auswählen. Weitere Sprachen lassen sich später ergänzen.", 16, TEXT);
                button("Pakete importieren", true, this::choose);
                if (missed) button("Erneut prüfen", false, this::reload);
                if (filled) button("Sicherung speichern", false, this::save);
                if (restart) text("Starte das Gerät neu, damit die Tastatur die Änderungen beim nächsten Start einlesen kann.", 16, BLUE);
            } else {
                button("Erneut prüfen", true, this::reload);
            }
            if (filled) {
                Map<String, Long> sizes = active.sizes();
                int count = sizes.size() - (active.hasFont() ? 1 : 0);
                text(count + (count == 1 ? " Sprache" : " Sprachen") +
                        (active.hasFont() ? "  ·  mit Emoji-Schrift" : "  ·  ohne Emoji-Schrift"), 18, BLUE);
                for (Map.Entry<String, Long> e : sizes.entrySet()) {
                    if (backupOnly()) text(item(e), 16, TEXT);
                    else button(item(e) + "   −", false, () -> remove(e.getKey())).setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
                }
                if (!downloaded.isEmpty()) text("Samsung-Download vorhanden: " + String.join(", ", downloaded) +
                        ". Dafür verwendet die Tastatur nicht das importierte Paket.", 15, 0xffffcf8e);
                if (!backupOnly()) text("Tippe auf ein Paket, um es aus der Auswahl zu entfernen.", 14, TEXT);
            }
            text("Privat aufbewahren", 17, 0xffffffff).setTypeface(Typeface.DEFAULT_BOLD);
            text(backupOnly() ? "Speichere die ZIP lokal. Prüfe die Liste und warte auf „Sicherung geprüft“, bevor du die Tastatur aktualisierst." :
                    "Pakete bleiben bei Updates mit gleichem Paketnamen und Signierschlüssel erhalten. Eine Deinstallation oder das Löschen der App-Daten entfernt sie. Bewahre die ZIP separat auf.", 15, TEXT);
        });
    }

    private void reload() {
        work("Pakete werden geprüft …", () -> load(findKeyboard()));
    }

    private void remove(String id) {
        new AlertDialog.Builder(this).setTitle(label(id) + " entfernen?")
                .setMessage("Nur die Auswahl im Manager ändert sich. Exporte, Samsung-Downloads und bereits registrierte Modelle bleiben erhalten.")
                .setNegativeButton("Abbrechen", null)
                .setPositiveButton("Entfernen", (d, n) -> work("Auswahl wird aktualisiert …", () -> {
                    store.remove(id);
                    refresh();
                })).show();
    }

    private void refresh() throws IOException {
        active = store.current();
        recovery = false;
        missed = false;
        downloaded = downloads();
        ready = true;
        restart = true;
        show("");
    }

    private void openPicker(Intent intent, int request) {
        try {
            startActivityForResult(intent, request);
        } catch (android.content.ActivityNotFoundException | SecurityException e) {
            if (request == SAVE) requestedBackup = null;
            show("Dateiauswahl nicht verfügbar. Bitte den Android-Dateimanager prüfen.");
        }
    }

    private void choose() {
        openPicker(new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("*/*")
                .addCategory(Intent.CATEGORY_OPENABLE), OPEN);
    }

    private void save() {
        requestedBackup = active;
        openPicker(new Intent(Intent.ACTION_CREATE_DOCUMENT).setType("application/zip")
                .addCategory(Intent.CATEGORY_OPENABLE).putExtra(Intent.EXTRA_TITLE, "Honeyboard-Sicherung.zip"), SAVE);
    }

    private void copy(Uri uri, File tmp) throws IOException {
        try (InputStream in = getContentResolver().openInputStream(uri); OutputStream out = new FileOutputStream(tmp)) {
            if (in == null) throw new IOException();
            byte[] buf = new byte[65536];
            long remaining = PackStore.MAX_INPUT;
            for (int n; (n = in.read(buf)) >= 0;) {
                if ((remaining -= n) < 0) throw new IOException();
                out.write(buf, 0, n);
            }
        }
    }

    private void backup(Uri uri, PackStore.Snapshot expected) throws IOException {
        // Android can recreate this activity and auto-select a different APK while the picker is open.
        if (expected == null || expected != active || expected.isEmpty()) {
            deleteEmpty(uri);
            show("Auswahl geändert. Bitte die Quelle erneut auswählen und die Sicherung neu starten.");
            return;
        }
        try (OutputStream out = getContentResolver().openOutputStream(uri, "wt")) {
            if (out == null) throw new IOException();
            expected.backup(out);
        }
        try (PackStore.Scratch input = new PackStore.Scratch(getCacheDir(), null)) {
            copy(uri, input.data);
            try (PackStore.Change check = store.prepare(input.data)) {
                if (!expected.same(check.incoming)) throw new IOException();
            }
        }
        show("Sicherung geprüft. Alle aufgeführten Dateien stimmen mit der ZIP überein.");
    }

    // The picker created the file before we refused it. A file with content may be an older backup.
    private void deleteEmpty(Uri uri) {
        try (Cursor c = getContentResolver().query(uri, new String[]{OpenableColumns.SIZE}, null, null, null)) {
            if (c == null || !c.moveToFirst() || c.isNull(0) || c.getLong(0) != 0) return;
            DocumentsContract.deleteDocument(getContentResolver(), uri);
        } catch (IOException | RuntimeException ignored) {
            // The provider may not support deleting.
        }
    }

    private void preview(File input) throws IOException {
        boolean replace = recovery;
        pending = store.prepare(input);
        Set<String> old = active == null ? Collections.emptySet() : active.sizes().keySet();
        StringBuilder message = new StringBuilder();
        for (Map.Entry<String, Long> e : pending.incoming.sizes().entrySet()) {
            message.append(item(e));
            if (old.contains(e.getKey())) message.append("  (ersetzen)");
            message.append('\n');
        }
        message.append(replace ? "\nDie bisherige Auswahl wird vollständig ersetzt. Alle übrigen Pakete werden aus dem Manager entfernt." :
                "\nDie übrigen Pakete bleiben erhalten.");
        runOnUiThread(() -> {
            if (isDestroyed() || isFinishing()) return;
            Runnable cancel = () -> work("Vorschau wird geschlossen …", () -> { discard(); show(""); });
            new AlertDialog.Builder(this).setTitle(replace ? "Gesamte Auswahl ersetzen?" : "Pakete übernehmen?").setMessage(message)
                    .setNegativeButton("Abbrechen", (d, n) -> cancel.run())
                    .setOnCancelListener(d -> cancel.run())
                    .setPositiveButton(replace ? "Auswahl ersetzen" : "Importieren", (d, n) -> work("Pakete werden gespeichert …", () -> {
                        try {
                            if (replace) pending.restoreDamaged();
                            else pending.apply();
                        } finally { discard(); }
                        refresh();
                    })).show();
        });
    }

    @Override protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        PackStore.Snapshot requested = requestedBackup;
        if (request == SAVE) requestedBackup = null;
        if (result != RESULT_OK || data == null || data.getData() == null) return;
        Uri uri = data.getData();
        if (!"content".equals(uri.getScheme())) return;
        if (request == SAVE) work("ZIP wird gespeichert und erneut geprüft …", () -> backup(uri, requested));
        if (request == OPEN) work("Datei wird geprüft …", () -> {
            try (PackStore.Scratch input = new PackStore.Scratch(getCacheDir(), null)) {
                copy(uri, input.data);
                if (backupOnly()) load(input.data);
                else preview(input.data);
            }
        });
    }
}
