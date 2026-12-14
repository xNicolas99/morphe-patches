package org.ungoogled.samsungkeyboard;

import android.content.ClipData;
import android.content.ClipDescription;
import android.content.ClipboardManager;
import android.content.ContentResolver;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.inputmethodservice.InputMethodService;
import android.net.Uri;
import android.os.Handler;
import android.os.Process;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputConnection;
import android.view.inputmethod.InputContentInfo;
import android.widget.ImageButton;
import android.widget.Toast;

import java.lang.ref.WeakReference;
import java.util.Locale;
import java.util.concurrent.SynchronousQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

/** Offer the current image clip in an opted-in IME session. Never read or archive image bytes. */
final class ClipboardImages implements ClipboardManager.OnPrimaryClipChangedListener {
    private static final String[] FORMATS = {
            "image/png", "image/jpeg", "image/webp", "image/gif", "image/heif", "image/heic", "image/avif", "image/bmp"
    };
    // A provider can block getType(). Don't block the keyboard or queue requests behind a stalled provider.
    private static final ThreadPoolExecutor TYPES =
            new ThreadPoolExecutor(0, 2, 1, TimeUnit.SECONDS, new SynchronousQueue<>());
    private static ClipboardImages active;

    private final WeakReference<InputMethodService> owner;
    private final ClipboardManager clipboard;
    private final Consumer<InputMethodService> refresh;
    private boolean checked;
    private Image current;

    private ClipboardImages(InputMethodService service, Consumer<InputMethodService> refresh) {
        owner = new WeakReference<>(service);
        clipboard = service.getApplicationContext().getSystemService(ClipboardManager.class);
        this.refresh = refresh;
    }

    static void watch(InputMethodService service, Consumer<InputMethodService> refresh) {
        if (active != null) active.detach();
        try {
            ClipboardImages session = new ClipboardImages(service, refresh);
            if (session.clipboard == null) return;
            session.clipboard.addPrimaryClipChangedListener(session);
            active = session;
        } catch (RuntimeException ignored) {
            // Missing clipboard service or listener permission. Retry on the next input view.
        }
    }

    static void stop(InputMethodService service) {
        if (active != null && active.owner.get() == service) active.detach();
    }

    private void detach() {
        active = null;
        current = null;
        try {
            clipboard.removePrimaryClipChangedListener(this);
        } catch (RuntimeException ignored) {}
    }

    @Override public void onPrimaryClipChanged() {
        if (active != this) return;
        checked = false;
        current = null;
        InputMethodService service = owner.get();
        try {
            if (service == null) detach();
            else if (service.isInputViewShown()) refresh.accept(service);
        } catch (RuntimeException ignored) {
            if (active == this) detach();
        }
    }

    static View create(InputMethodService service) {
        try {
            ClipboardImages session = active;
            EditorInfo info = service.getCurrentInputEditorInfo();
            InputConnection connection = service.getCurrentInputConnection();
            if (session == null || session.owner.get() != service || connection == null || info == null
                    || !service.isInputViewShown() || !CompletionWords.allowed(info.inputType, info.imeOptions)
                    || info.contentMimeTypes == null || info.contentMimeTypes.length == 0) return null;
            // Word suggestions can redraw for every keystroke. Read the clip only once per change.
            if (!session.checked) {
                session.checked = true;
                session.current = session.read(service, info, null);
            }
            return session.current == null ? null : new Paste(service, session, info, connection);
        } catch (RuntimeException ignored) {
            return null;
        }
    }

    private static boolean accepts(ClipDescription description, EditorInfo editor, String actual) {
        if (description == null || editor.contentMimeTypes == null || !description.hasMimeType("image/*")
                || (description.getExtras() != null
                && description.getExtras().getBoolean(ClipDescription.EXTRA_IS_SENSITIVE))) return false;
        for (String type : FORMATS) {
            if (actual != null && !type.equals(actual)) continue;
            boolean offered = false;
            for (int i = 0; i < description.getMimeTypeCount(); i++) {
                String mime = description.getMimeType(i);
                if (type.equals(mime) || "image/*".equals(mime)) offered = true;
            }
            if (!offered) continue;
            for (String mime : editor.contentMimeTypes) {
                if (mime != null && ClipDescription.compareMimeTypes(type, mime)) return true;
            }
        }
        return false;
    }

