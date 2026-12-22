package org.ungoogled.samsungkeyboard;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.view.View;

import org.ungoogled.honeyboardexport.KosmicPalette;
import java.lang.ref.WeakReference;
import java.util.WeakHashMap;

/** Decorate Samsung's existing key surface. No listener on input, no access to the key or its label. */
public final class Kosmic {
    private Kosmic() {}

    // Replaced only in builds with the Kosmic patch.
    public static int configuration() { return 0; }

    static volatile KosmicPalette COLORS = configuration() == 0 ? null : new KosmicPalette(configuration());
    private static final WeakHashMap<GradientDrawable, Boolean> outlined = new WeakHashMap<>();
    private static final WeakHashMap<View, WeakReference<ValueAnimator>> pulses = new WeakHashMap<>();

    static int candidateBackground(int stock) {
        return COLORS == null ? stock : COLORS.background;
    }

    static int candidateInk(int stock) {
        return COLORS == null ? stock : COLORS.ink;
    }

    // key_bg has a single shape. In key_bg_with_stroke the last layer is the inset fill.
    public static void bind(View key, Drawable drawable) {
        paint(key, drawable, COLORS);
    }

    static void paint(View key, Drawable drawable, KosmicPalette palette) {
        if (palette == null || key == null || !(drawable instanceof LayerDrawable)) return;
        try {
            LayerDrawable layers = (LayerDrawable) drawable;
            int count = layers.getNumberOfLayers();
            if (count != 1 && count != 2) return;
            Drawable fill = layers.getDrawable(count - 1);
            if (!(fill instanceof GradientDrawable)) return;
            GradientDrawable shape = (GradientDrawable) fill;
            ColorStateList colors = shape.getColor();
            if (colors == null || colors.isStateful()) return;
            int color = colors.getDefaultColor();
            boolean down = palette.pressed(color);
            if (!down && !palette.normal(color)) {
                if (outlined.remove(shape) != null) shape.setStroke(0, Color.TRANSPARENT);
                KosmicScene.forget(key);
                layers.setAlpha(255);
                cancel(key);
                return;
            }
            float density = key.getResources().getDisplayMetrics().density;
            KosmicProfile profile = KosmicScene.key(key, palette, down);
            int glow = profile == null ? palette.accent : profile.rgb;
            if (down && profile != null && profile.feedback == KosmicProfile.NONE) {
                down = false;
                color ^= 1; // Undo the edge marker. Leave the key visually unchanged.
                shape.setColor(color);
                if (count == 2 && layers.getDrawable(0) instanceof GradientDrawable)
                    ((GradientDrawable) layers.getDrawable(0)).setColor(palette.outline);
            }
            if (profile != null) {
                layers.setAlpha(down || profile.scene == 0 || profile.strength == 0 ? 255 :
                        Math.round(profile.opacity * 2.55f));
                if (down && palette.effect == KosmicPalette.FILL) shape.setColor(glow);
                if (down && count == 2 && layers.getDrawable(0) instanceof GradientDrawable)
                    ((GradientDrawable) layers.getDrawable(0)).setColor(glow);
                if (profile.stickers) shape.setCornerRadius(density*(profile.design == 9 ? 11 : 6));
            }
            int bottom = palette.bottom(color);
            if (bottom != color) {
                shape.setOrientation(GradientDrawable.Orientation.TOP_BOTTOM);
                shape.setColors(new int[]{color, bottom});
            }
            if (count == 1) {
                int width = Math.max(1, Math.round(density * (down ? 1.6f :
                        palette.design == KosmicPalette.CONTRAST ? 1.25f : .8f)));
                shape.setStroke(width, down ? glow : palette.outline);
                outlined.put(shape, Boolean.TRUE);
            }
            if (down && key.isAttachedToWindow() && key.getWidth() > 0 && key.getHeight() > 0
                    && ValueAnimator.areAnimatorsEnabled() && KosmicScene.allowPulse(key)) {
                // A reused background can still have the previous key's bounds until View.draw().
                // Size the parent first so the halo also respects Samsung's inset fill.
                layers.setBounds(0, 0, key.getWidth(), key.getHeight());
                pulse(key, shape, density, palette, glow);
            }
        } catch (RuntimeException | LinkageError ignored) {
            // OEM drawable or animation not available. The static pressed colors still work.
        }
    }

    private static void cancel(View key) {
        WeakReference<ValueAnimator> reference = pulses.remove(key);
        ValueAnimator old = reference == null ? null : reference.get();
        if (old != null) old.cancel();
    }

    private static void pulse(View key, GradientDrawable shape, float density, KosmicPalette palette, int glow) {
        cancel(key);
        GradientDrawable halo = KosmicScene.pulseHalo(key);
        halo.setColor(Color.TRANSPARENT);
        halo.setStroke(Math.max(2, Math.round(2.2f * density)), glow);
        halo.setCornerRadius(shape.getCornerRadius());
        if (shape.getBounds().isEmpty()) halo.setBounds(0, 0, key.getWidth(), key.getHeight());
        else halo.setBounds(shape.getBounds());
        // The pressed drawable can be replaced before the fade ends. Keep only its insets.
        int leftInset = halo.getBounds().left;
        int topInset = halo.getBounds().top;
        int rightInset = key.getWidth() - halo.getBounds().right;
        int bottomInset = key.getHeight() - halo.getBounds().bottom;
        ValueAnimator animation = ValueAnimator.ofInt(255, 0);
        View.OnLayoutChangeListener resize = (v, l, t, r, b, oldL, oldT, oldR, oldB) -> {
            int right = r - l - rightInset;
            int bottom = b - t - bottomInset;
            if (right <= leftInset || bottom <= topInset) animation.cancel();
            else halo.setBounds(leftInset, topInset, right, bottom);
        };
        animation.setDuration(palette.duration);
        animation.addUpdateListener(a -> halo.setAlpha((Integer) a.getAnimatedValue()));
        animation.addListener(new AnimatorListenerAdapter() {
            @Override public void onAnimationEnd(Animator ignored) {
                key.removeOnLayoutChangeListener(resize);
                key.getOverlay().remove(halo);
                WeakReference<ValueAnimator> current = pulses.get(key);
                if (current != null && current.get() == animation) pulses.remove(key);
            }
        });
        key.getOverlay().add(halo);
        pulses.put(key, new WeakReference<>(animation));
        try {
            key.addOnLayoutChangeListener(resize);
            animation.start();
        } catch (RuntimeException e) {
            pulses.remove(key);
            key.removeOnLayoutChangeListener(resize);
            key.getOverlay().remove(halo);
            throw e;
        }
    }
}
