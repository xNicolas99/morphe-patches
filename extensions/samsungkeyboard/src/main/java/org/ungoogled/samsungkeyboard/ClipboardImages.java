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
import android.os.Looper;
import android.os.Process;
import android.text.InputType;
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
    private final Handler main = new Handler(Looper.getMainLooper());
    private Image probe;
    private Paste pending;
    private boolean checked;
    private int revision, retries;
    private boolean scheduled;

    private void retry() {
        if (scheduled || retries >= 2 || active != this) return;
        scheduled = true;
        int ticket = revision;
        main.postDelayed(() -> {
            if (active != this || ticket != revision) return;
            scheduled = false;
            checked = false;
            InputMethodService service = owner.get();
            if (service != null && service.isInputViewShown()) refresh.accept(service);
        }, ++retries == 1 ? 200 : 650);
    }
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
        probe = null;
        pending = null;
        current = null;
        try {
            clipboard.removePrimaryClipChangedListener(this);
        } catch (RuntimeException ignored) {}
    }

    @Override public void onPrimaryClipChanged() {
        if (active != this) return;
        revision++;
        retries = 0;
        scheduled = false;
        checked = false;
        probe = null;
        pending = null;
        current = null;
        InputMethodService service = owner.get();
        try {
            if (service == null) detach();
            else if (service.isInputViewShown()) refresh.accept(service);
        } catch (RuntimeException ignored) {
            if (active == this) detach();
        }
    }

    static boolean allowed(EditorInfo info) {
        if (info == null || (info.imeOptions & EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING) != 0) return false;
        int kind = info.inputType & (InputType.TYPE_MASK_CLASS | InputType.TYPE_MASK_VARIATION);
        return kind == InputType.TYPE_CLASS_TEXT
                || kind == (InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_SHORT_MESSAGE)
                || kind == (InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_LONG_MESSAGE)
                || kind == (InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_WEB_EDIT_TEXT);
    }

    static View create(InputMethodService service) {
        try {
            ClipboardImages session = active;
            EditorInfo info = service.getCurrentInputEditorInfo();
            InputConnection connection = service.getCurrentInputConnection();
            if (session == null || session.owner.get() != service || connection == null || info == null
                    || !service.isInputViewShown() || !allowed(info)
                    || info.contentMimeTypes == null || info.contentMimeTypes.length == 0) return null;
            // Word suggestions can redraw for every keystroke. Read the clip only once per change.
            if (!session.checked) {
                session.checked = true;
                try {
                    Image candidate = session.read(service, info, null);
                    if (candidate != null && candidate.generic) session.identify(service, info, connection, candidate);
                    else session.current = candidate;
                } catch (RuntimeException unavailable) {
                    session.retry();
                }
            }
            return session.current == null ? null : new Paste(service, session, info, connection);
        } catch (RuntimeException ignored) {
            return null;
        }
    }

    // A raw content URI often advertises only text/uri-list. Never override an explicit type.
    private static boolean generic(ClipDescription description) {
        for (int i = 0; i < description.getMimeTypeCount(); i++) {
            String type = description.getMimeType(i);
            if (!"text/uri-list".equals(type) && !"application/octet-stream".equals(type)
                    && !"*/*".equals(type)) return false;
        }
        return description.getMimeTypeCount() > 0;
    }

    private void identify(InputMethodService service, EditorInfo info, InputConnection connection, Image image) {
        probe = image;
        resolve(service.getApplicationContext().getContentResolver(), image.uri, main, type -> {
            if (active != this || probe != image) return;
            probe = null;
            try {
                if (type == null) {
                    retry();
                    return;
                }
                if (!service.isInputViewShown() || service.getCurrentInputEditorInfo() != info
                        || service.getCurrentInputConnection() != connection
                        || !allowed(info)) return;
                if (image.matches(read(service, info, type))) {
                    current = image;
                    refresh.accept(service);
                }
            } catch (RuntimeException unavailable) { retry(); }
        });
    }

    private static boolean accepts(ClipDescription description, EditorInfo editor, String actual) {
        if (description == null || editor.contentMimeTypes == null
                || (description.getExtras() != null
                && description.getExtras().getBoolean(ClipDescription.EXTRA_IS_SENSITIVE))) return false;
        for (String type : FORMATS) {
            if (actual != null && !type.equals(actual)) continue;
            boolean offered = generic(description);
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
        final boolean generic;
        Image(Uri uri, ClipDescription description) {
            this.uri = uri;
            time = description.getTimestamp();
            generic = generic(description);
        }

        boolean matches(Image other) {
            return other != null && other.time == time && other.uri.equals(uri);
        }
    }

    private Image read(InputMethodService service, EditorInfo editor, String actual) {
        ClipDescription description = clipboard.getPrimaryClipDescription();
        if (description == null) {
            retry();
            return null;
        }
        if (!accepts(description, editor, actual)) return null;
        ClipData clip = clipboard.getPrimaryClip();
        if (clip == null) {
            retry();
            return null;
        }
        if (clip.getItemCount() != 1 || !accepts(clip.getDescription(), editor, actual)) return null;
        Uri uri = clip.getItemAt(0).getUri();
        if (uri == null || !"content".equals(uri.getScheme()) || uri.getAuthority() == null
                || uri.getAuthority().isEmpty() || uri.getUserInfo() != null) return null;
        // Only re-grant an explicit read grant from Android. Never rely on broader app permissions.
        if (service.checkUriPermission(uri, Process.myPid(), Process.myUid(), Intent.FLAG_GRANT_READ_URI_PERMISSION)
                != PackageManager.PERMISSION_GRANTED) {
            retry();
            return null;
        }
        return new Image(uri, clip.getDescription());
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
                    if (session.pending != null) return;
                    if (!isShown() || !valid(null)) {
                        failed();
                        return;
                    }
                    setEnabled(false);
                    // The row may replace this button during a redraw. The IME session owns the tap.
                    session.pending = this;
                    resolve(service.getApplicationContext().getContentResolver(), image.uri, getHandler(), type -> {
                        if (session.pending != this) return;
                        session.pending = null;
                        insert(type);
                    });
                } catch (RuntimeException ignored) {
                    session.pending = null;
                    failed();
                }
            });
        }

        private boolean valid(String actual) {
            if (!service.isInputViewShown() || session != active || image != session.current
                    || editor != service.getCurrentInputEditorInfo() || connection != service.getCurrentInputConnection()
                    || !allowed(editor)) return false;
            return image.matches(session.read(service, editor, actual));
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
            if (!service.isInputViewShown() || session != active) return;
            try {
                Toast.makeText(service, german ? "Bild nicht verfügbar." : "Image unavailable.",
                        Toast.LENGTH_SHORT).show();
            } catch (RuntimeException ignored) {}
        }
    }

    private static void resolve(ContentResolver resolver, Uri uri, Handler main, Consumer<String> callback) {
        // Only the main thread touches the callback. A timeout releases all view/session references
        // even if the document provider never returns.
        java.util.concurrent.atomic.AtomicReference<Consumer<String>> pending =
                new java.util.concurrent.atomic.AtomicReference<>(callback);
        TYPES.execute(() -> {
            String type = null;
            try {
                type = resolver.getType(uri);
            } catch (RuntimeException ignored) {}
            String result = type;
            main.post(() -> {
                Consumer<String> done = pending.getAndSet(null);
                if (done != null) done.accept(result);
            });
        });
        main.postDelayed(() -> {
            Consumer<String> done = pending.getAndSet(null);
            if (done != null) done.accept(null);
        }, 3000);
    }
}
