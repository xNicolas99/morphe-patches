package org.ungoogled.samsungkeyboard;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.function.BiConsumer;
import java.util.function.BooleanSupplier;
import java.util.regex.Pattern;

/** Serial, app-private storage. No source URI, label, editor or clipboard text is recorded. */
final class ClipStore {
    static final class Full extends IOException {}
    /** The content itself breaks a fixed limit. Reading it again cannot help. */
    static final class Refused extends IOException {}
    static final String SAMSUNG_SHOTS = "SETTINGS_SAVE_SCREENSHOTS_TO_CLIPBOARD";
    private static final long HANDOFF_MS = 15000;
    private static final long FILE_LIMIT = 12L << 20;
    private static final long TOTAL_LIMIT = 48L << 20;
    private static final int PIXEL_LIMIT = 32000000;
    private static final long CLOCK_STEP = 5000;
    private static final int SKIP_LIMIT = 32;
    private static final Pattern NAME = Pattern.compile("s?[0-9]{13}-[a-f0-9-]{36}\\.(png|jpeg|webp|gif|heif|heic|avif|bmp)");
    private static final ThreadPoolExecutor IO = new ThreadPoolExecutor(0, 1, 15, TimeUnit.SECONDS,
            new ArrayBlockingQueue<>(24));
    final Context app;
    final SharedPreferences prefs;
    final SharedPreferences[] settings;
    // SharedPreferences keeps weak listeners. Keep one for the keyboard process, never an IME or view.
    private static ClipStore observer;
    private final SharedPreferences.OnSharedPreferenceChangeListener samsungChanges = (values, key) -> {
        if (key == null || SAMSUNG_SHOTS.equals(key)) syncSamsungSwitch();
    };

    ClipStore(Context context) {
        app = context.getApplicationContext();
        prefs = app.getSharedPreferences("hb_clip_images", Context.MODE_PRIVATE);
        String name = app.getPackageName() + "_preferences";
        Context device = app.createDeviceProtectedStorageContext();
        settings = new SharedPreferences[]{app.getSharedPreferences(name, Context.MODE_PRIVATE),
                (device == null ? app : device).getSharedPreferences(name, Context.MODE_PRIVATE)};
    }

    static boolean run(Runnable task) {
        try {
            IO.execute(() -> {
                try { task.run(); } catch (RuntimeException ignored) {}
            });
            return true;
        } catch (RuntimeException unavailable) {
            return false;
        }
    }

    long since() { return prefs.getLong("since", 0); }

    // A mark later than now was written before the clock was set back. It says nothing about newer items.
    long handled(String key) {
        long time = prefs.getLong(key, 0);
        return time > System.currentTimeMillis() ? 0 : time;
    }

    /** After a clear step back continue like after a pause. Wait for new captures, never add earlier ones. */
    boolean followClock() {
        long now = System.currentTimeMillis(), limit = now + CLOCK_STEP;
        boolean shots = prefs.getLong("lastShot", 0) > limit;
        java.util.Set<String> skip = shots ? handledShots() : null;
        SharedPreferences.Editor edit = shots ? clearRecentShot().putLong("resumeAfter", now) : null;
        // The former captures keep their future time. Do not offer them again once the clock gets there.
        if (shots && !skip.isEmpty()) edit.putStringSet("skipped", skip);
        for (String key : new String[]{"since", "nativeSince", "shotSince", "mediaSince", "resumeAfter"}) {
            if (prefs.getLong(key, 0) <= limit) continue;
            if (edit == null) edit = prefs.edit();
            edit.putLong(key, now);
        }
        if (edit == null) return false;
        edit.apply();
        return true;
    }

    // Time and row or document fingerprint only, never a name.
    static String shotKey(long time, String id) { return time + ":" + id; }

