package sborka.mixin;

import net.minecraft.client.gui.components.SplashRenderer;
import net.minecraft.client.resources.SplashManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import sborka.Splashes;

@Mixin(SplashManager.class)
abstract class SplashManagerMixin {
    @Inject(method = "getSplash", at = @At("HEAD"), cancellable = true)
    private void sborka$splash(CallbackInfoReturnable<SplashRenderer> cir) {
        SplashRenderer ours = Splashes.pick();
        if (ours != null) cir.setReturnValue(ours);
    }
}
