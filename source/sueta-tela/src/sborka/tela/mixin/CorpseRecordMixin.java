package sborka.tela.mixin;

import dev.garon.laidtorest.storage.CorpseRecord;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import sborka.tela.Tela;

@Mixin(CorpseRecord.class)
public abstract class CorpseRecordMixin {
    @Inject(method = "outstandingStacks", at = @At("RETURN"), cancellable = true)
    private void tela$countItemsOnly(CallbackInfoReturnable<Integer> cir) {
        cir.setReturnValue(cir.getReturnValueI() - Tela.experienceEntries((CorpseRecord) (Object) this));
    }
}
