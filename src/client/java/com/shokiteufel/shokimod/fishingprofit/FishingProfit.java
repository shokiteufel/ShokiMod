package com.shokiteufel.shokimod.fishingprofit;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParseException;
import com.shokiteufel.shokimod.scanner.CalcExport;
import com.shokiteufel.shokimod.util.ModPaths;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * The state behind {@code /shoki fishingprofit}: what the player typed in, what the menus showed, the prices, and the finished calculation.
 *
 * <p>All of it belongs to the game's own thread. Only the calculation runs beside it, on copies, and hands back one finished {@link Outcome}.
 */
public final class FishingProfit {

    private static final Logger LOGGER = LoggerFactory.getLogger("ShokiModFishingProfit");
    private static final String FILE = "fishing-profit.json";
    private static final long PRICE_GAP_MILLIS = 15_000L;
    private static final long LIVE_GAP_MILLIS = 1_000L;

    /** What the file keeps */
    static final class Saved {
        /** Trophy Chance of the Kuudra pet, which is only shown in the pet menu and on the Crimson Isle */
        double trophyBait;
        /** Goes up when a value in the file gets another meaning; 0 = written before 2.16.3 */
        int version;
        /** Set by opening the window for the first time: from then on the menus are read */
        boolean used;
        Map<String, String> own = new HashMap<>();
        /** The last bait and hooks per hour that were seen: both are only known while fishing */
        Map<String, String> seen = new HashMap<>();
        Map<String, Double> prices = new HashMap<>();
        Temple temple;
        /** Rods and pieces of the player, by name */
        Map<String, Owned> owned = new java.util.LinkedHashMap<>();
        Sources.Build build = new Sources.Build();
        String spot = "";
        String tab = "";
    }

    /** A remembered item: its slot and its description */
    record Owned(String slot, List<String> lore) {
    }

    /** One finished calculation, together with what it was calculated from; "loadouts" holds what each of the five brings at every spot */
    public record Outcome(List<Calc.SpotRow> rows, PriceList prices, Map<String, Calc> calcs, Profile profile, Calc.Settings settings,
                          List<Map<String, Double>> loadouts, Boolean lavaRod) {
        /** Can the rod of the loadout fish here at all? */
        public boolean fishable(Calc.Spot spot) {
            return lavaRod == null || lavaRod == spot.lava();
        }

        /** The calculation of one spot, with what counts on its island */
        public Calc calc(String spot) {
            return calcs.getOrDefault(spot, calcs.values().iterator().next());
        }
    }

    private static final int MOST_OWNED = 150;

    private static final java.util.regex.Pattern TROPHY_CHANCE = java.util.regex.Pattern.compile("Grants \\+([\\d.]+)\\D{0,3}Trophy Chance");

    /** The Trophy Chance a Kuudra pet's description names, or 0: its perk counts without the pet being out */
    static double trophyBaitOf(String name, List<String> lore) {
        if (!name.contains("Kuudra") || lore.stream().noneMatch(line -> line.trim().equals("Trophy Bait"))) return 0;
        java.util.regex.Matcher m = TROPHY_CHANCE.matcher(String.join(" ", lore));
        return m.find() ? Double.parseDouble(m.group(1)) : 0;
    }

    /** An item of the player's that a loadout could wear; the game's side calls this for what lies in the inventory and the storages */
    public static void remember(String name, List<String> lore) {
        double bait = inUse() ? trophyBaitOf(name, lore) : 0;
        if (bait > stored().trophyBait) {
            stored().trophyBait = bait;
            if (instance != null) {
                instance.stale = true;
                instance.save();
            } else {
                ownedDirty = true;
            }
        }
        String slot = Loadouts.slotOf(lore);
        if (!inUse() || name.isEmpty() || !Loadouts.useful(slot, name, lore)) return;
        Owned now = new Owned(slot, List.copyOf(lore));
        if (now.equals(stored().owned.get(name)) || !stored().owned.containsKey(name) && stored().owned.size() >= MOST_OWNED) return;
        stored().owned.put(name, now);
        if (instance != null) {
            instance.stale = true;
            instance.save();
        } else {
            ownedDirty = true;
        }
    }

    private static boolean ownedDirty;

    private Map<String, Gear> owned() {
        Map<String, Gear> out = new java.util.LinkedHashMap<>();
        saved.owned.forEach((name, item) -> out.put(name, new Gear(item.slot(), name, item.lore())));
        return out;
    }

