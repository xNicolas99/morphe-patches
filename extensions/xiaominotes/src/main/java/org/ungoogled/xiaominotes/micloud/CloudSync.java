package org.ungoogled.xiaominotes.micloud;

import android.app.Activity;
import android.content.Context;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.webkit.WebSettings;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.util.HashSet;
import java.util.Set;

/**
 * Experimental two-way sync with Xiaomi Cloud through the website's own calls (off by default). One run:
 * pull (the website's /note/sync/full/ changes since the last syncTag; the first run lists everything like the import),
 * then push (POST /note/note/<id> with the tag last seen, /note/note for notes made here, /note/full/<id>/delete for
 * synced notes deleted here, /note/folder for new folders).
 * Never overwrites silently: the cloud refuses an update whose tag is stale, and whenever both sides changed a note both
 * versions are kept (the cloud's comes down as "<title> (conflict)", ours goes up as a new note). Deletions only travel
 * for notes that were synced before; one side deleting while the other edited keeps the edit. Hidden (private) and
 * end-to-end encrypted notes are never touched, and nothing is uploaded to an end-to-end encrypted account.
 * Runs when asked ("Sync now") and when Notes' note list opens (at most every few minutes); there is no background job.
 */
public final class CloudSync extends CloudImporter {
    private static final long APP_OPEN_INTERVAL = 5 * 60_000L;
    private static final long CHECK_INTERVAL = 30_000L;
    private static volatile long lastAppOpenRun;
    private static volatile long lastCheck;
    private static volatile boolean warnedSignIn;

    private final CloudFormat.Report report = new CloudFormat.Report();
    private boolean e2ee;

    CloudSync(Context context, MiCloudApi api, State state, NotesStore store, Listener listener) {
        super(context, api, state, store, listener);
        syncMode = true;
    }

    // ---- the run

    private static final String MISSING_NOTES =
        "Some synced notes are missing locally. Check the Notes database and use Import from Xiaomi Cloud to restore them.";

    Result sync() throws IOException {
        // The sync map lives in a separate database. A missing row is not a deletion request.
        if (!store.containsAll(state.trackedIds()) || !store.strangers(state.notes()).isEmpty()) throw new IOException(MISSING_NOTES);
        detectFormat();
        String tag = state.get("syncTag");
        e2ee = state.flag("e2ee");
        if (tag == null) {
            progress("Reading the list of notes…", 0, 0);
            Listing listing = listAll();
            e2ee = false;
            importFolders(listing.folders);
            int done = 0;
            for (JSONObject e : listing.entries) {
                if (cancelled) throw new IOException("cancelled");
                if (encrypted(e)) e2ee = true;
                if (isNote(e) && isNormal(e)) importNote(e);
                progress("Syncing…", ++done, listing.entries.size());
            }
            retryUnread(listing);
            tag = listing.syncTag;
        } else {
            tag = pull(tag);
            retryUnread(null);
        }
        repairFiles();
        if (tag != null) state.set("syncTag", tag);
        state.set("format", format);
        state.flag("e2ee", e2ee);
        if (e2ee) {
            MiCloudApi.log("end-to-end encrypted account: not uploading");
        } else {
            push();
        }
        if (complete()) state.set("lastSync", String.valueOf(System.currentTimeMillis()));
        state.set("needsSignIn", null);
        state.set("lastSyncError", null);
        return result;
    }

    private boolean complete() {
        return unsentMediaNotes == 0 && refused == 0 && unmatched == 0 && state.unread().isEmpty();
    }

    static boolean isNormal(JSONObject e) {
        String status = e.optString("status", "normal");
        return status.isEmpty() || "normal".equals(status);
    }

