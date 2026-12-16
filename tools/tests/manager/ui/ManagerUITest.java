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
        @Override protected boolean backupOnly() { return true; }
        @Override protected File findKeyboard() throws IOException {
            File apk = new File(getCacheDir(), "auto.zip");
            try (FileOutputStream stream = new FileOutputStream(apk)) { stream.write(model("de")); }
            return apk;
        }
        @Override protected PackStore openStore(File apk) {
            return new PackStore(getCacheDir(), Set.of("de","fr"));
        }
        @Override public void startActivityForResult(Intent intent, int code) { request = code; }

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
