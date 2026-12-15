import org.ungoogled.honeyboardexport.KosmicPalette;
import java.util.Map;

public final class KosmicChecks {
    private static double channel(int value) {
        double x = (value & 255) / 255.0;
        return x <= .04045 ? x / 12.92 : Math.pow((x + .055) / 1.055, 2.4);
    }

    private static double luminance(int color) {
        return .2126 * channel(color >> 16) + .7152 * channel(color >> 8) + .0722 * channel(color);
    }

    private static void contrast(int a, int b, double minimum) {
        double x = luminance(a), y = luminance(b);
        double ratio = (Math.max(x,y) + .05) / (Math.min(x,y) + .05);
        assert ratio >= minimum : ratio;
    }

    private static void check(int design, int light, int effect, int ms) {
        int packed = KosmicPalette.encode(design, light, effect, ms);
        KosmicPalette p = new KosmicPalette(packed);
        assert p.design == design && p.light == light && p.duration == ms && p.effect == effect;
        assert p.encoded() == packed;
        assert KosmicPalette.load(packed, 0x2a8c).encoded() == packed;
        for (String base : new String[]{"keyboard_dark_theme", "keyboard_dark_solid_theme"}) {
            assert p.styleName(base).equals("kosmic_" + design + light + effect + "_" + base);
        }
        assert p.styleName("keyboard_light_theme") == null;
        assert p.styleName("keyboard_high_contrast_black_black_theme") == null;
        Map<String, Integer> colors = p.colors();
        assert colors.size() == 76;
        assert colors.keySet().stream().allMatch(k -> k.endsWith("_dark") || k.endsWith("_dark_solid"));
        for (int c : new int[]{p.textKey, p.functionKey, p.numberKey}) {
            assert p.normal(c) && !p.pressed(c);
            contrast(p.ink, c, 7);
            contrast(p.ink, p.bottom(c), 7);
            contrast(p.hint, c, 4.5);
            assert (p.bottom(c) != c) == (design == KosmicPalette.SHIMMER);
        }
        for (int c : new int[]{p.textDown, p.functionDown, p.numberDown}) {
            assert p.pressed(c) == (effect != KosmicPalette.OFF);
            assert (c == p.accent) == (effect == KosmicPalette.FILL);
            contrast(p.pressedInk, c, 7);
        }
        contrast(p.ink, p.background, 7);
        contrast(KosmicPalette.DARK_INK, p.special, 7);
        contrast(KosmicPalette.DARK_INK, p.locked, 7);
        assert !p.normal(0xffffffff) && !p.pressed(0xffffffff);
    }

    public static void main(String[] args) {
        assert KosmicPalette.encode(1,1,1,140) == 0x2a8c;
        for (int invalid : new int[]{0, -1, 1, 0x2a01, 0x2bff, 0x12a8c})
            assert KosmicPalette.load(invalid, 0x2a8c).encoded() == 0x2a8c;
        for (int d = 1; d <= 3; d++)
            for (int l = 1; l <= 3; l++)
                for (int e = 1; e <= 3; e++)
                    for (int ms = 60; ms <= 300; ms += 20) check(d,l,e,ms);
        for (int design=1; design<=10;design++) {
            for (int rgb=0;rgb<0x1000000;rgb+=8179) {
                KosmicPalette p = new KosmicPalette(KosmicPalette.encode(design, KosmicPalette.rgbLight(rgb), 1, 140));
                contrast(p.pressedInk, rgb, 4.5);
                contrast(p.textKey,p.ink,7);
                contrast(p.ink,p.functionKey,7);
                contrast(p.textKey,p.hint,4.5);
                assert !p.normal(p.textDown);
                assert p.colors().size()==76;
            }
        }
        System.out.println("Kosmic legacy palettes and RGB ink contrast on all ten themes passed.");
    }
}
