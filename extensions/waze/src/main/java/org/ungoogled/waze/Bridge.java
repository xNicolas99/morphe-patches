package org.ungoogled.waze;

import android.app.Application;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Hands Waze's alerts to Ungoogled Maps on the same phone.
 *
 * Waze's native side keeps a repository of the alerts it is about to warn about -- police, crashes,
 * hazards, jams, closures, cameras -- around the car and along its route, and hands every change to
 * Java through AlerterNativeManager.updateAlertersRepository(NativeAlertRepositoryUpdate). The patch
 * calls alerts() from there with that update; this reads each alert's type, title, position and
 * trigger distance and broadcasts them on the phone (org.ungoogled.waze.ALERTS, plain intent extras)
 * to the apps that asked and may have them (MapsApps) -- Ungoogled Maps with Waze alerts turned on draws
 * them on its map. Nothing leaves the phone, and no other app gets the list: it shows roughly where the
 * car is. While there are alerts the same list goes out again every minute, so
 * Maps knows Waze is still running; once Waze is gone, Maps drops them a few minutes later. A Maps
 * that has just started, or just had the alerts switched on, asks for the list
 * (org.ungoogled.waze.ALERTS_REQUEST) and gets it at once rather than at the next minute.
 *
 * The JNI proto classes keep their names from one Waze build to the next (the native side looks
 * them up by name), so their getters are called by name here rather than compiled against.
 */
public final class Bridge {
    private Bridge() {}

    /**
     * The broadcast's extras, one entry per alert: int[] type (Waze's AlerterType number: 1 police,
     * 2 crash, 3 jam, 5 hazard, 10 camera, 12 closure, ...), subType, lat and lng (degrees times a
     * million), trigger (metres ahead at which Waze would warn), thumbs, report; String[] id, title,
     * description, icon; plus long at (the time), String from (Waze's package name) and PendingIntent
     * proof (Waze's own, by which Android tells Maps which package the list is from).
     */
    public static final String ACTION = "org.ungoogled.waze.ALERTS";
    /** From Maps, its package in String from: send the list now. Answered with the last list (an empty one before any), at most every 2 s. */
    static final String ACTION_REQUEST = "org.ungoogled.waze.ALERTS_REQUEST";
    /**
     * Only after `adb shell setprop log.tag.UA DEBUG` and a restart of Waze: a broadcast of this
     * action with double lat, lng (and int type, count, String title, boolean real) fakes a list of
     * alerts through alerts() -- `real` through AlerterNativeManager itself -- to test the link to
     * Maps without a drive. Never on without that property.
     */
    static final String ACTION_TEST = "org.ungoogled.waze.SELF_TEST";
    /**
     * Issue #207: Maps with Start Waze with Maps on binds Waze's AIDLService with this action. The bind starts
     * Waze's process, and bound() runs Waze's own start-up (engine, location, online) without opening a screen.
     */
    static final String ACTION_WAKE = "org.ungoogled.waze.WAKE";
    private static final android.os.Binder WAKE_BINDER = new android.os.Binder();
    private static final long HEARTBEAT_MS = 60_000L;
    private static final long SAME_AGAIN_MS = 20_000L;
    private static final long ASKED_AGAIN_MS = 2_000L;

    private static volatile Context app;
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final Map<String, Method> METHODS = new HashMap<>();

    private static Intent last;
    private static String lastKey = "";
    private static long lastSentAt;
    /** When each app was last answered. */
    private static final Map<String, Long> ANSWERED = new HashMap<>();
    private static boolean beating;

    /** From WazeMobileApplication.onCreate. */
    public static void init(Application a) {
        try {
            app = a;
            IntentFilter asked = new IntentFilter(ACTION_REQUEST);
            if (Build.VERSION.SDK_INT >= 33) a.registerReceiver(new Asked(), asked, Context.RECEIVER_EXPORTED);
            else a.registerReceiver(new Asked(), asked);
            Log.i("UA", "Waze alerts bridge ready");
            if (Log.isLoggable("UA", Log.DEBUG)) {
                IntentFilter f = new IntentFilter(ACTION_TEST);
                if (Build.VERSION.SDK_INT >= 33) a.registerReceiver(new SelfTest(), f, Context.RECEIVER_EXPORTED);
                else a.registerReceiver(new SelfTest(), f);
                Log.d("UA", "Waze alerts bridge: self-test receiver on, " + ACTION_TEST);
            }
        } catch (Throwable t) {
            Log.w("UA", "Waze alerts bridge", t);
        }
    }

