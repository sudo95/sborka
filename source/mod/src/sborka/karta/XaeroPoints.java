package sborka.karta;

import com.peptic.atlas.data.Waypoint;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;

/** Reads Xaero's waypoints: one "waypoint:name:initials:x:y:z:color:disabled:type:…" line each. */
final class XaeroPoints {
    /** The atlas's closest color for each of Xaero's, in Xaero's order. */
    private static final String[] COLORS = {"slate", "sky", "moss", "sky", "terracotta", "lavender", "honey", "slate", "slate", "sky", "matcha",
            "sky", "terracotta", "lavender", "honey", "sage", "rose", "sky", "matcha", "rose", "cocoa"};
    /** Icon first, then parts of names that ask for it. */
    private static final String[][] ICONS = {{"skull", "смерт", "death", "опасн"}, {"portal", "портал", "portal", "незер", "nether"}, {"village", "деревн", "жител", "village"},
            {"farm", "ферм", "грядк", "farm"}, {"mine", "шахт", "алмаз", "mine"}, {"cave", "пещер", "cave"}, {"castle", "замок", "крепост", "бастион", "castle", "fortress"},
            {"eye", "стронг", "stronghold"}, {"temple", "храм", "пирамид", "temple"}, {"tower", "башн", "аванпост", "tower"}, {"ship", "корабл", "ship"},
            {"treasure", "сундук", "клад", "лут", "склад", "chest"}, {"house", "дом", "баз", "хат", "home", "house", "base"}};

    private XaeroPoints() {}

    static List<Waypoint> read(Path dir, String dimension) throws IOException {
        List<Waypoint> out = new ArrayList<>();
        if (!Files.isDirectory(dir)) return out;
        try (Stream<Path> s = Files.list(dir)) {
            for (Path f : s.filter(p -> p.toString().endsWith(".txt")).sorted().toList())
                for (String line : Files.readAllLines(f)) {
                    if (!line.startsWith("waypoint:")) continue;
                    try { out.add(point(line.split(":", -1), dimension)); }
                    catch (RuntimeException e) { Karta.LOG.warn("Метка не прочитана в {}", f.getFileName()); }
                }
        }
        return out;
    }

    private static Waypoint point(String[] p, String dimension) {
        String name = p[1].replace("§§", ":").trim();
        int type = Integer.parseInt(p[8]), color = Integer.parseInt(p[6]);
        boolean death = type == 1 || type == 2 || name.startsWith("gui.xaero_deathpoint");
        if (death) name = "Место смерти";
        int y = p[4].equals("~") ? 64 : Integer.parseInt(p[4]);
        return new Waypoint(name, dimension, Integer.parseInt(p[3]), y, Integer.parseInt(p[5]), death ? "skull" : icon(name), COLORS[Math.floorMod(color, COLORS.length)]);
    }

    private static String icon(String name) {
        String n = name.toLowerCase(Locale.ROOT);
        for (String[] i : ICONS) for (int k = 1; k < i.length; k++) if (n.contains(i[k])) return i[0];
        return "flag";
    }
}
