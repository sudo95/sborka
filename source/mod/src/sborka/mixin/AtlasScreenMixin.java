package sborka.mixin;

import com.peptic.atlas.gui.AtlasScreen;
import com.peptic.atlas.gui.Ui;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.Redirect;
import sborka.karta.Night;

/** The book, its paper and the compass are dimmed like the map itself; the brown writing on the paper gets darker to stay readable. */
@Mixin(value = AtlasScreen.class, remap = false)
abstract class AtlasScreenMixin {
    @Redirect(method = "extractRenderState", at = @At(value = "INVOKE", target = "Lcom/peptic/atlas/gui/Ui;blit(Lnet/minecraft/client/gui/GuiGraphicsExtractor;Lnet/minecraft/resources/Identifier;IIII)V"))
    private void sborka$book(GuiGraphicsExtractor graphics, Identifier sprite, int x, int y, int width, int height) {
        if (!sprite.equals(Ui.GUTTER)) Ui.blit(graphics, sprite, x, y, width, height, Night.PAPER); // without the dark fold across the middle of the map
    }

    @ModifyConstant(method = {"drawFooter", "extractRenderState"}, constant = @Constant(intValue = -8756664))
    private int sborka$ink(int brown) { return Night.INK; }
}
