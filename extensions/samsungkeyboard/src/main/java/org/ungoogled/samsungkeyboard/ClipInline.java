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
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.util.List;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.function.ToIntFunction;

/** One transient tile inside Honeyboard's header. The full controls live inside its clipboard. */
final class ClipInline implements ViewTreeObserver.OnGlobalLayoutListener {
    // A slow external provider must not block local screenshots or the history worker.
    private static final ThreadPoolExecutor PREVIEWS = new ThreadPoolExecutor(0, 2, 5, TimeUnit.SECONDS,
            new ArrayBlockingQueue<>(1), new ThreadPoolExecutor.DiscardOldestPolicy());
    private final ClipShelf shelf;
    private final View root;
    private final ViewTreeObserver observer;
    private final int header, toolbar, candidate, smart, panel, scroll, content, empty, label, loading, divide;
    private final Runnable layout = this::place;
    private boolean closed, posted;
    private ImageButton first, second;
    private View reserved;
    private int oldEnd, appliedEnd;
    private HorizontalScrollView strip;
    private LinearLayout items;
    private long copiedAt;
    private File recent;
    private volatile int version;
    private int history;

    ClipInline(ClipShelf shelf, View root, ToIntFunction<String> id) {
        this.shelf = shelf;
        this.root = root;
        header = id.applyAsInt("layout_header");
        toolbar = id.applyAsInt("layout_toolbar");
        candidate = id.applyAsInt("layout_candidate");
        smart = id.applyAsInt("layout_smart_candidate");
        panel = id.applyAsInt("clipboardPanel");
        scroll = id.applyAsInt("clipboard_nested_scroll");
        content = id.applyAsInt("contentPanel");
        empty = id.applyAsInt("noItemLayout");
        label = id.applyAsInt("noItemTextView");
        loading = id.applyAsInt("clip_item_loading_view");
        divide = id.applyAsInt("clip_divide_text_view");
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

    private ImageButton tile(View action, String description) {
        ImageButton button = action instanceof ImageButton ? (ImageButton) action : new ImageButton(shelf.service);
        if (action == null) {
            button.setEnabled(false);
            button.setContentDescription(description + " · " + ClipStatus.EDITOR);
            button.setImageResource(android.R.drawable.ic_menu_gallery);
        }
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
        remove(first);
        remove(second);
        clearPanel();
        recent = shot;
        copiedAt = time;
        ImageButton copy = source == null ? null : tile(paste, ClipShelf.text("Kopiertes Bild", "Copied image"));
        ImageButton camera = shot == null ? null : tile(shelf.quick(), ClipShelf.text("Screenshot", "Screenshot"));
        boolean newer = camera != null && (copy == null || shelf.store.prefs.getLong("lastShot", 0) > time);
        first = newer ? camera : copy;
        second = newer ? copy : camera;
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
            if (!closed && version == ticket && shelf.valid()) button.setImageBitmap(image);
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
                release();
                clearPanel();
                return;
            }
            View board = visible(root, panel);
            if (board != null) {
                release();
                LinearLayout target = panelTarget(board);
                if (strip != null && strip.getParent() != target) clearPanel();
                if (target != null && strip == null) populate(target);
                return;
            }
            if (strip != null) clearPanel();
            View top = first == null ? null : visible(root, header);
            if (!(top instanceof FrameLayout) || top.getWidth() < dp(180) || top.getHeight() < dp(24)
                    || top.getHeight() > dp(84)) {
                release();
                return;
            }
            FrameLayout frame = (FrameLayout) top;
            View bar = null;
            for (int i = frame.getChildCount() - 1; i >= 0; i--) {
                View child = frame.getChildAt(i);
                int id = child.getId();
                if (id > 0 && (id == toolbar || id == candidate || id == smart)
                        && child instanceof ViewGroup && ((ViewGroup) child).getChildCount() > 0
                        && child.isShown() && child.getAlpha() > 0 && child.getHeight() > 0) {
                    bar = child;
                    break;
                }
            }
            if (bar == null || !(bar.getLayoutParams() instanceof FrameLayout.LayoutParams)) {
                release();
                return;
            }
            int width = Math.min(dp(52), frame.getHeight());
            FrameLayout.LayoutParams params = (FrameLayout.LayoutParams) bar.getLayoutParams();
            if (reserved == bar && first.getParent() == frame && params.getMarginEnd() == appliedEnd
                    && first.getLayoutParams().width == width) return;
            release();
            oldEnd = params.getMarginEnd();
            appliedEnd = oldEnd + width;
            reserved = bar;
            params.setMarginEnd(appliedEnd);
            bar.setLayoutParams(params);
            // MATCH_PARENT follows the measured strip. Never add height to Honeyboard or change insets.
            frame.addView(first, new FrameLayout.LayoutParams(width, -1, Gravity.END | Gravity.CENTER_VERTICAL));
        } catch (RuntimeException incompatible) {
            close();
        }
    }

    private LinearLayout panelTarget(View board) {
        if (visible(board, loading) != null || visible(board, divide) != null) return null;
        View placeholder = visible(board, empty);
        View anchor = visible(placeholder, label);
        View target = anchor != null && anchor.getParent() instanceof View ? (View) anchor.getParent()
                : visible(visible(board, scroll), content);
        return target instanceof LinearLayout && ((LinearLayout) target).getOrientation() == LinearLayout.VERTICAL
                ? (LinearLayout) target : null;
    }

    private void release() {
        if (reserved == null) return;
        View previous = reserved;
        reserved = null;
        remove(first);
        if (previous.getLayoutParams() instanceof FrameLayout.LayoutParams) {
            FrameLayout.LayoutParams p = (FrameLayout.LayoutParams) previous.getLayoutParams();
            if (p.getMarginEnd() == appliedEnd) {
                p.setMarginEnd(oldEnd);
                previous.setLayoutParams(p);
            }
        }
    }

    private void populate(LinearLayout target) {
        strip = new HorizontalScrollView(shelf.service);
        strip.setHorizontalScrollBarEnabled(false);
        strip.setImportantForContentCapture(View.IMPORTANT_FOR_CONTENT_CAPTURE_NO_EXCLUDE_DESCENDANTS);
        items = new LinearLayout(shelf.service);
        items.setGravity(Gravity.CENTER_VERTICAL);
        strip.addView(items);
        if (first != null) items.addView(first, dp(68), dp(56));
        if (second != null) items.addView(second, dp(68), dp(56));
        if (shelf.store.shotSince() == 0) {
            Button enable = new Button(shelf.service);
            enable.setText(ClipShelf.text("Screenshots zulassen", "Allow screenshots"));
            enable.setAllCaps(false);
            enable.setFilterTouchesWhenObscured(true);
            enable.setOnClickListener(v -> { if (v.isShown()) shelf.requestScreenshots(); });
            items.addView(enable);
        }
        items.addView(shelf.tool(), dp(48), dp(48));
        target.addView(strip, 0, new LinearLayout.LayoutParams(-1, dp(60)));
        if (!shelf.history()) return;
        int ticket = ++history;
        File skip = recent;
        long timestamp = copiedAt;
        ClipStore.run(() -> {
            List<File> files = shelf.store.list();
            for (File file : files) {
                if (file.equals(skip) || file.getName().startsWith(timestamp + "-")) continue;
                Bitmap image = ClipStore.thumbnail(file, ClipStore.mime(file));
                if (image == null) continue;
                shelf.main.post(() -> {
                    if (ticket != history || items == null || !shelf.valid() || !shelf.history()) return;
                    ImageButton button = new ImageButton(shelf.service);
                    button.setContentDescription(ClipShelf.text("Bild einfügen", "Paste image"));
                    button.setFilterTouchesWhenObscured(true);
                    button.setEnabled(ClipboardImages.compatible(shelf.editor, ClipStore.mime(file)));
                    button.setOnClickListener(v -> { if (v.isShown()) shelf.paste(file); });
                    tile(button, "").setImageBitmap(image);
                    items.addView(button, items.getChildCount() - 1, new LinearLayout.LayoutParams(dp(68), dp(56)));
                });
            }
        });
    }

    void historyChanged() {
        if (strip != null) {
            clearPanel();
            onGlobalLayout();
        }
    }

    private void clearPanel() {
        history++;
        if (items != null) items.removeAllViews();
        remove(strip);
        strip = null;
        items = null;
    }

    void close() {
        closed = true;
        version++;
        shelf.main.removeCallbacks(layout);
        ViewTreeObserver current = observer.isAlive() ? observer : root.getViewTreeObserver();
        if (current.isAlive()) current.removeOnGlobalLayoutListener(this);
        release();
        clearPanel();
        first = second = null;
    }
}
