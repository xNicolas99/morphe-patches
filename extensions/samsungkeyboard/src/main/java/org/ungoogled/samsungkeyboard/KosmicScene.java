package org.ungoogled.samsungkeyboard;

import android.animation.ValueAnimator;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.os.PowerManager;
import android.os.SystemClock;
import android.view.*;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.WeakHashMap;

import org.ungoogled.honeyboardexport.KosmicPalette;

/** Shares one wallpaper and one bounded foreground per Samsung key container.
 * No child views, touch listeners, key codes, labels, or changes to keyboard height. */
final class KosmicScene extends Drawable implements View.OnAttachStateChangeListener,
        ViewTreeObserver.OnGlobalLayoutListener, Runnable {
    private static final WeakHashMap<View, WeakReference<KosmicScene>> boards = new WeakHashMap<>();
    private static final WeakHashMap<View, Boolean> keys = new WeakHashMap<>();
    private static final View.OnAttachStateChangeListener ready = new View.OnAttachStateChangeListener() {
        public void onViewAttachedToWindow(View v) {
            if (v.getParent() instanceof ViewGroup && keys.containsKey(v)) {
                ViewGroup group = (ViewGroup)v.getParent();
                if (find(group) == null && KosmicRuntime.profile != null)
                    install(group, KosmicRuntime.profile, false);
            }
        }
        public void onViewDetachedFromWindow(View v) {
            KosmicScene s = ownerOf(v);
            if (s != null && s.attached && !s.preview) {
                s.host.removeCallbacks(s.checkKeys);
                s.host.post(s.checkKeys);
            }
        }
    };

    static KosmicScene find(View group) {
        WeakReference<KosmicScene> ref = boards.get(group);
        return ref == null ? null : ref.get();
    }

    private static KosmicScene install(ViewGroup group, KosmicProfile p, boolean preview) {
        try {
            KosmicScene scene = new KosmicScene(group, p, preview);
            boards.put(group, new WeakReference<>(scene));
            group.addOnAttachStateChangeListener(scene);
            if (group.isAttachedToWindow()) scene.onViewAttachedToWindow(group);
            return scene;
        } catch (RuntimeException | LinkageError e) {
            android.util.Log.w("Honeyboard", "[HB-KS-096] " + e.getClass().getSimpleName());
            return null;
        }
    }

    static void preview(ViewGroup group, KosmicProfile p) {
        KosmicScene old = find(group);
        if (old == null) install(group, p.copy(), true);
        else old.configure(p.copy());
    }

    static void changed(KosmicProfile p) {
        for (WeakReference<KosmicScene> ref : new ArrayList<>(boards.values())) {
            KosmicScene s = ref.get();
            if (s != null && !s.preview) s.configure(p);
        }
    }

    static void forget(View key) {
        if (keys.remove(key) != null) key.removeOnAttachStateChangeListener(ready);
        if (key.getParent() instanceof ViewGroup) {
            KosmicScene s = find((View)key.getParent());
            if (s != null && !s.preview) {
                s.host.removeCallbacks(s.checkKeys);
                s.host.post(s.checkKeys);
            }
        }
    }

    private final Runnable checkKeys = this::releaseEmpty;
    private void releaseEmpty() {
        for (int i=0;i<host.getChildCount();i++) if (keys.containsKey(host.getChildAt(i))) return;
        stop();
        removeListeners(host, this);
    }

    static KosmicProfile key(View key, KosmicPalette palette, boolean down) {
        ViewGroup group = key.getParent() instanceof ViewGroup ? (ViewGroup)key.getParent() : null;
        KosmicScene scene = ownerOf(key);
        if (scene == null || !scene.preview) {
            if (KosmicRuntime.profile == null) return null;
            if (keys.put(key, Boolean.TRUE) == null) key.addOnAttachStateChangeListener(ready);
            if (group != null && key.isAttachedToWindow() && scene == null)
                scene = install(group, KosmicRuntime.profile, false);
        }
        if (scene == null) return KosmicRuntime.profile;
        if (down && key.isAttachedToWindow()) scene.press(key);
        return scene.art.p;
    }

    private static KosmicScene ownerOf(View key) {
        if (!(key.getParent() instanceof View)) return null;
        View parent = (View) key.getParent();
        KosmicScene direct = find(parent);
        if (direct != null || !(parent.getParent() instanceof View)) return direct;
        KosmicScene outer = find((View)parent.getParent());
        return outer != null && outer.preview ? outer : null;
    }

    static boolean allowPulse(View key) {
        KosmicScene s = ownerOf(key);
        return s == null || (s.active && !s.reduced());
    }

    static GradientDrawable pulseHalo(View key) {
        KosmicScene scene = ownerOf(key);
        KosmicMeter sample = scene == null ? null : scene.meter;
        if (sample == null || !sample.testing()) return new GradientDrawable();
        return new GradientDrawable() {
            @Override public void draw(Canvas c) {
                super.draw(c);
                if (getAlpha() != 0 && !getBounds().isEmpty()) sample.effectDrawn();
            }
        };
    }

    final ViewGroup host;
    private final boolean preview;
    private final PowerManager power;
    private final Rect visible = new Rect();
    private final Foreground front = new Foreground();
    private final float density;
    private final Drawable previous;
    private final Drawable wallpaper;
    KosmicArt art;
    private KosmicMeter meter;
    private boolean attached, active, moving, saving, receiver;
    private static void removeListeners(ViewGroup group, KosmicScene scene) {
        group.removeOnAttachStateChangeListener(scene);
        boards.remove(group);
    }
    private long until, last, elapsed, lastCheck;
    private final BroadcastReceiver changes = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) {
            if (!attached) return;
            saving = power != null && power.isPowerSaveMode();
            if (saving) front.clear();
            if (Intent.ACTION_SCREEN_OFF.equals(i.getAction())) hide();
            else {
                if (meter != null && meter.testing() && Intent.ACTION_POWER_CONNECTED.equals(i.getAction()))
                    meter.check(true);
                lastCheck = 0;
                sync();
                if (active) run();
            }
        }
    };

    private KosmicScene(ViewGroup group, KosmicProfile p, boolean sample) {
        host = group;
        preview = sample;
        density = host.getResources().getDisplayMetrics().density;
        power = host.getContext().getSystemService(PowerManager.class);
        previous = host.getBackground();
        if (previous == null) wallpaper = this;
        else {
            LayerDrawable layer = new LayerDrawable(new Drawable[]{previous,this});
            layer.setPaddingMode(LayerDrawable.PADDING_MODE_STACK);
            wallpaper = layer;
        }
        configure(p);
    }

    private void configure(KosmicProfile p) {
        hide();
        art = new KosmicArt(p);
        front.clear();
        meter = null;
        if (!preview) {
            try { meter = new KosmicMeter(host.getContext(), p); }
            catch (RuntimeException ignored) { /* The phone may still be locked. */ }
        }
        art.load(this);
        if (attached) { sync(); redraw(); }
    }

    @Override public void onViewAttachedToWindow(View view) {
        if (attached) return;
        attached = true;
        host.setBackground(wallpaper);
        host.getOverlay().add(front);
        host.getViewTreeObserver().addOnGlobalLayoutListener(this);
        IntentFilter filter = new IntentFilter(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED);
        filter.addAction(Intent.ACTION_SCREEN_OFF);
        filter.addAction(Intent.ACTION_SCREEN_ON);
        filter.addAction(Intent.ACTION_POWER_CONNECTED);
        try {
            host.getContext().registerReceiver(changes, filter, Context.RECEIVER_NOT_EXPORTED);
            receiver = true;
        } catch (RuntimeException ignored) {}
        host.post(this);
    }

    @Override public void onViewDetachedFromWindow(View view) { stop(); }

    private void stop() {
        if (!attached) return;
        attached = false;
        hide();
        if (receiver) {
            try { host.getContext().unregisterReceiver(changes); } catch (RuntimeException ignored) {}
            receiver = false;
        }
        host.removeCallbacks(checkKeys);
        if (host.getViewTreeObserver().isAlive()) host.getViewTreeObserver().removeOnGlobalLayoutListener(this);
        host.getOverlay().remove(front);
        if (host.getBackground() == wallpaper) host.setBackground(previous);
    }

    private void hide() {
        host.removeCallbacks(this);
        if (meter != null) {
            if (meter.testing()) meter.check((power != null && power.isPowerSaveMode()) || !ValueAnimator.areAnimatorsEnabled());
            meter.close();
        }
        active = moving = false;
        last = 0;
        front.clear();
    }

    @Override public boolean setVisible(boolean visible, boolean restart) {
        boolean changed = super.setVisible(visible, restart);
        if (attached && changed) {
            if (visible) host.post(this);
            else hide();
        }
        return changed;
    }

    @Override public void onGlobalLayout() {
        if (!attached) return;
        front.setBounds(0,0,host.getWidth(),host.getHeight());
        sync();
    }

    private void sync() {
        boolean shown = attached && host.isShown() && host.getWindowVisibility() == View.VISIBLE &&
                host.getBackground() == wallpaper && host.getGlobalVisibleRect(visible)
                && (power == null || power.isInteractive());
        if (active == shown) return;
        if (!shown) { hide(); return; }
        active = true;
        front.setBounds(0,0,host.getWidth(),host.getHeight());
        saving = power != null && power.isPowerSaveMode();
        if (meter != null) meter.open();
        lastCheck = 0;
        wake(SystemClock.uptimeMillis());
        host.post(this);
    }

    private boolean reduced() {
        return saving || !ValueAnimator.areAnimatorsEnabled() || (meter != null && meter.control());
    }

    private void wake(long now) {
        int seconds = KosmicProfile.SECONDS[art.p.idle];
        until = seconds < 0 ? Long.MAX_VALUE : now + seconds * 1000L;
    }

    private void press(View key) {
        if (!active) sync();
        if (!active) return;
        if (meter != null && meter.testing()) meter.keyActivity();
        long now = SystemClock.uptimeMillis();
        wake(now);
        if (!reduced()) front.hit(key,now);
        if (!moving) run();
    }

    @Override public void run() {
        host.removeCallbacks(this);
        if (!attached) return;
        sync();
        if (!active) return;
        long now = SystemClock.uptimeMillis();
        if (now-lastCheck >= 2000 || lastCheck == 0 ||
                (meter != null && meter.testing() && meter.nextCheckDelay() == 0)) {
            saving = power != null && power.isPowerSaveMode();
            if (meter != null && meter.testing()) {
                boolean control = meter.control();
                meter.check(saving || !ValueAnimator.areAnimatorsEnabled());
                if (control != meter.control()) wake(now);
            }
            lastCheck = now;
        }
        boolean play = art.p.scene != 0 && art.p.strength != 0 && now < until && !reduced();
        if (meter != null) meter.motion(play);
        if (play && moving) elapsed += Math.min(250, now-last);
        moving = play;
        last = now;
        if (moving) invalidateSelf();
        host.removeCallbacks(this);
        boolean testing = meter != null && meter.testing();
        if (moving || testing) {
            long delay = moving ? Math.min(100, until-now) : 2000;
            if (testing) delay = Math.min(delay, meter.nextCheckDelay());
            host.postDelayed(this, Math.max(1, delay));
        }
    }

    void redraw() { invalidateSelf(); front.invalidateSelf(); }

    @Override public void draw(Canvas canvas) {
        Rect b = getBounds();
        canvas.save();
        canvas.clipRect(b);
        canvas.translate(b.left, b.top);
        boolean rendered = art.draw(canvas,b.width(),b.height(),elapsed/1000f);
        if (rendered && moving && meter != null) meter.backgroundDrawn(elapsed);
        canvas.restore();
    }
    @Override public void setAlpha(int alpha) {}
    @Override public void setColorFilter(ColorFilter filter) {}
    @Override public int getOpacity() { return PixelFormat.OPAQUE; }

    /** At most three simultaneous bursts. Temporary on-screen geometry only. */
    private final class Foreground extends Drawable implements Runnable {
        private final long[] starts = new long[3];
        private final float[] xs = new float[3], ys = new float[3], rs = new float[3];
        private int index;
        private long hop;
        private float from, to;

        void clear() {
            host.removeCallbacks(this);
            java.util.Arrays.fill(starts,0);
            hop = 0;
            from = to = 0;
            invalidateSelf();
        }

        void hit(View key, long now) {
            float x = key.getX()+key.getWidth()*.5f;
            float offset = preview && key.getParent()!=host ? ((View) key.getParent()).getY() : 0;
            if (art.p.buddy != 0) {
                from = to == 0 ? host.getWidth()*.5f : to;
                to = x; hop = now;
            }
            if (art.p.feedback >= KosmicProfile.STARS) {
                index = (index+1)%starts.length;
                xs[index] = x;
                ys[index] = offset+key.getY()+key.getHeight()*.45f;
                rs[index] = Math.min(key.getWidth(),key.getHeight())*.48f;
                starts[index] = now;
            }
            run();
        }

        @Override public void run() {
            host.removeCallbacks(this);
            if (!active) return;
            invalidateSelf();
            long now = SystemClock.uptimeMillis();
            boolean again = hop != 0 && now-hop < 250;
            for (long start : starts) if (start != 0 && now-start < art.p.duration+220) again = true;
            if (again) host.postDelayed(this, 33);
        }

        @Override public void draw(Canvas c) {
            if (!active) return;
            KosmicProfile p = art.p;
            if (p.stickers) {
                int columns = preview ? 6 : 1;
                for (int i=0;i<host.getChildCount()*columns;i++) {
                    View row = host.getChildAt(i/columns);
                    View v = preview ? ((ViewGroup)row).getChildAt(i%columns) : row;
                    if (v == null) continue;
                    if ((!preview && !keys.containsKey(v)) || v.getVisibility() != View.VISIBLE) continue;
                    float s = Math.min(v.getWidth(),v.getHeight())*.37f;
                    int icon = i%5 == 0 ? p.buddy == 2 ? 1 : 0 : 3 + (i*5+p.design)%6;
                    art.sprite(c,icon,v.getX()+v.getWidth()-s*.57f,(preview ? row.getY():0)+v.getY()+v.getHeight()-s*.50f,s);
                }
            }
            long now = SystemClock.uptimeMillis();
            if (p.buddy != 0) {
                float f = Math.min(1,(now-hop)/250f);
                float size = Math.min(host.getHeight()*.25f,preview ? 24*density : 15*density);
                if (!preview && host.getChildCount()>0) {
                    float height = host.getChildAt(0).getHeight();
                    if (height>0) size = Math.min(size, height*.32f);
                }
                float x = to == 0 ? host.getWidth()*.5f : from+(to-from)*f;
                // Keep the companion at the upper edge, outside the center of the key legends.
                boolean rendered = art.sprite(c,p.buddy-1,Math.max(size/2,Math.min(host.getWidth()-size/2,x)),
                        size*(.60f-.10f*(float)Math.sin(f*Math.PI)),size);
                if (rendered && hop != 0 && f < 1 && meter != null) meter.effectDrawn();
            }
            for (int i=0;i<starts.length;i++) {
                if (starts[i] == 0) continue;
                float f = (now-starts[i])/(float)(p.duration+220);
                if (f < 1) {
                    art.burst(c,xs[i],ys[i],rs[i],f);
                    if (rs[i] > 0 && meter != null) meter.effectDrawn();
                }
            }
        }
        @Override public void setAlpha(int a) {}
        @Override public void setColorFilter(ColorFilter f) {}
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }
}
