package com.congqishi.movinglightblock.client;

import com.congqishi.movinglightblock.MovingLightBlockMod;
import com.congqishi.movinglightblock.client.sound.SoundController;
import com.congqishi.movinglightblock.client.sound.SoundSettings;
import com.congqishi.movinglightblock.entity.RollingLightEntity;
import com.congqishi.movinglightblock.menu.RollingLightMenu;
import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.joml.Quaternionf;
import java.util.ArrayList;
import java.util.List;

/** GUI backed by the three mode-specific 176x166 textures supplied for this mod. */
public class RollingLightScreen extends AbstractContainerScreen<RollingLightMenu> {
    private static final ResourceLocation TEXTURE_CRAFTING = gui("rolling_light_crafting.png");
    private static final ResourceLocation TEXTURE_SMELTING = gui("rolling_light_smelting.png");
    private static final ResourceLocation TEXTURE_STORAGE = gui("rolling_light_storage.png");
    private static final ResourceLocation TEXTURE_EMPTY = gui("rolling_light_ui.png");

    private static ResourceLocation gui(String name) {
        return ResourceLocation.fromNamespaceAndPath(MovingLightBlockMod.MODID, "textures/gui/" + name);
    }

    /** Settings / change-model / sound icon positions painted into each mode's texture. */
    private static final int[][] BUTTON_POS = {
            {9, 64, 26, 65, 44, 65}, // no module
            {8, 64, 26, 63, 44, 63}, // crafting
            {9, 66, 26, 65, 44, 65}, // smelting
            {9, 64, 25, 63, 43, 64}  // storage
    };
    private static final int BUTTON_SIZE = 16;
    private static final float BASE_YAW = 0.7F;
    private static final float BASE_PITCH = 0.35F;
    private static final float LOOK_RADIUS = 32.0F;
    private static final float MAX_PITCH = 80.0F * Mth.DEG_TO_RAD;
    private static final float LOOK_SMOOTHING = 0.25F;

    private float lookYaw = BASE_YAW;
    private float lookPitch = BASE_PITCH;

    public RollingLightScreen(RollingLightMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        this.imageWidth = 176;
        this.imageHeight = 166;
        this.titleLabelX = 8;
        this.titleLabelY = 6;
        // The mode name is already painted into the artwork below the cube preview.
        this.inventoryLabelY = -1000;
    }

