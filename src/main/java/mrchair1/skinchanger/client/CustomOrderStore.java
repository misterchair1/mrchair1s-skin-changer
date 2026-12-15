package mrchair1.skinchanger.client;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static mrchair1.skinchanger.MrChair1SSkinChanger.LOGGER;

/**
 * Persists custom list ordering for both skins and capes in a namespaced JSON file
 * keyed under {@link #LIST_TYPE_SKINS} and {@link #LIST_TYPE_CAPES}.
 */
public class CustomOrderStore {
    public static final String LIST_TYPE_SKINS = "skins";
    public static final String LIST_TYPE_CAPES = "capes";

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    private final File file;
    private final Map<String, List<String>> orders = new LinkedHashMap<>();

    public CustomOrderStore(File file) {
        this.file = file;
    }

    public boolean fileExists() {
        return file.exists();
    }

    public void load() {
        orders.clear();
        if (!file.exists()) {
            return;
        }

        try {
            String raw = Files.readString(file.toPath(), StandardCharsets.UTF_8);
            if (raw.isBlank()) {
                return;
            }
            JsonElement parsed = JsonParser.parseString(raw);
            if (!parsed.isJsonObject()) {
                return;
            }
            JsonObject root = parsed.getAsJsonObject();
            for (Map.Entry<String, JsonElement> entry : root.entrySet()) {
                if (!entry.getValue().isJsonArray()) {
                    continue;
                }
                JsonArray arr = entry.getValue().getAsJsonArray();
                List<String> names = new ArrayList<>();
                Set<String> seen = new HashSet<>();
                for (JsonElement item : arr) {
                    if (item.isJsonPrimitive()) {
                        String value = item.getAsString();
                        if (!value.isBlank() && seen.add(value)) {
                            names.add(value);
                        }
                    }
                }
                orders.put(entry.getKey(), names);
            }
        } catch (Exception e) {
            LOGGER.error("Failed to load custom order store from {}", file.getName(), e);
        }
    }

    public void save() {
        try {
            File parent = file.getParentFile();
            if (parent != null && !parent.exists()) {
                //noinspection ResultOfMethodCallIgnored
                parent.mkdirs();
            }
            JsonObject root = new JsonObject();
            for (Map.Entry<String, List<String>> entry : orders.entrySet()) {
                JsonArray arr = new JsonArray();
                for (String name : entry.getValue()) {
                    arr.add(name);
                }
                root.add(entry.getKey(), arr);
            }
            Files.writeString(file.toPath(), GSON.toJson(root), StandardCharsets.UTF_8);
        } catch (IOException e) {
            LOGGER.error("Failed to save custom order store to {}", file.getName(), e);
        }
    }

    public List<String> getOrder(String listType) {
        List<String> list = orders.get(listType);
        return list == null ? Collections.emptyList() : Collections.unmodifiableList(list);
    }

    public void setOrder(String listType, List<String> orderedNames) {
        List<String> deduped = new ArrayList<>();
        Set<String> seen = new LinkedHashSet<>();
        if (orderedNames != null) {
            for (String name : orderedNames) {
                if (name != null && !name.isBlank() && seen.add(name)) {
                    deduped.add(name);
                }
            }
        }
        orders.put(listType, deduped);
        save();
    }

    /**
     * Reconciles the stored order for {@code listType} against all existing filenames on disk:
     * drops deleted/missing entries and appends newly discovered files (sorted alphabetically)
     * to the end. Persists only if the order actually changed.
     */
    public List<String> reconcile(String listType, Collection<String> existingFileNames) {
        Set<String> existingSet = new HashSet<>();
        if (existingFileNames != null) {
            for (String name : existingFileNames) {
                if (name != null && !name.isBlank()) {
                    existingSet.add(name);
                }
            }
        }

        List<String> previous = orders.getOrDefault(listType, Collections.emptyList());
        List<String> reconciled = new ArrayList<>(existingSet.size());
        Set<String> included = new HashSet<>();

        for (String name : previous) {
            if (existingSet.contains(name) && included.add(name)) {
                reconciled.add(name);
            }
        }

        List<String> additions = new ArrayList<>();
        for (String name : existingSet) {
            if (!included.contains(name)) {
                additions.add(name);
            }
        }
        additions.sort(String.CASE_INSENSITIVE_ORDER);
        reconciled.addAll(additions);

        boolean changed = !orders.containsKey(listType) || !previous.equals(reconciled);
        orders.put(listType, reconciled);
        if (changed) {
            save();
        }
        return Collections.unmodifiableList(reconciled);
    }

    /**
     * Updates an entry's name in-place inside the saved custom order so renaming preserves index.
     */
    public void renameEntry(String listType, String oldName, String newName) {
        if (oldName == null || newName == null || oldName.equals(newName)) {
            return;
        }
        List<String> list = orders.get(listType);
        if (list == null || list.isEmpty()) {
            return;
        }

        int oldIndex = list.indexOf(oldName);
        if (oldIndex < 0) {
            return;
        }

        // Remove any stale duplicate of newName before replacing in-place
        int existingNewIndex = list.indexOf(newName);
        if (existingNewIndex >= 0 && existingNewIndex != oldIndex) {
            list.remove(existingNewIndex);
            if (existingNewIndex < oldIndex) {
                oldIndex--;
            }
        }
        list.set(oldIndex, newName);
        save();
    }

    /**
     * Removes a deleted entry from the saved custom order.
     */
    public void removeEntry(String listType, String name) {
        if (name == null) {
            return;
        }
        List<String> list = orders.get(listType);
        if (list == null) {
            return;
        }
        if (list.remove(name)) {
            save();
        }
    }
}
