package sborka.mixin;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import sborka.Background;

/** Every menu outside a world draws the rotating panorama through this one method. */
@Mixin(Screen.class)
abstract class ScreenMixin {
    @Shadow public int width;
    @Shadow public int height;

    @Inject(method = "extractPanorama", at = @At("HEAD"), cancellable = true)
    private void sborka$background(GuiGraphicsExtractor graphics, CallbackInfo ci) {
        if (Background.draw(graphics, width, height)) ci.cancel();
    }
}