    /** The website's incremental call: everything changed since [tag], as long as it says there is more. */
    private String pull(String tag) throws IOException {
        for (int round = 0; round < 50; round++) {
            if (cancelled) throw new IOException("cancelled");
            progress("Checking Xiaomi Cloud for changes…", 0, 0);
            JSONObject view = new JSONObject();
            try {
                view.put("note_view", new JSONObject().put("syncTag", tag));
            } catch (JSONException e) {
                throw new IOException(e);
            }
            JSONObject data = api.get(path("/sync/full/"), MiCloudApi.map("data", view.toString(), "inactiveTime", "10"));
            JSONObject noteView = data.optJSONObject("note_view");
            if (noteView == null) throw new IOException("sync answer without note_view");
            if (noteView.optInt("code", 0) != 0) throw new IOException("sync error " + noteView.optInt("code"));
            JSONObject changes = noteView.optJSONObject("data");
            if (changes == null) return tag;
            JSONArray folders = changes.optJSONArray("folders");
            if (folders != null) {
                java.util.List<JSONObject> list = new java.util.ArrayList<>();
                for (int i = 0; i < folders.length(); i++) if (folders.optJSONObject(i) != null) list.add(folders.optJSONObject(i));
                importFolders(list);
            }
            JSONArray entries = changes.optJSONArray("entries");
            if (entries != null) {
                for (int i = 0; i < entries.length(); i++) {
                    JSONObject e = entries.optJSONObject(i);
                    if (e == null || !isNote(e)) continue;
                    if (encrypted(e) && isNormal(e)) e2ee = true;
                    if (isNormal(e)) importNote(e);
                    else deletedInCloud(e);
                    progress("Syncing…", i + 1, entries.length());
                }
            }
            String next = str(changes, "syncTag");
            if (!next.isEmpty()) tag = next;
            if (!changes.optBoolean("haveExtra", false)) return tag;
        }
        if (!state.unconfirmed().isEmpty()) {
            // An unconfirmed note may be in the part not read yet. Keep the progress, send nothing.
            state.set("syncTag", tag);
            throw new IOException("Xiaomi Cloud has more changes. Sync again to continue.");
        }
        return tag;
    }

    /** A synced note deleted in the cloud goes to Recently deleted here, unless it was edited here since. */
    private void deletedInCloud(JSONObject e) throws IOException {
        String id = str(e, "id");
        state.read(id);
        State.Note known = state.note(id);
        if (known == null) return;
        for (int attempt = 0; ; attempt++) {
            Object[] local = store.note(known.localId);
            if (local == null) throw new IOException(MISSING_NOTES);
            if (local[NotesStore.DELETED] != null) break;
            if (!matchesCloud(local, known)) {
                // Edited here, deleted there: keep the edit; it goes up again as a new note.
                result.conflicts++;
                break;
            }
            Object[] next = local.clone();
            next[NotesStore.DELETED] = System.currentTimeMillis();
            try {
                if (store.replaceNote(local, next) > 0) {
                    result.deletedFromCloud++;
                    break;
                }
            } catch (Exception ex) {
                throw new IOException("could not delete note: " + ex, ex);
            }
            if (attempt == 4) throw new IOException("the note is being edited");
        }
        state.removeNote(known.cloudId);
    }

    // ---- push

    private int refused;
    /** Notes changed or deleted here whose cloud id from before a format change is not in the new list. */
    private int unmatched;

    private interface Step {
        void run() throws IOException;
    }

    /** One note's upload; the cloud refusing it (an error code) skips that note, a lost session stops the run. */
    private void attempt(Step step) throws IOException {
        try {
            step.run();
        } catch (MiCloudApi.ApiError e) {
            Log.w(MiCloudApi.TAG, "upload refused: " + e.getMessage());
            refused++;
        } catch (MiCloudApi.HttpError e) {
            if (!refused(e)) throw e;
            Log.w(MiCloudApi.TAG, "upload refused: " + e.getMessage());
            refused++;
        }
    }

    /** An answer about this one request (too large, malformed), after which nothing can have been stored. */
    private static boolean refused(MiCloudApi.HttpError e) {
        return e.status >= 400 && e.status < 500 && e.status != 408 && e.status != 429;
    }

    /** The cloud's own version of one note, while sending: if it cannot be read, only this note waits. */
    private JSONObject current(String id, JSONObject listed) throws IOException {
        try {
            listed.put("id", id);
            return detail(id, listed);
        } catch (MiCloudApi.HttpError e) {
            throw new MiCloudApi.ApiError(e.host, e.step, e.status, "HTTP " + e.status);
        } catch (JSONException e) {
            throw new IOException(e);
        }
    }

