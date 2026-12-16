package mrchair1.skinchanger.client;

import com.mojang.blaze3d.platform.NativeImage;
import mrchair1.skinchanger.MrChair1SSkinChanger;
import mrchair1.skinchanger.network.SkinSyncPayload;
import mrchair1.skinchanger.platform.ClientPlatformHelper;
import net.minecraft.client.Minecraft;
//? if >=26.4 {
/*import net.minecraft.client.renderer.texture.ExternalTextureProvider;
import net.minecraft.client.renderer.texture.TextureResources;
*///?} else {
import net.minecraft.client.renderer.texture.DynamicTexture;
//?}
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.Holder;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.player.PlayerModelType;

import java.io.*;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

import static mrchair1.skinchanger.MrChair1SSkinChanger.LOGGER;

public class SkinManager {
    private static File modRoot;
    private static File skinsFolder;
    private static File configFile;

    private static boolean initialized = false;

    // Store all already loaded skins
    private static final Map<PlayerSkinInfo, Identifier> LOADED_SKINS = new HashMap<>();
    //? if >=26.4 {
    /*private static final Map<Identifier, TextureResources> OWNED_TEXTURES = new ConcurrentHashMap<>();
    *///?}

    // Store the last search query here so it survives closing the screen
    public static String lastSearchQuery = "";

    public static float savedGrabRotationX = 0f;
    public static float savedGrabRotationY = 0f;

    // Default/fallback model override (used when no custom skin is applied); null = Auto
    public static PlayerModelType modelOverride = null;

    // Per-skin manual model overrides (skin filename -> WIDE/SLIM; absent = Auto)
    private static final Map<String, PlayerModelType> SKIN_MODEL_OVERRIDES = new HashMap<>();

    // PROPERTIES
    // 0 = XP Orb, 1 = Classic UI, 2 = Muted
    public static int clickSoundState = 0;
    public static boolean applyAndCloseEnabled = false;
    public static boolean followMouseMode = true;

    public enum SkinSortMode {
        ALPHABETICAL,
        CUSTOM
    }

    public static final SkinSortMode DEFAULT_SORT_MODE = SkinSortMode.ALPHABETICAL;

    public static SkinSortMode sortMode = DEFAULT_SORT_MODE;
    public static boolean sortReverse = false;
    public static boolean wideOnly = false;
    public static boolean slimOnly = false;
    public static boolean showSkinIndexNumbers = true;
    public static boolean doubleClickToApply = false;
    public static boolean confirmLoadoutOverwrite = true;
    public static boolean notificationsEnabled = true;
    public static boolean showModelTags = true;
    public static boolean realSkinVision = false;
    public static boolean realSkinVisionIncludeSelf = false;
    public static String activeSkinName = null;
    public static String activeSkinModelMode = "AUTO";
    public static String activeCapeName = null;
    public static boolean capeHidden = false;

    private static CustomOrderStore customOrderStore;

    // Cache for network players (UUID -> Texture Location)
    private static final Map<UUID, Identifier> REMOTE_SKINS = new ConcurrentHashMap<>();
    private static final Map<UUID, Boolean> REMOTE_MODELS = new ConcurrentHashMap<>(); // true = slim
    // Tracks UUIDs whose texture in REMOTE_SKINS is a dedicated remote_skin/ texture (safe to release on disconnect)
    private static final Set<UUID> OWNED_REMOTE_TEXTURES = ConcurrentHashMap.newKeySet();

    // Store the currently selected skin (null means default)
    public static Identifier currentSkinLocation = null;
    public static PlayerSkinInfo currentSkinInfo = null;
    private static boolean pendingRestore = false;

    public record UniqueTargetResult(Path path, boolean wasRenamed) {}

    static File getModRoot() {
        if (modRoot == null) {
            modRoot = new File(Minecraft.getInstance().gameDirectory, "MrChair1sSkinChangerMod");
        }

        return modRoot;
    }

    public static File getSkinsFolder() {
        if (skinsFolder == null) {
            skinsFolder = new File(getModRoot(), "skins");
        }
        return skinsFolder;
    }

    private static File getConfigFile() {
        if (configFile == null) {
            configFile = new File(getModRoot(), "config.properties");
        }
        return configFile;
    }

    static CustomOrderStore getCustomOrderStore() {
        if (customOrderStore == null) {
            customOrderStore = new CustomOrderStore(new File(getModRoot(), "custom_order.json"));
            customOrderStore.load();
        }
        return customOrderStore;
    }

