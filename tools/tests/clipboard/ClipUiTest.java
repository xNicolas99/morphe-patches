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
}
