package org.ungoogled.samsunggoodlock;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import android.app.Application;
import android.content.pm.PackageInfo;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;
import org.ungoogled.samsungsystem.Renamed;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = {33, 35}, manifest = Config.NONE)
public class ModulesTest {
    enum State { NEW, DEPLOYED }

    static final class Module {
        final String a;

        Module(String name) {
            a = name;
        }
    }

    /** A store entry, shaped like Good Lock's. */
    static final class Entry {
        final String a, b, c, d, e;
        final Integer f;
        final long g;
        final String h, i;
        final Boolean j;
        final State k;

        Entry(String a, String b, String c, String d, String e, Integer f, long g, String h, String i, Boolean j, State k) {
            this.a = a; this.b = b; this.c = c; this.d = d; this.e = e;
            this.f = f; this.g = g; this.h = h; this.i = i; this.j = j; this.k = k;
        }
    }

    private final Application app = RuntimeEnvironment.getApplication();
    private final List<Module> modules = Arrays.asList(new Module("com.samsung.android.app.homestar"),
            new Module("com.samsung.android.example.installed"), new Module("com.samsung.android.example.offered"));
    private final List<Entry> store = Arrays.asList(new Entry("1", "Offered", "com.samsung.android.example.offered", "icon",
            "9.0", 900, 5L, "", null, true, State.NEW));

    @Before public void setUp() throws Exception {
        Renamed.put(App.class, "context", app);
        install("com.samsung.android.example.installed");
    }

    private void install(String name) {
        PackageInfo info = new PackageInfo();
        info.packageName = name;
        info.versionName = "1.0";
        Shadows.shadowOf(app.getPackageManager()).installPackage(info);
    }

    @Test public void offOneUiOnlyWhatWorksThere() {
        List<Object> kept = Modules.keep(modules);
        assertEquals(modules.subList(0, 2), kept);
        List<Object> entries = Modules.store(kept, store, Entry.class);
        assertEquals(2, entries.size());
        assertEquals("1.0", ((Entry) entries.get(1)).e);
        assertEquals(State.DEPLOYED, ((Entry) entries.get(1)).k);
    }

    @Test public void withTheGalaxyStoreGoodLockKeepsItsOwnWay() {
        install("com.sec.android.app.samsungapps");
        List<Object> kept = Modules.keep(modules);
        assertEquals(modules, kept);
        assertEquals(store, Modules.store(kept, store, Entry.class));
        assertEquals(new ArrayList<>(), Modules.store(kept, new ArrayList<>(), Entry.class));
        assertNull(Modules.store(kept, null, Entry.class));
        assertNull(Modules.keep(null));
    }
}
