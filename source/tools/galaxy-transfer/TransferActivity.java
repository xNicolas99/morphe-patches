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
import android.widget.CheckBox;
import android.content.res.ColorStateList;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.Locale;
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
    private final LinkedHashSet<String> chosen = new LinkedHashSet<>();
    private ArrayList<String> selected;
    private LinearLayout rows;
    private LanguagePacks ready;
    private TextView summary;
    private Button alternate;
    private boolean initial = true;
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
        if (state != null) {
            selected = state.getStringArrayList("pending");
            ArrayList<String> previous = state.getStringArrayList("chosen");
            if (previous != null) chosen.addAll(previous);
            initial = state.getBoolean("initial");
        }
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(INK);
        scroll.setFitsSystemWindows(true);
        body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(dp(24), dp(40), dp(24), dp(64));
        scroll.addView(body);
        text("GALAXY    /    HONEYBOARD     " + TransferFactory.VERSION, 12, SKY, 0).setLetterSpacing(.10f);
        text("Sprachpakete", 32, Color.WHITE, 14).setTypeface(Typeface.DEFAULT_BOLD);
        text("Wähle die Sprachen für dein Xiaomi. Alle ausgewählten Pakete kommen in eine ZIP.", 16, 0xffd5dfeb, 8);
        status = text("", 19, SKY, 20);
        rows = new LinearLayout(this);
        rows.setOrientation(LinearLayout.VERTICAL);
        body.addView(rows);
        summary = text("", 15, 0xffd5dfeb, 14);
        save = button("Auswahl speichern", true, v -> choose());
        save.setVisibility(View.GONE);
        check = button("Erneut prüfen", false, v -> scan());
        text("Weitere Sprachen", 18, Color.WHITE, 26).setTypeface(Typeface.DEFAULT_BOLD);
        text("Wähle die Eingabesprache in dieser Kopie. Aktiviere dann die Texterkennung dafür und warte auf einen angebotenen Download.", 15, 0xffbccde1, 8);
        alternate = button("Eingabesprachen öffnen", false, v -> launch("languagesandtypes.ui.LanguagesAndTypesActivity"));
        open = button("Texterkennung öffnen", false, v -> launch("smarttyping.predictivetext.PredictiveTextSettings"));
        details = text("", 15, SKY, 16);
        details.setTextIsSelectable(true);
        text("Privat aufbewahren", 17, Color.WHITE, 16).setTypeface(Typeface.DEFAULT_BOLD);
        text("Speichere nur Pakete, die du verwenden darfst. Übertrage die ZIP direkt auf dein Xiaomi. ZIP und gepatchte Tastatur enthalten die ausgewählten Modelldateien.", 15, 0xffacbed2, 8);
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
        out.putStringArrayList("pending", selected);
        out.putStringArrayList("chosen", new ArrayList<>(chosen));
        out.putBoolean("initial", initial);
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

    private static String label(String code) {
        return Locale.forLanguageTag(code.replace('_', '-')).getDisplayName(Locale.GERMAN);
    }

    private static String size(long bytes) {
        return String.format(Locale.GERMAN, "%.1f MB", bytes / 1000000.0);
    }

    private void update() {
        if (ready == null) return;
        long bytes = 0;
        for (String id : chosen) bytes += ready.choices.get(id).size();
        boolean fits = chosen.size() <= LanguagePacks.MAX_PACKS && bytes <= LanguagePacks.MAX_BYTES;
        summary.setText(!fits ? "Bitte höchstens 16 Pakete und 128 MiB auswählen." :
                chosen.isEmpty() ? "Wähle mindestens eine Sprache aus." :
                chosen.size() + " ausgewählt   ·   " + size(bytes) + " vor dem Packen");
        save.setEnabled(!writing && !chosen.isEmpty() && fits);
    }

    private void show(LanguagePacks packs, String diagnostic) {
        ready = packs;
        check.setEnabled(true);
        chosen.retainAll(packs.choices.keySet());
        if (initial && packs.choices.containsKey("de")) chosen.add("de");
        initial = false;
        int n = packs.choices.size();
        status.setText(n == 0 ? "Kein passendes Paket gefunden" :
                n == 1 ? "1 Paket verfügbar" : n + " Pakete verfügbar");
        rows.removeAllViews();
        for (String code : packs.choices.keySet()) {
            Factory pack = packs.choices.get(code);
            CheckBox row = new CheckBox(this);
            row.setButtonTintList(ColorStateList.valueOf(SKY));
            row.setTextColor(Color.WHITE);
            row.setTextSize(16);
            row.setText(label(code) + "  ·  " + size(pack.size()) + "\n" +
                    (packs.factory.contains(code) ? "Werksdaten" : "Testkopie") + "  ·  " + pack.count() + " Dateien");
            row.setPadding(dp(9), dp(12), dp(8), dp(12));
            row.setFilterTouchesWhenObscured(true);
            GradientDrawable bg = new GradientDrawable();
            bg.setColor(0xff1a2a3e);
            bg.setCornerRadius(dp(14));
            row.setBackground(bg);
            row.setChecked(chosen.contains(code));
            row.setOnCheckedChangeListener((v, checked) -> {
                if (checked) chosen.add(code); else chosen.remove(code);
                update();
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
            lp.topMargin = dp(8);
            rows.addView(row, lp);
        }
        update();
        if (n == 0) summary.setText("Nach dem Download hier erneut prüfen.");
        save.setVisibility(n == 0 ? View.GONE : View.VISIBLE);
        StringBuilder report = new StringBuilder(diagnostic);
        for (String id : packs.rejected.keySet()) {
            if (report.length() > 2000) break;
            report.append("\n\n").append(label(id)).append(" · ").append(packs.rejected.get(id));
        }
        details.setText(report.toString().trim());
    }

    private void scan() {
        if (!permitted || writing || selected != null) return;
        final int request = ++generation;
        ready = null;
        rows.removeAllViews();
        save.setVisibility(View.GONE);
        check.setEnabled(false);
        status.setText("Suche verfügbare Pakete …");
        summary.setText("");
        details.setText("");
        worker.execute(() -> {
            try {
                LanguagePacks packs = LanguagePacks.scan(root(), Factory.firmware());
                String diagnostic = (DownloadStatus.label() + "\n" + StartupTrace.diagnosis(this)).trim();
                runOnUiThread(() -> {
                    if (!isDestroyed() && request == generation) show(packs, diagnostic);
                });
            } catch (RuntimeException unavailable) {
                runOnUiThread(() -> {
                    if (!isDestroyed() && request == generation) show(new LanguagePacks(), "Speicher nicht lesbar.");
                });
            }
        });
    }

    private void choose() {
        if (!permitted || writing || ready == null || chosen.isEmpty() || selected != null) return;
        selected = new ArrayList<>(chosen);
        try {
            startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT).setType("application/zip")
                    .addCategory(Intent.CATEGORY_OPENABLE).putExtra(Intent.EXTRA_TITLE, "Honeyboard-Sprachen.zip"), SAVE);
        } catch (RuntimeException e) {
            selected = null;
            status.setText("Keine lokale Dateiauswahl verfügbar");
        }
    }

    @Override protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (request != SAVE || !permitted) return;
        ArrayList<String> codes = selected;
        selected = null;
        if (result != RESULT_OK || data == null || data.getData() == null || codes == null) return;
        if (!"content".equals(data.getData().getScheme())) return;
        writing = true;
        generation++;
        status.setText("Speichere ZIP …");
        save.setVisibility(View.GONE);
        rows.removeAllViews();
        summary.setText("");
        check.setEnabled(false);
        open.setEnabled(false);
        alternate.setEnabled(false);
        LanguagePacks snapshot = ready;
        worker.execute(() -> {
            boolean ok = false;
            try {
                LanguagePacks packs = snapshot == null ? LanguagePacks.scan(root(), Factory.firmware()) : snapshot;
                try (OutputStream out = getContentResolver().openOutputStream(data.getData(), "wt")) {
                    if (out == null) throw new IOException();
                    packs.save(codes, out);
                }
                ok = true;
            } catch (IOException | RuntimeException ignored) {
                // Never log paths or model contents.
            }
            boolean saved = ok;
            runOnUiThread(() -> {
                if (isDestroyed()) return;
                writing = false;
                check.setEnabled(true);
                open.setEnabled(true);
                alternate.setEnabled(true);
                status.setText(saved ? "ZIP gespeichert" : "Speichern fehlgeschlagen");
                summary.setText(!saved ? "Unvollständige ZIP verwerfen und erneut prüfen." :
                        (codes.size() == 1 ? "Ein Paket gespeichert. " : codes.size() + " Pakete gespeichert. ") + "Die ZIP auf dem Xiaomi in Morphe ab dev.9 unter „Import Samsung language packs“ auswählen.");
            });
        });
    }

    @Override protected void onDestroy() {
        worker.shutdown();
        super.onDestroy();
    }
}
