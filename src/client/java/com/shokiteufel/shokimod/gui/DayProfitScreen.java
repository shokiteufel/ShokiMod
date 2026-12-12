package com.shokiteufel.shokimod.gui;

import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.data.ModConfig.DayRecord;
import com.shokiteufel.shokimod.handler.ProfitLog;
import com.shokiteufel.shokimod.handler.ProfitTracker;
import com.shokiteufel.shokimod.util.ItemValue;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * What the past days have yielded.
 *
 * The daily value in the box starts again at zero every morning, and until now that was
 * a loss: whoever wanted to know whether yesterday's round had paid off could only
 * guess. At the day change the state now moves into the archive, and here it is.
 *
 * It is computed with the prices of back then: the log (see ProfitLog) records for every item what it was
 * worth on the day of the finds. Only where no price is recorded - days from before the log, or no price known -
 * does today's apply. Up to 2.0.5 today's applied to all days.
 */
public class DayProfitScreen extends Screen {

    private static final int ROW_HEIGHT = 20;
    private static final int LIST_WIDTH = 420;
    private static final int LIST_TOP = 74;
    private static final DateTimeFormatter TAG = DateTimeFormatter.ofPattern("EEE, dd.MM.yyyy");
    /** For periods: without weekday, it says nothing there */
    private static final DateTimeFormatter KURZ = DateTimeFormatter.ofPattern("dd.MM.");
    /** Only the time of day - for records that did not start at the reset hour */
    private static final DateTimeFormatter UHR = DateTimeFormatter.ofPattern("HH:mm");

    /** Which summary is currently shown */
    private enum Tab {
        DAYS("Days"),
        YEARS("SkyBlock year"),
        MAYORS("Mayor");

        final String label;

        Tab(String label) {
            this.label = label;
        }
    }

    /** Persists beyond closing - whoever was at the year wants to continue there */
    private static Tab tab = Tab.DAYS;

    private final Screen parent;
    private int page;

    public DayProfitScreen(Screen parent) {
        super(Component.literal("Day profit"));
        this.parent = parent;
    }

    private int left() {
        return (width - LIST_WIDTH) / 2;
    }

    private int perPage() {
        return Math.max(1, (height - 60 - LIST_TOP) / ROW_HEIGHT);
    }

    /** The running day first, then the completed ones */
    private List<DayRecord> days() {
        return allDays();
    }

    /** The same without a window - for the jump from chat into a specific year */
    static List<DayRecord> allDays() {
        List<DayRecord> out = new ArrayList<>();
        ModConfig.ProfitCategory cfg = ProfitTracker.cfg();
        if (!cfg.dayCounts.isEmpty()) {
            // With the prices that the day records at its close - so that the number does not jump at six o'clock
            out.add(new DayRecord(cfg.dayStartedAt, cfg.dayUptimeMillis, cfg.dayCounts,
                    com.shokiteufel.shokimod.util.SkyBlockYear.mayor(),
                    ProfitTracker.frozenCoins(cfg.dayCounts, cfg.dayCoins)));
        }
        out.addAll(ProfitTracker.history());
        return out;
    }

    /**
     * Everything that came together in one SkyBlock year - or null if there is nothing of it.
     *
     * Needed for the jump from the line that is in chat at the turn of the year:
     * it does not lead into the list of years but straight into the items of the one
     * that has just ended.
     */
    public static DayRecord yearRecord(int jahr) {
        for (DayRecord zeile : group(allDays(), Tab.YEARS)) {
            if (com.shokiteufel.shokimod.util.SkyBlockYear.yearOf(zeile.start) == jahr) return zeile;
        }
        return null;
    }

    /**
     * The lines of the selected tab.
     *
     * Years are calculated: 124 hours, fixed boundaries. Terms of office are not - a
     * mayor does govern for exactly one year, but starts somewhere in the middle of the
     * calendar with it and stops there again. Grouping by year would therefore
     * cut every term of office into two halves.
     *
     * So it is not calculated but read: the days carry the name that applied on
     * them, and a change of name is the end of a term of office. If the same
     * mayor comes back years later, that is two terms and two lines - the way
     * it was.
     */
    private List<DayRecord> rows() {
        long now = System.currentTimeMillis();
        if (rowsMemo != null && rowsMemoTab == tab && rowsMemoVersion == ProfitLog.version()
                && now - rowsMemoAt < ROWS_MEMO_MILLIS) {
            return rowsMemo;
        }
        List<DayRecord> fresh = group(days(), tab);
        java.util.IdentityHashMap<DayRecord, Double> werte = new java.util.IdentityHashMap<>();
        for (DayRecord tag : fresh) werte.put(tag, ProfitTracker.worthOf(tag));
        rowsMemo = fresh;
        rowsWorth = werte;
        rowsMemoTab = tab;
        rowsMemoVersion = ProfitLog.version();
        rowsMemoAt = now;
        return fresh;
    }

