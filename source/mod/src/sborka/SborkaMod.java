package sborka;

import java.nio.file.Path;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.toasts.SystemToast;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.network.chat.Component;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import sborka.core.Pack;
import sborka.core.Updater;

public final class SborkaMod implements ClientModInitializer {
    static final Logger LOG = LoggerFactory.getLogger("sborka");
    static final Updater UPDATER = new Updater(FabricLoader.getInstance().getGameDir());
    private static volatile Pack.Info found;
    private static volatile String last;

    @Override
    public void onInitializeClient() {
        Thread t = new Thread(() -> {
            try { last = UPDATER.lastResult(); } catch (Exception e) { LOG.warn("Не прочитан итог обновления", e); }
            try {
                found = UPDATER.check();
                LOG.info(found == null ? "Сборка свежая" : "Есть обновление сборки: версия " + found.version);
            } catch (Exception e) { LOG.warn("Не получилось проверить обновления: {}", e.toString()); }
        }, "sborka-update-check");
        t.setDaemon(true);
        t.start();
        ScreenEvents.AFTER_INIT.register((client, screen, w, h) -> {
            if (screen instanceof TitleScreen title) ScreenEvents.afterTick(title).register(s -> onTitle(client, title));
        });
    }

    private static void onTitle(Minecraft client, TitleScreen title) {
        if (client.gui.overlay() != null || client.gui.screen() != title) return;
        String result = last;
        if (result != null) {
            last = null;
            boolean ok = result.equals("ok");
            SystemToast.add(client.gui.toastManager(), SystemToast.SystemToastId.PERIODIC_NOTIFICATION,
                    Component.literal(ok ? "Сборка обновлена" : "Обновление не поставилось"), Component.literal(ok ? "Приятной игры!" : result));
        }
        Pack.Info info = found;
        if (info == null) return;
        found = null; // offered once per launch
        client.gui.setScreen(new UpdateScreen(title, info));
    }

    static Path jar() {
        return FabricLoader.getInstance().getModContainer("sborka").orElseThrow().getOrigin().getPaths().getFirst();
    }
}
