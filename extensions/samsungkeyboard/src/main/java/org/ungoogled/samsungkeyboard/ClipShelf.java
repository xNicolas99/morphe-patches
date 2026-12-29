package org.ungoogled.samsungkeyboard;

import android.app.Dialog;
import android.content.ClipDescription;
import android.content.Intent;
import android.graphics.Bitmap;
import android.inputmethodservice.InputMethodService;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputConnection;
import android.view.inputmethod.InputContentInfo;
import android.widget.Button;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.BooleanSupplier;

/** One shelf per eligible input session. The dialog uses the IME window, never an overlay. */
final class ClipShelf {
    final InputMethodService service;
    final EditorInfo editor;
    final InputConnection connection;
    private final String appPackage, fieldName;
    private final int fieldId;
    final ClipStore store;
    final Handler main = new Handler(Looper.getMainLooper());
    ClipStatus status = ClipStatus.EMPTY;
    volatile ClipStatus storageStatus, scanStatus;
    private Panel panel;
    private ClipInline inline;
    private ClipScreens screens;
    private boolean restartScreens;
    private final Runnable refresh;
    private final Runnable sync = this::syncFolder;
    private final android.content.SharedPreferences.OnSharedPreferenceChangeListener grant =
            (prefs, key) -> {
                checkedAt = 0;
                if ("shotSince".equals(key) || "shotsOff".equals(key) || ClipStore.SAMSUNG_SHOTS.equals(key)) {
                    clearDisabledHandoff();
                    main.removeCallbacks(sync);
                    main.post(sync);
                }
            };
    private File recent;
    private long checkedAt;
    private boolean detecting;
    private volatile boolean closed;

    ClipShelf(InputMethodService service, Runnable refresh) {
        this.refresh = refresh;
        this.service = service;
        editor = service.getCurrentInputEditorInfo();
        connection = service.getCurrentInputConnection();
        appPackage = editor == null ? null : editor.packageName;
        fieldName = editor == null ? null : editor.fieldName;
        fieldId = editor == null ? 0 : editor.fieldId;
        store = new ClipStore(service);
        store.observeSamsungSwitch();
        store.followClock();
        store.prefs.registerOnSharedPreferenceChangeListener(grant);
        for (android.content.SharedPreferences prefs : store.settings)
            prefs.registerOnSharedPreferenceChangeListener(grant);
        restartScreens = !valid();
        if (!restartScreens) startScreens();
        ClipStore.run(() -> {
            store.list();
            if (store.shotSince() > 0) changed();
        });
    }

    static String text(String de, String en) {
        return "de".equals(Locale.getDefault().getLanguage()) ? de : en;
    }

    private void clearDisabledHandoff() {
        if (store.prefs.contains("pendingGridShot") && !store.screenshotsAllowed())
            store.prefs.edit().remove("pendingGridShot").apply();
    }

    private void startScreens() {
        clearDisabledHandoff();
        store.startMedia();
        if (store.shotSince() <= 0) return;
        String folder = store.prefs.getString("tree", null);
        if (folder == null && store.canReadPhotos()) screens = new ClipScreens(this, null);
        else if (folder != null && ClipPicker.allowed(Uri.parse(folder)))
            screens = new ClipScreens(this, Uri.parse(folder));
    }

    void resumeScreens() {
        if (restartScreens) {
            if (!valid()) return;
            restartScreens = false;
            main.removeCallbacks(sync);
            main.post(sync);
        } else if (screens != null) screens.resume();
    }

    private void syncFolder() {
        if (closed) return;
        main.removeCallbacks(sync);
        if (screens != null) screens.stop();
        screens = null;
        recent = null;
        scanStatus = null;
        main.removeCallbacks(expire);
        restartScreens = !valid();
        if (!restartScreens) {
            startScreens();
            refresh.run();
            update();
        }
        expireShot();
    }

    boolean history() { return store.since() > 0; }

