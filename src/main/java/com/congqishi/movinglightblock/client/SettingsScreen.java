package com.congqishi.movinglightblock.client;

import com.congqishi.movinglightblock.Config;
import com.congqishi.movinglightblock.client.sound.SoundController;
import com.congqishi.movinglightblock.client.sound.SoundSettings;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;

import javax.swing.JFileChooser;
import javax.swing.SwingUtilities;
import javax.swing.filechooser.FileNameExtensionFilter;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Direct, grouped edit screen for the mod's common config and its sound presets.
 *
 * <p>Opening it lands on the actual toggles and number fields; there is no intermediate
 * "select a config file" screen. Options are split into titled sections, and every control
 * explains itself through a hover tooltip instead of duplicated text under the title.</p>
 */
public class SettingsScreen extends Screen {
    private static final int CONTENT_WIDTH = 430;
    private static final int CONTROL_OFFSET = 252;
    private static final int CONTROL_WIDTH = 168;
    private static final int CONTROL_HEIGHT = 20;
    private static final int HEADING_HEIGHT = 22;
    private static final int ROW_HEIGHT = 42;
    private static final int TOP = 34;
    private static final int FOOTER_MARGIN = 26;
    /** Rows must end at least this far above the screen bottom, leaving a gap before the footer. */
    private static final int BOTTOM = FOOTER_MARGIN + 4;
    private static final int FOOTER_HEIGHT = 20;
    private static final int FILE_BUTTON_WIDTH = 116;
    private static final int CLEAR_BUTTON_WIDTH = 44;
    private static final int TEXT_INDENT_CHARS = 3;

    private final Screen parent;
    private final List<Row> rows = new ArrayList<>();
    private final Map<String, Object> working = new HashMap<>();
    private final Map<String, Object> originals = new HashMap<>();
    private final Map<AbstractWidget, List<Component>> tooltips = new HashMap<>();
    private final Map<SoundSettings.Phase, Button> soundFiles = new EnumMap<>(SoundSettings.Phase.class);
    private final Map<SoundSettings.Phase, EditBox> soundVolumes = new EnumMap<>(SoundSettings.Phase.class);
    private final Map<SoundSettings.Phase, EditBox> soundSpeeds = new EnumMap<>(SoundSettings.Phase.class);
    private final SoundSettings sound;
    private final SoundSettings originalSound;
    private Button saveButton;
    private Button doneButton;
    private int scroll;
    private int maxScroll;

    public SettingsScreen(Screen parent) {
        super(Component.translatable("gui.movinglightblock.settings_title"));
        this.parent = parent;

        remember("enabled", Config.ENABLED.get());
        remember("animation", Config.ANIMATION.get());
        remember("passThroughWalls", Config.PASS_THROUGH_WALLS.get());
        remember("retractKey", Config.RETRACT_KEY.get());
        remember("lightLevel", Config.LIGHT_LEVEL.get());
        remember("yOffset", Config.Y_OFFSET.get());
        remember("followDistance", Config.FOLLOW_DISTANCE.get());
        remember("stopDistance", Config.STOP_DISTANCE.get());
        remember("chaseSpeed", Config.CHASE_SPEED.get());
        remember("teleportDistance", Config.TELEPORT_DISTANCE.get());

        heading("gui.movinglightblock.settings.section.basic");
        bool("enabled");
        bool("animation");
        bool("passThroughWalls");

        heading("gui.movinglightblock.settings.section.control");
        text("retractKey");
        integer("lightLevel");

        heading("gui.movinglightblock.settings.section.follow");
        integer("yOffset");
        decimal("followDistance");
        decimal("stopDistance");
        decimal("chaseSpeed");
        decimal("teleportDistance");

        this.sound = SoundSettings.get().copy();
        this.originalSound = sound.copy();
        heading("gui.movinglightblock.settings.section.sound");
        for (SoundSettings.Phase phase : SoundSettings.Phase.values()) {
            heading("gui.movinglightblock.sound_phase." + phase.key());
            addSound(Kind.SOUND_FILE, phase,
                    Component.translatable("gui.movinglightblock.sound_file"),
                    Component.translatable("gui.movinglightblock.tooltip.sound_choose_file.desc"));
            addSound(Kind.SOUND_VOLUME, phase,
                    Component.translatable("gui.movinglightblock.sound_volume"),
                    Component.translatable("gui.movinglightblock.tooltip.sound_volume.desc"));
            addSound(Kind.SOUND_SPEED, phase,
                    Component.translatable("gui.movinglightblock.sound_speed"),
                    Component.translatable("gui.movinglightblock.tooltip.sound_speed.desc"));
        }
    }

