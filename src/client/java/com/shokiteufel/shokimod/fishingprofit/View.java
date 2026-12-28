package com.shokiteufel.shokimod.fishingprofit;

import com.shokiteufel.shokimod.fishingprofit.Sources.Effect;
import com.shokiteufel.shokimod.fishingprofit.Sources.Source;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** The window of {@code /shoki fishingprofit}: seven pages over one {@link FishingProfit} */
public final class View extends Surface {

    /** What the window asks the game to do */
    public interface Host {
        /** Closes the window, opens a menu of the game, and comes back to this page afterwards */
        void read(Menu menu);

        void close();

        /** Opens the Bazaar with a product and puts the wanted amount into the clipboard; the window comes back once the order stands */
        default void buy(String product, int amount) {
        }
    }

    /** A menu of the game that gets read while the player looks through it */
    public enum Menu {
        STATS("stats", "Reading your stats..."),
        ATTRIBUTES("am", "Flip through every page once."),
        BESTIARY("bestiary", "Open what lights up: Fishing with its pages, Moonglade Marsh, Torrhus Canyon, Lotus Atoll."),
        /** The same out of the /pv window of SkyBlockPv */
        VIEWER("pv", ""),
        ACCESSORIES("ab", "Flip through every page once."),
        MOUNTAIN("hotm", "Scroll to Subterranean Fisher."),
        FOREST("hotf", "Scroll to Hunter's Luck and Forest Fisher."),
        SOURCES("stats", "Click what lights up: Magic Find, Tracking and Hunting Fortune, each time Flat Bonuses."),
        PERKS("sblevel", "Ways to Level Up: open Event Tasks, then Essence Shop Tasks > Ice Essence Shop.");

        public final String command;
        public final String hint;

        Menu(String command, String hint) {
            this.command = command;
            this.hint = hint;
        }
    }

    enum Tab {
        STATS("Stats"), PROFIT("Profit"), SHARDS("Shards & Bestiary"), PRICES("Prices");

        final String label;

        Tab(String label) {
            this.label = label;
        }
    }

    private static final Map<String, Integer> RARITY = Map.of("COMMON", 0xFFFFFFFF, "UNCOMMON", 0xFF55FF55, "RARE", 0xFF5C7CFF, "EPIC", 0xFFC050E0, "LEGENDARY", 0xFFFFAA00,
            "MYTHIC", 0xFFFF7BFF, "DIVINE", 0xFF55FFFF, "SPECIAL", 0xFFFF6666, "VERY SPECIAL", 0xFFFF6666);

    private final FishingProfit state;
    private final Host host;
    private Tab tab;
    /** Whether /stats and /am were already opened from here since the game started: the pages open them by themselves only once */
    private static boolean statsAsked, shardsAsked;
    private String note = "";

    private boolean showBest;
    /** The list of spots shows the best set of each instead of the own gear */
    private boolean bestOnSpot;
    private String search = "";

    public View(FishingProfit state, Host host) {
        this.state = state;
        this.host = host;
        tab = Tab.STATS;
        for (Tab each : Tab.values()) {
            if (each.name().equals(state.tab())) tab = each;
        }
    }

    /** A line at the bottom, for what went wrong on the way into a menu */
    public void note(String text) {
        note = text;
    }

    void open(Tab wanted) {
        tab = wanted;
        note = "";
        state.tab(wanted.name());
        long now = System.currentTimeMillis();
        // As asked for: the page brings up the menu it reads, so that nobody has to know the command
        if (wanted == Tab.SHARDS && !shardsAsked && !state.profile().attributePages.complete()) read(state.profileViewer() ? Menu.VIEWER : Menu.ATTRIBUTES);
    }

    private void read(Menu menu) {
        if (menu == Menu.STATS) statsAsked = true;
        if (menu == Menu.ATTRIBUTES || menu == Menu.VIEWER) shardsAsked = true;
        note = "";
        host.read(menu);
    }

    // ------------------------------------------------------------------ frame

    @Override
    protected void content(int width, int height) {
        c.fill(0, 0, width, height, BACK);
        c.fill(0, 0, width, 18, PANEL);
        c.text("Fishing Profit", 6, 5, ACCENT);
        int x = 10 + c.width("Fishing Profit") + 6;
        // Too narrow for the long name of one page: then the short one
        int all = x;
        for (Tab each : Tab.values()) all += c.width(each.label) + 10;
        for (Tab each : Tab.values()) {
            String label = all > width - 20 && each == Tab.SHARDS ? "Shards" : each.label;
            int x2 = x + c.width(label) + 8;
            boolean on = each == tab;
            if (on || hover(x, 0, x2, 18)) c.fill(x, 0, x2, 18, on ? ACCENT_DARK : HOVER);
            c.text(label, x + 4, 5, on ? 0xFFFFFFFF : TEXT);
            zone(x, 0, x2, 18, () -> open(each), null);
            x = x2 + 2;
        }
        boolean over = hover(width - 16, 0, width, 18);
        if (over) c.fill(width - 16, 0, width, 18, HOVER);
        c.text("x", width - 11, 5, over ? TEXT : MUTED);
        zone(width - 16, 0, width, 18, host::close, null);

        int bottom = height - 4;
        if (!note.isEmpty()) {
            bottom -= 14;
            left(note, 8, height - 13, width - 16, WARN);
        }
        switch (tab) {
            case PROFIT -> profit(6, 24, width - 6, bottom);
            case STATS -> stats(6, 24, width - 6, bottom);
            case SHARDS -> shards(6, 24, width - 6, bottom);
            case PRICES -> prices(6, 24, width - 6, bottom);
        }
    }

    /** Background of a line in a list, darker and lighter in turns */
    private void line(int index, int x1, int y, int x2, boolean picked) {
        boolean over = hover(x1, y, x2, y + ROW);
        if (picked || over || index % 2 == 1) c.fill(x1, y, x2, y + ROW, picked ? PICKED : over ? HOVER : STRIPE);
    }

    private void panel(int x1, int y1, int x2, int y2) {
        c.fill(x1, y1, x2, y2, PANEL);
    }

    // ------------------------------------------------------------------ profit

    private void profit(int x1, int y1, int x2, int y2) {
        int x = toggle("minecraft:jack_o_lantern", "Spooky Festival", Input.SPOOKY, x1, y1);
        x = toggle("MEGALODON;4", "Fishing Festival (sharks)", Input.SHARK, x, y1);
        x = toggle("HOTSPOT_RADAR", "Fishing in a hotspot", Input.HOTSPOT, x, y1);
        x = toggle("TREASURE_HOOK", "Treasure fishing (Treasure Hook everywhere, no sea creatures)", Input.TREASURE, x, y1);
        int mates = state.inputs.settings().mates;
        x = icon("minecraft:player_head", mates == 0 ? "" : "+" + mates, x, y1, mates > 0, List.of("Party: " + (mates == 0 ? "solo" : mates + (mates == 1 ? " other" : " others")),
                "How many others share their loot with you", "Click: one more, right-click: one less"), () -> mates((mates + 1) % 6), () -> mates((mates + 5) % 6));
        x = divider(x, y1);
        x = option("minecraft:gold_ingot", "Best for coins", "The best hook, bait and pet are picked for coins", Input.FOR_DYES, "false", !state.inputs.on(Input.FOR_DYES), x, y1);
        x = option("DYE_AQUAMARINE", "Best for dyes", "The best hook, bait and pet are picked for dyes", Input.FOR_DYES, "true", state.inputs.on(Input.FOR_DYES), x, y1);
        x = divider(x, y1);
        String sell = state.inputs.text(Input.SELL);
        x = option("minecraft:filled_map", PriceList.MODES.get(0), "Calculate with sell orders on the Bazaar", Input.SELL, PriceList.MODES.get(0), sell.equals(PriceList.MODES.get(0)), x, y1);
        x = option("minecraft:hopper", PriceList.MODES.get(1), "Calculate with selling instantly on the Bazaar", Input.SELL, PriceList.MODES.get(1), sell.equals(PriceList.MODES.get(1)), x, y1);
        x = option("minecraft:emerald", PriceList.MODES.get(2), "Calculate with what a shopkeeper pays", Input.SELL, PriceList.MODES.get(2), sell.equals(PriceList.MODES.get(2)), x, y1);
        gear(divider(x, y1), y1, x2);

        FishingProfit.Outcome outcome = state.outcome();
        int top = y1 + ICON + 4;
        status(x1, top, x2);
        top += 13;
        if (outcome == null) {
            c.text("Calculating...", x1 + 4, top + 6, MUTED);
            return;
        }
        int middle = top + Math.min(16 + outcome.rows().size() * ROW, Math.max(74, (y2 - top) * 52 / 100));
        spots(outcome, x1, top, x2, middle);
        details(outcome, x1, middle + 4, x2, y2);
    }

    /** Which loadout the page is calculated with */
    private void gear(int x, int y, int x2) {
        Sources.Build build = state.build();
        List<String> names = new ArrayList<>();
        for (int i = 0; i < Loadouts.COUNT; i++) {
            String rod = new Sources(Loadouts.view(build, i), state.profile()).nameIn("rod");
            names.add("Loadout " + (i + 1) + (rod.isEmpty() ? "" : ": " + rod));
        }
        int top = y + (ICON - ROW) / 2 + 1, width = Math.min(170, x2 - x - 30 - c.width("Best on Spot") - 14);
        c.text("Gear:", x, top + 2, MUTED);
        choice(names.get(build.active), names, x + 28, top, width, TEXT, name -> state.loadout(names.indexOf(name)), null);
        check("Best on Spot", x + 28 + width + 4, y + (ICON - 14) / 2, bestOnSpot, false,
                List.of("Every spot with its best hook, bait, pet and Beacon", "Lava and water alike, whatever rod the loadout holds"), () -> bestOnSpot = !bestOnSpot, null);
    }

