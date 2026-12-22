package org.ungoogled.samsungkeyboard;

/** Paired discharge rates from the whole device, never attributed directly to an app. */
final class KosmicEnergy {
    static final long WINDOW = 120_000L;
    static final int LOW = 15;

    static boolean supported(int charge, int percent) {
        return percent >= LOW && percent <= 100 && charge > 0 && charge < 30_000_000;
    }

    // Normalize with the *initial* remaining charge and percentage. An Android charge counter is
    // in µAh, not mAh. A flat, rising or obviously discontinuous gauge is not evidence of savings.
    static double difference(int a, int b, int c, int percent, long t1, long t2, boolean stillFirst) {
        if (!supported(a, percent) || b >= a || c >= b || c <= 0 ||
                t1 < WINDOW || t2 < WINDOW || t1 > WINDOW + 5000 || t2 > WINDOW + 5000)
            return Double.NaN;
        double scale = 3600000d * percent / a;
        double first = (a - b) * scale / t1, second = (b - c) * scale / t2;
        if (first > 100 || second > 100) return Double.NaN;
        return stillFirst ? second - first : first - second;
    }

    int count;
    double mean, m2;
    void add(double delta) {
        if (!Double.isFinite(delta)) return;
        double previous = mean;
        mean += (delta - mean) / ++count;
        m2 += (delta - previous) * (delta - mean);
    }

    double spread() {
        return count < 2 ? Double.NaN : Math.sqrt(Math.max(0, m2 / (count - 1)));
    }
}