    private static final class Image {
        final Uri uri;
        final long time;
        Image(Uri uri, long time) { this.uri = uri; this.time = time; }
    }

    private Image read(InputMethodService service, EditorInfo editor, String actual) {
        if (!accepts(clipboard.getPrimaryClipDescription(), editor, actual)) return null;
        ClipData clip = clipboard.getPrimaryClip();
        if (clip == null || clip.getItemCount() != 1 || !accepts(clip.getDescription(), editor, actual)) return null;
        Uri uri = clip.getItemAt(0).getUri();
        if (uri == null || !"content".equals(uri.getScheme()) || uri.getAuthority() == null
                || uri.getAuthority().isEmpty() || uri.getUserInfo() != null) return null;
        // Only re-grant an explicit read grant from Android. Never rely on broader app permissions.
        if (service.checkUriPermission(uri, Process.myPid(), Process.myUid(), Intent.FLAG_GRANT_READ_URI_PERMISSION)
                != PackageManager.PERMISSION_GRANTED) return null;
        return new Image(uri, clip.getDescription().getTimestamp());
    }

    private static final class Paste extends ImageButton {
        private final InputMethodService service;
        private final ClipboardImages session;
        private final EditorInfo editor;
        private final InputConnection connection;
        private final Image image;
        private final boolean german = "de".equals(Locale.getDefault().getLanguage());

        Paste(InputMethodService service, ClipboardImages session, EditorInfo editor, InputConnection connection) {
            super(service);
            this.service = service;
            this.session = session;
            this.editor = editor;
            this.connection = connection;
            image = session.current;
            setImageResource(android.R.drawable.ic_menu_gallery);
            setContentDescription(german ? "Bild einfügen" : "Paste image");
            setFilterTouchesWhenObscured(true);
            int size = Math.round(48 * service.getResources().getDisplayMetrics().density);
            setMinimumHeight(size);
            setMinimumWidth(size);
            setOnClickListener(v -> {
                try {
                    if (!valid(null)) {
                        failed();
                        return;
                    }
                    setEnabled(false);
                    resolve(service.getApplicationContext().getContentResolver(), image.uri, getHandler(),
                            new WeakReference<>(this));
                } catch (RuntimeException ignored) {
                    failed();
                }
            });
        }

        private boolean valid(String actual) {
            if (!isShown() || !service.isInputViewShown() || session != active || image != session.current
                    || editor != service.getCurrentInputEditorInfo() || connection != service.getCurrentInputConnection()
                    || !CompletionWords.allowed(editor.inputType, editor.imeOptions)) return false;
            Image now = session.read(service, editor, actual);
            return now != null && now.time == image.time && now.uri.equals(image.uri);
        }

        private void insert(String type) {
            setEnabled(true);
            try {
                if (type != null && valid(type)) {
                    // Discard the source label, text, extras, intents and any link metadata.
                    InputContentInfo content = new InputContentInfo(image.uri,
                            new ClipDescription("Image", new String[]{type}));
                    if (connection.commitContent(content, InputConnection.INPUT_CONTENT_GRANT_READ_URI_PERMISSION,
                            null)) return;
                }
            } catch (RuntimeException ignored) {}
            failed();
        }

        private void failed() {
            setEnabled(true);
            if (!isShown() || session != active) return;
            try {
                Toast.makeText(service, german ? "Bild nicht verfügbar." : "Image unavailable.",
                        Toast.LENGTH_SHORT).show();
            } catch (RuntimeException ignored) {}
        }
    }

    private static void resolve(ContentResolver resolver, Uri uri, Handler main, WeakReference<Paste> pending) {
        TYPES.execute(() -> {
            String type = null;
            try {
                type = resolver.getType(uri);
            } catch (RuntimeException ignored) {}
            String result = type;
            main.post(() -> {
                Paste button = pending.get();
                pending.clear();
                if (button != null) button.insert(result);
            });
        });

        // A slow provider must never paste unexpectedly long after the tap.
        main.postDelayed(() -> {
            Paste button = pending.get();
            pending.clear();
            if (button != null) button.failed();
        }, 3000);
    }
}
