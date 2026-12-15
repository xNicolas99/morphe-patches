package org.ungoogled.samsungkeyboard;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;

import org.ungoogled.honeyboardexport.KosmicPalette;

/** Embedded below Samsung's four standard theme tiles, inside its existing scroll container. */
public final class KosmicSettings extends LinearLayout {
    private static final int PAPER = 0xff191326, TEXT = 0xfff8f3ff, MUTED = 0xffd5c7e9;
    private static final int[] ACCENTS = {0xff77ceff, 0xff6ce4d0, 0xffd2aeff};
    private final Button[][] choices = new Button[3][3];
    private final Button[] sample = new Button[6];
    private LinearLayout keys;
    private TextView duration, status;
    private SeekBar slider;
    private KosmicPalette value;
    private final boolean de;

    public static void attach(View list) {
        if (list == null || Kosmic.configuration() == 0) return;
        try {
            if (!(list.getParent() instanceof LinearLayout)) return;
            LinearLayout parent = (LinearLayout) list.getParent();
            if (parent.getOrientation() != VERTICAL) return;
            for (int i=0; i<parent.getChildCount(); i++)
                if (parent.getChildAt(i) instanceof KosmicSettings) return;
            KosmicSettings panel = new KosmicSettings(list.getContext());
            LayoutParams params = new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
            params.setMargins(panel.dp(14), panel.dp(14), panel.dp(14), panel.dp(112));
            parent.addView(panel, parent.indexOfChild(list) + 1, params);
        } catch (RuntimeException | LinkageError e) {
            android.util.Log.w("Honeyboard", "[HB-KS-090] " + e.getClass().getSimpleName());
        }
    }