    private java.util.Set<String> handledShots() {
        java.util.Set<String> keys = new java.util.HashSet<>(skippedShots());
        long time = prefs.getLong("docTime", 0);
        if (time > 0) for (String id : prefs.getStringSet("docSeen", java.util.Collections.emptySet())) keys.add(shotKey(time, id));
        time = prefs.getLong("lastMediaTime", 0);
        if (time > 0) keys.add(shotKey(time, Long.toString(prefs.getLong("lastMediaId", 0))));
        return keys;
    }

    java.util.Set<String> skippedShots() {
        return prefs.getStringSet("skipped", java.util.Collections.emptySet());
    }

    /** Remember a refused capture for as long as it could be offered again. */
    void skipShot(String shot) {
        long earliest = System.currentTimeMillis() - ClipScreens.RECENT;
        List<String> keys = new ArrayList<>(skippedShots());
        keys.removeIf(key -> skipTime(key) < earliest);
        keys.sort((a, b) -> Long.compare(skipTime(a), skipTime(b)));
        while (keys.size() >= SKIP_LIMIT) keys.remove(0);
        keys.add(shot);
        prefs.edit().putStringSet("skipped", new java.util.HashSet<>(keys)).apply();
    }

    private static long skipTime(String key) {
        try { return Long.parseLong(key.substring(0, key.indexOf(':'))); }
        catch (RuntimeException malformed) { return 0; }
    }

    void setNativeHistory(boolean enabled) {
        SharedPreferences.Editor edit = prefs.edit().putBoolean("nativeHistory", enabled).remove("pendingGridShot");
        if (enabled) edit.putLong("nativeSince", System.currentTimeMillis());
        else edit.remove("previousShot").remove("previousUntil");
        edit.apply();
    }

    boolean acceptsNative(long sourceTime) {
        return nativeHistory() && sourceTime > prefs.getLong("nativeSince", 0);
    }

    boolean nativeHistory() { return prefs.getBoolean("nativeHistory", true); }

    boolean canReadPhotos() {
        return app.checkSelfPermission(android.Manifest.permission.READ_MEDIA_IMAGES)
                == android.content.pm.PackageManager.PERMISSION_GRANTED;
    }

    boolean selectedPhotosOnly() {
        return android.os.Build.VERSION.SDK_INT >= 34 && !canReadPhotos()
                && app.checkSelfPermission(android.Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED)
                == android.content.pm.PackageManager.PERMISSION_GRANTED;
    }

    boolean hasFolderGrant(Uri folder) {
        try {
            if (!ClipPicker.allowed(folder)) return false;
            for (android.content.UriPermission permission : app.getContentResolver().getPersistedUriPermissions())
                if (permission.isReadPermission() && folder.equals(permission.getUri())) return true;
        } catch (RuntimeException unavailable) {
            // A malformed or unavailable grant must never switch us to the wider media library.
        }
        return false;
    }

    void folderDenied(Uri folder, long since) {
        // The system can still list a grant after its provider has stopped accepting it.
        if (folder.toString().equals(prefs.getString("tree", null)) && since == shotSince())
            clearRecentShot().remove("shotSince").apply();
    }

    void observeSamsungSwitch() {
        if (observer != null && observer.prefs == prefs) return;
        if (observer != null)
            for (SharedPreferences values : observer.settings)
                values.unregisterOnSharedPreferenceChangeListener(observer.samsungChanges);
        for (SharedPreferences values : settings)
            values.registerOnSharedPreferenceChangeListener(samsungChanges);
        observer = this;
        syncSamsungSwitch();
    }

    private boolean samsungOff() {
        for (SharedPreferences values : settings)
            if (values.contains(SAMSUNG_SHOTS) && !values.getBoolean(SAMSUNG_SHOTS, false)) return true;
        return false;
    }

    private SharedPreferences.Editor clearRecentShot() {
        return prefs.edit().remove("latest").remove("lastShot").remove("shotSourceTime").remove("pendingGridShot")
                .remove("previousShot").remove("previousUntil")
                .remove("lastMediaId").remove("lastMediaTime").remove("docTime").remove("docSeen")
                .remove("skipped");
    }

