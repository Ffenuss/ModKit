package dev.modkit.polar;

final class Route {
    static { System.loadLibrary("polar_route"); }
    private static native int advance(int position, boolean turbo);
    private int distance;

    int distance() { return distance; }
    void drive(boolean turbo) { distance = advance(distance, turbo); }
}
