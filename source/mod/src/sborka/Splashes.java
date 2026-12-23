package sborka;

import java.io.BufferedReader;
import java.io.IOException;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.SplashRenderer;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

/** Our own yellow lines next to the logo: every second time one of them, otherwise the game's. One line of the file is one phrase. */
public final class Splashes {
    private static final Identifier FILE = Identifier.fromNamespaceAndPath("sborka", "texts/splashes.txt");

    /** Null when it is the game's turn. */
    public static SplashRenderer pick() {
        ThreadLocalRandom random = ThreadLocalRandom.current();
        if (!Settings.phrases || random.nextBoolean()) return null;
        var file = Minecraft.getInstance().getResourceManager().getResource(FILE);
        if (file.isEmpty()) return null;
        try (BufferedReader in = file.get().openAsReader()) {
            List<String> lines = in.lines().map(String::trim).filter(l -> !l.isEmpty()).toList();
            return lines.isEmpty() ? null : new SplashRenderer(Component.literal(lines.get(random.nextInt(lines.size()))).withColor(0xFFFF00));
        } catch (IOException e) {
            SborkaMod.LOG.warn("Не прочитаны надписи меню", e);
            return null;
        }
    }
}