    /** From AIDLService.onBind: Maps' wake-up gets a binder of its own and starts Waze; anything else, Waze's [binder]. */
    public static android.os.IBinder bound(Object binder, Intent intent) {
        if (!ours(intent)) return (android.os.IBinder) binder;
        try {
            Context c = context();
            boolean start = c != null && Customization.on("shareAlerts") && MapsApps.wakes(c, intent);
            Log.i("UA", "Waze alerts bridge: " + (start ? "started by " : "not started for ") + intent.getStringExtra("from"));
            if (start) MAIN.post(Bridge::start);
        } catch (Throwable t) {
            Log.w("UA", "Waze alerts bridge", t);
        }
        return WAKE_BINDER;
    }

    /** From AIDLService.onUnbind: true for Maps' wake-up, which leaves Waze's AIDL state alone. */
    public static boolean ours(Intent intent) {
        return intent != null && ACTION_WAKE.equals(intent.getAction());
    }

    /** Waze's own start-up, as its splash screen runs it (once: later calls do nothing); uaInitialize() is the patch's. */
    private static void start() {
        try {
            Context c = context();
            if (c == null) return;
            c.getClass().getMethod("uaInitialize").invoke(c);
        } catch (Throwable t) {
            Log.w("UA", "Waze alerts bridge: start", t);
        }
    }

    /** From AlerterNativeManager.updateAlertersRepository: [update] is Waze's NativeAlertRepositoryUpdate. */
    /** The patched method's instance, for the self-test's `real` path (Waze 5.26 has no getInstance()). */
    private static volatile java.lang.ref.WeakReference<Object> manager = new java.lang.ref.WeakReference<>(null);

    /** From AlerterNativeManager's repository update: [self] is the manager, [update] the repository. */
    public static void alerts(Object self, Object update) {
        if (self != null && manager.get() != self) manager = new java.lang.ref.WeakReference<>(self);
        alerts(update);
    }

    public static void alerts(Object update) {
        try {
            if (update == null) return;
            Object descriptors = call(update, "getDescriptorsList");
            int n = descriptors instanceof List ? ((List<?>) descriptors).size() : 0;
            int[] type = new int[n], sub = new int[n], lat = new int[n], lng = new int[n], trigger = new int[n],
                    thumbs = new int[n], report = new int[n];
            String[] id = new String[n], title = new String[n], description = new String[n], icon = new String[n];
            StringBuilder key = new StringBuilder();
            int k = 0;
            for (int i = 0; i < n; i++) {
                Object d = ((List<?>) descriptors).get(i);
                Object info = call(d, "getInfo");
                Object position = call(info, "getPosition");
                int la = (Integer) call(position, "getLatitude"), ln = (Integer) call(position, "getLongitude");
                if (la == 0 && ln == 0) continue;
                type[k] = (Integer) call(info, "getTypeValue");
                sub[k] = (Integer) call(info, "getSubType");
                lat[k] = la;
                lng[k] = ln;
                trigger[k] = (Integer) call(d, "getTriggerDistanceMeters");
                thumbs[k] = (Integer) call(info, "getNumThumbsUp");
                report[k] = (Integer) call(info, "getReportId");
                Object alertId = call(d, "getAlertId");
                String uid = text(alertId, "getUniqueId");
                if (uid.isEmpty()) uid = text(alertId, "getUuid");
                if (uid.isEmpty()) uid = report[k] != 0 ? "r" + report[k] : la + "," + ln + "," + type[k];
                id[k] = uid;
                title[k] = text(info, "getTitle");
                description[k] = text(info, "getDescription");
                icon[k] = text(info, "getIconName");
                key.append(uid).append('|').append(type[k]).append('|').append(la).append(',').append(ln).append(';');
                k++;
            }
            Intent i = new Intent(ACTION)
                    .putExtra("type", Arrays.copyOf(type, k))
                    .putExtra("subType", Arrays.copyOf(sub, k))
                    .putExtra("lat", Arrays.copyOf(lat, k))
                    .putExtra("lng", Arrays.copyOf(lng, k))
                    .putExtra("trigger", Arrays.copyOf(trigger, k))
                    .putExtra("thumbs", Arrays.copyOf(thumbs, k))
                    .putExtra("report", Arrays.copyOf(report, k))
                    .putExtra("id", Arrays.copyOf(id, k))
                    .putExtra("title", Arrays.copyOf(title, k))
                    .putExtra("description", Arrays.copyOf(description, k))
                    .putExtra("icon", Arrays.copyOf(icon, k))
                    .putExtra("at", System.currentTimeMillis());
            send(i, key.toString(), k);
        } catch (Throwable t) {
            Log.w("UA", "Waze alerts bridge", t);
        }
    }

