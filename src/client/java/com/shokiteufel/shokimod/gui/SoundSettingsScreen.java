package com.shokiteufel.shokimod.gui;

import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.util.AlertVolume;
import com.shokiteufel.shokimod.util.CustomSoundPlayer;
import com.shokiteufel.shokimod.util.SoundVolumes;
import com.shokiteufel.shokimod.util.TextCache;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.List;

/**
 * Sound Settings (Alerts): the volume of each file in the sound folder, individually.
 *
 * One line per file: name, slider from 0 to 100, a button for listening, a button for resetting. The volume belongs to the file
 * and applies wherever it is played (SoundVolumes, CustomSoundPlayer.play) - in addition to the Alert Volume and the volume of the rule.
 * Saving happens on closing.
 */
public class SoundSettingsScreen extends Screen {

    private static final int ROW_HEIGHT = 22;
    private static final int LIST_TOP = 56;
    private static final int SLIDER_WIDTH = 150;
    private static final int PLAY_WIDTH = 22;
    private static final int RESET_WIDTH = 40;
    private static final int GAP = 4;
    private static final int MAX_LABEL = 200;
    /** How narrow the name gets at most: The line below (buttons) needs a good 350 points and must not overlap */
    private static final int MIN_LABEL = 126;

    /** How often at most the folder is reread in the background, so that a file you put in shows up in the line at the top */
    private static final long NEU_LESEN_NANOS = 1_000_000_000L;

    private final Screen parent;
    private int page;

    /**
     * The files in the sound folder, read once and kept. availableSounds() opens the directory, filters and sorts on every
     * call - and the window asked for it several times in every frame (page count, counter, page). It is reread on every init() (rebuild,
     * "Rescan", "Reset") and after that at most once per second, because the folder can change from outside (the "Open folder" button
     * leads there).
     */
    private List<String> dateien = List.of();
    private long dateienGelesen;
    private boolean dateienDa;

    // The lines of the shown page: shortened names (measuring and shortening text width) and the color "differs from 100". Rebuilt when a
    // different file list, page, line count, name width or font applies; the colors additionally when a slider is moved.
    private List<String> seitenDateien = List.of();
    private String[] seitenNamen = new String[0];
    private boolean[] seitenGeaendert = new boolean[0];
    private List<String> seiteQuelle;
    private int seiteNummer = -1;
    private int seiteZeilen = -1;
    private int seiteBreite = -1;
    private Font seiteSchrift;

    // The lines at the top: built only when the number of files, the window width or the font changes
    private final FensterText.Gemerkt kopf = new FensterText.Gemerkt();
    private final FensterText.Gemerkt hinweis = new FensterText.Gemerkt();

