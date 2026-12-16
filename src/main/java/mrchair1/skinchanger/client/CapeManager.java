package mrchair1.skinchanger.client;

import com.mojang.blaze3d.platform.NativeImage;
import mrchair1.skinchanger.MrChair1SSkinChanger;
import mrchair1.skinchanger.network.CapeSyncPayload;
import mrchair1.skinchanger.platform.ClientPlatformHelper;
import net.minecraft.client.Minecraft;
//? if >=26.4 {
/*import net.minecraft.client.renderer.texture.ExternalTextureProvider;
import net.minecraft.client.renderer.texture.TextureResources;
*///?} else {
import net.minecraft.client.renderer.texture.DynamicTexture;
//?}
import net.minecraft.resources.Identifier;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import static mrchair1.skinchanger.MrChair1SSkinChanger.LOGGER;

/**
 * Manages local cape files, image validation/normalization, GPU texture caching/cleanup,
 * active cape persistence, custom ordering ("capes"), and multiplayer cape sync.
 */
public class CapeManager {
    public static final int MAX_CAPE_WIDTH = 512;
    public static final int MAX_CAPE_HEIGHT = 256;
    private static final int MAX_CROPPED_SCALE = 8; // 22*8 x 17*8 pads cleanly to 512x256

    private static File capesFolder;
    private static boolean initialized = false;

    // Local cape texture cache (filename -> registered Identifier)
    private static final Map<String, Identifier> LOADED_CAPES = new ConcurrentHashMap<>();
    //? if >=26.4 {
    /*private static final Map<Identifier, TextureResources> OWNED_TEXTURES = new ConcurrentHashMap<>();
    *///?}

    // Active cape texture lookup for rendering (UUID -> Identifier, includes local player & remote players)
    private static final Map<UUID, Identifier> REMOTE_CAPES = new ConcurrentHashMap<>();
    // Tracks UUIDs whose texture in REMOTE_CAPES is a dedicated remote_cape/ texture (safe to release on disconnect)
    private static final Set<UUID> OWNED_REMOTE_TEXTURES = ConcurrentHashMap.newKeySet();
    // Tracks remote players whose capes are explicitly hidden via CapeSyncPayload(hidden = true)
    private static final Set<UUID> REMOTE_HIDDEN_CAPES = ConcurrentHashMap.newKeySet();

    // Currently applied local cape (null means default / vanilla cape)
    private static Identifier currentCapeLocation = null;
    private static PlayerCapeInfo currentCapeInfo = null;
    private static boolean pendingRestore = false;

    public enum ToggleCapeStatus {
        HIDDEN,
        SHOWN
    }

    public record ToggleCapeResult(ToggleCapeStatus status, String capeName) {}

    public static boolean isCapeHidden() {
        return SkinManager.capeHidden;
    }

    public static boolean isCapeHidden(UUID uuid) {
        if (uuid == null) {
            return false;
        }
        if (SkinManager.isLocalPlayerUuid(uuid)) {
            return SkinManager.capeHidden;
        }
        return REMOTE_HIDDEN_CAPES.contains(uuid);
    }

    public static File getCapesFolder() {
        if (capesFolder == null) {
            capesFolder = new File(SkinManager.getModRoot(), "capes");
        }
        return capesFolder;
    }

    public static Path getCapesPath() {
        return getCapesFolder().toPath();
    }