    // Called on the main thread even when Samsung settings are open without an input view.
    // Remember a pause across process restarts. Never widen access or clear a local opt-out.
    private void syncSamsungSwitch() {
        boolean paused = samsungOff();
        if (paused == prefs.getBoolean("samsungPaused", false)) return;
        SharedPreferences.Editor edit = clearRecentShot();
        if (paused) edit.putBoolean("samsungPaused", true);
        else edit.remove("samsungPaused").putLong("resumeAfter", System.currentTimeMillis());
        edit.apply();
    }

    // These are Honeyboard's managed UI restrictions, separate from the user's preference.
    static boolean locked(android.os.Bundle restrictions) {
        if (restrictions == null) return false;
        for (String key : new String[]{"disableClipboard", "disableAllToolbarItems"}) {
            android.os.Bundle rule = restrictions.getBundle(key);
            if (rule != null && rule.getBoolean("grayout", false)) return true;
        }
        return false;
    }

    boolean screenshotSettingLocked() {
        try {
            android.content.RestrictionsManager manager = app.getSystemService(android.content.RestrictionsManager.class);
            return manager != null && locked(manager.getApplicationRestrictions());
        } catch (RuntimeException unavailable) {
            return true;
        }
    }

    // Only the explicit switch or a confirmed local folder selection may change this setting.
    private void setSamsungScreenshots(boolean enabled) {
        settings[0].edit().putBoolean(SAMSUNG_SHOTS, enabled).apply();
        // Synchronize an existing legacy copy. Do not introduce a second preference on new installs.
        if (settings[1] != settings[0] && settings[1].contains(SAMSUNG_SHOTS))
            settings[1].edit().putBoolean(SAMSUNG_SHOTS, enabled).apply();
    }

    boolean folderOnly() {
        return prefs.contains("tree") || prefs.getBoolean("folderOnly", false);
    }

    boolean enableScreenshots(Uri folder) {
        if (folder == null && folderOnly()) return false;
        if (screenshotSettingLocked() || (folder == null ? !canReadPhotos() : !hasFolderGrant(folder)))
            return false;
        java.util.Map<String, ?> before = prefs.getAll();
        // Keep the old source paused while the two Samsung stores notify their listeners.
        prefs.edit().putBoolean("shotsOff", true).apply();
        setSamsungScreenshots(true);
        long now = System.currentTimeMillis();
        SharedPreferences.Editor edit = clearRecentShot().remove("shotsOff").remove("samsungPaused")
                .putLong("resumeAfter", now);
        if (folder == null) edit.remove("tree").remove("shotSince").putLong("mediaSince", now);
        else edit.remove("mediaSince").remove("folderOnly").putString("tree", folder.toString()).putLong("shotSince", now);
        edit.apply();
        if (shotSince() == now) return true;
        // Something switched detection off again. Keep the former source and opt-out, never half of each.
        edit = prefs.edit();
        for (String key : new String[]{"tree", "shotSince", "mediaSince", "folderOnly", "shotsOff"}) {
            Object value = before.get(key);
            if (value instanceof String) edit.putString(key, (String) value);
            else if (value instanceof Long) edit.putLong(key, (Long) value);
            else if (value instanceof Boolean) edit.putBoolean(key, (Boolean) value);
            else edit.remove(key);
        }
        if (samsungOff()) edit.putBoolean("samsungPaused", true);
        edit.apply();
        return false;
    }

    void disableScreenshots() {
        // Release the grant and the path, but never silently widen the selected scope.
        clearRecentShot().putBoolean("shotsOff", true).putBoolean("folderOnly", folderOnly())
                .remove("tree").remove("shotSince")
                .remove("mediaSince").apply();
        if (!screenshotSettingLocked()) setSamsungScreenshots(false);
    }

