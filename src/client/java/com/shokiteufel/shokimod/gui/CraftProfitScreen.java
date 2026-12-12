package com.shokiteufel.shokimod.gui;

import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.util.BazaarLive;
import com.shokiteufel.shokimod.util.CraftProfitData;
import com.shokiteufel.shokimod.util.CraftProfitData.Row;
import com.shokiteufel.shokimod.util.ItemValue;

import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * What is worth crafting - recipes, valued with the prices of now.
 *
 * The search goes in both directions: in the result and in the ingredients. Whoever types
 * "Enchanted String" wants to see the twenty-three recipes that consume it -
 * not just the one that produces it.
 *
 * A click on a line opens the recipe in the game, with which the thing can be
 * crafted right away.
 *
 * The prices come from {@link ItemValue} and {@link com.shokiteufel.shokimod.util.BazaarLive}:
 * Bazaar where there is one, otherwise the lowest price in the Auction House. What cannot be
 * valued at all is at the bottom and says so too.
 */
public class CraftProfitScreen extends Screen {

    private static final int ROW_HEIGHT = 22;
    // Became wider with the Forge: time and hourly earnings are two columns that
    // did not exist before, and squeezing both would have made the numbers that
    // matter right now illegible
    private static final int LIST_WIDTH = 600;
    private static final int LIMIT = 500;

    /** Persists beyond closing - whoever continues searching does not start over */
    private static String search = "";
    private static boolean onlyProfitable = true;
    /**
     * Where the result is sold.
     *
     * Not the same as instantly or by order - this is the question of which house.
     * Some things can be sold at both places, and the prices differ
     * widely: what is traded by the thousands in the Bazaar sometimes brings double
     * in the Auction House, but one at a time and with waiting.
     */
    private static boolean sellToBazaar = true;
    /**
     * Which kind of recipe the list shows.
     *
     * Two different questions: at the crafting table you stand once and have it
     * right away; in the Forge you put something in and come back hours later.
     */
    private static CraftProfitData.Kind kind = CraftProfitData.Kind.ALL;
    /** Rank by profit per hour instead of by profit */
    private static boolean perHour = false;

    private final Screen parent;
    private EditBox searchBox;
    private List<Row> cached;
    /** How old the live state was at the last frame - for recalculation */
    private int lastLiveAge = -1;
    private int listTop = 74;
    private int page;
    /** Counts how often a new live state has arrived (the age became smaller) - the line texts depend on it */
    private int liveStand;

    // Cached texts: built only when their sources change, not in every frame
    /** The gray status line at the top ("12 of 2500 sellable ...") */
    private final FensterText.Gemerkt info = new FensterText.Gemerkt();
    private int infoFarbe = 0xFF888888;
    /** "Nothing found for ..." - built only when the search text changes */
    private final FensterText.Gemerkt nichtsGefunden = new FensterText.Gemerkt();
    /** The Forge recipes are counted (loop over all recipes), but only when the number of recipes changes */
    private int forgeFuerRezepte = -1;
    private int forgeAnzahl;

    /**
     * The finished texts of a line: truncated names, numbers with "k/m/b", colors.
     *
     * A line does not change as long as it is the same {@link Row} - prices, duration and profit are in it. So it is computed
     * once, when the line comes onto the page, not in every frame.
     */
    private static final class ZeilenText {
        String ergebnis;
        String teile;
        String dauer;
        int dauerFarbe;
        /** false: no price, only "no price" is shown */
        boolean bewertet;
        String kosten;
        String erloes;
        String gewinn;
        int gewinnFarbe;
        String stundenlohn;
        int stundenFarbe;
        String tag;
        int tagFarbe;

