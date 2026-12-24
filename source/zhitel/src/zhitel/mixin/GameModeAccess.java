package zhitel.mixin;

import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** Tells the server which hotbar slot is in hand before the mod clicks. */
@Mixin(MultiPlayerGameMode.class)
public interface GameModeAccess {
    @Invoker("ensureHasSentCarriedItem")
    void zhitel$sendCarriedItem();
}