    // Respect explicit opt-outs, including Honeyboard's own credential/device protected settings.
    boolean screenshotsAllowed() {
        return !prefs.getBoolean("shotsOff", false) && !prefs.getBoolean("samsungPaused", false) && !samsungOff();
    }

    long shotSince() {
        String tree = prefs.getString("tree", null);
        long since = prefs.getLong(tree == null ? "mediaSince" : "shotSince", 0);
        if (since <= 0 || !screenshotsAllowed()) return 0;
        if (tree == null ? !canReadPhotos() : !hasFolderGrant(Uri.parse(tree))) return 0;
        return Math.max(since, prefs.getLong("resumeAfter", 0));
    }

    // Only the opt-in image patch calls this, and only from a visible, eligible input session.
    void startMedia() {
        if (folderOnly() || prefs.contains("mediaSince") || !canReadPhotos() || !screenshotsAllowed()) return;
        long now = System.currentTimeMillis();
        long since = now;
        try {
            long installed = app.getPackageManager().getPackageInfo(app.getPackageName(), 0).lastUpdateTime;
            if (installed > 0 && installed <= now) since = Math.max(installed, now - ClipScreens.RECENT);
        } catch (android.content.pm.PackageManager.NameNotFoundException ignored) {}
        prefs.edit().putLong("mediaSince", Math.max(since, prefs.getLong("resumeAfter", 0))).apply();
    }

    File latest() {
        // With history enabled a screenshot remains saved long after its quick tile has expired.
        if (shotSince() == 0 || System.currentTimeMillis() - prefs.getLong("lastShot", 0) >= ClipScreens.RECENT)
            return null;
        String name = prefs.getString("latest", "");
        if (!NAME.matcher(name).matches()) return null;
        File file = new File(directory(), name);
        return file.isFile() && live(file) ? file : null;
    }

    int limit() { return prefs.getInt("count", 10); }
    int hours() { return prefs.getInt("hours", 24); }
    boolean pinned(File file) { return prefs.getBoolean(file.getName(), false); }

    void enable(boolean on) {
        prefs.edit().putLong("since", on ? System.currentTimeMillis() : 0).apply();
        run(this::list);
    }

    private File directory() {
        File root = app.getNoBackupFilesDir();
        if (root == null) throw new IllegalStateException();
        return new File(root, "hb-images");
    }

    static String mime(File file) {
        String name = file.getName();
        return "image/" + name.substring(name.lastIndexOf('.') + 1);
    }

    Uri uri(File file) {
        return new Uri.Builder().scheme("content").authority(app.getPackageName() + ".hb.clipimages")
                .appendPath(file.getName()).build();
    }

    private boolean live(File file) {
        if (file.getName().startsWith("s")) {
            long since = shotSince();
            if (since <= 0) return false;
            long now = System.currentTimeMillis();
            if (file.getName().equals(prefs.getString("latest", "")))
                return now - prefs.getLong("lastShot", 0) < ClipScreens.RECENT;
            long left = prefs.getLong("previousUntil", 0) - now;
            return left > 0 && left <= HANDOFF_MS && nativeHistory()
                    && file.getName().equals(prefs.getString("previousShot", ""))
                    && Long.parseLong(file.getName().substring(1, 14)) >= since;
        }
        long time = Long.parseLong(file.getName().substring(0, 13));
        long since = since();
        return since > 0 && time >= since && (pinned(file) || System.currentTimeMillis() - time < hours() * 3600000L);
    }

    File find(Uri uri) {
        String name = uri.getLastPathSegment();
        if (name == null || !NAME.matcher(name).matches()) return null;
        File file = new File(directory(), name);
        // The extra read window is exclusively for Honeyboard's own async provider.
        if (name.startsWith("s") && !name.equals(prefs.getString("latest", ""))
                && android.os.Binder.getCallingUid() != android.os.Process.myUid()) return null;
        return uri.equals(uri(file)) && file.isFile() && live(file) ? file : null;
    }

