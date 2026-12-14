package mrchair1.skinchanger.client;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonNull;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.world.entity.player.PlayerModelType;
import org.jspecify.annotations.Nullable;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Locale;
import java.util.Objects;

import static mrchair1.skinchanger.MrChair1SSkinChanger.LOGGER;

/**
 * Manages the 3 persisted skin + cape + model override loadout slots,
 * stored in {@code MrChair1sSkinChangerMod/loadouts.json}.
 */
public final class LoadoutManager {
    public static final int SLOT_COUNT = 3;
    private static final int SCHEMA_VERSION = 1;
    private static final int MAX_SLOT_NAME_LENGTH = 24;

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().serializeNulls().create();

    private static final LoadoutSlot[] SLOTS = new LoadoutSlot[SLOT_COUNT];
    private static File loadoutsFile;
    private static boolean initialized = false;
    private static int lastAppliedSlotIndex = -1;

    static {
        resetSlotsInMemory();
    }

    private LoadoutManager() {
    }

    public enum LoadoutModelMode {
        AUTO,
        WIDE,
        SLIM;

        public @Nullable PlayerModelType toPlayerModelType() {
            return switch (this) {
                case AUTO -> null;
                case WIDE -> PlayerModelType.WIDE;
                case SLIM -> PlayerModelType.SLIM;
            };
        }

        public String displayLabel() {
            return switch (this) {
                case AUTO -> "Auto";
                case WIDE -> "Wide";
                case SLIM -> "Slim";
            };
        }

        public static LoadoutModelMode fromPlayerModelType(@Nullable PlayerModelType type) {
            if (type == PlayerModelType.WIDE) return WIDE;
            if (type == PlayerModelType.SLIM) return SLIM;
            return AUTO;
        }

        public static LoadoutModelMode parse(@Nullable String raw) {
            if (raw == null || raw.isBlank()) {
                return AUTO;
            }
            try {
                return LoadoutModelMode.valueOf(raw.trim().toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException e) {
                return AUTO;
            }
        }
    }

    public record LoadoutSlot(
            String name,
            boolean populated,
            @Nullable String skinName,
            @Nullable String capeName,
            LoadoutModelMode modelMode,
            boolean capeHidden
    ) {
        public LoadoutSlot {
            name = (name == null || name.isBlank()) ? "Loadout" : name.trim();
            skinName = normalizeNullableName(skinName);
            capeName = capeHidden ? null : normalizeNullableName(capeName);
            modelMode = modelMode != null ? modelMode : LoadoutModelMode.AUTO;
        }

        public static LoadoutSlot empty(int slotIndex) {
            return new LoadoutSlot(defaultSlotName(slotIndex), false, null, null, LoadoutModelMode.AUTO, false);
        }
    }

    public record LoadoutSnapshot(
            @Nullable String skinName,
            @Nullable String capeName,
            LoadoutModelMode modelMode,
            boolean capeHidden
    ) {
        public LoadoutSnapshot {
            skinName = normalizeNullableName(skinName);
            capeName = capeHidden ? null : normalizeNullableName(capeName);
            modelMode = modelMode != null ? modelMode : LoadoutModelMode.AUTO;
        }
    }

    public record LoadoutInspection(
            LoadoutSlot slot,
            boolean skinMissing,
            @Nullable PlayerSkinInfo skinInfo,
            boolean capeMissing,
            @Nullable PlayerCapeInfo capeInfo
    ) {
        /**
         * Returns true when the slot is populated and at least one part can be applied
         * (including a deliberately saved Default skin or No Cape).
         */
        public boolean canApply() {
            if (!slot.populated()) {
                return false;
            }
            boolean hasCustomSkin = slot.skinName() != null;
            boolean hasCustomCape = slot.capeName() != null;
            if (hasCustomSkin && hasCustomCape) {
                return !skinMissing || !capeMissing;
            }
            if (hasCustomSkin) {
                return !skinMissing;
            }
            if (hasCustomCape) {
                return !capeMissing;
            }
            // Deliberately saved Default Skin + No Cape loadout
            return true;
        }

        public boolean hasAnyMissing() {
            return slot.populated() && (skinMissing || capeMissing);
        }
    }

    public record LoadoutApplyResult(
            boolean applied,
            String loadoutName,
            boolean skinMissing,
            @Nullable String missingSkinName,
            boolean capeMissing,
            @Nullable String missingCapeName
    ) {
        public boolean hasMissingFiles() {
            return skinMissing || capeMissing;
        }
    }

    public static String defaultSlotName(int slotIndex) {
        return "Loadout " + (slotIndex + 1);
    }

