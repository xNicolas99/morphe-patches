package org.ungoogled.samsungkeyboard;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Build;
import android.os.Handler;
import android.os.SystemClock;
import android.widget.Toast;
import com.samsung.android.honeyboard.base.languagepack.language.Language;

import java.util.Locale;

public final class LanguageChecks {
    private static final String CODE = "<resultCode>1004</resultCode>";
    private static final String WAITING = "NEED_TO_DOWNLOAD_SELECTED_LANGUAGES";

    static class Job {
        static final Language unrelated = new Language(22);
        private final Language language = new Language(11);
    }

    static class Running {
        int calls;
        Language last;

        private void end(Language language, boolean success) {
            assert !success;
            calls++;
            last = language;
        }

        private static void incorrect(Language language, boolean success) { throw new AssertionError(); }
    }

    private static void responses() {
        assert Downloads.classify(CODE) == Downloads.Result.CODE_1004;
        assert Downloads.classify("<s:resultCode xmlns:s='urn:test'>1004</s:resultCode>") == Downloads.Result.CODE_1004;
        assert Downloads.classify("<response><resultCode> 1004\n</resultCode></response>") == Downloads.Result.CODE_1004;
        String invalidId = "<resultMsg>deviceId is invalid for this model</resultMsg>";
        assert Downloads.classify("<r>" + invalidId + CODE + "</r>") == Downloads.Result.INVALID_DEVICE;
        assert Downloads.classify("<r>" + CODE + "<other>" + invalidId + "</other></r>") == Downloads.Result.CODE_1004;
        assert Downloads.classify("<r>" + CODE + invalidId + invalidId + "</r>") == Downloads.Result.CODE_1004;
        assert Downloads.classify("<r><resultCode>0</resultCode>" + invalidId + "</r>") == Downloads.Result.OTHER;
        for (String invalid : new String[]{null, "", "1004", "<message>1004</message>", "<resultCode>10040</resultCode>",
                CODE + "junk", CODE + "<another/>", "<r>" + CODE, "<!--" + CODE + "-->",
                "<resultCode>1004", "<r>" + CODE + "</broken>", "<r>" + CODE + CODE + "</r>",
                "<r>" + CODE + "<resultCode>0</resultCode></r>", "<r>" + CODE + " ".repeat(1024 * 1024) + "</r>"}) {
            assert Downloads.classify(invalid) == Downloads.Result.OTHER : invalid == null ? "null" : invalid.substring(0, Math.min(60, invalid.length()));
            Downloads.answer(invalid);
        }
        assert Handler.tasks.isEmpty();
    }

    private static void jobs() {
        Locale.setDefault(Locale.ENGLISH);
        Downloads.attach(new Context());
        Running old = new Running() {};
        Running next = new Running();
        Job job = new Job() {};
        Downloads.downloads(old, "end");
        Build.MANUFACTURER = "SamSUNG";
        SharedPreferences prefs = new SharedPreferences();
        assert Languages.waiting(prefs, WAITING, null).equals("stored-" + WAITING);
        Downloads.answer(CODE);  // An update check may run independently of a download.
        Handler.drain();
        assert Toast.messages.size() == 1 && Toast.messages.get(0).contains("1004");
        assert Languages.waiting(prefs, WAITING, null).equals("stored-" + WAITING);
        assert prefs.reads == 2;
        Build.MANUFACTURER = "Xiaomi";
        assert old.calls == 0;
        SystemClock.now += 5000;
        Downloads.failed(job, 42);
        assert old.calls == 0;
        Handler.drain();
        assert old.calls == 1 && old.last == job.language;
        assert Toast.messages.size() == 2 && !Toast.messages.get(1).contains("1004");

        Downloads.failed(job, 42);
        Downloads.downloads(next, "end");
        Handler.drain();
        assert old.calls == 1 && next.calls == 0;
        assert Toast.messages.size() == 2;  // Rate limited.
        SystemClock.now += 5000;
        Downloads.failed(job, -17);
        assert Handler.tasks.isEmpty() && next.calls == 0;
        Locale.setDefault(Locale.GERMAN);
        Downloads.answer("");
        Downloads.failed(job, 42);
        Handler.drain();
        assert next.calls == 1 && Toast.messages.get(2).contains("fehlgeschlagen");
        android.util.SparseArray<Job> active = new android.util.SparseArray<>();
        active.put(11, job);
        Downloads.active(next, active);
        Downloads.failedTracked(job, 42);
        active.put(11, new Job()); // Same language ID, another job by the time the handler runs.
        Handler.drain();
        assert next.calls == 1;
        active.put(11, job);
        Downloads.failedTracked(job, 42);
        Handler.drain();
        assert next.calls == 2;
        Downloads.downloads(old, "incorrect");
        Downloads.failed(job, 42);
        Handler.drain();
        assert next.calls == 2 && old.calls == 1;
    }

    private static void notices() {
        Locale.setDefault(Locale.GERMAN);
        Toast.messages.clear();
        SystemClock.now += 5000;
        Downloads.updateAnswer(CODE);
        Handler.drain();
        assert Toast.messages.size() == 1 && Toast.messages.get(0).contains("Sprachupdate");
        SystemClock.now += 5000;
        Downloads.updateAnswer(CODE);
        Downloads.failed(new Job(), 42);
        Handler.drain();
        assert Toast.messages.size() == 1;
        Downloads.downloadAnswer(CODE);
        Handler.drain();
        assert Toast.messages.get(1).contains("Sprachdownload") && !Toast.messages.get(1).contains("Gerätekennung");
        String rejected = "<r>" + CODE + "<resultMsg>deviceId is invalid TEST_PRIVATE</resultMsg></r>";
        Downloads.downloadAnswer(rejected);
        Handler.drain();
        assert Toast.messages.get(2).contains("Gerätekennung") && !Toast.messages.get(2).contains("TEST_PRIVATE");
        SystemClock.now += 590000;
        Downloads.downloadAnswer(rejected);
        Handler.drain();
        assert Toast.messages.size() == 3;
        SystemClock.now += 10000;
        Downloads.downloadAnswer(rejected);
        Handler.drain();
        assert Toast.messages.size() == 4;
    }

    private static void languageRows() {
        assert Languages.preloaded(null, true);
        assert !Languages.preloaded(null, false);
        assert !Languages.preloaded(new Object(), false);
        assert !Languages.preloaded(new Object() { public String getId() { return "11"; } }, false);
        assert !Languages.preloaded(new Language(11) { public int getId() { throw new LinkageError(); } }, false);
        assert Languages.preloaded(new Language(11), false);
        for (int id : new int[]{0, -1, 0x00460000, 0x00470010, 0x00470011, 0x00470012,
                0x03520000, 0x03520010, 0x03530000, 0x03530012}) {
            assert !Languages.preloaded(new Language(id), false);
            assert Languages.preloaded(new Language(id), true);
        }

        SharedPreferences prefs = new SharedPreferences();
        assert Languages.waiting(prefs, WAITING, null) == null;
        assert Languages.waiting(prefs, WAITING, "fallback").equals("fallback");
        assert prefs.reads == 0;
        assert Languages.waiting(prefs, "other", null).equals("stored-other");
        assert prefs.reads == 1;
    }

    public static void main(String[] args) {
        responses();
        jobs();
        notices();
        languageRows();
    }
}
