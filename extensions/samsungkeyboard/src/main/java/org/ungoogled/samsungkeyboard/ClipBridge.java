package org.ungoogled.samsungkeyboard;

import android.content.ContentValues;
import android.net.Uri;
import android.os.Process;

/** Honeyboard reads clip_uri and copies the image into its ordinary clipboard grid asynchronously. */
final class ClipBridge {
    private ClipBridge() {}

    // Set by the patcher when no provider check in this APK accepts the keyboard's own calls.
    static boolean refusesOwnCalls() { return false; }

    // Called on the serial clipboard worker after permission, type and session checks.
    static void send(ClipStore store, Uri uri, String type, long time, boolean shot) {
        if (!store.acceptsNative(shot ? store.prefs.getLong("shotSourceTime", time) : time)
                 || !ClipboardImages.supported(type) || uri == null
                || !"content".equals(uri.getScheme()) || uri.getAuthority() == null || uri.getUserInfo() != null
                || time <= 0 || time > System.currentTimeMillis() || (shot && store.shotSince() <= 0)) return;
        String key = shot ? "gridShot" : "gridCopy";
        if (store.handled(key) >= time) return;
        ContentValues values = new ContentValues();
        values.put("time_stamp", time);
        values.put("caller_app_uid", Process.myUid());
        values.put("user_id", Process.myUserHandle().hashCode());
        values.put("clip_label", "");
        values.put("clip_mimetypes", type);
        values.put("clip_uri", uri.toString());
        values.put("skip_continuity", true);
        try {
            Uri target = Uri.parse("content://" + store.app.getPackageName() + ".provider.RichcontentProvider/clipboard");
            // Build 594075400 returns null even when its coroutine accepted the insert.
            store.app.getContentResolver().insert(target, values);
            android.content.SharedPreferences.Editor result = store.prefs.edit().putLong(key, time);
            if (shot) result.remove("pendingGridShot");
            result.apply();
        } catch (RuntimeException ignored) {
            // A missing vendor provider must never break the independent tap-to-paste action.
        }
    }
}
