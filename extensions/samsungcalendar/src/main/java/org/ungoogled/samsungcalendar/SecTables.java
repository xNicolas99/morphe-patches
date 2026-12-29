package org.ungoogled.samsungcalendar;

import android.content.ContentUris;
import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.DatabaseUtils;
import android.database.MatrixCursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteException;
import android.net.Uri;
import android.text.TextUtils;
import android.util.Log;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The tables only Samsung's calendar provider has (tasks, settings, holidays, the recycle bin, ...), kept in a small
 * SQLite database of the app's own. A table or column is made the first time something names it, so they start out
 * empty and keep whatever Calendar writes to them.
 */
final class SecTables {
    private static final String TAG = "UA";
    private static final Pattern NO_TABLE = Pattern.compile("no such table: (?:main\\.)?([A-Za-z_][A-Za-z0-9_]*)");
    private static final Pattern NO_COLUMN = Pattern.compile("(?:no such column: |has no column named )([A-Za-z_][A-Za-z0-9_]*)");
    private static SQLiteDatabase db;

    private SecTables() {
    }

    private static synchronized SQLiteDatabase db() {
        if (db == null) {
            Context context = Calendars.context();
            SQLiteDatabase open = SQLiteDatabase.openOrCreateDatabase(context.getDatabasePath("ungoogled_seccalendar.db"), null);
            upgrade(open);
            db = open;
        }
        return db;
    }

    /** "TasksAccounts" for content://com.android.calendar/TasksAccounts[/id]. */
    static String table(Uri uri) {
        List<String> segments = uri.getPathSegments();
        return segments.isEmpty() ? "root" : segments.get(0).replaceAll("[^A-Za-z0-9_]", "_");
    }