    /** The loadout that is shown and calculated with */
    public void loadout(int index) {
        saved.build.select(index);
        changed();
    }

    /** What the state needs from the game; the tests bring their own */
    public interface World extends PriceList.Market {
        CalcExport.Export export();

        int revision();

        Inputs.Live live();

        /** Is there another mod whose /pv window knows the Bestiary? */
        default boolean profileViewer() {
            return false;
        }

        /** Says that prices are looked at, so that they are kept fresh */
        void wantPrices();
    }

    private static final ExecutorService WORKER = Executors.newSingleThreadExecutor(task -> {
        Thread thread = new Thread(task, "ShokiMod fishing profit");
        thread.setDaemon(true);
        return thread;
    });

    private static Saved stored;
    private static FishingProfit instance;

    private final World world;
    private final Saved saved;
    private final boolean keep;
    public final GameData data = GameData.get();
    public final Inputs inputs;
    private Profile profile = new Profile();
    private final Map<View.Menu, MenuGuide.Progress> progress = new java.util.EnumMap<>(View.Menu.class);
    private PriceList prices;
    private volatile Outcome outcome;
    private volatile long asked;
    private int seenRevision = -1;
    private long lastLive, lastPrices;
    private boolean stale = true;

    FishingProfit(World world, Saved saved, boolean keep) {
        this.world = world;
        this.saved = saved;
        this.keep = keep;
        this.inputs = new Inputs(saved.own);
    }

    /** Has the window ever been opened? Before that the mod reads nothing for it */
    public static boolean inUse() {
        return stored().used;
    }

    /** The one state of the game, made when the window opens for the first time */
    public static FishingProfit get(World world) {
        if (instance == null) instance = new FishingProfit(world, stored(), true);
        if (!stored().used) {
            stored().used = true;
            instance.save();
        }
        return instance;
    }

    /** A state that writes no file, for the tests */
    static FishingProfit trial(World world, Saved saved) {
        return new FishingProfit(world, saved, false);
    }

    // ------------------------------------------------------------------ what the window shows

    public Profile profile() {
        return profile;
    }

    /** How much of a menu was read so far */
    public MenuGuide.Progress progress(View.Menu menu) {
        return progress.getOrDefault(menu, new MenuGuide.Progress(0, 0));
    }

    public boolean profileViewer() {
        return world.profileViewer();
    }

    /** The newest finished calculation, or null before the first one */
    public Outcome outcome() {
        return outcome;
    }

    public boolean busy() {
        return stale || outcome == null;
    }

    public PriceList prices() {
        return prices;
    }

    public Sources.Build build() {
        return saved.build;
    }

    public Map<String, Double> ownPrices() {
        return saved.prices;
    }

    public String spot() {
        return saved.spot;
    }

    public void spot(String name) {
        saved.spot = name;
        save();
    }

    public String tab() {
        return saved.tab;
    }

    public void tab(String name) {
        saved.tab = name;
        save();
    }

    /** To be called after everything the player changes */
    public void changed() {
        stale = true;
        save();
    }

    // ------------------------------------------------------------------ keeping up

    /** Called while the window is open: takes over new menus, new prices and what can be seen right now, and calculates again if something is different */
    public void refresh(long now) {
        boolean again = stale;
        if (ownedDirty) {
            ownedDirty = false;
            save();
            again = true;
        }
        if (world.revision() != seenRevision) {
            seenRevision = world.revision();
            CalcExport.Export export = world.export();
            profile = Profile.of(export, data);
            for (View.Menu menu : View.Menu.values()) progress.put(menu, MenuGuide.progress(menu, export, profile, 0L));
            lastLive = 0;
            again = true;
        }
        if (now - lastLive >= LIVE_GAP_MILLIS) {
            lastLive = now;
            again |= look();
        }
        if (prices == null || stale || now - lastPrices >= (prices.loaded ? PRICE_GAP_MILLIS : LIVE_GAP_MILLIS)) {
            lastPrices = now;
            world.wantPrices();
            prices = new PriceList(data, world, inputs.text(Input.SELL), com.shokiteufel.shokimod.util.BazaarTax.percent(), saved.prices);
            again = true;
        }
        if (again) calculate();
    }

