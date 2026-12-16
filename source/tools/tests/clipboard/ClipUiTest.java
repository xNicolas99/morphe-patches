package org.ungoogled.samsungkeyboard;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.inputmethodservice.InputMethodService;
import android.net.Uri;
import android.os.Looper;
import android.os.ParcelFileDescriptor;
import android.text.InputType;
import android.view.View;
import android.view.inputmethod.BaseInputConnection;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputConnection;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.RobolectricTestRunner;

import java.io.File;
import java.io.FileNotFoundException;
import java.io.FileOutputStream;
import java.io.IOException;

import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;

@org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
@RunWith(RobolectricTestRunner.class)
@Config(sdk = {33, 35}, manifest = Config.NONE)
public final class ClipUiTest {
    public static class Ime extends InputMethodService {
        final EditorInfo editor = new EditorInfo();
        InputConnection connection;
        @Override public boolean isInputViewShown() { return true; }
        @Override public EditorInfo getCurrentInputEditorInfo() { return editor; }
        @Override public InputConnection getCurrentInputConnection() { return connection; }
        @Override public int checkUriPermission(Uri u, int pid, int uid, int flags) {
            return PackageManager.PERMISSION_GRANTED;
        }
    }

    private Uri sample(ClipStore store) throws IOException {
        File png = new File(store.app.getCacheDir(), "synthetic.png");
        try (FileOutputStream stream = new FileOutputStream(png)) {
            assertTrue(Bitmap.createBitmap(32, 32, Bitmap.Config.ARGB_8888).compress(Bitmap.CompressFormat.PNG, 100, stream));
        }
        return Uri.fromFile(png);
    }

    @Test public void privateHistory() throws Exception {
        ClipStore store = new ClipStore(RuntimeEnvironment.getApplication());
        long now = System.currentTimeMillis();
        Uri source = sample(store);
        assertFalse(store.save(source, "image/png", now, () -> true));
        store.prefs.edit().putLong("since", now - 10000000).putInt("count", 5).apply();
        assertFalse(store.save(source, "image/png", now, () -> false));
        assertTrue(store.save(source, "image/png", now - 8000000, () -> true));
        File first = store.list().get(0);
        Uri uri = store.uri(first);
        assertEquals(first, store.find(uri));
        assertNull(store.find(uri.buildUpon().appendPath(first.getName()).build()));
        assertNull(store.find(uri.buildUpon().authority("other").build()));
        assertNotNull(ClipStore.thumbnail(first, "image/png"));
        store.pin(first);
        for (int i = 7; i > 0; i--) {
            long time = now - i * 1000000;
            assertTrue(store.save(source, "image/png", time, () -> true));
            assertFalse(store.save(source, "image/png", time, () -> true));
        }
        assertEquals(5, store.list().size());
        store.prefs.edit().putInt("hours", 1).apply();
        assertEquals(4, store.list().size());
        assertTrue(store.pinned(first));
        ClipProvider provider = Robolectric.setupContentProvider(ClipProvider.class, uri.getAuthority());
        assertEquals("image/png", provider.getType(uri));
        try (ParcelFileDescriptor fd = provider.openFile(uri, "r")) {
            assertEquals(first.length(), fd.getStatSize());
        }
        assertThrows(FileNotFoundException.class, () -> provider.openFile(uri, "w"));
        store.pin(first);
        assertNull(store.find(uri));
        assertFalse(store.list().contains(first));
        assertFalse(first.exists());
        File deleted = store.list().get(0);
        store.remove(deleted);
        assertNull(store.find(store.uri(deleted)));
        store.prefs.edit().putLong("since", 0).apply();
        assertTrue(store.list().isEmpty());
    }

    @Test public void realAndroidRawUriWithoutSuggestions() throws Exception {
        Ime ime = Robolectric.buildService(Ime.class).get();
        ime.connection = new BaseInputConnection(new View(ime), false);
        ime.editor.inputType = InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS;
        ime.editor.contentMimeTypes = new String[]{"image/*"};
        ClipStore store = new ClipStore(ime);
        long now = System.currentTimeMillis();
        store.prefs.edit().putLong("since", now - 5000).apply();
        assertTrue(store.save(sample(store), "image/png", now, () -> true));
        Uri uri = store.uri(store.list().get(0));
        Robolectric.setupContentProvider(ClipProvider.class, uri.getAuthority());
        ime.getApplicationContext().getSystemService(ClipboardManager.class).setPrimaryClip(ClipData.newRawUri("test", uri));
        ClipboardImages.watch(ime, s -> {});
        try {
            assertNull(ClipboardImages.create(ime));
            assertNotNull(ClipboardImages.tool(ime));
            for (int i = 0; i < 100 && ClipboardImages.create(ime) == null; i++) {
                Thread.sleep(10);
                shadowOf(Looper.getMainLooper()).idle();
            }
            assertNotNull(ClipboardImages.create(ime));
            ime.editor.inputType = InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD;
            assertNull(ClipboardImages.create(ime));
            assertNull(ClipboardImages.tool(ime));
        } finally {
            ClipboardImages.stop(ime);
        }
    }

