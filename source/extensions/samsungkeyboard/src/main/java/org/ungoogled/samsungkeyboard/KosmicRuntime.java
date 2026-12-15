package org.ungoogled.samsungkeyboard;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.Resources;

import org.ungoogled.honeyboardexport.KosmicPalette;
import java.util.HashMap;
import java.util.Map;
import java.util.WeakHashMap;

/** Samsung's theme page and its IME run in the same process on the supported build. */
public final class KosmicRuntime {
    private KosmicRuntime() {}

    private static final String KEY = "palette";
    private static final Map<Object, Integer> providers = new WeakHashMap<>();
    private static boolean loaded;

    static volatile KosmicProfile profile;

    static SharedPreferences prefs(Context context) {
        // Only appearance settings. It can be read before the first unlock.
        Context storage = context.isDeviceProtectedStorage() ? context : context.createDeviceProtectedStorageContext();
        return storage.getSharedPreferences("honeyboard_kosmic", Context.MODE_PRIVATE);
    }

    static synchronized KosmicPalette current(Context context) {
        int fallback = Kosmic.configuration();
        if (!loaded && fallback != 0) {
            try {
                Kosmic.COLORS = KosmicPalette.load(prefs(context).getInt(KEY, fallback), fallback);
                profile = KosmicProfile.read(prefs(context), new KosmicProfile(Kosmic.COLORS));
                Kosmic.COLORS = profile.palette();
                loaded = true;
            } catch (ClassCastException | IllegalStateException | SecurityException ignored) {
                // Keep the installed defaults if preferences are unavailable.
            }
        }
        return Kosmic.COLORS;
    }

    static int lookup(Context context, int base, KosmicPalette palette) {
        Resources res = context.getResources();
        String name = palette.styleName(res.getResourceEntryName(base));
        if (name == null) return 0;
        return res.getIdentifier(name, "style", res.getResourcePackageName(base));
    }

    /** Substitute the derived style only when constructing/applying the actual keyboard theme.
     * Samsung keeps its original base id, including the distinction between dark and solid dark. */
    public static synchronized int style(Object provider, Context context, int base) {
        try {
            providers.remove(provider);
            if (base == 0 || context == null || provider == null) return base;
            KosmicPalette p = current(context);
            if (p == null) return base;
            int id = lookup(context, base, p);
            if (id == 0) return base;
            providers.put(provider, base);
            return id;
        } catch (RuntimeException | LinkageError ignored) {
            return base;
        }
    }

    // The patch inserts Samsung's verified theme refresh call here.
    public static void refresh(Object provider, int base, boolean reset) {}

    static boolean save(Context context, KosmicPalette palette) {
        return save(context, new KosmicProfile(palette));
    }

    static boolean save(Context context, KosmicProfile input) {
        KosmicProfile snapshot = input.copy();
        KosmicPalette palette = snapshot.palette();
        Map<Object, Integer> active;
        synchronized (KosmicRuntime.class) {
            if (Kosmic.configuration() == 0) return false;
            try {
                prefs(context).edit().putInt(KEY, palette.encoded())
                        .putString("scene." + snapshot.design, snapshot.pack()).apply();
            } catch (RuntimeException ignored) {
                return false;
            }
            loaded = true;
            profile = snapshot;
            Kosmic.COLORS = palette;
            active = new HashMap<>(providers);
        }
        try {
            KosmicMeter.cancelForOtherProfile(context, snapshot);
            KosmicScene.changed(snapshot);
        } catch (RuntimeException ignored) {
            // Device-encrypted theme settings are also usable before first unlock.
        }
        // Reapplying a theme re-enters style(). Never traverse the weak map during that callback.
        for (Map.Entry<Object, Integer> entry : active.entrySet()) {
            try {
                refresh(entry.getKey(), entry.getValue(), true);
            } catch (RuntimeException | LinkageError ignored) {
                // The next creation of the keyboard context still uses the saved choice.
            }
        }
        return true;
    }
}