    public static void init() {
        if (initialized) return;
        initialized = true;

        SkinManager.checkExistenceAndCreate(getCapesFolder(),
                "Created capes/ folder",
                "Failed to create the capes/ folder!");

        // Reconcile persisted "capes" order on startup without touching OpenGL / TextureManager
        File[] files = getCapesFolder().listFiles((_, name) -> name.toLowerCase(Locale.ROOT).endsWith(".png"));
        List<String> existingNames = new ArrayList<>();
        if (files != null) {
            for (File f : files) {
                existingNames.add(f.getName());
            }
        }
        SkinManager.getCustomOrderStore().reconcile(CustomOrderStore.LIST_TYPE_CAPES, existingNames);

        // Defer GPU texture upload of any persisted active cape until render/join thread is ready
        if (SkinManager.activeCapeName != null && !SkinManager.activeCapeName.isBlank()) {
            File savedFile = new File(getCapesFolder(), SkinManager.activeCapeName);
            if (savedFile.isFile()) {
                pendingRestore = true;
            } else {
                LOGGER.info("Persisted active cape '{}' no longer exists; clearing selection.", SkinManager.activeCapeName);
                SkinManager.activeCapeName = null;
                SkinManager.saveConfig();
            }
        }
    }

    /**
     * Lists all PNG files in the capes folder, reconciles the "capes" custom order,
     * and returns entries ordered by the active sort mode and reverse flag.
     */
    public static List<PlayerCapeInfo> listCapes() {
        SkinManager.checkExistenceAndCreate(getCapesFolder(),
                "Created capes/ folder",
                "Failed to create the capes/ folder!");

        List<PlayerCapeInfo> capes = new ArrayList<>();
        File[] files = getCapesFolder().listFiles((_, name) -> name.toLowerCase(Locale.ROOT).endsWith(".png"));

        if (files != null) {
            for (File f : files) {
                capes.add(inspectCapeFile(f));
            }
        }

        List<String> allFileNames = new ArrayList<>(capes.size());
        for (PlayerCapeInfo cape : capes) {
            allFileNames.add(cape.name());
        }
        List<String> reconciledOrder = SkinManager.getCustomOrderStore()
                .reconcile(CustomOrderStore.LIST_TYPE_CAPES, allFileNames);

        if (SkinManager.sortMode == SkinManager.SkinSortMode.CUSTOM) {
            Map<String, Integer> orderIndex = new HashMap<>(reconciledOrder.size());
            for (int i = 0; i < reconciledOrder.size(); i++) {
                orderIndex.put(reconciledOrder.get(i), i);
            }
            capes.sort((a, b) -> {
                int aIdx = orderIndex.getOrDefault(a.name(), Integer.MAX_VALUE);
                int bIdx = orderIndex.getOrDefault(b.name(), Integer.MAX_VALUE);
                if (aIdx != bIdx) {
                    return Integer.compare(aIdx, bIdx);
                }
                return String.CASE_INSENSITIVE_ORDER.compare(a.name(), b.name());
            });
        } else {
            capes.sort(Comparator.comparing(PlayerCapeInfo::name, String.CASE_INSENSITIVE_ORDER));
        }

        if (SkinManager.sortReverse) {
            Collections.reverse(capes);
        }

        return capes;
    }

    /**
     * Releases all cached local cape textures, rescans disk, and re-validates any active cape.
     */
    public static List<PlayerCapeInfo> reloadCapes() {
        String activeName = getActiveCapeName();
        releaseAllLocalTextures();

        List<PlayerCapeInfo> capes = listCapes();
        if (activeName != null) {
            PlayerCapeInfo match = findCapeByName(capes, activeName);
            if (match != null && match.isValid()) {
                Identifier tex = loadCapeTexture(match);
                if (tex != null) {
                    currentCapeInfo = match;
                    currentCapeLocation = tex;
                    pendingRestore = false;
                    UUID myUUID = getLocalPlayerUuid();
                    if (myUUID != null) {
                        REMOTE_CAPES.put(myUUID, tex);
                        OWNED_REMOTE_TEXTURES.remove(myUUID);
                    }
                } else {
                    if (SkinManager.capeHidden) {
                        clearAndHideCape();
                    } else {
                        resetCape();
                    }
                }
            } else {
                if (SkinManager.capeHidden) {
                    clearAndHideCape();
                } else {
                    resetCape();
                }
            }
        }
        return capes;
    }

