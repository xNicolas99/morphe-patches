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

/** Offer the current image clip in an opted-in IME session. Honeyboard manages its own clipboard grid. */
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
    private ClipShelf shelf;
    private ClipPrivatePaste privatePaste;
    // Text-only editors (including passwords) never get an image shelf or a media observer.
    private EditorInfo textEditor;
    private InputConnection textConnection;
    private volatile int revision;
    private int retries;
    private boolean scheduled;
    private int startRetries;
    private boolean startPosted, resumePosted;

    // A clipboard change invalidates a URI probe, but not an editor that is still starting.
    private void retryStart() {
        if (active != this || startPosted || startRetries >= 4) return;
        startPosted = true;
        main.postDelayed(() -> {
            startPosted = false;
            InputMethodService service = owner.get();
            if (active == this && service != null && (shelf == null || !checked)) update(service);
        }, 150 << startRetries++);
    }

    // Selection and layout can signal a newly connected editor after the startup window.
    // Never touch the clipboard or change the view hierarchy inside a layout callback.
    static void resumeIfNeeded(InputMethodService service) {
        ClipboardImages session = active;
        if (session == null || session.owner.get() != service || session.resumePosted) return;
        try {
            if (session.shelf != null) {
                if (!service.isInputViewShown() && session.shelf.sameField()) {
                    session.shelf.resumeScreens();
                    return;
                }
                if (session.checked && session.shelf.valid()) {
                    session.shelf.resumeScreens();
                    return;
                }
            } else if (!service.isInputViewShown() || service.getCurrentInputConnection() == null
                    || service.getCurrentInputEditorInfo() == null
                    || (session.textEditor == service.getCurrentInputEditorInfo()
                    && session.textConnection == service.getCurrentInputConnection()
                    && !allowed(session.textEditor))) return;
            session.resumePosted = true;
            session.main.post(() -> {
                session.resumePosted = false;
                if (active == session) update(service);
            });
        } catch (RuntimeException ignored) {
            // The input view can disappear during layout.
        }
    }

    private void retry() {
        if (scheduled || retries >= 2 || active != this) return;
        scheduled = true;
        int ticket = revision;
        main.postDelayed(() -> {
            if (active != this || ticket != revision) return;
            scheduled = false;
            checked = false;
            InputMethodService service = owner.get();
            if (service == null) return;
            if (textEditor != null) {
                EditorInfo editor = textEditor;
                InputConnection connection = textConnection;
                textEditor = null;
                textConnection = null;
                try {
                    if (editor != service.getCurrentInputEditorInfo() || !service.isInputViewShown()
                            || connection != service.getCurrentInputConnection()) return;
                } catch (RuntimeException unavailable) {
                    return;
                }
            }
            refresh.accept(service);
        }, ++retries == 1 ? 200 : 650);
    }
    private Image current;

    private ClipboardImages(InputMethodService service, Consumer<InputMethodService> refresh) {
        owner = new WeakReference<>(service);
        clipboard = service.getApplicationContext().getSystemService(ClipboardManager.class);
        this.refresh = refresh;
    }

    private boolean restarting;

    private boolean canRestart(InputMethodService service, EditorInfo next) {
        try {
            return owner.get() == service && shelf != null && shelf.canRestart(next);
        } catch (RuntimeException unavailable) {
            return false;
        }
    }

    static boolean prepareRestart(InputMethodService service, EditorInfo next) {
        ClipboardImages session = active;
        if (session == null || !session.canRestart(service, next)) return false;
        // Never preserve a copied image after a silent clipboard change or grant loss.
        try {
            Image old = session.current;
            if (old == null || old.time <= 0 || !old.matches(session.read(service, null, old.resolved)))
                session.shelf.discardCopy();
            session.resetClip();
            session.shelf = session.shelf.restart(next);
        } catch (RuntimeException unavailable) {
            return false;
        }
        session.restarting = true;
        session.startRetries = 0;
        return true;
    }

    static void watch(InputMethodService service, Consumer<InputMethodService> refresh) {
        if (active != null && active.restarting && active.canRestart(service, service.getCurrentInputEditorInfo())) {
            active.restarting = false;
            return;
        }
        if (active != null) active.detach();
        try {
            ClipboardImages session = new ClipboardImages(service, refresh);
            active = session;
            if (session.clipboard != null) session.clipboard.addPrimaryClipChangedListener(session);
        } catch (RuntimeException ignored) {
            // Missing clipboard service or listener permission. Retry on the next input view.
        }
    }

    static void stop(InputMethodService service) {
        if (active != null && active.owner.get() == service) active.detach();
    }

    private void detach() {
        active = null;
        resetClip();
        if (shelf != null) shelf.close();
        try {
            clipboard.removePrimaryClipChangedListener(this);
        } catch (RuntimeException ignored) {}
    }

    private void resetClip() {
        if (privatePaste != null) privatePaste.close();
        privatePaste = null;
        textEditor = null;
        textConnection = null;
        revision++;
        retries = 0;
        scheduled = false;
        checked = false;
        probe = null;
        pending = null;
        current = null;
    }

    @Override public void onPrimaryClipChanged() {
        if (active != this) return;
        resetClip();
        InputMethodService service = owner.get();
        try {
            if (service == null) detach();
            else if (service.isInputViewShown()) refresh.accept(service);
            else {
                // A toolbar layout may run before we can read the replacement clip.
                if (shelf != null) shelf.discardCopy();
                retryStart();
            }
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

    static String normalize(String type) {
        if (type == null) return null;
        int end = type.indexOf(';');
        String value = (end < 0 ? type : type.substring(0, end)).trim().toLowerCase(Locale.ROOT);
        return "image/jpg".equals(value) ? "image/jpeg" : value;
    }

    static boolean supported(String type) {
        for (String format : FORMATS) if (format.equals(type)) return true;
        return false;
    }

    static boolean compatible(EditorInfo editor, String type) {
        if (editor == null) return true; // capture only, no destination
        if (editor.contentMimeTypes == null) return false;
        for (String mime : editor.contentMimeTypes)
            if (mime != null && ClipDescription.compareMimeTypes(type, normalize(mime))) return true;
        return false;
    }

    /** The clipboard has its own lifecycle. It never requests a word row or shifts IME insets. */
    static void update(InputMethodService service) {
        ClipboardImages session = active;
        if (session == null || session.owner.get() != service) return;
        try {
            if (session.shelf != null && !session.shelf.sameField()) {
                // Discard the old editor's pending taps, thumbnail requests and media observer.
                watch(service, session.refresh);
                session = active;
                if (session == null) return;
            }
            if (!service.isInputViewShown() || service.getCurrentInputConnection() == null
                    || service.getCurrentInputEditorInfo() == null) {
                if (session.shelf != null) session.shelf.resumeScreens();
                session.retryStart();
                return;
            }
            EditorInfo info = service.getCurrentInputEditorInfo();
            if (session.textEditor != null && (session.textEditor != info
                    || session.textConnection != service.getCurrentInputConnection() || allowed(info)))
                session.resetClip();
            if (!allowed(info)) {
                if (session.textEditor == null) {
                    session.textEditor = info;
                    session.textConnection = service.getCurrentInputConnection();
                    if (ClipPrivatePaste.supports(info) && session.clipboard != null) {
                        try {
                            if (session.describe(service) == null) session.retry();
                        } catch (RuntimeException unavailable) {
                            session.retry();
                        }
                    }
                }
                return;
            }
            if (session.shelf != null) session.shelf.resumeScreens();
            create(service, true);
            if (session != active || session.shelf == null || !session.shelf.valid()) return;
            Image image = session.current;
            session.shelf.present(image == null ? null : image.uri, image == null ? 0 : image.time);
        } catch (RuntimeException ignored) {
            // OEMs can replace the window while the IME is starting.
        }
    }

    static View create(InputMethodService service) { return create(service, false); }

    private static View create(InputMethodService service, boolean inline) {
        try {
            ClipboardImages session = active;
            EditorInfo info = service.getCurrentInputEditorInfo();
            InputConnection connection = service.getCurrentInputConnection();
            if (session == null || session.owner.get() != service || connection == null || info == null
                    || !service.isInputViewShown() || !allowed(info)) return null;
            if (session.shelf == null) session.shelf = new ClipShelf(service, () -> {
                if (active == session) session.refresh.accept(service);
            });
            boolean store = session.shelf.history();
            if (!inline && !store && (info.contentMimeTypes == null || info.contentMimeTypes.length == 0)) {
                session.shelf.status = ClipStatus.EDITOR;
                return null;
            }
            // Word suggestions can redraw for every keystroke. Read the clip only once per change.
            if (!session.checked) {
                session.checked = true;
                try {
                    Image candidate = session.read(service, store || inline ? null : info, null, session.describe(service));
                    if (candidate != null) {
                        if (!candidate.generic && (inline || accepts(candidate.description, info, null))) {
                            session.current = candidate;
                            if (!accepts(candidate.description, info, null)) session.shelf.status = ClipStatus.EDITOR;
                        }
                        if (candidate.generic || store || inline) session.identify(service, info, connection, candidate, inline);
                    }
                } catch (RuntimeException unavailable) {
                    session.shelf.status = ClipStatus.BUSY;
                    session.retry();
                }
            }
            // Samsung owns the toolbar tap. Only an explicit paste action needs an editor target.
            if (inline) return null;
            if (session.current == null) return session.shelf.quick();
            if (!accepts(session.current.description, info, session.current.resolved)) return null;
            return new Paste(service, session, info, connection);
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

    private void identify(InputMethodService service, EditorInfo info, InputConnection connection, Image image, boolean inline) {
        probe = image;
        resolve(service.getApplicationContext().getContentResolver(), image.uri, main, type -> {
            if (active != this || probe != image) return;
            probe = null;
            try {
                if (type == null) {
                    shelf.status = ClipStatus.BUSY;
                    retry();
                    return;
                }
                if (service.getCurrentInputEditorInfo() != info
                        || service.getCurrentInputConnection() != connection
                        || !allowed(info)) return;
                if (!service.isInputViewShown()) {
                    // Re-read the current clip when visible. Never queue a hidden capture.
                    checked = false;
                    retryStart();
                    return;
                }
                if (image.matches(read(service, inline || shelf.history() ? null : info, type))
                        && accepts(image.description, null, type)) {
                    int ticket = revision;
                    shelf.capture(image.uri, type, image.time, () -> ticket == revision);
                    if (!compatible(info, type)) shelf.status = ClipStatus.EDITOR;
                    image.resolved = type;
                    if (image.generic && (inline || compatible(info, type))) {
                        current = image;
                        refresh.accept(service);
                    }
                }
            } catch (RuntimeException unavailable) { retry(); }
        });
    }

    private static boolean accepts(ClipDescription description, EditorInfo editor, String actual) {
        if (description == null
                || (description.getExtras() != null
                && description.getExtras().getBoolean(ClipDescription.EXTRA_IS_SENSITIVE))) return false;
        for (String type : FORMATS) {
            if (actual != null && !type.equals(actual)) continue;
            boolean offered = generic(description);
            for (int i = 0; i < description.getMimeTypeCount(); i++) {
                String mime = normalize(description.getMimeType(i));
                if (type.equals(mime) || "image/*".equals(mime)) offered = true;
            }
            if (offered && compatible(editor, type)) return true;
        }
        return false;
    }

    private static final class Image {
        final Uri uri;
        final long time;
        final ClipDescription description;
        final boolean generic;
        String resolved;
        Image(Uri uri, ClipDescription description) {
            this.uri = uri;
            this.description = description;
            time = description.getTimestamp();
            generic = generic(description);
        }

        boolean matches(Image other) {
            return other != null && other.time == time && other.uri.equals(uri);
        }
    }

    private Image reject(ClipDescription description, EditorInfo editor, String type) {
        if (description.getExtras() != null && description.getExtras().getBoolean(ClipDescription.EXTRA_IS_SENSITIVE))
            shelf.status = ClipStatus.SENSITIVE;
        else if (accepts(description, null, type)) shelf.status = ClipStatus.EDITOR;
        else shelf.status = description.hasMimeType("image/*") || generic(description) ? ClipStatus.TYPE : ClipStatus.EMPTY;
        return null;
    }

    // Only the initial check may offer paste. Image retries and deferred validations cannot re-arm a tap.
    private ClipDescription describe(InputMethodService service) {
        ClipDescription description = clipboard == null ? null : clipboard.getPrimaryClipDescription();
        if (privatePaste == null)
            privatePaste = ClipPrivatePaste.offer(service, clipboard, description, main);
        return description;
    }

    private Image read(InputMethodService service, EditorInfo editor, String actual) {
        return read(service, editor, actual, clipboard == null ? null : clipboard.getPrimaryClipDescription());
    }

    private Image read(InputMethodService service, EditorInfo editor, String actual, ClipDescription description) {
        shelf.status = ClipStatus.EMPTY;
        if (clipboard == null) {
            shelf.status = ClipStatus.BUSY;
            return null;
        }
        if (description == null) {
            retry();
            return null;
        }
        if (!accepts(description, editor, actual)) return reject(description, editor, actual);
        ClipData clip = clipboard.getPrimaryClip();
        if (clip == null) {
            retry();
            return null;
        }
        shelf.status = ClipStatus.TYPE;
        if (clip.getItemCount() != 1) return null;
        if (!accepts(clip.getDescription(), editor, actual)) return reject(clip.getDescription(), editor, actual);
        Uri uri = clip.getItemAt(0).getUri();
        if (uri == null || !"content".equals(uri.getScheme()) || uri.getAuthority() == null
                || uri.getAuthority().isEmpty() || uri.getUserInfo() != null) return null;
        // Only re-grant an explicit read grant from Android. Never rely on broader app permissions.
        if (service.checkUriPermission(uri, Process.myPid(), Process.myUid(), Intent.FLAG_GRANT_READ_URI_PERMISSION)
                != PackageManager.PERMISSION_GRANTED) {
            shelf.status = ClipStatus.GRANT;
            retry();
            return null;
        }
        shelf.status = ClipStatus.READY;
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
                    session.shelf.status = ClipStatus.CHANGED;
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
                    session.shelf.status = ClipStatus.BUSY;
                    failed();
                }
            });
        }

        private boolean valid(String actual) {
            if (!service.isInputViewShown() || session != active || image != session.current
                    || editor != service.getCurrentInputEditorInfo() || connection != service.getCurrentInputConnection()
                    || !allowed(editor)) return false;
            Image now = session.read(service, editor, actual);
            if (now != null && !image.matches(now)) session.shelf.status = ClipStatus.CHANGED;
            return image.matches(now);
        }

        private void insert(String type) {
            setEnabled(true);
            try {
                session.shelf.status = type == null ? ClipStatus.BUSY : ClipStatus.CHANGED;
                if (type != null && valid(type)) {
                    // Discard the source label, text, extras, intents and any link metadata.
                    InputContentInfo content = new InputContentInfo(image.uri,
                            new ClipDescription("Image", new String[]{type}));
                    session.shelf.status = ClipStatus.REJECTED;
                    if (connection.commitContent(content, InputConnection.INPUT_CONTENT_GRANT_READ_URI_PERMISSION,
                            null)) {
                        session.shelf.status = ClipStatus.READY;
                        return;
                    }
                }
            } catch (RuntimeException ignored) {}
            failed();
        }

        private void failed() {
            setEnabled(true);
            if (!service.isInputViewShown() || session != active) return;
            try {
                Toast.makeText(service, session.shelf.status.toString(),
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
                type = normalize(resolver.getType(uri));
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
