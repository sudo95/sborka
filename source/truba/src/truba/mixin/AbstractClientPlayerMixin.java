package truba.mixin;

import net.minecraft.client.player.AbstractClientPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import truba.Truba;

@Mixin(AbstractClientPlayer.class)
abstract class AbstractClientPlayerMixin {
    @ModifyConstant(method = "getFieldOfViewModifier", constant = @Constant(floatValue = 0.1F))
    private float truba$zoom(float usual) {
        return Truba.zoom();
    }
}