    private int toggle(String icon, String name, Input input, int x, int y) {
        boolean on = state.inputs.on(input);
        return icon(icon, "", x, y, on, List.of(name + (on ? ": on" : ": off"), "Click to switch it " + (on ? "off" : "on")), () -> set(input, String.valueOf(!on)), null);
    }

    /** One of several choices: exactly one of them is green */
    private int option(String icon, String name, String help, Input input, String value, boolean on, int x, int y) {
        return icon(icon, "", x, y, on, List.of(name, help), () -> set(input, value), null);
    }

    private int divider(int x, int y) {
        c.fill(x + 2, y + 3, x + 3, y + ICON - 3, LINE);
        return x + 8;
    }

    private void mates(int count) {
        set(Input.MATES, String.valueOf(count));
    }

    private void set(Input input, String value) {
        if (state.inputs.set(input, value)) state.changed();
    }

    /** One line that says what the numbers stand on */
    private void status(int x1, int y, int x2) {
        Profile p = state.profile();
        List<String> missing = new ArrayList<>();
        int shards = 0, creatures = 0;
        for (String[] pair : Profile.SHARDS) {
            if (p.levelOf(pair[0]) < 0) shards++;
        }
        for (GameData.Creature creature : bestiary()) {
            if (!p.bestiary.containsKey(Profile.key(creature.label()))) creatures++;
        }
        if (shards > 0) missing.add(shards + " shards");
        if (creatures > 0) missing.add(creatures + " Bestiary entries");
        if (state.inputs.origin(Input.HOOKS) == Inputs.Origin.STANDARD) missing.add("hooks per hour");
        PriceList prices = state.prices();
        if (prices != null && !prices.loaded) left("Prices are still loading", x1 + 2, y + 2, x2 - x1, WARN);
        else if (state.inputs.text(Input.SELL).equals(PriceList.NPC)) left("Shopkeeper prices only (the emerald above): most drops are worth far more on the Bazaar", x1 + 2, y + 2, x2 - x1, WARN);
        else if (state.inputs.on(Input.TREASURE) && state.outcome() != null) left("Treasure Hook at every spot, " + plain(state.outcome().settings().treasureChance) + "% Treasure Chance before place, bait and pet, +" + plain(outcomePercent()) + "% through Bobbin' Time, "
                + plain(state.inputs.number(Input.HOOKS)) + " hooks per hour", x1 + 2, y + 2, x2 - x1, MUTED);
        else if (missing.isEmpty()) left("Calculated with your own stats, shards and Bestiary, " + plain(state.inputs.number(Input.HOOKS)) + " hooks per hour", x1 + 2, y + 2, x2 - x1, MUTED);
        else left("Not read yet: " + String.join(", ", missing) + (shards + creatures > 0 ? ". Shards and Bestiary count as maxed until then" : ""), x1 + 2, y + 2, x2 - x1, WARN);
    }

    private double outcomePercent() {
        return state.outcome() == null ? state.inputs.settings().treasurePercent : state.outcome().settings().treasurePercent;
    }

    /** "37.9% Treasure Chance, of those 17% great and 1.8% outstanding" */
    private static String treasure(Calc.Result result) {
        return String.format(Locale.ROOT, "%.1f%% Treasure Chance, %.1f%% of it great, %.2f%% outstanding", result.treasureChance, result.great * 100, result.outstanding * 100);
    }

    private static String plain(double value) {
        return Inputs.plain(value);
    }

    private static final Map<String, Integer> DYE_COLOURS = Map.of("DYE_AQUAMARINE", 0xFF7FE8D4, "DYE_CARMINE", 0xFFFF7A85, "DYE_ICEBERG", 0xFFB5DCFF,
            "DYE_MIDNIGHT", 0xFFA99BFF, "DYE_BONE", 0xFFE3DAC9, "DYE_TREASURE", 0xFFFCD34D);

    private static int dyeColour(String id) {
        return DYE_COLOURS.getOrDefault(id, 0xFFFF9FD6);
    }

    /** One dye of one spot, ready to be drawn */
    private record DyeText(String id, String name, String text, int colour) {
    }

    /** The dyes of all spots, every kind on its own; put together once for every calculation and not in every frame */
    private record Dyes(FishingProfit.Outcome outcome, List<List<DyeText>> yours, List<List<DyeText>> best) {
    }

    private Dyes dyes;

    private Dyes dyes(FishingProfit.Outcome outcome) {
        if (dyes != null && dyes.outcome == outcome) return dyes;
        return dyes = new Dyes(outcome, outcome.rows().stream().map(row -> dyeTexts(row.worn())).toList(), outcome.rows().stream().map(row -> dyeTexts(row.best())).toList());
    }

    private static List<DyeText> dyeTexts(Calc.Result result) {
        return result.dyeRows().stream().map(dye -> new DyeText(dye.id, dye.name, oneIn(dye.amount()), dyeColour(dye.id))).toList();
    }

    /** How wide the n-th dye of every spot has to be, 0 if no spot has that many */
    private int dyeWidth(List<List<DyeText>> spots, int n) {
        int widest = 0;
        for (List<DyeText> spot : spots) {
            if (spot.size() > n) widest = Math.max(widest, DYE + 2 + c.width(spot.get(n).text) + 8);
        }
        return widest;
    }

    /** Size of a dye's picture in a line */
    private static final int DYE = 10;

    /** Draws the first dyes of a spot side by side, as many as there are columns for */
    private void dyes(List<DyeText> spot, List<Integer> columns, int x, int y) {
        for (int n = 0; n < columns.size() && n < spot.size(); n++) {
            c.item(spot.get(n).id, x, y - 1, DYE);
            c.text(spot.get(n).text, x + DYE + 2, y, spot.get(n).colour);
            x += columns.get(n);
        }
    }

    private void spots(FishingProfit.Outcome outcome, int x1, int y1, int x2, int y2) {
        if (bestOnSpot) {
            bestSpots(outcome, x1, y1, x2, y2);
            return;
        }
        boolean forDyes = outcome.settings().forDyes;
        Dyes all = dyes(outcome);
        int name = x2 - x1 >= 420 ? 150 : 118, number = 56;
        int yours = x1 + name + number + 6;
        // Every dye gets a column of its own as long as the gear behind it still has room; what does not fit is in the description
        int room = x2 - yours - 14 - 110 - (forDyes ? 0 : number);
        List<Integer> mine = new ArrayList<>(), theirs = new ArrayList<>();
        for (int n = 0; n < 4; n++) {
            int wide = forDyes ? dyeWidth(all.best, n) : 0;
            if (wide > 0 && theirs.size() == n && (wide <= room || n == 0)) {
                theirs.add(wide);
                room -= wide;
            }
            wide = dyeWidth(all.yours, n);
            if (wide > 0 && mine.size() == n && wide <= room) {
                mine.add(wide);
                room -= wide;
            }
        }
        int dyes = yours + 10, best = dyes + mine.stream().mapToInt(Integer::intValue).sum();
        int gear = best + (forDyes ? theirs.stream().mapToInt(Integer::intValue).sum() : number) + 4;
        panel(x1, y1, x2, y2);
        c.text("Spot", x1 + 4, y1 + 4, MUTED);
        right("You/h", yours, y1 + 4, MUTED);
        if (!mine.isEmpty()) c.text("Your dyes", dyes, y1 + 4, MUTED);
        if (forDyes) c.text("Best dyes", best, y1 + 4, MUTED);
        else right("Best/h", best + number - 6, y1 + 4, MUTED);
        left("What you are missing for it", gear, y1 + 4, x2 - gear - 4, MUTED);
        int y = begin("spots", x1, y1 + 15, x2, y2);
        int index = 0;
        String picked = picked(outcome).worn().spot.name();
        for (Calc.SpotRow row : outcome.rows()) {
            Calc.Spot spot = row.worn().spot;
            if (visible(y)) {
                line(index, x1, y, x2, spot.name().equals(picked));
                if (!outcome.fishable(spot)) {
                    left(spot.name(), x1 + 4, y + 2, name, MUTED);
                    left("needs a " + (spot.lava() ? "lava" : "water") + " rod", yours - 40, y + 2, x2 - yours + 36, WARN);
                    tip(x1, y, x2, y + ROW, List.of(spot.name(), "The rod of loadout " + (state.build().active + 1) + " cannot fish here", "Pick a " + (spot.lava() ? "lava" : "water") + " rod on the Stats page or take another loadout"));
                    zone(x1, y, x2, y + ROW, () -> state.spot(spot.name()), null);
                    y += ROW;
                    index++;
                    continue;
                }
                left(spot.name(), x1 + 4, y + 2, name, TEXT);
                right(coins(row.worn().total()), yours, y + 2, GOLD);
                dyes(all.yours.get(index), mine, dyes, y + 2);
                if (forDyes) dyes(all.best.get(index), theirs, best, y + 2);
                else right(coins(row.best().total()), best + number - 6, y + 2, GOOD);
                left(missing(row), gear, y + 2, x2 - gear - 4, row.missing().isEmpty() ? GOOD : WARN);
                if (hover(x1, y, x2, y + ROW)) {
                    List<String> lines = new ArrayList<>(List.of(spot.name(), "Your gear: " + coins(row.worn().total()) + "/h"));
                    if (row.worn().treasure()) lines.add("  " + treasure(row.worn()));
                    for (DyeText dye : all.yours.get(index)) lines.add("  " + dye.name + " " + dye.text);
                    lines.add("Best gear: " + coins(row.best().total()) + "/h");
                    if (row.best().treasure()) lines.add("  " + treasure(row.best()));
                    for (DyeText dye : all.best.get(index)) lines.add("  " + dye.name + " " + dye.text);
                    if (!row.best().treasure()) lines.add("  " + beaconOf(outcome, row.best()));
                    if (row.missing().isEmpty()) lines.add(row.best().treasure() ? "You already have the best gear" : "You already have the best hook, bait, pet and Beacon");
                    else lines.add("What you are missing:");
                    for (Calc.Step step : row.missing()) lines.add("  " + step.part() + ": " + step.from() + " -> " + step.to() + "  " + gain(step, forDyes));
                    if (row.best().treasure() && !row.missing().isEmpty()) lines.add("With the same hooks per hour: keep enough Fishing Speed when you change armor");
                    lines.add("Click for what it is made of");
                    tip(x1, y, x2, y + ROW, lines);
                }
            }
            zone(x1, y, x2, y + ROW, () -> {
                state.spot(spot.name());
                scrollToTop("items");
                scrollToTop("creatures");
            }, null);
            y += ROW;
            index++;
        }
        end("spots", y);
    }

