package com.shokiteufel.shokimod.gui;

import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.scanner.ShardStock;
import com.shokiteufel.shokimod.util.BazaarLive;
import com.shokiteufel.shokimod.util.ItemValue;
import com.shokiteufel.shokimod.util.ShardProfitData;
import com.shokiteufel.shokimod.util.ShardProfitData.Row;

import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Which shard fusions yield something, selectable by category.
 *
 * The prices come ready from the web (see {@link ShardProfitData}), the calculation is done
 * here: For ingredients and result there are two trading routes each, and they can be mixed
 * freely. That is why the profit is not in the data - it depends on a choice that
 * only the player can make, and changes with it by millions.
 *
 * It is ranked by the profit on the chosen route, not by the one that looked best in the
 * data: Otherwise a fusion would be at the top that is not
 * worth it at all for the viewer.
 */
public class ShardProfitScreen extends Screen {

    private static final int ROW_HEIGHT = 20;
    private static final int LIST_WIDTH = 560;
    /** Where the list begins - is pushed down with two rows of tabs */
    private int listTop = 74;
    /** The category chosen last - survives closing the window */
    private static String category = "";
    /** Only fusions that really yield something on the chosen route */
    private static boolean onlyProfitable = true;
    /**
     * Only fusions whose ingredients are in storage.
     *
     * Answers the other question: not "what is best" but "what can I
     * make now". Requires a look into the Hunting Box - without it the
     * switch has no effect, and the window says so too.
     */
    private static boolean onlyOwned = false;
    /** What is searched for - empty means: everything */
    private static String search = "";
    /**
     * Searches only the ingredients, not the result.
     *
     * Two different questions: "what can I make from this shard" and "how do I
     * get this shard". Whoever means the first does not want to see the fusions that
     * only produce it.
     */
    private static boolean searchInputsOnly = false;

    /**
     * Nobody reads through more lines.
     *
     * It is ranked by profit; what comes after is either worse or
     * equally good. The limit also keeps sorting small when someone browses through
     * everything without a search term and without a category
     */
    private static final int LIMIT = 2000;

    private final Screen parent;
    private EditBox searchBox;
    private List<Row> cached;
    /** How old the live state was at the last frame - for recalculating */
    private int lastLiveAge = -1;
    /** Was the profit limit bypassed because otherwise nothing would be shown? */
    private boolean fallbackShown = false;
    private int page;
    /** Counts how often a new live state has arrived (the age got smaller) - the "Sold/day" column depends on it */
    private int liveStand;

    // Cached texts: built only when their sources change, not in every frame
    /** The line for the stock switch ("12 of 46 shards matched ...") - as a string, it is drawn with graphics.text */
    private final FensterText.Gemerkt bestand = new FensterText.Gemerkt();
    private String bestandText = "";
    private int bestandFarbe = 0xFFFFAA00;
    /** The gray line at the top ("40 of 128000 combinations shown - live prices, 3s old") */
    private final FensterText.Gemerkt preisZeile = new FensterText.Gemerkt();
    /** Why the list is empty - calculated over all combinations, therefore only with new stock or new fusion data */
    private final FensterText.Gemerkt leerGrund = new FensterText.Gemerkt();
    /**
     * The age statements ("5 minutes ago") move on with the clock. They are reread at most once per second, and the result
     * stays the same String object as long as the text is the same - whether the line is rebuilt depends on that.
     */
    private long alterSekunde = Long.MIN_VALUE;
    private String bestandAlter = "";
    private String preisAlter = "";

    /**
     * The fully formed texts of a line: shortened names, numbers with "k/m/b", colors.
     *
     * A line does not change as long as it is the same {@link Row} (prices and amounts are in it) and the same trading routes apply;
     * only the daily volume comes from the live prices. So the calculation is done once, when the line appears on the page, not in every frame.
     */
    private static final class ZeilenText {
        final String zeile;
        final int zeileFarbe;
        final String ergebnis;
        final int ergebnisFarbe;
        final String kosten;
        final String erloes;
        final String gewinn;
        final int gewinnFarbe;
        final String tag;
        final int tagFarbe;