    public static String getActiveCapeName() {
        if (currentCapeInfo != null && currentCapeInfo.name() != null) {
            return currentCapeInfo.name();
        }
        return SkinManager.activeCapeName;
    }

    public static PlayerCapeInfo getActiveCapeInfo() {
        ensurePersistedCapeLoaded();
        return currentCapeInfo;
    }

    public static Identifier getCurrentCapeLocation() {
        ensurePersistedCapeLoaded();
        return currentCapeLocation;
    }

    public static Identifier loadCapeTexture(String capeName) {
        if (capeName == null || capeName.isBlank()) {
            return null;
        }
        Identifier cached = LOADED_CAPES.get(capeName);
        if (cached != null) {
            return cached;
        }
        File file = new File(getCapesFolder(), capeName);
        if (!file.isFile()) {
            return null;
        }
        return loadCapeTexture(inspectCapeFile(file));
    }

    public static Identifier loadCapeTexture(PlayerCapeInfo capeInfo) {
        if (capeInfo == null || capeInfo.name() == null || !capeInfo.isValid()) {
            return null;
        }

        Identifier cached = LOADED_CAPES.get(capeInfo.name());
        if (cached != null) {
            return cached;
        }

        File file = new File(getCapesFolder(), capeInfo.name());
        if (!file.isFile()) {
            return null;
        }

        try (InputStream in = new FileInputStream(file)) {
            NativeImage normalized = readAndNormalizeCape(in);
            Identifier location = registerTexture(normalized, buildLocalCapeId(capeInfo.name()));
            LOADED_CAPES.put(capeInfo.name(), location);
            return location;
        } catch (Exception e) {
            LOGGER.error("Failed to load cape texture '{}'", capeInfo.name(), e);
            return null;
        }
    }

    public static boolean applyCape(String capeName) {
        if (capeName == null || capeName.isBlank()) {
            resetCape();
            return true;
        }
        File file = new File(getCapesFolder(), capeName);
        if (!file.isFile()) {
            LOGGER.warn("Cannot apply missing cape file '{}'", capeName);
            return false;
        }
        return applyCape(inspectCapeFile(file));
    }

    public static boolean applyCape(PlayerCapeInfo capeInfo) {
        if (capeInfo == null || capeInfo.name() == null) {
            resetCape();
            return true;
        }
        if (!capeInfo.isValid()) {
            LOGGER.warn("Refusing to apply invalid cape '{}': {}", capeInfo.name(), capeInfo.error());
            return false;
        }

        Identifier location = loadCapeTexture(capeInfo);
        if (location == null) {
            return false;
        }

        byte[] capeBytes = readCapeBytesForNetwork(capeInfo.name());
        UUID myUUID = getLocalPlayerUuid();

        pendingRestore = false;
        currentCapeLocation = location;
        currentCapeInfo = capeInfo;
        SkinManager.activeCapeName = capeInfo.name();
        SkinManager.capeHidden = false;
        SkinManager.saveConfig();

        if (myUUID != null) {
            releaseOwnedRemoteTexture(myUUID);
            REMOTE_CAPES.put(myUUID, location);
            if (capeBytes != null) {
                sendCapePayloadIfConnected(new CapeSyncPayload(myUUID, false, capeBytes));
            } else {
                sendCapePayloadIfConnected(new CapeSyncPayload(myUUID, false, new byte[0]));
            }
        }
        return true;
    }

    public static void resetCape() {
        pendingRestore = false;
        currentCapeLocation = null;
        currentCapeInfo = null;
        if (SkinManager.activeCapeName != null || SkinManager.capeHidden) {
            SkinManager.activeCapeName = null;
            SkinManager.capeHidden = false;
            SkinManager.saveConfig();
        }

        UUID myUUID = getLocalPlayerUuid();
        if (myUUID != null) {
            releaseOwnedRemoteTexture(myUUID);
            REMOTE_CAPES.remove(myUUID);
            sendCapePayloadIfConnected(new CapeSyncPayload(myUUID, false, new byte[0]));
        }
    }

