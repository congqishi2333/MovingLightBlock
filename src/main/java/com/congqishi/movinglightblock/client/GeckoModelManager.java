package com.congqishi.movinglightblock.client;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.neoforged.fml.loading.FMLPaths;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;

/**
 * Reads GeckoLib models from our own config folder.
 *
 * <p>The layout is deliberately independent of any other mod:</p>
 * <pre>
 * config/movinglightblock/models/gecko/my_model/
 *   model.json                 { "id": "my_model", "name": "My Model" }
 *   model/my_model.geo.json
 *   textures/my_model.png
 *   textures/my_model_glowmask.png   (optional)
 *   animations/my_model.animation.json
 * </pre>
 * <p>Animation ids use our own namespace:
 * {@code animation.movinglightblock.<id>.idle}.</p>
 */
public final class GeckoModelManager {
    public static final String PREFIX = "gecko:";
    public static final String DEFAULT_GLOW_BONE = "Glow";
    public static final float DEFAULT_SCALE = 1.5F;

    private static final Path DIR = FMLPaths.CONFIGDIR.get()
            .resolve("movinglightblock").resolve("models").resolve("gecko");

    /** Only this built-in GeckoLib model is exposed; user-added folders are ignored. */
    private static final Set<String> BUNDLED = Set.of("face_colors");

    private static final Map<String, ModelInfo> CACHE = new LinkedHashMap<>();

    private GeckoModelManager() {
    }

    public static Path directory() {
        return DIR;
    }

    /** True only for the single GeckoLib model shipped with the mod. */
    public static boolean isBundled(String id) {
        return id != null && BUNDLED.contains(id);
    }

    /** Re-scans our folder and returns the shipped model when it is complete, sorted by id. */
    public static List<ModelInfo> scan() {
        CACHE.clear();
        installBundled();

        if (Files.isDirectory(DIR)) {
            try (Stream<Path> stream = Files.list(DIR)) {
                stream.filter(Files::isDirectory)
                        .filter(path -> isBundled(path.getFileName().toString()))
                        .forEach(GeckoModelManager::load);
            } catch (IOException ignored) {
                // A missing or unreadable directory simply means there are no custom models.
            }
        }

        List<ModelInfo> result = new ArrayList<>(CACHE.values());
        result.sort(Comparator.comparing(ModelInfo::id, String.CASE_INSENSITIVE_ORDER));
        return result;
    }

    public static List<String> list() {
        return scan().stream().map(ModelInfo::id).toList();
    }

    public static boolean has(String id) {
        return info(id) != null;
    }

    public static ModelInfo info(String id) {
        if (id == null || id.isBlank()) {
            return null;
        }
        if (CACHE.isEmpty()) {
            scan();
        }
        return CACHE.get(id);
    }

    public static String displayName(String id) {
        ModelInfo info = info(id);
        return info == null ? (id == null ? "" : id) : info.displayName();
    }

    private static void installBundled() {
        try {
            Files.createDirectories(DIR);
            for (String id : BUNDLED) {
                Path target = DIR.resolve(id);
                if (Files.isRegularFile(target.resolve("model.json"))) {
                    continue;
                }
                String base = "/assets/movinglightblock/gecko/" + id + "/";
                copy(base + "model.json", target.resolve("model.json"));
                copy(base + "model/" + id + ".geo.json", target.resolve("model").resolve(id + ".geo.json"));
                copy(base + "textures/" + id + ".png", target.resolve("textures").resolve(id + ".png"));
                copy(base + "textures/" + id + "_glowmask.png",
                        target.resolve("textures").resolve(id + "_glowmask.png"));
                copy(base + "animations/" + id + ".animation.json",
                        target.resolve("animations").resolve(id + ".animation.json"));
            }
        } catch (IOException ignored) {
            // A read-only config folder simply means the built-in example is unavailable.
        }
    }

    private static void copy(String resource, Path target) throws IOException {
        try (InputStream in = GeckoModelManager.class.getResourceAsStream(resource)) {
            if (in == null) {
                return;
            }
            Files.createDirectories(target.getParent());
            if (!Files.exists(target)) {
                Files.copy(in, target);
            }
        }
    }

    private static void load(Path folder) {
        Path meta = folder.resolve("model.json");
        if (!Files.isRegularFile(meta)) {
            return;
        }

        String fallbackId = folder.getFileName().toString();
        String id = fallbackId;
        String name = fallbackId;
        float scale = DEFAULT_SCALE;
        String glowBone = DEFAULT_GLOW_BONE;
        try (BufferedReader reader = Files.newBufferedReader(meta)) {
            JsonObject json = JsonParser.parseReader(reader).getAsJsonObject();
            if (json.has("id") && !json.get("id").getAsString().isBlank()) {
                id = json.get("id").getAsString().trim();
            }
            if (json.has("name") && !json.get("name").getAsString().isBlank()) {
                name = json.get("name").getAsString().trim();
            }
            if (json.has("scale") && json.get("scale").isJsonPrimitive()) {
                float parsed = json.get("scale").getAsFloat();
                if (Float.isFinite(parsed) && parsed > 0.0F) {
                    scale = parsed;
                }
            }
            if (json.has("glowBone") && json.get("glowBone").isJsonPrimitive()) {
                glowBone = json.get("glowBone").getAsString().trim();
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

        Path glow = folder.resolve("textures").resolve(id + "_glowmask.png");
        CACHE.putIfAbsent(id, new ModelInfo(id, name, folder, scale, glowBone,
                Files.isRegularFile(glow) && !isBlankFile(glow)));
    }

    private static boolean isBlankFile(Path path) {
        try {
            return Files.size(path) <= 0L;
        } catch (IOException ignored) {
            return true;
        }
    }

    public record ModelInfo(String id, String displayName, Path root,
                            float scale, String glowBone, boolean hasGlowMask) {
    }
}
