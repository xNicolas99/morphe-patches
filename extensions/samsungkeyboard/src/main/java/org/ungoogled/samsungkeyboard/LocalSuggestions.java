package org.ungoogled.samsungkeyboard;

import android.content.res.AssetManager;
import android.inputmethodservice.InputMethodService;
import android.os.Build;
import android.os.Handler;
import android.os.LocaleList;
import android.os.Looper;
import android.text.TextUtils;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputConnection;
import android.view.inputmethod.SurroundingText;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.Toast;

import java.io.IOException;
import java.io.InputStream;
import java.lang.ref.WeakReference;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** All entry points run on the IME thread. Only this class owns the candidate row. */
public final class LocalSuggestions {
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final ExecutorService WORKER = Executors.newSingleThreadExecutor();
    private static CompletionWords words; // worker thread only
    private static PersonalWords personal; // worker thread only
    private static WeakReference<SamsungCandidates> row = new WeakReference<>(null);
    private static WeakReference<InputMethodService> owner = new WeakReference<>(null);
    private static boolean privateSession;
    private static volatile long generation;
    private static boolean unavailable;
    private static boolean restarting;
    private static WordWindow last;
    private static Undo undo;

    private LocalSuggestions() {}

    // Individually enabled by the patcher. D8 runs without shrinking or inlining.
    private static boolean useWords() { return false; }
    private static boolean useAuto() { return false; }
    private static boolean usePersonal() { return false; }
    private static boolean useMic() { return false; }
    private static boolean useImages() { return false; }

    private static boolean eligible(InputMethodService service, InputConnection connection) {
        EditorInfo info = service.getCurrentInputEditorInfo();
        return !restarting && !privateSession && owner.get() == service
                && info != null && CompletionWords.allowed(info.inputType, info.imeOptions)
                && service.isInputViewShown() && connection != null && connection == service.getCurrentInputConnection();
    }

    // A login form may use a plain text editor. Do not turn a pasted password into a
    // suggestion, a dictionary action or an autocorrection on the next selection update.
    static void beforePrivatePaste(InputMethodService service) {
        if (owner.get() != service) return;
        privateSession = true;
        generation++;
        last = null;
        undo = null;
        hide(service);
        if (useMic()) KeyboardMic.stop(service);
    }

    /** A restart can happen on every correction. Invalidate actions immediately, keep only the row's footprint. */
    public static void begin(InputMethodService service, EditorInfo next, boolean restart) {
        if (owner.get() != service) return;
        boolean keepImages = restart && useImages() && ClipboardImages.prepareRestart(service, next);
        boolean keepRow = restart && useWords() && !unavailable && next != null
                && CompletionWords.allowed(next.inputType, next.imeOptions) && service.isInputViewShown();
        // restartInput can replace the connection for the same form field.
        if (!keepRow && !keepImages && !(restart && privateSession)) {
            clear(service);
            return;
        }
        restarting = true;
        invalidate(service, keepImages);
        if (!keepRow) {
            hide(service);
            return;
        }
        SamsungCandidates bar = row.get();
        if (bar != null && bar.getContext() == service && bar.getParent() != null) {
            try {
                bar.showIdle();
            } catch (RuntimeException ignored) {
                hide(service);
            }
        }
    }

    /** Called before the original onStartInputView. The IME may only become visible after it returns. */
    public static void start(InputMethodService service) {
        if (owner.get() != service) privateSession = false;
        else if (!restarting) begin(service, service.getCurrentInputEditorInfo(), true);
        restarting = false;
        WeakReference<InputMethodService> session = new WeakReference<>(service);
        owner = session;
        long ticket = generation;
        MAIN.post(() -> {
            if (owner != session || owner.get() != service || restarting) return;
            // Allocate once at the first visible frame, even if a selection event already
            // superseded the initial query and its debounce timer keeps being postponed.
            SamsungCandidates bar = row.get();
            if (useWords() && !unavailable && (bar == null || bar.getParent() == null)) idle(service);
            if (useImages()) {
                ClipboardImages.watch(service, ClipboardImages::update);
                ClipboardImages.update(service);
            }
            if (ticket == generation && (useWords() || useMic())) refresh(service);
        });
    }

