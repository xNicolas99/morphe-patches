package org.ungoogled.samsungkeyboard;

import android.content.ClipData;
import android.content.ClipDescription;
import android.content.ClipboardManager;
import android.content.ContentValues;
import android.content.Context;
import android.net.Uri;
import android.os.Binder;
import android.os.Process;
import android.util.Log;

import com.samsung.android.content.clipboard.SemClipboardManager;

/**
 * The keyboard's clipboard off One UI. On a Galaxy phone Samsung's clipboard service hands the keyboard every copy and
 * the keyboard keeps its own clipboard history; elsewhere there is no such service, so the keyboard hid its clipboard.
 * This stands in for the service (Services answers "semclipboard" with it): it says the clipboard is on, and as the
 * phone's keyboard (which Android lets read the clipboard) it adds each copied text to the keyboard's history through
 * the keyboard's own clipboard provider, as Samsung's service does. Everything stays on the phone.
 */
public final class LocalClipboard extends SemClipboardManager {
    private static final String TAG = "UA";

    private static LocalClipboard instance;

    private final Context context;
    private boolean listening;
    private long lastTimestamp;

    private LocalClipboard(Context context) {
        this.context = context;
    }

    /** The one stand-in for the process; the first call starts listening to the phone's clipboard. */
    static synchronized LocalClipboard get(Context context) {
        if (instance == null) {
            Context app = context.getApplicationContext();
            instance = new LocalClipboard(app != null ? app : context);
        }
        // A service lookup or registration can fail during startup. Retry on the next lookup.
        if (!instance.listening) instance.listen();
        return instance;
    }

    @Override
    public boolean isEnabled() {
        return true;
    }

    private void listen() {
        try {
            ClipboardManager clipboard = context.getSystemService(ClipboardManager.class);
            if (clipboard == null) return;
            clipboard.addPrimaryClipChangedListener(() -> add(clipboard));
            listening = true;
        } catch (RuntimeException e) {
            Log.w(TAG, "clipboard: not listening");
        }
    }

    private static boolean mayKeep(ClipDescription description) {
        return description != null && (description.getExtras() == null
                || !description.getExtras().getBoolean(ClipDescription.EXTRA_IS_SENSITIVE));
    }

    /** Adds the phone's current clip to the keyboard's history, unless it is the one added last. */
    private synchronized void add(ClipboardManager clipboard) {
        try {
            // Skip sensitive copies before requesting their contents. The clip can change between calls.
            if (!mayKeep(clipboard.getPrimaryClipDescription())) return;
            ClipData clip = clipboard.getPrimaryClip();
            if (clip == null || clip.getItemCount() == 0) return;
            ClipDescription description = clip.getDescription();
            if (!mayKeep(description)) return;
            ClipData.Item item = clip.getItemAt(0);
            CharSequence text = item.getText();
            if (text == null || text.length() == 0) return;
            // Android can notify twice for one clip, e.g. after classification. Keep only the
            // system timestamp, so a new copy of the same text can be restored after deletion.
            long timestamp = description.getTimestamp();
            if (timestamp > 0 && timestamp == lastTimestamp) return;

            // The description covers every item. Only advertise the formats we actually store.
            String html = item.getHtmlText();
            ContentValues values = new ContentValues();
            values.put("time_stamp", System.currentTimeMillis());
            values.put("caller_app_uid", Process.myUid());
            values.put("user_id", Process.myUserHandle().hashCode());
            values.put("clip_label", description.getLabel() != null ? description.getLabel().toString() : "");
            values.put("clip_mimetypes", html == null ? ClipDescription.MIMETYPE_TEXT_PLAIN
                    : ClipDescription.MIMETYPE_TEXT_HTML + "," + ClipDescription.MIMETYPE_TEXT_PLAIN);
            values.put("clip_text", text.toString());
            if (html != null) values.put("clip_html", html);
            context.getContentResolver().insert(
                    Uri.parse("content://" + context.getPackageName() + ".provider.RichcontentProvider/clipboard"), values);
            // Build 594075400 returns null even when it accepted the copy, so null is no failure. An exception
            // is, and leaves the clip open for its next notification. Copying again always has a new timestamp.
            lastTimestamp = timestamp;
        } catch (RuntimeException e) {
            // A provider exception may contain the inserted values.
            Log.w(TAG, "clipboard: copy not kept");
        }
    }

    /**
     * The keyboard's clipboard answers only Samsung's own packages by name, the keyboard's included: under another
     * package name (Change package name) it refused the keyboard its own clipboard history.
     */
    public static boolean isSelfPackage(String caller) {
        String own = android.app.Application.getProcessName();
        if (own == null || caller == null || Binder.getCallingUid() != Process.myUid()) return false;
        int colon = own.indexOf(':');
        return caller.equals(colon >= 0 ? own.substring(0, colon) : own);
    }

    /** The keyboard's providers trust only Samsung's signature; its own calls (this class's) come from itself. */
    public static boolean isSelf(Context context, String caller) {
        return context != null && caller != null && Binder.getCallingUid() == Process.myUid()
                && caller.equals(context.getPackageName());
    }
}
