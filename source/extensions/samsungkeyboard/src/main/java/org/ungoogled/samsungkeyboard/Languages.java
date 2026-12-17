package org.ungoogled.samsungkeyboard;

import android.content.SharedPreferences;
import android.os.Build;

/** UI choices only. Neither hook registers a model or writes language preferences. */
public final class Languages {
    private static final String WAITING = "NEED_TO_DOWNLOAD_SELECTED_LANGUAGES";

    /** Japanese, Chinese (Hong Kong, China, Taiwan), Cantonese and Hokkien require conversion dictionaries. */
    private static final int[] NEED_DICTIONARY = {
            0x00460000, 0x00470010, 0x00470011, 0x00470012, 0x03520000, 0x03520010, 0x03530000, 0x03530012,
    };

    private Languages() {
    }

    /** Only wired by the explicit layout-only patch. Preserve unknown rows and conversion languages. */
    public static boolean preloaded(Object language, boolean preloaded) {
        if (preloaded || language == null) return preloaded;
        try {
            int id = (Integer) language.getClass().getMethod("getId").invoke(language);
            if (id <= 0) return false;
            for (int needs : NEED_DICTIONARY) {
                if (id == needs) return false;
            }
            return true;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            return false;
        }
    }

    /** Legacy prompt filter, opt-in. The manufacturer's name is not a test of server availability. */
    public static String waiting(SharedPreferences prefs, String key, String fallback) {
        if (WAITING.equals(key) && !"samsung".equalsIgnoreCase(Build.MANUFACTURER)) return fallback;
        return prefs.getString(key, fallback);
    }
}
