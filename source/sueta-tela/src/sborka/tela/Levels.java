package sborka.tela;

/** Vanilla experience arithmetic, usable on both sides. */
public final class Levels {
    private Levels() {
    }

    public static int toNext(int level) {
        return level >= 30 ? 112 + (level - 30) * 9 : level >= 15 ? 37 + (level - 15) * 5 : 7 + level * 2;
    }

    /** From the level and the bar: the player's {@code totalExperience} is not reduced by enchanting, so it would give spent points back. */
    public static int points(int level, float bar) {
        double l = level;
        double points = l <= 16 ? l * l + 6 * l : l <= 31 ? 2.5 * l * l - 40.5 * l + 360 : 4.5 * l * l - 162.5 * l + 2220;
        return (int) Math.min(Integer.MAX_VALUE, points + Math.round(bar * toNext(level)));
    }

    public static int level(int points) {
        int level = 0;
        while (points(level + 1, 0) <= points && points(level + 1, 0) < Integer.MAX_VALUE) {
            level++;
        }
        return level;
    }

    /** How full the bar is, from 0 to 1. */
    public static float bar(int points) {
        int level = level(points);
        return (points - points(level, 0)) / (float) toNext(level);
    }
}
