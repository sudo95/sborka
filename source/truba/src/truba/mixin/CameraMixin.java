package truba.mixin;

import net.minecraft.client.Camera;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

/** The game allows no more than its own spyglass gives. */
@Mixin(Camera.class)
abstract class CameraMixin {
    @ModifyConstant(method = "tickFov", constant = @Constant(floatValue = 0.1F))
    private float truba$closer(float limit) {
        return 0.001F;
    }
}
