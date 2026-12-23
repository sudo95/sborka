package sborka.tela.mixin;

import dev.garon.laidtorest.inventory.CustodyEntry;
import dev.garon.laidtorest.menu.CustodyContainer;
import dev.garon.laidtorest.storage.CorpseRecord;
import java.util.List;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import sborka.tela.Tela;

@Mixin(CustodyContainer.class)
public abstract class CustodyContainerMixin {
    @Redirect(method = "relayout", at = @At(value = "INVOKE", target = "Ldev/garon/laidtorest/storage/CorpseRecord;entries()Ljava/util/List;"))
    private List<CustodyEntry> tela$hideExperience(CorpseRecord record) {
        return Tela.withoutExperience(record.entries());
    }
}
