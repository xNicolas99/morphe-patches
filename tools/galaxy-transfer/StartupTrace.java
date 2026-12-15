package org.ungoogled.honeyboardexport;

import android.app.ActivityManager;
import android.app.Application;
import android.app.ApplicationExitInfo;
import android.content.Context;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;

/** One local attempt shared between the two private processes. No logs, exception
 * messages, filenames, thread names, requests, input or device identifiers. */
public final class StartupTrace {
    private static volatile File directory;
    private static volatile String stage = "Initialisierung";
    private static final String START = "attempt", CRASH = "crash", CODE = "result";
    private static final String PREDICTION = "prediction";
    private static final String PREFIX = TransferFactory.VERSION + "/";
    private static final int LIMIT = 2048;

    private StartupTrace() {}

    static void use(File privateDir) {
        directory = new File(privateDir, "galaxy-test-v11");
    }

    public static void attach(Context context) {
        try {
            if (!TransferFactory.COPY.equals(Application.getProcessName())) return;
            use(context.getNoBackupFilesDir());
            Thread.UncaughtExceptionHandler previous = Thread.getDefaultUncaughtExceptionHandler();
            if (previous == null) return;
            Thread.setDefaultUncaughtExceptionHandler((thread, error) -> {
                try {
                    if (started() > 0) write(CRASH, summarize(error));
                } catch (Throwable ignored) {
                    // A broken reporter must never replace Android's crash handling.
                } finally {
                    previous.uncaughtException(thread, error);
                }
            });
        } catch (RuntimeException ignored) {
            // Diagnostics are optional.
        }
    }

    public static void creating() { stage = "HoneyBoard-Start"; }
    public static void settings() { stage = "Einstellungen"; }
    public static void predictionPage() { stage = "Texterkennung"; }

    static String summarize(Throwable error) {
        Throwable cause = error;
        for (int i = 0; i < 10; i++) {
            Throwable next = cause.getCause();
            if (next == null || next == cause) break;
            cause = next;
        }
        StringBuilder text = new StringBuilder(stage).append(" · ").append(symbol(cause.getClass().getName()));
        int count = 0;
        for (StackTraceElement frame : cause.getStackTrace()) {
            if (count == 7) break;
            // IPC errors often start with ten or more Android plumbing frames.
            // Reserve room for the first actual caller in HoneyBoard.
            String owner = frame.getClassName();
            if (count >= 2 && (owner.startsWith("android.") || owner.startsWith("androidx.") ||
                    owner.startsWith("java.") || owner.startsWith("com.android."))) continue;
            count++;
            String name = symbol(frame.getClassName()).replace("com.samsung.android.honeyboard.", "HB.");
            text.append('\n').append(name).append('.').append(symbol(frame.getMethodName()));
            if (frame.getLineNumber() > 0) text.append(" +").append(frame.getLineNumber());
        }
        return text.toString();
    }

    private static String symbol(String value) {
        return value != null && value.matches("[a-zA-Z0-9_.$<>-]{1,112}") ? value : "?";
    }

    static void begin() {
        write(CRASH, "");
        write(CODE, "");
        write(PREDICTION, "");
        write(START, PREFIX + System.currentTimeMillis());
    }

    // Observe the existing check made when enabling German, without changing its result.
    public static void prediction(int language, boolean available) {
        if (language != 0x00100000 || started() == 0) return;
        write(PREDICTION, available ? "1" : "0");
    }

    static String predictionLabel() {
        if (started() == 0) return "";
        switch (read(PREDICTION)) {
            case "1": return "Samsung meldet Deutsch als vorhanden. In der Testkopie ist kein vollständiges Basismodell lesbar.";
            case "0": return "Samsung meldet, dass das Modell fehlt. Nach dem Download erneut prüfen.";
            default: return "";
        }
    }

    private static long started() {
        try {
            // An update keeps the app's data. Do not display a crash from an older test.
            String attempt = read(START);
            if (!attempt.startsWith(PREFIX)) return 0L;
            long start = Long.parseLong(attempt.substring(PREFIX.length()));
            long now = System.currentTimeMillis();
            return start > now - 86400000L && start <= now ? start : 0L;
        } catch (NumberFormatException ignored) {
            return 0L;
        }
    }

    static void record(int code) {
        if (code < -100 || code > 999999 || started() == 0) return;
        // A nonzero Store response is more specific than the subsequent job failure.
        if (code < 0 && result() > 0) return;
        write(CODE, Integer.toString(code));
    }

    static int result() {
        if (started() == 0) return 0;
        try {
            int value = Integer.parseInt(read(CODE));
            return value >= -100 && value <= 999999 ? value : 0;
        } catch (NumberFormatException ignored) {
            return 0;
        }
    }

    static String diagnosis(Context context) {
        long since = started();
        if (since == 0) return "";
        String crash = read(CRASH);
        if (!crash.isEmpty()) return crash;
        try {
            // Native/very early failures need not reach the Java handler.
            ActivityManager manager = context.getSystemService(ActivityManager.class);
            for (ApplicationExitInfo info : manager.getHistoricalProcessExitReasons(TransferFactory.COPY, 0, 8)) {
                if (!TransferFactory.COPY.equals(info.getProcessName()) || info.getTimestamp() < since) continue;
                switch (info.getReason()) {
                    case ApplicationExitInfo.REASON_CRASH: return "Java-Absturz beim Start oder in den Einstellungen";
                    case ApplicationExitInfo.REASON_CRASH_NATIVE: return "Nativer Absturz · Signal " + info.getStatus();
                    case ApplicationExitInfo.REASON_SIGNALED: return "Prozess beendet · Signal " + info.getStatus();
                    case ApplicationExitInfo.REASON_ANR: return "Einstellungen reagieren nicht";
                    case ApplicationExitInfo.REASON_INITIALIZATION_FAILURE: return "Android konnte die App nicht initialisieren";
                    default: return "";
                }
            }
        } catch (RuntimeException ignored) {
            // Access to exit reasons can vary by ROM.
        }
        return "";
    }

    private static void write(String key, String value) {
        File dir = directory;
        if (dir == null || value.length() > LIMIT) return;
        try {
            if (!dir.isDirectory() && !dir.mkdirs() && !dir.isDirectory()) return;
            File file = new File(dir, key);
            File tmp = File.createTempFile("new", ".tmp", dir);
            try {
                Files.write(tmp.toPath(), value.getBytes(StandardCharsets.UTF_8));
                Files.move(tmp.toPath(), file.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } finally {
                tmp.delete();
            }
        } catch (IOException | RuntimeException ignored) {}
    }

    private static String read(String key) {
        File dir = directory;
        if (dir == null) return "";
        try {
            File file = new File(dir, key);
            if (file.isFile() && file.length() <= LIMIT)
                return new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8);
        } catch (IOException | RuntimeException ignored) {}
        return "";
    }
}
