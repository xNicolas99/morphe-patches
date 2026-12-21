/** Compare the Android compatibility helpers to the Java 21 contract, including signed zeros and NaN. */
public final class ClampCheck {
    private interface Clamp {
        float apply(float value, float min, float max);
    }

    private static String outcome(Clamp clamp, float value, float min, float max) {
        try {
            return Float.toString(clamp.apply(value, min, max));
        } catch (IllegalArgumentException ex) {
            return "IllegalArgumentException";
        }
    }

    private static int check(String module, Clamp clamp) {
        float[] values = {Float.NEGATIVE_INFINITY, -1.0f, -0.0f, +0.0f, 1.0f, Float.POSITIVE_INFINITY, Float.NaN};
        int total = 0;
        for (float value : values) {
            for (float min : values) {
                for (float max : values) {
                    String expected = outcome(Math::clamp, value, min, max);
                    String actual = outcome(clamp, value, min, max);
                    if (!expected.equals(actual)) {
                        throw new AssertionError(module + ".clamp(" + value + ", " + min + ", " + max
                                + ") expected " + expected + ", got " + actual);
                    }
                    total++;
                }
            }
        }
        return total;
    }

    public static void main(String[] args) {
        int total = check("samsungkeyboard", org.ungoogled.samsungkeyboard.Java21::clamp)
                + check("samsunglauncher", org.ungoogled.samsunglauncher.Java21::clamp)
                + check("asuslauncher", org.ungoogled.asuslauncher.Java21::clamp)
                + check("coloroslauncher", org.ungoogled.coloroslauncher.Java21::clamp);
        System.out.println(total + " clamp comparisons passed");
    }
}