    private static @Nullable String normalizeNullableName(@Nullable String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private static void resetSlotsInMemory() {
        for (int i = 0; i < SLOT_COUNT; i++) {
            SLOTS[i] = LoadoutSlot.empty(i);
        }
    }

    private static File getLoadoutsFile() {
        if (loadoutsFile == null) {
            loadoutsFile = new File(SkinManager.getModRoot(), "loadouts.json");
        }
        return loadoutsFile;
    }

    public static void init() {
        if (initialized) {
            return;
        }
        initialized = true;
        load();
    }

    public static void load() {
        resetSlotsInMemory();
        File file = getLoadoutsFile();
        if (!file.isFile()) {
            return;
        }

        try {
            String raw = Files.readString(file.toPath(), StandardCharsets.UTF_8);
            if (raw.isBlank()) {
                return;
            }
            JsonElement parsed = JsonParser.parseString(raw);
            if (!parsed.isJsonObject()) {
                LOGGER.warn("Loadouts file {} is not a JSON object; using empty slots.", file.getName());
                return;
            }
            JsonObject root = parsed.getAsJsonObject();
            JsonElement slotsEl = root.get("slots");
            if (slotsEl == null || !slotsEl.isJsonArray()) {
                LOGGER.warn("Loadouts file {} missing 'slots' array; using empty slots.", file.getName());
                return;
            }

            JsonArray arr = slotsEl.getAsJsonArray();
            int count = Math.min(SLOT_COUNT, arr.size());
            for (int i = 0; i < count; i++) {
                JsonElement item = arr.get(i);
                if (!item.isJsonObject()) {
                    continue;
                }
                JsonObject obj = item.getAsJsonObject();
                String name = getStringOrNull(obj, "name");
                if (name == null || name.isBlank()) {
                    name = defaultSlotName(i);
                } else if (name.length() > MAX_SLOT_NAME_LENGTH) {
                    name = name.substring(0, MAX_SLOT_NAME_LENGTH).trim();
                    if (name.isEmpty()) name = defaultSlotName(i);
                }
                boolean populated = obj.has("populated")
                        && obj.get("populated").isJsonPrimitive()
                        && obj.get("populated").getAsBoolean();
                String skinName = getStringOrNull(obj, "skinName");
                String capeName = getStringOrNull(obj, "capeName");
                LoadoutModelMode modelMode = LoadoutModelMode.parse(getStringOrNull(obj, "modelMode"));
                boolean capeHidden = obj.has("capeHidden")
                        && obj.get("capeHidden").isJsonPrimitive()
                        && obj.get("capeHidden").getAsBoolean();

                if (!populated) {
                    SLOTS[i] = new LoadoutSlot(name, false, null, null, LoadoutModelMode.AUTO, false);
                } else {
                    SLOTS[i] = new LoadoutSlot(name, true, skinName, capeName, modelMode, capeHidden);
                }
            }
        } catch (Exception e) {
            LOGGER.error("Failed to load loadouts from {}; falling back to empty slots.", file.getName(), e);
            resetSlotsInMemory();
        }
    }

    private static @Nullable String getStringOrNull(JsonObject obj, String key) {
        if (!obj.has(key)) {
            return null;
        }
        JsonElement el = obj.get(key);
        if (el == null || el.isJsonNull() || !el.isJsonPrimitive()) {
            return null;
        }
        return normalizeNullableName(el.getAsString());
    }

    public static void save() {
        File file = getLoadoutsFile();
        try {
            File parent = file.getParentFile();
            if (parent != null && !parent.exists()) {
                //noinspection ResultOfMethodCallIgnored
                parent.mkdirs();
            }

            JsonObject root = new JsonObject();
            root.addProperty("version", SCHEMA_VERSION);
            JsonArray arr = new JsonArray();
            for (int i = 0; i < SLOT_COUNT; i++) {
                LoadoutSlot slot = SLOTS[i] != null ? SLOTS[i] : LoadoutSlot.empty(i);
                JsonObject obj = new JsonObject();
                obj.addProperty("name", slot.name());
                obj.addProperty("populated", slot.populated());
                if (slot.skinName() != null) {
                    obj.addProperty("skinName", slot.skinName());
                } else {
                    obj.add("skinName", JsonNull.INSTANCE);
                }
                if (slot.capeName() != null) {
                    obj.addProperty("capeName", slot.capeName());
                } else {
                    obj.add("capeName", JsonNull.INSTANCE);
                }
                obj.addProperty("modelMode", slot.modelMode().name());
                obj.addProperty("capeHidden", slot.capeHidden());
                arr.add(obj);
            }
            root.add("slots", arr);
            Files.writeString(file.toPath(), GSON.toJson(root), StandardCharsets.UTF_8);
        } catch (IOException e) {
            LOGGER.error("Failed to save loadouts to {}", file.getName(), e);
        }
    }

    public static LoadoutSlot getSlot(int slotIndex) {
        init();
        if (slotIndex < 0 || slotIndex >= SLOT_COUNT) {
            throw new IndexOutOfBoundsException("Invalid loadout slot index: " + slotIndex);
        }
        return SLOTS[slotIndex];
    }

    public static LoadoutSlot saveSlot(
            int slotIndex,
            @Nullable String skinName,
            @Nullable String capeName,
            LoadoutModelMode modelMode,
            boolean capeHidden
    ) {
        init();
        if (slotIndex < 0 || slotIndex >= SLOT_COUNT) {
            throw new IndexOutOfBoundsException("Invalid loadout slot index: " + slotIndex);
        }
        LoadoutSlot existing = SLOTS[slotIndex];
        String preservedName = (existing != null && !existing.name().isBlank())
                ? existing.name()
                : defaultSlotName(slotIndex);
        LoadoutSlot updated = new LoadoutSlot(
                preservedName,
                true,
                skinName,
                capeName,
                modelMode != null ? modelMode : LoadoutModelMode.AUTO,
                capeHidden
        );
        SLOTS[slotIndex] = updated;
        save();
        return updated;
    }

    public static LoadoutSlot renameSlot(int slotIndex, String newName) {
        init();
        if (slotIndex < 0 || slotIndex >= SLOT_COUNT) {
            throw new IndexOutOfBoundsException("Invalid loadout slot index: " + slotIndex);
        }
        String sanitized = newName != null ? newName.trim() : "";
        if (sanitized.isEmpty()) {
            sanitized = defaultSlotName(slotIndex);
        } else if (sanitized.length() > MAX_SLOT_NAME_LENGTH) {
            sanitized = sanitized.substring(0, MAX_SLOT_NAME_LENGTH).trim();
            if (sanitized.isEmpty()) sanitized = defaultSlotName(slotIndex);
        }
        LoadoutSlot existing = SLOTS[slotIndex];
        LoadoutSlot updated = new LoadoutSlot(
                sanitized,
                existing.populated(),
                existing.skinName(),
                existing.capeName(),
                existing.modelMode(),
                existing.capeHidden()
        );
        SLOTS[slotIndex] = updated;
        save();
        return updated;
    }

    public static void clearSlot(int slotIndex) {
        init();
        if (slotIndex < 0 || slotIndex >= SLOT_COUNT) {
            throw new IndexOutOfBoundsException("Invalid loadout slot index: " + slotIndex);
        }
        SLOTS[slotIndex] = LoadoutSlot.empty(slotIndex);
        save();
    }

    /**
     * Inspects a slot's referenced skin and cape files on disk without mutating active state.
     */
    public static LoadoutInspection inspectSlot(int slotIndex) {
        LoadoutSlot slot = getSlot(slotIndex);
        if (!slot.populated()) {
            return new LoadoutInspection(slot, false, null, false, null);
        }

        boolean skinMissing = false;
        PlayerSkinInfo skinInfo = null;
        if (slot.skinName() != null) {
            File skinFile = new File(SkinManager.getSkinsFolder(), slot.skinName());
            if (skinFile.isFile()) {
                PlayerSkinInfo inspected = SkinManager.inspectSkinFile(skinFile);
                if (inspected.error() == null) {
                    skinInfo = inspected;
                } else {
                    skinMissing = true;
                }
            } else {
                skinMissing = true;
            }
        }

        boolean capeMissing = false;
        PlayerCapeInfo capeInfo = null;
        if (slot.capeName() != null) {
            File capeFile = new File(CapeManager.getCapesFolder(), slot.capeName());
            if (capeFile.isFile()) {
                PlayerCapeInfo inspected = CapeManager.inspectCapeFile(capeFile);
                if (inspected.isValid()) {
                    capeInfo = inspected;
                } else {
                    capeMissing = true;
                }
            } else {
                capeMissing = true;
            }
        }

        return new LoadoutInspection(slot, skinMissing, skinInfo, capeMissing, capeInfo);
    }

    /**
     * Atomically applies a slot's skin, cape, and model override, resetting skin/cape to
     * default/none when null and gracefully skipping any single missing file with a warning.
     */
    public static LoadoutApplyResult applyLoadout(int slotIndex) {
        LoadoutInspection inspection = inspectSlot(slotIndex);
        LoadoutSlot slot = inspection.slot();

        if (!inspection.canApply()) {
            return new LoadoutApplyResult(
                    false,
                    slot.name(),
                    inspection.skinMissing(),
                    inspection.skinMissing() ? slot.skinName() : null,
                    inspection.capeMissing(),
                    inspection.capeMissing() ? slot.capeName() : null
            );
        }

        // 1. Restore saved model override (Auto / Wide / Slim)
        PlayerModelType desiredModel = slot.modelMode().toPlayerModelType();

        // 2. Apply or reset skin
        boolean skinFailed = inspection.skinMissing();
        if (slot.skinName() == null) {
            SkinManager.modelOverride = desiredModel;
            SkinManager.setSkin(new PlayerSkinInfo(null, null, null), null);
        } else if (!inspection.skinMissing() && inspection.skinInfo() != null) {
            SkinManager.setSkinModelOverride(slot.skinName(), desiredModel);
            SkinManager.modelOverride = desiredModel;
            SkinManager.setSkin(inspection.skinInfo(), desiredModel);
        }

        // 3. Apply, reset, or explicitly hide cape
        boolean capeFailed = inspection.capeMissing();
        if (slot.capeHidden()) {
            CapeManager.clearAndHideCape();
        } else if (slot.capeName() == null) {
            CapeManager.resetCape();
        } else if (!inspection.capeMissing() && inspection.capeInfo() != null) {
            if (!CapeManager.applyCape(inspection.capeInfo())) {
                capeFailed = true;
            }
        }

        lastAppliedSlotIndex = slotIndex;

        return new LoadoutApplyResult(
                true,
                slot.name(),
                skinFailed,
                skinFailed ? slot.skinName() : null,
                capeFailed,
                capeFailed ? slot.capeName() : null
        );
    }

    /**
     * Captures the player's currently active (applied) skin, cape, and model override,
     * used when opening {@link LoadoutsScreen} directly via keybind.
     */
    public static LoadoutSnapshot captureActiveSnapshot() {
        SkinManager.ensurePersistedSkinLoaded();
        String skinName = (SkinManager.currentSkinInfo != null && SkinManager.currentSkinInfo.name() != null)
                ? SkinManager.currentSkinInfo.name()
                : null;
        boolean capeHidden = CapeManager.isCapeHidden();
        String capeName = capeHidden ? null : CapeManager.getActiveCapeName();
        LoadoutModelMode modelMode = LoadoutModelMode.fromPlayerModelType(SkinManager.getAppliedModelOverride());
        return new LoadoutSnapshot(skinName, capeName, modelMode, capeHidden);
    }

    static void noteCycleAttempt(int slotIndex) {
        if (slotIndex >= 0 && slotIndex < SLOT_COUNT) {
            lastAppliedSlotIndex = slotIndex;
        }
    }

    /**
     * Returns the next populated loadout slot index advancing cyclically (1 -> 2 -> 3 -> 1)
     * from the last applied loadout, or {@code -1} if no slots are populated.
     */
    public static int findNextPopulatedSlotIndex() {
        init();
        int start = (lastAppliedSlotIndex >= 0 && lastAppliedSlotIndex < SLOT_COUNT)
                ? (lastAppliedSlotIndex + 1) % SLOT_COUNT
                : 0;
        for (int offset = 0; offset < SLOT_COUNT; offset++) {
            int candidate = (start + offset) % SLOT_COUNT;
            LoadoutSlot slot = SLOTS[candidate];
            if (slot != null && slot.populated()) {
                return candidate;
            }
        }
        return -1;
    }

    /**
     * Updates any loadout slot referencing {@code oldFileName} as its skin to {@code newFileName} in-place.
     */
    public static void onSkinRenamed(@Nullable String oldFileName, @Nullable String newFileName) {
        init();
        if (oldFileName == null || newFileName == null || oldFileName.equals(newFileName)) {
            return;
        }
        boolean changed = false;
        for (int i = 0; i < SLOT_COUNT; i++) {
            LoadoutSlot slot = SLOTS[i];
            if (slot != null && slot.populated() && Objects.equals(slot.skinName(), oldFileName)) {
                SLOTS[i] = new LoadoutSlot(slot.name(), true, newFileName, slot.capeName(), slot.modelMode(), slot.capeHidden());
                changed = true;
            }
        }
        if (changed) {
            save();
        }
    }

    /**
     * Updates any loadout slot referencing {@code oldFileName} as its cape to {@code newFileName} in-place.
     */
    public static void onCapeRenamed(@Nullable String oldFileName, @Nullable String newFileName) {
        init();
        if (oldFileName == null || newFileName == null || oldFileName.equals(newFileName)) {
            return;
        }
        boolean changed = false;
        for (int i = 0; i < SLOT_COUNT; i++) {
            LoadoutSlot slot = SLOTS[i];
            if (slot != null && slot.populated() && Objects.equals(slot.capeName(), oldFileName)) {
                SLOTS[i] = new LoadoutSlot(slot.name(), true, slot.skinName(), newFileName, slot.modelMode(), slot.capeHidden());
                changed = true;
            }
        }
        if (changed) {
            save();
        }
    }
}