    private KosmicSettings(Context context) {
        super(context);
        value = KosmicRuntime.current(context);
        de = "de".equals(getResources().getConfiguration().getLocales().get(0).getLanguage());
        setOrientation(VERTICAL);
        setPadding(dp(12), dp(14), dp(12), dp(14));
        setBackground(box(PAPER, 22, 0));
        setForceDarkAllowed(false);
        TextView title = label(tr("Tastendesign", "Key design"), 19, TEXT);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setAccessibilityHeading(true);
        label(tr("Für „Dunkel“ und „Ganz dunkel“", "For Dark and Solid dark"), 13, MUTED);
        options(0, new String[]{"Kosmic\nShimmer", "Deep\nPurple", tr("Klare\nNacht", "Clear\nNight")});
        heading(tr("Leuchtfarbe", "Glow color"));
        options(1, new String[]{tr("Eisblau", "Ice blue"), tr("Türkis", "Teal"), tr("Flieder", "Lilac")});
        heading(tr("Leuchteffekt", "Press effect"));
        options(2, new String[]{tr("Ganze Taste", "Full key"), tr("Nur Rand", "Outline"), tr("Aus", "Off")});
        duration = heading("");
        slider = new SeekBar(context);
        slider.setMax(12);
        slider.setProgress(Math.round((value.duration - 60) / 20f));
        slider.setContentDescription(tr("Leuchtdauer des Randes", "Edge glow duration"));
        slider.setMinimumHeight(dp(48));
        addView(slider, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));
        slider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar bar, int progress, boolean user) {
                if (user) {
                    value = new KosmicPalette(KosmicPalette.encode(value.design, value.light, value.effect, 60 + progress*20));
                    syncDuration();
                    schedule();
                }
            }
            @Override public void onStartTrackingTouch(SeekBar bar) {}
            @Override public void onStopTrackingTouch(SeekBar bar) { flush(); }
        });
        label(tr("Vorschau · Taste antippen", "Preview · Tap a key"), 13, MUTED);
        keys = row();
        for (int i=0; i<sample.length; i++) {
            Button key = cell(keys, String.valueOf("QWERTZ".charAt(i)), 18);
            key.setOnClickListener(v -> {
                paint(key, true);
                key.postDelayed(() -> paint(key, false), 90);
            });
            sample[i] = key;
        }
        status = label("", 13, MUTED);
        status.setAccessibilityLiveRegion(ACCESSIBILITY_LIVE_REGION_POLITE);
        Button reset = new Button(context);
        reset.setAllCaps(false);
        reset.setText(tr("Auf Morphe-Startwerte zurücksetzen", "Restore Morphe defaults"));
        reset.setTextSize(14);
        reset.setMinHeight(dp(48));
        reset.setMinWidth(0);
        reset.setTextColor(TEXT);
        reset.setBackground(box(0xff352849, 16, 0));
        reset.setOnClickListener(v -> {
            value = new KosmicPalette(Kosmic.configuration());
            slider.setProgress(Math.round((value.duration - 60)/20f));
            update();
            persist();
        });
        addView(reset, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));
        update();
        status.setText(tr("Änderungen werden automatisch gespeichert.", "Changes are saved automatically."));
    }

    private String tr(String german, String english) { return de ? german : english; }
    private int dp(int d) { return Math.round(d * getResources().getDisplayMetrics().density); }
    private GradientDrawable box(int color, int radius, int stroke) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(radius));
        if (stroke != 0) g.setStroke(dp(2), stroke);
        return g;
    }
    private TextView label(String name, int size, int ink) {
        TextView t = new TextView(getContext());
        t.setText(name);
        t.setTextSize(size);
        t.setTextColor(ink);
        t.setPadding(dp(4), dp(3), dp(4), dp(6));
        addView(t);
        return t;
    }
    private TextView heading(String name) {
        TextView t = label(name, 15, TEXT);
        t.setPadding(dp(4), dp(12), dp(4), dp(4));
        t.setTypeface(Typeface.DEFAULT_BOLD);
        return t;
    }
    private LinearLayout row() {
        LinearLayout l = new LinearLayout(getContext());
        l.setOrientation(HORIZONTAL);
        l.setGravity(Gravity.CENTER);
        addView(l, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));
        return l;
    }
    private Button cell(LinearLayout row, String name, int size) {
        Button b = new Button(getContext());
        b.setMinWidth(0);
        b.setMinimumWidth(0);
        b.setMinHeight(dp(48));
        b.setMinimumHeight(dp(48));
        b.setAllCaps(false);
        b.setTextSize(size);
        b.setText(name);
        b.setTextColor(TEXT);
        b.setGravity(Gravity.CENTER);
        b.setPadding(dp(2), dp(6), dp(2), dp(6));
        b.setStateListAnimator(null);
        b.setBackgroundTintList(null);
        LayoutParams p = new LayoutParams(0, LayoutParams.MATCH_PARENT, 1f);
        p.setMargins(dp(2), dp(3), dp(2), dp(3));
        row.addView(b, p);
        return b;
    }
    private void options(int group, String[] names) {
        LinearLayout r = row();
        for (int i=0; i<3; i++) {
            int pick = i + 1;
            Button b = cell(r, names[i], 13);
            choices[group][i] = b;
            b.setOnClickListener(v -> {
                value = new KosmicPalette(KosmicPalette.encode(
                        group == 0 ? pick : value.design, group == 1 ? pick : value.light,
                        group == 2 ? pick : value.effect, value.duration));
                update();
                persist();
            });
        }
    }
    private void syncDuration() {
        boolean enabled = value.effect != KosmicPalette.OFF;
        slider.setEnabled(enabled);
        duration.setText(tr("Leuchtdauer", "Glow duration") + " · " + value.duration + " ms");
        slider.setStateDescription(value.duration + " ms");
        slider.setProgressTintList(ColorStateList.valueOf(value.accent));
        slider.setThumbTintList(ColorStateList.valueOf(value.accent));
    }
    private void update() {
        int[] selected = {value.design, value.light, value.effect};
        for (int group=0; group<3; group++) {
            for (int i=0; i<3; i++) {
                Button b = choices[group][i];
                boolean active = i + 1 == selected[group];
                int bg = 0xff30263f;
                if (group == 0) bg = new KosmicPalette(KosmicPalette.encode(i+1, 1, 1, 140)).textKey;
                if (group == 1) bg = ACCENTS[i];
                if (group == 2 && active) bg = value.accent;
                int ink = group == 1 || (group == 2 && active) ? KosmicPalette.DARK_INK : TEXT;
                b.setTextColor(ink);
                b.setTypeface(active ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
                b.setSelected(active);
                b.setStateDescription(active ? tr("Ausgewählt", "Selected") : null);
                b.setBackground(box(bg, 13, active ? Color.WHITE : 0));
                b.setCompoundDrawablesWithIntrinsicBounds(null, null, null, null);
                if (active) {
                    GradientDrawable tick = box(ink, 2, 0);
                    tick.setSize(dp(22), dp(3));
                    b.setCompoundDrawablesWithIntrinsicBounds(null, null, null, tick);
                    b.setCompoundDrawablePadding(dp(3));
                }
            }
        }
        syncDuration();
        keys.setBackground(box(value.background, 12, 0));
        keys.setPadding(dp(4), dp(4), dp(4), dp(4));
        for (Button key : sample) paint(key, false);
    }
    private void paint(Button key, boolean pressed) {
        int fill = pressed ? value.textDown : value.textKey;
        key.setTextColor(pressed ? value.pressedInk : value.ink);
        LayerDrawable layers = new LayerDrawable(new Drawable[]{box(fill, 8, 0)});
        key.setBackground(layers);
        Kosmic.paint(key, layers, value);
    }

    private final Runnable delayed = this::persist;
    private boolean pending;
    private void schedule() {
        pending = true;
        removeCallbacks(delayed);
        postDelayed(delayed, 180);
    }
    private void flush() {
        if (pending) persist();
    }
    private void persist() {
        pending = false;
        removeCallbacks(delayed);
        if (KosmicRuntime.save(getContext(), value)) {
            status.setText(tr("Auf diesem Gerät gespeichert", "Saved on this device"));
        } else {
            status.setText(tr("Speichern fehlgeschlagen · HB-KS-091", "Could not save · HB-KS-091"));
        }
    }
    @Override protected void onDetachedFromWindow() {
        flush();
        super.onDetachedFromWindow();
    }
}