    public static void invalidateCache(PlayerSkinInfo skinInfo) {
        if (skinInfo == null) {
            return;
        }
        Identifier removed = LOADED_SKINS.remove(skinInfo);
        if (removed == null) {
            return;
        }

        if (removed.equals(currentSkinLocation)) {
            currentSkinLocation = null;
        }
        UUID myUUID = getLocalPlayerUuid();
        if (myUUID != null && removed.equals(REMOTE_SKINS.get(myUUID))) {
            REMOTE_SKINS.remove(myUUID);
        }

        if (!LOADED_SKINS.containsValue(removed)) {
            releaseTexture(removed);
        }
    }

    public static void init() {
        if (initialized) return;
        initialized = true;

        // Ensure Root folder exists first
        checkExistenceAndCreate(getModRoot(),
                "Created Mod Root (MrChair1sSkinChangerMod/) folder",
                "Failed to create Mod Root (MrChair1sSkinChangerMod/) folder!");

        // Ensure skins folder exists
        checkExistenceAndCreate(getSkinsFolder(),
                "Created skins/ folder",
                "Failed to create the skins/ folder!");

        loadConfig();

        // Defer GPU texture upload of any persisted active skin until render/join thread is ready
        if (activeSkinName != null && !activeSkinName.isBlank()) {
            File savedFile = new File(getSkinsFolder(), activeSkinName);
            if (savedFile.isFile()) {
                PlayerModelType savedOverride = parseModelOverride(activeSkinModelMode);
                modelOverride = savedOverride;
                if (savedOverride != null) {
                    SKIN_MODEL_OVERRIDES.put(activeSkinName, savedOverride);
                }
                pendingRestore = true;
            } else {
                LOGGER.warn("Persisted active skin '{}' no longer exists; falling back to default skin.", activeSkinName);
                activeSkinName = null;
                activeSkinModelMode = "AUTO";
                modelOverride = null;
                saveConfig();
            }
        }
    }

    public static PlayerModelType getSkinModelOverride(String skinName) {
        if (skinName == null || skinName.isBlank()) {
            return null;
        }
        return SKIN_MODEL_OVERRIDES.get(skinName);
    }

    public static void setSkinModelOverride(String skinName, PlayerModelType override) {
        if (skinName == null || skinName.isBlank()) {
            return;
        }
        if (override == null) {
            SKIN_MODEL_OVERRIDES.remove(skinName);
        } else {
            SKIN_MODEL_OVERRIDES.put(skinName, override);
        }
    }

    public static void renameSkinModelOverride(String oldName, String newName) {
        if (oldName == null || newName == null || oldName.equals(newName)) {
            return;
        }
        PlayerModelType existing = SKIN_MODEL_OVERRIDES.remove(oldName);
        if (existing != null) {
            SKIN_MODEL_OVERRIDES.put(newName, existing);
        }
    }

    public static void removeSkinModelOverride(String skinName) {
        if (skinName != null) {
            SKIN_MODEL_OVERRIDES.remove(skinName);
        }
    }

    /**
     * Returns the active manual model override for the currently applied skin
     * (or the default player skin override when no custom skin is applied).
     */
    public static PlayerModelType getAppliedModelOverride() {
        if (currentSkinInfo != null && currentSkinInfo.name() != null) {
            return getSkinModelOverride(currentSkinInfo.name());
        }
        return modelOverride;
    }

    /**
     * Resolves a skin's effective model, respecting its detected model and its own stored manual override.
     */
    public static PlayerModelType resolveEffectiveModel(PlayerSkinInfo skinInfo) {
        if (skinInfo == null || skinInfo.error() != null) {
            return null;
        }
        PlayerModelType override = getSkinModelOverride(skinInfo.name());
        if (override != null) {
            return override;
        }
        return skinInfo.model() != null ? skinInfo.model() : PlayerModelType.WIDE;
    }

