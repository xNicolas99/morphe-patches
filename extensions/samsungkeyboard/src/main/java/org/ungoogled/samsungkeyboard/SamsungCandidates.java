package org.ungoogled.samsungkeyboard;

import android.content.res.ColorStateList;
import android.graphics.Rect;
import android.inputmethodservice.InputMethodService;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ImageButton;
import android.widget.TextView;

/** Own only our row. Never clear Samsung children, change their visibility or replace their listeners. */
final class SamsungCandidates extends LinearLayout implements ViewTreeObserver.OnGlobalLayoutListener {
    private static final String HOLDER =
            "com.samsung.android.honeyboard.textboard.candidate.view.CandidateTableLayout";
    private final InputMethodService service;
    private FrameLayout host;
    private ViewTreeObserver observer;
    private FrameLayout content;
    private final int[] origin = new int[2];
    private final Rect bounds = new Rect();
    private final int rowHeight;
    private boolean pending;

    SamsungCandidates(InputMethodService service) {
        super(service);
        this.service = service;
        rowHeight = Math.round(48 * getResources().getDisplayMetrics().density);
        setGravity(Gravity.CENTER);
        setVisibility(GONE);
        setImportantForAutofill(IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS);
        setImportantForContentCapture(IMPORTANT_FOR_CONTENT_CAPTURE_NO_EXCLUDE_DESCENDANTS);
    }

    // Replaced with the resource ID from the selected input APK only when the user opted in.
    private static int holderId() { return 0; }

    private boolean available(View view) {
        if (!(view instanceof FrameLayout) || !HOLDER.equals(view.getClass().getName()) ||
                !view.isAttachedToWindow() || !view.isShown() || view.getAlpha() <= 0 ||
                view.getWidth() < Math.round(144 * getResources().getDisplayMetrics().density)) return false;
        FrameLayout frame = (FrameLayout) view;
        int containers = 0;
        for (int i = 0; i < frame.getChildCount(); i++) {
            View child = frame.getChildAt(i);
            if (child == this) continue;
            if (!(child instanceof ViewGroup)) return false;
            if (child.getVisibility() == VISIBLE && ((ViewGroup) child).getChildCount() != 0) return false;
            containers++;
        }
        return containers == 2;
    }

    private FrameLayout target() {
        int id = holderId();
        if (id == 0) return null;
        try {
            View decor = service.getWindow().getWindow().getDecorView();
            View frame = decor.findViewById(id);
            if (available(frame)) return (FrameLayout) frame;
        } catch (RuntimeException ignored) {
            // Some ROMs replace the window or the entire candidate container.
        }
        return null;
    }

    private void leaveHost() {
        if (observer != null && observer.isAlive()) observer.removeOnGlobalLayoutListener(this);
        observer = null;
        if (host != null && getParent() == host) host.removeView(this);
        host = null;
    }

    void addTool(View button) {
        addView(button, new LayoutParams(rowHeight, rowHeight));
    }

    /** A non-interactive placeholder during loading, range selections and transient editor failures. */
    void showIdle() {
        removeAllViews();
        TextView label = new TextView(service);
        label.setGravity(Gravity.CENTER);
        label.setTextSize(14);
        label.setText("DE · EN");
        // The full width alone, the rest of it next to a tool.
        addView(label, new LayoutParams(0, rowHeight, 1));
        showRow();
    }

    private void style() {
        boolean dark = getResources().getConfiguration().isNightModeActive();
        int foreground = dark ? Kosmic.candidateInk(0xfff5f5f7) : 0xff19191e;
        setBackgroundColor(dark ? Kosmic.candidateBackground(0xff19191e) : 0xfff1f1f5);
        for (int i = 0; i < getChildCount(); i++) {
            View button = getChildAt(i);
            button.setBackgroundColor(0x00000000);
            if (button instanceof TextView) ((TextView) button).setTextColor(foreground);
            if (button instanceof ImageButton) ((ImageButton) button).setImageTintList(ColorStateList.valueOf(foreground));
        }
    }

    private void leaveWindow() {
        FrameLayout previous = content;
        content = null;
        if (previous != null && getParent() == previous) previous.removeView(this);
        setTranslationY(0);
    }

    void hideRow() {
        // setCandidatesViewShown(false) can synchronously hide the IME again from onFinishInputView.
        // Remove just this view. The window and the framework candidate frame belong to the IME.
        setVisibility(GONE);
        leaveWindow();
        leaveHost();
        removeAllViews();
    }

    private void showWindowRow() {
        leaveHost();
        View root = service.getWindow().getWindow().getDecorView().findViewById(android.R.id.content);
        if (!(root instanceof FrameLayout)) {
            hideRow();
            return;
        }
        if (content != root || getParent() != root) {
            leaveWindow();
            content = (FrameLayout) root;
            setVisibility(INVISIBLE);
            content.addView(this, new FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, rowHeight, Gravity.TOP));
        }
    }

    /** Honeyboard uses a full-height input view. Its own insets describe where the keys actually begin. */
    void position(InputMethodService.Insets out) {
        FrameLayout frame = content;
        if (frame == null || getParent() != frame || getVisibility() == GONE) return;
        int bottom = out.visibleTopInsets;
        int height = getHeight();
        int width = getWidth();
        frame.getLocationInWindow(origin);
        int y = bottom - origin[1] - height;
        boolean region = out.touchableInsets == InputMethodService.Insets.TOUCHABLE_INSETS_REGION;
        if (height <= 0 || width <= 0 || y < 0 || bottom >= origin[1] + frame.getHeight()
                || !frame.isShown() || (region && out.touchableRegion.isEmpty())) {
            if (getVisibility() != INVISIBLE) setVisibility(INVISIBLE);
            return;
        }
        int left = origin[0] + getLeft();
        bounds.set(left, bottom - height, left + width, bottom);
        setTranslationY(y - getTop());
        if (getVisibility() != VISIBLE) setVisibility(VISIBLE);
        out.visibleTopInsets = bounds.top;
        if (out.contentTopInsets >= bounds.top) out.contentTopInsets = bounds.top;
        if (region) out.touchableRegion.union(bounds);
    }

    void showRow() {
        if (getChildCount() == 0) {
            hideRow();
            return;
        }
        style();
        // Once placed above the keyboard, stay there for this editor. Re-entering a Samsung
        // holder every time it briefly empties moves the editor up and down as the user types.
        FrameLayout next = content == null ? target() : null;
        if (next != null) {
            try {
                if (host != next || getParent() != next) {
                    leaveWindow();
                    leaveHost();
                    host = next;
                    host.addView(this, new FrameLayout.LayoutParams(
                            LayoutParams.MATCH_PARENT, rowHeight, Gravity.CENTER_VERTICAL));
                    observer = host.getViewTreeObserver();
                    observer.addOnGlobalLayoutListener(this);
                }
                setVisibility(VISIBLE);
                return;
            } catch (RuntimeException ignored) {
                // A custom container may refuse additional children.
            }
        }
        showWindowRow();
    }

    @Override public void onGlobalLayout() {
        if (host == null || pending || (getParent() == host && available(host))) return;
        // Never change a parent's children during layout. Yield to Samsung before the next draw.
        setVisibility(INVISIBLE);
        pending = true;
        service.getMainExecutor().execute(() -> {
            pending = false;
            if (host == null || getVisibility() != INVISIBLE) return;
            try {
                if (service.isInputViewShown() && LocalSuggestions.current(this)) showWindowRow();
                else hideRow();
            } catch (RuntimeException ignored) {
                hideRow();
            }
        });
    }
}
