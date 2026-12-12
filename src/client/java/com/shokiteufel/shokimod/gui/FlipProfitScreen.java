package com.shokiteufel.shokimod.gui;

import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.util.BazaarFlips;
import com.shokiteufel.shokimod.util.BazaarFlips.Row;
import com.shokiteufel.shokimod.util.BazaarLive;
import com.shokiteufel.shokimod.util.ItemValue;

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
 * What the Bazaar leaves between buy order and sell offer.
 *
 * The calculation is done in {@link BazaarFlips}; here the items are selected, ranked and shown.
 * The prices come live from Hypixel as long as the window is open - for a
 * business that lives on the spread between two orders, a ten-minute-old
 * state would be worthless.
 */
public class FlipProfitScreen extends Screen {

    private static final int ROW_HEIGHT = 20;
    private static final int LIST_WIDTH = 560;
    private int listTop = 82;

    /** What it is ranked by - survives closing the window */
    private static Sort sort = Sort.PROFIT;
    private static String search = "";
    private int page = 0;
    private EditBox searchBox;

    private List<Row> cached = null;
    private int lastLiveAge = -1;

    // Cached texts: built only when their sources change, not in every frame
    /** The gray status line at the top ("12 goods worth the spread, live prices 3s old ...") - rebuilt when the number of goods or the age changes */
    private final FensterText.Gemerkt info = new FensterText.Gemerkt();
    /** "Nothing found for ..." - built only when the search text changes */
    private final FensterText.Gemerkt nichtsGefunden = new FensterText.Gemerkt();

    /**
     * The fully formed texts of a line: shortened name, prices, margin, amounts.
     *
     * A {@link Row} is immutable (a record), and a new list gets new lines - so the calculation is done once, when the
     * line appears on the page, not in every frame.
     */
    private static final class ZeilenText {
        final String name;
        final String kauf;
        final String verkauf;
        final String gewinn;
        final String marge;
        final String gekauft;
        final String verkauft;

        ZeilenText(Row row) {
            name = cut(row.name(), 30);
            kauf = BazaarFlips.coins(row.buyOrder());
            verkauf = BazaarFlips.coins(row.sellOffer());
            gewinn = BazaarFlips.coins(row.profit());
            marge = String.format(Locale.ROOT, "%.1f%%", row.margin());
            gekauft = ItemValue.format(row.bought());
            verkauft = ItemValue.format(row.sold());
        }
    }

    // The texts of the lines on the shown page. Rebuilt when the list (new line objects), the start of the page or the number of lines
    // per page changes
    private ZeilenText[] zeilenTexte = new ZeilenText[0];
    private List<Row> zeilenTexteListe;
    private int zeilenTexteStart = -1;
    private int zeilenTexteProSeite = -1;

    /**
     * The three questions a spread can answer.
     *
     * The profit per unit says how much a single pass brings in; the margin
     * says how much money is tied up for it; the daily value says what the item
     * yields at all. Depending on the question something different is at the top, and none of the three
     * rankings is the right one for everyone.
     */
    private enum Sort {
        PROFIT("Profit"),
        MARGIN("Margin"),
        PER_DAY("Per day");

        final String label;

        Sort(String label) {
            this.label = label;
        }
    }

    private final Screen parent;

    public FlipProfitScreen(Screen parent) {
        super(Component.literal("Bazaar flips"));
        this.parent = parent;
    }

    private static ModConfig.BazaarCategory cfg() {
        return ModConfig.INSTANCE.inventory.bazaarAuction.flips;
    }

    private int left() {
        return (width - LIST_WIDTH) / 2;
    }

    private int perPage() {
        return Math.max(1, (height - 70 - listTop) / ROW_HEIGHT);
    }

    private void invalidate() {
        cached = null;
    }

    private List<Row> visible() {
        if (cached != null) return cached;

        List<Row> alle = BazaarFlips.rows(cfg().tax.percent, (long) cfg().minPerDay);
        List<Row> out = new ArrayList<>(alle.size());
        String suche = search.toLowerCase(Locale.ROOT);
        for (Row row : alle) {
            if (!suche.isEmpty() && !row.name().toLowerCase(Locale.ROOT).contains(suche)) continue;
            out.add(row);
        }
        switch (sort) {
            case MARGIN -> out.sort((a, b) -> Double.compare(b.margin(), a.margin()));
            case PER_DAY -> out.sort((a, b) -> Double.compare(b.perDay(), a.perDay()));
            default -> {
                // already ranked by profit
            }
        }
        cached = out;
        return cached;
    }