    /**
     * Clears any active custom cape and sets {@code capeHidden = true} in a single config save
     * and single multiplayer packet (used when applying a "No Cape" Loadout or deleting an active
     * custom cape while hidden).
     */
    public static void clearAndHideCape() {
        pendingRestore = false;
        currentCapeLocation = null;
        currentCapeInfo = null;
        SkinManager.activeCapeName = null;
        SkinManager.capeHidden = true;
        SkinManager.saveConfig();

        UUID myUUID = getLocalPlayerUuid();
        if (myUUID != null) {
            releaseOwnedRemoteTexture(myUUID);
            REMOTE_CAPES.remove(myUUID);
            sendCapePayloadIfConnected(new CapeSyncPayload(myUUID, true, new byte[0]));
        }
    }

    /**
     * Sets mod-level cape visibility without erasing the equipped custom cape, allowing
     * seamless hiding/restoring of both custom capes and the player's Mojang default cape.
     */
    public static void setCapeHidden(boolean hidden) {
        SkinManager.capeHidden = hidden;
        UUID myUUID = getLocalPlayerUuid();

        if (hidden) {
            SkinManager.saveConfig();
            if (myUUID != null) {
                sendCapePayloadIfConnected(new CapeSyncPayload(myUUID, true, new byte[0]));
            }
            return;
        }

        ensurePersistedCapeLoaded();
        if (currentCapeInfo != null && currentCapeInfo.name() != null) {
            File file = new File(getCapesFolder(), currentCapeInfo.name());
            PlayerCapeInfo checked = file.isFile() ? inspectCapeFile(file) : null;
            if (checked == null || !checked.isValid()) {
                LOGGER.warn("Active cape '{}' is no longer available on unhide; falling back to default cape.",
                        currentCapeInfo.name());
                pendingRestore = false;
                currentCapeInfo = null;
                currentCapeLocation = null;
                SkinManager.activeCapeName = null;
                SkinManager.saveConfig();
                if (myUUID != null) {
                    releaseOwnedRemoteTexture(myUUID);
                    REMOTE_CAPES.remove(myUUID);
                    sendCapePayloadIfConnected(new CapeSyncPayload(myUUID, false, new byte[0]));
                }
                return;
            }

            Identifier loc = loadCapeTexture(checked);
            if (loc == null) {
                pendingRestore = false;
                currentCapeInfo = null;
                currentCapeLocation = null;
                SkinManager.activeCapeName = null;
                SkinManager.saveConfig();
                if (myUUID != null) {
                    releaseOwnedRemoteTexture(myUUID);
                    REMOTE_CAPES.remove(myUUID);
                    sendCapePayloadIfConnected(new CapeSyncPayload(myUUID, false, new byte[0]));
                }
                return;
            }

            currentCapeInfo = checked;
            currentCapeLocation = loc;
            SkinManager.saveConfig();

            if (myUUID != null) {
                releaseOwnedRemoteTexture(myUUID);
                REMOTE_CAPES.put(myUUID, loc);
                byte[] capeBytes = readCapeBytesForNetwork(checked.name());
                if (capeBytes != null) {
                    sendCapePayloadIfConnected(new CapeSyncPayload(myUUID, false, capeBytes));
                } else {
                    sendCapePayloadIfConnected(new CapeSyncPayload(myUUID, false, new byte[0]));
                }
            }
            return;
        }

        SkinManager.saveConfig();
        if (myUUID != null) {
            sendCapePayloadIfConnected(new CapeSyncPayload(myUUID, false, new byte[0]));
        }
    }