    /** @return whether a value is another one than before */
    private boolean look() {
        Inputs.Live live = world.live();
        profile.effects = live.effects() == null ? null : new HashSet<>(live.effects());
        profile.mayorPerks = live.mayorPerks();
        Map<Input, String> read = Inputs.readings(profile, live);
        boolean fresh = temple(live.temple());
        for (Input input : List.of(Input.BAIT, Input.HOOKS)) {
            String value = read.get(input);
            String before = saved.seen.get(input.name());
            if (value != null && !value.equals(before)) {
                saved.seen.put(input.name(), value);
                fresh = true;
            } else if (value == null && before != null) {
                read.put(input, before);
            }
        }
        profile.bait = live.bait().isEmpty() ? saved.seen.getOrDefault(Input.BAIT.name(), "") : live.bait();
        if (fresh) save();
        return inputs.read(read);
    }

    /** The tab list shows the temple only in some places, but the bonus runs for weeks: the last one seen counts until it ends. @return whether it changed */
    private boolean temple(Temple shown) {
        boolean fresh = false;
        if (shown != null) {
            Temple before = saved.temple;
            // The end is added up from a clock that only shows seconds
            fresh = before == null || before.fortune() != shown.fortune() || Math.abs(before.until() - shown.until()) > 60_000L;
            if (fresh) saved.temple = shown;
        }
        profile.temple = saved.temple == null ? -1 : saved.temple.until() > System.currentTimeMillis() ? saved.temple.fortune() : 0;
        return fresh;
    }

    private void calculate() {
        stale = false;
        long turn = ++asked;
        profile.owned = owned();
        for (Profile.Bonus bonus : profile.bonuses("Trophy Chance")) {
            if (bonus.name().contains(SourceTable.TROPHY_BAIT) && bonus.value() > saved.trophyBait) {
                saved.trophyBait = bonus.value();
                save();
            }
        }
        profile.trophyBait = saved.trophyBait;
        Profile now = profile;
        PriceList worth = prices;
        int active = saved.build.active;
        // Each island has its own shards and perks, so every loadout is put together once per island
        List<Calc.Spot> spots = Calc.spots(inputs.on(Input.TREASURE));
        List<Map<String, Calc.Settings>> setups = new java.util.ArrayList<>();
        // A lava rod for lava, a water rod for water: a loadout earns nothing with the wrong one
        List<Boolean> rods = new java.util.ArrayList<>();
        for (int i = 0; i < Loadouts.COUNT; i++) {
            rods.add(new Sources(Loadouts.view(saved.build, i), now).lavaRod());
            Map<String, Calc.Settings> places = new java.util.LinkedHashMap<>();
            for (Calc.Spot spot : spots) {
                String place = Loadouts.placeOf(spot);
                if (!places.containsKey(place)) places.put(place, Loadouts.apply(inputs.settings(), inputs, now, saved.build, i, place));
            }
            setups.add(places);
        }
        Calc.Settings settings = setups.get(active).values().iterator().next();
        // A copy: the player goes on ticking while this is calculated
        Sources.Build ticks = new Sources.Build();
        ticks.levels = new HashMap<>(saved.build.levels);
        Runnable work = () -> {
            // Typed on meanwhile: only the newest question is worth an answer
            if (turn != asked) return;
            try {
                List<Calc.SpotRow> rows = null;
                Map<String, Calc> calcs = new HashMap<>();
                List<Map<String, Double>> loadouts = new java.util.ArrayList<>();
                for (int i = 0; i < setups.size(); i++) {
                    Map<String, Calc> byPlace = new HashMap<>();
                    List<Calc.SpotRow> own = new java.util.ArrayList<>();
                    for (Calc.Spot spot : spots) {
                        String place = Loadouts.placeOf(spot);
                        Calc.Settings there = setups.get(i).get(place);
                        Calc calc = byPlace.computeIfAbsent(place, key -> new Calc(data, now, there, worth::value, worth::cost, ticks));
                        own.add(calc.row(spot));
                        if (i == active) calcs.put(spot.name(), calc);
                    }
                    Calc.sort(own, settings.forDyes);
                    Boolean rod = rods.get(i);
                    loadouts.add(Loadouts.atSpots(own.stream().filter(row -> rod == null || rod == row.worn().spot.lava()).toList()));
                    if (i == active) {
                        // The spots of the other kind go to the end
                        if (rod != null) own.sort(java.util.Comparator.comparing(row -> rod != row.worn().spot.lava()));
                        rows = own;
                    }
                }
                outcome = new Outcome(rows, worth, calcs, now, settings, loadouts, rods.get(active));
            } catch (RuntimeException e) {
                LOGGER.warn("[ShokiMod] Fishing profit could not be calculated", e);
            }
        };
        if (keep) WORKER.execute(work);
        else work.run();
    }