    /** The optional Samsung navigation action may only open the chooser, never start recording. */
    public static void openMicFromKeyboard() {
        if (Looper.myLooper() != Looper.getMainLooper() || !useMic()) return;
        InputMethodService service = owner.get();
        if (service == null) return;
        try {
            if (!eligible(service, service.getCurrentInputConnection())) return;
            View decor = service.getWindow().getWindow().getDecorView();
            if (decor.isAttachedToWindow() && decor.isShown()) KeyboardMic.open(service, decor);
        } catch (RuntimeException ignored) {
            // The navigation action can outlive the IME window. Never queue a recording on another field.
        }
    }

    public static void clear(InputMethodService service) {
        // End callbacks can be nested. Invalidate the session before disposing any controls.
        if (owner.get() != service) return;
        owner.clear();
        privateSession = false;
        restarting = false;
        invalidate(service, false);
        hide(service);
    }

    private static void invalidate(InputMethodService service, boolean keepImages) {
        generation++;
        last = null;
        undo = null;
        if (useImages() && !keepImages) ClipboardImages.stop(service);
        if (useMic()) KeyboardMic.stop(service);
    }

    /** Called after Samsung has populated its own IME insets. Never call into the editor during layout. */
    public static void insets(InputMethodService.Insets out) {
        SamsungCandidates bar = row.get();
        InputMethodService service = owner.get();
        if (useImages() && service != null && !restarting) ClipboardImages.resumeIfNeeded(service);
        if (bar == null || service == null || bar.getContext() != service || out == null) return;
        bar.position(out);
    }

    static boolean current(SamsungCandidates bar) {
        InputMethodService service = owner.get();
        return row.get() == bar && service != null && bar.getContext() == service
                && eligible(service, service.getCurrentInputConnection());
    }

    private static void hide(InputMethodService service) {
        SamsungCandidates bar = row.get();
        if (bar == null || bar.getContext() != service) return;
        try {
            bar.hideRow();
        } catch (RuntimeException ignored) {
            row.clear();
        }
    }

    private static SamsungCandidates barFor(InputMethodService service) {
        SamsungCandidates bar = row.get();
        if (bar == null || bar.getContext() != service) {
            bar = new SamsungCandidates(service);
            row = new WeakReference<>(bar);
        }
        return bar;
    }

    // Drop all old text and click handlers, keeping the height only in an eligible word session.
    private static void idle(InputMethodService service) {
        try {
            EditorInfo info = service.getCurrentInputEditorInfo();
            SamsungCandidates bar = row.get();
            // A transiently missing connection is not a request to shrink the chat. Never add a
            // new row without a connection, and never keep actions or text from a previous editor.
            boolean attached = bar != null && bar.getContext() == service && bar.getParent() != null;
            if (owner.get() == service && !privateSession && useWords() && !unavailable && service.isInputViewShown() &&
                    info != null && CompletionWords.allowed(info.inputType, info.imeOptions) &&
                    (attached || service.getCurrentInputConnection() != null)) {
                barFor(service).showIdle();
                return;
            }
        } catch (RuntimeException ignored) {
            // The input view may already be closing.
        }
        hide(service);
    }

    public static void changed(InputMethodService service, int oldStart, int oldEnd, int start, int end) {
        if (owner.get() != service || restarting) return;
        if (useImages()) ClipboardImages.resumeIfNeeded(service);
        if (privateSession || (!useWords() && !useMic())) return;
        if (useMic()) KeyboardMic.stop(service);
        if (start != end || start < 0) {
            generation++;
            last = null;
            undo = null;
            selected(service);
            return;
        }
        schedule(service, oldStart, oldEnd, start);
    }

    // No word or action may refer to marked text. Dictation can replace it, so its button stays.
    private static void selected(InputMethodService service) {
        try {
            boolean mic = useMic() && eligible(service, service.getCurrentInputConnection());
            if (!useWords() || unavailable) {
                SamsungCandidates bar = row.get();
                // The row holds nothing but the button. Keep it while the selection handles move.
                if (mic && bar != null && bar.getContext() == service && bar.getParent() != null) return;
                if (mic) display(service, service.getCurrentInputConnection(), generation, null,
                        Collections.emptyList(), Collections.emptyList());
                else idle(service);
                return;
            }
            idle(service);
            View button = mic ? KeyboardMic.create(service) : null;
            if (button == null) return;
            SamsungCandidates bar = barFor(service);
            bar.addTool(button);
            bar.showRow();
        } catch (RuntimeException ignored) {
            hide(service);
        }
    }

