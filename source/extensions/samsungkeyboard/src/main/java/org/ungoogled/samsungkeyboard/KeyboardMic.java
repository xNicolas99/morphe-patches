package org.ungoogled.samsungkeyboard;

import android.Manifest;
import android.app.Dialog;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.inputmethodservice.InputMethodService;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.Settings;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import android.view.MotionEvent;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputConnection;
import android.widget.Button;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.lang.ref.WeakReference;
import java.util.List;
import java.util.Locale;

/** Optional IME microphone. No activity handoff, selected-text read or generic recognizer fallback. */
final class KeyboardMic {
    private static WeakReference<Panel> current = new WeakReference<>(null);

    private KeyboardMic() {}

    private static String text(String en, String de) {
        return "de".equals(Locale.getDefault().getLanguage()) ? de : en;
    }

    private static boolean allowed(EditorInfo info) {
        return info != null && CompletionWords.allowed(info.inputType, info.imeOptions);
    }

    static View create(InputMethodService service) {
        if (!allowed(service.getCurrentInputEditorInfo()) || service.getCurrentInputConnection() == null) return null;
        ImageButton button = new ImageButton(service);
        button.setImageResource(android.R.drawable.ic_btn_speak_now);
        button.setContentDescription(text("On-device dictation", "Offline-Diktat"));
        button.setFilterTouchesWhenObscured(true);
        int size = Math.round(48 * service.getResources().getDisplayMetrics().density);
        button.setMinimumHeight(size);
        button.setMinimumWidth(size);
        button.setOnClickListener(v -> open(service, v));
        return button;
    }

    static void open(InputMethodService service, View v) {
        try {
            EditorInfo field = service.getCurrentInputEditorInfo();
            InputConnection connection = service.getCurrentInputConnection();
            if (connection == null || !allowed(field) || !service.isInputViewShown() ||
                    !v.isShown() || v.getWindowToken() == null) return;
            Panel previous = current.get();
            if (previous != null) previous.close();
            Panel panel = new Panel(service, field, connection, v);
            current = new WeakReference<>(panel);
            panel.show();
        } catch (RuntimeException unavailable) {
            stop(service);
            Toast.makeText(service, text("Cannot open dictation.", "Diktat nicht verfügbar."), Toast.LENGTH_SHORT).show();
        }
    }

    /** Called on selection, session and IME visibility changes. Never resume recording automatically. */
    static void stop(InputMethodService service) {
        Panel panel = current.get();
        if (panel != null && panel.service == service) panel.close();
    }

    private static final class Panel extends Dialog {
        final InputMethodService service;
        final EditorInfo field;
        final InputConnection connection;
        final Handler main = new Handler(Looper.getMainLooper());
        final Runnable monitor = this::checkSession;
        final TextView status;
        final Button german, english, settings, insert;
        SpeechRecognizer active;
        long expires;
        String preview;

        Panel(InputMethodService service, EditorInfo field, InputConnection connection, View anchor) {
            super(service, android.R.style.Theme_DeviceDefault_Dialog_Alert);
            this.service = service;
            this.field = field;
            this.connection = connection;
            // Attach to this IME's token. TYPE_INPUT_METHOD_DIALOG would require privileged permissions.
            Window window = getWindow();
            WindowManager.LayoutParams params = window.getAttributes();
            params.type = WindowManager.LayoutParams.TYPE_APPLICATION_ATTACHED_DIALOG;
            params.token = anchor.getWindowToken();
            window.setAttributes(params);
            window.addFlags(WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM | WindowManager.LayoutParams.FLAG_SECURE);
            setTitle(text("On-device dictation", "Offline-Diktat"));
            ScrollView scroll = new ScrollView(getContext());
            scroll.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS);
            scroll.setImportantForContentCapture(View.IMPORTANT_FOR_CONTENT_CAPTURE_NO_EXCLUDE_DESCENDANTS);
            LinearLayout body = new LinearLayout(getContext());
            body.setOrientation(LinearLayout.VERTICAL);
            int pad = Math.round(16 * service.getResources().getDisplayMetrics().density);
            body.setPadding(pad, pad, pad, pad);
            scroll.addView(body);
            german = button(body, text("Dictate in German", "Auf Deutsch diktieren"), v -> start("de-DE"));
            english = button(body, text("Dictate in English (US)", "Auf Englisch (USA) diktieren"), v -> start("en-US"));
            status = new TextView(getContext());
            status.setSaveEnabled(false);
            if (Build.VERSION.SDK_INT >= 34) status.setAccessibilityDataSensitive(View.ACCESSIBILITY_DATA_SENSITIVE_YES);
            status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
            body.addView(status);
            settings = button(body, text("App permissions", "App-Berechtigungen"), v -> openSettings());
            insert = button(body, text("Insert at cursor or replace selection", "Einfügen oder Auswahl ersetzen"), v -> confirm());
            button(body, text("Cancel", "Abbrechen"), v -> close());
            setContentView(scroll);
            reset(text("Choose a language to start recording.", "Zum Aufnehmen eine Sprache antippen."));
        }

        private Button button(LinearLayout body, String label, View.OnClickListener click) {
            Button button = new Button(getContext());
            button.setText(label);
            button.setOnClickListener(click);
            body.addView(button);
            return button;
        }

        @Override public boolean dispatchTouchEvent(MotionEvent event) {
            if ((event.getFlags() & (MotionEvent.FLAG_WINDOW_IS_OBSCURED | MotionEvent.FLAG_WINDOW_IS_PARTIALLY_OBSCURED)) != 0)
                return true;
            return super.dispatchTouchEvent(event);
        }

