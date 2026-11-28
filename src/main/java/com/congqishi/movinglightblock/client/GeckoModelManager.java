package com.congqishi.movinglightblock.client;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.neoforged.fml.loading.FMLPaths;

import java.io.BufferedReader;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

/**
 * Reads the custom model folders created by Lux Companion.
 *
 * <p>The layout is shared on purpose so the same model can be used by both mods:</p>
 * <pre>
 * luxcompanion/companions/my_model/
 *   companion.json          { "id": "my_model", "name": "My Model" }
 *   model/my_model.geo.json
 *   textures/my_model.png
 *   textures/my_model_glowmask.png   (optional)
 *   animations/my_model.animation.json
 * </pre>
 * <p>Animation ids inside that JSON must follow the same convention as Lux Companion:
 * {@code animation.luxcompanion.<id>.idle}.</p>
 */
public final class GeckoModelManager {
    public static final String PREFIX = "gecko:";

    /** Same location Lux Companion uses; we only read it, never create or overwrite it. */
    private static final Path DIR = FMLPaths.GAMEDIR.get()
            .resolve("luxcompanion").resolve("companions");

    private static final Map<String, ModelInfo> CACHE = new LinkedHashMap<>();

    private GeckoModelManager() {
    }

    public static Path directory() {
        return DIR;
    }

    /** Re-scans the directory and returns every complete custom model, sorted by id. */
    public static List<ModelInfo> scan() {
        CACHE.clear();
        if (!Files.isDirectory(DIR)) {
            return List.of();
        }

        try (Stream<Path> stream = Files.list(DIR)) {
            stream.filter(Files::isDirectory).forEach(GeckoModelManager::load);
        } catch (IOException ignored) {
            // A missing or unreadable directory simply means there are no custom models.
        }

        List<ModelInfo> result = new ArrayList<>(CACHE.values());
        result.sort(Comparator.comparing(ModelInfo::id, String.CASE_INSENSITIVE_ORDER));
        return result;
    }

    public static List<String> list() {
        return scan().stream().map(ModelInfo::id).toList();
    }

    public static boolean has(String id) {
        if (id == null || id.isBlank()) {
            return false;
        }
        if (CACHE.isEmpty()) {
            scan();
        }
        return CACHE.containsKey(id);
    }

    public static String displayName(String id) {
        if (id == null) {
            return "";
        }
        if (CACHE.isEmpty()) {
            scan();
        }
        ModelInfo info = CACHE.get(id);
        return info == null ? id : info.displayName();
    }

    private static void load(Path folder) {
        Path meta = folder.resolve("companion.json");
        if (!Files.isRegularFile(meta)) {
            return;
        }

        String fallbackId = folder.getFileName().toString();
        String id = fallbackId;
        String name = fallbackId;
        try (BufferedReader reader = Files.newBufferedReader(meta)) {
            JsonObject json = JsonParser.parseReader(reader).getAsJsonObject();
            if (json.has("id") && !json.get("id").getAsString().isBlank()) {
                id = json.get("id").getAsString().trim();
            }
            if (json.has("name") && !json.get("name").getAsString().isBlank()) {
                name = json.get("name").getAsString().trim();
            }
        } catch (Exception ignored) {
            return;
        }

        // Keep resource paths safe; the id is also used as a file name and pack id.
        if (!id.matches("[A-Za-z0-9_.-]+")) {
            return;
        }

        Path model = folder.resolve("model").resolve(id + ".geo.json");
        Path texture = folder.resolve("textures").resolve(id + ".png");
        Path animation = folder.resolve("animations").resolve(id + ".animation.json");
        if (!Files.isRegularFile(model) || !Files.isRegularFile(texture) || !Files.isRegularFile(animation)) {
            return;
        }

        CACHE.putIfAbsent(id, new ModelInfo(id, name, folder));
    }

    public record ModelInfo(String id, String displayName, Path root) {
    }
}