    private void push() throws IOException {
        progress("Sending changes to Xiaomi Cloud…", 0, 0);
        // A cloud note that could not be read may be the one an unconfirmed upload made: do not send that one again yet.
        Set<Long> held = new HashSet<>();
        if (!state.unread().isEmpty()) for (State.Unconfirmed u : state.unconfirmed()) held.add(u.localId);
        for (State.Note n : state.notes()) {
            if (cancelled) throw new IOException("cancelled");
            if (e2ee) return;
            if (HIDDEN_FOLDER.equals(n.cloudFolder) || held.contains(n.localId)) continue;
            Object[] local = store.note(n.localId);
            if (local == null) throw new IOException(MISSING_NOTES);
            JSONObject entry = json(n.entry);
            if (entry.has(OLD_FORMAT)) {
                if (local[NotesStore.DELETED] != null || !hash(local).equals(n.hash)) unmatched++;
                continue;
            }
            if (local[NotesStore.DELETED] != null) {
                attempt(() -> deleteInCloud(n));
                continue;
            }
            if (Boolean.TRUE.equals(local[NotesStore.PRIVATE])) continue;
            String hash = hash(local);
            if (keepLocal(local, cloudFiles(entry))) continue;
            if (hash.equals(n.hash)) continue;
            attempt(() -> {
                if (special(entry) || losesCards(n, entry)) {
                    // A mind map or handwriting note, or cards Notes cannot show, came down as text; the text goes up as
                    // a note of its own instead of replacing the original.
                    if (keepLocal(local, java.util.Collections.emptySet())) return;
                    state.removeNote(n.cloudId);
                    createInCloud(local);
                    return;
                }
                if (hash.equals(state.replaced(n.localId))) {
                    // The text the cloud's version had replaced is back: a screen that still had it open saved it again.
                    JSONObject full = current(n.cloudId, new JSONObject());
                    if (leave(n, full)) return;
                    keepBoth(n, local, full);
                    return;
                }
                updateInCloud(n, local, hash);
            });
        }
        Set<Long> mapped = state.trackedIds();
        for (long[] row : store.plainNotes()) {
            if (cancelled) throw new IOException("cancelled");
            if (e2ee) return;
            if (row[2] != 0 || mapped.contains(row[0]) || held.contains(row[0])) continue;
            Object[] local = store.note(row[0]);
            if (local == null || blank(local[NotesStore.TITLE]) && blank(local[NotesStore.CONTENT])) continue;
            attempt(() -> createInCloud(local));
        }
    }

    private static boolean blank(Object s) {
        return s == null || s.toString().trim().isEmpty();
    }

    /** Cloud notes that are not text: a mind map or handwriting. */
    private static boolean special(JSONObject entry) {
        String type = entry.optString("type", "");
        return "mind".equals(json(entry.opt("extraInfo")).optString("note_content_type")) || "mindMap".equals(type)
            || "handNote".equals(type);
    }

    /** Notes recorded by an older version of this sync do not say it yet: the cloud's own text does. */
    private boolean losesCards(State.Note n, JSONObject entry) throws IOException {
        if (format.isEmpty()) return false;
        if (entry.has(CARDS)) return CARDS_LOST.equals(entry.optString(CARDS));
        JSONObject full = current(n.cloudId, new JSONObject());
        return losesCards(full.optString("content", ""), full.opt("subNotes"));
    }

    private int unsentMediaNotes;

    private boolean keepLocal(Object[] local, Set<String> files) {
        if (!CloudFormat.hasLocalMedia((String) local[NotesStore.CONTENT], files)) return false;
        unsentMediaNotes++;
        return true;
    }

    private String cloudContent(String markdown, Set<String> files) {
        return format.isEmpty() ? CloudFormat.toMiui(markdown, files, report) : CloudFormat.toMarkdown(markdown, files, report);
    }

    private void putBody(JSONObject entry, Object[] local, Set<String> files) throws JSONException {
        String markdown = (String) local[NotesStore.CONTENT];
        entry.put("content", cloudContent(markdown, files));
        JSONObject extra = json(entry.opt("extraInfo"));
        extra.put("title", local[NotesStore.TITLE] == null ? "" : local[NotesStore.TITLE]);
        if (format.isEmpty() && !extra.has("note_content_type")) extra.put("note_content_type", "common");
        entry.put("extraInfo", extra.toString());
        if (!format.isEmpty()) {
            entry.put("snippet", CloudFormat.snippet(markdown));
            if (!entry.has("type")) entry.put("type", "mdNote");
        }
        Object updated = local[NotesStore.UPDATED];
        entry.put("modifyDate", updated instanceof Long && (Long) updated > 0 ? (Long) updated : System.currentTimeMillis());
    }

