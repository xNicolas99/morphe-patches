package org.ungoogled.honeyboardexport;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.io.OutputStream;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class ExportActivity extends Activity {
    private static final int SKY = 0xff9fceff, INK = 0xff0f1723;
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private LinearLayout body;
    private TextView status, details;
    private Button action;
    private Factory found;

    private int dp(int value) { return Math.round(value * getResources().getDisplayMetrics().density); }
    private TextView text(String value, int size, int color, int margin) {
        TextView view = new TextView(this);
        view.setText(value);
        view.setTextSize(size);
        view.setTextColor(color);
        view.setLineSpacing(0, 1.15f);
        view.setPadding(0, dp(margin), 0, 0);
        body.addView(view);
        return view;
    }

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(INK);
        scroll.setFitsSystemWindows(true);
        body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(dp(24), dp(44), dp(24), dp(50));
        scroll.addView(body);
        text("HONEYBOARD   /   DE     1.1", 13, SKY, 0).setLetterSpacing(.12f);
        text("Deutsches Sprachmodell", 31, Color.WHITE, 20).setTypeface(Typeface.DEFAULT_BOLD);
        text("Prüfe, ob dein Galaxy ein vorinstalliertes Modell für die Samsung-Tastatur bereitstellt.", 17, 0xffd5dfeb, 12);
        status = text("Suche läuft …", 21, SKY, 32);
        details = text("", 15, 0xffd5dfeb, 10);
        details.setTextIsSelectable(true);
        action = new Button(this);
        action.setText("ZIP speichern");
        action.setAllCaps(false);
        action.setTextColor(INK);
        action.setVisibility(Button.GONE);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(SKY);
        bg.setCornerRadius(dp(28));
        action.setBackground(bg);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, dp(54));
        lp.topMargin = dp(26);
        body.addView(action, lp);
        action.setOnClickListener(v -> startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT)
                .setType("application/zip").addCategory(Intent.CATEGORY_OPENABLE)
                .putExtra(Intent.EXTRA_TITLE, "Honeyboard-DE.zip"), 1));
        TextView hint = text("", 15, 0xffd5dfeb, 20);
        Button toggle = new Button(this);
        toggle.setVisibility(Button.GONE);
        toggle.setText("Suchorte anzeigen");
        toggle.setAllCaps(false);
        toggle.setTextColor(SKY);
        toggle.setBackgroundColor(Color.TRANSPARENT);
        body.addView(toggle);
        TextView paths = text("", 13, 0xffacbed2, 4);
        paths.setVisibility(TextView.GONE);
        paths.setTextIsSelectable(true);
        toggle.setOnClickListener(v -> {
            boolean open = paths.getVisibility() == TextView.VISIBLE;
            paths.setVisibility(open ? TextView.GONE : TextView.VISIBLE);
            toggle.setText(open ? "Suchorte anzeigen" : "Suchorte ausblenden");
        });
        text("Nur für deinen privaten Gebrauch", 16, Color.WHITE, 24).setTypeface(Typeface.DEFAULT_BOLD);
        text("Die App prüft nur Werksdateien. Sie braucht kein Internet und öffnet keine persönlichen Wörterbücher.", 15, 0xffacbed2, 8);
        setContentView(scroll);
        worker.execute(() -> {
            Factory.Scan report = new Factory.Scan();
            if (!"samsung".equalsIgnoreCase(Build.MANUFACTURER)) {
                runOnUiThread(() -> status.setText("Bitte auf dem Galaxy starten."));
                return;
            }
            Factory result = Factory.find(report);
            runOnUiThread(() -> {
                found = result;
                status.setText(result == null ? "Kein exportierbares Modell" : "Werksdateien gefunden");
                details.setText(report.summary());
                paths.setText(report.details());
                toggle.setVisibility(Button.VISIBLE);
                hint.setText(result == null ?
                        "Deutsch kann auf dem Galaxy trotzdem funktionieren. Ein nachgeladenes Modell kann im geschützten App-Speicher liegen." :
                        "Speichere die ZIP lokal in Downloads und übertrage sie direkt auf dein Xiaomi.");
                if (result != null) action.setVisibility(Button.VISIBLE);
            });
        });
    }

    @Override protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (request != 1 || result != RESULT_OK || data == null || data.getData() == null) return;
        action.setVisibility(Button.GONE);
        status.setText("Speichere …");
        worker.execute(() -> {
            try (OutputStream stream = getContentResolver().openOutputStream(data.getData(), "wt")) {
                Factory model = found;
                if (model == null || stream == null) throw new java.io.IOException();
                model.export(stream);
            } catch (Exception failure) {
                runOnUiThread(() -> {
                    status.setText("Speichern fehlgeschlagen");
                    details.setText("Unvollständige ZIP verwerfen und einen lokalen Ordner wählen.");
                    action.setVisibility(Button.VISIBLE);
                });
                return;
            }
            runOnUiThread(() -> {
                status.setText("ZIP gespeichert");
                details.setText("Auf dem Xiaomi in Morphe bei „Import German Samsung model“ über das Zahnrad auswählen.");
            });
        });
    }

    @Override protected void onDestroy() {
        worker.shutdown();
        super.onDestroy();
    }
}
