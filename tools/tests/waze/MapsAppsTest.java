package org.ungoogled.waze;

import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;

import android.app.Application;
import android.app.PendingIntent;
import android.content.Intent;
import android.os.Looper;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

import java.util.Collections;
import java.util.List;

/** A Maps signed with another key (a root mount install): asks, is allowed by hand, and can be stopped. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = {33, 35}, manifest = Config.NONE)
public class MapsAppsTest {
    private Application app;

    @Before public void init() throws Exception {
        app = RuntimeEnvironment.getApplication();
        Phone.restart(Bridge.class, "last", "lastKey", "lastSentAt", "beating");
        Phone.restart(Customization.class, "app");
        Phone.signSelf(app);
        Phone.install(app, Phone.STRANGER, Phone.OTHER_KEY, 1);
        Bridge.init(app);
        ask();
        Phone.sent(app, Bridge.ACTION);
    }

    private void ask() {
        app.sendBroadcast(new Intent(Bridge.ACTION_REQUEST).putExtra("from", Phone.STRANGER));
        shadowOf(Looper.getMainLooper()).idle();
    }

    private void allow() {
        MapsApps.allow(app, Phone.STRANGER);
        Bridge.allowed(Phone.STRANGER);
    }

    @Test public void allowedByHand() {
        assertEquals(Collections.singletonList(Phone.STRANGER), MapsApps.listed(app));
        allow();
        List<Intent> first = Phone.sent(app, Bridge.ACTION);
        assertEquals(1, first.size());
        assertEquals(Phone.STRANGER, first.get(0).getPackage());
        assertEquals(app.getPackageName(),
                ((PendingIntent) first.get(0).getParcelableExtra("proof")).getCreatorPackage());
        assertEquals("listed, so it can be stopped", Collections.singletonList(Phone.STRANGER), MapsApps.listed(app));

        Bridge.forget(Phone.STRANGER);
        List<Intent> last = Phone.sent(app, Bridge.ACTION);
        assertEquals(1, last.size());
        assertEquals(0, last.get(0).getIntArrayExtra("type").length);
        Phone.pass(3);
        ask();
        assertTrue(Phone.sent(app, Bridge.ACTION).isEmpty());
    }

    @Test public void anotherKeyUnderTheSameNameIsNotAllowed() throws Exception {
        allow();
        Phone.sent(app, Bridge.ACTION);
        Phone.install(app, Phone.STRANGER, "0c03", 1);
        ask();
        Bridge.alerts(Update.of("a"));
        assertTrue(Phone.sent(app, Bridge.ACTION).isEmpty());
        assertFalse(MapsApps.trusted(app, Phone.STRANGER));
    }

    @Test public void manyFalseNamesDoNotPushMapsOut() {
        for (int i = 0; i < 50; i++) MapsApps.asked(app, "org.example.x" + i);
        assertTrue(MapsApps.listed(app).size() <= 4);
        MapsApps.asked(app, Phone.STRANGER);
        assertTrue(MapsApps.listed(app).contains(Phone.STRANGER));
    }
}
