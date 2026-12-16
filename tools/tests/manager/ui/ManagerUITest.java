package org.ungoogled.samsungkeyboard;

import android.content.Intent;
import android.net.Uri;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.io.*;
import java.util.Set;
import java.util.concurrent.*;
import java.util.zip.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowLooper;
import org.robolectric.util.ReflectionHelpers;

import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk={33,35}, manifest=Config.NONE)
public class ManagerUITest {
    private static final Uri SOURCE = Uri.parse("content://tests/other");
    private static final Uri TARGET = Uri.parse("content://tests/backup");

    private static byte[] model(String id) throws IOException {
        ByteArrayOutputStream data = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(data)) {
            zip.putNextEntry(new ZipEntry(id + "/config.xml"));
            zip.write("<Version>1</Version>".getBytes("UTF-8"));
            zip.putNextEntry(new ZipEntry(id + "/model.lm"));
            zip.write(new byte[5000]);
        }
        return data.toByteArray();
    }

    public static class Backup extends HoneyboardManager {
        int request;
        RuntimeException failure;
        @Override protected boolean backupOnly() { return true; }
        @Override protected File findKeyboard() throws IOException {
            File apk = new File(getCacheDir(), "auto.zip");
            try (FileOutputStream stream = new FileOutputStream(apk)) { stream.write(model("de")); }
            return apk;
        }
        @Override protected PackStore openStore(File apk) {
            return new PackStore(getCacheDir(), Set.of("de","fr"));
        }
        @Override public void startActivityForResult(Intent intent, int code) {
            if (failure != null) throw failure;
            request = code;
        }

        void settle() throws Exception {
            ExecutorService io = ReflectionHelpers.getStaticField(HoneyboardManager.class, "IO");
            io.submit(() -> {}).get(10, TimeUnit.SECONDS);
            ShadowLooper.idleMainLooper();
        }
        TextView item(String label) {
            LinearLayout body = ReflectionHelpers.getField(this, "body");
            for (int i = 0; i < body.getChildCount(); i++) {
                TextView view = (TextView)body.getChildAt(i);
                if (view.getText().toString().startsWith(label)) return view;
            }
            throw new AssertionError("Missing " + label);
        }
        void selectOther() throws Exception {
            settle();
            item("Deutsch");
            Shadows.shadowOf(getContentResolver()).registerInputStream(SOURCE, new ByteArrayInputStream(model("fr")));
            item("Gepatchte APK auswählen").performClick();
            onActivityResult(request, RESULT_OK, new Intent().setData(SOURCE));
            settle();
            item("Französisch");
            item("Sicherung speichern").performClick();
        }
        ByteArrayOutputStream complete(int code) throws Exception {
            var output = new ByteArrayOutputStream();
            var resolver = Shadows.shadowOf(getContentResolver());
            resolver.registerOutputStream(TARGET, output);
            resolver.registerInputStreamSupplier(TARGET, () -> new ByteArrayInputStream(output.toByteArray()));
            onActivityResult(code, RESULT_OK, new Intent().setData(TARGET));
            settle();
            return output;
        }
    }

    @Test public void recreatedPickerCannotSaveAutoSelectedModel() throws Exception {
        var controller = Robolectric.buildActivity(Backup.class).setup();
        Backup old = controller.get();
        old.selectOther();
        Backup fresh = controller.recreate().get();
        fresh.settle();
        fresh.item("Deutsch");
        assertEquals(0, fresh.complete(old.request).size());
        fresh.item("Auswahl geändert");
        controller.pause().stop().destroy();
    }

    @Test public void pickerErrorsAndCancellationAllowRetry() throws Exception {
        var controller = Robolectric.buildActivity(Backup.class).setup();
        Backup a = controller.get();
        a.settle();
        for (RuntimeException error : new RuntimeException[]{new android.content.ActivityNotFoundException(), new SecurityException()}) {
            a.failure = error;
            for (String action : new String[]{"Gepatchte APK auswählen", "Sicherung speichern"}) {
                a.item(action).performClick();
                a.item("Dateiauswahl nicht verfügbar");
                assertNull(ReflectionHelpers.getField(a, "requestedBackup"));
            }
        }
        a.failure = null;
        a.item("Sicherung speichern").performClick();
        a.onActivityResult(a.request, Backup.RESULT_CANCELED, null);
        assertNull(ReflectionHelpers.getField(a, "requestedBackup"));
        a.selectOther();
        assertTrue(a.complete(a.request).size() > 0);
        a.item("Sicherung geprüft");
        controller.pause().stop().destroy();
    }

    @Test public void galaxyExportHandlesMissingPicker() throws Exception {
        var controller = Robolectric.buildActivity(org.ungoogled.honeyboardexport.ExportActivity.class).setup();
        var a = controller.get();
        ExecutorService worker = ReflectionHelpers.getField(a, "worker");
        worker.submit(() -> {}).get(10, TimeUnit.SECONDS);
        ShadowLooper.idleMainLooper();
        Shadows.shadowOf(a.getApplication()).checkActivities(true);
        TextView action = ReflectionHelpers.getField(a, "action");
        TextView status = ReflectionHelpers.getField(a, "status");
        action.performClick();
        assertTrue(status.getText().toString().startsWith("Dateiauswahl nicht verfügbar"));
        controller.pause().stop().destroy();
    }

    @Test public void matchingPickerSavesSelectedModel() throws Exception {
        var controller = Robolectric.buildActivity(Backup.class).setup();
        Backup a = controller.get();
        a.selectOther();
        byte[] zip = a.complete(a.request).toByteArray();
        a.item("Sicherung geprüft");
        try (ZipInputStream input = new ZipInputStream(new ByteArrayInputStream(zip))) {
            assertTrue(input.getNextEntry().getName().startsWith("fr/"));
        }
        controller.pause().stop().destroy();
    }
}
