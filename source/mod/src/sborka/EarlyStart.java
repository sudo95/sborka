package sborka;

import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.entrypoint.PreLaunchEntrypoint;
import org.slf4j.LoggerFactory;
import sborka.core.ResourcePacks;

/** Runs before the game itself, so nothing here may touch the game's classes. */
public final class EarlyStart implements PreLaunchEntrypoint {
    @Override
    public void onPreLaunch() {
        try { ResourcePacks.enable(FabricLoader.getInstance().getGameDir()); }
        catch (Exception e) { LoggerFactory.getLogger("sborka").warn("Не включены ресурспаки сборки", e); }
    }
}
