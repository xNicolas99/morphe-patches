package org.ungoogled.samsungkeyboard;

import android.content.SharedPreferences;

import org.ungoogled.honeyboardexport.KosmicPalette;

/** Mutable only in the editor. Each installed scene receives its own snapshot. */
final class KosmicProfile {
    static final int LIGHT = 0, RIM = 1, NONE = 2, STARS = 3, RIPPLE = 4, PETALS = 5, BUBBLES = 6, HEART = 7;
    static final int[] SECONDS = {0, 5, 10, 30, 60, -1};
    private static final int[] SCENES = {0,2,3,1,5,6,7,8,9,10,11};
    private static final int[] COLORS = {0,0x77ceff,0xffce7e,0x77ceff,0xff9baa,0xff9baa,
            0x6ce4d0,0xff7383,0xb1ff89,0xff94bb,0x975032};
    int design, scene, rgb, feedback, buddy, strength, size, opacity, duration, idle;
    boolean stickers;
    private int legacyLight;

    KosmicProfile(int design) {
        this.design = design;
        scene = SCENES[design];
        rgb = 0xff000000 | COLORS[design];
        feedback = design >= 9 ? HEART : design == 4 ? RIPPLE : design == 5 ? PETALS :
                design == 6 ? BUBBLES : design == 3 ? LIGHT : STARS;
        buddy = design == 7 ? 3 : design == 9 ? 1 : design == 10 ? 2 : 0;
        strength = design >= 7 ? 90 : 75;
        size = 100;
        opacity = design >= 9 ? 90 : 80;
        duration = 140;
        idle = 2;
        stickers = design >= 9;
    }

    KosmicProfile(KosmicPalette p) {
        this(p.design);
        legacyLight = p.light <= 3 ? p.light : 0;
        rgb = p.accent;
        feedback = p.effect - 1;
        duration = p.duration;
        // Never start a continuous effect for someone who already chose to disable feedback.
        if (feedback == NONE) { idle = 0; buddy = 0; }
    }

    void color(int argb) {
        rgb = 0xff000000 | argb;
        legacyLight = 0;
    }

    boolean hasMotion() {
        return (scene != 0 && strength > 0 && idle != 0) || feedback != NONE || buddy != 0;
    }

    KosmicPalette palette() {
        // Even with lighting off, the wallpaper can still wake on press via the edge marker.
        boolean wakeOnly = feedback == NONE && (buddy != 0 || (scene != 0 && strength != 0 && idle != 0));
        int effect = wakeOnly ? KosmicPalette.EDGE : feedback == NONE ? KosmicPalette.OFF :
                feedback == RIM ? KosmicPalette.EDGE : KosmicPalette.FILL;
        int light = legacyLight == 0 ? KosmicPalette.rgbLight(rgb) : legacyLight;
        return new KosmicPalette(KosmicPalette.encode(design, light, effect, duration));
    }

    String pack() {
        return design + ":" + scene + ":" + rgb + ":" + feedback + ":" + buddy + ":" + strength + ":" +
                size + ":" + opacity + ":" + duration + ":" + idle + ":" + (stickers ? 1 : 0) + ":" + legacyLight;
    }

    private static int field(String[] parts, int i, int min, int max) {
        int v = Integer.parseInt(parts[i]);
        if (v < min || v > max) throw new IllegalArgumentException();
        return v;
    }

    static KosmicProfile unpack(String encoded, KosmicProfile fallback) {
        if (encoded == null || encoded.length() > 96) return fallback;
        try {
            String[] parts = encoded.split(":");
            if (parts.length != 12) return fallback;
            KosmicProfile p = new KosmicProfile(field(parts, 0, 1, KosmicPalette.COUNT));
            if (p.design != fallback.design) return fallback;
            p.scene = field(parts, 1, 0, 11);
            p.rgb = field(parts, 2, -16777216, -1);
            p.feedback = field(parts, 3, 0, HEART);
            p.buddy = field(parts, 4, 0, 3);
            p.strength = field(parts, 5, 0, 100);
            p.size = field(parts, 6, 65, 120);
            p.opacity = field(parts, 7, 60, 100);
            p.duration = field(parts, 8, 60, 300);
            p.idle = field(parts, 9, 0, SECONDS.length-1);
            p.stickers = field(parts, 10, 0, 1) != 0 && p.design >= 9;
            p.legacyLight = field(parts, 11, 0, 3);
            if (p.legacyLight != 0 && p.palette().accent != p.rgb) return fallback;
            return p;
        } catch (IllegalArgumentException ignored) {
            return fallback;
        }
    }

    static KosmicProfile read(SharedPreferences prefs, KosmicProfile fallback) {
        try {
            return unpack(prefs.getString("scene." + fallback.design, null), fallback);
        } catch (ClassCastException ignored) { return fallback; }
    }

    KosmicProfile copy() { return unpack(pack(), new KosmicProfile(design)); }
}