    /** Only what has to change, the most important thing first */
    /** Each spot with what its best set earns and what that set is */
    private void bestSpots(FishingProfit.Outcome outcome, int x1, int y1, int x2, int y2) {
        boolean forDyes = outcome.settings().forDyes;
        int name = x2 - x1 >= 420 ? 150 : 118, value = x1 + name + 62, set = value + 12;
        panel(x1, y1, x2, y2);
        c.text("Spot", x1 + 4, y1 + 4, MUTED);
        right("Best/h", value, y1 + 4, MUTED);
        c.text("Set for it", set, y1 + 4, MUTED);
        int y = begin("spots", x1, y1 + 15, x2, y2), index = 0;
        String picked = picked(outcome).worn().spot.name();
        List<Calc.SpotRow> rows = new ArrayList<>(outcome.rows());
        rows.sort(Comparator.comparingDouble(row -> -(forDyes ? row.best().dyes() : row.best().total())));
        for (Calc.SpotRow row : rows) {
            Calc.Spot spot = row.best().spot;
            if (visible(y)) {
                Calc.Rig rig = row.best().rig;
                String beacon = row.best().treasure() ? "" : outcome.calc(spot.name()).beacon(rig);
                List<String> parts = new ArrayList<>(List.of(rig.hook(), rig.bait(), rig.pet()));
                parts.removeIf(part -> part.equals(Calc.NONE));
                if (!beacon.isEmpty()) parts.add("Beacon " + beacon);
                line(index, x1, y, x2, spot.name().equals(picked));
                left(spot.name(), x1 + 4, y + 2, name, TEXT);
                right(coins(row.best().total()), value, y + 2, GOOD);
                left(String.join(", ", parts), set, y + 2, x2 - set - 4, TEXT);
                List<String> lines = new ArrayList<>(List.of(spot.name(), coins(row.best().total()) + "/h"));
                lines.addAll(parts);
                lines.add("Click for what it is made of");
                tip(x1, y, x2, y + ROW, lines);
            }
            zone(x1, y, x2, y + ROW, () -> {
                state.spot(spot.name());
                scrollToTop("items");
                scrollToTop("creatures");
            }, null);
            y += ROW;
            index++;
        }
        end("spots", y);
    }

    private static String missing(Calc.SpotRow row) {
        if (row.missing().isEmpty()) return "nothing, you have the best";
        List<String> parts = new ArrayList<>();
        for (Calc.Step step : row.missing()) parts.add(step.to().equals(Calc.NONE) ? "no " + step.part().toLowerCase(Locale.ROOT) : step.to().replaceAll(" \\(.*", ""));
        return String.join(" + ", parts);
    }

    /** What a change brings per hour: coins, and before that the dyes if it is about them */
    private static String gain(Calc.Step step, boolean forDyes) {
        String coins = (step.coins() >= 0 ? "+" : "") + coins(step.coins()) + "/h";
        if (!forDyes) return coins;
        return (Double.isNaN(step.dyes()) ? "new dyes" : String.format(Locale.ROOT, "%+.0f%% dyes", step.dyes() * 100)) + ", " + coins;
    }

    /** The way from your gear to the best one: one line per change. @return where the rest of the page goes on */
    private int missing(Calc.SpotRow row, boolean forDyes, int x1, int y, int x2) {
        panel(x1, y, x2, y + Math.max(1, row.missing().size()) * ROW + 2);
        y++;
        if (row.missing().isEmpty()) {
            c.text(row.best().treasure() ? "You already have the best gear for this spot" : "You already have the best hook, bait, pet and Beacon for this spot", x1 + 4, y + 2, GOOD);
            return y + ROW + 4;
        }
        int from = x1 + 16 + row.missing().stream().mapToInt(step -> c.width(step.part())).max().orElse(0), widest = 0;
        for (Calc.Step step : row.missing()) widest = Math.max(widest, c.width(step.from()));
        int to = from + widest + 8, arrow = c.width("->") + 8;
        for (Calc.Step step : row.missing()) {
            String gain = gain(step, forDyes);
            c.text(step.part(), x1 + 4, y + 2, MUTED);
            c.text(step.from(), from, y + 2, TEXT);
            c.text("->", to, y + 2, MUTED);
            left(step.to(), to + arrow, y + 2, x2 - to - arrow - c.width(gain) - 14, GOOD);
            right(gain, x2 - 6, y + 2, GOLD);
            tip(x1, y, x2, y + ROW, List.of(step.part() + ": " + step.from() + " -> " + step.to(), gain, "Counted from the top: each line includes the changes above it"));
            y += ROW;
        }
        return y + 4;
    }

    private Calc.SpotRow picked(FishingProfit.Outcome outcome) {
        for (Calc.SpotRow row : outcome.rows()) {
            if (row.worn().spot.name().equals(state.spot())) return row;
        }
        return outcome.rows().get(0);
    }

    /** The two sorted lists of one result; sorted once and not in every frame */
    private record Details(Calc.Result result, PriceList prices, List<Calc.ItemRow> items, List<Calc.CreatureRow> creatures) {
    }

    private Details details;

    private Details sorted(Calc.Result result, PriceList worth) {
        if (details != null && details.result == result && details.prices == worth) return details;
        List<Calc.ItemRow> items = new ArrayList<>(result.items.values());
        items.sort(Comparator.comparingDouble((Calc.ItemRow row) -> -row.amount() * worth.value(row.id)).thenComparing(row -> row.name));
        List<Calc.CreatureRow> creatures = new ArrayList<>(result.creatures.values());
        creatures.sort(Comparator.comparingDouble((Calc.CreatureRow row) -> -row.coins));
        return details = new Details(result, worth, items, creatures);
    }