    /**
     * The lines, briefly cached.
     *
     * The screen asks for them several times per frame, and every request regrouped all days with all items - with thirty
     * days with hundreds of items several thousand calculations per frame. One second is enough: the running day changes
     * slowly, and a tab change empties the cache.
     */
    private List<DayRecord> rowsMemo = null;
    private java.util.IdentityHashMap<DayRecord, Double> rowsWorth = new java.util.IdentityHashMap<>();
    private Tab rowsMemoTab = null;
    private int rowsMemoVersion = -1;
    private long rowsMemoAt = 0L;
    private static final long ROWS_MEMO_MILLIS = 1_000L;

    /** The finished texts of the lines on the shown page, and what they were built for (list, page, lines per page) */
    private ZeilenText[] zeilenTexte = new ZeilenText[0];
    private List<DayRecord> texteQuelle;
    private int texteSeite = -1;
    private int texteProSeite = -1;

    /** The same calculation without a window - that way it can be tested without a running game */
    static List<DayRecord> group(List<DayRecord> tage, Tab welcher) {
        if (welcher == Tab.DAYS) return tage;
        if (welcher == Tab.MAYORS) return terms(tage);

        Map<Integer, DayRecord> jahre = new LinkedHashMap<>();
        for (DayRecord tag : tage) {
            int jahr = com.shokiteufel.shokimod.util.SkyBlockYear.yearOf(tag.start);
            DayRecord ziel = jahre.computeIfAbsent(jahr, j -> new DayRecord(
                    com.shokiteufel.shokimod.util.SkyBlockYear.startOf(j), 0L, Map.of(), tag.mayor));
            dazu(ziel, tag);
        }
        return new ArrayList<>(jahre.values());
    }

    /**
     * The terms of office, newest first.
     *
     * The day list is walked from new to old; as long as the name stays the same,
     * the days belong together. The beginning of the line is the oldest day in it, so
     * that the label says from when counting started.
     */
    static List<DayRecord> terms(List<DayRecord> tage) {
        List<DayRecord> out = new ArrayList<>();
        String laufend = null;
        DayRecord ziel = null;
        for (DayRecord tag : tage) {
            String name = tag.mayor == null || tag.mayor.isBlank() ? "?" : tag.mayor;
            if (ziel == null || !name.equals(laufend)) {
                ziel = new DayRecord(tag.start, 0L, Map.of(), tag.mayor);
                out.add(ziel);
                laufend = name;
            }
            dazu(ziel, tag);
            // The oldest day of the group determines since when it has been running
            if (tag.start > 0 && tag.start < ziel.start) ziel.start = tag.start;
            ziel.ende = Math.max(ziel.ende, tag.start);
        }
        return out;
    }

    /** Add a day onto a line */
    private static void dazu(DayRecord ziel, DayRecord tag) {
        ziel.add(tag);
    }

    private int pageCount() {
        return Math.max(1, (rows().size() + perPage() - 1) / perPage());
    }

    @Override
    protected void init() {
        page = Math.min(page, pageCount() - 1);
        int unten = height - 30;
        int left = left();

        // The tabs: the same button that currently applies is disabled
        int x = left;
        for (Tab eintrag : Tab.values()) {
            Button knopf = Button.builder(Component.literal(eintrag.label), button -> {
                tab = eintrag;
                page = 0;
                rowsMemo = null;
                rebuild();
            }).bounds(x, 40, 130, 20).build();
            knopf.active = tab != eintrag;
            addRenderableWidget(knopf);
            x += 134;
        }

        if (pageCount() > 1) {
            addRenderableWidget(Button.builder(Component.literal("◀"), button -> {
                page = (page - 1 + pageCount()) % pageCount();
                rebuild();
            }).bounds(left, unten, 20, 20).build());
            addRenderableWidget(Button.builder(Component.literal("▶"), button -> {
                page = (page + 1) % pageCount();
                rebuild();
            }).bounds(left + 24, unten, 20, 20).build());
        }

        addRenderableWidget(Button.builder(Component.literal("Done"), button -> onClose())
                .bounds(left + LIST_WIDTH - 90, unten, 90, 20).build());
    }

