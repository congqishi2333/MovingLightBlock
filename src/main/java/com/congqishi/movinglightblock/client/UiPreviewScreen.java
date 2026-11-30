package com.congqishi.movinglightblock.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * In-game workbench for tuning the model picker layout with Minecraft's own renderer.
 *
 * <p>The file at {@code config/movinglightblock/ui-preview.json} is read whenever this screen
 * opens and can be reloaded without restarting. "Full preview" opens a real Minecraft Screen
 * using the current numbers and the in-game Screen.width / Screen.height.</p>
 */
public class UiPreviewScreen extends Screen {
    private static final String[] KEYS = {
            "topY", "minTopY", "rowHeight", "headingHeight",
            "buttonWidth", "buttonHeight", "pageButtonsOffset", "doneOffset",
            "contentGap", "modelCount", "geckoCount"
    };

    private static final int PANEL_WIDTH = 250;
    private static final int FIELD_WIDTH = 58;
    private static final int ROW_HEIGHT = 18;
    private static final int TOP = 44;
    private static final int FOOTER_HEIGHT = 48;

    private final Screen parent;
    private final LinkedHashMap<String, EditBox> fields = new LinkedHashMap<>();
    private final Map<AbstractWidget, List<Component>> tooltips = new HashMap<>();
    private final List<Button> footerButtons = new ArrayList<>();
    private UiPreviewConfig config;
    private int panelX;
    private int panelWidth;
    private int scroll;
    private int maxScroll;
    private int page;

    public UiPreviewScreen(Screen parent) {
        super(Component.translatable("gui.movinglightblock.ui_preview.title"));
        this.parent = parent;
        this.config = UiPreviewConfig.load();
    }

    @Override
    protected void init() {
        super.init();
        this.tooltips.clear();
        this.fields.clear();
        this.footerButtons.clear();

        this.panelX = 8;
        this.panelWidth = Math.min(PANEL_WIDTH, Math.max(180, this.width - 16));
        int fieldX = this.panelX + this.panelWidth - FIELD_WIDTH - 6;
        int contentBottom = this.height - FOOTER_HEIGHT - 6;
        this.maxScroll = Math.max(0, KEYS.length * ROW_HEIGHT - (contentBottom - TOP));
        this.scroll = Math.max(0, Math.min(this.maxScroll, this.scroll));

        for (int i = 0; i < KEYS.length; i++) {
            String key = KEYS[i];
            Component label = fieldLabel(key);
            EditBox box = new EditBox(this.font, fieldX, TOP - this.scroll + i * ROW_HEIGHT,
                    FIELD_WIDTH, 18, label);
            box.setValue(Integer.toString(valueOf(this.config, key)));
            box.setMaxLength(8);
            addRenderableWidget(box);
            this.fields.put(key, box);
            tip(box, label, Component.translatable(
                    "gui.movinglightblock.ui_preview.tooltip." + key));
        }

        int footerTop = this.height - FOOTER_HEIGHT;
        int gap = 6;
        int buttonWidth = (this.panelWidth - 12 - gap * 2) / 3;

        footer(Button.builder(Component.translatable("gui.movinglightblock.ui_preview.apply"),
                        button -> {
                            this.config = readConfig();
                            rebuildWidgets();
                            message("gui.movinglightblock.ui_preview.applied");
                        })
                .pos(this.panelX + 4, footerTop + 2)
                .size(buttonWidth, 20).build(),
                "gui.movinglightblock.ui_preview.tooltip.apply");

        footer(Button.builder(Component.translatable("gui.movinglightblock.ui_preview.full"),
                        button -> Minecraft.getInstance().setScreen(
                                new ModelSelectPreviewScreen(this, readConfig())))
                .pos(this.panelX + 4 + buttonWidth + gap, footerTop + 2)
                .size(buttonWidth, 20).build(),
                "gui.movinglightblock.ui_preview.tooltip.full");

        footer(Button.builder(Component.translatable("gui.movinglightblock.ui_preview.save"),
                        button -> {
                            this.config = readConfig();
                            UiPreviewConfig.save(this.config);
                            message("gui.movinglightblock.ui_preview.saved");
                        })
                .pos(this.panelX + 4 + (buttonWidth + gap) * 2, footerTop + 2)
                .size(buttonWidth, 20).build(),
                "gui.movinglightblock.ui_preview.tooltip.save");

        footer(Button.builder(Component.translatable("gui.movinglightblock.ui_preview.reload"),
                        button -> {
                            this.config = UiPreviewConfig.load();
                            setFieldsFromConfig();
                            message("gui.movinglightblock.ui_preview.reloaded");
                        })
                .pos(this.panelX + 4, footerTop + 24)
                .size(buttonWidth, 20).build(),
                "gui.movinglightblock.ui_preview.tooltip.reload");

        footer(Button.builder(Component.translatable("gui.movinglightblock.ui_preview.reset"),
                        button -> {
                            this.config = new UiPreviewConfig();
                            setFieldsFromConfig();
                            message("gui.movinglightblock.ui_preview.reset_done");
                        })
                .pos(this.panelX + 4 + buttonWidth + gap, footerTop + 24)
                .size(buttonWidth, 20).build(),
                "gui.movinglightblock.ui_preview.tooltip.reset");

        footer(Button.builder(CommonComponents.GUI_DONE, button -> onClose())
                .pos(this.panelX + 4 + (buttonWidth + gap) * 2, footerTop + 24)
                .size(buttonWidth, 20).build(),
                "gui.movinglightblock.ui_preview.back");
    }

