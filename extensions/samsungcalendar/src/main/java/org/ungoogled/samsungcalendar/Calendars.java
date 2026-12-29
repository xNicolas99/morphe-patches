package org.ungoogled.samsungcalendar;

import android.annotation.SuppressLint;
import android.content.ContentProvider;
import android.content.ContentProviderClient;
import android.content.ContentProviderOperation;
import android.content.ContentProviderResult;
import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.content.OperationApplicationException;
import android.content.pm.PackageManager;
import android.content.pm.ProviderInfo;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.database.sqlite.SQLiteException;
import android.net.Uri;
import android.os.Bundle;
import android.os.CancellationSignal;
import android.os.RemoteException;
import android.os.TransactionTooLargeException;
import android.provider.CalendarContract;
import android.util.Log;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TimeZone;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Calendar talks to "com.android.calendar" as if it were Samsung's calendar provider, which is Android's with more
 * columns (secExtra..., setLunar, contact_id, ...) and more tables (tasks, settings, the recycle bin, ...). Off One
 * UI the provider there is Android's own, which refuses both. The patch sends Calendar's ContentResolver calls here:
 * other providers are passed straight through; Android's tables get only the columns they have (the others read as
 * their default and are not stored); Samsung's own tables live in SecTables.
 */
public final class Calendars {
    private static final String TAG = "UA";
    static final String AUTHORITY = CalendarContract.AUTHORITY;
    static final Uri BASE = Uri.parse("content://" + AUTHORITY);

    /** First path segments Android's calendar provider answers (CalendarProvider2's URI matcher). */
    private static final Set<String> STOCK = new HashSet<>(Arrays.asList(
            "instances", "events", "event_entities", "calendars", "calendar_entities", "attendees", "reminders",
            "extendedproperties", "calendar_alerts", "syncstate", "properties", "time", "exception", "colors",
            "emma", "enterprise", "provider"));

    /** Paths to ask for a table's columns (all of them: no projection, no rows). */
    private static final Map<String, String> SCHEMA_PATH = new HashMap<>();

    static {
        for (String kind : new String[]{"events", "calendars", "attendees", "reminders", "extendedproperties",
                "calendar_alerts", "colors"}) {
            SCHEMA_PATH.put(kind, kind);
        }
        SCHEMA_PATH.put("event_entities", "events");
        SCHEMA_PATH.put("calendar_entities", "calendars");
        SCHEMA_PATH.put("instances", "instances/when/0/1");
    }

    /** Events' own columns that Calendars also has; every other Calendars column comes from the join. */
    private static final Set<String> SHARED_WITH_CALENDARS = new HashSet<>(Arrays.asList(
            "_id", "_sync_id", "dirty", "mutators", "deleted"));

    /** What a Samsung-only column reads as where it is missing; null for the rest. */
    private static final Map<String, Object> DEFAULTS = new HashMap<>();

    static {
        for (String zero : new String[]{"setlunar", "availabilitystatus", "restored", "contacteventtype", "sticker_type"}) {
            DEFAULTS.put(zero, 0);
        }
    }

    private static final Pattern INVALID_COLUMN = Pattern.compile("(?:Invalid column |no such column: |has no column named )\"?([A-Za-z_][A-Za-z0-9_.]*)");

    private static final String PROVIDER_ONLY = "Only the provider may write to ";

    private static final ConcurrentHashMap<String, Set<String>> SCHEMAS = new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<String, Set<String>> MISSING = new ConcurrentHashMap<>();
    private static volatile boolean localCalendarChecked;
    private static volatile ContentResolver lastResolver;

    private Calendars() {
    }

    static boolean debug() {
        return Log.isLoggable(TAG, Log.DEBUG);
    }

