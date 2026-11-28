package com.congqishi.movinglightblock.client;

import com.congqishi.movinglightblock.entity.RollingLightEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import org.joml.Quaternionf;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.renderer.GeoObjectRenderer;
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer;

import java.util.HashMap;
import java.util.Map;

/** Draws a selected custom GeckoLib model in place of the vanilla rolling cube. */
public final class GeckoCubeRenderer {
    private static final Map<String, Entry> CACHE = new HashMap<>();

    private GeckoCubeRenderer() {
    }

    public static void tick() {
        for (Entry entry : CACHE.values()) {
            entry.animatable.tick();
        }
    }

    public static void invalidate() {
        CACHE.clear();
    }

    public static void render(String modelId, RollingLightEntity entity, PoseStack poseStack,
                              MultiBufferSource bufferSource, int light, float partialTick,
                              Quaternionf rotation) {
        Entry entry = CACHE.computeIfAbsent(modelId, Entry::new);

        // EntityRenderer has already moved us to the entity's feet. Roll around the cube centre,
        // then let GeckoLib's preRender add its own half-block model offset.
        poseStack.pushPose();
        poseStack.translate(0.0D, 0.5D, 0.0D);
        poseStack.mulPose(rotation);
        poseStack.translate(0.0D, -0.5D, 0.0D);
        entry.renderer.render(poseStack, entry.animatable, bufferSource,
                (RenderType) null, (VertexConsumer) null, light, partialTick);
        poseStack.popPose();
    }

    private static final class Entry {
        private final GeckoCubeAnimatable animatable;
        private final CubeRenderer renderer;

        private Entry(String modelId) {
            this.animatable = new GeckoCubeAnimatable(modelId);
            this.renderer = new CubeRenderer(modelId);
        }
    }

    private static final class CubeRenderer extends GeoObjectRenderer<GeckoCubeAnimatable> {
        private CubeRenderer(String modelId) {
            super(new GeckoCubeModel(modelId));
            // Lux Companion models are authored in 1/16-block units and roughly 4 units wide.
            withScale(1.5F);
            addRenderLayer(new AutoGlowingGeoLayer<>(this));
        }

        @Override
        public void preRender(PoseStack poseStack, GeckoCubeAnimatable animatable,
                              BakedGeoModel model, MultiBufferSource bufferSource,
                              VertexConsumer buffer, boolean isReRender, float partialTick,
                              int packedLight, int packedOverlay, int color) {
            super.preRender(poseStack, animatable, model, bufferSource, buffer,
                    isReRender, partialTick, packedLight, packedOverlay, color);
            // The base pass keeps GeckoLib's half-block offset; the glow pass must not apply it twice.
            if (isReRender) {
                poseStack.translate(-0.5F, -0.51F, -0.5F);
            }
        }
    }
}