    /**
     * Toggles mod-level cape visibility, hiding or showing both custom capes and the player's
     * Mojang default cape cleanly.
     */
    public static ToggleCapeResult toggleCape() {
        boolean nextHidden = !SkinManager.capeHidden;
        setCapeHidden(nextHidden);
        if (nextHidden) {
            return new ToggleCapeResult(ToggleCapeStatus.HIDDEN, null);
        }
        return new ToggleCapeResult(ToggleCapeStatus.SHOWN, getActiveCapeName());
    }

    /**
     * Renames a cape file on disk, updates the saved "capes" custom order in-place,
     * refreshes texture cache, and preserves active cape selection if it was applied.
     */
    public static boolean renameCape(String oldFileName, String newFileName) {
        if (oldFileName == null || newFileName == null) {
            return false;
        }
        String trimmed = newFileName.trim();
        if (trimmed.isEmpty()) {
            return false;
        }
        String normalizedNewName = trimmed.toLowerCase(Locale.ROOT).endsWith(".png")
                ? trimmed
                : trimmed + ".png";

        if (oldFileName.equals(normalizedNewName)) {
            return true;
        }

        File oldFile = new File(getCapesFolder(), oldFileName);
        File newFile = new File(getCapesFolder(), normalizedNewName);
        if (!oldFile.isFile() || (newFile.exists() && !oldFileName.equalsIgnoreCase(normalizedNewName))) {
            return false;
        }

        if (!oldFile.renameTo(newFile)) {
            LOGGER.error("Failed to rename cape file '{}' to '{}'", oldFileName, normalizedNewName);
            return false;
        }

        boolean wasActive = oldFileName.equals(getActiveCapeName());
        releaseLocalCapeTexture(oldFileName);
        SkinManager.getCustomOrderStore().renameEntry(CustomOrderStore.LIST_TYPE_CAPES, oldFileName, normalizedNewName);
        LoadoutManager.onCapeRenamed(oldFileName, normalizedNewName);

        if (wasActive) {
            PlayerCapeInfo renamedInfo = inspectCapeFile(newFile);
            SkinManager.activeCapeName = normalizedNewName;
            SkinManager.saveConfig();
            if (renamedInfo.isValid()) {
                Identifier newLoc = loadCapeTexture(renamedInfo);
                currentCapeInfo = renamedInfo;
                currentCapeLocation = newLoc;
                UUID myUUID = getLocalPlayerUuid();
                if (myUUID != null && newLoc != null) {
                    REMOTE_CAPES.put(myUUID, newLoc);
                    OWNED_REMOTE_TEXTURES.remove(myUUID);
                }
            } else if (SkinManager.capeHidden) {
                clearAndHideCape();
            } else {
                resetCape();
            }
        }
        return true;
    }

    /**
     * Deletes (or moves to trash) a cape file, removes it from the saved "capes" custom order,
     * unloads its cached texture, and clears active cape state if it was applied.
     */
    public static boolean deleteCape(String fileName) {
        if (fileName == null || fileName.isBlank()) {
            return false;
        }

        File toDelete = new File(getCapesFolder(), fileName);
        boolean operationSuccessful = true;
        if (toDelete.exists()) {
            boolean movedToTrash = false;
            if (java.awt.Desktop.isDesktopSupported()
                    && java.awt.Desktop.getDesktop().isSupported(java.awt.Desktop.Action.MOVE_TO_TRASH)) {
                movedToTrash = java.awt.Desktop.getDesktop().moveToTrash(toDelete);
            }
            if (!movedToTrash && !toDelete.delete()) {
                LOGGER.error("Failed to delete cape file '{}'", fileName);
                operationSuccessful = false;
            }
        }

        if (!operationSuccessful) {
            return false;
        }

        boolean wasActive = fileName.equals(getActiveCapeName());
        SkinManager.getCustomOrderStore().removeEntry(CustomOrderStore.LIST_TYPE_CAPES, fileName);

        if (wasActive) {
            if (SkinManager.capeHidden) {
                clearAndHideCape();
            } else {
                resetCape();
            }
        }
        releaseLocalCapeTexture(fileName);
        return true;
    }

