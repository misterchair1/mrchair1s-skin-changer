package mrchair1.skinchanger.platform;

import mrchair1.skinchanger.MrChair1SSkinChanger;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;

//? fabric {
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.metadata.ModMetadata;
import net.fabricmc.loader.api.metadata.Person;
//?} elif neoforge {
/*import net.neoforged.fml.ModList;
import net.neoforged.neoforge.network.PacketDistributor;
*///?}

/**
 * Common platform abstraction for mod metadata lookups and server-to-client packet sending.
 * Safe to load on both physical clients and dedicated servers.
 */
public final class PlatformHelper {
    private static final String DEFAULT_MOD_NAME = "MrChair1's Skin Changer";
    private static final String DEFAULT_AUTHOR = "MrChair1";

    private PlatformHelper() {
    }

    public static String getLoaderName() {
        //? fabric {
        return "Fabric";
        //?} elif neoforge {
        /*return "NeoForge";
        *///?}
    }

    public static String getLoaderVersion() {
        //? fabric {
        return FabricLoader.getInstance()
                .getModContainer("fabricloader")
                .map(c -> c.getMetadata().getVersion().getFriendlyString())
                .orElse("unknown");
        //?} elif neoforge {
        /*return ModList.get()
                .getModContainerById("neoforge")
                .map(c -> c.getModInfo().getVersion().toString())
                .orElse("unknown");
        *///?}
    }

    public static String getModName() {
        //? fabric {
        return FabricLoader.getInstance()
                .getModContainer(MrChair1SSkinChanger.MOD_ID)
                .map(c -> c.getMetadata().getName())
                .filter(name -> name != null && !name.isBlank())
                .orElse(DEFAULT_MOD_NAME);
        //?} elif neoforge {
        /*return ModList.get()
                .getModContainerById(MrChair1SSkinChanger.MOD_ID)
                .map(c -> c.getModInfo().getDisplayName())
                .filter(name -> name != null && !name.isBlank())
                .orElse(DEFAULT_MOD_NAME);
        *///?}
    }

    public static String getModVersion(String fallback) {
        //? fabric {
        return FabricLoader.getInstance()
                .getModContainer(MrChair1SSkinChanger.MOD_ID)
                .map(c -> c.getMetadata().getVersion().getFriendlyString())
                .filter(v -> v != null && !v.isBlank())
                .orElse(fallback);
        //?} elif neoforge {
        /*return ModList.get()
                .getModContainerById(MrChair1SSkinChanger.MOD_ID)
                .map(c -> c.getModInfo().getVersion().toString())
                .filter(v -> v != null && !v.isBlank())
                .orElse(fallback);
        *///?}
    }

    public static String getModAuthors() {
        //? fabric {
        ModMetadata metadata = FabricLoader.getInstance()
                .getModContainer(MrChair1SSkinChanger.MOD_ID)
                .map(c -> c.getMetadata())
                .orElse(null);
        if (metadata == null || metadata.getAuthors().isEmpty()) {
            return DEFAULT_AUTHOR;
        }
        StringBuilder sb = new StringBuilder();
        for (Person person : metadata.getAuthors()) {
            if (person == null || person.getName() == null || person.getName().isBlank()) {
                continue;
            }
            if (!sb.isEmpty()) {
                sb.append(", ");
            }
            sb.append(person.getName());
        }
        return sb.isEmpty() ? DEFAULT_AUTHOR : sb.toString();
        //?} elif neoforge {
        /*return ModList.get()
                .getModContainerById(MrChair1SSkinChanger.MOD_ID)
                .flatMap(c -> c.getModInfo().getConfig().<String>getConfigElement("authors"))
                .filter(authors -> !authors.isBlank())
                .orElse(DEFAULT_AUTHOR);
        *///?}
    }

    public static void sendToPlayer(ServerPlayer player, CustomPacketPayload payload) {
        if (player == null || payload == null) {
            return;
        }
        //? fabric {
        if (ServerPlayNetworking.canSend(player, payload.type())) {
            ServerPlayNetworking.send(player, payload);
        }
        //?} elif neoforge {
        /*if (player.connection.hasChannel(payload)) {
            PacketDistributor.sendToPlayer(player, payload);
        }
        *///?}
    }
}
