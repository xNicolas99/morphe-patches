package org.ungoogled.samsungkeyboard;

import android.content.Context;
import java.io.IOException;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.os.SystemClock;
import android.view.View;
import android.widget.TextView;

/** Scoped to the emoji grid and previews. Never rewrite a label, span or input event. */
public final class GalaxyEmoji {
    private static final long RETRY = 5000;
    private static boolean settled;
    private static long next;
    private static Typeface cached;

    private GalaxyEmoji() {}

    private static synchronized Typeface load(Context context) throws IOException {
        // Called for every emoji drawn: after a failure, or before the first unlock, look again only now and then.
        long now = SystemClock.elapsedRealtime();
        if (!settled && now >= next) {
            next = now + RETRY;
            if (!GermanPreload.unlocked(context)) return null;
            PackStore.Snapshot current = GermanPreload.managed(context);
            if (current == null) cached = new Typeface.Builder(context.getAssets(), "honeyboard_emoji/emoji.ttf").build();
            else if (current.hasFont()) cached = new Typeface.Builder(current.font()).build();
            settled = true;
        }
        return cached;
    }

    public static void apply(TextView view) {
        if (view == null) return;
        try {
            Typeface face = load(view.getContext());
            if (face != null) view.setTypeface(face);
        } catch (IOException | RuntimeException | LinkageError ignored) {
            // Keep the stock view on devices rejecting the private font.
        }
    }

    public static void apply(View parent, Paint paint) {
        if (parent == null || paint == null) return;
        try {
            Typeface face = load(parent.getContext());
            if (face != null) paint.setTypeface(face);
        } catch (IOException | RuntimeException | LinkageError ignored) {
            // The existing bitmap renderer remains usable.
        }
    }
}
