package org.ungoogled.samsungcontacts;

import android.content.ContentProvider;
import android.content.ContentProviderOperation;
import android.content.ContentProviderResult;
import android.content.ContentResolver;
import android.content.ContentUris;
import android.content.ContentValues;
import android.content.OperationApplicationException;
import android.content.pm.ProviderInfo;
import android.database.CharArrayBuffer;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.net.Uri;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.Assert.*;

/**
 * Contact batches against a provider that, like Android's, knows no sec_ columns and keeps a batch in one transaction.
 * run.sh runs it for Samsung Contacts and for Samsung Phone's copy.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = {33, 35}, manifest = Config.NONE)
public class ContactsBatchTest {
    private static final String AUTHORITY = "com.android.contacts";
    private static final Uri RAW = Uri.parse("content://com.android.contacts/raw_contacts");
    private static final Uri DATA = Uri.parse("content://com.android.contacts/data");
    private static final Uri CONTACTS = Uri.parse("content://com.android.contacts/contacts");

    private ContentResolver r;
    private Fake fake;

    @Before
    public void init() throws Exception {
        for (String cache : new String[]{"MISSING", "STOCK"}) {
            Field f = ProviderCalls.class.getDeclaredField(cache);
            f.setAccessible(true);
            ((Map<?, ?>) f.get(null)).clear();
        }
        ProviderInfo info = new ProviderInfo();
        info.authority = AUTHORITY;
        fake = Robolectric.buildContentProvider(Fake.class).create(info).get();
        r = RuntimeEnvironment.getApplication().getContentResolver();
    }

    @After
    public void close() {
        fake.db.close();
    }

    private ContentProviderOperation raw() {
        return ContentProviderOperation.newInsert(RAW).withValue("account_name", null).withValue("account_type", null)
                .withValue("version", 1).withValue("sec_custom_led", 3).build();
    }

    private ContentProviderOperation data(int raw, String mimetype, String text) {
        return ContentProviderOperation.newInsert(DATA).withValueBackReference("raw_contact_id", raw)
                .withValue("mimetype", mimetype).withValue("data1", text).withValue("sec_preferred", 1).build();
    }

    private ContentProviderResult[] apply(ContentProviderOperation... ops) throws Exception {
        ArrayList<ContentProviderOperation> list = new ArrayList<>();
        for (ContentProviderOperation op : ops) list.add(op);
        return ProviderCalls.applyBatch(r, AUTHORITY, list);
    }

    private void refused(ContentProviderOperation... ops) throws Exception {
        try {
            apply(ops);
        } catch (OperationApplicationException | RuntimeException e) {
            return;
        }
        fail("not refused");
    }

    private long count(String table) {
        try (Cursor c = fake.db.rawQuery("SELECT count(*) FROM " + table, null)) {
            c.moveToFirst();
            return c.getLong(0);
        }
    }

    private String value(String sql) {
        try (Cursor c = fake.db.rawQuery(sql, null)) {
            return c.moveToFirst() ? c.getString(0) : "no row";
        }
    }

    @Test
    public void aContactIsSavedInOneBatchWithoutSamsungsColumns() throws Exception {
        ContentProviderResult[] results = apply(raw(), data(0, "name", "Ada Example"), data(0, "phone", "+49 170 0"));
        assertEquals(3, results.length);
        long id = ContentUris.parseId(results[0].uri);
        assertEquals(1, fake.batches);
        assertEquals("Ada Example", value("SELECT data1 FROM data WHERE mimetype='name' AND raw_contact_id=" + id));
        assertEquals("+49 170 0", value("SELECT data1 FROM data WHERE mimetype='phone' AND raw_contact_id=" + id));
    }

    @Test
    public void aRefusedRowLeavesNoHalfContact() throws Exception {
        refused(raw(), data(0, "name", "Ada Example"), data(0, null, "no kind"));
        assertEquals(0, count("raw_contacts"));
        assertEquals(0, count("data"));
    }

    @Test
    public void aBatchTooLongForOneTransactionTakesItsRowsBack() throws Exception {
        fake.db.execSQL("INSERT INTO raw_contacts(_id, version) VALUES (900, 7)");
        ContentProviderOperation[] ops = new ContentProviderOperation[505];
        ops[0] = raw();
        for (int i = 1; i < ops.length; i++) ops[i] = data(0, i == ops.length - 1 ? null : "note", "n" + i);
        refused(ops);
        assertEquals("only the row from before", 1, count("raw_contacts"));
        assertEquals("7", value("SELECT version FROM raw_contacts"));
        assertEquals(0, count("data"));
    }

    @Test
    public void expectedCountsAreKept() throws Exception {
        fake.db.execSQL("INSERT INTO raw_contacts(_id, version) VALUES (5, 1)");
        Uri row = ContentUris.withAppendedId(RAW, 5);
        refused(raw(), ContentProviderOperation.newUpdate(row).withValue("version", 9).withValue("sec_led", 1)
                .withSelection("version=? AND sec_led=0", new String[]{"4"}).withExpectedCount(1).build());
        assertEquals(1, count("raw_contacts"));
        // Nothing but Samsung's columns to write, but the row must be there.
        refused(raw(), ContentProviderOperation.newUpdate(ContentUris.withAppendedId(RAW, 77)).withValue("sec_led", 1)
                .withExpectedCount(1).build());
        assertEquals(1, count("raw_contacts"));
        ContentProviderResult[] done = apply(
                ContentProviderOperation.newAssertQuery(row).withValue("version", 1).withExpectedCount(1).build(),
                ContentProviderOperation.newUpdate(row).withValue("sec_led", 1).withExpectedCount(1).build(),
                ContentProviderOperation.newUpdate(row).withValue("version", 9).withValue("sec_led", 1)
                .withSelection("version=? AND sec_led=0", new String[]{"1"}).withExpectedCount(1).build());
        assertEquals(1, (int) done[2].count);
        assertEquals("9", value("SELECT version FROM raw_contacts"));
        assertEquals("a refused check writes nothing", 1, count("raw_contacts"));
        refused(raw(), ContentProviderOperation.newAssertQuery(row).withValue("version", 1).withExpectedCount(1).build());
        assertEquals(1, count("raw_contacts"));
    }

    @Test
    public void referencesInConditionsAreKept() throws Exception {
        fake.db.execSQL("INSERT INTO raw_contacts(_id, version) VALUES (5, 1)");
        fake.db.execSQL("INSERT INTO data(raw_contact_id, mimetype, data1) VALUES (5, 'phone', '1')");
        ContentProviderResult[] results = apply(raw(), data(0, "phone", "2"), data(0, "name", "x"),
                ContentProviderOperation.newDelete(DATA).withSelection("raw_contact_id=? AND mimetype=? AND sec_led=0",
                        new String[]{null, "phone"}).withSelectionBackReference(0, 0).build(),
                ContentProviderOperation.newUpdate(RAW).withSelection("sec_led=0 AND _id=?", new String[1])
                        .withSelectionBackReference(0, 0).withValueBackReference("version", 0).withValue("sec_x", 1).build());
        assertEquals(1, (int) results[3].count);
        assertEquals("1", value("SELECT data1 FROM data WHERE mimetype='phone'"));
        long id = ContentUris.parseId(results[0].uri);
        assertEquals(String.valueOf(id), value("SELECT version FROM raw_contacts WHERE _id=" + id));
        assertEquals("1", value("SELECT version FROM raw_contacts WHERE _id=5"));
        assertEquals(1, fake.committed);
    }

    @Test
    public void aBatchWithPausesIsSentOnce() throws Exception {
        apply(raw(), data(0, "name", "x"), ContentProviderOperation.newUpdate(DATA).withValue("data1", "y")
                .withSelection("mimetype='name' AND sec_other=0", null).withYieldAllowed(true).build());
        assertEquals(1, fake.batches);
        assertTrue(fake.yields);
        assertEquals("y", value("SELECT data1 FROM data"));
        assertEquals(1, count("raw_contacts"));
    }

    @Test
    public void anUnknownPathChangesNothingElse() throws Exception {
        ContentProviderResult[] results = apply(raw(),
                ContentProviderOperation.newDelete(Uri.parse("content://com.android.contacts/sec_cards/4")).build());
        assertEquals(0, (int) results[1].count);
        assertEquals(1, count("raw_contacts"));
    }

    @Test
    public void aColumnOneTableLacksIsStillReadFromAnother() {
        fake.db.execSQL("INSERT INTO contacts(_id, label) VALUES (1, 'kept')");
        fake.db.execSQL("INSERT INTO raw_contacts(_id, version) VALUES (1, 1)");
        fake.db.execSQL("INSERT INTO data(raw_contact_id, mimetype, data1) VALUES (1, 'phone', '1')");
        try (Cursor c = ProviderCalls.query(r, Uri.withAppendedPath(CONTACTS, "1/data"), new String[]{"data1", "label"}, null, null, null)) {
            assertTrue(c.moveToFirst());
            assertNull(c.getString(1));
        }
        try (Cursor c = ProviderCalls.query(r, CONTACTS, new String[]{"_id", "label"}, null, null, null)) {
            assertTrue(c.moveToFirst());
            assertEquals("kept", c.getString(1));
        }
    }

    @Test
    public void manyUnknownColumnsAreAllLeftOut() {
        fake.db.execSQL("INSERT INTO contacts(_id, label) VALUES (1, 'kept')");
        String[] projection = new String[42];
        projection[0] = "_id";
        projection[41] = "label";
        for (int i = 1; i < 41; i++) projection[i] = "sec_" + i;
        try (Cursor c = ProviderCalls.query(r, CONTACTS, projection, null, null, null)) {
            assertNotNull(c);
            assertTrue(c.moveToFirst());
            assertEquals("kept", c.getString(41));
        }
    }

    @Test
    public void textIsCopiedFromItsOwnColumn() {
        fake.db.execSQL("INSERT INTO contacts(_id, label) VALUES (1, 'kept')");
        try (Cursor c = ProviderCalls.query(r, CONTACTS, new String[]{"sec_a", "label", "_id"}, null, null, null)) {
            assertTrue(c.moveToFirst());
            CharArrayBuffer buffer = new CharArrayBuffer(1);
            c.copyStringToBuffer(1, buffer);
            assertEquals("kept", new String(buffer.data, 0, buffer.sizeCopied));
            c.copyStringToBuffer(0, buffer);
            assertEquals(0, buffer.sizeCopied);
        }
    }

    public static class Fake extends ContentProvider {
        SQLiteDatabase db;
        int batches;
        int committed;
        boolean yields;

        @Override
        public boolean onCreate() {
            db = SQLiteDatabase.create(null);
            db.execSQL("CREATE TABLE raw_contacts(_id INTEGER PRIMARY KEY AUTOINCREMENT, account_name TEXT, account_type TEXT,"
                    + " data_set TEXT, version INTEGER)");
            db.execSQL("CREATE TABLE data(_id INTEGER PRIMARY KEY AUTOINCREMENT, raw_contact_id INTEGER NOT NULL,"
                    + " mimetype TEXT NOT NULL, data1 TEXT)");
            db.execSQL("CREATE TABLE contacts(_id INTEGER PRIMARY KEY, label TEXT)");
            db.execSQL("CREATE TABLE groups(_id INTEGER PRIMARY KEY, title TEXT, account_name TEXT, account_type TEXT)");
            return true;
        }

        private static String table(Uri uri) {
            List<String> p = uri.getPathSegments();
            if (p.size() == 3 && "data".equals(p.get(2))) return "data";
            switch (p.get(0)) {
                case "raw_contacts": case "data": case "contacts": case "groups": return p.get(0);
            }
            throw new UnsupportedOperationException("URI: " + uri + ", calling user: test");
        }

        private static String where(Uri uri, String selection) {
            List<String> p = uri.getPathSegments();
            if (p.size() < 2) return selection;
            String id = (p.size() == 3 ? "raw_contact_id=" : "_id=") + Long.parseLong(p.get(1));
            return selection == null ? id : id + " AND (" + selection + ")";
        }

        @Override
        public ContentProviderResult[] applyBatch(ArrayList<ContentProviderOperation> ops)
                throws OperationApplicationException {
            batches++;
            int run = 0;
            for (ContentProviderOperation op : ops) {
                yields |= op.isYieldAllowed();
                if (++run > 500) throw new OperationApplicationException("Too many content provider operations between yield points.");
            }
            db.beginTransaction();
            try {
                ContentProviderResult[] results = super.applyBatch(ops);
                db.setTransactionSuccessful();
                committed++;
                return results;
            } finally {
                db.endTransaction();
            }
        }

        @Override
        public Cursor query(Uri uri, String[] projection, String selection, String[] args, String sort) {
            return db.query(table(uri), projection, where(uri, selection), args, null, null, sort);
        }

        @Override
        public String getType(Uri uri) {
            return null;
        }

        @Override
        public Uri insert(Uri uri, ContentValues values) {
            return ContentUris.withAppendedId(uri, db.insertOrThrow(table(uri), "_id", values));
        }

        @Override
        public int delete(Uri uri, String selection, String[] args) {
            return db.delete(table(uri), where(uri, selection), args);
        }

        @Override
        public int update(Uri uri, ContentValues values, String selection, String[] args) {
            return db.update(table(uri), values, where(uri, selection), args);
        }
    }
}
