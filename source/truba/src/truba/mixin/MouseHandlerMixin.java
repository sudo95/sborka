package truba.mixin;

import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import truba.Truba;

@Mixin(MouseHandler.class)
abstract class MouseHandlerMixin {
    private static final String TURN = "Lnet/minecraft/client/player/LocalPlayer;turn(DD)V";
    @Shadow @Final private Minecraft minecraft;

    @Inject(method = "onScroll", at = @At("HEAD"), cancellable = true)
    private void truba$wheel(long window, double x, double y, CallbackInfo ci) {
        if (window == minecraft.getWindow().handle() && Truba.wheel(y)) {
            ci.cancel();
        }
    }

    @ModifyArg(method = "turnPlayer", at = @At(value = "INVOKE", target = TURN), index = 0)
    private double truba$x(double x) {
        return x * Truba.turn();
    }

    @ModifyArg(method = "turnPlayer", at = @At(value = "INVOKE", target = TURN), index = 1)
    private double truba$y(double y) {
        return y * Truba.turn();
    }
}
