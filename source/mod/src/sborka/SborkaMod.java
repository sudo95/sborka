package sborka;

import java.io.IOException;
import java.nio.file.Path;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.toasts.SystemToast;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import sborka.core.Pack;
import sborka.core.Updater;
import sborka.karta.Karta;

public final class SborkaMod implements ClientModInitializer {
    static final Logger LOG = LoggerFactory.getLogger("sborka");
    static final Updater UPDATER = new Updater(FabricLoader.getInstance().getGameDir());
    private static final long RECHECK = 30 * 60_000L;

    private static volatile Pack.Info available;
    private static volatile long checked;
    private static volatile boolean offer; // the update screen opens by itself once per launch
    private static volatile String last;

    @Override
    public void onInitializeClient() {
        Settings.load();
        Durability.init();
        if (FabricLoader.getInstance().isModLoaded("peptics_atlas")) Karta.init();
        background(Background::open);
        background(() -> {
            try { last = UPDATER.lastResult(); } catch (IOException e) { LOG.warn("Не прочитан итог обновления", e); }
            checkQuietly();
            offer = available != null;
        });
        Identifier late = Identifier.fromNamespaceAndPath("sborka", "late"); // after Mod Menu has placed its button
        ScreenEvents.AFTER_INIT.addPhaseOrdering(Event.DEFAULT_PHASE, late);
        ScreenEvents.AFTER_INIT.register(late, (client, screen, w, h) -> {
            if (!(screen instanceof TitleScreen || screen instanceof PauseScreen)) return;
            if (UPDATER.active()) MenuButton.add(screen);
            if (screen instanceof TitleScreen title) TitleLayout.apply(title);
            if (!UPDATER.active()) return;
            if (screen instanceof TitleScreen title) ScreenEvents.afterTick(title).register(s -> onTitle(client, title));
            if (checked != 0 && System.currentTimeMillis() - checked > RECHECK) background(SborkaMod::checkQuietly);
        });
    }

    /** The newer version found by the last check, or null. */
    static Pack.Info available() { return available; }

    static Pack.Info check() throws IOException {
        checked = System.currentTimeMillis();
        return available = UPDATER.check();
    }

    private static void checkQuietly() {
        try {
            Pack.Info i = check();
            LOG.info(i == null ? "Сборка свежая" : "Есть обновление сборки: версия " + i.version);
        } catch (Exception e) { LOG.warn("Не получилось проверить обновления: {}", e.toString()); }
    }

    static void background(Runnable job) {
        Thread t = new Thread(job, "sborka-update");
        t.setDaemon(true);
        t.start();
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
        if (!offer) return;
        offer = false;
        client.gui.setScreen(new UpdateScreen(title));
    }

    static Path jar() {
        return FabricLoader.getInstance().getModContainer("sborka").orElseThrow().getOrigin().getPaths().getFirst();
    }
}
