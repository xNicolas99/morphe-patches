package org.ungoogled.honeyboardemoji;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.fonts.Font;
import android.graphics.fonts.FontFamily;
import android.graphics.fonts.SystemFonts;
import android.graphics.text.PositionedGlyphs;
import android.graphics.text.TextRunShaper;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.view.WindowInsets;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.ungoogled.honeyboardexport.EmojiFontFile;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.util.Locale;

/** No permissions, no input fields, no service. Work exclusively with the static sample below. */
public final class EmojiActivity extends Activity {
    private static final String FACE = "😀";
    private static final String ZIP = "Honeyboard-Emojis.zip";
    private static final int SAVE = 10, INK = 0xff101b2c, WHITE = 0xfff3f6ff, MUTED = 0xffbecce0, BLUE = 0xffa6d2ff;
    private TextView preview, status;
    private Button save;
    private ByteBuffer selected;
    private int dp(int value) { return Math.round(value * getResources().getDisplayMetrics().density); }
    private static GradientDrawable background(int color, int radius) {
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(color);
        bg.setCornerRadius(radius);
        return bg;
    }
    private TextView line(LinearLayout layout, String text, int sp, int color, int top) {
        TextView v = new TextView(this);
        v.setText(text);
        v.setTextSize(sp);
        v.setTextColor(color);
        v.setLineSpacing(dp(2), 1f);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(top);
        layout.addView(v, lp);
        return v;
    }
    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        ScrollView root = new ScrollView(this);
        root.setBackgroundColor(0xff0f1724);
        root.setOnApplyWindowInsetsListener((v, insets) -> {
            android.graphics.Insets edges = insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
            v.setPadding(edges.left, edges.top, edges.right, edges.bottom);
            return insets;
        });
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(24), dp(28), dp(24), dp(36));
        root.addView(content, new ScrollView.LayoutParams(-1, -2));
        line(content, "HONEYBOARD   /   1.0", 12, BLUE, 6).setLetterSpacing(.14f);
        line(content, "Galaxy-Emojis", 30, WHITE, 18).setTypeface(Typeface.DEFAULT_BOLD);
        line(content, "Prüfe auf deinem Galaxy, ob die Vorschau so aussieht wie in deiner Tastatur.", 17, MUTED, 8);
        preview = line(content, "…", 32, WHITE, 22);
        preview.setBackground(background(0xff1a2a3e, dp(18)));
        preview.setPadding(dp(8), dp(20), dp(8), dp(20));
        preview.setGravity(Gravity.CENTER);
        status = line(content, "Die Emoji-Schrift wird ermittelt …", 16, BLUE, 18);
        save = new Button(this);
        save.setAllCaps(false);
        save.setTextSize(17);
        save.setTypeface(Typeface.DEFAULT_BOLD);
        save.setTextColor(INK);
        save.setBackground(background(BLUE, dp(28)));
        save.setMinimumHeight(dp(56));
        save.setText("Emoji-ZIP speichern");
        save.setEnabled(false);
        save.setAlpha(.45f);
        save.setOnClickListener(v -> {
            try {
                startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT)
                        .addCategory(Intent.CATEGORY_OPENABLE).setType("application/zip")
                        .putExtra(Intent.EXTRA_TITLE, ZIP), SAVE);
            } catch (RuntimeException e) {
                status.setText("Der Dateidialog konnte nicht geöffnet werden.");
            }
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(20);
        content.addView(save, lp);
        line(content, "Auf deinem Xiaomi", 17, WHITE, 28).setTypeface(Typeface.DEFAULT_BOLD);
        line(content, "Übertrage die ZIP ungeöffnet. Wähle sie in Morphe unter „Galaxy emoji style“ → „Emoji font ZIP“ aus. Die Sprach-ZIP bleibt separat.", 16, MUTED, 6);
        line(content, "Privat aufbewahren", 17, WHITE, 24).setTypeface(Typeface.DEFAULT_BOLD);
        line(content, "Die ZIP enthält nur die Schriftdatei. Die App hat keinen Internetzugriff und liest keine Chats, Eingaben oder Wörterbücher. Verwende nur eine Schrift, die du dafür nutzen darfst.", 15, MUTED, 6);
        setContentView(root);
        new Thread(this::inspect, "emoji-preview").start();
    }

    private static ByteBuffer checked(Font font) throws IOException {
        if (font.getTtcIndex() != 0) throw new IOException();
        ByteBuffer bytes = font.getBuffer().asReadOnlyBuffer();
        bytes.rewind();
        EmojiFontFile.validate(bytes);
        return bytes;
    }

    private static ByteBuffer locate() throws IOException {
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setTextSize(64);
        try {
            PositionedGlyphs glyphs = TextRunShaper.shapeTextRun(FACE, 0, FACE.length(), 0, FACE.length(), 0, 0, false, paint);
            if (glyphs.glyphCount() == 1 && glyphs.getGlyphId(0) != 0) return checked(glyphs.getFont(0));
        } catch (IOException | RuntimeException ignored) {
            // Some firmwares expose a usable font only in the public system font list.
        }
        ByteBuffer alternative = null;
        for (Font font : SystemFonts.getAvailableFonts()) {
            if (font.getFile() == null) continue;
            String name = font.getFile().getName().toLowerCase(Locale.ROOT);
            if (!name.contains("emoji")) continue;
            try {
                ByteBuffer bytes = checked(font);
                if (name.contains("samsung")) return bytes;
                if (alternative == null) alternative = bytes;
            } catch (IOException | RuntimeException ignored) {}
        }
        if (alternative != null) return alternative;
        throw new IOException();
    }

    private void inspect() {
        try {
            ByteBuffer data = locate();
            Font font = new Font.Builder(data.duplicate()).build();
            Typeface face = new Typeface.CustomFallbackBuilder(new FontFamily.Builder(font).build()).build();
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;
                selected = data;
                preview.setTypeface(face);
                preview.setText("😀  😁  🫠  🥺  🥹");
                status.setText(String.format(Locale.GERMANY, "Emoji-Schrift gefunden · %.1f MB", data.remaining() / 1000000.0));
                enableSave(true);
            });
        } catch (IOException | RuntimeException | LinkageError e) {
            runOnUiThread(() -> {
                preview.setText("–");
                status.setText("Keine einzeln nutzbare Emoji-Farbschrift gefunden. Es wurde keine Datei erstellt.");
                save.setVisibility(android.view.View.GONE);
            });
        }
    }

    private void enableSave(boolean enabled) {
        save.setEnabled(enabled);
        save.setAlpha(enabled ? 1f : .45f);
    }

    @Override protected void onActivityResult(int request, int result, Intent intent) {
        super.onActivityResult(request, result, intent);
        if (request != SAVE || result != RESULT_OK || intent == null || intent.getData() == null) return;
        final Uri target = intent.getData();
        final ByteBuffer font = selected;
        enableSave(false);
        status.setText("Die ZIP wird gespeichert …");
        new Thread(() -> {
            String message;
            try (OutputStream out = getContentResolver().openOutputStream(target, "wt")) {
                if (out == null) throw new IOException();
                EmojiFontFile.write(font != null ? font : locate(), out);
                message = "Gespeichert. Übertrage die Emoji-ZIP jetzt auf dein Xiaomi.";
            } catch (IOException | RuntimeException e) {
                message = "Speichern fehlgeschlagen. Prüfe den freien Platz und wähle den Ordner Downloads.";
            }
            final String resultText = message;
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;
                status.setText(resultText);
                enableSave(selected != null);
            });
        }, "emoji-save").start();
    }
}
