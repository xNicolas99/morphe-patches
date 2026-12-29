package org.ungoogled.samsungfinder;

import static org.junit.Assert.assertEquals;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.ungoogled.samsungsystem.Renamed;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = {33, 35}, manifest = Config.NONE)
public class SourcesTest {
    private static final String STOCK = "com.samsung.android.app.galaxyfinder";
    private static final String COPY = "org.ungoogled.galaxyfinder";

    /** Finder's source class, as far as Sources uses it. */
    public static final class Source {
        private final String key;

        Source(String key) {
            this.key = key;
        }

        public String getInformantKey() {
            return key;
        }
    }

    private static void sources(String pkg) throws Exception {
        Renamed.put(App.class, "context", new Renamed(RuntimeEnvironment.getApplication(), pkg));
        assertEquals(pkg + "/settings", Sources.key(pkg, pkg + ".ungoogled.settings"));
        assertEquals(pkg + "/files", Sources.key(pkg, pkg + ".ungoogled.files"));
        assertEquals("com.android.settings.intelligence", Sources.policy(pkg + "/settings"));
        assertEquals("com.android.systemui", Sources.policy(pkg + "/files"));
        List<Source> all = new ArrayList<>(Arrays.asList(new Source(pkg + "/branch"), new Source(pkg + "/settings"),
                new Source("com.spotify.music/api"), new Source("org.example")));
        Sources.dropOnline(all);
        assertEquals(2, all.size());
        assertEquals(pkg + "/settings", all.get(0).getInformantKey());
    }

    @Test public void stockName() throws Exception {
        sources(STOCK);
    }

    @Test public void renamedCopy() throws Exception {
        sources(COPY);
        // A key Finder's code carries as a literal keeps the stock name.
        List<Source> all = new ArrayList<>(Arrays.asList(new Source(STOCK + "/branch")));
        Sources.dropOnline(all);
        assertEquals(0, all.size());
    }

    @Test public void otherAppsKeepTheirKey() throws Exception {
        Renamed.put(App.class, "context", new Renamed(RuntimeEnvironment.getApplication(), COPY));
        assertEquals("org.example", Sources.key("org.example", "org.example.search"));
        assertEquals("org.example", Sources.key("org.example", null));
        assertEquals("org.example/settings", Sources.policy("org.example/settings"));
        assertEquals("com.samsung.android.app.contacts", Sources.policy("com.android.contacts"));
    }
}
