package mrchair1.skinchanger.network;

import mrchair1.skinchanger.MrChair1SSkinChanger;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import org.jetbrains.annotations.NotNull;

import java.util.UUID;

public record SkinSyncPayload(UUID playerUuid, boolean isSlim, byte[] skinData) implements CustomPacketPayload {

    public static final CustomPacketPayload.Type<SkinSyncPayload> TYPE =
            new CustomPacketPayload.Type<>(MrChair1SSkinChanger.id("skin_sync"));

    public static final StreamCodec<RegistryFriendlyByteBuf, SkinSyncPayload> CODEC = StreamCodec.composite(
            UUIDUtil.STREAM_CODEC,      SkinSyncPayload::playerUuid, // Changed from ByteBufCodecs.UUID
            ByteBufCodecs.BOOL,         SkinSyncPayload::isSlim,
            ByteBufCodecs.BYTE_ARRAY,   SkinSyncPayload::skinData,
            SkinSyncPayload::new
    );

    @Override
    public @NotNull Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
