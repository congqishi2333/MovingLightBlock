package com.congqishi.movinglightblock.client;

import com.congqishi.movinglightblock.MovingLightBlockMod;
import com.congqishi.movinglightblock.entity.RollingLightEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.core.BlockPos;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.model.data.ModelData;
import org.joml.AxisAngle4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Renders the summoned cube in one of two ways:
 *
 * <ol>
 *   <li><b>Default model</b> - the ordinary block model
 *       {@code movinglightblock:moving_light_visual}, drawn with the vanilla block pipeline.
 *       Its rolling behaviour comes from {@link RollingConfig}, i.e. the resource pack file
 *       {@code assets/movinglightblock/rolling.json}. This is the only model using the code in
 *       this class.</li>
 *   <li><b>Coloured face model</b> - the single shipped GeckoLib model; handed off to
 *       {@link GeckoCubeRenderer}. The rotation is still computed here so both models roll
 *       identically.</li>
 * </ol>
 *
 * <p>Nothing in this class loads external code. Model JSON, textures and rolling settings are
 * plain data read through Minecraft's resource manager.</p>
 */
public class RollingLightRenderer extends EntityRenderer<RollingLightEntity> {
    /** Texture reported to the entity renderer; the actual block model is rendered below. */
    private static final ResourceLocation TEXTURE =
            ResourceLocation.fromNamespaceAndPath(MovingLightBlockMod.MODID, "textures/block/moving_light.png");

    /** Vanilla block-model dispatcher used by the default model path. */
    private final BlockRenderDispatcher blockRenderer;
    /** Hidden visual block state whose model/texture the default path draws. */
    private final BlockState renderState;
    /** Per-entity rolling state; keyed by UUID so cubes never share a rotation. */
    private final Map<UUID, RollState> states = new HashMap<>();

    /** Cached resource manager and parsed rolling.json for the default model. */
    private ResourceManager lastManager;
    private RollingConfig rollingConfig;
    private long lastConfigLoadNanos = System.nanoTime();
    /** Cache invalidators for changing the model selection or reloading resources. */
    private int lastModelRevision = ModelManager.revision();
    private String lastActiveModel = ModelManager.active();

    public RollingLightRenderer(EntityRendererProvider.Context context) {
        super(context);
        this.blockRenderer = context.getBlockRenderDispatcher();
        this.renderState = MovingLightBlockMod.VISUAL_LIGHT.get().defaultBlockState();
        this.shadowRadius = 0.0F;
        this.lastManager = context.getResourceManager();
        this.rollingConfig = ModelManager.load(this.lastManager);
    }

    @Override
    public void render(RollingLightEntity entity, float entityYaw, float partialTick,
                       PoseStack poseStack, MultiBufferSource bufferSource, int packedLight) {
        ResourceManager manager = Minecraft.getInstance().getResourceManager();
        boolean managerChanged = manager != this.lastManager;
        int modelRevision = ModelManager.revision();
        boolean modelChanged = modelRevision != this.lastModelRevision;
        String activeModel = ModelManager.active();
        boolean selectionChanged = !activeModel.equals(this.lastActiveModel);
        long now = System.nanoTime();
        // Reload rolling.json when resource packs, model selection or the in-game picker
        // changes. ResourceManager.reload() can keep the same instance, so poll every 0.5s.
        if (managerChanged || modelChanged || selectionChanged
                || now - this.lastConfigLoadNanos > 500_000_000L) {
            this.lastManager = manager;
            this.lastModelRevision = modelRevision;
            this.lastActiveModel = activeModel;
            this.rollingConfig = ModelManager.load(manager);
            this.lastConfigLoadNanos = now;
            if (managerChanged || modelChanged || selectionChanged) {
                this.states.clear();
                GeckoCubeRenderer.invalidate();
            }
        }

        // EntityRenderer handles custom-name nameplates, including the vanilla "show while
        // the crosshair targets it" rule. Our render override must call it explicitly.
        super.render(entity, entityYaw, partialTick, poseStack, bufferSource, packedLight);

        Quaternionf rotation = updateRotation(entity, partialTick);

        // Use the real light at the cube's position. Rendering with a fixed full-bright value
        // made the cube look lit even when its hidden block emitted zero light.
        int worldLight = LevelRenderer.getLightColor(entity.level(),
                BlockPos.containing(entity.getX(), entity.getY(), entity.getZ()));

        // Only the shipped coloured-face model takes this branch. It still receives the same
        // world light and rolling rotation; GeckoLib handles its geometry and idle animation.
        if (activeModel.startsWith(GeckoModelManager.PREFIX)) {
            String id = activeModel.substring(GeckoModelManager.PREFIX.length());
            if (GeckoModelManager.has(id)) {
                GeckoCubeRenderer.render(id, entity, poseStack, bufferSource,
                        worldLight, partialTick, rotation);
                return;
            }
        }

        // Default model path: vanilla block model from the hidden visual block state.
        // origin -> cube centre [+0.5y] -> apply rolling rotation -> model lower corner
        poseStack.pushPose();
        // The block model is defined from its lower corner, while the entity origin is at the
        // feet, so move to the cube centre, rotate there, then move back to that corner.
        poseStack.translate(0.0D, 0.5D, 0.0D);
        poseStack.mulPose(rotation);
        poseStack.translate(-0.5D, -0.5D, -0.5D);
        // Solid render type: the cube is opaque. NO_OVERLAY removes damage/fire overlays and
        // ModelData.EMPTY means there is no block-entity state to pass into the model.
        this.blockRenderer.renderSingleBlock(
                this.renderState,
                poseStack,
                bufferSource,
                worldLight,
                OverlayTexture.NO_OVERLAY,
                ModelData.EMPTY,
                RenderType.solid());

        poseStack.popPose();
    }

