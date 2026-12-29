package org.ungoogled.samsungphone;

import android.content.ContentProviderOperation;
import android.content.ContentProviderResult;
import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.OperationApplicationException;
import android.database.Cursor;
import android.database.sqlite.SQLiteException;
import android.net.Uri;
import android.os.CancellationSignal;
import android.os.RemoteException;
import android.os.TransactionTooLargeException;
import android.util.Log;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Samsung Phone reads and writes Android's contacts provider as if it were Samsung's, which has more columns
 * (sec_name_initial, sec_custom_vibration, sec_led, ...) and paths, and its call history from Samsung's own "logs"
 * provider, which only One UI has. Off One UI an unknown column fails the query or write ("Invalid column ...") and an
 * unknown path throws. The patch sends the app's ContentResolver calls here: other providers are passed straight
 * through; Samsung's call history goes to Android's call log (content://logs/call -> content://call_log/calls, without
 * the voicemail rows only the phone app may read); for these an unknown path answers nothing, a refused one (no
 * Call logs permission) answers nothing, and a column they lack is learnt from the error, left out of the call
 * (writes), read as its default (queries) or replaced by it (selections, sort orders: 0, a call's logtype 100), and
 * Samsung's UNICODE_NATURAL collation becomes Android's LOCALIZED.
 */
public final class ProviderCalls {
    private static final String TAG = "UA";
    static final Object DEFAULT = null;
    private static final Pattern NO_COLUMN = Pattern.compile("(?:no such column: |has no column named |Invalid column |Invalid token )([A-Za-z0-9_.]+)");

    /** Columns the provider lacks, per kind of URI (see {@link #shape}). */
    private static final ConcurrentHashMap<String, Set<String>> MISSING = new ConcurrentHashMap<>();

    private ProviderCalls() {
    }

    private static boolean telephony(Uri uri) {
        if (uri == null) return false;
        String a = uri.getAuthority();
        return "sms".equals(a) || "mms".equals(a) || "mms-sms".equals(a) || "com.android.contacts".equals(a)
                || "call_log".equals(a) || "logs".equals(a) || "com.android.blockednumber".equals(a);
    }

    /**
     * What a column only Samsung's providers have reads as, and stands for in a selection: an entry of Android's call
     * log is a voice call (logtype 100) that is not deleted, rejected or reported as spam.
     */
    static Object defaultFor(String column) {
        if (column == null) return DEFAULT;
        String bare = column.contains(".") ? column.substring(column.lastIndexOf('.') + 1) : column;
        switch (bare.toLowerCase(java.util.Locale.ROOT)) {
            case "logtype":
                return 100;
            case "deleted":
            case "reject_flag":
            case "spam_report":
                return 0;
        }
        return DEFAULT;
    }

    /**
     * What stands for a lacking column in a selection: its default, else 0 for the contacts and telephony providers,
     * NULL for the call log (what Samsung's own call history holds in these columns for an ordinary call, so
     * "service_type IS NULL" still picks ordinary calls).
     */
    private static String substitute(String column, boolean callLog) {
        Object d = defaultFor(column);
        if (d != null) return String.valueOf(d);
        return callLog ? "NULL" : "0";
    }

    /**
     * Samsung's call history (content://logs/call, its search and its single entries) as Android's call log; its other
     * logs (memos, durations, roaming) have no Android counterpart and stay unknown. Android's call log without the
     * voicemail rows: those only the phone app may read (SecurityException).
     */
    static Uri map(Uri uri) {
        if (uri == null) return null;
        String a = uri.getAuthority();
        if (!"logs".equals(a) && !"call_log".equals(a)) return uri;
        Uri.Builder b = uri.buildUpon().clearQuery();
        for (String name : uri.getQueryParameterNames()) {
            if ("allow_voicemails".equals(name)) continue;
            for (String v : uri.getQueryParameters(name)) b.appendQueryParameter(name, v);
        }
        if ("logs".equals(a)) {
            List<String> path = uri.getPathSegments();
            if (path.isEmpty() || !"call".equals(path.get(0))) return uri;
            b.authority("call_log").path("calls");
            if (path.size() >= 3 && "search".equals(path.get(1))) {
                b.appendPath("filter");
                for (String seg : path.subList(2, path.size())) b.appendPath(seg);
            } else if (path.size() >= 2 && !"search_log".equals(path.get(1)) && !"search".equals(path.get(1))) {
                for (String seg : path.subList(1, path.size())) b.appendPath(seg);
            } else if (path.size() >= 2) {
                return uri;
            }
        }
        return b.build();
    }

    /** Path segments followed by free text (a search, a name, a number, a lookup key). */
    private static final Set<String> BEFORE_TEXT = new java.util.HashSet<>(java.util.Arrays.asList("filter", "filter_enterprise",
            "lookup", "lookup_enterprise", "title", "group", "search", "byphone", "phone_lookup", "phone_lookup_enterprise",
            "as_vcard", "as_multi_vcard", "contacts_filter", "account_filter"));

    /**
     * A URI's kind: its path with ids and texts left out. The paths of one table differ in their columns (contacts/#/data
     * has the data's, contacts the contact's), so what one lacks says nothing about the others.
     */
    static String shape(Uri uri) {
        StringBuilder key = new StringBuilder(String.valueOf(uri.getAuthority()));
        String before = "";
        for (String segment : uri.getPathSegments()) {
            boolean text = BEFORE_TEXT.contains(before) || !segment.matches("[a-z][a-z0-9_-]*");
            key.append('/').append(text ? "#" : segment);
            before = segment;
        }
        return key.toString();
    }

    private static Set<String> missing(Uri uri) {
        return MISSING.computeIfAbsent(shape(uri), k -> ConcurrentHashMap.newKeySet());
    }

    private static final Set<String> KEYWORDS = new java.util.HashSet<>(java.util.Arrays.asList(
            "select", "from", "where", "and", "or", "not", "null", "in", "is", "like", "glob", "between", "exists",
            "case", "when", "then", "else", "end", "limit", "offset", "order", "by", "group", "having", "asc", "desc",
            "collate", "distinct", "as", "on", "join", "union", "escape"));

    /** The column an error names as unknown, or null (an SQL keyword the provider refuses is not a column). */
    private static String unknownColumn(RuntimeException e) {
        if (e.getMessage() == null) return null;
        Matcher m = NO_COLUMN.matcher(e.getMessage());
        if (!m.find()) return null;
        String c = m.group(1);
        int dot = c.lastIndexOf('.');
        c = dot < 0 ? c : c.substring(dot + 1);
        return KEYWORDS.contains(c.toLowerCase(java.util.Locale.ROOT)) ? null : c;
    }

    private static final Pattern SORT_LIMIT = Pattern.compile(
            "(?i)^(.*?)\\s+LIMIT\\s+(\\d+)(?:\\s*,\\s*(\\d+)|\\s+OFFSET\\s+(\\d+))?\\s*$");

    /** Replaces whole-word uses of the lacking columns in a selection or sort order with 0. */
    private static String rewrite(String sql, Set<String> missing) {
        return rewrite(sql, missing, false);
    }

    private static String rewrite(String sql, Set<String> missing, boolean callLog) {
        if (sql == null) return null;
        // Samsung's SQLite collation for natural name order; Android's providers have LOCALIZED.
        String out = sql.replace("UNICODE_NATURAL", "LOCALIZED");
        for (String c : missing) {
            out = out.replaceAll("(?<![A-Za-z0-9_'\"])(?:[A-Za-z0-9_]+\\.)?" + Pattern.quote(c) + "(?![A-Za-z0-9_'\"])", substitute(c, callLog));
        }
        return out;
    }

    private static String[] keep(String[] projection, Set<String> missing) {
        if (projection == null || missing.isEmpty()) return projection;
        List<String> kept = new ArrayList<>();
        for (String p : projection) {
            String bare = p.contains(".") ? p.substring(p.lastIndexOf('.') + 1) : p;
            if (!missing.contains(bare)) kept.add(p);
        }
        return kept.toArray(new String[0]);
    }

    private static ContentValues keep(ContentValues values, Set<String> missing) {
        if (values == null || missing.isEmpty()) return values;
        ContentValues out = new ContentValues(values);
        for (String c : missing) out.remove(c);
        return out;
    }

    private static Cursor shape(Cursor c, String[] projection) {
        if (c == null || projection == null) return c;
        for (String p : projection) {
            if (c.getColumnIndex(p) < 0) return new Columns(c, projection);
        }
        return c;
    }

    /** Each stock table's columns, asked once (no projection, no rows): SmsProvider swallows a failed write. */
    private static final ConcurrentHashMap<String, Set<String>> STOCK = new ConcurrentHashMap<>();

    /** The stock table a write goes to and the URI that lists its columns, or null. */
    private static String[] table(Uri uri) {
        String a = uri.getAuthority();
        List<String> path = uri.getPathSegments();
        if ("sms".equals(a)) return new String[]{"sms", "content://sms"};
        if ("call_log".equals(a)) return new String[]{"call_log", "content://call_log/calls"};
        if ("com.android.contacts".equals(a) && !path.isEmpty()) {
            String first = path.get(0);
            if (path.size() >= 3 && "raw_contacts".equals(first) && "data".equals(path.get(2))) first = "data";
            switch (first) {
                case "raw_contacts":
                case "data":
                case "groups":
                case "settings":
                    return new String[]{"contacts/" + first, "content://com.android.contacts/" + first};
            }
            return null;
        }
        if ("mms".equals(a)) {
            if (path.contains("part") || (!path.isEmpty() && "part".equals(path.get(0)))) return new String[]{"part", "content://mms/part"};
            if (path.contains("addr")) return null;
            return new String[]{"pdu", "content://mms"};
        }
        return null;
    }

    private static ContentValues fit(ContentResolver r, Uri uri, ContentValues values) {
        if (values == null) return null;
        String[] t = table(uri);
        if (t == null) return values;
        Set<String> columns = STOCK.get(t[0]);
        if (columns == null) {
            try (Cursor c = r.query(Uri.parse(t[1]), null, "0", null, null)) {
                if (c == null) return values;
                columns = new java.util.HashSet<>(java.util.Arrays.asList(c.getColumnNames()));
                STOCK.put(t[0], columns);
            } catch (RuntimeException e) {
                return values;
            }
        }
        ContentValues out = new ContentValues(values);
        for (String key : values.keySet()) {
            if (columns.contains(key)) continue;
            out.remove(key);
            if (Log.isLoggable(TAG, Log.DEBUG)) Log.d(TAG, "provider has no " + t[0] + "." + key);
        }
        return out;
    }

    private static boolean callLog(Uri uri) {
        return uri != null && "call_log".equals(uri.getAuthority());
    }

    /** Android's call log columns, asked once: a projection of Samsung's call history has dozens it lacks. */
    private static void prune(ContentResolver r, Uri uri, String[] projection, Set<String> missing) {
        if (projection == null || !callLog(uri)) return;
        Set<String> columns = STOCK.get("call_log");
        if (columns == null) {
            try (Cursor c = r.query(android.provider.CallLog.Calls.CONTENT_URI, null, "0", null, null)) {
                if (c == null) return;
                columns = new java.util.HashSet<>(java.util.Arrays.asList(c.getColumnNames()));
                STOCK.put("call_log", columns);
            } catch (RuntimeException e) {
                return;
            }
        }
        for (String p : projection) {
            String bare = p.contains(".") ? p.substring(p.lastIndexOf('.') + 1) : p;
            if (!columns.contains(bare) && bare.matches("[A-Za-z0-9_]+")) missing.add(bare);
        }
    }

    private static void learnt(String column) {
        if (Log.isLoggable(TAG, Log.DEBUG)) Log.d(TAG, "provider lacks " + column);
    }

    // ContentResolver

    public static Cursor query(ContentResolver r, Uri uri, String[] projection, String selection, String[] args, String sort) {
        return query(r, uri, projection, selection, args, sort, null);
    }

    public static Cursor query(ContentResolver r, Uri uri, String[] projection, String selection, String[] args, String sort,
                               CancellationSignal signal) {
        if (!telephony(uri)) return r.query(uri, projection, selection, args, sort, signal);
        uri = map(uri);
        Set<String> missing = missing(uri);
        boolean log = callLog(uri);
        prune(r, uri, projection, missing);
        if (log && sort != null) {
            // Samsung's provider takes "... LIMIT n" in the sort order; Android's call log refuses it and takes a
            // limit (and offset) parameter instead.
            Matcher m = SORT_LIMIT.matcher(sort);
            if (m.matches()) {
                sort = m.group(1);
                Uri.Builder b = uri.buildUpon();
                if (m.group(3) != null) {
                    b.appendQueryParameter("limit", m.group(3)).appendQueryParameter("offset", m.group(2));
                } else {
                    b.appendQueryParameter("limit", m.group(2));
                    if (m.group(4) != null) b.appendQueryParameter("offset", m.group(4));
                }
                uri = b.build();
            }
        }
        for (int attempt = 0; attempt < 64; attempt++) {
            try {
                Cursor c = r.query(uri, keep(projection, missing), rewrite(selection, missing, log), args, rewrite(sort, missing, log), signal);
                return shape(c, projection);
            } catch (SQLiteException | IllegalArgumentException | IllegalStateException | UnsupportedOperationException | SecurityException e) {
                String column = unknownColumn(e);
                if (column != null && missing.add(column)) {
                    learnt(column);
                    continue;
                }
                if (log && e instanceof SecurityException && projection != null) {
                    // No Call logs permission (see CallHistoryNote): an empty history, which the app shows as such,
                    // instead of a failed load it retries every few seconds.
                    if (Log.isLoggable(TAG, Log.DEBUG)) Log.d(TAG, "call log not readable");
                    return new android.database.MatrixCursor(projection, 0);
                }
                Log.w(TAG, "provider query refused: " + e.getClass().getSimpleName());
                return null;
            }
        }
        Log.w(TAG, "provider query given up: too many columns it lacks");
        return null;
    }

    public static Uri insert(ContentResolver r, Uri uri, ContentValues values) {
        if (!telephony(uri)) return r.insert(uri, values);
        uri = map(uri);
        Set<String> missing = missing(uri);
        for (int attempt = 0; attempt < 64; attempt++) {
            try {
                return r.insert(uri, fit(r, uri, keep(values, missing)));
            } catch (SQLiteException | IllegalArgumentException | IllegalStateException | UnsupportedOperationException | SecurityException e) {
                String column = unknownColumn(e);
                if (column != null && missing.add(column)) {
                    learnt(column);
                    continue;
                }
                Log.w(TAG, "provider insert refused: " + e.getClass().getSimpleName());
                return null;
            }
        }
        Log.w(TAG, "provider insert given up: too many columns it lacks");
        return null;
    }

    public static int update(ContentResolver r, Uri uri, ContentValues values, String selection, String[] args) {
        if (!telephony(uri)) return r.update(uri, values, selection, args);
        uri = map(uri);
        Set<String> missing = missing(uri);
        for (int attempt = 0; attempt < 64; attempt++) {
            try {
                ContentValues kept = fit(r, uri, keep(values, missing));
                if (kept != null && kept.size() == 0) return 0;
                return r.update(uri, kept, rewrite(selection, missing, callLog(uri)), args);
            } catch (SQLiteException | IllegalArgumentException | IllegalStateException | UnsupportedOperationException | SecurityException e) {
                String column = unknownColumn(e);
                if (column != null && missing.add(column)) {
                    learnt(column);
                    continue;
                }
                Log.w(TAG, "provider update refused: " + e.getClass().getSimpleName());
                return 0;
            }
        }
        Log.w(TAG, "provider update given up: too many columns it lacks");
        return 0;
    }

    public static int delete(ContentResolver r, Uri uri, String selection, String[] args) {
        if (!telephony(uri)) return r.delete(uri, selection, args);
        uri = map(uri);
        Set<String> missing = missing(uri);
        for (int attempt = 0; attempt < 64; attempt++) {
            try {
                return r.delete(uri, rewrite(selection, missing, callLog(uri)), args);
            } catch (SQLiteException | IllegalArgumentException | IllegalStateException | UnsupportedOperationException | SecurityException e) {
                String column = unknownColumn(e);
                if (column != null && missing.add(column)) {
                    learnt(column);
                    continue;
                }
                Log.w(TAG, "provider delete refused: " + e.getClass().getSimpleName());
                return 0;
            }
        }
        Log.w(TAG, "provider delete given up: too many columns it lacks");
        return 0;
    }

    public static android.content.ContentProviderResult[] applyBatch(ContentResolver r, String authority,
            ArrayList<android.content.ContentProviderOperation> operations)
            throws android.os.RemoteException, android.content.OperationApplicationException {
        if (!"com.android.contacts".equals(authority) && !"logs".equals(authority) && !"call_log".equals(authority)) {
            return r.applyBatch(authority, operations);
        }
        // Android's call log keeps no batch together (each call is written on its own), and Samsung's has another path.
        ContentProviderResult[] results = "com.android.contacts".equals(authority) ? batch(r, operations) : null;
        return results != null ? results : oneByOne(r, operations);
    }

    /**
     * The batch as one transaction, as the app means it (a contact whose last row is refused leaves no half contact
     * behind): fitted to Android's columns as a whole and sent as one. A column it lacks after all is learnt from the
     * refusal, which undid everything, and the batch sent again. Null, with nothing written, when it can't be sent as one.
     */
    private static ContentProviderResult[] batch(ContentResolver r, ArrayList<ContentProviderOperation> operations)
            throws RemoteException, OperationApplicationException {
        BatchOperation[] read = new BatchOperation[operations.size()];
        boolean yields = false;
        int run = 0;
        for (int i = 0; i < read.length; i++) {
            ContentProviderOperation op = operations.get(i);
            if (!"com.android.contacts".equals(op.getUri().getAuthority())) return null;
            // The provider refuses more than 500 operations in one go.
            if (++run > 500) return null;
            if (i > 0 && op.isYieldAllowed()) run = 0;
            yields |= op.isYieldAllowed();
            read[i] = BatchOperation.read(op, i);
            if (read[i] == null) return null;
        }
        // Where the batch allows a pause, what came before it can already be kept when a later operation is refused: it
        // can't be sent twice, so its conditions are asked beforehand.
        if (yields && !conditionsKnown(r, read)) return null;
        Set<BatchOperation> unknown = new java.util.HashSet<>();
        for (int attempt = 0; attempt < 64; attempt++) {
            ArrayList<ContentProviderOperation> fitted = new ArrayList<>();
            for (BatchOperation op : read) {
                ContentProviderOperation f = unknown.contains(op)
                        ? BatchOperation.nothing(RAW_CONTACTS, op.source.isYieldAllowed()) : fitted(r, op);
                if (f == null) return null;
                fitted.add(f);
            }
            try {
                return r.applyBatch("com.android.contacts", fitted);
            } catch (SQLiteException | IllegalArgumentException | IllegalStateException | UnsupportedOperationException e) {
                String column = unknownColumn(e);
                boolean learnt = column != null && learnt(read, column);
                if (yields) throw new OperationApplicationException(e);
                if (column != null ? !learnt : !unknownPath(read, e, unknown)) {
                    Log.w(TAG, "provider batch refused: " + e.getClass().getSimpleName());
                    return null;
                }
            } catch (OperationApplicationException e) {
                if (!yields && String.valueOf(e.getMessage()).contains("Too many content provider operations")) return null;
                throw e;
            } catch (TransactionTooLargeException e) {
                // More than one call may carry (photos); nothing arrived.
                return null;
            } catch (SecurityException e) {
                // Refused before anything was written.
                return null;
            }
        }
        return null;
    }

    private static final Uri RAW_CONTACTS = Uri.parse("content://com.android.contacts/raw_contacts");

    /** One operation of a batch as the single calls below would send it, or null when that can't be said. */
    private static ContentProviderOperation fitted(ContentResolver r, BatchOperation op) {
        Uri from = op.source.getUri();
        Uri uri = from;
        Set<String> missing = missing(uri);
        String selection = rewrite(op.selection, missing);
        ContentValues kept = op.source.isAssertQuery() ? keep(op.values, missing) : fit(r, uri, keep(op.values, missing));
        boolean values = op.values == null || kept != null && kept.keySet().equals(op.values.keySet());
        if (values && uri.equals(from) && java.util.Objects.equals(selection, op.selection)) return op.source;
        // A check of rows whose columns the provider lacks can't be answered.
        if (op.source.isAssertQuery()) return null;
        if (op.source.isUpdate() && kept != null && kept.size() == 0) return op.unwritten(uri, selection, RAW_CONTACTS);
        return op.with(uri, kept, selection);
    }

    /** Notes a column the provider named as unknown for the operations of a batch that use it; false when none does. */
    private static boolean learnt(BatchOperation[] read, String column) {
        Pattern use = Pattern.compile("(?<![A-Za-z0-9_'\"])" + Pattern.quote(column) + "(?![A-Za-z0-9_'\"])");
        boolean any = false;
        for (BatchOperation op : read) {
            Uri uri = op.source.getUri();
            boolean used = op.values != null && op.values.containsKey(column)
                    || op.selection != null && use.matcher(op.selection).find();
            if (!used) continue;
            String[] t = table(uri);
            Set<String> columns = t == null ? null : STOCK.get(t[0]);
            // Its own column: another operation's table lacks it.
            if (columns != null && columns.contains(column)) continue;
            any |= missing(uri).add(column);
        }
        if (any) learnt(column);
        return any;
    }

    /**
     * Notes the updates and deletes of a batch on a path the provider said it does not know (it names it): alone they
     * change nothing, so in the batch they do nothing. False when it is another one's.
     */
    private static boolean unknownPath(BatchOperation[] read, RuntimeException e, Set<BatchOperation> unknown) {
        if (!(e instanceof UnsupportedOperationException) || e.getMessage() == null) return false;
        boolean any = false;
        for (BatchOperation op : read) {
            if (op.expected != null || !op.source.isUpdate() && !op.source.isDelete()) continue;
            String path = Pattern.quote(String.valueOf(op.source.getUri())) + "(?![A-Za-z0-9/?&=%_.-])";
            if (Pattern.compile(path).matcher(e.getMessage()).find()) any |= unknown.add(op);
        }
        return any;
    }

    /** Whether the provider can answer the conditions of a batch: learns the columns it lacks, without a row read or written. */
    private static boolean conditionsKnown(ContentResolver r, BatchOperation[] read) {
        Set<String> asked = new java.util.HashSet<>();
        for (BatchOperation op : read) {
            if (op.source.isInsert() || op.source.isAssertQuery()) continue;
            for (int attempt = 0; ; attempt++) {
                ContentProviderOperation f = fitted(r, op);
                if (f == null || attempt == 64) return false;
                // Nothing left to write: not sent.
                if (f.isAssertQuery() && op.expected == null) break;
                Uri uri = op.source.getUri();
                Set<String> missing = missing(uri);
                String selection = rewrite(op.selection, missing);
                if (!asked.add(shape(uri) + " " + selection)) break;
                // "0 AND ..." would do away with the condition before its columns are looked up.
                try (Cursor c = r.query(uri, null, selection == null ? "0" : "(1=0) AND (" + selection + ")", op.args, null)) {
                    if (c != null) c.getCount();
                    break;
                } catch (SQLiteException | IllegalArgumentException | IllegalStateException | UnsupportedOperationException e) {
                    String column = unknownColumn(e);
                    if (column == null || !missing.add(column)) return false;
                    learnt(column);
                }
            }
        }
        return true;
    }

    /**
     * One at a time through the same fitting as single calls; back references resolve from the results so far. When one
     * fails, the rows this batch made are taken away again.
     */
    private static ContentProviderResult[] oneByOne(ContentResolver r, ArrayList<ContentProviderOperation> operations)
            throws OperationApplicationException {
        Through through = new Through(r);
        ContentProviderResult[] results = new ContentProviderResult[operations.size()];
        ArrayList<Uri> made = new ArrayList<>();
        try {
            for (int i = 0; i < results.length; i++) {
                ContentProviderOperation op = operations.get(i);
                results[i] = op.apply(through, results, i);
                if (op.isInsert()) {
                    Uri row = row(results[i].uri);
                    if (row != null) made.add(row);
                }
            }
        } catch (OperationApplicationException | RuntimeException e) {
            for (int i = made.size() - 1; i >= 0; i--) {
                try {
                    r.delete(made.get(i), null, null);
                } catch (RuntimeException undo) {
                    Log.w(TAG, "a row of a failed batch stays: " + undo.getClass().getSimpleName());
                }
            }
            throw e;
        }
        return results;
    }

    /** The one row an insert made, by its id, or null when its answer does not name one. */
    private static Uri row(Uri made) {
        if (made == null) return null;
        List<String> path = made.getPathSegments();
        int n = path.size();
        if (n < 2 || !path.get(n - 1).matches("[0-9]{1,18}|[0-9]{19}")) return null;
        if ("call_log".equals(made.getAuthority()) && "calls".equals(path.get(n - 2))) return made;
        String table = path.get(n - 2);
        if ("com.android.contacts".equals(made.getAuthority())
                && ("raw_contacts".equals(table) || "data".equals(table) || "groups".equals(table))) {
            boolean profile = "profile".equals(path.get(0));
            return Uri.parse("content://com.android.contacts/" + (profile ? "profile/" : "") + table + "/" + path.get(n - 1));
        }

        return null;
    }

    /** A provider object (never registered) for ContentProviderOperation.apply to call. */
    private static final class Through extends android.content.ContentProvider {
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
            return ProviderCalls.query(r, uri, projection, selection, args, sort);
        }

        @Override
        public String getType(Uri uri) {
            return r.getType(uri);
        }

        @Override
        public Uri insert(Uri uri, ContentValues values) {
            return ProviderCalls.insert(r, uri, values);
        }

        @Override
        public int delete(Uri uri, String selection, String[] args) {
            return ProviderCalls.delete(r, uri, selection, args);
        }

        @Override
        public int update(Uri uri, ContentValues values, String selection, String[] args) {
            return ProviderCalls.update(r, uri, values, selection, args);
        }
    }

    /**
     * Samsung's call settings provider (part of One UI's phone service) blocks and unblocks numbers; Android's own
     * blocked-number list accepts only the default phone app (SecurityException), so this app cannot block anything
     * itself. Blocking or unblocking opens Android's blocked numbers screen (the phone app's list) instead, and a
     * number never reads as blocked here. Other providers are passed straight through.
     */
    public static android.os.Bundle call(ContentResolver r, Uri uri, String method, String arg, android.os.Bundle extras) {
        if (uri != null && CALL_SETTINGS.equals(uri.getAuthority())) return callSettings(method, arg);
        return r.call(uri, method, arg, extras);
    }

    public static android.os.Bundle call(ContentResolver r, String authority, String method, String arg, android.os.Bundle extras) {
        if (CALL_SETTINGS.equals(authority)) return callSettings(method, arg);
        return r.call(authority, method, arg, extras);
    }

    private static final String CALL_SETTINGS = "com.android.phone.callsettings";

    private static android.os.Bundle callSettings(String method, String arg) {
        if ("blocking_provider_number".equals(method) || "unblocking_provider_number".equals(method)) {
            Blocking.manage(arg, "blocking_provider_number".equals(method));
        } else if (Log.isLoggable(TAG, Log.DEBUG)) {
            Log.d(TAG, "no call settings provider for " + method);
        }
        return null;
    }

    public static int bulkInsert(ContentResolver r, Uri uri, ContentValues[] values) {
        if (!telephony(uri)) return r.bulkInsert(uri, values);
        int n = 0;
        for (ContentValues v : values) if (insert(r, uri, v) != null) n++;
        return n;
    }
}
