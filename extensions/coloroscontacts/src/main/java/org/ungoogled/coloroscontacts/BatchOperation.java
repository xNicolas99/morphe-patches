package org.ungoogled.coloroscontacts;

import android.content.ContentProvider;
import android.content.ContentProviderOperation;
import android.content.ContentProviderResult;
import android.content.ContentResolver;
import android.content.ContentUris;
import android.content.ContentValues;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.Bundle;
import android.os.CancellationSignal;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * One operation of a provider batch taken apart, so that it can be fitted to Android's provider and sent in the same
 * batch. ContentProviderOperation does not tell its selection, its expected count or which values stand for the result
 * of an earlier operation; applying it to a provider that only takes notes does. It is applied twice, with different
 * made-up results: what differs between the two is a reference to an earlier result, and its value says to which.
 */
final class BatchOperation {
    private static final long FIRST = 7_100_000_000_000_000L;
    private static final long SECOND = 7_300_000_000_000_000L;
    private static final Pattern EXPECTED = Pattern.compile("Expected (\\d+) rows");

    private static final Map<Long, ContentProviderResult[]> MADE_UP = new HashMap<>();

    final ContentProviderOperation original;
    final Uri uri;
    /** The values; one that refers to an earlier result is in valueRefs too (here with a made-up number). */
    ContentValues values;
    String selection;
    /** The arguments; one that refers to an earlier result reads as reference(index). */
    String[] args;
    private final Map<String, Integer> valueRefs = new HashMap<>();
    private Integer expected;

    private BatchOperation(ContentProviderOperation original) {
        this.original = original;
        uri = original.getUri();
    }

    /** The operation at [position] of [operations], or null if it holds something that cannot be told. */
    static BatchOperation read(List<ContentProviderOperation> operations, int position) {
        ContentProviderOperation op = operations.get(position);
        if (op.getUri() == null || !(op.isInsert() || op.isUpdate() || op.isDelete() || op.isAssertQuery())) return null;
        BatchOperation out = new BatchOperation(op);
        try {
            Notes first = new Notes(), second = new Notes();
            String error = apply(op, first, results(FIRST, position), position);
            apply(op, second, results(SECOND, position), position);
            if (!first.called || !second.called || first.extras) return null;
            if (error != null) {
                Matcher m = EXPECTED.matcher(error);
                if (!m.find()) return null;
                out.expected = Integer.valueOf(m.group(1));
            }
            if (op.isAssertQuery()) {
                first.values = op.resolveValueBackReferences(results(FIRST, position), position);
                second.values = op.resolveValueBackReferences(results(SECOND, position), position);
            }
            if (first.values != null) {
                out.values = new ContentValues(first.values);
                for (String key : first.values.keySet()) {
                    Object a = first.values.get(key), b = second.values.get(key);
                    if (!(a instanceof Long) || a.equals(b)) continue;
                    out.valueRefs.put(key, index((Long) a, operations, position));
                }
            }
            out.selection = first.selection;
            if (first.args != null) {
                out.args = first.args.clone();
                for (int i = 0; i < out.args.length; i++) {
                    if (out.args[i] == null || out.args[i].equals(second.args[i])) continue;
                    out.args[i] = reference(index(Long.parseLong(out.args[i]), operations, position));
                }
            }
            return out;
        } catch (RuntimeException e) {
            return null;
        }
    }

    /** The operation on [uri] with the values, selection and arguments as they are now. */
    ContentProviderOperation build(Uri uri) {
        ContentProviderOperation.Builder b = original.isInsert() ? ContentProviderOperation.newInsert(uri)
                : original.isUpdate() ? ContentProviderOperation.newUpdate(uri)
                : original.isDelete() ? ContentProviderOperation.newDelete(uri)
                : ContentProviderOperation.newAssertQuery(uri);
        if (values != null && !original.isDelete()) {
            ContentValues plain = new ContentValues(values);
            for (String key : valueRefs.keySet()) plain.remove(key);
            b.withValues(plain);
            for (Map.Entry<String, Integer> ref : valueRefs.entrySet()) {
                if (values.containsKey(ref.getKey())) b.withValueBackReference(ref.getKey(), ref.getValue());
            }
        }
        if (!original.isInsert()) {
            if (selection != null) b.withSelection(selection, args);
            for (int i = 0; selection != null && args != null && i < args.length; i++) {
                if (args[i] != null && args[i].startsWith(REFERENCE)) {
                    b.withSelectionBackReference(i, Integer.parseInt(args[i].substring(REFERENCE.length())));
                }
            }
            if (expected != null) b.withExpectedCount(expected);
        }
        return b.withYieldAllowed(original.isYieldAllowed()).withExceptionAllowed(original.isExceptionAllowed()).build();
    }