    private void updateInCloud(State.Note n, Object[] local, String hash) throws IOException {
        JSONObject entry = json(n.entry);
        JSONObject data;
        try {
            entry.put("id", n.cloudId);
            entry.put("tag", n.tag);
            putBody(entry, local, cloudFiles(entry));
            entry.put("folderId", cloudFolder((Long) local[NotesStore.FOLDER], n.cloudFolder));
        } catch (JSONException e) {
            throw new IOException(e);
        }
        data = send(path("/note/" + n.cloudId), strip(entry), local);
        if (data.optBoolean("conflict", false)) {
            // The upload stays marked until the cloud's version was read and dealt with.
            JSONObject theirs = data.optJSONObject("conflictEntry");
            JSONObject full = current(n.cloudId, theirs != null ? theirs : new JSONObject());
            if (leave(n, full)) return;
            if (fingerprint(full).equals(fingerprint(entry))) {
                // An earlier attempt of ours arrived late: both sides already say the same.
                remember(full, n.localId, hash);
                return;
            }
            // Changed in the cloud meanwhile.
            keepBoth(n, local, full);
            return;
        }
        n.tag = str(data, "tag").isEmpty() ? n.tag : str(data, "tag");
        n.modify = data.optLong("modifyDate", n.modify);
        n.hash = hash;
        n.cloudFolder = entry.optString("folderId", n.cloudFolder);
        try {
            entry.put("tag", n.tag);
            entry.put("modifyDate", n.modify);
        } catch (JSONException ignored) {
        }
        JSONObject meta = strip(entry);
        try {
            if (!format.isEmpty()) meta.put(CARDS, CARDS_KEPT);
        } catch (JSONException ignored) {
        }
        record(n, meta, local);
        result.uploadedChanges++;
    }

    /** The cloud's version comes down as a copy, ours goes up as a new note. */
    private void keepBoth(State.Note n, Object[] local, JSONObject full) throws IOException {
        Content c = content(full);
        if (c != null) writeLocal(full, c, null, null, true);
        else state.removeNote(n.cloudId);
        state.confirmed(n.localId);
        result.conflicts++;
        createInCloud(local);
    }

    /** A note that was hidden or encrypted in the cloud meanwhile stays there as it is, and the one here stays here. */
    private boolean leave(State.Note n, JSONObject full) {
        if (!skipped(full)) return false;
        if (encrypted(full)) {
            e2ee = true;
            state.flag("e2ee", true);
        } else {
            n.cloudFolder = HIDDEN_FOLDER;
            state.put(n);
        }
        return true;
    }

    /**
     * Sends a note. Noted before that: without an answer, the next complete pull shows whether it arrived. The caller
     * clears the note of it by recording the answer.
     */
    private JSONObject send(String path, JSONObject entry, Object[] local) throws IOException {
        State.Unconfirmed u = new State.Unconfirmed();
        u.localId = (Long) local[NotesStore.ID];
        u.identity = identity(local);
        u.hash = State.hash((String) local[NotesStore.TITLE], (String) local[NotesStore.CONTENT]);
        u.sent = fingerprint(entry);
        state.unconfirmed(u);
        try {
            return api.post(path, MiCloudApi.map("entry", entry.toString()));
        } catch (MiCloudApi.ApiError | MiCloudApi.SessionExpired | MiCloudApi.RegionMoved notAccepted) {
            state.confirmed(u.localId);
            throw notAccepted;
        } catch (MiCloudApi.HttpError e) {
            if (refused(e)) state.confirmed(u.localId);
            throw e;
        }
    }

    private void createInCloud(Object[] local) throws IOException {
        if (keepLocal(local, java.util.Collections.emptySet())) return;
        JSONObject entry = new JSONObject();
        JSONObject data;
        try {
            putBody(entry, local, new HashSet<>());
            Object created = local[NotesStore.CREATED];
            entry.put("createDate", created instanceof Long && (Long) created > 0 ? created : System.currentTimeMillis());
            entry.put("colorId", 0);
            entry.put("folderId", cloudFolder((Long) local[NotesStore.FOLDER], null));
        } catch (JSONException e) {
            throw new IOException(e);
        }
        data = send(path("/note"), entry, local);
        JSONObject made = data.optJSONObject("entry");
        if (made == null || str(made, "id").isEmpty()) throw new IOException("the cloud did not create the note");
        State.Note n = new State.Note();
        n.cloudId = str(made, "id");
        n.localId = (Long) local[NotesStore.ID];
        n.tag = str(made, "tag");
        n.modify = made.optLong("modifyDate", 0L);
        n.hash = State.hash((String) local[NotesStore.TITLE], (String) local[NotesStore.CONTENT]);
        n.cloudFolder = str(made, "folderId");
        JSONObject meta = strip(made);
        try {
            if (!meta.has("extraInfo")) meta.put("extraInfo", entry.get("extraInfo"));
            if (!format.isEmpty()) meta.put(CARDS, CARDS_KEPT);
        } catch (JSONException ignored) {
        }
        record(n, meta, local);
        result.uploaded++;
    }

