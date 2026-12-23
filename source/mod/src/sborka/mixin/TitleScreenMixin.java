package sborka.mixin;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.TitleScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import sborka.TitleLayout;

/** The logo, the yellow line and the Realms icons are drawn at fixed places, so they are moved while being drawn. */
@Mixin(TitleScreen.class)
abstract class TitleScreenMixin {
    private static final String DRAW = "extractRenderState";
    private static final String LOGO = "Lnet/minecraft/client/gui/components/LogoRenderer;extractRenderState(Lnet/minecraft/client/gui/GuiGraphicsExtractor;IF)V";
    private static final String SPLASH = "Lnet/minecraft/client/gui/components/SplashRenderer;extractRenderState(Lnet/minecraft/client/gui/GuiGraphicsExtractor;ILnet/minecraft/client/gui/Font;F)V";
    private static final String REALMS = "Lcom/mojang/realmsclient/gui/screens/RealmsNotificationsScreen;extractRenderState(Lnet/minecraft/client/gui/GuiGraphicsExtractor;)V";

    @Inject(method = DRAW, at = {@At(value = "INVOKE", target = LOGO), @At(value = "INVOKE", target = SPLASH)})
    private void sborka$beforeLogo(GuiGraphicsExtractor g, CallbackInfo ci) { TitleLayout.pushLogo(g); }

    @Inject(method = DRAW, at = @At(value = "INVOKE", target = REALMS))
    private void sborka$beforeRealms(GuiGraphicsExtractor g, CallbackInfo ci) { TitleLayout.pushButtons(g); }

    @Inject(method = DRAW, at = {@At(value = "INVOKE", target = LOGO, shift = At.Shift.AFTER), @At(value = "INVOKE", target = SPLASH, shift = At.Shift.AFTER),
            @At(value = "INVOKE", target = REALMS, shift = At.Shift.AFTER)})
    private void sborka$after(GuiGraphicsExtractor g, CallbackInfo ci) { g.pose().popMatrix(); }
}