    private static final String REFERENCE = "\u0000result ";

    private static String reference(int index) {
        return REFERENCE + index;
    }

    private static int index(long value, List<ContentProviderOperation> operations, int position) {
        long index = value - FIRST;
        // A call's result is a Bundle, referred to by a key that cannot be told.
        if (index < 0 || index >= position || operations.get((int) index).isCall()) throw new IllegalStateException();
        return (int) index;
    }

    /** Made-up results, at least [count] of them (the same for every operation, so made once). */
    private static synchronized ContentProviderResult[] results(long base, int count) {
        ContentProviderResult[] results = MADE_UP.get(base);
        if (results != null && results.length >= count) return results;
        results = new ContentProviderResult[Math.max(64, count * 2)];
        for (int i = 0; i < results.length; i++) {
            results[i] = new ContentProviderResult(ContentUris.withAppendedId(Uri.parse("content://batch/result"), base + i));
        }
        MADE_UP.put(base, results);
        return results;
    }

    /** Applies to the notes; the error's message if the operation expects a count (the notes answer -1 rows). */
    private static String apply(ContentProviderOperation op, Notes notes, ContentProviderResult[] results, int position) {
        try {
            Throwable e = op.apply(notes, results, position).exception;
            return e == null ? null : String.valueOf(e.getMessage());
        } catch (android.content.OperationApplicationException e) {
            return String.valueOf(e.getMessage());
        }
    }

    /** A provider (never registered) that writes down what it is asked and touches nothing. */
    private static final class Notes extends ContentProvider {
        boolean called;
        /** Arguments of the newer kind (a Bundle) other than the selection. */
        boolean extras;
        ContentValues values;
        String selection;
        String[] args;

        private void note(ContentValues values, Bundle asked) {
            called = true;
            this.values = values;
            if (asked == null) return;
            for (String key : asked.keySet()) {
                if (ContentResolver.QUERY_ARG_SQL_SELECTION.equals(key)) selection = asked.getString(key);
                else if (ContentResolver.QUERY_ARG_SQL_SELECTION_ARGS.equals(key)) args = asked.getStringArray(key);
                else extras = true;
            }
        }

        private void note(ContentValues values, String selection, String[] args) {
            called = true;
            this.values = values;
            this.selection = selection;
            this.args = args;
        }

        @Override
        public boolean onCreate() {
            return true;
        }

        @Override
        public String getType(Uri uri) {
            return null;
        }

        @Override
        public Cursor query(Uri uri, String[] projection, Bundle asked, CancellationSignal signal) {
            note(null, asked);
            return nothing();
        }

        @Override
        public Cursor query(Uri uri, String[] projection, String selection, String[] args, String sort) {
            note(null, selection, args);
            return nothing();
        }

        private static Cursor nothing() {
            return new MatrixCursor(new String[]{"_id"}, 0) {
                @Override
                public int getCount() {
                    return -1;
                }
            };
        }

        @Override
        public Uri insert(Uri uri, ContentValues values, Bundle asked) {
            note(values, asked);
            return uri;
        }

        @Override
        public Uri insert(Uri uri, ContentValues values) {
            note(values, null, null);
            return uri;
        }

        @Override
        public int update(Uri uri, ContentValues values, Bundle asked) {
            note(values, asked);
            return -1;
        }

        @Override
        public int update(Uri uri, ContentValues values, String selection, String[] args) {
            note(values, selection, args);
            return -1;
        }

        @Override
        public int delete(Uri uri, Bundle asked) {
            note(null, asked);
            return -1;
        }

        @Override
        public int delete(Uri uri, String selection, String[] args) {
            note(null, selection, args);
            return -1;
        }
    }
}
