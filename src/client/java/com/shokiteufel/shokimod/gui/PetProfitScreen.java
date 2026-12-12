package com.shokiteufel.shokimod.gui;

import com.shokiteufel.shokimod.util.ItemValue;
import com.shokiteufel.shokimod.util.PetProfitData;
import com.shokiteufel.shokimod.util.PetProfitData.Row;

import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Which pets are worth leveling, selectable by category.
 *
 * The numbers come precalculated from the web (see {@link PetProfitData}); here they are
 * only selected and displayed. They are ranked by profit per experience point -
 * that is the number that says where the work pays off, not the profit alone: a
 * dragon with three hundred million profit also needs thirty million experience.
 */
public class PetProfitScreen extends Screen {

    private static final int ROW_HEIGHT = 20;
    /** Where the list begins - is pushed down with two rows of tabs */
    private int listTop = 74;
    private static final int LIST_WIDTH = 470;
    /** The category chosen last - survives closing the window */
    private static String category = "";
    /**
     * Only freshly hatched pets - those without a history.
     *
     * That pets were missing was not due to this checkbox: The list itself only carried the best
     * offer per pet, and if that was a level forty one with a better ratio,
     * level 1 did not even make it in. Since 30.09. the scheduled job delivers both.
     */
    private static boolean onlyLevelOne = false;
    /** Pets without candy: the level should be earned, not bought */
    private static boolean noCandy = false;

    private final Screen parent;
    private int page;

    public PetProfitScreen(Screen parent) {
        super(Component.literal("Pet profit"));
        this.parent = parent;
    }

    private int left() {
        return (width - LIST_WIDTH) / 2;
    }

    private int perPage() {
        return Math.max(1, (height - 40 - listTop) / ROW_HEIGHT);
    }

    // The filtered list, built once and kept (before, every question built a new one, and a frame asks several times). Inputs: the list from
    // the web (PetProfitData.rows() is an immutable copy that is replaced by a new one with every new state - its identity
    // is the version counter) and the three switches of this window (category, "Level 1 only", "No pet candy"). Both are compared in every
    // frame, building happens only on a change.
    private List<Row> sichtbar;
    private List<Row> sichtbarQuelle;
    private String sichtbarSparte;
    private boolean sichtbarNurEins;
    private boolean sichtbarOhneBonbon;

    /** The lines of the chosen category, best first */
    private List<Row> visible() {
        // rows() also refetches as long as the window is open (prefetch) - therefore called in every frame, not only when building
        List<Row> quelle = PetProfitData.rows();
        if (sichtbar == null || quelle != sichtbarQuelle || !category.equals(sichtbarSparte)
                || onlyLevelOne != sichtbarNurEins || noCandy != sichtbarOhneBonbon) {
            List<Row> out = new ArrayList<>();
            for (Row row : quelle) {
                if (!category.isEmpty() && !category.equals(row.category())) continue;
                if (onlyLevelOne && row.level() != 1) continue;
                if (noCandy && row.candy() > 0) continue;
                out.add(row);
            }
            sichtbar = out;
            sichtbarQuelle = quelle;
            sichtbarSparte = category;
            sichtbarNurEins = onlyLevelOne;
            sichtbarOhneBonbon = noCandy;
        }
        return sichtbar;
    }

    // Cached texts: built only when their sources change, not in every frame
    /** The gray status line at the top ("123 auctions checked - updated 3 minutes ago ...") */
    private final FensterText.Gemerkt info = new FensterText.Gemerkt();
    /**
     * "updated 3 minutes ago": age() parses the timestamp on every call, so it is asked at most once per second (the age counts in
     * minutes) and there is a new object only when the text changes
     */
    private String standText = "";
    private String standQuelle;
    private long standAt;

