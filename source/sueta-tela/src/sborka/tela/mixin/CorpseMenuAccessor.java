package sborka.tela.mixin;

import dev.garon.laidtorest.menu.CorpseMenu;
import dev.garon.laidtorest.menu.CustodyContainer;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(CorpseMenu.class)
public interface CorpseMenuAccessor {
    @Accessor("custody")
    @Nullable CustodyContainer tela$custody();
}
