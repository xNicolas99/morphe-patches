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
import java.util.TreeSet;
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
    private long scheduledAt, nextNotification, lastActivity;
    private File preparedFile;
    private Bitmap prepared;
    private int retries, hiddenChecks;
    private boolean restore;
    private long deliveryTime;
    private int deliveryAttempts;
    private boolean awaitingPublication = true;
    private volatile boolean stopped, querying, hidden;

    // Only metadata for the newest small burst lives on the serial worker. Never
    // persist document names or keep a second archive of files for the queue.
    private static final int MAX_BURST = 5;
    private static final int HANDOFF_GAP = 300;
    private final TreeSet<Shot> burst = new TreeSet<>();
    private long burstSince, burstAt;
    // The newest capture on offer broke a fixed limit. Written and read on the serial worker.
    private boolean refused;
    private boolean more;
    private long nextHandoff;

    private static final class Shot implements Comparable<Shot> {
        final long time, row;
        final String document, type;
        String key;

        Shot(long time, long row, String document, String type) {
            this.time = time;
            this.row = row;
            this.document = document;
            this.type = type;
        }

        @Override public int compareTo(Shot other) {
            int order = Long.compare(time, other.time);
            if (order != 0) return order;
            return document == null ? Long.compare(row, other.row) : document.compareTo(other.document);
        }
    }

    private void offer(Shot shot) {
        burst.add(shot);
        if (burst.size() > MAX_BURST) burst.pollFirst();
    }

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
        // FileSystemProvider can stop observing its directory when its cursor closes.
        // In folder mode these notifications are wake-ups only. Never read a MediaStore row.
        for (Uri images : new Uri[]{Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY), Media.EXTERNAL_CONTENT_URI}) {
            try { resolver.registerContentObserver(images, true, observer); } catch (RuntimeException ignored) {}
        }
        if (tree == null) {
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
        // Visibility can change between scans. Some overlays don't even deliver a
        // hidden layout, so also catch up on the first input event after a quiet gap.
        if (stopped) return;
        if (!shelf.service.isInputViewShown()) {
            hidden = restore = true;
            return;
        }
        long now = android.os.SystemClock.uptimeMillis();
        boolean quiet = lastActivity != 0 && now - lastActivity >= 2500;
        lastActivity = now;
        if (hidden || quiet) {
            hidden = false;
            requestScan(0);
        }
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
        long at = Math.max(nextHandoff, android.os.SystemClock.uptimeMillis() + delay);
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
            hidden = false;
            return true;
        }
        // The screenshot UI may briefly hide the IME without starting a new input session.
        hidden = restore = true;
        if (hiddenChecks++ < 4) schedule(hiddenChecks == 1 ? 100 : 650);
        return false;
    }

    private void next(boolean retry) {
        if (retry && retries < 2) schedule(++retries == 1 ? 700 : 1600);
        else {
            awaitingPublication = false;
            retries = 0;
            // Bound the delay even on OEMs which send neither kind of notification.
            schedule(tree == null ? 15000 : 5000);
        }
    }

    private void scan() {
        scheduledAt = 0;
        if (running || !visible()) return;
        running = true;
        lastActivity = android.os.SystemClock.uptimeMillis();
        incomplete = false;
        if (!ClipStore.run(() -> {
            boolean changed = false;
            ClipStatus result = ClipStatus.SCANNED;
            try {
                if (!stopped) changed = newest();
                if (refused) result = ClipStatus.REFUSED;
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
                    if (more) {
                        restore |= refresh;
                        // Give Samsung's async reader time to open each URI. Keep the
                        // existing one-previous-file limit and recheck visibility per item.
                        nextHandoff = android.os.SystemClock.uptimeMillis()
                                + (store.prefs.contains("pendingGridShot") ? 700 : HANDOFF_GAP);
                        schedule(0);
                        return;
                    }
                    if (refresh || restore) shelf.changed();
                    else if (statusChanged) shelf.update();
                    restore = false;
                    // A new document or pending MediaStore row may still be invisible
                    // even if an older screenshot was found.
                    boolean settling = awaitingPublication
                            && (shelf.scanStatus == ClipStatus.SCANNED || shelf.scanStatus == ClipStatus.REFUSED)
                            && (!refresh || retries == 0);
                    next(notified || incomplete || settling);
                    notified = false;
                });
            }
        })) {
            running = false;
            next(true);
        }
    }

    private boolean sameSource() {
        return tree == null ? !store.folderOnly() : tree.toString().equals(store.prefs.getString("tree", null));
    }

    boolean newest() throws IOException {
        more = false;
        if (store.followClock()) burst.clear();
        long now = System.currentTimeMillis();
        long since = store.shotSince();
        if (since <= 0 || stopped || hidden || !sameSource()) return false;
        if (since != burstSince || now < burstAt || now - burstAt > 5000) burst.clear();
        querying = true;
        try {
            // An unavailable Samsung provider must get its bounded retries before
            // another save can replace the single durable pending handoff.
            if (store.prefs.contains("pendingGridShot")) {
                if (deliverPending(since)) {
                    // A retry can coincide with a notification for a newer image.
                    incomplete = true;
                    return true;
                }
                if (store.prefs.contains("pendingGridShot") && deliveryAttempts < 3) return false;
            }
            if (stopped || hidden || store.shotSince() != since) return false;
            if (burst.isEmpty()) {
                burstSince = since;
                burstAt = now;
                refused = false;
                try {
                    if (tree == null) collectMedia(now, since);
                    else collectDocuments(now, since);
                } catch (IOException | RuntimeException error) {
                    burst.clear(); // Never use a partial or denied result.
                    throw error;
                }
                // On first use don't sweep unrelated older images into history. Keep
                // only the contiguous rapid series ending at the newest capture.
                if (!burst.isEmpty() && store.prefs.getLong("lastShot", 0) == 0) {
                    long earliest = burst.last().time;
                    for (Shot shot : burst.descendingSet()) {
                        if (earliest - shot.time > 1500) break;
                        earliest = shot.time;
                    }
                    while (burst.first().time < earliest) burst.pollFirst();
                }
                skipRefused();
            }
            if (stopped || hidden || burst.isEmpty()) return false;
            Shot shot = burst.first();
            long time = Math.max(store.prefs.getLong("lastShot", 0) + 1, shot.time);
            if (time > now) {
                // A backwards wall-clock change must not leave the burst timer running.
                if (time > now + 1) burst.clear();
                incomplete = true;
                return false;
            }
            burst.pollFirst();
            if (shot.time < now - RECENT) return false;
            Uri source = tree == null ? ContentUris.withAppendedId(children, shot.row)
                    : DocumentsContract.buildDocumentUriUsingTree(tree, shot.document);
            Set<String> seen = null;
            if (tree != null) {
                seen = store.prefs.getLong("docTime", 0) == shot.time
                        ? new HashSet<>(store.prefs.getStringSet("docSeen", Collections.emptySet())) : new HashSet<>();
                if (seen.size() >= 32 || !seen.add(documentKey(shot.document))) return false;
            }
            try {
                if (!save(source, shot.type, time, shot.time, since)) return false;
            } catch (ClipStore.Refused limit) {
                // Its content cannot change under the same time. Never copy it a second time.
                store.skipShot(key(shot));
                refused = burst.isEmpty();
                return false;
            }
            if (tree == null)
                store.prefs.edit().putLong("lastMediaId", shot.row).putLong("lastMediaTime", shot.time).apply();
            else store.prefs.edit().putLong("docTime", shot.time).putStringSet("docSeen", seen).apply();
            if (!stopped && !hidden) deliverPending(since);
            return true;
        } catch (SecurityException denied) {
            burst.clear();
            if (tree != null) shelf.main.post(() -> {
                if (!stopped) store.folderDenied(tree, since);
            });
            throw denied;
        } finally {
            if (stopped || hidden) burst.clear();
            more = !burst.isEmpty();
            querying = false;
        }
    }

    private static String key(Shot shot) throws IOException {
        if (shot.key == null) shot.key = ClipStore.shotKey(shot.time,
                shot.document == null ? Long.toString(shot.row) : documentKey(shot.document));
        return shot.key;
    }

    // Only after the first-use series is chosen. Otherwise an unrelated older image would take the place
    // of a refused newest one.
    private void skipRefused() throws IOException {
        Set<String> skipped = store.skippedShots();
        if (burst.isEmpty() || skipped.isEmpty()) return;
        refused = skipped.contains(key(burst.last()));
        java.util.Iterator<Shot> shots = burst.iterator();
        while (shots.hasNext()) if (skipped.contains(key(shots.next()))) shots.remove();
    }

    private static String documentKey(String id) throws IOException {
        try {
            byte[] key = MessageDigest.getInstance("SHA-256").digest(id.getBytes(StandardCharsets.UTF_8));
            return android.util.Base64.encodeToString(key, android.util.Base64.NO_WRAP);
        } catch (NoSuchAlgorithmException unavailable) {
            throw new IOException(unavailable);
        }
    }

    private void collectDocuments(long now, long since) throws IOException {
        long last = store.prefs.getLong("lastShot", 0);
        long previous = store.prefs.getLong("docTime", last);
        Set<String> seen = store.prefs.getStringSet("docSeen", Collections.emptySet());
        long earliest = Math.max(now - RECENT, since);
        String prefix = DocumentsContract.getTreeDocumentId(tree) + "/";
        try (Cursor cursor = resolver.query(children, COLUMNS, null, null, null, cancel)) {
            if (cursor == null) throw new IOException();
            while (!stopped && !hidden && cursor.moveToNext()) {
                long time = cursor.getLong(2);
                String mime = ClipboardImages.normalize(cursor.getString(1));
                if (time <= earliest || time < previous || time > now || !ClipboardImages.supported(mime)) continue;
                String child = cursor.getString(0);
                if (child == null || !child.startsWith(prefix) || child.indexOf('/', prefix.length()) >= 0) continue;
                if (!cursor.isNull(3) && cursor.getLong(3) <= 0) {
                    incomplete = true;
                    continue;
                }
                // Keep only fingerprints for the latest time bucket. Legacy installs have
                // no fingerprints, so skip that first ambiguous bucket instead of replaying it.
                if (time == previous && (seen.isEmpty() || seen.size() >= 32 || seen.contains(documentKey(child)))) continue;
                offer(new Shot(time, 0, child, mime));
            }
        }
    }

    private boolean save(Uri source, String type, long time, long sourceTime, long since) throws IOException {
        return store.shotSince() == since && store.saveShot(source, type, time, sourceTime,
                () -> !stopped && !hidden && sameSource(),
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
                || time <= store.handled("gridShot")) {
            store.prefs.edit().remove("pendingGridShot").apply();
            return false;
        }
        if (deliveryTime != time) {
            deliveryTime = time;
            deliveryAttempts = 0;
        }
        if (stopped || hidden || deliveryAttempts >= 3 || store.shotSince() != since) return false;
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

    private void collectMedia(long now, long since) throws IOException {
        if (!store.canReadPhotos()) return;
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
        try (Cursor cursor = resolver.query(children, MEDIA_COLUMNS, query, cancel)) {
            if (cursor == null) throw new IOException();
            while (!stopped && !hidden && cursor.moveToNext()) {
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
                offer(new Shot(time, row, null, mime));
            }
        }
    }
}
