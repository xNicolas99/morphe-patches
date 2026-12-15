package org.ungoogled.samsungkeyboard;

import android.content.res.AssetManager;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.view.View;
import android.widget.TextView;

/** Scoped to the emoji grid and previews. Never rewrite a label, span or input event. */
public final class GalaxyEmoji {
    private static boolean attempted;
    private static Typeface cached;

    private GalaxyEmoji() {}

    private static synchronized Typeface load(AssetManager assets) {
        if (!attempted) {
            attempted = true;
            cached = new Typeface.Builder(assets, "honeyboard_emoji/emoji.ttf").build();
        }
        return cached;
    }

    public static void apply(TextView view) {
        if (view == null) return;
        try {
            Typeface face = load(view.getContext().getAssets());
            if (face != null) view.setTypeface(face);
        } catch (RuntimeException | LinkageError ignored) {
            // Keep the stock view on devices rejecting the private font.
        }
    }

    public static void apply(View parent, Paint paint) {
        if (parent == null || paint == null) return;
        try {
            Typeface face = load(parent.getContext().getAssets());
            if (face != null) paint.setTypeface(face);
        } catch (RuntimeException | LinkageError ignored) {
            // The existing bitmap renderer remains usable.
        }
    }
}