        ZeilenText(Row row, boolean kaufen, boolean verkaufen, long proTag) {
            long gewinnWert = row.profit(kaufen, verkaufen);
            // How often this works with the stock - put in front and short, so that it
            // does not blow up the line. Without the stock filter nothing is shown there
            String text = row.affordable() >= 0
                    ? "(" + row.affordable() + ") " + row.recipe()
                    : row.recipe();
            zeile = cut(text, 44);
            zeileFarbe = row.affordable() > 0 ? 0xFFCCCCCC : 0xFF999999;
            ergebnis = cut(row.yield(), 17);
            ergebnisFarbe = colour(row.rarity());
            kosten = ItemValue.format(row.cost(kaufen));
            erloes = ItemValue.format(row.revenue(verkaufen));
            gewinn = ItemValue.format(gewinnWert);
            gewinnFarbe = gewinnWert > 0 ? 0xFF55FF55 : 0xFFFF5555;
            // The daily volume comes from the live data; the saved file does not
            // carry it. If there is none, a dash is shown here instead of a number
            // that nobody could verify
            tag = proTag < 0 ? "-" : ItemValue.format(proTag);
            tagFarbe = mengeFarbe(proTag);
        }
    }

    // The texts of the lines on the shown page. Rebuilt when the list (new line objects), the start of the page, the number of lines per
    // page, the trading routes, the live status of the prices or the live state changes
    private ZeilenText[] zeilenTexte = new ZeilenText[0];
    private List<Row> zeilenTexteListe;
    private int zeilenTexteStart = -1;
    private int zeilenTexteProSeite = -1;
    private boolean zeilenTexteKaufen;
    private boolean zeilenTexteVerkaufen;
    private boolean zeilenTexteLive;
    private int zeilenTexteStand = -1;

    public ShardProfitScreen(Screen parent) {
        super(Component.literal("Shard fusions"));
        this.parent = parent;
    }

    private static ModConfig.FusionCategory cfg() {
        return ModConfig.INSTANCE.hunting.fusion;
    }

    /** Are the ingredients bought instantly? */
    private static boolean instantBuy() {
        return cfg().ingredientMode == ModConfig.FusionCategory.BuyMode.INSTANT_BUY;
    }

    /** Is the result sold instantly? */
    private static boolean instantSell() {
        return cfg().resultMode == ItemValue.PriceMode.INSTANT_SELL;
    }

    private int left() {
        return (width - LIST_WIDTH) / 2;
    }

    private int perPage() {
        return Math.max(1, (height - 40 - listTop) / ROW_HEIGHT);
    }

    /**
     * The selection, kept.
     *
     * Behind it, all 128,000 combinations are run through. That takes milliseconds -
     * but while drawing, the window asks several times for the line count, page count and
     * content, and three times per frame would have turned milliseconds into stutter.
     * It is only recalculated when something about the settings has changed.
     */
    private List<Row> visible() {
        if (cached == null) {
            cached = ShardProfitData.select(
                    category, search, searchInputsOnly,
                    onlyOwned ? ShardStock.counts() : null,
                    onlyProfitable, instantBuy(), instantSell(), LIMIT);
            fallbackShown = false;

            // What you can make from your own stock is the answer even when
            // none of it makes a profit. Otherwise the profit filter leaves the list
            // empty - and "nothing is worth it" simply does not answer the question "what can I
            // make now". So once more, without it
            if (cached.isEmpty() && onlyOwned && onlyProfitable && ShardStock.known()) {
                cached = ShardProfitData.select(
                        category, search, searchInputsOnly,
                        ShardStock.counts(), false, instantBuy(), instantSell(), LIMIT);
                fallbackShown = !cached.isEmpty();
            }
        }
        return cached;
    }

    /** After every change to the settings the old selection no longer applies */
    private void invalidate() {
        cached = null;
    }

    private int rowCount() {
        return visible().size();
    }

    private int pageCount() {
        return Math.max(1, (rowCount() + perPage() - 1) / perPage());
    }

