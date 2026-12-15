package org.ungoogled.honeyboardexport;

import android.app.Application;
import java.io.File;
import java.nio.file.Files;
import java.util.concurrent.atomic.AtomicInteger;

/** Exercise both process entry points on separate JVMs using small Android test doubles. */
public class ProcessChecks {
    public static class TestKeyboard extends Application {}
    public static void main(String[] args) throws Exception {
        File root = new File(args[0]);
        System.setProperty("test.private", root.getAbsolutePath());
        var factory = new TransferFactory();
        var loader = ProcessChecks.class.getClassLoader();
        if (args[1].equals("settings")) {
            System.setProperty("test.process", TransferFactory.COPY);
            var app = factory.instantiateApplication(loader, TestKeyboard.class.getName());
            assert app instanceof TestKeyboard;
            var forwarded = new AtomicInteger();
            Thread.setDefaultUncaughtExceptionHandler((thread, error) -> forwarded.incrementAndGet());
            StartupTrace.attach(app);
            StartupTrace.creating();
            var cause = new IllegalStateException("private message https://example.invalid/");
            cause.setStackTrace(new StackTraceElement[] {
                new StackTraceElement("com.samsung.android.honeyboard.test.Languages", "load", "secret.txt", 37),
                new StackTraceElement("untrusted/path", "not a method", "secret.txt", 0)
            });
            var failure = new RuntimeException("private outer", cause);
            assert StartupTrace.summarize(failure).startsWith("HoneyBoard-Start");
            StartupTrace.predictionPage();
            var denied = new SecurityException("content://private-data");
            var ipc = new StackTraceElement[14];
            java.util.Arrays.fill(ipc, new StackTraceElement("android.os.Parcel", "readException", "hidden", 7));
            ipc[13] = new StackTraceElement("com.samsung.android.honeyboard.test.Source", "lookup", "hidden", 22);
            denied.setStackTrace(ipc);
            String trace = StartupTrace.summarize(denied);
            assert trace.startsWith("Texterkennung") && trace.contains("HB.test.Source.lookup +22");
            assert !trace.contains("content://") && !trace.contains("hidden") && trace.lines().count() == 4;
            StartupTrace.prediction(0x00100038, true);
            assert StartupTrace.predictionLabel().isEmpty();
            StartupTrace.prediction(0x00100000, true);
            assert StartupTrace.predictionLabel().contains("vorhanden");
            StartupTrace.prediction(0x00100000, false);
            StartupTrace.settings();
            DownloadStatus.answer("1004");
            DownloadStatus.failure(-18);
            Thread.getDefaultUncaughtExceptionHandler().uncaughtException(Thread.currentThread(), failure);
            assert forwarded.get() == 1;
            return;
        }
        System.setProperty("test.process", TransferFactory.COPY + ":report");
        var app = factory.instantiateApplication(loader, "missing.SamsungApplication");
        assert app.getClass() == Application.class;
        StartupTrace.use(root);
        if (args[1].equals("prepare")) {
            // An in-place update inherits the last attempt and crash from test 1.1.
            var old = Files.createDirectories(root.toPath().resolve("galaxy-test-v11"));
            Files.writeString(old.resolve("attempt"), Long.toString(System.currentTimeMillis()));
            Files.writeString(old.resolve("crash"), "Initialisierung · java.lang.SecurityException");
            Files.writeString(old.resolve("result"), "1004");
            assert StartupTrace.diagnosis(app).isEmpty();
            DownloadStatus.answer("1004");
            assert DownloadStatus.label().isEmpty();
            StartupTrace.begin();
            assert StartupTrace.diagnosis(app).isEmpty();
            return;
        }
        String report = StartupTrace.diagnosis(app);
        assert report.equals("Einstellungen · java.lang.IllegalStateException\nHB.test.Languages.load +37\n?.?") : report;
        assert DownloadStatus.label().contains("1004");
        assert StartupTrace.predictionLabel().contains("fehlt");
        for (File file : new File(root, "galaxy-test-v11").listFiles()) {
            String content = Files.readString(file.toPath());
            assert !content.contains("private") && !content.contains("secret") && !content.contains("https");
        }
        StartupTrace.begin();
        assert StartupTrace.diagnosis(app).isEmpty();
        assert StartupTrace.predictionLabel().isEmpty();
        assert DownloadStatus.label().isEmpty();
        DownloadStatus.answer("1004");
        Files.writeString(root.toPath().resolve("galaxy-test-v11/attempt"), TransferFactory.VERSION + "/1");
        assert DownloadStatus.label().isEmpty();
        System.out.println("Isolated launcher, settings crash, handler delegation, privacy, reset and timeout verified.");
    }
}