    private void details(FishingProfit.Outcome outcome, int x1, int y1, int x2, int y2) {
        Calc.SpotRow row = picked(outcome);
        Calc.Result result = showBest || bestOnSpot ? row.best() : row.worn();
        Details list = sorted(result, outcome.prices());
        int right = x2 - c.width("Best gear") - 14;
        button("Best gear", right, y1, showBest || bestOnSpot, () -> showBest = true);
        right -= c.width("Your gear") + 14;
        if (!bestOnSpot) button("Your gear", right, y1, !showBest, () -> showBest = false);
        left(result.spot.name() + ": " + coins(result.total()) + "/h" + (result.baitCost > 0 ? " after " + coins(result.baitCost) + " for bait" : "")
                + (result.sharedCoins > 0 ? ", " + coins(result.sharedCoins) + " from others" : "") + (result.treasure() ? "" : "   " + beaconOf(outcome, result)), x1 + 2, y1 + 3, right - x1 - 8, TEXT);

        int top = y1 + 17, middle = x1 + (x2 - x1) * 52 / 100;
        // In a small window the lists need the room; there it is in the description of the spot
        if (y2 - top >= 100) top = missing(row, outcome.settings().forDyes, x1, top, x2);
        double income = result.ownCoins + result.sharedCoins;
        panel(x1, top, middle - 2, y2);
        // A small window has no room for the single price; it is in the description then
        boolean wide = middle - x1 >= 250;
        int a = middle - 8, b = a - 50, d = wide ? b - 50 : b;
        c.text("Item", x1 + 4, top + 4, MUTED);
        right("per hour", d, top + 4, MUTED);
        if (wide) right("each", b, top + 4, MUTED);
        right("coins/h", a, top + 4, MUTED);
        int y = begin("items", x1, top + 15, middle - 2, y2);
        int index = 0;
        for (Calc.ItemRow item : list.items) {
            if (visible(y)) {
                PriceList.Price price = outcome.prices().marketOf(item.id);
                double each = outcome.prices().value(item.id), coins = each * item.amount();
                line(index, x1, y, middle - 2, false);
                boolean dye = item.id.startsWith("DYE_");
                String hourly = dye ? oneIn(item.amount()) : amount(item.amount());
                left(item.name, x1 + 4, y + 2, d - x1 - 10 - c.width(hourly), dye ? dyeColour(item.id) : TEXT);
                right(hourly, d, y + 2, TEXT);
                if (wide) right(each > 0 ? coins(each) : "no price", b, y + 2, each > 0 ? MUTED : WARN);
                right(coins(coins), a, y + 2, GOLD);
                List<String> lines = new ArrayList<>(List.of(item.name, dye ? oneIn(item.own) + " from your own catches" : amount(item.own) + " per hour from your own catches"));
                if (item.shared > 0) lines.add(dye ? oneIn(item.shared) + " from others" : amount(item.shared) + " per hour from others");
                lines.add(income > 0 ? String.format(Locale.ROOT, "%.1f%% of the income", coins / income * 100) : "");
                lines.add(state.ownPrices().containsKey(item.id) ? "Your price: " + coins(each) + " each" : each > 0 ? price.source() + ": " + coins(each) + " each" : "No price known");
                tip(x1, y, middle - 2, y + ROW, lines);
            }
            y += ROW;
            index++;
        }
        end("items", y);

        panel(middle + 2, top, x2, y2);
        a = x2 - 6;
        b = a - 46;
        d = b - 40;
        c.text("Creature", middle + 6, top + 4, MUTED);
        right("chance", d, top + 4, MUTED);
        right("per h", b, top + 4, MUTED);
        right("coins/h", a, top + 4, MUTED);
        y = begin("creatures", middle + 2, top + 15, x2, y2);
        index = 0;
        for (Calc.CreatureRow creature : list.creatures) {
            if (visible(y)) {
                line(index, middle + 2, y, x2, false);
                left(creature.creature.label(), middle + 6, y + 2, d - middle - 12 - c.width(percent(creature.chance)), RARITY.getOrDefault(creature.creature.rarity, TEXT));
                right(percent(creature.chance), d, y + 2, TEXT);
                right(amount(creature.own + creature.shared), b, y + 2, TEXT);
                right(coins(creature.coins), a, y + 2, GOLD);
                Integer tier = state.profile().bestiary.get(Profile.key(creature.creature.label()));
                tip(middle + 2, y, x2, y + ROW, List.of(creature.creature.label(), "Magic Find on it: " + plain(creature.magicFind),
                        "Bestiary: " + (tier == null ? "not read, counts as " + creature.creature.maxTier : "tier " + tier + " of " + creature.creature.maxTier),
                        "Yours: " + amount(creature.own) + ", shared: " + amount(creature.shared) + " per hour"));
            }
            y += ROW;
            index++;
        }
        if (result.treasure()) {
            left("No sea creatures with the Treasure Hook", middle + 6, y + 2, x2 - middle - 12, MUTED);
            left(amount(state.inputs.number(Input.HOOKS) * result.treasureChance / 100) + " treasures/h (" + plain(result.treasureChance) + "%)", middle + 6, y + 2 + ROW, x2 - middle - 12, TEXT);
            left(plain(result.great * 100) + "% of them great, " + plain(result.outstanding * 100) + "% outstanding", middle + 6, y + 2 + 2 * ROW, x2 - middle - 12, TEXT);
        }
        end("creatures", y);
    }

    // ------------------------------------------------------------------ setup

    private static int colourOf(Inputs.Origin origin) {
        return switch (origin) {
            case READ -> GOOD;
            case OWN -> ACCENT;
            case STANDARD -> MUTED;
        };
    }

    /** The general choices: everything a loadout does not hold itself. @return where the column ends */
    private int settings(int x1, int y, int x2) {
        return column(List.of(Input.Section.STATS, Input.Section.GEAR, Input.Section.BAIT, Input.Section.PERKS, Input.Section.PARTY,
                Input.Section.PRICES), x1, y, x2);
    }

    private static final java.util.Set<Input> FROM_LOADOUT = java.util.EnumSet.of(Input.DOUBLE_HOOK, Input.SEA_CREATURE_CHANCE, Input.MAGIC_FIND,
            Input.TRACKING, Input.HUNTING_FORTUNE, Input.TREASURE_CHANCE, Input.TREASURE_PERCENT, Input.HOOK, Input.BAIT, Input.PET,
            Input.SQUID_HAT, Input.SHARK_SCALE, Input.PUFFERFISH_MASK, Input.STINGY_SINKER, Input.BEACON, Input.BEACON_LEVEL,
            Input.HOOKS, Input.CHUMCAP);

    private int column(List<Input.Section> sections, int x1, int y, int x2) {
        for (Input.Section section : sections) {
            c.text(section.title, x1, y + 5, ACCENT);
            y += 17;
            for (Input input : Input.values()) {
                // Stats, pet, hook, bait and Beacon are picked with the loadout
                if (input.section != section || FROM_LOADOUT.contains(input)) continue;
                if (input == Input.TAX) {
                    // Not to be set here: it is what the Bazaar shows for this player
                    if (visible(y)) {
                        left(input.label, x1 + 9, y + 2, x2 - x1 - 60, TEXT);
                        right(plain(com.shokiteufel.shokimod.util.BazaarTax.percent()), x2, y + 2, ACCENT);
                        tip(x1, y, x2, y + ROW, List.of("Read from the Bazaar: open any item there once", "It counts everywhere in the mod"));
                    }
                    y += ROW + 1;
                    continue;
                }
                if (visible(y)) input(input, x1, y, x2);
                y += ROW + 1;
            }
            y += 4;
        }
        return y;
    }

    /** What your gear brings at the picked spot with each Beacon effect; a click takes it. @return where the column goes on */
    private int beacons(int x1, int y, int x2) {
        FishingProfit.Outcome outcome = state.outcome();
        if (outcome == null || outcome.rows().isEmpty() || state.inputs.on(Input.TREASURE)) return y;
        Calc.SpotRow row = picked(outcome);
        left("With your gear at " + row.worn().spot.name() + ":", x1 + 9, y + 2, x2 - x1 - 12, MUTED);
        y += ROW + 1;
        boolean forDyes = outcome.settings().forDyes;
        double most = row.beacons().values().stream().mapToDouble(result -> forDyes ? result.dyes() : result.total()).max().orElse(0);
        for (Map.Entry<String, Calc.Result> entry : row.beacons().entrySet()) {
            Calc.Result result = entry.getValue();
            boolean now = entry.getKey().equals(outcome.settings().beacon), best = (forDyes ? result.dyes() : result.total()) >= most;
            if (hover(x1, y, x2, y + ROW)) c.fill(x1, y, x2, y + ROW, HOVER);
            String brings = coins(result.total()) + "/h" + (forDyes && result.dyes() > 0 ? "  dye " + oneIn(result.dyes()) : "");
            left(entry.getKey() + (now ? " (now)" : ""), x1 + 15, y + 2, x2 - x1 - 20 - c.width(brings), now ? ACCENT : TEXT);
            right(brings, x2, y + 2, best ? GOOD : GOLD);
            tip(x1, y, x2, y + ROW, List.of(entry.getKey() + ", level " + Inputs.BEACON_LEVELS.get(outcome.settings().beaconLevel - 1), brings, "Green: the best one for " + (forDyes ? "dyes" : "coins"), "Click to calculate with it"));
            int level = outcome.settings().beaconLevel;
            zone(x1, y, x2, y + ROW, () -> {
                state.inputs.set(Input.BEACON_LEVEL, Inputs.BEACON_LEVELS.get(level - 1));
                state.build().loadout(state.build().active).beacon = entry.getKey();
                built();
            }, null);
            y += ROW;
        }
        return y + 2;
    }

    /** The Beacon effect behind a result, in words; empty where it changes nothing */
    private static String beaconOf(FishingProfit.Outcome outcome, Calc.Result result) {
        if (result.treasure()) return "";
        String effect = outcome.calc(result.spot.name()).beacon(result.rig);
        return effect.isEmpty() ? "Beacon: none, pick it on the Stats page" : "Beacon: " + effect;
    }

    private void input(Input input, int x1, int y, int x2) {
        Inputs.Origin origin = state.inputs.origin(input);
        int colour = colourOf(origin), box = input.kind == Input.Kind.CHOICE ? 124 : 60;
        String value = state.inputs.text(input);
        c.fill(x1, y + 3, x1 + 5, y + 8, colour);
        left(input.label, x1 + 9, y + 2, x2 - x1 - box - 14, TEXT);
        List<String> help = new ArrayList<>(wrap(input.help, 230));
        if (origin == Inputs.Origin.OWN) help.add("Right-click: back to what the game shows");
        tip(x1, y, x2, y + ROW, help);
        Runnable back = () -> {
            state.inputs.clear(input);
            state.changed();
        };
        int shown = origin == Inputs.Origin.STANDARD ? MUTED : TEXT;
        switch (input.kind) {
            case NUMBER -> field(input.name(), value, x2 - box, y, box, shown, false, typed -> set(input, typed), back);
            case CHOICE -> choice(value, input.options, x2 - box, y, box, shown, picked -> set(input, picked), back);
            case SWITCH -> {
                boolean on = value.equals("true"), over = hover(x2 - 26, y, x2, y + ROW - 1);
                c.fill(x2 - 26, y, x2, y + ROW - 1, on ? ACCENT_DARK : over ? HOVER : FIELD);
                c.text(on ? "yes" : "no", x2 - 13 - c.width(on ? "yes" : "no") / 2, y + 2, on ? 0xFFFFFFFF : MUTED);
                zone(x1, y, x2, y + ROW - 1, () -> set(input, String.valueOf(!on)), back);
            }
        }
    }

