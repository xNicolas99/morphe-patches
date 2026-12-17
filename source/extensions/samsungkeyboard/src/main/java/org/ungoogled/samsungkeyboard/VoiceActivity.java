package org.ungoogled.samsungkeyboard;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.List;
import java.util.Locale;

/**
 * An optional PROCESS_TEXT action. The editor sends the selection, but dictation never needs to read it.
 * Only the user's confirmed replacement goes back to the editor. No generic recognizer or network fallback.
 */
public final class VoiceActivity extends Activity {
    private static final int MICROPHONE = 1;
    private static final int TIMEOUT_MS = 30_000;

    private final Handler main = new Handler(Looper.getMainLooper());
    private final Runnable timeout = () -> reset(text("Dictation timed out.", "Zeitlimit erreicht."));
    private TextView status;
    private Button german, english, replace;
    private SpeechRecognizer active;
    private String replacement;

    private String text(String en, String de) {
        return "de".equals(Locale.getDefault().getLanguage()) ? de : en;
    }

    @Override protected void onCreate(Bundle state) {
        Intent source = getIntent();
        setIntent(new Intent());
        super.onCreate(state);
        setResult(RESULT_CANCELED);
        String caller = getCallingPackage();
        if (caller == null || !isEditableRequest(source)) {
            finish();
            return;
        }

        getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        setTitle(text("Offline dictation", "Offline-Diktat"));
        ScrollView scroll = new ScrollView(this);
        scroll.setFitsSystemWindows(true);
        scroll.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS);
        scroll.setImportantForContentCapture(View.IMPORTANT_FOR_CONTENT_CAPTURE_NO_EXCLUDE_DESCENDANTS);
        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        int padding = Math.round(20 * getResources().getDisplayMetrics().density);
        panel.setPadding(padding, padding, padding, padding);
        scroll.addView(panel);
        TextView destination = new TextView(this);
        destination.setText(text("Replace selected text in ", "Markierten Text ersetzen in ") + caller);
        panel.addView(destination);
        german = button(panel, text("Dictate in German", "Auf Deutsch diktieren"), v -> start("de-DE"));
        english = button(panel, text("Dictate in English (US)", "Auf Englisch (USA) diktieren"), v -> start("en-US"));
        status = new TextView(this);
        status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        panel.addView(status);
        replace = button(panel, text("Replace selection", "Auswahl ersetzen"), v -> {
            if (replacement == null || !hasWindowFocus()) return;
            setResult(RESULT_OK, new Intent().putExtra(Intent.EXTRA_PROCESS_TEXT, replacement));
            finish();
        });
        button(panel, text("Cancel", "Abbrechen"), v -> finish());
        setContentView(scroll);
        reset(text("Choose a language to start the microphone.", "Sprache auswählen, um das Mikrofon zu starten."));
    }

    private static boolean isEditableRequest(Intent source) {
        try {
            return source != null && Intent.ACTION_PROCESS_TEXT.equals(source.getAction())
                    && "text/plain".equals(source.getType())
                    && !source.getBooleanExtra(Intent.EXTRA_PROCESS_TEXT_READONLY, true);
        } catch (RuntimeException malformedIntent) {
            return false;
        }
    }

    private Button button(LinearLayout panel, String label, View.OnClickListener action) {
        Button button = new Button(this);
        button.setText(label);
        button.setOnClickListener(action);
        panel.addView(button);
        return button;
    }

    @Override public boolean dispatchTouchEvent(MotionEvent event) {
        if ((event.getFlags() & (MotionEvent.FLAG_WINDOW_IS_OBSCURED | MotionEvent.FLAG_WINDOW_IS_PARTIALLY_OBSCURED)) != 0) {
            return true;
        }
        return super.dispatchTouchEvent(event);
    }

    private void start(String language) {
        if (active != null || !hasWindowFocus()) return;
        reset("");
        try {
            if (!SpeechRecognizer.isOnDeviceRecognitionAvailable(this)) {
                status.setText(text("No on-device recognizer available.", "Keine lokale Spracherkennung verfügbar."));
                return;
            }
            if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
                requestPermissions(new String[] { Manifest.permission.RECORD_AUDIO }, MICROPHONE);
                return;
            }

            // EXTRA_PREFER_OFFLINE alone is only a hint. Bind exclusively to Android's on-device service.
            active = SpeechRecognizer.createOnDeviceSpeechRecognizer(this);
            active.setRecognitionListener(new Listener(active));
            german.setEnabled(false);
            english.setEnabled(false);
            status.setText(text("Listening…", "Ich höre zu…"));
            main.postDelayed(timeout, TIMEOUT_MS);
            active.startListening(new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                    .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    .putExtra(RecognizerIntent.EXTRA_LANGUAGE, language)
                    .putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
                    .putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1));
        } catch (RuntimeException e) {
            reset(text("Cannot start on-device dictation.", "Offline-Diktat konnte nicht gestartet werden."));
        }
    }

    @Override public void onRequestPermissionsResult(int code, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(code, permissions, results);
        // Permission results never start a recording, even when the editor or activity has changed.
        if (code == MICROPHONE && status != null) {
            status.setText(results.length == 1 && results[0] == PackageManager.PERMISSION_GRANTED
                    ? text("Tap a language to start.", "Zum Starten eine Sprache antippen.")
                    : text("Allow microphone access in app settings.", "Mikrofon in den App-Einstellungen erlauben."));
        }
    }

    private void reset(String message) {
        main.removeCallbacks(timeout);
        SpeechRecognizer previous = active;
        active = null;
        if (previous != null) {
            try { previous.cancel(); } catch (RuntimeException ignored) {}
            try { previous.destroy(); } catch (RuntimeException ignored) {}
        }
        replacement = null;
        replace.setVisibility(View.GONE);
        german.setEnabled(true);
        english.setEnabled(true);
        status.setText(message);
    }

    @Override public void onWindowFocusChanged(boolean focused) {
        super.onWindowFocusChanged(focused);
        if (!focused && active != null) reset(text("Dictation stopped.", "Diktat beendet."));
    }

    @Override protected void onPause() {
        if (status != null) reset(text("Choose a language to start.", "Zum Starten eine Sprache auswählen."));
        super.onPause();
    }

    private final class Listener implements RecognitionListener {
        private final SpeechRecognizer session;

        Listener(SpeechRecognizer session) {
            this.session = session;
        }

        @Override public void onResults(Bundle data) {
            if (active != session) return;
            List<?> alternatives = data == null ? null : data.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
            Object first = alternatives == null || alternatives.isEmpty() ? null : alternatives.get(0);
            if (!(first instanceof String) || ((String) first).trim().isEmpty()) {
                onError(SpeechRecognizer.ERROR_NO_MATCH);
                return;
            }
            reset((String) first);
            replacement = (String) first;
            replace.setVisibility(View.VISIBLE);
        }

        @Override public void onError(int error) {
            if (active != session) return;
            switch (error) {
                case SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED:
                case SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE:
                    reset(text("Check the offline language packs on your device.", "Offline-Sprachpakete des Geräts prüfen."));
                    break;
                case SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS:
                case SpeechRecognizer.ERROR_AUDIO:
                    reset(text("Check microphone access.", "Mikrofonzugriff prüfen."));
                    break;
                default:
                    reset(text("No dictation result. Error ", "Kein Diktat erhalten. Fehler ") + error);
            }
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
