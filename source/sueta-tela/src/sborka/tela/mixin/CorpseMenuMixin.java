package sborka.tela.mixin;

import dev.garon.laidtorest.menu.CorpseMenu;
import dev.garon.laidtorest.menu.CustodyContainer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import sborka.tela.Tela;

@Mixin(CorpseMenu.class)
public abstract class CorpseMenuMixin {
    @Shadow @Final private @Nullable CustodyContainer custody;

    @Inject(method = "clickMenuButton", at = @At("HEAD"), cancellable = true)
    private void tela$takeExperience(Player player, int button, CallbackInfoReturnable<Boolean> cir) {
        if (button == Tela.BUTTON_XP && custody != null && player instanceof ServerPlayer p && ((CorpseMenu) (Object) this).stillValid(player)) {
            Tela.takeExperience(p, custody.record());
            cir.setReturnValue(true);
        }
    }
}
