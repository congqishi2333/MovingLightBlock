package com.congqishi.movinglightblock.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.CommonComponents;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Lets the player pick one of the model presets through fixed-size pages. */
public class ModelSelectScreen extends Screen {
    private static final int BUTTON_WIDTH = 220;
    private static final int BUTTON_HEIGHT = 20;
    private static final int ROW_GAP = 4;
    private static final int ROW_STRIDE = BUTTON_HEIGHT + ROW_GAP;
    private static final int HEADING_HEIGHT = 16;

    /** All positions below are in GUI-scaled pixels, the same unit as {@link Screen#height}. */
    private static final int HINT_Y = 30;
    private static final int HINT_LINE_HEIGHT = 12;
    private static final int TOP_Y = 66;
    private static final int MIN_TOP_Y = 52;
    private static final int PAGE_BUTTONS_Y_OFFSET = 50;
    private static final int DONE_Y_OFFSET = 26;
    private static final int CONTENT_GAP = 8;

    private final Screen parent;
    private final List<String> models;
    private final Map<AbstractWidget, List<Component>> tooltips = new HashMap<>();
    private final List<Integer> headingYs = new ArrayList<>();
    private final List<Component> headingTexts = new ArrayList<>();
    private int page;
    private int perPage = 1;
    private boolean pageInitialized;

    public ModelSelectScreen(Screen parent) {
        super(Component.translatable("gui.movinglightblock.model_title"));
        this.parent = parent;
        this.models = ModelManager.list();
    }

    @Override
    protected void init() {
        super.init();
        this.tooltips.clear();
        this.headingYs.clear();
        this.headingTexts.clear();

        // Use the in-game GUI height (this.height), never the monitor's physical resolution.
        int contentBottom = this.height - PAGE_BUTTONS_Y_OFFSET - CONTENT_GAP;
        int topY = Math.min(TOP_Y, Math.max(MIN_TOP_Y, contentBottom - ROW_STRIDE));
        boolean showHeadings = contentBottom - topY >= HEADING_HEIGHT + BUTTON_HEIGHT;
        int candidate = Math.max(1, (contentBottom - topY) / ROW_STRIDE);
        Layout layout = fitLayout(candidate, contentBottom, topY, showHeadings);
        this.perPage = layout.perPage();

        int pages = Math.max(1, (this.models.size() + this.perPage - 1) / this.perPage);
        if (!this.pageInitialized) {
            int activeIndex = this.models.indexOf(ModelManager.active());
            if (activeIndex > 0) {
                this.page = activeIndex / this.perPage;
            }
            this.pageInitialized = true;
        }
        this.page = Math.max(0, Math.min(this.page, pages - 1));
        layout = measure(this.perPage, this.page, topY, showHeadings);

        int x = (this.width - BUTTON_WIDTH) / 2;
        for (Item item : layout.items()) {
            if (item.headingKey() != null) {
                heading(x, item.headingY(), item.headingKey());
            }

            Component label = label(item.name());
            final String chosen = item.name();
            Button entry = Button.builder(label, button -> {
                ModelManager.select(chosen);
                Minecraft.getInstance().setScreen(parent);
            }).pos(x, item.buttonY()).size(BUTTON_WIDTH, BUTTON_HEIGHT).build();
            this.addRenderableWidget(entry);

            if (chosen.startsWith(GeckoModelManager.PREFIX)) {
                tip(entry,
                        Component.translatable("gui.movinglightblock.tooltip.model_entry", label),
                        Component.translatable("gui.movinglightblock.tooltip.model_entry.gecko.desc"));
            } else {
                tip(entry,
                        Component.translatable("gui.movinglightblock.tooltip.model_entry", chosen),
                        Component.translatable("gui.movinglightblock.tooltip.model_entry.desc"));
            }
        }

        int pageButtonsY = this.height - PAGE_BUTTONS_Y_OFFSET;
        int smallWidth = 60;
        int gap = 8;
        int total = smallWidth * 3 + gap * 2;
        int startX = (this.width - total) / 2;

        Button prev = Button.builder(Component.literal("<"), button -> {
            if (page > 0) {
                page--;
                rebuildWidgets();
            }
        }).pos(startX, pageButtonsY).size(smallWidth, BUTTON_HEIGHT).build();
        this.addRenderableWidget(prev);
        tip(prev, Component.translatable("gui.movinglightblock.tooltip.prev"));

        Button current = Button.builder(Component.literal((page + 1) + "/" + pages), button -> {
        }).pos(startX + smallWidth + gap, pageButtonsY).size(smallWidth, BUTTON_HEIGHT).build();
        this.addRenderableWidget(current);

        Button next = Button.builder(Component.literal(">"), button -> {
            if (page + 1 < pages) {
                page++;
                rebuildWidgets();
            }
        }).pos(startX + (smallWidth + gap) * 2, pageButtonsY).size(smallWidth, BUTTON_HEIGHT).build();
        this.addRenderableWidget(next);
        tip(next, Component.translatable("gui.movinglightblock.tooltip.next"));

        Button done = Button.builder(CommonComponents.GUI_DONE, button -> onClose())
                .pos((this.width - 100) / 2, this.height - DONE_Y_OFFSET)
                .size(100, BUTTON_HEIGHT).build();
        this.addRenderableWidget(done);
    }