    private List<String> wrap(String text, int width) {
        List<String> lines = new ArrayList<>();
        StringBuilder line = new StringBuilder();
        for (String word : text.split(" ")) {
            if (!line.isEmpty() && c.width(line + " " + word) > width) {
                lines.add(line.toString());
                line.setLength(0);
            }
            line.append(line.isEmpty() ? "" : " ").append(word);
        }
        if (!line.isEmpty()) lines.add(line.toString());
        return lines;
    }

    // ------------------------------------------------------------------ stats

    private static String ago(long time) {
        long minutes = (System.currentTimeMillis() - time) / 60_000L;
        return minutes < 1 ? "just now" : minutes < 60 ? minutes + " min ago" : minutes < 48 * 60 ? minutes / 60 + " h ago" : minutes / 1440 + " days ago";
    }

    /** A button into a menu, green once everything there was read */
    private int menu(String label, Menu menu, int x, int y, Runnable right, String... help) {
        MenuGuide.Progress progress = state.progress(menu);
        boolean done = progress.complete(), partly = !done && progress.done() > 0;
        List<String> lines = new ArrayList<>(List.of(help));
        lines.add(done ? "Read. Click to read it again" : partly ? progress.done() + " of " + progress.total() + " read" : "Not read yet");
        return check(label, x, y, done, partly, lines, () -> read(menu), right);
    }

    /** The shortest way to most of it, if the mod for /pv is there */
    private int viewer(int x, int y) {
        if (!state.profileViewer()) return x;
        return menu("Read /pv", Menu.VIEWER, x, y, null, "Reads all at once from /pv (SkyBlockPv or BetterPV) and comes back:", "Bestiary, shards, Accessory Bag, HotM, HotF and Drake Piper",
                "Only /stats, Sources and Perks have to be read in their menus");
    }

    private void stats(int x1, int y1, int x2, int y2) {
        Profile p = state.profile();
        int x = viewer(x1, y1);
        x = menu("Read gear", Menu.STATS, x, y1, null,
                "Opens your stat menu and comes back: it shows what you wear.", "Its stats are not used; the loadout below counts");
        x = menu("Sources", Menu.SOURCES, x, y1, null, "What Magic Find, Tracking and Hunting Fortune are made of,", "Brain Food, Pet Score and so on",
                "Leave Group By Category and Flatten Stats Menu off");
        x = menu("Perks", Menu.PERKS, x, y1, null, "Carnival perk, Shark Sonar, Spooky Savant, Denture Collector,", "the Witches Stews and Drake Piper");
        x = menu("HotM", Menu.MOUNTAIN, x, y1, null, "Opens /hotm for Subterranean Fisher");
        x = menu("HotF", Menu.FOREST, x, y1, null, "Opens /hotf for Hunter's Luck and Forest Fisher");
        x = menu("Bag", Menu.ACCESSORIES, x, y1, null, "Opens your Accessory Bag (/ab)", "Flip through every page once");
        left("Your rods and armor are kept as you see them: inventory, storage, wardrobe", x + 4, y1 + 3, x2 - x - 4, MUTED);
        Sources.Build build = state.build();
        build.take(state.inputs);
        Sources sources = new Sources(build, p);
        Sources.Build here = Loadouts.full(build, build.active, state.inputs);
        FishingProfit.Outcome shown = state.outcome();
        if (shown != null && !shown.rows().isEmpty()) here.place = Loadouts.placeOf(picked(shown).worn().spot);
        Sources worn = new Sources(here, p);
        int top = y1 + 18, middle = x1 + INVENTORY_WIDTH;
        inventory(sources, build, x1, top, middle - 2, y2);
        // Wide enough: the general settings get a column of their own, otherwise they follow below the stats
        boolean wide = x2 - middle >= 440;
        int split = wide ? middle + (x2 - middle) * 46 / 100 : x2;
        sheet(worn, build, middle + 2, top, wide ? split - 2 : x2, y2, !wide);
        if (wide) {
            panel(split + 2, top, x2, y2);
            int y = begin("settings", split + 2, top + 1, x2, y2);
            y = settings(split + 8, y, x2 - 6);
            end("settings", ticks(sources, split + 2, y, x2));
        }
    }

    private static final int SLOT = 22, INVENTORY_WIDTH = 5 * SLOT + 40;
    /** The columns of the inventory: equipment, armor, rod with its parts, pet with what it holds */
    private static final List<List<String>> COLUMNS = List.of(List.of("necklace", "cloak", "belt", "gloves"),
            List.of("helmet", "chestplate", "leggings", "boots"), List.of("rod", "hook", "line", "sinker"), List.of("pet", "petitem"));

    private void inventory(Sources sources, Sources.Build build, int x1, int y1, int x2, int y2) {
        panel(x1, y1, x2, y2);
        c.text("Your gear", x1 + 6, y1 + 4, ACCENT);
        for (int column = 0; column < COLUMNS.size(); column++) {
            for (int row = 0; row < COLUMNS.get(column).size(); row++) {
                String kind = COLUMNS.get(column).get(row);
                int sx = x1 + 10 + column * SLOT + (column >= 2 ? 6 : 0), sy = y1 + 17 + row * SLOT;
                // The hook is no gear of the table but one of the loadout's own choices, like the bait
                if (kind.equals("hook")) {
                    Sources.Loadout own = build.loadout(build.active);
                    part("Hook", own.hook, sources.rodHook(state.inputs.text(Input.HOOK)), Calc.HOOKS, sx, sy, value -> own.hook = value);
                } else {
                    slot(sources, build, kind, sx, sy);
                }
            }
        }
        Sources.Loadout loadout = build.loadout(build.active);
        part("Bait", loadout.bait, state.inputs.text(Input.BAIT), Calc.BAITS, x1 + 16 + 4 * SLOT, y1 + 17, value -> loadout.bait = value);
        bucket(x1 + 16 + 5 * SLOT, y1 + 17);
        int y = y1 + 17 + 4 * SLOT + 4;
        c.text("Hooks/h", x1 + 6, y + 2, MUTED);
        field("loadout-hooks", loadout.hooks > 0 ? plain(loadout.hooks) : "auto " + plain(state.inputs.number(Input.HOOKS)), x1 + 52, y, x2 - x1 - 58,
                loadout.hooks > 0 ? ACCENT : TEXT, false, typed -> {
                    try {
                        loadout.hooks = Math.max(0, Double.parseDouble(typed.replace(",", "").trim()));
                    } catch (NumberFormatException e) {
                        loadout.hooks = 0;
                    }
                    built();
                }, () -> {
                    loadout.hooks = 0;
                    built();
                });
        tip(x1, y, x2, y + ROW, List.of("Catches per hour with this loadout", "A faster rod or bait catches more: measure it and type it in", "Right-click: the general value"));
        y += ROW + 4;
        // The map: its shards and perks show in the stats, and the loadouts are compared there
        FishingProfit.Outcome outcome = state.outcome();
        if (outcome != null && !outcome.rows().isEmpty()) {
            c.text("Map", x1 + 6, y + 2, MUTED);
            // One entry for each island; its best spot is the one the rest of the page speaks of
            String island = Loadouts.placeOf(picked(outcome).worn().spot);
            choice(island, outcome.rows().stream().map(row -> Loadouts.placeOf(row.worn().spot)).distinct().sorted().toList(),
                    x1 + 30, y, x2 - x1 - 36, TEXT, name -> {
                        if (name.equals(island)) return;
                        outcome.rows().stream().filter(row -> Loadouts.placeOf(row.worn().spot).equals(name)).findFirst()
                                .ifPresent(row -> state.spot(row.worn().spot.name()));
                    }, null);
            y += ROW + 4;
        }
        for (String text : wrap("Click a slot to pick. Right-click: back to what you wear.", x2 - x1 - 12)) {
            if (y + 10 > y2) break;
            c.text(text, x1 + 6, y, MUTED);
            y += 10;
        }
    }

    /** On or off: green behind the empty bucket, grey without */
    private void bucket(int x, int y) {
        boolean on = state.inputs.on(Input.CHUMCAP), over = hover(x, y, x + SLOT - 2, y + SLOT - 2);
        c.fill(x, y, x + SLOT - 2, y + SLOT - 2, over ? MUTED : LINE);
        c.fill(x + 1, y + 1, x + SLOT - 3, y + SLOT - 3, on ? DONE_HOVER : 0xFF4A4F57);
        c.item("item:Empty Chumcap Bucket", x + 2, y + 2);
        tip(x, y, x + SLOT - 2, y + SLOT - 2, List.of("Chumcap Bucket: " + (on ? "on" : "off"), "Click to switch it " + (on ? "off" : "on")));
        zone(x, y, x + SLOT - 2, y + SLOT - 2, () -> {
            set(Input.CHUMCAP, String.valueOf(!on));
            built();
        }, null);
    }

