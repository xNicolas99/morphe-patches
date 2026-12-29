package org.ungoogled.samsungscreenrecorder;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import android.app.Application;
import android.content.Context;
import android.content.Intent;
import android.media.projection.MediaProjection;

import org.junit.After;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;
import org.robolectric.shadow.api.Shadow;
import org.ungoogled.samsungsystem.Renamed;

import java.util.Arrays;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = {33, 35}, manifest = Config.NONE)
public class ProjectionTest {
    private static final String STOCK = "com.sec.app.screenrecorder";
    private static final String COPY = "org.ungoogled.samsungscreenrecorder";
    private final Application app = RuntimeEnvironment.getApplication();

    @After public void reset() throws Exception {
        Renamed.put(Projection.class, "app", null);
        Renamed.put(Projection.class, "projection", null);
    }

    private boolean asksForMicrophone(String pkg) {
        return Arrays.asList(Projection.missing(new Renamed(app, pkg))).contains("android.permission.RECORD_AUDIO");
    }

    private void sound(String file, String value) {
        app.getSharedPreferences(file, Context.MODE_PRIVATE).edit().putString("record_sound", value).commit();
    }

    @Test public void stockCopyReadsItsSoundSetting() {
        assertEquals(false, asksForMicrophone(STOCK));
        sound(STOCK + "_preferences", "media");
        assertEquals(true, asksForMicrophone(STOCK));
        sound(STOCK + "_preferences", "mute");
        assertEquals(false, asksForMicrophone(STOCK));
    }

    @Test public void renamedCopyReadsItsSoundSetting() {
        sound(COPY + "_preferences", "media");
        assertEquals(true, asksForMicrophone(COPY));
        // Its own file wins over one named after the stock package.
        sound(COPY + "_preferences", "mute");
        sound(STOCK + "_preferences", "media");
        assertEquals(false, asksForMicrophone(COPY));
    }

    @Test public void renamedCopyWithTheStockFileName() {
        sound(STOCK + "_preferences", "media");
        assertEquals(true, asksForMicrophone(COPY));
    }

    private Intent started(String pkg, String action) {
        Projection.startService(new Renamed(app, pkg), new Intent(action).setClassName(pkg, Projection.SERVICE));
        return Shadows.shadowOf(app).getNextStartedActivity();
    }

    @Test public void everyStartAsksForConsent() {
        for (String[] c : new String[][] {{STOCK, STOCK}, {COPY, STOCK}, {COPY, COPY}}) {
            Intent ask = started(c[0], c[1] + ".ACTION_START");
            assertEquals(ConsentActivity.class.getName(), ask.getComponent().getClassName());
            assertNull(Shadows.shadowOf(app).getNextStartedService());
            assertNull(started(c[0], c[1] + ".ACTION_STOP"));
            assertEquals(c[1] + ".ACTION_STOP", Shadows.shadowOf(app).getNextStartedService().getAction());
        }
        assertNull(started(COPY, "org.example.ACTION_START"));
    }

    @Test public void stopUsesTheActionNamesOfTheStart() throws Exception {
        for (String names : new String[] {STOCK, COPY}) {
            Context context = new Renamed(app, COPY);
            started(COPY, names + ".ACTION_START");
            MediaProjection projection = Shadow.newInstanceOf(MediaProjection.class);
            Renamed.put(Projection.class, "app", context);
            Renamed.put(Projection.class, "projection", projection);
            java.lang.reflect.Method stopped = Projection.class.getDeclaredMethod("stopped", MediaProjection.class);
            stopped.setAccessible(true);
            stopped.invoke(null, projection);
            assertEquals(names + ".ACTION_STOP", Shadows.shadowOf(app).getNextStartedService().getAction());
        }
    }
}