    private void texteAktualisieren() {
        long jetzt = System.currentTimeMillis();
        String quelle = PetProfitData.updatedAt();
        if (quelle != standQuelle || jetzt - standAt >= 1_000L) {
            String neu = PetProfitData.age();
            if (!neu.equals(standText)) standText = neu;
            standQuelle = quelle;
            standAt = jetzt;
        }
        long angebote = PetProfitData.auctionsSeen();
        if (!info.gilt(angebote, standText)) {
            info.setze(angebote, standText, Component.literal(
                            angebote + " auctions checked"
                            + (standText.isEmpty() ? "" : " - updated " + standText)
                            + " - click a row to open the auction")
                    .withStyle(ChatFormatting.DARK_GRAY));
        }
    }

    /**
     * The fully formed texts of a line: shortened name, numbers with "k/m/b", color of the rarity.
     *
     * A {@link Row} is immutable (a record), and a new state brings new lines - so the calculation is done once, when the line
     * appears on the page, not in every frame.
     */
    private static final class ZeilenText {
        final String name;
        final int nameFarbe;
        final String stufe;
        final String preis;
        final String gewinn;
        final String ziel;
        final String proXp;

        ZeilenText(Row row) {
            name = cut(row.name(), 30);
            nameFarbe = colour(row.rarity());
            stufe = String.valueOf(row.level());
            preis = ItemValue.format(row.price());
            gewinn = ItemValue.format(row.profit());
            // What the same pet costs ready-made. The dragons go up to 200, there the
            // price of a level hundred one is shown as well - that is where most people get in
            ziel = row.twoTargets()
                    ? ItemValue.format(row.price100()) + "/" + ItemValue.format(row.targetPrice())
                    : ItemValue.format(row.targetPrice());
            proXp = String.format(Locale.US, "%.2f", row.perXp());
        }
    }

    // The texts of the lines on the shown page. Rebuilt when the list (new line objects), the start of the page or the number of lines
    // per page changes
    private ZeilenText[] zeilenTexte = new ZeilenText[0];
    private List<Row> zeilenTexteListe;
    private int zeilenTexteStart = -1;
    private int zeilenTexteProSeite = -1;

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

    private int rowCount() {
        return visible().size();
    }

