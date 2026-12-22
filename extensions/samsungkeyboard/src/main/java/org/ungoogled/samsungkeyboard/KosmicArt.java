package org.ungoogled.samsungkeyboard;

import android.content.res.AssetManager;
import android.graphics.*;
import android.graphics.drawable.Drawable;
import android.util.LruCache;

import java.io.InputStream;
import java.io.IOException;
import java.lang.ref.WeakReference;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

/** Decode just the current layers off the input thread. Never animate a video or allocate a frame buffer. */
final class KosmicArt {
    private static final LruCache<String, Bitmap> CACHE = new LruCache<String, Bitmap>(8 * 1024 * 1024) {
        @Override protected int sizeOf(String key, Bitmap value) { return value.getAllocationByteCount(); }
    };
    private static final ThreadPoolExecutor LOADER = new ThreadPoolExecutor(0, 1, 10, TimeUnit.SECONDS,
            new LinkedBlockingQueue<>());
    private static final String[] EXTRA = {"","","","sun","","","moon","aqua","ruby","","",""};
    private static final String[] FRONT = {"","","","","","","","violet","castle","forest","",""};
    final KosmicProfile p;
    private final org.ungoogled.honeyboardexport.KosmicPalette colors;
    private final Paint brush = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final RectF dest = new RectF();
    private final Rect src = new Rect();
    private final Path heart = new Path();
    private Bitmap base, motif, front, friends;

    KosmicArt(KosmicProfile p) {
        this.p = p;
        colors = p.palette();
        heart.moveTo(0, .9f);
        heart.cubicTo(-1.9f,-.5f,-.63f,-1.43f,0,-.6f);
        heart.cubicTo(.63f,-1.43f,1.9f,-.5f,0,.9f);
        heart.close();
    }

    private static Bitmap read(AssetManager assets, String key) {
        if (key.isEmpty()) return null;
        Bitmap cached = CACHE.get(key);
        if (cached != null) return cached;
        try (InputStream stream = assets.open("kosmic/" + key + ".webp")) {
            Bitmap b = BitmapFactory.decodeStream(stream);
            if (b != null) CACHE.put(key, b);
            return b;
        } catch (IOException | RuntimeException e) { return null; }
    }

    void load(KosmicScene scene) {
        WeakReference<KosmicScene> weak = new WeakReference<>(scene);
        AssetManager assets = scene.host.getResources().getAssets();
        android.os.Handler main = new android.os.Handler(android.os.Looper.getMainLooper());
        LOADER.execute(() -> {
            int id = p.strength == 0 ? 0 : p.scene;
            Bitmap a = id == 0 ? null : read(assets, "scene" + id);
            Bitmap b = read(assets, EXTRA[id]);
            Bitmap c = read(assets, FRONT[id]);
            Bitmap d = p.buddy != 0 || p.stickers ? read(assets, "friends") : null;
            main.post(() -> {
                KosmicScene target = weak.get();
                if (target == null || target.art != this) return;
                base = a; motif = b; front = c; friends = d;
                target.redraw();
            });
        });
    }

    private void image(Canvas c, Bitmap b, float x, float y, float scale, float angle) {
        if (b == null) return;
        c.save();
        c.translate(x, y);
        c.rotate(angle);
        c.scale(scale, scale);
        c.drawBitmap(b, -b.getWidth()*.5f, -b.getHeight()*.5f, brush);
        c.restore();
    }

    private static float wave(double angle) { return (float) Math.sin(angle); }
    private void cover(Canvas c, Bitmap b, float w, float h, float t, boolean drift) {
        if (b == null) return;
        float scale = Math.max(w/b.getWidth(), h/b.getHeight()) * (drift ? 1.12f : 1);
        float dx = drift ? w*.05f*wave(t*.26) : 0;
        float dy = drift ? h*.05f*wave(t*.21) : 0;
        image(c,b,w/2+dx,h/2+dy,scale,0);
    }

