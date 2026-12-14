package org.ungoogled.samsungkeyboard;

import android.inputmethodservice.InputMethodService;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.widget.FrameLayout;
import android.widget.LinearLayout;

/** Own only our row. Never clear Samsung children, change their visibility or replace their listeners. */
final class SamsungCandidates extends LinearLayout implements ViewTreeObserver.OnGlobalLayoutListener {
    private static final String HOLDER =
            "com.samsung.android.honeyboard.textboard.candidate.view.CandidateTableLayout";
    private final InputMethodService service;
    private FrameLayout host;
    private ViewTreeObserver observer;
    private boolean androidRow;
    private boolean pending;

    SamsungCandidates(InputMethodService service) {
        super(service);
        this.service = service;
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

    void hideRow() {
        setVisibility(GONE);
        leaveHost();
        if (androidRow) service.setCandidatesViewShown(false);
        removeAllViews();
    }

    private void showAndroid() {
        leaveHost();
        if (!androidRow || getParent() == null) service.setCandidatesView(this);
        androidRow = true;
        setVisibility(VISIBLE);
        service.setCandidatesViewShown(true);
    }

    void showRow() {
        FrameLayout next = target();
        if (next != null) {
            try {
                if (host != next || getParent() != next) {
                    leaveHost();
                    if (androidRow) {
                        service.setCandidatesViewShown(false);
                        if (getParent() instanceof ViewGroup) ((ViewGroup) getParent()).removeView(this);
                        androidRow = false;
                    }
                    host = next;
                    host.addView(this, new FrameLayout.LayoutParams(
                            LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT, Gravity.CENTER_VERTICAL));
                    observer = host.getViewTreeObserver();
                    observer.addOnGlobalLayoutListener(this);
                }
                setVisibility(VISIBLE);
                return;
            } catch (RuntimeException ignored) {
                // A custom container may refuse additional children.
            }
        }
        showAndroid();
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
                if (service.isInputViewShown() && LocalSuggestions.current(this)) showAndroid();
                else hideRow();
            } catch (RuntimeException ignored) {
                leaveHost();
            }
        });
    }
}
