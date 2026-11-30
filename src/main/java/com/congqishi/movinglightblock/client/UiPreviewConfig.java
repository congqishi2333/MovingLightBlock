package com.congqishi.movinglightblock.client;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.neoforged.fml.loading.FMLPaths;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/** JSON-backed values used by the in-game UI preview tool. */
public final class UiPreviewConfig {
    public int topY = 56;
    public int minTopY = 40;
    public int rowHeight = 24;
    public int headingHeight = 16;
    public int buttonWidth = 220;
    public int buttonHeight = 20;
    public int pageButtonsOffset = 50;
    public int doneOffset = 26;
    public int contentGap = 8;
    public int modelCount = 12;
    public int geckoCount = 2;

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Path FILE = FMLPaths.CONFIGDIR.get()
            .resolve("movinglightblock").resolve("ui-preview.json");

    public static UiPreviewConfig load() {
        UiPreviewConfig config = new UiPreviewConfig();
        if (!Files.isRegularFile(FILE)) {
            return config;
        }
        try {
            JsonObject root = JsonParser.parseString(Files.readString(FILE, StandardCharsets.UTF_8))
                    .getAsJsonObject();
            config.topY = read(root, "topY", config.topY);
            config.minTopY = read(root, "minTopY", config.minTopY);
            config.rowHeight = read(root, "rowHeight", config.rowHeight);
            config.headingHeight = read(root, "headingHeight", config.headingHeight);
            config.buttonWidth = read(root, "buttonWidth", config.buttonWidth);
            config.buttonHeight = read(root, "buttonHeight", config.buttonHeight);
            config.pageButtonsOffset = read(root, "pageButtonsOffset", config.pageButtonsOffset);
            config.doneOffset = read(root, "doneOffset", config.doneOffset);
            config.contentGap = read(root, "contentGap", config.contentGap);
            config.modelCount = read(root, "modelCount", config.modelCount);
            config.geckoCount = read(root, "geckoCount", config.geckoCount);
        } catch (Exception ignored) {
            // A broken preview file must never break the game.
        }
        return config;
    }

    public static void save(UiPreviewConfig config) {
        try {
            Files.createDirectories(FILE.getParent());
            Files.writeString(FILE, GSON.toJson(config), StandardCharsets.UTF_8);
        } catch (IOException ignored) {
            // The in-memory copy is still usable when the config folder is read-only.
        }
    }

    public UiPreviewConfig copy() {
        UiPreviewConfig copy = new UiPreviewConfig();
        copy.topY = this.topY;
        copy.minTopY = this.minTopY;
        copy.rowHeight = this.rowHeight;
        copy.headingHeight = this.headingHeight;
        copy.buttonWidth = this.buttonWidth;
        copy.buttonHeight = this.buttonHeight;
        copy.pageButtonsOffset = this.pageButtonsOffset;
        copy.doneOffset = this.doneOffset;
        copy.contentGap = this.contentGap;
        copy.modelCount = this.modelCount;
        copy.geckoCount = this.geckoCount;
        return copy;
    }

    private static int read(JsonObject root, String key, int fallback) {
        try {
            return root.get(key).getAsInt();
        } catch (Exception ignored) {
            return fallback;
        }
    }
}
