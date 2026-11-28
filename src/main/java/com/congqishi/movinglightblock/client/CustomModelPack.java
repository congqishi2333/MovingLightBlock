package com.congqishi.movinglightblock.client;

import net.minecraft.SharedConstants;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.AbstractPackResources;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PackSelectionConfig;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.metadata.MetadataSectionSerializer;
import net.minecraft.server.packs.metadata.pack.PackMetadataSection;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.server.packs.resources.IoSupplier;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Exposes one folder from {@code luxcompanion/companions} as a client resource pack.
 *
 * <p>GeckoLib only asks Minecraft for resource locations, so mapping the local files into our
 * namespace is enough to render them. The folder layout stays identical to Lux Companion's.</p>
 */
final class CustomModelPack extends AbstractPackResources {
    private static final String NAMESPACE = "movinglightblock";

    private final String id;
    private final Path root;
    private final Map<String, Path> virtualToReal;

    CustomModelPack(String id, Path root) {
        super(new PackLocationInfo(
                "movinglightblock_gecko_" + id,
                Component.literal("Moving Light Block: " + id),
                PackSource.BUILT_IN,
                Optional.empty()));
        this.id = id;
        this.root = root;

        Map<String, Path> files = new HashMap<>();
        files.put(virtual("geo/" + id + ".geo.json"), root.resolve("model").resolve(id + ".geo.json"));
        files.put(virtual("textures/companion/" + id + ".png"),
                root.resolve("textures").resolve(id + ".png"));

        Path glow = root.resolve("textures").resolve(id + "_glowmask.png");
        try {
            if (Files.isRegularFile(glow) && Files.size(glow) > 0L) {
                files.put(virtual("textures/companion/" + id + "_glowmask.png"), glow);
            }
        } catch (IOException ignored) {
            // The glow mask is optional; skip it when its size cannot be read.
        }

        files.put(virtual("animations/" + id + ".animation.json"),
                root.resolve("animations").resolve(id + ".animation.json"));
        this.virtualToReal = Collections.unmodifiableMap(files);
    }

    String companionId() {
        return id;
    }

    private static String virtual(String path) {
        return "assets/" + NAMESPACE + "/" + path;
    }

    @Override
    public IoSupplier<InputStream> getRootResource(String... elements) {
        return null;
    }

    @Override
    public IoSupplier<InputStream> getResource(PackType type, ResourceLocation location) {
        if (type != PackType.CLIENT_RESOURCES) {
            return null;
        }
        Path real = virtualToReal.get("assets/" + location.getNamespace() + "/" + location.getPath());
        if (real == null || !Files.isRegularFile(real)) {
            return null;
        }
        return IoSupplier.create(real);
    }

    @Override
    public void listResources(PackType type, String namespace, String path, ResourceOutput output) {
        if (type != PackType.CLIENT_RESOURCES || !NAMESPACE.equals(namespace)) {
            return;
        }
        String prefix = "assets/" + NAMESPACE + "/" + path;
        for (Map.Entry<String, Path> entry : virtualToReal.entrySet()) {
            String virtualPath = entry.getKey();
            if (!virtualPath.startsWith(prefix) || !Files.isRegularFile(entry.getValue())) {
                continue;
            }
            String resourcePath = virtualPath.substring(("assets/" + NAMESPACE + "/").length());
            output.accept(ResourceLocation.fromNamespaceAndPath(NAMESPACE, resourcePath),
                    IoSupplier.create(entry.getValue()));
        }
    }

    @Override
    public Set<String> getNamespaces(PackType type) {
        return type == PackType.CLIENT_RESOURCES ? Set.of(NAMESPACE) : Set.of();
    }

    @Override
    @SuppressWarnings("unchecked")
    public <T> T getMetadataSection(MetadataSectionSerializer<T> serializer) throws IOException {
        if (serializer != PackMetadataSection.TYPE) {
            return null;
        }
        return (T) new PackMetadataSection(
                Component.literal("Moving Light Block custom model: " + id),
                SharedConstants.getCurrentVersion().getPackVersion(PackType.CLIENT_RESOURCES),
                Optional.empty());
    }

    @Override
    public void close() {
        // Nothing to release: all streams are opened on demand.
    }

    static Pack.ResourcesSupplier fixedResources(PackResources resources) {
        return new Pack.ResourcesSupplier() {
            @Override
            public PackResources openPrimary(PackLocationInfo location) {
                return resources;
            }

            @Override
            public PackResources openFull(PackLocationInfo location, Pack.Metadata metadata) {
                return resources;
            }
        };
    }

    static PackSelectionConfig selection() {
        return new PackSelectionConfig(false, Pack.Position.TOP, false);
    }
}
