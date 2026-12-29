package org.ungoogled.samsungcalendar;

import android.content.ContentProvider;
import android.content.ContentProviderOperation;
import android.content.ContentProviderResult;
import android.content.ContentResolver;
import android.content.ContentUris;
import android.content.ContentValues;
import android.content.Context;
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
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;

import java.io.File;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.Assert.*;

/**
 * Calendar batches and Samsung's own tables, against a provider with Android's tables only or, as on One UI, Samsung's
 * too. run.sh runs it for Samsung Calendar and for Samsung Email's copy.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = {33, 35}, manifest = Config.NONE)
public class CalendarsTest {
    private static final Uri BASE = Uri.parse("content://com.android.calendar");
    private static final Uri EVENTS = Uri.withAppendedPath(BASE, "events");
    private static final Uri REMINDERS = Uri.withAppendedPath(BASE, "reminders");
    private static final Uri TASKS = Uri.withAppendedPath(BASE, "tasks");

    private Context context;
    private ContentResolver r;
    private Fake fake;

    @Before
    public void init() throws Exception {
        for (String cache : new String[]{"MISSING", "SCHEMAS", "OWN"}) {
            try {
                Field f = Calendars.class.getDeclaredField(cache);
                f.setAccessible(true);
                ((Map<?, ?>) f.get(null)).clear();
            } catch (NoSuchFieldException e) {
                // Not in this version.
            }
        }
        context = RuntimeEnvironment.getApplication();
        r = context.getContentResolver();
        closeTables();
        start(false);
    }

    @After
    public void closeTables() throws Exception {
        Field f = SecTables.class.getDeclaredField("db");
        f.setAccessible(true);
        SQLiteDatabase db = (SQLiteDatabase) f.get(null);
        if (db != null) db.close();
        f.set(null, null);
        if (fake != null) fake.db.close();
    }

    private void start(boolean samsung) {
        if (fake != null) fake.db.close();
        Fake.samsung = samsung;
        ProviderInfo info = new ProviderInfo();
        info.authority = "com.android.calendar";
        info.packageName = "com.android.providers.calendar";
        info.name = Fake.class.getName();
        fake = Robolectric.buildContentProvider(Fake.class).create(info).get();
        Shadows.shadowOf(context.getPackageManager()).addOrUpdateProvider(info);
    }

    private static ContentProviderOperation event(String title) {
        return ContentProviderOperation.newInsert(EVENTS).withValue("title", title).withValue("calendar_id", 1)
                .withValue("setLunar", 1).withValue("secExtra1", "x").build();
    }

    private static ContentProviderOperation reminder(Integer minutes) {
        return ContentProviderOperation.newInsert(REMINDERS).withValueBackReference("event_id", 0)
                .withValue("minutes", minutes).withValue("sec_alert", 1).build();
    }

    private ContentProviderResult[] apply(ContentProviderOperation... ops) throws Exception {
        ArrayList<ContentProviderOperation> list = new ArrayList<>();
        for (ContentProviderOperation op : ops) list.add(op);
        return Calendars.applyBatch(r, "com.android.calendar", list);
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

    private static ContentValues values(Object... pairs) {
        ContentValues v = new ContentValues();
        for (int i = 0; i < pairs.length; i += 2) {
            Object o = pairs[i + 1];
            String key = (String) pairs[i];
            if (o == null) v.putNull(key);
            else if (o instanceof Integer) v.put(key, (Integer) o);
            else if (o instanceof Long) v.put(key, (Long) o);
            else if (o instanceof Double) v.put(key, (Double) o);
            else v.put(key, (String) o);
        }
        return v;
    }

    private int tasks(String selection, String... args) {
        try (Cursor c = Calendars.query(r, TASKS, new String[]{"_id"}, selection, args, null)) {
            return c.getCount();
        }
    }

    private String task(String column, long id) {
        try (Cursor c = Calendars.query(r, TASKS, new String[]{column}, "_id=" + id, null, null)) {
            return c.moveToFirst() ? c.getString(0) : "no row";
        }
    }

    // Batches

    @Test
    public void anEventIsSavedInOneBatch() throws Exception {
        ContentProviderResult[] results = apply(event("a"), reminder(10));
        assertEquals(1, fake.batches);
        assertEquals(1, count("events"));
        try (Cursor c = fake.db.rawQuery("SELECT event_id FROM reminders", null)) {
            assertTrue(c.moveToFirst());
            assertEquals(ContentUris.parseId(results[0].uri), c.getLong(0));
        }
    }

    @Test
    public void aRefusedReminderLeavesNoHalfEvent() throws Exception {
        refused(event("a"), reminder(null));
        assertEquals(0, count("events"));
        assertEquals(0, count("reminders"));
    }

    @Test
    public void whatOnlyTheProviderWritesIsLeftOut() throws Exception {
        apply(ContentProviderOperation.newInsert(EVENTS).withValue("title", "a").withValue("calendar_id", 1)
                .withValue("lastDate", 5).build(), reminder(10));
        assertEquals(1, count("events"));
        assertEquals(1, count("reminders"));
    }

    @Test
    public void aBatchWithPausesIsSentOnce() throws Exception {
        apply(event("a"), reminder(10), ContentProviderOperation.newUpdate(EVENTS).withValue("title", "b")
                .withSelection("title='a' AND sec_other IS NULL", null).withYieldAllowed(true).build());
        assertEquals(1, fake.batches);
        assertEquals(1, count("events WHERE title='b'"));
    }

    @Test
    public void samsungsTablesAreWrittenOrTakenBackWithTheEvent() throws Exception {
        ContentProviderOperation task = ContentProviderOperation.newInsert(TASKS).withValueBackReference("event", 0)
                .withValue("title", "t").build();
        ContentProviderResult[] results = apply(event("a"), task, reminder(10));
        assertEquals(1, fake.batches);
        assertEquals(1, tasks("event=" + ContentUris.parseId(results[0].uri)));
        // The third operation expects a task that is not there.
        refused(event("b"), task, reminder(10), ContentProviderOperation.newUpdate(TASKS).withValue("title", "u")
                .withSelection("title='none'", null).withExpectedCount(1).build());
        assertEquals(1, count("events"));
        assertEquals(1, count("reminders"));
        assertEquals(1, tasks(null));
    }

    // Column types

    @Test
    public void numbersCompareAsNumbers() {
        Calendars.insert(r, TASKS, values("title", "a", "due", 5L));
        Calendars.insert(r, TASKS, values("title", "b", "due", 10L));
        assertEquals(1, tasks("due=?", "5"));
        assertEquals(1, tasks("due>?", "7"));
        assertEquals(1, tasks("due<?", "7"));
    }

    @Test
    public void aColumnAQueryMadeCountsToo() {
        assertEquals(0, tasks("due>?", "1"));
        Calendars.insert(r, TASKS, values("due", 5L));
        assertEquals(1, tasks("due>?", "1"));
    }

    @Test
    public void textIsNeverChanged() {
        String[] texts = {"007", "+491700000", " 12", "1.0", "1e5", "-0", "12", "99999999999999999999", "Zoë", ""};
        Calendars.insert(r, TASKS, values("mixed", 5L));
        for (String text : texts) {
            long id = ContentUris.parseId(Calendars.insert(r, TASKS, values("title", text, "mixed", text)));
            assertEquals(text, task("title", id));
            assertEquals(text, task("mixed", id));
        }
        assertEquals("5", task("mixed", 1));
        assertEquals(1, Calendars.update(r, TASKS, values("title", "0049"), "_id=1", null));
        assertEquals("0049", task("title", 1));
        assertEquals(texts.length + 1, tasks(null));
    }

    @Test
    public void tablesOfAnEarlierVersionKeepTheirRows() throws Exception {
        File file = context.getDatabasePath("ungoogled_seccalendar.db");
        file.getParentFile().mkdirs();
        SQLiteDatabase old = SQLiteDatabase.openOrCreateDatabase(file, null);
        old.execSQL("CREATE TABLE \"tasks\" (_id INTEGER PRIMARY KEY AUTOINCREMENT)");
        for (String c : new String[]{"title", "due", "code", "note", "part"}) old.execSQL("ALTER TABLE \"tasks\" ADD COLUMN \"" + c + "\"");
        old.insertOrThrow("tasks", null, values("title", "007", "due", 5L, "code", 7L, "note", null, "part", 1.5));
        old.insertOrThrow("tasks", null, values("title", "b", "due", 20L, "code", "007", "note", null, "part", 2L));
        old.insertOrThrow("tasks", null, values("title", "gone"));
        old.execSQL("DELETE FROM tasks WHERE _id=3");
        old.close();
        assertEquals(1, tasks("due>?", "7"));
        assertEquals(1, tasks("part<?", "2"));
        assertEquals(2, tasks(null));
        assertEquals("007", task("title", 1));
        assertEquals("7", task("code", 1));
        assertEquals("007", task("code", 2));
        assertEquals("1.5", task("part", 1));
        assertNull(task("note", 1));
        // A deleted row's id is not given out again.
        assertEquals(4, ContentUris.parseId(Calendars.insert(r, TASKS, values("title", "c"))));
    }

    // Samsung's own provider

    @Test
    public void onOneUiSamsungsTablesAreThePhones() throws Exception {
        start(true);
        fake.db.execSQL("INSERT INTO tasks(title, due) VALUES ('phone', 3)");
        assertEquals(1, tasks(null));
        assertNotNull(Calendars.insert(r, TASKS, values("title", "new", "due", 4L)));
        assertEquals(2, count("tasks"));
    }

    @Test
    public void whatIsKeptPrivatelyStaysInUse() throws Exception {
        Calendars.insert(r, TASKS, values("title", "mine"));
        init();
        start(true);
        fake.db.execSQL("INSERT INTO tasks(title, due) VALUES ('phone', 3)");
        assertEquals("mine", task("title", 1));
        Calendars.insert(r, TASKS, values("title", "second"));
        assertEquals(2, tasks(null));
        assertEquals(1, count("tasks"));
    }

    @Test
    public void aProviderThatRefusesTheTablesLeavesThemPrivate() {
        start(true);
        fake.refuse = true;
        assertEquals(0, tasks(null));
        assertNotNull(Calendars.insert(r, TASKS, values("title", "mine")));
        assertEquals("mine", task("title", 1));
        assertEquals(0, count("tasks"));
    }

    @Test
    public void aProviderThatOnlyLetsReadKeepsNewTasksPrivate() {
        start(true);
        fake.readOnly = true;
        assertEquals(0, tasks(null));
        assertNotNull(Calendars.insert(r, TASKS, values("title", "mine")));
        assertEquals("mine", task("title", 1));
    }

    @Test
    public void textIsCopiedFromItsOwnColumn() {
        fake.db.execSQL("INSERT INTO events(title, calendar_id) VALUES ('kept', 1)");
        try (Cursor c = Calendars.query(r, EVENTS, new String[]{"secExtra1", "setLunar", "title"}, null, null, null)) {
            assertTrue(c.moveToFirst());
            CharArrayBuffer buffer = new CharArrayBuffer(1);
            c.copyStringToBuffer(2, buffer);
            assertEquals("kept", new String(buffer.data, 0, buffer.sizeCopied));
            c.copyStringToBuffer(1, buffer);
            assertEquals("0", new String(buffer.data, 0, buffer.sizeCopied));
        }
    }

    public static class Fake extends ContentProvider {
        static boolean samsung;
        SQLiteDatabase db;
        int batches;
        boolean refuse, readOnly;

        @Override
        public boolean onCreate() {
            db = SQLiteDatabase.create(null);
            db.execSQL("CREATE TABLE events(_id INTEGER PRIMARY KEY AUTOINCREMENT, title TEXT, calendar_id INTEGER NOT NULL,"
                    + " lastDate INTEGER" + (samsung ? ", setLunar INTEGER, secExtra1 TEXT" : "") + ")");
            db.execSQL("CREATE TABLE reminders(_id INTEGER PRIMARY KEY AUTOINCREMENT, event_id INTEGER NOT NULL, minutes INTEGER NOT NULL)");
            db.execSQL("CREATE TABLE calendars(_id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT, account_name TEXT, account_type TEXT)");
            db.execSQL("CREATE TABLE tasks(_id INTEGER PRIMARY KEY AUTOINCREMENT, title TEXT, due INTEGER)");
            return true;
        }

        private String table(Uri uri, boolean write) {
            String first = uri.getPathSegments().get(0);
            if ("tasks".equals(first)) {
                if (!samsung) throw new IllegalArgumentException("Unknown URL " + uri);
                if (refuse || readOnly && write) throw new SecurityException("not for this app");
            }
            return first;
        }

        private static String where(Uri uri, String selection) {
            List<String> p = uri.getPathSegments();
            if (p.size() < 2) return selection;
            String id = "_id=" + Long.parseLong(p.get(1));
            return selection == null ? id : id + " AND (" + selection + ")";
        }

        @Override
        public ContentProviderResult[] applyBatch(ArrayList<ContentProviderOperation> ops)
                throws OperationApplicationException {
            db.beginTransaction();
            try {
                ContentProviderResult[] results = super.applyBatch(ops);
                db.setTransactionSuccessful();
                batches++;
                return results;
            } finally {
                db.endTransaction();
            }
        }

        @Override
        public Cursor query(Uri uri, String[] projection, String selection, String[] args, String sort) {
            return db.query(table(uri, false), projection, where(uri, selection), args, null, null, sort);
        }

        @Override
        public String getType(Uri uri) {
            return null;
        }

        @Override
        public Uri insert(Uri uri, ContentValues values) {
            if (values.containsKey("lastDate")) throw new IllegalArgumentException("Only the provider may write to lastDate");
            return ContentUris.withAppendedId(uri, db.insertOrThrow(table(uri, true), "_id", values));
        }

        @Override
        public int delete(Uri uri, String selection, String[] args) {
            return db.delete(table(uri, true), where(uri, selection), args);
        }

        @Override
        public int update(Uri uri, ContentValues values, String selection, String[] args) {
            return db.update(table(uri, true), values, where(uri, selection), args);
        }
    }
}
