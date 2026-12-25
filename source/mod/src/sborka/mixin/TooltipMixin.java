package sborka.mixin;

import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import sborka.Durability;

@Mixin(GuiGraphicsExtractor.class)
abstract class TooltipMixin {
    private static final String WITH_WIDTH = "setTooltipForNextFrameInternal(Lnet/minecraft/client/gui/Font;Ljava/util/List;IILnet/minecraft/client/gui/screens/inventory/tooltip/ClientTooltipPositioner;Lnet/minecraft/resources/Identifier;ZI)V";

    /** Draws the marked lines small. */
    @ModifyVariable(method = WITH_WIDTH, at = @At("HEAD"), argsOnly = true)
    private List<ClientTooltipComponent> sborka$small(List<ClientTooltipComponent> lines) {
        if (lines.stream().noneMatch(TooltipMixin::sborka$marked)) return lines;
        return lines.stream().map(l -> sborka$marked(l) ? new Durability.Small(((TextTooltipAccessor) l).sborka$text()) : l).toList();
    }

    private static boolean sborka$marked(ClientTooltipComponent line) { return line instanceof TextTooltipAccessor a && Durability.small(a.sborka$text()); }
}
