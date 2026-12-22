"""Simulate the Android calls used by Kosmic. The real APK tests check the binding separately."""
from pathlib import Path
import subprocess
from tempfile import TemporaryDirectory

root = Path(__file__).resolve().parents[3]
renderer = root / "extensions/samsungkeyboard/src/main/java/org/ungoogled/samsungkeyboard/Kosmic.java"
palette = root / "patches/src/main/java/org/ungoogled/honeyboardexport/KosmicPalette.java"
stubs = {
    "animation.Animator": "public class Animator {}",
    "animation.AnimatorListenerAdapter": """
        public class AnimatorListenerAdapter { public void onAnimationEnd(Animator a) {} }""",
    "animation.ValueAnimator": """
        public class ValueAnimator extends Animator {
            public static ValueAnimator last;
            public static boolean enabled=true, broken;
            public boolean ended;
            public long ms;
            AnimatorListenerAdapter listener;
            public static boolean areAnimatorsEnabled() { return enabled; }
            public static ValueAnimator ofInt(int a,int b) {
                assert a==255 && b==0;
                return last = new ValueAnimator();
            }
            public void setDuration(long value) { ms=value; }
            public void addListener(AnimatorListenerAdapter l) { listener=l; }
            public void addUpdateListener(java.util.function.Consumer<ValueAnimator> update) { update.accept(this); }
            public Object getAnimatedValue() { return 128; }
            public void start() { if (broken) throw new IllegalStateException(); }
            public void cancel() { ended=true; listener.onAnimationEnd(this); }
        }""",
    "content.res.ColorStateList": """
        public record ColorStateList(int getDefaultColor) { public boolean isStateful() { return false; } }""",
    "graphics.Color": "public class Color { public static final int TRANSPARENT=0; }",
    "graphics.drawable.Drawable": "public class Drawable { public void setAlpha(int alpha) {} }",
    "graphics.drawable.LayerDrawable": """
        public class LayerDrawable extends Drawable {
            Drawable[] items;
            public LayerDrawable(Drawable... items) { this.items=items; }
            public void setBounds(int left,int top,int right,int bottom) {
                assert left==0 && top==0 && right==40 && bottom==60;
            }
            public int getNumberOfLayers() { return items.length; }
            public Drawable getDrawable(int i) { return items[i]; }
        }""",
    "graphics.drawable.GradientDrawable": """
        import android.content.res.ColorStateList;
        public class GradientDrawable extends Drawable {
            public int fill, stroke, width, left, top, right, bottom;
            public int[] gradient;
            public enum Orientation { TOP_BOTTOM }
            public void setOrientation(Orientation o) {}
            public void setColors(int[] colors) { gradient=colors; }
            public void setColor(int c) { fill=c; }
            public ColorStateList getColor() { return new ColorStateList(fill); }
            public void setStroke(int w,int c) { width=w; stroke=c; }
            public void setCornerRadius(float r) {}
            public float getCornerRadius() { return 5; }
            public GradientDrawable getBounds() { return this; }
            public boolean isEmpty() { return true; }
            public void setBounds(int a,int b,int c,int d) {
                assert c>a && d>b;
                left=a; top=b; right=c; bottom=d;
            }
            public void setBounds(GradientDrawable b) {}
            public void setAlpha(int a) { assert a==128; }
        }""",
    "view.View": """
        public class View {
            public interface OnLayoutChangeListener {
                void onLayoutChange(View v,int l,int t,int r,int b,int oldL,int oldT,int oldR,int oldB);
            }
            public OnLayoutChangeListener resize;
            public void addOnLayoutChangeListener(OnLayoutChangeListener l) { assert resize==null; resize=l; }
            public void removeOnLayoutChangeListener(OnLayoutChangeListener l) { assert resize==l; resize=null; }
            public float density = 2;
            public boolean attached = true;
            public int getWidth() { return 40; }
            public int getHeight() { return 60; }
            public View getResources() { return this; }
            public View getDisplayMetrics() { return this; }
            public boolean isAttachedToWindow() { return attached; }
            private final java.util.List<Object> overlay = new java.util.ArrayList<>();
            public java.util.List<Object> getOverlay() { return overlay; }
        }""",
}
test = """
import android.animation.ValueAnimator;
import android.view.View;
import android.graphics.drawable.*;
import org.ungoogled.honeyboardexport.KosmicPalette;
import org.ungoogled.samsungkeyboard.Kosmic;
public class Render {
    public static void main(String[] args) {
        int config = Kosmic.configuration();
        KosmicPalette p = new KosmicPalette(config == 0 ? 0x2a8c : config);
        View key = new View();
        GradientDrawable shape = new GradientDrawable();
        LayerDrawable layers = new LayerDrawable(shape);
        Kosmic.bind(key, null);
        Kosmic.bind(key, new LayerDrawable());
        Kosmic.bind(key, new LayerDrawable(new Drawable()));
        shape.setColor(p.textKey);
        Kosmic.bind(key, layers);
        assert (shape.gradient!=null) == (config!=0 && p.design==KosmicPalette.SHIMMER);
        assert (shape.width>0) == (config!=0);
        shape.setColor(p.textDown);
        Kosmic.bind(key, layers);
        if (config==0 || p.effect==KosmicPalette.OFF) {
            assert key.getOverlay().isEmpty() && ValueAnimator.last==null;
            return;
        }
        assert shape.stroke==p.accent && ValueAnimator.last.ms==p.duration;
        for(int i=0;i<80;i++) {
            ValueAnimator previous=ValueAnimator.last;
            Kosmic.bind(key,layers);
            assert previous.ended && key.getOverlay().size()==1 && key.resize!=null;
        }
        shape.setColor(p.textKey);
        Kosmic.bind(key,layers);
        assert key.getOverlay().size()==1 && shape.stroke==p.outline;
        ValueAnimator.last.cancel();
        assert key.getOverlay().isEmpty() && key.resize==null;
        shape.setColor(p.textDown);
        Kosmic.bind(key,new LayerDrawable(new Drawable(),shape));
        assert key.getOverlay().size()==1;
        shape.setColor(0xffffffff);
        Kosmic.bind(key,layers);
        assert key.getOverlay().isEmpty() && shape.width==0;
        shape.setColor(p.textDown);
        ValueAnimator.enabled=false;
        Kosmic.bind(key,layers);
        assert key.getOverlay().isEmpty();
        ValueAnimator.enabled=true;
        key.attached=false;
        Kosmic.bind(key,layers);
        assert key.getOverlay().isEmpty();
        key.attached=true;
        ValueAnimator.broken=true;
        Kosmic.bind(key,layers);
        assert key.getOverlay().isEmpty() && key.resize==null;
    }
}
"""