    private void remember(String key, Object value) {
        this.working.put(key, value);
        this.originals.put(key, value);
    }

    private void heading(String key) {
        this.rows.add(new Row(Kind.HEADING, key, Component.translatable(key), Component.empty()));
    }

    private void bool(String key) {
        add(Kind.BOOLEAN, key);
    }

    private void integer(String key) {
        add(Kind.INTEGER, key);
    }

    private void decimal(String key) {
        add(Kind.DECIMAL, key);
    }

    private void text(String key) {
        add(Kind.TEXT, key);
    }

    private void add(Kind kind, String key) {
        String translation = "movinglightblock.configuration." + key;
        this.rows.add(new Row(kind, key,
                Component.translatable(translation),
                Component.translatable(translation + ".tooltip")));
    }

    private void addSound(Kind kind, SoundSettings.Phase phase, Component label, Component description) {
        this.rows.add(new Row(kind, phase, label, description));
    }

    @Override
    protected void init() {
        super.init();
        this.tooltips.clear();

        int contentHeight = 6;
        for (Row row : rows) {
            contentHeight += row.kind == Kind.HEADING ? HEADING_HEIGHT : ROW_HEIGHT;
        }
        this.maxScroll = Math.max(0, contentHeight - (height - TOP - BOTTOM));
        this.scroll = Math.max(0, Math.min(this.maxScroll, this.scroll));

        int left = (width - CONTENT_WIDTH) / 2;
        int y = TOP - scroll;
        for (Row row : rows) {
            row.baseY = y;
            y += row.kind == Kind.HEADING ? HEADING_HEIGHT : ROW_HEIGHT;
            if (row.kind == Kind.HEADING) {
                continue;
            }
            if (row.kind == Kind.SOUND_FILE) {
                Button choose = Button.builder(
                                Component.translatable("gui.movinglightblock.sound_choose_file"),
                                button -> chooseFile(row.phase))
                        .pos(left + CONTROL_OFFSET, row.baseY + 4)
                        .size(FILE_BUTTON_WIDTH, CONTROL_HEIGHT).build();
                addRenderableWidget(choose);
                row.widget = choose;
                soundFiles.put(row.phase, choose);
                fileTip(choose, sound.entry(row.phase).file);

                Button clear = Button.builder(
                                Component.translatable("gui.movinglightblock.sound_clear"),
                                button -> {
                                    sound.entry(row.phase).file = "";
                                    fileTip(choose, "");
                                })
                        .pos(left + CONTROL_OFFSET + FILE_BUTTON_WIDTH + 4, row.baseY + 4)
                        .size(CLEAR_BUTTON_WIDTH, CONTROL_HEIGHT).build();
                addRenderableWidget(clear);
                row.secondWidget = clear;
                tip(clear, Component.translatable("gui.movinglightblock.tooltip.sound_clear.desc"));
                continue;
            }

            AbstractWidget widget;
            if (row.kind == Kind.BOOLEAN) {
                widget = Button.builder(toggleLabel(row.key), button -> {
                    boolean next = !Boolean.TRUE.equals(working.get(row.key));
                    working.put(row.key, next);
                    button.setMessage(toggleLabel(row.key));
                }).pos(left + CONTROL_OFFSET, row.baseY + 4).size(CONTROL_WIDTH, CONTROL_HEIGHT).build();
            } else {
                EditBox box = new EditBox(this.font, left + CONTROL_OFFSET, row.baseY + 4,
                        CONTROL_WIDTH, CONTROL_HEIGHT, row.label);
                box.setValue(initialValue(row));
                box.setMaxLength(48);
                widget = box;
                if (row.kind == Kind.SOUND_VOLUME) {
                    soundVolumes.put(row.phase, box);
                } else if (row.kind == Kind.SOUND_SPEED) {
                    soundSpeeds.put(row.phase, box);
                }
            }
            row.widget = widget;
            addRenderableWidget(widget);
            tip(widget, row.label, row.description);
        }
        updateRowVisibility();

        int footerY = height - FOOTER_MARGIN;
        this.saveButton = Button.builder(
                        Component.translatable("gui.movinglightblock.settings_save"), button -> save())
                .pos(left, footerY).size(120, FOOTER_HEIGHT).build();
        addRenderableWidget(this.saveButton);
        tip(this.saveButton, Component.translatable("gui.movinglightblock.tooltip.settings_save.desc"));

        this.doneButton = Button.builder(CommonComponents.GUI_DONE, button -> onClose())
                .pos(left + CONTENT_WIDTH - 100, footerY).size(100, FOOTER_HEIGHT).build();
        addRenderableWidget(this.doneButton);
        tip(this.doneButton, Component.translatable("gui.movinglightblock.tooltip.done"));
    }