    boolean draw(Canvas c, int w, int h, float t) {
        c.drawColor(colors.background);
        if (base == null || w == 0 || h == 0) return false;
        int id = p.scene;
        float k = Math.min(w/840f,h/560f), s = k * p.size/100f;
        int alpha = p.strength*255/100;
        brush.setAlpha(alpha);
        if (id == 5) {
            image(c,base,w*.5f,h*.52f,Math.min(w/590f,h/540f),0);
            brush.setColor(0xfff86395);
            brush.setAlpha((int)(alpha*(.07f + .06f*wave(t*1.5))));
            c.drawCircle(w*.5f,h*.49f,Math.min(w,h)*.338f,brush);
        } else cover(c,base,w,h,t,id == 2 || id == 4);
        if (id == 3) {
            // The solar disc has a 125 px radius. Keep it round at every aspect ratio.
            image(c,motif,w*.65f,h*.37f,Math.min(s,Math.min(w,h)*.00265f),t*4.3f);
        } else if (id == 6) {
            image(c,motif,w*.69f,h*.34f,s,0);
        } else if (id == 7) {
            image(c,motif,w*(.66f+.025f*wave(t*.41)),h*(.57f+.04f*wave(t*.47)),s,12+5*wave(t*.43));
            image(c,front,w*.24f,h*(.615f+.05f*wave(t*.44)),s*.58f,-13-5*wave(t*.43));
        } else if (id == 8 || id == 9) {
            if (id == 8) image(c,motif,w*.665f,h*.32f,s,0);
            cover(c, front,w,h,0,false);
        }
        int count = id == 9 ? 28 : 15;
        for (int i=0; i<count; i++) {
            float x = w*((i*.618034f+.04f)%1), y = h*((i*.4633f+.08f)%1);
            float l = .5f+.5f*wave(t*1.36+i*3.47);
            float r = k*(1.9f+3*l);
            if (id >= 6) {
                x += 13*k*wave(t*.6+i);
                y += 14*k*wave(t*.4+i*3);
            }
            if (id == 6 || id == 7 || id >= 10)
                y = h*((y/h+10+(id==6 ? 1 : -1)*(t*.026f%1))%1);
            brush.setColor(id == 9 ? 0xffe6ff80 : id == 6 ? 0xffffb1d5 : id >= 10 ? 0xffdb668f :
                    id == 8 || id == 5 ? 0xffff987c : 0xfff4faff);
            brush.setAlpha((int)(alpha*(.28f+.70f*l)));
            if (id >= 10) {
                c.save(); c.translate(x,y); c.scale(k*8,k*8); c.drawPath(heart,brush); c.restore();
            } else if (id == 6) {
                c.drawOval(x-r,y-r*1.7f,x+r,y+r*1.7f,brush);
            } else {
                c.drawCircle(x,y,r*.72f,brush);
                brush.setAlpha((int)(alpha*.22f*l));
                c.drawCircle(x,y,r*2.7f,brush);
            }
        }
        return true;
    }

    boolean sprite(Canvas canvas, int index, float x, float y, float size) {
        if (friends == null || index < 0 || index > 8) return false;
        src.set(128*index,0,128*(index+1),128);
        dest.set(x-size/2,y-size/2,x+size/2,y+size/2);
        brush.setAlpha(255);
        canvas.drawBitmap(friends,src,dest,brush);
        return true;
    }

    void burst(Canvas c, float x, float y, float r, float f) {
        brush.setColor(p.rgb);
        brush.setAlpha((int)((1-f)*245));
        if (p.feedback == KosmicProfile.RIPPLE) {
            brush.setStyle(Paint.Style.STROKE);
            brush.setStrokeWidth(Math.max(1,r*.055f));
            c.drawCircle(x,y,r*(.3f+1.6f*f),brush);
            brush.setStyle(Paint.Style.FILL);
            return;
        }
        if (p.feedback == KosmicProfile.HEART) {
            c.save(); c.translate(x, y-r*(.8f+f)); c.scale(r*.55f,r*.55f);
            c.drawPath(heart,brush);brush.setStyle(Paint.Style.STROKE);brush.setStrokeWidth(.1f);
            brush.setColor(colors.pressedInk);brush.setAlpha((int)((1-f)*175));
            c.drawPath(heart,brush);brush.setStyle(Paint.Style.FILL);c.restore();
            return;
        }
        for (int i=0;i<5;i++) {
            float cx=x+(i-2)*r*.63f*f, cy=y-r*(.35f+f*(2.2f-.28f*Math.abs(i-2)));
            float a=r*(.12f+.06f*(i%2));
            if (p.feedback==KosmicProfile.BUBBLES) {
                brush.setStyle(Paint.Style.STROKE); brush.setStrokeWidth(Math.max(1,a*.32f));
                c.drawCircle(cx,cy,a,brush);brush.setStyle(Paint.Style.FILL);
            } else if (p.feedback==KosmicProfile.PETALS) {
                c.save(); c.rotate(f*180+i*30,cx,cy);
                c.drawOval(cx-a*.67f,cy-a*1.5f,cx+a*.67f,cy+a*1.5f,brush);c.restore();
            } else {
                c.drawOval(cx-a,cy-a*.26f,cx+a,cy+a*.26f,brush);
                c.drawOval(cx-a*.26f,cy-a,cx+a*.26f,cy+a,brush);
            }
        }
    }
}