    /** Hook or bait of a loadout as a slot of its own; "as now" keeps what is on the rod and in the hotbar */
    private void part(String title, String chosen, String now, List<String> options, int x, int y, java.util.function.Consumer<String> take) {
        String name = chosen.isEmpty() ? now : chosen;
        boolean none = name.equals(Calc.NONE), over = hover(x, y, x + SLOT - 2, y + SLOT - 2);
        c.fill(x, y, x + SLOT - 2, y + SLOT - 2, over ? MUTED : chosen.isEmpty() ? LINE : ACCENT);
        c.fill(x + 1, y + 1, x + SLOT - 3, y + SLOT - 3, FIELD);
        c.item(none ? "minecraft:light_gray_stained_glass_pane" : "item:" + name, x + 2, y + 2);
        tip(x, y, x + SLOT - 2, y + SLOT - 2, List.of(title + ": " + (none ? "none" : name), chosen.isEmpty() ? "As you have it now" : "Right-click: as you have it now"));
        Runnable back = () -> {
            take.accept("");
            built();
        };
        zone(x, y, x + SLOT - 2, y + SLOT - 2, () -> {
            List<Surface.Pick> picks = new ArrayList<>();
            picks.add(new Surface.Pick(now.equals(Calc.NONE) ? "" : "item:" + now, "As now: " + now, "", chosen.isEmpty(), back));
            for (String option : options) {
                picks.add(new Surface.Pick(option.equals(Calc.NONE) ? "minecraft:barrier" : "item:" + option, option, "", chosen.equals(option), () -> {
                    take.accept(option);
                    built();
                }));
            }
            picker(x, y + SLOT - 1, picks);
        }, back);
    }

    private void slot(Sources sources, Sources.Build build, String slot, int x, int y) {
        String name = sources.nameIn(slot), chosen = sources.choice(slot);
        boolean over = hover(x, y, x + SLOT - 2, y + SLOT - 2);
        c.fill(x, y, x + SLOT - 2, y + SLOT - 2, over ? MUTED : chosen.isEmpty() ? LINE : ACCENT);
        c.fill(x + 1, y + 1, x + SLOT - 3, y + SLOT - 3, FIELD);
        c.item(name.isEmpty() ? "minecraft:light_gray_stained_glass_pane" : icon(slot, name), x + 2, y + 2);
        String title = Sources.SLOT_NAMES.get(Sources.SLOTS.indexOf(slot));
        List<String> lines = new ArrayList<>(List.of(title + ": " + (name.isEmpty() ? "empty" : name)));
        Gear piece = sources.piece(slot);
        if (piece != null) lines.addAll(piece.lore);
        else if (!Sources.brief(slot, name).isEmpty()) lines.add(Sources.brief(slot, name));
        tip(x, y, x + SLOT - 2, y + SLOT - 2, lines);
        zone(x, y, x + SLOT - 2, y + SLOT - 2, () -> picker(x, y + SLOT - 1, picks(sources, build, slot)), () -> {
            build.gear.remove(slot);
            build.reforge.remove(slot);
            built();
        });
    }

    /** What can go into a slot; for a picked piece its reforges follow */
    private List<Surface.Pick> picks(Sources sources, Sources.Build build, String slot) {
        List<Surface.Pick> picks = new ArrayList<>();
        String chosen = sources.choice(slot), game = sources.gameName(slot);
        picks.add(new Surface.Pick(game.isEmpty() ? "" : icon(slot, game), game.isEmpty() ? "As in the game: empty" : "As worn: " + game, "", chosen.isEmpty(), () -> {
            build.gear.remove(slot);
            built();
        }));
        picks.add(new Surface.Pick("minecraft:barrier", "Nothing", "", chosen.equals("-"), () -> {
            build.gear.put(slot, "-");
            built();
        }));
        // What the player has of the table's pieces, worn or remembered: those and what they are upgrades of drop out of the table
        java.util.Set<String> have = new java.util.HashSet<>();
        Gear on = state.profile().worn(slot);
        if (on != null) have.add(Loadouts.tableName(slot, on.name));
        state.profile().owned.forEach((own, gear) -> {
            if (gear.kind.equals(slot)) have.add(Loadouts.tableName(slot, own));
        });
        // The player's own rods and pieces before those of the table
        state.profile().owned.forEach((own, gear) -> {
            if (!gear.kind.equals(slot) || Loadouts.upgraded(Loadouts.tableName(slot, own), have)) return;
            picks.add(new Surface.Pick(icon(slot, own), own, "yours", chosen.equals(Sources.OWN + own), () -> {
                build.gear.put(slot, Sources.OWN + own);
                build.reforge.remove(slot);
                built();
            }));
        });
        for (String item : Sources.itemsFor(slot)) {
            if (Loadouts.outgrown(item, have) && !chosen.equals(item)) continue;
            picks.add(new Surface.Pick(icon(slot, item), item, Sources.brief(slot, item), chosen.equals(item), () -> {
                build.gear.put(slot, item);
                built();
            }));
        }
        if (chosen.isEmpty() || chosen.equals("-") || chosen.startsWith(Sources.OWN)) return picks;
        String reforged = build.reforge.getOrDefault(slot, "");
        for (String reforge : Sources.reforgesFor(slot)) {
            picks.add(new Surface.Pick("minecraft:anvil", "Reforge: " + reforge, "", reforge.equals(reforged), () -> {
                build.reforge.put(slot, reforge.equals(reforged) ? "" : reforge);
                built();
            }));
        }
        return picks;
    }

    /** "item:Safari Belt" or "pet:Hermit Crab (Mythic)": the game's side turns the name into its picture */
    private static String icon(String slot, String name) {
        if (slot.equals("line")) return "minecraft:string";
        return (slot.equals("pet") ? "pet:" : "item:") + name;
    }

    /** The stats that come out, the Beacon and what each loadout earns an hour */
    private void sheet(Sources sources, Sources.Build build, int x1, int y1, int x2, int y2, boolean withSettings) {
        Sources.Total sheet = sources.sheet();
        panel(x1, y1, x2, y2);
        int y = begin("sheet", x1, y1 + 1, x2, y2) + 3;
        c.text("Stats of loadout " + (build.active + 1), x1 + 6, y, ACCENT);
        if (sheet.bobbinPercent > 0) right("(+Bobbin')", x2 - 6, y, MUTED);
        y += 13;
        String hook = build.loadout(build.active).hook;
        boolean treasure = state.inputs.on(Input.TREASURE) || (hook.isEmpty() ? sources.rodHook(state.inputs.text(Input.HOOK)) : hook).equals(Calc.TREASURE_HOOK);
        for (int i = 0; i < Stat.COUNT; i++) {
            int each = i;
            line(i, x1, y, x2, false);
            left(Stat.NAMES.get(i), x1 + 6, y + 2, x2 - x1 - 70, Stat.colour(i));
            if (i == Stat.SCC && treasure) {
                right("0", x2 - 6, y + 2, TEXT);
                tip(x1, y, x2, y + ROW, List.of(Stat.NAMES.get(i) + ": 0", "Treasure Hook: only items and treasure, no sea creatures"));
                y += ROW;
                continue;
            }
            // With Bobbin' Time: percent on the fishing stats, flat on Magic Find and Tracking against sea creatures
            boolean flat = i == Stat.MF || i == Stat.TRACK;
            double without = Stat.percent(i) ? sheet.value[i] / (1 + sheet.bobbinPercent / 100) : sheet.value[i];
            double with = flat ? sheet.value[i] + sheet.bobbinPercent : sheet.value[i];
            right(Math.abs(with - without) < 0.005 ? plain(with) : plain(without) + " (" + plain(with) + ")", x2 - 6, y + 2, TEXT);
            List<String> lines = new ArrayList<>(List.of(Stat.NAMES.get(i) + ": " + plain(sheet.value[i])));
            sheet.parts.stream().filter(part -> part.stat() == each).sorted(Comparator.comparingDouble(part -> -part.value()))
                    .forEach(part -> lines.add("+" + plain(part.value()) + " " + part.name()));
            if (Stat.percent(i) && sheet.bobbinPercent > 0) lines.add("+" + plain(sheet.bobbinPercent) + "% Bobbin' Time");
            if (flat && sheet.bobbinPercent > 0) lines.add("+" + plain(sheet.bobbinPercent) + " Bobbin' Time, against sea creatures");
            tip(x1, y, x2, y + ROW, lines);
            y += ROW;
        }
        if (!state.profile().accessoryPages.complete()) {
            left("Accessories: press Bag and flip every page", x1 + 6, y + 2, x2 - x1 - 12, WARN);
            y += ROW;
        }
        y += 4;
        Sources.Loadout loadout = build.loadout(build.active);
        List<String> effects = new ArrayList<>(List.of(Calc.NONE, "Sea Creature Chance", "Magic Find", "Tracking"));
        int on = Loadouts.full(build, build.active, state.inputs).beacon;
        left("Beacon", x1 + 6, y + 2, x2 - x1 - 140, MUTED);
        choice(on < 0 || on >= Stat.COUNT ? Calc.NONE : Stat.NAMES.get(on), effects, x2 - 130, y, 124, loadout.beacon.isEmpty() ? TEXT : ACCENT, value -> {
            loadout.beacon = value;
            built();
        }, () -> {
            loadout.beacon = "";
            built();
        });
        y += ROW + 1;
        y = pick(Input.BEACON_LEVEL, state.inputs.text(Input.BEACON_LEVEL), Input.BEACON_LEVEL.options, x1 + 6, y, x2 - 6, 124) + 3;
        y = earnings(build, x1, y, x2);
        y = beacons(x1, y, x2 - 6);
        List<String> levels = new ArrayList<>(List.of("auto"));
        for (int level = 50; level >= 1; level--) levels.add(String.valueOf(level));
        left("Fishing level", x1 + 6, y + 2, x2 - x1 - 80, MUTED);
        choice(build.fishingLevel > 0 ? String.valueOf(build.fishingLevel) : "auto: " + sources.fishingLevel(), levels, x2 - 72, y, 66,
                build.fishingLevel > 0 ? ACCENT : TEXT, value -> {
                    build.fishingLevel = value.equals("auto") ? 0 : Integer.parseInt(value);
                    built();
                }, () -> {
                    build.fishingLevel = 0;
                    built();
                });
        y += ROW + 2;
        left("Glowing Mush Mixin (+30 FS)", x1 + 6, y + 2, x2 - x1 - 40, MUTED);
        boolean mush = build.mixin, above = hover(x2 - 32, y, x2 - 6, y + ROW - 1);
        c.fill(x2 - 32, y, x2 - 6, y + ROW - 1, mush ? ACCENT_DARK : above ? HOVER : FIELD);
        c.text(mush ? "yes" : "no", x2 - 19 - c.width(mush ? "yes" : "no") / 2, y + 2, mush ? 0xFFFFFFFF : MUTED);
        zone(x1, y, x2, y + ROW - 1, () -> {
            build.mixin = !mush;
            built();
        }, null);
        y += ROW + 2;
        left("Temporary buffs (mayor, temple)", x1 + 6, y + 2, x2 - x1 - 40, MUTED);
        boolean ticked = build.countTicks, over = hover(x2 - 32, y, x2 - 6, y + ROW - 1);
        c.fill(x2 - 32, y, x2 - 6, y + ROW - 1, ticked ? ACCENT_DARK : over ? HOVER : FIELD);
        c.text(ticked ? "yes" : "no", x2 - 19 - c.width(ticked ? "yes" : "no") / 2, y + 2, ticked ? 0xFFFFFFFF : MUTED);
        zone(x1, y, x2, y + ROW - 1, () -> {
            build.countTicks = !ticked;
            built();
        }, null);
        y += ROW + 2;
        if (withSettings) y = ticks(sources, x1, settings(x1 + 6, y, x2 - 6), x2);
        end("sheet", y);
    }

