package org.ungoogled.honeyboardexport;

/** Only numeric results, in memory. Never save a request, a response body or editor input. */
public final class DownloadStatus {
    private static volatile int service = -1;
    private static volatile int job;

    public static void answer(String result) {
        service = result != null && result.matches("[0-9]{1,6}") ? Integer.parseInt(result) : -1;
        job = 0;
    }

    public static void failure(int error) {
        job = error < 0 && error >= -100 ? error : 0;
    }

    static void reset() {
        service = -1;
        job = 0;
    }

    static String label() {
        int code = service;
        int failure = job;
        if (code > 0) return "Samsung meldet Code " + code + ".";
        switch (failure) {
            case -10: return "Die Signaturprüfung ist fehlgeschlagen.";
            case -14: return "Samsung hat den Dateipfad abgelehnt.";
            case -15: return "Das Kopieren ist fehlgeschlagen.";
            case -16: return "Das Entpacken ist fehlgeschlagen.";
            case -17: return "Download abgebrochen.";
            case -18: return "Keine Dateiinformationen vom Dienst.";
            case -19: return "Zeitüberschreitung beim Download.";
            default: return failure == 0 ? "" : "Downloadfehler " + failure + ".";
        }
    }
}
