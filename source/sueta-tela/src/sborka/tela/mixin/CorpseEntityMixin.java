package sborka.tela.mixin;

import dev.garon.laidtorest.corpse.CorpseEntity;
import dev.garon.laidtorest.storage.CorpseRecord;
import dev.garon.laidtorest.storage.CorpseStore;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import sborka.tela.Tela;

/** Shift and right-click on someone else's body opens the window instead of emptying the body. */
@Mixin(CorpseEntity.class)
public abstract class CorpseEntityMixin {
    @Redirect(method = "interact", at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ServerPlayer;isSecondaryUseActive()Z"))
    private boolean tela$quickOnlyForOwner(ServerPlayer player) {
        CorpseRecord record = CorpseStore.get(player.level().getServer()).get(((CorpseEntity) (Object) this).corpseId());
        return player.isSecondaryUseActive() && record != null && Tela.isOwner(player, record);
    }
}
