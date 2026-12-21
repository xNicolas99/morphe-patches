package org.ungoogled.samsungkeyboard;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.LinearGradient;
import android.graphics.Shader;
import android.view.MotionEvent;
import java.util.Locale;
import java.util.function.IntConsumer;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;

import org.ungoogled.honeyboardexport.KosmicPalette;

/** Embedded below Samsung's four standard theme tiles, inside its existing scroll container. */
public final class KosmicSettings extends LinearLayout {
    private static final int PAPER = 0xff191326, TEXT = 0xfff8f3ff, MUTED = 0xffd5c7e9;
    private final Button[] sample = new Button[18];
    private final Button[] tabs = new Button[4];
    private LinearLayout keys, editor;
    private TextView status, hex;
    private KosmicProfile value;
    private final boolean de;
    private int tab;
    private Spectrum spectrum;
    private final SeekBar[] rgb = new SeekBar[3];
    private final TextView[] channels = new TextView[3];
    public static void attach(View list) {
        if (list == null || Kosmic.configuration() == 0) return;
        try {
            if (!(list.getParent() instanceof LinearLayout)) return;
            LinearLayout parent = (LinearLayout) list.getParent();
            if (parent.getOrientation() != VERTICAL) return;
            for (int i=0; i<parent.getChildCount(); i++)
                if (parent.getChildAt(i) instanceof KosmicSettings) return;
            KosmicSettings panel = new KosmicSettings(list.getContext());
            LayoutParams params = new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
            params.setMargins(panel.dp(14), panel.dp(14), panel.dp(14), panel.dp(112));
            parent.addView(panel, parent.indexOfChild(list) + 1, params);
        } catch (RuntimeException | LinkageError e) {
            android.util.Log.w("Honeyboard", "[HB-KS-090] " + e.getClass().getSimpleName());
        }
    }

