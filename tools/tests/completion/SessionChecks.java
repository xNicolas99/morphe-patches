package org.ungoogled.samsungkeyboard;

import android.inputmethodservice.InputMethodService;
import android.os.Handler;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.TextView;

import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.TimeUnit;

/** Drive the real session callbacks including the worker queue and the click-time editor guards. */
public class SessionChecks {
    private static final InputMethodService service = new InputMethodService();
    private static final FrameLayout frame = new FrameLayout();
    private static ExecutorService worker;

    private static void settle() throws Exception {
        Handler.drain();
        worker.submit(() -> {}).get(20, TimeUnit.SECONDS);
        Handler.drain();
    }

    private static void checkRow(SamsungCandidates row) {
        var out = new InputMethodService.Insets();
        LocalSuggestions.insets(out);
        assert frame.getChildCount() == 1 && row.getParent() == frame && row.isShown();
        assert row.getChildCount() > 0 && out.contentTopInsets == 452 && out.visibleTopInsets == 452;
    }

    public static void main(String[] args) throws Exception {
        Locale.setDefault(Locale.GERMAN);
        var executor = LocalSuggestions.class.getDeclaredField("WORKER");
        executor.setAccessible(true);
        worker = (ExecutorService) executor.get(null);
        try {
            frame.height = 1000;
            service.decor.content = frame;
            LocalSuggestions.start(service);
            LocalSuggestions.changed(service, 0, 0, 0, 0);
            Handler.drainOne();
            assert frame.getChildCount() == 1;
            settle();
            SamsungCandidates row = (SamsungCandidates) frame.getChildAt(0);
            checkRow(row);
            Button comma = (Button) row.getChildAt(0);
            assert comma.text.equals(",");
            for (String text : new String[]{"T", "Ta", "Tasta", "Tastatur ", "Tastatur !", "", "zzzzzzzz", null, "Tasta"}) {
                service.editor.text = text;
                int cursor = text == null ? 0 : text.length();
                LocalSuggestions.changed(service, 0, 0, cursor, cursor);
                settle();
                checkRow(row);
                if ("Tasta".equals(text)) {
                    boolean found = false;
                    for (int i = 0; i < row.getChildCount(); i++)
                        found |= ((TextView) row.getChildAt(i)).text.equals("Tastatur");
                    assert found;
                }
                if (text == null) assert !(row.getChildAt(0) instanceof Button);
            }
            comma.click.accept(comma);
            assert service.editor.text.equals("Tasta");
            LocalSuggestions.changed(service, 5, 5, 0, 5);
            checkRow(row);
            assert !(row.getChildAt(0) instanceof Button);
            service.editor.text = "";
            LocalSuggestions.changed(service, 0, 5, 0, 0);
            settle();
            Button question = (Button) row.getChildAt(1);
            question.click.accept(question);
            assert service.editor.text.equals("?");
            // Exercise the intermediate layout between callbacks, including a temporarily missing editor.
            for (int i = 0; i < 80; i++) {
                service.editor.text = i % 2 == 0 ? "Tasta" : "Tastatur ";
                LocalSuggestions.changed(service, 0, 0, 5, 5);
                LocalSuggestions.begin(service, service.info, true);
                checkRow(row);
                assert !(row.getChildAt(0) instanceof Button);
                LocalSuggestions.start(service);
                checkRow(row);
                service.disconnected = i % 3 == 0;
                settle();
                checkRow(row);
                assert frame.removals == 0;
                if (service.disconnected) assert !(row.getChildAt(0) instanceof Button);
                service.disconnected = false;
            }
            assert service.editor.replacements == 0;
            if (args.length > 0 && Boolean.parseBoolean(args[0])) {
                service.editor.allowReplacement = true;
                for (boolean changeField : new boolean[]{false, true}) {
                    service.editor.text = "Tastaur";
                    LocalSuggestions.changed(service, 0, 0, 7, 7);
                    settle();
                    service.editor.text += " ";
                    LocalSuggestions.changed(service, 7, 7, 8, 8);
                    settle();
                    settle(); // The correction schedules a fresh query.
                    assert service.editor.text.equals("Tastatur ");
                    Button undo = (Button) row.getChildAt(0);
                    assert undo.text.equals("↶ Tastaur");
                    service.editor.reject = true;
                    undo.click.accept(undo);
                    settle();
                    assert service.editor.text.equals("Tastatur ");
                    Button retry = (Button) row.getChildAt(0);
                    assert retry.text.equals("↶ Tastaur");
                    service.editor.reject = false;
                    if (changeField) {
                        LocalSuggestions.begin(service, service.info, false);
                        LocalSuggestions.start(service);
                        settle();
                        row = (SamsungCandidates) frame.getChildAt(0);
                    }
                    int calls = service.editor.replacements;
                    retry.click.accept(retry);
                    settle();
                    assert service.editor.replacements == calls + (changeField ? 0 : 1);
                    assert service.editor.text.equals(changeField ? "Tastatur " : "Tastaur ");
                    assert !((TextView) row.getChildAt(0)).text.equals("↶ Tastaur");
                }
            }
            LocalSuggestions.begin(service, service.info, true);
            service.info.inputType = 0x81;
            LocalSuggestions.begin(service, service.info, true);
            assert frame.getChildCount() == 0;
            service.info.inputType = 1;
            LocalSuggestions.start(service);
            settle();
            // The editor can report plain text even in a login form. Cancel pending word reads,
            // suppress the pasted prefix through a restart, then recover in the next session.
            LocalSuggestions.changed(service, 0, 0, 5, 5);
            LocalSuggestions.beforePrivatePaste(service);
            service.editor.text = "Tasta";
            LocalSuggestions.changed(service, 0, 0, 5, 5);
            settle();
            assert frame.getChildCount() == 0;
            // restartInput may also exchange the Android connection for the same field.
            service.editor = new android.view.inputmethod.InputConnection();
            service.editor.text = "Tasta";
            LocalSuggestions.begin(service, service.info, true);
            LocalSuggestions.start(service);
            settle();
            assert frame.getChildCount() == 0;
            LocalSuggestions.clear(service);
            service.editor.text = "";
            LocalSuggestions.start(service);
            settle();
            assert frame.getChildCount() == 1;
            LocalSuggestions.clear(service);
            settle();
            assert frame.getChildCount() == 0;
            service.info.inputType = 0x81; // text password
            LocalSuggestions.start(service);
            settle();
            assert frame.getChildCount() == 0;
            System.out.println("Stable words, 80 restart cycles, null connections, stale taps, shutdown and password checks passed");
        } finally {
            worker.shutdownNow();
        }
    }
}
