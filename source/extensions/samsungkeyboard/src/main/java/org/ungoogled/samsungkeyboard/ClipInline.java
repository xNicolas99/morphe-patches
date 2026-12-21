package org.ungoogled.samsungkeyboard;

import android.content.ContentResolver;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.ImageDecoder;
import android.net.Uri;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.ImageView;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.function.ToIntFunction;

/** Reuse the central clipboard icon only when Honeyboard is not showing its own suggestion. */
final class ClipInline implements ViewTreeObserver.OnGlobalLayoutListener {
    // A slow external provider must not block local screenshots or the history worker.
    private static final ThreadPoolExecutor PREVIEWS = new ThreadPoolExecutor(0, 2, 5, TimeUnit.SECONDS,
            new ArrayBlockingQueue<>(1), new ThreadPoolExecutor.DiscardOldestPolicy());
    private final ClipShelf shelf;
    private final View root;
    private final ViewTreeObserver observer;
    private final int header, toolbar, candidate, smart, panel, panelHeader, label;
    private final Runnable layout = this::place;
    private boolean closed, posted, panelVisible;
    private File historyOnly;
    private ImageButton first;
    private View reserved;
    private final int item, imageFrame, icon;
    private final String clipboardLabel;
    private final int[] location = new int[2];
    private View title;
    private final View.OnLongClickListener settings = this::open;
    private volatile int version;

    ClipInline(ClipShelf shelf, View root, ToIntFunction<String> id) {
        this.shelf = shelf;
        this.root = root;
        header = id.applyAsInt("layout_header");
        toolbar = id.applyAsInt("layout_toolbar");
        candidate = id.applyAsInt("layout_candidate");
        smart = id.applyAsInt("layout_smart_candidate");
        item = id.applyAsInt("bee_item_layout");
        imageFrame = id.applyAsInt("bee_image_view_frame");
        icon = id.applyAsInt("bee_item_icon");
        android.content.res.Resources resources = shelf.service.getResources();
        int name = resources.getIdentifier("clipboard", "string", shelf.service.getPackageName());
        clipboardLabel = name == 0 ? "" : resources.getString(name);
        panel = id.applyAsInt("clipboardPanel");
        panelHeader = id.applyAsInt("header_main_view");
        label = id.applyAsInt("label");
        observer = root.getViewTreeObserver();
        observer.addOnGlobalLayoutListener(this);
    }

    private int dp(int value) {
        return Math.round(value * root.getResources().getDisplayMetrics().density);
    }

    private static View visible(View parent, int id) {
        View v = parent == null || id == 0 ? null : parent.findViewById(id);
        return v != null && v.isShown() && v.getAlpha() > 0 ? v : null;
    }

    private static void remove(View view) {
        if (view != null && view.getParent() instanceof ViewGroup)
            ((ViewGroup) view.getParent()).removeView(view);
    }