    private void rebuild() {
        clearWidgets();
        init();
    }

    /** A click on a line shows what the day consisted of */
    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (super.mouseClicked(event, doubleClick)) return true;

        List<DayRecord> tage = rows();
        int start = page * perPage();
        int left = left();
        if (event.y() >= LIST_TOP - 3 && event.x() >= left && event.x() <= left + LIST_WIDTH) {
            int index = (int) ((event.y() - LIST_TOP + 3) / ROW_HEIGHT);
            if (index >= 0 && index < perPage() && start + index < tage.size()) {
                DayRecord tag = tage.get(start + index);
                if (minecraft != null) minecraft.setScreenAndShow(new DayItemScreen(this, tag, label(tag)));
                return true;
            }
        }
        return false;
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        super.extractRenderState(graphics, mouseX, mouseY, partialTick);
        int left = left();
        int centerX = width / 2;

        // Fixed texts come from the cache (one shared Component per string), not from a new construction per frame
        graphics.centeredText(font, FensterText.gold("Day profit"), centerX, 14, 0xFFFFAA00);
        graphics.centeredText(font, FensterText.dunkelgrau(
                "Day's own prices - each find counts 30 s of Active - click a row for its items"),
                centerX, 28, 0xFF888888);

        graphics.text(font, switch (tab) {
            case DAYS -> "Day";
            case YEARS -> "SkyBlock year";
            case MAYORS -> "Mayor";
        }, left + 4, LIST_TOP - 12, 0xFF888888, false);
        graphics.text(font, "Items", left + 170, LIST_TOP - 12, 0xFF888888, false);
        graphics.text(font, "Active", left + 240, LIST_TOP - 12, 0xFF888888, false);
        graphics.text(font, "Worth", left + 320, LIST_TOP - 12, 0xFF888888, false);

        // The line texts of the shown page are ready in the field; they are only built when the list was
        // regrouped (at most once per second) or the page changes
        List<DayRecord> tage = zeilenVorbereiten();
        if (tage.isEmpty()) {
            graphics.centeredText(font, FensterText.grau("No day has finished yet"),
                    centerX, LIST_TOP + 20, 0xFFAAAAAA);
            return;
        }

        for (int i = 0; i < zeilenTexte.length; i++) {
            ZeilenText zeile = zeilenTexte[i];
            int y = LIST_TOP + i * ROW_HEIGHT;
            if ((i & 1) == 0) graphics.fill(left, y - 3, left + LIST_WIDTH, y + ROW_HEIGHT - 4, 0x30000000);

            graphics.text(font, zeile.name, left + 4, y, zeile.nameFarbe, false);
            graphics.text(font, zeile.items, left + 170, y, 0xFFCCCCCC, false);
            graphics.text(font, zeile.aktiv, left + 240, y, 0xFF55FFFF, false);
            graphics.text(font, zeile.worth, left + 320, y, 0xFF55FF55, false);

            // In the year tab, below it the favored colors (text and color are in zeile, see zeilenVorbereiten)
            if (zeile.farben != null) {
                graphics.text(font, zeile.farben, left + 4, y + 10, zeile.farbenFarbe, false);
            }
        }

