package org.ungoogled.samsungclone;

import android.content.Context;
import android.content.pm.PackageManager;
import android.os.SystemClock;

import java.util.concurrent.ConcurrentHashMap;

/**
 * Names of a sibling app (Samsung Phone and Samsung Contacts open each other's screens and providers) in a renamed
 * copy: the renamed sibling's where it is installed and signed like this app (a clone pair made with the same key),
 * Samsung's own otherwise. The patch replaces each such name in the app with a generated method of this class that
 * calls pick.
 */
public final class Siblings {
    /** Only cache misses. An installed sibling can be removed or replaced while this process is alive. */
    private static final ConcurrentHashMap<String, Long> MISSING_SINCE = new ConcurrentHashMap<>();
    private static final long RECHECK_MS = 15_000;

    private Siblings() {
    }

    /** [clone] where [clonePackage] is installed and signed like this app, else [stock]. Never throws. */
    public static String pick(String stock, String clone, String clonePackage) {
        try {
            return installed(clonePackage) ? clone : stock;
        } catch (Throwable t) {
            return stock;
        }
    }

    private static boolean installed(String pkg) {
        Long missing = MISSING_SINCE.get(pkg);
        long now = SystemClock.elapsedRealtime();
        if (missing != null && now - missing < RECHECK_MS) return false;
        Context context = context();
        // Too early in start-up to ask: Samsung's own, without remembering it.
        if (context == null) return false;
        PackageManager pm = context.getPackageManager();
        // checkSignatures also returns SIGNATURE_UNKNOWN_PACKAGE for an uninstalled package.
        if (pm.checkSignatures(context.getPackageName(), pkg) == PackageManager.SIGNATURE_MATCH) {
            MISSING_SINCE.remove(pkg);
            return true;
        }
        MISSING_SINCE.put(pkg, now);
        return false;
    }

    private static volatile Context app;

    private static Context context() {
        Context c = app;
        if (c != null) return c;
        try {
            Object application = Class.forName("android.app.ActivityThread").getMethod("currentApplication").invoke(null);
            if (application instanceof Context) {
                c = (Context) application;
                app = c;
            }
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            // Not yet: Samsung's own names for now.
        }
        return c;
    }
}
