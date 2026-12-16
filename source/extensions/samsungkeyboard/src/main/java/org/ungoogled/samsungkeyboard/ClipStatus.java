package org.ungoogled.samsungkeyboard;

import java.util.Locale;

/** Fixed messages only, held in memory for this input session. */
enum ClipStatus {
    EMPTY(101, "Kein Bild in der Zwischenablage.", "No image on the clipboard."),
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
    SCANNED(303, "Screenshot-Ordner geprüft.", "Screenshots folder checked."),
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
