package org.ungoogled.samsungkeyboard;

import java.util.Locale;

/** Fixed messages only, held in memory for this input session. */
enum ClipStatus {
    EMPTY(101, "Kein kopiertes Bild in der Android-Zwischenablage.", "No copied image in the Android clipboard."),
    SENSITIVE(102, "Als sensibel markiert. Übersprungen.", "Marked sensitive. Skipped."),
    GRANT(103, "Leserecht fehlt. Bild erneut kopieren.", "No read grant. Copy the image again."),
    TYPE(104, "Bildtyp unbekannt oder unpassend.", "Unknown or mismatched image format."),
    BUSY(105, "Quelle antwortet nicht. Erneut versuchen.", "Source unavailable. Try again."),
    EDITOR(106, "Dieses Feld nimmt keine passenden Bilder an.", "This field cannot receive this image."),
    CHANGED(107, "Bild oder Eingabefeld hat gewechselt.", "Image or field changed."),
    REJECTED(108, "Ziel-App hat das Bild abgelehnt.", "Destination rejected the image."),
    READY(109, "Bild zum Einfügen bereit.", "Image ready to paste."),
    STORAGE(201, "Bild nicht gespeichert. Zugriff, Bildgröße und Speicher prüfen.", "Image not saved. Check access, image size and storage."),
    LIMIT(202, "Verlauf voll. Bilder lösen oder löschen.", "History full. Unpin or remove images."),
    SAVED(203, "Bild lokal gespeichert.", "Image saved locally."),
    FOLDER(301, "Lokalen Ordner Screenshots erneut auswählen.", "Select the local Screenshots folder again."),
    SCAN(302, "Screenshot noch nicht lesbar.", "Screenshot not yet readable."),
    SCANNED(303, "Keine aktuelle Aufnahme in der freigegebenen Quelle gefunden.", "No recent screenshot found in the allowed source."),
    SUBMITTED(304, "Screenshot an Samsung übergeben. Anzeige im Verlauf unbestätigt.", "Screenshot submitted to Samsung. History display unconfirmed."),
    PENDING(305, "Screenshot erkannt. Übergabe an Samsung noch offen.", "Screenshot found. Submission to Samsung pending."),
    ACCESS(306, "Kein Fotozugriff oder freigegebener Screenshot-Ordner.", "No photo access or shared screenshots folder."),
    OFF(307, "Screenshot-Erkennung ist ausgeschaltet.", "Screenshot detection is off."),
    LOCAL(308, "Screenshot erkannt. Keine Übergabe an Samsung vorgesehen.", "Screenshot found. No submission to Samsung requested."),
    LOCKED(309, "Verwaltung der Zwischenablage gesperrt. Gerätevorgaben prüfen.", "Clipboard settings locked. Check device restrictions."),
    PANEL(401, "Bildverlauf konnte nicht geöffnet werden.", "Cannot open image history.");

    final int code;
    final String de, en;

    ClipStatus(int code, String de, String en) {
        this.code = code;
        this.de = de;
        this.en = en;
    }

    @Override public String toString() {
        return "HB-CL-" + code + " · " + ("de".equals(Locale.getDefault().getLanguage()) ? de : en);
    }
}