    private String initialValue(Row row) {
        return switch (row.kind) {
            case SOUND_VOLUME -> Float.toString(sound.entry(row.phase).volume);
            case SOUND_SPEED -> Float.toString(sound.entry(row.phase).speed);
            default -> String.valueOf(working.get(row.key));
        };
    }

    /** Opens the sound picker; closing it without a choice silently clears that phase. */
    private void chooseFile(SoundSettings.Phase phase) {
        SwingUtilities.invokeLater(() -> {
            try {
                JFileChooser chooser = new JFileChooser(SoundSettings.directory().toFile());
                chooser.setDialogTitle(Component.translatable(
                        "gui.movinglightblock.sound_choose_file").getString());
                chooser.setFileFilter(new FileNameExtensionFilter("OGG", "ogg"));
                chooser.setAcceptAllFileFilterUsed(false);
                String name = chooser.showOpenDialog(null) == JFileChooser.APPROVE_OPTION
                        ? chooser.getSelectedFile().getName() : "";
                Minecraft.getInstance().execute(() -> {
                    if (Minecraft.getInstance().screen != this) {
                        return;
                    }
                    sound.entry(phase).file = name;
                    fileTip(soundFiles.get(phase), name);
                });
            } catch (Exception ignored) {
                // An unusable picker simply leaves the phase with no sound; no chat spam.
            }
        });
    }

    private void fileTip(Button button, String name) {
        Component current = name == null || name.isBlank()
                ? Component.translatable("gui.movinglightblock.sound_none")
                : Component.literal(name);
        tip(button,
                Component.translatable("gui.movinglightblock.tooltip.sound_choose_file.desc"),
                Component.translatable("gui.movinglightblock.tooltip.sound_choose_file.current", current));
    }

    private int contentBottom() {
        return height - BOTTOM;
    }

    private static int rowHeight(Row row) {
        return row.kind == Kind.HEADING ? HEADING_HEIGHT : ROW_HEIGHT;
    }

    /** Hide controls that are not fully inside the scrolling viewport. */
    private void updateRowVisibility() {
        int bottom = contentBottom();
        for (Row row : rows) {
            boolean visible = row.baseY >= TOP && row.baseY + rowHeight(row) <= bottom;
            if (row.widget != null) {
                row.widget.visible = visible;
            }
            if (row.secondWidget != null) {
                row.secondWidget.visible = visible;
            }
        }
    }

    private Component toggleLabel(String key) {
        return Boolean.TRUE.equals(working.get(key))
                ? Component.translatable("gui.movinglightblock.settings_on").withStyle(ChatFormatting.GREEN)
                : Component.translatable("gui.movinglightblock.settings_off").withStyle(ChatFormatting.RED);
    }

    private void tip(AbstractWidget widget, Component... lines) {
        this.tooltips.put(widget, List.of(lines));
    }

    private void showTooltip(List<Component> lines) {
        this.setTooltipForNextRenderPass(lines.stream().map(Component::getVisualOrderText).toList());
    }

