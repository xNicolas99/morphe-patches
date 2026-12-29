package org.ungoogled.samsungkeyboard;

import android.app.KeyguardManager;
import android.content.ClipData;
import android.content.ClipDescription;
import android.content.ClipboardManager;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.inputmethodservice.InputMethodService;
import android.os.Handler;
import android.os.SystemClock;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputConnection;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.Toast;

import static org.ungoogled.samsungkeyboard.ClipInline.populated;
import static org.ungoogled.samsungkeyboard.ClipInline.visible;

/** A short-lived action for the current Android clipboard. Never holds a ClipData or a text snapshot. */
final class ClipPrivatePaste implements ViewTreeObserver.OnGlobalLayoutListener {
    private static final long LIMIT_MS = 60_000;
    private static long usedTimestamp; // Classification callbacks and IME restarts must not re-arm a used copy.

    private final InputMethodService service;
    private final ClipboardManager clipboard;
    private final InputConnection connection;
    private final EditorInfo editor;
    private final int inputType, fieldId;
    private final String app;
    private final long timestamp, deadline;
    private final Handler main;
    private final View root;
    private final ViewTreeObserver observer;
    private final int header, toolbar, candidate, smart, panel, panelHeader, label;
    private final Runnable layout = this::place;
    private final Runnable expire = this::close;
    private boolean closed, posted;
    private Button action;
    private View anchor;
    private FrameLayout.LayoutParams original, reserved;

    static boolean supports(EditorInfo info) {
        int kind = info.inputType & InputType.TYPE_MASK_CLASS;
        return kind == InputType.TYPE_CLASS_TEXT || kind == InputType.TYPE_CLASS_NUMBER
                || kind == InputType.TYPE_CLASS_PHONE;
    }

    private static boolean sensitiveText(ClipDescription description) {
        return description != null && description.getExtras() != null
                && description.getExtras().getBoolean(ClipDescription.EXTRA_IS_SENSITIVE)
                && description.getMimeTypeCount() == 1
                && ClipDescription.MIMETYPE_TEXT_PLAIN.equals(description.getMimeType(0));
    }

    static ClipPrivatePaste offer(InputMethodService service, ClipboardManager clipboard,
                                  ClipDescription description, Handler main) {
        if (!sensitiveText(description)) return null;
        long time = description.getTimestamp();
        long age = System.currentTimeMillis() - time;
        if (time <= 0 || time == usedTimestamp || age < 0 || age >= LIMIT_MS) return null;
        try {
            return new ClipPrivatePaste(service, clipboard, time, LIMIT_MS - age, main);
        } catch (RuntimeException unavailable) {
            return null;
        }
    }

    private ClipPrivatePaste(InputMethodService service, ClipboardManager clipboard,
                             long timestamp, long remaining, Handler main) {
        this.service = service;
        this.clipboard = clipboard;
        this.timestamp = timestamp;
        this.deadline = SystemClock.elapsedRealtime() + remaining;
        this.main = main;
        editor = service.getCurrentInputEditorInfo();
        inputType = editor.inputType;
        fieldId = editor.fieldId;
        app = editor.packageName;
        connection = service.getCurrentInputConnection();
        root = service.getWindow().getWindow().getDecorView();
        header = id("layout_header");
        toolbar = id("layout_toolbar");
        candidate = id("layout_candidate");
        smart = id("layout_smart_candidate");
        panel = id("clipboardPanel");
        panelHeader = id("header_main_view");
        label = id("label");
        observer = root.getViewTreeObserver();
        observer.addOnGlobalLayoutListener(this);
        main.postDelayed(expire, remaining);
        onGlobalLayout();
    }

    private int id(String name) {
        return service.getResources().getIdentifier(name, "id", service.getPackageName());
    }

    private int dp(int value) {
        return Math.round(value * root.getResources().getDisplayMetrics().density);
    }

    private boolean current() {
        return !closed && usedTimestamp != timestamp && SystemClock.elapsedRealtime() < deadline
                && service.getCurrentInputEditorInfo() == editor && editor.inputType == inputType
                && editor.fieldId == fieldId && java.util.Objects.equals(app, editor.packageName)
                && connection != null && service.getCurrentInputConnection() == connection
                && service.getWindow().getWindow().getDecorView() == root;
    }

    @Override public void onGlobalLayout() {
        if (closed || posted) return;
        posted = true;
        main.post(layout);
    }

    // Only use a measured Samsung slot. Never take over the clipboard tool, its title or a suggestion.
    private View target() {
        if (!service.isInputViewShown() || !root.isShown()) return null;
        if (visible(root, panel) != null) {
            View title = visible(visible(root, panelHeader), label);
            if (title == null || !(title.getParent() instanceof FrameLayout)) return null;
            FrameLayout box = (FrameLayout) title.getParent();
            int gap = box.getLayoutDirection() == View.LAYOUT_DIRECTION_RTL
                    ? title.getLeft() - box.getPaddingLeft()
                    : box.getWidth() - box.getPaddingRight() - title.getRight();
            return title.getWidth() > 0 && gap >= dp(88) && box.getHeight() >= dp(32) ? title : null;
        }
        View top = visible(root, header);
        View tools = visible(top, toolbar);
        if (!(top instanceof FrameLayout) || tools == null || tools.getParent() != top
                || !(tools.getLayoutParams() instanceof FrameLayout.LayoutParams)
                || tools.getLayoutParams().width != ViewGroup.LayoutParams.MATCH_PARENT
                || top.getWidth() < dp(300) || top.getHeight() < dp(32) || top.getHeight() > dp(84)
                || populated(top, candidate) || populated(top, smart)) return null;
        return tools;
    }

