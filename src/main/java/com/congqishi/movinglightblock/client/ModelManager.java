package com.congqishi.movinglightblock.client;

import net.neoforged.fml.loading.FMLPaths;
import net.minecraft.server.packs.resources.ResourceManager;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * In-game selectable model presets.
 *
 * <p>Presets are JSON files using the same schema as {@code assets/movinglightblock/rolling.json}.
 * They live in {@code config/movinglightblock/models/} and the chosen file name is stored in
 * {@code config/movinglightblock/active_model.txt}. "default" means the resource pack file is used.</p>
 */
public final class ModelManager {
    public static final String DEFAULT = "default";

    private static final Path DIR = FMLPaths.CONFIGDIR.get()
            .resolve("movinglightblock").resolve("models");
    private static final Path ACTIVE = FMLPaths.CONFIGDIR.get()
            .resolve("movinglightblock").resolve("active_model.txt");

    /** Bumped whenever the selection changes so the renderer can refresh immediately. */
    private static volatile int revision;

    private ModelManager() {
    }

    public static int revision() {
        return revision;
    }

    /** Re-reads the selected preset/resource-pack file without touching any summoned entities. */
    public static void refresh() {
        revision++;
    }

    /** Returns exactly the two shipped choices: the default cube and the coloured face cube. */
    public static List<String> list() {
        List<String> names = new ArrayList<>();
        names.add(DEFAULT);
        for (String id : GeckoModelManager.list()) {
            if (GeckoModelManager.isBundled(id)) {
                names.add(GeckoModelManager.PREFIX + id);
            }
        }
        return names;
    }

    public static String active() {
        try {
            if (Files.exists(ACTIVE)) {
                String name = Files.readString(ACTIVE).trim();
                if (name.startsWith(GeckoModelManager.PREFIX)) {
                    String id = name.substring(GeckoModelManager.PREFIX.length());
                    if (GeckoModelManager.isBundled(id) && GeckoModelManager.has(id)) {
                        return name;
                    }
                }
            }
        } catch (IOException ignored) {
            // Fall through to the default.
        }
        return DEFAULT;
    }

    public static void select(String name) {
        if (!DEFAULT.equals(name) && !list().contains(name)) {
            return;
        }
        try {
            Files.createDirectories(DIR);
            if (DEFAULT.equals(name)) {
                Files.deleteIfExists(ACTIVE);
            } else {
                Files.writeString(ACTIVE, name);
            }
        } catch (IOException ignored) {
            // The in-memory revision still changes so the renderer re-reads what it can.
        }
        revision++;
    }

    /** The default cube always reads its rolling behaviour from the resource pack file. */
    public static RollingConfig load(ResourceManager manager) {
        return RollingConfig.load(manager);
    }
}
