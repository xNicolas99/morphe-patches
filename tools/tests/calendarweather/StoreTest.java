package org.ungoogled.honorweather;

import android.content.ContentResolver;
import android.content.Context;
import android.content.SharedPreferences;
import java.lang.reflect.Method;
import java.net.URL;
import java.net.URLClassLoader;
import org.json.JSONObject;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

import static org.junit.Assert.*;

/** What Honor Weather's stand-ins keep on the phone. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = {33, 35}, manifest = Config.NONE)
public class StoreTest {
    private Context context;
    private ContentResolver resolver;

    @Before public void init() throws Exception {
        context = RuntimeEnvironment.getApplication();
        resolver = context.getContentResolver();
        forget();
    }

    @After public void forget() throws Exception {
        for (String field : new String[] {"directory", "former"}) {
            java.lang.reflect.Field f = MagicSettings.class.getDeclaredField(field);
            f.setAccessible(true);
            f.set(null, null);
        }
    }

    private SharedPreferences former() {
        return context.createDeviceProtectedStorageContext().getSharedPreferences("magic_settings", 0);
    }

    @Test public void formerValuesAreTakenOverOnce() throws Exception {
        former().edit().putString("secure/state", "2").putString("system/empty", "").commit();
        assertEquals(2, MagicSettings.secureGetInt(resolver, "state", -1));
        assertEquals("", MagicSettings.systemGetString(resolver, "empty"));
        assertTrue(MagicSettings.securePutInt(resolver, "state", 3));
        assertTrue(MagicSettings.systemPutString(resolver, "empty", null));
        forget();
        assertEquals(3, MagicSettings.secureGetInt(resolver, "state", -1));
        assertNull(MagicSettings.systemGetString(resolver, "empty"));
        assertEquals("2", former().getString("secure/state", null));
    }

    @Test public void processesSeeAndKeepEachOthersValues() throws Exception {
        // A second copy of the class has its own statics, as in another process.
        URL here = new java.io.File(System.getProperty("java.class.path").split(java.io.File.pathSeparator)[0]).toURI().toURL();
        Class<?> other;
        try (URLClassLoader loader = new URLClassLoader(new URL[] {here}, MagicSettings.class.getClassLoader()) {
            @Override
            protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
                if (!name.startsWith("org.ungoogled.honorweather.")) return super.loadClass(name, resolve);
                Class<?> known = findLoadedClass(name);
                return known != null ? known : findClass(name);
            }
        }) {
            other = loader.loadClass(MagicSettings.class.getName());
            other.getMethods();
        }
        assertNotSame(MagicSettings.class, other);
        Method get = other.getMethod("secureGetString", ContentResolver.class, String.class);
        Method put = other.getMethod("securePutString", ContentResolver.class, String.class, String.class);
        assertNull(get.invoke(null, resolver, "a"));
        MagicSettings.securePutString(resolver, "a", "1");
        assertEquals("1", get.invoke(null, resolver, "a"));
        put.invoke(null, resolver, "b", "2");
        MagicSettings.securePutString(resolver, "c", "3");
        assertEquals("2", MagicSettings.secureGetString(resolver, "b"));
        assertEquals("1", MagicSettings.secureGetString(resolver, "a"));
    }

    private static JSONObject place(String name) throws Exception {
        return new JSONObject().put("LocalizedName", name);
    }

    @Test public void manySearchesDoNotForgetThePlacesInUse() throws Exception {
        SharedPreferences store = context.getSharedPreferences("openmeteo_places", 0);
        store.edit().putString(Places.key(10, 10), place("From before").toString()).commit();
        Places.remember(Places.key(20, 20), place("Opened"));
        assertEquals("Opened", Places.named(20, 20).getString("LocalizedName"));
        SharedPreferences.Editor old = store.edit();
        for (int i = 0; i < 400; i++) old.putString(Places.key(-50, i / 10.0), place("Old").put("unused", 1000).toString());
        old.commit();
        Places.remember(Places.key(30, 30), place("Found"));
        Places.remember(Places.key(40, 40), place("Found too"));
        assertTrue(store.getAll().size() < 10);
        for (double[] p : new double[][] {{10, 10}, {20, 20}, {30, 30}, {40, 40}}) assertNotNull(Places.named(p[0], p[1]));
    }
}
