package org.ungoogled.coloroscontacts;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import android.content.ContentProvider;
import android.content.ContentProviderOperation;
import android.content.ContentProviderResult;
import android.content.ContentResolver;
import android.content.ContentUris;
import android.content.ContentValues;
import android.content.OperationApplicationException;
import android.database.CharArrayBuffer;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.database.sqlite.SQLiteException;
import android.net.Uri;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

/** OnePlus Contacts' provider calls against a made-up contacts provider with Android's columns. No real contacts. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35, manifest = Config.NONE)
public class ProviderCallsTest {
    private static final Uri RAW = Uri.parse("content://com.android.contacts/raw_contacts");
    private static final Uri DATA = Uri.parse("content://com.android.contacts/data");
    private static final Uri CONTACTS = Uri.parse("content://com.android.contacts/contacts");

    /** Android's contacts provider as far as these tests go: strict columns, atomic batches, a swallowed bad insert. */
    public static class Contacts extends ContentProvider {
        static final List<String> RAW_COLUMNS = Arrays.asList("_id", "account_type", "account_name", "data_set", "starred");
        static final List<String> DATA_COLUMNS = Arrays.asList("_id", "raw_contact_id", "mimetype", "data1", "starred");
        static final Map<Long, ContentValues> raw = new TreeMap<>(), data = new TreeMap<>();
        static final List<String> writes = new ArrayList<>();
        static int batches;
        static long next;

        @Override
        public boolean onCreate() {
            return true;
        }

        @Override
        public String getType(Uri uri) {
            return null;
        }

        private static List<String> columns(Uri uri) {
            return "data".equals(uri.getPathSegments().get(0)) ? DATA_COLUMNS : RAW_COLUMNS;
        }

        private static void check(Uri uri, String selection) {
            if (selection == null) return;
            for (String word : selection.replaceAll("'[^']*'", "").split("[^A-Za-z0-9_]+")) {
                if (word.isEmpty() || word.matches("AND|OR|IS|NULL|NOT|[0-9]+") || columns(uri).contains(word)) continue;
                throw new SQLiteException("no such column: " + word + " (code 1 SQLITE_ERROR)");
            }
        }

        @Override
        public Cursor query(Uri uri, String[] projection, String selection, String[] args, String sort) {
            String first = uri.getPathSegments().get(0);
            boolean contacts = "contacts".equals(first), entities = uri.getPathSegments().contains("entities");
            if (!contacts) check(uri, selection);
            if (projection == null) projection = columns(uri).toArray(new String[0]);
            for (String p : projection) {
                if (contacts && !entities && p.startsWith("account_")) throw new IllegalArgumentException("Invalid column " + p);
            }
            MatrixCursor out = new MatrixCursor(projection);
            if (!contacts) return out; // an empty table
            Object[] row = new Object[projection.length];
            for (int i = 0; i < row.length; i++) {
                switch (projection[i]) {
                    case "_id": row[i] = 7; break;
                    case "display_name": row[i] = "Ada Example"; break;
                    case "account_type": row[i] = "com.example.sync"; break;
                    case "account_name": row[i] = "ada@example.com"; break;
                }
            }
            out.addRow(row);
            return out;
        }

        @Override
        public Uri insert(Uri uri, ContentValues values) {
            boolean isData = "data".equals(uri.getPathSegments().get(0));
            for (String key : values.keySet()) if (!columns(uri).contains(key)) return null; // swallowed
            if (isData && values.get("mimetype") == null) throw new IllegalArgumentException("mimetype is required");
            if (isData && !raw.containsKey(values.getAsLong("raw_contact_id"))) throw new IllegalArgumentException("no such raw contact");
            (isData ? data : raw).put(++next, new ContentValues(values));
            return ContentUris.withAppendedId(uri, next);
        }

        @Override
        public int update(Uri uri, ContentValues values, String selection, String[] args) {
            for (String key : values.keySet()) {
                if (!columns(uri).contains(key)) throw new SQLiteException("no such column: " + key + " (code 1 SQLITE_ERROR)");
            }
            check(uri, selection);
            writes.add("update " + uri.getPath() + " " + new TreeMap<>(map(values)) + " where " + selection + " " + Arrays.toString(args));
            return 1;
        }

        @Override
        public int delete(Uri uri, String selection, String[] args) {
            check(uri, selection);
            writes.add("delete " + uri.getPath() + " where " + selection + " " + Arrays.toString(args));
            return 1;
        }

        private static Map<String, Object> map(ContentValues values) {
            Map<String, Object> out = new TreeMap<>();
            for (String key : values.keySet()) out.put(key, values.get(key));
            return out;
        }

        @Override
        public ContentProviderResult[] applyBatch(ArrayList<ContentProviderOperation> operations) throws OperationApplicationException {
            batches++;
            Map<Long, ContentValues> rawBefore = new TreeMap<>(raw), dataBefore = new TreeMap<>(data);
            List<String> writesBefore = new ArrayList<>(writes);
            boolean done = false;
            try {
                ContentProviderResult[] results = super.applyBatch(operations);
                done = true;
                return results;
            } finally {
                if (!done) {
                    raw.clear();
                    raw.putAll(rawBefore);
                    data.clear();
                    data.putAll(dataBefore);
                    writes.clear();
                    writes.addAll(writesBefore);
                }
            }
        }
    }

    private ContentResolver resolver;

    @Before
    public void provider() {
        Contacts.raw.clear();
        Contacts.data.clear();
        Contacts.writes.clear();
        Contacts.batches = 0;
        Contacts.next = 100;
        Robolectric.setupContentProvider(Contacts.class, "com.android.contacts");
        resolver = RuntimeEnvironment.getApplication().getContentResolver();
    }

    private ContentProviderResult[] apply(ContentProviderOperation.Builder... operations) throws Exception {
        ArrayList<ContentProviderOperation> list = new ArrayList<>();
        for (ContentProviderOperation.Builder b : operations) list.add(b.build());
        return ProviderCalls.applyBatch(resolver, "com.android.contacts", list);
    }

    private static ContentProviderOperation.Builder data(int raw, String mimetype, String value) {
        ContentProviderOperation.Builder b = ContentProviderOperation.newInsert(DATA).withValueBackReference("raw_contact_id", raw);
        if (mimetype != null) b.withValue("mimetype", mimetype);
        return b.withValue("data1", value);
    }

    @Test
    public void aColumnMissingInTheListIsStillReadInTheDetails() {
        Uri entities = Uri.parse("content://com.android.contacts/contacts/lookup/0r7-2A/7/entities");
        String[] columns = {"_id", "account_type", "account_name"};
        try (Cursor list = ProviderCalls.query(resolver, CONTACTS, new String[]{"_id", "display_name", "account_type", "account_name"}, null, null, null)) {
            assertTrue(list.moveToFirst());
            assertEquals("Ada Example", list.getString(1));
        }
        try (Cursor c = ProviderCalls.query(resolver, entities, columns, null, null, null)) {
            assertTrue(c.moveToFirst());
            assertEquals("com.example.sync", c.getString(1));
            assertEquals("ada@example.com", c.getString(2));
        }
    }

    @Test
    public void textBuffersReadTheAskedColumn() {
        CharArrayBuffer buffer = new CharArrayBuffer(4);
        try (Cursor c = ProviderCalls.query(resolver, CONTACTS, new String[]{"oplus_x", "account_type", "account_name", "_id", "display_name"}, null, null, null)) {
            assertTrue(c.moveToFirst());
            for (int i = 0; i < c.getColumnCount(); i++) {
                c.copyStringToBuffer(i, buffer);
                String expected = c.getString(i);
                assertEquals(c.getColumnName(i), expected == null ? "" : expected, new String(buffer.data, 0, buffer.sizeCopied));
            }
            assertEquals("Ada Example", c.getString(4));
        }
        MatrixCursor calls = new MatrixCursor(new String[]{"formatted_number", "number"});
        calls.addRow(new Object[]{null, "5550100"});
        try (Cursor c = FormattedNumbers.wrap(calls)) {
            assertTrue(c.moveToFirst());
            c.copyStringToBuffer(0, buffer);
            assertEquals("5550100", new String(buffer.data, 0, buffer.sizeCopied));
        }
    }

    @Test
    public void aRefusedBatchIsSentAgainAsOne() throws Exception {
        ContentProviderResult[] results = apply(
                ContentProviderOperation.newInsert(RAW).withValue("phone_number", "5550100").withValue("starred", 1),
                data(0, "name", "Ada").withValue("oplus_feature", 3),
                data(0, "phone", "5550100"),
                ContentProviderOperation.newUpdate(RAW).withValue("starred", 0).withValue("simid", 1)
                        .withSelection("_id=? AND starred=? AND simid=-1", new String[]{"", "1"}).withSelectionBackReference(0, 0)
                        .withExpectedCount(1));
        assertEquals(4, results.length);
        long id = ContentUris.parseId(results[0].uri);
        assertEquals(1, Contacts.raw.size());
        assertEquals(1, (int) Contacts.raw.get(id).getAsInteger("starred"));
        assertEquals(2, Contacts.data.size());
        for (ContentValues row : Contacts.data.values()) assertEquals(id, (long) row.getAsLong("raw_contact_id"));
        assertEquals(Arrays.asList("update /raw_contacts {starred=0} where _id=? AND starred=? AND -1=-1 [" + id + ", 1]"), Contacts.writes);
    }

    @Test
    public void aBatchThatStaysRefusedChangesNothing() throws Exception {
        try {
            apply(ContentProviderOperation.newInsert(RAW).withValue("phone_number", "5550100"),
                    data(0, "name", "Ada"),
                    ContentProviderOperation.newDelete(RAW).withSelection("_id=5", null),
                    data(0, null, "row without a type"));
            fail("the last row must be refused");
        } catch (OperationApplicationException | RuntimeException expected) {
            // The app reports a failed save.
        }
        assertEquals("raw contacts left behind", 0, Contacts.raw.size());
        assertEquals("rows left behind", 0, Contacts.data.size());
        assertEquals(new ArrayList<>(), Contacts.writes);
    }

    @Test
    public void aBatchRefusedForAnotherReasonIsNotRepeated() throws Exception {
        try {
            apply(ContentProviderOperation.newInsert(RAW).withValue("starred", 1), data(0, null, "row without a type"));
            fail("must be refused");
        } catch (IllegalArgumentException expected) {
            assertEquals("mimetype is required", expected.getMessage());
        }
        assertEquals(1, Contacts.batches);
        assertEquals(0, Contacts.raw.size());
    }

    @Test
    public void colorOsLocalAccountIsAndroidsInBatches() throws Exception {
        apply(ContentProviderOperation.newInsert(RAW).withValue("account_type", "com.android.local").withValue("account_name", "local"),
                ContentProviderOperation.newUpdate(RAW).withValue("account_type", "com.android.local").withValue("account_name", "local")
                        .withSelection("starred=? AND _id=?", new String[]{"1", null}).withSelectionBackReference(1, 0),
                ContentProviderOperation.newDelete(RAW).withSelection("account_type=? AND account_name=? AND _id=?",
                        new String[]{"com.android.local", "local", null}).withSelectionBackReference(2, 0),
                ContentProviderOperation.newDelete(RAW).withSelection("account_type='com.example.sync'", null));
        long id = Contacts.raw.keySet().iterator().next();
        assertTrue(Contacts.raw.get(id).containsKey("account_type"));
        assertNull(Contacts.raw.get(id).get("account_type"));
        assertEquals(Arrays.asList(
                "update /raw_contacts {account_name=null, account_type=null} where starred=? AND _id=? [1, " + id + "]",
                "delete /raw_contacts where account_type IS NULL AND account_name IS NULL AND _id=? [" + id + "]",
                "delete /raw_contacts where account_type='com.example.sync' null"), Contacts.writes);
        assertEquals(1, Contacts.batches);
    }

    @Test
    public void anOperationTakenApartIsTheSamePutTogether() {
        Uri uri = Uri.parse("content://com.android.contacts/raw_contacts/5");
        ArrayList<ContentProviderOperation> list = new ArrayList<>();
        list.add(ContentProviderOperation.newInsert(RAW).withValue("starred", 1).withValue("data_set", null).withYieldAllowed(true).build());
        list.add(ContentProviderOperation.newInsert(DATA).withValueBackReference("raw_contact_id", 0).withValue("mimetype", "photo")
                .withValue("data15", new byte[]{1, 2}).withValue("data2", 7_100_000_000_000_000L).build());
        list.add(ContentProviderOperation.newUpdate(uri).withValue("starred", 1).withExceptionAllowed(true).withExpectedCount(0).build());
        list.add(ContentProviderOperation.newUpdate(DATA).withValueBackReference("raw_contact_id", 1)
                .withSelection("a=? AND b=?", new String[]{"x", null}).withSelectionBackReference(1, 2).withExpectedCount(2).build());
        list.add(ContentProviderOperation.newDelete(uri).withSelection("version=?", new String[]{"3"}).withExpectedCount(1).build());
        list.add(ContentProviderOperation.newDelete(uri).build());
        list.add(ContentProviderOperation.newAssertQuery(uri).withValue("version", 3).withExpectedCount(1).build());
        for (int i = 0; i < list.size(); i++) {
            BatchOperation op = BatchOperation.read(list, i);
            ContentProviderOperation before = list.get(i), after = op.build(before.getUri());
            assertEquals(before.toString().replaceAll("@[0-9a-f]+", "@"), after.toString().replaceAll("@[0-9a-f]+", "@"));
            assertEquals(before.isYieldAllowed(), after.isYieldAllowed());
            assertEquals(before.isExceptionAllowed(), after.isExceptionAllowed());
            ContentProviderResult[] earlier = new ContentProviderResult[i];
            for (int j = 0; j < i; j++) earlier[j] = new ContentProviderResult(ContentUris.withAppendedId(RAW, 40 + j));
            assertEquals(before.resolveValueBackReferences(earlier, i), after.resolveValueBackReferences(earlier, i));
            assertArrayEquals(before.resolveSelectionArgsBackReferences(earlier, i), after.resolveSelectionArgsBackReferences(earlier, i));
        }
        ContentProviderOperation call = ContentProviderOperation.newCall(RAW, "method", null).build();
        assertNull(BatchOperation.read(new ArrayList<>(Arrays.asList(call)), 0));
    }
}