    @SuppressLint("PrivateApi")
    static Context context() {
        try {
            return (Context) Class.forName("android.app.ActivityThread").getMethod("currentApplication").invoke(null);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    private static ContentResolver resolver() {
        ContentResolver r = lastResolver;
        return r != null ? r : context().getContentResolver();
    }

    static Object defaultOf(String column) {
        int dot = column.lastIndexOf('.');
        return DEFAULTS.get((dot < 0 ? column : column.substring(dot + 1)).toLowerCase(Locale.ROOT));
    }

    private static boolean isCalendar(Uri uri) {
        return uri != null && AUTHORITY.equals(uri.getAuthority()) && "content".equals(uri.getScheme());
    }

    private static String kind(Uri uri) {
        List<String> segments = uri.getPathSegments();
        return segments.isEmpty() ? "" : segments.get(0);
    }

    private static Set<String> missing(String kind) {
        Set<String> set = MISSING.get(kind);
        if (set == null) {
            set = ConcurrentHashMap.newKeySet();
            Set<String> before = MISSING.putIfAbsent(kind, set);
            if (before != null) set = before;
        }
        return set;
    }

    /** Android's columns for a kind of path as a query lists them (lower case), or null where they cannot be listed. */
    private static Set<String> listing(ContentResolver r, String kind) {
        Set<String> known = SCHEMAS.get(kind);
        if (known != null) return known.isEmpty() ? null : known;
        known = new HashSet<>();
        String path = SCHEMA_PATH.get(kind);
        if (path != null) {
            try (Cursor c = r.query(Uri.withAppendedPath(BASE, path), null, "0", null, null)) {
                if (c != null) {
                    for (String name : c.getColumnNames()) known.add(name.toLowerCase(Locale.ROOT));
                }
            } catch (RuntimeException e) {
                // Not readable yet (a first start queries before Calendar has asked for the permission): list later.
                if (debug()) Log.d(TAG, "calendar columns of " + kind + ": " + e);
                return null;
            }
        }
        SCHEMAS.put(kind, known);
        return known.isEmpty() ? null : known;
    }

    /** First path segments of Samsung's own tables, to whether SecTables keeps them (else Samsung's provider does). */
    private static final ConcurrentHashMap<String, Boolean> OWN = new ConcurrentHashMap<>();

    /**
     * Whether the calendar provider answers this path. Android's tables always; Samsung's own only on One UI, whose
     * provider has them, and only when this app may write there and nothing is kept in SecTables for them yet: then the
     * tasks and settings are the phone's own. What an earlier version kept in SecTables stays there and stays in use.
     */
    private static boolean isStock(ContentResolver r, Uri uri) {
        if (STOCK.contains(kind(uri)) || uri.getPathSegments().isEmpty()) return true;
        String kind = kind(uri);
        Boolean own = OWN.get(kind);
        if (own == null) {
            Set<String> events = listing(r, "events");
            // Not readable yet: decided later.
            if (events == null) return false;
            own = !(events.contains("setlunar") || events.contains("secextra1")) || !SecTables.isEmpty(uri) || !answers(r, kind);
            Boolean before = OWN.putIfAbsent(kind, own);
            if (before != null) own = before;
        }
        return !own;
    }

    /** Whether the provider lets this app read (asked here, for no rows) and write a table of Samsung's. */
    private static boolean answers(ContentResolver r, String kind) {
        try {
            Context context = context();
            ProviderInfo provider = context.getPackageManager().resolveContentProvider(AUTHORITY, 0);
            if (provider == null) return false;
            if (provider.writePermission != null
                    && context.checkSelfPermission(provider.writePermission) != PackageManager.PERMISSION_GRANTED) return false;
            try (Cursor c = r.query(Uri.withAppendedPath(BASE, kind), null, "0", null, null)) {
                return c != null;
            }
        } catch (RuntimeException e) {
            return false;
        }
    }

    /**
     * Samsung's provider failed a write to one of its own tables. Null or 0 for the app, as SecTables answers; true when
     * it does not let this app write there at all: SecTables keeps the table from now on.
     */
    private static boolean kept(Uri uri, RuntimeException e) {
        if (!(e instanceof SecurityException) && !(e instanceof UnsupportedOperationException)) return false;
        OWN.put(kind(uri), true);
        return true;
    }

    /** The columns a row of a kind of path stores, or null where they cannot be listed. */
    private static Set<String> schema(ContentResolver r, String kind) {
        Set<String> listed = listing(r, kind);
        if (listed == null || !("events".equals(kind) || "event_entities".equals(kind))) return listed;
        Set<String> known = SCHEMAS.get("stored:" + kind);
        if (known != null) return known;
        // An event's listing also carries its calendar's columns, which the event row does not store.
        known = new HashSet<>(listed);
        Set<String> calendars = listing(r, "calendars");
        if (calendars != null) {
            for (String column : calendars) {
                if (!SHARED_WITH_CALENDARS.contains(column)) known.remove(column);
            }
        }
        known.remove("displaycolor");
        SCHEMAS.put("stored:" + kind, known);
        return known;
    }

    private static boolean plainColumn(String s) {
        return s.matches("[A-Za-z_][A-Za-z0-9_]*(\\.[A-Za-z_][A-Za-z0-9_]*)?");
    }

    private static String bare(String column) {
        int dot = column.lastIndexOf('.');
        return (dot < 0 ? column : column.substring(dot + 1)).toLowerCase(Locale.ROOT);
    }

    /** The projection without what Android's provider lacks. */
    private static String[] keep(ContentResolver r, String kind, String[] projection) {
        Set<String> listed = listing(r, kind);
        Set<String> gone = missing(kind);
        List<String> out = new ArrayList<>(projection.length);
        for (String column : projection) {
            if (column == null) continue;
            if (gone.contains(column.toLowerCase(Locale.ROOT))) continue;
            if (listed != null && plainColumn(column) && !listed.contains(bare(column))) {
                gone.add(bare(column));
                continue;
            }
            out.add(column);
        }
        return out.toArray(new String[0]);
    }

    /** SQL with every column Android's provider lacks replaced by its default value. */
    static String rewrite(String sql, Set<String> gone) {
        if (sql == null || gone.isEmpty()) return sql;
        StringBuilder out = new StringBuilder(sql.length());
        int i = 0, n = sql.length();
        while (i < n) {
            char ch = sql.charAt(i);
            if (ch == '\'') {
                int j = i + 1;
                while (j < n) {
                    if (sql.charAt(j) == '\'') {
                        if (j + 1 < n && sql.charAt(j + 1) == '\'') {
                            j += 2;
                            continue;
                        }
                        break;
                    }
                    j++;
                }
                out.append(sql, i, Math.min(n, j + 1));
                i = j + 1;
            } else if (Character.isLetter(ch) || ch == '_') {
                int j = i;
                while (j < n && (Character.isLetterOrDigit(sql.charAt(j)) || sql.charAt(j) == '_' || sql.charAt(j) == '.')) j++;
                String word = sql.substring(i, j);
                if (gone.contains(bare(word)) && (j >= n || sql.charAt(j) != '(')) {
                    Object d = defaultOf(word);
                    out.append(d == null ? "NULL" : d.toString());
                } else {
                    out.append(word);
                }
                i = j;
            } else {
                out.append(ch);
                i++;
            }
        }
        return out.toString();
    }

    /** Learns the column Android's provider just refused; false when the error is about something else. */
    private static boolean learn(String kind, RuntimeException e) {
        Matcher m = INVALID_COLUMN.matcher(String.valueOf(e.getMessage()));
        if (!m.find()) return false;
        String column = bare(m.group(1));
        if (!missing(kind).add(column)) return false;
        if (debug()) Log.d(TAG, "calendar column missing in " + kind + ": " + column);
        return true;
    }

    // Queries.

    public static Cursor query(ContentResolver r, Uri uri, String[] projection, String selection, String[] args, String sort) {
        return query(r, uri, projection, selection, args, sort, null);
    }

    public static Cursor query(ContentResolver r, Uri uri, String[] projection, String selection, String[] args, String sort,
                               CancellationSignal signal) {
        if (!isCalendar(uri)) return r.query(uri, projection, selection, args, sort, signal);
        lastResolver = r;
        if (!isStock(r, uri)) return SecTables.query(uri, projection, selection, args, sort);
        String kind = kind(uri);
        if (STOCK.contains(kind) || kind.isEmpty()) return ask(r, uri, projection, selection, args, sort, signal);
        try {
            return ask(r, uri, projection, selection, args, sort, signal);
        } catch (SecurityException | IllegalArgumentException | UnsupportedOperationException | SQLiteException e) {
            // One of Samsung's tables: an answer without rows, as SecTables gives.
            Log.w(TAG, "Samsung calendar table query refused: " + e.getClass().getSimpleName());
            return new MatrixCursor(projection == null ? new String[]{"_id"} : projection);
        }
    }

    private static Cursor ask(ContentResolver r, Uri uri, String[] projection, String selection, String[] args, String sort,
                              CancellationSignal signal) {
        String kind = kind(uri);
        if ("calendars".equals(kind)) ensureLocalCalendar(r);
        RuntimeException last = null;
        for (int attempt = 0; attempt < 64; attempt++) {
            Set<String> gone = missing(kind);
            String[] p = projection == null ? null : keep(r, kind, projection);
            try {
                Cursor c = r.query(uri, p, rewrite(selection, gone), args, rewrite(sort, gone), signal);
                if (c == null || projection == null || p.length == projection.length) return c;
                return new Columns(c, projection);
            } catch (IllegalArgumentException | SQLiteException e) {
                last = e;
                if (!learn(kind, e)) throw e;
            }
        }
        throw last;
    }

    public static Cursor query(ContentResolver r, Uri uri, String[] projection, Bundle queryArgs, CancellationSignal signal) {
        if (!isCalendar(uri) || queryArgs == null) return r.query(uri, projection, queryArgs, signal);
        String selection = queryArgs.getString(ContentResolver.QUERY_ARG_SQL_SELECTION);
        String[] args = queryArgs.getStringArray(ContentResolver.QUERY_ARG_SQL_SELECTION_ARGS);
        String sort = queryArgs.getString(ContentResolver.QUERY_ARG_SQL_SORT_ORDER);
        String limit = queryArgs.getString(ContentResolver.QUERY_ARG_SQL_LIMIT);
        if (limit == null && queryArgs.containsKey(ContentResolver.QUERY_ARG_LIMIT)) {
            limit = String.valueOf(queryArgs.getInt(ContentResolver.QUERY_ARG_LIMIT));
        }
        if (limit != null) sort = (sort == null ? "_id" : sort) + " LIMIT " + limit;
        return query(r, uri, projection, selection, args, sort, signal);
    }

    public static Cursor query(ContentProviderClient client, Uri uri, String[] projection, String selection, String[] args,
                               String sort) throws RemoteException {
        if (!isCalendar(uri)) return client.query(uri, projection, selection, args, sort);
        return query(resolver(), uri, projection, selection, args, sort, null);
    }

    public static Cursor query(ContentProviderClient client, Uri uri, String[] projection, String selection, String[] args,
                               String sort, CancellationSignal signal) throws RemoteException {
        if (!isCalendar(uri)) return client.query(uri, projection, selection, args, sort, signal);
        return query(resolver(), uri, projection, selection, args, sort, signal);
    }

    // Writes.

    /** The values without the columns Android's table lacks. */
    private static ContentValues strip(ContentResolver r, String kind, ContentValues values) {
        if (values == null) return null;
        Set<String> known = schema(r, kind);
        Set<String> gone = missing(kind);
        ContentValues out = null;
        for (String key : values.keySet()) {
            String k = key.toLowerCase(Locale.ROOT);
            if (gone.contains(k) || (known != null && !known.contains(k))) {
                if (out == null) out = new ContentValues(values);
                out.remove(key);
            }
        }
        if (out != null && debug()) Log.d(TAG, "calendar " + kind + " write without " + new ArrayList<>(values.keySet()) + " -> " + new ArrayList<>(out.keySet()));
        return out != null ? out : values;
    }

    /** Drops a value Android's provider refuses to take ("Only the provider may write to ..."). */
    private static boolean refuse(ContentValues values, RuntimeException e) {
        String message = String.valueOf(e.getMessage());
        int at = message.indexOf(PROVIDER_ONLY);
        if (at < 0 || values == null) return false;
        String key = message.substring(at + PROVIDER_ONLY.length()).trim();
        if (!values.containsKey(key)) return false;
        values.remove(key);
        return true;
    }

    public static Uri insert(ContentResolver r, Uri uri, ContentValues values) {
        if (!isCalendar(uri)) return r.insert(uri, values);
        lastResolver = r;
        if (!isStock(r, uri)) return keep(r, uri, values);
        if (STOCK.contains(kind(uri)) || kind(uri).isEmpty()) return send(r, uri, values);
        try {
            return send(r, uri, values);
        } catch (SecurityException | IllegalArgumentException | UnsupportedOperationException | SQLiteException e) {
            Log.w(TAG, "Samsung calendar table insert refused: " + e.getClass().getSimpleName());
            return kept(uri, e) ? keep(r, uri, values) : null;
        }
    }

    private static Uri keep(ContentResolver r, Uri uri, ContentValues values) {
        Uri out = SecTables.insert(uri, values);
        notify(r, uri);
        return out;
    }

    private static Uri send(ContentResolver r, Uri uri, ContentValues values) {
        String kind = kind(uri);
        ContentValues v = new ContentValues(strip(r, kind, values));
        for (int attempt = 0; attempt < 64; attempt++) {
            try {
                return r.insert(uri, v);
            } catch (IllegalArgumentException | SQLiteException e) {
                if (refuse(v, e)) continue;
                if (!learn(kind, e)) throw e;
                v = new ContentValues(strip(r, kind, v));
            }
        }
        return null;
    }

    public static int update(ContentResolver r, Uri uri, ContentValues values, String selection, String[] args) {
        if (!isCalendar(uri)) return r.update(uri, values, selection, args);
        lastResolver = r;
        if (!isStock(r, uri)) {
            int n = SecTables.update(uri, values, selection, args);
            if (n > 0) notify(r, uri);
            return n;
        }
        if (STOCK.contains(kind(uri)) || kind(uri).isEmpty()) return change(r, uri, values, selection, args);
        try {
            return change(r, uri, values, selection, args);
        } catch (SecurityException | IllegalArgumentException | UnsupportedOperationException | SQLiteException e) {
            Log.w(TAG, "Samsung calendar table update refused: " + e.getClass().getSimpleName());
            return kept(uri, e) ? SecTables.update(uri, values, selection, args) : 0;
        }
    }

    private static int change(ContentResolver r, Uri uri, ContentValues values, String selection, String[] args) {
        String kind = kind(uri);
        ContentValues v = new ContentValues(strip(r, kind, values));
        for (int attempt = 0; attempt < 64; attempt++) {
            if (v.size() == 0) return 0;
            try {
                return r.update(uri, v, rewrite(selection, missing(kind)), args);
            } catch (IllegalArgumentException | SQLiteException e) {
                if (refuse(v, e)) continue;
                if (!learn(kind, e)) throw e;
                v = new ContentValues(strip(r, kind, v));
            }
        }
        return 0;
    }

    public static int delete(ContentResolver r, Uri uri, String selection, String[] args) {
        if (!isCalendar(uri)) return r.delete(uri, selection, args);
        lastResolver = r;
        if (!isStock(r, uri)) {
            int n = SecTables.delete(uri, selection, args);
            if (n > 0) notify(r, uri);
            return n;
        }
        if (STOCK.contains(kind(uri)) || kind(uri).isEmpty()) return remove(r, uri, selection, args);
        try {
            return remove(r, uri, selection, args);
        } catch (SecurityException | IllegalArgumentException | UnsupportedOperationException | SQLiteException e) {
            Log.w(TAG, "Samsung calendar table delete refused: " + e.getClass().getSimpleName());
            kept(uri, e);
            return 0;
        }
    }

    private static int remove(ContentResolver r, Uri uri, String selection, String[] args) {
        String kind = kind(uri);
        for (int attempt = 0; attempt < 64; attempt++) {
            try {
                return r.delete(uri, rewrite(selection, missing(kind)), args);
            } catch (IllegalArgumentException | SQLiteException e) {
                if (!learn(kind, e)) throw e;
            }
        }
        return 0;
    }

    public static int bulkInsert(ContentResolver r, Uri uri, ContentValues[] values) {
        if (!isCalendar(uri)) return r.bulkInsert(uri, values);
        int n = 0;
        for (ContentValues v : values) {
            if (insert(r, uri, v) != null) n++;
        }
        return n;
    }

    private static void notify(ContentResolver r, Uri uri) {
        try {
            r.notifyChange(uri, null);
        } catch (RuntimeException e) {
            // Only observers miss it.
        }
    }

    /**
     * Applies a batch as a whole: what goes to the calendar provider is fitted to its columns and sent as one batch, so
     * an event whose reminder or guest is refused leaves no half event behind. Samsung's own tables are written after it,
     * in one transaction, taken back with it.
     */
    public static ContentProviderResult[] applyBatch(ContentResolver r, String authority, ArrayList<ContentProviderOperation> operations)
            throws RemoteException, OperationApplicationException {
        if (!AUTHORITY.equals(authority) || operations.isEmpty()) return r.applyBatch(authority, operations);
        lastResolver = r;
        boolean[] own = new boolean[operations.size()];
        int kept = 0;
        for (int i = 0; i < own.length; i++) {
            own[i] = !isStock(r, operations.get(i).getUri());
            if (own[i]) kept++;
        }
        boolean transaction = kept > 0 && SecTables.begin();
        try {
            ContentProviderResult[] results = kept == own.length ? null : batch(r, operations, own);
            if (results == null) results = oneByOne(r, operations);
            if (transaction) SecTables.done();
            return results;
        } finally {
            if (transaction) SecTables.end();
        }
    }

    /**
     * The provider's part as one batch, then the operations on Samsung's own tables. A column the provider lacks after
     * all is learnt from the refusal, which undid everything, and the batch sent again. Null, with nothing written, when
     * it can't be sent as one.
     */
    private static ContentProviderResult[] batch(ContentResolver r, ArrayList<ContentProviderOperation> operations, boolean[] own)
            throws RemoteException, OperationApplicationException {
        BatchOperation[] read = new BatchOperation[own.length];
        boolean yields = false;
        int run = 0;
        for (int i = 0; i < own.length; i++) {
            ContentProviderOperation op = operations.get(i);
            if (!isCalendar(op.getUri())) return null;
            // The provider refuses more than 500 operations in one go.
            if (i > 0 && op.isYieldAllowed()) run = 0;
            if (++run > 500) return null;
            yields |= op.isYieldAllowed();
            if (own[i]) continue;
            read[i] = BatchOperation.read(op, i);
            if (read[i] == null) return null;
            // Would need the id of a row not written yet.
            for (int earlier : read[i].refersTo()) if (own[earlier]) return null;
        }
        // Where the batch allows a pause, what came before it can already be kept when a later operation is refused: it
        // can't be sent twice, so its conditions are asked beforehand.
        if (yields && !conditionsKnown(r, read)) return null;
        Map<BatchOperation, Set<String>> refused = new HashMap<>();
        for (int attempt = 0; attempt < 64; attempt++) {
            ArrayList<ContentProviderOperation> fitted = new ArrayList<>();
            for (int i = 0; i < own.length; i++) {
                ContentProviderOperation f = own[i] ? BatchOperation.nothing(EVENTS, operations.get(i).isYieldAllowed())
                        : fitted(r, read[i], refused.get(read[i]));
                if (f == null) return null;
                fitted.add(f);
            }
            ContentProviderResult[] results;
            try {
                results = r.applyBatch(AUTHORITY, fitted);
            } catch (IllegalArgumentException | SQLiteException | UnsupportedOperationException e) {
                boolean learnt = refused(read, e, refused) || learnt(r, read, e);
                if (yields) throw e;
                if (learnt) continue;
                Log.w(TAG, "calendar batch refused: " + e.getClass().getSimpleName());
                return null;
            } catch (OperationApplicationException e) {
                if (!yields && String.valueOf(e.getMessage()).contains("Too many content provider operations")) return null;
                throw e;
            } catch (TransactionTooLargeException e) {
                // More than one call may carry; nothing arrived.
                return null;
            }
            Through through = new Through(r);
            try {
                for (int i = 0; i < own.length; i++) {
                    if (own[i]) results[i] = operations.get(i).apply(through, results, i);
                }
            } catch (OperationApplicationException | RuntimeException e) {
                ArrayList<Uri> made = new ArrayList<>();
                for (int i = 0; i < own.length; i++) if (!own[i] && operations.get(i).isInsert()) made.add(row(results[i].uri));
                takeBack(r, made);
                throw e;
            }
            return results;
        }
        return null;
    }

    private static final Uri EVENTS = Uri.withAppendedPath(BASE, "events");

    /** One operation of a batch as the single calls above would send it, or null when that can't be said. */
    private static ContentProviderOperation fitted(ContentResolver r, BatchOperation op, Set<String> refused) {
        Uri uri = op.source.getUri();
        String kind = kind(uri);
        String selection = rewrite(op.selection, missing(kind));
        ContentValues kept = strip(r, kind, op.values);
        if (refused != null && kept != null) {
            kept = new ContentValues(kept);
            for (String key : refused) kept.remove(key);
        }
        boolean values = op.values == null || kept.size() == op.values.size();
        if (values && Objects.equals(selection, op.selection)) return op.source;
        // A check of rows whose columns the provider lacks can't be answered.
        if (op.source.isAssertQuery()) return null;
        if (op.source.isUpdate() && kept != null && kept.size() == 0) return op.unwritten(uri, selection, EVENTS);
        return op.with(uri, kept, selection);
    }

    /**
     * Notes a value the provider says only it may write, for the events of a batch that hold it (a calendar or a sync
     * state may name an account, an event may not); for others when no event does. False when none does.
     */
    private static boolean refused(BatchOperation[] read, RuntimeException e, Map<BatchOperation, Set<String>> refused) {
        String message = String.valueOf(e.getMessage());
        int at = message.indexOf(PROVIDER_ONLY);
        if (at < 0) return false;
        String key = message.substring(at + PROVIDER_ONLY.length()).trim();
        for (boolean events : new boolean[]{true, false}) {
            boolean any = false;
            for (BatchOperation op : read) {
                if (op == null || op.values == null || !op.values.containsKey(key)) continue;
                String kind = kind(op.source.getUri());
                boolean event = "events".equals(kind) || "event_entities".equals(kind) || "exception".equals(kind);
                if (event != events || "calendars".equals(kind) || "syncstate".equals(kind)) continue;
                any |= refused.computeIfAbsent(op, o -> new HashSet<>()).add(key);
            }
            if (any) return true;
        }
        return false;
    }

    /** Notes a column the provider named as unknown for the operations of a batch that use it; false when none does. */
    private static boolean learnt(ContentResolver r, BatchOperation[] read, RuntimeException e) {
        Matcher m = INVALID_COLUMN.matcher(String.valueOf(e.getMessage()));
        if (!m.find()) return false;
        String column = bare(m.group(1));
        Set<String> alone = Collections.singleton(column);
        boolean any = false;
        for (BatchOperation op : read) {
            if (op == null) continue;
            boolean used = !Objects.equals(op.selection, rewrite(op.selection, alone));
            if (op.values != null) for (String key : op.values.keySet()) used |= column.equalsIgnoreCase(key);
            if (!used) continue;
            String kind = kind(op.source.getUri());
            Set<String> stored = schema(r, kind);
            // Its own column: another operation's table lacks it.
            if (stored != null && stored.contains(column)) continue;
            any |= missing(kind).add(column);
        }
        return any;
    }

    /** Whether the provider can answer the conditions of a batch: learns the columns it lacks, without a row read or written. */
    private static boolean conditionsKnown(ContentResolver r, BatchOperation[] read) {
        Set<String> asked = new HashSet<>();
        for (BatchOperation op : read) {
            if (op == null || op.selection == null || op.source.isInsert() || op.source.isAssertQuery()) continue;
            String kind = kind(op.source.getUri());
            // Ids don't matter for which columns there are.
            if (!asked.add(kind + " " + op.selection)) continue;
            for (int attempt = 0; ; attempt++) {
                if (attempt == 64) return false;
                // "0 AND ..." would do away with the condition before its columns are looked up.
                try (Cursor c = r.query(Uri.withAppendedPath(BASE, kind), null,
                        "(1=0) AND (" + rewrite(op.selection, missing(kind)) + ")", op.args, null)) {
                    if (c != null) c.getCount();
                    break;
                } catch (IllegalArgumentException | SQLiteException | UnsupportedOperationException e) {
                    if (!learn(kind, e)) return false;
                }
            }
        }
        return true;
    }

    /** One operation at a time through the calls above. When one fails, the rows this batch made are taken away again. */
    private static ContentProviderResult[] oneByOne(ContentResolver r, ArrayList<ContentProviderOperation> operations)
            throws OperationApplicationException {
        Through through = new Through(r);
        ContentProviderResult[] results = new ContentProviderResult[operations.size()];
        ArrayList<Uri> made = new ArrayList<>();
        try {
            for (int i = 0; i < results.length; i++) {
                ContentProviderOperation op = operations.get(i);
                results[i] = op.apply(through, results, i);
                if (op.isInsert()) made.add(row(results[i].uri));
            }
        } catch (OperationApplicationException | RuntimeException e) {
            takeBack(r, made);
            throw e;
        }
        return results;
    }

    private static void takeBack(ContentResolver r, ArrayList<Uri> made) {
        for (int i = made.size() - 1; i >= 0; i--) {
            if (made.get(i) == null) continue;
            try {
                r.delete(made.get(i), null, null);
            } catch (RuntimeException e) {
                Log.w(TAG, "a row of a failed batch stays: " + e.getClass().getSimpleName());
            }
        }
    }

    /**
     * The one row of Android's tables an insert made, or null when its answer does not name one (an exception to a
     * repeating event can also have changed or shortened that event: its row is left).
     */
    private static Uri row(Uri made) {
        if (made == null || !AUTHORITY.equals(made.getAuthority())) return null;
        List<String> path = made.getPathSegments();
        if (path.size() != 2 || !path.get(1).matches("[0-9]{1,18}")) return null;
        switch (path.get(0)) {
            case "events":
            case "calendars":
            case "attendees":
            case "reminders":
            case "extendedproperties":
                return Uri.parse(BASE + "/" + path.get(0) + "/" + path.get(1));
        }
        return null;
    }

    public static Bundle call(ContentResolver r, Uri uri, String method, String arg, Bundle extras) {
        if (!isCalendar(uri)) return r.call(uri, method, arg, extras);
        try {
            return r.call(uri, method, arg, extras);
        } catch (RuntimeException e) {
            if (debug()) Log.d(TAG, "calendar call " + method + ": " + e);
            return null;
        }
    }

    public static Bundle call(ContentResolver r, String authority, String method, String arg, Bundle extras) {
        if (!AUTHORITY.equals(authority)) return r.call(authority, method, arg, extras);
        try {
            return r.call(authority, method, arg, extras);
        } catch (RuntimeException e) {
            if (debug()) Log.d(TAG, "calendar call " + method + ": " + e);
            return null;
        }
    }

    /** A provider object (never registered) for ContentProviderOperation.apply to call. */
    private static final class Through extends ContentProvider {
        private final ContentResolver r;

        Through(ContentResolver r) {
            this.r = r;
        }

        @Override
        public boolean onCreate() {
            return true;
        }

        @Override
        public Cursor query(Uri uri, String[] projection, String selection, String[] args, String sort) {
            return Calendars.query(r, uri, projection, selection, args, sort);
        }

        @Override
        public String getType(Uri uri) {
            return r.getType(uri);
        }

        @Override
        public Uri insert(Uri uri, ContentValues values) {
            return Calendars.insert(r, uri, values);
        }

        @Override
        public int delete(Uri uri, String selection, String[] args) {
            return Calendars.delete(r, uri, selection, args);
        }

        @Override
        public int update(Uri uri, ContentValues values, String selection, String[] args) {
            return Calendars.update(r, uri, values, selection, args);
        }
    }

    // Samsung's provider starts with a local "My calendar"; Android's starts with none.

    private static void ensureLocalCalendar(ContentResolver r) {
        if (localCalendarChecked) return;
        synchronized (Calendars.class) {
            if (localCalendarChecked) return;
            String name = "My calendar";
            try (Cursor c = r.query(CalendarContract.Calendars.CONTENT_URI, new String[]{"_id"},
                    "account_type=? AND account_name=?", new String[]{CalendarContract.ACCOUNT_TYPE_LOCAL, name}, null)) {
                if (c == null) return;
                if (c.getCount() > 0) {
                    localCalendarChecked = true;
                    return;
                }
            } catch (RuntimeException e) {
                // Not readable yet: a first start queries before Calendar has asked for the permission. The next
                // calendars query tries again (it used to give up, and a fresh install had no calendar to save to).
                return;
            }
            localCalendarChecked = true;
            ContentValues v = new ContentValues();
            v.put(CalendarContract.Calendars.ACCOUNT_NAME, name);
            v.put(CalendarContract.Calendars.ACCOUNT_TYPE, CalendarContract.ACCOUNT_TYPE_LOCAL);
            v.put(CalendarContract.Calendars.NAME, name);
            v.put(CalendarContract.Calendars.CALENDAR_DISPLAY_NAME, name);
            v.put(CalendarContract.Calendars.CALENDAR_COLOR, 0xFF4E87E8);
            v.put(CalendarContract.Calendars.CALENDAR_ACCESS_LEVEL, CalendarContract.Calendars.CAL_ACCESS_OWNER);
            v.put(CalendarContract.Calendars.OWNER_ACCOUNT, name);
            v.put(CalendarContract.Calendars.VISIBLE, 1);
            v.put(CalendarContract.Calendars.SYNC_EVENTS, 1);
            v.put(CalendarContract.Calendars.CALENDAR_TIME_ZONE, TimeZone.getDefault().getID());
            v.put(CalendarContract.Calendars.ALLOWED_REMINDERS, "0,1,2");
            v.put(CalendarContract.Calendars.ALLOWED_AVAILABILITY, "0,1,2");
            v.put(CalendarContract.Calendars.ALLOWED_ATTENDEE_TYPES, "0,1,2");
            Uri uri = CalendarContract.Calendars.CONTENT_URI.buildUpon()
                    .appendQueryParameter(CalendarContract.CALLER_IS_SYNCADAPTER, "true")
                    .appendQueryParameter(CalendarContract.Calendars.ACCOUNT_NAME, name)
                    .appendQueryParameter(CalendarContract.Calendars.ACCOUNT_TYPE, CalendarContract.ACCOUNT_TYPE_LOCAL)
                    .build();
            try {
                Uri made = r.insert(uri, v);
                if (debug()) Log.d(TAG, "local calendar made: " + made);
            } catch (RuntimeException e) {
                Log.w(TAG, "could not make the local calendar: " + e);
            }
        }
    }
}