    public static PlayerSkinInfo inspectSkinFile(File f) {
        // Intercept and upgrade old skins automatically
        LegacySkinConverter.checkAndConvert(f);

        PlayerModelType detectedModel = PlayerModelType.WIDE;
        String errorMessage = null;

        // Quickly read the image to detect the model type
        try (InputStream in = new FileInputStream(f); NativeImage img = NativeImage.read(in)) {
            String dimError = SkinDownloader.validateSkinDimensions(img.getWidth(), img.getHeight());
            if (dimError != null) {
                errorMessage = dimError;
            } else if (isSkinSlim(img)) {
                detectedModel = PlayerModelType.SLIM;
            }
        } catch (Exception e) {
            errorMessage = "Invalid skin file!"; // Catches corrupted/fake PNGs
        }

        return new PlayerSkinInfo(f.getName(), detectedModel, errorMessage);
    }

    /**
     * Scans the skins folder and returns all readable, non-error skin entries
     * regardless of any active UI model filter (Wide-only / Slim-only).
     */
    public static List<PlayerSkinInfo> getValidSkins() {
        checkExistenceAndCreate(getSkinsFolder(),
                "Created skins/ folder",
                "Failed to create the skins/ folder!");

        File[] files = getSkinsFolder().listFiles((_, name) -> name.toLowerCase(Locale.ROOT).endsWith(".png"));
        if (files == null || files.length == 0) {
            return List.of();
        }

        List<PlayerSkinInfo> validSkins = new ArrayList<>(files.length);
        for (File f : files) {
            PlayerSkinInfo info = inspectSkinFile(f);
            if (info.error() == null) {
                validSkins.add(info);
            }
        }
        return validSkins;
    }

    public static List<PlayerSkinInfo> getAvailableSkins() {
        List<PlayerSkinInfo> allSkins = new ArrayList<>();

        // Safety check if folder was deleted manually
        checkExistenceAndCreate(getSkinsFolder(),
                "Created skins/ folder",
                "Failed to create the skins/ folder!");

        File[] files = getSkinsFolder().listFiles((_, name) -> name.toLowerCase(Locale.ROOT).endsWith(".png"));

        if (files != null) {
            for (File f : files) {
                allSkins.add(inspectSkinFile(f));
            }
        }

        // Reconcile persisted custom order against ALL skins on disk before applying filters
        List<String> allFileNames = new ArrayList<>(allSkins.size());
        for (PlayerSkinInfo skin : allSkins) {
            allFileNames.add(skin.name());
        }
        List<String> reconciledOrder = getCustomOrderStore().reconcile(CustomOrderStore.LIST_TYPE_SKINS, allFileNames);

        // Apply model filters
        List<PlayerSkinInfo> visibleSkins = new ArrayList<>(allSkins.size());
        for (PlayerSkinInfo skin : allSkins) {
            if (wideOnly || slimOnly) {
                PlayerModelType effectiveModel = resolveEffectiveModel(skin);
                if (effectiveModel == null) continue;
                if (wideOnly && effectiveModel != PlayerModelType.WIDE) continue;
                if (slimOnly && effectiveModel != PlayerModelType.SLIM) continue;
            }
            visibleSkins.add(skin);
        }

        // Apply active sort mode
        if (sortMode == SkinSortMode.CUSTOM) {
            Map<String, Integer> orderIndex = new HashMap<>(reconciledOrder.size());
            for (int i = 0; i < reconciledOrder.size(); i++) {
                orderIndex.put(reconciledOrder.get(i), i);
            }
            visibleSkins.sort((a, b) -> {
                int aIdx = orderIndex.getOrDefault(a.name(), Integer.MAX_VALUE);
                int bIdx = orderIndex.getOrDefault(b.name(), Integer.MAX_VALUE);
                if (aIdx != bIdx) {
                    return Integer.compare(aIdx, bIdx);
                }
                return String.CASE_INSENSITIVE_ORDER.compare(a.name(), b.name());
            });
        } else {
            visibleSkins.sort(Comparator.comparing(PlayerSkinInfo::name, String.CASE_INSENSITIVE_ORDER));
        }

        if (sortReverse) {
            Collections.reverse(visibleSkins);
        }

        return visibleSkins;
    }

    public static void setCustomOrder(List<String> orderedSkinNames) {
        getCustomOrderStore().setOrder(CustomOrderStore.LIST_TYPE_SKINS, orderedSkinNames);
    }

    public static void renameInCustomOrder(String oldName, String newName) {
        getCustomOrderStore().renameEntry(CustomOrderStore.LIST_TYPE_SKINS, oldName, newName);
    }

    public static void removeFromCustomOrder(String skinName) {
        getCustomOrderStore().removeEntry(CustomOrderStore.LIST_TYPE_SKINS, skinName);
    }

