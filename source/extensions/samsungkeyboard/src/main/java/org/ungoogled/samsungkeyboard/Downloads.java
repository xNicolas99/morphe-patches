package org.ungoogled.samsungkeyboard;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.SparseArray;
import android.util.Xml;
import android.widget.Toast;

import org.xmlpull.v1.XmlPullParser;
import org.xmlpull.v1.XmlPullParserException;

import java.io.IOException;
import java.io.StringReader;
import java.lang.ref.WeakReference;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.Locale;

/** Reports actual responses separately from job failures. Update checks share the same request method. */
public final class Downloads {
    private static final String LANGUAGE = "com.samsung.android.honeyboard.base.languagepack.language.Language";
    private static final int CANCELLED = -17;
    private static long shown;
    private static final long REPEAT_INTERVAL = 10 * 60 * 1000L;
    private static long lastResponse;
    private enum Request {
        SERVICE("Samsung-Sprachdienst", "Samsung language service"),
        UPDATE("Samsung-Sprachupdate", "Samsung language update"),
        DOWNLOAD("Samsung-Sprachdownload", "Samsung language download");

        final String de, en;
        long lastGeneric, lastModel;

        Request(String de, String en) {
            this.de = de;
            this.en = en;
        }
    }

    enum Result { OTHER, CODE_1004, INVALID_DEVICE }
    private static volatile RunningList running;
    private static volatile Context application;

    private Downloads() {
    }

    public static void attach(Context service) {
        application = service.getApplicationContext();
    }

    // One atomic snapshot. A settings page can disappear between the error and the main-thread callback.
    private static final class RunningList {
        final WeakReference<Object> owner;
        final Method end;
        volatile WeakReference<SparseArray<?>> jobs = new WeakReference<>(null);

        boolean stillActive(Object job) {
            SparseArray<?> table = jobs.get();
            if (table == null) return false;
            try {
                for (int i = 0; i < table.size(); i++) {
                    if (table.valueAt(i) == job) return true;
                }
                return false;
            } catch (RuntimeException ignored) {
                return false;
            }
        }

        RunningList(Object list, Method method) {
            owner = new WeakReference<>(list);
            end = method;
        }
    }

    static Result classify(String xml) {
        if (xml == null || xml.length() > 1024 * 1024 || !xml.contains("1004")) return Result.OTHER;
        try {
            XmlPullParser parser = Xml.newPullParser();
            parser.setFeature(XmlPullParser.FEATURE_PROCESS_DOCDECL, false);
            parser.setInput(new StringReader(xml));
            boolean directCode = false, invalidDevice = false;
            int roots = 0, codes = 0, messages = 0;
            for (int event = parser.next(); event != XmlPullParser.END_DOCUMENT; event = parser.next()) {
                if (event != XmlPullParser.START_TAG) continue;
                int depth = parser.getDepth();
                if (depth == 1 && ++roots > 1) return Result.OTHER;
                if ("resultCode".equals(parser.getName())) {
                    if (++codes > 1 || !"1004".equals(parser.nextText().trim())) return Result.OTHER;
                    directCode = depth == 2;
                } else if (depth == 2 && "resultMsg".equals(parser.getName())) {
                    // Only classify explicit wording next to the code. Never display server text.
                    messages++;
                    String message = parser.nextText().trim().toLowerCase(Locale.ROOT);
                    invalidDevice = message.startsWith("deviceid is invalid") || message.startsWith("invalid deviceid");
                }
            }
            if (codes != 1 || parser.getDepth() != 0) return Result.OTHER;
            return directCode && messages == 1 && invalidDevice ? Result.INVALID_DEVICE : Result.CODE_1004;
        } catch (XmlPullParserException | IOException | RuntimeException e) {
            return Result.OTHER;
        }
    }

    public static void answer(String xml) { answer(xml, Request.SERVICE); }
    public static void updateAnswer(String xml) { answer(xml, Request.UPDATE); }
    public static void downloadAnswer(String xml) { answer(xml, Request.DOWNLOAD); }

