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

    /** Opens an APK with embedded packs, as the patched keyboard does on the first start. */
    public static class Embedded extends Manager {
        static boolean broken, unreadable;
        @Override protected File findKeyboard() throws IOException {
            if (unreadable) throw new IOException();
            File apk = new File(getCacheDir(), "embedded.zip");
            byte[][] files = {"<Version>1</Version>".getBytes("UTF-8"), new byte[5000]};
            String[] names = {"de/config.xml", "de/model.lm"};
            StringBuilder index = new StringBuilder("#packs-v1\n");
            try (ZipOutputStream zip = new ZipOutputStream(new FileOutputStream(apk))) {
                zip.putNextEntry(new ZipEntry("AndroidManifest.xml"));
                zip.write(1);
                for (int i = 0; i < files.length; i++) {
                    zip.putNextEntry(new ZipEntry("assets/honeyboard_de/" + i + ".bin"));
                    zip.write(files[i]);
                    byte[] hash = java.security.MessageDigest.getInstance("SHA-256").digest(files[i]);
                    if (broken) hash[0]++;
                    index.append(java.util.HexFormat.of().formatHex(hash)).append(' ').append(names[i]).append('\n');
                }
                zip.putNextEntry(new ZipEntry("assets/honeyboard_de/index"));
                zip.write(index.toString().getBytes("UTF-8"));
            } catch (java.security.NoSuchAlgorithmException e) { throw new AssertionError(e); }
            return apk;
        }
        boolean has(String label) {
            try { return item(label) != null; } catch (AssertionError missing) { return false; }
        }
    }

    @Test public void failedTakeoverOffersRetryAndImport() throws Exception {
        PackStore store = new PackStore(RuntimeEnvironment.getApplication().getCacheDir(), Set.of("de","fr"));
        Embedded.broken = false;
        Embedded.unreadable = true;
        var controller = Robolectric.buildActivity(Embedded.class).setup();
        Embedded a = controller.get();
        a.settle();
        a.item("Prüfung fehlgeschlagen");
        assertFalse(a.has("Pakete importieren"));
        Embedded.unreadable = false;
        Embedded.broken = true;
        a.item("Erneut prüfen").performClick();
        a.settle();
        a.item("Die Pakete aus dieser APK wurden noch nicht übernommen");
        a.item("Pakete importieren");
        assertNull(store.current());
        Embedded.broken = false;
        a.item("Erneut prüfen").performClick();
        a.settle();
        a.item("Deutsch");
        assertFalse(a.has("Die Pakete aus dieser APK") || a.has("Erneut prüfen"));
        assertEquals(Set.of("de"), store.current().sizes().keySet());
        controller.pause().stop().destroy();
    }

    @Test public void importAfterFailedTakeover() throws Exception {
        PackStore store = new PackStore(RuntimeEnvironment.getApplication().getCacheDir(), Set.of("de","fr"));
        Embedded.unreadable = false;
        Embedded.broken = true;
        var controller = Robolectric.buildActivity(Embedded.class).setup();
        Embedded a = controller.get();
        a.settle();
        Shadows.shadowOf(a.getContentResolver()).registerInputStream(SOURCE, new ByteArrayInputStream(model("fr")));
        a.item("Pakete importieren").performClick();
        a.onActivityResult(a.request, Backup.RESULT_OK, new Intent().setData(SOURCE));
        a.settle();
        AlertDialog dialog = (AlertDialog) ShadowDialog.getLatestDialog();
        assertEquals("Importieren", dialog.getButton(DialogInterface.BUTTON_POSITIVE).getText().toString());
        assertNull(store.current());
        dialog.getButton(DialogInterface.BUTTON_POSITIVE).performClick();
        ShadowLooper.idleMainLooper();
        a.settle();
        a.item("Französisch");
        assertFalse(a.has("Die Pakete aus dieser APK"));
        assertEquals(Set.of("fr"), store.current().sizes().keySet());
        controller.pause().stop().destroy();
    }

    @Test public void openingRemovesInterruptedImportAndNamesDownloads() throws Exception {
        var app = RuntimeEnvironment.getApplication();
        PackStore store = new PackStore(app.getCacheDir(), Set.of("de","fr"));
        for (String id : new String[]{"de", "fr"}) {
            File zip = new File(app.getCacheDir(), id + ".zip");
            Files.write(zip.toPath(), model(id));
            try (PackStore.Change tx = store.prepare(zip)) { tx.apply(); }
        }
        File orphan = new File(app.getCacheDir(), "hb-library-v1/" + "0".repeat(64));
        Files.write(orphan.toPath(), new byte[9]);
        File samsung = app.getDir("SwiftKey", android.content.Context.MODE_PRIVATE);
        assertTrue(new File(samsung, "de").mkdir());
        assertTrue(new File(samsung, "fr_tf").mkdir());
        Files.write(new File(samsung, "fr_tf/model").toPath(), new byte[1]);
        var controller = Robolectric.buildActivity(Embedded.class).setup();
        Embedded a = controller.get();
        a.settle();
        assertFalse(orphan.exists());
        assertEquals(Set.of("de","fr"), store.current().sizes().keySet());
        a.item("Samsung-Download vorhanden: Französisch.");
        controller.pause().stop().destroy();
    }

    /** A storage provider that reports a size and records deletions. */
    public static class Documents extends android.content.ContentProvider {
        static Long size;
        static int deleted;
        @Override public boolean onCreate() { return true; }
        @Override public android.database.Cursor query(Uri u, String[] p, String s, String[] a, String o) {
            var rows = new android.database.MatrixCursor(new String[]{android.provider.OpenableColumns.SIZE});
            rows.addRow(new Object[]{size});
            return rows;
        }
        @Override public android.os.Bundle call(String method, String arg, android.os.Bundle extras) {
            if ("android:deleteDocument".equals(method)) deleted++;
            return null;
        }
        @Override public String getType(Uri u) { return null; }
        @Override public Uri insert(Uri u, android.content.ContentValues v) { return null; }
        @Override public int delete(Uri u, String s, String[] a) { return 0; }
        @Override public int update(Uri u, android.content.ContentValues v, String s, String[] a) { return 0; }
    }

    @Test public void refusedBackupLeavesNoEmptyFileButKeepsOldOnes() throws Exception {
        Robolectric.setupContentProvider(Documents.class, "tests");
        var controller = Robolectric.buildActivity(Backup.class).setup();
        controller.get().selectOther();
        int request = controller.get().request;
        Backup fresh = controller.recreate().get();
        fresh.settle();
        Documents.deleted = 0;
        for (Long size : new Long[]{5000L, null}) {
            Documents.size = size;
            fresh.complete(request);
            fresh.item("Auswahl geändert");
            assertEquals(0, Documents.deleted);
        }
        Documents.size = 0L;
        fresh.complete(request);
        fresh.item("Auswahl geändert");
        assertEquals(1, Documents.deleted);
        controller.pause().stop().destroy();
    }

    /** The keyboard's context: the manager's marker asset, and the app's private folders. */
    private static android.content.Context keyboard() throws Exception {
        var app = RuntimeEnvironment.getApplication();
        File apk = new File(app.getCacheDir(), "marker.apk");
        try (ZipOutputStream zip = new ZipOutputStream(new FileOutputStream(apk))) {
            zip.putNextEntry(new ZipEntry("assets/" + PackStore.CATALOG));
            zip.write("de\nfr".getBytes("UTF-8"));
        }
        var assets = android.content.res.AssetManager.class.getDeclaredConstructor().newInstance();
        assertNotEquals(0, (int) ReflectionHelpers.callInstanceMethod(assets, "addAssetPath",
                ReflectionHelpers.ClassParameter.from(String.class, apk.getPath())));
        return new android.content.ContextWrapper(app) {
            @Override public android.content.res.AssetManager getAssets() { return assets; }
        };
    }

    /** What a new process starts with. Releases the lease as the end of the process would. */
    private static void restartProcess() throws Exception {
        for (var field : GermanPreload.class.getDeclaredFields()) {
            if (java.lang.reflect.Modifier.isFinal(field.getModifiers())) continue;
            field.setAccessible(true);
            if (field.get(null) instanceof java.nio.channels.FileChannel channel) channel.close();
            field.set(null, null);
        }
    }

    /** As Samsung's scanner: the folder is looked up, then the result reported. */
    private static void register(String root) {
        for (String folder : new File(root).list()) {
            GermanPreload.locale(root, folder, folder);
            GermanPreload.registration(root, true);
        }
    }

    private static File[] trees() {
        return RuntimeEnvironment.getApplication().getNoBackupFilesDir().listFiles(f -> f.getName().startsWith("hb-preload-"));
    }

    @Test public void selectionChangesDoNotPileUpModelTrees() throws Exception {
        var context = keyboard();
        PackStore store = new PackStore(context.getNoBackupFilesDir(), Set.of("de","fr"));
        restartProcess();
        assertEquals("stock", GermanPreload.root(context, "stock"));
        assertEquals(0, context.getNoBackupFilesDir().list().length);
        String[] roots = new String[4];
        for (int i = 0; i < 4; i++) {
            restartProcess();
            if (i == 2) store.remove("de");
            else if (i < 2) {
                File zip = new File(context.getCacheDir(), "in.zip");
                Files.write(zip.toPath(), model(i == 0 ? "de" : "fr"));
                try (PackStore.Change tx = store.prepare(zip)) { tx.apply(); }
            }
            roots[i] = GermanPreload.root(context, "stock");
            assertTrue(new File(roots[i], "config.xml").getParentFile().isDirectory());
            assertEquals(roots[i], GermanPreload.root(context, "stock"));
            register(roots[i]);
            assertTrue(trees().length <= 2);
        }
        assertEquals(roots[2], roots[3]);
        // Samsung took de from no later tree, so the one with it stays.
        assertTrue(new File(roots[1], "de/model.lm").isFile());
        File zip = new File(context.getCacheDir(), "in.zip");
        Files.write(zip.toPath(), model("de"));
        try (PackStore.Change tx = store.prepare(zip)) { tx.apply(); }
        for (int i = 0; i < 2; i++) {
            restartProcess();
            assertEquals(roots[1], GermanPreload.root(context, "stock"));
            register(roots[1]);
        }
        assertEquals(1, trees().length);
        store.remove("de");
        store.remove("fr");
        for (int i = 0; i < 2; i++) {
            restartProcess();
            assertEquals("stock", GermanPreload.root(context, "stock"));
        }
        assertEquals(1, trees().length);
        restartProcess();
    }

    @Test public void changedTreeIsCheckedAgainInTheSameProcess() throws Exception {
        var context = keyboard();
        PackStore store = new PackStore(context.getNoBackupFilesDir(), Set.of("de"));
        File zip = new File(context.getCacheDir(), "in.zip");
        Files.write(zip.toPath(), model("de"));
        try (PackStore.Change tx = store.prepare(zip)) { tx.apply(); }
        restartProcess();
        File root = new File(GermanPreload.root(context, "stock"));
        Files.write(new File(root, "de/model.lm").toPath(), new byte[1]);
        File again = new File(GermanPreload.root(context, "stock"));
        assertNotEquals(root, again);
        assertEquals(5000, new File(again, "de/model.lm").length());
        assertEquals(again, new File(GermanPreload.root(context, "stock")));
        restartProcess();
    }

    @Test public void fontIsLookedUpAgainAfterUnlockAndErrors() throws Exception {
        var context = keyboard();
        var users = Shadows.shadowOf(context.getSystemService(android.os.UserManager.class));
        ReflectionHelpers.setStaticField(GalaxyEmoji.class, "settled", false);
        ReflectionHelpers.setStaticField(GalaxyEmoji.class, "next", 0L);
        var view = new TextView(context);
        users.setUserUnlocked(false);
        GalaxyEmoji.apply(view);
        assertEquals("stock", GermanPreload.root(context, "stock"));
        assertFalse(ReflectionHelpers.getStaticField(GalaxyEmoji.class, "settled"));
        users.setUserUnlocked(true);
        PackStore store = new PackStore(context.getNoBackupFilesDir(), Set.of("de"));
        File zip = new File(context.getCacheDir(), "in.zip");
        Files.write(zip.toPath(), model("de"));
        try (PackStore.Change tx = store.prepare(zip)) { tx.apply(); }
        var marker = new File(context.getNoBackupFilesDir(), "hb-library-v1/current").toPath();
        byte[] good = Files.readAllBytes(marker);
        Files.write(marker, new byte[]{1});
        ShadowLooper.idleMainLooper(6, TimeUnit.SECONDS);
        GalaxyEmoji.apply(view);
        assertFalse(ReflectionHelpers.getStaticField(GalaxyEmoji.class, "settled"));
        Files.write(marker, good);
        GalaxyEmoji.apply(view);
        assertFalse("Retried for every emoji", ReflectionHelpers.getStaticField(GalaxyEmoji.class, "settled"));
        ShadowLooper.idleMainLooper(6, TimeUnit.SECONDS);
        GalaxyEmoji.apply(view);
        assertTrue(ReflectionHelpers.getStaticField(GalaxyEmoji.class, "settled"));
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
