package org.femto.crv;

final class Speed {
    static final int TIMEOUT_MS = 6000;

    static boolean usable(long ageMs, float accuracyMetres) {
        return ageMs >= -1000 && ageMs < TIMEOUT_MS && accuracyMetres <= 100;
    }

    static String format(float metresPerSecond, boolean miles) {
        if (!Float.isFinite(metresPerSecond) || metresPerSecond < 0) return "—";
        return String.valueOf(Math.round(metresPerSecond * (miles ? 2.2369363f : 3.6f)));
    }
}