    private void save() {
        boolean invalid = false;
        for (Row row : rows) {
            if (row.widget instanceof EditBox box) {
                String text = box.getValue().trim();
                try {
                    switch (row.kind) {
                        case INTEGER -> working.put(row.key, clampInt(text, row.key));
                        case DECIMAL -> working.put(row.key, clampDouble(text, row.key));
                        case TEXT -> {
                            if (!text.isEmpty()) {
                                working.put(row.key, text);
                            }
                        }
                        case SOUND_VOLUME, SOUND_SPEED -> {
                        }
                        default -> {
                        }
                    }
                } catch (NumberFormatException ignored) {
                    working.put(row.key, originals.get(row.key));
                    invalid = true;
                }
            }
        }

        Config.ENABLED.set((Boolean) working.get("enabled"));
        Config.ANIMATION.set((Boolean) working.get("animation"));
        Config.PASS_THROUGH_WALLS.set((Boolean) working.get("passThroughWalls"));
        Config.RETRACT_KEY.set((String) working.get("retractKey"));
        Config.LIGHT_LEVEL.set((Integer) working.get("lightLevel"));
        Config.Y_OFFSET.set((Integer) working.get("yOffset"));
        Config.FOLLOW_DISTANCE.set((Double) working.get("followDistance"));
        Config.STOP_DISTANCE.set((Double) working.get("stopDistance"));
        Config.CHASE_SPEED.set((Double) working.get("chaseSpeed"));
        Config.TELEPORT_DISTANCE.set((Double) working.get("teleportDistance"));
        Config.SPEC.save();

        for (SoundSettings.Phase phase : SoundSettings.Phase.values()) {
            SoundSettings.Entry entry = sound.entry(phase);
            SoundSettings.Entry original = originalSound.entry(phase);
            entry.volume = parseSoundNumber(soundVolumes.get(phase).getValue(), original.volume,
                    SoundSettings.MIN_VOLUME, SoundSettings.MAX_VOLUME);
            entry.speed = parseSoundNumber(soundSpeeds.get(phase).getValue(), original.speed,
                    SoundSettings.MIN_SPEED, SoundSettings.MAX_SPEED);
        }
        if (!soundEquals(sound, originalSound)) {
            SoundSettings.save(sound);
            SoundController.onSettingsChanged();
        }

        message(invalid ? "message.movinglightblock.settings_invalid"
                : "message.movinglightblock.settings_saved");
        onClose();
    }

    private static float parseSoundNumber(String text, float fallback, float min, float max) {
        try {
            return Math.max(min, Math.min(max, Float.parseFloat(text.trim())));
        } catch (NumberFormatException ignored) {
            return fallback;
        }
    }

    private static boolean soundEquals(SoundSettings a, SoundSettings b) {
        if (a.muted != b.muted) {
            return false;
        }
        for (SoundSettings.Phase phase : SoundSettings.Phase.values()) {
            SoundSettings.Entry x = a.entry(phase);
            SoundSettings.Entry y = b.entry(phase);
            if (!x.file.equals(y.file) || Float.compare(x.volume, y.volume) != 0
                    || Float.compare(x.speed, y.speed) != 0) {
                return false;
            }
        }
        return true;
    }

    private static int clampInt(String text, String key) {
        int value = Integer.parseInt(text);
        return switch (key) {
            case "lightLevel" -> Math.max(0, Math.min(15, value));
            case "yOffset" -> Math.max(-2, Math.min(3, value));
            default -> value;
        };
    }

    private static double clampDouble(String text, String key) {
        double value = Double.parseDouble(text);
        return switch (key) {
            case "followDistance" -> Math.max(1.0D, Math.min(16.0D, value));
            case "stopDistance" -> Math.max(0.5D, Math.min(16.0D, value));
            case "chaseSpeed" -> Math.max(0.1D, Math.min(20.0D, value));
            case "teleportDistance" -> Math.max(4.0D, Math.min(128.0D, value));
            default -> value;
        };
    }

