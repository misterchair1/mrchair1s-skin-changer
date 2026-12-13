package mrchair1.skinchanger.network;

import mrchair1.skinchanger.MrChair1SSkinChanger;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import org.jetbrains.annotations.NotNull;

import java.util.UUID;

public record SkinSyncPayload(UUID playerUuid, boolean isSlim, byte[] skinData) implements CustomPacketPayload {

    public static final int MAX_SKIN_PAYLOAD_BYTES = 512 * 1024; // 512 KiB cap

    public static final CustomPacketPayload.Type<SkinSyncPayload> TYPE =
            new CustomPacketPayload.Type<>(MrChair1SSkinChanger.id("skin_sync"));

    public static final StreamCodec<RegistryFriendlyByteBuf, SkinSyncPayload> CODEC = StreamCodec.composite(
            UUIDUtil.STREAM_CODEC, SkinSyncPayload::playerUuid,
            ByteBufCodecs.BOOL, SkinSyncPayload::isSlim,
            ByteBufCodecs.byteArray(MAX_SKIN_PAYLOAD_BYTES), SkinSyncPayload::skinData,
            SkinSyncPayload::new
    );

    private static final byte[] PNG_SIGNATURE = new byte[]{
            (byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A
    };

    public static boolean isValidPngPayload(byte[] data) {
        if (data == null || data.length < PNG_SIGNATURE.length || data.length > MAX_SKIN_PAYLOAD_BYTES) {
            return false;
        }
        for (int i = 0; i < PNG_SIGNATURE.length; i++) {
            if (data[i] != PNG_SIGNATURE[i]) {
                return false;
            }
        }
        return true;
    }

    @Override
    public @NotNull Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
