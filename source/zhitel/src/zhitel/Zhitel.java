package zhitel;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.resources.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class Zhitel implements ClientModInitializer {
    static final Logger LOG = LoggerFactory.getLogger("zhitel");
    static KeyMapping books;

    /** The pack's own settings open this, so the mod can be switched on without a key. */
    public static Screen screen(Screen parent) {
        return new BooksScreen(parent);
    }

    @Override
    public void onInitializeClient() {
        Settings.load();
        books = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.zhitel.books", InputConstants.UNKNOWN.getValue(), KeyMapping.Category.MISC));
        HudElementRegistry.attachElementBefore(VanillaHudElements.CHAT, Identifier.fromNamespaceAndPath("zhitel", "goods"), Card::draw);
        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            while (books.consumeClick()) {
                if (mc.level != null && mc.gui.screen() == null) {
                    mc.gui.setScreen(new BooksScreen(null));
                }
            }
            Peek.tick(mc);
            Fireworks.tick(mc);
        });
    }
}