    private static void answer(String xml, Request request) {
        Result result = classify(xml);
        if (result != Result.OTHER) new Handler(Looper.getMainLooper()).post(() -> {
            long now = SystemClock.elapsedRealtime();
            if (application == null) return;
            lastResponse = now;
            boolean model = result == Result.INVALID_DEVICE;
            long previous = model ? request.lastModel : request.lastGeneric;
            if (previous != 0 && now - previous < REPEAT_INTERVAL) return;
            if (model) request.lastModel = now;
            else request.lastGeneric = now;
            boolean de = "de".equals(Locale.getDefault().getLanguage());
            String label = de ? request.de : request.en;
            String reason = model
                    ? (de ? " – Gerätekennung abgelehnt" : " – device ID rejected")
                    : (de ? " fehlgeschlagen" : " failed");
            notifyUser(label + reason + " (1004).");
        });
    }

    public static void downloads(Object list, String name) {
        try {
            for (Class<?> c = list.getClass(); c != Object.class && c != null; c = c.getSuperclass()) {
                for (Method method : c.getDeclaredMethods()) {
                    Class<?>[] p = method.getParameterTypes();
                    if (method.getName().equals(name) && method.getReturnType() == void.class
                            && !Modifier.isStatic(method.getModifiers()) && p.length == 2
                            && p[0].getName().equals(LANGUAGE) && p[1] == boolean.class) {
                        method.setAccessible(true);
                        running = new RunningList(list, method);
                        return;
                    }
                }
            }
        } catch (RuntimeException | LinkageError ignored) {
            // Leave cleanup to the app when reflection is unavailable.
        }
        running = null;
    }

    /** The keyboard owns the table. Do not retain its entries beyond their normal lifetime. */
    public static void active(Object list, SparseArray<?> jobs) {
        RunningList current = running;
        if (current != null && current.owner.get() == list) current.jobs = new WeakReference<>(jobs);
    }

    public static void failedTracked(Object job, int code) {
        report(job, code, true);
    }

    public static void failed(Object job, int code) {
        report(job, code, false);
    }

    /** false selects Samsung's cancellation cleanup. Keep the original error handler in place. */
    private static void report(Object job, int code, boolean tracked) {
        if (code == CANCELLED) return;
        RunningList current = running;
        Object language = current == null ? null : languageOf(job);
        new Handler(Looper.getMainLooper()).post(() -> {
            if (language != null && current == running) {
                Object list = current.owner.get();
                if (list != null && (!tracked || current.stillActive(job))) {
                    try {
                        current.end.invoke(list, language, false);
                    } catch (ReflectiveOperationException | RuntimeException | LinkageError ignored) {
                        // The original failure handler remains active.
                    }
                }
            }
            showFailure();
        });
    }

    private static Object languageOf(Object job) {
        try {
            for (Class<?> c = job.getClass(); c != null && c != Object.class; c = c.getSuperclass()) {
                for (Field f : c.getDeclaredFields()) {
                    if (Modifier.isStatic(f.getModifiers()) || !f.getType().getName().equals(LANGUAGE)) continue;
                    f.setAccessible(true);
                    return f.get(job);
                }
            }
        } catch (ReflectiveOperationException | RuntimeException | LinkageError ignored) {
            // Missing or changed language field.
        }
        return null;
    }

    private static void showFailure() {
        long now = SystemClock.elapsedRealtime();
        // A job failure often follows the XML response. Avoid a second, misleading connectivity hint.
        if (application == null || (shown != 0 && now - shown < 4000)
                || (lastResponse != 0 && now - lastResponse < 4000)) return;
        shown = now;
        boolean de = "de".equals(Locale.getDefault().getLanguage());
        notifyUser(de ? "Sprachdownload fehlgeschlagen." : "Language download failed.");
    }

    private static void notifyUser(String message) {
        try {
            Toast.makeText(application, message, Toast.LENGTH_LONG).show();
        } catch (RuntimeException ignored) {
            // No notification permission or background service is needed.
        }
    }
}