    private ResourceLocation backgroundTexture() {
        return switch (menu.getMode()) {
            case RollingLightMenu.MODE_CRAFTING -> TEXTURE_CRAFTING;
            case RollingLightMenu.MODE_SMELTING -> TEXTURE_SMELTING;
            case RollingLightMenu.MODE_STORAGE -> TEXTURE_STORAGE;
            default -> TEXTURE_EMPTY;
        };
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0) {
            int localX = (int) (mouseX - this.leftPos);
            int localY = (int) (mouseY - this.topPos);
            int mode = menu.getMode();
            if (mode < 0 || mode >= BUTTON_POS.length) {
                mode = RollingLightMenu.MODE_NONE;
            }
            int[] pos = BUTTON_POS[mode];
            if (hit(localX, localY, pos[0], pos[1])) {
                Minecraft.getInstance().setScreen(new SettingsScreen(this));
                return true;
            }
            if (hit(localX, localY, pos[2], pos[3])) {
                Minecraft.getInstance().setScreen(new ModelSelectScreen(this));
                return true;
            }
            if (hit(localX, localY, pos[4], pos[5])) {
                toggleMute();
                return true;
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    /** The sound icon is now a mute switch: barrier icon on top means muted. */
    private static void toggleMute() {
        SoundSettings settings = SoundSettings.get();
        settings.muted = !settings.muted;
        SoundSettings.save(settings);
        SoundController.onSettingsChanged();
    }

    private static boolean hit(int x, int y, int buttonX, int buttonY) {
        return x >= buttonX && x < buttonX + BUTTON_SIZE
                && y >= buttonY && y < buttonY + BUTTON_SIZE;
    }

    private void drawButtonHover(GuiGraphics guiGraphics, int x, int y) {
        int mode = menu.getMode();
        if (mode < 0 || mode >= BUTTON_POS.length) {
            mode = RollingLightMenu.MODE_NONE;
        }
        int[] pos = BUTTON_POS[mode];
        for (int i = 0; i < pos.length; i += 2) {
            if (hit(x, y, pos[i], pos[i + 1])) {
                guiGraphics.fill(pos[i], pos[i + 1], pos[i] + BUTTON_SIZE,
                        pos[i + 1] + BUTTON_SIZE, 0x22FFFFFF);
            }
        }
    }

    /** Painted directly onto the GUI, not as a widget, so it cannot swallow the icon click. */
    private void drawMuteIcon(GuiGraphics guiGraphics) {
        if (!SoundSettings.get().muted) {
            return;
        }
        int mode = menu.getMode();
        if (mode < 0 || mode >= BUTTON_POS.length) {
            mode = RollingLightMenu.MODE_NONE;
        }
        int[] pos = BUTTON_POS[mode];
        guiGraphics.renderItem(new ItemStack(Items.BARRIER), pos[4], pos[5]);
    }

    @Override
    protected void renderBg(GuiGraphics guiGraphics, float partialTick, int mouseX, int mouseY) {
        PoseStack pose = guiGraphics.pose();
        pose.pushPose();
        pose.translate(this.leftPos, this.topPos, 0.0F);

        guiGraphics.blit(backgroundTexture(), 0, 0, 0, 0, this.imageWidth, this.imageHeight,
                this.imageWidth, this.imageHeight);

        drawButtonHover(guiGraphics, mouseX - this.leftPos, mouseY - this.topPos);
        drawMuteIcon(guiGraphics);
        menu.updateSpecialSlots();
        drawProgress(guiGraphics);
        renderModel(guiGraphics, partialTick, mouseX, mouseY);

        pose.popPose();
    }

    private void drawProgress(GuiGraphics guiGraphics) {
        if (menu.getMode() != RollingLightMenu.MODE_SMELTING) {
            return;
        }
        int progress = menu.getSmeltProgress() * 22 / 200;
        if (progress > 0) {
            guiGraphics.fill(94, 48, 94 + progress, 52, 0xFFD8A24A);
        }
        int burn = menu.getBurnProgress() * 16 / 200;
        if (burn > 0) {
            guiGraphics.fill(70, 56 - burn, 85, 56, 0xFFE06A3A);
        }
    }

    /** Draws the tracked cube itself inside the black preview square of the artwork. */
    private void renderModel(GuiGraphics guiGraphics, float partialTick, int mouseX, int mouseY) {
        RollingLightEntity entity = menu.getEntity();
        if (entity == null || entity.isRemoved()) {
            return;
        }

        boolean crafting = menu.getMode() == RollingLightMenu.MODE_CRAFTING;
        float centerX = crafting ? 32.0F : 34.0F;
        float centerY = crafting ? 32.0F : 33.0F;

        int localX = mouseX - this.leftPos;
        int localY = mouseY - this.topPos;
        float dx = localX - centerX;
        float dy = localY - centerY;
        float targetYaw = BASE_YAW - (float) Math.atan2(dx, LOOK_RADIUS);
        float targetPitch = Mth.clamp(
                BASE_PITCH + (float) Math.atan2(dy, LOOK_RADIUS),
                -MAX_PITCH, MAX_PITCH);
        this.lookYaw = Mth.lerp(LOOK_SMOOTHING, this.lookYaw, targetYaw);
        this.lookPitch = Mth.lerp(LOOK_SMOOTHING, this.lookPitch, targetPitch);

        PoseStack pose = guiGraphics.pose();
        pose.pushPose();
        pose.translate(centerX, centerY, 50.0F);
        pose.scale(40.0F, 40.0F, -40.0F);
        // Rotate around the cube centre; centring must happen after the pose rotation.
        pose.mulPose(new Quaternionf().rotationY(this.lookYaw));
        pose.mulPose(new Quaternionf().rotationX(this.lookPitch));
        pose.translate(0.0F, -0.5F, 0.0F);

        Lighting.setupForEntityInInventory();
        EntityRenderDispatcher dispatcher = Minecraft.getInstance().getEntityRenderDispatcher();
        dispatcher.setRenderShadow(false);
        // Preview follows the installed torches; keep a little ambient light so the model
        // stays visible at zero instead of turning into a black square.
        int previewLight = Math.max(4, menu.getLightLevel()) << 4;
        RenderSystem.runAsFancy(() -> dispatcher.render(entity, 0.0D, 0.0D, 0.0D,
                0.0F, partialTick, pose, guiGraphics.bufferSource(), previewLight));
        guiGraphics.flush();
        dispatcher.setRenderShadow(true);
        Lighting.setupFor3DItems();
        pose.popPose();
    }

    @Override
    protected void renderLabels(GuiGraphics guiGraphics, int mouseX, int mouseY) {
        GuiText.drawHeading(guiGraphics, this.font, this.title,
                this.titleLabelX, this.titleLabelY, 0x404040, false);
    }

    @Override
    public void render(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
        super.render(guiGraphics, mouseX, mouseY, partialTick);
        // Custom icons/preview use the queue; item slots keep the vanilla chest-style tooltip.
        if (!drawCustomTooltip(mouseX, mouseY)) {
            super.renderTooltip(guiGraphics, mouseX, mouseY);
        }
    }

    /** 1.21.1 renders tooltips after render(), so queue them for the current frame here. */
    private void showTooltip(List<Component> lines) {
        this.setTooltipForNextRenderPass(lines.stream().map(Component::getVisualOrderText).toList());
    }

    /** Returns true when a custom hint was queued; false leaves the slot to vanilla item tooltips. */
    private boolean drawCustomTooltip(int mouseX, int mouseY) {
        int localX = mouseX - this.leftPos;
        int localY = mouseY - this.topPos;
        int mode = menu.getMode();
        if (mode < 0 || mode >= BUTTON_POS.length) {
            mode = RollingLightMenu.MODE_NONE;
        }
        int[] pos = BUTTON_POS[mode];

        // The three small icons are painted into the artwork, so they are not widgets.
        String[] icons = {"settings", "model", "sound"};
        for (int i = 0; i < icons.length; i++) {
            if (hit(localX, localY, pos[i * 2], pos[i * 2 + 1])) {
                if ("model".equals(icons[i])) {
                    return true;
                }
                if ("sound".equals(icons[i])) {
                    showTooltip(List.of(Component.translatable(SoundSettings.get().muted
                            ? "gui.movinglightblock.tooltip.sound.off"
                            : "gui.movinglightblock.tooltip.sound.on")));
                } else {
                    showTooltip(List.of(
                            Component.translatable("gui.movinglightblock.tooltip." + icons[i]),
                            Component.translatable("gui.movinglightblock.tooltip." + icons[i] + ".desc")));
                }
                return true;
            }
        }

        // A slot holding an item must behave exactly like a chest slot: show that item's tooltip.
        boolean slotHasItem = this.hoveredSlot != null && this.hoveredSlot.hasItem()
                && menu.getCarried().isEmpty();

        if (menu.isTorchSlot(this.hoveredSlot) && !slotHasItem) {
            showTooltip(List.of(Component.translatable(
                    "gui.movinglightblock.torch", menu.getLightLevel(), 15)));
            return true;
        }
        if (menu.isModuleSlot(this.hoveredSlot) && !slotHasItem) {
            List<Component> lines = new ArrayList<>();
            lines.add(Component.translatable("gui.movinglightblock.tooltip.module"));
            lines.add(Component.translatable("gui.movinglightblock.tooltip.module.desc"));
            if (menu.hasStoredItems()) {
                lines.add(Component.translatable("gui.movinglightblock.tooltip.module.lock"));
            }
            showTooltip(lines);
            return true;
        }

        return false;
    }
}