with TemporaryDirectory() as temp:
    path = Path(temp)
    for symbol, body in stubs.items():
        package, name = symbol.rsplit(".", 1)
        (path / (name + ".java")).write_text(f"package android.{package};\n{body}")
    original = "int configuration() { return 0; }"
    assert renderer.read_text().count(original) == 1
    (path / "Kosmic.java").write_text(renderer.read_text().replace(
        original, 'int configuration() { return Integer.getInteger("config"); }'))
    (path / "KosmicScene.java").write_text("""
        package org.ungoogled.samsungkeyboard;
        import android.view.View;
        import org.ungoogled.honeyboardexport.KosmicPalette;
        class KosmicProfile { static final int NONE=2; int rgb, scene, strength, opacity, design, feedback; boolean stickers; }
        class KosmicScene {
            static KosmicProfile key(View v, KosmicPalette p, boolean down) { return null; }
            static boolean allowPulse(View v) { return true; }
            static android.graphics.drawable.GradientDrawable pulseHalo(View v) {
                return new android.graphics.drawable.GradientDrawable();
            }
            static void forget(View v) {}
        }""")
    (path / "Render.java").write_text(test)
    subprocess.run(["javac", "--release", "17", "-d", path, palette, *path.glob("*.java")], check=True)
    for config in (0, 0x2a8c, 0x5450, 0x3f2c, 0x6a8c):
        subprocess.run(["java", "-ea", f"-Dconfig={config}", "-cp", path, "Render"], check=True)
print("Kosmic renderer passed simulated repeats, release, cancellation, disabled motion and fallback.")
