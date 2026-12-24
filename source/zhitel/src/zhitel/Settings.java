package zhitel;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import net.fabricmc.loader.api.FabricLoader;

final class Settings {
    private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("zhitel.txt");

    /** Show the goods at all: off until the player wants it. Count only the highest level of a book as found. */
    static boolean show = false, maxOnly = true;
    static final Set<String> books = new TreeSet<>();

    static void load() {
        try {
            if (!Files.exists(FILE)) {
                return;
            }
            List<String> lines = Files.readAllLines(FILE);
            show = lines.contains("show=true");
            maxOnly = !lines.contains("maxOnly=false");
            books.clear();
            lines.stream().filter(l -> l.startsWith("book=")).forEach(l -> books.add(l.substring(5)));
        } catch (IOException e) {
            Zhitel.LOG.warn("Settings not read", e);
        }
    }

    static void save() {
        try {
            StringBuilder s = new StringBuilder("show=" + show + "\nmaxOnly=" + maxOnly + "\n");
            books.forEach(b -> s.append("book=").append(b).append('\n'));
            Files.writeString(FILE, s);
        } catch (IOException e) {
            Zhitel.LOG.warn("Settings not saved", e);
        }
    }
}