    /**
     * Reread the age statements - at most once per second. Both sources calculate from the clock (ShardProfitData.age() parses a
     * timestamp for that), and the wording ("just now", "5 minutes ago") changes only rarely; whoever takes it as a key builds the text
     * only then anew.
     */
    private void alterAktualisieren() {
        long sekunde = System.currentTimeMillis() / 1000L;
        if (sekunde == alterSekunde) return;
        alterSekunde = sekunde;
        String bestandNeu = ShardStock.age();
        if (!bestandNeu.equals(bestandAlter)) bestandAlter = bestandNeu;
        String preisNeu = ShardProfitData.age();
        if (!preisNeu.equals(preisAlter)) preisAlter = preisNeu;
    }

    /**
     * The composed texts of the frame (stock line, price line, "why empty"): built only when their sources change - stock,
     * fusion data, number of lines, live status and age of the prices, age statement.
     *
     * @param live      is there a fresh live state
     * @param liveAlter how old it is, in seconds
     */
    private void texteAktualisieren(boolean live, int liveAlter) {
        alterAktualisieren();
        int daten = ShardProfitData.combinations();
        int zeilenAnzahl = rowCount();

        // What the stock switch currently means - otherwise you wonder about an empty list
        if (onlyOwned) {
            if (!ShardStock.known()) {
                bestandText = "Nothing counted yet - open the box and page through it";
                bestandFarbe = 0xFFFFAA00;
            } else {
                long schluessel = ShardStock.stand() * 1_000_000L + daten % 1_000_000L;
                if (!bestand.gilt(schluessel, bestandAlter)) {
                    // Three pieces of information, and each answers its own question: How many
                    // kinds are there, how many of them does the fusion list know, and across
                    // how many pages was it counted. The last one is the most important -
                    // only what was shown in the window is read, and whoever does not turn pages
                    // has only caught the first page
                    int erkannt = ShardProfitData.matched(ShardStock.counts());
                    bestand.setze(schluessel, bestandAlter,
                            erkannt + " of " + ShardStock.kinds() + " shards matched over "
                                    + ShardStock.pages() + " page(s), seen " + bestandAlter);
                    bestandFarbe = erkannt == 0 ? 0xFFFF5555 : 0xFF55FF55;
                }
                bestandText = bestand.text();
            }
        }

        // Where the prices currently come from. The difference is no small matter:
        // seconds against minutes, and with shards a lot moves within minutes.
        // Live counts the age in seconds (the key has it), otherwise the age statement of the price file (its String is the reference)
        long preisSchluessel = zeilenAnzahl * 4_000_000L + daten % 4_000_000L;
        preisSchluessel = preisSchluessel * 2 + (live ? 1 : 0);
        preisSchluessel = preisSchluessel * 1_000_000L + (live ? Math.clamp(liveAlter, 0, 999_999) : 0);
        String preisBezug = live ? null : preisAlter;
        if (!preisZeile.gilt(preisSchluessel, preisBezug)) {
            String preisStand = live
                    ? "live prices, " + liveAlter + "s old"
                    : "prices " + preisAlter;
            preisZeile.setze(preisSchluessel, preisBezug, Component.literal(
                            zeilenAnzahl + " of " + daten
                            + " combinations shown - " + preisStand)
                    .withStyle(ChatFormatting.DARK_GRAY));
        }

        // With the stock filter an empty list has other reasons than without it, and
        // "try the other route" would simply be wrong there. The reason is counted over all combinations - so only anew when
        // the stock or the fusion data changes
        if (zeilenAnzahl == 0) {
            boolean ausBestand = onlyOwned && ShardStock.known();
            long leerSchluessel = (ShardStock.stand() * 1_000_000L + daten % 1_000_000L) * 2 + (ausBestand ? 1 : 0);
            if (!leerGrund.gilt(leerSchluessel)) {
                String grund = ausBestand
                        ? ShardProfitData.explainEmpty(ShardStock.counts())
                        : "";
                if (grund.isEmpty()) {
                    grund = "Nothing pays off on this route right now - try the other one";
                }
                leerGrund.setze(leerSchluessel, Component.literal(grund).withStyle(ChatFormatting.GRAY));
            }
        }
    }

