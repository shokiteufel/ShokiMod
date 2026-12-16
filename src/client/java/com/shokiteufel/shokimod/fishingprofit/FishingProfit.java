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
        /** Goes up when a value in the file gets another meaning; 0 = written before 2.16.3 */
        int version;
        /** Set by opening the window for the first time: from then on the menus are read */
        boolean used;
        Map<String, String> own = new HashMap<>();
        /** The last bait and hooks per hour that were seen: both are only known while fishing */
        Map<String, String> seen = new HashMap<>();
        Map<String, Double> prices = new HashMap<>();
        Temple temple;
        Sources.Build build = new Sources.Build();
        String spot = "";
        String tab = "";
    }

    /** One finished calculation, together with what it was calculated from */
    public record Outcome(List<Calc.SpotRow> rows, PriceList prices, Calc calc, Profile profile, Calc.Settings settings) {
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
            prices = new PriceList(data, world, inputs.text(Input.SELL), inputs.number(Input.TAX), saved.prices);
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
        Profile now = profile;
        PriceList worth = prices;
        Calc.Settings settings = inputs.settings();
        // A copy: the player goes on ticking while this is calculated
        Sources.Build ticks = new Sources.Build();
        ticks.levels = new HashMap<>(saved.build.levels);
        Runnable work = () -> {
            // Typed on meanwhile: only the newest question is worth an answer
            if (turn != asked) return;
            try {
                Calc calc = new Calc(data, now, settings, worth::value, worth::cost, ticks);
                outcome = new Outcome(calc.compare(), worth, calc, now, settings);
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
        if (saved.build.reforge == null) saved.build.reforge = new HashMap<>();
        if (saved.build.place == null) saved.build.place = "";
        if (saved.build.weather == null) saved.build.weather = "";
        if (saved.build.creature == null) saved.build.creature = "";
        saved.own.values().removeIf(java.util.Objects::isNull);
        saved.prices.values().removeIf(java.util.Objects::isNull);
        // Until then this perk was just on or off
        if (saved.version < 1) saved.build.levels.computeIfPresent("other:Subterranean Fisher", (id, level) -> level > 0 ? 40 : 0);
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
