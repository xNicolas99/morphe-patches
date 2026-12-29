package org.ungoogled.xiaomicalendar;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.Application;
import android.database.CharArrayBuffer;
import android.database.MatrixCursor;
import android.os.Bundle;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.Shadows;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowAlertDialog;

import static org.junit.Assert.*;

/** The home screen's permission request and server question. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = {33, 35}, manifest = Config.NONE)
public class PermissionsTest {
    private static final int REQUEST = 0x5ca1;
    private static final String READ = "android.permission.READ_CALENDAR", WRITE = "android.permission.WRITE_CALENDAR",
        NOTIFY = "android.permission.POST_NOTIFICATIONS";
    private Application app;
    private ActivityController<Home> controller;

    /** Stands for Calendar's home screen with the patch's two calls. */
    public static class Home extends Activity {
        static int created;

        @Override
        protected void onCreate(Bundle state) {
            super.onCreate(state);
            created++;
            Permissions.ask(this);
        }
    }

    @Before public void init() {
        app = RuntimeEnvironment.getApplication();
        app.getSharedPreferences("com.android.calendar_preferences", 0).edit().putBoolean("key_internet_notice_cancelled", true).commit();
        Home.created = 0;
        ShadowAlertDialog.reset();
        controller = Robolectric.buildActivity(Home.class);
    }

    private String[] requested() {
        org.robolectric.shadows.ShadowActivity.PermissionsRequest request = Shadows.shadowOf(controller.get()).getLastRequestedPermission();
        return request == null ? null : request.requestedPermissions;
    }

    @Test public void deniedNotificationsDoNotReloadTheScreenForEver() {
        Shadows.shadowOf(app).grantPermissions(READ, WRITE);
        controller.setup();
        assertArrayEquals(new String[] {NOTIFY}, requested());
        Permissions.onResult(controller.get(), REQUEST);
        Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
        assertEquals(1, Home.created);
        // Not asked at each start either.
        controller = Robolectric.buildActivity(Home.class).setup();
        assertNull(requested());
    }

    @Test public void grantedCalendarReloadsOnce() {
        controller.setup();
        assertArrayEquals(new String[] {READ, WRITE, NOTIFY}, requested());
        Shadows.shadowOf(app).grantPermissions(READ, WRITE);
        Permissions.onResult(controller.get(), REQUEST);
        Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
        assertEquals(2, Home.created);
        Permissions.onResult(controller.get(), REQUEST);
        Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
        assertEquals(2, Home.created);
    }

    @Test public void serverQuestionComesBackAfterItsScreenWentAway() {
        app.getSharedPreferences("com.android.calendar_preferences", 0).edit().clear().commit();
        Shadows.shadowOf(app).grantPermissions(READ, WRITE, NOTIFY);
        controller.setup();
        AlertDialog first = ShadowAlertDialog.getLatestAlertDialog();
        assertNotNull(first);
        // One question at a time.
        Consent.ask(controller.get(), null);
        assertSame(first, ShadowAlertDialog.getLatestAlertDialog());
        controller.pause().stop().destroy();
        Robolectric.buildActivity(Home.class).setup();
        assertNotSame(first, ShadowAlertDialog.getLatestAlertDialog());
    }

    @Test public void textIsCopiedFromTheRightColumn() {
        MatrixCursor inner = new MatrixCursor(new String[] {"_id", "title"});
        inner.addRow(new Object[] {1, "meeting"});
        Columns columns = new Columns(inner, new String[] {"title", "absent"});
        columns.moveToFirst();
        CharArrayBuffer buffer = new CharArrayBuffer(16);
        columns.copyStringToBuffer(0, buffer);
        assertEquals("meeting", new String(buffer.data, 0, buffer.sizeCopied));
        columns.copyStringToBuffer(1, buffer);
        assertEquals(0, buffer.sizeCopied);
        columns.close();
    }
}
