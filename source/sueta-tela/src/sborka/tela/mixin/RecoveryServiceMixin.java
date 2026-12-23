package sborka.tela.mixin;

import dev.garon.laidtorest.inventory.RecoveryResult;
import dev.garon.laidtorest.inventory.RecoveryService;
import dev.garon.laidtorest.storage.CorpseRecord;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import sborka.tela.Tela;

/** Taking everything at once is only for the owner. */
@Mixin(RecoveryService.class)
public abstract class RecoveryServiceMixin {
    @Inject(method = "recover", at = @At("HEAD"), cancellable = true)
    private static void tela$ownerOnly(ServerPlayer player, CorpseRecord record, CallbackInfoReturnable<RecoveryResult> cir) {
        Tela.beforeRecovery();
        if (!Tela.isOwner(player, record)) {
            cir.setReturnValue(RecoveryResult.REFUSED);
        }
    }

    @Inject(method = "recover", at = @At("RETURN"), cancellable = true)
    private static void tela$countItemsOnly(ServerPlayer player, CorpseRecord record, CallbackInfoReturnable<RecoveryResult> cir) {
        cir.setReturnValue(Tela.afterRecovery(cir.getReturnValue()));
    }
}