    /** Coins an hour of every loadout at the picked spot; a click takes the loadout */
    private int earnings(Sources.Build build, int x1, int y, int x2) {
        FishingProfit.Outcome outcome = state.outcome();
        if (outcome == null || outcome.rows().isEmpty()) {
            for (int i = 0; i < Loadouts.COUNT; i++) {
                int index = i;
                line(i, x1, y, x2, build.active == i);
                left("Loadout " + (i + 1), x1 + 6, y + 2, x2 - x1 - 12, build.active == i ? ACCENT : TEXT);
                zone(x1, y, x2, y + ROW, () -> state.loadout(index), null);
                y += ROW;
            }
            return y + 6;
        }
        String island = Loadouts.placeOf(picked(outcome).worn().spot);
        List<String> spots = outcome.rows().stream().map(row -> row.worn().spot).filter(spot -> Loadouts.placeOf(spot).equals(island))
                .map(Calc.Spot::name).toList();
        left("Per hour on " + island + (spots.size() > 1 ? " (best spot)" : ""), x1 + 6, y + 2, x2 - x1 - 12, ACCENT);
        y += ROW + 1;
        java.util.function.ToDoubleFunction<Map<String, Double>> best = values -> spots.stream().mapToDouble(spot -> values.getOrDefault(spot, 0.0)).max().orElse(0);
        double most = outcome.loadouts().stream().mapToDouble(best).max().orElse(0);
        for (int i = 0; i < outcome.loadouts().size(); i++) {
            int index = i;
            double value = best.applyAsDouble(outcome.loadouts().get(i));
            line(i, x1, y, x2, build.active == i);
            left("Loadout " + (i + 1), x1 + 6, y + 2, x2 - x1 - 70, build.active == i ? ACCENT : TEXT);
            // No entry for any spot of the island: its rod is the wrong one for all of them
            if (spots.stream().noneMatch(outcome.loadouts().get(i)::containsKey)) right("wrong rod", x2 - 6, y + 2, WARN);
            else right(coins(value) + "/h", x2 - 6, y + 2, value >= most ? GOOD : GOLD);
            zone(x1, y, x2, y + ROW, () -> state.loadout(index), null);
            y += ROW;
        }
        return y + 6;
    }

    // ------------------------------------------------------------------ shards and Bestiary

    private void shards(int x1, int y1, int x2, int y2) {
        Profile p = state.profile();
        Profile.Pages pages = p.attributePages;
        int x = viewer(x1, y1);
        x = menu("Shards", Menu.ATTRIBUTES, x, y1, null, "Opens the Attribute Menu (/am)", "Flip through every page once", "Only this menu shows which attributes are switched off");
        x = menu("Bestiary", Menu.BESTIARY, x, y1, null, "Opens your Bestiary", "The pages with sea creatures light up there");
        x = menu("Bag", Menu.ACCESSORIES, x, y1, null, "Opens your Accessory Bag (/ab): for the bait accessory", "and the other accessories", "Flip through every page once");
        String text = pages.complete() ? "All shards read " + ago(pages.time())
                : pages.total() > 0 ? pages.read() + " of " + pages.total() + " pages read, the rest counts as maxed"
                : p.attributes.isEmpty() ? "Nothing read yet, every shard counts as maxed" : "From your Hunting Box. Shards missing there count as maxed";
        left(text, x + 2, y1 + 3, x2 - x - 2, pages.complete() ? MUTED : WARN);

        int middle = x1 + (x2 - x1) * 58 / 100, top = y1 + 18;
        panel(x1, top, middle - 2, y2);
        c.text("Attribute", x1 + 4, top + 4, MUTED);
        c.text("Shard", x1 + 110, top + 4, MUTED);
        right("Level", middle - 8, top + 4, MUTED);
        int y = begin("attributes", x1, top + 15, middle - 2, y2);
        int index = 0;
        for (Map.Entry<String, List<String[]>> group : shardGroups().entrySet()) {
            if (visible(y)) c.text(group.getKey(), x1 + 4, y + 2, ACCENT);
            y += ROW + 1;
            index = 0;
            for (String[] pair : group.getValue()) {
            if (visible(y)) {
                int level = p.levelOf(pair[0]);
                line(index, x1, y, middle - 2, false);
                left(pair[0], x1 + 4, y + 2, 104, TEXT);
                left(pair[1], x1 + 110, y + 2, middle - x1 - 190, MUTED);
                for (int i = 0; i < 10; i++) c.fill(middle - 74 + i * 4, y + 3, middle - 71 + i * 4, y + 9, i < level ? ACCENT : LINE);
                right(level < 0 ? "?" : String.valueOf(level), middle - 8, y + 2, level < 0 ? WARN : level >= 10 ? GOOD : TEXT);
                shardTip(p, pair, level, x1, y, middle - 2);
            }
            y += ROW;
            index++;
            }
            y += 4;
        }
        end("attributes", y);

        panel(middle + 2, top, x2, y2);
        c.text("Bestiary", middle + 6, top + 4, MUTED);
        right("Tier", x2 - 6, top + 4, MUTED);
        y = begin("bestiary", middle + 2, top + 15, x2, y2);
        index = 0;
        for (GameData.Creature creature : bestiary()) {
            if (visible(y)) {
                Integer tier = p.bestiary.get(Profile.key(creature.label()));
                line(index, middle + 2, y, x2, false);
                left(creature.label(), middle + 6, y + 2, x2 - middle - 56, RARITY.getOrDefault(creature.rarity, TEXT));
                right(tier == null ? "? / " + creature.maxTier : tier + " / " + creature.maxTier, x2 - 6, y + 2, tier == null ? WARN : tier >= creature.maxTier ? GOOD : TEXT);
                if (tier == null) tip(middle + 2, y, x2, y + ROW, List.of("Not read yet, counts as maxed"));
            }
            y += ROW;
            index++;
        }
        end("bestiary", y);
    }

    private Map<String, List<String[]>> shardGroups;

    /** The shards by what they raise; whatever raises none of the four stands under "Misc" */
    private Map<String, List<String[]>> shardGroups() {
        if (shardGroups != null) return shardGroups;
        shardGroups = new java.util.LinkedHashMap<>();
        List<Integer> stats = List.of(Stat.FS, Stat.SCC, Stat.TRACK, Stat.MF);
        for (int stat : stats) shardGroups.put(Stat.NAMES.get(stat), new ArrayList<>());
        shardGroups.put("Misc", new ArrayList<>());
        for (String[] pair : Profile.SHARDS) {
            int stat = Sources.all().stream().filter(source -> source.attribute.equals(pair[0])).flatMap(source -> java.util.Arrays.stream(source.effects))
                    .map(Sources.Effect::stat).filter(stats::contains).findFirst().orElse(-1);
            // The echo of an echo has no stat of its own, but belongs to the trackers
            if (pair[0].startsWith("Echo of E")) stat = Stat.TRACK;
            shardGroups.get(stat < 0 ? "Misc" : Stat.NAMES.get(stat)).add(pair);
        }
        shardGroups.values().removeIf(List::isEmpty);
        return shardGroups;
    }

