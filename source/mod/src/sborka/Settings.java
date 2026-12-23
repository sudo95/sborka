package sborka;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import net.fabricmc.loader.api.FabricLoader;

/** The player's own switches of the pack. Updates never touch this file. */
final class Settings {
    private static final Path FILE = FabricLoader.getInstance().getGameDir().resolve("sborka/settings.txt");

    static volatile boolean picture = true, phrases = true;

    static void load() {
        try {
            if (!Files.exists(FILE)) return;
            List<String> lines = Files.readAllLines(FILE);
            picture = !lines.contains("picture=false");
            phrases = !lines.contains("phrases=false");
        } catch (IOException e) { SborkaMod.LOG.warn("Не прочитаны настройки сборки", e); }
    }

    static void save() {
        try { Files.write(FILE, List.of("picture=" + picture, "phrases=" + phrases)); }
        catch (IOException e) { SborkaMod.LOG.warn("Не сохранены настройки сборки", e); }
    }
}
