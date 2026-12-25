package sborka.mixin;

import com.peptic.atlas.core.MapPainter;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import sborka.karta.Night;

@Mixin(value = MapPainter.class, remap = false)
abstract class MapPainterMixin {
    @Inject(method = "paint", at = @At("RETURN"))
    private static void sborka$dim(CallbackInfoReturnable<int[]> info) { Night.dim(info.getReturnValue()); }
}