    /** What the shard gives now and at level 10; a click buys what is missing to get there */
    private void shardTip(Profile p, String[] pair, int level, int x1, int y, int x2) {
        boolean off = p.switchedOff.contains(Profile.lower(pair[0]));
        Integer real = p.attributes.get(Profile.lower(pair[0]));
        List<String> lines = new ArrayList<>(List.of(pair[0] + " (" + pair[1] + " Shard)"));
        Sources sources = new Sources(state.build(), p);
        if (real != null && real >= 10) {
            lines.add(sources.shardText(pair[0], 10));
        } else {
            lines.add(real == null ? "Not read yet, counts as level 10" : "Now, level " + real + ": " + sources.shardText(pair[0], real));
            lines.add("Level 10: " + sources.shardText(pair[0], 10));
        }
        if (off) lines.add("Switched off in your Attribute Menu: counts as 0");
        int missing = p.shardsMissing(pair);
        if (real != null && real < 10) {
            lines.add(missing > 0 ? "Click: Bazaar, " + missing + " shards to level 10 into the clipboard" : "Your Hunting Box holds enough for level 10");
        }
        tip(x1, y, x2, y + ROW, lines);
        if (missing > 0) zone(x1, y, x2, y + ROW, () -> host.buy(pair[1] + " Shard", missing), null);
    }

    private List<GameData.Creature> sortedCreatures;

    private List<GameData.Creature> bestiary() {
        if (sortedCreatures == null) sortedCreatures = state.data.creatures.stream().filter(c -> c.maxTier > 0).sorted(Comparator.comparing(GameData.Creature::label)).toList();
        return sortedCreatures;
    }

    // ------------------------------------------------------------------ builder

    private void built() {
        state.changed();
    }

    private int pick(Input input, String shown, List<String> options, int x1, int y, int x2, int box) {
        tip(x1, y, x2, y + ROW, wrap(input.help, 230));
        return pick(input.label, shown, options, state.inputs.origin(input) == Inputs.Origin.OWN, x1, y, x2, box,
                v -> state.inputs.set(input, input.kind == Input.Kind.SWITCH ? String.valueOf(v.equals("yes")) : v), () -> state.inputs.clear(input));
    }

    private int pick(String label, String shown, List<String> options, boolean own, int x1, int y, int x2, int box, java.util.function.Consumer<String> take, Runnable back) {
        left(label, x1, y + 2, x2 - x1 - box - 4, MUTED);
        choice(shown, options, x2 - box, y, box, own ? ACCENT : TEXT, value -> {
            take.accept(value);
            built();
        }, () -> {
            back.run();
            built();
        });
        return y + ROW + 1;
    }

    // ------------------------------------------------------------------ what no menu shows

    /** Cakes, potions, stews and the like: the player ticks them. @return where the column goes on */
    private int ticks(Sources sources, int x1, int y, int x2) {
        c.text("Not readable: tick yourself", x1 + 6, y + 5, ACCENT);
        y += 17;
        int index = 0;
        for (Sources.Source source : Sources.all()) {
            if (!source.attribute.isEmpty() || source.one.equals("beacon") || source.one.equals("bait") || source.name.equals(Sources.CHUMCAP)
                    || source.name.equals("Glowing Mush Mixin") || sources.read(source) >= 0) continue;
            if (visible(y)) sourceLine(index, sources, source, x1, y, x2);
            y += ROW;
            index++;
        }
        return y + 4;
    }

    private void sourceLine(int index, Sources sources, Source source, int x1, int y, int x2) {
        int level = sources.level(source), read = sources.read(source);
        boolean own = state.build().levels.containsKey(source.id);
        line(index, x1, y, x2, false);
        c.fill(x1 + 3, y + 3, x1 + 8, y + 8, own ? ACCENT : read >= 0 ? GOOD : MUTED);
        int right = x2 - 8;
        String count = source.max == 1 ? level > 0 ? "yes" : "no" : level + "/" + source.max;
        right(count, right, y + 2, level > 0 ? TEXT : MUTED);
        right -= 34;

        StringBuilder gives = new StringBuilder();
        List<String> lines = new ArrayList<>(List.of(source.nameAt(level) + (source.note.isEmpty() ? "" : " (" + source.note + ")")));
        int colour = MUTED;
        for (Effect effect : source.effects) {
            double value = sources.value(source, effect, Math.max(1, level), null);
            if (value == 0) continue;
            boolean counts = level > 0 && sources.holds(effect.only(), null);
            if (gives.isEmpty() || counts && colour == MUTED) colour = counts ? Stat.colour(effect.stat()) : MUTED;
            gives.append(gives.isEmpty() ? "" : ", ").append('+').append(plain(value)).append(' ').append(Stat.SHORT.get(effect.stat()));
            String only = Sources.words(effect.only());
            lines.add("+" + plain(value) + " " + Stat.NAMES.get(effect.stat()) + (only.isEmpty() ? "" : " (" + only + ")"));
        }
        String text = fit(gives.toString(), 96);
        right(text, right, y + 2, colour);
        left(source.nameAt(level), x1 + 12, y + 2, right - c.width(text) - x1 - 18, level > 0 ? TEXT : MUTED);
        lines.add(source.max == 1 ? "Click: on or off" : "Click: one more, right-click: one less");
        if (own) lines.add(source.max == 1 ? "Right-click: back to what the game shows" : "At 0, right-click: back to what the game shows");
        tip(x1, y, x2, y + ROW, lines);
        Runnable forget = () -> {
            state.build().levels.remove(source.id);
            built();
        };
        zone(x1, y, x2, y + ROW, () -> {
            sources.set(source, level >= source.max ? 0 : source.max > 20 && level > 0 ? Math.min(source.max, level + 5) : source.max > 20 ? source.max : level + 1);
            built();
        }, source.max == 1 || level == 0 ? forget : () -> {
            sources.set(source, Math.max(0, level - (source.max > 20 ? 5 : 1)));
            built();
        });
    }

    // ------------------------------------------------------------------ prices

    private List<Map.Entry<String, String>> names;

    private void prices(int x1, int y1, int x2, int y2) {
        if (names == null) names = PriceList.names(state.data).entrySet().stream().filter(e -> !e.getKey().equals("COINS")).sorted(Map.Entry.comparingByValue()).toList();
        field("search", search.isEmpty() ? "Search" : search, x1, y1 + 1, 150, search.isEmpty() ? MUTED : TEXT, true, text -> {
            search = text;
            scrollToTop("prices");
        }, () -> search = "");
        left("Click into the last column for a price of your own, right-click takes it back", x1 + 158, y1 + 3, x2 - x1 - 158, MUTED);
        panel(x1, y1 + 16, x2, y2);
        int own = x2 - 74, source = own - 14, price = source - 52;
        c.text("Item", x1 + 4, y1 + 20, MUTED);
        right("after tax", price, y1 + 20, MUTED);
        right("from", source, y1 + 20, MUTED);
        right("yours", x2 - 8, y1 + 20, MUTED);
        int y = begin("prices", x1, y1 + 31, x2, y2), index = 0;
        String wanted = search.toLowerCase(Locale.ROOT).trim();
        PriceList list = state.prices();
        for (Map.Entry<String, String> entry : names) {
            if (!wanted.isEmpty() && !entry.getValue().toLowerCase(Locale.ROOT).contains(wanted)) continue;
            if (visible(y)) {
                String id = entry.getKey();
                PriceList.Price market = list == null ? new PriceList.Price(0, "...") : list.marketOf(id);
                Double mine = state.ownPrices().get(id);
                line(index, x1, y, x2, false);
                left(entry.getValue(), x1 + 4, y + 2, price - x1 - 60, TEXT);
                right(market.coins() > 0 ? coins(market.coins()) : "-", price, y + 2, mine == null ? GOLD : MUTED);
                right(market.source(), source, y + 2, market.coins() > 0 ? MUTED : WARN);
                field("price:" + id, mine == null ? "" : plain(mine), own, y, x2 - own - 4, ACCENT, false, typed -> {
                    Double value = Inputs.parse(typed);
                    if (value != null) state.ownPrices().put(id, value);
                    else if (typed.isBlank()) state.ownPrices().remove(id);
                    state.changed();
                }, () -> {
                    state.ownPrices().remove(id);
                    state.changed();
                });
            }
            y += ROW;
            index++;
        }
        end("prices", y);
    }

    // ------------------------------------------------------------------ numbers

    static String coins(double value) {
        if (value < 0) return "-" + coins(-value);
        if (value >= 1e9) return Inputs.plain(value / 1e9) + "b";
        if (value >= 1e6) return Inputs.plain(value / 1e6) + "m";
        if (value >= 1e3) return String.format(Locale.ROOT, "%.1fk", value / 1e3).replace(".0k", "k");
        return String.format(Locale.ROOT, "%.1f", value).replaceAll("\\.0$", "");
    }

    /** Something that comes less than once in 100 hours reads better the other way round */
    static String amount(double value) {
        if (value <= 0) return "-";
        if (value >= 100) return String.format(Locale.ROOT, "%,.0f", value);
        if (value >= 0.01) return Inputs.plain(value);
        return String.format(Locale.ROOT, "1 in %,.0f h", 1 / value);
    }

    /** A dye, always as "one in so many hours" */
    static String oneIn(double perHour) {
        if (perHour <= 0) return "-";
        double hours = 1 / perHour;
        return hours < 10 ? "1/" + Inputs.plain(Math.round(hours * 10) / 10.0) + "h" : String.format(Locale.ROOT, "1/%,.0fh", hours);
    }

    private static String percent(double chance) {
        double value = chance * 100;
        return value <= 0 ? "-" : value >= 0.01 ? Inputs.plain(value) + "%" : String.format(Locale.ROOT, "%.4f%%", value);
    }
}
