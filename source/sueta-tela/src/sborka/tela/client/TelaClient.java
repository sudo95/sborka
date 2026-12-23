package sborka.tela.client;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import org.jspecify.annotations.Nullable;
import sborka.tela.XpInBody;

public final class TelaClient implements ClientModInitializer {
    private static @Nullable XpInBody last;

    @Override
    public void onInitializeClient() {
        ClientPlayNetworking.registerGlobalReceiver(XpInBody.TYPE, (payload, context) -> last = payload);
    }

    /** What the server said about this window, or null if nothing yet. */
    public static @Nullable XpInBody shown(int containerId) {
        XpInBody xp = last;
        return xp != null && xp.containerId() == containerId ? xp : null;
    }
}
