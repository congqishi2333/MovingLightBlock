package com.congqishi.movinglightblock.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Full-size model-picker preview.
 *
 * <p>Unlike the web helper, this screen is rendered by Minecraft itself. Every button is a real
 * vanilla {@link Button}, every label uses the vanilla font, and all positions come from this
 * screen's {@code width} / {@code height} in GUI-scaled pixels.</p>
 */
public class ModelSelectPreviewScreen extends Screen {
    private final Screen parent;
    private final UiPreviewConfig config;
    private final Map<AbstractWidget, List<Component>> tooltips = new HashMap<>();
    private int page;

    public ModelSelectPreviewScreen(Screen parent, UiPreviewConfig config) {
        super(Component.translatable("gui.movinglightblock.ui_preview.full_title"));
        this.parent = parent;
        this.config = config.copy();
    }

    @Override
    protected void init() {
        super.init();
        this.tooltips.clear();

        Metrics metrics = metrics(this.config, this.width, this.height, this.page);
        this.page = metrics.page();
        int x = (this.width - Math.max(1, this.config.buttonWidth)) / 2;
        int buttonHeight = metrics.buttonHeight();

        for (Row row : metrics.rows()) {
            Component label = Component.translatable(
                    "gui.movinglightblock.ui_preview.model", row.index() + 1);
            Button entry = Button.builder(label, button -> {
            }).pos(x, row.buttonY()).size(this.config.buttonWidth, buttonHeight).build();
            addRenderableWidget(entry);
            tip(entry, Component.translatable("gui.movinglightblock.ui_preview.tooltip.model",
                    row.index() + 1));
        }

        int pageY = this.height - nonNegative(this.config.pageButtonsOffset);
        int smallWidth = 60;
        int gap = 8;
        int total = smallWidth * 3 + gap * 2;
        int startX = (this.width - total) / 2;

        Button prev = Button.builder(Component.literal("<"), button -> {
            if (this.page > 0) {
                this.page--;
                rebuildWidgets();
            }
        }).pos(startX, pageY).size(smallWidth, buttonHeight).build();
        addRenderableWidget(prev);
        tip(prev, Component.translatable("gui.movinglightblock.tooltip.prev"));

        Button indicator = Button.builder(
                        Component.literal((this.page + 1) + "/" + metrics.pages()), button -> {
                        })
                .pos(startX + smallWidth + gap, pageY).size(smallWidth, buttonHeight).build();
        addRenderableWidget(indicator);
        tip(indicator, Component.translatable("gui.movinglightblock.tooltip.page"));

        Button next = Button.builder(Component.literal(">"), button -> {
            if (this.page + 1 < metrics.pages()) {
                this.page++;
                rebuildWidgets();
            }
        }).pos(startX + (smallWidth + gap) * 2, pageY)
                .size(smallWidth, buttonHeight).build();
        addRenderableWidget(next);
        tip(next, Component.translatable("gui.movinglightblock.tooltip.next"));

        Button back = Button.builder(CommonComponents.GUI_DONE, button -> onClose())
                .pos((this.width - 100) / 2, this.height - nonNegative(this.config.doneOffset))
                .size(100, buttonHeight).build();
        addRenderableWidget(back);
        tip(back, Component.translatable("gui.movinglightblock.ui_preview.back"));
    }

    /** Calculates the same layout the real model screen would use, with no widgets created. */
    public static Metrics metrics(UiPreviewConfig config, int screenWidth, int screenHeight, int page) {
        int stride = Math.max(1, config.rowHeight);
        int buttonHeight = Math.max(1, Math.min(config.buttonHeight, stride));
        int headingHeight = Math.max(0, config.headingHeight);
        int contentBottom = screenHeight - nonNegative(config.pageButtonsOffset)
                - nonNegative(config.contentGap);
        int topY = Math.min(config.topY,
                Math.max(config.minTopY, contentBottom - stride));
        boolean showHeadings = contentBottom - topY >= headingHeight + buttonHeight;

        int candidate = Math.max(1, (contentBottom - topY) / stride);
        int worst = worstBottom(config, candidate, stride, buttonHeight,
                headingHeight, contentBottom, topY, showHeadings);
        while (worst > contentBottom && candidate > 1) {
            candidate--;
            worst = worstBottom(config, candidate, stride, buttonHeight,
                    headingHeight, contentBottom, topY, showHeadings);
        }
        return measure(config, candidate, page, stride, buttonHeight,
                headingHeight, contentBottom, topY, showHeadings);
    }

    private static int worstBottom(UiPreviewConfig config, int size, int stride, int buttonHeight,
                                   int headingHeight, int contentBottom, int topY,
                                   boolean showHeadings) {
        int models = Math.max(0, config.modelCount);
        int pages = Math.max(1, (models + size - 1) / size);
        int maxBottom = 0;
        for (int pageIndex = 0; pageIndex < pages; pageIndex++) {
            maxBottom = Math.max(maxBottom, measure(config, size, pageIndex, stride,
                    buttonHeight, headingHeight, contentBottom, topY, showHeadings).lastBottom());
        }
        return maxBottom;
    }