        if (pageCount() > 1) {
            // "2 / 5" is only rebuilt when the page or the number of pages changes
            graphics.centeredText(font, FensterText.seite(page, pageCount()), centerX, height - 44, 0xFFAAAAAA);
        }
    }

    /** The texts of a line, ready for drawing */
    private static final class ZeilenText {
        String name;
        int nameFarbe;
        String items;
        String aktiv;
        String worth;
        /** Only in the year tab: the favored colors, otherwise null */
        String farben;
        int farbenFarbe;
    }

    /**
     * The line texts of the shown page: label (format the date), counter, duration, value (String.format) and in the
     * year tab the colors (regex per entry) - previously rebuilt per line and per frame. They are rebuilt when
     * {@link #rows()} has delivered a new list (tab change, new version of the log, at the latest after one second -
     * then prices, running day and /dyes data are fresh again too) or page or page size change.
     * Returns the lines of the tab.
     */
    private List<DayRecord> zeilenVorbereiten() {
        List<DayRecord> tage = rows();
        int proSeite = perPage();
        if (tage != texteQuelle || page != texteSeite || proSeite != texteProSeite) {
            int start = page * proSeite;
            int anzahl = Math.max(0, Math.min(proSeite, tage.size() - start));
            ZeilenText[] neu = new ZeilenText[anzahl];
            for (int i = 0; i < anzahl; i++) {
                DayRecord tag = tage.get(start + i);
                ZeilenText zeile = new ZeilenText();
                boolean laeuft = start + i == 0 && laufend(tag);
                zeile.name = label(tag) + (laeuft ? (tab == Tab.DAYS ? " (today)" : " (now)") : "");
                zeile.nameFarbe = laeuft ? 0xFFFFAA00 : 0xFFFFFFFF;
                zeile.items = String.valueOf(tag.counts.size());
                zeile.aktiv = clock(tag.uptimeMillis);
                zeile.worth = ItemValue.format(rowsWorth.getOrDefault(tag, 0.0));

                // In the year tab, below it the favored colors. They are in no
                // interface, only in the crate of /dyes - whoever opens it once a year
                // has the information forever. If it is not there yet, the
                // line says exactly that instead of just staying empty
                if (tab == Tab.YEARS) {
                    String farben = com.shokiteufel.shokimod.scanner.DyeRotation.of(
                            com.shokiteufel.shokimod.util.SkyBlockYear.yearOf(tag.start));
                    zeile.farben = farben.isEmpty() ? "boosted dyes unknown - open /dyes during the year" : "boosted: " + farben;
                    zeile.farbenFarbe = farben.isEmpty() ? 0xFF666666 : 0xFF55FFFF;
                }
                neu[i] = zeile;
            }
            zeilenTexte = neu;
            texteQuelle = tage;
            texteSeite = page;
            texteProSeite = proSeite;
        }
        return tage;
    }

    /** Is this period still running? */
    private static boolean laufend(DayRecord tag) {
        ModConfig.ProfitCategory cfg = ProfitTracker.cfg();
        if (cfg.dayCounts.isEmpty()) return false;
        if (tab == Tab.DAYS) return tag.start == cfg.dayStartedAt;
        if (tab == Tab.MAYORS) return tag.ende >= cfg.dayStartedAt;
        return com.shokiteufel.shokimod.util.SkyBlockYear.yearOf(tag.start)
                == com.shokiteufel.shokimod.util.SkyBlockYear.yearOf(System.currentTimeMillis());
    }

    /**
     * The label of a line - a different question per tab.
     *
     * For the day the date, for the year its number, for the mayor their name and the
     * year with it. Whoever played before this addition has no name in the data;
     * there a question mark stands instead of a guessed one.
     */
    static String label(DayRecord tag) {
        if (tag.start <= 0) return "unknown day";
        int jahr = com.shokiteufel.shokimod.util.SkyBlockYear.yearOf(tag.start);
        return switch (tab) {
            case DAYS -> {
                java.time.ZonedDateTime beginn =
                        Instant.ofEpochMilli(tag.start).atZone(ZoneId.systemDefault());
                String datum = TAG.format(beginn);
                // If a record does not start at the reset hour, the time is shown with it.
                // That happens at the turn of the year: it breaks the day in the middle, and
                // otherwise there would be two lines with the same date one below the other
                yield beginn.getHour() == ProfitTracker.cfg().dayResetHour
                        ? datum
                        : datum + " " + UHR.format(beginn);
            }
            case YEARS -> "Year " + jahr;
            case MAYORS -> {
                String name = tag.mayor == null || tag.mayor.isBlank() ? "?" : tag.mayor;
                // The term of office as it really lay - start and last counted day
                String von = KURZ.format(Instant.ofEpochMilli(tag.start).atZone(ZoneId.systemDefault()));
                String bis = tag.ende > tag.start
                        ? KURZ.format(Instant.ofEpochMilli(tag.ende).atZone(ZoneId.systemDefault()))
                        : von;
                yield name + "  (" + von + (von.equals(bis) ? "" : " - " + bis) + ")";
            }
        };
    }

    static String clock(long millis) {
        long seconds = Math.max(0L, millis / 1000L);
        long hours = seconds / 3600;
        long minutes = (seconds % 3600) / 60;
        return hours > 0 ? hours + "h " + minutes + "m" : minutes + "m";
    }

    @Override
    public void onClose() {
        if (minecraft != null) minecraft.setScreenAndShow(parent);
    }
}
