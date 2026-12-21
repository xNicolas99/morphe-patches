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
    private Button save, open, check, all;
    private TextView status, details, overview, report;
    private Button toggle;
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
        text("Wähle die Sprachmodelle für dein Xiaomi. Alle markierten Pakete kommen in eine ZIP.", 16, 0xffd5dfeb, 8);
        status = text("", 19, SKY, 20);
        all = button("Alle auswählen", false, v -> {
            if (ready == null || selected != null || writing) return;
            boolean select = chosen.size() != ready.choices.size();
            for (int i = 0; i < rows.getChildCount(); i++)
                ((CheckBox) rows.getChildAt(i)).setChecked(select);
        });
        all.setVisibility(View.GONE);
        rows = new LinearLayout(this);
        rows.setOrientation(LinearLayout.VERTICAL);
        body.addView(rows);
        summary = text("", 15, 0xffd5dfeb, 14);
        save = button("Auswahl speichern", true, v -> choose());
        save.setVisibility(View.GONE);
        check = button("Erneut prüfen", false, v -> scan());
        overview = text("", 15, 0xffefcf9d, 15);
        overview.setVisibility(View.GONE);
        toggle = button("Modellprüfung anzeigen", false, v -> {
            boolean show = report.getVisibility() != View.VISIBLE;
            report.setVisibility(show ? View.VISIBLE : View.GONE);
            toggle.setText(show ? "Modellprüfung ausblenden" : "Modellprüfung anzeigen");
        });
        toggle.setVisibility(View.GONE);
        report = text("", 15, 0xffd5dfeb, 12);
        report.setTextIsSelectable(true);
        report.setVisibility(View.GONE);
        details = text("", 15, SKY, 16);
        details.setTextIsSelectable(true);
        text("Weitere Sprachen", 18, Color.WHITE, 26).setTypeface(Typeface.DEFAULT_BOLD);
        text("Fehlende Modelle kannst du über die Texterkennung dieser Kopie laden, wenn Samsung sie anbietet. Ein installiertes Layout allein reicht nicht aus.", 15, 0xffbccde1, 8);
        alternate = button("Eingabesprachen öffnen", false, v -> launch("languagesandtypes.ui.LanguagesAndTypesActivity"));
        open = button("Texterkennung öffnen", false, v -> launch("smarttyping.predictivetext.PredictiveTextSettings"));
        text("Andere Sprachmodelle", 17, Color.WHITE, 22).setTypeface(Typeface.DEFAULT_BOLD);
        text("Japanisch verwendet Omron. Auch für Chinesisch gibt es eigene Formate. Diese Modelle können hier nicht exportiert werden. Die Downloads der originalen Tastatur bleiben privat.", 15, 0xffacbed2, 8);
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

    private LanguagePacks available() throws IOException {
        // The helper is built exclusively from 594075400. Its manifest and raw resource ID
        // are verified after patching. Never take a catalog or a source path from an Intent.
        int resource = 0x7f12004c;
        if (!"language".equals(getResources().getResourceEntryName(resource))) throw new IOException();
        try (java.io.InputStream input = getResources().openRawResource(resource)) {
            return LanguagePacks.scan(LanguagePackPolicy.catalog(input), root(), Factory.firmware());
        }
    }

    private static String size(long bytes) {
        return String.format(Locale.GERMAN, "%.1f MB", bytes / 1000000.0);
    }

    private void update() {
        if (ready == null) return;
        long bytes = 0;
        for (String id : chosen) bytes += ready.choices.get(id).size();
        boolean fits = ready.fits(chosen);
        all.setText(chosen.size() == ready.choices.size() ? "Auswahl aufheben" : "Alle auswählen");
        summary.setText(chosen.isEmpty() ? "Wähle mindestens eine Sprache aus." :
                chosen.size() + " ausgewählt   ·   " + size(bytes) + " vor dem Packen");
        if (!chosen.isEmpty() && !fits)
            summary.append("\nBitte auf höchstens 16 Pakete und 128 MiB reduzieren.");
        save.setEnabled(!writing && fits);
    }

    private void show(LanguagePacks packs, String diagnostic) {
        ready = packs;
        check.setEnabled(true);
        chosen.retainAll(packs.choices.keySet());
        if (initial && packs.choices.containsKey("de")) chosen.add("de");
        initial = false;
        int n = packs.choices.size();
        all.setVisibility(n > 1 ? View.VISIBLE : View.GONE);
        status.setText(n == 0 ? "Kein passendes Paket gefunden" :
                n == 1 ? "1 Paket exportierbar" : n + " Pakete exportierbar");
        rows.removeAllViews();
        for (String code : packs.choices.keySet()) {
            Factory pack = packs.choices.get(code);
            CheckBox row = new CheckBox(this);
            row.setButtonTintList(ColorStateList.valueOf(SKY));
            row.setTextColor(Color.WHITE);
            row.setTextSize(16);
            row.setText(LanguagePacks.label(code) + "  ·  " + size(pack.size()) + "\n" +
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
        overview.setText(packs.overview());
        overview.setVisibility(overview.length() == 0 ? View.GONE : View.VISIBLE);
        report.setText(packs.report());
        toggle.setVisibility(View.VISIBLE);
        details.setText(diagnostic.isEmpty() ? "" : "Letzter Aufruf der Samsung-Einstellungen\n" + diagnostic);
        details.setVisibility(diagnostic.isEmpty() ? View.GONE : View.VISIBLE);
    }

    private void scan() {
        if (!permitted || writing || selected != null) return;
        final int request = ++generation;
        ready = null;
        all.setVisibility(View.GONE);
        rows.removeAllViews();
        save.setVisibility(View.GONE);
        check.setEnabled(false);
        status.setText("Suche verfügbare Pakete …");
        summary.setText("");
        details.setText("");
        overview.setVisibility(View.GONE);
        report.setVisibility(View.GONE);
        toggle.setVisibility(View.GONE);
        toggle.setText("Modellprüfung anzeigen");
        worker.execute(() -> {
            try {
                LanguagePacks packs = available();
                String diagnostic = (DownloadStatus.label() + "\n" + StartupTrace.diagnosis(this)).trim();
                runOnUiThread(() -> {
                    if (!isDestroyed() && request == generation) show(packs, diagnostic);
                });
            } catch (IOException | RuntimeException unavailable) {
                runOnUiThread(() -> {
                    if (isDestroyed() || request != generation) return;
                    check.setEnabled(true);
                    status.setText("Sprachkatalog oder Speicher nicht lesbar");
                    summary.setText("Bitte die vollständige Galaxy-Testkopie verwenden und erneut prüfen.");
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
        all.setVisibility(View.GONE);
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
                LanguagePacks packs = snapshot == null ? available() : snapshot;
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
                        (codes.size() == 1 ? "Ein Paket gespeichert. " : codes.size() + " Pakete gespeichert. ") + "Die ZIP auf dem Xiaomi mit Morphe-Patches ab dev.13 unter „Import Samsung language packs“ auswählen.");
            });
        });
    }

    @Override protected void onDestroy() {
        worker.shutdown();
        super.onDestroy();
    }
}