    private int pageCount() {
        return Math.max(1, (visible().size() + perPage() - 1) / perPage());
    }

    /**
     * The composed texts of the frame (status line, "Nothing found"): built only when their sources change (number of goods,
     * age of the live state, search text).
     */
    private void texteAktualisieren(int anzahl) {
        int alter = Math.clamp(BazaarLive.ageSeconds(), 0, 999_999);
        long schluessel = anzahl * 1_000_000L + alter;
        if (!info.gilt(schluessel)) {
            info.setze(schluessel, Component.literal(
                            anzahl + " goods worth the spread, live prices "
                            + alter + "s old"
                            + " - buy order and sell offer each outbid by " + BazaarFlips.STEP
                            + ", tax taken off - click a row for /bz")
                    .withStyle(ChatFormatting.DARK_GRAY));
        }
        if (anzahl == 0 && !search.isBlank() && !nichtsGefunden.gilt(0L, search)) {
            nichtsGefunden.setze(0L, search, Component.literal("Nothing found for \"" + search + "\"")
                    .withStyle(ChatFormatting.GRAY));
        }
    }

    /** The texts of the lines on the shown page: calculated when another page or list is shown, otherwise the same field as in the previous frame */
    private void zeilenTexteAktualisieren(List<Row> zeilen, int start, int proSeite) {
        if (zeilen == zeilenTexteListe && start == zeilenTexteStart && proSeite == zeilenTexteProSeite) return;
        int n = Math.max(0, Math.min(proSeite, zeilen.size() - start));
        ZeilenText[] neu = new ZeilenText[n];
        for (int i = 0; i < n; i++) neu[i] = new ZeilenText(zeilen.get(start + i));
        zeilenTexte = neu;
        zeilenTexteListe = zeilen;
        zeilenTexteStart = start;
        zeilenTexteProSeite = proSeite;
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

        Button reihung = Button.builder(
                Component.literal("Sort: " + sort.label).withStyle(ChatFormatting.AQUA),
                button -> {
                    Sort[] alle = Sort.values();
                    sort = alle[(sort.ordinal() + 1) % alle.length];
                    page = 0;
                    invalidate();
                    rebuild();
                }).bounds(left + 226, sucheY, 100, 18).build();
        reihung.setTooltip(Tooltip.create(Component.literal(
                "Profit: coins per item. Margin: profit against the coins tied up - "
                        + "the cheap goods lead here. Per day: profit times the smaller "
                        + "of the two daily amounts, an upper bound you share with "
                        + "everyone running the same orders.")));
        addRenderableWidget(reihung);

        // The tax sits in the settings because it applies to every sale -
        // but it also belongs here: Whoever has it set wrong reads a list
        // whose order is not right for the cheap goods
        addRenderableWidget(Button.builder(
                Component.literal("Tax: " + cfg().tax.percent + "%").withStyle(ChatFormatting.GOLD),
                button -> {
                    ModConfig.SellTax[] alle = ModConfig.SellTax.values();
                    cfg().tax = alle[(cfg().tax.ordinal() + 1) % alle.length];
                    ModConfig.INSTANCE.saveNow();
                    page = 0;
                    invalidate();
                    rebuild();
                }).bounds(left + 330, sucheY, 100, 18).build());

        addRenderableWidget(Button.builder(
                Component.literal("Min/day: " + ItemValue.format((long) cfg().minPerDay))
                        .withStyle(ChatFormatting.GRAY),
                button -> {
                    // The steps by which one really decides: no filter at all,
                    // "it moves", "sells well", "sells constantly"
                    float[] stufen = {0f, 100f, 1000f, 10000f, 50000f};
                    float jetzt = cfg().minPerDay;
                    float naechste = stufen[0];
                    for (float stufe : stufen) {
                        if (stufe > jetzt) {
                            naechste = stufe;
                            break;
                        }
                    }
                    cfg().minPerDay = naechste;
                    ModConfig.INSTANCE.saveNow();
                    page = 0;
                    invalidate();
                    rebuild();
                }).bounds(left + 434, sucheY, 126, 18).build());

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
                .bounds(left + LIST_WIDTH - 80, unten, 80, 20).build());
    }

    @Override
    public void onClose() {
        if (minecraft != null) minecraft.setScreenAndShow(parent);
    }

    /** A click on a line opens the item in the Bazaar */
    @Override
    public boolean mouseClicked(net.minecraft.client.input.MouseButtonEvent event, boolean doubleClick) {
        if (super.mouseClicked(event, doubleClick)) return true;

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
        minecraft.player.connection.sendCommand("bz " + BazaarFlips.searchName(row.id()));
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
        int alter = BazaarLive.ageSeconds();
        if (alter >= 0 && alter != lastLiveAge) {
            lastLiveAge = alter;
            if (alter <= 1) invalidate();
        }

        int left = left();
        int centerX = width / 2;

        graphics.centeredText(font, FensterText.gold("Bazaar flips"), centerX, 14, 0xFFFFAA00);

        if (!BazaarLive.fresh()) {
            graphics.centeredText(font, FensterText.grau("Fetching the bazaar ..."), centerX, listTop + 20, 0xFFAAAAAA);
            return;
        }

        List<Row> zeilen = visible();
        // The status line is prebuilt and only rebuilt when its numbers change
        texteAktualisieren(zeilen.size());
        graphics.centeredText(font, info.component(), centerX, 28, 0xFF77DD77);

        graphics.text(font, "Item", left + 4, listTop - 12, 0xFF888888, false);
        graphics.text(font, "Buy order", left + 190, listTop - 12, 0xFF888888, false);
        graphics.text(font, "Sell offer", left + 254, listTop - 12, 0xFF888888, false);
        graphics.text(font, "Profit", left + 318, listTop - 12, 0xFF888888, false);
        graphics.text(font, "Margin", left + 374, listTop - 12, 0xFF888888, false);
        // Both sides, not just one: Buying has to happen as well as selling, and
        // an item that goes out a thousand times a day but only comes in ten times
        // leaves your own buy order sitting
        graphics.text(font, "Bought/day", left + 428, listTop - 12, 0xFF888888, false);
        graphics.text(font, "Sold/day", left + 500, listTop - 12, 0xFF888888, false);

        if (zeilen.isEmpty()) {
            graphics.centeredText(font, search.isBlank()
                            ? FensterText.grau("Nothing clears the tax at this daily amount")
                            : nichtsGefunden.component(),
                    centerX, listTop + 20, 0xFFAAAAAA);
            return;
        }

        // The texts of the shown lines are ready (shortened, formatted) and are only rebuilt when lines or page change
        int proSeite = perPage();
        int start = page * proSeite;
        zeilenTexteAktualisieren(zeilen, start, proSeite);
        ZeilenText[] texte = zeilenTexte;
        for (int i = 0; i < texte.length; i++) {
            ZeilenText t = texte[i];
            int y = listTop + i * ROW_HEIGHT;
            if ((i & 1) == 0) graphics.fill(left, y - 3, left + LIST_WIDTH, y + ROW_HEIGHT - 4, 0x30000000);

            graphics.text(font, t.name, left + 4, y, 0xFFFFCC66, false);
            graphics.text(font, t.kauf, left + 190, y, 0xFFFF7777, false);
            graphics.text(font, t.verkauf, left + 254, y, 0xFFAAAAFF, false);
            graphics.text(font, t.gewinn, left + 318, y, 0xFF55FF55, false);
            graphics.text(font, t.marge, left + 374, y, 0xFF55FFFF, false);
            graphics.text(font, t.gekauft, left + 428, y, 0xFFCCCCCC, false);
            graphics.text(font, t.verkauft, left + 500, y, 0xFFCCCCCC, false);
        }

        if (pageCount() > 1) {
            graphics.centeredText(font, FensterText.seite(page, pageCount()), centerX, height - 44, 0xFFAAAAAA);
        }
    }

    /**
     * Shortens, and also copes with no text at all.
     *
     * A missing name once crashed the whole game when a Bazaar item had none
     * in the item list. Names now come from BazaarFlips.nameOf and are never
     * empty - but a window must not die because of one of two thousand items.
     */
    private static String cut(String text, int max) {
        if (text == null) return "";
        return text.length() <= max ? text : text.substring(0, max - 1) + "…";
    }
}
