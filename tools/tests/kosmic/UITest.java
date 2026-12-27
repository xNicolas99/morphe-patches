package org.ungoogled.samsungkeyboard;
import android.content.Context;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.widget.*;
import android.view.*;
import android.app.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;
import org.ungoogled.honeyboardexport.KosmicPalette;
@RunWith(RobolectricTestRunner.class)
@org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
@Config(sdk={33,35},manifest=Config.NONE,qualifiers="de-rDE-w360dp-h800dp-night-mdpi")
public class UITest {
    private static View find(View view,String name) {
        if (view instanceof TextView text && name.equals(text.getText().toString())) return view;
        if(view instanceof ViewGroup parent) for(int i=0;i<parent.getChildCount();i++){
           View match=find(parent.getChildAt(i),name);if(match!=null)return match;
        }
        return null;
    }
    private static View byLabel(View v, String name) {
        if (name.equals(v.getContentDescription())) return v;
        if (v instanceof ViewGroup parent) for(int i=0;i<parent.getChildCount();i++){
            View result=byLabel(parent.getChildAt(i),name);
            if(result!=null)return result;
        }
        return null;
    }
    private static void tap(View v,String name){
        View b=find(v,name);assertNotNull(name,b);assertTrue(b.performClick());
    }
    @Test public void glowFollowsReusedKeyBackground() {
        Activity activity = Robolectric.buildActivity(Activity.class).setup().get();
        FrameLayout board = new FrameLayout(activity);
        activity.setContentView(board);
        waitFor(100);
        for (int effect : new int[]{KosmicPalette.FILL, KosmicPalette.EDGE}) {
            KosmicPalette palette = new KosmicPalette(KosmicPalette.encode(1, 1, effect, 140));
            for (int width : new int[]{244, 52, 36, 35, 41, 62, 70, 78, 59}) {
                for (boolean inset : new boolean[]{false, true}) {
                    FrameLayout key = new FrameLayout(activity);
                    board.addView(key, new FrameLayout.LayoutParams(width, 52));
                    key.layout(0, 0, width, 52);
                    GradientDrawable fill = new GradientDrawable();
                    fill.setCornerRadius(6);
                    fill.setColor(width == 35 ? palette.numberDown :
                            width < 52 ? palette.textDown : palette.functionDown);
                    LayerDrawable layers = new LayerDrawable(inset
                            ? new Drawable[]{new GradientDrawable(), fill} : new Drawable[]{fill});
                    if (inset) layers.setLayerInset(1, 2, 1, 3, 1);
                    // Binding precedes View.draw(), so the drawable still has the previous key's size.
                    layers.setBounds(0, 0, width == 244 ? 52 : 244, 52);
                    key.setBackground(layers);
                    Kosmic.paint(key, layers, palette);
                    Object overlay = org.robolectric.util.ReflectionHelpers.getField(key.getOverlay(), "mOverlayViewGroup");
                    java.util.List<Drawable> drawables = org.robolectric.util.ReflectionHelpers.getField(overlay, "mDrawables");
                    assertNotNull("Missing glow for width=" + width + ", inset=" + inset + ", effect=" + effect, drawables);
                    assertEquals(1, drawables.size());
                    Rect expected = inset ? new Rect(2, 1, width - 3, 51) : new Rect(0, 0, width, 52);
                    assertEquals(expected, drawables.get(0).getBounds());
                    // The released key can get a different background and size before the fade ends.
                    key.setBackground(null);
                    key.layout(8, 4, 36, 32);
                    assertEquals(inset ? new Rect(2, 1, 25, 27) : new Rect(0, 0, 28, 28),
                            drawables.get(0).getBounds());
                    key.layout(12, 9, 12 + width, 61);
                    assertEquals(expected, drawables.get(0).getBounds());
                    key.layout(0, 0, 0, 0);
                    assertTrue(drawables.isEmpty());
                    board.removeView(key);
                }
            }
        }
    }
    @Test public void realResources() throws Exception {
        Activity a=Robolectric.buildActivity(Activity.class).setup().get();
        android.content.res.AssetManager assets=android.content.res.AssetManager.class.getDeclaredConstructor().newInstance();
        int cookie=(int)assets.getClass().getMethod("addAssetPath",String.class).invoke(assets,System.getProperty("apk"));
        assertTrue(cookie>0);
        android.content.res.Resources r=new android.content.res.Resources(assets,a.getResources().getDisplayMetrics(),a.getResources().getConfiguration());
        Context c=new android.content.ContextWrapper(a){ @Override public android.content.res.Resources getResources(){ return r; } };
        int n=0;
        for(int d=1;d<=10;d++)for(int l=d>3?4:1;l<=5;l++)for(int e=1;e<=3;e++){
            KosmicPalette p=new KosmicPalette(KosmicPalette.encode(d,l,e,140));
            assertTrue(KosmicRuntime.save(c,p));
            for(int base:new int[]{0x7f140832,0x7f140833}){
                int mapped=KosmicRuntime.style(this,c,base);
                assertNotEquals(base,mapped);
                assertEquals(p.styleName(r.getResourceEntryName(base)),r.getResourceEntryName(mapped));
                android.content.res.Resources.Theme theme=r.newTheme();
                theme.applyStyle(mapped,true);
                int[] attrs={0x7f0408f8,0x7f0408fa,0x7f040900,0x7f04044a};
                int[] expected={p.textKey,p.textDown,p.ink,p.background};
                for(int i=0;i<attrs.length;i++){
                    android.util.TypedValue v=new android.util.TypedValue();
                    assertTrue(theme.resolveAttribute(attrs[i],v,true));
                    assertEquals(expected[i],r.getColor(v.resourceId,theme));
                }
                n++;
            }
            for(int original=0x7f140834;original<=0x7f14083a;original++)
                assertEquals(original,KosmicRuntime.style(this,c,original));
        }
        System.out.println("Android style resolution passed for "+n+" native themes.");
        KosmicRuntime.save(c,new KosmicPalette(0x2a8c));
    }
    private static void waitFor(long delay) {
        org.robolectric.shadows.ShadowLooper.idleMainLooper(delay,java.util.concurrent.TimeUnit.MILLISECONDS);
    }
    private static void picture(View v,String name) throws Exception {
        Thread.sleep(250);
        waitFor(330);
        android.graphics.Bitmap bmap=android.graphics.Bitmap.createBitmap(v.getWidth(),v.getHeight(),android.graphics.Bitmap.Config.ARGB_8888);
        v.draw(new android.graphics.Canvas(bmap));
        try(java.io.FileOutputStream out=new java.io.FileOutputStream(name+android.os.Build.VERSION.SDK_INT+".png")){
            bmap.compress(android.graphics.Bitmap.CompressFormat.PNG,100,out);
        }
    }
    private static void measure(View v){
        v.measure(View.MeasureSpec.makeMeasureSpec(360,View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(780,View.MeasureSpec.EXACTLY));
        v.layout(0,0,360,780);
    }
    @Test public void menu() throws Exception {
        Activity a=Robolectric.buildActivity(Activity.class).setup().get();
        a.getAssets().getClass().getMethod("addAssetPath",String.class).invoke(a.getAssets(),System.getProperty("apk"));
        ScrollView scroll=new ScrollView(a);
        LinearLayout root=new LinearLayout(a);
        root.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(root);
        View list=new View(a);
        root.addView(list,new LinearLayout.LayoutParams(-1,15));
        a.setContentView(scroll);
        KosmicSettings.attach(list);KosmicSettings.attach(list);
        assertEquals(2,root.getChildCount());
        View v=root.getChildAt(1);
        assertNotNull(find(v,"Tastendesign"));
        assertTrue(find(v,"Kosmic Shimmer").isSelected());
        measure(scroll);
        tap(v,"Blutmond");
        measure(scroll);
        picture(v,"panel");
        assertEquals(7,KosmicRuntime.profile.design);
        tap(v,"Motive");tap(v,"Sonne");tap(v,"Katze");
        assertEquals(3,KosmicRuntime.profile.scene);
        measure(scroll);picture(v,"scenes");
        tap(v,"Design");tap(v,"Bonbon");tap(v,"RGB");tap(v,"Herz");tap(v,"Q");
        measure(scroll);picture(v,"rgb");
        SeekBar red=(SeekBar)byLabel(v,"Rot");
        assertNotNull(red);
        red.onKeyDown(KeyEvent.KEYCODE_DPAD_LEFT,new KeyEvent(0,KeyEvent.KEYCODE_DPAD_LEFT));
        waitFor(400);
        assertTrue(android.graphics.Color.red(KosmicRuntime.profile.rgb)<255);
        tap(v,"Akku");tap(v,"1 min");
        assertEquals(4,KosmicRuntime.profile.idle);
        measure(scroll);picture(v,"battery");
        tap(v,"Vergleich vormerken · 2 × 2 Min.");
        assertNotNull(find(v,"Vergleich abbrechen"));
        tap(v,"Vergleich abbrechen");
        tap(v,"Motive");tap(v,"Ohne");tap(v,"RGB");tap(v,"Aus");tap(v,"Akku");tap(v,"Still");
        assertFalse(find(v,"Vergleich vormerken · 2 × 2 Min.").isEnabled());
        tap(v,"10 s");
        assertTrue(find(v,"Vergleich vormerken · 2 × 2 Min.").isEnabled());
        tap(v,"Design");tap(v,"Blutmond");
        assertEquals(3,KosmicRuntime.profile.scene);
        assertEquals(1,KosmicRuntime.profile.buddy);
        tap(v,"Mokka");tap(v,"Motive");tap(v,"Bär");measure(scroll);
        picture(v,"mokka");
        tap(v,"Design");tap(v,"Auf Morphe-Startwerte zurücksetzen");
        assertEquals(0x2a8c,KosmicRuntime.current(a).encoded());
        assertTrue(a.getSharedPreferences("kosmic_usage",0).getAll().keySet().stream().noneMatch(s->s.contains("visible")));
    }

    @Test public void sceneLifetime() throws Exception {
        Activity a=Robolectric.buildActivity(Activity.class).setup().get();
        a.getAssets().getClass().getMethod("addAssetPath",String.class).invoke(a.getAssets(),System.getProperty("apk"));
        LinearLayout board = new LinearLayout(a);
        board.setBackgroundColor(0xff000000);
        var original=board.getBackground();
        KosmicProfile p = new KosmicProfile(8);
        p.idle=1;
        p.color(0xff071528);
        assertTrue(KosmicRuntime.save(a,p));
        for(int i=0;i<6;i++) {
            Button key=new Button(a);
            key.setText("ABCDEF".substring(i,i+1));
            key.setTextColor(p.palette().ink);
            board.addView(key,new LinearLayout.LayoutParams(55,80));
            var shape = new android.graphics.drawable.GradientDrawable();
            shape.setColor(p.palette().textKey);
            var layers=new android.graphics.drawable.LayerDrawable(new android.graphics.drawable.Drawable[]{shape});
            key.setBackground(layers);
            Kosmic.bind(key,layers);
        }
        board.setPadding(0,85,0,0);
        a.setContentView(board,new android.view.ViewGroup.LayoutParams(355,240));
        waitFor(200);
        assertNotNull(KosmicScene.find(board));
        picture(board,"actual");
        waitFor(6000);
        KosmicMeter.settle();
        var prefs=a.getSharedPreferences("kosmic_usage",0);
        String id="k1."+p.pack()+".";
        long active=prefs.getLong(id+"animated",-1), vis=prefs.getLong(id+"visible",-1);
        System.out.println("Durations "+active+" / "+vis);
        assertTrue(vis>=6000);assertTrue(active>4000&&active<5500);
        View b=board.getChildAt(1);
        var shape=new android.graphics.drawable.GradientDrawable();
        shape.setColor(p.palette().textDown);
        var layers=new android.graphics.drawable.LayerDrawable(new android.graphics.drawable.Drawable[]{shape});
        b.setBackground(layers);
        Kosmic.bind(b,layers);waitFor(300);
        assertEquals(p.rgb,shape.getColor().getDefaultColor());
        KosmicMeter.settle();
        assertTrue(prefs.getLong(id+"animated",-1)>active);
        org.robolectric.shadows.ShadowPowerManager pm=org.robolectric.shadow.api.Shadow.extract(
                a.getSystemService(android.os.PowerManager.class));
        pm.setIsPowerSaveMode(true);
        a.sendBroadcast(new android.content.Intent(android.os.PowerManager.ACTION_POWER_SAVE_MODE_CHANGED));
        waitFor(250);KosmicMeter.settle();
        long pause=prefs.getLong(id+"animated",-1);
        waitFor(1000);KosmicMeter.settle();
        assertEquals(pause,prefs.getLong(id+"animated",-1));
        pm.setIsPowerSaveMode(false);
        a.sendBroadcast(new android.content.Intent(android.os.PowerManager.ACTION_POWER_SAVE_MODE_CHANGED));
        waitFor(250);KosmicMeter.settle();
        assertTrue(prefs.getLong(id+"animated",-1)>pause);
        board.setVisibility(View.GONE);
        waitFor(200);
        KosmicMeter.settle();
        long stop=prefs.getLong(id+"visible",-1);
        waitFor(1000);KosmicMeter.settle();
        assertEquals(stop,prefs.getLong(id+"visible",-1));
        a.setContentView(new View(a));waitFor(100);
        assertSame(original,board.getBackground());
    }
    @Test public void companionRemainsOnScreen() {
        Activity a=Robolectric.buildActivity(Activity.class).setup().get();
        KosmicProfile p=new KosmicProfile(9);
        p.stickers=false;
        assertTrue(KosmicRuntime.save(a,p));
        for (boolean preview : new boolean[]{false,true}) {
            LinearLayout board=new LinearLayout(a);
            Button key=new Button(a);
            board.addView(key,new LinearLayout.LayoutParams(55,80));
            a.setContentView(board);
            waitFor(200);
            if (preview) KosmicScene.preview(board,p);
            else KosmicScene.key(key,p.palette(),false);
            KosmicScene scene=KosmicScene.find(board);
            scene.run();
            var sprites=android.graphics.Bitmap.createBitmap(128,128,android.graphics.Bitmap.Config.ARGB_8888);
            org.robolectric.util.ReflectionHelpers.setField(scene.art,"friends",sprites);
            android.graphics.drawable.Drawable overlay=org.robolectric.util.ReflectionHelpers.getField(scene,"front");
            android.graphics.RectF bounds=org.robolectric.util.ReflectionHelpers.getField(scene.art,"dest");
            for (int w : new int[]{360,720}) {
                int h=w==360 ? 240 : 120;
                board.layout(0,0,w,h);
                var canvas=new android.graphics.Canvas(android.graphics.Bitmap.createBitmap(w,h,android.graphics.Bitmap.Config.ARGB_8888));
                for (int ms : new int[]{0,125,250}) {
                    org.robolectric.util.ReflectionHelpers.setField(overlay,"hop",android.os.SystemClock.uptimeMillis()-ms);
                    bounds.setEmpty();
                    overlay.draw(canvas);
                    assertFalse(bounds.isEmpty());
                    assertTrue(bounds.toString(),bounds.top>=0 && bounds.bottom<=h && bounds.left>=0 && bounds.right<=w);
                }
            }
        }
    }

    @Test public void closingAtComparisonDeadline() throws Exception {
        Activity a=Robolectric.buildActivity(Activity.class).setup().get();
        var battery=Shadows.shadowOf(a.getSystemService(android.os.BatteryManager.class));
        a.getApplicationContext().sendStickyBroadcast(new android.content.Intent(android.content.Intent.ACTION_BATTERY_CHANGED)
                .putExtra("status",android.os.BatteryManager.BATTERY_STATUS_DISCHARGING).putExtra("plugged",0));
        android.provider.Settings.System.putInt(a.getContentResolver(),"screen_brightness",120);
        battery.setIntProperty(4,80);
        KosmicProfile p=new KosmicProfile(9);
        p.idle=5;
        assertTrue(KosmicRuntime.save(a,p));
        LinearLayout board=new LinearLayout(a);
        Button key=new Button(a);
        board.addView(key,new LinearLayout.LayoutParams(55,80));
        a.setContentView(board,new ViewGroup.LayoutParams(355,240));
        waitFor(200);
        KosmicScene.key(key,p.palette(),false);
        KosmicScene scene=KosmicScene.find(board);
        assertNotNull(scene);
        KosmicMeter meter=new KosmicMeter(a,p);
        scene.setBounds(0,0,355,240);
        var base=android.graphics.Bitmap.createBitmap(355,240,android.graphics.Bitmap.Config.ARGB_8888);
        var canvas=new android.graphics.Canvas(base.copy(base.getConfig(),true));
        org.robolectric.util.ReflectionHelpers.setField(scene.art,"base",base);
        for(long second : new long[]{119999,125001,120000,120012}) {
            scene.setVisible(false,false);
            meter.reset();
            battery.setIntProperty(1,4000000);
            meter.toggle();
            scene.setVisible(true,false);
            scene.run();
            org.robolectric.shadows.ShadowSystemClock.advanceBy(java.time.Duration.ofMillis(119999));
            scene.run();
            battery.setIntProperty(1,3990000);
            org.robolectric.shadows.ShadowSystemClock.advanceBy(java.time.Duration.ofMillis(1));
            scene.run();
            battery.setIntProperty(1,3979000);
            scene.draw(canvas);
            org.robolectric.shadows.ShadowSystemClock.advanceBy(java.time.Duration.ofMillis(100));
            scene.run();
            scene.draw(canvas);
            org.robolectric.shadows.ShadowSystemClock.advanceBy(java.time.Duration.ofMillis(second-100));
            scene.setVisible(false,false);
            String report=meter.report(true);
            assertFalse(meter.armed());
            assertEquals(second+" ms: "+report,second>=120000 && second<=125000,report.contains("Vergleiche   1"));
        }
    }

    @Test public void rejectsIdleComparisons() {
        Activity a=Robolectric.buildActivity(Activity.class).setup().get();
        var battery=Shadows.shadowOf(a.getSystemService(android.os.BatteryManager.class));
        a.getApplicationContext().sendStickyBroadcast(new android.content.Intent(android.content.Intent.ACTION_BATTERY_CHANGED)
                .putExtra("status",android.os.BatteryManager.BATTERY_STATUS_DISCHARGING).putExtra("plugged",0));
        android.provider.Settings.System.putInt(a.getContentResolver(),"screen_brightness",120);
        battery.setIntProperty(4,80);
        KosmicProfile p=new KosmicProfile(1);
        p.idle=0; p.feedback=KosmicProfile.STARS; p.buddy=0;
        var prefs=a.getSharedPreferences("kosmic_usage",Context.MODE_PRIVATE);
        String id="k1."+p.pack()+".";
        prefs.edit().putInt(id+"n",3).putFloat(id+"mean",5).putFloat(id+"still",42).apply();
        KosmicMeter meter=new KosmicMeter(a,p);
        for(int i=0;i<3;i++) {
            battery.setIntProperty(1,4000000);
            meter.toggle();meter.open();
            assertTrue(meter.control());
            if (i==1) meter.effectDrawn(); // Control phase only.
            waitFor(120000);
            battery.setIntProperty(1,3990000);
            meter.check(false);
            assertTrue(meter.testing() && !meter.control());
            if (i==2) { // Repainting a static frame is not motion.
                meter.backgroundDrawn(100);
                meter.backgroundDrawn(100);
            }
            waitFor(120000);
            if (i==2) meter.effectDrawn(); // Already outside the window.
            battery.setIntProperty(1,3979000);
            meter.check(false);
            assertFalse(meter.testing());meter.close();
            String report=meter.report(true);
            assertTrue(report,report.contains("Noch keine Schätzung") && report.contains("Kein Effekt"));
            assertTrue(report,report.contains("ausgeschlossen)   3"));
            assertTrue(meter.report(false).contains("No effect was active"));
        }
        meter.reset();
        assertFalse(meter.report(true).contains("ausgeschlossen"));
        assertFalse(prefs.contains(id+"still"));
    }

    @Test public void onlyRenderedKeyEffectsCount() {
        Activity a=Robolectric.buildActivity(Activity.class).setup().get();
        var battery=Shadows.shadowOf(a.getSystemService(android.os.BatteryManager.class));
        a.getApplicationContext().sendStickyBroadcast(new android.content.Intent(android.content.Intent.ACTION_BATTERY_CHANGED)
                .putExtra("status",android.os.BatteryManager.BATTERY_STATUS_DISCHARGING).putExtra("plugged",0));
        android.provider.Settings.System.putInt(a.getContentResolver(),"screen_brightness",120);
        battery.setIntProperty(4,80);
        var canvas=new android.graphics.Canvas(android.graphics.Bitmap.createBitmap(355,240,android.graphics.Bitmap.Config.ARGB_8888));
        for (int feedback : new int[]{KosmicProfile.STARS,KosmicProfile.RIM,KosmicProfile.NONE}) {
            KosmicProfile p=new KosmicProfile(1);
            p.idle=0; p.feedback=feedback; p.buddy=feedback==KosmicProfile.NONE ? 1 : 0;
            assertTrue(KosmicRuntime.save(a,p));
            LinearLayout board=new LinearLayout(a);
            Button key=new Button(a);
            board.addView(key,new LinearLayout.LayoutParams(55,80));
            a.setContentView(board,new ViewGroup.LayoutParams(355,240));
            waitFor(200);
            KosmicScene.key(key,p.palette(),false);
            KosmicScene scene=KosmicScene.find(board);
            scene.run();
            KosmicMeter meter=new KosmicMeter(a,p);
            for (boolean draw : new boolean[]{true,false}) {
                scene.setVisible(false,false);
                battery.setIntProperty(1,4000000);
                meter.toggle();
                scene.setVisible(true,false);
                scene.run();
                for(int phase=0;phase<2;phase++) {
                    if (phase==(draw ? 1 : 0)) { // Order alternates after a valid pair.
                        if (feedback==KosmicProfile.RIM) {
                            GradientDrawable fill=new GradientDrawable();
                            fill.setColor(p.palette().textDown);
                            Kosmic.paint(key,new LayerDrawable(new Drawable[]{fill}),p.palette());
                            Object overlay=org.robolectric.util.ReflectionHelpers.getField(key.getOverlay(),"mOverlayViewGroup");
                            java.util.List<Drawable> halos=org.robolectric.util.ReflectionHelpers.getField(overlay,"mDrawables");
                            assertEquals(1,halos.size());
                            if (draw) halos.get(0).draw(canvas);
                        } else {
                            org.robolectric.util.ReflectionHelpers.setField(scene.art,"friends",
                                    android.graphics.Bitmap.createBitmap(128,128,android.graphics.Bitmap.Config.ARGB_8888));
                            KosmicScene.key(key,p.palette(),true);
                            Drawable front=org.robolectric.util.ReflectionHelpers.getField(scene,"front");
                            if (draw) front.draw(canvas);
                        }
                    }
                    org.robolectric.shadows.ShadowSystemClock.advanceBy(java.time.Duration.ofMillis(120000));
                    battery.setIntProperty(1,phase==0 ? 3990000 : 3979000);
                    scene.run();
                }
                String report=meter.report(true);
                assertTrue(feedback+" "+report,report.contains("Vergleiche   1"));
                assertEquals(report,!draw,report.contains("Kein Effekt"));
            }
            scene.setVisible(false,false);
        }
    }

    private static void samplePhase(KosmicMeter meter, int pair) {
        int typing = (pair == 4 && meter.control()) || (pair == 5 && !meter.control()) ? 17 : 18;
        int drawn = pair < 3 ? 1 : pair == 3 ? 17 : 18;
        for (int i = 0; i < 24; i++) {
            if (i < typing) meter.keyActivity();
            if (!meter.control() && i < drawn) {
                for (int frame = 0; frame < 24; frame++) meter.effectDrawn();
            }
            waitFor(5000);
        }
    }

    @Test public void measurements() throws Exception {
        Activity a=Robolectric.buildActivity(Activity.class).setup().get();
        org.robolectric.shadows.ShadowBatteryManager battery=org.robolectric.shadow.api.Shadow.extract(a.getSystemService(android.os.BatteryManager.class));
        Context app=a.getApplicationContext();
        var power=new android.content.Intent(android.content.Intent.ACTION_BATTERY_CHANGED)
            .putExtra("status",android.os.BatteryManager.BATTERY_STATUS_DISCHARGING).putExtra("plugged",0);
        app.sendStickyBroadcast(power);
        android.provider.Settings.System.putInt(app.getContentResolver(),"screen_brightness",120);
        battery.setIntProperty(4,80);
        battery.setIntProperty(1,4000000);
        KosmicProfile p=new KosmicProfile(9);
        KosmicMeter meter=new KosmicMeter(a,p);
        for(int i=0;i<9;i++) {
            battery.setIntProperty(1,4000000);
            meter.toggle();meter.open();
            assertTrue(meter.report(true),meter.testing());
            assertEquals(i%2==0,meter.control());
            samplePhase(meter,i);
            battery.setIntProperty(1,i%2==0?3990000:3989000);
            meter.check(false);
            assertEquals(i%2==1,meter.control());
            samplePhase(meter,i);
            battery.setIntProperty(1,3979000);
            meter.check(false);
            assertFalse(meter.testing());meter.close();
            if (i < 8) {
                String raw = new KosmicMeter(a,p).report(false);
                assertTrue(raw,raw.contains("Sparse or unverified activity   "+Math.min(6,i+1)));
                assertFalse(raw,raw.contains("in 10 min."));
            }
        }
        String report=meter.report(true);
        assertTrue(report,report.contains("Aus 3 Vergleichen mit regelmäßiger Aktivität"));
        assertTrue(report,report.contains("Vergleiche   9"));
        assertTrue(report,report.contains("+0,60"));
        assertTrue(report,report.contains("+0,10"));
        assertTrue(report,report.contains("6,00") && report.contains("6,60"));
        meter.toggle();meter.open();meter.check(true);
        assertTrue(meter.report(true).contains("Unterbrochen"));meter.close();
        meter.toggle();meter.open();
        android.provider.Settings.System.putInt(app.getContentResolver(),"screen_brightness",121);
        meter.check(false);assertFalse(meter.testing());meter.close();
        meter.toggle();meter.open();app.sendStickyBroadcast(power.putExtra("plugged",1));
        meter.check(false);assertFalse(meter.testing());meter.close();
        app.sendStickyBroadcast(power.putExtra("plugged",0));
        meter.toggle();meter.open();waitFor(1000);meter.close();
        assertTrue(meter.report(true).contains("Unterbrochen"));
        meter.reset();assertTrue(meter.report(true).contains("Noch keine"));
        assertFalse(app.getSharedPreferences("kosmic_usage",Context.MODE_PRIVATE).getAll().keySet()
                .stream().anyMatch(k -> k.startsWith("k1."+p.pack()+".verified.paced.")));
        battery.setIntProperty(1,Integer.MIN_VALUE);
        meter.toggle();meter.open();assertFalse(meter.testing());meter.close();
        assertTrue(meter.report(true).contains("Ladungszähler"));
        battery.setIntProperty(1,4000000);
        KosmicMeter refreshed=new KosmicMeter(a,p);
        assertTrue(refreshed.report(true).contains("Letzter Vergleich nicht gestartet"));
        assertTrue(refreshed.report(false).contains("charge counter"));
        android.provider.Settings.System.putInt(app.getContentResolver(),"screen_brightness",-1);
        meter.toggle();meter.open();assertFalse(meter.testing());meter.close();
        android.provider.Settings.System.putInt(app.getContentResolver(),"screen_brightness",120);
        assertTrue(refreshed.report(true).contains("Displayhelligkeit"));
        assertTrue(refreshed.report(false).contains("Screen brightness"));
        meter.toggle();meter.open();assertTrue(meter.testing());meter.close();
        assertFalse(refreshed.report(true).contains("Displayhelligkeit"));
        p.feedback=KosmicProfile.NONE;
        p.buddy=0;
        p.idle=0;
        KosmicMeter still=new KosmicMeter(a,p);
        still.toggle();still.open(); // A request left by an older version.
        assertFalse(still.testing());
        assertFalse(still.armed());
        assertTrue(still.report(true).contains("Aktiviere"));
        assertTrue(still.report(false).contains("Enable background"));
        waitFor(1000);still.close();
        assertTrue(still.report(true).contains("0:00:01"));
    }
}