    private Component label(String name) {
        Component label;
        if (ModelManager.DEFAULT.equals(name)) {
            label = Component.translatable("gui.movinglightblock.model_default");
        } else if (name.startsWith(GeckoModelManager.PREFIX)) {
            String id = name.substring(GeckoModelManager.PREFIX.length());
            label = Component.literal(withoutJson(GeckoModelManager.displayName(id)));
        } else {
            label = Component.literal(withoutJson(name));
        }
        if (name.equals(ModelManager.active())) {
            label = Component.literal("[ ").append(label).append(" ]");
        }
        return label;
    }

    /** Buttons show the preset name only, without the .json suffix. */
    private static String withoutJson(String name) {
        int end = name.length();
        return end >= 5 && name.regionMatches(true, end - 5, ".json", 0, 5)
                ? name.substring(0, end - 5)
                : name;
    }

    private Layout fitLayout(int startPerPage, int contentBottom, int topY, boolean showHeadings) {
        int candidate = Math.max(1, startPerPage);
        Layout layout = worstLayout(candidate, topY, showHeadings);
        while (layout.lastBottom() > contentBottom && candidate > 1) {
            candidate--;
            layout = worstLayout(candidate, topY, showHeadings);
        }
        return layout;
    }

    /**
     * Measures every possible page and returns the tallest one. Pages do not carry the same
     * number of group headings, so using the current page alone would change perPage when the
     * player turns a page (for example 1/3 followed by 2/2).
     */
    private Layout worstLayout(int size, int topY, boolean showHeadings) {
        int pages = Math.max(1, (models.size() + size - 1) / size);
        int maxBottom = 0;
        for (int pageIndex = 0; pageIndex < pages; pageIndex++) {
            maxBottom = Math.max(maxBottom, measure(size, pageIndex, topY, showHeadings).lastBottom());
        }
        return new Layout(size, List.of(), maxBottom);
    }

    /** Measures one page without creating widgets, including its group headings. */
    private Layout measure(int size, int pageIndex, int topY, boolean showHeadings) {
        int pages = Math.max(1, (models.size() + size - 1) / size);
        int safePage = Math.max(0, Math.min(pageIndex, pages - 1));
        int from = Math.min(safePage * size, models.size());
        int count = Math.min(size, models.size() - from);
        List<Item> items = new ArrayList<>(count);

        int y = topY;
        boolean presetsHeading = false;
        boolean geckoHeading = false;
        for (int i = 0; i < count; i++) {
            String name = models.get(from + i);
            String headingKey = null;
            int headingY = -1;

            if (showHeadings) {
                if (ModelManager.DEFAULT.equals(name)) {
                    headingKey = "gui.movinglightblock.model_group.default";
                    headingY = y;
                    y += HEADING_HEIGHT;
                } else if (name.startsWith(GeckoModelManager.PREFIX)) {
                    if (!geckoHeading) {
                        headingKey = "gui.movinglightblock.model_group.gecko";
                        headingY = y;
                        y += HEADING_HEIGHT;
                        geckoHeading = true;
                    }
                } else if (!presetsHeading) {
                    headingKey = "gui.movinglightblock.model_group.presets";
                    headingY = y;
                    y += HEADING_HEIGHT;
                    presetsHeading = true;
                }
            }

            items.add(new Item(name, y, headingKey, headingY));
            y += ROW_STRIDE;
        }
        return new Layout(size, items, y - ROW_GAP);
    }

    private void heading(int x, int y, String key) {
        this.headingYs.add(y);
        this.headingTexts.add(Component.translatable(key));
    }

    private void tip(AbstractWidget widget, Component... lines) {
        this.tooltips.put(widget, List.of(lines));
    }

    private void showTooltip(List<Component> lines) {
        this.setTooltipForNextRenderPass(lines.stream().map(Component::getVisualOrderText).toList());
    }

    @Override
    protected void renderBlurredBackground(float partialTick) {
        // Model names must stay sharp, so skip the world blur on this screen.
    }

    @Override
    public void render(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
        // Draw labels after Screen.render() so its background pass cannot cover them.
        super.render(guiGraphics, mouseX, mouseY, partialTick);
        GuiText.drawHeading(guiGraphics, this.font, this.title,
                this.width / 2, 16, 0xFFFFFF, true, true);
        guiGraphics.drawCenteredString(this.font,
                Component.translatable("gui.movinglightblock.model_hint.presets"),
                this.width / 2, HINT_Y, 0xA0A0A8);
        guiGraphics.drawCenteredString(this.font,
                Component.translatable("gui.movinglightblock.model_hint.gecko"),
                this.width / 2, HINT_Y + HINT_LINE_HEIGHT, 0xA0A0A8);
        for (int i = 0; i < headingYs.size(); i++) {
            GuiText.drawHeading(guiGraphics, this.font, headingTexts.get(i),
                    (this.width - BUTTON_WIDTH) / 2, headingYs.get(i), 0xFFFFFF, false);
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

    private record Item(String name, int buttonY, String headingKey, int headingY) {
    }

    private record Layout(int perPage, List<Item> items, int lastBottom) {
    }
}
