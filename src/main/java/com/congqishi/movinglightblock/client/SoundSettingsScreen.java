package com.congqishi.movinglightblock.client;

import com.congqishi.movinglightblock.client.sound.SoundController;
import com.congqishi.movinglightblock.client.sound.SoundSettings;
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

/** Edits the four JSON-backed sound phases. Opening this screen creates the sound folder. */
public class SoundSettingsScreen extends Screen {
    private static final int ROW_HEIGHT = 34;
    private static final int FIELD_WIDTH = 92;
    private static final int CLEAR_WIDTH = 28;
    private static final int NUMBER_WIDTH = 44;
    private static final int BUTTON_HEIGHT = 20;
    private static final int START_Y = 52;
    /** Three full-width characters, so the longest phase name never touches the file button. */
    private static final int TEXT_SHIFT = 36;

    private final Screen parent;
    private final SoundSettings working;
    private final Map<SoundSettings.Phase, Button> files = new EnumMap<>(SoundSettings.Phase.class);
    private final Map<SoundSettings.Phase, EditBox> volumes = new EnumMap<>(SoundSettings.Phase.class);
    private final Map<SoundSettings.Phase, EditBox> speeds = new EnumMap<>(SoundSettings.Phase.class);
    private final Map<AbstractWidget, List<Component>> tooltips = new HashMap<>();

    public SoundSettingsScreen(Screen parent) {
        super(Component.translatable("gui.movinglightblock.sound_title"));
        this.parent = parent;
        SoundSettings.ensureCreated();
        SoundSettings current = SoundSettings.get();
        this.working = new SoundSettings();
        this.working.summon = current.summon.copy();
        this.working.land = current.land.copy();
        this.working.move = current.move.copy();
        this.working.idle = current.idle.copy();
    }

    @Override
    protected void init() {
        super.init();
        this.tooltips.clear();
        int center = this.width / 2;
        int left = center - 125;

        for (int i = 0; i < SoundSettings.Phase.values().length; i++) {
            SoundSettings.Phase phase = SoundSettings.Phase.values()[i];
            int y = START_Y + i * ROW_HEIGHT;
            SoundSettings.Entry entry = working.entry(phase);

            Button file = Button.builder(
                            Component.translatable("gui.movinglightblock.sound_choose_file"),
                            button -> chooseFile(phase))
                    .pos(left + 62, y).size(FIELD_WIDTH, BUTTON_HEIGHT).build();
            addRenderableWidget(file);
            files.put(phase, file);
            fileTip(file, entry.file);

            Button clear = Button.builder(
                            Component.translatable("gui.movinglightblock.sound_clear"),
                            button -> {
                                working.entry(phase).file = "";
                                fileTip(file, "");
                            })
                    .pos(left + 62 + FIELD_WIDTH + 2, y).size(CLEAR_WIDTH, BUTTON_HEIGHT).build();
            addRenderableWidget(clear);
            tip(clear, "gui.movinglightblock.tooltip.sound_clear.desc");

            EditBox volume = new EditBox(this.font, left + 186, y, NUMBER_WIDTH, BUTTON_HEIGHT,
                    Component.translatable("gui.movinglightblock.sound_volume"));
            volume.setValue(Float.toString(entry.volume));
            volume.setMaxLength(8);
            addRenderableWidget(volume);
            volumes.put(phase, volume);
            tip(volume, "gui.movinglightblock.tooltip.sound_volume.desc");

            EditBox speed = new EditBox(this.font, left + 236, y, NUMBER_WIDTH, BUTTON_HEIGHT,
                    Component.translatable("gui.movinglightblock.sound_speed"));
            speed.setValue(Float.toString(entry.speed));
            speed.setMaxLength(8);
            addRenderableWidget(speed);
            speeds.put(phase, speed);
            tip(speed, "gui.movinglightblock.tooltip.sound_speed.desc");
        }

        int footerY = Math.min(this.height - 26,
                START_Y + SoundSettings.Phase.values().length * ROW_HEIGHT + 20);
        int small = 76;
        int start = (this.width - (2 * small + 6)) / 2;

        Button save = Button.builder(
                        Component.translatable("gui.movinglightblock.sound_save"), button -> save())
                .pos(start, footerY).size(small, BUTTON_HEIGHT).build();
        this.addRenderableWidget(save);
        tip(save, "gui.movinglightblock.tooltip.sound_save.desc");

        Button done = Button.builder(CommonComponents.GUI_DONE, button -> onClose())
                .pos(start + small + 6, footerY).size(small, BUTTON_HEIGHT).build();
        this.addRenderableWidget(done);
        tip(done, "gui.movinglightblock.tooltip.done");
    }

