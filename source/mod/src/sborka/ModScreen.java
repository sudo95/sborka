package sborka;

import net.minecraft.client.gui.screens.Screen;

/** Our other mods name a method like this under "sborka_screen" in fabric.mod.json and get a button in {@link PackScreen}. */
public interface ModScreen {
    String KEY = "sborka_screen";

    Screen open(Screen parent);
}
