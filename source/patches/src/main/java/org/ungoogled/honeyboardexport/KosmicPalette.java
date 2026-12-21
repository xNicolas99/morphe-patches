package org.ungoogled.honeyboardexport;

import java.util.LinkedHashMap;
import java.util.Map;

/** One palette shared by the resource compiler, the per-key renderer and the contrast tests. */
public final class KosmicPalette {
    public static final int SHIMMER = 1, MATTE = 2, CONTRAST = 3;
    public static final int FILL = 1, EDGE = 2, OFF = 3;
    public static final int DARK_INK = 0xff081631;
    public final int design, light, effect, duration, accent;
    public final int background, textKey, numberKey, functionKey, outline, ink, hint, special, locked;
    public final int textDown, numberDown, functionDown, pressedInk;

    // Keep the dev.18 values exactly. RGB styles reserve distinct pressed markers for both ink colors.
    private static final int EXTENDED = 0x40000000;
    public static final int COUNT = 10;
    private static final int[][] EXTRA = {
        {0xff100914,0xff381327,0xff2e1021,0xff481c31,0xffcd8990,0xfffff1df,0xffecc9cb,0xffffb1b9},
        {0xff200e21,0xff562440,0xff431c37,0xff50253d,0xffec94ac,0xfffff5ee,0xffffcfe4,0xffffc6d4},
        {0xff020e20,0xff0a3545,0xff08283a,0xff0c3e4f,0xff70becb,0xffe6fdff,0xffa4deec,0xff7ae7ed},
        {0xff100614,0xff361025,0xff240d1d,0xff4c172c,0xffd76d80,0xfffff3eb,0xffffc0cd,0xffff9a94},
        {0xff021317,0xff103932,0xff092c26,0xff0e4038,0xff82cc98,0xfff5fff3,0xffc7e9c6,0xffbcf9af},
        {0xffffe5ee,0xfffff5fa,0xfffff0f8,0xffffc3d5,0xffbb6485,0xff542840,0xff633454,0xffa5ddff},
        {0xffffede1,0xfffff7ea,0xfffff2e4,0xfffdd4c4,0xffab6043,0xff4b251e,0xff683632,0xffffb797}
    };
    public static int rgbLight(int rgb) {
        double y = .2126 * linear(rgb >> 16) + .7152 * linear(rgb >> 8) + .0722 * linear(rgb);
        return y > .179 ? 5 : 4;
    }
    private static double linear(int c) {
        double v = (c & 255) / 255.0;
        return v <= .04045 ? v / 12.92 : Math.pow((v + .055) / 1.055, 2.4);
    }

    public static int encode(int design, int light, int effect, int duration) {
        if (design < 1 || design > COUNT || light < 1 || light > 5 || effect < 1 || effect > 3
                || duration < 60 || duration > 300) throw new IllegalArgumentException("Invalid Kosmic settings");
        if (design > 3 || light > 3) return EXTENDED | duration | (design << 9) | (light << 13) | (effect << 16);
        return duration | (design << 9) | (light << 11) | (effect << 13);
    }

    public KosmicPalette(int config) {
        duration = config & 511;
        boolean extra = (config & EXTENDED) != 0;
        design = (config >> 9) & (extra ? 15 : 3);
        light = extra ? (config >> 13) & 7 : (config >> 11) & 3;
        effect = (config >> (extra ? 16 : 13)) & 3;
        if (encode(design, light, effect, duration) != config) throw new IllegalArgumentException();
        int[] row = design > 3 ? EXTRA[design-4] : null;
        accent = light == 1 ? 0xff77ceff : light == 2 ? 0xff6ce4d0 : light == 3 ? 0xffd2aeff :
                light == 4 ? 0xff301e48 : 0xffa0ddff;
        boolean night = design == CONTRAST, matte = design == MATTE;
        background = row != null ? row[0] : night ? 0xff08060d : matte ? 0xff150f20 : 0xff160f2b;
        textKey = row != null ? row[1] : night ? 0xff1b132c : matte ? 0xff40275e : 0xff543578;
        numberKey = row != null ? row[2] : night ? 0xff161122 : matte ? 0xff2c1c43 : 0xff392659;
        functionKey = row != null ? row[3] : night ? 0xff39265b : matte ? 0xff2b1f3b : 0xff352844;
        outline = row != null ? row[4] : night ? 0xffb397db : matte ? 0xff8865a3 : 0xffa57ac9;
        ink = row != null ? row[5] : night ? 0xffffffff : matte ? 0xfff3eafd : 0xfffaf6ff;
        hint = row != null ? row[6] : night ? 0xffeddffe : matte ? 0xffcfb7eb : 0xffe0cafb;
        special = row != null ? row[7] : night ? 0xffd9c1ff : matte ? 0xffbe9ae3 : 0xffdfbaff;
        locked = 0xffa6eaff;
        // The edge mode uses distinct, nearly identical fills. Samsung compares the colors to
        // decide whether a key needs rebinding. Identical colors can suppress the press entirely.
        textDown = down(textKey);
        numberDown = down(numberKey);
        functionDown = down(functionKey);
        pressedInk = effect != FILL ? ink : light == 4 ? 0xffffffff : light == 5 ? 0xff000000 : DARK_INK;
    }

