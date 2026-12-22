package org.ungoogled.samsungkeyboard;

import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.net.Uri;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.io.*;
import java.nio.file.Files;
import java.util.Set;
import java.util.concurrent.*;
import java.util.zip.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowDialog;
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

    public static class Manager extends Backup {
        @Override protected boolean backupOnly() { return false; }

        void selectRecovery(byte[] input) throws Exception {
            Shadows.shadowOf(getContentResolver()).registerInputStream(SOURCE, new ByteArrayInputStream(input));
            item("Sicherung wiederherstellen").performClick();
            onActivityResult(request, RESULT_OK, new Intent().setData(SOURCE));
            settle();
        }

        void confirm(int button) throws Exception {
            AlertDialog dialog = (AlertDialog) ShadowDialog.getLatestDialog();
            assertTrue(dialog.isShowing());
            assertEquals("Auswahl ersetzen", dialog.getButton(DialogInterface.BUTTON_POSITIVE).getText().toString());
            dialog.getButton(button).performClick();
            ShadowLooper.idleMainLooper();
            settle();
        }
    }

    @Test public void auditDamagedLibrary() throws Exception {
        File root = RuntimeEnvironment.getApplication().getCacheDir();
        PackStore store = new PackStore(root, Set.of("de","fr"));
        File backup = new File(root, "first.zip");
        Files.write(backup.toPath(), model("de"));
        try (PackStore.Change tx = store.prepare(backup)) { tx.apply(); }
        File library = new File(root, "hb-library-v1");
        var marker = new File(library, "current").toPath();
        byte[] before = Files.readAllBytes(marker);
        File broken = library.listFiles(f -> f.getName().matches("[a-f0-9]{64}"))[0];
        Files.write(broken.toPath(), new byte[0]);
        try (PackStore.Change tx = store.prepare(backup)) {
            assertThrows(IOException.class, tx::apply);
        }
        var controller = Robolectric.buildActivity(Manager.class).setup();
        Manager a = controller.get();
        a.settle();
        a.selectRecovery(new byte[]{1, 2, 3});
        a.item("Prüfung fehlgeschlagen");
        a.selectRecovery(model("fr"));
        a.confirm(DialogInterface.BUTTON_NEGATIVE);
        assertArrayEquals(before, Files.readAllBytes(marker));
        assertEquals(0, Files.size(broken.toPath()));

        a.selectRecovery(model("fr"));
        a.confirm(DialogInterface.BUTTON_POSITIVE);
        a.item("Pakete importieren");
        Manager fresh = controller.recreate().get();
        fresh.settle();
        fresh.item("Französisch");
        assertEquals(Set.of("fr"), store.current().sizes().keySet());
        try (PackStore.Change tx = store.prepare(backup)) {
            assertThrows(IOException.class, tx::restoreDamaged);
            tx.apply();
        }
        assertEquals(Set.of("de","fr"), store.current().sizes().keySet());
        controller.pause().stop().destroy();
    }

    @Test public void failedRecoveryWriteKeepsPreviousIndexAndParts() throws Exception {
        File root = RuntimeEnvironment.getApplication().getCacheDir();
        PackStore store = new PackStore(root, Set.of("de","fr"));
        File backup = new File(root, "first.zip");
        Files.write(backup.toPath(), model("de"));
        try (PackStore.Change tx = store.prepare(backup)) { tx.apply(); }
        File library = new File(root, "hb-library-v1");
        var marker = new File(library, "current").toPath();
        byte[] damaged = {1, 2, 3};
        Files.write(marker, damaged);
        // Deny the second part its destination, after the first part was staged.
        var target = library.listFiles(f -> f.length() == 5000)[0].toPath();
        var previous = library.listFiles(f -> f.getName().matches("[a-f0-9]{64}") && f.length() < 5000)[0].toPath();
        byte[] original = Files.readAllBytes(previous);
        Files.delete(target);
        Files.createDirectory(target);
        try (PackStore.Change tx = store.prepare(backup)) {
            assertThrows(IOException.class, tx::restoreDamaged);
        }
        assertArrayEquals(damaged, Files.readAllBytes(marker));
        assertArrayEquals(original, Files.readAllBytes(previous));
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