    public SoundSettingsScreen(Screen parent) {
        super(Component.literal("Sound settings"));
        this.parent = parent;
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

    private int rowsPerPage() {
        return Math.max(1, (height - 70 - LIST_TOP) / ROW_HEIGHT);
    }

    private int pageCount() {
        return Math.max(1, (soundDateien().size() + rowsPerPage() - 1) / rowsPerPage());
    }

    /** How wide the file name gets; on a narrow window it shrinks, the rest of the line does not */
    private int labelWidth() {
        int rest = SLIDER_WIDTH + PLAY_WIDTH + RESET_WIDTH + 3 * GAP;
        return Math.max(MIN_LABEL, Math.min(MAX_LABEL, width - 40 - rest));
    }

    private int rowWidth() {
        return labelWidth() + GAP + SLIDER_WIDTH + GAP + PLAY_WIDTH + GAP + RESET_WIDTH;
    }

    private int left() {
        return width / 2 - rowWidth() / 2;
    }

    private List<String> pageFiles() {
        return seitenTeil(soundDateien());
    }

    /** The files of the shown page from a file list */
    private List<String> seitenTeil(List<String> files) {
        int from = Math.min(files.size(), page * rowsPerPage());
        int to = Math.min(files.size(), from + rowsPerPage());
        return files.subList(from, to);
    }

    /**
     * The lines of the shown page, ready for the frame: shortened name and color per file. It is only calculated when the file list, the
     * page, the line count, the width of the name or the font changes - not in every frame.
     */
    private void seiteAktualisieren() {
        List<String> quelle = soundDateien();
        int zeilen = rowsPerPage();
        int breite = labelWidth() - 4;
        if (quelle == seiteQuelle && page == seiteNummer && zeilen == seiteZeilen && breite == seiteBreite && font == seiteSchrift) {
            return;
        }
        List<String> teil = seitenTeil(quelle);
        String[] namen = new String[teil.size()];
        for (int i = 0; i < namen.length; i++) {
            namen[i] = fit(teil.get(i), breite);
        }
        seitenDateien = teil;
        seitenNamen = namen;
        seiteQuelle = quelle;
        seiteNummer = page;
        seiteZeilen = zeilen;
        seiteBreite = breite;
        seiteSchrift = font;
        geaendertAktualisieren();
    }

    /** Which files differ from 100 (written in yellow): read when the page is rebuilt and when a slider is moved, not in every frame */
    private void geaendertAktualisieren() {
        int n = seitenDateien.size();
        boolean[] g = seitenGeaendert.length == n ? seitenGeaendert : new boolean[n];
        for (int i = 0; i < n; i++) {
            g[i] = SoundVolumes.percent(seitenDateien.get(i)) < SoundVolumes.FULL;
        }
        seitenGeaendert = g;
    }

    /** The composed texts at the top: built only when the number of files, the width or the font changes */
    private void texteAktualisieren(int count, int room) {
        long schluessel = count * 100_000L + room;
        if (!kopf.gilt(schluessel, font)) {
            kopf.setze(schluessel, font, Component.literal(
                            fit(count + " file(s) in config/shokimod/sounds  ·  wav, mp3, ogg", room))
                    .withStyle(ChatFormatting.GRAY));
        }
        if (!hinweis.gilt(room, font)) {
            hinweis.setze(room, font, Component.literal(
                            fit("Counts wherever a file is used, on top of Alert Volume", room))
                    .withStyle(ChatFormatting.DARK_GRAY));
        }
    }

    @Override
    protected void init() {
        // Every rebuild (Rescan, Reset, window size) rereads the folder and the volumes
        dateienLesen();
        seiteQuelle = null;
        page = Math.min(page, pageCount() - 1);

        int left = left();
        List<String> files = pageFiles();
        for (int i = 0; i < files.size(); i++) {
            String file = files.get(i);
            int y = LIST_TOP + i * ROW_HEIGHT;
            int x = left + labelWidth() + GAP;

            addRenderableWidget(new FileSlider(x, y, file, this::geaendertAktualisieren));

            Button play = Button.builder(Component.literal("▶"), b ->
                    // How the file sounds as an alert: with the Alert Volume, rule at 100
                    CustomSoundPlayer.playAt(file, AlertVolume.factor() * SoundVolumes.factor(file),
                            CustomSoundPlayer.PREVIEW_CHANNEL)
            ).bounds(x + SLIDER_WIDTH + GAP, y, PLAY_WIDTH, 20).build();
            play.setTooltip(Tooltip.create(Component.literal("Hear it at this volume - with the Alert Volume, as a rule at 100")));
            addRenderableWidget(play);

            Button reset = Button.builder(Component.literal("Reset"), b -> {
                SoundVolumes.reset(file);
                rebuild();
            }).bounds(x + SLIDER_WIDTH + GAP + PLAY_WIDTH + GAP, y, RESET_WIDTH, 20).build();
            addRenderableWidget(reset);
        }

        int y = height - 30;
        int rowLeft = left;
        // On the left folder, reread, reset (228 wide together); on the right paging and done (118 together) - with the smallest
        // line width (MIN_LABEL) a good 100 points still remain between them
        addRenderableWidget(Button.builder(Component.literal("Open folder"), b ->
                com.mojang.blaze3d.Blaze3D.openPath(CustomSoundPlayer.SOUND_DIRECTORY)
        ).bounds(rowLeft, y, 90, 20).build());

        addRenderableWidget(Button.builder(Component.literal("Rescan"), b -> rebuild())
                .bounds(rowLeft + 94, y, 60, 20).build());

        addRenderableWidget(Button.builder(Component.literal("Reset all"), b -> {
            SoundVolumes.resetAll();
            rebuild();
        }).bounds(rowLeft + 158, y, 70, 20).build());

        int right = rowLeft + rowWidth();
        if (pageCount() > 1) {
            addRenderableWidget(Button.builder(Component.literal("◀"), b -> {
                page = (page - 1 + pageCount()) % pageCount();
                rebuild();
            }).bounds(right - 118, y, 20, 20).build());
            addRenderableWidget(Button.builder(Component.literal("▶"), b -> {
                page = (page + 1) % pageCount();
                rebuild();
            }).bounds(right - 94, y, 20, 20).build());
        }

        addRenderableWidget(Button.builder(Component.literal("Done"), b -> onClose())
                .bounds(right - 70, y, 70, 20).build());
    }

    private void rebuild() {
        clearWidgets();
        init();
    }

    /**
     * Shorten the file name to the width, with "…" at the end. The window holds on to the result (seiteAktualisieren, texteAktualisieren);
     * so it is only calculated for a new name or a new width. The first measurement goes through the cache, the step-by-step shortening
     * measures directly, so that the intermediate steps do not fill its table.
     */
    private String fit(String name, int maxWidth) {
        if (TextCache.breite(font, name) <= maxWidth) return name;
        String cut = name;
        while (cut.length() > 1 && font.width(cut + "…") > maxWidth) {
            cut = cut.substring(0, cut.length() - 1);
        }
        return cut + "…";
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        super.extractRenderState(graphics, mouseX, mouseY, partialTick);

        int centerX = width / 2;
        graphics.centeredText(font, this.title, centerX, 12, 0xFFFFFFFF);

        // File list, shortened names and the two lines at the top are ready and are only rebuilt when their sources change
        int count = soundDateien().size();
        texteAktualisieren(count, width - 20);
        graphics.centeredText(font, kopf.component(), centerX, 26, 0xFFAAAAAA);
        graphics.centeredText(font, hinweis.component(), centerX, 38, 0xFF808080);

        int left = left();
        seiteAktualisieren();
        String[] namen = seitenNamen;
        boolean[] geaendert = seitenGeaendert;
        for (int i = 0; i < namen.length; i++) {
            graphics.text(font, namen[i], left, LIST_TOP + i * ROW_HEIGHT + 6,
                    geaendert[i] ? 0xFFFFFF55 : 0xFFAAAAAA, false);
        }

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
        ModConfig.INSTANCE.saveNow();
        if (minecraft != null) minecraft.setScreenAndShow(parent);
    }

    /** Slider from 0 to 100 for one file; writes every movement into SoundVolumes */
    private static class FileSlider extends AbstractSliderButton {
        private final String file;
        /** Is called after every movement: the window's line remembers from it whether the file differs from 100 */
        private final Runnable danach;

        FileSlider(int x, int y, String file, Runnable danach) {
            super(x, y, SLIDER_WIDTH, 20, Component.empty(), SoundVolumes.percent(file) / 100.0);
            this.file = file;
            this.danach = danach;
            updateMessage();
        }

        private int percent() {
            return (int) Math.round(value * 100.0);
        }

        @Override
        protected void updateMessage() {
            int percent = percent();
            setMessage(Component.literal(percent == 0 ? "Muted" : percent + "%"));
        }

        @Override
        protected void applyValue() {
            SoundVolumes.set(file, percent());
            if (danach != null) danach.run();
        }
    }
}
