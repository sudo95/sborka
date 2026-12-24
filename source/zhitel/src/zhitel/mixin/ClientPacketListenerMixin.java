package zhitel.mixin;

import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundContainerSetContentPacket;
import net.minecraft.network.protocol.game.ClientboundContainerSetSlotPacket;
import net.minecraft.network.protocol.game.ClientboundMerchantOffersPacket;
import net.minecraft.network.protocol.game.ClientboundOpenScreenPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import zhitel.Peek;

/** Answers to the mod's own clicks stay out of sight. */
@Mixin(ClientPacketListener.class)
abstract class ClientPacketListenerMixin {
    private static final String ON_GAME_THREAD = "Lnet/minecraft/network/protocol/PacketUtils;ensureRunningOnSameThread(Lnet/minecraft/network/protocol/Packet;"
            + "Lnet/minecraft/network/PacketListener;Lnet/minecraft/network/PacketProcessor;)V";

    @Inject(method = "handleOpenScreen", at = @At(value = "INVOKE", target = ON_GAME_THREAD, shift = At.Shift.AFTER), cancellable = true)
    private void zhitel$open(ClientboundOpenScreenPacket packet, CallbackInfo ci) {
        if (Peek.opened(packet)) {
            ci.cancel();
        }
    }

    @Inject(method = "handleMerchantOffers", at = @At(value = "INVOKE", target = ON_GAME_THREAD, shift = At.Shift.AFTER), cancellable = true)
    private void zhitel$offers(ClientboundMerchantOffersPacket packet, CallbackInfo ci) {
        if (Peek.offers(packet)) {
            ci.cancel();
        }
    }

    @Inject(method = "handleContainerContent", at = @At(value = "INVOKE", target = ON_GAME_THREAD, shift = At.Shift.AFTER), cancellable = true)
    private void zhitel$contents(ClientboundContainerSetContentPacket packet, CallbackInfo ci) {
        if (Peek.contents(packet)) {
            ci.cancel();
        }
    }

    @Inject(method = "handleContainerSetSlot", at = @At(value = "INVOKE", target = ON_GAME_THREAD, shift = At.Shift.AFTER), cancellable = true)
    private void zhitel$slot(ClientboundContainerSetSlotPacket packet, CallbackInfo ci) {
        if (Peek.slot(packet)) {
            ci.cancel();
        }
    }
}