    private static void refresh(InputMethodService service) {
        schedule(service, -1, -1, -1);
    }

    private static void schedule(InputMethodService service, int oldStart, int oldEnd, int start) {
        if (owner.get() != service || restarting) return;
        final long ticket = ++generation;
        MAIN.postDelayed(() -> {
            if (ticket != generation) return;
            try {
                InputConnection connection = service.getCurrentInputConnection();
                if (!eligible(service, connection)) {
                    idle(service);
                    return;
                }
                if (!useWords() || unavailable) {
                    display(service, connection, ticket, null, Collections.emptyList(), Collections.emptyList());
                    return;
                }
                // Reserve the same row while the dictionaries load as after the first result.
                SamsungCandidates bar = barFor(service);
                if (bar.getParent() == null) bar.showIdle();
                LocaleList hints = service.getCurrentInputEditorInfo().hintLocales;
                Locale locale = hints != null && !hints.isEmpty() ? hints.get(0) : Locale.getDefault();
                WordWindow previous = last;
                WORKER.execute(() -> query(service, connection, ticket, "de".equals(locale.getLanguage()),
                        previous, oldStart, oldEnd, start));
            } catch (RuntimeException ignored) {
                idle(service);
            }
        }, start < 0 ? 0 : 35);
    }

    private static WordWindow read(InputConnection connection) {
        SurroundingText text = connection.getSurroundingText(96, 1, 0);
        return text == null ? null : WordWindow.read(text.getText(), text.getSelectionStart(), text.getSelectionEnd(), text.getOffset());
    }

    private static void query(InputMethodService service, InputConnection connection, long ticket, boolean german,
                              WordWindow previous, int oldStart, int oldEnd, int start) {
        if (generation != ticket) return;
        try {
            if (words == null) {
                AssetManager assets = service.getAssets();
                try (InputStream de = assets.open("local_words/de.txt"); InputStream en = assets.open("local_words/en.txt");
                     InputStream model = assets.open("local_words/context.txt")) {
                    words = new CompletionWords(de, en, model);
                }
            }
            if (usePersonal() && personal == null) {
                try {
                    personal = new PersonalWords(service.getNoBackupFilesDir());
                } catch (IOException ignored) {
                    // A storage failure must not disable the bundled words.
                }
            }
            if (generation != ticket) return;
            WordWindow value = read(connection);
            List<String> saved = personal == null ? Collections.emptyList() : personal.entries();
            boolean correct = value != null && useAuto() && Build.VERSION.SDK_INT >= 34
                    && value.canCorrect(previous, oldStart, oldEnd, start) && !CompletionWords.contains(saved, value.completed);
            String fix = correct ? words.correction(value.completed, words.german(previous.context, value.completed, german), true) : null;
            List<String> results = value == null ? Collections.emptyList()
                    : words.suggest(value.prefix, value.context, german, saved);
            MAIN.post(() -> {
                if (ticket != generation) return;
                try {
                    if (!eligible(service, connection)) {
                        idle(service);
                        return;
                    }
                    last = value;
                    if (undo != null && !undo.matches(value)) undo = null;
                    if (fix != null && value.matches(read(connection)) && ticket == generation && eligible(service, connection)) {
                        int from = value.cursor - value.completed.length() - 1;
                        if (replace(connection, from, value.cursor, fix + " ")) {
                            undo = new Undo(from + fix.length() + 1, fix, value.completed);
                            last = null;
                            refresh(service);
                            return;
                        }
                    }
                    display(service, connection, ticket, value, results, saved);
                } catch (RuntimeException ignored) {
                    idle(service);
                }
            });
        } catch (IOException failure) {
            MAIN.post(() -> {
                if (ticket != generation) return;
                unavailable = true;
                refresh(service);
                Toast.makeText(service, german ? "Wortlisten fehlen." : "Word lists unavailable.", Toast.LENGTH_LONG).show();
            });
        } catch (RuntimeException ignored) {
            MAIN.post(() -> { if (ticket == generation) idle(service); });
        }
    }

