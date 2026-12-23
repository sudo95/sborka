package sborka.tela.mixin;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import sborka.tela.Tela;

@Mixin(LivingEntity.class)
public abstract class LivingEntityMixin {
    @Inject(method = "dropExperience", at = @At("HEAD"), cancellable = true)
    private void tela$keepExperience(ServerLevel level, @Nullable Entity killer, CallbackInfo ci) {
        if ((Object) this instanceof ServerPlayer player && Tela.dropBottle(level, player)) {
            ci.cancel();
        }
    }
}