    /**
     * Sends [i] unless the same list went out in the last 20 s; a list with alerts is sent again every minute.
     * Switched off, it is only kept, for when the switch goes back on.
     */
    private static void send(Intent i, String key, int count) {
        long now = SystemClock.elapsedRealtime();
        // Sent under the lock: a list being sent as the switch goes off arrives before the empty one.
        synchronized (Bridge.class) {
            if (!Customization.on("shareAlerts")) {
                last = i;
                lastKey = "";
                return;
            }
            if (key.equals(lastKey) && now - lastSentAt < SAME_AGAIN_MS) return;
            last = i;
            lastKey = key;
            lastSentAt = now;
            beat(count);
            broadcast(i, count);
        }
    }

    /** With the lock: the next minute's repeat, while there are alerts. */
    private static void beat(int count) {
        if (count == 0 || beating) return;
        beating = true;
        MAIN.postDelayed(BEAT, HEARTBEAT_MS);
    }

    /** The Customization switch: off, Maps gets one empty list and nothing after it; on, the list Waze has now. */
    static void switched(boolean on) {
        synchronized (Bridge.class) {
            MAIN.removeCallbacks(BEAT);
            beating = false;
            lastKey = "";
            Intent i = on && last != null ? new Intent(last) : empty();
            i.putExtra("at", System.currentTimeMillis());
            if (on) beat(count(i));
            broadcast(i, count(i));
        }
    }

    /** An app allowed on the Customization screen gets the list at once. */
    static void allowed(String pkg) {
        synchronized (Bridge.class) {
            if (Customization.on("shareAlerts")) answer(pkg);
        }
    }

    /** An app no longer allowed: one empty list, then nothing. */
    static void forget(String pkg) {
        synchronized (Bridge.class) {
            Context c = context();
            if (c == null) return;
            sendTo(c, pkg, empty().putExtra("at", System.currentTimeMillis()));
            MapsApps.forget(c, pkg);
        }
    }

    private static int count(Intent list) {
        int[] type = list.getIntArrayExtra("type");
        return type == null ? 0 : type.length;
    }

    private static final Runnable BEAT = new Runnable() {
        @Override
        public void run() {
            synchronized (Bridge.class) {
                beating = false;
                int count = last == null ? 0 : count(last);
                if (count == 0 || !Customization.on("shareAlerts")) return;
                Intent again = new Intent(last).putExtra("at", System.currentTimeMillis());
                last = again;
                lastSentAt = SystemClock.elapsedRealtime();
                beat(count);
                broadcast(again, count);
            }
        }
    };

    /** Maps asking for the list: the last one goes out again now, or an empty one if Waze has had none yet. */
    private static final class Asked extends BroadcastReceiver {
        @Override
        public void onReceive(Context c, Intent in) {
            try {
                if (!Customization.on("shareAlerts")) return;
                String from = in.getStringExtra("from");
                if (!MapsApps.asked(c, from)) {
                    Log.i("UA", "Waze alerts bridge: " + from + " is not signed like this Waze and not allowed in Customization");
                    return;
                }
                synchronized (Bridge.class) {
                    long now = SystemClock.elapsedRealtime();
                    Long at = ANSWERED.get(from);
                    if (at != null && now - at < ASKED_AGAIN_MS) return;
                    ANSWERED.put(from, now);
                    Log.i("UA", "Waze alerts bridge: asked by " + from);
                    answer(from);
                }
            } catch (Throwable t) {
                Log.w("UA", "Waze alerts bridge", t);
            }
        }
    }

