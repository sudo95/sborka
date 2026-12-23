package sborka.tela;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** Tells the client what the open body window should show besides the items. */
public record XpInBody(int containerId, int points, boolean own) implements CustomPacketPayload {
    public static final Type<XpInBody> TYPE = new Type<>(Identifier.fromNamespaceAndPath("sueta_tela", "xp"));
    public static final StreamCodec<RegistryFriendlyByteBuf, XpInBody> CODEC = StreamCodec.composite(
        ByteBufCodecs.VAR_INT, XpInBody::containerId, ByteBufCodecs.VAR_INT, XpInBody::points, ByteBufCodecs.BOOL, XpInBody::own, XpInBody::new);

    @Override
    public Type<XpInBody> type() {
        return TYPE;
    }
}