    private Quaternionf updateRotation(RollingLightEntity entity, float partialTick) {
        if (entity.isRemoved()) {
            this.states.remove(entity.getUUID());
            return new Quaternionf();
        }

        RollState state = this.states.computeIfAbsent(entity.getUUID(), id -> new RollState());
        boolean animate = entity.isAnimationEnabled() && this.rollingConfig.enabled;

        long frameNs = Minecraft.getInstance().getFrameTimeNs();
        float deltaSeconds = frameNs > 0L
                ? Math.min(frameNs / 1_000_000_000.0F, 0.1F)
                : 1.0F / 60.0F;

        if (!animate) {
            state.rotation.identity();
            state.velocity.zero();
            state.initialized = false;
            return state.rotation;
        }

        double x = Mth.lerp(partialTick, entity.xOld, entity.getX());
        double y = Mth.lerp(partialTick, entity.yOld, entity.getY());
        double z = Mth.lerp(partialTick, entity.zOld, entity.getZ());

        if (state.initialized) {
            // Smooth the travelled velocity instead of applying each tick's position jump
            // directly. At a steady speed this converges to the exact rolling rate, while
            // changes between server ticks are eased out instead of looking like pauses.
            Vector3f instant = new Vector3f(
                    (float) ((x - state.lastX) / deltaSeconds),
                    (float) ((y - state.lastY) / deltaSeconds),
                    (float) ((z - state.lastZ) / deltaSeconds));
            float alpha = 1.0F - (float) Math.exp(-deltaSeconds / 0.05F);
            state.velocity.lerp(instant, alpha);

            double dx = state.velocity.x * deltaSeconds;
            double dy = state.velocity.y * deltaSeconds;
            double dz = state.velocity.z * deltaSeconds;
            double horizontal = Math.hypot(dx, dz);
            double factor = this.rollingConfig.degreesPerBlock * this.rollingConfig.speed;

            Vector3f axis = null;
            double degrees = 0.0D;
            switch (this.rollingConfig.axis) {
                case AUTO -> {
                    if (horizontal > 1.0E-5D) {
                        axis = new Vector3f((float) dz, 0.0F, (float) -dx).normalize();
                        degrees = horizontal * factor;
                    }
                }
                case X -> {
                    if (Math.abs(dz) > 1.0E-5D) {
                        axis = new Vector3f(1.0F, 0.0F, 0.0F);
                        degrees = dz * factor;
                    }
                }
                case Y -> {
                    if (horizontal > 1.0E-5D) {
                        axis = new Vector3f(0.0F, 1.0F, 0.0F);
                        degrees = horizontal * factor;
                    }
                }
                case Z -> {
                    if (Math.abs(dx) > 1.0E-5D) {
                        axis = new Vector3f(0.0F, 0.0F, 1.0F);
                        degrees = -dx * factor;
                    }
                }
                case FREE -> {
                    // A custom axis rolls by the actual distance travelled, not just one component.
                    double travel = Math.sqrt(dx * dx + dy * dy + dz * dz);
                    if (travel > 1.0E-5D) {
                        axis = this.rollingConfig.freeAxis;
                        degrees = travel * factor;
                    }
                }
                case EULER -> {
                    // Three-axis rotation in JOML's XYZ order, scaled by travelled distance.
                    Vector3f euler = this.rollingConfig.eulerDegrees;
                    double travel = Math.sqrt(dx * dx + dy * dy + dz * dz);
                    if (travel > 1.0E-5D
                            && euler.x * euler.x + euler.y * euler.y + euler.z * euler.z > 1.0E-6F) {
                        double spin = travel * factor;
                        state.rotation.premul(new Quaternionf().rotationXYZ(
                                (float) Math.toRadians(euler.x * spin),
                                (float) Math.toRadians(euler.y * spin),
                                (float) Math.toRadians(euler.z * spin)));
                    }
                }
                case NONE -> {
                    // Handled by "enabled" above; kept explicit for exhaustiveness.
                }
            }

            if (axis != null && Math.abs(degrees) > 1.0E-4D) {
                state.rotation.premul(new Quaternionf(
                        new AxisAngle4f((float) Math.toRadians(degrees), axis)));
            }
        } else {
            // First render has no previous interpolated position yet.
            state.velocity.zero();
        }

        state.lastX = x;
        state.lastY = y;
        state.lastZ = z;
        state.initialized = true;
        return state.rotation;
    }

    @Override
    public ResourceLocation getTextureLocation(RollingLightEntity entity) {
        return TEXTURE;
    }

    private static final class RollState {
        private final Quaternionf rotation = new Quaternionf();
        /** Smoothed travel speed in blocks per second, used to ease tick-sized motion steps. */
        private final Vector3f velocity = new Vector3f();
        private double lastX;
        private double lastY;
        private double lastZ;
        private boolean initialized;
    }
}