    /**
     * The texts of the lines on the shown page: calculated when another page or list is shown, the trading routes or the
     * live prices change (Sold/day) - otherwise the same field as in the previous frame comes back.
     */
    private void zeilenTexteAktualisieren(List<Row> zeilen, int start, int proSeite, boolean kaufen, boolean verkaufen, boolean live) {
        if (zeilen == zeilenTexteListe && start == zeilenTexteStart && proSeite == zeilenTexteProSeite
                && kaufen == zeilenTexteKaufen && verkaufen == zeilenTexteVerkaufen
                && live == zeilenTexteLive && liveStand == zeilenTexteStand) {
            return;
        }
        int n = Math.max(0, Math.min(proSeite, zeilen.size() - start));
        ZeilenText[] neu = new ZeilenText[n];
        for (int i = 0; i < n; i++) {
            Row row = zeilen.get(start + i);
            neu[i] = new ZeilenText(row, kaufen, verkaufen, BazaarLive.soldPerDay(row.resultBazaarId()));
        }
        zeilenTexte = neu;
        zeilenTexteListe = zeilen;
        zeilenTexteStart = start;
        zeilenTexteProSeite = proSeite;
        zeilenTexteKaufen = kaufen;
        zeilenTexteVerkaufen = verkaufen;
        zeilenTexteLive = live;
        zeilenTexteStand = liveStand;
    }

    private void rebuild() {
        clearWidgets();
        init();
    }