    private void place() {
        posted = false;
        try {
            if (!current()) {
                close();
                return;
            }
            View next = target();
            if (next != null && next == anchor && action.getParent() == next.getParent()
                    && (reserved == null || reserved == next.getLayoutParams())) return;
            release();
            if (next == null || locked()) return;
            FrameLayout box = (FrameLayout) next.getParent();
            anchor = next;
            boolean tools = anchor.getId() == toolbar;
            if (tools) {
                original = (FrameLayout.LayoutParams) anchor.getLayoutParams();
                reserved = new FrameLayout.LayoutParams(original);
                reserved.setMarginStart(original.getMarginStart() + dp(88));
                anchor.setLayoutParams(reserved);
            }
            action = new Button(box.getContext(), null, android.R.attr.borderlessButtonStyle);
            action.setText(android.R.string.paste);
            action.setAllCaps(false);
            action.setSingleLine();
            action.setPadding(dp(4), 0, dp(4), 0);
            action.setAutoSizeTextTypeUniformWithConfiguration(10, 14, 1, android.util.TypedValue.COMPLEX_UNIT_SP);
            action.setTextColor(Color.WHITE);
            GradientDrawable pill = new GradientDrawable();
            pill.setColor(0xff3e4479);
            pill.setCornerRadius(dp(18));
            action.setBackground(new android.graphics.drawable.RippleDrawable(
                    android.content.res.ColorStateList.valueOf(0x55ffffff), pill, null));
            action.setFilterTouchesWhenObscured(true);
            action.setSaveEnabled(false);
            action.setImportantForContentCapture(View.IMPORTANT_FOR_CONTENT_CAPTURE_NO_EXCLUDE_DESCENDANTS);
            action.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS);
            action.setOnClickListener(this::paste);
            FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(dp(80), Math.min(dp(40), box.getHeight()),
                    Gravity.CENTER_VERTICAL | (tools ? Gravity.START : Gravity.END));
            params.setMargins(dp(4), 0, dp(4), 0);
            box.addView(action, params);
        } catch (RuntimeException incompatible) {
            close();
        }
    }

    private void paste(View view) {
        try {
            if (!canPaste(view)) return;
            // Bind the tap to one exact copy. Never coerce URIs, execute intents or forward spans/metadata.
            ClipDescription now = clipboard.getPrimaryClipDescription();
            if (!sensitiveText(now) || now.getTimestamp() != timestamp) return;
            ClipData clip = clipboard.getPrimaryClip();
            if (clip == null || !sensitiveText(clip.getDescription())
                    || clip.getDescription().getTimestamp() != timestamp || clip.getItemCount() != 1) return;
            ClipData.Item item = clip.getItemAt(0);
            CharSequence value = item.getText();
            if (value == null || value.length() == 0 || item.getHtmlText() != null
                    || item.getUri() != null || item.getIntent() != null || !canPaste(view)) return;
            action.setEnabled(false);
            LocalSuggestions.beforePrivatePaste(service);
            if (!current() || !service.isInputViewShown()) return;
            if (connection.commitText(value.toString(), 1)) usedTimestamp = timestamp;
            else Toast.makeText(service, ClipShelf.text("Einfügen nicht möglich", "Cannot paste"),
                    Toast.LENGTH_SHORT).show();
        } catch (RuntimeException unavailable) {
            // Binder failures can include the submitted text. Never log them or retry in another field.
        } finally {
            close();
        }
    }

    private boolean canPaste(View view) {
        return view == action && view.isEnabled() && view.isShown() && current() && target() == anchor
                && !locked();
    }

    private boolean locked() {
        KeyguardManager keyguard = service.getSystemService(KeyguardManager.class);
        return keyguard == null || keyguard.isDeviceLocked() || keyguard.isKeyguardLocked();
    }

    private void release() {
        if (action != null) {
            action.setOnClickListener(null);
            if (action.getParent() instanceof ViewGroup) ((ViewGroup) action.getParent()).removeView(action);
            action = null;
        }
        if (reserved != null && anchor.getLayoutParams() == reserved) anchor.setLayoutParams(original);
        anchor = null;
        original = reserved = null;
    }

    void close() {
        if (closed) return;
        closed = true;
        main.removeCallbacks(layout);
        main.removeCallbacks(expire);
        ViewTreeObserver current = observer.isAlive() ? observer : root.getViewTreeObserver();
        if (current.isAlive()) current.removeOnGlobalLayoutListener(this);
        try {
            release();
        } catch (RuntimeException detached) {
            // The IME window can go away while Samsung replaces the toolbar.
        }
    }
}
