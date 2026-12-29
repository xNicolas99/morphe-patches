package org.ungoogled.waze;

import static org.robolectric.Shadows.shadowOf;

import android.app.Application;
import android.app.PendingIntent;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.ServiceInfo;
import android.content.pm.Signature;
import android.content.pm.SigningInfo;
import android.os.Looper;

import org.robolectric.shadow.api.Shadow;
import org.robolectric.shadows.ShadowPackageManager;

import java.lang.reflect.Field;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

/** The apps on the made-up phone, and what this one broadcast. All names, keys and places are invented. */
public final class Phone {
    private Phone() {}

    public static final String OUR_KEY = "0a01", OTHER_KEY = "0b02";
    public static final String MAPS = "org.example.maps", STRANGER = "org.example.stranger";
    public static final String WAZE = "org.example.waze";

    /** [pkg] installed and signed with [key]; again over an earlier one. */
    public static void install(Application app, String pkg, String key, long firstInstalled) throws Exception {
        PackageInfo info = new PackageInfo();
        info.packageName = pkg;
        info.firstInstallTime = firstInstalled;
        info.applicationInfo = new ApplicationInfo();
        info.applicationInfo.packageName = pkg;
        info.applicationInfo.nonLocalizedLabel = "App " + pkg;
        sign(info, key);
        shadowOf(app.getPackageManager()).installPackage(info);
    }

    public static void signSelf(Application app) throws Exception {
        PackageInfo own = shadowOf(app.getPackageManager()).getInternalMutablePackageInfo(app.getPackageName());
        sign(own, OUR_KEY);
    }

    private static void sign(PackageInfo info, String key) throws Exception {
        info.signatures = new Signature[] {new Signature(key)};
        SigningInfo signing = Shadow.newInstanceOf(SigningInfo.class);
        shadowOf(signing).setSignatures(info.signatures);
        info.signingInfo = signing;
    }

    /** Waze's AIDLService in [pkg], as every Waze has it. */
    public static void addWazeService(Application app, String pkg, boolean answersWake) throws Exception {
        ComponentName name = new ComponentName(pkg, "com.waze.AIDLService");
        ShadowPackageManager pm = shadowOf(app.getPackageManager());
        ServiceInfo service = pm.addServiceIfNotPresent(name);
        service.exported = true;
        pm.addOrUpdateService(service);
        if (answersWake) pm.addIntentFilterForService(name, new android.content.IntentFilter("org.ungoogled.waze.WAKE"));
    }

    /** A PendingIntent [pkg] made. */
    public static PendingIntent from(Context c, String pkg) {
        PendingIntent out = PendingIntent.getBroadcast(c, pkg.hashCode(), new Intent("org.example.PROOF"), PendingIntent.FLAG_IMMUTABLE);
        shadowOf(out).setCreatorPackage(pkg);
        return out;
    }

    private static int runs;

    /** [type]'s static fields as a new process has them, those it has of [names], and a clock that only goes on. */
    public static void restart(Class<?> type, String... names) throws Exception {
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofHours(++runs));
        for (String name : names) {
            Field f = type.getDeclaredField(name);
            f.setAccessible(true);
            Class<?> t = f.getType();
            f.set(null, t == boolean.class ? (Object) false : t == long.class ? (Object) 0L : t == String.class ? "" : null);
        }
    }

    /** What went out with [action] since the last call. */
    public static List<Intent> sent(Application app, String action) {
        shadowOf(Looper.getMainLooper()).idle();
        List<Intent> out = new ArrayList<>();
        for (Intent i : shadowOf(app).getBroadcastIntents()) if (action.equals(i.getAction())) out.add(i);
        shadowOf(app).clearBroadcastIntents();
        return out;
    }

    public static void pass(long seconds) {
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(seconds));
    }
}
