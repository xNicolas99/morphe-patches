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

    /** Low nine bits hold milliseconds, followed by three two-bit selectors. Zero disables the extension. */
    public static int encode(int design, int light, int effect, int duration) {
        if (design < 1 || design > 3 || light < 1 || light > 3 || effect < 1 || effect > 3
                || duration < 60 || duration > 300) throw new IllegalArgumentException("Invalid Kosmic settings");
        return duration | (design << 9) | (light << 11) | (effect << 13);
    }

    public KosmicPalette(int config) {
        duration = config & 511;
        design = (config >> 9) & 3;
        light = (config >> 11) & 3;
        effect = (config >> 13) & 3;
        if (encode(design, light, effect, duration) != config) throw new IllegalArgumentException();
        accent = light == 1 ? 0xff77ceff : light == 2 ? 0xff6ce4d0 : 0xffd2aeff;
        boolean night = design == CONTRAST, matte = design == MATTE;
        background = night ? 0xff08060d : matte ? 0xff150f20 : 0xff160f2b;
        textKey = night ? 0xff1b132c : matte ? 0xff40275e : 0xff543578;
        numberKey = night ? 0xff161122 : matte ? 0xff2c1c43 : 0xff392659;
        functionKey = night ? 0xff39265b : matte ? 0xff2b1f3b : 0xff352844;
        outline = night ? 0xffb397db : matte ? 0xff8865a3 : 0xffa57ac9;
        ink = night ? 0xffffffff : matte ? 0xfff3eafd : 0xfffaf6ff;
        hint = night ? 0xffeddffe : matte ? 0xffcfb7eb : 0xffe0cafb;
        special = night ? 0xffd9c1ff : matte ? 0xffbe9ae3 : 0xffdfbaff;
        locked = 0xffa6eaff;
        // The edge mode uses distinct, nearly identical fills. Samsung compares the colors to
        // decide whether a key needs rebinding. Identical colors can suppress the press entirely.
        textDown = down(textKey);
        numberDown = down(numberKey);
        functionDown = down(functionKey);
        pressedInk = effect == FILL ? DARK_INK : ink;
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
        both(out, effect == FILL ? DARK_INK : hint, "text_key_secondary_label_pressed");
        both(out, accent, "function_key_main_label_activated");
        both(out, special, "shift_key_background_shifted", "shift_key_background_stroke_shifted");
        both(out, locked, "shift_key_background_caps_locked", "shift_key_background_stroke_caps_locked");
        both(out, DARK_INK, "shift_key_main_icon_shifted", "shift_key_main_icon_caps_locked");
        out.put("rp_toolbar_background_color_dark", background);
        out.put("rp_toolbar_enable_icon_color_dark", ink);
        out.put("rp_toolbar_select_icon_color_dark", accent);
        out.put("candidate_auto_replace_text_color_dark", accent);
        return out;
    }
}
