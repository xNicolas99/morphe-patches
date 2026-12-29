package org.ungoogled.waze;

import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.Signature;
import android.content.pm.SigningInfo;

import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

/**
 * Which apps get Waze's alerts: they show roughly where the car is. An app gets them once it asked and is signed
 * with the same key as this Waze -- Maps and Waze patched on one phone are -- or was allowed by hand on the
 * Customization screen (a root mount install keeps its own signature). The name an app gives in its request is
 * only where the list would go: the list is sent to that package alone, so a false name gets the asker nothing.
 * Every send checks again.
 */
final class MapsApps {
    private MapsApps() {}

    private static final String PREFS = "ungoogled_waze_maps";
    /** Verified packages that asked: where a changed list goes. */
    private static final String ASKED = "asked";
    /** Packages that asked and are neither signed like this Waze nor allowed; offered on the Customization screen. */
    private static final String WAITING = "waiting";
    private static final int MAX_WAITING = 4;
    /** + package: the signing certificates the package had when it was allowed ("" while they can't be read). */
    private static final String ALLOWED = "allowed:";
    /** + package: when the Maps that proved its name in a wake-up was installed; it always does from then on. */
    private static final String PROVES = "proves:";
    /** A wake-up's extra: a PendingIntent of Maps' own. Android itself names the package that made it. */
    static final String EXTRA_PROOF = "proof";

    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    private static Set<String> set(Context c, String key) {
        return new TreeSet<>(prefs(c).getStringSet(key, new HashSet<>()));
    }

    /** At most [max] kept: an earlier one makes room, and is back when it asks again. */
    private static void add(Context c, String key, String pkg, int max) {
        Set<String> all = set(c, key);
        if (all.contains(pkg)) return;
        if (all.size() >= max) all.remove(all.iterator().next());
        all.add(pkg);
        prefs(c).edit().putStringSet(key, all).apply();
    }

    private static void remove(Context c, String key, String pkg) {
        Set<String> all = set(c, key);
        if (all.remove(pkg)) prefs(c).edit().putStringSet(key, all).apply();
    }

    /** Signed like this Waze, or allowed by hand and still signed as it was then. */
    static synchronized boolean trusted(Context c, String pkg) {
        if (pkg == null || pkg.isEmpty() || pkg.equals(c.getPackageName())) return false;
        if (c.getPackageManager().checkSignatures(c.getPackageName(), pkg) == PackageManager.SIGNATURE_MATCH) return true;
        String then = prefs(c).getString(ALLOWED + pkg, null);
        if (then == null) return false;
        String now = certificates(c, pkg);
        if (then.isEmpty() && !now.isEmpty()) prefs(c).edit().putString(ALLOWED + pkg, now).apply();
        return then.isEmpty() || then.equals(now);
    }

    /** [pkg] asked for the alerts: true when it may have them, which it then gets as they change too. */
    static synchronized boolean asked(Context c, String pkg) {
        if (pkg == null || pkg.isEmpty() || pkg.equals(c.getPackageName())) return false;
        if (!trusted(c, pkg)) {
            remove(c, ASKED, pkg);
            add(c, WAITING, pkg, MAX_WAITING);
            return false;
        }
        remove(c, WAITING, pkg);
        add(c, ASKED, pkg, Integer.MAX_VALUE);
        return true;
    }

    /** Where a changed list goes now. */
    static synchronized List<String> receivers(Context c) {
        List<String> out = new ArrayList<>();
        for (String pkg : set(c, ASKED)) if (trusted(c, pkg)) out.add(pkg);
        return out;
    }

    /**
     * Whether a wake-up comes from a Maps that may have the alerts. A Maps from before the proof has only its name;
     * that is enough until the installed one has proved itself once, so other apps can't use its name after that.
     */
    @SuppressWarnings("deprecation")
    static synchronized boolean wakes(Context c, Intent in) {
        Object proof = in.getParcelableExtra(EXTRA_PROOF);
        if (proof instanceof PendingIntent) {
            String pkg = ((PendingIntent) proof).getCreatorPackage();
            if (!asked(c, pkg)) return false;
            prefs(c).edit().putLong(PROVES + pkg, installed(c, pkg)).apply();
            return true;
        }
        String pkg = in.getStringExtra("from");
        if (!asked(c, pkg)) return false;
        long proves = prefs(c).getLong(PROVES + pkg, -1);
        return proves < 0 || proves != installed(c, pkg);
    }

    /** Sent with the list: Maps reads from it, through Android, that the list is from this package. */
    static PendingIntent proof(Context c) {
        return PendingIntent.getBroadcast(c, 0, new Intent("org.ungoogled.waze.PROOF").setPackage(c.getPackageName()),
                PendingIntent.FLAG_IMMUTABLE);
    }

    // ---- the Customization screen ---------------------------------------------------------------

    /** The packages the screen lists: waiting to be allowed, and allowed by hand. */
    static synchronized List<String> listed(Context c) {
        Set<String> out = new TreeSet<>();
        for (String key : prefs(c).getAll().keySet()) if (key.startsWith(ALLOWED)) out.add(key.substring(ALLOWED.length()));
        for (String pkg : set(c, WAITING)) if (!trusted(c, pkg)) out.add(pkg);
        return new ArrayList<>(out);
    }

    static synchronized void allow(Context c, String pkg) {
        prefs(c).edit().putString(ALLOWED + pkg, certificates(c, pkg)).commit();
        remove(c, WAITING, pkg);
        add(c, ASKED, pkg, Integer.MAX_VALUE);
    }

    static synchronized void forget(Context c, String pkg) {
        prefs(c).edit().remove(ALLOWED + pkg).commit();
        remove(c, ASKED, pkg);
        remove(c, WAITING, pkg);
    }

    /** "Maps (com.google.android.apps.maps)", or the package alone where Android hides the app from Waze. */
    static String label(Context c, String pkg) {
        try {
            PackageManager pm = c.getPackageManager();
            return pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)) + " (" + pkg + ")";
        } catch (PackageManager.NameNotFoundException e) {
            return pkg;
        }
    }

    // ---- packages -------------------------------------------------------------------------------

    private static long installed(Context c, String pkg) {
        try {
            return c.getPackageManager().getPackageInfo(pkg, 0).firstInstallTime;
        } catch (PackageManager.NameNotFoundException e) {
            return 0;
        }
    }

    /** SHA-256 of each signing certificate, or "" when the package is not installed or not visible. */
    private static String certificates(Context c, String pkg) {
        try {
            PackageInfo info = c.getPackageManager().getPackageInfo(pkg, PackageManager.GET_SIGNING_CERTIFICATES);
            SigningInfo signing = info.signingInfo;
            Signature[] signers = signing == null ? null : signing.getApkContentsSigners();
            if (signers == null || signers.length == 0) return "";
            String[] out = new String[signers.length];
            for (int i = 0; i < signers.length; i++) {
                StringBuilder hex = new StringBuilder();
                for (byte b : MessageDigest.getInstance("SHA-256").digest(signers[i].toByteArray())) {
                    hex.append(Character.forDigit(b >> 4 & 15, 16)).append(Character.forDigit(b & 15, 16));
                }
                out[i] = hex.toString();
            }
            Arrays.sort(out);
            return String.join(",", out);
        } catch (Exception e) {
            return "";
        }
    }
}