    private void footer(Button button, String tooltipKey) {
        addRenderableWidget(button);
        this.footerButtons.add(button);
        tip(button, Component.translatable(tooltipKey));
    }

    private UiPreviewConfig readConfig() {
        UiPreviewConfig next = new UiPreviewConfig();
        for (String key : KEYS) {
            EditBox box = this.fields.get(key);
            int fallback = valueOf(this.config, key);
            int value = parse(box == null ? "" : box.getValue(), fallback);
            setValue(next, key, value);
        }
        next.geckoCount = Math.max(0, Math.min(next.geckoCount, next.modelCount));
        return next;
    }

    private void setFieldsFromConfig() {
        for (String key : KEYS) {
            EditBox box = this.fields.get(key);
            if (box != null) {
                box.setValue(Integer.toString(valueOf(this.config, key)));
            }
        }
    }

    private static Component fieldLabel(String key) {
        return Component.translatable("gui.movinglightblock.ui_preview.field." + key);
    }

    private static int parse(String text, int fallback) {
        try {
            return Integer.parseInt(text.trim());
        } catch (NumberFormatException ignored) {
            return fallback;
        }
    }

    private static int valueOf(UiPreviewConfig config, String key) {
        return switch (key) {
            case "topY" -> config.topY;
            case "minTopY" -> config.minTopY;
            case "rowHeight" -> config.rowHeight;
            case "headingHeight" -> config.headingHeight;
            case "buttonWidth" -> config.buttonWidth;
            case "buttonHeight" -> config.buttonHeight;
            case "pageButtonsOffset" -> config.pageButtonsOffset;
            case "doneOffset" -> config.doneOffset;
            case "contentGap" -> config.contentGap;
            case "modelCount" -> config.modelCount;
            case "geckoCount" -> config.geckoCount;
            default -> 0;
        };
    }

    private static void setValue(UiPreviewConfig config, String key, int value) {
        switch (key) {
            case "topY" -> config.topY = value;
            case "minTopY" -> config.minTopY = value;
            case "rowHeight" -> config.rowHeight = value;
            case "headingHeight" -> config.headingHeight = value;
            case "buttonWidth" -> config.buttonWidth = value;
            case "buttonHeight" -> config.buttonHeight = value;
            case "pageButtonsOffset" -> config.pageButtonsOffset = value;
            case "doneOffset" -> config.doneOffset = value;
            case "contentGap" -> config.contentGap = value;
            case "modelCount" -> config.modelCount = value;
            case "geckoCount" -> config.geckoCount = value;
            default -> {
            }
        }
    }

    private void tip(AbstractWidget widget, Component... lines) {
        this.tooltips.put(widget, List.of(lines));
    }

    private void showTooltip(List<Component> lines) {
        this.setTooltipForNextRenderPass(lines.stream().map(Component::getVisualOrderText).toList());
    }

    private static void message(String key) {
        if (Minecraft.getInstance().player != null) {
            Minecraft.getInstance().player.displayClientMessage(Component.translatable(key), true);
        }
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount,
                                 double verticalAmount) {
        if (this.maxScroll <= 0 || verticalAmount == 0.0D
                || mouseX < this.panelX || mouseX > this.panelX + this.panelWidth) {
            return super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
        }
        int previous = this.scroll;
        this.scroll = Math.max(0, Math.min(this.maxScroll,
                this.scroll - (int) Math.round(verticalAmount * ROW_HEIGHT)));
        if (this.scroll == previous) {
            return true;
        }
        int delta = previous - this.scroll;
        for (EditBox box : this.fields.values()) {
            box.setY(box.getY() + delta);
        }
        return true;
    }

