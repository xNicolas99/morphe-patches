package org.ungoogled.samsungkeyboard;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.inputmethodservice.InputMethodService;
import android.net.Uri;
import android.os.Looper;
import android.os.ParcelFileDescriptor;
import android.text.InputType;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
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
        EditorInfo editor = new EditorInfo();
        InputConnection connection;
        boolean shown = true;
        @Override public boolean isInputViewShown() { return shown; }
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

    // Mirror Honeyboard's bee_item.xml, including the localized label on the parent tool.
    private FrameLayout clipboardSlot(LinearLayout tools, android.content.res.Resources apk) {
        String pkg = apk.getResourcePackageName(0x7f0a023a);
        tools.setGravity(android.view.Gravity.CENTER);
        LinearLayout tool = new LinearLayout(tools.getContext());
        tool.setId(apk.getIdentifier("bee_item_layout", "id", pkg));
        tool.setContentDescription(apk.getString(apk.getIdentifier("clipboard", "string", pkg)));
        tool.setClickable(true);
        FrameLayout slot = new FrameLayout(tools.getContext());
        slot.setId(apk.getIdentifier("bee_image_view_frame", "id", pkg));
        ImageView glyph = new ImageView(tools.getContext());
        glyph.setId(apk.getIdentifier("bee_item_icon", "id", pkg));
        slot.addView(glyph, 42, 42);
        tool.addView(slot, -2, -2);
        tools.addView(tool, -2, -2);
        return slot;
    }

    private ImageView preview(FrameLayout slot) throws Exception {
        waitFor(() -> slot.getChildCount() == 2);
        idle(32);
        View tile = slot.getChildAt(1);
        assertEquals(ImageView.class, tile.getClass());
        assertFalse(tile.isClickable());
        assertFalse(tile.isLongClickable());
        assertFalse(tile.hasOnClickListeners());
        assertFalse(tile.hasOnLongClickListeners());
        assertEquals(View.IMPORTANT_FOR_ACCESSIBILITY_NO, tile.getImportantForAccessibility());
        assertTrue(tile.isShown());
        assertEquals(slot.getWidth(), tile.getWidth());
        assertEquals(slot.getHeight(), tile.getHeight());
        ImageView image = (ImageView) tile;
        assertTrue(image.getDrawable() instanceof BitmapDrawable);
        return image;
    }

    // Dispatch through bee_item_layout so the frame and the image both get first chance at DOWN.
    private void tapClipboard(FrameLayout slot) {
        View button = (View) slot.getParent();
        int[] downs = {0};
        slot.setOnTouchListener((v, event) -> {
            if (event.getActionMasked() == MotionEvent.ACTION_DOWN) downs[0]++;
            return false;
        });
        long start = android.os.SystemClock.uptimeMillis();
        for (int action : new int[]{MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP}) {
            MotionEvent event = MotionEvent.obtain(start, android.os.SystemClock.uptimeMillis(), action,
                    slot.getLeft() + slot.getWidth() / 2f, slot.getTop() + slot.getHeight() / 2f, 0);
            try {
                assertTrue(button.dispatchTouchEvent(event));
            } finally {
                event.recycle();
            }
            idle(16);
        }
        slot.setOnTouchListener(null);
        assertEquals(1, downs[0]);
    }

    private void assertStablePreview(FrameLayout slot, Runnable refresh) throws Exception {
        ImageView tile = preview(slot);
        Drawable drawable = tile.getDrawable();
        View glyph = slot.getChildAt(0);
        int[] mutations = {0};
        slot.setOnHierarchyChangeListener(new ViewGroup.OnHierarchyChangeListener() {
            @Override public void onChildViewAdded(View parent, View child) { mutations[0]++; }
            @Override public void onChildViewRemoved(View parent, View child) { mutations[0]++; }
        });
        try {
            for (int i = 0; i < 5; i++) {
                refresh.run();
                idle(32);
                assertSame(tile, slot.getChildAt(1));
                assertSame(drawable, tile.getDrawable());
                assertEquals(View.INVISIBLE, glyph.getVisibility());
            }
            // Honeyboard refreshes its glyph in place, even when the clipboard is unchanged.
            glyph.setVisibility(View.VISIBLE);
            slot.requestLayout();
            idle(64);
            assertEquals(View.INVISIBLE, glyph.getVisibility());
            assertSame(tile, slot.getChildAt(1));
            assertSame(drawable, tile.getDrawable());
            assertEquals(0, mutations[0]);
        } finally {
            slot.setOnHierarchyChangeListener(null);
        }
    }

    @Test public void liveClipboardReplacesPreviewWithoutExtraRow() throws Exception {
        android.app.Activity host = Robolectric.buildActivity(android.app.Activity.class).setup().get();
        WindowIme ime = Robolectric.buildService(WindowIme.class).get();
        ime.window = new android.app.Dialog(host, android.R.style.Theme_Material_Light_NoActionBar_Fullscreen);
        ime.apk = resources(host);
        ime.editor.inputType = InputType.TYPE_CLASS_TEXT;
        ime.editor.contentMimeTypes = new String[]{"image/png"};
        ime.connection = new BaseInputConnection(new View(host), false) {
            @Override public boolean commitContent(android.view.inputmethod.InputContentInfo content, int flags, android.os.Bundle opts) {
                throw new AssertionError("Tapping a copy must only open Samsung history");
            }
        };
        FrameLayout root = new FrameLayout(host);
        FrameLayout header = new FrameLayout(host);
        header.setId(ime.apk.getIdentifier("layout_header", "id", ime.getPackageName()));
        LinearLayout tools = new LinearLayout(host);
        tools.setId(ime.apk.getIdentifier("layout_toolbar", "id", ime.getPackageName()));
        FrameLayout slot = clipboardSlot(tools, ime.apk);
        View glyph = slot.getChildAt(0);
        int[] opens = {0};
        tools.getChildAt(0).setOnClickListener(v -> opens[0]++);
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
            tapClipboard(slot);
            assertEquals(1, opens[0]);
            clipboard.setPrimaryClip(new ClipData("image", new String[]{"image/png"}, new ClipData.Item(image)));
            shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(120));
            assertStablePreview(slot, () -> ClipboardImages.update(ime));
            tapClipboard(slot);
            assertEquals(2, opens[0]);
            assertEquals(1, header.getChildCount());
            assertTrue(slot.getChildAt(1).isEnabled());
            assertEquals(42, slot.getWidth());
            assertEquals(View.INVISIBLE, glyph.getVisibility());
            assertEquals(48, header.getHeight());
            assertEquals(0, ((FrameLayout.LayoutParams) tools.getLayoutParams()).getMarginEnd());
            clipboard.setPrimaryClip(ClipData.newPlainText("test", "new text"));
            shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(120));
            assertEquals(1, slot.getChildCount());
            assertTrue(glyph.isShown());
            tapClipboard(slot);
            assertEquals(3, opens[0]);
            // A hidden clipboard change must invalidate the old preview before the next layout.
            clipboard.setPrimaryClip(new ClipData("image", new String[]{"image/png"}, new ClipData.Item(image)));
            preview(slot);
            ime.shown = false;
            root.requestLayout();
            idle(32);
            assertEquals(1, slot.getChildCount());
            clipboard.setPrimaryClip(ClipData.newPlainText("test", "changed while hidden"));
            idle(16);
            ime.shown = true;
            root.requestLayout();
            idle(48);
            assertEquals(1, slot.getChildCount());
            assertTrue(glyph.isShown());
            idle(150);
            assertEquals(1, slot.getChildCount());
            tapClipboard(slot);
            assertEquals(4, opens[0]);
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

    private final class PasteToolbar implements AutoCloseable {
        final android.app.Activity host = Robolectric.buildActivity(android.app.Activity.class).setup().get();
        final WindowIme ime = Robolectric.buildService(WindowIme.class).get();
        final ClipboardManager clipboard = ime.getApplicationContext().getSystemService(ClipboardManager.class);
        final FrameLayout root = new FrameLayout(host), header = new FrameLayout(host), slot;
        final LinearLayout tools = new LinearLayout(host);
        final java.util.List<String> commits = new java.util.ArrayList<>();
        final String paste = host.getString(android.R.string.paste);
        int opens;

        PasteToolbar(int type) throws Exception {
            ime.window = new android.app.Dialog(host, android.R.style.Theme_Material_Light_NoActionBar_Fullscreen);
            ime.apk = resources(host);
            ime.editor.inputType = type;
            ime.editor.packageName = "synthetic.login";
            ime.editor.fieldId = 12;
            ime.connection = new BaseInputConnection(root, false) {
                @Override public boolean commitText(CharSequence text, int cursor) {
                    assertEquals(String.class, text.getClass());
                    commits.add(text.toString());
                    return true;
                }
            };
            header.setId(id("layout_header"));
            tools.setId(id("layout_toolbar"));
            slot = clipboardSlot(tools, ime.apk);
            tools.getChildAt(0).setOnClickListener(v -> opens++);
            header.addView(tools, -1, -1);
            root.addView(header, -1, 48);
            ime.window.setContentView(root);
            ime.window.show();
            idle(100);
        }

        int id(String name) { return ime.apk.getIdentifier(name, "id", ime.getPackageName()); }

        void copy(ClipData clip, long age) {
            android.os.PersistableBundle extras = new android.os.PersistableBundle();
            extras.putBoolean(android.content.ClipDescription.EXTRA_IS_SENSITIVE, true);
            clip.getDescription().setExtras(extras);
            clipboard.setPrimaryClip(clip);
            // Robolectric stamps clips with uptime. Android uses wall time.
            org.robolectric.util.ReflectionHelpers.callInstanceMethod(clip.getDescription(), "setTimestamp",
                    org.robolectric.util.ReflectionHelpers.ClassParameter.from(long.class, System.currentTimeMillis() - age));
        }

        View start(String secret, long age) {
            copy(ClipData.newPlainText("", secret), age);
            LocalSuggestions.start(ime);
            idle(150);
            View action = find(header, paste);
            assertTrue("Expected a separate Paste action", action instanceof android.widget.Button && action.isShown());
            assertEquals(paste, ((android.widget.Button) action).getText().toString());
            assertFalse(String.valueOf(action.getContentDescription()).contains(secret));
            assertNull(find(root, secret));
            return action;
        }

        @Override public void close() {
            LocalSuggestions.clear(ime);
            ime.window.dismiss();
            host.finish();
        }
    }

    @Test public void privatePasteUsesOnlyItsOwnActionInPasswordEditor() throws Exception {
        try (PasteToolbar ui = new PasteToolbar(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD)) {
            View action = ui.start("synthetic #p4ss!", 0);
            assertNull(activeShelf());
            assertEquals(1, ui.root.getChildCount());
            assertEquals(48, ui.header.getHeight());
            android.graphics.Rect button = new android.graphics.Rect(), history = new android.graphics.Rect();
            assertTrue(action.getGlobalVisibleRect(button));
            assertTrue(ui.slot.getGlobalVisibleRect(history));
            assertFalse(android.graphics.Rect.intersects(button, history));
            tapClipboard(ui.slot);
            assertEquals(1, ui.opens);
            assertTrue(ui.commits.isEmpty());
            action.performClick();
            idle(100);
            assertNull(find(ui.root, ui.paste));
            assertEquals(1, ui.header.getChildCount());
            assertEquals(0, ((FrameLayout.LayoutParams) ui.tools.getLayoutParams()).getMarginStart());
            assertEquals(0, ui.tools.getPaddingStart());
            action.performClick();
            assertEquals(java.util.List.of("synthetic #p4ss!"), ui.commits);
            assertTrue(ui.clipboard.hasPrimaryClip());
        }
    }

    @Test public void privatePasteMovesToClipboardTitleWithoutDuplicatingOrShowingCode() throws Exception {
        try (PasteToolbar ui = new PasteToolbar(InputType.TYPE_CLASS_NUMBER)) {
            ui.ime.editor.imeOptions = EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING;
            ui.start("012345", 0);
            assertNull(activeShelf());
            FrameLayout panel = new FrameLayout(ui.host), title = new FrameLayout(ui.host);
            panel.setId(ui.id("clipboardPanel"));
            LinearLayout main = new LinearLayout(ui.host);
            main.setId(ui.id("header_main_view"));
            android.widget.TextView label = new android.widget.TextView(ui.host);
            label.setId(ui.id("label"));
            label.setText("Clipboard");
            title.addView(label, 96, 48);
            main.addView(title, -1, 48);
            panel.addView(main, -1, 48);
            ui.root.addView(panel, -1, -1);
            idle(150);
            assertNull(find(ui.header, ui.paste));
            assertEquals(2, title.getChildCount());
            assertNull(find(ui.root, "012345"));
            View action = find(title, ui.paste);
            assertNotNull(action);
            assertTrue(ui.commits.isEmpty());
            action.performClick();
            idle(100);
            assertEquals(java.util.List.of("012345"), ui.commits);
            assertEquals(1, title.getChildCount());
            assertSame(label, title.getChildAt(0));
        }
    }

    @Test public void privatePasteRequiresUnlockedDeviceAndOnePlainItem() throws Exception {
        try (PasteToolbar ui = new PasteToolbar(InputType.TYPE_CLASS_NUMBER)) {
            View button = ui.start("000001", 0);
            android.app.KeyguardManager lock = ui.ime.getSystemService(android.app.KeyguardManager.class);
            shadowOf(lock).setIsDeviceLocked(true);
            button.performClick();
            assertTrue(ui.commits.isEmpty());
            LocalSuggestions.clear(ui.ime);
            shadowOf(lock).setIsDeviceLocked(false);
            shadowOf(lock).setKeyguardLocked(true);
            LocalSuggestions.start(ui.ime);
            idle(100);
            assertNull(find(ui.root, ui.paste));
            LocalSuggestions.clear(ui.ime);
            shadowOf(lock).setKeyguardLocked(false);
            ClipData mixed = ClipData.newPlainText("", "first");
            mixed.addItem(new ClipData.Item("second"));
            ui.copy(mixed, 0);
            LocalSuggestions.start(ui.ime);
            idle(100);
            View mixedAction = find(ui.root, ui.paste);
            if (mixedAction != null) mixedAction.performClick();
            assertTrue(ui.commits.isEmpty());
        }
    }

    @Test public void privatePasteYieldsToSuggestionsAndStaysConsumedOnRestart() throws Exception {
        try (PasteToolbar ui = new PasteToolbar(InputType.TYPE_CLASS_TEXT)) {
            View first = ui.start("synthetic-word", 0);
            android.widget.TextView suggestion = new android.widget.TextView(ui.host);
            suggestion.setId(ui.id("layout_smart_candidate"));
            suggestion.setText("Suggestion");
            ui.header.addView(suggestion, -1, 48);
            idle(100);
            assertNull(find(ui.header, ui.paste));
            assertEquals(0, ((FrameLayout.LayoutParams) ui.tools.getLayoutParams()).getMarginStart());
            first.performClick();
            assertTrue(ui.commits.isEmpty());
            suggestion.setVisibility(View.GONE);
            idle(100);
            View replacement = find(ui.header, ui.paste);
            assertNotNull(replacement);
            replacement.performClick();
            assertEquals(java.util.List.of("synthetic-word"), ui.commits);
            LocalSuggestions.clear(ui.ime);
            LocalSuggestions.start(ui.ime);
            idle(150);
            assertNull(find(ui.header, ui.paste));
            assertEquals(1, ui.commits.size());
        }
    }

    @Test public void privatePasteRejectsStaleEditorConnectionAndSession() throws Exception {
        try (PasteToolbar ui = new PasteToolbar(InputType.TYPE_CLASS_NUMBER)) {
            View action = ui.start("123456", 0);
            ui.ime.editor.fieldId++;
            action.performClick();
            LocalSuggestions.clear(ui.ime);
            action = ui.start("123456", 0);
            ui.ime.shown = false;
            action.performClick();
            LocalSuggestions.clear(ui.ime);
            ui.ime.shown = true;
            action = ui.start("123456", 0);
            ui.ime.connection = new BaseInputConnection(ui.root, false) {
                @Override public boolean commitText(CharSequence text, int cursor) {
                    throw new AssertionError("A stale action reached a replacement input connection");
                }
            };
            action.performClick();
            LocalSuggestions.clear(ui.ime);
            action = ui.start("123456", 0);
            LocalSuggestions.clear(ui.ime);
            action.performClick();
            assertTrue(ui.commits.isEmpty());
            assertNull(find(ui.root, ui.paste));
        }
    }

    @Test public void privatePasteExpiresFromCopyTimeAndDropsClearedOrReplacedClips() throws Exception {
        try (PasteToolbar ui = new PasteToolbar(InputType.TYPE_CLASS_TEXT)) {
            idle(61000);
            View action = ui.start("012345", 59000);
            idle(1200);
            assertNull(find(ui.root, ui.paste));
            action.performClick();
            LocalSuggestions.clear(ui.ime);
            action = ui.start("654321", 0);
            ui.clipboard.clearPrimaryClip();
            action.performClick();
            idle(100);
            assertNull(find(ui.root, ui.paste));
            LocalSuggestions.clear(ui.ime);
            action = ui.start("246810", 0);
            ui.clipboard.setPrimaryClip(ClipData.newPlainText("", "plain"));
            action.performClick();
            idle(100);
            assertNull(find(ui.root, ui.paste));
            LocalSuggestions.clear(ui.ime);
            ui.copy(new ClipData("", new String[]{"image/png"},
                    new ClipData.Item(Uri.parse("content://synthetic.images/protected"))), 0);
            LocalSuggestions.start(ui.ime);
            idle(150);
            assertNull(find(ui.root, ui.paste));
            assertEquals(1, ui.slot.getChildCount());
            assertTrue(ui.commits.isEmpty());
        }
    }

    private final class CenteredToolbar implements AutoCloseable {
        final android.app.Activity host = Robolectric.buildActivity(android.app.Activity.class).setup().get();
        final WindowIme ime = Robolectric.buildService(WindowIme.class).get();
        final FrameLayout root = new FrameLayout(host), header = new FrameLayout(host), slot;
        final LinearLayout tools = new LinearLayout(host);
        final View glyph;
        final ClipShelf shelf;
        final ClipInline binding;
        final File shot;

        CenteredToolbar() throws Exception {
            ime.apk = resources(host);
            ime.editor.inputType = InputType.TYPE_CLASS_TEXT;
            ime.editor.contentMimeTypes = new String[]{"image/png"};
            ime.connection = new BaseInputConnection(new View(host), false);
            java.util.function.ToIntFunction<String> id = name -> ime.apk.getIdentifier(name, "id", ime.getPackageName());
            root.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
            header.setId(id.applyAsInt("layout_header"));
            root.addView(header, -1, 48);
            tools.setId(id.applyAsInt("layout_toolbar"));
            slot = clipboardSlot(tools, ime.apk);
            glyph = slot.getChildAt(0);
            header.addView(tools, -1, -1);
            host.setContentView(root);
            idle(100);
            ClipStore store = new ClipStore(ime);
            long now = System.currentTimeMillis();
            grantFolder(store, now - 15000);
            assertTrue(store.saveShot(sample(store), "image/png", now - 1000, () -> true));
            shot = store.latest();
            shelf = new ClipShelf(ime, () -> {});
            waitFor(() -> shelf.quick() != null);
            binding = new ClipInline(shelf, root, id);
        }

        void show() { binding.show(null, 0, shot); }

        void layout() {
            binding.onGlobalLayout();
            idle(64);
        }

        @Override public void close() {
            binding.close();
            shelf.close();
            host.finish();
        }
    }

    @Test public void samsungFrameOwnsTheWholeTapWithAndWithoutAScreenshot() throws Exception {
        try (CenteredToolbar ui = new CenteredToolbar()) {
            int[] opens = {0};
            // Honeyboard binds both the outer item and bee_image_view_frame.
            ui.tools.getChildAt(0).setOnClickListener(v -> fail("The frame should handle this tap"));
            ui.slot.setOnClickListener(v -> opens[0]++);
            tapClipboard(ui.slot);
            assertEquals(1, opens[0]);
            ui.show();
            waitFor(() -> ui.slot.getChildCount() == 2);
            idle(64);
            tapClipboard(ui.slot);
            assertEquals(2, opens[0]);
            View first = ui.slot.getChildAt(1);
            ui.show();
            assertSame(first, ui.slot.getChildAt(1));
            assertEquals(View.INVISIBLE, ui.glyph.getVisibility());
            tapClipboard(ui.slot);
            assertEquals(3, opens[0]);
        }
    }

    @Test public void centeredPreviewSurvivesOnlyTemporaryHidingOfTheSameField() throws Exception {
        try (CenteredToolbar ui = new CenteredToolbar()) {
            ui.show();
            assertStablePreview(ui.slot, ui::show);
            assertEquals(1, ui.header.getChildCount());
            assertEquals(0, ((FrameLayout.LayoutParams) ui.tools.getLayoutParams()).getMarginEnd());
            ImageView preview = preview(ui.slot);
            Drawable drawable = preview.getDrawable();
            ui.ime.shown = false;
            ui.layout();
            assertNull(preview.getParent());
            assertTrue(ui.glyph.isShown());
            ui.ime.shown = true;
            ui.layout();
            assertSame(preview, ui.slot.getChildAt(1));
            assertSame(drawable, preview.getDrawable());
            ui.ime.shown = false;
            ui.layout();
            ui.shelf.store.prefs.edit().putLong("lastShot", System.currentTimeMillis() - ClipScreens.RECENT).apply();
            ui.ime.shown = true;
            ui.layout();
            assertEquals(1, ui.slot.getChildCount());
            ui.show();
            idle(1200);
            assertEquals(1, ui.slot.getChildCount());
            assertTrue(ui.glyph.isShown());
        }
    }

    private void drainClipboardWorker() throws Exception {
        java.util.concurrent.CountDownLatch drained = new java.util.concurrent.CountDownLatch(1);
        assertTrue(ClipStore.run(drained::countDown));
        assertTrue(drained.await(3, java.util.concurrent.TimeUnit.SECONDS));
    }

    @Test public void centeredPreviewReleasesSlotOnFieldChangeAndIgnoresLateResults() throws Exception {
        try (CenteredToolbar ui = new CenteredToolbar()) {
            ui.show();
            ImageView preview = preview(ui.slot);
            ui.ime.connection = new BaseInputConnection(new View(ui.host), false);
            ui.layout();
            assertNull(preview.getParent());
            assertTrue(ui.glyph.isShown());
            ui.ime.connection = ui.shelf.connection;
            ui.layout();
            assertEquals(1, ui.slot.getChildCount());
            ui.show();
            ui.binding.close();
            drainClipboardWorker();
            idle(1200);
            assertEquals(1, ui.slot.getChildCount());
            assertEquals(1, ui.header.getChildCount());
            assertTrue(ui.glyph.isShown());
        }
    }

    @Test public void previewFollowsLateToolbarAlphaAndLabelWithoutAnotherLayout() throws Exception {
        try (CenteredToolbar ui = new CenteredToolbar()) {
            View button = ui.tools.getChildAt(0);
            CharSequence label = button.getContentDescription();
            ui.root.getViewTreeObserver().removeOnGlobalLayoutListener(ui.binding);
            ui.tools.setAlpha(0f);
            button.setContentDescription(null);
            ui.show();
            drainClipboardWorker();
            idle(120);
            assertEquals(1, ui.slot.getChildCount());
            ui.tools.setAlpha(1f);
            idle(120);
            assertEquals(1, ui.slot.getChildCount());
            button.setContentDescription(label);
            idle(960);
            assertEquals(2, ui.slot.getChildCount());
            assertEquals(View.INVISIBLE, ui.glyph.getVisibility());
            ui.tools.setAlpha(0f);
            ui.layout();
            assertEquals(1, ui.slot.getChildCount());
            ui.binding.close();
            ui.tools.setAlpha(1f);
            idle(1200);
            assertEquals(1, ui.slot.getChildCount());
            assertTrue(ui.glyph.isShown());
        }
    }

    @Test public void hiddenDecodeAppearsWhenTheSameFieldReturnsWithoutAnotherLayout() throws Exception {
        try (CenteredToolbar ui = new CenteredToolbar()) {
            ui.root.getViewTreeObserver().removeOnGlobalLayoutListener(ui.binding);
            ui.show();
            // The thumbnail worker posts its result while the screenshot UI covers the IME.
            ui.ime.shown = false;
            drainClipboardWorker();
            idle(120);
            assertEquals(1, ui.slot.getChildCount());
            assertTrue(ui.glyph.isShown());
            ui.ime.shown = true;
            idle(1080);
            assertEquals(2, ui.slot.getChildCount());
            preview(ui.slot);
            assertEquals(View.INVISIBLE, ui.glyph.getVisibility());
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
        WindowIme ime = Robolectric.buildService(WindowIme.class).get();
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
        ime.apk = apk;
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
        FrameLayout slot = clipboardSlot(tools, apk);
        View nativeButton = tools.getChildAt(0);
        View glyph = slot.getChildAt(0);
        int[] opens = {0};
        nativeButton.setOnClickListener(v -> opens[0]++);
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
        LinearLayout nativeHeader = new LinearLayout(host);
        nativeHeader.setId(id.applyAsInt("header_main_view"));
        android.widget.TextView title = new android.widget.TextView(host);
        title.setId(id.applyAsInt("label"));
        title.setText("Zwischenablage");
        nativeHeader.addView(title);
        board.addView(nativeHeader);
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
            binding.show(null, 0, null);
            render.run();
            assertEquals(2, root.getChildCount());
            assertEquals(2, header.getChildCount());
            assertEquals(4, original.getMarginEnd());
            board.setVisibility(View.VISIBLE);
            render.run();
            assertSame(textList, content.getChildAt(0));
            assertEquals(1, content.getChildCount());
            View allow = find(content, ClipShelf.text("Screenshots zulassen", "Allow screenshots"));
            assertNull(allow);
            assertEquals(1, nativeHeader.getChildCount());
            assertTrue(title.hasOnLongClickListeners());
            assertTrue(title.performLongClick());
            android.app.Dialog settings = org.robolectric.shadows.ShadowDialog.getLatestDialog();
            assertTrue(settings.isShowing());
            settings.dismiss();
            assertEquals(0L, shelf.store.shotSince());
            scroll.setVisibility(View.GONE);
            empty.setVisibility(View.VISIBLE);
            render.run();
            assertEquals(1, content.getChildCount());
            assertSame(message, empty.getChildAt(0));
            assertEquals(1, empty.getChildCount());
            board.setVisibility(View.GONE);
            render.run();
            assertEquals(1, empty.getChildCount());
            Shots source = Robolectric.setupContentProvider(Shots.class, "synthetic.images");
            source.png = new File(sample(shelf.store).getPath());
            Uri image = android.provider.DocumentsContract.buildDocumentUri("synthetic.images",
                    "primary:DCIM/Screenshots/new.png");
            binding.show(image, System.currentTimeMillis(), null);
            render.run();
            ImageView copied = preview(slot);
            tapClipboard(slot);
            assertEquals(1, opens[0]);
            assertTrue(commits.isEmpty());
            assertEquals(2, header.getChildCount());
            assertEquals(4, original.getMarginEnd());
            assertTrue(shelf.store.list().isEmpty());
            long now = System.currentTimeMillis();
            grantFolder(shelf.store, now - 15000);
            idle(32);
            drainClipboardWorker();
            assertTrue(shelf.store.saveShot(sample(shelf.store), "image/png", now - 1000, () -> true));
            File shot = shelf.store.latest();
            shelf.changed();
            waitFor(() -> shelf.quick() != null);
            binding.show(image, now - 5000, shot);
            render.run();
            assertNull(copied.getParent());
            assertEquals(48, header.getHeight());
            assertEquals(2, header.getChildCount());
            assertSame(nativeButton, tools.getChildAt(0));
            assertEquals(4, original.getMarginEnd());
            ImageView preview = preview(slot);
            assertEquals(View.INVISIBLE, glyph.getVisibility());
            tapClipboard(slot);
            assertEquals(2, opens[0]);
            assertTrue(commits.isEmpty());
            assertEquals(32, ((BitmapDrawable) preview.getDrawable()).getBitmap().getWidth());
            tools.setVisibility(View.GONE);
            candidates.setVisibility(View.VISIBLE);
            render.run();
            assertNull(preview.getParent());
            assertEquals(View.VISIBLE, glyph.getVisibility());
            assertEquals(0, ((FrameLayout.LayoutParams) candidates.getLayoutParams()).getMarginEnd());
            assertEquals(4, original.getMarginEnd());
            assertEquals(1, candidates.getChildCount());
            assertEquals(48, header.getHeight());
            board.setVisibility(View.VISIBLE);
            scroll.setVisibility(View.VISIBLE);
            empty.setVisibility(View.GONE);
            render.run();
            assertEquals(2, header.getChildCount());
            assertSame(textList, content.getChildAt(0));
            assertEquals(1, content.getChildCount());
            assertNull(find(content, ClipShelf.text("Screenshots zulassen", "Allow screenshots")));
            assertFalse(preview.isShown());
            assertNull(copied.getParent());
            tools.setVisibility(View.VISIBLE);
            candidates.setVisibility(View.GONE);
            for (int i = 0; i < 10; i++) {
                board.setVisibility(View.GONE);
                render.run();
                assertEquals(2, header.getChildCount());
                assertEquals(2, slot.getChildCount());
                assertSame(slot, preview.getParent());
                assertEquals(48, header.getHeight());
                assertFalse(title.hasOnLongClickListeners());
                assertEquals(4, original.getMarginEnd());
                assertEquals(0, ((FrameLayout.LayoutParams) candidates.getLayoutParams()).getMarginEnd());
                board.setVisibility(View.VISIBLE);
                render.run();
                assertEquals(2, header.getChildCount());
                assertEquals(0, ((FrameLayout.LayoutParams) candidates.getLayoutParams()).getMarginEnd());
                assertEquals(1, content.getChildCount());
                assertEquals(1, empty.getChildCount());
                assertTrue(title.hasOnLongClickListeners());
                assertTrue(glyph.isShown());
                assertEquals(1, slot.getChildCount());
            }
            board.setVisibility(View.GONE);
            render.run();
            assertTrue(preview.isShown());
            // A native smart suggestion has priority even while the toolbar is still visible.
            candidates.setId(id.applyAsInt("layout_smart_candidate"));
            candidates.setVisibility(View.VISIBLE);
            render.run();
            assertTrue(glyph.isShown());
            assertNull(preview.getParent());
            assertEquals(2, header.getChildCount());
            // The smart bar may keep measured, empty wrappers between two suggestions.
            candidates.removeAllViews();
            FrameLayout placeholder = new FrameLayout(host);
            android.widget.TextView word = new android.widget.TextView(host);
            placeholder.addView(word, -1, -1);
            candidates.addView(placeholder, 180, 48);
            render.run();
            assertSame(slot, preview.getParent());
            word.setText("Test");
            render.run();
            assertNull(preview.getParent());
            assertTrue(glyph.isShown());
            word.setText("");
            word.setHint("Test");
            render.run();
            assertNull(preview.getParent());
            word.setHint("");
            render.run();
            assertSame(slot, preview.getParent());
            candidates.setVisibility(View.GONE);
            tools.setGravity(android.view.Gravity.END);
            render.run();
            assertTrue(glyph.isShown());
            assertNull(preview.getParent());
            assertEquals(4, original.getMarginEnd());
            tools.setGravity(android.view.Gravity.CENTER);
            CharSequence label = nativeButton.getContentDescription();
            nativeButton.setContentDescription("Another tool");
            render.run();
            assertTrue(glyph.isShown());
            assertNull(preview.getParent());
            nativeButton.setContentDescription(label + ", Button");
            render.run();
            assertSame(slot, preview.getParent());
            tapClipboard(slot);
            assertEquals(3, opens[0]);
            assertTrue(commits.isEmpty());
            assertTrue(shelf.store.list().isEmpty());
            board.setVisibility(View.VISIBLE);
            render.run();
            // Only selecting the screenshot inside history may commit it to the editor.
            assertTrue(title.performLongClick());
            android.app.Dialog history = org.robolectric.shadows.ShadowDialog.getLatestDialog();
            View panel = history.getWindow().getDecorView();
            assertTrue(find(panel, ClipShelf.text("Verlauf", "History")).performClick());
            String paste = ClipShelf.text("Bild einfügen", "Paste image");
            waitFor(() -> find(panel, paste) != null);
            assertTrue(commits.isEmpty());
            assertTrue(find(panel, paste).performClick());
            assertEquals(java.util.Collections.singletonList(shelf.store.uri(shot)), commits);
            assertFalse(history.isShowing());
            binding.onGlobalLayout();
            binding.close();
            render.run();
            assertFalse(title.hasOnLongClickListeners());
            assertFalse(title.isLongClickable());
            assertEquals(2, header.getChildCount());
            assertSame(textList, content.getChildAt(0));
            assertEquals(1, content.getChildCount());
            assertNull(preview.getParent());
        } finally {
            binding.close();
            shelf.close();
            host.finish();
        }
    }

    @Test public void pinnedArchiveDoesNotBlockTemporaryScreenshotOrGrid() throws Exception {
        Ime ime = Robolectric.buildService(Ime.class).get();
        PublishingShots source = prepareShots(ime);
        source.row = 25;
        ClipStore store = new ClipStore(ime);
        Grid grid = grid(store);
        store.prefs.edit().putLong("since", source.taken - 10000).putInt("count", 5).apply();
        Uri image = sample(store);
        for (int i = 5; i > 0; i--) {
            assertTrue(store.save(image, "image/png", source.taken - 1000L * i, () -> true));
            store.pin(store.list().get(0));
        }
        java.util.List<File> pins = store.list();
        assertEquals(5, pins.size());
        assertThrows(ClipStore.Full.class, () -> store.save(image, "image/png", source.taken, () -> true));
        ClipShelf shelf = new ClipShelf(ime, () -> {});
        try {
            idle(350);
            waitFor(() -> !scanning(shelf));
            assertEquals(1, grid.entries.size());
            waitFor(() -> shelf.quick() != null);
            File file = store.latest();
            assertTrue(file.getName().startsWith("s"));
            assertEquals(pins, store.list());
            assertEquals(store.uri(file).toString(), grid.entries.get(0).getAsString("clip_uri"));
            store.prefs.edit().putLong("lastShot", System.currentTimeMillis() - ClipScreens.RECENT).apply();
            assertEquals(pins, store.list());
            assertFalse(file.exists());
            for (File pin : pins) assertTrue(store.pinned(pin));
        } finally {
            shelf.close();
        }
    }

    @Test public void previousScreenshotCannotBePastedDuringRefresh() throws Exception {
        Ime ime = Robolectric.buildService(Ime.class).get();
        ime.editor.inputType = InputType.TYPE_CLASS_TEXT;
        ime.editor.contentMimeTypes = new String[]{"image/png"};
        java.util.List<Uri> commits = new java.util.ArrayList<>();
        ime.connection = new BaseInputConnection(new View(ime), false) {
            @Override public boolean commitContent(android.view.inputmethod.InputContentInfo content, int flags, android.os.Bundle opts) {
                commits.add(content.getContentUri());
                return true;
            }
        };
        android.app.Activity host = Robolectric.buildActivity(android.app.Activity.class).setup().get();
        ClipShelf shelf = new ClipShelf(ime, () -> {});
        try {
            long now = System.currentTimeMillis();
            ClipStore store = shelf.store;
            store.prefs.edit().putLong("since", now - 15000).apply();
            grantFolder(store, now - 10000);
            assertTrue(store.saveShot(sample(store), "image/png", now - 2000, () -> true));
            File old = store.latest();
            shelf.changed();
            waitFor(() -> shelf.quick() != null);
            View preview = shelf.quick();
            host.setContentView(preview);
            idle(80);
            assertTrue(preview.isShown());
            assertTrue(store.saveShot(sample(store), "image/png", now - 1000, () -> true));
            assertTrue(preview.performClick());
            assertTrue(commits.isEmpty());
            assertNull(shelf.quick());
            // Choosing the older image explicitly in history is still allowed.
            shelf.paste(old);
            assertEquals(java.util.Collections.singletonList(store.uri(old)), commits);
        } finally {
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
            ClipShelf session = activeShelf();
            assertTrue(session.valid());
            for (int i = 0; i < 100 && ClipboardImages.create(ime) == null; i++) {
                Thread.sleep(10);
                shadowOf(Looper.getMainLooper()).idle();
            }
            assertNotNull(ClipboardImages.create(ime));
            ime.editor.inputType = InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD;
            assertNull(ClipboardImages.create(ime));
            assertFalse(session.valid());
        } finally {
            ClipboardImages.stop(ime);
        }
    }

    private Uri screenshotFolder() {
        return android.provider.DocumentsContract.buildTreeDocumentUri(
                "com.android.externalstorage.documents", "primary:DCIM/Screenshots");
    }

    private Uri grantFolder(ClipStore store, long since) {
        Uri folder = screenshotFolder();
        store.app.getContentResolver().takePersistableUriPermission(folder, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION);
        store.prefs.edit().remove("mediaSince").putString("tree", folder.toString()).putLong("shotSince", since).apply();
        return folder;
    }

    @Test public void screenshotConsentAndExpiry() throws Exception {
        Uri folder = screenshotFolder();
        assertTrue(ClipPicker.allowed(folder));
        assertFalse(ClipPicker.allowed(android.provider.DocumentsContract.buildTreeDocumentUri(
                folder.getAuthority(), "primary:DCIM")));
        assertFalse(ClipPicker.allowed(folder.buildUpon().authority("cloud.example").build()));
        assertFalse(ClipPicker.allowed(folder.buildUpon().appendPath("subfolder").build()));

        ClipStore store = new ClipStore(RuntimeEnvironment.getApplication());
        Uri source = sample(store);
        long now = System.currentTimeMillis();
        assertFalse(store.saveShot(source, "image/png", now, () -> true));
        grantFolder(store, now - 10000);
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
        if (view instanceof ImageView && prefix.equals(view.getContentDescription())) return view;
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

    private ClipShelf activeShelf() {
        ClipboardImages active = org.robolectric.util.ReflectionHelpers.getStaticField(ClipboardImages.class, "active");
        return org.robolectric.util.ReflectionHelpers.getField(active, "shelf");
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
            View title = new android.widget.TextView(host);
            host.setContentView(title);
            assertTrue(activeShelf().open(title));
            android.app.Dialog dialog = org.robolectric.shadows.ShadowDialog.getLatestDialog();
            assertNotNull(dialog);
            assertTrue(dialog.isShowing());
            View panel = dialog.getWindow().getDecorView();
            assertFalse(find(panel, ClipShelf.text("Einstellungen", "Settings")).isEnabled());
            String grid = ClipShelf.text("Samsung-Zwischenablage", "Samsung clipboard");
            assertTrue(store.nativeHistory());
            find(panel, grid).performClick();
            assertFalse(store.nativeHistory());
            find(panel, grid).performClick();
            assertTrue(store.nativeHistory());
            assertNotNull(find(panel, "HB-CL-106"));
            assertNotNull(find(panel, "HB-CL-306"));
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
        ClipStore store = new ClipStore(ime);
        Uri folder = grantFolder(store, System.currentTimeMillis() - 15000);
        Shots source = Robolectric.setupContentProvider(Shots.class, folder.getAuthority());
        source.png = new File(sample(store).getPath());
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

    public static class Grid extends android.content.ContentProvider {
        final java.util.List<android.content.ContentValues> entries = new java.util.concurrent.CopyOnWriteArrayList<>();
        @Override public boolean onCreate() { return true; }
        @Override public Uri insert(Uri uri, android.content.ContentValues values) {
            assertEquals("/clipboard", uri.getPath());
            assertEquals(android.os.Process.myUid(), (int) values.getAsInteger("caller_app_uid"));
            assertEquals(android.os.Process.myUserHandle().hashCode(), (int) values.getAsInteger("user_id"));
            assertTrue(values.getAsBoolean("skip_continuity"));
            assertEquals("", values.getAsString("clip_label"));
            assertFalse(values.containsKey("clip_text"));
            assertFalse(values.containsKey("clip_html"));
            assertEquals("image/png", values.getAsString("clip_mimetypes"));
            entries.add(new android.content.ContentValues(values));
            return null; // RichcontentProvider.insert enqueues its work and returns null.
        }
        @Override public String getType(Uri uri) { return null; }
        @Override public android.database.Cursor query(Uri u, String[] c, String s, String[] a, String o) { throw new AssertionError(); }
        @Override public int delete(Uri uri, String s, String[] a) { throw new AssertionError(); }
        @Override public int update(Uri uri, android.content.ContentValues v, String s, String[] a) { throw new AssertionError(); }
    }

    private Grid grid(ClipStore store) {
        return Robolectric.setupContentProvider(Grid.class, store.app.getPackageName() + ".provider.RichcontentProvider");
    }

    private void waitFor(java.util.function.BooleanSupplier condition) throws Exception {
        for (int i = 0; i < 180 && !condition.getAsBoolean(); i++) {
            Thread.sleep(10);
            shadowOf(Looper.getMainLooper()).idle();
        }
        assertTrue(condition.getAsBoolean());
    }

    @Test public void copiedImageGoesToSamsungWithoutPrivateArchive() throws Exception {
        Ime ime = Robolectric.buildService(Ime.class).get();
        ime.editor.inputType = InputType.TYPE_CLASS_TEXT;
        ime.connection = new BaseInputConnection(new View(ime), false);
        ClipStore store = new ClipStore(ime);
        Grid grid = grid(store);
        Shots source = Robolectric.setupContentProvider(Shots.class, "synthetic.images");
        source.png = new File(sample(store).getPath());
        Uri image = android.provider.DocumentsContract.buildDocumentUri("synthetic.images",
                "primary:DCIM/Screenshots/new.png");
        ClipboardManager clipboard = store.app.getSystemService(ClipboardManager.class);
        clipboard.setPrimaryClip(new ClipData("private label", new String[]{"image/png"}, new ClipData.Item(image)));
        long time = System.currentTimeMillis() - 50;
        org.robolectric.util.ReflectionHelpers.callInstanceMethod(clipboard.getPrimaryClipDescription(), "setTimestamp",
                org.robolectric.util.ReflectionHelpers.ClassParameter.from(long.class, time));
        ClipboardImages.watch(ime, ClipboardImages::update);
        try {
            ClipboardImages.update(ime);
            waitFor(() -> !grid.entries.isEmpty());
            assertEquals(image.toString(), grid.entries.get(0).getAsString("clip_uri"));
            assertEquals(time, (long) grid.entries.get(0).getAsLong("time_stamp"));
            assertTrue(store.list().isEmpty());
            assertEquals(0, store.since());
            waitFor(() -> store.prefs.getLong("gridCopy", 0) == time);
            ClipBridge.send(store, image, "image/png", time, false);
            ClipBridge.send(store, image, "text/plain", time + 1, false);
            store.prefs.edit().putBoolean("nativeHistory", false).apply();
            ClipBridge.send(store, image, "image/png", time + 2, false);
            assertEquals(1, grid.entries.size());
        } finally {
            ClipboardImages.stop(ime);
        }
    }

    // MediaStore excludes pending rows from the selection. Publication need not send a second notification.
    public static class PublishingShots extends Shots {
        volatile int queries;
        volatile long row;
        volatile boolean denied;
        long taken = System.currentTimeMillis() - 2000;

        @Override public android.database.Cursor query(Uri uri, String[] columns, android.os.Bundle args,
                                                        android.os.CancellationSignal cancellation) {
            queries++;
            if (denied) throw new SecurityException("Media provider denied the query");
            android.database.MatrixCursor result = new android.database.MatrixCursor(columns);
            if (row > 0) result.addRow(new Object[]{row, "DCIM/Screenshots/", "image/png",
                    taken / 1000, taken, 12, 0, 0});
            return result;
        }

        @Override public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
            return ParcelFileDescriptor.open(png, ParcelFileDescriptor.MODE_READ_ONLY);
        }
    }

    private PublishingShots prepareShots(Ime ime) throws Exception {
        ime.editor.inputType = InputType.TYPE_CLASS_TEXT;
        ime.editor.contentMimeTypes = new String[]{"image/png"};
        ime.connection = new BaseInputConnection(new View(ime), false);
        ClipStore store = new ClipStore(ime);
        PublishingShots source = Robolectric.setupContentProvider(PublishingShots.class, "media");
        source.png = new File(sample(store).getPath());
        shadowOf(RuntimeEnvironment.getApplication()).grantPermissions(android.Manifest.permission.READ_MEDIA_IMAGES);
        store.prefs.edit().putLong("mediaSince", source.taken - 10000).apply();
        return source;
    }

    private void idle(long ms) {
        shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(ms));
    }

    private boolean scanning(ClipShelf shelf) {
        ClipScreens screens = org.robolectric.util.ReflectionHelpers.getField(shelf, "screens");
        return org.robolectric.util.ReflectionHelpers.getField(screens, "running");
    }

    @Test public void delayedPublicationReachesGridAndPreviewWithoutSecondNotification() throws Exception {
        Ime ime = Robolectric.buildService(Ime.class).get();
        PublishingShots source = prepareShots(ime);
        ClipShelf shelf = new ClipShelf(ime, () -> {});
        Grid grid = grid(shelf.store);
        try {
            idle(350);
            waitFor(() -> source.queries == 1 && !scanning(shelf));
            assertTrue(grid.entries.isEmpty());
            source.row = 21;
            idle(1200);
            waitFor(() -> grid.entries.size() == 1 && shelf.quick() != null);
            assertEquals(21, shelf.store.prefs.getLong("lastMediaId", 0));
            idle(5000);
            assertEquals(2, source.queries);
            assertEquals(1, grid.entries.size());
        } finally {
            shelf.close();
        }
    }

    @Test public void mediaBurstDoesNotPostponeScanOrStartContinuousPolling() throws Exception {
        Ime ime = Robolectric.buildService(Ime.class).get();
        PublishingShots source = prepareShots(ime);
        ClipShelf shelf = new ClipShelf(ime, () -> {});
        Grid grid = grid(shelf.store);
        try {
            ClipScreens screens = org.robolectric.util.ReflectionHelpers.getField(shelf, "screens");
            android.database.ContentObserver observer = org.robolectric.util.ReflectionHelpers.getField(screens, "observer");
            for (int delay : new int[]{350, 800, 1700}) {
                idle(delay);
                waitFor(() -> !scanning(shelf));
            }
            idle(6000);
            assertEquals(3, source.queries);
            source.row = 25;
            observer.onChange(false);
            // The first event must run without advancing the virtual clock through a debounce.
            waitFor(() -> grid.entries.size() == 1 && shelf.quick() != null);
            idle(100);
            for (int i = 1; i < 5; i++) {
                observer.onChange(false);
                idle(100);
            }
            waitFor(() -> grid.entries.size() == 1 && shelf.quick() != null);
            shelf.close();
            idle(31000);
            assertEquals(4, source.queries);
        } finally {
            shelf.close();
        }
    }

    @Test public void temporaryHideDoesNotStopDetectionForSameEditor() throws Exception {
        Ime ime = Robolectric.buildService(Ime.class).get();
        PublishingShots source = prepareShots(ime);
        source.row = 24;
        ClipShelf shelf = new ClipShelf(ime, () -> {});
        Grid grid = grid(shelf.store);
        try {
            ime.shown = false;
            idle(350);
            assertEquals(0, source.queries);
            ime.shown = true;
            idle(1200);
            waitFor(() -> grid.entries.size() == 1 && shelf.quick() != null);
            ime.connection = new BaseInputConnection(new View(ime), false);
            source.row++;
            idle(31000);
            assertEquals(1, source.queries);
            assertEquals(1, grid.entries.size());
        } finally {
            shelf.close();
        }
    }

    @Test public void sameCaptureTimeUsesMediaIdOnceAndRejectsOlderImages() throws Exception {
        Ime ime = Robolectric.buildService(Ime.class).get();
        PublishingShots source = prepareShots(ime);
        ClipShelf shelf = new ClipShelf(ime, () -> {});
        Grid grid = grid(shelf.store);
        try {
            ClipScreens screens = org.robolectric.util.ReflectionHelpers.getField(shelf, "screens");
            java.util.concurrent.CountDownLatch drained = new java.util.concurrent.CountDownLatch(1);
            ClipStore.run(drained::countDown);
            assertTrue(drained.await(2, java.util.concurrent.TimeUnit.SECONDS));
            for (int id = 21; id <= 23; id++) {
                source.row = id;
                assertTrue(screens.newest());
                assertFalse(screens.newest());
                assertEquals(id - 20, grid.entries.size());
            }
            source.row = 21;
            assertFalse(screens.newest());
            source.row = 24;
            source.taken--;
            assertFalse(screens.newest());
            assertEquals(3, grid.entries.size());
        } finally {
            shelf.close();
        }
    }

    @Test public void olderScreenshotDoesNotHideNewerPublicationOnAppSwitch() throws Exception {
        Ime ime = Robolectric.buildService(Ime.class).get();
        PublishingShots source = prepareShots(ime);
        source.row = 70;
        Grid grid = grid(new ClipStore(ime));
        ClipShelf shelf = new ClipShelf(ime, () -> {});
        try {
            idle(350);
            waitFor(() -> !scanning(shelf) && grid.entries.size() == 1);
            // The new capture was pending and absent from the query. No second notification.
            source.taken += 500;
            source.row = 71;
            idle(1100);
            waitFor(() -> !scanning(shelf) && grid.entries.size() == 2 && shelf.quick() != null);
            assertEquals(71, shelf.store.prefs.getLong("lastMediaId", 0));
            assertEquals(shelf.store.uri(shelf.store.latest()).toString(), grid.entries.get(1).getAsString("clip_uri"));
            idle(5000);
            assertEquals(2, source.queries);
        } finally {
            shelf.close();
        }
    }

    @Test public void rapidEditorRestartCannotStarveTheFirstScan() throws Exception {
        Ime ime = Robolectric.buildService(Ime.class).get();
        PublishingShots source = prepareShots(ime);
        source.row = 72;
        Grid grid = grid(new ClipStore(ime));
        for (int i = 0; i < 3; i++) {
            ime.connection = new BaseInputConnection(new View(ime), false);
            ClipShelf session = new ClipShelf(ime, () -> {});
            try {
                idle(100);
                waitFor(() -> !scanning(session));
            } finally {
                session.close();
            }
        }
        assertEquals(1, grid.entries.size());
    }

    public static class PublishingIme extends Ime {
        EditorInfo current = editor;
        @Override public EditorInfo getCurrentInputEditorInfo() { return current; }
    }

    @Test public void delayedEditorStartsDiscoveryEvenWithoutImagePasteSupport() throws Exception {
        PublishingIme ime = Robolectric.buildService(PublishingIme.class).get();
        PublishingShots source = prepareShots(ime);
        source.row = 31;
        ime.editor.inputType |= InputType.TYPE_TEXT_FLAG_MULTI_LINE | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES;
        ime.editor.contentMimeTypes = null;
        ime.current = null;
        Grid grid = grid(new ClipStore(ime));
        ClipboardImages.watch(ime, ClipboardImages::update);
        try {
            ClipboardImages.update(ime);
            idle(100);
            assertEquals(0, source.queries);
            ime.current = ime.editor;
            idle(1000);
            waitFor(() -> grid.entries.size() == 1);
            assertFalse(ClipboardImages.compatible(ime.editor, "image/png"));
        } finally {
            ClipboardImages.stop(ime);
        }
    }

    @Test public void lateConnectionSurvivesClipboardChangeWhileHidden() throws Exception {
        Ime ime = Robolectric.buildService(Ime.class).get();
        PublishingShots source = prepareShots(ime);
        source.row = 32;
        ime.shown = false;
        InputConnection connection = ime.connection;
        ime.connection = null;
        Grid grid = grid(new ClipStore(ime));
        ClipboardImages.watch(ime, ClipboardImages::update);
        try {
            ClipboardImages.update(ime);
            ime.getApplicationContext().getSystemService(ClipboardManager.class)
                    .setPrimaryClip(ClipData.newPlainText("test", "test"));
            idle(500);
            ime.shown = true;
            idle(500);
            assertEquals(0, source.queries);
            ime.connection = connection;
            idle(2300);
            waitFor(() -> grid.entries.size() == 1);
        } finally {
            ClipboardImages.stop(ime);
        }
    }

    @Test public void replacementEditorRestartsDiscoveryAndHonorsPrivacy() throws Exception {
        PublishingIme ime = Robolectric.buildService(PublishingIme.class).get();
        PublishingShots source = prepareShots(ime);
        Grid grid = grid(new ClipStore(ime));
        ClipboardImages.watch(ime, ClipboardImages::update);
        try {
            ClipboardImages.update(ime);
            idle(350);
            waitFor(() -> source.queries > 0);
            ime.current = new EditorInfo();
            ime.current.inputType = InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE;
            ime.current.contentMimeTypes = new String[]{"*/*", "image/*", "video/*"};
            ime.connection = new BaseInputConnection(new View(ime), false);
            source.row = 33;
            ClipboardImages.update(ime);
            idle(1000);
            waitFor(() -> grid.entries.size() == 1);
            int count = source.queries;
            ime.current.imeOptions = EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING;
            source.row = 34;
            ClipboardImages.update(ime);
            idle(16000);
            assertEquals(count, source.queries);
            assertEquals(1, grid.entries.size());
        } finally {
            ClipboardImages.stop(ime);
        }
    }

    @Test public void lateEditorCannotStartAfterStopOrInPasswordField() throws Exception {
        PublishingIme ime = Robolectric.buildService(PublishingIme.class).get();
        PublishingShots source = prepareShots(ime);
        source.row = 35;
        Grid grid = grid(new ClipStore(ime));
        ime.current = null;
        ClipboardImages.watch(ime, ClipboardImages::update);
        ClipboardImages.update(ime);
        ClipboardImages.stop(ime);
        ime.current = ime.editor;
        idle(5000);
        assertEquals(0, source.queries);
        ime.current = null;
        ClipboardImages.watch(ime, ClipboardImages::update);
        try {
            ClipboardImages.update(ime);
            ime.editor.inputType = InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD;
            ime.current = ime.editor;
            idle(5000);
            assertEquals(0, source.queries);
            assertTrue(grid.entries.isEmpty());
        } finally {
            ClipboardImages.stop(ime);
        }
    }

    public static class RestartingGrid extends Grid {
        volatile boolean available;
        volatile int attempts;

        @Override public Uri insert(Uri uri, android.content.ContentValues values) {
            attempts++;
            if (!available) throw new IllegalStateException("Synthetic provider restarting");
            return super.insert(uri, values); // Successful inserts return null on Samsung.
        }
    }

    @Test public void failedGridInsertSurvivesEditorSwitchAndSucceedsOnlyOnce() throws Exception {
        Ime ime = Robolectric.buildService(Ime.class).get();
        PublishingShots source = prepareShots(ime);
        source.row = 32;
        ClipShelf first = new ClipShelf(ime, () -> {});
        RestartingGrid grid = Robolectric.setupContentProvider(RestartingGrid.class,
                first.store.app.getPackageName() + ".provider.RichcontentProvider");
        File saved;
        try {
            idle(350);
            waitFor(() -> grid.attempts > 0 && !scanning(first));
            assertTrue(grid.entries.isEmpty());
            waitFor(() -> first.screenshotStatus() == ClipStatus.PENDING);
            saved = first.store.latest();
            assertNotNull(saved);
        } finally {
            first.close();
        }

        // No new capture or notification. A text-only editor must still recover the pending grid item.
        source.row = 0;
        grid.available = true;
        int failedAttempts = grid.attempts;
        ime.editor.contentMimeTypes = null;
        ime.connection = new BaseInputConnection(new View(ime), false);
        ClipShelf second = new ClipShelf(ime, () -> {});
        try {
            idle(350);
            waitFor(() -> !scanning(second) && !grid.entries.isEmpty());
            waitFor(() -> second.screenshotStatus() == ClipStatus.SUBMITTED);
            assertEquals(second.store.uri(saved).toString(), grid.entries.get(0).getAsString("clip_uri"));
            assertEquals(source.taken, (long) grid.entries.get(0).getAsLong("time_stamp"));
            for (int delay : new int[]{900, 1800, 16000}) {
                idle(delay);
                waitFor(() -> !scanning(second));
            }
            assertEquals(failedAttempts + 1, grid.attempts);
            assertEquals(1, grid.entries.size());
        } finally {
            second.close();
        }
    }

    @Test public void historyOptOutDoesNotBackfillOnNextEditor() throws Exception {
        Ime ime = Robolectric.buildService(Ime.class).get();
        PublishingShots source = prepareShots(ime);
        source.row = 33;
        ClipStore store = new ClipStore(ime);
        store.prefs.edit().putBoolean("nativeHistory", false).apply();
        Grid grid = grid(store);
        ClipShelf first = new ClipShelf(ime, () -> {});
        try {
            idle(350);
            waitFor(() -> !scanning(first) && first.quick() != null);
            assertEquals(ClipStatus.LOCAL, first.screenshotStatus());
            assertTrue(grid.entries.isEmpty());
        } finally {
            first.close();
        }
        store.prefs.edit().putBoolean("nativeHistory", true).apply();
        ime.connection = new BaseInputConnection(new View(ime), false);
        ClipShelf second = new ClipShelf(ime, () -> {});
        try {
            for (int delay : new int[]{350, 900, 1800}) {
                idle(delay);
                waitFor(() -> !scanning(second));
            }
            assertTrue(grid.entries.isEmpty());
        } finally {
            second.close();
        }
    }

    public static class SlowShots extends PublishingShots {
        final java.util.concurrent.CountDownLatch entered = new java.util.concurrent.CountDownLatch(1);
        final java.util.concurrent.CountDownLatch release = new java.util.concurrent.CountDownLatch(1);
        volatile boolean cancelled;

        @Override public android.database.Cursor query(Uri uri, String[] columns, android.os.Bundle args,
                                                        android.os.CancellationSignal cancellation) {
            if (entered.getCount() > 0) {
                cancellation.setOnCancelListener(() -> {
                    cancelled = true;
                    release.countDown();
                });
                entered.countDown();
                try {
                    release.await(3, java.util.concurrent.TimeUnit.SECONDS);
                } catch (InterruptedException stopped) {
                    Thread.currentThread().interrupt();
                }
                cancellation.throwIfCanceled();
            }
            return super.query(uri, columns, args, cancellation);
        }
    }

    @Test public void switchingEditorCancelsBlockedQueryBeforeNextScan() throws Exception {
        Ime ime = Robolectric.buildService(Ime.class).get();
        ime.editor.inputType = InputType.TYPE_CLASS_TEXT;
        ime.editor.contentMimeTypes = new String[]{"image/png"};
        ime.connection = new BaseInputConnection(new View(ime), false);
        ClipStore store = new ClipStore(ime);
        SlowShots source = Robolectric.setupContentProvider(SlowShots.class, "media");
        source.png = new File(sample(store).getPath());
        source.row = 34;
        shadowOf(RuntimeEnvironment.getApplication()).grantPermissions(android.Manifest.permission.READ_MEDIA_IMAGES);
        store.prefs.edit().putLong("mediaSince", source.taken - 10000).apply();
        Grid grid = grid(store);
        try {
            ClipShelf first = new ClipShelf(ime, () -> {});
            try {
                idle(350);
                assertTrue(source.entered.await(1, java.util.concurrent.TimeUnit.SECONDS));
            } finally {
                first.close();
            }
            ime.connection = new BaseInputConnection(new View(ime), false);
            ClipShelf second = new ClipShelf(ime, () -> {});
            try {
                idle(350);
                assertTrue("Cancellation queued behind its own query",
                        source.release.await(1, java.util.concurrent.TimeUnit.SECONDS));
                assertTrue(source.cancelled);
                waitFor(() -> grid.entries.size() == 1 && second.quick() != null);
                assertEquals(1, source.queries);
            } finally {
                second.close();
            }
        } finally {
            source.release.countDown();
        }
    }

    @Test public void openingNativeClipboardRechecksAfterStartupRetriesEnd() throws Exception {
        android.app.Activity host = Robolectric.buildActivity(android.app.Activity.class).setup().get();
        WindowIme ime = Robolectric.buildService(WindowIme.class).get();
        ime.apk = resources(host);
        PublishingShots source = prepareShots(ime);
        Grid grid = grid(new ClipStore(ime));
        FrameLayout root = new FrameLayout(host);
        FrameLayout panel = new FrameLayout(host);
        panel.setId(ime.apk.getIdentifier("clipboardPanel", "id", ime.getPackageName()));
        panel.setVisibility(View.GONE);
        root.addView(panel, -1, -1);
        host.setContentView(root);
        ClipShelf shelf = new ClipShelf(ime, () -> {});
        ClipInline binding = new ClipInline(shelf, root, name -> ime.apk.getIdentifier(name, "id", ime.getPackageName()));
        try {
            for (int delay : new int[]{350, 800, 1700}) {
                idle(delay);
                waitFor(() -> !scanning(shelf));
            }
            assertTrue(grid.entries.isEmpty());
            assertEquals(3, source.queries);
            assertEquals(ClipStatus.SCANNED, shelf.screenshotStatus());
            source.row = 75;
            panel.setVisibility(View.VISIBLE);
            binding.onGlobalLayout();
            idle(150);
            waitFor(() -> grid.entries.size() == 1 && shelf.quick() != null);
            for (int i = 0; i < 10; i++) {
                binding.onGlobalLayout();
                idle(10);
            }
            assertEquals(4, source.queries);
            assertEquals(1, grid.entries.size());
            assertEquals(0, panel.getChildCount());
        } finally {
            binding.close();
            shelf.close();
            host.finish();
        }
    }

    @Test public void screenshotInTextOnlyChatOpensNativeGridWithoutSendingContent() throws Exception {
        android.app.Activity host = Robolectric.buildActivity(android.app.Activity.class).setup().get();
        WindowIme ime = Robolectric.buildService(WindowIme.class).get();
        ime.window = new android.app.Dialog(host, android.R.style.Theme_Material_Light_NoActionBar_Fullscreen);
        ime.apk = resources(host);
        PublishingShots source = prepareShots(ime);
        source.row = 76;
        ime.editor.contentMimeTypes = null;
        ime.connection = new BaseInputConnection(new View(host), false) {
            @Override public boolean commitContent(android.view.inputmethod.InputContentInfo content, int flags, android.os.Bundle opts) {
                throw new AssertionError("This editor cannot accept an image");
            }
        };
        Grid grid = grid(new ClipStore(ime));
        FrameLayout header = new FrameLayout(host);
        header.setId(ime.apk.getIdentifier("layout_header", "id", ime.getPackageName()));
        LinearLayout tools = new LinearLayout(host);
        tools.setId(ime.apk.getIdentifier("layout_toolbar", "id", ime.getPackageName()));
        FrameLayout slot = clipboardSlot(tools, ime.apk);
        int[] opens = {0};
        tools.getChildAt(0).setOnClickListener(v -> opens[0]++);
        header.addView(tools, -1, -1);
        FrameLayout root = new FrameLayout(host);
        root.addView(header, -1, 48);
        ime.window.setContentView(root);
        ime.window.show();
        try {
            ClipboardImages.watch(ime, ClipboardImages::update);
            ClipboardImages.update(ime);
            idle(350);
            waitFor(() -> grid.entries.size() == 1);
            ImageView image = preview(slot);
            ClipShelf session = activeShelf();
            File shot = session.store.latest();
            assertNotNull(shot);
            assertSame(session.preparedThumbnail(shot), ((BitmapDrawable) image.getDrawable()).getBitmap());
            Drawable drawable = image.getDrawable();
            ime.shown = false;
            ClipboardImages.update(ime);
            root.requestLayout();
            idle(64);
            assertSame(session, activeShelf());
            assertNull(image.getParent());
            ime.shown = true;
            ClipboardImages.update(ime);
            idle(64);
            assertSame(session, activeShelf());
            assertSame(image, slot.getChildAt(1));
            assertSame(drawable, image.getDrawable());
            assertEquals(0, opens[0]);
            assertEquals(ime.apk.getString(ime.apk.getIdentifier("clipboard", "string", ime.getPackageName())),
                    tools.getChildAt(0).getContentDescription());
            tapClipboard(slot);
            assertEquals(1, opens[0]);
            assertEquals(1, grid.entries.size());
            assertEquals(1, header.getChildCount());
            ClipboardImages.stop(ime);
            assertEquals(1, slot.getChildCount());
            assertNull(session.preparedThumbnail(shot));
        } finally {
            ClipboardImages.stop(ime);
            ime.window.dismiss();
            host.finish();
        }
    }

    public static class FolderShots extends Shots {
        volatile int queries;
        long taken;
        boolean denied;

        @Override public android.database.Cursor query(Uri uri, String[] columns, String selection, String[] args, String order) {
            queries++;
            if (denied) throw new SecurityException("Folder no longer readable");
            android.database.MatrixCursor result = new android.database.MatrixCursor(columns);
            result.addRow(new Object[]{"primary:DCIM/Screenshots/new.png", "image/png", taken, 20});
            return result;
        }
    }

    @Test public void providerObservesSamsungSwitchBeforeFirstInputSession() throws Exception {
        Ime ime = Robolectric.buildService(Ime.class).get();
        PublishingShots media = prepareShots(ime);
        ClipStore store = new ClipStore(ime);
        Grid grid = grid(store);
        Uri tree = grantFolder(store, System.currentTimeMillis() - 15000);
        FolderShots folder = Robolectric.setupContentProvider(FolderShots.class, tree.getAuthority());
        folder.png = media.png;
        android.content.SharedPreferences samsung = store.settings[0];
        samsung.edit().putBoolean(ClipStore.SAMSUNG_SHOTS, true).apply();
        Robolectric.setupContentProvider(ClipProvider.class, store.app.getPackageName() + ".hb.clipimages");
        long old = System.currentTimeMillis() - 3000;
        assertTrue(store.saveShot(Uri.fromFile(folder.png), "image/png", old, () -> true));
        assertEquals(old, store.prefs.getLong("pendingGridShot", 0));
        assertEquals(old, store.prefs.getLong("lastShot", 0));

        samsung.edit().putBoolean(ClipStore.SAMSUNG_SHOTS, false).apply();
        idle(350);
        assertEquals(0, store.shotSince());
        assertFalse(store.prefs.contains("lastShot"));
        assertFalse(store.prefs.contains("pendingGridShot"));
        folder.taken = System.currentTimeMillis();
        waitFor(() -> System.currentTimeMillis() > folder.taken);
        samsung.edit().putBoolean(ClipStore.SAMSUNG_SHOTS, true).apply();
        idle(350);
        long resumed = store.shotSince();
        assertTrue(resumed > folder.taken);
        assertNull(store.latest());
        assertEquals(0, folder.queries);
        assertEquals(0, media.queries);

        waitFor(() -> System.currentTimeMillis() > resumed);
        ClipShelf shelf = new ClipShelf(ime, () -> {});
        try {
            idle(350);
            waitFor(() -> folder.queries > 0 && !scanning(shelf));
            assertEquals(resumed, store.shotSince());
            assertEquals(tree.toString(), store.prefs.getString("tree", null));
            assertEquals(0, media.queries);
            assertTrue(grid.entries.isEmpty());
            assertNull(shelf.quick());
            assertNull(store.latest());
        } finally {
            shelf.close();
        }
    }

    @Test public void samsungSwitchSkipsCapturesWhileOffInSameSession() throws Exception {
        exerciseSamsungSwitch(false);
    }

    @Test public void samsungSwitchSkipsCapturesWhileOffAcrossSessions() throws Exception {
        exerciseSamsungSwitch(true);
    }

    private void exerciseSamsungSwitch(boolean reopen) throws Exception {
        Ime ime = Robolectric.buildService(Ime.class).get();
        PublishingShots source = prepareShots(ime);
        source.row = 84;
        ClipStore store = new ClipStore(ime);
        Grid grid = grid(store);
        android.content.SharedPreferences samsung = store.settings[0];
        samsung.edit().putBoolean(ClipStore.SAMSUNG_SHOTS, true).apply();
        ClipShelf first = new ClipShelf(ime, () -> {});
        try {
            idle(350);
            waitFor(() -> !scanning(first) && grid.entries.size() == 1 && first.quick() != null);
            int count = source.queries;
            samsung.edit().putBoolean(ClipStore.SAMSUNG_SHOTS, false).apply();
            idle(350);
            assertEquals(ClipStatus.OFF, first.screenshotStatus());
            assertEquals(0, store.shotSince());
            assertNull(first.quick());
            if (reopen) first.close();

            source.taken = System.currentTimeMillis();
            source.row = 85;
            idle(16000);
            assertEquals(count, source.queries);
            waitFor(() -> System.currentTimeMillis() > source.taken);
            samsung.edit().putBoolean(ClipStore.SAMSUNG_SHOTS, true).apply();
            ClipShelf active = reopen ? new ClipShelf(ime, () -> {}) : first;
            try {
                idle(350);
                assertTrue(store.shotSince() > source.taken);
                waitFor(() -> source.queries > count && !scanning(active));
                assertEquals(1, grid.entries.size());
                assertNull(store.latest());
                assertNull(active.quick());

                source.taken = System.currentTimeMillis();
                source.row = 86;
                active.clipboardOpened();
                idle(350);
                waitFor(() -> grid.entries.size() == 2 && active.quick() != null);
                assertEquals(86, store.prefs.getLong("lastMediaId", 0));
                assertEquals(store.uri(store.latest()).toString(), grid.entries.get(1).getAsString("clip_uri"));
            } finally {
                if (reopen) active.close();
            }
        } finally {
            first.close();
        }
    }

    @Test public void screenshotButtonRecoversFromCredentialSettingOff() throws Exception {
        exerciseScreenshotButton(0, false);
    }

    @Test public void screenshotButtonRecoversFromDeviceSettingAndLocalOptOut() throws Exception {
        exerciseScreenshotButton(1, true);
    }

    private void exerciseScreenshotButton(int storage, boolean localOff) throws Exception {
        Ime ime = Robolectric.buildService(Ime.class).get();
        PublishingShots source = prepareShots(ime);
        source.row = 81;
        ClipStore store = new ClipStore(ime);
        Grid grid = grid(store);
        // Keep the old start time from prepareShots. Reusing it would import the old row.
        store.settings[storage].edit().putBoolean(ClipStore.SAMSUNG_SHOTS, false).apply();
        if (localOff) store.prefs.edit().putBoolean("shotsOff", true).apply();
        android.app.Activity host = Robolectric.buildActivity(android.app.Activity.class).setup().get();
        View title = new android.widget.TextView(host);
        host.setContentView(title);
        ClipShelf shelf = new ClipShelf(ime, () -> {});
        try {
            assertTrue(shelf.open(title));
            android.app.Dialog dialog = org.robolectric.shadows.ShadowDialog.getLatestDialog();
            View panel = dialog.getWindow().getDecorView();
            String toggle = ClipShelf.text("Screenshots automatisch erkennen", "Detect screenshots automatically");
            idle(500);
            assertTrue(store.canReadPhotos());
            assertFalse(store.settings[storage].getBoolean(ClipStore.SAMSUNG_SHOTS, true));
            assertEquals(localOff, store.prefs.getBoolean("shotsOff", false));
            assertTrue((dialog.getWindow().getAttributes().flags
                    & android.view.WindowManager.LayoutParams.FLAG_SECURE) != 0);
            assertEquals(0, store.shotSince());
            assertEquals(0, source.queries);
            assertNotNull(find(panel, toggle + ClipShelf.text(" · Aus", " · Off")));

            long tap = System.currentTimeMillis();
            assertTrue(find(panel, toggle).performClick());
            idle(350);
            assertTrue("An explicit tap with photo access must enable detection", store.shotSince() >= tap);
            assertTrue(store.settings[0].getBoolean(ClipStore.SAMSUNG_SHOTS, false));
            assertTrue(store.settings[storage].getBoolean(ClipStore.SAMSUNG_SHOTS, false));
            assertFalse(store.prefs.contains("shotsOff"));
            assertNotNull(find(panel, toggle + ClipShelf.text(" · An", " · On")));
            waitFor(() -> source.queries > 0 && !scanning(shelf));
            assertTrue(grid.entries.isEmpty());
            assertNull(store.latest());

            source.taken = System.currentTimeMillis();
            source.row = 82;
            shelf.clipboardOpened();
            idle(350);
            waitFor(() -> grid.entries.size() == 1 && shelf.quick() != null);
            assertEquals(82, store.prefs.getLong("lastMediaId", 0));
            assertTrue(find(panel, toggle).performClick());
            idle(250);
            assertFalse(store.settings[0].getBoolean(ClipStore.SAMSUNG_SHOTS, true));
            assertEquals(0, store.shotSince());
            assertNull(shelf.quick());
            int count = source.queries;
            source.row = 83;
            source.taken = System.currentTimeMillis();
            idle(16000);
            assertEquals(count, source.queries);
            assertEquals(1, grid.entries.size());

            // A new session must keep the opt-out. Re-enabling must ignore row 83 too.
            shelf.close();
            ClipShelf reopened = new ClipShelf(ime, () -> {});
            try {
                assertTrue(reopened.open(title));
                idle(500);
                assertEquals(0, store.shotSince());
                assertEquals(count, source.queries);
                View settings = org.robolectric.shadows.ShadowDialog.getLatestDialog().getWindow().getDecorView();
                waitFor(() -> System.currentTimeMillis() > source.taken);
                assertTrue(find(settings, toggle).performClick());
                idle(350);
                assertTrue(store.shotSince() > source.taken);
                waitFor(() -> source.queries > count && !scanning(reopened));
                assertEquals(1, grid.entries.size());
                assertNull(reopened.quick());
            } finally {
                reopened.close();
            }
        } finally {
            shelf.close();
            host.finish();
        }
    }

    private View disabledScreenshotButton(ClipShelf shelf, android.app.Activity host, int code) {
        View title = new android.widget.TextView(host);
        host.setContentView(title);
        idle(350);
        assertEquals(0, shelf.store.shotSince());
        assertTrue(shelf.open(title));
        View panel = org.robolectric.shadows.ShadowDialog.getLatestDialog().getWindow().getDecorView();
        assertNotNull(find(panel, "HB-CL-" + code));
        assertNull(find(panel, "HB-CL-306"));
        String toggle = ClipShelf.text("Screenshots automatisch erkennen", "Detect screenshots automatically");
        View button = find(panel, toggle + ClipShelf.text(" · Aus", " · Off"));
        assertNotNull(button);
        return button;
    }

    @Test public void zeroMediaStartNeedsAnExplicitTapEvenWithFullAccess() throws Exception {
        Ime ime = Robolectric.buildService(Ime.class).get();
        PublishingShots media = prepareShots(ime);
        new ClipStore(ime).prefs.edit().putLong("mediaSince", 0).apply();
        activateMediaFromPanel(ime, media, 311);
    }

    @Test public void samsungOnAloneDoesNotOverrideLocalOptOut() throws Exception {
        Ime ime = Robolectric.buildService(Ime.class).get();
        PublishingShots media = prepareShots(ime);
        ClipStore store = new ClipStore(ime);
        store.disableScreenshots();
        store.settings[0].edit().putBoolean(ClipStore.SAMSUNG_SHOTS, true).apply();
        activateMediaFromPanel(ime, media, 307);
    }

    @Test public void explicitTapReconcilesConflictingSamsungSettingsInBothDirections() throws Exception {
        Ime ime = Robolectric.buildService(Ime.class).get();
        PublishingShots media = prepareShots(ime);
        ClipStore store = new ClipStore(ime);
        assertNotSame(store.settings[0], store.settings[1]);
        for (boolean[] enabled : new boolean[][]{{true, false}, {false, true}, {false, false}}) {
            store.settings[0].edit().putBoolean(ClipStore.SAMSUNG_SHOTS, enabled[0]).apply();
            store.settings[1].edit().putBoolean(ClipStore.SAMSUNG_SHOTS, enabled[1]).apply();
            assertFalse(store.screenshotsAllowed());
            activateMediaFromPanel(ime, media, 307);
            assertTrue(store.settings[1].getBoolean(ClipStore.SAMSUNG_SHOTS, false));
        }
    }

    private void activateMediaFromPanel(Ime ime, PublishingShots media, int code) throws Exception {
        int count = media.queries;
        media.row = 87;
        android.app.Activity host = Robolectric.buildActivity(android.app.Activity.class).setup().get();
        ClipShelf shelf = new ClipShelf(ime, () -> {});
        try {
            View button = disabledScreenshotButton(shelf, host, code);
            assertTrue(shelf.store.canReadPhotos());
            assertEquals(count, media.queries);
            long tap = System.currentTimeMillis();
            assertTrue(button.performClick());
            idle(350);
            ClipStore persisted = new ClipStore(ime);
            assertTrue(persisted.shotSince() >= tap);
            assertTrue(persisted.settings[0].getBoolean(ClipStore.SAMSUNG_SHOTS, false));
            assertFalse(persisted.prefs.contains("shotsOff"));
            waitFor(() -> media.queries > count && !scanning(shelf));
            assertNull(persisted.latest());
        } finally {
            shelf.close();
            host.finish();
        }
    }

    private android.content.Intent launchFolderPicker(View button) {
        assertTrue(button.performClick());
        android.content.Intent intent = shadowOf(RuntimeEnvironment.getApplication()).getNextStartedActivity();
        assertNotNull(intent);
        assertEquals(ClipPicker.class.getName(), intent.getComponent().getClassName());
        return intent;
    }

    @Config(sdk = 35)
    @Test public void selectedPhotosAloneAreDistinctFromNoPhotoAccess() throws Exception {
        Ime ime = Robolectric.buildService(Ime.class).get();
        PublishingShots media = prepareShots(ime);
        shadowOf(RuntimeEnvironment.getApplication()).denyPermissions(android.Manifest.permission.READ_MEDIA_IMAGES);
        shadowOf(RuntimeEnvironment.getApplication()).grantPermissions("android.permission.READ_MEDIA_VISUAL_USER_SELECTED");
        android.app.Activity host = Robolectric.buildActivity(android.app.Activity.class).setup().get();
        ClipShelf shelf = new ClipShelf(ime, () -> {});
        try {
            View button = disabledScreenshotButton(shelf, host, 310);
            assertFalse(shelf.store.canReadPhotos());
            launchFolderPicker(button);
            assertEquals(0, media.queries);
        } finally {
            shelf.close();
            host.finish();
        }
    }

    @Test public void deniedMediaQueryDoesNotReportALostFolderAndRecovers() throws Exception {
        Ime ime = Robolectric.buildService(Ime.class).get();
        PublishingShots media = prepareShots(ime);
        media.denied = true;
        ClipShelf shelf = new ClipShelf(ime, () -> {});
        Grid grid = grid(shelf.store);
        try {
            idle(350);
            waitFor(() -> media.queries > 0 && !scanning(shelf));
            assertEquals(312, shelf.screenshotStatus().code);
            assertTrue(grid.entries.isEmpty());
            assertFalse(shelf.store.prefs.contains("tree"));
            media.denied = false;
            media.row = 88;
            shelf.clipboardOpened();
            idle(350);
            waitFor(() -> grid.entries.size() == 1 && shelf.quick() != null);
            assertEquals(ClipStatus.SUBMITTED, shelf.screenshotStatus());
        } finally {
            shelf.close();
        }
    }

    @Test public void deniedFolderQueryStopsDetectionEvenWithPersistedReadGrant() throws Exception {
        Ime ime = Robolectric.buildService(Ime.class).get();
        PublishingShots media = prepareShots(ime);
        ClipStore store = new ClipStore(ime);
        Uri tree = grantFolder(store, System.currentTimeMillis() - 15000);
        FolderShots folder = Robolectric.setupContentProvider(FolderShots.class, tree.getAuthority());
        folder.denied = true;
        assertTrue(store.shotSince() > 0);
        android.app.Activity host = Robolectric.buildActivity(android.app.Activity.class).setup().get();
        ClipShelf shelf = new ClipShelf(ime, () -> {});
        try {
            idle(350);
            waitFor(() -> folder.queries > 0 && store.shotSince() == 0);
            assertEquals(tree, ime.getContentResolver().getPersistedUriPermissions().get(0).getUri());
            shelf.clipboardOpened();
            idle(31000);
            assertEquals(1, folder.queries);
            assertTrue(store.canReadPhotos());
            launchFolderPicker(disabledScreenshotButton(shelf, host, 301));
            assertEquals(0, store.shotSince());
            assertEquals(tree.toString(), store.prefs.getString("tree", null));
            assertFalse(store.prefs.contains("mediaSince"));
            assertEquals(0, media.queries);
        } finally {
            shelf.close();
            host.finish();
        }
    }

    @Test public void revokedFolderRequiresReselectionEvenWithFullPhotoAccess() throws Exception {
        Ime ime = Robolectric.buildService(Ime.class).get();
        PublishingShots media = prepareShots(ime);
        ClipStore store = new ClipStore(ime);
        Uri tree = grantFolder(store, System.currentTimeMillis() - 15000);
        Shots source = Robolectric.setupContentProvider(Shots.class, tree.getAuthority());
        source.png = new File(sample(store).getPath());
        assertTrue(store.shotSince() > 0);
        ime.getContentResolver().releasePersistableUriPermission(tree, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION);
        assertTrue(ime.getContentResolver().getPersistedUriPermissions().isEmpty());
        android.app.Activity host = Robolectric.buildActivity(android.app.Activity.class).setup().get();
        ClipShelf shelf = new ClipShelf(ime, () -> {});
        try {
            View button = disabledScreenshotButton(shelf, host, 301);
            assertTrue(store.canReadPhotos());
            android.content.Intent intent = launchFolderPicker(button);
            assertEquals(0, store.shotSince());
            assertEquals(tree.toString(), store.prefs.getString("tree", null));
            assertFalse(store.prefs.contains("mediaSince"));
            assertEquals(0, media.queries);

            ClipPicker picker = Robolectric.buildActivity(ClipPicker.class, intent).create().get();
            long tap = System.currentTimeMillis();
            picker.onActivityResult(1, android.app.Activity.RESULT_OK, folderResult(tree));
            idle(350);
            assertTrue(store.shotSince() >= tap);
            waitFor(() -> !scanning(shelf));
            assertEquals(tree.toString(), store.prefs.getString("tree", null));
            assertFalse(store.prefs.contains("mediaSince"));
            assertEquals(0, media.queries);
            assertNull(store.latest());
        } finally {
            shelf.close();
            host.finish();
        }
    }

    @Test public void enablingAgainPreservesThePreviouslySelectedFolderAndSeparateHistoryPreferences() throws Exception {
        Ime ime = Robolectric.buildService(Ime.class).get();
        PublishingShots media = prepareShots(ime);
        ClipStore store = new ClipStore(ime);
        Uri tree = grantFolder(store, System.currentTimeMillis() - 15000);
        Shots source = Robolectric.setupContentProvider(Shots.class, tree.getAuthority());
        source.png = new File(sample(store).getPath());
        store.prefs.edit().putBoolean("nativeHistory", false).apply();
        store.settings[0].edit().putBoolean(ClipStore.SAMSUNG_SHOTS, false).apply();
        android.app.Activity host = Robolectric.buildActivity(android.app.Activity.class).setup().get();
        View title = new android.widget.TextView(host);
        host.setContentView(title);
        ClipShelf shelf = new ClipShelf(ime, () -> {});
        try {
            assertTrue(shelf.open(title));
            View panel = org.robolectric.shadows.ShadowDialog.getLatestDialog().getWindow().getDecorView();
            String toggle = ClipShelf.text("Screenshots automatisch erkennen", "Detect screenshots automatically");
            long tap = System.currentTimeMillis();
            assertTrue(find(panel, toggle).performClick());
            idle(350);
            assertTrue(store.shotSince() >= tap);
            waitFor(() -> !scanning(shelf));
            assertEquals(tree.toString(), store.prefs.getString("tree", null));
            assertEquals(0, media.queries);
            assertFalse(store.prefs.contains("mediaSince"));
            assertNull(store.latest());
            assertFalse(store.nativeHistory());
            assertEquals(0, store.since());
            store.settings[0].edit().putBoolean(ClipStore.SAMSUNG_SHOTS, false).apply();
            idle(350);
            assertEquals(0, store.shotSince());
            assertNotNull(find(panel, toggle + ClipShelf.text(" · Aus", " · Off")));
        } finally {
            shelf.close();
            host.finish();
        }
    }

    @Test public void managedClipboardRestrictionsRemainInForce() {
        assertFalse(ClipStore.locked(null));
        for (String key : new String[]{"disableClipboard", "disableAllToolbarItems"}) {
            android.os.Bundle restrictions = new android.os.Bundle();
            android.os.Bundle rule = new android.os.Bundle();
            rule.putBoolean("grayout", true);
            restrictions.putBundle(key, rule);
            assertTrue(ClipStore.locked(restrictions));
            rule.putBoolean("grayout", false);
            assertFalse(ClipStore.locked(restrictions));
        }
    }

    private android.content.Intent folderResult(Uri tree) {
        return new android.content.Intent().setData(tree)
                .addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
                        | android.content.Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
    }

    @Test public void onlySuccessfulLocalFolderSelectionMayEnableScreenshots() throws Exception {
        ClipStore store = new ClipStore(RuntimeEnvironment.getApplication());
        store.settings[0].edit().putBoolean(ClipStore.SAMSUNG_SHOTS, false).apply();
        store.prefs.edit().putBoolean("shotsOff", true).putBoolean("nativeHistory", false).apply();
        shadowOf(RuntimeEnvironment.getApplication()).denyPermissions(android.Manifest.permission.READ_MEDIA_IMAGES);
        Uri tree = screenshotFolder();
        android.content.Intent result = folderResult(tree);
        ClipPicker picker = Robolectric.buildActivity(ClipPicker.class).create().get();
        picker.onActivityResult(1, android.app.Activity.RESULT_CANCELED, result);
        assertFalse(store.screenshotsAllowed());
        assertTrue(store.prefs.getBoolean("shotsOff", false));
        assertFalse(store.prefs.contains("tree"));
        picker = Robolectric.buildActivity(ClipPicker.class).create().get();
        picker.onActivityResult(1, android.app.Activity.RESULT_OK, new android.content.Intent().setData(tree));
        assertFalse(store.screenshotsAllowed());
        assertFalse(store.prefs.contains("tree"));
        picker = Robolectric.buildActivity(ClipPicker.class).create().get();
        long tap = System.currentTimeMillis();
        picker.onActivityResult(1, android.app.Activity.RESULT_OK, result);
        assertEquals(tree.toString(), store.prefs.getString("tree", null));
        assertTrue(store.shotSince() >= tap);
        assertTrue(store.settings[0].getBoolean(ClipStore.SAMSUNG_SHOTS, false));
        assertFalse(store.prefs.contains("mediaSince"));
        assertFalse(store.nativeHistory());
        assertEquals(0, store.since());
    }

    public static class MediaShots extends Shots {
        volatile int queries, opens;
        long now = System.currentTimeMillis();
        @Override public android.database.Cursor query(Uri uri, String[] columns, android.os.Bundle args,
                                                        android.os.CancellationSignal cancellation) {
            queries++;
            assertEquals("/external_primary/images/media", uri.getPath());
            String filter = args.getString(android.content.ContentResolver.QUERY_ARG_SQL_SELECTION);
            assertTrue(filter.contains("relative_path IN (") && filter.contains("is_pending = 0"));
            assertTrue(filter.contains("date_added >= ?") && filter.contains("is_trashed = 0"));
            assertEquals(12, args.getInt(android.content.ContentResolver.QUERY_ARG_LIMIT));
            String[] dirs = args.getStringArray(android.content.ContentResolver.QUERY_ARG_SQL_SELECTION_ARGS);
            assertTrue(java.util.Arrays.asList(dirs).contains("DCIM/Screenshots/"));
            assertTrue(java.util.Arrays.asList(dirs).contains("Pictures/Screenshots/"));
            android.database.MatrixCursor result = new android.database.MatrixCursor(columns);
            long added = now / 1000;
            String folder = "DCIM/Screenshots/";
            // Simulate a provider returning unfiltered rows and an in-progress write.
            result.addRow(new Object[]{3, "DCIM/Camera/", "image/png", added, now, 12, 0, 0});
            result.addRow(new Object[]{4, folder, "image/png", added, now, 12, 0, 1});
            result.addRow(new Object[]{5, folder, "image/png", added, now, 12, 1, 0});
            result.addRow(new Object[]{6, folder, "image/png", added, now, 0, 0, 0});
            result.addRow(new Object[]{7, folder, "image/png", added - 500, now - 500000, 12, 0, 0});
            result.addRow(new Object[]{8, folder, "image/png", added, now - 500000, 12, 0, 0});
            result.addRow(new Object[]{9, folder, "image/png", added, now - 1000, 12, 0, 0});
            result.addRow(new Object[]{10, "Pictures/Screenshots/", "image/png", added, now - 3000, 12, 0, 0});
            return result;
        }
        @Override public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
            assertEquals("/external_primary/images/media/9", uri.getPath());
            opens++;
            return ParcelFileDescriptor.open(png, ParcelFileDescriptor.MODE_READ_ONLY);
        }
    }

    @Test public void existingPhotoAccessUsesOnlyFreshScreenshotsAndStopsCleanly() throws Exception {
        Ime ime = Robolectric.buildService(Ime.class).get();
        ime.editor.inputType = InputType.TYPE_CLASS_TEXT;
        ime.editor.contentMimeTypes = new String[]{"image/png"};
        ime.connection = new BaseInputConnection(new View(ime), false);
        ClipStore store = new ClipStore(ime);
        Grid grid = grid(store);
        Robolectric.setupContentProvider(ClipProvider.class, store.app.getPackageName() + ".hb.clipimages");
        MediaShots source = Robolectric.setupContentProvider(MediaShots.class, "media");
        source.png = new File(sample(store).getPath());
        shadowOf(RuntimeEnvironment.getApplication()).grantPermissions(android.Manifest.permission.READ_MEDIA_IMAGES);
        store.startMedia();
        assertTrue(store.shotSince() > 0);
        assertFalse(store.prefs.contains("tree"));
        store.prefs.edit().putLong("mediaSince", source.now - 10000).apply();
        ClipShelf shelf = new ClipShelf(ime, () -> {});
        try {
            shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(350));
            waitFor(() -> grid.entries.size() == 1 && shelf.quick() != null);
            File file = store.latest();
            assertEquals(store.uri(file).toString(), grid.entries.get(0).getAsString("clip_uri"));
            assertEquals(1, source.opens);
            assertTrue(store.list().isEmpty());
            ClipScreens screens = org.robolectric.util.ReflectionHelpers.getField(shelf, "screens");
            assertFalse(screens.newest());
            assertEquals(1, source.opens);
            assertEquals(1, grid.entries.size());
            store.settings[0].edit().putBoolean(ClipStore.SAMSUNG_SHOTS, false).apply();
            shadowOf(Looper.getMainLooper()).idle();
            assertNull(shelf.quick());
            assertEquals(ClipStatus.OFF, shelf.screenshotStatus());
            assertNull(store.latest());
            assertNull(store.find(store.uri(file)));
            int count = source.queries;
            shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofSeconds(31));
            assertEquals(count, source.queries);
        } finally {
            shelf.close();
        }
        store.settings[0].edit().remove(ClipStore.SAMSUNG_SHOTS).apply();
        shadowOf(RuntimeEnvironment.getApplication()).denyPermissions(android.Manifest.permission.READ_MEDIA_IMAGES);
        assertEquals(0, store.shotSince());
        int count = source.queries;
        ClipShelf denied = new ClipShelf(ime, () -> {});
        shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofSeconds(31));
        denied.close();
        assertEquals(count, source.queries);
        shadowOf(RuntimeEnvironment.getApplication()).grantPermissions(android.Manifest.permission.READ_MEDIA_IMAGES);
        ClipPicker.disable(store);
        store.startMedia();
        assertEquals(0, store.shotSince());
        assertEquals(1, grid.entries.size());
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

    @Test public void auditScopeOnReactivation() throws Exception {
        Ime ime = Robolectric.buildService(Ime.class).get();
        PublishingShots media = prepareShots(ime);
        ClipStore store = new ClipStore(ime);
        Uri tree = grantFolder(store, System.currentTimeMillis() - 15000);
        Shots source = Robolectric.setupContentProvider(Shots.class, tree.getAuthority());
        source.png = new File(sample(store).getPath());
        android.app.Activity host = Robolectric.buildActivity(android.app.Activity.class).setup().get();
        View title = new android.widget.TextView(host);
        host.setContentView(title);
        ClipShelf shelf = new ClipShelf(ime, () -> {});
        try {
            assertTrue(shelf.open(title));
            View panel = org.robolectric.shadows.ShadowDialog.getLatestDialog().getWindow().getDecorView();
            String toggle = ClipShelf.text("Screenshots automatisch erkennen", "Detect screenshots automatically");
            idle(160);
            waitFor(() -> !scanning(shelf));
            assertTrue(store.shotSince()>0);
            assertEquals(0,media.queries);
            assertTrue(find(panel, toggle).performClick());
            idle(160);
            assertEquals(0,store.shotSince());
            assertTrue(store.folderOnly());
            assertFalse(store.hasFolderGrant(tree));
            android.content.Intent intent = launchFolderPicker(find(panel, toggle));
            ClipPicker picker = Robolectric.buildActivity(ClipPicker.class, intent).create().get();
            picker.onActivityResult(1, android.app.Activity.RESULT_CANCELED, null);
            idle(350);
            drainClipboardWorker();
            ClipStore again = new ClipStore(ime);
            assertFalse(again.enableScreenshots(null));
            assertEquals(0, again.shotSince());
            assertFalse(again.prefs.contains("mediaSince"));
            assertEquals("Scope widened to MediaStore", 0, media.queries);
        } finally {
            shelf.close();
            host.finish();
        }
    }

    private Uri putCopy(ClipStore store) throws Exception {
        Uri image = android.provider.DocumentsContract.buildDocumentUri("synthetic.images", "primary:DCIM/Screenshots/new.png");
        ClipboardManager clipboard = store.app.getSystemService(ClipboardManager.class);
        clipboard.setPrimaryClip(new ClipData("synthetic", new String[]{"image/png"}, new ClipData.Item(image)));
        org.robolectric.util.ReflectionHelpers.callInstanceMethod(clipboard.getPrimaryClipDescription(), "setTimestamp",
            org.robolectric.util.ReflectionHelpers.ClassParameter.from(long.class, System.currentTimeMillis()-100));
        return image;
    }
    private Object currentProbe() {
        ClipboardImages session = org.robolectric.util.ReflectionHelpers.getStaticField(ClipboardImages.class, "active");
        return org.robolectric.util.ReflectionHelpers.getField(session, "probe");
    }

    @Test public void auditPausedImageRemainsCurrent() throws Exception {
        android.app.Activity host = Robolectric.buildActivity(android.app.Activity.class).setup().get();
        Ime ime = Robolectric.buildService(Ime.class).get();
        ime.editor.inputType = InputType.TYPE_CLASS_TEXT;
        ime.connection = new BaseInputConnection(new View(ime), false);
        ClipStore store = new ClipStore(ime);
        Grid grid = grid(store);
        Shots source = Robolectric.setupContentProvider(Shots.class, "synthetic.images");
        source.png = new File(sample(store).getPath());
        View title = new android.widget.TextView(host);
        host.setContentView(title);
        ClipShelf shelf = new ClipShelf(ime, () -> {});
        try {
            assertTrue(shelf.open(title));
            View panel = org.robolectric.shadows.ShadowDialog.getLatestDialog().getWindow().getDecorView();
            String toggle = ClipShelf.text("Samsung-Zwischenablage", "Samsung clipboard");
            assertTrue(find(panel, toggle).performClick());
            assertFalse(store.nativeHistory());
            idle(500);
            putCopy(store);
            idle(500);
            assertTrue(grid.entries.isEmpty());
            assertTrue(find(panel, toggle).performClick());
            assertTrue(store.nativeHistory());
        } finally {shelf.close();host.finish();}
        ime.connection = new BaseInputConnection(new View(ime), false);
        ClipboardImages.watch(ime, ClipboardImages::update);
        try {
            ClipboardImages.update(ime);
            waitFor(() -> currentProbe()==null);
            drainClipboardWorker();
            assertTrue("native history must not backfill disabled interval", grid.entries.isEmpty());
            // The mock wall clock does not advance with the looper on all SDKs.
            long boundary = store.prefs.getLong("nativeSince", 0);
            assertTrue(boundary > 0);
            assertFalse(store.acceptsNative(boundary));
            store.prefs.edit().putLong("nativeSince", System.currentTimeMillis() - 500).apply();
            ClipboardImages.stop(ime);
            putCopy(store);
            ClipboardImages.watch(ime, ClipboardImages::update);
            ClipboardImages.update(ime);
            waitFor(() -> grid.entries.size() == 1);
        } finally { ClipboardImages.stop(ime); }
    }

    @Test public void auditResumeSameEditor() throws Exception {
        android.app.Activity host = Robolectric.buildActivity(android.app.Activity.class).setup().get();
        WindowIme ime = Robolectric.buildService(WindowIme.class).get();
        ime.window = new android.app.Dialog(host);
        ime.apk = resources(host);
        ime.window.show();
        PublishingShots media = prepareShots(ime);
        Grid grid = grid(new ClipStore(ime));
        try {
            ClipboardImages.watch(ime, ClipboardImages::update);
            ClipboardImages.update(ime);
            ClipShelf session = activeShelf();
            idle(350);
            waitFor(() -> !scanning(session));
            ClipScreens screens = org.robolectric.util.ReflectionHelpers.getField(session, "screens");
            android.database.ContentObserver observer = org.robolectric.util.ReflectionHelpers.getField(screens, "observer");
            int before = media.queries;
            ime.shown = false;
            media.row = 88;
            observer.onChange(false);
            idle(3100);
            assertEquals(before, media.queries);
            ime.shown = true;
            ClipboardImages.resumeIfNeeded(ime);
            ClipboardImages.update(ime);
            idle(100);
            drainClipboardWorker();
            idle(100);
            assertSame(session, activeShelf());
            int onReturn = grid.entries.size();
            session.clipboardOpened();
            idle(32);
            waitFor(() -> grid.entries.size() == 1);
            assertEquals("Visible session should catch up before opening history", 1, onReturn);
        } finally { ClipboardImages.stop(ime); ime.window.dismiss(); host.finish(); }
    }

    public static class AsyncMime extends Shots {
        java.util.concurrent.CountDownLatch started = new java.util.concurrent.CountDownLatch(1);
        java.util.concurrent.CountDownLatch resume = new java.util.concurrent.CountDownLatch(1);
        @Override public String getType(Uri uri) {
            started.countDown();
            try { resume.await(5, java.util.concurrent.TimeUnit.SECONDS); } catch (InterruptedException e) {throw new AssertionError();}
            return "image/png";
        }
    }

    @Test public void auditTypeFinishesWhileHidden() throws Exception {
        android.app.Activity host = Robolectric.buildActivity(android.app.Activity.class).setup().get();
        WindowIme ime = Robolectric.buildService(WindowIme.class).get();
        ime.window = new android.app.Dialog(host); ime.apk = resources(host); ime.window.show();
        ime.editor.inputType = InputType.TYPE_CLASS_TEXT;
        ime.connection = new BaseInputConnection(new View(ime), false);
        ClipStore store = new ClipStore(ime);
        Grid grid = grid(store);
        AsyncMime source = Robolectric.setupContentProvider(AsyncMime.class, "synthetic.images");
        source.png = new File(sample(store).getPath());
        putCopy(store);
        try {
            ClipboardImages.watch(ime, ClipboardImages::update);
            ClipboardImages.update(ime);
            assertTrue(source.started.await(2, java.util.concurrent.TimeUnit.SECONDS));
            assertNotNull(currentProbe());
            ime.shown = false;
            source.resume.countDown();
            waitFor(() -> currentProbe()==null);
            idle(40);
            assertTrue(grid.entries.isEmpty());
            ime.shown = true;
            ClipboardImages.resumeIfNeeded(ime);
            ClipboardImages.update(ime);
            // Await the worker before advancing past the provider timeout.
            waitFor(() -> !grid.entries.isEmpty());
            drainClipboardWorker();
            assertEquals("copy lost if MIME returns while hidden", 1, grid.entries.size());
        } finally {source.resume.countDown(); ClipboardImages.stop(ime);ime.window.dismiss();host.finish();}
    }

    @Test public void auditSameEditorRestart() throws Exception {
        checkEditorRestart(false);
    }

    @Test public void equivalentParceledEditorKeepsOnlyTheAttachedScreenshot() throws Exception {
        checkEditorRestart(true);
    }

    @Test public void copiedPreviewSurvivesOnlyAnUnchangedVerifiedClipAtRestart() throws Exception {
        android.app.Activity host = Robolectric.buildActivity(android.app.Activity.class).setup().get();
        WindowIme ime = Robolectric.buildService(WindowIme.class).get();
        ime.window = new android.app.Dialog(host, android.R.style.Theme_Material_Light_NoActionBar_Fullscreen);
        ime.apk = resources(host);
        ime.editor.inputType = InputType.TYPE_CLASS_TEXT;
        ime.editor.packageName = "synthetic.chat";
        ime.editor.fieldId = 1234;
        ime.connection = new BaseInputConnection(new View(host), false);
        FrameLayout root = new FrameLayout(host);
        FrameLayout header = new FrameLayout(host);
        header.setId(ime.apk.getIdentifier("layout_header", "id", ime.getPackageName()));
        LinearLayout tools = new LinearLayout(host);
        tools.setId(ime.apk.getIdentifier("layout_toolbar", "id", ime.getPackageName()));
        FrameLayout slot = clipboardSlot(tools, ime.apk);
        header.addView(tools, -1, -1);
        root.addView(header, -1, 48);
        ime.window.setContentView(root);
        ime.window.show();
        ClipStore store = new ClipStore(ime);
        Shots source = Robolectric.setupContentProvider(Shots.class, "synthetic.images");
        source.png = new File(sample(store).getPath());
        Grid grid = grid(store);
        try {
            putCopy(store);
            LocalSuggestions.start(ime);
            idle(100);
            ImageView tile = preview(slot);
            waitFor(() -> grid.entries.size() == 1);
            ime.editor = parcel(ime.editor);
            LocalSuggestions.begin(ime, ime.editor, true);
            LocalSuggestions.start(ime);
            idle(64);
            assertSame(tile, preview(slot));
            // Simulate a missed listener callback, then replace the image before restart.
            ClipboardManager clipboard = store.app.getSystemService(ClipboardManager.class);
            ClipboardImages session = org.robolectric.util.ReflectionHelpers.getStaticField(ClipboardImages.class, "active");
            clipboard.removePrimaryClipChangedListener(session);
            clipboard.setPrimaryClip(ClipData.newPlainText("test", "new text"));
            ime.editor = parcel(ime.editor);
            LocalSuggestions.begin(ime, ime.editor, true);
            assertNull(tile.getParent());
            LocalSuggestions.start(ime);
            idle(64);
            drainClipboardWorker();
            assertEquals(1, slot.getChildCount());
            assertEquals(1, grid.entries.size());
        } finally {
            LocalSuggestions.clear(ime);
            ime.window.dismiss();
            host.finish();
        }
    }

    private EditorInfo parcel(EditorInfo editor) {
        android.os.Parcel data = android.os.Parcel.obtain();
        try {
            editor.writeToParcel(data, 0);
            data.setDataPosition(0);
            return EditorInfo.CREATOR.createFromParcel(data);
        } finally { data.recycle(); }
    }

    private void checkEditorRestart(boolean recreate) throws Exception {
        android.app.Activity host = Robolectric.buildActivity(android.app.Activity.class).setup().get();
        WindowIme ime = Robolectric.buildService(WindowIme.class).get();
        ime.window = new android.app.Dialog(host, android.R.style.Theme_Material_Light_NoActionBar_Fullscreen);
        ime.apk = resources(host);
        PublishingShots media = prepareShots(ime);
        media.row = 39;
        if (recreate) {
            ime.editor.packageName = "synthetic.chat";
            ime.editor.fieldId = 1234;
        }
        Grid grid = grid(new ClipStore(ime));
        FrameLayout root = new FrameLayout(host);
        FrameLayout header = new FrameLayout(host);
        header.setId(ime.apk.getIdentifier("layout_header", "id", ime.getPackageName()));
        LinearLayout tools = new LinearLayout(host);
        tools.setId(ime.apk.getIdentifier("layout_toolbar", "id", ime.getPackageName()));
        FrameLayout slot = clipboardSlot(tools, ime.apk);
        View glyph = slot.getChildAt(0);
        header.addView(tools,-1,-1);root.addView(header,-1, 48);
        ime.window.setContentView(root);ime.window.show();
        var blocked = new java.util.concurrent.CountDownLatch(1);
        var release = new java.util.concurrent.CountDownLatch(1);
        try {
            LocalSuggestions.start(ime);
            idle(350);
            waitFor(() -> grid.entries.size()==1);
            ImageView tile = preview(slot);
            assertEquals(View.INVISIBLE, glyph.getVisibility());
            assertTrue(ClipStore.run(() -> {
                blocked.countDown();
                try {release.await(5, java.util.concurrent.TimeUnit.SECONDS);} catch(InterruptedException e) {throw new AssertionError();}
            }));
            assertTrue(blocked.await(2, java.util.concurrent.TimeUnit.SECONDS));
            ClipShelf old = activeShelf();
            EditorInfo original = ime.editor;
            ime.editor = parcel(original);
            assertNotSame(original, ime.editor);
            if (recreate) {
                ime.editor.packageName = "synthetic.different";
                assertFalse(old.canRestart(ime.editor));
                ime.editor = parcel(original);
                ime.editor.fieldId++;
                assertFalse(old.canRestart(ime.editor));
                ime.editor = parcel(original);
                ime.editor.inputType |= InputType.TYPE_TEXT_VARIATION_PASSWORD;
                assertFalse(old.canRestart(ime.editor));
                ime.editor = parcel(original);
                ime.editor.imeOptions |= EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING;
                assertFalse(old.canRestart(ime.editor));
                ime.editor = parcel(original);
                ime.shown = false;
                assertFalse(old.canRestart(ime.editor));
                ime.shown = true;
                assertTrue(old.canRestart(ime.editor));
            } else {
                assertFalse("a replacement without field identity is ambiguous", old.canRestart(ime.editor));
                ime.editor = original;
            }
            Object image = tile.getDrawable();
            LocalSuggestions.begin(ime, ime.editor, true);
            LocalSuggestions.start(ime);
            idle(64);
            boolean gap = tile.getParent()==null && glyph.isShown() && slot.getChildCount()==1;
            release.countDown();
            ImageView after = preview(slot);
            assertSame(tile, after);
            assertSame(image, after.getDrawable());
            assertEquals(View.INVISIBLE, glyph.getVisibility());
            if (recreate) {
                assertNotSame(old, activeShelf());
                assertTrue(org.robolectric.util.ReflectionHelpers.<Boolean>getField(old, "closed"));
                assertSame(ime.editor, activeShelf().editor);
            }
            assertEquals(1, grid.entries.size());
            assertFalse("Same-field restart shows glyph instead of cached preview", gap);
            ime.connection = new BaseInputConnection(new View(ime), false);
            LocalSuggestions.begin(ime, ime.editor, true);
            assertNull(tile.getParent());
        } finally {release.countDown();LocalSuggestions.clear(ime);ime.window.dismiss();host.finish();}
    }

    public static class TwinShots extends Shots {
        long taken = System.currentTimeMillis() - 2300;
        int count = 1;
        @Override public android.database.Cursor query(Uri uri, String[] columns, String selection, String[] args, String sort) {
            android.database.MatrixCursor result = new android.database.MatrixCursor(columns);
            for (int i = count; i >= 1; i--) result.addRow(new Object[]{"primary:DCIM/Screenshots/shot"+i+".png", "image/png", taken, 20});
            return result;
        }
        @Override public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
            return ParcelFileDescriptor.open(png, ParcelFileDescriptor.MODE_READ_ONLY);
        }
    }

    @Test public void auditTwinDocuments() throws Exception {
        Ime ime = Robolectric.buildService(Ime.class).get();
        ime.editor.inputType = InputType.TYPE_CLASS_TEXT;
        ime.connection = new BaseInputConnection(new View(ime), false);
        ClipStore store = new ClipStore(ime);
        Grid grid = grid(store);
        Uri tree = grantFolder(store, System.currentTimeMillis() - 15000);
        TwinShots source = Robolectric.setupContentProvider(TwinShots.class, tree.getAuthority());
        source.png = new File(sample(store).getPath());
        ClipShelf shelf = new ClipShelf(ime, () -> {});
        try {
            drainClipboardWorker();
            ClipScreens screens = org.robolectric.util.ReflectionHelpers.getField(shelf, "screens");
            assertTrue(screens.newest());
            assertEquals(1, grid.entries.size());
            source.count = 2;
            assertTrue(screens.newest());
            assertFalse(screens.newest());
            assertEquals("both documents must be handed off precisely once", 2, grid.entries.size());
            source.count = 4;
            assertTrue(screens.newest());
            assertTrue(screens.newest());
            assertFalse(screens.newest());
            assertEquals(4, grid.entries.size());
            assertFalse(store.prefs.getStringSet("docSeen", java.util.Collections.emptySet()).toString().contains("shot"));
        } finally { shelf.close(); }
    }

    @Test public void auditPreviousUriAfterSecondShot() throws Exception {
        Ime ime = Robolectric.buildService(Ime.class).get();
        PublishingShots source = prepareShots(ime);
        ClipShelf shelf = new ClipShelf(ime, () -> {});
        Grid grid = grid(shelf.store);
        try {
            drainClipboardWorker();
            ClipScreens screens = org.robolectric.util.ReflectionHelpers.getField(shelf, "screens");
            source.row = 31;
            assertTrue(screens.newest());
            Uri first = Uri.parse(grid.entries.get(0).getAsString("clip_uri"));
            assertNotNull(shelf.store.find(first));
            source.row = 32;
            source.taken+=500;
            assertTrue(screens.newest());
            Uri second = Uri.parse(grid.entries.get(1).getAsString("clip_uri"));
            assertNotNull(shelf.store.find(second));
            assertNotNull("delayed first read", shelf.store.find(first));
            assertEquals(second, shelf.store.uri(shelf.store.latest()));
            assertTrue(shelf.store.list().isEmpty());
            source.row = 33;
            source.taken += 500;
            assertTrue(screens.newest());
            assertNull(shelf.store.find(first));
            assertNotNull(shelf.store.find(second));
            shelf.store.prefs.edit().putLong("previousUntil", System.currentTimeMillis() - 1).apply();
            assertNull(shelf.store.find(second));
            assertNotNull(shelf.store.latest());
            shelf.store.disableScreenshots();
            assertNull(shelf.store.latest());
        } finally { shelf.close(); }
    }

    @Test public void resumeAfterSilentOverlayWithoutDueScan() throws Exception {
        Ime ime = Robolectric.buildService(Ime.class).get();
        PublishingShots media = prepareShots(ime);
        Grid grid = grid(new ClipStore(ime));
        ClipboardImages.watch(ime, ClipboardImages::update);
        try {
            ClipboardImages.update(ime);
            ClipShelf session = activeShelf();
            for (int delay : new int[]{350, 800, 1700}) {
                idle(delay);
                waitFor(() -> !scanning(session));
            }
            for (int gap : new int[]{3100, 100}) {
                int before = media.queries;
                ime.shown = false;
                media.row++;
                media.taken += 100;
                if (gap == 100) ClipboardImages.resumeIfNeeded(ime);
                idle(gap);
                assertEquals(before, media.queries);
                ime.shown = true;
                for (int i = 0; i < 10; i++) ClipboardImages.resumeIfNeeded(ime);
                idle(1);
                waitFor(() -> !scanning(session) && grid.entries.size() == media.row);
                assertSame(session, activeShelf());
                assertEquals(before + 1, media.queries);
                idle(800);
                waitFor(() -> !scanning(session));
            }
        } finally { ClipboardImages.stop(ime); }
    }

    public static class BurstDocs extends TwinShots {
        volatile long[] offsets = {0};
        volatile int queries;
        @Override public android.database.Cursor query(Uri uri, String[] columns, String selection,
                                                       String[] args, String sort) {
            queries++;
            android.database.MatrixCursor result = new android.database.MatrixCursor(columns);
            long[] times = offsets;
            for (int i = times.length - 1; i >= 0; i--)
                result.addRow(new Object[]{"primary:DCIM/Screenshots/" + i + ".png", "image/png", taken + times[i], 20});
            return result;
        }
    }

    private BurstDocs prepareDocs(Ime ime) throws Exception {
        ime.editor.inputType = InputType.TYPE_CLASS_TEXT;
        ime.connection = new BaseInputConnection(new View(ime), false);
        ClipStore store = new ClipStore(ime);
        Uri tree = grantFolder(store, System.currentTimeMillis() - 15000);
        BurstDocs source = Robolectric.setupContentProvider(BurstDocs.class, tree.getAuthority());
        source.png = new File(sample(store).getPath());
        return source;
    }

    @Test public void folderCatchesSilentPublicationAndMediaWakeupWithoutReadingMedia() throws Exception {
        Ime ime = Robolectric.buildService(Ime.class).get();
        PublishingShots media = prepareShots(ime);
        BurstDocs docs = prepareDocs(ime);
        Grid grid = grid(new ClipStore(ime));
        ClipShelf shelf = new ClipShelf(ime, () -> {});
        try {
            idle(1);
            waitFor(() -> grid.entries.size() == 1 && !scanning(shelf));
            docs.offsets = new long[]{0, 100};
            idle(800);
            waitFor(() -> grid.entries.size() == 2 && !scanning(shelf));
            assertEquals(2, docs.queries);
            docs.offsets = new long[]{0, 100, 200};
            shelf.store.app.getContentResolver().notifyChange(android.provider.MediaStore.Images.Media.EXTERNAL_CONTENT_URI, null);
            idle(1);
            waitFor(() -> grid.entries.size() == 3 && !scanning(shelf));
            assertEquals(3, docs.queries);
            assertEquals(0, media.queries);
            shelf.close();
            idle(31000);
            assertEquals(3, docs.queries);
        } finally { shelf.close(); }
    }

    public static class BurstMedia extends PublishingShots {
        volatile int count;
        @Override public android.database.Cursor query(Uri uri, String[] columns, android.os.Bundle args,
                                                        android.os.CancellationSignal cancellation) {
            queries++;
            android.database.MatrixCursor result = new android.database.MatrixCursor(columns);
            for (int i = count; i >= 1; i--) {
                long time = taken + i * 75;
                result.addRow(new Object[]{i, "DCIM/Screenshots/", "image/png", time / 1000, time, 12, 0, 0});
            }
            return result;
        }
    }

    private BurstMedia prepareBurst(Ime ime, int count) throws Exception {
        PublishingShots sample = prepareShots(ime);
        BurstMedia media = Robolectric.setupContentProvider(BurstMedia.class, "media");
        media.png = sample.png;
        media.count = count;
        return media;
    }

    private void awaitShot(ClipShelf shelf, Grid grid, int count) throws Exception {
        idle(count == 1 ? 1 : 350);
        waitFor(() -> !scanning(shelf) && grid.entries.size() == count);
    }

    @Test public void burstMediaUsesOneQueryAndOnlyTheNewestFiveInOrder() throws Exception {
        Ime ime = Robolectric.buildService(Ime.class).get();
        BurstMedia media = prepareBurst(ime, 7);
        Grid grid = grid(new ClipStore(ime));
        ClipShelf shelf = new ClipShelf(ime, () -> {});
        try {
            for (int n = 1; n <= 5; n++) {
                awaitShot(shelf, grid, n);
                assertEquals(1, media.queries);
                assertEquals(media.taken + (n + 2) * 75, (long) grid.entries.get(n - 1).getAsLong("time_stamp"));
                assertTrue(shelf.store.list().isEmpty());
                for (int i = 0; i < n; i++) {
                    Uri uri = Uri.parse(grid.entries.get(i).getAsString("clip_uri"));
                    assertEquals(i >= n - 2, shelf.store.find(uri) != null);
                }
            }
            waitFor(() -> shelf.quick() != null);
            assertEquals(shelf.store.uri(shelf.store.latest()).toString(), grid.entries.get(4).getAsString("clip_uri"));
            idle(800);
            waitFor(() -> !scanning(shelf));
            assertEquals(2, media.queries);
            assertEquals(5, grid.entries.size());
        } finally { shelf.close(); }
    }

    @Test public void burstDocumentsMixTiesAndNewerTimesWithoutReplay() throws Exception {
        Ime ime = Robolectric.buildService(Ime.class).get();
        BurstDocs docs = prepareDocs(ime);
        docs.offsets = new long[]{100, 0, 0};
        Grid grid = grid(new ClipStore(ime));
        ClipShelf shelf = new ClipShelf(ime, () -> {});
        try {
            for (int n = 1; n <= 3; n++) awaitShot(shelf, grid, n);
            assertEquals(1, docs.queries);
            assertEquals(docs.taken, (long) grid.entries.get(0).getAsLong("time_stamp"));
            assertEquals(docs.taken + 1, (long) grid.entries.get(1).getAsLong("time_stamp"));
            assertEquals(docs.taken + 100, (long) grid.entries.get(2).getAsLong("time_stamp"));
            assertEquals(docs.taken + 100, shelf.store.prefs.getLong("docTime", 0));
            idle(800);
            waitFor(() -> !scanning(shelf));
            assertEquals(2, docs.queries);
            assertEquals(3, grid.entries.size());
        } finally { shelf.close(); }
    }

    @Test public void burstRetainsPendingHandoffThenCancelsOnFieldChange() throws Exception {
        Ime ime = Robolectric.buildService(Ime.class).get();
        BurstMedia media = prepareBurst(ime, 3);
        ClipShelf shelf = new ClipShelf(ime, () -> {});
        RestartingGrid grid = Robolectric.setupContentProvider(RestartingGrid.class,
                shelf.store.app.getPackageName() + ".provider.RichcontentProvider");
        try {
            idle(1);
            waitFor(() -> grid.attempts == 1 && !scanning(shelf));
            assertEquals(media.taken + 75, shelf.store.prefs.getLong("pendingGridShot", 0));
            grid.available = true;
            idle(800);
            waitFor(() -> grid.entries.size() == 1 && !scanning(shelf));
            assertEquals(media.taken + 75, (long) grid.entries.get(0).getAsLong("time_stamp"));
            awaitShot(shelf, grid, 2);
            assertEquals(media.taken + 150, (long) grid.entries.get(1).getAsLong("time_stamp"));
            ime.connection = new BaseInputConnection(new View(ime), false);
            idle(6000);
            drainClipboardWorker();
            assertEquals(2, grid.entries.size());
            assertEquals(1, media.queries);
        } finally { shelf.close(); }
    }

    @Test public void burstDoesNotReadMoreDocumentsAfterPermissionLoss() throws Exception {
        Ime ime = Robolectric.buildService(Ime.class).get();
        BurstDocs docs = prepareDocs(ime);
        docs.offsets = new long[]{0, 100, 200};
        Grid grid = grid(new ClipStore(ime));
        ClipShelf shelf = new ClipShelf(ime, () -> {});
        try {
            awaitShot(shelf, grid, 1);
            ClipPicker.disable(shelf.store);
            idle(6000);
            drainClipboardWorker();
            assertEquals(1, grid.entries.size());
            assertEquals(1, docs.queries);
            assertNull(shelf.store.latest());
        } finally { shelf.close(); }
    }

    // One readable file per document, counted. Sizes in the listing stay harmless like on some providers.
    public static class CountedDocs extends BurstDocs {
        final java.util.concurrent.atomic.AtomicInteger[] opens = new java.util.concurrent.atomic.AtomicInteger[8];
        final File[] files = new File[8];
        { for (int i = 0; i < opens.length; i++) opens[i] = new java.util.concurrent.atomic.AtomicInteger(); }
        @Override public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
            String id = android.provider.DocumentsContract.getDocumentId(uri);
            int i = Integer.parseInt(id.substring(id.lastIndexOf('/') + 1, id.length() - 4));
            opens[i].incrementAndGet();
            return ParcelFileDescriptor.open(files[i] == null ? png : files[i], ParcelFileDescriptor.MODE_READ_ONLY);
        }
    }

    private CountedDocs countedDocs(Ime ime, long since) throws Exception {
        BurstDocs plain = prepareDocs(ime);
        ClipStore store = new ClipStore(ime);
        store.prefs.edit().putLong("shotSince", System.currentTimeMillis() - since).apply();
        ime.editor.contentMimeTypes = new String[]{"image/png"};
        CountedDocs docs = Robolectric.setupContentProvider(CountedDocs.class, screenshotFolder().getAuthority());
        docs.png = plain.png;
        return docs;
    }

    private File oversized() throws IOException {
        File file = new File(RuntimeEnvironment.getApplication().getCacheDir(), "large.png");
        try (java.io.RandomAccessFile out = new java.io.RandomAccessFile(file, "rw")) { out.setLength((12L << 20) + 1); }
        return file;
    }

    // A valid header is enough. The dimensions are refused before any pixel is decoded.
    private File tooManyPixels() throws IOException {
        File file = new File(RuntimeEnvironment.getApplication().getCacheDir(), "pixels.png");
        try (java.io.DataOutputStream out = new java.io.DataOutputStream(new FileOutputStream(file))) {
            out.write(new byte[]{(byte) 0x89, 'P', 'N', 'G', 13, 10, 26, 10});
            java.nio.ByteBuffer header = java.nio.ByteBuffer.allocate(17).put("IHDR".getBytes("US-ASCII"))
                    .putInt(8000).putInt(5000).put(new byte[]{8, 2, 0, 0, 0});
            for (byte[] chunk : new byte[][]{header.array(), "IDAT".getBytes("US-ASCII"), "IEND".getBytes("US-ASCII")}) {
                java.util.zip.CRC32 crc = new java.util.zip.CRC32();
                crc.update(chunk);
                out.writeInt(chunk.length - 4);
                out.write(chunk);
                out.writeInt((int) crc.getValue());
            }
        }
        return file;
    }

    private void polls(ClipShelf shelf, int count) throws Exception {
        for (int i = 0; i < count; i++) {
            idle(5000);
            waitFor(() -> !scanning(shelf));
        }
    }

    @Test public void refusedScreenshotIsReadOnceAndNamedUntilTheNextOne() throws Exception {
        for (boolean pixels : new boolean[]{false, true}) {
            Ime ime = Robolectric.buildService(Ime.class).get();
            CountedDocs docs = countedDocs(ime, 15000);
            docs.files[0] = pixels ? tooManyPixels() : oversized();
            ClipStore store = new ClipStore(ime);
            store.prefs.edit().remove("lastShot").remove("docTime").remove("docSeen").remove("skipped").apply();
            Grid grid = grid(store);
            ClipShelf shelf = new ClipShelf(ime, () -> {});
            try {
                idle(1);
                waitFor(() -> docs.queries > 0 && !scanning(shelf));
                polls(shelf, 8);
                assertEquals(1, docs.opens[0].get());
                assertTrue(docs.queries > 3);
                assertEquals(313, shelf.screenshotStatus().code);
                assertTrue(grid.entries.isEmpty());
                assertEquals(0, store.prefs.getLong("lastShot", 0));
                assertTrue(store.skippedShots().iterator().next().matches("[0-9]{13}:[A-Za-z0-9+/=]{44}"));
            } finally { shelf.close(); }
            // A new field starts a new search, not a new copy of the refused capture.
            ClipShelf next = new ClipShelf(ime, () -> {});
            try {
                idle(1);
                polls(next, 3);
                assertEquals(1, docs.opens[0].get());
                assertEquals(313, next.screenshotStatus().code);
                docs.offsets = new long[]{0, 500};
                polls(next, 2);
                waitFor(() -> grid.entries.size() == 1 && next.quick() != null);
                assertEquals(ClipStatus.SUBMITTED, next.screenshotStatus());
                polls(next, 3);
                assertEquals(1, docs.opens[0].get());
                assertEquals(1, docs.opens[1].get());
                assertEquals(1, grid.entries.size());
            } finally { next.close(); }
        }
    }

    @Test public void refusedMediaRowsDoNotAlternate() throws Exception {
        Ime ime = Robolectric.buildService(Ime.class).get();
        BurstMedia media = prepareBurst(ime, 2);
        media.png = oversized();
        java.util.concurrent.atomic.AtomicInteger opens = new java.util.concurrent.atomic.AtomicInteger();
        CountedMedia counted = Robolectric.setupContentProvider(CountedMedia.class, "media");
        counted.png = media.png;
        counted.count = 2;
        counted.opens = opens;
        ClipShelf shelf = new ClipShelf(ime, () -> {});
        Grid grid = grid(shelf.store);
        try {
            idle(1);
            waitFor(() -> counted.queries > 0 && !scanning(shelf));
            polls(shelf, 12);
            assertEquals(2, opens.get());
            assertEquals(313, shelf.screenshotStatus().code);
            counted.png = new File(sample(shelf.store).getPath());
            counted.count = 3;
            shelf.clipboardOpened();
            idle(1);
            waitFor(() -> grid.entries.size() == 1 && !scanning(shelf));
            assertEquals(counted.taken + 225, (long) grid.entries.get(0).getAsLong("time_stamp"));
            polls(shelf, 8);
            assertEquals(3, opens.get());
            assertEquals(1, grid.entries.size());
        } finally { shelf.close(); }
    }

    public static class CountedMedia extends BurstMedia {
        java.util.concurrent.atomic.AtomicInteger opens;
        @Override public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
            opens.incrementAndGet();
            return super.openFile(uri, mode);
        }
    }

    @Test public void refusedScreenshotKeepsItsSeriesButNoOlderImages() throws Exception {
        Ime ime = Robolectric.buildService(Ime.class).get();
        CountedDocs docs = countedDocs(ime, 200000);
        docs.offsets = new long[]{-100000, -100, 0};
        docs.files[2] = oversized();
        Grid grid = grid(new ClipStore(ime));
        ClipShelf shelf = new ClipShelf(ime, () -> {});
        try {
            idle(1);
            polls(shelf, 4);
            assertEquals(1, grid.entries.size());
            assertEquals(docs.taken - 100, (long) grid.entries.get(0).getAsLong("time_stamp"));
            assertEquals(0, docs.opens[0].get());
            assertEquals(1, docs.opens[1].get());
            assertEquals(1, docs.opens[2].get());
            assertEquals(313, shelf.screenshotStatus().code);
        } finally { shelf.close(); }
    }

    @Test public void refusedFirstScreenshotDoesNotPullInUnrelatedOlderOnes() throws Exception {
        Ime ime = Robolectric.buildService(Ime.class).get();
        CountedDocs docs = countedDocs(ime, 200000);
        docs.offsets = new long[]{-100000, 0};
        docs.files[1] = oversized();
        Grid grid = grid(new ClipStore(ime));
        ClipShelf shelf = new ClipShelf(ime, () -> {});
        try {
            idle(1);
            polls(shelf, 5);
            assertTrue(grid.entries.isEmpty());
            assertEquals(0, docs.opens[0].get());
            assertEquals(1, docs.opens[1].get());
        } finally { shelf.close(); }
    }

    @Test public void unfinishedScreenshotIsStillRetried() throws Exception {
        Ime ime = Robolectric.buildService(Ime.class).get();
        CountedDocs docs = countedDocs(ime, 15000);
        File partial = new File(ime.getCacheDir(), "partial.png");
        try (FileOutputStream out = new FileOutputStream(partial)) { out.write(new byte[]{(byte) 0x89, 'P', 'N'}); }
        docs.files[0] = partial;
        Grid grid = grid(new ClipStore(ime));
        ClipShelf shelf = new ClipShelf(ime, () -> {});
        try {
            idle(1);
            waitFor(() -> docs.opens[0].get() == 1 && !scanning(shelf));
            assertEquals(ClipStatus.SCAN, shelf.screenshotStatus());
            assertTrue(grid.entries.isEmpty());
            docs.files[0] = null;
            polls(shelf, 1);
            waitFor(() -> grid.entries.size() == 1);
        } finally { shelf.close(); }
    }

    @Test public void copiedImagesSurviveAClockSetBack() throws Exception {
        ClipStore store = new ClipStore(RuntimeEnvironment.getApplication());
        Grid grid = grid(store);
        Uri source = sample(store);
        Uri image = Uri.parse("content://synthetic.images/new");
        long now = System.currentTimeMillis(), future = now + 3600000;
        store.prefs.edit().putLong("gridCopy", future).putLong("last", future).putLong("since", now - 10000).apply();
        ClipBridge.send(store, image, "image/png", now - 1000, false);
        ClipBridge.send(store, image, "image/png", now - 1000, false);
        ClipBridge.send(store, image, "image/png", now - 2000, false);
        assertEquals(1, grid.entries.size());
        assertTrue(store.save(source, "image/png", now - 1000, () -> true));
        assertFalse(store.save(source, "image/png", now - 1000, () -> true));
        assertEquals(1, store.list().size());
    }

    @Test public void screenshotsContinueAfterAClockSetBackWithoutBackfill() throws Exception {
        Ime ime = Robolectric.buildService(Ime.class).get();
        CountedDocs docs = countedDocs(ime, 200000);
        ClipStore store = new ClipStore(ime);
        Grid grid = grid(store);
        ClipShelf shelf = new ClipShelf(ime, () -> {});
        try {
            idle(1);
            waitFor(() -> grid.entries.size() == 1 && !scanning(shelf));
            // The clock returns by one hour. Everything recorded so far now lies in the future.
            long hour = 3600000;
            android.content.SharedPreferences.Editor edit = store.prefs.edit();
            for (String key : new String[]{"lastShot", "gridShot", "docTime", "shotSourceTime"})
                edit.putLong(key, store.prefs.getLong(key, 0) + hour);
            edit.apply();
            docs.offsets = new long[]{hour, -60000};
            polls(shelf, 2);
            assertEquals("an earlier capture must not be added later", 1, grid.entries.size());
            assertNull(store.latest());
            docs.offsets = new long[]{hour, -60000, System.currentTimeMillis() - docs.taken};
            Thread.sleep(5);
            polls(shelf, 2);
            assertEquals(2, grid.entries.size());
            assertEquals(docs.taken + docs.offsets[2], (long) grid.entries.get(1).getAsLong("time_stamp"));
            // The clock reaches the original capture again. It has already been handed over.
            java.util.Set<String> skipped = store.prefs.getStringSet("skipped", java.util.Collections.emptySet());
            assertEquals(1, skipped.size());
            assertTrue(skipped.iterator().next().startsWith((docs.taken + hour) + ":"));
        } finally { shelf.close(); }
    }

    private java.util.Set<Uri> grants() {
        java.util.Set<Uri> uris = new java.util.HashSet<>();
        for (android.content.UriPermission grant : RuntimeEnvironment.getApplication().getContentResolver().getPersistedUriPermissions())
            if (grant.isReadPermission()) uris.add(grant.getUri());
        return uris;
    }

    @Test public void changingTheFolderReturnsOnlyThePreviousGrant() throws Exception {
        ClipStore store = new ClipStore(RuntimeEnvironment.getApplication());
        int read = android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION;
        Uri old = grantFolder(store, System.currentTimeMillis() - 1000);
        Uri other = Uri.parse("content://synthetic.backup/tree/exports");
        store.app.getContentResolver().takePersistableUriPermission(other, read);
        Uri next = android.provider.DocumentsContract.buildTreeDocumentUri(old.getAuthority(), "primary:Pictures/Screenshots");
        ClipPicker picker = Robolectric.buildActivity(ClipPicker.class).create().get();
        picker.onActivityResult(1, android.app.Activity.RESULT_OK, folderResult(next));
        assertEquals(next.toString(), store.prefs.getString("tree", null));
        assertTrue(store.shotSince() > 0);
        assertEquals(new java.util.HashSet<>(java.util.Arrays.asList(next, other)), grants());
        // Selecting the same folder again must keep it readable.
        picker = Robolectric.buildActivity(ClipPicker.class).create().get();
        picker.onActivityResult(1, android.app.Activity.RESULT_OK, folderResult(next));
        assertTrue(store.shotSince() > 0);
        assertTrue(grants().contains(next));
    }

    @Test public void failedFolderChangeReturnsTheNewGrantAndKeepsTheOldOne() throws Exception {
        ClipStore store = new ClipStore(RuntimeEnvironment.getApplication());
        Uri old = grantFolder(store, System.currentTimeMillis() - 1000);
        // Another component switches Samsung's setting off again while the folder is being enabled.
        android.content.SharedPreferences.OnSharedPreferenceChangeListener veto = (prefs, key) -> {
            if (prefs.getBoolean(ClipStore.SAMSUNG_SHOTS, false))
                prefs.edit().putBoolean(ClipStore.SAMSUNG_SHOTS, false).apply();
        };
        store.settings[0].registerOnSharedPreferenceChangeListener(veto);
        try {
            Uri next = android.provider.DocumentsContract.buildTreeDocumentUri(old.getAuthority(), "primary:Pictures/Screenshots");
            ClipPicker picker = Robolectric.buildActivity(ClipPicker.class).create().get();
            picker.onActivityResult(1, android.app.Activity.RESULT_OK, folderResult(next));
            assertEquals(0, store.shotSince());
            assertEquals(java.util.Collections.singleton(old), grants());
            assertEquals(old.toString(), store.prefs.getString("tree", null));
        } finally { store.settings[0].unregisterOnSharedPreferenceChangeListener(veto); }
    }

    @Test public void revokedGrantRemovesTheVisiblePreviewShortlyAfter() throws Exception {
        Ime ime = Robolectric.buildService(Ime.class).get();
        countedDocs(ime, 15000);
        Grid grid = grid(new ClipStore(ime));
        ClipShelf shelf = new ClipShelf(ime, () -> {});
        try {
            idle(1);
            waitFor(() -> grid.entries.size() == 1 && shelf.quick() != null);
            File shown = shelf.store.latest();
            assertTrue(shelf.previewable(shown));
            ime.getContentResolver().releasePersistableUriPermission(screenshotFolder(),
                    android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION);
            assertNull("no file may be served without the grant", shelf.store.find(shelf.store.uri(shown)));
            idle(1100);
            assertFalse(shelf.previewable(shown));
        } finally { shelf.close(); }
    }

    @Test public void idleRowLeavesRoomForTheMicrophone() throws Exception {
        android.app.Activity host = Robolectric.buildActivity(android.app.Activity.class).setup().get();
        WindowIme ime = Robolectric.buildService(WindowIme.class).get();
        ime.window = new android.app.Dialog(host);
        ime.window.setContentView(new FrameLayout(host));
        ime.window.show();
        SamsungCandidates row = new SamsungCandidates(ime);
        try {
            row.showIdle();
            row.measure(View.MeasureSpec.makeMeasureSpec(400, View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(48, View.MeasureSpec.EXACTLY));
            row.layout(0, 0, 400, 48);
            assertEquals(400, row.getChildAt(0).getWidth());
            row.addTool(new android.widget.ImageButton(ime));
            row.showRow();
            row.measure(View.MeasureSpec.makeMeasureSpec(400, View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(48, View.MeasureSpec.EXACTLY));
            row.layout(0, 0, 400, 48);
            assertEquals(48, row.getChildAt(1).getWidth());
            assertEquals(400, row.getChildAt(1).getRight());
        } finally {
            row.hideRow();
            ime.window.dismiss();
            host.finish();
        }
    }
}