    @Test public void screenshotConsentAndExpiry() throws Exception {
        Uri folder = android.provider.DocumentsContract.buildTreeDocumentUri(
                "com.android.externalstorage.documents", "primary:DCIM/Screenshots");
        assertTrue(ClipPicker.allowed(folder));
        assertFalse(ClipPicker.allowed(android.provider.DocumentsContract.buildTreeDocumentUri(
                folder.getAuthority(), "primary:DCIM")));
        assertFalse(ClipPicker.allowed(folder.buildUpon().authority("cloud.example").build()));
        assertFalse(ClipPicker.allowed(folder.buildUpon().appendPath("subfolder").build()));

        ClipStore store = new ClipStore(RuntimeEnvironment.getApplication());
        Uri source = sample(store);
        long now = System.currentTimeMillis();
        assertFalse(store.saveShot(source, "image/png", now, () -> true));
        store.prefs.edit().putString("tree", folder.toString()).putLong("shotSince", now - 10000).apply();
        assertFalse(store.saveShot(source, "image/png", now - 20000, () -> true));
        assertTrue(store.saveShot(source, "image/png", now - 4000, () -> true));
        File preview = store.latest();
        assertTrue(preview.isFile());
        assertTrue(store.list().isEmpty());
        assertEquals(preview, store.find(store.uri(preview)));
        store.prefs.edit().putLong("lastShot", now - ClipScreens.RECENT).apply();
        assertNull(store.latest());
        assertNull(store.find(store.uri(preview)));
        store.prefs.edit().putLong("since", now - 2000).apply();
        assertTrue(store.saveShot(source, "image/png", now - 1000, () -> true));
        assertFalse(preview.exists());
        assertEquals(store.latest(), store.list().get(0));
        assertFalse(store.saveShot(source, "image/png", now - 1000, () -> true));
        store.prefs.edit().remove("shotSince").apply();
        assertNull(store.latest());
        assertEquals(1, store.list().size());
    }

    private View find(View view, String prefix) {
        if (view instanceof android.widget.TextView
                && ((android.widget.TextView) view).getText().toString().startsWith(prefix)) return view;
        if (view instanceof android.view.ViewGroup) {
            android.view.ViewGroup group = (android.view.ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                View found = find(group.getChildAt(i), prefix);
                if (found != null) return found;
            }
        }
        return null;
    }

    @Test public void inKeyboardSettings() {
        Ime ime = Robolectric.buildService(Ime.class).get();
        ime.connection = new BaseInputConnection(new View(ime), false);
        ime.editor.inputType = InputType.TYPE_CLASS_TEXT;
        ClipStore store = new ClipStore(ime);
        assertEquals(0, store.since());
        assertEquals(0, store.shotSince());
        android.app.Activity host = Robolectric.buildActivity(android.app.Activity.class).setup().get();
        ClipboardImages.watch(ime, s -> {});
        try {
            // A plain editor without image support still exposes settings, never a paste action.
            assertNull(ClipboardImages.create(ime));
            View tool = ClipboardImages.tool(ime);
            host.setContentView(tool);
            assertTrue(tool.performClick());
            android.app.Dialog dialog = org.robolectric.shadows.ShadowDialog.getLatestDialog();
            assertNotNull(dialog);
            assertTrue(dialog.isShowing());
            View panel = dialog.getWindow().getDecorView();
            find(panel, ClipShelf.text("Einstellungen", "Settings")).performClick();
            assertNotNull(find(panel, "HB-CL-106"));
            String history = ClipShelf.text("Bildverlauf", "Image history");
            find(panel, history).performClick();
            assertTrue(store.since() > 0);
            find(panel, "20").performClick();
            find(panel, "1 h").performClick();
            assertEquals(20, store.limit());
            assertEquals(1, store.hours());
            find(panel, history).performClick();
            assertTrue(store.since() > 0);
            find(panel, history).performClick();
            assertEquals(0, store.since());
            assertEquals(0, store.shotSince());
            ClipboardImages.stop(ime);
            assertFalse(dialog.isShowing());
        } finally {
            ClipboardImages.stop(ime);
            host.finish();
        }
    }