    public static List<String> getCustomOrder() {
        return getCustomOrderStore().getOrder(CustomOrderStore.LIST_TYPE_SKINS);
    }

    public static Identifier loadSkinFromFile(PlayerSkinInfo skinInfo) {
        // If the skin has an error, don't even try to load it into memory
        if (skinInfo.error() != null) return null;

        if (LOADED_SKINS.containsKey(skinInfo)) return LOADED_SKINS.get(skinInfo);

        try (InputStream in = new FileInputStream(new File(getSkinsFolder(), skinInfo.name()))) {
            Identifier location = loadAndRegisterTexture(in, "custom_skin/", skinInfo.name());
            LOADED_SKINS.put(skinInfo, location);
            return location;
        } catch (Exception e) {
            LOGGER.error("Failed to load skin!", e);
            return null;
        }
    }

    public static void setSkin(PlayerSkinInfo skinInfo) {
        setSkin(skinInfo, null);
    }

    public static void setSkin(PlayerSkinInfo skinInfo, PlayerModelType modelOverride) {
        Identifier location = null;
        byte[] skinBytes = new byte[0];
        boolean isSlim = false;
        boolean shouldSendNetworkPayload = true;

        if (skinInfo != null && skinInfo.name() != null) {
            location = loadSkinFromFile(skinInfo);
            PlayerModelType effectiveModel = modelOverride != null ? modelOverride : skinInfo.model();
            isSlim = effectiveModel == PlayerModelType.SLIM;

            if (location != null) {
                skinBytes = readSkinBytesForNetwork(skinInfo.name());
                shouldSendNetworkPayload = skinBytes != null;
            }
        }

        UUID myUUID = getLocalPlayerUuid();
        pendingRestore = false;

        if (location != null) {
            if (myUUID != null) {
                releaseOwnedRemoteTexture(myUUID);
                REMOTE_SKINS.put(myUUID, location);
                REMOTE_MODELS.put(myUUID, isSlim);
            }
            currentSkinLocation = location;
            currentSkinInfo = skinInfo; // keeps the ORIGINAL detected model — never overwritten by an override
            activeSkinName = skinInfo.name();
            activeSkinModelMode = serializeModelOverride(modelOverride);
            saveConfig();
        } else {
            if (myUUID != null) {
                releaseOwnedRemoteTexture(myUUID);
                REMOTE_SKINS.remove(myUUID);
                REMOTE_MODELS.remove(myUUID);
            }
            currentSkinLocation = null;
            currentSkinInfo = null;
            if (skinInfo == null || skinInfo.name() == null) {
                SkinManager.modelOverride = null;
            }
            if (activeSkinName != null || !"AUTO".equals(activeSkinModelMode)) {
                activeSkinName = null;
                activeSkinModelMode = "AUTO";
                saveConfig();
            }
        }

        if (shouldSendNetworkPayload && myUUID != null) {
            sendSkinPayloadIfConnected(new SkinSyncPayload(myUUID, isSlim, skinBytes));
        }
    }

    public static void ensurePersistedSkinLoaded() {
        if (!pendingRestore) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || !mc.isSameThread() || mc.getTextureManager() == null) {
            return;
        }
        pendingRestore = false;

        String savedName = activeSkinName;
        if (savedName == null || savedName.isBlank()) {
            return;
        }

        File savedFile = new File(getSkinsFolder(), savedName);
        if (!savedFile.isFile()) {
            LOGGER.warn("Persisted active skin '{}' no longer exists; falling back to default skin.", savedName);
            clearPersistedActiveSkinState();
            return;
        }

        PlayerSkinInfo info = inspectSkinFile(savedFile);
        if (info.error() != null) {
            LOGGER.warn("Persisted active skin '{}' is invalid ({}); falling back to default skin.", savedName, info.error());
            clearPersistedActiveSkinState();
            return;
        }

        Identifier loc = loadSkinFromFile(info);
        if (loc == null) {
            LOGGER.warn("Failed to load persisted active skin '{}'; falling back to default skin.", savedName);
            clearPersistedActiveSkinState();
            return;
        }

        PlayerModelType savedOverride = parseModelOverride(activeSkinModelMode);
        modelOverride = savedOverride;
        setSkinModelOverride(info.name(), savedOverride);
        PlayerModelType effectiveModel = savedOverride != null ? savedOverride : info.model();
        boolean isSlim = effectiveModel == PlayerModelType.SLIM;