    private static Intent empty() {
        return new Intent(ACTION)
                .putExtra("type", new int[0]).putExtra("subType", new int[0])
                .putExtra("lat", new int[0]).putExtra("lng", new int[0])
                .putExtra("trigger", new int[0]).putExtra("thumbs", new int[0])
                .putExtra("report", new int[0]).putExtra("id", new String[0])
                .putExtra("title", new String[0]).putExtra("description", new String[0])
                .putExtra("icon", new String[0]);
    }

    /** With the lock: the last list, or an empty one before any, to [pkg]. */
    private static void answer(String pkg) {
        Context c = context();
        if (c == null) return;
        Intent i = last == null ? empty() : new Intent(last);
        sendTo(c, pkg, i.putExtra("at", System.currentTimeMillis()));
        Log.i("UA", "Waze alerts shared: " + count(i));
    }

    /** To every app that asked and may have the list; to no one before that. */
    private static void broadcast(Intent i, int count) {
        Context c = context();
        if (c == null) {
            Log.w("UA", "Waze alerts bridge: no context yet");
            return;
        }
        List<String> to = MapsApps.receivers(c);
        for (String pkg : to) sendTo(c, pkg, i);
        Log.i("UA", "Waze alerts shared: " + count + ", with " + to.size() + " apps");
    }

    private static void sendTo(Context c, String pkg, Intent list) {
        c.sendBroadcast(new Intent(list).setPackage(pkg)
                .putExtra("from", c.getPackageName())
                .putExtra(MapsApps.EXTRA_PROOF, MapsApps.proof(c))
                // Foreground queue, and no skipping a Maps the system still counts as stopped: only
                // a running Maps has a receiver anyway, so nothing is woken up.
                .addFlags(Intent.FLAG_RECEIVER_FOREGROUND | Intent.FLAG_INCLUDE_STOPPED_PACKAGES));
    }

    private static Context context() {
        Context c = app;
        if (c != null) return c;
        try {
            c = (Context) Class.forName("android.app.ActivityThread").getMethod("currentApplication").invoke(null);
        } catch (Throwable t) {
            return null;
        }
        if (c != null) app = c;
        return c;
    }

    // ---- the proto getters, by name -------------------------------------------------------

    private static Object call(Object o, String name) throws Exception {
        Class<?> cls = o.getClass();
        String key = cls.getName() + '#' + name;
        Method m;
        synchronized (METHODS) {
            m = METHODS.get(key);
        }
        if (m == null) {
            m = cls.getMethod(name);
            synchronized (METHODS) {
                METHODS.put(key, m);
            }
        }
        return m.invoke(o);
    }

    private static String text(Object o, String name) throws Exception {
        Object v = call(o, name);
        return v == null ? "" : v.toString();
    }

    // ---- self-test ----------------------------------------------------------------------

