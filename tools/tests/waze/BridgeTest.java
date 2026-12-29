package org.ungoogled.waze;

import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;

import android.app.Application;
import android.content.Intent;
import android.os.Binder;
import android.os.Looper;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

import java.util.List;

/** Who gets Waze's alerts, and when that stops. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = {33, 35}, manifest = Config.NONE, application = BridgeTest.Waze.class)
public class BridgeTest {
    /** Waze's Application, with the start-up method the patch adds. */
    public static class Waze extends Application {
        int starts;
        public void uaInitialize() { starts++; }
    }

    private Waze app;

    @Before public void init() throws Exception {
        app = (Waze) RuntimeEnvironment.getApplication();
        Phone.restart(Bridge.class, "last", "lastKey", "lastSentAt", "beating");
        Phone.restart(Customization.class, "app");
        Phone.signSelf(app);
        Phone.install(app, Phone.MAPS, Phone.OUR_KEY, 1);
        Phone.install(app, Phone.STRANGER, Phone.OTHER_KEY, 1);
        Bridge.init(app);
        lists();
    }

    private void ask(String from) {
        app.sendBroadcast(new Intent(Bridge.ACTION_REQUEST).putExtra("from", from));
        shadowOf(Looper.getMainLooper()).idle();
    }

    private List<Intent> lists() {
        return Phone.sent(app, Bridge.ACTION);
    }

    private static int alerts(Intent list) {
        return list.getIntArrayExtra("type").length;
    }

    private boolean wake(Intent extras) {
        int before = app.starts;
        Bridge.bound(null, new Intent(Bridge.ACTION_WAKE).putExtras(extras));
        shadowOf(Looper.getMainLooper()).idle();
        return app.starts > before;
    }

    @Test public void listGoesOnlyToTheMapsThatAsked() {
        Bridge.alerts(Update.of("a"));
        assertTrue("sent before anyone asked", lists().isEmpty());

        ask(Phone.MAPS);
        List<Intent> answer = lists();
        assertEquals(1, answer.size());
        assertEquals(Phone.MAPS, answer.get(0).getPackage());
        assertEquals(1, alerts(answer.get(0)));
        assertEquals(app.getPackageName(), answer.get(0).getStringExtra("from"));

        Bridge.alerts(Update.of("a", "b"));
        List<Intent> changed = lists();
        assertEquals(1, changed.size());
        assertEquals(Phone.MAPS, changed.get(0).getPackage());
        assertEquals(2, alerts(changed.get(0)));
    }

    @Test public void strangerGetsNothing() {
        Bridge.alerts(Update.of("a"));
        lists();
        ask(Phone.STRANGER);
        ask("org.example.not.installed");
        app.sendBroadcast(new Intent(Bridge.ACTION_REQUEST));
        Bridge.alerts(Update.of("a", "b"));
        Phone.pass(61);
        assertTrue(lists().isEmpty());
        // Nor does its asking keep Maps from being answered.
        ask(Phone.MAPS);
        assertEquals(1, lists().size());
    }

    @Test public void listIsRepeatedEveryMinute() {
        ask(Phone.MAPS);
        Bridge.alerts(Update.of("a"));
        lists();
        Phone.pass(61);
        assertEquals(1, lists().size());
        Phone.pass(60);
        assertEquals(1, lists().size());
    }

    @Test public void switchingOffSendsOneEmptyListAndStops() {
        ask(Phone.MAPS);
        Bridge.alerts(Update.of("a"));
        lists();

        Customization.setForTest("shareAlerts", false);
        List<Intent> last = lists();
        assertEquals(1, last.size());
        assertEquals(0, alerts(last.get(0)));

        Phone.pass(200);
        Bridge.alerts(Update.of("b"));
        ask(Phone.MAPS);
        Phone.pass(200);
        assertTrue("still sharing after the switch went off", lists().isEmpty());
        assertFalse("started while off", wake(new Intent().putExtra("from", Phone.MAPS)));

        // Back on: the list Waze has now, and the minute's repeat with it.
        Customization.setForTest("shareAlerts", true);
        List<Intent> on = lists();
        assertEquals(1, on.size());
        assertEquals("b", on.get(0).getStringArrayExtra("id")[0]);
        Phone.pass(61);
        assertEquals(1, lists().size());
    }

    @Test public void onlyMapsStartsWaze() {
        assertFalse("started for a stranger", wake(new Intent().putExtra("from", Phone.STRANGER)));
        assertFalse(wake(new Intent()));
        assertFalse("another app's proof with Maps' name", wake(new Intent().putExtra("from", Phone.MAPS)
                .putExtra("proof", Phone.from(app, Phone.STRANGER))));
        assertTrue("an older Maps, by its name", wake(new Intent().putExtra("from", Phone.MAPS)));
        assertTrue(wake(new Intent().putExtra("from", Phone.MAPS).putExtra("proof", Phone.from(app, Phone.MAPS))));
        assertFalse("the bare name, after Maps proved itself", wake(new Intent().putExtra("from", Phone.MAPS)));
    }

    @Test public void olderMapsInstalledAgainStartsWaze() throws Exception {
        assertTrue(wake(new Intent().putExtra("proof", Phone.from(app, Phone.MAPS))));
        Phone.install(app, Phone.MAPS, Phone.OUR_KEY, 2);
        assertTrue(wake(new Intent().putExtra("from", Phone.MAPS)));
    }

    @Test public void otherBindsKeepWazesBinder() {
        Binder own = new Binder();
        assertSame(own, Bridge.bound(own, new Intent("com.waze.OTHER")));
        assertNotSame(own, Bridge.bound(own, new Intent(Bridge.ACTION_WAKE)));
    }
}
