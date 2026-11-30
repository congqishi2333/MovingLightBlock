package com.congqishi.movinglightblock.client;

import com.congqishi.movinglightblock.entity.RollingLightEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import org.joml.Quaternionf;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.cache.texture.AutoGlowingTexture;
import software.bernie.geckolib.renderer.GeoObjectRenderer;
import software.bernie.geckolib.renderer.layer.GeoRenderLayer;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Draws a selected GeckoLib model in place of the vanilla rolling cube.
 *
 * <p>Texture layers:</p>
 * <ol>
 *   <li>base pass: {@code textures/model/<id>.png}</li>
 *   <li>optional glow pass: {@code textures/model/<id>_glowmask.png}, added only when present</li>
 * </ol>
 * <p>When the model contains the configured glow bone, the glow pass is limited to that bone
 * and its children. If it does not, the whole model glows.</p>
 */
public final class GeckoCubeRenderer {
    private static final Logger LOGGER = LoggerFactory.getLogger(GeckoCubeRenderer.class);
    private static final Map<String, Entry> CACHE = new HashMap<>();
    private static final Set<String> FAILED = ConcurrentHashMap.newKeySet();

    private GeckoCubeRenderer() {
    }

    public static void tick() {
        for (Entry entry : CACHE.values()) {
            entry.animatable.tick();
        }
    }

    public static void invalidate() {
        CACHE.clear();
        FAILED.clear();
    }

    public static void render(String modelId, RollingLightEntity entity, PoseStack poseStack,
                              MultiBufferSource bufferSource, int light, float partialTick,
                              Quaternionf rotation) {
        GeckoModelManager.ModelInfo info = GeckoModelManager.info(modelId);
        if (info == null) {
            return;
        }
        Entry entry = CACHE.computeIfAbsent(modelId, id -> new Entry(info));

        // EntityRenderer has already moved us to the entity's feet. Roll around the cube centre,
        // then let GeckoLib's preRender add its own half-block model offset.
        poseStack.pushPose();
        try {
            poseStack.translate(0.0D, 0.5D, 0.0D);
            poseStack.mulPose(rotation);
            poseStack.translate(0.0D, -0.5D, 0.0D);
            entry.renderer.render(poseStack, entry.animatable, bufferSource,
                    (RenderType) null, (VertexConsumer) null, light, partialTick);
        } catch (RuntimeException exception) {
            // A broken external model must not take down the whole renderer.
            if (FAILED.add(modelId)) {
                LOGGER.error("Unable to render GeckoLib model '{}'; skipping it until reload",
                        modelId, exception);
                Component message = Component.translatable(
                        "message.movinglightblock.model_broken",
                        GeckoModelManager.displayName(modelId), modelId)
                        .withStyle(ChatFormatting.RED);
                var player = Minecraft.getInstance().player;
                if (player != null) {
                    player.sendSystemMessage(message);
                }
            }
        } finally {
            poseStack.popPose();
        }
    }

    private static final class Entry {
        private final GeckoCubeAnimatable animatable;
        private final CubeRenderer renderer;

        private Entry(GeckoModelManager.ModelInfo info) {
            this.animatable = new GeckoCubeAnimatable(info.id());
            this.renderer = new CubeRenderer(info);
        }
    }

    private static final class GlowLayer extends GeoRenderLayer<GeckoCubeAnimatable> {
        private GlowLayer(CubeRenderer renderer) {
            super(renderer);
        }

        private RenderType glowRenderType(GeckoCubeAnimatable animatable) {
            ResourceLocation texture = getRenderer().getTextureLocation(animatable);
            return AutoGlowingTexture.getRenderType(texture);
        }

        @Override
        public void render(PoseStack poseStack, GeckoCubeAnimatable animatable, BakedGeoModel model,
                           RenderType renderType, MultiBufferSource bufferSource,
                           VertexConsumer buffer, float partialTick, int packedLight, int packedOverlay) {
            RenderType glowType = glowRenderType(animatable);
            if (glowType == null) {
                return;
            }
            getRenderer().reRender(model, poseStack, bufferSource, animatable, glowType,
                    bufferSource.getBuffer(glowType), partialTick, packedLight, packedOverlay, 0xFFFFFFFF);
        }
    }

    private static final class CubeRenderer extends GeoObjectRenderer<GeckoCubeAnimatable> {
        private final String glowBone;
        private boolean glowBonePresent;
        private boolean insideGlowBone;

        private CubeRenderer(GeckoModelManager.ModelInfo info) {
            super(new GeckoCubeModel(info.id()));
            float scale = info.scale() > 0.0F ? info.scale() : GeckoModelManager.DEFAULT_SCALE;
            withScale(scale);
            this.glowBone = info.glowBone() == null ? "" : info.glowBone();
            if (info.hasGlowMask()) {
                addRenderLayer(new GlowLayer(this));
            }
        }

        @Override
        public void preRender(PoseStack poseStack, GeckoCubeAnimatable animatable,
                              BakedGeoModel model, MultiBufferSource bufferSource,
                              VertexConsumer buffer, boolean isReRender, float partialTick,
                              int packedLight, int packedOverlay, int color) {
            if (!isReRender) {
                insideGlowBone = false;
                glowBonePresent = !glowBone.isBlank() && model.getBone(glowBone).isPresent();
            }
            super.preRender(poseStack, animatable, model, bufferSource, buffer,
                    isReRender, partialTick, packedLight, packedOverlay, color);
            // The base pass keeps GeckoLib's half-block offset; the glow pass must not apply it twice.
            if (isReRender) {
                poseStack.translate(-0.5F, -0.51F, -0.5F);
            }
        }

        @Override
        public void renderRecursively(PoseStack poseStack, GeckoCubeAnimatable animatable,
                                      GeoBone bone, RenderType renderType,
                                      MultiBufferSource bufferSource, VertexConsumer buffer,
                                      boolean isReRender, float partialTick, int packedLight,
                                      int packedOverlay, int color) {
            boolean isGlowBone = !glowBone.isBlank() && bone.getName().equals(glowBone);
            if (isReRender && glowBonePresent && !insideGlowBone && !isGlowBone) {
                return;
            }

            boolean previous = insideGlowBone;
            if (isGlowBone) {
                insideGlowBone = true;
            }
            super.renderRecursively(poseStack, animatable, bone, renderType, bufferSource,
                    buffer, isReRender, partialTick, packedLight, packedOverlay, color);
            insideGlowBone = previous;
        }
    }
}