        private boolean valid() {
            try {
                return current.get() == this && isShowing() && getWindow().getDecorView().hasWindowFocus()
                        && service.isInputViewShown() && service.getCurrentInputStarted()
                        && service.getCurrentInputEditorInfo() == field && allowed(field)
                        && service.getCurrentInputConnection() == connection;
            } catch (RuntimeException detached) {
                return false;
            }
        }

        private void openSettings() {
            if (!valid()) { close(); return; }
            close();
            try {
                service.startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        Uri.fromParts("package", service.getPackageName(), null)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            } catch (RuntimeException blocked) {
                Toast.makeText(service, text("Open app permissions in Settings.", "App-Berechtigungen in Einstellungen öffnen."),
                        Toast.LENGTH_LONG).show();
            }
        }

        private void start(String language) {
            if (!valid()) { close(); return; }
            if (active != null || preview != null) return;
            try {
                if (!SpeechRecognizer.isOnDeviceRecognitionAvailable(service)) {
                    reset(text("No on-device recognizer available.", "Keine lokale Spracherkennung verfügbar."));
                    return;
                }
                if (service.checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
                    reset(text("Microphone access applies to the whole keyboard app. Grant in Settings, then try again.",
                            "Mikrofonzugriff gilt für die gesamte Tastatur-App. In Einstellungen erlauben, dann erneut versuchen."));
                    settings.setVisibility(View.VISIBLE);
                    return;
                }
                active = SpeechRecognizer.createOnDeviceSpeechRecognizer(service);
                active.setRecognitionListener(new Listener(active));
                german.setEnabled(false);
                english.setEnabled(false);
                settings.setVisibility(View.GONE);
                status.setText(text("Listening…", "Ich höre zu…"));
                watch(30_000);
                active.startListening(new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                        .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                        .putExtra(RecognizerIntent.EXTRA_LANGUAGE, language)
                        .putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
                        .putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1));
            } catch (RuntimeException e) {
                reset(text("Cannot start on-device dictation.", "Offline-Diktat konnte nicht gestartet werden."));
            }
        }

        private void watch(int duration) {
            expires = SystemClock.elapsedRealtime() + duration;
            main.postDelayed(monitor, 250);
        }

        private boolean authorized() {
            try {
                return valid() && SystemClock.elapsedRealtime() < expires
                        && service.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED;
            } catch (RuntimeException detached) {
                return false;
            }
        }

        private void checkSession() {
            if (!authorized()) close();
            else main.postDelayed(monitor, 250);
        }

        private void confirm() {
            String value = preview;
            if (value == null || !authorized()) { close(); return; }
            preview = null;
            boolean inserted = false;
            try {
                if (connection.finishComposingText() && authorized()) inserted = connection.commitText(value, 1);
            } catch (RuntimeException stale) {
                // Never retry on a new connection.
            }
            close();
            if (!inserted) Toast.makeText(service, text("Cannot insert dictation.", "Einfügen fehlgeschlagen."),
                    Toast.LENGTH_SHORT).show();
        }

        private void reset(String message) {
            main.removeCallbacks(monitor);
            SpeechRecognizer previous = active;
            active = null;
            if (previous != null) {
                try { previous.cancel(); } catch (RuntimeException ignored) {}
                try { previous.destroy(); } catch (RuntimeException ignored) {}
            }
            preview = null;
            insert.setVisibility(View.GONE);
            settings.setVisibility(View.GONE);
            german.setEnabled(true);
            english.setEnabled(true);
            status.setText(message);
        }

        void close() {
            if (current.get() == this) current.clear();
            reset("");
            try { dismiss(); } catch (RuntimeException detached) {}
        }

        @Override protected void onStop() {
            if (current.get() == this) current.clear();
            reset("");
            super.onStop();
        }

        @Override public void onWindowFocusChanged(boolean focused) {
            super.onWindowFocusChanged(focused);
            if (!focused && (active != null || preview != null)) close();
        }

        private final class Listener implements RecognitionListener {
            private final SpeechRecognizer session;
            Listener(SpeechRecognizer session) { this.session = session; }

            @Override public void onResults(Bundle data) {
                if (active != session) return;
                if (!authorized()) { close(); return; }
                String value = null;
                try {
                    List<?> items = data == null ? null : data.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
                    if (items != null && !items.isEmpty() && items.get(0) instanceof String) value = ((String) items.get(0)).trim();
                } catch (RuntimeException malformed) {
                    // Ignore an invalid response from the installed recognizer.
                }
                if (value == null || value.isEmpty() || value.length() > 2048) {
                    onError(SpeechRecognizer.ERROR_NO_MATCH);
                    return;
                }
                reset(value);
                preview = value;
                german.setEnabled(false);
                english.setEnabled(false);
                insert.setVisibility(View.VISIBLE);
                watch(60_000);
            }

            @Override public void onError(int error) {
                if (active != session) return;
                if (!valid()) { close(); return; }
                if (error == SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED || error == SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE)
                    reset(text("Check your offline language packs.", "Offline-Sprachpakete prüfen."));
                else if (error == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS || error == SpeechRecognizer.ERROR_AUDIO)
                    reset(text("Check microphone access.", "Mikrofonzugriff prüfen."));
                else reset(text("No result. Error ", "Kein Ergebnis. Fehler ") + error);
            }

            @Override public void onReadyForSpeech(Bundle params) {}
            @Override public void onBeginningOfSpeech() {}
            @Override public void onRmsChanged(float rms) {}
            @Override public void onBufferReceived(byte[] buffer) {}
            @Override public void onEndOfSpeech() {}
            @Override public void onPartialResults(Bundle partial) {}
            @Override public void onEvent(int event, Bundle params) {}
        }
    }
}