        ZeilenText(Row row, long proTag) {
            ergebnis = cut(row.yield(), 22);
            teile = cut(row.partsText(), 26);
            // The waiting time. A dash means: finished immediately, there is none
            boolean wartet = row.seconds() > 0;
            dauer = wartet ? row.durationText() : "-";
            dauerFarbe = wartet ? 0xFFFFAA00 : 0xFF666666;
            bewertet = row.complete();
            if (bewertet) {
                long gewinnWert = row.profit();
                kosten = ItemValue.format(row.cost());
                erloes = ItemValue.format(row.revenue());
                gewinn = ItemValue.format(gewinnWert);
                gewinnFarbe = gewinnWert > 0 ? 0xFF55FF55 : 0xFFFF5555;
                // The hourly earnings are only shown where there is waiting. What is finished immediately
                // has none - and writing a number there would mean putting two things
                // without a common unit side by side
                if (wartet) {
                    long proStunde = row.profitPerHour();
                    stundenlohn = ItemValue.format(proStunde);
                    stundenFarbe = proStunde > 0 ? 0xFF55FF55 : 0xFFFF5555;
                } else {
                    stundenlohn = "-";
                    stundenFarbe = 0xFF666666;
                }
            }
            tag = proTag < 0 ? "-" : ItemValue.format(proTag);
            tagFarbe = mengeFarbe(proTag);
        }
    }

    // The texts of the lines on the shown page. Rebuilt when the list (new row objects), the start of the page, the number of lines per
    // page, the live condition of the prices or the live state changes - the "Sold/day" column comes from the live prices and not from the line
    private ZeilenText[] zeilenTexte = new ZeilenText[0];
    private List<Row> zeilenTexteListe;
    private int zeilenTexteStart = -1;
    private int zeilenTexteProSeite = -1;
    private boolean zeilenTexteLive;
    private int zeilenTexteStand = -1;

    // The tooltip with the materials: built when the mouse pointer moves to another line (or the font changes), not in every frame
    private Row tipZeile;
    private Font tipSchrift;
    private List<String> tipTexte = List.of();
    private int tipBreite;

    public CraftProfitScreen(Screen parent) {
        super(Component.literal("Craft profit"));
        this.parent = parent;
    }

    private static ModConfig.FusionCategory cfg() {
        return ModConfig.INSTANCE.hunting.fusion;
    }

    /** The same choice as with the fusions - two toggles for the same thing would be one too many */
    private static boolean instantBuy() {
        return cfg().ingredientMode == ModConfig.FusionCategory.BuyMode.INSTANT_BUY;
    }

    private static boolean instantSell() {
        return cfg().resultMode == ItemValue.PriceMode.INSTANT_SELL;
    }

    private int left() {
        return (width - LIST_WIDTH) / 2;
    }

    private int perPage() {
        return Math.max(1, (height - 60 - listTop) / ROW_HEIGHT);
    }

    private List<Row> visible() {
        if (cached == null) {
            cached = CraftProfitData.select(search, instantBuy(), instantSell(),
                    sellToBazaar, onlyProfitable, kind, perHour,
                    cfg().quickForgePercent, LIMIT);
        }
        return cached;
    }

    private void invalidate() {
        cached = null;
    }

    private int pageCount() {
        return Math.max(1, (visible().size() + perPage() - 1) / perPage());
    }

    /**
     * The composed texts of the screen (status line, "Nothing found"): built only when their sources change.
     * The key combines everything that goes into the status line: number of lines, recipe kind, place of sale, live condition with age
     * (only where it is displayed), whether a search is active, number of recipes.
     */
    private void texteAktualisieren(int anzahl, boolean live, int liveAlter) {
        int rezepte = CraftProfitData.recipeCount();
        if (rezepte != forgeFuerRezepte) {
            forgeAnzahl = CraftProfitData.forgeCount();
            forgeFuerRezepte = rezepte;
        }
        boolean gruen = sellToBazaar && live;
        // The age is only in the key where the line shows it (Bazaar with a fresh state) - otherwise it would be rebuilt every second
        int alter = gruen ? Math.clamp(liveAlter, 0, 999_999) : 0;
        long schluessel = anzahl;
        schluessel = schluessel * 8 + kind.ordinal();
        schluessel = schluessel * 2 + (sellToBazaar ? 1 : 0);
        schluessel = schluessel * 2 + (gruen ? 1 : 0);
        schluessel = schluessel * 2 + (search.isBlank() ? 1 : 0);
        schluessel = schluessel * 1_000_000L + alter;
        schluessel = schluessel * 100_000L + (rezepte % 100_000);
        if (!info.gilt(schluessel)) {
            // How fresh the numbers are belongs next to them. With the Bazaar it is seconds,
            // with the Auction House minutes - that is a difference one should know
            String stand = sellToBazaar
                    ? (live ? ", live prices " + alter + "s old"
                            : ", bazaar prices up to 10 min old")
                    : ", auction prices up to 10 min old";
            info.setze(schluessel, Component.literal(
                            anzahl + " of "
                            + (kind == CraftProfitData.Kind.FORGE_ONLY
                                    ? forgeAnzahl + " forge recipes"
                                    : String.valueOf(rezepte))
                            + (sellToBazaar ? " sellable on the bazaar"
                                            : " sellable on the auction house")
                            + stand
                            + (search.isBlank() ? " - type an item to narrow it down"
                                                : " - click a row for /recipe"))
                    .withStyle(ChatFormatting.DARK_GRAY));
            infoFarbe = gruen ? 0xFF77DD77 : 0xFF888888;
        }
        if (anzahl == 0 && !search.isBlank() && !nichtsGefunden.gilt(0L, search)) {
            nichtsGefunden.setze(0L, search, Component.literal("Nothing found for \"" + search + "\"")
                    .withStyle(ChatFormatting.GRAY));
        }
    }

