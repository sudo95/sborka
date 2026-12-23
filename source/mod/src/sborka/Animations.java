package sborka;

import net.minecraft.client.Minecraft;
import net.minecraft.server.packs.repository.PackRepository;

/** Fresh Animations is a resource pack: switching it means selecting it and letting the game reload its files. */
final class Animations {
    private static PackRepository packs() { return Minecraft.getInstance().getResourcePackRepository(); }

    private static String id() { return packs().getAvailableIds().stream().filter(i -> i.startsWith("file/FreshAnimations")).findFirst().orElse(null); }

    static boolean installed() { return id() != null; }

    static boolean on() { return packs().getSelectedIds().contains(id()); }

    static void set(boolean on) {
        if (!installed() || on == on()) return;
        if (on) packs().addPack(id()); else packs().removePack(id());
        Minecraft.getInstance().options.updateResourcePacks(packs()); // saves the choice and reloads
    }
}
