package mrchair1.skinchanger.platform;

import net.minecraft.client.Minecraft;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

//? fabric {
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
//?} elif neoforge {
/*import net.neoforged.neoforge.client.network.ClientPacketDistributor;
*///?}

/**
 * Client-only platform abstraction for sending payloads to the connected server.
 * Must only be referenced from client-side code so dedicated servers never load client classes.
 */
public final class ClientPlatformHelper {
    private ClientPlatformHelper() {
    }

    public static void sendToServer(CustomPacketPayload payload) {
        if (payload == null) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.getConnection() == null) {
            return;
        }
        //? fabric {
        if (ClientPlayNetworking.canSend(payload.type())) {
            ClientPlayNetworking.send(payload);
        }
        //?} elif neoforge {
        /*if (mc.getConnection().hasChannel(payload)) {
            ClientPacketDistributor.sendToServer(payload);
        }
        *///?}
    }
}
