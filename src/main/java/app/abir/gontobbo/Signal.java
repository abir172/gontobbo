package app.abir.gontobbo;

final class Signal {
    static final long TIMEOUT_MS = 30_000;
    static boolean fresh(long now, long fix) {
        return fix >= 0 && fix <= now && now - fix < TIMEOUT_MS;
    }
    static boolean withinRadius(float meters, int radius) {
        return meters >= 0 && meters <= radius;
    }
}
