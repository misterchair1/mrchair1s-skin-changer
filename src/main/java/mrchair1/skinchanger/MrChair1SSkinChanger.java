package mrchair1.skinchanger;

import mrchair1.skinchanger.network.CapeSyncPayload;
import mrchair1.skinchanger.network.SkinSyncPayload;
import net.fabricmc.api.ModInitializer;

import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.resources.Identifier;

import net.minecraft.server.MinecraftServer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class MrChair1SSkinChanger implements ModInitializer {
	public static final String MOD_ID = "mrchair1s-skin-changer";

	// This logger is used to write text to the console and the log file.
	// It is considered best practice to use your mod id as the logger's name.
	// That way, it's clear which mod wrote info, warnings, and errors.
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

	// Server caches: Store the last known skin and cape for every connected player
	private static final Map<UUID, SkinSyncPayload> SERVER_SKIN_CACHE = new ConcurrentHashMap<>();
	private static final Map<UUID, CapeSyncPayload> SERVER_CAPE_CACHE = new ConcurrentHashMap<>();

	@Override
	public void onInitialize() {
		// This code runs as soon as Minecraft is in a mod-load-ready state.
		// However, some things (like resources) may still be uninitialized.
		// Proceed with mild caution.

		LOGGER.info("Mod initialized!");

		// 1. Register Payload Types (Bidirectional)
		PayloadTypeRegistry.clientboundPlay().register(SkinSyncPayload.TYPE, SkinSyncPayload.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(SkinSyncPayload.TYPE, SkinSyncPayload.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(CapeSyncPayload.TYPE, CapeSyncPayload.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(CapeSyncPayload.TYPE, CapeSyncPayload.CODEC);

		// 2. Handle Receiving Skins from Server
		ServerPlayNetworking.registerGlobalReceiver(SkinSyncPayload.TYPE, (payload, context) -> {
			UUID sender = context.player().getUUID();

			// Security: Ensure the UUID matches the sender
			SkinSyncPayload verifiedPayload = new SkinSyncPayload(sender, payload.isSlim(), payload.skinData());

			// Update Server Cache
			if (payload.skinData() == null || payload.skinData().length == 0) {
				SERVER_SKIN_CACHE.remove(sender);
			} else {
				SERVER_SKIN_CACHE.put(sender, verifiedPayload);
			}

			// Relay to all OTHER players
			@SuppressWarnings("resource")
			MinecraftServer server = context.server();
			for (var player : server.getPlayerList().getPlayers()) {
				if (!player.getUUID().equals(sender)) {
					ServerPlayNetworking.send(player, verifiedPayload);
				}
			}
		});

		// 3. Handle Receiving Capes on SERVER (fully independent of skin sync)
		ServerPlayNetworking.registerGlobalReceiver(CapeSyncPayload.TYPE, (payload, context) -> {
			UUID sender = context.player().getUUID();
			byte[] data = payload.capeData();

			CapeSyncPayload verifiedPayload;
			if (data == null || data.length == 0) {
				SERVER_CAPE_CACHE.remove(sender);
				verifiedPayload = new CapeSyncPayload(sender, new byte[0]);
			} else if (CapeSyncPayload.isValidPngPayload(data)) {
				verifiedPayload = new CapeSyncPayload(sender, data);
				SERVER_CAPE_CACHE.put(sender, verifiedPayload);
			} else {
				LOGGER.warn("Rejected invalid cape payload from {} ({} bytes)", sender, data.length);
				return;
			}

			@SuppressWarnings("resource")
			MinecraftServer server = context.server();
			for (var player : server.getPlayerList().getPlayers()) {
				if (!player.getUUID().equals(sender)) {
					ServerPlayNetworking.send(player, verifiedPayload);
				}
			}
		});

		// 4. Handle Player Join (Sync existing skins & capes to the new player)
		ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
			SERVER_SKIN_CACHE.values().forEach(payload ->
					ServerPlayNetworking.send(handler.getPlayer(), payload));
			SERVER_CAPE_CACHE.values().forEach(payload ->
					ServerPlayNetworking.send(handler.getPlayer(), payload));
		});

		// 5. Handle Player Disconnect (Clean up cached cape data and notify remaining clients to release texture)
		ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
			UUID leavingUuid = handler.getPlayer().getUUID();
			if (SERVER_CAPE_CACHE.remove(leavingUuid) != null) {
				CapeSyncPayload resetPayload = new CapeSyncPayload(leavingUuid, new byte[0]);
				for (var player : server.getPlayerList().getPlayers()) {
					if (!player.getUUID().equals(leavingUuid)) {
						ServerPlayNetworking.send(player, resetPayload);
					}
				}
			}
		});

		// 6. Clear server cape cache when server stops (important for integrated singleplayer worlds)
		net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents.SERVER_STOPPED.register(server ->
				SERVER_CAPE_CACHE.clear()
		);
	}

	public static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath(MOD_ID, path);
	}
}