    /** A synced note deleted here goes to the cloud's trash (recoverable there), unless the cloud changed it since. */
    private void deleteInCloud(State.Note n) throws IOException {
        JSONObject data = api.post(path("/full/" + n.cloudId + "/delete"), MiCloudApi.map("tag", n.tag, "purge", "false"));
        if (data.optBoolean("conflict", false)) {
            // Edited in the cloud meanwhile: keep the edit and bring it back here. Until that worked the record stays.
            JSONObject listed = data.optJSONObject("conflictEntry");
            JSONObject full = current(n.cloudId, listed != null ? listed : new JSONObject());
            Content c = skipped(full) ? null : content(full);
            if (c != null) writeLocal(full, c, null, null, false);
            else state.removeNote(n.cloudId);
            result.conflicts++;
            return;
        }
        state.removeNote(n.cloudId);
        result.deletedInCloud++;
    }

    /** The cloud folder for a local folder, created in the cloud if it is new; "0" for no folder. */
    private String cloudFolder(Long localFolder, String fallback) throws IOException {
        if (localFolder == null || localFolder <= 0) return NO_FOLDER;
        String known = state.cloudFolder(localFolder);
        if (known != null) return known;
        String name = store.folderName(localFolder);
        if (name == null) return fallback != null ? fallback : NO_FOLDER;
        JSONObject entry = new JSONObject();
        try {
            long now = System.currentTimeMillis();
            entry.put("subject", name);
            entry.put("createDate", now);
            entry.put("modifyDate", now);
        } catch (JSONException e) {
            throw new IOException(e);
        }
        JSONObject made = api.post(path("/folder"), MiCloudApi.map("entry", entry.toString())).optJSONObject("entry");
        if (made == null || str(made, "id").isEmpty()) throw new IOException("the cloud did not create folder " + name);
        state.putFolder(str(made, "id"), localFolder, str(made, "tag"), name);
        result.folders++;
        return str(made, "id");
    }

    /** The fields the website sends back for a note (it picks the same ones). */
    private JSONObject strip(JSONObject e) {
        String[] keep = format.isEmpty()
            ? new String[] {"id", "tag", "status", "createDate", "modifyDate", "colorId", "content", "setting", "folderId", "alertDate", "extraInfo"}
            : new String[] {"id", "tag", "type", "status", "createDate", "modifyDate", "colorId", "content", "folderId", "alertDate", "extraInfo", "snippet", "subNotes", "setting"};
        JSONObject out = new JSONObject();
        for (String k : keep) {
            Object v = e.opt(k);
            if (v == null) continue;
            try {
                out.put(k, v);
            } catch (JSONException ignored) {
            }
        }
        return out;
    }

    String syncSummary() {
        StringBuilder sb = new StringBuilder(!complete() ? "Sync incomplete." : "Synced.");
        java.util.List<String> parts = new java.util.ArrayList<>();
        if (result.imported > 0) parts.add(result.imported + " new from the cloud");
        if (result.updated > 0) parts.add(result.updated + " updated from the cloud");
        if (result.uploaded > 0) parts.add(result.uploaded + " new sent to the cloud");
        if (result.uploadedChanges > 0) parts.add(result.uploadedChanges + (result.uploadedChanges == 1 ? " change" : " changes") + " sent to the cloud");
        if (result.deletedInCloud > 0) parts.add(result.deletedInCloud + " deleted in the cloud");
        if (result.deletedFromCloud > 0) parts.add(result.deletedFromCloud + " moved to Recently deleted");
        if (result.conflicts > 0) parts.add(result.conflicts + " changed on both sides (kept both)");
        if (result.encrypted > 0) parts.add(result.encrypted + " encrypted skipped");
        if (unsentMediaNotes > 0) parts.add(unsentMediaNotes + (unsentMediaNotes == 1
            ? " note kept on this phone only" : " notes kept on this phone only") + " (local pictures or recordings)");
        if (report.localOnlyFiles > 0) parts.add(report.localOnlyFiles + (report.localOnlyFiles == 1
            ? " picture or recording was not uploaded (it stays on this phone)" : " pictures or recordings were not uploaded (they stay on this phone)"));
        if (refused > 0) parts.add(refused + (refused == 1 ? " note was" : " notes were") + " refused by the cloud (kept here)");
        if (result.unreadable > 0) parts.add(result.unreadable + (result.unreadable == 1 ? " note" : " notes") + " could not be read from the cloud (tried again next time)");
        if (result.deferred > 0) parts.add(result.deferred + (result.deferred == 1 ? " note" : " notes") + " left for the next sync while Notes has a note open");
        if (unmatched > 0) parts.add(unmatched + (unmatched == 1 ? " changed note was" : " changed notes were")
            + " not found again after Xiaomi changed the account's note format (kept here, not sent)");
        if (e2ee) parts.add("end-to-end encrypted account: nothing was uploaded");
        if (parts.isEmpty()) parts.add("Everything is up to date");
        sb.append(' ').append(join(parts)).append('.');
        return sb.toString();
    }

