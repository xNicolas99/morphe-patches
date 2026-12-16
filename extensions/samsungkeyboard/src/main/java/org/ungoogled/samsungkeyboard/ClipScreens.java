package org.ungoogled.samsungkeyboard;

import android.content.ContentResolver;
import android.content.ContentUris;
import android.database.ContentObserver;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;
import android.os.CancellationSignal;
import android.provider.DocumentsContract;
import android.provider.DocumentsContract.Document;
import android.provider.MediaStore;
import android.provider.MediaStore.Images.Media;

import java.io.IOException;

/** Watch only recent screenshots in a visible, eligible session. Never request media permissions. */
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
    private boolean running, notified, incomplete;
    private int retries;
    private volatile boolean stopped;

    ClipScreens(ClipShelf shelf, Uri tree) {
        this.shelf = shelf;
        this.tree = tree;
        store = shelf.store;
        resolver = store.app.getContentResolver();
        children = tree == null ? Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
                : DocumentsContract.buildChildDocumentsUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree));
        observer = new ContentObserver(shelf.main) {
            @Override public void onChange(boolean self) {
                retries = 0;
                if (running) notified = true;
                else schedule(400);
            }
        };
        if (tree == null) {
            // OEMs may notify either the primary volume or the aggregate external URI.
            for (Uri images : new Uri[]{children, Media.EXTERNAL_CONTENT_URI}) {
                try { resolver.registerContentObserver(images, true, observer); } catch (RuntimeException ignored) {}
            }
            schedule(200);
            return;
        }
        try {
            resolver.registerContentObserver(tree, true, observer);
        } catch (RuntimeException ignored) {}
        // FileSystemProvider also notifies the directory's document URI without the tree prefix.
        // Observe only this folder. Queries always use the selected tree and its read grant.
        try {
            resolver.registerContentObserver(DocumentsContract.buildChildDocumentsUri(tree.getAuthority(),
                    DocumentsContract.getTreeDocumentId(tree)), false, observer);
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
        incomplete = false;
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
                incomplete = true;
            } finally {
                boolean refresh = changed;
                shelf.main.post(() -> {
                    running = false;
                    if (stopped || !shelf.valid()) return;
                    if (store.shotSince() <= 0) {
                        stop();
                        shelf.changed();
                        return;
                    }
                    if (refresh) shelf.changed();
                    boolean retry = notified || (incomplete && retries++ < 2);
                    notified = false;
                    // Some file managers publish the row before writing its bytes.
                    schedule(retry ? 700 : 15000);
                });
            }
        });
    }

    boolean newest() throws IOException {
        long now = System.currentTimeMillis();
        long since = store.shotSince();
        if (since <= 0 || stopped) return false;
        if (tree == null) return newestMedia(now, since);
        long latest = Math.max(now - RECENT, Math.max(since, store.prefs.getLong("lastShot", 0)));
        String id = null, type = null;
        try (Cursor cursor = resolver.query(children, COLUMNS, null, null, null, cancel)) {
            if (cursor == null) throw new IOException();
            while (!stopped && cursor.moveToNext()) {
                long time = cursor.getLong(2);
                String mime = ClipboardImages.normalize(cursor.getString(1));
                if (time <= latest || time > now || !ClipboardImages.supported(mime)) continue;
                String child = cursor.getString(0);
                String prefix = DocumentsContract.getTreeDocumentId(tree) + "/";
                if (child == null || !child.startsWith(prefix) || child.indexOf('/', prefix.length()) >= 0) continue;
                if (!cursor.isNull(3) && cursor.getLong(3) <= 0) {
                    incomplete = true;
                    continue;
                }
                id = child;
                type = mime;
                latest = time;
            }
        }
        if (stopped || id == null) return false;
        Uri source = DocumentsContract.buildDocumentUriUsingTree(tree, id);
        return save(source, type, latest, since);
    }

    private boolean save(Uri source, String type, long time, long since) throws IOException {
        if (store.shotSince() != since || !store.saveShot(source, type, time, () -> !stopped
                && (tree == null ? !store.prefs.contains("tree") : tree.toString().equals(store.prefs.getString("tree", null)))))
            return false;
        java.io.File file = store.latest();
        if (!stopped && file != null) ClipBridge.send(store, store.uri(file), type, time, true);
        return true;
    }

    private static final String[] MEDIA_COLUMNS = {Media._ID, Media.RELATIVE_PATH, Media.MIME_TYPE,
            Media.DATE_ADDED, Media.DATE_TAKEN, Media.SIZE, Media.IS_PENDING, Media.IS_TRASHED};
    private static final String[] DIRECTORIES = {"DCIM/Screenshots/", "Pictures/Screenshots/", "Screenshots/",
            "DCIM/ScreenShots/", "Pictures/ScreenShots/", "DCIM/Bildschirmfotos/", "Pictures/Bildschirmfotos/"};

    private static boolean directory(String value) {
        for (String dir : DIRECTORIES) if (dir.equalsIgnoreCase(value)) return true;
        return false;
    }

    private boolean newestMedia(long now, long since) throws IOException {
        if (!store.canReadPhotos()) return false;
        long earliest = Math.max(now - RECENT, since);
        Bundle query = new Bundle();
        String[] args = java.util.Arrays.copyOf(DIRECTORIES, DIRECTORIES.length + 1);
        args[DIRECTORIES.length] = Long.toString(earliest / 1000);
        query.putString(ContentResolver.QUERY_ARG_SQL_SELECTION,
                Media.RELATIVE_PATH + " IN (" + String.join(",", java.util.Collections.nCopies(DIRECTORIES.length, "?"))
                + ") AND " + Media.DATE_ADDED + " >= ? AND " + Media.IS_PENDING + " = 0 AND " + Media.IS_TRASHED + " = 0");
        query.putStringArray(ContentResolver.QUERY_ARG_SQL_SELECTION_ARGS, args);
        query.putString(ContentResolver.QUERY_ARG_SQL_SORT_ORDER, Media.DATE_ADDED + " DESC, " + Media._ID + " DESC");
        query.putInt(ContentResolver.QUERY_ARG_LIMIT, 12);
        long last = store.prefs.getLong("lastShot", 0);
        long previous = store.prefs.getLong("lastMediaId", -1);
        long id = -1, latest = 0;
        String type = null;
        try (Cursor cursor = resolver.query(children, MEDIA_COLUMNS, query, cancel)) {
            if (cursor == null) throw new IOException();
            while (!stopped && cursor.moveToNext()) {
                long row = cursor.getLong(0);
                if (row <= 0 || !directory(cursor.getString(1)) || cursor.getInt(7) != 0) continue;
                String mime = ClipboardImages.normalize(cursor.getString(2));
                long added = cursor.getLong(3) * 1000L;
                long taken = cursor.getLong(4);
                if (!ClipboardImages.supported(mime) || added < earliest / 1000 * 1000 || added > now) continue;
                long time = taken > 0 ? taken : added;
                if (time < earliest || time > now || row == previous || time < last / 1000 * 1000) continue;
                if (cursor.getInt(6) != 0 || !cursor.isNull(5) && cursor.getLong(5) <= 0) {
                    incomplete = true;
                    continue;
                }
                // DATE_ADDED has second precision. Two consecutive captures may share the same second.
                if (time <= last && (taken > 0 || row <= previous || previous <= 0)) continue;
                if (time < latest || time == latest && row < id) continue;
                id = row;
                type = mime;
                latest = time;
            }
        }
        if (id < 0 || stopped) return false;
        if (!save(ContentUris.withAppendedId(children, id), type, Math.max(last + 1, latest), since)) return false;
        store.prefs.edit().putLong("lastMediaId", id).apply();
        return true;
    }
}
