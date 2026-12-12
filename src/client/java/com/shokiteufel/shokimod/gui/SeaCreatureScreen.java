package com.shokiteufel.shokimod.gui;

import com.shokiteufel.shokimod.handler.RareCatchAlert;
import com.shokiteufel.shokimod.handler.SeaCreatureHp;
import com.shokiteufel.shokimod.handler.SeaCreatureNear;
import com.shokiteufel.shokimod.util.AlertVolume;
import com.shokiteufel.shokimod.util.SeaCreatures;

import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Which sea creature announces itself - one per line.
 *
 * Ninety creatures do not fit into a settings list: There would be ninety switches
 * one below the other, and whoever looks for a particular one scrolls. So the same window as
 * for the items of the box - with a search field, one line per creature and the
 * switches side by side.
 *
 * <p>Three decisions per creature: whether your own catch says something, whether one from the
 * party says something, and which sound plays for it. What is not set
 * explicitly follows the preset - the twenty-six rare ones announce themselves, the
 * others do not.
 */
public class SeaCreatureScreen extends Screen {

    private static final int ROW_HEIGHT = 22;
    private static final int SOUND_WIDTH = 20;
    private static final int GAP = 4;
    /** Space left and right of the text in a switch */
    private static final int BUTTON_PADDING = 10;
    /** The name may shrink if the line otherwise does not fit in the window - the switch then scrolls the text */
    private static final int NAME_MIN_WIDTH = 96;
    /** Margin that the line leaves free at least on the left and right */
    private static final int SIDE_MARGIN = 8;
    private static final int LIST_TOP = 74;

    private final Screen parent;
    // The grid of a line; measured in layout() from the labels, so that it grows with the text instead of overflowing with one more column
    private int nameWidth, ownWidth, partyWidth, shareWidth, hpWidth, nearWidth, testWidth;
    private int soundX, nameX, ownX, partyX, shareX, hpX, nearX, testX, gridWidth;
    /** The search term survives closing - you rarely search only once */
    private static String filter = "";
    /** Only those that announce themselves - for those who do not need ninety lines */
    private static boolean onlyPicked = false;
    private static int page = 0;

    /**
     * The filtered list, built once and kept (lowercasing the search text, lowercasing the name per entry and checking the selection
     * otherwise ran in every frame, because visible() is also part of pageCount()).
     *
     * Its inputs change only through the buttons and the search field of this window (search text, "Picked/All", the switches per creature - the
     * calls of toggleOwn/toggleParty/toggleShare/toggle exist nowhere else; the sound dialog only changes the sound), and each of these
     * actions ends in {@link #rebuild()}, which runs {@link #init()} again (also on returning from the sound dialog). There it is
     * discarded and rebuilt on the next access - not in every frame.
     */
    private List<SeaCreatures.Creature> sichtbar;
    /** How many announce themselves (own catch), how many are in the HP list and in the proximity alert - counted together with the list */
    private int gewaehlt;
    private int hpGewaehlt;
    private int naheGewaehlt;
    /** "3 of 90 announce themselves ..." - rebuilt only when one of the numbers changes */
    private final FensterText.Gemerkt info = new FensterText.Gemerkt();
    /** "Nothing found for ..." - rebuilt only when the search text changes */
    private final FensterText.Gemerkt nichtsGefunden = new FensterText.Gemerkt();

    public SeaCreatureScreen(Screen parent) {
        super(Component.literal("Sea creatures"));
        this.parent = parent;
    }

    private List<SeaCreatures.Creature> visible() {
        if (sichtbar == null) listeBauen();
        return sichtbar;
    }

    private void listeBauen() {
        String suche = filter.trim().toLowerCase(Locale.ROOT);
        List<SeaCreatures.Creature> out = new ArrayList<>();
        for (SeaCreatures.Creature c : SeaCreatures.withHpOnly()) {
            if (!suche.isEmpty() && !c.name().toLowerCase(Locale.ROOT).contains(suche)) continue;
            if (onlyPicked && !RareCatchAlert.wantsOwn(c) && !RareCatchAlert.partyPicked(c)
                    && !SeaCreatureHp.wants(c) && !SeaCreatureNear.wants(c)) continue;
            out.add(c);
        }
        int anzahl = 0;
        for (SeaCreatures.Creature c : SeaCreatures.all()) {
            if (RareCatchAlert.wantsOwn(c)) anzahl++;
        }
        sichtbar = out;
        gewaehlt = anzahl;
        hpGewaehlt = SeaCreatureHp.pickedCount();
        naheGewaehlt = nearPicked();
    }

