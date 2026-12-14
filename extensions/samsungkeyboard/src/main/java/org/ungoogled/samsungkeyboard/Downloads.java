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

    static boolean hasCode1004(String xml) {
        if (xml == null || !xml.contains("1004") || xml.length() > 1024 * 1024) return false;
        try {
            XmlPullParser parser = Xml.newPullParser();
            parser.setFeature(XmlPullParser.FEATURE_PROCESS_DOCDECL, false);
            parser.setInput(new StringReader(xml));
            boolean found = false;
            int roots = 0;
            for (int event = parser.next(); event != XmlPullParser.END_DOCUMENT; event = parser.next()) {
                if (event == XmlPullParser.START_TAG && parser.getDepth() == 1 && ++roots > 1) return false;
                if (event == XmlPullParser.START_TAG && "resultCode".equals(parser.getName())) {
                    if (found || !"1004".equals(parser.nextText().trim())) return false;
                    found = true;
                }
            }
            return found && parser.getDepth() == 0;
        } catch (XmlPullParserException | IOException | RuntimeException e) {
            return false;
        }
    }

    /** Never persist a refusal, infer it from the device manufacturer, or apply it to a different job. */
    public static void answer(String xml) {
        if (hasCode1004(xml)) new Handler(Looper.getMainLooper()).post(() -> show(true));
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
            show(false);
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

    private static void show(boolean response) {
        long now = SystemClock.elapsedRealtime();
        Context app = application;
        if (app == null || (shown != 0 && now - shown < 4000)) return;
        boolean de = "de".equals(Locale.getDefault().getLanguage());
        String message = response
                ? (de ? "Samsung-Sprachdienst meldet Code 1004." : "Samsung language service returned code 1004.")
                : (de ? "Sprachdownload fehlgeschlagen. Verbindung prüfen." : "Language download failed. Check connectivity.");
        try {
            Toast.makeText(app, message, Toast.LENGTH_LONG).show();
            shown = now;
        } catch (RuntimeException ignored) {
            // No notification permission or background service is needed.
        }
    }
}
