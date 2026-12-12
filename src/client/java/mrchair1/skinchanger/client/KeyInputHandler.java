package mrchair1.skinchanger.client;

import com.mojang.blaze3d.platform.InputConstants;
import mrchair1.skinchanger.MrChair1SSkinChanger;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.player.PlayerModelType;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ThreadLocalRandom;

public class KeyInputHandler {
    public static KeyMapping openSkinsMenuKey;
    public static KeyMapping openLoadoutsMenuKey;
    public static KeyMapping openFetchPopupKey;
    public static KeyMapping resetSkinKey;
    public static KeyMapping resetCapeKey;
    public static KeyMapping resetSkinAndCapeKey;
    public static KeyMapping toggleCapeKey;
    public static KeyMapping toggleRealSkinVisionKey;
    public static KeyMapping randomSkinKey;
    public static KeyMapping applyLoadout1Key;
    public static KeyMapping applyLoadout2Key;
    public static KeyMapping applyLoadout3Key;
    public static KeyMapping cycleLoadoutKey;

    private static KeyMapping registerUnbound(String translationKey, KeyMapping.Category category) {
        return KeyMappingHelper.registerKeyMapping(new KeyMapping(
                translationKey,
                InputConstants.Type.KEYSYM,
                InputConstants.UNKNOWN.getValue(),
                category
        ));
    }