    /** The composed texts of the frame: built only when their sources (the numbers of checkboxes, the search text) have changed */
    private void texteAktualisieren() {
        boolean leer = visible().isEmpty();
        int alle = SeaCreatures.all().size();
        long schluessel = ((gewaehlt * 4096L + alle) * 4096L + hpGewaehlt) * 4096L + naheGewaehlt;
        if (!info.gilt(schluessel)) {
            info.setze(schluessel, Component.literal(
                            gewaehlt + " of " + alle + " announce themselves  ·  "
                            + hpGewaehlt + " in the HP list  ·  "
                            + naheGewaehlt + " in the nearby alert")
                    .withStyle(ChatFormatting.DARK_GRAY));
        }
        if (leer && !nichtsGefunden.gilt(0L, filter)) {
            nichtsGefunden.setze(0L, filter, Component.literal("Nothing found for \"" + filter + "\"")
                    .withStyle(ChatFormatting.GRAY));
        }
    }

    private int rowsPerPage() {
        return Math.max(1, (height - 70 - LIST_TOP) / ROW_HEIGHT);
    }

    private int pageCount() {
        return Math.max(1, (visible().size() + rowsPerPage() - 1) / rowsPerPage());
    }

    private void rebuild() {
        clearWidgets();
        init();
    }

    /** Width of a switch that can receive one of several texts */
    private int fit(String... texts) {
        int widest = 0;
        for (String text : texts) widest = Math.max(widest, font.width(Component.literal(text)));
        return widest + BUTTON_PADDING;
    }

    /**
     * Measure the columns: each as wide as its widest text. If the line does not fit in the window like this - at GUI scale "2" it is
     * only 427 points -, the name gives way, because only it has a text that can be scrolled.
     */
    private void layout() {
        int widestName = 0;
        for (SeaCreatures.Creature c : SeaCreatures.withHpOnly()) {
            widestName = Math.max(widestName, font.width(Component.literal("☑ " + c.name())));
        }
        ownWidth = Math.max(fit("Own ☑", "Own ☐"), fit("Picked", "All"));
        partyWidth = Math.max(fit("Party ☑", "Party ☐"), fit("All on"));
        shareWidth = Math.max(fit("Share ☑", "Share ☐"), fit("Off"));
        hpWidth = fit("HP ☑", "HP ☐");
        nearWidth = fit("Near ☑", "Near ☐");
        testWidth = fit("Test");

        int others = SOUND_WIDTH + ownWidth + partyWidth + shareWidth + hpWidth + nearWidth + testWidth + 7 * GAP;
        int room = width - 2 * SIDE_MARGIN - others;
        nameWidth = Math.clamp(widestName + BUTTON_PADDING, NAME_MIN_WIDTH, Math.max(NAME_MIN_WIDTH, room));

        gridWidth = others + nameWidth;
        int left = width / 2 - gridWidth / 2;
        soundX = left;
        nameX = soundX + SOUND_WIDTH + GAP;
        ownX = nameX + nameWidth + GAP;
        partyX = ownX + ownWidth + GAP;
        shareX = partyX + partyWidth + GAP;
        hpX = shareX + shareWidth + GAP;
        nearX = hpX + hpWidth + GAP;
        testX = nearX + nearWidth + GAP;
    }