    void remove(File file) {
        if (file.delete()) prefs.edit().remove(file.getName()).apply();
    }

    void pin(File file) {
        if (file.isFile() && live(file)) prefs.edit().putBoolean(file.getName(), !pinned(file)).apply();
    }

    // Only the serial worker enumerates, prunes or publishes files. Pinned entries count towards both caps.
    List<File> list() {
        List<File> files = new ArrayList<>();
        File[] entries = directory().listFiles();
        if (entries == null) return files;
        for (File file : entries) {
            if ("incoming.tmp".equals(file.getName())) {
                file.delete();
            } else if (NAME.matcher(file.getName()).matches()) {
                if (!live(file)) remove(file);
                else if (!file.getName().startsWith("s")) files.add(file);
            }
        }
        files.sort((a, b) -> b.getName().compareTo(a.getName()));
        trim(files, 0, 0);
        return files;
    }

    private boolean trim(List<File> files, int reserve, long bytes) {
        for (File file : files) bytes += file.length();
        List<File> evict = new ArrayList<>();
        for (int i = files.size() - 1; i >= 0 && (files.size() - evict.size() + reserve > limit()
                || bytes > TOTAL_LIMIT); i--) {
            File old = files.get(i);
            if (pinned(old)) continue;
            bytes -= old.length();
            evict.add(old);
        }
        if (reserve > 0 && (files.size() - evict.size() + reserve > limit() || bytes > TOTAL_LIMIT)) return false;
        for (File old : evict) {
            remove(old);
            if (old.exists()) return false;
        }
        files.removeAll(evict);
        return true;
    }

    private long temporaryBytes(String key) {
        String name = prefs.getString(key, "");
        return name.startsWith("s") && NAME.matcher(name).matches() ? new File(directory(), name).length() : 0;
    }

    private void retainHandoff(SharedPreferences.Editor edit, List<File> files, long bytes) {
        edit.remove("previousShot").remove("previousUntil");
        long old = prefs.getLong("lastShot", 0);
        if (old <= 0 || !nativeHistory() || old != prefs.getLong("gridShot", 0)) return;
        File previous = latest();
        if (previous == null || !previous.getName().startsWith("s")) return;
        for (File entry : files) bytes += entry.length();
        if (bytes + previous.length() > TOTAL_LIMIT) return;
        long until = Math.min(System.currentTimeMillis() + HANDOFF_MS, old + ClipScreens.RECENT);
        edit.putString("previousShot", previous.getName()).putLong("previousUntil", until);
        // No service/view references. Access checks enforce expiry even if cleanup runs late.
        new android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(() -> run(this::list), HANDOFF_MS);
    }

    boolean save(Uri source, String type, long time, BooleanSupplier valid) throws IOException {
        return save(source, type, time, time, valid, false, null);
    }

    boolean saveShot(Uri source, String type, long time, BooleanSupplier valid) throws IOException {
        return saveShot(source, type, time, time, valid, null);
    }

    boolean saveShot(Uri source, String type, long time, long sourceTime, BooleanSupplier valid,
                     BiConsumer<File, Bitmap> onSaved) throws IOException {
        return save(source, type, time, sourceTime, valid, true, onSaved);
    }