    public static void setCustomOrder(List<String> orderedCapeNames) {
        SkinManager.getCustomOrderStore().setOrder(CustomOrderStore.LIST_TYPE_CAPES, orderedCapeNames);
    }

    public static List<String> getCustomOrder() {
        return SkinManager.getCustomOrderStore().getOrder(CustomOrderStore.LIST_TYPE_CAPES);
    }

    public static SkinManager.UniqueTargetResult resolveUniqueTarget(String fileName) {
        Path capesDir = getCapesPath();
        Path target = capesDir.resolve(fileName);

        if (!Files.exists(target)) {
            return new SkinManager.UniqueTargetResult(target, false);
        }

        String baseName = fileName.toLowerCase(Locale.ROOT).endsWith(".png")
                ? fileName.substring(0, fileName.length() - 4)
                : fileName;
        int suffix = 1;
        Path candidate;
        do {
            candidate = capesDir.resolve(baseName + "_" + suffix + ".png");
            suffix++;
        } while (Files.exists(candidate));

        return new SkinManager.UniqueTargetResult(candidate, true);
    }

    // --- VALIDATION & NORMALIZATION ---

    public static PlayerCapeInfo inspectCapeFile(File file) {
        int width = 0;
        int height = 0;
        String errorMessage = null;

        try (InputStream in = new FileInputStream(file)) {
            try (NativeImage img = NativeImage.read(in)) {
                width = img.getWidth();
                height = img.getHeight();
                errorMessage = validateCapeDimensions(width, height);
            }
        } catch (Exception e) {
            errorMessage = "Invalid cape file!";
        }

        return new PlayerCapeInfo(file.getName(), width, height, errorMessage);
    }

    /**
     * Validates cape dimensions:
     * - Standard 64x32 and HD 2:1 multiples (width == height * 2, width % 64 == 0, up to 512x256)
     * - Legacy cropped 22x17 capes (and integer multiples up to 8x), which are padded to 64x32*scale on load
     */
    public static String validateCapeDimensions(int width, int height) {
        if (width <= 0 || height <= 0) {
            return "Invalid cape file!";
        }
        if (width > MAX_CAPE_WIDTH || height > MAX_CAPE_HEIGHT) {
            return "File too big! (Max 512x256)";
        }
        if (isStandardCapeSize(width, height) || isCroppedCapeSize(width, height)) {
            return null;
        }
        return "Invalid cape size! (Use 64x32, 2:1 HD, or 22x17)";
    }

    private static boolean isStandardCapeSize(int width, int height) {
        return width >= 64 && height >= 32 && width == height * 2 && (width % 64 == 0);
    }

    private static boolean isCroppedCapeSize(int width, int height) {
        if (width % 22 != 0 || height % 17 != 0) {
            return false;
        }
        int scale = width / 22;
        return scale >= 1 && scale <= MAX_CROPPED_SCALE && (height / 17) == scale;
    }

    private static NativeImage readAndNormalizeCape(InputStream in) throws IOException {
        NativeImage img = NativeImage.read(in);
        String validationError = validateCapeDimensions(img.getWidth(), img.getHeight());
        if (validationError != null) {
            img.close();
            throw new IllegalArgumentException(validationError);
        }

        if (isCroppedCapeSize(img.getWidth(), img.getHeight())) {
            int scale = img.getWidth() / 22;
            NativeImage padded = new NativeImage(64 * scale, 32 * scale, true);
            for (int y = 0; y < img.getHeight(); y++) {
                for (int x = 0; x < img.getWidth(); x++) {
                    padded.setPixel(x, y, img.getPixel(x, y));
                }
            }
            img.close();
            return padded;
        }

        return img;
    }

    // --- NETWORK HANDLING ---