    @Override
    protected void init() {
        // Every rebuild means: search, switch or a checkbox has changed - have the list rebuilt
        sichtbar = null;
        page = Math.clamp(page, 0, pageCount() - 1);

        List<SeaCreatures.Creature> liste = visible();
        layout();
        int left = soundX;

        EditBox search = new EditBox(font, nameX, 34, nameWidth, 20,
                Component.literal("Search"));
        search.setValue(filter);
        search.setHint(Component.literal("Search").withStyle(ChatFormatting.DARK_GRAY));
        search.setResponder(value -> {
            filter = value;
            page = 0;
            rebuild();
        });
        addRenderableWidget(search);

        addRenderableWidget(Button.builder(
                Component.literal(onlyPicked ? "Picked" : "All").withStyle(ChatFormatting.AQUA),
                button -> {
                    onlyPicked = !onlyPicked;
                    page = 0;
                    rebuild();
                }).bounds(ownX, 34, ownWidth, 20).build());

        // All on or all off - with ninety lines this saves a lot of clicking
        addRenderableWidget(Button.builder(Component.literal("All on"), button -> {
            for (SeaCreatures.Creature c : visible()) {
                if (!c.hpOnly() && !RareCatchAlert.wantsOwn(c)) RareCatchAlert.toggleOwn(c);
            }
            rebuild();
        }).bounds(partyX, 34, partyWidth, 20).build());

        addRenderableWidget(Button.builder(Component.literal("Off"), button -> {
            for (SeaCreatures.Creature c : visible()) {
                if (!c.hpOnly() && RareCatchAlert.wantsOwn(c)) RareCatchAlert.toggleOwn(c);
            }
            rebuild();
        }).bounds(shareX, 34, shareWidth, 20).build());

        int start = page * rowsPerPage();
        for (int i = 0; i < rowsPerPage() && start + i < liste.size(); i++) {
            SeaCreatures.Creature c = liste.get(start + i);
            int y = LIST_TOP + i * ROW_HEIGHT;

            if (c.hpOnly()) {
                // The four that you do not catch: only the HP display knows them
                Button name = Button.builder(hpNameLabel(c), button -> {
                    SeaCreatureHp.toggle(c);
                    rebuild();
                }).bounds(nameX, y, nameWidth, 20).build();
                name.setTooltip(Tooltip.create(Component.literal(
                        "Not caught, only seen - so it only has the HP list. Fought with another creature.")));
                addRenderableWidget(name);
                addRenderableWidget(hpButton(c, hpX, y));
                continue;
            }

            Button sound = Button.builder(soundLabel(c), button -> {
                if (minecraft != null) {
                    minecraft.setScreenAndShow(new SoundPickerScreen(this,
                            () -> RareCatchAlert.soundOf(c),
                            picked -> RareCatchAlert.setSound(c, picked),
                            AlertVolume.factor()));
                }
            }).bounds(soundX, y, SOUND_WIDTH, 20).build();
            sound.setTooltip(soundTooltip(c));
            addRenderableWidget(sound);

            Button name = Button.builder(nameLabel(c), button -> {
                RareCatchAlert.toggleOwn(c);
                rebuild();
            }).bounds(nameX, y, nameWidth, 20).build();
            name.setTooltip(Tooltip.create(Component.literal(
                    c.rarity() + (c.rare() ? " - counts as rare" : " - common, off by default"))));
            addRenderableWidget(name);

            addRenderableWidget(Button.builder(ownLabel(c), button -> {
                RareCatchAlert.toggleOwn(c);
                rebuild();
            }).bounds(ownX, y, ownWidth, 20).build());

            Button party = Button.builder(partyLabel(c), button -> {
                RareCatchAlert.toggleParty(c);
                rebuild();
            }).bounds(partyX, y, partyWidth, 20).build();
            party.setTooltip(Tooltip.create(Component.literal(
                    "Whether a catch reported by your party says something. "
                            + "The main switch under Fishing > Rare catch has to be on as well.")));
            addRenderableWidget(party);

            Button share = Button.builder(shareLabel(c), button -> {
                RareCatchAlert.toggleShare(c);
                rebuild();
            }).bounds(shareX, y, shareWidth, 20).build();
            share.setTooltip(Tooltip.create(Component.literal(
                    "Writes your own catch into the party chat, in the wording Feesh uses "
                            + "(\"--> A YETI has spawned <--\") - so everyone's mod understands it. "
                            + "Off by default: this one talks to other people.")));
            addRenderableWidget(share);

            addRenderableWidget(hpButton(c, hpX, y));
            addRenderableWidget(nearButton(c, nearX, y));

            Button test = Button.builder(Component.literal("Test").withStyle(ChatFormatting.GRAY),
                    button -> RareCatchAlert.preview(c))
                    .bounds(testX, y, testWidth, 20).build();
            test.setTooltip(Tooltip.create(Component.literal("Show this one once, as it would appear.")));
            addRenderableWidget(test);
        }

        int unten = height - 28;
        if (pageCount() > 1) {
            int mitte = width / 2;
            addRenderableWidget(Button.builder(Component.literal("◀"), button -> {
                page = (page - 1 + pageCount()) % pageCount();
                rebuild();
            }).bounds(mitte - 60, height - 50, 20, 20).build());
            addRenderableWidget(Button.builder(Component.literal("▶"), button -> {
                page = (page + 1) % pageCount();
                rebuild();
            }).bounds(mitte + 40, height - 50, 20, 20).build());
        }

        addRenderableWidget(Button.builder(Component.literal("Done"), button -> onClose())
                .bounds(left + gridWidth - 80, unten, 80, 20).build());
    }

    @Override
    public void onClose() {
        if (minecraft != null) minecraft.setScreenAndShow(parent);
    }

    private Component nameLabel(SeaCreatures.Creature c) {
        boolean an = RareCatchAlert.wantsOwn(c);
        return Component.literal((an ? "☑ " : "☐ ") + c.name())
                .withStyle(style -> style.withColor(an ? c.colour() : 0x777777));
    }

    /** The HP column: is the creature in the list of health points? */
    private Button hpButton(SeaCreatures.Creature c, int x, int y) {
        Button hp = Button.builder(hpLabel(c), button -> {
            SeaCreatureHp.toggle(c);
            rebuild();
        }).bounds(x, y, hpWidth, 20).build();
        hp.setTooltip(Tooltip.create(Component.literal(
                "Whether this one shows in the HP list while it is near you (30 blocks). "
                        + "The main switch under Fishing > Sea creature HP has to be on as well.")));
        return hp;
    }

