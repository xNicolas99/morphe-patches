package org.ungoogled.samsungcalendar;

import android.content.ContentProvider;
import android.content.ContentProviderOperation;
import android.content.ContentProviderResult;
import android.content.ContentValues;
import android.content.OperationApplicationException;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;

import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * What one operation of a batch holds, so that it can be made again with other values or another selection. Android
 * hands out only its URI and kind; the rest is read by having it answer twice with made-up earlier results (what
 * differs refers back to one of them) and by applying it to a provider that only notes what it is asked. Nothing
 * reaches a real provider.
 */
final class BatchOperation {
    private static final int FIRST = 1_000_000_000;
    private static final int SECOND = 1_500_000_000;
    /** A row count no operation expects. */
    private static final int NO_COUNT = -7;
    private static final Pattern EXPECTED = Pattern.compile("Expected (\\d+) rows");

    final ContentProviderOperation source;
    /** Every value; those in {@link #references} are placeholders. Null when it has none. */
    ContentValues values;
    /** Value name to the earlier operation whose result it is. */
    final Map<String, Integer> references = new HashMap<>();
    String selection;
    String[] args;
    /** Position in {@link #args} to the earlier operation whose result it is. */
    final Map<Integer, Integer> argReferences = new HashMap<>();
    /** How many rows it must change, or null. */
    Integer expected;
    private Bundle extras;

    private BatchOperation(ContentProviderOperation source) {
        this.source = source;
    }

    /** The operation at this place in its batch, or null when it holds something that cannot be read (a call). */
    static BatchOperation read(ContentProviderOperation op, int index) {
        try {
            BatchOperation o = new BatchOperation(op);
            return o.read(index) ? o : null;
        } catch (RuntimeException e) {
            // Refers to a later result, or not as Android documents it.
            return null;
        }
    }

    private boolean read(int index) {
        if (!source.isInsert() && !source.isUpdate() && !source.isDelete() && !source.isAssertQuery()) return false;
        ContentProviderResult[] first = results(index, FIRST);
        ContentProviderResult[] second = results(index, SECOND);
        ContentValues a = source.resolveValueBackReferences(first, index);
        ContentValues b = source.resolveValueBackReferences(second, index);
        if (a != null) {
            values = new ContentValues(a);
            for (String key : a.keySet()) {
                if (same(a.get(key), b.get(key))) continue;
                Integer at = reference(a.get(key), b.get(key), index);
                if (at == null) return false;
                references.put(key, at);
            }
        }
        if (Build.VERSION.SDK_INT >= 30) {
            extras = source.resolveExtrasBackReferences(first, index);
            Bundle again = source.resolveExtrasBackReferences(second, index);
            if (extras != null) {
                for (String key : extras.keySet()) if (!same(extras.get(key), again.get(key))) return false;
            }
        }
        if (source.isInsert()) return true;
        Asked asked = new Asked();
        String message = asked.apply(source, first, index);
        if (!asked.reached) return false;
        selection = asked.selection;
        args = asked.args;
        if (args != null) {
            asked.apply(source, second, index);
            for (int i = 0; i < args.length; i++) {
                if (Objects.equals(args[i], asked.args[i])) continue;
                Integer at = reference(Long.valueOf(args[i]), Long.valueOf(asked.args[i]), index);
                if (at == null) return false;
                argReferences.put(i, at);
            }
        }
        if (source.isAssertQuery() || message == null) return true;
        Matcher m = EXPECTED.matcher(message);
        if (m.find()) {
            expected = Integer.valueOf(m.group(1));
            return true;
        }
        // Android 10 does not say how many: the number it does not refuse.
        for (asked.rows = 0; asked.rows <= 100; asked.rows++) {
            if (asked.apply(source, first, index) == null) {
                expected = asked.rows;
                return true;
            }
        }
        return false;
    }

    private static ContentProviderResult[] results(int count, int from) {
        ContentProviderResult[] out = new ContentProviderResult[count];
        for (int i = 0; i < count; i++) out[i] = new ContentProviderResult(from + i);
        return out;
    }

    private static boolean same(Object a, Object b) {
        return a == b || Objects.equals(a, b);
    }