    private static Metrics measure(UiPreviewConfig config, int size, int pageIndex, int stride,
                                   int buttonHeight, int headingHeight, int contentBottom,
                                   int topY, boolean showHeadings) {
        int models = Math.max(0, config.modelCount);
        int geckos = Math.max(0, Math.min(config.geckoCount, models));
        int pages = Math.max(1, (models + size - 1) / size);
        int safePage = Math.max(0, Math.min(pageIndex, pages - 1));
        int from = Math.min(safePage * size, models);
        int count = Math.min(size, models - from);
        List<Row> rows = new ArrayList<>(count);

        int y = topY;
        boolean presetsHeading = false;
        boolean geckoHeading = false;
        for (int i = 0; i < count; i++) {
            int index = from + i;
            String headingKey = null;
            int headingY = -1;

            if (showHeadings) {
                if (index == 0) {
                    headingKey = "gui.movinglightblock.ui_preview.group.default";
                    headingY = y;
                    y += headingHeight;
                } else if (index >= models - geckos && geckos > 0) {
                    if (!geckoHeading) {
                        headingKey = "gui.movinglightblock.ui_preview.group.gecko";
                        headingY = y;
                        y += headingHeight;
                        geckoHeading = true;
                    }
                } else if (!presetsHeading) {
                    headingKey = "gui.movinglightblock.ui_preview.group.presets";
                    headingY = y;
                    y += headingHeight;
                    presetsHeading = true;
                }
            }

            rows.add(new Row(index, y, headingKey, headingY));
            y += stride;
        }

        int lastBottom = rows.isEmpty()
                ? topY
                : rows.get(rows.size() - 1).buttonY() + buttonHeight;
        return new Metrics(size, pages, safePage, rows, lastBottom, buttonHeight,
                headingHeight, contentBottom, topY, showHeadings);
    }

    private static int nonNegative(int value) {
        return Math.max(0, value);
    }

    private void tip(AbstractWidget widget, Component... lines) {
        this.tooltips.put(widget, List.of(lines));
    }

    private void showTooltip(List<Component> lines) {
        this.setTooltipForNextRenderPass(lines.stream().map(Component::getVisualOrderText).toList());
    }

    @Override
    protected void renderBlurredBackground(float partialTick) {
        // Keep debug numbers and labels readable.
    }

    @Override
    public void render(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
        super.render(guiGraphics, mouseX, mouseY, partialTick);

        Metrics metrics = metrics(this.config, this.width, this.height, this.page);
        guiGraphics.drawCenteredString(this.font, this.title, this.width / 2, 10, 0xFFFFFF);
        guiGraphics.drawString(this.font, Component.translatable(
                        "gui.movinglightblock.ui_preview.screen", this.width, this.height),
                6, 6, 0xFFB0C4FF, false);
        guiGraphics.drawCenteredString(this.font,
                Component.translatable("gui.movinglightblock.ui_preview.hint"),
                this.width / 2, 24, 0xA0A0A8);

        int x = (this.width - Math.max(1, this.config.buttonWidth)) / 2;
        for (Row row : metrics.rows()) {
            if (row.headingKey() != null) {
                guiGraphics.drawString(this.font, Component.translatable(row.headingKey()),
                        x, row.headingY(), 0xFFD8A24A, false);
            }
        }

        int overflow = 0;
        for (Row row : metrics.rows()) {
            if (row.buttonY() < 0 || row.buttonY() + metrics.buttonHeight() > this.height) {
                outline(guiGraphics, x, row.buttonY(),
                        Math.max(1, this.config.buttonWidth), metrics.buttonHeight());
                overflow++;
            }
        }
        int pageY = this.height - nonNegative(this.config.pageButtonsOffset);
        int doneY = this.height - nonNegative(this.config.doneOffset);
        if (pageY < 0 || pageY + metrics.buttonHeight() > this.height) {
            overflow++;
        }
        if (doneY < 0 || doneY + metrics.buttonHeight() > this.height) {
            overflow++;
        }

        guiGraphics.drawString(this.font, Component.translatable(
                        "gui.movinglightblock.ui_preview.metrics",
                        metrics.perPage(), metrics.pages(), metrics.page() + 1,
                        metrics.lastBottom(), metrics.contentBottom(),
                        metrics.contentBottom() - metrics.lastBottom(), overflow),
                6, this.height - 38, overflow > 0 ? 0xFFFF5A5A : 0xFF9FE08A, false);

        for (GuiEventListener listener : this.children()) {
            if (listener instanceof AbstractWidget widget && widget.active && widget.isHovered()) {
                List<Component> lines = this.tooltips.get(widget);
                if (lines != null) {
                    showTooltip(lines);
                }
            }
        }
    }

    private static void outline(GuiGraphics graphics, int x, int y, int width, int height) {
        int color = 0xFFFF5A5A;
        graphics.fill(x, y, x + width, y + 1, color);
        graphics.fill(x, y + height - 1, x + width, y + height, color);
        graphics.fill(x, y, x + 1, y + height, color);
        graphics.fill(x + width - 1, y, x + width, y + height, color);
    }

    @Override
    public void onClose() {
        Minecraft.getInstance().setScreen(parent);
    }

    public record Row(int index, int buttonY, String headingKey, int headingY) {
    }

    public record Metrics(int perPage, int pages, int page, List<Row> rows, int lastBottom,
                          int buttonHeight, int headingHeight, int contentBottom, int topY,
                          boolean showHeadings) {
    }
}
