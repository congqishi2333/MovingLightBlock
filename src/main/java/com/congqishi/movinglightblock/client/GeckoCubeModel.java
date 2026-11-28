package com.congqishi.movinglightblock.client;

import com.congqishi.movinglightblock.MovingLightBlockMod;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.model.GeoModel;

/** Resolves the files exposed by {@link CustomModelPack} for one custom model id. */
public final class GeckoCubeModel extends GeoModel<GeckoCubeAnimatable> {
    private final String id;

    public GeckoCubeModel(String id) {
        this.id = id;
    }

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(MovingLightBlockMod.MODID, path);
    }

    @Override
    public ResourceLocation getModelResource(GeckoCubeAnimatable animatable) {
        return id("geo/" + id + ".geo.json");
    }

    @Override
    public ResourceLocation getTextureResource(GeckoCubeAnimatable animatable) {
        return id("textures/companion/" + id + ".png");
    }

    @Override
    public ResourceLocation getAnimationResource(GeckoCubeAnimatable animatable) {
        return id("animations/" + id + ".animation.json");
    }
}