    private KosmicSettings(Context context) {
        super(context);
        KosmicPalette current = KosmicRuntime.current(context);
        value = KosmicRuntime.profile == null ? new KosmicProfile(current) : KosmicRuntime.profile.copy();
        de = "de".equals(getResources().getConfiguration().getLocales().get(0).getLanguage());
        setOrientation(VERTICAL);
        setPadding(dp(12), dp(14), dp(12), dp(14));
        setBackground(box(PAPER, 22, 0));
        setForceDarkAllowed(false);
        TextView title = label(tr("Tastendesign", "Key design"), 19, TEXT);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setAccessibilityHeading(true);
        label(tr("Für „Dunkel“ und „Ganz dunkel“", "For Dark and Solid dark"), 13, MUTED);
        keys = new LinearLayout(context);
        keys.setOrientation(VERTICAL);
        keys.setPadding(dp(6),dp(25),dp(6),dp(7));
        LayoutParams preview = new LayoutParams(LayoutParams.MATCH_PARENT,LayoutParams.WRAP_CONTENT);
        preview.setMargins(0,dp(6),0,dp(8));
        addView(keys,preview);
        keys.setOutlineProvider(new android.view.ViewOutlineProvider() {
            @Override public void getOutline(View view, android.graphics.Outline outline) {
                outline.setRoundRect(0,0,view.getWidth(),view.getHeight(),dp(14));
            }
        });
        keys.setClipToOutline(true);
        for (int i=0;i<sample.length;i++) {
            LinearLayout row;
            if (i%6 == 0) {
                row = new LinearLayout(context);
                keys.addView(row,new LayoutParams(-1,dp(44)));
            } else row = (LinearLayout)keys.getChildAt(i/6);
            Button key = cell(row,String.valueOf("QWERTZASDFGHYXCVBN".charAt(i)),17);
            key.setOnClickListener(v -> {
                paint(key,true);
                key.postDelayed(() -> paint(key,false),100);
            });
            sample[i] = key;
        }
        LinearLayout menu = row();
        String[] names = {"Design",tr("Motive","Scenes"),"RGB",tr("Akku","Battery")};
        for (int i=0;i<tabs.length;i++) {
            final int choice = i;
            tabs[i] = cell(menu,names[i],13);
            tabs[i].setOnClickListener(v -> { flush(); tab=choice; page(); });
        }
        editor = new LinearLayout(context);
        editor.setOrientation(VERTICAL);
        addView(editor,new LayoutParams(-1,-2));
        status = label(tr("Vorschau antippen · Speichert automatisch", "Tap the preview · Changes save automatically"),12,MUTED);
        status.setAccessibilityLiveRegion(ACCESSIBILITY_LIVE_REGION_POLITE);
        preview();
        page();
    }
    private String tr(String german, String english) { return de ? german : english; }
    private int dp(int d) { return Math.round(d * getResources().getDisplayMetrics().density); }
    private GradientDrawable box(int color, int radius, int stroke) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(radius));
        if (stroke != 0) g.setStroke(dp(2), stroke);
        return g;
    }
    private TextView label(String name, int size, int ink) {
        TextView t = new TextView(getContext());
        t.setText(name);
        t.setTextSize(size);
        t.setTextColor(ink);
        t.setPadding(dp(4), dp(3), dp(4), dp(6));
        (editor == null || status == null ? this : editor).addView(t);
        return t;
    }
    private TextView heading(String name) {
        TextView t = label(name, 15, TEXT);
        t.setPadding(dp(4), dp(12), dp(4), dp(4));
        t.setTypeface(Typeface.DEFAULT_BOLD);
        return t;
    }
    private LinearLayout row() {
        LinearLayout l = new LinearLayout(getContext());
        l.setOrientation(HORIZONTAL);
        l.setGravity(Gravity.CENTER);
        (editor == null ? this : editor).addView(l, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));
        return l;
    }
    private Button cell(LinearLayout row, String name, int size) {
        Button b = new Button(getContext());
        b.setMinWidth(0);
        b.setMinimumWidth(0);
        b.setMinHeight(dp(48));
        b.setMinimumHeight(dp(48));
        b.setAllCaps(false);
        b.setTextSize(size);
        b.setText(name);
        b.setTextColor(TEXT);
        b.setGravity(Gravity.CENTER);
        b.setPadding(dp(2), dp(6), dp(2), dp(6));
        b.setStateListAnimator(null);
        b.setBackgroundTintList(null);
        LayoutParams p = new LayoutParams(0, LayoutParams.MATCH_PARENT, 1f);
        p.setMargins(dp(2), dp(3), dp(2), dp(3));
        row.addView(b, p);
        return b;
    }

    private void mark(Button b, boolean active) {
        b.setSelected(active);
        b.setStateDescription(active ? tr("Ausgewählt","Selected") : null);
        b.setTypeface(active ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
        b.setBackground(box(active ? 0xff50346a : 0xff30263f,12,active ? 0xffe6c6ff : 0));
    }

    private Button action(String name) {
        Button b = cell(row(),name,14);
        mark(b,false);
        return b;
    }

    private void choices(String[] names, int selected, int columns, IntConsumer pick) {
        LinearLayout r = null;
        for (int i=0; i<names.length; i++) {
            if (i%columns == 0) r = row();
            int id = i;
            Button b = cell(r,names[i],13);
            mark(b, i == selected);
            if (tab == 0) {
                KosmicPalette swatch = new KosmicProfile(i+1).palette();
                b.setBackground(box(swatch.textKey,12, i==selected ? swatch.ink : swatch.outline));
                b.setTextColor(swatch.ink);
                if (i==selected) {
                    GradientDrawable tick = box(swatch.ink,2,0);
                    tick.setSize(dp(24),dp(3));
                    b.setCompoundDrawablesWithIntrinsicBounds(null,null,null,tick);
                    b.setCompoundDrawablePadding(dp(3));
                }
            }
            b.setOnClickListener(v -> {
                flush();
                pick.accept(id);
                preview();
                persist();
                page();
            });
        }
    }

    private void page() {
        for (int i=0; i<tabs.length; i++) mark(tabs[i],i==tab);
        editor.removeAllViews();
        if (tab == 0) designs();
        else if (tab == 1) scenes();
        else if (tab == 2) color();
        else battery();
    }

    private void designs() {
        heading(tr("Tastendesign wählen","Choose a design"));
        choices(new String[]{"Kosmic Shimmer","Deep Purple",tr("Klare Nacht","Clear night"),"Gothic","Sakura",
                tr("Tiefsee","Deep sea"),tr("Blutmond","Blood moon"),tr("Irrlicht","Wisp"),"Bonbon","Mokka"},
                value.design-1,2,i -> {
                    value = KosmicProfile.read(KosmicRuntime.prefs(getContext()),new KosmicProfile(i+1));
                });
        action(tr("Auf Morphe-Startwerte zurücksetzen","Restore Morphe defaults")).setOnClickListener(v -> {
            value = new KosmicProfile(new KosmicPalette(Kosmic.configuration()));
            preview();persist();page();
        });
    }

    private void scenes() {
        heading(tr("Hintergrund","Background"));
        choices(new String[]{tr("Aus","Off"),tr("Sterne","Stars"),tr("Nebel","Nebula"),tr("Sonne","Sun"),
                tr("Polarlicht","Aurora"),tr("Rosette","Rose window"),tr("Mondblüte","Moon bloom"),
                tr("Quallen","Jellyfish"),tr("Burg","Castle"),tr("Nachtwald","Forest"),tr("Herzchen","Hearts"),
                tr("Karo","Gingham")}, value.scene,3,i -> {
                    value.scene=i;
                    if (i!=0 && value.strength==0) value.strength=75;
                });
        if (value.scene!=0) {
            slider(tr("Stärke","Intensity"),value.strength,0,100,5," %",n->value.strength=n);
            if (value.scene==3 || value.scene==6 || value.scene==7 || value.scene==8)
                slider(tr("Motivgröße","Size"),value.size,65,120,5," %",n->value.size=n);
            slider(tr("Deckkraft der Tasten","Key opacity"),value.opacity,60,100,5," %",n->value.opacity=n);
        }
        heading(tr("Begleiter beim Tippen","Typing companion"));
        choices(new String[]{tr("Ohne","None"),tr("Katze","Cat"),tr("Bär","Bear"),tr("Fledermaus","Bat")},
                value.buddy,2,i->value.buddy=i);
        if (value.design>=9) {
            heading(tr("Verzierte Tasten","Decorated keys"));
            choices(new String[]{tr("Aus","Off"),tr("An","On")},value.stickers ? 1:0,2,i->value.stickers=i==1);
        }
    }

    private SeekBar slider(String name, int current, int min, int max, int step, String unit, IntConsumer onChange) {
        TextView t = heading(name+" · "+current+unit);
        SeekBar bar = new SeekBar(getContext());
        bar.setMax((max-min)/step);
        bar.setProgress(Math.round((current-min)/(float)step));
        bar.setContentDescription(name);
        bar.setMinimumHeight(dp(44));
        bar.setProgressTintList(ColorStateList.valueOf(0xffdbb6ff));
        bar.setThumbTintList(ColorStateList.valueOf(0xffdbb6ff));
        editor.addView(bar,new LayoutParams(-1,-2));
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar s, int progress, boolean user) {
                if (!user) return;
                int n=min+step*progress;
                t.setText(name+" · "+n+unit);
                onChange.accept(n);
                schedule();
            }
            @Override public void onStartTrackingTouch(SeekBar s) {}
            @Override public void onStopTrackingTouch(SeekBar s) { flush(); }
        });
        return bar;
    }

    private void color() {
        hex = heading("");
        hex.setGravity(Gravity.CENTER);
        spectrum = new Spectrum(getContext());
        editor.addView(spectrum,new LayoutParams(-1,dp(112)));
        String[] names = {tr("Rot","Red"),tr("Grün","Green"),tr("Blau","Blue")};
        for (int i=0;i<3;i++) {
            final int slot=i;
            int shift=(2-i)*8;
            rgb[i]=slider(names[i],(value.rgb>>shift)&255,0,255,1,"",v -> {
                value.color((value.rgb & ~(255<<shift)) | (v<<shift));
                spectrum.sync();
                syncColor();
            });
            channels[slot]=(TextView)editor.getChildAt(editor.getChildCount()-2);
        }
        syncColor();
        heading(tr("Effekt beim Tippen","Press effect"));
        choices(new String[]{tr("Ganze Taste","Full key"),tr("Nur Rand","Outline"),tr("Aus","Off"),
                tr("Funkeln","Sparkle"),tr("Welle","Ripple"),tr("Blüten","Petals"),tr("Blasen","Bubbles"),
                tr("Herz","Heart")},value.feedback,2,i->value.feedback=i);
        if (value.feedback != KosmicProfile.NONE)
            slider(tr("Nachleuchten","Glow duration"),value.duration,60,300,20," ms",n->value.duration=n);
    }

    private void syncColor() {
        hex.setText(String.format(Locale.ROOT,"#%06X",value.rgb & 0xffffff));
        hex.setBackground(box(value.rgb,10,0));
        hex.setTextColor(KosmicPalette.rgbLight(value.rgb)==4 ? Color.WHITE : Color.BLACK);
        hex.setPadding(0,dp(8),0,dp(8));
        for (int i=0;i<3;i++) {
            int v = value.rgb >> (16-i*8) & 255;
            rgb[i].setProgress(v);
            channels[i].setText(rgb[i].getContentDescription()+" · "+v);
        }
    }

    private final class Spectrum extends View {
        private final Paint brush = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final float[] hsv = new float[3];
        private Shader hue, fade;
        Spectrum(Context c) { super(c); sync(); setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO); }
        void sync() { Color.colorToHSV(value.rgb,hsv); invalidate(); }
        @Override protected void onSizeChanged(int w,int h,int oldW,int oldH) {
            if (w<1 || h<1) return;
            hue=new LinearGradient(0,0,w,0,new int[]{Color.RED,Color.YELLOW,Color.GREEN,Color.CYAN,
                    Color.BLUE,Color.MAGENTA,Color.RED},null,Shader.TileMode.CLAMP);
            fade=new LinearGradient(0,0,0,h,0x00ffffff,Color.WHITE,Shader.TileMode.CLAMP);
        }
        @Override protected void onDraw(Canvas c) {
            brush.setStyle(Paint.Style.FILL);
            brush.setShader(hue); c.drawRoundRect(0,0,getWidth(),getHeight(),dp(10),dp(10),brush);
            brush.setShader(fade); c.drawRoundRect(0,0,getWidth(),getHeight(),dp(10),dp(10),brush);
            brush.setShader(null);brush.setStyle(Paint.Style.STROKE);
            float x=getWidth()*hsv[0]/360f, y=getHeight()*(1-hsv[1]);
            brush.setColor(Color.BLACK);brush.setStrokeWidth(dp(4));c.drawCircle(x,y,dp(8),brush);
            brush.setColor(Color.WHITE);brush.setStrokeWidth(dp(2));c.drawCircle(x,y,dp(8),brush);
        }
        @Override public boolean onTouchEvent(MotionEvent e) {
            int action=e.getActionMasked();
            if (action==MotionEvent.ACTION_DOWN) getParent().requestDisallowInterceptTouchEvent(true);
            if (action==MotionEvent.ACTION_DOWN || action==MotionEvent.ACTION_MOVE) {
                hsv[0]=Math.max(0,Math.min(359.99f,360*e.getX()/getWidth()));
                hsv[1]=Math.max(0,Math.min(1,1-e.getY()/getHeight()));
                hsv[2]=1;
                value.color(Color.HSVToColor(hsv));
                invalidate();syncColor();schedule();
            }
            if (action==MotionEvent.ACTION_UP || action==MotionEvent.ACTION_CANCEL) {
                getParent().requestDisallowInterceptTouchEvent(false);
                flush();
                if (action==MotionEvent.ACTION_UP) { performClick(); sample[3].performClick(); }
            }
            return true;
        }
        @Override public boolean performClick() { super.performClick(); return true; }
    }

    private void battery() {
        heading(tr("Hintergrund pausieren","Pause background"));
        choices(new String[]{tr("Still","Still"),"5 s","10 s","30 s","1 min",tr("Nie","Never")},value.idle,3,i->value.idle=i);
        label(tr("Nach dem letzten Tastendruck. Bei Android-Energiesparen bleiben Animationen aus.",
                "After the last key press. Android battery saver pauses motion."),13,MUTED);
        heading(tr("Akku · diese Einstellungen","Battery · current settings"));
        try {
            KosmicMeter meter = new KosmicMeter(getContext(),value);
            label(meter.report(de),14,TEXT);
            label(tr("Schätzung für die Bewegung. Der Zähler misst das ganze Handy, inklusive Display und anderer Apps. Die Vorschau zählt nicht mit.",
                    "Motion estimate. The counter covers the full phone including screen and other apps. Preview excluded."),13,MUTED);
            Button compare = action(meter.armed() ? tr("Vergleich abbrechen","Cancel comparison") :
                    tr("Vergleich vormerken · 2 × 2 Min.","Arm comparison · 2 × 2 min"));
            compare.setEnabled(value.hasMotion() || meter.armed());
            if (!compare.isEnabled()) compare.setTextColor(MUTED);
            compare.setOnClickListener(v -> {
                meter.toggle(); page();
            });
            if (value.hasMotion()) label(tr("Ohne Ladekabel in einer App vier Minuten ähnlich tippen. Helligkeit konstant halten. Die Bewegung wechselt nach zwei Minuten automatisch. Danach erneut hier öffnen.",
                    "Unplug and type at a steady pace for four minutes in one app. Keep brightness fixed. Motion switches automatically halfway. Return here for the result."),13,MUTED);
            action(tr("Android-App-Info öffnen","Open Android app info")).setOnClickListener(v -> {
                try {
                    getContext().startActivity(new android.content.Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                            android.net.Uri.fromParts("package",getContext().getPackageName(),null)));
                } catch (RuntimeException ignored) {
                    status.setText(tr("App-Info nicht verfügbar","App info unavailable"));
                }
            });
            action(tr("Anzeige aktualisieren","Refresh")).setOnClickListener(v->page());
            action(tr("Messwerte dieser Auswahl löschen","Clear this selection’s data")).setOnClickListener(v->{
                meter.reset();page();
            });
        } catch (RuntimeException e) {
            label(tr("Akkustatistik nicht verfügbar · HB-KS-097","Battery data unavailable · HB-KS-097"),13,MUTED);
        }
    }

    private void preview() {
        KosmicScene.preview(keys,value);
        for (Button key : sample) paint(key,false);
    }

    private void paint(Button key, boolean pressed) {
        KosmicPalette p = value.palette();
        int fill = pressed ? p.textDown : p.textKey;
        key.setTextColor(pressed ? p.pressedInk : p.ink);
        LayerDrawable layers = new LayerDrawable(new Drawable[]{box(fill,8,0)});
        key.setBackground(layers);
        Kosmic.paint(key,layers,p);
    }

    private final Runnable delayed = this::persist;
    private final Runnable refresh = this::preview;
    private boolean pending;
    private void schedule() {
        pending = true;
        removeCallbacks(refresh);
        postDelayed(refresh,45);
        removeCallbacks(delayed);
        postDelayed(delayed,240);
    }
    private void flush() {
        if (pending) { removeCallbacks(refresh); preview(); persist(); }
    }
    private void persist() {
        pending=false;
        removeCallbacks(delayed);
        status.setText(KosmicRuntime.save(getContext(),value) ?
                tr("Auf diesem Gerät gespeichert","Saved on this device") :
                tr("Speichern fehlgeschlagen · HB-KS-091","Could not save · HB-KS-091"));
    }
    @Override protected void onDetachedFromWindow() {
        flush();
        removeCallbacks(refresh);
        super.onDetachedFromWindow();
    }
}