    /** Opens a native-style file dialog rooted at config/movinglightblock/sounds. */
    private void chooseFile(SoundSettings.Phase phase) {
        SwingUtilities.invokeLater(() -> {
            try {
                JFileChooser chooser = new JFileChooser(SoundSettings.directory().toFile());
                chooser.setDialogTitle(Component.translatable(
                        "gui.movinglightblock.sound_choose_file").getString());
                chooser.setFileFilter(new FileNameExtensionFilter("OGG", "ogg"));
                chooser.setAcceptAllFileFilterUsed(false);
                if (chooser.showOpenDialog(null) == JFileChooser.APPROVE_OPTION) {
                    String name = chooser.getSelectedFile().getName();
                    Minecraft.getInstance().execute(() -> {
                        if (Minecraft.getInstance().screen != this) {
                            return;
                        }
                        working.entry(phase).file = name;
                        fileTip(files.get(phase), name);
                    });
                } else if (!SoundSettings.hasSoundFiles()) {
                    // The player opened an empty folder and closed it again: tell them where
                    // sounds must go instead of silently keeping the old setting.
                    Minecraft.getInstance().execute(() ->
                            message("message.movinglightblock.sound_no_files"));
                }
            } catch (Exception ignored) {
                Minecraft.getInstance().execute(() ->
                        message("message.movinglightblock.sound_picker_failed"));
            }
        });
    }

    private void fileTip(Button button, String name) {
        Component current = name == null || name.isBlank()
                ? Component.translatable("gui.movinglightblock.sound_none")
                : Component.literal(name);
        List<Component> lines = new ArrayList<>();
        lines.add(Component.translatable("gui.movinglightblock.tooltip.sound_choose_file.desc"));
        lines.add(Component.translatable("gui.movinglightblock.tooltip.sound_choose_file.current", current));
        this.tooltips.put(button, lines);
    }

    private void tip(AbstractWidget widget, String... keys) {
        List<Component> lines = new ArrayList<>();
        for (String key : keys) {
            lines.add(Component.translatable(key));
        }
        this.tooltips.put(widget, lines);
    }

    private void showTooltip(List<Component> lines) {
        this.setTooltipForNextRenderPass(lines.stream().map(Component::getVisualOrderText).toList());
    }

    private void save() {
        for (SoundSettings.Phase phase : SoundSettings.Phase.values()) {
            SoundSettings.Entry entry = working.entry(phase);
            entry.volume = parseNumber(volumes.get(phase).getValue(), entry.volume,
                    SoundSettings.MIN_VOLUME, SoundSettings.MAX_VOLUME);
            entry.speed = parseNumber(speeds.get(phase).getValue(), entry.speed,
                    SoundSettings.MIN_SPEED, SoundSettings.MAX_SPEED);
        }
        SoundSettings.save(working);
        SoundController.onSettingsChanged();
        message("message.movinglightblock.sound_saved");
    }

    private static float parseNumber(String text, float fallback, float min, float max) {
        try {
            float value = Float.parseFloat(text.trim());
            return Math.max(min, Math.min(max, value));
        } catch (NumberFormatException ignored) {
            return fallback;
        }
    }

    private static void message(String key) {
        if (Minecraft.getInstance().player != null) {
            Minecraft.getInstance().player.displayClientMessage(Component.translatable(key), true);
        }
    }

    @Override
    protected void renderBlurredBackground(float partialTick) {
        // Keep the sound descriptions readable without a blurred world behind them.
    }

    @Override
    public void render(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
        // Screen.render() paints the background; draw text afterwards so nothing covers it.
        super.render(guiGraphics, mouseX, mouseY, partialTick);
        guiGraphics.drawCenteredString(this.font, this.title, this.width / 2, 12, 0xFFFFFF);

        int center = this.width / 2;
        int left = center - 125;
        int textX = Math.max(4, left - TEXT_SHIFT);

        guiGraphics.drawString(this.font,
                Component.translatable("gui.movinglightblock.sound_group.phases"),
                textX, 24, 0xFFD8A24A, false);
        guiGraphics.drawString(this.font,
                Component.translatable("gui.movinglightblock.sound_file"), left + 62, 38, 0xA0A0A8, false);
        guiGraphics.drawString(this.font,
                Component.translatable("gui.movinglightblock.sound_volume"), left + 186, 38, 0xA0A0A8, false);
        guiGraphics.drawString(this.font,
                Component.translatable("gui.movinglightblock.sound_speed"), left + 236, 38, 0xA0A0A8, false);

        for (int i = 0; i < SoundSettings.Phase.values().length; i++) {
            SoundSettings.Phase phase = SoundSettings.Phase.values()[i];
            int y = START_Y + i * ROW_HEIGHT;
            String key = "gui.movinglightblock.sound_phase." + phase.key();
            guiGraphics.drawString(this.font, Component.translatable(key),
                    textX, y + 2, 0xFFFFFF, false);
            guiGraphics.drawString(this.font, Component.translatable(key + ".desc"),
                    textX, y + 15, 0xA0A0A8, false);
        }
        guiGraphics.drawString(this.font,
                Component.translatable("gui.movinglightblock.sound_hint"),
                textX, Math.min(this.height - 42, START_Y
                        + SoundSettings.Phase.values().length * ROW_HEIGHT + 6), 0xA0A0A8, false);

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
