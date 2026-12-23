package sborka.tela.mixin;

import dev.garon.laidtorest.inventory.CustodyEntry;
import dev.garon.laidtorest.storage.CorpseRecord;
import dev.garon.laidtorest.storage.DeathHistory;
import java.util.List;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import sborka.tela.Tela;

@Mixin(DeathHistory.class)
public abstract class DeathHistoryMixin {
    @Redirect(method = "update", at = @At(value = "INVOKE", target = "Ldev/garon/laidtorest/storage/CorpseRecord;entries()Ljava/util/List;"))
    private List<CustodyEntry> tela$hideExperience(CorpseRecord record) {
        return Tela.withoutExperience(record.entries());
    }
}