    @Override
    protected void renderBlurredBackground(float partialTick) {
        // Debug values are easier to read against the plain screen background.
    }

    @Override
    public void render(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
        super.render(guiGraphics, mouseX, mouseY, partialTick);

        int footerTop = this.height - FOOTER_HEIGHT;
        guiGraphics.drawCenteredString(this.font, this.title, this.width / 2, 10, 0xFFFFFF);
        guiGraphics.fill(this.panelX, 28, this.panelX + this.panelWidth,
                footerTop - 4, 0xDD17171F);
        guiGraphics.fill(this.panelX, 28, this.panelX + this.panelWidth, 29, 0xFF3A3A46);

        for (String key : KEYS) {
            EditBox box = this.fields.get(key);
            if (box == null || box.getY() < 28 || box.getY() + 18 > footerTop - 4) {
                continue;
            }
            guiGraphics.drawString(this.font, fieldLabel(key), this.panelX + 4,
                    box.getY() + 4, 0xFFFFFF, false);
        }

        if (this.maxScroll > 0) {
            int barX = this.panelX + this.panelWidth - 4;
            int barBottom = footerTop - 4;
            int barHeight = barBottom - TOP;
            int thumb = Math.max(18, barHeight * barHeight / (this.maxScroll + barHeight));
            int thumbY = TOP + (barHeight - thumb) * this.scroll / this.maxScroll;
            guiGraphics.fill(barX, TOP, barX + 2, barBottom, 0x33000000);
            guiGraphics.fill(barX, thumbY, barX + 2, thumbY + thumb, 0xFFA0A0A8);
        }

        int statusX = this.panelX + this.panelWidth + 14;
        if (statusX + 220 < this.width) {
            int y = 44;
            guiGraphics.drawString(this.font,
                    Component.translatable("gui.movinglightblock.ui_preview.screen",
                            this.width, this.height), statusX, y, 0xFFB0C4FF, false);
            y += 14;
            guiGraphics.drawString(this.font,
                    Component.translatable("gui.movinglightblock.ui_preview.gui_scale",
                            Minecraft.getInstance().options.guiScale().get()),
                    statusX, y, 0xFFB0C4FF, false);
            y += 14;
            var window = Minecraft.getInstance().getWindow();
            guiGraphics.drawString(this.font,
                    Component.translatable("gui.movinglightblock.ui_preview.window",
                            window.getScreenWidth(), window.getScreenHeight()),
                    statusX, y, 0xFF808090, false);
            y += 22;

            ModelSelectPreviewScreen.Metrics metrics =
                    ModelSelectPreviewScreen.metrics(this.config, this.width, this.height, this.page);
            int overflow = 0;
            int modelX = (this.width - Math.max(1, this.config.buttonWidth)) / 2;
            for (ModelSelectPreviewScreen.Row row : metrics.rows()) {
                if (row.buttonY() < 0 || row.buttonY() + metrics.buttonHeight() > this.height) {
                    overflow++;
                }
            }
            guiGraphics.drawString(this.font,
                    Component.translatable("gui.movinglightblock.ui_preview.metrics",
                            metrics.perPage(), metrics.pages(), metrics.page() + 1,
                            metrics.lastBottom(), metrics.contentBottom(),
                            metrics.contentBottom() - metrics.lastBottom(), overflow),
                    statusX, y, overflow > 0 ? 0xFFFF5A5A : 0xFF9FE08A, false);
            y += 24;
            guiGraphics.drawString(this.font,
                    Component.translatable("gui.movinglightblock.ui_preview.note"),
                    statusX, y, 0xA0A0A8, false);
        }

        guiGraphics.fill(0, footerTop - 4, this.width, this.height, 0xFF121217);
        guiGraphics.fill(0, footerTop - 4, this.width, footerTop - 3, 0xFF3A3A42);
        for (Button button : this.footerButtons) {
            button.render(guiGraphics, mouseX, mouseY, partialTick);
        }

        for (GuiEventListener listener : this.children()) {
            if (listener instanceof AbstractWidget widget && widget.active && widget.isHovered()) {
                List<Component> lines = this.tooltips.get(widget);
                if (lines != null) {
                    showTooltip(lines);
                }
            }
        }
    }

    @Override
    public void onClose() {
        Minecraft.getInstance().setScreen(parent);
    }
}
