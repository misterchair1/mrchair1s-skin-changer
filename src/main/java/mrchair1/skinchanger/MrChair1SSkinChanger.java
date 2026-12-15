package mrchair1.skinchanger;

import mrchair1.skinchanger.network.CapeSyncPayload;
import mrchair1.skinchanger.network.SkinSyncPayload;
import mrchair1.skinchanger.platform.PlatformHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

//? fabric {
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
//?} elif neoforge {
/*import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;
*///?}

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

//? neoforge {
/*@Mod(MrChair1SSkinChanger.MOD_ID)
*///?}
public class MrChair1SSkinChanger
		//? fabric {
		implements ModInitializer
		//?}
{
	/**
	 * Shared resource and network channel namespace used on all loaders so assets and
	 * Fabric-NeoForge multiplayer skin/cape payloads remain identical.
	 */
	public static final String RESOURCE_NAMESPACE = "mrchair1s-skin-changer";

	//? fabric {
	public static final String MOD_ID = "mrchair1s-skin-changer";
	//?} elif neoforge {
	/*public static final String MOD_ID = "mrchair1s_skin_changer";
	*///?}

	public static final Logger LOGGER = LoggerFactory.getLogger(RESOURCE_NAMESPACE);

	// Server caches: Store the last known skin and cape for every connected player
	private static final Map<UUID, SkinSyncPayload> SERVER_SKIN_CACHE = new ConcurrentHashMap<>();
	private static final Map<UUID, CapeSyncPayload> SERVER_CAPE_CACHE = new ConcurrentHashMap<>();

	//? fabric {
	@Override
	public void onInitialize() {
		LOGGER.info("Mod initialized!");

		// 1. Register Payload Types (Bidirectional)
		PayloadTypeRegistry.clientboundPlay().register(SkinSyncPayload.TYPE, SkinSyncPayload.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(SkinSyncPayload.TYPE, SkinSyncPayload.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(CapeSyncPayload.TYPE, CapeSyncPayload.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(CapeSyncPayload.TYPE, CapeSyncPayload.CODEC);

		// 2. Handle Receiving Skins on SERVER
		ServerPlayNetworking.registerGlobalReceiver(SkinSyncPayload.TYPE, (payload, context) ->
				handleServerSkinSync(context.player(), context.server(), payload)
		);

		// 3. Handle Receiving Capes on SERVER (fully independent of skin sync)
		ServerPlayNetworking.registerGlobalReceiver(CapeSyncPayload.TYPE, (payload, context) ->
				handleServerCapeSync(context.player(), context.server(), payload)
		);

		// 4. Handle Player Join (Sync existing skins & capes to the new player)
		ServerPlayConnectionEvents.JOIN.register((handler, sender, server) ->
				handlePlayerJoin(handler.getPlayer())
		);

		// 5. Handle Player Disconnect (Clean up cached skin & cape data and notify remaining clients to release textures)
		ServerPlayConnectionEvents.DISCONNECT.register((handler, server) ->
				handlePlayerDisconnect(handler.getPlayer(), server)
		);

		// 6. Clear server skin & cape caches when server stops (important for integrated singleplayer worlds)
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> handleServerStopped());
	}
	//?} elif neoforge {
	/*public MrChair1SSkinChanger(IEventBus modEventBus) {
		LOGGER.info("Mod initialized!");

		modEventBus.addListener(this::registerPayloads);
		NeoForge.EVENT_BUS.addListener(this::onPlayerLoggedIn);
		NeoForge.EVENT_BUS.addListener(this::onPlayerLoggedOut);
		NeoForge.EVENT_BUS.addListener(this::onServerStopped);
	}

	private void registerPayloads(RegisterPayloadHandlersEvent event) {
		// Mark optional so clients/servers remain vanilla- and Fabric-compatible via c:register / minecraft:register
		PayloadRegistrar registrar = event.registrar("1").optional();
		registrar.playBidirectional(
				SkinSyncPayload.TYPE,
				SkinSyncPayload.CODEC,
				(payload, context) -> {
					if (context.player() instanceof ServerPlayer serverPlayer) {
						MinecraftServer server = serverPlayer.level().getServer();
						if (server != null) {
							handleServerSkinSync(serverPlayer, server, payload);
						}
					}
				}
		);
		registrar.playBidirectional(
				CapeSyncPayload.TYPE,
				CapeSyncPayload.CODEC,
				(payload, context) -> {
					if (context.player() instanceof ServerPlayer serverPlayer) {
						MinecraftServer server = serverPlayer.level().getServer();
						if (server != null) {
							handleServerCapeSync(serverPlayer, server, payload);
						}
					}
				}
		);
	}

	private void onPlayerLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
		if (event.getEntity() instanceof ServerPlayer serverPlayer) {
			handlePlayerJoin(serverPlayer);
		}
	}

	private void onPlayerLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
		if (event.getEntity() instanceof ServerPlayer serverPlayer) {
			MinecraftServer server = serverPlayer.level().getServer();
			if (server != null) {
				handlePlayerDisconnect(serverPlayer, server);
			}
		}
	}

	private void onServerStopped(ServerStoppedEvent event) {
		handleServerStopped();
	}
	*///?}

	private static void handleServerSkinSync(ServerPlayer senderPlayer, MinecraftServer server, SkinSyncPayload payload) {
		UUID sender = senderPlayer.getUUID();
		byte[] data = payload.skinData();

		// Security: Ensure the UUID matches the sender and validate payload bytes
		SkinSyncPayload verifiedPayload;
		if (data == null || data.length == 0) {
			SERVER_SKIN_CACHE.remove(sender);
			verifiedPayload = new SkinSyncPayload(sender, false, new byte[0]);
		} else if (SkinSyncPayload.isValidPngPayload(data)) {
			verifiedPayload = new SkinSyncPayload(sender, payload.isSlim(), data);
			SERVER_SKIN_CACHE.put(sender, verifiedPayload);
		} else {
			LOGGER.warn("Rejected invalid skin payload from {} ({} bytes)", sender, data.length);
			return;
		}

		// Relay to all OTHER players
		for (var player : server.getPlayerList().getPlayers()) {
			if (!player.getUUID().equals(sender)) {
				PlatformHelper.sendToPlayer(player, verifiedPayload);
			}
		}
	}

	private static void handleServerCapeSync(ServerPlayer senderPlayer, MinecraftServer server, CapeSyncPayload payload) {
		UUID sender = senderPlayer.getUUID();
		byte[] data = payload.capeData();

		CapeSyncPayload verifiedPayload;
		if (payload.hidden()) {
			verifiedPayload = new CapeSyncPayload(sender, true, new byte[0]);
			SERVER_CAPE_CACHE.put(sender, verifiedPayload);
		} else if (data == null || data.length == 0) {
			SERVER_CAPE_CACHE.remove(sender);
			verifiedPayload = new CapeSyncPayload(sender, false, new byte[0]);
		} else if (CapeSyncPayload.isValidPngPayload(data)) {
			verifiedPayload = new CapeSyncPayload(sender, false, data);
			SERVER_CAPE_CACHE.put(sender, verifiedPayload);
		} else {
			LOGGER.warn("Rejected invalid cape payload from {} ({} bytes)", sender, data.length);
			return;
		}

		for (var player : server.getPlayerList().getPlayers()) {
			if (!player.getUUID().equals(sender)) {
				PlatformHelper.sendToPlayer(player, verifiedPayload);
			}
		}
	}

	private static void handlePlayerJoin(ServerPlayer joiningPlayer) {
		SERVER_SKIN_CACHE.values().forEach(payload -> PlatformHelper.sendToPlayer(joiningPlayer, payload));
		SERVER_CAPE_CACHE.values().forEach(payload -> PlatformHelper.sendToPlayer(joiningPlayer, payload));
	}

	private static void handlePlayerDisconnect(ServerPlayer leavingPlayer, MinecraftServer server) {
		UUID leavingUuid = leavingPlayer.getUUID();
		boolean hadSkin = SERVER_SKIN_CACHE.remove(leavingUuid) != null;
		boolean hadCape = SERVER_CAPE_CACHE.remove(leavingUuid) != null;

		if (!hadSkin && !hadCape) {
			return;
		}

		SkinSyncPayload resetSkinPayload = hadSkin ? new SkinSyncPayload(leavingUuid, false, new byte[0]) : null;
		CapeSyncPayload resetCapePayload = hadCape ? new CapeSyncPayload(leavingUuid, false, new byte[0]) : null;

		for (var player : server.getPlayerList().getPlayers()) {
			if (!player.getUUID().equals(leavingUuid)) {
				if (resetSkinPayload != null) {
					PlatformHelper.sendToPlayer(player, resetSkinPayload);
				}
				if (resetCapePayload != null) {
					PlatformHelper.sendToPlayer(player, resetCapePayload);
				}
			}
		}
	}

	private static void handleServerStopped() {
		SERVER_SKIN_CACHE.clear();
		SERVER_CAPE_CACHE.clear();
	}

	public static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath(RESOURCE_NAMESPACE, path);
	}
}