    // One edit operation. Never emulate replacement by deleting text and hoping a second call succeeds.
    private static boolean replace(InputConnection connection, int start, int end, String text) {
        return Build.VERSION.SDK_INT >= 34 && start >= 0 && end > start
                && connection.replaceText(start, end, text, 1, null);
    }

    private static final class Undo {
        final int cursor;
        final String corrected, original;

        Undo(int cursor, String corrected, String original) {
            this.cursor = cursor;
            this.corrected = corrected;
            this.original = original;
        }

        boolean matches(WordWindow window) {
            return window != null && window.atEnd && window.cursor == cursor && corrected.equals(window.completed);
        }
    }

    private interface Change { void apply(PersonalWords words) throws IOException; }

    private static void save(InputMethodService service, Change change) {
        WORKER.execute(() -> {
            try {
                if (personal == null) personal = new PersonalWords(service.getNoBackupFilesDir());
                change.apply(personal);
                MAIN.post(() -> refresh(service));
            } catch (IOException | RuntimeException failure) {
                MAIN.post(() -> Toast.makeText(service, "Personal dictionary unavailable.", Toast.LENGTH_SHORT).show());
            }
        });
    }

    private static void action(LinearLayout bar, String label, InputMethodService service, InputConnection connection,
                               long ticket, WordWindow value, Runnable onClick) {
        Button button = new Button(service);
        button.setAllCaps(false);
        button.setText(label);
        button.setSingleLine();
        button.setMinWidth(0);
        button.setMinimumWidth(0);
        button.setPadding(4, 0, 4, 0);
        button.setTextSize(15);
        button.setEllipsize(TextUtils.TruncateAt.END);
        button.setFilterTouchesWhenObscured(true);
        button.setOnClickListener(v -> {
            if (ticket != generation) return;
            try {
                if (eligible(service, connection) && value.matches(read(connection))
                        && ticket == generation && eligible(service, connection)) onClick.run();
            } catch (RuntimeException ignored) {
                // A closed editor must never cause a retry on the next connection.
            } finally {
                if (ticket == generation) refresh(service);
            }
        });
        bar.addView(button, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1));
    }

    private static void display(InputMethodService service, InputConnection connection,
                                long ticket, WordWindow value, List<String> results, List<String> saved) {
        SamsungCandidates bar = barFor(service);
        bar.removeAllViews();
        View mic = useMic() ? KeyboardMic.create(service) : null;
        int remaining = 3;
        Undo back = undo;
        if (back != null && back.matches(value)) {
            action(bar, "↶ " + back.original, service, connection, ticket, value, () -> {
                if (replace(connection, value.cursor - back.corrected.length() - 1, value.cursor, back.original + " ")
                        && undo == back) undo = null;
            });
            remaining--;
        }
        if (value != null && usePersonal() && CompletionWords.learnable(value.prefix) && !words.known(value.prefix)) {
            boolean add = !CompletionWords.contains(saved, value.prefix);
            action(bar, (add ? "+ " : "− ") + value.prefix, service, connection, ticket, value,
                    () -> save(service, words -> words.update(value.prefix, add)));
            remaining--;
        }
        for (String word : results) {
            if (remaining <= 0) break;
            boolean suffix = word.startsWith(value.prefix);
            if (!suffix && (Build.VERSION.SDK_INT < 34 || value.cursor < 0)) continue;
            action(bar, word, service, connection, ticket, value, () -> {
                boolean accepted = suffix
                        ? connection.finishComposingText() && connection.commitText(word.substring(value.prefix.length()), 1)
                        : replace(connection, value.cursor - value.prefix.length(), value.cursor, word);
                if (accepted && usePersonal() && CompletionWords.contains(saved, word))
                    save(service, words -> words.used(word));
            });
            remaining--;
        }
        // Never keep a stale completion after a space, punctuation or a word with no match.
        // These keys only insert on an explicit tap, with the same editor checks as a word.
        if (bar.getChildCount() == 0 && value != null && useWords() && !unavailable) {
            for (String mark : new String[]{",", "?", "!"}) {
                action(bar, mark, service, connection, ticket, value, () -> {
                    if (connection.finishComposingText()) connection.commitText(mark, 1);
                });
            }
        }
        if (mic != null) bar.addTool(mic);
        if (bar.getChildCount() == 0) {
            idle(service);
            return;
        }
        bar.showRow();
    }
}
