package com.shokiteufel.shokimod.gui;

import com.shokiteufel.shokimod.data.MineshaftRule;
import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.scanner.MineshaftState;
import com.shokiteufel.shokimod.util.MineshaftCorpses;

import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * From when the corpse markers of a mineshaft appear - individually for each layout.
 *
 * One line per layout, with three buttons in it: from how many corpses on, and whether Umber and
 * Tungsten count too. No typing, no empty fields - click until the number fits.
 * "off" means: this layout always shows its spots.
 *
 * Vanguard is not listed. It only exists in one layout, and there it is not a
 * criterion but the reason to go there in the first place.
 *
 * The idea comes from the SkyblockCollectionTracker (LGPL-2.1), which shows its routes only in
 * shafts with enough Lapis corpses. There the threshold is fixed; here it is
 * set per layout, because a Tungsten shaft is good for other things than a
 * Peridot shaft, and the player knows better than the mod what is worth it.
 */
public class MineshaftRuleScreen extends Screen {

    private static final int ROW_HEIGHT = 24;
    private static final int NAME_WIDTH = 110;
    private static final int COUNT_WIDTH = 82;
    private static final int TOGGLE_WIDTH = 92;
    private static final int GAP = 4;
    private static final int LIST_TOP = 62;
    /** No shaft has more than four corpses; after that the number starts again at "off" */
    private static final int MAX_MIN = MineshaftRule.MAX;

    private final Screen parent;
    private int page;

    public MineshaftRuleScreen(Screen parent) {
        super(Component.literal("Mineshaft"));
        this.parent = parent;
    }

    private static ModConfig.MineshaftCategory cfg() {
        return ModConfig.INSTANCE.mining.mineshaft;
    }

    /**
     * The layouts for which this rule decides anything.
     *
     * Read from the same list the markers come from - so exactly what is known to the
     * mod is listed here, and not a second maintained enumeration next to it.
     *
     * Left out are the layouts without a gemstone: Titanium, Tungsten, Umber and
     * Fairy. The rule holds back gemstone markers, and where there are none it decides
     * nothing - a line that does nothing is one line too many. If a new
     * gemstone layout is added, it appears by itself.
     *
     * The shaft you are currently in goes to the top.
     */
    private List<String> shafts() {
        long now = System.currentTimeMillis();
        String current = MineshaftState.type();
        if (shaftsCache == null || MineshaftCorpses.FEED.size() != shaftsFeedSize
                || !Objects.equals(current, shaftsCurrent) || now - shaftsAt >= SHAFTS_MILLIS) {
            shaftsBauen(now, current);
        }
        return shaftsCache;
    }

    // The layouts together with the line texts, built once and kept (before, several times per frame: shafts() and pageCount()). Inputs: the list
    // from the web (arrives in the background after opening - its count is part of the key), the shaft you are in (order, "(here)"),
    // and otherwise at the latest after one second, in case an update of the list has the same count. Every init() rebuilds.
    private List<String> shaftsCache;
    private Component[] shaftTexte = new Component[0];
    private int shaftsFeedSize = -1;
    private String shaftsCurrent;
    private long shaftsAt;
    private static final long SHAFTS_MILLIS = 1_000L;

    private void shaftsBauen(long now, String current) {
        List<String> out = new ArrayList<>();
        for (String key : MineshaftCorpses.FEED.keys()) {
            String type = key.contains("_") ? key.substring(0, key.indexOf('_')) : key;
            if (com.shokiteufel.shokimod.util.Gemstones.ofShaft(type) == null) continue;
            if (!out.contains(type)) out.add(type);
        }
        out.sort(String::compareTo);

        if (current != null && out.remove(current)) out.add(0, current);

        // The text per line ("Umber (here)", green; otherwise white) is ready together with the list
        Component[] texte = new Component[out.size()];
        for (int i = 0; i < texte.length; i++) {
            String shaft = out.get(i);
            boolean here = shaft.equals(current);
            texte[i] = FensterText.format(MineshaftState.readable(shaft) + (here ? " (here)" : ""),
                    here ? ChatFormatting.GREEN : ChatFormatting.WHITE);
        }

        shaftsCache = out;
        shaftTexte = texte;
        shaftsFeedSize = MineshaftCorpses.FEED.size();
        shaftsCurrent = current;
        shaftsAt = now;
    }

    private static MineshaftRule rule(String shaft) {
        return cfg().shaftRules.computeIfAbsent(shaft, key -> new MineshaftRule());
    }

    private int rowsPerPage() {
        return Math.max(1, (height - 60 - LIST_TOP) / ROW_HEIGHT);
    }

    private int pageCount() {
        return Math.max(1, (shafts().size() + rowsPerPage() - 1) / rowsPerPage());
    }

    private int gridWidth() {
        return NAME_WIDTH + COUNT_WIDTH + GAP + (TOGGLE_WIDTH + GAP) * 2;
    }