    public static void register() {
        KeyMapping.Category category = KeyMapping.Category.register(
                MrChair1SSkinChanger.id("general")
        );

        // Register in logical order inside the mod's Controls category
        openSkinsMenuKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.mrchair1s-skin-changer.open_skins_menu",
                InputConstants.Type.KEYSYM,
                GLFW.GLFW_KEY_K,
                category
        ));
        openLoadoutsMenuKey = registerUnbound("key.mrchair1s-skin-changer.open_loadouts_menu", category);
        openFetchPopupKey = registerUnbound("key.mrchair1s-skin-changer.open_fetch_popup", category);
        resetSkinKey = registerUnbound("key.mrchair1s-skin-changer.reset_skin", category);
        resetCapeKey = registerUnbound("key.mrchair1s-skin-changer.reset_cape", category);
        resetSkinAndCapeKey = registerUnbound("key.mrchair1s-skin-changer.reset_skin_and_cape", category);
        toggleCapeKey = registerUnbound("key.mrchair1s-skin-changer.toggle_cape", category);
        toggleRealSkinVisionKey = registerUnbound("key.mrchair1s-skin-changer.toggle_real_skin_vision", category);
        randomSkinKey = registerUnbound("key.mrchair1s-skin-changer.random_skin", category);
        applyLoadout1Key = registerUnbound("key.mrchair1s-skin-changer.apply_loadout_1", category);
        applyLoadout2Key = registerUnbound("key.mrchair1s-skin-changer.apply_loadout_2", category);
        applyLoadout3Key = registerUnbound("key.mrchair1s-skin-changer.apply_loadout_3", category);
        cycleLoadoutKey = registerUnbound("key.mrchair1s-skin-changer.cycle_loadout", category);

        ClientTickEvents.END_CLIENT_TICK.register(KeyInputHandler::onClientTick);
    }

    private static boolean canTriggerInWorld(Minecraft client) {
        return client.player != null && client.level != null && client.gui.screen() == null;
    }

    private static void onClientTick(Minecraft client) {
        while (openSkinsMenuKey.consumeClick()) {
            if (canTriggerInWorld(client)) {
                client.gui.setScreen(new SkinSelectionScreen(null));
            }
        }
        while (openLoadoutsMenuKey.consumeClick()) {
            if (canTriggerInWorld(client)) {
                client.gui.setScreen(new LoadoutsScreen(null, LoadoutManager.captureActiveSnapshot()));
            }
        }
        while (openFetchPopupKey.consumeClick()) {
            if (canTriggerInWorld(client)) {
                client.gui.setScreen(new FetchAssetScreen(null, SkinSelectionList.ListMode.SKINS));
            }
        }
        while (resetSkinKey.consumeClick()) {
            if (canTriggerInWorld(client)) {
                handleResetSkin();
            }
        }
        while (resetCapeKey.consumeClick()) {
            if (canTriggerInWorld(client)) {
                handleResetCape();
            }
        }
        while (resetSkinAndCapeKey.consumeClick()) {
            if (canTriggerInWorld(client)) {
                handleResetSkinAndCape();
            }
        }
        while (toggleCapeKey.consumeClick()) {
            if (canTriggerInWorld(client)) {
                handleToggleCape();
            }
        }
        while (toggleRealSkinVisionKey.consumeClick()) {
            if (canTriggerInWorld(client)) {
                handleToggleRealSkinVision();
            }
        }
        while (randomSkinKey.consumeClick()) {
            if (canTriggerInWorld(client)) {
                handleRandomSkin();
            }
        }
        while (applyLoadout1Key.consumeClick()) {
            if (canTriggerInWorld(client)) {
                handleApplyLoadout(0);
            }
        }
        while (applyLoadout2Key.consumeClick()) {
            if (canTriggerInWorld(client)) {
                handleApplyLoadout(1);
            }
        }
        while (applyLoadout3Key.consumeClick()) {
            if (canTriggerInWorld(client)) {
                handleApplyLoadout(2);
            }
        }
        while (cycleLoadoutKey.consumeClick()) {
            if (canTriggerInWorld(client)) {
                handleCycleLoadout();
            }
        }
    }

    static void handleResetSkin() {
        SkinManager.ensurePersistedSkinLoaded();
        boolean hadCustomSkin = SkinManager.currentSkinInfo != null || SkinManager.modelOverride != null;
        if (!hadCustomSkin) {
            NotificationManager.showHud("Already using default skin", NotificationManager.COLOR_MUTED);
            return;
        }
        SkinManager.modelOverride = null;
        SkinManager.setSkin(new PlayerSkinInfo(null, null, null));
        SkinManager.playClickSound();
        NotificationManager.showHud("Skin reset", NotificationManager.COLOR_WARN);
    }

    static void handleResetCape() {
        String activeCape = CapeManager.getActiveCapeName();
        if (activeCape == null || activeCape.isBlank()) {
            NotificationManager.showHud("Already using default cape", NotificationManager.COLOR_MUTED);
            return;
        }
        CapeManager.resetCape();
        SkinManager.playClickSound();
        NotificationManager.showHud("Cape reset", NotificationManager.COLOR_WARN);
    }

    static void handleResetSkinAndCape() {
        SkinManager.ensurePersistedSkinLoaded();
        boolean hadSkin = SkinManager.currentSkinInfo != null || SkinManager.modelOverride != null;
        String activeCape = CapeManager.getActiveCapeName();
        boolean hadCape = activeCape != null && !activeCape.isBlank();

        if (!hadSkin && !hadCape) {
            NotificationManager.showHud("Already using default skin & cape", NotificationManager.COLOR_MUTED);
            return;
        }

        if (hadSkin) {
            SkinManager.modelOverride = null;
            SkinManager.setSkin(new PlayerSkinInfo(null, null, null));
        }
        if (hadCape) {
            CapeManager.resetCape();
        }
        SkinManager.playClickSound();
        NotificationManager.showHud("Reset skin & cape", NotificationManager.COLOR_WARN);
    }

    static void handleToggleCape() {
        CapeManager.ToggleCapeResult result = CapeManager.toggleCape();
        switch (result.status()) {
            case HIDDEN -> {
                SkinManager.playClickSound();
                NotificationManager.showHud("Cape hidden", NotificationManager.COLOR_WARN);
            }
            case RESTORED -> {
                SkinManager.playClickSound();
                NotificationManager.showHud("Cape restored: " + stripPngExtension(result.capeName()), NotificationManager.COLOR_SUCCESS);
            }
            case NO_PREVIOUS -> NotificationManager.showHud("No previous cape to restore", NotificationManager.COLOR_WARN);
            case MISSING_OR_INVALID -> NotificationManager.showHud("Previous cape is no longer available", NotificationManager.COLOR_ERROR);
        }
    }

    static void handleToggleRealSkinVision() {
        boolean enabled = SkinManager.toggleRealSkinVision();
        SkinManager.playClickSound();
        NotificationManager.showHud(
                enabled ? "Real Skin Vision: On" : "Real Skin Vision: Off",
                enabled ? NotificationManager.COLOR_INFO : NotificationManager.COLOR_MUTED
        );
    }

    static void handleSetRealSkinVision(boolean enabled) {
        if (SkinManager.realSkinVision == enabled) {
            NotificationManager.showHud(
                    enabled ? "Real Skin Vision is already On" : "Real Skin Vision is already Off",
                    NotificationManager.COLOR_MUTED
            );
            return;
        }
        SkinManager.realSkinVision = enabled;
        SkinManager.saveConfig();
        SkinManager.playClickSound();
        NotificationManager.showHud(
                enabled ? "Real Skin Vision: On" : "Real Skin Vision: Off",
                enabled ? NotificationManager.COLOR_INFO : NotificationManager.COLOR_MUTED
        );
    }

    static void handleRandomSkin() {
        SkinManager.ensurePersistedSkinLoaded();
        List<PlayerSkinInfo> validSkins = SkinManager.getValidSkins();
        if (validSkins.isEmpty()) {
            NotificationManager.showHud("No valid skins found", NotificationManager.COLOR_ERROR);
            return;
        }

        PlayerSkinInfo chosen;
        if (validSkins.size() == 1) {
            chosen = validSkins.getFirst();
        } else {
            String activeName = SkinManager.currentSkinInfo != null ? SkinManager.currentSkinInfo.name() : null;
            List<PlayerSkinInfo> candidates = new ArrayList<>(validSkins.size());
            for (PlayerSkinInfo skin : validSkins) {
                if (activeName == null || !activeName.equals(skin.name())) {
                    candidates.add(skin);
                }
            }
            List<PlayerSkinInfo> pool = candidates.isEmpty() ? validSkins : candidates;
            chosen = pool.get(ThreadLocalRandom.current().nextInt(pool.size()));
        }

        PlayerModelType override = SkinManager.getSkinModelOverride(chosen.name());
        SkinManager.modelOverride = override;
        SkinManager.setSkin(chosen, override);
        SkinManager.playClickSound();
        NotificationManager.showHud("Random skin: " + stripPngExtension(chosen.name()), NotificationManager.COLOR_SUCCESS);
    }

    static void handleApplyLoadout(int slotIndex) {
        LoadoutManager.LoadoutSlot slot = LoadoutManager.getSlot(slotIndex);
        if (!slot.populated()) {
            NotificationManager.showHud(slot.name() + " is empty", NotificationManager.COLOR_WARN);
            return;
        }

        LoadoutManager.LoadoutApplyResult result = LoadoutManager.applyLoadout(slotIndex);
        if (!result.applied()) {
            NotificationManager.showHud("Cannot apply " + result.loadoutName() + ": missing files", NotificationManager.COLOR_ERROR);
            return;
        }

        SkinManager.playClickSound();
        notifyLoadoutAppliedInWorld(result);
    }

    static void handleCycleLoadout() {
        int nextSlot = LoadoutManager.findNextPopulatedSlotIndex();
        if (nextSlot < 0) {
            NotificationManager.showHud("No loadouts saved", NotificationManager.COLOR_WARN);
            return;
        }
        LoadoutManager.noteCycleAttempt(nextSlot);
        handleApplyLoadout(nextSlot);
    }

    static void notifyLoadoutAppliedInWorld(LoadoutManager.LoadoutApplyResult result) {
        if (result == null || !result.applied()) {
            return;
        }
        if (!result.hasMissingFiles()) {
            NotificationManager.showHud("Applied " + result.loadoutName(), NotificationManager.COLOR_SUCCESS);
            return;
        }

        String missingDetail;
        if (result.skinMissing() && result.capeMissing()) {
            missingDetail = "missing skin & cape";
        } else if (result.skinMissing()) {
            missingDetail = "missing skin: " + stripPngExtension(result.missingSkinName());
        } else {
            missingDetail = "missing cape: " + stripPngExtension(result.missingCapeName());
        }
        NotificationManager.showHud("Applied " + result.loadoutName() + " (" + missingDetail + ")", NotificationManager.COLOR_WARN);
    }

    static String stripPngExtension(String fileName) {
        if (fileName == null) {
            return "";
        }
        return fileName.toLowerCase(Locale.ROOT).endsWith(".png")
                ? fileName.substring(0, fileName.length() - 4)
                : fileName;
    }
}