    /** The Near column: does this creature announce itself when it appears nearby, and does it get a box? */
    private Button nearButton(SeaCreatures.Creature c, int x, int y) {
        Button near = Button.builder(nearLabel(c), button -> {
            SeaCreatureNear.toggle(c);
            rebuild();
        }).bounds(x, y, nearWidth, 20).build();
        near.setTooltip(Tooltip.create(Component.literal(
                "Whether this one is announced - and gets a box that shows through walls - when it comes near you, "
                        + "read from the creatures around you and not from the chat. "
                        + "The main switch under Fishing > Nearby rare has to be on as well.")));
        return near;
    }

    private Component nearLabel(SeaCreatures.Creature c) {
        boolean an = SeaCreatureNear.wants(c);
        return Component.literal(an ? "Near ☑" : "Near ☐")
                .withStyle(an ? ChatFormatting.LIGHT_PURPLE : ChatFormatting.DARK_GRAY);
    }

    private Component hpLabel(SeaCreatures.Creature c) {
        boolean an = SeaCreatureHp.wants(c);
        return Component.literal(an ? "HP ☑" : "HP ☐")
                .withStyle(an ? ChatFormatting.RED : ChatFormatting.DARK_GRAY);
    }

    private Component hpNameLabel(SeaCreatures.Creature c) {
        boolean an = SeaCreatureHp.wants(c);
        return Component.literal((an ? "☑ " : "☐ ") + c.name())
                .withStyle(style -> style.withColor(an ? c.colour() : 0x777777));
    }

    private Component ownLabel(SeaCreatures.Creature c) {
        boolean an = RareCatchAlert.wantsOwn(c);
        return Component.literal(an ? "Own ☑" : "Own ☐")
                .withStyle(an ? ChatFormatting.GREEN : ChatFormatting.DARK_GRAY);
    }

    private Component partyLabel(SeaCreatures.Creature c) {
        boolean an = RareCatchAlert.partyPicked(c);
        return Component.literal(an ? "Party ☑" : "Party ☐")
                .withStyle(an ? ChatFormatting.AQUA : ChatFormatting.DARK_GRAY);
    }

    private Component shareLabel(SeaCreatures.Creature c) {
        boolean an = RareCatchAlert.wantsShare(c);
        return Component.literal(an ? "Share ☑" : "Share ☐")
                .withStyle(an ? ChatFormatting.GOLD : ChatFormatting.DARK_GRAY);
    }

    private Component soundLabel(SeaCreatures.Creature c) {
        boolean eigener = !RareCatchAlert.soundOf(c).isBlank();
        return Component.literal("♪").withStyle(eigener ? ChatFormatting.GREEN : ChatFormatting.DARK_GRAY);
    }

    private Tooltip soundTooltip(SeaCreatures.Creature c) {
        String ton = RareCatchAlert.soundOf(c);
        return Tooltip.create(Component.literal(ton.isBlank()
                ? "No own sound - the one under Fishing > Rare catch plays."
                : "Plays " + ton));
    }

    private static int nearPicked() {
        int n = 0;
        for (SeaCreatures.Creature c : SeaCreatures.all()) {
            if (SeaCreatureNear.wants(c)) n++;
        }
        return n;
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        super.extractRenderState(graphics, mouseX, mouseY, partialTick);
        int centerX = width / 2;

        // Fixed texts come from the cache (one shared Component per string); the counters and the search text are ready in
        // cached fields and are only rebuilt when their sources change
        graphics.centeredText(font, FensterText.gold("Sea creatures"), centerX, 14, 0xFFFFAA00);

        List<SeaCreatures.Creature> liste = visible();
        texteAktualisieren();
        // Short lines instead of one long one: At GUI scale "2" the window is only 427 points wide. The last two columns are at the bottom left
        graphics.centeredText(font, FensterText.dunkelgrau(
                "Own: your catch  ·  Party: others' catch  ·  Share: tell your party"), centerX, 24, 0xFF888888);
        // At the bottom it is over the world instead of over the dark edge, therefore brighter than the lines at the top
        graphics.text(font, FensterText.grau("HP: the HP list  ·  Near: seen near you"), soundX, height - 22, 0xFFAAAAAA, true);
        graphics.centeredText(font, info.component(), centerX, 60, 0xFF888888);

        if (liste.isEmpty()) {
            graphics.centeredText(font, nichtsGefunden.component(), centerX, LIST_TOP + 20, 0xFFAAAAAA);
        }
        if (pageCount() > 1) {
            graphics.centeredText(font, FensterText.seite(page, pageCount()), centerX, height - 44, 0xFFAAAAAA);
        }
    }
}