    // ------------------------------------------------------------------ the file

    private static Gson gson() {
        return new GsonBuilder().disableHtmlEscaping().setPrettyPrinting().create();
    }

    private static Saved stored() {
        if (stored != null) return stored;
        Path file = ModPaths.resolve(FILE);
        if (Files.isRegularFile(file)) {
            try {
                stored = parse(Files.readString(file, StandardCharsets.UTF_8));
            } catch (IOException | JsonParseException e) {
                LOGGER.warn("[ShokiMod] Could not read {}, starting a new one: {}", file, e.toString());
            }
        }
        if (stored == null) stored = parse("{}");
        return stored;
    }

    /** Someone may have edited the file: what is missing in it is simply empty */
    static Saved parse(String json) {
        Saved saved = gson().fromJson(json, Saved.class);
        if (saved == null) saved = new Saved();
        if (saved.own == null) saved.own = new HashMap<>();
        if (saved.seen == null) saved.seen = new HashMap<>();
        if (saved.prices == null) saved.prices = new HashMap<>();
        if (saved.build == null) saved.build = new Sources.Build();
        if (saved.build.levels == null) saved.build.levels = new HashMap<>();
        if (saved.build.gear == null) saved.build.gear = new HashMap<>();
        if (saved.build.loadouts == null) saved.build.loadouts = new java.util.ArrayList<>();
        if (saved.owned == null) saved.owned = new java.util.LinkedHashMap<>();
        if (saved.build.reforge == null) saved.build.reforge = new HashMap<>();
        if (saved.build.place == null) saved.build.place = "";
        if (saved.build.creature == null) saved.build.creature = "";
        saved.own.values().removeIf(java.util.Objects::isNull);
        saved.prices.values().removeIf(java.util.Objects::isNull);
        // Until then this perk was just on or off
        if (saved.version < 1) saved.build.levels.computeIfPresent("other:Subterranean Fisher", (id, level) -> level > 0 ? 40 : 0);
        // The general hooks per hour have no field of their own any more: they move to the loadouts without one
        String hooks = saved.own.remove(Input.HOOKS.name());
        Double each = hooks == null ? null : Inputs.parse(hooks);
        if (each != null) {
            for (int i = 0; i < Loadouts.COUNT; i++) {
                if (saved.build.loadout(i).hooks <= 0) saved.build.loadout(i).hooks = each;
            }
        }
        saved.version = 1;
        // Up to 2.16.1 buckets were counted one by one, and the Beacon was ticked in the builder
        boolean bucket = "true".equals(saved.own.remove("OWN_BUCKET"));
        if (bucket || !"0".equals(saved.own.getOrDefault("BUCKETS", "0"))) saved.own.putIfAbsent(Input.CHUMCAP.name(), "true");
        saved.own.keySet().removeAll(List.of("BUCKETS", "BOBBERS", "BOBBIN"));
        // These two were just on or off
        for (Input perk : List.of(Input.SPOOKY_SAVANT, Input.SHARK_SONAR)) {
            saved.own.computeIfPresent(perk.name(), (name, value) -> value.equals("true") ? "5" : value.equals("false") ? "0" : value);
        }
        for (Sources.Source source : Sources.all()) {
            Integer level = source.one.equals("beacon") ? saved.build.levels.remove(source.id) : null;
            if (level == null || level <= 0) continue;
            saved.own.putIfAbsent(Input.BEACON.name(), Stat.NAMES.get(source.effects[0].stat()));
            saved.own.putIfAbsent(Input.BEACON_LEVEL.name(), Inputs.BEACON_LEVELS.get(Math.min(level, Inputs.BEACON_LEVELS.size()) - 1));
        }
        if (saved.spot == null) saved.spot = "";
        if (saved.tab == null) saved.tab = "";
        return saved;
    }

    private void save() {
        if (!keep) return;
        String json = gson().toJson(saved);
        // The same thread for every write, so that an older state never ends up on top of a newer one
        WORKER.execute(() -> {
            Path target = ModPaths.resolve(FILE);
            Path draft = target.resolveSibling(FILE + ".tmp");
            try {
                Files.writeString(draft, json, StandardCharsets.UTF_8);
                Files.move(draft, target, StandardCopyOption.REPLACE_EXISTING);
            } catch (IOException e) {
                LOGGER.warn("[ShokiMod] Could not write {}: {}", target, e.toString());
            }
        });
    }
}
