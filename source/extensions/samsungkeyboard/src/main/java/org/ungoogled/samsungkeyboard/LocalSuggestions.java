package org.ungoogled.samsungkeyboard;

import android.content.res.AssetManager;
import android.inputmethodservice.InputMethodService;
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
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Opt-in use of Android's IME candidate area. The patch excludes hosts with their own candidate view. */
public final class LocalSuggestions {
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final ExecutorService WORKER = Executors.newSingleThreadExecutor();
    private static CompletionWords words; // worker thread only
    private static WeakReference<LinearLayout> row = new WeakReference<>(null);
    private static volatile long generation;
    private static boolean unavailable;

    private LocalSuggestions() {
    }

    private static boolean eligible(InputMethodService service, InputConnection connection) {
        EditorInfo info = service.getCurrentInputEditorInfo();
        return info != null && CompletionWords.allowed(info.inputType, info.imeOptions) && service.isInputViewShown()
                && connection != null && connection == service.getCurrentInputConnection();
    }

    /** Invalidate pending replies on a new input session, a hidden keyboard or a selection change. */
    public static void clear(InputMethodService service) {
        generation++;
        LinearLayout bar = row.get();
        if (bar == null || bar.getContext() != service) return;
        try {
            bar.removeAllViews();
            if (bar.getVisibility() == View.VISIBLE) {
                bar.setVisibility(View.GONE);
                service.setCandidatesViewShown(false);
            }
        } catch (RuntimeException ignored) {
            row.clear();
        }
    }

    public static void changed(InputMethodService service, int oldStart, int oldEnd, int start, int end) {
        if (unavailable || start != end || start < 2) {
            clear(service);
            return;
        }
        final long ticket = ++generation;
        MAIN.postDelayed(() -> {
            if (ticket != generation) return;
            try {
                InputConnection connection = service.getCurrentInputConnection();
                if (!eligible(service, connection)) {
                    clear(service);
                    return;
                }
                LocaleList hints = service.getCurrentInputEditorInfo().hintLocales;
                Locale locale = hints != null && !hints.isEmpty() ? hints.get(0) : Locale.getDefault();
                WORKER.execute(() -> query(service, connection, ticket, "de".equals(locale.getLanguage())));
            } catch (RuntimeException ignored) {
                clear(service);
            }
        }, 65);
    }

    private static String prefix(InputConnection connection) {
        SurroundingText text = connection.getSurroundingText(CompletionWords.LIMIT + 1, 1, 0);
        if (text == null) return "";
        return CompletionWords.prefix(text.getText(), text.getSelectionStart(), text.getSelectionEnd());
    }

    private static void query(InputMethodService service, InputConnection connection, long ticket, boolean german) {
        if (generation != ticket) return;
        try {
            if (words == null) {
                AssetManager assets = service.getAssets();
                try (InputStream de = assets.open("local_words/de.txt"); InputStream en = assets.open("local_words/en.txt")) {
                    words = new CompletionWords(de, en);
                }
            }
            if (generation != ticket) return;
            String fragment = prefix(connection);
            List<String> results = words.suggest(fragment, german);
            MAIN.post(() -> {
                if (ticket != generation) return;
                try {
                    if (results.isEmpty() || !eligible(service, connection)) clear(service);
                    else display(service, connection, ticket, fragment, results);
                } catch (RuntimeException ignored) {
                    clear(service);
                }
            });
        } catch (IOException e) {
            MAIN.post(() -> {
                if (ticket != generation) return;
                unavailable = true;
                clear(service);
                Toast.makeText(service, german ? "Wortlisten fehlen." : "Word lists unavailable.", Toast.LENGTH_LONG).show();
            });
        } catch (RuntimeException ignored) {
            MAIN.post(() -> { if (ticket == generation) clear(service); });
        }
    }

    private static void display(InputMethodService service, InputConnection connection,
                                long ticket, String fragment, List<String> results) {
        LinearLayout bar = row.get();
        if (bar == null || bar.getContext() != service || !bar.isAttachedToWindow()) {
            bar = new LinearLayout(service);
            bar.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS);
            bar.setImportantForContentCapture(View.IMPORTANT_FOR_CONTENT_CAPTURE_NO_EXCLUDE_DESCENDANTS);
            service.setCandidatesView(bar);
            row = new WeakReference<>(bar);
        }
        bar.removeAllViews();
        for (String word : results) {
            Button button = new Button(service);
            button.setAllCaps(false);
            button.setText(word);
            button.setSingleLine();
            button.setEllipsize(TextUtils.TruncateAt.END);
            button.setOnClickListener(v -> {
                if (ticket != generation) return;
                try {
                    if (!eligible(service, connection) || !fragment.equals(prefix(connection))) return;
                    if (connection.finishComposingText()) connection.commitText(word.substring(fragment.length()), 1);
                } catch (RuntimeException ignored) {
                    // Editor closed. Never retry a write on the next connection.
                } finally {
                    clear(service);
                }
            });
            bar.addView(button, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1));
        }
        bar.setVisibility(View.VISIBLE);
        service.setCandidatesViewShown(true);
    }
}