    /**
     * The texts of the lines on the shown page: computed when another page or list is shown or the live prices
     * change (Sold/day) - otherwise the same field as in the previous frame comes back.
     */
    private void zeilenTexteAktualisieren(List<Row> zeilen, int start, int proSeite, boolean live) {
        if (zeilen == zeilenTexteListe && start == zeilenTexteStart && proSeite == zeilenTexteProSeite
                && live == zeilenTexteLive && liveStand == zeilenTexteStand) {
            return;
        }
        int n = Math.max(0, Math.min(proSeite, zeilen.size() - start));
        ZeilenText[] neu = new ZeilenText[n];
        for (int i = 0; i < n; i++) {
            Row row = zeilen.get(start + i);
            // The daily turnover. If there is no fresh Bazaar state, a
            // dash stands here instead of an invented number - the weekly value only comes with the
            // live data, the stored file does not carry it
            neu[i] = new ZeilenText(row, BazaarLive.soldPerDay(row.id()));
        }
        zeilenTexte = neu;
        zeilenTexteListe = zeilen;
        zeilenTexteStart = start;
        zeilenTexteProSeite = proSeite;
        zeilenTexteLive = live;
        zeilenTexteStand = liveStand;
    }

    /**
     * The tooltip for a line: what each part costs, single and times quantity. The line is immutable (prices are in its parts),
     * so it suffices to rebuild when the mouse pointer moves to another line or the font is different (width).
     */
    private void tooltipAktualisieren(Row row) {
        if (row == tipZeile && font == tipSchrift) return;
        List<String> lines = new ArrayList<>();
        lines.add("§6" + row.yield());
        long sum = 0;
        for (CraftProfitData.Part p : row.parts()) {
            if (p.unit() > 0) {
                long total = p.unit() * p.amount();
                sum += total;
                lines.add("§f" + p.amount() + "x " + p.name() + " §7- " + ItemValue.format(p.unit())
                        + " each = §c" + ItemValue.format(total));
            } else {
                lines.add("§f" + p.amount() + "x " + p.name() + " §7- §8no price");
            }
        }
        if (row.parts().size() > 1 && row.complete()) lines.add("§7Total: §c" + ItemValue.format(sum));

        int w = 0;
        for (String line : lines) w = Math.max(w, font.width(line));
        tipZeile = row;
        tipSchrift = font;
        tipTexte = lines;
        tipBreite = w;
    }

    private void rebuild() {
        clearWidgets();
        init();
    }

