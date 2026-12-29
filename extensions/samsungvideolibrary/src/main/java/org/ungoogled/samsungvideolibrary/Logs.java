package org.ungoogled.samsungvideolibrary;

import android.util.Log;

/**
 * Problems in the log without what they were about: an error's message can carry a whole statement, a search term, an
 * album or a file's path. That detail is only written with debug logging turned on (setprop log.tag.UA DEBUG).
 */
public final class Logs {
    private static final String TAG = "UA";

    private Logs() {
    }

    public static void w(String what, Throwable e) {
        Log.w(TAG, what + ": " + e.getClass().getSimpleName());
        debug(what + ": " + e);
    }

    public static void debug(String detail) {
        if (Log.isLoggable(TAG, Log.DEBUG)) Log.d(TAG, detail);
    }
}