    private static void message(String key) {
        if (Minecraft.getInstance().player != null) {
            Minecraft.getInstance().player.displayClientMessage(Component.translatable(key), true);
        }
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        if (maxScroll <= 0 || verticalAmount == 0.0D) {
            return super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
        }
        int previous = scroll;
        scroll = Math.max(0, Math.min(maxScroll, scroll - (int) Math.round(verticalAmount * 24.0D)));
        if (scroll == previous) {
            return true;
        }
        int delta = previous - scroll;
        for (Row row : rows) {
            row.baseY += delta;
            if (row.widget != null) {
                row.widget.setY(row.widget.getY() + delta);
            }
            if (row.secondWidget != null) {
                row.secondWidget.setY(row.secondWidget.getY() + delta);
            }
        }
        updateRowVisibility();
        return true;
    }

    @Override
    protected void renderBlurredBackground(float partialTick) {
        // No world blur: it reduces the contrast of the setting controls.
    }

    @Override
    public void render(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
        // Screen.render() already paints the background. Drawing our text after it keeps
        // the background pass from ending up on top of the labels.
        super.render(guiGraphics, mouseX, mouseY, partialTick);
        int bottom = contentBottom();
        int textIndent = this.font.width("中") * TEXT_INDENT_CHARS;
        GuiText.drawHeading(guiGraphics, this.font, this.title,
                this.width / 2 + textIndent, 12, 0xFFFFFF, true, true);

        int left = (width - CONTENT_WIDTH) / 2;
        for (Row row : rows) {
            int rowHeight = rowHeight(row);
            if (row.baseY < TOP || row.baseY + rowHeight > bottom) {
                continue;
            }
            int textX = left + textIndent;
            if (row.kind == Kind.HEADING) {
                GuiText.drawHeading(guiGraphics, this.font, row.label,
                        textX, row.baseY + 3, 0xFFFFFF, false);
                continue;
            }
            guiGraphics.drawString(this.font, row.label, textX, row.baseY + 2, 0xFFFFFF, false);
        }

        if (maxScroll > 0) {
            int barX = left + CONTENT_WIDTH - 4;
            int barHeight = bottom - TOP;
            int thumb = Math.max(18, barHeight * barHeight / (maxScroll + barHeight));
            int thumbY = TOP + (barHeight - thumb) * scroll / maxScroll;
            guiGraphics.fill(barX, TOP, barX + 2, TOP + barHeight, 0x33000000);
            guiGraphics.fill(barX, thumbY, barX + 2, thumbY + thumb, 0xFFA0A0A8);
        }

        // The footer buttons stay in place while the rows scroll. Mask everything below
        // that row, then redraw the buttons on top so no row can show through them.
        int footerY = height - FOOTER_MARGIN;
        guiGraphics.fill(0, footerY, this.width, this.height, 0xFF121217);
        guiGraphics.fill(0, footerY, this.width, footerY + 1, 0xFF3A3A42);
        if (this.saveButton != null) {
            this.saveButton.render(guiGraphics, mouseX, mouseY, partialTick);
        }
        if (this.doneButton != null) {
            this.doneButton.render(guiGraphics, mouseX, mouseY, partialTick);
        }

        for (GuiEventListener listener : this.children()) {
            if (listener instanceof AbstractWidget widget && widget.active && widget.visible
                    && widget.isHovered()) {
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

    private enum Kind {
        HEADING, BOOLEAN, INTEGER, DECIMAL, TEXT, SOUND_FILE, SOUND_VOLUME, SOUND_SPEED
    }

    private static final class Row {
        final Kind kind;
        final String key;
        final SoundSettings.Phase phase;
        final Component label;
        final Component description;
        int baseY;
        AbstractWidget widget;
        AbstractWidget secondWidget;

        Row(Kind kind, String key, Component label, Component description) {
            this.kind = kind;
            this.key = key;
            this.phase = null;
            this.label = label;
            this.description = description;
        }

        Row(Kind kind, SoundSettings.Phase phase, Component label, Component description) {
            this.kind = kind;
            this.key = phase.key();
            this.phase = phase;
            this.label = label;
            this.description = description;
        }
    }
}
