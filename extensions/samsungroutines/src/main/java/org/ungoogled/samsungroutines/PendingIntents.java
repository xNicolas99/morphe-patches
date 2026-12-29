package org.ungoogled.samsungroutines;

import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;

import java.util.Map;
import java.util.WeakHashMap;

/**
 * Every PendingIntent.getService / getBroadcast / getForegroundService in the app comes here and is remembered with
 * how it was made, so EventDelegation can keep a registration across a restart of the app (a PendingIntent itself
 * cannot be stored).
 */
public final class PendingIntents {
    private static final Map<PendingIntent, String> RECIPES = new WeakHashMap<>();

    private PendingIntents() {
    }

    /** Flags of the call, not of the PendingIntent it answers. */
    private static final int CALL_FLAGS =
            PendingIntent.FLAG_NO_CREATE | PendingIntent.FLAG_CANCEL_CURRENT | PendingIntent.FLAG_UPDATE_CURRENT;

    private static PendingIntent remember(PendingIntent pi, String type, int requestCode, Intent intent, int flags) {
        if (pi != null && intent != null) {
            synchronized (RECIPES) {
                // Android answers with the one that is there, extras included, unless the call replaces it.
                String made = RECIPES.remove(pi);
                if (made == null || (flags & (PendingIntent.FLAG_CANCEL_CURRENT | PendingIntent.FLAG_UPDATE_CURRENT)) != 0) {
                    made = type + "|" + requestCode + "|" + flags + "|" + intent.toUri(Intent.URI_INTENT_SCHEME);
                }
                // Put anew, so the entry lives as long as this object rather than an equal earlier one.
                RECIPES.put(pi, made);
            }
        }
        return pi;
    }

    public static PendingIntent getService(Context c, int requestCode, Intent intent, int flags) {
        return remember(PendingIntent.getService(c, requestCode, intent, flags), "service", requestCode, intent, flags);
    }

    public static PendingIntent getForegroundService(Context c, int requestCode, Intent intent, int flags) {
        return remember(PendingIntent.getForegroundService(c, requestCode, intent, flags), "fgservice", requestCode, intent, flags);
    }

    public static PendingIntent getBroadcast(Context c, int requestCode, Intent intent, int flags) {
        return remember(PendingIntent.getBroadcast(c, requestCode, intent, flags), "broadcast", requestCode, intent, flags);
    }

    /** How a PendingIntent was made ("type|requestCode|flags|intent URI"), or null if it was not made here. */
    static String recipe(PendingIntent pi) {
        synchronized (RECIPES) {
            return RECIPES.get(pi);
        }
    }

    /**
     * What Android tells PendingIntents apart by, of a recipe: type, request code, lasting flags and the intent without
     * its extras and flags (Intent.filterEquals). The app may ask for the same one with other extras or call flags.
     */
    static String identity(String recipe) {
        try {
            String[] parts = recipe.split("\\|", 4);
            Intent intent = Intent.parseUri(parts[3], Intent.URI_INTENT_SCHEME);
            intent.replaceExtras((android.os.Bundle) null);
            intent.setFlags(0);
            intent.setSourceBounds(null);
            intent.setSelector(null);
            return parts[0] + "|" + parts[1] + "|" + (Integer.parseInt(parts[2]) & ~CALL_FLAGS) + "|"
                    + intent.toUri(Intent.URI_INTENT_SCHEME);
        } catch (Exception e) {
            return recipe;
        }
    }

    /** Makes the PendingIntent a recipe describes again. */
    static PendingIntent make(Context c, String recipe) {
        try {
            String[] parts = recipe.split("\\|", 4);
            int requestCode = Integer.parseInt(parts[1]);
            // One that is there gets the recipe's extras; it is not cancelled, other watches may use it.
            int flags = Integer.parseInt(parts[2]) & ~CALL_FLAGS | PendingIntent.FLAG_UPDATE_CURRENT;
            Intent intent = Intent.parseUri(parts[3], Intent.URI_INTENT_SCHEME);
            switch (parts[0]) {
                case "service":
                    return getService(c, requestCode, intent, flags);
                case "fgservice":
                    return getForegroundService(c, requestCode, intent, flags);
                case "broadcast":
                    return getBroadcast(c, requestCode, intent, flags);
            }
        } catch (Exception e) {
            android.util.Log.w("UA", "cannot remake PendingIntent " + recipe, e);
        }
        return null;
    }
}
