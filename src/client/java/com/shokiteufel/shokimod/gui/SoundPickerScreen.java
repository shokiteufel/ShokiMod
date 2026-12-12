package com.shokiteufel.shokimod.gui;

import com.shokiteufel.shokimod.util.CustomSoundPlayer;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Selection of your own sound file.
 *
 * Shows the whole folder at once instead of cycling through it - from a handful of
 * files on, that is the only way that still stays clear. A click selects
 * and plays right away, so that you do not have to guess which file is which.
 */
public class SoundPickerScreen extends Screen {

    private static final int ROW_HEIGHT = 22;
    private static final int COLUMNS = 2;
    private static final int COLUMN_WIDTH = 210;
    private static final int LIST_TOP = 52;

    private final Screen parent;
    /** Where the current file name comes from and where the choice goes */
    private final Supplier<String> current;
    private final Consumer<String> apply;
    private final float volume;
    private int page;

    /** How often at most the folder is reread in the background, so that a file you put in shows up in the line at the top */
    private static final long NEU_LESEN_NANOS = 1_000_000_000L;
    /**
     * The files in the sound folder, read once and kept. availableSounds() opens the directory, filters and sorts on every
     * call - and the window asked for it several times in every frame (page count, counter). It is reread on every init() (rebuild, "Rescan")
     * and after that at most once per second, because the folder can change from outside (the "Open folder" button leads there).
     */
    private List<String> dateien = List.of();
    private long dateienGelesen;
    private boolean dateienDa;
    /** "3 file(s) in ..." - rebuilt only when the number of files changes */
    private final FensterText.Gemerkt anzahl = new FensterText.Gemerkt();

    public SoundPickerScreen(Screen parent, Supplier<String> current, Consumer<String> apply,
                             float volume) {
        super(Component.literal("Sound file"));
        this.parent = parent;
        this.current = current;
        this.apply = apply;
        this.volume = volume;
    }

    /** Read the folder now. If the content stays the same, the same list object stays too, so that nothing is rebuilt for no reason */
    private void dateienLesen() {
        List<String> neu = CustomSoundPlayer.availableSounds();
        if (!dateienDa || !neu.equals(dateien)) dateien = neu;
        dateienGelesen = System.nanoTime();
        dateienDa = true;
    }

    private List<String> soundDateien() {
        if (!dateienDa || System.nanoTime() - dateienGelesen > NEU_LESEN_NANOS) dateienLesen();
        return dateien;
    }

    /** The counter at the top: built only when the number of files changes */
    private void texteAktualisieren(int count) {
        if (!anzahl.gilt(count)) {
            anzahl.setze(count, Component.literal(count + " file(s) in config/shokimod/sounds  ·  wav, mp3, ogg")
                    .withStyle(ChatFormatting.DARK_GRAY));
        }
    }

    private int rowsPerPage() {
        return Math.max(1, (height - 70 - LIST_TOP) / ROW_HEIGHT);
    }

    private int perPage() {
        return rowsPerPage() * COLUMNS;
    }

    private int pageCount() {
        return Math.max(1, (soundDateien().size() + perPage() - 1) / perPage());
    }

    @Override
    protected void init() {
        // Every rebuild - also "Rescan" - rereads the folder
        dateienLesen();
        page = Math.min(page, pageCount() - 1);

        List<String> files = soundDateien();
        int gridWidth = COLUMNS * (COLUMN_WIDTH + 4) - 4;
        int left = width / 2 - gridWidth / 2;
        int start = page * perPage();

        for (int i = 0; i < perPage() && start + i < files.size(); i++) {
            String file = files.get(start + i);
            int x = left + (i % COLUMNS) * (COLUMN_WIDTH + 4);
            int y = LIST_TOP + (i / COLUMNS) * ROW_HEIGHT;

            Button button = Button.builder(fileLabel(file), b -> {
                apply.accept(file);
                CustomSoundPlayer.play(file, volume, CustomSoundPlayer.PREVIEW_CHANNEL);
                rebuild();
            }).bounds(x, y, COLUMN_WIDTH, 20).build();
            button.setTooltip(Tooltip.create(Component.literal("Click to pick and hear it")));
            addRenderableWidget(button);
        }

        int y = height - 30;
        addRenderableWidget(Button.builder(Component.literal("No sound"), button -> {
            apply.accept("");
            rebuild();
        }).bounds(left, y, 90, 20).build());

        addRenderableWidget(Button.builder(Component.literal("Open folder"), button ->
                com.mojang.blaze3d.Blaze3D.openPath(CustomSoundPlayer.SOUND_DIRECTORY)
        ).bounds(left + 94, y, 100, 20).build());

        addRenderableWidget(Button.builder(Component.literal("Rescan"), button -> rebuild())
                .bounds(left + 198, y, 80, 20).build());

        if (pageCount() > 1) {
            addRenderableWidget(Button.builder(Component.literal("◀"), button -> {
                page = (page - 1 + pageCount()) % pageCount();
                rebuild();
            }).bounds(left + gridWidth - 138, y, 20, 20).build());
            addRenderableWidget(Button.builder(Component.literal("▶"), button -> {
                page = (page + 1) % pageCount();
                rebuild();
            }).bounds(left + gridWidth - 114, y, 20, 20).build());
        }

        addRenderableWidget(Button.builder(Component.literal("Done"), button -> onClose())
                .bounds(left + gridWidth - 90, y, 90, 20).build());
    }

    private Component fileLabel(String file) {
        boolean selected = file.equalsIgnoreCase(current.get());
        Component name = Component.literal(file)
                .withStyle(selected ? ChatFormatting.GREEN : ChatFormatting.GRAY);
        return selected ? Component.literal("✔ ").withStyle(ChatFormatting.GREEN).append(name) : name;
    }

    private void rebuild() {
        clearWidgets();
        init();
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        super.extractRenderState(graphics, mouseX, mouseY, partialTick);

        int centerX = width / 2;
        graphics.centeredText(font, this.title, centerX, 14, 0xFFFFFFFF);

        // The file list and the counter are ready (the folder is not read in every frame); fixed texts come from the cache
        int count = soundDateien().size();
        texteAktualisieren(count);
        graphics.centeredText(font, anzahl.component(), centerX, 28, 0xFF808080);

        if (count == 0) {
            graphics.centeredText(font, FensterText.grau("Folder is empty - put a file in, then press Rescan"),
                    centerX, LIST_TOP + 14, 0xFFAAAAAA);
        }

        if (pageCount() > 1) {
            graphics.centeredText(font, FensterText.seite(page, pageCount()), centerX, height - 46, 0xFFAAAAAA);
        }
    }

    @Override
    public void onClose() {
        if (minecraft != null) minecraft.setScreenAndShow(parent);
    }
}