    @Override
    protected void init() {
        int left = left();
        int sucheY = 44;
        listTop = 82;

        searchBox = new EditBox(font, left, sucheY, 220, 18, Component.literal("Search"));
        searchBox.setHint(Component.literal("Search an item ..."));
        searchBox.setMaxLength(48);
        searchBox.setValue(search);
        searchBox.setResponder(text -> {
            search = text == null ? "" : text.trim();
            page = 0;
            invalidate();
        });
        addRenderableWidget(searchBox);

        addRenderableWidget(Button.builder(
                Component.literal(sellToBazaar ? "Sell to BZ" : "Sell to AH")
                        .withStyle(ChatFormatting.AQUA),
                button -> {
                    sellToBazaar = !sellToBazaar;
                    page = 0;
                    invalidate();
                    rebuild();
                }).bounds(left + 226, sucheY, 100, 18).build());

        addRenderableWidget(Button.builder(
                Component.literal((onlyProfitable ? "☑" : "☐") + " Profit"),
                button -> {
                    onlyProfitable = !onlyProfitable;
                    page = 0;
                    invalidate();
                    rebuild();
                }).bounds(left + 330, sucheY, 80, 18).build());

        // Crafting table or Forge. Whoever wants to know what pays off overnight
        // does not want the two thousand five hundred crafting recipes in between
        addRenderableWidget(Button.builder(
                Component.literal("Type: " + kind.label).withStyle(ChatFormatting.GOLD),
                button -> {
                    CraftProfitData.Kind[] alle = CraftProfitData.Kind.values();
                    kind = alle[(kind.ordinal() + 1) % alle.length];
                    // In the Forge the hourly earnings are the number that matters -
                    // so the ranking switches along with it instead of waiting
                    // for someone to find the second button
                    perHour = kind == CraftProfitData.Kind.FORGE_ONLY;
                    page = 0;
                    invalidate();
                    rebuild();
                }).bounds(left + 414, sucheY, 86, 18).build());

        Button reihung = Button.builder(
                Component.literal(perHour ? "Sort: Coins/h" : "Sort: Profit")
                        .withStyle(ChatFormatting.AQUA),
                button -> {
                    perHour = !perHour;
                    page = 0;
                    invalidate();
                    rebuild();
                }).bounds(left + 504, sucheY, 96, 18).build();
        // The note is part of it, otherwise the list is misleading: at the very top
        // are the recipes of thirty seconds, and their hourly earnings go into the
        // billions - but their parts are made elsewhere and take days themselves.
        // The number is correct, it is just no way of earning
        reihung.setTooltip(net.minecraft.client.gui.components.Tooltip.create(
                Component.literal("Coins per hour of forge time. The thirty-second "
                        + "recipes lead this list because their parts are forged "
                        + "elsewhere - the number is right, the loop is not.")));
        addRenderableWidget(reihung);

        int unten = height - 28;
        // The arrows left and right of the page number, not in the corner: where you are
        // and how to get further belongs together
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

        addRenderableWidget(Button.builder(
                Component.literal("Buy: " + cfg().ingredientMode).withStyle(ChatFormatting.AQUA),
                button -> {
                    cfg().ingredientMode =
                            instantBuy() ? ModConfig.FusionCategory.BuyMode.BUY_ORDER
                                         : ModConfig.FusionCategory.BuyMode.INSTANT_BUY;
                    ModConfig.INSTANCE.saveNow();
                    page = 0;
                    invalidate();
                    rebuild();
                }).bounds(left + 52, unten, 130, 20).build());

        addRenderableWidget(Button.builder(
                Component.literal("Sell: " + cfg().resultMode).withStyle(ChatFormatting.GREEN),
                button -> {
                    cfg().resultMode = instantSell() ? ItemValue.PriceMode.SELL_ORDER
                                                     : ItemValue.PriceMode.INSTANT_SELL;
                    ModConfig.INSTANCE.saveNow();
                    page = 0;
                    invalidate();
                    rebuild();
                }).bounds(left + 186, unten, 130, 20).build());

        // Your own Forge runs faster if the perk is in place. The step of
        // five is enough: the point is that the displayed time is roughly your
        // own, not the last percent
        addRenderableWidget(Button.builder(
                Component.literal("Quick Forge: "
                                + cfg().quickForgePercent + "%")
                        .withStyle(ChatFormatting.GOLD),
                button -> {
                    int jetzt = cfg().quickForgePercent;
                    cfg().quickForgePercent = jetzt >= 30 ? 0 : jetzt + 5;
                    ModConfig.INSTANCE.saveNow();
                    page = 0;
                    invalidate();
                    rebuild();
                }).bounds(left + 320, unten, 130, 20).build());

        addRenderableWidget(Button.builder(Component.literal("Done"), button -> onClose())
                .bounds(left + LIST_WIDTH - 80, unten, 80, 20).build());
    }