    private static long id(Uri uri) {
        List<String> segments = uri.getPathSegments();
        if (segments.size() < 2) return -1;
        try {
            return Long.parseLong(segments.get(1));
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    private static String where(Uri uri, String selection) {
        long id = id(uri);
        if (id < 0) return selection;
        return TextUtils.isEmpty(selection) ? "_id=" + id : "_id=" + id + " AND (" + selection + ")";
    }

    /**
     * Makes what the error names, if it is a table or a plain column of this database; false when the error is
     * something else (a qualified column of another table, bad SQL).
     */
    private static boolean repair(SQLiteDatabase db, String table, SQLiteException e) {
        String message = String.valueOf(e.getMessage());
        Matcher m = NO_TABLE.matcher(message);
        if (m.find()) {
            db.execSQL("CREATE TABLE IF NOT EXISTS \"" + m.group(1) + "\" (_id INTEGER PRIMARY KEY AUTOINCREMENT)");
            return true;
        }
        m = NO_COLUMN.matcher(message);
        if (m.find() && !message.contains(m.group(1) + ".")) {
            try {
                db.execSQL("ALTER TABLE \"" + table + "\" ADD COLUMN \"" + m.group(1) + "\"");
                return true;
            } catch (SQLiteException again) {
                return false;
            }
        }
        return false;
    }

    private static void create(SQLiteDatabase db, String table) {
        db.execSQL("CREATE TABLE IF NOT EXISTS \"" + table + "\" (_id INTEGER PRIMARY KEY AUTOINCREMENT)");
    }

    static Cursor query(Uri uri, String[] projection, String selection, String[] args, String sort) {
        String table = table(uri);
        try {
            SQLiteDatabase db = db();
            create(db, table);
            for (int attempt = 0; attempt < 64; attempt++) {
                try {
                    return db.query("\"" + table + "\"", projection, where(uri, selection), args, null, null, sort);
                } catch (SQLiteException e) {
                    if (!repair(db, table, e)) throw e;
                }
            }
        } catch (RuntimeException e) {
            if (Log.isLoggable(TAG, Log.DEBUG)) Log.d(TAG, "Samsung calendar table query: " + e.getClass().getSimpleName());
        }
        return new MatrixCursor(projection == null ? new String[]{"_id"} : projection);
    }

    /** Whether nothing is kept here for a path's table. */
    static boolean isEmpty(Uri uri) {
        String table = table(uri);
        try {
            SQLiteDatabase db = db();
            try (Cursor there = db.rawQuery("SELECT 1 FROM sqlite_master WHERE type='table' AND name=? COLLATE NOCASE", new String[]{table})) {
                if (there.getCount() == 0) return true;
            }
            return !holds(db, table, "1");
        } catch (RuntimeException e) {
            return false;
        }
    }

    // A batch's writes here are kept or taken back together. The transaction is the calling thread's.

    static boolean begin() {
        try {
            db().beginTransaction();
            return true;
        } catch (RuntimeException e) {
            Log.w(TAG, "Samsung calendar tables not open: " + e.getClass().getSimpleName());
            return false;
        }
    }

    static void done() {
        db().setTransactionSuccessful();
    }

    static void end() {
        db().endTransaction();
    }

    private interface Write {
        long on(SQLiteDatabase db);
    }

    /** One write with the columns it needs made first, all of it or nothing; -1 when it failed. */
    private static long write(String what, Uri uri, ContentValues values, Write write) {
        String table = table(uri);
        try {
            SQLiteDatabase db = db();
            // Inside a batch's transaction a failed statement undoes itself; an inner transaction would undo the batch.
            boolean own = !db.inTransaction();
            if (own) db.beginTransaction();
            try {
                create(db, table);
                if (values != null) fit(db, table, values);
                for (int attempt = 0; attempt < 64; attempt++) {
                    try {
                        long out = write.on(db);
                        if (own) db.setTransactionSuccessful();
                        return out;
                    } catch (SQLiteException e) {
                        if (!repair(db, table, e)) throw e;
                    }
                }
            } finally {
                if (own) db.endTransaction();
            }
        } catch (RuntimeException e) {
            if (Log.isLoggable(TAG, Log.DEBUG)) Log.d(TAG, "Samsung calendar table " + what + ": " + e.getClass().getSimpleName());
        }
        return -1;
    }

    static Uri insert(Uri uri, ContentValues values) {
        String table = table(uri);
        long id = write("insert", uri, values,
                db -> db.insertOrThrow(quoted(table), "_id", values == null ? new ContentValues() : values));
        return id < 0 ? null : ContentUris.withAppendedId(Uri.withAppendedPath(Calendars.BASE, table), id);
    }

    static int update(Uri uri, ContentValues values, String selection, String[] args) {
        return (int) Math.max(0, write("update", uri, values,
                db -> db.update(quoted(table(uri)), values, where(uri, selection), args)));
    }

    static int delete(Uri uri, String selection, String[] args) {
        return (int) Math.max(0, write("delete", uri, null,
                db -> db.delete(quoted(table(uri)), where(uri, selection), args)));
    }

    // Column types. A condition's arguments are always text ("due < ?"), and SQLite compares them with a number as a
    // number only when the column is declared one: otherwise every number is less than any text, and none equal. A column
    // is therefore NUMERIC once numbers are written to it, and has no type (values kept exactly as written) while it
    // holds text a number column would change ("007", "+49 170", "1.0").

    private static final String NUMERIC = "NUMERIC";

    private static String quoted(String name) {
        return "\"" + name.replace("\"", "\"\"") + "\"";
    }

    /** The columns of a table and their declared types. */
    private static Map<String, String> types(SQLiteDatabase db, String table) {
        Map<String, String> out = new LinkedHashMap<>();
        try (Cursor c = db.rawQuery("PRAGMA table_info(" + quoted(table) + ")", null)) {
            while (c.moveToNext()) out.put(c.getString(1), c.isNull(2) ? "" : c.getString(2));
        }
        return out;
    }

    /** Adds the columns the values need, and gives the others the type they need for them. */
    private static void fit(SQLiteDatabase db, String table, ContentValues values) {
        Map<String, String> types = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        types.putAll(types(db, table));
        Map<String, String> changed = new HashMap<>();
        for (Map.Entry<String, Object> e : values.valueSet()) {
            String column = e.getKey();
            Object value = e.getValue();
            if ("_id".equalsIgnoreCase(column)) continue;
            boolean number = value instanceof Number || value instanceof Boolean;
            String type = types.get(column);
            if (type == null) {
                if (!column.matches("[A-Za-z_][A-Za-z0-9_]*")) continue;
                db.execSQL("ALTER TABLE " + quoted(table) + " ADD COLUMN " + quoted(column) + (number ? " " + NUMERIC : ""));
                types.put(column, number ? NUMERIC : "");
            } else if (number && type.isEmpty() && !holds(db, table, quoted(column) + " IS NOT NULL")) {
                changed.put(column.toLowerCase(Locale.ROOT), NUMERIC);
            } else if (value instanceof String && NUMERIC.equals(type) && !unchangedAsNumber((String) value)) {
                changed.put(column.toLowerCase(Locale.ROOT), "");
            }
        }
        if (!changed.isEmpty()) retype(db, table, changed);
    }

    /** Whether a text reads the same after a number column has kept it: a plain whole number. */
    static boolean unchangedAsNumber(String text) {
        return text.matches("0|-?[1-9][0-9]{0,17}") || !text.matches("(?s)[\\s+\\-.0-9].*");
    }

    private static boolean holds(SQLiteDatabase db, String table, String condition) {
        try (Cursor c = db.rawQuery("SELECT 1 FROM " + quoted(table) + " WHERE " + condition + " LIMIT 1", null)) {
            return c.getCount() > 0;
        }
    }

    /** Makes a table again with other column types (SQLite can't change them in place): same rows, ids and next id. */
    private static void retype(SQLiteDatabase db, String table, Map<String, String> changed) {
        String copy = table + "__retyped";
        StringBuilder made = new StringBuilder("_id INTEGER PRIMARY KEY AUTOINCREMENT");
        StringBuilder names = new StringBuilder("_id");
        for (Map.Entry<String, String> e : types(db, table).entrySet()) {
            if ("_id".equalsIgnoreCase(e.getKey())) continue;
            String type = changed.getOrDefault(e.getKey().toLowerCase(Locale.ROOT), e.getValue());
            made.append(", ").append(quoted(e.getKey())).append(type.isEmpty() ? "" : " " + type);
            names.append(", ").append(quoted(e.getKey()));
        }
        db.execSQL("SAVEPOINT retype");
        try {
            db.execSQL("DROP TABLE IF EXISTS " + quoted(copy));
            db.execSQL("CREATE TABLE " + quoted(copy) + " (" + made + ")");
            db.execSQL("INSERT INTO " + quoted(copy) + " (" + names + ") SELECT " + names + " FROM " + quoted(table));
            long rows = DatabaseUtils.queryNumEntries(db, quoted(table));
            if (rows != DatabaseUtils.queryNumEntries(db, quoted(copy))) throw new SQLiteException("rows missing");
            long next = 0;
            try (Cursor c = db.rawQuery("SELECT seq FROM sqlite_sequence WHERE name=?", new String[]{table})) {
                if (c.moveToFirst()) next = c.getLong(0);
            }
            db.execSQL("DROP TABLE " + quoted(table));
            db.execSQL("ALTER TABLE " + quoted(copy) + " RENAME TO " + quoted(table));
            db.execSQL("DELETE FROM sqlite_sequence WHERE name=?", new Object[]{table});
            if (next > 0) db.execSQL("INSERT INTO sqlite_sequence (name, seq) VALUES (?, ?)", new Object[]{table, next});
            db.execSQL("RELEASE retype");
        } catch (RuntimeException e) {
            db.execSQL("ROLLBACK TO retype");
            db.execSQL("RELEASE retype");
            throw e;
        }
    }

    /**
     * Once, for tables an earlier version made (none of their columns had a type): columns with numbers become number
     * columns, unless they also hold a text that would change. All tables or none.
     */
    private static void upgrade(SQLiteDatabase db) {
        if (db.getVersion() > 0) return;
        try {
            db.beginTransaction();
            try {
                List<String> tables = new ArrayList<>();
                try (Cursor c = db.rawQuery("SELECT name FROM sqlite_master WHERE type='table' AND name NOT LIKE 'sqlite_%'"
                        + " AND name<>'android_metadata'", null)) {
                    while (c.moveToNext()) tables.add(c.getString(0));
                }
                for (String table : tables) {
                    Map<String, String> changed = new HashMap<>();
                    for (Map.Entry<String, String> e : types(db, table).entrySet()) {
                        String c = quoted(e.getKey());
                        if (!e.getValue().isEmpty() || !holds(db, table, "typeof(" + c + ") IN ('integer','real')")) continue;
                        if (holds(db, table, "typeof(" + c + ")='blob' OR typeof(" + c + ")='text' AND CAST(CAST(" + c
                                + " AS INTEGER) AS TEXT)<>" + c)) continue;
                        changed.put(e.getKey().toLowerCase(Locale.ROOT), NUMERIC);
                    }
                    if (!changed.isEmpty()) retype(db, table, changed);
                }
                db.setVersion(1);
                db.setTransactionSuccessful();
            } finally {
                db.endTransaction();
            }
        } catch (RuntimeException e) {
            // The tables stay as they were; tried again when the app next starts.
            Log.w(TAG, "Samsung calendar tables keep their old types: " + e.getClass().getSimpleName());
        }
    }
}