    public static class Shots extends android.content.ContentProvider {
        File png;
        @Override public boolean onCreate() { return true; }
        @Override public String getType(Uri uri) { return "image/png"; }
        @Override public android.database.Cursor query(Uri uri, String[] columns, String selection, String[] args, String sort) {
            android.database.MatrixCursor result = new android.database.MatrixCursor(columns);
            String directory = "primary:DCIM/Screenshots/";
            long now = System.currentTimeMillis();
            result.addRow(new Object[]{directory + "old.png", "image/png", now - 900000, 20});
            result.addRow(new Object[]{directory + "new.png", "image/png", now - 3000, 20});
            result.addRow(new Object[]{directory + "older.png", "image/png", now - 5000, 20});
            result.addRow(new Object[]{directory + "incomplete.png", "image/png", now - 1000, 0});
            result.addRow(new Object[]{directory + "nested/other.png", "image/png", now - 1000, 20});
            result.addRow(new Object[]{"primary:DCIM/other.png", "image/png", now - 1000, 20});
            result.addRow(new Object[]{directory + "note.txt", "text/plain", now - 1000, 20});
            return result;
        }
        @Override public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
            assertEquals("primary:DCIM/Screenshots/new.png", android.provider.DocumentsContract.getDocumentId(uri));
            return ParcelFileDescriptor.open(png, ParcelFileDescriptor.MODE_READ_ONLY);
        }
        @Override public Uri insert(Uri uri, android.content.ContentValues values) { throw new AssertionError(); }
        @Override public int delete(Uri uri, String s, String[] a) { throw new AssertionError(); }
        @Override public int update(Uri uri, android.content.ContentValues values, String s, String[] a) { throw new AssertionError(); }
    }

    @Test public void visibleSessionScansAndRequiresTap() throws Exception {
        Ime ime = Robolectric.buildService(Ime.class).get();
        java.util.List<Uri> commits = new java.util.ArrayList<>();
        ime.connection = new BaseInputConnection(new View(ime), false) {
            @Override public boolean commitContent(android.view.inputmethod.InputContentInfo content, int flags, android.os.Bundle opts) {
                assertEquals(InputConnection.INPUT_CONTENT_GRANT_READ_URI_PERMISSION, flags);
                commits.add(content.getContentUri());
                return true;
            }
        };
        ime.editor.inputType = InputType.TYPE_CLASS_TEXT;
        ime.editor.contentMimeTypes = new String[]{"image/png"};
        Uri folder = android.provider.DocumentsContract.buildTreeDocumentUri(
                "com.android.externalstorage.documents", "primary:DCIM/Screenshots");
        ClipStore store = new ClipStore(ime);
        Shots source = Robolectric.setupContentProvider(Shots.class, folder.getAuthority());
        source.png = new File(sample(store).getPath());
        store.prefs.edit().putString("tree", folder.toString())
                .putLong("shotSince", System.currentTimeMillis() - 15000).apply();
        android.app.Activity host = Robolectric.buildActivity(android.app.Activity.class).setup().get();
        ClipboardImages.watch(ime, s -> {});
        try {
            assertNull(ClipboardImages.create(ime));
            shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(350));
            for (int i = 0; i < 150 && ClipboardImages.create(ime) == null; i++) {
                Thread.sleep(10);
                shadowOf(Looper.getMainLooper()).idle();
            }
            View quick = ClipboardImages.create(ime);
            assertNotNull(quick);
            host.setContentView(quick);
            assertTrue(commits.isEmpty());
            assertTrue(quick.performClick());
            assertEquals(java.util.Collections.singletonList(store.uri(store.latest())), commits);
            ClipPicker.disable(store);
            assertNull(ClipboardImages.create(ime));
            quick.performClick();
            assertEquals(1, commits.size());
        } finally {
            ClipboardImages.stop(ime);
            host.finish();
        }
    }

    @Test public void copiedImageSurvivesClipboardChange() throws Exception {
        Ime ime = Robolectric.buildService(Ime.class).get();
        ime.connection = new BaseInputConnection(new View(ime), false);
        ime.editor.inputType = InputType.TYPE_CLASS_TEXT;
        // The current field is text-only. History is still useful for the next field.
        ClipStore store = new ClipStore(ime);
        Shots source = Robolectric.setupContentProvider(Shots.class, "synthetic.images");
        source.png = new File(sample(store).getPath());
        Uri image = android.provider.DocumentsContract.buildDocumentUri("synthetic.images",
                "primary:DCIM/Screenshots/new.png");
        store.prefs.edit().putLong("since", System.currentTimeMillis() - 15000).apply();
        ClipboardManager clipboard = ime.getApplicationContext().getSystemService(ClipboardManager.class);
        clipboard.setPrimaryClip(ClipData.newRawUri("test", image));
        // ShadowClipboardManager uses uptimeMillis. ClipboardService on API 33 and 35 stamps
        // new clips with System.currentTimeMillis, the clock used for consent and expiry.
        org.robolectric.util.ReflectionHelpers.callInstanceMethod(clipboard.getPrimaryClipDescription(), "setTimestamp",
                org.robolectric.util.ReflectionHelpers.ClassParameter.from(long.class, System.currentTimeMillis()));
        assertTrue(clipboard.getPrimaryClipDescription().getTimestamp() >= store.since());
        ClipboardImages.watch(ime, s -> {});
        try {
            assertNull(ClipboardImages.create(ime));
            for (int i = 0; i < 150 && store.prefs.getLong("last", 0) == 0; i++) {
                Thread.sleep(10);
                shadowOf(Looper.getMainLooper()).idle();
            }
            clipboard.setPrimaryClip(ClipData.newPlainText("test", "example"));
            assertNull(ClipboardImages.create(ime));
            assertEquals(1, store.list().size());
            File kept = store.list().get(0);
            assertNotNull(ClipStore.thumbnail(kept, "image/png"));
            assertEquals(kept, store.find(store.uri(kept)));
        } finally {
            ClipboardImages.stop(ime);
        }
    }
}
