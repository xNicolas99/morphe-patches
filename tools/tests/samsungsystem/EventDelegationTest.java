package org.ungoogled.samsungroutines;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;

import android.app.Application;
import android.app.PendingIntent;
import android.content.Intent;
import android.content.IntentFilter;
import android.net.Uri;
import android.os.Looper;

import org.json.JSONObject;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowApplication;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Map;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = {33, 35}, manifest = Config.NONE)
public class EventDelegationTest {
    private static final int UPDATE = PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE;
    private static final int LOOKUP = PendingIntent.FLAG_NO_CREATE | PendingIntent.FLAG_IMMUTABLE;
    private final Application app = RuntimeEnvironment.getApplication();
    private final IntentFilter filter = new IntentFilter("org.example.CHANGED");
    private File file;

    @Before public void setUp() throws Exception {
        file = new File(app.getNoBackupFilesDir(), "ungoogled_event_delegation.json");
        restart();
    }

    /** A new engine process: no live receivers, nothing remembered; the file stays. */
    private void restart() throws Exception {
        for (String[] map : new String[][] {{"EventDelegation", "LIVE"}, {"PendingIntents", "RECIPES"}}) {
            java.lang.reflect.Field f = Class.forName("org.ungoogled.samsungroutines." + map[0]).getDeclaredField(map[1]);
            f.setAccessible(true);
            ((Map<?, ?>) f.get(null)).clear();
        }
        for (ShadowApplication.Wrapper w : Shadows.shadowOf(app).getRegisteredReceivers()) {
            if (w.intentFilter.hasAction("org.example.CHANGED")) app.unregisterReceiver(w.broadcastReceiver);
        }
    }

    private static Intent target(String extra) {
        Intent intent = new Intent("org.example.FIRE").setPackage("org.example");
        return extra == null ? intent : intent.putExtra("condition", extra);
    }

    private PendingIntent pending(String extra, int flags) {
        return PendingIntents.getBroadcast(app, 7, target(extra), flags);
    }

    private int stored() throws Exception {
        return file.exists() ? new JSONObject(new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8)).length() : 0;
    }

    /** The condition delivered for one event, or null. */
    private String delivered() {
        Shadows.shadowOf(app).clearBroadcastIntents();
        app.sendBroadcast(new Intent("org.example.CHANGED"));
        Shadows.shadowOf(Looper.getMainLooper()).idle();
        String found = null;
        for (Intent i : Shadows.shadowOf(app).getBroadcastIntents()) {
            if (!"org.example.FIRE".equals(i.getAction())) continue;
            assertNull("delivered twice", found);
            found = String.valueOf(i.getStringExtra("condition"));
        }
        return found;
    }

    @Test public void lookupWithoutExtrasUnregisters() throws Exception {
        EventDelegation.register(app, filter, pending("a", UPDATE));
        assertEquals("a", delivered());
        PendingIntent found = pending(null, LOOKUP);
        assertNotNull(found);
        EventDelegation.unregister(app, filter, found);
        assertEquals(0, stored());
        assertNull(delivered());
    }

    @Test public void unregisteringAfterARestart() throws Exception {
        EventDelegation.register(app, filter, pending("a", UPDATE));
        EventDelegation.register(app, Uri.parse("content://org.example/state"), pending("a", UPDATE));
        restart();
        PendingIntent again = pending("b", UPDATE);
        EventDelegation.unregister(app, filter, again);
        assertEquals(1, stored());
        EventDelegation.unregister(app, Uri.parse("content://org.example/state"), again);
        assertEquals(0, stored());
    }

    @Test public void registeringAgainReplacesTheExtras() throws Exception {
        EventDelegation.register(app, filter, pending("a", UPDATE));
        EventDelegation.register(app, filter, pending("b", UPDATE));
        assertEquals(1, stored());
        assertEquals("b", delivered());
        EventDelegation.register(app, filter, pending("c", PendingIntent.FLAG_CANCEL_CURRENT | PendingIntent.FLAG_IMMUTABLE));
        assertEquals(1, stored());
        assertEquals("c", delivered());
        // The app made the same one anew: the watch must not hold the cancelled one.
        EventDelegation.register(app, filter, pending("c", PendingIntent.FLAG_CANCEL_CURRENT | PendingIntent.FLAG_IMMUTABLE));
        assertEquals("c", delivered());
    }

    @Test public void lookupKeepsHowItWasMade() throws Exception {
        pending("a", UPDATE);
        EventDelegation.register(app, filter, pending(null, LOOKUP));
        restart();
        EventDelegation.sync(app);
        assertEquals("a", delivered());
    }

    @Test public void differentTargetsStaySeparate() throws Exception {
        PendingIntent first = pending("a", UPDATE);
        PendingIntent code = PendingIntents.getBroadcast(app, 8, target("a"), UPDATE);
        PendingIntent mutable = PendingIntents.getBroadcast(app, 7, target("a"), PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_MUTABLE);
        PendingIntent data = PendingIntents.getBroadcast(app, 7, target("a").setData(Uri.parse("x:1")), UPDATE);
        PendingIntent service = PendingIntents.getService(app, 7, target("a"), UPDATE);
        for (PendingIntent pi : new PendingIntent[] {first, code, mutable, data, service}) EventDelegation.register(app, filter, pi);
        assertEquals(5, stored());
        EventDelegation.unregister(app, filter, code);
        assertEquals(4, stored());
    }

    /** The file of the versions before: the whole recipe in the key, one entry per set of extras. */
    @Test public void olderFilesAreTakenOver() throws Exception {
        EventDelegation.register(app, filter, pending("a", UPDATE));
        JSONObject now = new JSONObject(new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8));
        JSONObject entry = now.getJSONObject(now.keys().next());
        JSONObject old = new JSONObject();
        for (String extra : new String[] {"a", "b"}) {
            String recipe = "broadcast|7|" + UPDATE + "|" + target(extra).toUri(Intent.URI_INTENT_SCHEME);
            JSONObject e = new JSONObject().put("kind", "filter").put("filter", entry.getJSONObject("filter")).put("pi", recipe);
            old.put("filter\n" + e.getJSONObject("filter") + "\n" + recipe, e);
        }
        Uri uri = Uri.parse("content://org.example/state");
        String other = "broadcast|9|" + UPDATE + "|" + target("u").toUri(Intent.URI_INTENT_SCHEME);
        old.put("uri\n" + uri + "\n" + other, new JSONObject().put("kind", "uri").put("uri", uri.toString()).put("pi", other));
        Files.write(file.toPath(), old.toString().getBytes(StandardCharsets.UTF_8));
        restart();
        EventDelegation.sync(app);
        assertEquals("b", delivered());
        EventDelegation.unregister(app, filter, pending(null, LOOKUP));
        assertEquals("the other watch stays", 1, stored());
        assertNull(delivered());
        EventDelegation.unregister(app, uri, PendingIntents.getBroadcast(app, 9, target("u"), UPDATE));
        assertEquals(0, stored());
    }
}