    /**
     * A click on a line shows the recipe in the game.
     *
     * Hypixel has /recipe with the name of the item for this and opens
     * the crafting window right along, from which the thing can be crafted. The
     * window closes first, otherwise it would lie on top - the same rule as when
     * jumping into an auction.
     */
    @Override
    public boolean mouseClicked(net.minecraft.client.input.MouseButtonEvent event, boolean doubleClick) {
        // Ask the buttons first: otherwise the list intercepts a click that was meant for a
        // toggle - and instead of the setting a recipe would open
        if (super.mouseClicked(event, doubleClick)) return true;
        if (!CraftProfitData.ready()) return false;

        double x = event.x();
        double y = event.y();
        int left = left();
        if (y < listTop - 3 || x < left || x > left + LIST_WIDTH) return false;

        int index = (int) ((y - listTop + 3) / ROW_HEIGHT);
        List<Row> zeilen = visible();
        int start = page * perPage();
        if (index < 0 || index >= perPage() || start + index >= zeilen.size()) return false;

        Row row = zeilen.get(start + index);
        if (minecraft == null || minecraft.player == null) return false;
        minecraft.setScreenAndShow(null);
        // Books have no recipe - they are combined at the anvil. There the Bazaar
        // gets you further than a window that does not exist for them at all
        minecraft.player.connection.sendCommand(
                CraftProfitData.BOOK.equals(row.type())
                        ? "bz " + com.shokiteufel.shokimod.util.BazaarFlips.searchName(row.id())
                        : "recipe " + row.name());
        return true;
    }

    @Override
    public boolean keyPressed(net.minecraft.client.input.KeyEvent event) {
        boolean behandelt = super.keyPressed(event);
        if (searchBox != null && searchBox.isFocused() && !search.equals(searchBox.getValue().trim())) {
            search = searchBox.getValue().trim();
            invalidate();
            rebuild();
        }
        return behandelt;
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        super.extractRenderState(graphics, mouseX, mouseY, partialTick);
        // As long as someone is looking, the prices are fetched directly from Hypixel
        BazaarLive.wanted();
        // Fresh prices mean different numbers - a held selection would otherwise show
        // the state from opening, while next to it it says "3s old"
        int alter = BazaarLive.ageSeconds();
        if (alter >= 0 && alter != lastLiveAge) {
            // A smaller age than before means: a new state has arrived - the line texts (Sold/day) depend on it
            if (alter < lastLiveAge) liveStand++;
            lastLiveAge = alter;
            if (alter <= 1) invalidate();
        }
        int left = left();
        int centerX = width / 2;

        graphics.centeredText(font, FensterText.gold("Craft profit"), centerX, 14, 0xFFFFAA00);

        if (!CraftProfitData.ready()) {
            graphics.centeredText(font, FensterText.grau("Loading the recipes ..."), centerX, listTop + 20, 0xFFAAAAAA);
            return;
        }

        List<Row> zeilen = visible();
        boolean live = BazaarLive.fresh();
        // The status line is built ready and is only rebuilt when its numbers change
        texteAktualisieren(zeilen.size(), live, alter);
        graphics.centeredText(font, info.component(), centerX, 28, infoFarbe);

        graphics.text(font, "Craft", left + 4, listTop - 12, 0xFF888888, false);
        graphics.text(font, "Materials", left + 140, listTop - 12, 0xFF888888, false);
        // The Forge time. Without it a profit would be meaningless: ten million in
        // thirty seconds and ten million in fifty hours are not
        // the same business
        graphics.text(font, "Time", left + 300, listTop - 12, 0xFF888888, false);
        graphics.text(font, "Cost", left + 340, listTop - 12, 0xFF888888, false);
        graphics.text(font, "Sells for", left + 396, listTop - 12, 0xFF888888, false);
        graphics.text(font, "Profit", left + 452, listTop - 12, 0xFF888888, false);
        graphics.text(font, "Coins/h", left + 508, listTop - 12, 0xFF888888, false);
        // How many units go daily. The profit alone does not say whether
        // the goods move at all - whoever builds a hundred and sells five a day
        // sits on them for a long time
        graphics.text(font, "Sold/day", left + 560, listTop - 12, 0xFF888888, false);

        // The texts of the shown lines are ready (truncated, formatted, with color) and are only rebuilt when lines,
        // page or live prices change
        int proSeite = perPage();
        int start = page * proSeite;
        zeilenTexteAktualisieren(zeilen, start, proSeite, live);
        ZeilenText[] texte = zeilenTexte;
        for (int i = 0; i < texte.length; i++) {
            ZeilenText t = texte[i];
            int y = listTop + i * ROW_HEIGHT;
            if ((i & 1) == 0) graphics.fill(left, y - 3, left + LIST_WIDTH, y + ROW_HEIGHT - 4, 0x30000000);

            graphics.text(font, t.ergebnis, left + 4, y, 0xFFFFCC66, false);
            graphics.text(font, t.teile, left + 140, y, 0xFFBBBBBB, false);
            graphics.text(font, t.dauer, left + 300, y, t.dauerFarbe, false);

            if (!t.bewertet) {
                // Without a price every number here is a claim. Better a dash
                graphics.text(font, "no price", left + 340, y, 0xFF888888, false);
            } else {
                graphics.text(font, t.kosten, left + 340, y, 0xFFFF7777, false);
                graphics.text(font, t.erloes, left + 396, y, 0xFFAAAAFF, false);
                graphics.text(font, t.gewinn, left + 452, y, t.gewinnFarbe, false);
                graphics.text(font, t.stundenlohn, left + 508, y, t.stundenFarbe, false);
            }

            graphics.text(font, t.tag, left + 560, y, t.tagFarbe, false);
        }

        drawMaterialTooltip(graphics, zeilen, mouseX, mouseY);

        if (zeilen.isEmpty()) {
            graphics.centeredText(font, search.isBlank()
                            ? FensterText.grau("Nothing pays off right now - try the other trade route")
                            : nichtsGefunden.component(),
                    centerX, listTop + 20, 0xFFAAAAAA);
        }
        if (pageCount() > 1) {
            // Centered between the two arrows, at their height
            graphics.centeredText(font, FensterText.seite(page, pageCount()), centerX, height - 44, 0xFFAAAAAA);
        }
    }

