package mrchair1.skinchanger.client;

import mrchair1.skinchanger.MrChair1SSkinChanger;
import mrchair1.skinchanger.network.CapeSyncPayload;
import mrchair1.skinchanger.network.SkinSyncPayload;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.Minecraft;

import java.util.UUID;

public class MrChair1SSkinChangerClient implements ClientModInitializer {
	@Override
	public void onInitializeClient() {
		// Initialize Input Handler & Client Commands
		KeyInputHandler.register();
		SkinChangerCommands.register();

		// Register in-game HUD overlay for slide-in notifications
		HudElementRegistry.addLast(
				MrChair1SSkinChanger.id("notification_hud"),
				(gfx, _) -> NotificationManager.renderHud(gfx)
		);

		// Initialize Skin, Cape & Loadout Managers
		SkinManager.init();
		CapeManager.init();
		LoadoutManager.init();

		ClientPlayConnectionEvents.JOIN.register((handler, sender, client) ->
				client.execute(() -> {
					SkinManager.resyncSkin();
					CapeManager.resyncCape();
				})
		);

		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) ->
				client.execute(() -> {
					SkinManager.clearRemoteSkins();
					CapeManager.clearRemoteCapes();
					NotificationManager.clearAll();
					SkinChangerCommands.onDisconnect();
				})
		);

		// Handle Receiving Skins from Server
		ClientPlayNetworking.registerGlobalReceiver(SkinSyncPayload.TYPE, (payload, context) -> {
			UUID myUUID = Minecraft.getInstance().getUser().getProfileId();
			if (payload.playerUuid().equals(myUUID)) return; // Don't let the server overwrite our own already-correct local state

			// Must run on main thread
			@SuppressWarnings("resource")
			Minecraft client = context.client();
			client.execute(() -> SkinManager.setRemoteSkin(payload.playerUuid(), payload.isSlim(), payload.skinData()));
		});

		// Handle Receiving Capes from Server
		ClientPlayNetworking.registerGlobalReceiver(CapeSyncPayload.TYPE, (payload, context) -> {
			UUID myUUID = Minecraft.getInstance().getUser().getProfileId();
			if (payload.playerUuid().equals(myUUID)) return;

			@SuppressWarnings("resource")
			Minecraft client = context.client();
			client.execute(() -> CapeManager.setRemoteCape(payload.playerUuid(), payload.hidden(), payload.capeData()));
		});
	}
}