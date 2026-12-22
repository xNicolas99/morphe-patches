package org.ungoogled.samsungkeyboard;

import android.content.ContentResolver;
import android.content.ContentUris;
import android.database.ContentObserver;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.Bundle;
import android.os.CancellationSignal;
import android.provider.DocumentsContract;
import android.provider.DocumentsContract.Document;
import android.provider.MediaStore;
import android.provider.MediaStore.Images.Media;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

/** Watch only recent screenshots in a visible, eligible session. Never request media permissions. */
final class ClipScreens {
    static final long RECENT = 5 * 60000L;
    // Cancellation must not queue behind the provider query it needs to unblock.
    // Only one query can run on ClipStore's serial worker.
    private static final ThreadPoolExecutor CANCELLATIONS = new ThreadPoolExecutor(0, 1, 5,
            TimeUnit.SECONDS, new ArrayBlockingQueue<>(1), new ThreadPoolExecutor.DiscardOldestPolicy());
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
    private long scheduledAt, nextNotification;
    private File preparedFile;
    private Bitmap prepared;
    private int retries, hiddenChecks;
    private boolean restore;
    private long deliveryTime;
    private int deliveryAttempts;
    private boolean awaitingPublication = true;
    private volatile boolean stopped, querying;

    ClipScreens(ClipShelf shelf, Uri tree) {
        this.shelf = shelf;
        this.tree = tree;
        store = shelf.store;
        resolver = store.app.getContentResolver();
        children = tree == null ? Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
                : DocumentsContract.buildChildDocumentsUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree));
        observer = new ContentObserver(shelf.main) {
            @Override public void onChange(boolean self) {
                // First signal is immediate. Coalesce any burst of related notifications.
                long now = android.os.SystemClock.uptimeMillis();
                long delay = Math.max(0, nextNotification - now);
                if (delay == 0) nextNotification = now + 600;
                requestScan(delay);
            }
        };
        if (tree == null) {
            // OEMs may notify either the primary volume or the aggregate external URI.
            for (Uri images : new Uri[]{children, Media.EXTERNAL_CONTENT_URI}) {
                try { resolver.registerContentObserver(images, true, observer); } catch (RuntimeException ignored) {}
            }
            // Some editors restart input before the former 200 ms delay has elapsed.
            // Post once so a closed or hidden session still gets a chance to cancel.
            schedule(0);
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
        schedule(0);
    }

    void resume() {
        // The short hidden-view retries may already have run out during a system overlay.
        if (restore && !running && scheduledAt == 0) requestScan(0);
    }

    void clipboardOpened() {
        requestScan(0);
    }

    private void requestScan(long delay) {
        if (stopped) return;
        awaitingPublication = true;
        retries = 0;
        hiddenChecks = 0;
        if (running) notified = true;
        else schedule(delay);
    }

    private void schedule(long delay) {
        // A burst of media changes must not keep pushing the first scan into the future.
        long at = android.os.SystemClock.uptimeMillis() + delay;
        if (stopped || scheduledAt != 0 && scheduledAt <= at) return;
        scheduledAt = at;
        shelf.main.removeCallbacks(scan);
        shelf.main.postAtTime(scan, at);
    }

    void stop() {
        stopped = true;
        clearThumbnail();
        shelf.main.removeCallbacks(scan);
        try { resolver.unregisterContentObserver(observer); } catch (RuntimeException ignored) {}
        if (querying) CANCELLATIONS.execute(() -> {
            try { cancel.cancel(); } catch (RuntimeException ignored) {}
        });
    }

    private boolean visible() {
        if (stopped || !shelf.sameField()) return false;
        if (shelf.service.isInputViewShown()) {
            hiddenChecks = 0;
            return true;
        }
        // The screenshot UI may briefly hide the IME without starting a new input session.
        restore = true;
        if (hiddenChecks++ < 4) schedule(hiddenChecks == 1 ? 100 : 650);
        return false;
    }

    private void next(boolean retry) {
        if (retry && retries < 2) schedule(++retries == 1 ? 700 : 1600);
        else {
            awaitingPublication = false;
            retries = 0;
            schedule(15000);
        }
    }

    private void scan() {
        scheduledAt = 0;
        if (running || !visible()) return;
        running = true;
        incomplete = false;
        if (!ClipStore.run(() -> {
            boolean changed = false;
            ClipStatus result = ClipStatus.SCANNED;
            try {
                if (!stopped) changed = newest();
            } catch (ClipStore.Full full) {
                result = ClipStatus.LIMIT;
            } catch (SecurityException denied) {
                result = tree == null ? ClipStatus.MEDIA_DENIED : ClipStatus.FOLDER;
            } catch (RuntimeException | IOException ignored) {
                result = ClipStatus.SCAN;
                incomplete = true;
            } finally {
                boolean refresh = changed;
                ClipStatus status = result;
                shelf.main.post(() -> {
                    running = false;
                    if (stopped) return;
                    boolean statusChanged = shelf.scanStatus != status;
                    shelf.scanStatus = status;
                    if (!visible()) return;
                    if (store.shotSince() <= 0) {
                        stop();
                        shelf.changed();
                        return;
                    }
                    if (refresh || restore) shelf.changed();
                    else if (statusChanged) shelf.update();
                    restore = false;
                    // A pending MediaStore row can be invisible even if an older screenshot
                    // was found. Keep the bounded follow-up after the first successful read.
                    boolean settling = awaitingPublication && shelf.scanStatus == ClipStatus.SCANNED
                            && (!refresh || tree == null && retries == 0);
                    next(notified || incomplete || settling);
                    notified = false;
                });
            }
        })) {
            running = false;
            next(true);
        }
    }

    boolean newest() throws IOException {
        long now = System.currentTimeMillis();
        long since = store.shotSince();
        if (since <= 0 || stopped) return false;
        querying = true;
        try {
            if (stopped) return false;
            boolean changed;
            try {
                changed = tree == null ? newestMedia(now, since) : newestDocument(now, since);
            } catch (SecurityException denied) {
                if (tree != null) shelf.main.post(() -> {
                    if (!stopped) store.folderDenied(tree, since);
                });
                throw denied;
            }
            boolean delivered = !stopped && deliverPending(since);
            return changed || delivered;
        } finally {
            querying = false;
        }
    }

    private static String documentKey(String id) throws IOException {
        try {
            byte[] key = MessageDigest.getInstance("SHA-256").digest(id.getBytes(StandardCharsets.UTF_8));
            return android.util.Base64.encodeToString(key, android.util.Base64.NO_WRAP);
        } catch (NoSuchAlgorithmException unavailable) {
            throw new IOException(unavailable);
        }
    }

    private boolean newestDocument(long now, long since) throws IOException {
        long last = store.prefs.getLong("lastShot", 0);
        long previous = store.prefs.getLong("docTime", last);
        Set<String> seen = store.prefs.getStringSet("docSeen", Collections.emptySet());
        long earliest = Math.max(now - RECENT, since);
        long latest = previous;
        boolean tied = false;
        String id = null, type = null;
        try (Cursor cursor = resolver.query(children, COLUMNS, null, null, null, cancel)) {
            if (cursor == null) throw new IOException();
            while (!stopped && cursor.moveToNext()) {
                long time = cursor.getLong(2);
                String mime = ClipboardImages.normalize(cursor.getString(1));
                if (time <= earliest || time < latest || time > now || !ClipboardImages.supported(mime)) continue;
                String child = cursor.getString(0);
                String prefix = DocumentsContract.getTreeDocumentId(tree) + "/";
                if (child == null || !child.startsWith(prefix) || child.indexOf('/', prefix.length()) >= 0) continue;
                if (!cursor.isNull(3) && cursor.getLong(3) <= 0) {
                    incomplete = true;
                    continue;
                }
                // Keep only fingerprints for the latest time bucket. Legacy installs have
                // no fingerprints, so skip that first ambiguous bucket instead of replaying it.
                if (time == previous && (seen.isEmpty() || seen.size() >= 32 || seen.contains(documentKey(child)))) continue;
                tied = time == latest && id != null;
                id = child;
                type = mime;
                latest = time;
            }
        }
        if (stopped || id == null) return false;
        Uri source = DocumentsContract.buildDocumentUriUsingTree(tree, id);
        long timestamp = Math.max(last + 1, latest);
        if (timestamp > now) {
            incomplete = true;
            return false;
        }
        Set<String> updated = latest == previous ? new HashSet<>(seen) : new HashSet<>();
        updated.add(documentKey(id));
        if (!save(source, type, timestamp, latest, since)) return false;
        store.prefs.edit().putLong("docTime", latest).putStringSet("docSeen", updated).apply();
        incomplete |= tied;
        return true;
    }

    private boolean save(Uri source, String type, long time, long sourceTime, long since) throws IOException {
        return store.shotSince() == since && store.saveShot(source, type, time, sourceTime, () -> !stopped
                && (tree == null ? !store.prefs.contains("tree") : tree.toString().equals(store.prefs.getString("tree", null))),
                (file, image) -> shelf.main.post(() -> {
                    if (stopped) return;
                    preparedFile = file;
                    prepared = image;
                }));
    }

    // Reuse the already validated, sampled bitmap only in this session for this exact file.
    Bitmap preparedThumbnail(File file) {
        return file != null && file.equals(preparedFile) ? prepared : null;
    }

    void clearThumbnail() {
        prepared = null;
        preparedFile = null;
    }

    // Runs only on the serial clipboard worker. Never infer a missing insert from an empty
    // Samsung grid. The user may have cleared it, and successful inserts return null.
    private boolean deliverPending(long since) {
        long time = store.prefs.getLong("pendingGridShot", 0);
        if (time <= 0) return false;
        java.io.File file = store.latest();
        if (!store.acceptsNative(store.prefs.getLong("shotSourceTime", time))
                || file == null || time < since || time != store.prefs.getLong("lastShot", 0)
                || time <= store.prefs.getLong("gridShot", 0)) {
            store.prefs.edit().remove("pendingGridShot").apply();
            return false;
        }
        if (deliveryTime != time) {
            deliveryTime = time;
            deliveryAttempts = 0;
        }
        if (stopped || deliveryAttempts >= 3 || store.shotSince() != since) return false;
        deliveryAttempts++;
        ClipBridge.send(store, store.uri(file), ClipStore.mime(file), time, true);
        if (store.prefs.getLong("gridShot", 0) == time) return true;
        if (deliveryAttempts < 3) incomplete = true;
        return false;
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
        long lastSource = store.prefs.getLong("lastMediaTime", last);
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
                // Some providers round DATE_TAKEN too. Distinguish ties by ID, keeping the
                // original timestamp separate from the monotonic clipboard timestamp.
                if (time <= last && (previous <= 0 || row <= previous || taken > 0 && time < lastSource)) continue;
                if (time < latest || time == latest && row < id) continue;
                id = row;
                type = mime;
                latest = time;
            }
        }
        if (id < 0 || stopped) return false;
        long timestamp = Math.max(last + 1, latest);
        if (timestamp > now) {
            incomplete = true;
            return false;
        }
        if (!save(ContentUris.withAppendedId(children, id), type, timestamp, latest, since)) return false;
        store.prefs.edit().putLong("lastMediaId", id).putLong("lastMediaTime", latest).apply();
        return true;
    }
}