    /**
     * Points at the materials of a line: what each part costs, single and times quantity.
     *
     * The column is cut off, and a total alone does not say which part makes the recipe
     * expensive - and that is exactly what you want to know before crafting.
     */
    private void drawMaterialTooltip(GuiGraphicsExtractor graphics, List<Row> zeilen, int mouseX, int mouseY) {
        int left = left();
        if (mouseX < left + 140 || mouseX > left + 296 || mouseY < listTop - 3) return;
        int index = (mouseY - listTop + 3) / ROW_HEIGHT;
        int start = page * perPage();
        if (index < 0 || index >= perPage() || start + index >= zeilen.size()) return;

        // Texts and width of the tooltip are ready and are only rebuilt when the pointer moves to another line
        tooltipAktualisieren(zeilen.get(start + index));
        List<String> lines = tipTexte;
        int w = tipBreite;
        int x = mouseX + 10;
        int y = mouseY + 10;
        int h = lines.size() * 10;
        if (x + w + 8 > width) x = Math.max(0, mouseX - w - 14);
        if (y + h + 6 > height) y = Math.max(0, height - h - 6);
        graphics.fill(x - 3, y - 3, x + w + 3, y + h + 1, 0xF0100010);
        graphics.fill(x - 2, y - 2, x + w + 2, y + h, 0xF0200030);
        for (int i = 0; i < lines.size(); i++) {
            graphics.text(font, lines.get(i), x, y + i * 10, 0xFFFFFFFF, true);
        }
    }

    /**
     * The color of the daily turnover.
     *
     * Red means: almost nothing moves here, and a profit on paper is of little
     * use if the goods lie around for days. The thresholds are rough and are only meant
     * to guide the eye.
     */
    private static int mengeFarbe(long proTag) {
        if (proTag < 0) return 0xFF666666;
        if (proTag < 100) return 0xFFFF5555;
        if (proTag < 1000) return 0xFFFFAA00;
        return 0xFF55FF55;
    }

    private static String cut(String text, int max) {
        return text.length() <= max ? text : text.substring(0, max - 1) + "…";
    }

    @Override
    public void onClose() {
        if (minecraft != null) minecraft.setScreenAndShow(parent);
    }
}