    @Override
    protected void init() {
        int left = left();
        int y = 46;

        // "All" and one button each for the categories that really occur
        List<String> sparten = new ArrayList<>();
        sparten.add("");
        sparten.addAll(ShardProfitData.categories());

        int x = left;
        for (String sparte : sparten) {
            String beschriftung = sparte.isEmpty() ? "All" : pretty(sparte);
            int breite = Math.max(38, font.width(beschriftung) + 12);
            // What no longer fits in the row goes into the next one
            if (x + breite > left + LIST_WIDTH) {
                x = left;
                y += 20;
            }
            boolean gewaehlt = sparte.equals(category);
            Button knopf = Button.builder(
                    Component.literal(beschriftung).withStyle(
                            gewaehlt ? ChatFormatting.YELLOW : ChatFormatting.GRAY),
                    button -> {
                        category = sparte;
                        page = 0;
                        invalidate();
                        rebuild();
                    }).bounds(x, y, breite, 18).build();
            knopf.active = !gewaehlt;
            addRenderableWidget(knopf);
            x += breite + 2;
        }

        // The list begins below the last tab, with room for the search field
        // and the column headers below it
        int sucheY = y + 24;
        // One line more than before: Below it is what the box has yielded
        listTop = y + 76;

        searchBox = new EditBox(font, left, sucheY, 178, 18, Component.literal("Search"));
        searchBox.setHint(Component.literal("Search a shard ..."));
        searchBox.setMaxLength(40);
        searchBox.setValue(search);
        searchBox.setResponder(text -> {
            search = text == null ? "" : text.trim();
            page = 0;
            invalidate();
        });
        addRenderableWidget(searchBox);

        // Where to search: everywhere, or only in the ingredients
        addRenderableWidget(Button.builder(
                Component.literal(searchInputsOnly ? "as ingredient" : "anywhere")
                        .withStyle(ChatFormatting.AQUA),
                button -> {
                    searchInputsOnly = !searchInputsOnly;
                    page = 0;
                    invalidate();
                    rebuild();
                }).bounds(left + 182, sucheY, 96, 18).build());

        // Only what is in storage. The switch stays visible even if the box has never been
        // looked into - otherwise you look for it and do not find it
        addRenderableWidget(Button.builder(
                Component.literal((onlyOwned ? "☑" : "☐") + " Only what I have")
                        .withStyle(ShardStock.known() ? ChatFormatting.WHITE : ChatFormatting.DARK_GRAY),
                button -> {
                    onlyOwned = !onlyOwned;
                    page = 0;
                    invalidate();
                    rebuild();
                }).bounds(left + 282, sucheY, 124, 18).build());

        // The way to the box, directly from here. Without it there is only the request
        // to open it - and you first have to close the window to follow it
        addRenderableWidget(Button.builder(
                Component.literal(ShardStock.known() ? "Refresh box" : "Open box")
                        .withStyle(ShardStock.known() ? ChatFormatting.GRAY : ChatFormatting.YELLOW),
                button -> openBox()).bounds(left + LIST_WIDTH - 90, sucheY, 90, 18).build());

        int unten = height - 28;
        // The arrows left and right of the page number, not in the corner: Where you are
        // and how to get further belong together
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

        // The two trading routes, each switchable on its own. They are here and
        // not only in the settings, because you compare them while reading the list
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

        addRenderableWidget(Button.builder(
                Component.literal((onlyProfitable ? "☑" : "☐") + " Profit only"), button -> {
                    onlyProfitable = !onlyProfitable;
                    page = 0;
                    invalidate();
                    rebuild();
                }).bounds(left + 320, unten, 90, 20).build());

        addRenderableWidget(Button.builder(Component.literal("Done"), button -> onClose())
                .bounds(left + LIST_WIDTH - 80, unten, 80, 20).build());
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        super.extractRenderState(graphics, mouseX, mouseY, partialTick);
        // As long as someone is looking, the prices are fetched directly from Hypixel.
        // Outside this window that does not happen - five hundred kilobytes
        // every fifteen seconds for numbers nobody looks at would be nonsense
        BazaarLive.wanted();
        // Fresh prices mean different numbers, so the selection has to be
        // recalculated. The timestamp says when that is necessary
        int alter = BazaarLive.ageSeconds();
        if (alter >= 0 && alter != lastLiveAge) {
            // A smaller age than before means: a new state has arrived - the line texts (Sold/day) depend on it
            if (alter < lastLiveAge) liveStand++;
            lastLiveAge = alter;
            if (alter <= 1) invalidate();
        }
        int left = left();
        int centerX = width / 2;

        // Fixed texts come from the cache (one shared Component per string)
        graphics.centeredText(font, FensterText.gold("Shard fusions"), centerX, 14, 0xFFFFAA00);

        if (!ShardProfitData.ready()) {
            graphics.centeredText(font, FensterText.grau("Loading the list ..."), centerX, listTop + 20, 0xFFAAAAAA);
            return;
        }

        // Stock line, price line and "why empty" are prebuilt and are only rebuilt when their sources change
        boolean live = BazaarLive.fresh();
        texteAktualisieren(live, alter);

        // What the stock switch currently means - otherwise you wonder about
        // an empty list
        if (onlyOwned) {
            graphics.text(font, bestandText, left + 4, listTop - 32, bestandFarbe, false);
        }

        // Where the prices currently come from (the line itself is built by texteAktualisieren)
        graphics.centeredText(font, preisZeile.component(), centerX, 28, live ? 0xFF77DD77 : 0xFF888888);

        graphics.text(font, "Fusion", left + 4, listTop - 12, 0xFF888888, false);
        graphics.text(font, "Result", left + 210, listTop - 12, 0xFF888888, false);
        graphics.text(font, "Cost", left + 320, listTop - 12, 0xFF888888, false);
        graphics.text(font, "Sells for", left + 380, listTop - 12, 0xFF888888, false);
        graphics.text(font, "Profit", left + 444, listTop - 12, 0xFF888888, false);
        // How many units of the result sell daily. The profit alone does not
        // say whether the shard moves at all - whoever fuses twenty and
        // sells two a day sits on them for a week
        graphics.text(font, "Sold/day", left + 506, listTop - 12, 0xFF888888, false);

        boolean kaufen = instantBuy();
        boolean verkaufen = instantSell();
        List<Row> zeilen = visible();
        // The texts of the shown lines are ready (shortened, formatted, with color) and are only rebuilt when lines, page,
        // trading routes or live prices change
        int proSeite = perPage();
        int start = page * proSeite;
        zeilenTexteAktualisieren(zeilen, start, proSeite, kaufen, verkaufen, live);
        ZeilenText[] texte = zeilenTexte;
        for (int i = 0; i < texte.length; i++) {
            ZeilenText t = texte[i];
            int y = listTop + i * ROW_HEIGHT;
            if ((i & 1) == 0) graphics.fill(left, y - 3, left + LIST_WIDTH, y + ROW_HEIGHT - 4, 0x30000000);

            graphics.text(font, t.zeile, left + 4, y, t.zeileFarbe, false);
            graphics.text(font, t.ergebnis, left + 210, y, t.ergebnisFarbe, false);
            graphics.text(font, t.kosten, left + 320, y, 0xFFFF7777, false);
            graphics.text(font, t.erloes, left + 380, y, 0xFFAAAAFF, false);
            graphics.text(font, t.gewinn, left + 444, y, t.gewinnFarbe, false);
            graphics.text(font, t.tag, left + 506, y, t.tagFarbe, false);
        }

        drawFooter(graphics, centerX);
    }