    boolean canRestart(EditorInfo next) {
        if (closed || panel != null || inline == null || connection == null || !service.isInputViewShown()
                || service.getCurrentInputConnection() != connection || service.getCurrentInputEditorInfo() != next
                || !ClipboardImages.allowed(editor) || !ClipboardImages.allowed(next)
                || fieldId != next.fieldId || !java.util.Objects.equals(appPackage, next.packageName)
                || !java.util.Objects.equals(fieldName, next.fieldName)) return false;
        // restartInput can recreate EditorInfo by parcel. Never infer identity from an
        // absent field ID, just the package, or a connection shared by different fields.
        if (editor != next && (fieldId <= 0 || appPackage == null || appPackage.isEmpty()
                || next.inputType != editor.inputType || next.imeOptions != editor.imeOptions
                || !java.util.Objects.equals(editor.privateImeOptions, next.privateImeOptions)
                || !java.util.Arrays.equals(editor.contentMimeTypes, next.contentMimeTypes))) return false;
        return inline.attachedTo(service.getWindow().getWindow().getDecorView());
    }

    ClipShelf restart(EditorInfo next) {
        if (editor == next) return this;
        // Keep only the attached decoration. Old taps, listeners, delayed decodes and
        // outstanding provider work still belong to the previous EditorInfo.
        ClipShelf replacement = new ClipShelf(service, refresh);
        try {
            replacement.recent = recent;
            replacement.binding().takePreview(inline);
            close();
            return replacement;
        } catch (RuntimeException unavailable) {
            replacement.close();
            throw unavailable;
        }
    }

    boolean valid() {
        return sameField() && service.isInputViewShown();
    }

    boolean sameField() {
        return !closed && service.getCurrentInputEditorInfo() == editor
                && service.getCurrentInputConnection() == connection && ClipboardImages.allowed(editor);
    }

    void close() {
        closed = true;
        store.prefs.unregisterOnSharedPreferenceChangeListener(grant);
        for (android.content.SharedPreferences prefs : store.settings)
            prefs.unregisterOnSharedPreferenceChangeListener(grant);
        main.removeCallbacks(sync);
        if (inline != null) inline.close();
        if (screens != null) screens.stop();
        main.removeCallbacks(expire);
        if (panel != null) panel.dismiss();
    }

    void capture(Uri source, String type, long time, BooleanSupplier current) {
        if (!valid() || (!history() && !store.nativeHistory())) return;
        ClipStore.run(() -> {
            if (closed || !current.getAsBoolean()) return;
            ClipBridge.send(store, source, type, time, false);
            if (!history()) return;
            try {
                if (!store.save(source, type, time, () -> !closed && current.getAsBoolean())) return;
                storageStatus = ClipStatus.SAVED;
            } catch (ClipStore.Full full) {
                storageStatus = ClipStatus.LIMIT;
            } catch (IOException | RuntimeException unavailable) {
                storageStatus = ClipStatus.STORAGE;
            }
            main.post(this::update);
        });
    }

    void update() {
        if (valid() && panel != null && panel.isShowing()) panel.render();
    }

    private final Runnable expire = this::expireShot;

    private void expireShot() {
        ClipStore.run(() -> {
            store.list();
            changed();
        });
    }

    void changed() {
        File file = store.latest();
        main.post(() -> {
            if (!valid()) return;
            recent = file;
            if (file == null && screens != null) screens.clearThumbnail();
            main.removeCallbacks(expire);
            if (file != null) {
                long remaining = store.prefs.getLong("lastShot", 0) + ClipScreens.RECENT - System.currentTimeMillis();
                main.postDelayed(expire, Math.max(1, remaining));
            }
            update();
            refresh.run();
        });
    }

    Bitmap preparedThumbnail(File file) {
        return screens == null ? null : screens.preparedThumbnail(file);
    }

    void discardCopy() {
        if (inline != null) inline.discardCopy();
    }

    private ClipInline binding() {
        if (inline == null) {
            View decor = service.getWindow().getWindow().getDecorView();
            inline = new ClipInline(this, decor, name ->
                    service.getResources().getIdentifier(name, "id", service.getPackageName()));
        }
        return inline;
    }

    void present(Uri source, long time) {
        binding().show(source, time, recent);
    }