    public static KosmicPalette load(int saved, int fallback) {
        try {
            return new KosmicPalette(saved);
        } catch (IllegalArgumentException invalid) {
            return new KosmicPalette(fallback);
        }
    }

    public int encoded() {
        return encode(design, light, effect, duration);
    }

    // Duration affects only the animated rim. It never needs a separate Android style.
    public String styleName(String base) {
        if (!"keyboard_dark_theme".equals(base) && !"keyboard_dark_solid_theme".equals(base)) return null;
        return "kosmic_" + design + light + effect + "_" + base;
    }

    private int down(int up) {
        return effect == FILL ? accent : effect == EDGE ? up ^ 1 : up;
    }

    public boolean pressed(int color) {
        return effect != OFF && (color == textDown || color == numberDown || color == functionDown);
    }

    public boolean normal(int color) {
        return color == textKey || color == numberKey || color == functionKey || color == special || color == locked;
    }

    public int bottom(int color) {
        if (design != SHIMMER) return color;
        if (color == textKey) return 0xff382158;
        if (color == numberKey) return 0xff281a3e;
        if (color == functionKey) return 0xff251936;
        if (color == special) return 0xffaee2ff;
        return color;
    }

    private static void both(Map<String,Integer> out, int color, String... names) {
        for (String name : names) {
            out.put(name + "_dark", color);
            out.put(name + "_dark_solid", color);
        }
    }

    public Map<String,Integer> colors() {
        Map<String,Integer> out = new LinkedHashMap<>();
        both(out, background, "keyboard_background");
        both(out, textKey, "text_key_background");
        both(out, numberKey, "number_key_background");
        both(out, functionKey, "function_key_background", "shift_key_background");
        both(out, textDown, "text_key_background_pressed");
        both(out, numberDown, "number_key_background_pressed");
        both(out, functionDown, "function_key_background_pressed", "ctrl_key_pressed_background");
        both(out, outline, "text_key_background_stroke", "number_key_background_stroke",
                "function_key_background_stroke", "shift_key_background_stroke");
        both(out, effect == OFF ? outline : accent, "text_key_background_stroke_pressed",
                "number_key_background_stroke_pressed", "function_key_background_stroke_pressed",
                "ctrl_key_pressed_stroke_color");
        both(out, ink, "text_key_main_label", "function_key_main_icon", "function_key_main_label",
                "shift_key_main_icon");
        both(out, hint, "text_key_secondary_label", "function_key_secondary_label");
        both(out, pressedInk, "text_key_main_label_pressed", "function_key_main_icon_pressed",
                "function_key_main_label_pressed", "shift_key_main_icon_pressed", "ctrl_key_pressed_text_color");
        both(out, effect == FILL ? pressedInk : hint, "text_key_secondary_label_pressed");
        int active = design >= 9 ? 0xff79294a : light >= 4 ? special : accent;
        both(out, active, "function_key_main_label_activated");
        both(out, special, "shift_key_background_shifted", "shift_key_background_stroke_shifted");
        both(out, locked, "shift_key_background_caps_locked", "shift_key_background_stroke_caps_locked");
        both(out, DARK_INK, "shift_key_main_icon_shifted", "shift_key_main_icon_caps_locked");
        out.put("rp_toolbar_background_color_dark", background);
        out.put("rp_toolbar_enable_icon_color_dark", ink);
        out.put("rp_toolbar_select_icon_color_dark", active);
        out.put("candidate_auto_replace_text_color_dark", active);
        return out;
    }
}
