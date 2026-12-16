package mrchair1.skinchanger.client;

import mrchair1.skinchanger.MrChair1SSkinChanger;
import mrchair1.skinchanger.network.CapeSyncPayload;
import mrchair1.skinchanger.network.SkinSyncPayload;
import net.minecraft.client.Minecraft;

//? fabric {
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
//?} elif neoforge {
/*import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;
import net.neoforged.neoforge.client.network.event.RegisterClientPayloadHandlersEvent;
import net.neoforged.neoforge.common.NeoForge;
*///?}
//? if neoforge && >=26.4 {
/*import net.neoforged.neoforge.client.event.RegisterHudLayersEvent;
*///?} elif neoforge {
/*import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
*///?}

import java.util.UUID;

//? neoforge {
/*@Mod(value = MrChair1SSkinChanger.MOD_ID, dist = Dist.CLIENT)
*///?}
public class MrChair1SSkinChangerClient
		//? fabric {
		implements ClientModInitializer
		//?}
{
	//? fabric {
	@Override
	public void onInitializeClient() {
		// Initialize Input Handler & Client Commands
		KeyInputHandler.register();
		SkinChangerCommands.register();

		// Register in-game HUD overlay for slide-in notifications
		//? if >=26.4 {
		/*HudElementRegistry.addLast(
				MrChair1SSkinChanger.id("notification_hud"),
				NotificationManager::renderHud
		);
		*///?} else {
		HudElementRegistry.addLast(
				MrChair1SSkinChanger.id("notification_hud"),
				(gfx, _) -> NotificationManager.renderHud(gfx)
		);
		//?}

		// Initialize Skin, Cape & Loadout Managers
		initClientManagers();

		ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> onClientJoin(client));

		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> onClientDisconnect(client));

		// Handle Receiving Skins from Server
		ClientPlayNetworking.registerGlobalReceiver(SkinSyncPayload.TYPE, (payload, context) ->
				handleClientSkinSync(context.client(), payload)
		);

		// Handle Receiving Capes from Server
		ClientPlayNetworking.registerGlobalReceiver(CapeSyncPayload.TYPE, (payload, context) ->
				handleClientCapeSync(context.client(), payload)
		);
	}
	//?} elif neoforge {
	/*public MrChair1SSkinChangerClient(IEventBus modEventBus, ModContainer container) {
		// Register NeoForge Mods-screen Config button matching Mod Menu integration
		container.registerExtensionPoint(
				IConfigScreenFactory.class,
				(modContainer, parent) -> new SkinSelectionScreen(parent)
		);

		// Mod event bus listeners
		modEventBus.addListener(KeyInputHandler::registerKeyMappings);
		modEventBus.addListener(this::registerGuiLayers);
		modEventBus.addListener(this::registerClientPayloadHandlers);
		modEventBus.addListener(this::onClientSetup);

		// Game event bus listeners
		KeyInputHandler.registerClientEvents();
		SkinChangerCommands.register();
		NeoForge.EVENT_BUS.addListener(ClientPlayerNetworkEvent.LoggingIn.class, _ -> onClientJoin(Minecraft.getInstance()));
		NeoForge.EVENT_BUS.addListener(ClientPlayerNetworkEvent.LoggingOut.class, _ -> onClientDisconnect(Minecraft.getInstance()));
	}

	private void onClientSetup(FMLClientSetupEvent event) {
		event.enqueueWork(MrChair1SSkinChangerClient::initClientManagers);
	}

	private void registerClientPayloadHandlers(RegisterClientPayloadHandlersEvent event) {
		event.register(SkinSyncPayload.TYPE, (payload, context) ->
				handleClientSkinSync(Minecraft.getInstance(), payload)
		);
		event.register(CapeSyncPayload.TYPE, (payload, context) ->
				handleClientCapeSync(Minecraft.getInstance(), payload)
		);
	}
	*///?}

	//? if neoforge && >=26.4 {
	/*private void registerGuiLayers(RegisterHudLayersEvent event) {
		event.registerAboveAll(
				MrChair1SSkinChanger.id("notification_hud"),
				NotificationManager::renderHud
		);
	}
	*///?} elif neoforge {
	/*private void registerGuiLayers(RegisterGuiLayersEvent event) {
		event.registerAboveAll(
				MrChair1SSkinChanger.id("notification_hud"),
				(gfx, _) -> NotificationManager.renderHud(gfx)
		);
	}
	*///?}

	private static void initClientManagers() {
		SkinManager.init();
		CapeManager.init();
		LoadoutManager.init();
	}

	private static void onClientJoin(Minecraft client) {
		if (client == null) {
			return;
		}
		client.execute(() -> {
			SkinManager.resyncSkin();
			CapeManager.resyncCape();
		});
	}

	private static void onClientDisconnect(Minecraft client) {
		if (client == null) {
			return;
		}
		client.execute(() -> {
			SkinManager.clearRemoteSkins();
			CapeManager.clearRemoteCapes();
			NotificationManager.clearAll();
			SkinChangerCommands.onDisconnect();
		});
	}

	private static void handleClientSkinSync(Minecraft client, SkinSyncPayload payload) {
		if (client == null) {
			return;
		}
		UUID myUUID = client.getUser().getProfileId();
		if (payload.playerUuid().equals(myUUID)) return; // Don't let the server overwrite our own already-correct local state

		client.execute(() -> SkinManager.setRemoteSkin(payload.playerUuid(), payload.isSlim(), payload.skinData()));
	}

	private static void handleClientCapeSync(Minecraft client, CapeSyncPayload payload) {
		if (client == null) {
			return;
		}
		UUID myUUID = client.getUser().getProfileId();
		if (payload.playerUuid().equals(myUUID)) return;

		client.execute(() -> CapeManager.setRemoteCape(payload.playerUuid(), payload.hidden(), payload.capeData()));
	}
}
