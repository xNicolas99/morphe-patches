package org.ungoogled.honeyboardexport;

/** Only numeric results pass to the launcher. Never save a request, a response body or editor input. */
public final class DownloadStatus {
    public static void answer(String result) {
        StartupTrace.record(result != null && result.matches("[0-9]{1,6}") ? Integer.parseInt(result) : 0);
    }

    public static void failure(int error) {
        if (error < 0 && error >= -100) StartupTrace.record(error);
    }

    static String label() {
        int code = StartupTrace.result();
        if (code > 0) return "Letzte Antwort des Samsung-Sprachdienstes · Code " + code;
        switch (code) {
            case -10: return "Die Signaturprüfung ist fehlgeschlagen.";
            case -14: return "Samsung hat den Dateipfad abgelehnt.";
            case -15: return "Das Kopieren ist fehlgeschlagen.";
            case -16: return "Das Entpacken ist fehlgeschlagen.";
            case -17: return "Download abgebrochen.";
            case -18: return "Keine Dateiinformationen vom Dienst.";
            case -19: return "Zeitüberschreitung beim Download.";
            default: return code == 0 ? "" : "Downloadfehler " + code + ".";
        }
    }
}
