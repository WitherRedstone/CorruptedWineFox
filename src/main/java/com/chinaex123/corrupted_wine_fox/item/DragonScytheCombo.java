package com.chinaex123.corrupted_wine_fox.item;

public final class DragonScytheCombo {
    private DragonScytheCombo() {
    }

    public static int length(int step) {
        return step == 3 ? 21 : 12;
    }

    public static int next(int last, long elapsed) {
        return last == 0 || last == 3 || elapsed > length(last) + 14 ? 1 : last + 1;
    }

    public static boolean active(int step, int tick) {
        return step == 3 ? tick >= 5 && tick <= 16 : tick == 5;
    }

    public static double progress(int step, double time) {
        return Math.clamp((time - (step == 3 ? 5 : 3)) / (step == 3 ? 11 : 5), 0, 1);
    }

    public static double angle(int step, double time) {
        double fraction = progress(step, time);
        return step == 3 ? 360 * fraction : (step == 1 ? 1 : -1) * (76 - 152 * fraction);
    }
}