    @Override
    protected void init() {
        MineshaftCorpses.prefetch();
        // Every rebuild (also after "Clear all" or a resize): have the list rebuilt
        shaftsCache = null;
        page = Math.min(page, pageCount() - 1);

        List<String> shafts = shafts();
        int left = width / 2 - gridWidth() / 2;
        int start = page * rowsPerPage();

        for (int i = 0; i < rowsPerPage() && start + i < shafts.size(); i++) {
            String shaft = shafts.get(start + i);
            int y = LIST_TOP + i * ROW_HEIGHT;
            int x = left + NAME_WIDTH;

            // The number: a button that counts up. After the last step "off" again
            addRenderableWidget(Button.builder(countLabel(shaft), button -> {
                MineshaftRule rule = rule(shaft);
                rule.min = nextStep(rule.min);
                ModConfig.INSTANCE.saveNow();
                button.setMessage(countLabel(shaft));
            }).bounds(x, y, COUNT_WIDTH, 20).build());
            x += COUNT_WIDTH + GAP;

            addRenderableWidget(Button.builder(toggleLabel("Umber", rule(shaft).withUmber), button -> {
                MineshaftRule rule = rule(shaft);
                rule.withUmber = !rule.withUmber;
                ModConfig.INSTANCE.saveNow();
                button.setMessage(toggleLabel("Umber", rule.withUmber));
            }).bounds(x, y, TOGGLE_WIDTH, 20).build());
            x += TOGGLE_WIDTH + GAP;

            addRenderableWidget(Button.builder(toggleLabel("Tungsten", rule(shaft).withTungsten), button -> {
                MineshaftRule rule = rule(shaft);
                rule.withTungsten = !rule.withTungsten;
                ModConfig.INSTANCE.saveNow();
                button.setMessage(toggleLabel("Tungsten", rule.withTungsten));
            }).bounds(x, y, TOGGLE_WIDTH, 20).build());
        }

        int y = height - 30;
        addRenderableWidget(Button.builder(Component.literal("Clear all"), button -> {
            cfg().shaftRules.clear();
            ModConfig.INSTANCE.saveNow();
            rebuild();
        }).bounds(left, y, 80, 20).build());

        if (pageCount() > 1) {
            addRenderableWidget(Button.builder(Component.literal("<"), button -> {
                page = (page - 1 + pageCount()) % pageCount();
                rebuild();
            }).bounds(left + 84, y, 20, 20).build());
            addRenderableWidget(Button.builder(Component.literal(">"), button -> {
                page = (page + 1) % pageCount();
                rebuild();
            }).bounds(left + 108, y, 20, 20).build());
        }

        addRenderableWidget(Button.builder(Component.literal("Done"), button -> onClose())
                .bounds(left + gridWidth() - 60, y, 60, 20).build());
    }

    /**
     * "Corpses: off" or "Corpses: 2" - green as soon as a threshold is set.
     *
     * Not "Lapis": With the checkboxes next to it the number counts all checked kinds
     * together, so it is a corpse count. "Lapis: 3" caused exactly this confusion
     * - two Lapis and one Umber satisfy it too.
     */
    private static Component countLabel(String shaft) {
        int min = rule(shaft).min;
        if (min == MineshaftRule.NEVER) {
            return Component.literal("Don't show").withStyle(ChatFormatting.RED);
        }
        return Component.literal(min <= 0 ? "Corpses: off" : "Corpses: " + min)
                .withStyle(min <= 0 ? ChatFormatting.GRAY : ChatFormatting.GREEN);
    }

    /**
     * The next step of the button: off, one, two, three, four, "never", off again.
     *
     * Four is fixed, even with kinds checked: A shaft never has more corpses.
     * The checkboxes only say which of them count too - Lapis alone, or Lapis together
     * with the checked kinds.
     */
    static int nextStep(int min) {
        if (min == MineshaftRule.NEVER) return 0;
        if (min >= MAX_MIN) return MineshaftRule.NEVER;
        return min + 1;
    }

    /** "+ Umber" green when it counts, otherwise dark */
    private static Component toggleLabel(String type, boolean on) {
        return Component.literal((on ? "+ " : "- ") + type)
                .withStyle(on ? ChatFormatting.GREEN : ChatFormatting.DARK_GRAY);
    }

    private void rebuild() {
        clearWidgets();
        init();
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        super.extractRenderState(graphics, mouseX, mouseY, partialTick);

        int centerX = width / 2;
        // Fixed texts: built once per string and shared, not in every frame
        graphics.centeredText(font, FensterText.text("Mineshaft - when to mark the gemstone veins"), centerX, 16, 0xFFFFFFFF);
        graphics.centeredText(font, FensterText.grau(
                "Per layout: from how many corpses in the shaft on. Lapis always counts; Umber and Tungsten add to the same number when switched on."),
                centerX, 32, 0xFFAAAAAA);

        // List and line texts are ready (rebuilt only on change, see shafts())
        List<String> shafts = shafts();
        Component[] texte = shaftTexte;
        int left = width / 2 - gridWidth() / 2;
        int proSeite = rowsPerPage();
        int start = page * proSeite;

        for (int i = 0; i < proSeite && start + i < shafts.size(); i++) {
            graphics.text(font, texte[start + i], left, LIST_TOP + i * ROW_HEIGHT + 6, 0xFFFFFFFF);
        }

        int seiten = Math.max(1, (shafts.size() + proSeite - 1) / proSeite);
        if (seiten > 1) {
            graphics.centeredText(font, FensterText.seite(page, seiten), centerX, height - 46, 0xFFAAAAAA);
        }
    }

    @Override
    public void onClose() {
        ModConfig.INSTANCE.saveNow();
        if (minecraft != null) minecraft.setScreenAndShow(parent);
    }
}