    public static void resyncCape() {
        ensurePersistedCapeLoaded();
        UUID myUUID = getLocalPlayerUuid();

        if (SkinManager.capeHidden) {
            if (myUUID != null) {
                sendCapePayloadIfConnected(new CapeSyncPayload(myUUID, true, new byte[0]));
            }
            return;
        }

        if (currentCapeInfo == null || currentCapeInfo.name() == null || !currentCapeInfo.isValid()) {
            return;
        }

        File capeFile = new File(getCapesFolder(), currentCapeInfo.name());
        if (!capeFile.isFile()) {
            LOGGER.warn("Active cape '{}' no longer exists on disk; falling back to default cape.", currentCapeInfo.name());
            resetCape();
            return;
        }

        byte[] capeBytes = readCapeBytesForNetwork(currentCapeInfo.name());
        if (myUUID != null && capeBytes != null) {
            if (currentCapeLocation != null) {
                REMOTE_CAPES.put(myUUID, currentCapeLocation);
                OWNED_REMOTE_TEXTURES.remove(myUUID);
            }
            sendCapePayloadIfConnected(new CapeSyncPayload(myUUID, false, capeBytes));
        }
    }

    public static void setRemoteCape(UUID uuid, boolean hidden, byte[] data) {
        if (uuid == null) {
            return;
        }

        if (hidden) {
            releaseOwnedRemoteTexture(uuid);
            REMOTE_CAPES.remove(uuid);
            REMOTE_HIDDEN_CAPES.add(uuid);
            return;
        }

        REMOTE_HIDDEN_CAPES.remove(uuid);

        if (data == null || data.length == 0) {
            releaseOwnedRemoteTexture(uuid);
            REMOTE_CAPES.remove(uuid);
            return;
        }

        if (!CapeSyncPayload.isValidPngPayload(data)) {
            LOGGER.warn("Ignoring invalid remote cape payload for {} ({} bytes)", uuid, data.length);
            return;
        }

        try (InputStream in = new ByteArrayInputStream(data)) {
            NativeImage normalized = readAndNormalizeCape(in);
            Identifier location = registerTexture(normalized, buildRemoteCapeId(uuid));
            REMOTE_CAPES.put(uuid, location);
            OWNED_REMOTE_TEXTURES.add(uuid);
        } catch (Exception e) {
            LOGGER.error("Failed to load remote cape for {}", uuid, e);
        }
    }

    /**
     * Releases all cached remote player cape textures and hidden flags when leaving a world/server,
     * preserving the local player's own active custom cape and hidden preference for future joins.
     */
    public static void clearRemoteCapes() {
        UUID myUUID = getLocalPlayerUuid();
        List<UUID> toRemove = new ArrayList<>();
        for (UUID uuid : REMOTE_CAPES.keySet()) {
            if (!uuid.equals(myUUID)) {
                toRemove.add(uuid);
            }
        }
        for (UUID uuid : toRemove) {
            releaseOwnedRemoteTexture(uuid);
            REMOTE_CAPES.remove(uuid);
        }
        REMOTE_HIDDEN_CAPES.removeIf(uuid -> !uuid.equals(myUUID));
    }

    // --- GETTER FOR MIXIN ---

    public static Identifier getCapeLocation(UUID uuid) {
        if (uuid == null) {
            return null;
        }
        UUID myUUID = getLocalPlayerUuid();
        if (uuid.equals(myUUID)) {
            ensurePersistedCapeLoaded();
        }
        return REMOTE_CAPES.get(uuid);
    }

    // --- INTERNAL HELPERS ---

    private static void ensurePersistedCapeLoaded() {
        if (!pendingRestore) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || !mc.isSameThread() || mc.getTextureManager() == null) {
            return;
        }
        pendingRestore = false;

        String savedName = SkinManager.activeCapeName;
        if (savedName == null || savedName.isBlank()) {
            return;
        }