    private boolean save(Uri source, String type, long time, long sourceTime, BooleanSupplier valid, boolean shot,
                         BiConsumer<File, Bitmap> onSaved) throws IOException {
        long consent = shot ? shotSince() : since();
        boolean preview = shot && (since() == 0 || sourceTime < since());
        String key = shot ? "lastShot" : "last";
        if (consent == 0 || sourceTime < consent || time <= handled(key) || !valid.getAsBoolean()) return false;
        File root = directory();
        if (!root.isDirectory() && !root.mkdirs()) throw new IOException();
        File file = new File(root, (preview ? "s" : "") + time + "-" + UUID.randomUUID() + "." + type.substring(6));
        if (!NAME.matcher(file.getName()).matches()) throw new IOException();
        List<File> files = list();
        File stage = new File(root, "incoming.tmp");
        try {
            try (InputStream input = app.getContentResolver().openInputStream(source);
                 FileOutputStream out = new FileOutputStream(stage)) {
                if (input == null) throw new IOException();
                byte[] buffer = new byte[32768];
                long total = 0;
                for (int n; (n = input.read(buffer)) != -1;) {
                    if (!valid.getAsBoolean()) return false;
                    if (n == 0) throw new IOException();
                    if ((total += n) > FILE_LIMIT) throw new Refused();
                    out.write(buffer, 0, n);
                }
            }
            Bitmap verified = thumbnail(stage, type);
            if (verified == null) {
                if (unsuitable(stage, type)) throw new Refused();
                throw new IOException();
            }
            if (!valid.getAsBoolean() || (shot ? shotSince() : since()) != consent
                    || !preview && (since() == 0 || sourceTime < since())) return false;
            long reserved = shot ? 0 : temporaryBytes("latest") + temporaryBytes("previousShot");
            if (!preview && !trim(files, 1, stage.length() + reserved)) {
                // A full set of pins blocks archival, but the normal short-lived shot can
                // still feed the Samsung grid without evicting pins or exceeding the byte cap.
                if (!shot) throw new Full();
                preview = true;
                file = new File(root, "s" + file.getName());
            }
            if (preview) {
                long bytes = stage.length();
                for (File entry : files) bytes += entry.length();
                if (bytes > TOTAL_LIMIT) throw new Full();
            }
            if (!stage.renameTo(file)) throw new IOException();
            SharedPreferences.Editor edit = prefs.edit().putLong(key, time);
            if (shot) {
                retainHandoff(edit, files, file.length());
                edit.putString("latest", file.getName());
                // Remember only new, opted-in handoffs. Never backfill an old or deleted grid entry.
                edit.putLong("shotSourceTime", sourceTime);
                if (acceptsNative(sourceTime)) edit.putLong("pendingGridShot", time);
                else edit.remove("pendingGridShot");
            }
            edit.apply();
            if (shot) list();
            if (onSaved != null) onSaved.accept(file, verified);
            return true;
        } finally {
            if (stage.exists()) stage.delete();
        }
    }

    private static BitmapFactory.Options bounds(File file) {
        BitmapFactory.Options opts = new BitmapFactory.Options();
        opts.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(file.getPath(), opts);
        return opts;
    }

    private static boolean matches(BitmapFactory.Options opts, String type) {
        return type.equals(opts.outMimeType) || "image/heic".equals(type) && "image/heif".equals(opts.outMimeType);
    }

    // Only a header that was read completely can rule a file out. Anything else may still be written.
    private static boolean unsuitable(File file, String type) {
        BitmapFactory.Options opts = bounds(file);
        return opts.outMimeType != null && opts.outWidth > 0 && opts.outHeight > 0
                && (!matches(opts, type) || (long) opts.outWidth * opts.outHeight > PIXEL_LIMIT);
    }

    static Bitmap thumbnail(File file, String type) {
        BitmapFactory.Options opts = bounds(file);
        if (!matches(opts, type)) return null;
        return sample(opts) ? BitmapFactory.decodeFile(file.getPath(), opts) : null;
    }

    static boolean sample(BitmapFactory.Options opts) {
        if (opts.outWidth <= 0 || opts.outHeight <= 0 || (long) opts.outWidth * opts.outHeight > PIXEL_LIMIT)
            return false;
        opts.inSampleSize = 1;
        while (Math.max(opts.outWidth, opts.outHeight) / opts.inSampleSize > 192) opts.inSampleSize *= 2;
        opts.inJustDecodeBounds = false;
        return true;
    }
}
