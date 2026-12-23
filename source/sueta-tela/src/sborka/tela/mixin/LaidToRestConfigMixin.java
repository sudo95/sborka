package sborka.tela.mixin;

import dev.garon.laidtorest.config.LaidToRestConfig;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** A new settings file lets friends open bodies; an existing file keeps its own value. */
@Mixin(LaidToRestConfig.class)
public abstract class LaidToRestConfigMixin {
    @Inject(method = "defaults", at = @At("RETURN"), cancellable = true)
    private static void tela$openToFriends(CallbackInfoReturnable<LaidToRestConfig> cir) {
        LaidToRestConfig d = cir.getReturnValue();
        cir.setReturnValue(new LaidToRestConfig(LaidToRestConfig.Access.PUBLIC, d.operatorAccess(), d.emptyBodySeconds(), d.skeletonAfterMinutes(),
            d.burialMarkerAccess(), d.reach(), d.fallbackToLastSafePosition(), d.replaceOtherCorpseMods()));
    }
}
