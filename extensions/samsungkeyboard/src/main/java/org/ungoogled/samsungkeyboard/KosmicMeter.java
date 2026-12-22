package org.ungoogled.samsungkeyboard;

import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.os.BatteryManager;
import android.os.SystemClock;
import android.provider.Settings;

import java.util.Locale;

/** One visible IME surface at a time. No input, coordinates, app IDs or individual samples on disk. */
final class KosmicMeter {
    private static KosmicMeter owner;
    private static final String REQUEST = "compare";
    private final Context app;
    private final String id, pairs;
    private final SharedPreferences prefs;
    private final BatteryManager battery;
    private final boolean hasMotion;
    private final KosmicEnergy stats = new KosmicEnergy();
    private long since, animating, visible, animated, phase;
    private boolean running, firstStill, effectSeen;
    private long lastFrame;
    private int start, middle, percentage, brightness;
    private double staticTotal, effectsTotal;
    private long firstDuration;
    private String note = "";

    KosmicMeter(Context context, KosmicProfile profile) {
        app = context.getApplicationContext();
        id = "k1." + profile.pack() + ".";
        // Old pairs could include a completely idle effects phase. Keep their aggregate separate.
        pairs = id + "verified.";
        hasMotion = profile.hasMotion();
        battery = app.getSystemService(BatteryManager.class);
        prefs = app.getSharedPreferences("kosmic_usage", Context.MODE_PRIVATE);
        load();
    }

    private void load() {
        visible = prefs.getLong(id+"visible", 0);
        animated = prefs.getLong(id+"animated", 0);
        staticTotal = prefs.getFloat(pairs+"still", 0);
        effectsTotal = prefs.getFloat(pairs+"effects", 0);
        stats.count = prefs.getInt(pairs+"n", 0);
        stats.mean = prefs.getFloat(pairs+"mean", 0);
        stats.m2 = prefs.getFloat(pairs+"m2", 0);
        note = prefs.getString(id+"note", "");
    }

    static void settle() {
        if (owner != null) owner.flush();
    }

    static void cancelForOtherProfile(Context c, KosmicProfile profile) {
        SharedPreferences store = c.getSharedPreferences("kosmic_usage", Context.MODE_PRIVATE);
        String requested = store.getString(REQUEST, "");
        if (!requested.isEmpty() && !requested.equals("k1." + profile.pack() + "."))
            store.edit().remove(REQUEST).apply();
    }

    void open() {
        if (owner == this) return;
        if (owner != null) owner.close();
        load();
        owner = this;
        since = SystemClock.elapsedRealtime();
        if (requested()) begin();
    }

    private void flush() {
        if (owner != this) return;
        long now = SystemClock.elapsedRealtime();
        visible += now - since;
        since = now;
        if (animating != 0) {
            animated += now - animating;
            animating = now;
        }
        prefs.edit().putLong(id+"visible", visible).putLong(id+"animated", animated).apply();
    }

    void motion(boolean active) {
        if (owner != this) return;
        long now = SystemClock.elapsedRealtime();
        if (active && animating == 0) animating = now;
        if (!active && animating != 0) {
            animated += now - animating;
            animating = 0;
        }
    }

    void close() {
        if (owner != this) return;
        motion(false);
        flush();
        if (running) finish("interrupted");
        owner = null;
    }

    private boolean requested() { return id.equals(prefs.getString(REQUEST, "")); }

    private int counter() {
        try { return battery.getIntProperty(BatteryManager.BATTERY_PROPERTY_CHARGE_COUNTER); }
        catch (RuntimeException e) { return 0; }
    }

