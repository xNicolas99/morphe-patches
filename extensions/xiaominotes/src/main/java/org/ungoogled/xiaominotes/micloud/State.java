package org.ungoogled.xiaominotes.micloud;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Our own record of what came from Xiaomi Cloud (a separate database, not Notes'): cloud note id -> local note id with
 * the cloud's tag and modify date and a hash of the local title + body as last written or synced, so a second import
 * only fetches new or changed notes and never overwrites a note edited on the phone. Also the cloud folder map and a
 * few settings.
 */
final class State extends SQLiteOpenHelper {
    static final class Note {
        String cloudId;
        long localId;
        String tag;
        long modify;
        String hash;
        String cloudFolder;
        /** The cloud entry as last seen, without its body: sync sends back the fields it does not change. */
        String entry;
    }

    /** A new or changed note sent to the cloud without a clear answer yet: it may or may not be there. Hashes only. */
    static final class Unconfirmed {
        long localId;
        /** Tells the note from another one that later gets the same local id. */
        String identity;
        /** The local title + body when it was sent, as in {@link Note#hash}. */
        String hash;
        /** Title + body as the cloud would give them back. */
        String sent;
    }

    // Records kept in meta, so an older build can still open this database.
    private static final String UNCONFIRMED = "upload:", REPLACED = "replaced:", UNREAD = "unread:", FILE = "file:";
    private static final String[] RECORDS = {UNCONFIRMED, REPLACED, UNREAD, FILE};

    private static State instance;

    /** One instance per process, so the screen and a sync never write through two connections. */
    static synchronized State get(Context context) {
        if (instance == null) instance = new State(context.getApplicationContext());
        return instance;
    }

    private State(Context context) {
        super(context, "ungoogled_micloud.db", null, 1);
    }

    @Override
    public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE notes (cloud_id TEXT PRIMARY KEY, local_id INTEGER NOT NULL, tag TEXT, modify INTEGER, " +
            "hash TEXT, cloud_folder TEXT, entry TEXT)");
        db.execSQL("CREATE INDEX notes_local ON notes (local_id)");
        db.execSQL("CREATE TABLE folders (cloud_id TEXT PRIMARY KEY, local_id INTEGER NOT NULL, tag TEXT, name TEXT)");
        db.execSQL("CREATE TABLE meta (k TEXT PRIMARY KEY, v TEXT)");
    }

    @Override
    public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
    }

    // ---- notes

    Note note(String cloudId) {
        try (Cursor c = getReadableDatabase().rawQuery("SELECT * FROM notes WHERE cloud_id = ?", new String[] {cloudId})) {
            return c.moveToFirst() ? read(c) : null;
        }
    }

    Note noteByLocal(long localId) {
        try (Cursor c = getReadableDatabase().rawQuery("SELECT * FROM notes WHERE local_id = ?",
            new String[] {String.valueOf(localId)})) {
            return c.moveToFirst() ? read(c) : null;
        }
    }

    List<Note> notes() {
        List<Note> out = new ArrayList<>();
        try (Cursor c = getReadableDatabase().rawQuery("SELECT * FROM notes", null)) {
            while (c.moveToNext()) out.add(read(c));
        }
        return out;
    }

    private static Note read(Cursor c) {
        Note n = new Note();
        n.cloudId = c.getString(c.getColumnIndexOrThrow("cloud_id"));
        n.localId = c.getLong(c.getColumnIndexOrThrow("local_id"));
        n.tag = c.getString(c.getColumnIndexOrThrow("tag"));
        n.modify = c.getLong(c.getColumnIndexOrThrow("modify"));
        n.hash = c.getString(c.getColumnIndexOrThrow("hash"));
        n.cloudFolder = c.getString(c.getColumnIndexOrThrow("cloud_folder"));
        n.entry = c.getString(c.getColumnIndexOrThrow("entry"));
        return n;
    }

    void put(Note n) {
        ContentValues v = new ContentValues();
        v.put("cloud_id", n.cloudId);
        v.put("local_id", n.localId);
        v.put("tag", n.tag);
        v.put("modify", n.modify);
        v.put("hash", n.hash);
        v.put("cloud_folder", n.cloudFolder);
        v.put("entry", n.entry);
        SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        try {
            db.insertWithOnConflict("notes", null, v, SQLiteDatabase.CONFLICT_REPLACE);
            confirmed(n.localId);
            set(REPLACED + n.localId, null);
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
    }

    /** Changes single fields of a recorded note; the upload markers stay. */
    void change(String cloudId, String field, String value) {
        ContentValues v = new ContentValues();
        v.put(field, value);
        getWritableDatabase().update("notes", v, "cloud_id = ?", new String[] {cloudId});
    }

    void removeNote(String cloudId) {
        getWritableDatabase().delete("notes", "cloud_id = ?", new String[] {cloudId});
    }

    Set<Long> trackedIds() {
        Set<Long> ids = new HashSet<>();
        try (Cursor c = getReadableDatabase().rawQuery("SELECT local_id FROM notes", null)) {
            while (c.moveToNext()) ids.add(c.getLong(0));
        }
        return ids;
    }

    int noteCount() {
        try (Cursor c = getReadableDatabase().rawQuery("SELECT COUNT(*) FROM notes", null)) {
            return c.moveToFirst() ? c.getInt(0) : 0;
        }
    }

    /** Forgets what came from where (another account): notes already imported stay as they are. */
    void clearRecords() {
        SQLiteDatabase db = getWritableDatabase();
        db.delete("notes", null, null);
        db.delete("folders", null, null);
        for (String prefix : RECORDS) db.delete("meta", "k LIKE '" + prefix + "%'", null);
        set("syncTag", null);
        set("format", null);
    }

    // ---- uploads without a clear answer

    void unconfirmed(Unconfirmed u) {
        set(UNCONFIRMED + u.localId, u.identity + " " + u.hash + " " + u.sent);
    }

    void confirmed(long localId) {
        set(UNCONFIRMED + localId, null);
    }

    List<Unconfirmed> unconfirmed() {
        List<Unconfirmed> out = new ArrayList<>();
        try (Cursor c = getReadableDatabase().rawQuery("SELECT k, v FROM meta WHERE k LIKE '" + UNCONFIRMED + "%'", null)) {
            while (c.moveToNext()) {
                String[] v = c.getString(1).split(" ");
                if (v.length != 3) continue;
                Unconfirmed u = new Unconfirmed();
                u.localId = Long.parseLong(c.getString(0).substring(UNCONFIRMED.length()));
                u.identity = v[0];
                u.hash = v[1];
                u.sent = v[2];
                out.add(u);
            }
        }
        return out;
    }

    boolean isUnconfirmed(long localId) {
        return get(UNCONFIRMED + localId) != null;
    }

    // ---- local text the cloud's version took the place of (hash only), until the note is next recorded

    void replaced(long localId, String hash) {
        set(REPLACED + localId, hash);
    }

    String replaced(long localId) {
        return get(REPLACED + localId);
    }

    // ---- cloud notes that could not be read or written here yet: cloud id -> the tag they were listed with

    void unread(String cloudId, String tag) {
        set(UNREAD + cloudId, tag);
    }

    void read(String cloudId) {
        set(UNREAD + cloudId, null);
    }

    Map<String, String> unread() {
        Map<String, String> out = new LinkedHashMap<>();
        try (Cursor c = getReadableDatabase().rawQuery("SELECT k, v FROM meta WHERE k LIKE '" + UNREAD + "%'", null)) {
            while (c.moveToNext()) out.put(c.getString(0).substring(UNREAD.length()), c.getString(1));
        }
        return out;
    }

    // ---- attachments that could not be downloaded: when that was last tried

    long fileTried(String fileId) {
        String at = get(FILE + fileId);
        return at == null ? 0 : Long.parseLong(at);
    }

    void fileTried(String fileId, long at) {
        set(FILE + fileId, at == 0 ? null : String.valueOf(at));
    }

    // ---- the account moved to another note format

    /**
     * The cloud lists every note anew, possibly under new ids: what was recorded under the old ones is only used to
     * find those notes again (see CloudImporter.moved), never to change something in the cloud.
     */
    void changeFormat(String format) {
        SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        try {
            for (Note n : notes()) {
                ContentValues v = new ContentValues();
                v.put("entry", CloudImporter.with(n.entry, CloudImporter.OLD_FORMAT, true));
                db.update("notes", v, "cloud_id = ?", new String[] {n.cloudId});
            }
            db.delete("meta", "k LIKE '" + UNREAD + "%'", null);
            set("syncTag", null);
            set("format", format);
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
    }

    // ---- folders

    long folder(String cloudId) {
        try (Cursor c = getReadableDatabase().rawQuery("SELECT local_id FROM folders WHERE cloud_id = ?", new String[] {cloudId})) {
            return c.moveToFirst() ? c.getLong(0) : -1;
        }
    }

    String cloudFolder(long localId) {
        try (Cursor c = getReadableDatabase().rawQuery("SELECT cloud_id FROM folders WHERE local_id = ?",
            new String[] {String.valueOf(localId)})) {
            return c.moveToFirst() ? c.getString(0) : null;
        }
    }

    void putFolder(String cloudId, long localId, String tag, String name) {
        ContentValues v = new ContentValues();
        v.put("cloud_id", cloudId);
        v.put("local_id", localId);
        v.put("tag", tag);
        v.put("name", name);
        getWritableDatabase().insertWithOnConflict("folders", null, v, SQLiteDatabase.CONFLICT_REPLACE);
    }

    // ---- settings

    String get(String key) {
        try (Cursor c = getReadableDatabase().rawQuery("SELECT v FROM meta WHERE k = ?", new String[] {key})) {
            return c.moveToFirst() ? c.getString(0) : null;
        }
    }

    void set(String key, String value) {
        if (value == null) {
            getWritableDatabase().delete("meta", "k = ?", new String[] {key});
            return;
        }
        ContentValues v = new ContentValues();
        v.put("k", key);
        v.put("v", value);
        getWritableDatabase().insertWithOnConflict("meta", null, v, SQLiteDatabase.CONFLICT_REPLACE);
    }

    boolean flag(String key) {
        return "1".equals(get(key));
    }

    void flag(String key, boolean on) {
        set(key, on ? "1" : null);
    }

    /** Hash of what the user sees and edits: title and body. */
    static String hash(String title, String content) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-1");
            md.update((title == null ? "" : title).getBytes(StandardCharsets.UTF_8));
            md.update((byte) 0);
            md.update((content == null ? "" : content).getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            for (byte b : md.digest()) sb.append(String.format("%02x", b));
            return sb.toString();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