    private void drawFooter(GuiGraphicsExtractor graphics, int centerX) {
        // Without this sentence it would look as if the profit filter were broken
        if (fallbackShown) {
            graphics.centeredText(font, FensterText.gelb(
                    "Nothing from your box pays off - showing what you could make anyway"), centerX, listTop - 20, 0xFFFFAA00);
        }
        if (rowCount() == 0) {
            // The sentence is ready in leerGrund (texteAktualisieren, before this call in the same frame)
            graphics.centeredText(font, leerGrund.component(), centerX, listTop + 20, 0xFFFFAA00);
        }
        if (pageCount() > 1) {
            // Just above the button row. The buttons are at height-28 and are
            // twenty high; twelve above that the line is clear, without wandering
            // half the screen upwards
            // Centered between the two arrows, at their height
            graphics.centeredText(font, FensterText.seite(page, pageCount()), centerX, height - 44, 0xFFAAAAAA);
        }
    }

    /**
     * The color of the daily volume.
     *
     * Red means: Almost nothing moves here, and a profit on paper is of
     * little use if the item sits for days. The thresholds are rough and are only
     * meant to guide the eye.
     */
    private static int mengeFarbe(long proTag) {
        if (proTag < 0) return 0xFF666666;
        if (proTag < 100) return 0xFFFF5555;
        if (proTag < 1000) return 0xFFFFAA00;
        return 0xFF55FF55;
    }

    /** The color of the rarity, as in the game */
    private static int colour(String rarity) {
        return switch (rarity) {
            case "COMMON" -> 0xFFFFFFFF;
            case "UNCOMMON" -> 0xFF55FF55;
            case "RARE" -> 0xFF5555FF;
            case "EPIC" -> 0xFFAA00AA;
            case "LEGENDARY" -> 0xFFFFAA00;
            case "MYTHIC" -> 0xFFFF55FF;
            case "DIVINE" -> 0xFF55FFFF;
            default -> 0xFFCCCCCC;
        };
    }

    /** "FISHING" reads as "Fishing" */
    private static String pretty(String sparte) {
        if (sparte.length() < 2) return sparte;
        return sparte.charAt(0) + sparte.substring(1).toLowerCase(Locale.ROOT);
    }

    private static String cut(String text, int max) {
        return text.length() <= max ? text : text.substring(0, max - 1) + "…";
    }

    /**
     * Open the Hunting Box.
     *
     * The window closes first, otherwise it would lie over what the server
     * opens right away - the same rule as when jumping into an auction.
     */
    private void openBox() {
        if (minecraft == null || minecraft.player == null) return;
        minecraft.setScreenAndShow(null);
        minecraft.player.connection.sendCommand("huntingbox");
    }

    @Override
    public void onClose() {
        if (minecraft != null) minecraft.setScreenAndShow(parent);
    }

    /**
     * The list should move along with the search text immediately.
     *
     * The responder only sets the text; but the page number and the buttons below depend
     * on the number of matches. Rebuilding happens only here, after the key press - during
     * the responder the field itself would still be in progress.
     */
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
}
