package org.ungoogled.samsunggallery;

import android.app.AppOpsManager;
import android.app.Application;
import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Intent;
import android.content.pm.ProviderInfo;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.net.Uri;
import android.os.Bundle;
import android.os.Process;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowEnvironment;

import static org.junit.Assert.*;

/** Gallery's copy of MediaStore when what the app may see changes, which MediaStore's generation does not tell. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = {33, 35}, manifest = Config.NONE)
public class GalleryMirrorTest {
    private static final String SELECTED = "android.permission.READ_MEDIA_VISUAL_USER_SELECTED";
    private static final String[] ALL = {"android.permission.READ_MEDIA_IMAGES", "android.permission.READ_MEDIA_VIDEO"};

    private Application app;
    private Media media;
    private MediaMirror mirror;

    @Before
    public void init() {
        app = RuntimeEnvironment.getApplication();
        ShadowEnvironment.addExternalDir("synthetic");
        Shadows.shadowOf(app.getSystemService(AppOpsManager.class)).setMode("android:manage_external_storage", Process.myUid(),
                app.getPackageName(), AppOpsManager.MODE_ERRORED);
        ProviderInfo info = new ProviderInfo();
        info.authority = "media";
        media = Robolectric.buildContentProvider(Media.class).create(info).get();
        for (int id = 1; id <= 5; id++) media.add(id);
        start();
    }

    @After
    public void close() {
        mirror.shutdown();
        MediaMirror.withDatabase(SQLiteDatabase::close);
        media.db.close();
    }

    /** A new process of Gallery with the copy the last one kept. */
    private void start() {
        if (mirror != null) MediaMirror.withDatabase(SQLiteDatabase::close);
        ProviderInfo info = new ProviderInfo();
        info.authority = app.getPackageName() + ".mediamirror";
        mirror = Robolectric.buildContentProvider(MediaMirror.class).create(info).get();
    }

    private String listed() {
        try (Cursor c = mirror.query(MediaMirror.rawQueryUri(), null, "SELECT group_concat(_id) FROM (SELECT _id FROM files ORDER BY _id)", null, null)) {
            assertNotNull(c);
            assertTrue(c.moveToFirst());
            return c.getString(0);
        }
    }

    private long stamp() {
        try (Cursor c = mirror.query(MediaMirror.rawQueryUri(), null, "SELECT generation_modified FROM local_metadata", null, null)) {
            assertTrue(c.moveToFirst());
            return c.getLong(0);
        }
    }

    @Test
    public void allPhotosAppearWhenTheAccessIsWidened() {
        Shadows.shadowOf(app).grantPermissions(SELECTED);
        media.visible = "_id=2";
        assertEquals("2", listed());
        long before = stamp();
        Shadows.shadowOf(app).grantPermissions(ALL);
        media.visible = "1";
        assertEquals("1,2,3,4,5", listed());
        assertTrue("Gallery sees a change", stamp() > before);
    }

    @Test
    public void allPhotosAppearInANewProcess() {
        Shadows.shadowOf(app).grantPermissions(SELECTED);
        media.visible = "_id=2";
        assertEquals("2", listed());
        Shadows.shadowOf(app).grantPermissions(ALL);
        media.visible = "1";
        start();
        assertEquals("1,2,3,4,5", listed());
    }

    @Test
    public void photosFromBeforeAppearWithTheNextChange() {
        Shadows.shadowOf(app).grantPermissions(SELECTED);
        media.visible = "_id=2";
        assertEquals("2", listed());
        Shadows.shadowOf(app).grantPermissions(ALL);
        media.visible = "1";
        media.add(6);
        assertEquals("1,2,3,4,5,6", listed());
    }

    @Test
    public void anotherSelectionReplacesTheLastOne() {
        Shadows.shadowOf(app).grantPermissions(SELECTED);
        media.visible = "_id=2";
        assertEquals("2", listed());
        media.visible = "_id=4";
        assertEquals("4", listed());
    }

    @Test
    public void anUnchangedLibraryIsNotReadAgain() {
        Shadows.shadowOf(app).grantPermissions(ALL);
        assertEquals("1,2,3,4,5", listed());
        long before = stamp();
        int queries = media.queries;
        assertEquals("1,2,3,4,5", listed());
        assertEquals(queries, media.queries);
        assertEquals(before, stamp());
    }

    public static class Media extends ContentProvider {
        public SQLiteDatabase db;
        public String visible = "1";
        long generation = 10;
        int queries;

        @Override
        public boolean onCreate() {
            db = SQLiteDatabase.create(null);
            db.execSQL("CREATE TABLE files(_id INTEGER PRIMARY KEY, _data TEXT, media_type INTEGER, mime_type TEXT, date_modified INTEGER,"
                    + " date_added INTEGER, datetaken INTEGER, _size INTEGER, generation_modified INTEGER, generation_added INTEGER, volume_name TEXT,"
                    + " bucket_id INTEGER, bucket_display_name TEXT, _display_name TEXT, title TEXT, is_favorite INTEGER, orientation INTEGER,"
                    + " width INTEGER, height INTEGER, duration INTEGER, relative_path TEXT, is_trashed INTEGER, is_pending INTEGER)");
            return true;
        }

        public void add(long id) {
            generation++;
            db.execSQL("INSERT INTO files(_id, _data, media_type, mime_type, generation_modified, volume_name) VALUES (?, ?, 1, 'image/png', ?,"
                    + " 'external_primary')", new Object[]{id, "/synthetic/" + id + ".png", generation});
        }

        @Override
        public Bundle call(String method, String arg, Bundle extras) {
            Bundle out = new Bundle();
            if ("get_version".equals(method)) out.putString(Intent.EXTRA_TEXT, "one");
            if ("get_generation".equals(method)) out.putLong(Intent.EXTRA_INDEX, generation);
            return out;
        }

        @Override
        public Bundle call(String authority, String method, String arg, Bundle extras) {
            return call(method, arg, extras);
        }

        @Override
        public Cursor query(Uri uri, String[] projection, String selection, String[] args, String sort) {
            queries++;
            return db.query("files", projection, "(" + visible + ")" + (selection == null ? "" : " AND (" + selection + ")"),
                    args, null, null, sort);
        }

        @Override
        public String getType(Uri uri) {
            return null;
        }

        @Override
        public Uri insert(Uri uri, ContentValues values) {
            return null;
        }

        @Override
        public int delete(Uri uri, String selection, String[] args) {
            return 0;
        }

        @Override
        public int update(Uri uri, ContentValues values, String selection, String[] args) {
            return 0;
        }
    }
}
