package sborka.tela.mixin;

import dev.garon.laidtorest.client.CorpseScreen;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.network.chat.Component;
import sborka.tela.XpInBody;
import sborka.tela.client.TelaClient;
import sborka.tela.client.XpBar;

@Mixin(CorpseScreen.class)
public abstract class CorpseScreenMixin {
    @Shadow private Button take;
    @Unique private XpBar tela$bar;

    @Inject(method = "init", at = @At("TAIL"))
    private void tela$addBar(CallbackInfo ci) {
        CorpseScreen screen = (CorpseScreen) (Object) this;
        tela$bar = new XpBar(take.getX() + 28, take.getY() + 1, screen.getMenu().containerId);
        Screens.getWidgets(screen).add(tela$bar);
        tela$update(ci);
    }

    @Inject(method = "updateWidgets", at = @At("TAIL"))
    private void tela$update(CallbackInfo ci) {
        if (tela$bar == null) {
            return; // called from init before the bar exists
        }
        XpInBody xp = TelaClient.shown(((CorpseScreen) (Object) this).getMenu().containerId);
        tela$bar.show(xp);
        if (xp != null && !xp.own()) {
            take.active = false;
            take.setTooltip(Tooltip.create(Component.literal("Это не твоё тело. Забрать всё сразу может только хозяин, бери вещи по одной")));
        }
    }

    /** Keeps "Take all" available to the owner while the body holds nothing but experience. */
    @Inject(method = "hasItems", at = @At("RETURN"), cancellable = true)
    private void tela$experienceCounts(CallbackInfoReturnable<Boolean> cir) {
        XpInBody xp = TelaClient.shown(((CorpseScreen) (Object) this).getMenu().containerId);
        if (xp != null && xp.points() > 0) {
            cir.setReturnValue(true);
        }
    }
}