    /**
     * Builds a repository update with Waze's own proto builders -- the same classes alerts() reads --
     * from a test broadcast's lat, lng, type, count and title, and hands it to alerts(), or with
     * `real` to AlerterNativeManager.updateAlertersRepository itself (renamed in 5.26), the patched method.
     */
    private static final class SelfTest extends BroadcastReceiver {
        @Override
        public void onReceive(Context c, Intent in) {
            try {
                double lat = in.getDoubleExtra("lat", 0), lng = in.getDoubleExtra("lng", 0);
                int type = in.getIntExtra("type", 1), count = Math.max(1, Math.min(20, in.getIntExtra("count", 1)));
                String title = in.getStringExtra("title");
                if (title == null) title = "TEST alert from the Waze bridge";
                Class<?> positionClass = Class.forName("com.waze.jni.protos.Position$IntPosition");
                Class<?> infoClass = Class.forName("com.waze.jni.protos.alerters.AlerterInfo");
                Class<?> idClass = Class.forName("com.waze.jni.protos.alerters.AlerterId");
                Class<?> descriptorClass = Class.forName("com.waze.jni.protos.alerters.NativeAlertDescriptor");
                Class<?> updateClass = Class.forName("com.waze.jni.protos.alerters.NativeAlertRepositoryUpdate");
                Object update = updateClass.getMethod("newBuilder").invoke(null);
                for (int k = 0; k < count; k++) {
                    Object position = positionClass.getMethod("newBuilder").invoke(null);
                    set(position, "setLatitude", int.class, (int) Math.round((lat + 0.002 * k) * 1e6));
                    set(position, "setLongitude", int.class, (int) Math.round(lng * 1e6));
                    Object info = infoClass.getMethod("newBuilder").invoke(null);
                    set(info, "setTypeValue", int.class, type);
                    set(info, "setTitle", String.class, count > 1 ? title + " " + (k + 1) : title);
                    set(info, "setDescription", String.class, "Self-test of the Waze alerts bridge");
                    set(info, "setPosition", positionClass, build(position));
                    set(info, "setReportId", int.class, 424242 + k);
                    Object id = idClass.getMethod("newBuilder").invoke(null);
                    set(id, "setUniqueId", String.class, "ua-test-" + k);
                    Object descriptor = descriptorClass.getMethod("newBuilder").invoke(null);
                    set(descriptor, "setInfo", infoClass, build(info));
                    set(descriptor, "setAlertId", idClass, build(id));
                    set(descriptor, "setTriggerDistanceMeters", int.class, 500);
                    set(update, "addDescriptors", descriptorClass, build(descriptor));
                }
                Object built = build(update);
                if (in.getBooleanExtra("real", false)) {
                    // The patched method: AlerterNativeManager's one method taking the update (renamed in 5.26).
                    Class<?> cls = Class.forName("com.waze.alerters.AlerterNativeManager");
                    Object instance = manager.get();
                    boolean bare = false;
                    if (instance == null) {
                        try {
                            instance = cls.getMethod("getInstance").invoke(null);
                        } catch (NoSuchMethodException e) {
                            // 5.26 keeps its manager in its dependency graph, out of reach until Waze sends an update:
                            // an empty one reaches the patched method's start, where the bridge is; Waze's own half
                            // then fails on the empty instance, which is expected here.
                            Field f = Class.forName("sun.misc.Unsafe").getDeclaredField("theUnsafe");
                            f.setAccessible(true);
                            Object unsafe = f.get(null);
                            instance = unsafe.getClass().getMethod("allocateInstance", Class.class).invoke(unsafe, cls);
                            bare = true;
                        }
                    }
                    Method m = null;
                    for (Method x : cls.getDeclaredMethods()) {
                        Class<?>[] p = x.getParameterTypes();
                        if (p.length == 1 && p[0] == updateClass && x.getReturnType() == void.class) m = x;
                    }
                    if (m == null) throw new NoSuchMethodException("AlerterNativeManager(" + updateClass.getName() + ")");
                    m.setAccessible(true);
                    try {
                        m.invoke(instance, built);
                    } catch (java.lang.reflect.InvocationTargetException e) {
                        if (!bare) throw e;
                        Log.d("UA", "Waze alerts bridge: self-test on a bare manager, Waze's half failed as expected: " + e.getCause());
                    } finally {
                        if (bare && manager.get() == instance) manager = new java.lang.ref.WeakReference<>(null);
                    }
                    Log.d("UA", "Waze alerts bridge: self-test through AlerterNativeManager." + m.getName() + ", " + count + " alerts");
                } else {
                    synchronized (Bridge.class) {
                        lastKey = "";   // so the same test list goes out again at once
                    }
                    alerts(built);
                    Log.d("UA", "Waze alerts bridge: self-test, " + count + " alerts");
                }
            } catch (Throwable t) {
                Log.w("UA", "Waze alerts bridge: self-test", t);
            }
        }

        private static void set(Object builder, String name, Class<?> type, Object value) throws Exception {
            builder.getClass().getMethod(name, type).invoke(builder, value);
        }

        private static Object build(Object builder) throws Exception {
            return builder.getClass().getMethod("build").invoke(builder);
        }
    }
}