    void requestScreenshots() {
        if (!valid() || store.shotSince() > 0) return;
        try {
            service.startActivity(new Intent(service, ClipPicker.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            if (panel != null) panel.dismiss();
        } catch (RuntimeException unavailable) {
            Toast.makeText(service, ClipStatus.FOLDER.toString(), Toast.LENGTH_LONG).show();
        }
    }

    void clipboardOpened() {
        if (screens != null && valid()) screens.clipboardOpened();
    }

    View quick() {
        File file = recent;
        if (file == null || !compatibleShot(file)) return null;
        ImageButton button = new ImageButton(service);
        button.setImageResource(android.R.drawable.ic_menu_camera);
        button.setContentDescription(text("Screenshot einfügen", "Paste screenshot"));
        button.setFilterTouchesWhenObscured(true);
        button.setOnClickListener(v -> {
            if (v.isShown() && file.equals(recent) && compatibleShot(file)) paste(file);
        });
        return button;
    }

    // The preview asks on every layout pass and each answer needs a system call for the folder grant.
    // Main thread only and never for reading, saving or handing over a file.
    private boolean detecting() {
        long now = android.os.SystemClock.uptimeMillis();
        if (checkedAt == 0 || now - checkedAt >= 1000) {
            detecting = store.shotSince() > 0;
            checkedAt = Math.max(1, now);
        }
        return detecting;
    }

    private boolean currentShot(File file) {
        return file != null && file.equals(recent) && detecting()
                && file.getName().equals(store.prefs.getString("latest", ""))
                && System.currentTimeMillis() - store.prefs.getLong("lastShot", 0) < ClipScreens.RECENT;
    }

    boolean previewable(File file) {
        return currentShot(file) && (ClipboardImages.compatible(editor, ClipStore.mime(file)) || submitted());
    }

    private boolean compatibleShot(File file) {
        return currentShot(file) && ClipboardImages.compatible(editor, ClipStore.mime(file));
    }

    boolean inHistory(File file) {
        return currentShot(file) && submitted();
    }

    private boolean submitted() {
        return store.nativeHistory()
                && store.prefs.getLong("gridShot", 0) == store.prefs.getLong("lastShot", 0);
    }

    ClipStatus screenshotStatus() {
        if (!store.screenshotsAllowed()) return ClipStatus.OFF;
        if (store.shotSince() <= 0) {
            if (store.prefs.contains("tree")) return ClipStatus.FOLDER;
            if (store.selectedPhotosOnly()) return ClipStatus.PARTIAL;
            return store.canReadPhotos() ? ClipStatus.RESTART : ClipStatus.ACCESS;
        }
        if (scanStatus != null && scanStatus != ClipStatus.SCANNED) return scanStatus;
        if (!currentShot(recent)) return scanStatus;
        if (inHistory(recent)) return ClipBridge.refusesOwnCalls() ? ClipStatus.UNCONFIRMED : ClipStatus.SUBMITTED;
        if (store.nativeHistory() && store.prefs.contains("pendingGridShot")) return ClipStatus.PENDING;
        return ClipStatus.LOCAL;
    }

    boolean open(View anchor) {
        if (!valid() || !anchor.isShown() || anchor.getWindowToken() == null) return false;
        try {
            if (panel != null && panel.isShowing()) return true;
            panel = new Panel(anchor);
            panel.settings = true;
            panel.show();
            panel.render();
            return true;
        } catch (RuntimeException unavailable) {
            panel = null;
            Toast.makeText(service, ClipStatus.PANEL.toString(), Toast.LENGTH_SHORT).show();
            return false;
        }
    }

    void paste(File file) {
        if (!valid()) return;
        Uri uri = store.uri(file);
        String type = ClipStore.mime(file);
        try {
            if (store.find(uri) != null && ClipboardImages.compatible(editor, type)
                    && connection.commitContent(new InputContentInfo(uri, new ClipDescription("Image", new String[]{type})),
                    InputConnection.INPUT_CONTENT_GRANT_READ_URI_PERMISSION, null)) {
                if (panel != null) panel.dismiss();
                return;
            }
        } catch (RuntimeException ignored) {}
        status = ClipStatus.REJECTED;
        Toast.makeText(service, status.toString(), Toast.LENGTH_SHORT).show();
    }

    private final class Panel extends Dialog {
        final LinearLayout body;
        int renderId;
        boolean settings, confirm;

        Panel(View anchor) {
            super(service, android.R.style.Theme_DeviceDefault_Dialog_Alert);
            Window window = getWindow();
            WindowManager.LayoutParams params = window.getAttributes();
            params.type = WindowManager.LayoutParams.TYPE_APPLICATION_ATTACHED_DIALOG;
            params.token = anchor.getWindowToken();
            window.setAttributes(params);
            window.addFlags(WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM | WindowManager.LayoutParams.FLAG_SECURE);
            setTitle(text("Bilder", "Images"));
            ScrollView scroll = new ScrollView(getContext());
            scroll.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS);
            scroll.setImportantForContentCapture(View.IMPORTANT_FOR_CONTENT_CAPTURE_NO_EXCLUDE_DESCENDANTS);
            body = new LinearLayout(getContext());
            body.setOrientation(LinearLayout.VERTICAL);
            body.setPadding(dp(12), dp(8), dp(12), dp(12));
            scroll.addView(body);
            setContentView(scroll);
            setOnDismissListener(d -> { if (panel == this) panel = null; });
        }

        @Override public boolean dispatchTouchEvent(MotionEvent event) {
            if ((event.getFlags() & (MotionEvent.FLAG_WINDOW_IS_OBSCURED | MotionEvent.FLAG_WINDOW_IS_PARTIALLY_OBSCURED)) != 0)
                return false;
            return super.dispatchTouchEvent(event);
        }

        int dp(int value) { return Math.round(value * service.getResources().getDisplayMetrics().density); }

        LinearLayout row() {
            LinearLayout row = new LinearLayout(getContext());
            row.setGravity(Gravity.CENTER_VERTICAL);
            body.addView(row);
            return row;
        }

        void label(String message) {
            TextView label = new TextView(getContext());
            label.setPadding(dp(6), dp(8), dp(6), dp(8));
            label.setText(message);
            body.addView(label);
        }

        Button button(LinearLayout parent, String message, Runnable action) {
            Button button = new Button(getContext());
            button.setAllCaps(false);
            button.setText(message);
            button.setMinimumWidth(0);
            button.setMinWidth(0);
            button.setFilterTouchesWhenObscured(true);
            button.setOnClickListener(v -> {
                if (panel == this && isShowing() && valid()) action.run();
            });
            if (parent == body) parent.addView(button);
            else parent.addView(button, new LinearLayout.LayoutParams(0, -2, 1));
            return button;
        }

        void choices(String key, int selected, int[] options, String[] labels) {
            LinearLayout row = row();
            for (int i = 0; i < options.length; i++) {
                int value = options[i];
                button(row, (value == selected ? "✓ " : "") + labels[i], () -> {
                    store.prefs.edit().putInt(key, value).apply();
                    ClipStore.run(store::list);
                    render();
                });
            }
        }

        void screenshots() {
            if (store.shotSince() > 0) {
                if (screens != null) screens.stop();
                screens = null;
                recent = null;
                main.removeCallbacks(expire);
                ClipPicker.disable(store);
                refresh.run();
                render();
                return;
            }
            if (store.screenshotSettingLocked()) {
                Toast.makeText(service, ClipStatus.LOCKED.toString(), Toast.LENGTH_LONG).show();
                return;
            }
            // Keep the scope of any previously selected folder, even with full photo access.
            String tree = store.prefs.getString("tree", null);
            Uri folder = tree == null ? null : Uri.parse(tree);
            if (folder != null ? store.prefs.getLong("shotSince", 0) <= 0 || !store.hasFolderGrant(folder)
                    : store.folderOnly() || !store.canReadPhotos()) {
                requestScreenshots();
                return;
            }
            if (!store.enableScreenshots(folder))
                Toast.makeText(service, ClipStatus.OFF.toString(), Toast.LENGTH_LONG).show();
            syncFolder();
        }

        void render() {
            int id = ++renderId;
            body.removeAllViews();
            LinearLayout tabs = row();
            button(tabs, text("Verlauf", "History"), () -> { settings = confirm = false; render(); }).setEnabled(settings);
            button(tabs, text("Einstellungen", "Settings"), () -> { settings = true; confirm = false; render(); }).setEnabled(!settings);
            if (settings) {
                button(body, text("Samsung-Zwischenablage", "Samsung clipboard")
                        + (store.nativeHistory() ? text(" · An", " · On") : text(" · Aus", " · Off")), () -> {
                    store.setNativeHistory(!store.nativeHistory());
                    render();
                });
                label(text("Samsung verwaltet Bilder und Texte gemeinsam. Ausschalten stoppt neue Bildeinträge.",
                        "Samsung manages images and text together. Turn off to stop adding new images."));
                button(body, text("Bildverlauf", "Image history") + (history() ? text(" · An", " · On") : text(" · Aus", " · Off")), () -> {
                    if (history() && !confirm) confirm = true;
                    else {
                        store.enable(!history());
                        confirm = false;
                    }
                    render();
                });
                if (confirm) label(text("Zum Ausschalten und Löschen aller Bilder erneut tippen.",
                        "Tap again to turn off and delete all images."));
                label(text("Optionales zusätzliches Archiv auf diesem Gerät. Max. 12 MiB je Bild und 48 MiB insgesamt. Angeheftete Bilder bleiben bis zum Löschen.",
                        "Optional extra archive on this device. Up to 12 MiB each and 48 MiB total. Pinned images stay until deleted."));
                button(body, text("Screenshots automatisch erkennen", "Detect screenshots automatically")
                        + (store.shotSince() > 0 ? text(" · An", " · On") : text(" · Aus", " · Off")), this::screenshots);
                label(text("Schaltet auch „Screenshot in Zwischenablage“ in dieser Tastatur um. Schließe zum Testen dieses geschützte Fenster und erstelle eine neue Aufnahme. Die Vorschau bleibt fünf Minuten.",
                        "Also changes “Save screenshots to clipboard” in this keyboard. Close this protected window and take a new screenshot to test. Previews last five minutes."));
                label(text("Höchstzahl inkl. angehefteter Bilder", "Maximum including pins"));
                choices("count", store.limit(), new int[]{5, 10, 20}, new String[]{"5", "10", "20"});
                label(text("Automatisch löschen beim nächsten Aufruf nach", "Delete on next use after"));
                choices("hours", store.hours(), new int[]{1, 24, 168}, new String[]{"1 h", "24 h", text("7 Tage", "7 days")});
                label(text("Lokale Diagnose · aktuelles Eingabefeld", "Local diagnostics · current field"));
                label(status.toString());
                if (history() && storageStatus != null) label(storageStatus.toString());
                ClipStatus screenshot = screenshotStatus();
                if (screenshot != null) label(screenshot.toString());
                if (currentShot(recent) && status != ClipStatus.EDITOR && !compatibleShot(recent))
                    label(ClipStatus.EDITOR.toString());
                button(body, text("Anzeige aktualisieren", "Refresh status"), this::render);
            } else if (!history() && recent == null) {
                label(text("Der Bildverlauf ist aus. Du kannst ihn in den Einstellungen aktivieren.",
                        "Image history is off. Enable it in Settings."));
            } else {
                ClipStore.run(() -> {
                    List<File> files = store.list();
                    File shot = store.latest();
                    if (shot != null && !files.contains(shot)) files.add(0, shot);
                    List<Bitmap> thumbs = new ArrayList<>();
                    for (File file : files) {
                        if (closed) return;
                        thumbs.add(ClipStore.thumbnail(file, ClipStore.mime(file)));
                    }
                    main.post(() -> {
                        if (id != renderId || panel != this || !isShowing() || !valid()) return;
                        if (editor.contentMimeTypes == null || editor.contentMimeTypes.length == 0) label(ClipStatus.EDITOR.toString());
                        if (files.isEmpty()) label(text("Noch keine Bilder.", "No images yet."));
                        for (int i = 0; i < files.size(); i++) entry(files.get(i), thumbs.get(i));
                    });
                });
            }
            button(body, text("Schließen", "Close"), this::dismiss);
        }

        void entry(File file, Bitmap thumb) {
            LinearLayout row = row();
            ImageButton image = new ImageButton(getContext());
            image.setScaleType(android.widget.ImageView.ScaleType.FIT_CENTER);
            image.setImageBitmap(thumb);
            image.setContentDescription(text("Bild einfügen", "Paste image"));
            image.setFilterTouchesWhenObscured(true);
            image.setEnabled(thumb != null && ClipboardImages.compatible(editor, ClipStore.mime(file)));
            image.setOnClickListener(v -> { if (panel == this && isShowing()) paste(file); });
            row.addView(image, dp(72), dp(72));
            if (!file.getName().startsWith("s")) button(row, store.pinned(file) ? text("Lösen", "Unpin") : text("Anheften", "Pin"), () ->
                    ClipStore.run(() -> { store.pin(file); main.post(ClipShelf.this::update); }));
            button(row, text("Löschen", "Delete"), () ->
                    ClipStore.run(() -> { store.remove(file); changed(); }));
        }
    }
}
