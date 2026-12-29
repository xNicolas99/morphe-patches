package org.ungoogled.nothinglauncher;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import android.app.Activity;
import android.os.Handler;
import android.os.Looper;

import org.junit.After;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.ungoogled.samsungsystem.Renamed;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = {33, 35}, manifest = Config.NONE)
public class MembersTest {
    private static final String HANDLER = "Landroid/app/Activity;->getMainThreadHandler()Landroid/os/Handler;";

    /** A phone whose Android has the member but refuses it to an installed app. */
    public static class Refusing extends Activity {
        public Handler getMainThreadHandler() {
            throw new SecurityException("system only");
        }
    }

    @After public void reset() throws Exception {
        Renamed.put(Fallbacks.class, "olderLauncher3", null);
    }

    @Test public void refusedMemberGetsThePortsAnswer() throws Exception {
        Activity activity = Robolectric.buildActivity(Refusing.class).get();
        Renamed.put(Fallbacks.class, "olderLauncher3", true);
        assertEquals(Looper.getMainLooper(), ((Handler) Members.call(activity, HANDLER, null)).getLooper());
        // Without an answer of the port's own: absent, as before.
        Renamed.put(Fallbacks.class, "olderLauncher3", false);
        assertNull(Members.call(activity, HANDLER, null));
    }
}
