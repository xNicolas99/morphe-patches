package org.ungoogled.samsungonehand;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import android.app.Application;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;
import org.ungoogled.samsungsystem.Renamed;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = {33, 35}, manifest = Config.NONE)
public class OneHandTest {
    private static final String STOCK = "com.samsung.android.sidegesturepad";

    private static Intent restart(String pkg) {
        Application app = RuntimeEnvironment.getApplication();
        app.getSharedPreferences("sidegesturepad_prefs", Context.MODE_PRIVATE).edit().putBoolean("sidegesturepad_enabled", true).commit();
        OneHand.restartGestures(new Renamed(app, pkg));
        return Shadows.shadowOf(app).getNextStartedService();
    }

    @Test public void restartsItsOwnService() {
        for (String pkg : new String[] {STOCK, "org.ungoogled.sidegesturepad"}) {
            Intent intent = restart(pkg);
            // The class does not move with the package.
            assertEquals(new ComponentName(pkg, STOCK + ".SGPService"), intent.getComponent());
            assertEquals("restart", intent.getStringExtra("option"));
        }
    }

    @Test public void switchedOffStaysOff() {
        Application app = RuntimeEnvironment.getApplication();
        OneHand.restartGestures(new Renamed(app, STOCK));
        assertNull(Shadows.shadowOf(app).getNextStartedService());
    }
}