    private int pageCount() {
        return Math.max(1, (rowCount() + perPage() - 1) / perPage());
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
        sparten.addAll(PetProfitData.categories());

        int x = left;
        for (String sparte : sparten) {
            String beschriftung = sparte.isEmpty() ? "All" : pretty(sparte);
            int breite = Math.max(38, font.width(beschriftung) + 12);
            // What no longer fits in the row goes into the next one. Before, it was
            // dropped - and so exactly Mining was missing, the last in the row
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
                        rebuild();
                    }).bounds(x, y, breite, 18).build();
            knopf.active = !gewaehlt;
            addRenderableWidget(knopf);
            x += breite + 2;
        }

        // The list begins below the last tab. The tabs are eighteen high,
        // below them the column headers need one more line - otherwise they hang in
        // the buttons
        listTop = y + 40;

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
        addRenderableWidget(Button.builder(
                Component.literal((onlyLevelOne ? "☑" : "☐") + " Level 1 only"), button -> {
                    onlyLevelOne = !onlyLevelOne;
                    page = 0;
                    rebuild();
                }).bounds(left, unten, 110, 20).build());

        addRenderableWidget(Button.builder(
                Component.literal((noCandy ? "☑" : "☐") + " No pet candy"), button -> {
                    noCandy = !noCandy;
                    page = 0;
                    rebuild();
                }).bounds(left + 114, unten, 110, 20).build());

        addRenderableWidget(Button.builder(Component.literal("Done"), button -> onClose())
                .bounds(left + LIST_WIDTH - 90, unten, 90, 20).build());
    }

    /**
     * A click on a line opens the auction in the game.
     *
     * Hypixel has /viewauction with the auction's ID for this - it is in the
     * data. The window closes first, otherwise it would lie over what the server
     * opens right away. If the auction has been sold in the meantime, the server says so itself;
     * the list is up to half an hour old.
     */
    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        // Ask the buttons first. Otherwise the list catches a click that was meant for a
        // tab - and instead of the category the topmost auction opened
        if (super.mouseClicked(event, doubleClick)) return true;
        if (PetProfitData.ready()) {
            int start = page * perPage();
            List<Row> zeilen = visible();
            int left = left();
            double x = event.x();
            double y = event.y();
            // Only the list itself counts. The currently chosen tab is a
            // disabled button and passes the click on - without this boundary
            // a second click on the same tab would open the topmost auction
            if (y >= listTop - 3 && x >= left && x <= left + LIST_WIDTH) {
                int index = (int) ((y - listTop + 3) / ROW_HEIGHT);
                if (index >= 0 && index < perPage() && start + index < zeilen.size()) {
                    String auktion = zeilen.get(start + index).auction();
                    if (!auktion.isEmpty() && minecraft != null && minecraft.player != null) {
                        minecraft.setScreenAndShow(null);
                        minecraft.player.connection.sendCommand("viewauction " + auktion);
                        return true;
                    }
                }
            }
        }
        return false;
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        super.extractRenderState(graphics, mouseX, mouseY, partialTick);
        int left = left();
        int centerX = width / 2;

        // Fixed texts: built once per string and shared, not in every frame
        graphics.centeredText(font, FensterText.gold("Best pets to level"), centerX, 14, 0xFFFFAA00);

        if (!PetProfitData.ready()) {
            graphics.centeredText(font, FensterText.grau("Loading the list ..."), centerX, listTop + 20, 0xFFAAAAAA);
            return;
        }

        // The status line is prebuilt and only rebuilt when its numbers or the state change
        texteAktualisieren();
        graphics.centeredText(font, info.component(), centerX, 28, 0xFF888888);

        // Column headers: the same x values as the lines below, so that the two never
        // drift apart
        graphics.text(font, "Pet", left + 4, listTop - 12, 0xFF888888, false);
        graphics.text(font, "Lvl", left + 186, listTop - 12, 0xFF888888, false);
        graphics.text(font, "Buy", left + 216, listTop - 12, 0xFF888888, false);
        graphics.text(font, "Profit", left + 280, listTop - 12, 0xFF888888, false);
        graphics.text(font, "Lv100/200 Price", left + 344, listTop - 12, 0xFF888888, false);
        graphics.text(font, "per XP", left + 424, listTop - 12, 0xFF888888, false);

        List<Row> zeilen = visible();
        // The texts of the shown lines are ready (shortened, formatted, with color) and are only rebuilt when lines or page change
        int proSeite = perPage();
        int start = page * proSeite;
        zeilenTexteAktualisieren(zeilen, start, proSeite);
        ZeilenText[] texte = zeilenTexte;
        for (int i = 0; i < texte.length; i++) {
            ZeilenText t = texte[i];
            int y = listTop + i * ROW_HEIGHT;
            if ((i & 1) == 0) graphics.fill(left, y - 3, left + LIST_WIDTH, y + ROW_HEIGHT - 4, 0x30000000);

            graphics.text(font, t.name, left + 4, y, t.nameFarbe, false);
            graphics.text(font, t.stufe, left + 186, y, 0xFFCCCCCC, false);
            graphics.text(font, t.preis, left + 216, y, 0xFFCCCCCC, false);
            graphics.text(font, t.gewinn, left + 280, y, 0xFF55FF55, false);
            graphics.text(font, t.ziel, left + 344, y, 0xFF55FFFF, false);
            graphics.text(font, t.proXp, left + 424, y, 0xFFFFAA00, false);
        }

        drawFooter(graphics, centerX, zeilen.size());
    }

    private void drawFooter(GuiGraphicsExtractor graphics, int centerX, int anzahl) {
        if (anzahl == 0) {
            graphics.centeredText(font, FensterText.grau("Nothing worth levelling here right now"), centerX, listTop + 20, 0xFFAAAAAA);
        }
        int seiten = Math.max(1, (anzahl + perPage() - 1) / perPage());
        if (seiten > 1) {
            // Centered between the two arrows and above the button row. Before, it was
            // at height-22 and thus right in the middle of the "No pet candy" button
            graphics.centeredText(font, FensterText.seite(page, seiten), centerX, height - 44, 0xFFAAAAAA);
        }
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

    @Override
    public void onClose() {
        if (minecraft != null) minecraft.setScreenAndShow(parent);
    }
}