        File savedFile = new File(getCapesFolder(), savedName);
        if (!savedFile.isFile()) {
            SkinManager.activeCapeName = null;
            SkinManager.saveConfig();
            return;
        }

        PlayerCapeInfo info = inspectCapeFile(savedFile);
        if (!info.isValid()) {
            LOGGER.warn("Persisted active cape '{}' is invalid ({}); clearing selection.", savedName, info.error());
            SkinManager.activeCapeName = null;
            SkinManager.saveConfig();
            return;
        }

        Identifier loc = loadCapeTexture(info);
        if (loc == null) {
            SkinManager.activeCapeName = null;
            SkinManager.saveConfig();
            return;
        }

        currentCapeInfo = info;
        currentCapeLocation = loc;
        UUID myUUID = getLocalPlayerUuid();
        if (myUUID != null) {
            REMOTE_CAPES.put(myUUID, loc);
            OWNED_REMOTE_TEXTURES.remove(myUUID);
        }
    }

    private static PlayerCapeInfo findCapeByName(List<PlayerCapeInfo> capes, String name) {
        for (PlayerCapeInfo cape : capes) {
            if (name.equals(cape.name())) {
                return cape;
            }
        }
        return null;
    }

    private static byte[] readCapeBytesForNetwork(String fileName) {
        try {
            byte[] bytes = Files.readAllBytes(new File(getCapesFolder(), fileName).toPath());
            if (!CapeSyncPayload.isValidPngPayload(bytes)) {
                LOGGER.warn("Cape '{}' exceeds network size limit ({} bytes max) or is not a valid PNG; skipping multiplayer sync.",
                        fileName, CapeSyncPayload.MAX_CAPE_PAYLOAD_BYTES);
                return null;
            }
            return bytes;
        } catch (IOException e) {
            LOGGER.error("Failed to read cape bytes for '{}'", fileName, e);
            return null;
        }
    }

    private static void sendCapePayloadIfConnected(CapeSyncPayload payload) {
        ClientPlatformHelper.sendToServer(payload);
    }

    private static UUID getLocalPlayerUuid() {
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.getUser() == null) {
            return null;
        }
        return mc.getUser().getProfileId();
    }

    private static Identifier buildLocalCapeId(String rawName) {
        String safeName = rawName.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9._-]", "_");
        String hash = Integer.toHexString(rawName.hashCode());
        return MrChair1SSkinChanger.id("custom_cape/" + safeName + "_" + hash);
    }

    private static Identifier buildRemoteCapeId(UUID uuid) {
        return MrChair1SSkinChanger.id("remote_cape/" + uuid);
    }

    private static Identifier registerTexture(NativeImage image, Identifier path) {
        //? if >=26.4 {
        /*try (image) {
            TextureResources resources = TextureResources.from2dImage(() -> "custom_cape", image);
            Minecraft.getInstance().getTextureManager().registerProvider(path, new ExternalTextureProvider(resources));
            TextureResources old = OWNED_TEXTURES.put(path, resources);
            if (old != null) {
                old.close();
            }
        }
        *///?} else {
        DynamicTexture texture = new DynamicTexture(() -> "custom_cape", image);
        Minecraft.getInstance().getTextureManager().register(path, texture);
        //?}
        return path;
    }

    private static void releaseLocalCapeTexture(String fileName) {
        Identifier loc = LOADED_CAPES.remove(fileName);
        releaseTexture(loc);
    }

    private static void releaseAllLocalTextures() {
        List<Identifier> toRelease = new ArrayList<>(LOADED_CAPES.values());
        LOADED_CAPES.clear();
        for (Identifier loc : toRelease) {
            releaseTexture(loc);
        }
    }

    private static void releaseOwnedRemoteTexture(UUID uuid) {
        if (OWNED_REMOTE_TEXTURES.remove(uuid)) {
            Identifier loc = REMOTE_CAPES.get(uuid);
            if (loc != null) {
                releaseTexture(loc);
            }
        }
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
}
