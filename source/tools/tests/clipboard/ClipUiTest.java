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
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ImageButton;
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

    private android.content.res.Resources resources(android.app.Activity host) throws Exception {
        android.content.res.AssetManager assets = android.content.res.AssetManager.class.getDeclaredConstructor().newInstance();
        assertTrue((int) assets.getClass().getMethod("addAssetPath", String.class)
                .invoke(assets, System.getProperty("apk")) > 0);
        return new android.content.res.Resources(assets, host.getResources().getDisplayMetrics(),
                host.getResources().getConfiguration());
    }

    public static class WindowIme extends Ime {
        android.app.Dialog window;
        android.content.res.Resources apk;
        @Override public android.app.Dialog getWindow() { return window; }
        @Override public android.content.res.Resources getResources() {
            return apk == null ? super.getResources() : apk;
        }
        @Override public String getPackageName() {
            return apk == null ? super.getPackageName() : apk.getResourcePackageName(0x7f0a023a);
        }
    }

    @Test public void liveClipboardReplacesPreviewWithoutExtraRow() throws Exception {
        android.app.Activity host = Robolectric.buildActivity(android.app.Activity.class).setup().get();
        WindowIme ime = Robolectric.buildService(WindowIme.class).get();
        ime.window = new android.app.Dialog(host, android.R.style.Theme_Material_Light_NoActionBar_Fullscreen);
        ime.apk = resources(host);
        ime.editor.inputType = InputType.TYPE_CLASS_TEXT;
        ime.editor.contentMimeTypes = new String[]{"image/png"};
        ime.connection = new BaseInputConnection(new View(host), false);
        FrameLayout root = new FrameLayout(host);
        FrameLayout header = new FrameLayout(host);
        header.setId(ime.apk.getIdentifier("layout_header", "id", ime.getPackageName()));
        LinearLayout tools = new LinearLayout(host);
        tools.setId(ime.apk.getIdentifier("layout_toolbar", "id", ime.getPackageName()));
        tools.addView(new View(host), 48, 48);
        header.addView(tools, -1, -1);
        root.addView(header, -1, 48);
        ime.window.setContentView(root);
        ime.window.show();
        ClipboardManager clipboard = ime.getApplicationContext().getSystemService(ClipboardManager.class);
        Shots source = Robolectric.setupContentProvider(Shots.class, "synthetic.images");
        ClipStore store = new ClipStore(ime);
        source.png = new File(sample(store).getPath());
        Uri image = android.provider.DocumentsContract.buildDocumentUri("synthetic.images",
                "primary:DCIM/Screenshots/new.png");
        try {
            clipboard.setPrimaryClip(ClipData.newPlainText("test", "text"));
            ClipboardImages.watch(ime, ClipboardImages::update);
            ClipboardImages.update(ime);
            shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(120));
            assertEquals(1, header.getChildCount());
            clipboard.setPrimaryClip(new ClipData("image", new String[]{"image/png"}, new ClipData.Item(image)));
            shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(120));
            assertEquals(2, header.getChildCount());
            assertTrue(header.getChildAt(1) instanceof ImageButton);
            assertTrue(header.getChildAt(1).isEnabled());
            assertEquals(48, header.getHeight());
            assertEquals(48, ((FrameLayout.LayoutParams) tools.getLayoutParams()).getMarginEnd());
            clipboard.setPrimaryClip(ClipData.newPlainText("test", "new text"));
            shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(120));
            assertEquals(1, root.getChildCount());
            assertEquals(1, header.getChildCount());
            assertEquals(0, ((FrameLayout.LayoutParams) tools.getLayoutParams()).getMarginEnd());
            assertTrue(store.list().isEmpty());
        } finally {
            ClipboardImages.stop(ime);
            ime.window.dismiss();
            host.finish();
        }
    }

    @Test public void screenshotGrantStartsAtXiaomiFolder() {
        android.content.Intent intent = ClipPicker.folderIntent("Redmi", "Xiaomi");
        assertEquals(android.content.Intent.ACTION_OPEN_DOCUMENT_TREE, intent.getAction());
        Uri hint = intent.getParcelableExtra(android.provider.DocumentsContract.EXTRA_INITIAL_URI);
        assertEquals("primary:DCIM/Screenshots", android.provider.DocumentsContract.getDocumentId(hint));
        assertEquals(0, intent.getFlags() & android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
        assertFalse(ClipPicker.allowed(hint));
    }

    @Test public void nativeClipboardAndHeaderShareOnePreview() throws Exception {
        Ime ime = Robolectric.buildService(Ime.class).get();
        ime.editor.inputType = InputType.TYPE_CLASS_TEXT;
        ime.editor.contentMimeTypes = new String[]{"image/*"};
        java.util.List<Uri> commits = new java.util.ArrayList<>();
        ime.connection = new BaseInputConnection(new View(ime), false) {
            @Override public boolean commitContent(android.view.inputmethod.InputContentInfo content, int flags, android.os.Bundle opts) {
                commits.add(content.getContentUri());
                return true;
            }
        };
        android.app.Activity host = Robolectric.buildActivity(android.app.Activity.class).setup().get();
        android.content.res.Resources apk = resources(host);
        String pkg = apk.getResourcePackageName(0x7f0a023a);
        java.util.function.ToIntFunction<String> id = name -> {
            int value = apk.getIdentifier(name, "id", pkg);
            assertTrue(name, value > 0);
            return value;
        };
        FrameLayout root = new FrameLayout(host);
        FrameLayout header = new FrameLayout(host);
        header.setId(id.applyAsInt("layout_header"));
        root.addView(header, -1, 48);
        LinearLayout tools = new LinearLayout(host);
        tools.setId(id.applyAsInt("layout_toolbar"));
        View nativeButton = new View(host);
        tools.addView(nativeButton, 45, 45);
        FrameLayout.LayoutParams original = new FrameLayout.LayoutParams(-1, -1);
        original.setMarginEnd(4);
        header.addView(tools, original);
        LinearLayout candidates = new LinearLayout(host);
        candidates.setId(id.applyAsInt("layout_candidate"));
        candidates.addView(new View(host), 180, 48);
        candidates.setVisibility(View.GONE);
        header.addView(candidates, -1, -1);
        FrameLayout board = new FrameLayout(host);
        board.setId(id.applyAsInt("clipboardPanel"));
        board.setVisibility(View.GONE);
        root.addView(board, -1, 240);
        FrameLayout scroll = new FrameLayout(host);
        scroll.setId(id.applyAsInt("clipboard_nested_scroll"));
        board.addView(scroll);
        LinearLayout content = new LinearLayout(host);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setId(id.applyAsInt("contentPanel"));
        View textList = new View(host);
        content.addView(textList, -1, 90);
        scroll.addView(content);
        LinearLayout empty = new LinearLayout(host);
        empty.setId(id.applyAsInt("noItemLayout"));
        empty.setOrientation(LinearLayout.VERTICAL);
        View message = new View(host);
        message.setId(id.applyAsInt("noItemTextView"));
        empty.addView(message);
        empty.setVisibility(View.GONE);
        board.addView(empty);
        host.setContentView(root);
        shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(100));
        ClipShelf shelf = new ClipShelf(ime, () -> {});
        ClipInline binding = new ClipInline(shelf, root, id);
        try {
            Runnable render = () -> {
                binding.onGlobalLayout();
                shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(60));
            };
            binding.show(null, null, 0, null);
            render.run();
            assertEquals(2, root.getChildCount());
            assertEquals(2, header.getChildCount());
            assertEquals(4, original.getMarginEnd());
            board.setVisibility(View.VISIBLE);
            render.run();
            assertSame(textList, content.getChildAt(1));
            View allow = find(content, ClipShelf.text("Screenshots zulassen", "Allow screenshots"));
            assertNotNull(allow);
            assertEquals(0L, shelf.store.shotSince());
            scroll.setVisibility(View.GONE);
            empty.setVisibility(View.VISIBLE);
            render.run();
            assertEquals(1, content.getChildCount());
            assertSame(message, empty.getChildAt(1));
            assertEquals(2, empty.getChildCount());
            board.setVisibility(View.GONE);
            render.run();
            assertEquals(1, empty.getChildCount());
            Shots source = Robolectric.setupContentProvider(Shots.class, "synthetic.images");
            source.png = new File(sample(shelf.store).getPath());
            Uri image = android.provider.DocumentsContract.buildDocumentUri("synthetic.images",
                    "primary:DCIM/Screenshots/new.png");
            ImageButton copied = new ImageButton(ime);
            binding.show(copied, image, System.currentTimeMillis(), null);
            render.run();
            assertSame(header, copied.getParent());
            for (int i = 0; i < 100 && copied.getDrawable() == null; i++) {
                Thread.sleep(10);
                shadowOf(Looper.getMainLooper()).idle();
            }
            assertTrue(copied.getDrawable() instanceof android.graphics.drawable.BitmapDrawable);
            assertTrue(shelf.store.list().isEmpty());
            long now = System.currentTimeMillis();
            shelf.store.prefs.edit().putString("tree", "test").putLong("shotSince", now - 15000).apply();
            assertTrue(shelf.store.saveShot(sample(shelf.store), "image/png", now - 1000, () -> true));
            File shot = shelf.store.latest();
            org.robolectric.util.ReflectionHelpers.setField(shelf, "recent", shot);
            binding.show(copied, image, now - 5000, shot);
            render.run();
            assertNull(copied.getParent());
            assertEquals(48, header.getHeight());
            assertEquals(3, header.getChildCount());
            assertSame(nativeButton, tools.getChildAt(0));
            assertEquals(52, original.getMarginEnd());
            ImageButton preview = (ImageButton) header.getChildAt(2);
            for (int i = 0; i < 100 && !(preview.getDrawable() instanceof android.graphics.drawable.BitmapDrawable); i++) {
                Thread.sleep(10);
                shadowOf(Looper.getMainLooper()).idle();
            }
            assertTrue(preview.getDrawable() instanceof android.graphics.drawable.BitmapDrawable);
            assertEquals(32, ((android.graphics.drawable.BitmapDrawable)preview.getDrawable()).getBitmap().getWidth());
            tools.setVisibility(View.GONE);
            candidates.setVisibility(View.VISIBLE);
            render.run();
            assertSame(header, preview.getParent());
            assertEquals(4, original.getMarginEnd());
            assertEquals(1, candidates.getChildCount());
            assertEquals(48, header.getHeight());
            board.setVisibility(View.VISIBLE);
            scroll.setVisibility(View.VISIBLE);
            empty.setVisibility(View.GONE);
            render.run();
            assertEquals(2, header.getChildCount());
            assertSame(textList, content.getChildAt(1));
            assertNull(find(content, ClipShelf.text("Screenshots zulassen", "Allow screenshots")));
            assertTrue(preview.isShown());
            assertTrue(copied.isShown());
            assertTrue(commits.isEmpty());
            assertTrue(preview.performClick());
            assertEquals(java.util.Collections.singletonList(shelf.store.uri(shot)), commits);
            assertTrue(shelf.store.list().isEmpty());
            binding.close();
            assertSame(textList, content.getChildAt(0));
            assertEquals(1, content.getChildCount());
            assertNull(preview.getParent());
        } finally {
            binding.close();
            shelf.close();
            host.finish();
        }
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
        store.prefs.edit().putLong("lastShot", now - ClipScreens.RECENT).apply();
        assertNull(store.latest());
        assertEquals(1, store.list().size());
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
