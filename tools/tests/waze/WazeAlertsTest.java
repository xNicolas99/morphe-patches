package org.ungoogled.ui;

import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;

import android.app.Application;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Looper;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.ungoogled.waze.Phone;

import java.lang.reflect.Field;

/** Whose alerts Maps takes. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = {33, 35}, manifest = Config.NONE)
public class WazeAlertsTest {
    private Application app;

    @Before public void init() throws Exception {
        app = RuntimeEnvironment.getApplication();
        Phone.restart(WazeAlerts.class, "receivedAt");
        Phone.signSelf(app);
        WazeAlerts.ON = true;
        field("host").set(null, app);
        app.registerReceiver((BroadcastReceiver) field("RECEIVER").get(null), new IntentFilter(WazeAlerts.ACTION),
                Context.RECEIVER_EXPORTED);
    }

    @After public void done() throws Exception {
        WazeAlerts.ON = false;
        field("host").set(null, null);
    }

    private static Field field(String name) throws Exception {
        Field f = WazeAlerts.class.getDeclaredField(name);
        f.setAccessible(true);
        return f;
    }

    private static Intent list() {
        return new Intent(WazeAlerts.ACTION).putExtra("type", new int[] {1}).putExtra("lat", new int[] {1_000_000})
                .putExtra("lng", new int[] {2_000_000}).putExtra("id", new String[] {"a"});
    }

    /** Whether Maps took [list]. */
    private boolean taken(Intent list) throws Exception {
        field("receivedCount").set(null, 0);
        app.sendBroadcast(list);
        shadowOf(Looper.getMainLooper()).idle();
        return (Integer) field("receivedCount").get(null) == 1;
    }

    private boolean proven(String maker, String named) throws Exception {
        return taken(list().putExtra("from", named).putExtra("proof", Phone.from(app, maker)));
    }

    @Test public void listFromAnyAppIsDropped() throws Exception {
        Phone.install(app, Phone.STRANGER, Phone.OTHER_KEY, 1);
        assertFalse(taken(list()));
        assertFalse(taken(list().putExtra("from", Phone.STRANGER)));
        assertFalse("Waze's name, with no Waze installed", taken(list().putExtra("from", "com.waze")));
        assertFalse(proven(Phone.STRANGER, "com.waze"));
    }

    @Test public void wazeSignedLikeMaps() throws Exception {
        Phone.install(app, Phone.WAZE, Phone.OUR_KEY, 1);
        Phone.addWazeService(app, Phone.WAZE, true);
        assertTrue("an older Waze, by its name", taken(list().putExtra("from", Phone.WAZE)));
        assertTrue(proven(Phone.WAZE, Phone.WAZE));
        assertFalse("the bare name, after Waze proved itself", taken(list().putExtra("from", Phone.WAZE)));
        // An older Waze installed in its place has only its name again.
        Phone.install(app, Phone.WAZE, Phone.OUR_KEY, 2);
        Phone.addWazeService(app, Phone.WAZE, true);
        assertTrue(taken(list().putExtra("from", Phone.WAZE)));
    }

    @Test public void wazeSignedWithAnotherKeyWaitsUntilAllowed() throws Exception {
        Phone.install(app, "com.waze", Phone.OTHER_KEY, 1);
        Phone.addWazeService(app, "com.waze", false);
        assertFalse(proven("com.waze", "com.waze"));
        assertTrue(WazeAlerts.status(), WazeAlerts.status().contains("com.waze is signed with another key"));

        WazeAlerts.allow(app, "com.waze");
        assertTrue(proven("com.waze", "com.waze"));

        Phone.install(app, "com.waze", "0c03", 1);
        Phone.addWazeService(app, "com.waze", false);
        assertFalse("another key under the same name", proven("com.waze", "com.waze"));
    }

    @Test public void trustedWazeIsTheOneStarted() throws Exception {
        Phone.install(app, Phone.STRANGER, Phone.OTHER_KEY, 1);
        Phone.addWazeService(app, Phone.STRANGER, true);
        assertFalse(WazeAlerts.trusted(app, WazeAlerts.wazeService(app).getPackageName()));
        Phone.install(app, Phone.WAZE, Phone.OUR_KEY, 1);
        Phone.addWazeService(app, Phone.WAZE, true);
        assertEquals(Phone.WAZE, WazeAlerts.wazeService(app).getPackageName());
    }
}
