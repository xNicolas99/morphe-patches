package org.ungoogled.samsungkeyboard;

import android.app.Dialog;
import android.inputmethodservice.InputMethodService;
import android.os.Bundle;
import android.os.Handler;
import android.os.SystemClock;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputConnection;
import android.widget.Button;
import android.widget.TextView;
import java.util.Locale;

public class KeyboardMicChecks {
    private static void tap(String label) { Button.byLabel.get(label).tap(); }

    public static void main(String[] args) {
        Locale.setDefault(Locale.US);
        InputMethodService ime = new InputMethodService();
        ime.field.inputType = 0x81; // TYPE_TEXT_VARIATION_PASSWORD
        assert KeyboardMic.create(ime) == null;
        ime.field.inputType = 1;
        ime.field.imeOptions = EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING;
        assert KeyboardMic.create(ime) == null;
        ime.field.imeOptions = 0;
        String de = "Dictate in German", en = "Dictate in English (US)", insert = "Insert at cursor or replace selection";
        View button = KeyboardMic.create(ime);
        button.tap();
        assert Dialog.shown != null && SpeechRecognizer.last == null;
        tap(de);
        assert SpeechRecognizer.last == null;
        SpeechRecognizer.available = true;
        tap(de);
        assert SpeechRecognizer.last == null && Button.byLabel.get("App permissions").visibility == View.VISIBLE;
        tap("App permissions");
        ime.permission = 0;
        button.tap();
        assert SpeechRecognizer.last == null;
        tap(de);
        SpeechRecognizer first = SpeechRecognizer.last;
        assert first.intent.extras.get(RecognizerIntent.EXTRA_LANGUAGE).equals("de-DE");
        assert first.intent.extras.get(RecognizerIntent.EXTRA_PREFER_OFFLINE).equals(true);
        first.listener.onResults(new Bundle("Text"));
        assert first.destroyed && first.cancelled;
        assert TextView.status.equals("Text") && ime.connection.written.isEmpty();
        tap(insert);
        tap(insert);
        assert ime.connection.written.equals("Text") && Dialog.shown == null && Handler.posted == null;

        button.tap();
        tap(en);
        SpeechRecognizer second = SpeechRecognizer.last;
        assert second.intent.extras.get(RecognizerIntent.EXTRA_LANGUAGE).equals("en-US");
        KeyboardMic.stop(ime);
        second.listener.onResults(new Bundle("cancelled"));
        assert second.destroyed && Dialog.shown == null && TextView.status.isEmpty();

        button.tap();
        tap(en);
        Dialog.shown.onWindowFocusChanged(false);
        assert SpeechRecognizer.last.destroyed && Dialog.shown == null;

        button.tap();
        tap(de);
        ime.permission = -1;
        Handler.posted.run();
        assert SpeechRecognizer.last.destroyed && Dialog.shown == null;
        ime.permission = 0;

        button.tap();
        tap(de);
        SystemClock.now += 30_001;
        Handler.posted.run();
        assert SpeechRecognizer.last.destroyed && Dialog.shown == null && Handler.posted == null;

        button.tap();
        tap(de);
        SpeechRecognizer.last.listener.onError(SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE);
        assert SpeechRecognizer.last.destroyed && TextView.status.contains("language packs");
        tap(en);
        ime.field = new EditorInfo();
        SpeechRecognizer.last.listener.onResults(new Bundle("different field"));
        assert SpeechRecognizer.last.destroyed && Dialog.shown == null;

        button.tap();
        tap(en);
        SpeechRecognizer.last.listener.onResults(new Bundle("stale"));
        InputConnection old = ime.connection;
        old.duringFinish = () -> ime.connection = new InputConnection();
        tap(insert);
        assert old.written.equals("Text") && ime.connection.written.isEmpty() && Dialog.shown == null;

        button.tap();
        tap(en);
        SpeechRecognizer.last.listener.onResults(new Bundle("expired"));
        SystemClock.now += 60_001;
        tap(insert);
        assert ime.connection.written.isEmpty() && Dialog.shown == null;
    }
}