    // ---- when Notes opens

    /** Called by Notes' note list when it comes to the front: syncs in the background if sync is on. */
    public static void onAppOpen(Activity activity) {
        try {
            OpenNotes.watch(activity);
        } catch (RuntimeException e) {
            Log.w(MiCloudApi.TAG, "cannot watch Notes' screens", e);
        }
        long now = System.currentTimeMillis();
        if (now - lastCheck < CHECK_INTERVAL || now - lastAppOpenRun < APP_OPEN_INTERVAL || CloudImporter.active() != null) return;
        lastCheck = now;
        Context app = activity.getApplicationContext();
        new Thread(() -> {
            try {
                State state = State.get(app);
                if (!state.flag("syncEnabled")) return;
                String cookie = state.get("session"), base = state.get("sessionBase");
                if (cookie == null || base == null) {
                    warnSignIn(app, state);
                    return;
                }
                lastAppOpenRun = System.currentTimeMillis();
                runQuietly(app, state, base, cookie, WebSettings.getDefaultUserAgent(app), CloudImportActivity.debugAllowed(base));
            } catch (Throwable t) {
                Log.w(MiCloudApi.TAG, "sync on open failed", t);
            }
        }, "micloud-sync").start();
    }

    private static void runQuietly(Context app, State state, String base, String cookie, String userAgent, boolean debug) {
        for (int moves = 0; moves <= 2; moves++) {
            MiCloudApi api;
            try {
                api = new MiCloudApi(base, cookie, userAgent, debug, true);
            } catch (IllegalArgumentException e) {
                return;
            }
            try (NotesStore store = new NotesStore(app)) {
                CloudSync job = new CloudSync(app, api, state, store, null);
                job.retryFiles = false;
                if (!CloudImporter.claim(job)) return;
                try {
                    job.sync();
                    // Go on as soon as the list is back in front.
                    if (job.result.deferred > 0) lastAppOpenRun = 0;
                    MiCloudApi.trace("sync on open @" + api.host + ": " + job.syncSummary());
                } finally {
                    CloudImporter.release(job);
                }
                state.set("session", api.cookie());
                state.set("sessionBase", api.base);
                return;
            } catch (MiCloudApi.RegionMoved e) {
                // The account lives on another regional host: carry on there if the WebView already has a session.
                String there = MiCloudApi.sessionCookies(e.target);
                MiCloudApi.trace("sync on open: region -> " + Uri.parse(e.target).getHost() + (MiCloudApi.hasSession(there) ? "" : ", no session there"));
                if (!MiCloudApi.hasSession(there)) {
                    state.set("session", null);
                    warnSignIn(app, state);
                    return;
                }
                base = e.target;
                cookie = there;
            } catch (MiCloudApi.SessionExpired e) {
                MiCloudApi.trace("sync on open: " + e.getMessage());
                state.set("session", null);
                warnSignIn(app, state);
                return;
            } catch (Throwable t) {
                Log.w(MiCloudApi.TAG, "sync on open failed", t);
                MiCloudApi.trace("sync on open failed: " + t.getMessage());
                state.set("lastSyncError", String.valueOf(t.getMessage()));
                return;
            }
        }
    }

    /** Once per app run: the sync needs the user to sign in again. */
    private static void warnSignIn(Context app, State state) {
        state.set("needsSignIn", "1");
        if (warnedSignIn) return;
        warnedSignIn = true;
        new Handler(Looper.getMainLooper()).post(() -> Toast.makeText(app,
            "Xiaomi Cloud sync: sign in again in Settings > Import from Xiaomi Cloud", Toast.LENGTH_LONG).show());
    }
}
