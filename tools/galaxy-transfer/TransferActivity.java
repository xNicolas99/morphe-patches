package org.ungoogled.honeyboardexport;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.io.File;
import java.io.IOException;
import java.io.OutputStream;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** A launcher for the isolated Galaxy test build. No background transfers or access to the stock keyboard. */
public final class TransferActivity extends Activity {
    private static final String SETTINGS = "com.samsung.android.honeyboard.settings.";
    private static final int SKY = 0xff9fceff, INK = 0xff0f1723;
    private static final int SAVE = 41;
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private LinearLayout body;
    private Button save, open, check;
    private TextView status, details;
    private int generation;
    private String ready, selected;
    private boolean writing, permitted;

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

    private Button button(String value, boolean primary, View.OnClickListener action) {
        Button view = new Button(this);
        view.setText(value);
        view.setAllCaps(false);
        view.setTextSize(16);
        view.setTextColor(primary ? INK : SKY);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(primary ? SKY : 0xff203247);
        bg.setCornerRadius(dp(26));
        view.setBackground(bg);
        view.setFilterTouchesWhenObscured(true);
        view.setOnClickListener(action);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, dp(52));
        lp.topMargin = dp(14);
        body.addView(view, lp);
        return view;
    }

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        if (state != null) selected = state.getString("variant");
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(INK);
        scroll.setFitsSystemWindows(true);
        body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(dp(24), dp(40), dp(24), dp(64));
        scroll.addView(body);
        text("GALAXY    /    TEST " + TransferFactory.VERSION, 13, SKY, 0).setLetterSpacing(.10f);
        text("DE-Sprachtest", 32, Color.WHITE, 16).setTypeface(Typeface.DEFAULT_BOLD);
        text("Das vorhandene deutsche Paket wird direkt geprüft. Ist Deutsch schon aktiv, lass den Schalter eingeschaltet.", 17, 0xffd5dfeb, 12);
        check = button("Erneut prüfen", true, v -> scan());
        status = text("", 20, SKY, 26);
        details = text("", 15, 0xffd5dfeb, 10);
        details.setTextIsSelectable(true);
        save = button("ZIP speichern", true, v -> choose());
        save.setVisibility(View.GONE);
        open = button("Texterkennung öffnen", false, v -> launch("smarttyping.predictivetext.PredictiveTextSettings"));
        text("Nur für deinen privaten Gebrauch", 16, Color.WHITE, 24).setTypeface(Typeface.DEFAULT_BOLD);
        text("Die Dateiübersicht zeigt nur Typen, Anzahl und Größen. Die Fehlerdiagnose bleibt auf diesem Gerät. Modell und ZIP bitte privat aufbewahren.", 15, 0xffacbed2, 8);
        Button alternate = button("Eingabesprachen öffnen", false, v -> launch("languagesandtypes.ui.LanguagesAndTypesActivity"));
        permitted = TransferFactory.COPY.equals(getPackageName()) && "samsung".equalsIgnoreCase(Build.MANUFACTURER);
        if (permitted) StartupTrace.use(getNoBackupFilesDir());
        if (!permitted) {
            open.setEnabled(false);
            check.setEnabled(false);
            alternate.setEnabled(false);
            status.setText("Bitte die separate Test-App auf dem Galaxy verwenden.");
        }
        setContentView(scroll);
    }

    @Override protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putString("variant", selected);
    }

    @Override protected void onResume() {
        super.onResume();
        if (permitted && selected == null && !writing) scan();
    }

    private void launch(String page) {
        if (!permitted || writing || selected != null) return;
        generation++;
        check.setEnabled(true);
        StartupTrace.begin();
        try {
            startActivity(new Intent().setClassName(this, SETTINGS + page));
        } catch (RuntimeException unavailable) {
            status.setText("Sprachseite nicht erreichbar");
            details.setText("Die gewählte Seite lässt sich in dieser Kopie nicht starten.");
        }
    }

    private File root() {
        return getApplicationContext().getDir("SwiftKey", MODE_PRIVATE);
    }

    private void scan() {
        if (!permitted || writing || selected != null) return;
        final int request = ++generation;
        ready = null;
        save.setVisibility(View.GONE);
        check.setEnabled(false);
        status.setText("Prüfe den Speicher dieser Kopie …");
        details.setText("");
        worker.execute(() -> {
            String variant = null;
            StringBuilder result = new StringBuilder();
            try {
                File base = root();
                for (String name : new String[]{"de", "de_tf"}) {
                    StringBuilder info = new StringBuilder();
                    try {
                        if (Factory.localBase(base, name, info) != null) {
                            variant = name;
                            result.setLength(0);
                            result.append(info);
                            break;
                        }
                    } catch (IOException e) {
                        result.append(name).append(" · ").append(info);
                    }
                }
            } catch (RuntimeException unavailable) {
                result.append("Speicher der Test-App nicht lesbar.");
            }
            String label = DownloadStatus.label();
            String prediction = StartupTrace.predictionLabel();
            String diagnosis = StartupTrace.diagnosis(this);
            String found = variant;
            runOnUiThread(() -> {
                if (isDestroyed() || request != generation) return;
                check.setEnabled(true);
                ready = found;
                if (found != null) {
                    status.setText("Modell gefunden · " + found);
                    details.setText(result.toString() + (found.equals("de") ?
                            "ZIP lokal speichern und privat auf das Xiaomi übertragen." :
                            "Transformer-Variante. ZIP privat speichern. Für den Import ist dev.8 oder neuer erforderlich."));
                    save.setVisibility(View.VISIBLE);
                } else if (result.length() > 0) {
                    status.setText("Dateiprüfung");
                    details.setText(result.toString().trim() + (label.isEmpty() ? "" : "\n" + label)
                            + (diagnosis.isEmpty() ? "" : "\n\n" + diagnosis));
                } else if (!diagnosis.isEmpty()) {
                    status.setText("Startdiagnose");
                    details.setText(diagnosis + (label.isEmpty() ? "" : "\n" + label));
                } else {
                    status.setText(label.isEmpty() ? "Kein exportierbares Modell" : label);
                    details.setText(prediction.isEmpty() ?
                            "Deutsch als Eingabesprache reicht allein nicht aus. Prüfe die Texterkennung für Deutsch." : prediction);
                }
            });
        });
    }

    private void choose() {
        if (!permitted || writing || ready == null || selected != null) return;
        selected = ready;
        try {
            startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT).setType("application/zip")
                    .addCategory(Intent.CATEGORY_OPENABLE).putExtra(Intent.EXTRA_TITLE,
                            selected.equals("de") ? "Honeyboard-DE.zip" : "Honeyboard-DE-TF.zip"), SAVE);
        } catch (RuntimeException e) {
            selected = null;
            status.setText("Keine lokale Dateiauswahl verfügbar");
        }
    }

    @Override protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (request != SAVE || !permitted) return;
        String name = selected;
        selected = null;
        if (result != RESULT_OK || data == null || data.getData() == null || name == null) return;
        if (!"content".equals(data.getData().getScheme())) return;
        writing = true;
        generation++;
        status.setText("Speichere …");
        save.setVisibility(View.GONE);
        check.setEnabled(false);
        open.setEnabled(false);
        worker.execute(() -> {
            boolean ok = false;
            try {
                Factory files = Factory.localBase(root(), name, new StringBuilder());
                if (files == null) throw new IOException();
                try (OutputStream out = getContentResolver().openOutputStream(data.getData(), "wt")) {
                    if (out == null) throw new IOException();
                    files.export(out);
                }
                ok = true;
            } catch (IOException | RuntimeException ignored) {
                // No paths or model contents in logs.
            }
            boolean saved = ok;
            runOnUiThread(() -> {
                if (isDestroyed()) return;
                writing = false;
                check.setEnabled(true);
                open.setEnabled(true);
                status.setText(saved ? "ZIP gespeichert" : "Speichern fehlgeschlagen");
                details.setText(!saved ? "Unvollständige ZIP verwerfen und erneut prüfen." :
                        name.equals("de") ? "Privat auf das Xiaomi kopieren und in Morphe bei „Import German Samsung model“ auswählen." :
                        "Privat auf das Xiaomi kopieren. Für de_tf wird „Import German Samsung model“ ab dev.8 benötigt.");
            });
        });
    }

    @Override protected void onDestroy() {
        worker.shutdown();
        super.onDestroy();
    }
}
