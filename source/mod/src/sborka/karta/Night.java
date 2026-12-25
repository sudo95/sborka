package sborka.karta;

/** Makes the atlas easier on the eyes: its paper is almost white and fills the screen. Light colors are dimmed by half, dark ones less. */
public final class Night {
    /** For the book around the map: the same as the map's paper gets. */
    public static final int PAPER = 0xFF78736F, INK = 0xFF2A2018;

    private Night() {}

    public static void dim(int[] argb) { for (int i = 0; i < argb.length; i++) argb[i] = dim(argb[i]); }

    private static int dim(int c) {
        int r = c >> 16 & 255, g = c >> 8 & 255, b = c & 255;
        double light = 0.3 * r + 0.59 * g + 0.11 * b, t = Math.clamp((light / 255 - 0.4) / 0.4, 0, 1), k = 0.70 - 0.24 * t * t * (3 - 2 * t);
        return c & 0xFF000000 | part(r, light, k * 1.02) << 16 | part(g, light, k * 0.98) << 8 | part(b, light, k * 0.95);
    }

    /** Dimmed colors look washed out, so they are made a little stronger. */
    private static int part(int v, double light, double k) { return (int) Math.clamp((light + (v - light) * 1.35) * k, 0, 255); }
}
