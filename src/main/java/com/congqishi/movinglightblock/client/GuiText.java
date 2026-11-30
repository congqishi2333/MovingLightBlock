package com.congqishi.movinglightblock.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

/** Shared heading renderer: one size larger and bold, without changing widget text. */
public final class GuiText {
    private static final float HEADING_SCALE = 1.15F;

    private GuiText() {
    }

    public static void drawHeading(GuiGraphics graphics, Font font, Component text,
                                   int x, int y, int color, boolean centered) {
        drawHeading(graphics, font, text, x, y, color, centered, false);
    }

    public static void drawHeading(GuiGraphics graphics, Font font, Component text,
                                   int x, int y, int color, boolean centered, boolean shadow) {
        Component styled = text.copy().withStyle(ChatFormatting.BOLD);
        int width = font.width(styled);

        PoseStack pose = graphics.pose();
        pose.pushPose();
        pose.translate(x, y, 0.0F);
        pose.scale(HEADING_SCALE, HEADING_SCALE, 1.0F);
        graphics.drawString(font, styled, centered ? -width / 2 : 0, 0, color, shadow);
        pose.popPose();
    }
}