    private int level() {
        try { return battery.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY); }
        catch (RuntimeException e) { return 0; }
    }

    private boolean unplugged() {
        try {
            Intent i = app.registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
            return i != null && i.getIntExtra(BatteryManager.EXTRA_PLUGGED, -1) == 0 &&
                    i.getIntExtra(BatteryManager.EXTRA_STATUS, -1) == BatteryManager.BATTERY_STATUS_DISCHARGING;
        } catch (RuntimeException e) { return false; }
    }

    private int brightness() {
        try { return Settings.System.getInt(app.getContentResolver(), Settings.System.SCREEN_BRIGHTNESS, -1); }
        catch (RuntimeException e) { return -1; }
    }

    private void begin() {
        if (!hasMotion) { finish("no_motion"); return; }
        start = counter();
        percentage = level();
        if (!KosmicEnergy.supported(start, percentage) || !unplugged()) { finish("unavailable"); return; }
        firstStill = stats.count % 2 == 0;
        brightness = brightness();
        if (brightness < 0) { finish("brightness_unavailable"); return; }
        phase = SystemClock.elapsedRealtime();
        middle = 0;
        effectSeen = false;
        lastFrame = -1;
        running = true;
    }

    boolean control() { return running && ((middle == 0) == firstStill); }
    boolean testing() { return running; }

    // Transient evidence only. A scheduled redraw, static wallpaper or control frame is insufficient.
    private boolean samplingEffects() {
        return owner == this && running && !effectSeen && !control()
                && SystemClock.elapsedRealtime() - phase < KosmicEnergy.WINDOW;
    }

    void backgroundDrawn(long frame) {
        if (!samplingEffects()) return;
        if (lastFrame >= 0 && frame != lastFrame) effectSeen = true;
        lastFrame = frame;
    }

    void effectDrawn() {
        if (samplingEffects()) effectSeen = true;
    }

    long nextCheckDelay() {
        return Math.max(0, Math.min(2000, KosmicEnergy.WINDOW - (SystemClock.elapsedRealtime() - phase)));
    }

    // Called every few seconds only during an explicitly requested comparison.
    void check(boolean saving) {
        if (owner != this || !running) return;
        long now = SystemClock.elapsedRealtime();
        if (!requested() || saving || !unplugged() || brightness != brightness()) {
            finish("interrupted");
            return;
        }
        if (now - phase < KosmicEnergy.WINDOW) return;
        int n = counter();
        if (middle == 0 && n > 0 && n < start) {
            middle = n;
            firstDuration = now - phase;
            phase = now;
            return;
        }
        double delta = KosmicEnergy.difference(start, middle, n, percentage, firstDuration, now-phase, firstStill);
        if (!Double.isFinite(delta)) { finish("invalid"); return; }
        if (!effectSeen) { finish("no_effect"); return; }
        double scale = 3600000d * percentage / start;
        double first = (start - middle)*scale/firstDuration;
        double second = (middle - n)*scale/(now-phase);
        staticTotal += firstStill ? first : second;
        effectsTotal += firstStill ? second : first;
        stats.add(delta);
        prefs.edit().putInt(pairs+"n", stats.count).putFloat(pairs+"still", (float)staticTotal)
                .putFloat(pairs+"effects", (float)effectsTotal).putFloat(pairs+"mean", (float) stats.mean)
                .putFloat(pairs+"m2", (float) stats.m2).apply();
        finish("done");
    }

    private void finish(String reason) {
        running = false;
        SharedPreferences.Editor e = prefs.edit().putString(id+"note", reason);
        if (requested()) e.remove(REQUEST);
        e.apply();
    }

    void toggle() {
        if (requested()) {
            if (owner != null && owner.id.equals(id)) owner.running = false;
            finish("");
        } else {
            prefs.edit().putString(REQUEST, id).remove(id+"note").apply();
        }
    }

    void reset() {
        KosmicMeter active = owner != null && owner.id.equals(id) ? owner : null;
        if (active != null) active.close();
        SharedPreferences.Editor e = prefs.edit();
        e.remove(id+"visible").remove(id+"animated").remove(id+"note");
        for (String key : new String[]{"n","mean","m2","still","effects"}) e.remove(id+key).remove(pairs+key);
        if (requested()) e.remove(REQUEST);
        e.apply();
        if (active != null) active.open();
    }

    private String clock(long millis) {
        return String.format(Locale.ROOT, "%d:%02d:%02d", millis / 3600000, millis / 60000 % 60, millis / 1000 % 60);
    }

    String report(boolean de) {
        settle();
        load();
        String text = (de ? "Tastatur sichtbar   " : "Keyboard visible   ") + clock(visible)
                + (de ? "\nHintergrund bewegt   " : "\nBackground moving   ") + clock(animated);
        if (stats.count > 0) {
            Locale locale = de ? Locale.GERMANY : Locale.US;
            text += String.format(locale, de ? "\n\nHandy gesamt · Prozentpunkte/h\nStill   %.2f     Mit Effekten   %.2f" :
                    "\n\nPhone total · percentage points/h\nStill   %.2f     Effects   %.2f",
                    staticTotal/stats.count, effectsTotal/stats.count);
            text += String.format(locale, de ? "\nDifferenz   %+.2f Prozentpunkte/h\nVergleiche   %d" :
                    "\n\nDifference   %+.2f percentage points/h\nComparisons   %d", stats.mean, stats.count);
            if (stats.count > 1) text += String.format(locale, de ? " · Streuung %.2f" : " · SD %.2f", stats.spread());
            if (stats.count >= 3 && stats.mean > stats.spread())
                text += String.format(locale, de ? "\nBei 10 Min. Tippen ca. +%.2f Prozentpunkte." :
                        "\nAbout +%.2f percentage points in 10 min.", stats.mean / 6);
            else text += de ?
                    "\nMehrverbrauch noch nicht eindeutig." : "\nNo clear evidence of extra drain yet.";
        } else text += de ? "\n\nNoch keine Schätzung für diese Auswahl." : "\n\nNo estimate for these settings yet.";
        int legacy = prefs.getInt(id+"n", 0);
        if (legacy > 0) text += de ? "\nFrühere Vergleiche ohne Effektprüfung (ausgeschlossen)   " + legacy :
                "\nEarlier comparisons without effect checks (excluded)   " + legacy;
        if (!hasMotion) return text + (de ?
                "\nAktiviere für den Vergleich einen bewegten Hintergrund, einen Tasteneffekt oder einen Begleiter." :
                "\nEnable background motion, a key effect or a companion to compare battery use.");
        if (requested()) return text + (de ? "\nVergleich vorgemerkt. Jetzt die Tastatur öffnen." : "\nComparison armed. Open the keyboard now.");
        if ("unavailable".equals(note)) text += de ?
                "\nLetzter Vergleich nicht gestartet. Prüfe Ladekabel, Akkustand und Ladungszähler." :
                "\nLast comparison could not start. Check the charger, battery level and charge counter.";
        if ("brightness_unavailable".equals(note)) text += de ?
                "\nLetzter Vergleich nicht gestartet. Die Displayhelligkeit war nicht lesbar." :
                "\nLast comparison could not start. Screen brightness was unavailable.";
        if ("no_effect".equals(note)) text += de ?
                "\nVergleich verworfen. Kein Effekt war aktiv. Tippe während beider Phasen oder aktiviere die Hintergrundbewegung." :
                "\nComparison discarded. No effect was active. Type during both phases or enable background motion.";
        if ("invalid".equals(note)) text += de ? "\nZu grobe oder unstete Messwerte." : "\nGauge too coarse or unstable.";
        if ("interrupted".equals(note)) text += de ? "\nUnterbrochen. Nur vollständige Vergleiche zählen." : "\nInterrupted. Only complete pairs count.";
        if (!KosmicEnergy.supported(counter(), level()) || !unplugged())
            text += de ? "\nLadekabel abziehen. Mindestens 15 % und ein funktionierender Ladungszähler sind nötig." :
                    "\nUnplug the device. Requires at least 15% and a working charge counter.";
        return text;
    }

    boolean armed() { return requested(); }
}