    private static Integer reference(Object first, Object second, int index) {
        if (!(first instanceof Number) || !(second instanceof Number)) return null;
        long at = ((Number) first).longValue() - FIRST;
        return at >= 0 && at < index && at == ((Number) second).longValue() - SECOND ? (int) at : null;
    }

    /** The earlier operations it refers to. */
    Set<Integer> refersTo() {
        Set<Integer> out = new TreeSet<>(references.values());
        out.addAll(argReferences.values());
        return out;
    }

    /** The same write with another URI, other values (null: none) and another selection. */
    ContentProviderOperation with(Uri uri, ContentValues newValues, String newSelection) {
        ContentProviderOperation.Builder b = source.isInsert() ? ContentProviderOperation.newInsert(uri)
                : source.isUpdate() ? ContentProviderOperation.newUpdate(uri) : ContentProviderOperation.newDelete(uri);
        if (newValues != null) {
            ContentValues plain = new ContentValues(newValues);
            for (String key : references.keySet()) plain.remove(key);
            b.withValues(plain);
            for (Map.Entry<String, Integer> e : references.entrySet()) {
                if (newValues.containsKey(e.getKey())) b.withValueBackReference(e.getKey(), e.getValue());
            }
        }
        if (expected != null) b.withExpectedCount(expected);
        return finish(b, newSelection);
    }

    /**
     * What stands for an update of which nothing is left to write: it changes nothing, and where the app expects a
     * number of rows they must be there.
     */
    ContentProviderOperation unwritten(Uri uri, String newSelection, Uri table) {
        if (expected == null) return nothing(table, source.isYieldAllowed());
        return finish(ContentProviderOperation.newAssertQuery(uri).withExpectedCount(expected), newSelection);
    }

    /** An operation that does nothing, and answers 0 rows. */
    static ContentProviderOperation nothing(Uri table, boolean yield) {
        return ContentProviderOperation.newAssertQuery(table).withSelection("_id=-1", null).withExpectedCount(0)
                .withYieldAllowed(yield).build();
    }

    private ContentProviderOperation finish(ContentProviderOperation.Builder b, String newSelection) {
        if (Build.VERSION.SDK_INT >= 30) {
            if (extras != null && !extras.isEmpty()) b.withExtras(extras);
            b.withExceptionAllowed(source.isExceptionAllowed());
        }
        if (newSelection != null) {
            b.withSelection(newSelection, args);
            for (Map.Entry<Integer, Integer> e : argReferences.entrySet()) {
                b.withSelectionBackReference(e.getKey(), e.getValue());
            }
        }
        return b.withYieldAllowed(source.isYieldAllowed()).build();
    }

    /** Notes what an operation asks, and answers a made-up number of rows. */
    private static final class Asked extends ContentProvider {
        int rows = NO_COUNT;
        boolean reached;
        String selection;
        String[] args;

        /** Applies the operation here; the message of its refusal, or null when it took the answer. */
        String apply(ContentProviderOperation op, ContentProviderResult[] results, int index) {
            try {
                ContentProviderResult r = op.apply(this, results, index);
                if (Build.VERSION.SDK_INT >= 30 && r.exception != null) return String.valueOf(r.exception.getMessage());
                return null;
            } catch (OperationApplicationException e) {
                return String.valueOf(e.getMessage());
            }
        }

        private int note(String selection, String[] args) {
            reached = true;
            this.selection = selection;
            this.args = args;
            return rows;
        }

        @Override
        public boolean onCreate() {
            return true;
        }

        @Override
        public Cursor query(Uri uri, String[] projection, String selection, String[] args, String sort) {
            note(selection, args);
            return new MatrixCursor(projection != null ? projection : new String[]{"_id"}, 0);
        }

        @Override
        public String getType(Uri uri) {
            return null;
        }

        @Override
        public Uri insert(Uri uri, ContentValues values) {
            return uri;
        }

        @Override
        public int delete(Uri uri, String selection, String[] args) {
            return note(selection, args);
        }

        @Override
        public int update(Uri uri, ContentValues values, String selection, String[] args) {
            return note(selection, args);
        }
    }
}