        currentSkinInfo = info;
        currentSkinLocation = loc;

        UUID myUUID = getLocalPlayerUuid();
        if (myUUID != null) {
            releaseOwnedRemoteTexture(myUUID);
            REMOTE_SKINS.put(myUUID, loc);
            REMOTE_MODELS.put(myUUID, isSlim);
        }
    }

    private static void clearPersistedActiveSkinState() {
        if (activeSkinName != null) {
            removeSkinModelOverride(activeSkinName);
        }
        activeSkinName = null;
        activeSkinModelMode = "AUTO";
        modelOverride = null;
        currentSkinInfo = null;
        currentSkinLocation = null;
        UUID myUUID = getLocalPlayerUuid();
        if (myUUID != null) {
            releaseOwnedRemoteTexture(myUUID);
            REMOTE_SKINS.remove(myUUID);
            REMOTE_MODELS.remove(myUUID);
        }
        saveConfig();
    }

    public static void resyncSkin() {
        ensurePersistedSkinLoaded();
        if (currentSkinInfo == null || currentSkinInfo.name() == null) {
            return;
        }

        File skinFile = new File(getSkinsFolder(), currentSkinInfo.name());
        if (!skinFile.isFile()) {
            LOGGER.warn("Active skin '{}' no longer exists on disk; falling back to default skin.", currentSkinInfo.name());
            clearPersistedActiveSkinState();
            return;
        }
        PlayerSkinInfo checked = inspectSkinFile(skinFile);
        if (checked.error() != null) {
            LOGGER.warn("Active skin '{}' is no longer valid ({}); falling back to default skin.", currentSkinInfo.name(), checked.error());
            clearPersistedActiveSkinState();
            return;
        }

        byte[] skinBytes = readSkinBytesForNetwork(currentSkinInfo.name());

        PlayerModelType appliedOverride = getAppliedModelOverride();
        PlayerModelType effectiveModel = appliedOverride != null ? appliedOverride : currentSkinInfo.model();
        boolean isSlim = effectiveModel == PlayerModelType.SLIM;
        UUID myUUID = getLocalPlayerUuid();

        if (myUUID != null) {
            if (currentSkinLocation != null) {
                REMOTE_SKINS.put(myUUID, currentSkinLocation);
                REMOTE_MODELS.put(myUUID, isSlim);
                OWNED_REMOTE_TEXTURES.remove(myUUID);
            }
            if (skinBytes != null) {
                sendSkinPayloadIfConnected(new SkinSyncPayload(myUUID, isSlim, skinBytes));
            }
        }
    }

    private static void sendSkinPayloadIfConnected(SkinSyncPayload payload) {
        ClientPlatformHelper.sendToServer(payload);
    }

    private static byte[] readSkinBytesForNetwork(String fileName) {
        try {
            byte[] bytes = Files.readAllBytes(new File(getSkinsFolder(), fileName).toPath());
            if (!SkinSyncPayload.isValidPngPayload(bytes)) {
                LOGGER.warn("Skin '{}' exceeds network size limit ({} bytes max) or is not a valid PNG; skipping multiplayer sync.",
                        fileName, SkinSyncPayload.MAX_SKIN_PAYLOAD_BYTES);
                return null;
            }
            return bytes;
        } catch (IOException e) {
            LOGGER.error("Failed to read skin bytes for '{}'", fileName, e);
            return null;
        }
    }

    public static UniqueTargetResult resolveUniqueTarget(String fileName) {
        Path skinsDir = getSkinsFolder().toPath();
        Path target = skinsDir.resolve(fileName);

        if (!Files.exists(target)) {
            return new UniqueTargetResult(target, false);
        }

        String baseName = fileName.substring(0, fileName.length() - 4); // strip ".png"
        int suffix = 1;
        Path candidate;
        do {
            candidate = skinsDir.resolve(baseName + "_" + suffix + ".png");
            suffix++;
        } while (Files.exists(candidate));

        return new UniqueTargetResult(candidate, true);
    }

    public static boolean isSkinSlim(NativeImage image) {
        int scale = image.getWidth() / 64;
        if (scale <= 0 || image.getHeight() < 32 * scale) {
            return false;
        }

        int checkX = 54 * scale;
        int startY = 20 * scale;
        int endY = 32 * scale;

        for (int y = startY; y < endY; y++) {
            int pixelColor = image.getPixel(checkX, y);
            int alpha = (pixelColor >> 24) & 0xFF;

            if (alpha > 0) {
                return false; // Found color, must be Steve (Wide)
            }
        }
        return true; // Transparent column, must be Alex (Slim)
    }

    public static void loadConfig() {
        CustomOrderStore store = getCustomOrderStore();
        boolean hadOrderFile = store.fileExists();

        if (!getConfigFile().exists()) {
            return;
        }

        try (InputStream in = new FileInputStream(getConfigFile())) {
            Properties props = new Properties();
            props.load(in);
            clickSoundState = Integer.parseInt(props.getProperty("clickSoundState", "0"));
            followMouseMode = Boolean.parseBoolean(props.getProperty("followMouseMode", "true"));
            applyAndCloseEnabled = Boolean.parseBoolean(props.getProperty("applyAndCloseEnabled", "false"));
            sortMode = parseSortMode(props.getProperty("sortMode", DEFAULT_SORT_MODE.name()));
            sortReverse = Boolean.parseBoolean(props.getProperty("sortReverse", "false"));
            wideOnly = Boolean.parseBoolean(props.getProperty("wideOnly", "false"));
            slimOnly = Boolean.parseBoolean(props.getProperty("slimOnly", "false"));
            if (wideOnly && slimOnly) {
                slimOnly = false;
            }
            showSkinIndexNumbers = Boolean.parseBoolean(props.getProperty("showSkinIndexNumbers", "true"));
            doubleClickToApply = Boolean.parseBoolean(props.getProperty("doubleClickToApply", "false"));
            confirmLoadoutOverwrite = Boolean.parseBoolean(props.getProperty("confirmLoadoutOverwrite", "true"));
            notificationsEnabled = Boolean.parseBoolean(props.getProperty("notificationsEnabled", "true"));
            showModelTags = Boolean.parseBoolean(props.getProperty("showModelTags", "true"));
            realSkinVision = Boolean.parseBoolean(props.getProperty("realSkinVision", "false"));
            realSkinVisionIncludeSelf = Boolean.parseBoolean(props.getProperty("realSkinVisionIncludeSelf", "false"));
            String savedSkin = props.getProperty("activeSkin", "").trim();
            activeSkinName = savedSkin.isEmpty() ? null : savedSkin;
            activeSkinModelMode = serializeModelOverride(parseModelOverride(props.getProperty("activeSkinModel", "AUTO")));
            String savedCape = props.getProperty("activeCape", "").trim();
            activeCapeName = savedCape.isEmpty() ? null : savedCape;
            capeHidden = Boolean.parseBoolean(props.getProperty("capeHidden", "false"));

            // One-time migration from legacy comma-separated customOrder property into custom_order.json
            if (!hadOrderFile) {
                String legacyCsv = props.getProperty("customOrder", "");
                if (!legacyCsv.isBlank()) {
                    List<String> migrated = new ArrayList<>();
                    for (String name : legacyCsv.split(",")) {
                        if (!name.isBlank()) {
                            migrated.add(name.trim());
                        }
                    }
                    if (!migrated.isEmpty()) {
                        store.setOrder(CustomOrderStore.LIST_TYPE_SKINS, migrated);
                    }
                }
            }
        } catch (Exception e) {
            LOGGER.error("Failed to load Skin Changer config!", e);
        }
    }

    private static SkinSortMode parseSortMode(String raw) {
        if (raw == null || raw.isBlank()) {
            return DEFAULT_SORT_MODE;
        }
        try {
            return SkinSortMode.valueOf(raw.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            return DEFAULT_SORT_MODE;
        }
    }

    public static void saveConfig() {
        try (OutputStream out = new FileOutputStream(getConfigFile())) {
            Properties props = new Properties();
            props.setProperty("clickSoundState", String.valueOf(clickSoundState));
            props.setProperty("followMouseMode", String.valueOf(followMouseMode));
            props.setProperty("applyAndCloseEnabled", String.valueOf(applyAndCloseEnabled));
            props.setProperty("sortMode", sortMode.name());
            props.setProperty("sortReverse", String.valueOf(sortReverse));
            props.setProperty("wideOnly", String.valueOf(wideOnly));
            props.setProperty("slimOnly", String.valueOf(slimOnly));
            props.setProperty("showSkinIndexNumbers", String.valueOf(showSkinIndexNumbers));
            props.setProperty("doubleClickToApply", String.valueOf(doubleClickToApply));
            props.setProperty("confirmLoadoutOverwrite", String.valueOf(confirmLoadoutOverwrite));
            props.setProperty("notificationsEnabled", String.valueOf(notificationsEnabled));
            props.setProperty("showModelTags", String.valueOf(showModelTags));
            props.setProperty("realSkinVision", String.valueOf(realSkinVision));
            props.setProperty("realSkinVisionIncludeSelf", String.valueOf(realSkinVisionIncludeSelf));
            props.setProperty("activeSkin", activeSkinName != null ? activeSkinName : "");
            props.setProperty("activeSkinModel", activeSkinModelMode != null ? activeSkinModelMode : "AUTO");
            props.setProperty("activeCape", activeCapeName != null ? activeCapeName : "");
            props.setProperty("capeHidden", String.valueOf(capeHidden));

            props.store(out, "MrChair1's Skin Changer Settings");
        } catch (Exception e) {
            LOGGER.error("Failed to save Skin Changer config!", e);
        }
    }

    public static void checkExistenceAndCreate(File file, String successMsg, String failMsg) {
        if (!file.exists()) {
            if (file.mkdirs())
                LOGGER.info(successMsg);
            else
                LOGGER.error(failMsg);
        }
    }

    private static Identifier loadAndRegisterTexture(InputStream in, String pathPrefix, String rawName) throws IOException {
        NativeImage image = NativeImage.read(in);
        try {
            String safeName = rawName.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9._-]", "_");
            Identifier location = registerTexture(image, MrChair1SSkinChanger.id(pathPrefix + safeName));
            image = null; // DynamicTexture now owns the NativeImage
            return location;
        } finally {
            if (image != null) {
                image.close();
            }
        }
    }

    public static void playUiSound(Holder<SoundEvent> sound, float pitch) {
        //? if >=26.4 {
        /*Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(sound, pitch, 0.25F));
        *///?} else {
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(sound, pitch));
        //?}
    }

    public static void playClickSound() {
        switch (clickSoundState) {
            case 0 -> {
                //? if >=26.4 {
                /*playUiSound(Holder.direct(SoundEvents.EXPERIENCE_ORB_PICKUP), 1.0F);
                *///?} else {
                Minecraft.getInstance().getSoundManager().play(
                        SimpleSoundInstance.forUI(SoundEvents.EXPERIENCE_ORB_PICKUP, 1.0F));
                //?}
            }
            case 1 -> playUiSound(SoundEvents.UI_BUTTON_CLICK, 1.0F);
            // case 2: muted, no sound
        }
    }

    // --- NETWORK HANDLING ---

    public static void setRemoteSkin(UUID uuid, boolean isSlim, byte[] data) {
        if (uuid == null) {
            return;
        }
        if (data == null || data.length == 0) {
            // Reset skin
            releaseOwnedRemoteTexture(uuid);
            REMOTE_SKINS.remove(uuid);
            REMOTE_MODELS.remove(uuid);
            return;
        }

        if (!SkinSyncPayload.isValidPngPayload(data)) {
            LOGGER.warn("Ignoring invalid remote skin payload for {} ({} bytes)", uuid, data.length);
            return;
        }

        NativeImage image = null;
        try (InputStream in = new ByteArrayInputStream(data)) {
            image = NativeImage.read(in);
            String dimError = SkinDownloader.validateSkinDimensions(image.getWidth(), image.getHeight());
            if (dimError != null) {
                LOGGER.warn("Ignoring remote skin with invalid dimensions for {} ({}x{}): {}",
                        uuid, image.getWidth(), image.getHeight(), dimError);
                image.close();
                return;
            }
            String safeName = uuid.toString().toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9._-]", "_");
            Identifier location = registerTexture(image, MrChair1SSkinChanger.id("remote_skin/" + safeName));
            image = null; // DynamicTexture now owns the NativeImage
            REMOTE_SKINS.put(uuid, location);
            REMOTE_MODELS.put(uuid, isSlim);
            OWNED_REMOTE_TEXTURES.add(uuid);
        } catch (Exception e) {
            if (image != null) {
                image.close();
            }
            LOGGER.error("Failed to load remote skin for {}", uuid, e);
        }
    }

    /**
     * Releases all cached remote player skin textures when leaving a world/server,
     * preserving the local player's own active custom skin and model override for future joins.
     */
    public static void clearRemoteSkins() {
        UUID myUUID = getLocalPlayerUuid();
        List<UUID> toRemove = new ArrayList<>();
        for (UUID uuid : REMOTE_SKINS.keySet()) {
            if (!uuid.equals(myUUID)) {
                toRemove.add(uuid);
            }
        }
        for (UUID uuid : toRemove) {
            releaseOwnedRemoteTexture(uuid);
            REMOTE_SKINS.remove(uuid);
            REMOTE_MODELS.remove(uuid);
        }
    }

    private static void releaseOwnedRemoteTexture(UUID uuid) {
        if (uuid == null || !OWNED_REMOTE_TEXTURES.remove(uuid)) {
            return;
        }
        Identifier loc = REMOTE_SKINS.get(uuid);
        releaseTexture(loc);
    }

    private static void releaseTexture(Identifier location) {
        if (location == null) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc == null) {
            return;
        }
        Runnable releaseTask = () -> {
            if (mc.getTextureManager() != null) {
                mc.getTextureManager().release(location);
            }
            //? if >=26.4 {
            /*TextureResources old = OWNED_TEXTURES.remove(location);
            if (old != null) {
                old.close();
            }
            *///?}
        };
        if (mc.isSameThread()) {
            releaseTask.run();
        } else {
            mc.execute(releaseTask);
        }
    }

    private static UUID getLocalPlayerUuid() {
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.getUser() == null) {
            return null;
        }
        return mc.getUser().getProfileId();
    }

    private static String serializeModelOverride(PlayerModelType override) {
        if (override == PlayerModelType.WIDE) {
            return "WIDE";
        }
        if (override == PlayerModelType.SLIM) {
            return "SLIM";
        }
        return "AUTO";
    }

    private static PlayerModelType parseModelOverride(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String normalized = raw.trim().toUpperCase(Locale.ROOT);
        if ("WIDE".equals(normalized)) {
            return PlayerModelType.WIDE;
        }
        if ("SLIM".equals(normalized)) {
            return PlayerModelType.SLIM;
        }
        return null;
    }

    // Helper to register NativeImage
    private static Identifier registerTexture(NativeImage image, Identifier path) {
        //? if >=26.4 {
        /*try (image) {
            TextureResources resources = TextureResources.from2dImage(() -> "custom_skin", image);
            Minecraft.getInstance().getTextureManager().registerProvider(path, new ExternalTextureProvider(resources));
            TextureResources old = OWNED_TEXTURES.put(path, resources);
            if (old != null) {
                old.close();
            }
        }
        *///?} else {
        DynamicTexture texture = new DynamicTexture(() -> "custom_skin", image);
        Minecraft.getInstance().getTextureManager().register(path, texture);
        //?}
        return path;
    }

    public static boolean toggleRealSkinVision() {
        realSkinVision = !realSkinVision;
        saveConfig();
        return realSkinVision;
    }

    public static boolean isLocalPlayerUuid(UUID playerUuid) {
        if (playerUuid == null) {
            return false;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc == null) {
            return false;
        }
        if (mc.player != null && playerUuid.equals(mc.player.getUUID())) {
            return true;
        }
        return mc.getUser() != null && playerUuid.equals(mc.getUser().getProfileId());
    }

    /**
     * Pure render-time check for Real Skin Vision. Never mutates caches or sends packets;
     * menu previews bypass {@code PlayerInfo.getSkin()} and remain unaffected.
     */
    public static boolean shouldBypassOverridesForPlayer(UUID playerUuid) {
        if (!realSkinVision || playerUuid == null) {
            return false;
        }
        if (realSkinVisionIncludeSelf) {
            return true;
        }
        return !isLocalPlayerUuid(playerUuid);
    }

    // --- GETTERS FOR MIXIN ---
    public static Identifier getSkinLocation(UUID uuid) {
        if (uuid == null) {
            return null;
        }
        if (isLocalPlayerUuid(uuid)) {
            ensurePersistedSkinLoaded();
        }
        return REMOTE_SKINS.get(uuid);
    }

    public static boolean isSlim(UUID uuid) {
        if (uuid == null) {
            return false;
        }
        if (isLocalPlayerUuid(uuid)) {
            ensurePersistedSkinLoaded();
        }
        return REMOTE_MODELS.getOrDefault(uuid, false);
    }
}
