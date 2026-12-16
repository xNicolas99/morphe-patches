package org.ungoogled.samsungkeyboard;

import android.content.ContentResolver;
import android.database.ContentObserver;
import android.database.Cursor;
import android.net.Uri;
import android.os.CancellationSignal;
import android.provider.DocumentsContract;
import android.provider.DocumentsContract.Document;

import java.io.IOException;

/** Watch only direct children of the selected local Screenshots tree while an eligible IME is visible. */
final class ClipScreens {
    static final long RECENT = 5 * 60000L;
    private static final String[] COLUMNS = {Document.COLUMN_DOCUMENT_ID, Document.COLUMN_MIME_TYPE,
            Document.COLUMN_LAST_MODIFIED, Document.COLUMN_SIZE};
    private final ClipShelf shelf;
    private final ClipStore store;
    private final ContentResolver resolver;
    private final Uri tree, children;
    private final ContentObserver observer;
    private final Runnable scan = this::scan;
    private final CancellationSignal cancel = new CancellationSignal();
    private boolean running;
    private volatile boolean stopped;

    ClipScreens(ClipShelf shelf, Uri tree) {
        this.shelf = shelf;
        this.tree = tree;
        store = shelf.store;
        resolver = store.app.getContentResolver();
        children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree));
        observer = new ContentObserver(shelf.main) {
            @Override public void onChange(boolean self) { schedule(650); }
        };
        try {
            resolver.registerContentObserver(tree, true, observer);
        } catch (RuntimeException ignored) {}
        schedule(250);
    }

    private void schedule(long delay) {
        shelf.main.removeCallbacks(scan);
        if (!stopped) shelf.main.postDelayed(scan, delay);
    }

    void stop() {
        stopped = true;
        shelf.main.removeCallbacks(scan);
        try { resolver.unregisterContentObserver(observer); } catch (RuntimeException ignored) {}
        ClipStore.run(cancel::cancel);
    }

    private void scan() {
        if (running || stopped || !shelf.valid()) return;
        running = true;
        ClipStore.run(() -> {
            boolean changed = false;
            try {
                if (!stopped) changed = newest();
                shelf.scanStatus = ClipStatus.SCANNED;
            } catch (ClipStore.Full full) {
                shelf.scanStatus = ClipStatus.LIMIT;
            } catch (SecurityException denied) {
                shelf.scanStatus = ClipStatus.FOLDER;
            } catch (RuntimeException | IOException ignored) {
                shelf.scanStatus = ClipStatus.SCAN;
                // A just-created document can still be incomplete. Recheck on the next notification/use.
            } finally {
                boolean refresh = changed;
                shelf.main.post(() -> {
                    running = false;
                    if (stopped || !shelf.valid()) return;
                    if (refresh) shelf.changed();
                    // Some document providers never send a directory notification.
                    schedule(15000);
                });
            }
        });
    }

    boolean newest() throws IOException {
        long now = System.currentTimeMillis();
        long latest = Math.max(now - RECENT, Math.max(store.shotSince(), store.prefs.getLong("lastShot", 0)));
        String id = null, type = null;
        try (Cursor cursor = resolver.query(children, COLUMNS, null, null, null, cancel)) {
            if (cursor == null) throw new IOException();
            while (!stopped && cursor.moveToNext()) {
                long time = cursor.getLong(2);
                if (time <= latest || time > now || cursor.getLong(3) <= 0 || !ClipboardImages.supported(cursor.getString(1))) continue;
                String child = cursor.getString(0);
                String prefix = DocumentsContract.getTreeDocumentId(tree) + "/";
                if (child == null || !child.startsWith(prefix) || child.indexOf('/', prefix.length()) >= 0) continue;
                id = child;
                type = cursor.getString(1);
                latest = time;
            }
        }
        if (stopped || id == null) return false;
        Uri source = DocumentsContract.buildDocumentUriUsingTree(tree, id);
        return store.saveShot(source, type, latest, () -> !stopped && tree.toString().equals(store.prefs.getString("tree", null)));
    }
}