    private ImageButton tile(View action) {
        if (!(action instanceof ImageButton)) return null;
        ImageButton button = (ImageButton) action;
        button.setMinimumHeight(0);
        button.setMinimumWidth(0);
        button.setBackgroundColor(Color.TRANSPARENT);
        button.setPadding(dp(2), dp(2), dp(2), dp(2));
        button.setScaleType(ImageView.ScaleType.FIT_CENTER);
        button.setImportantForContentCapture(View.IMPORTANT_FOR_CONTENT_CAPTURE_NO_EXCLUDE_DESCENDANTS);
        button.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS);
        return button;
    }

    void show(View paste, Uri source, long time, File shot) {
        int ticket = ++version;
        release();
        boolean newer = shot != null && (source == null || shelf.store.prefs.getLong("lastShot", 0) > time);
        first = null;
        ImageButton copy = newer || source == null ? null : tile(paste);
        historyOnly = null;
        View action = newer ? shelf.quick() : null;
        // A text-only editor can still open Samsung history. Never force a paste into it.
        if (newer && action == null && shelf.inHistory(shot)) {
            historyOnly = shot;
            action = new ImageButton(shelf.service);
            action.setFilterTouchesWhenObscured(true);
            action.setContentDescription(ClipShelf.text("Screenshot im Verlauf öffnen", "Open screenshot history"));
        }
        ImageButton camera = tile(action);
        if (camera != null) ClipStore.run(() -> set(camera, ClipStore.thumbnail(shot, ClipStore.mime(shot)), ticket));
        if (copy != null) PREVIEWS.execute(() -> {
            if (version != ticket) return;
            try {
                set(copy, preview(shelf.store.app.getContentResolver(), source), ticket);
            } catch (IOException | RuntimeException ignored) {
                // A provider can support pasting without supporting thumbnail decoding.
            }
        });
        onGlobalLayout();
    }

    private static Bitmap preview(ContentResolver resolver, Uri source) throws IOException {
        try {
            return ImageDecoder.decodeBitmap(ImageDecoder.createSource(resolver, source), (decoder, info, src) -> {
                int w = info.getSize().getWidth(), h = info.getSize().getHeight();
                if (w <= 0 || h <= 0 || (long) w * h > 32000000 || !ClipboardImages.supported(info.getMimeType()))
                    throw new IllegalArgumentException();
                decoder.setTargetSampleSize(Math.max(1, (Math.max(w, h) + 191) / 192));
            });
        } catch (IOException unavailable) {
            // Some providers only supply a readable stream. Check the dimensions before decoding.
            BitmapFactory.Options opts = new BitmapFactory.Options();
            opts.inJustDecodeBounds = true;
            try (InputStream input = resolver.openInputStream(source)) {
                if (input == null) return null;
                BitmapFactory.decodeStream(input, null, opts);
            }
            if (!ClipboardImages.supported(opts.outMimeType) || !ClipStore.sample(opts)) return null;
            try (InputStream input = resolver.openInputStream(source)) {
                return input == null ? null : BitmapFactory.decodeStream(input, null, opts);
            }
        }
    }

    private void set(ImageButton button, Bitmap image, int ticket) {
        if (image != null) shelf.main.post(() -> {
            if (closed || version != ticket || !shelf.valid()) return;
            button.setImageBitmap(image);
            first = button;
            onGlobalLayout();
        });
    }

    @Override public void onGlobalLayout() {
        // Never change a Samsung parent's children during its layout pass.
        if (!closed && !posted) {
            posted = true;
            shelf.main.post(layout);
        }
    }

    private void place() {
        posted = false;
        if (closed) return;
        try {
            if (!shelf.valid()) {
                // Invalidate queued decodes too. An old editor must never regain its image on reattachment.
                version++;
                release();
                first = null;
                unbindTitle();
                return;
            }
            if (visible(root, panel) != null) {
                if (!panelVisible) shelf.clipboardOpened();
                panelVisible = true;
                release();
                bindTitle(visible(visible(root, panelHeader), label));
                return;
            }
            panelVisible = false;
            unbindTitle();
            View top = first == null ? null : visible(root, header);
            View tools = visible(top, toolbar);
            // Never reserve space at an edge, cover suggestions or fall back to another tool.
            if (tools == null || top.getWidth() < dp(180) || top.getHeight() < dp(24)
                    || top.getHeight() > dp(84) || populated(top, candidate) || populated(top, smart)) {
                release();
                return;
            }
            View button = clipboardButton(tools);
            View slot = visible(button, imageFrame);
            View glyph = slot == null || icon == 0 ? null : slot.findViewById(icon);
            if (!(slot instanceof FrameLayout) || !(glyph instanceof ImageView) || glyph.getParent() != slot
                    || slot.getWidth() <= 0 || slot.getHeight() <= 0 || !central(top, slot)) {
                release();
                return;
            }
            if (reserved == glyph && first.getParent() == slot && glyph.getVisibility() == View.INVISIBLE) return;
            release();
            if (!glyph.isShown() || glyph.getAlpha() <= 0) return;
            reserved = glyph;
            // Keep the original icon measured. Reuse its frame, including the native background.
            glyph.setVisibility(View.INVISIBLE);
            first.setOnLongClickListener(v -> !closed && shelf.valid() && button.isShown() && button.performClick());
            if (historyOnly != null) first.setOnClickListener(v -> {
                if (v.isShown() && !closed && shelf.valid() && button.isShown() && shelf.inHistory(historyOnly))
                    button.performClick();
            });
            ((FrameLayout) slot).addView(first, new FrameLayout.LayoutParams(
                    slot.getWidth(), slot.getHeight(), Gravity.CENTER));
        } catch (RuntimeException incompatible) {
            close();
        }
    }

    private static boolean populated(View header, int id) {
        View bar = visible(header, id);
        return bar != null && hasContent(bar);
    }

    private static boolean hasContent(View view) {
        if (view.getVisibility() != View.VISIBLE || view.getAlpha() <= 0
                || view.getWidth() <= 0 || view.getHeight() <= 0) return false;
        // The suggestion bar can leave empty, measured containers behind after a word is cleared.
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++)
                if (hasContent(group.getChildAt(i))) return true;
            return !group.willNotDraw();
        }
        if (view instanceof android.widget.TextView) {
            android.widget.TextView text = (android.widget.TextView) view;
            if (text.length() != 0 || !android.text.TextUtils.isEmpty(text.getHint())) return true;
            for (android.graphics.drawable.Drawable icon : text.getCompoundDrawables())
                if (icon != null) return true;
            return false;
        }
        return !(view instanceof ImageView) || ((ImageView) view).getDrawable() != null;
    }

    private View clipboardButton(View view) {
        if (!view.isShown() || view.getAlpha() <= 0 || clipboardLabel.isEmpty()) return null;
        if (item != 0 && view.getId() == item) {
            // Honeyboard appends accessibility hints after the localized tool name.
            CharSequence description = view.getContentDescription();
            return view.isEnabled() && view.isClickable() && description != null
                    && (clipboardLabel.contentEquals(description) || description.toString().startsWith(clipboardLabel + ", "))
                    ? view : null;
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                View found = clipboardButton(group.getChildAt(i));
                if (found != null) return found;
            }
        }
        return null;
    }

    private boolean central(View header, View slot) {
        header.getLocationInWindow(location);
        int middle = location[0] + header.getWidth() / 2;
        slot.getLocationInWindow(location);
        // Samsung reserves a narrow area for the overflow menu in the standard layout.
        return Math.abs(location[0] + slot.getWidth() / 2 - middle) <= Math.min(dp(42), header.getWidth() / 9);
    }

    // A long press on the existing title opens settings without inserting a view in the grid.
    private void bindTitle(View view) {
        if (view == title) return;
        unbindTitle();
        if (view == null || view.isLongClickable() || view.hasOnLongClickListeners()) return;
        title = view;
        view.setOnLongClickListener(settings);
    }

    private boolean open(View view) {
        if (closed || view != title || !view.isShown() || !shelf.valid()) return false;
        return shelf.open(view);
    }

    private void unbindTitle() {
        if (title == null) return;
        title.setOnLongClickListener(null);
        title.setLongClickable(false);
        title = null;
    }

    private void release() {
        if (reserved == null) return;
        remove(first);
        first.setOnLongClickListener(null);
        if (historyOnly != null) first.setOnClickListener(null);
        if (reserved.getVisibility() == View.INVISIBLE) reserved.setVisibility(View.VISIBLE);
        reserved = null;
    }

    void close() {
        closed = true;
        version++;
        shelf.main.removeCallbacks(layout);
        ViewTreeObserver current = observer.isAlive() ? observer : root.getViewTreeObserver();
        if (current.isAlive()) current.removeOnGlobalLayoutListener(this);
        release();
        unbindTitle();
        first = null;
    }
}
