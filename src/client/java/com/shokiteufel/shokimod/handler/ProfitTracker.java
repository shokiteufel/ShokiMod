package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.ShokiMod;
import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.data.ModConfig.ProfitCategory;
import com.shokiteufel.shokimod.scanner.ItemChanges;
import com.shokiteufel.shokimod.util.CollectionData;
import com.shokiteufel.shokimod.util.ItemNames;
import com.shokiteufel.shokimod.util.ItemValue;
import com.shokiteufel.shokimod.util.ItemValue.SellMode;
import com.shokiteufel.shokimod.util.PetLevels;
import com.shokiteufel.shokimod.util.SkyBlockItems;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The profit tracker: what has been gained since the reset, and what it earns.
 *
 * What is counted is what {@link ItemChanges} reports - that is, everything that has actually
 * gone into the inventory or into a sack. The chat no longer plays a role,
 * and neither does the question of whether Hypixel considers a find worth reporting.
 *
 * Two things can be set individually for every item:
 *
 * <ul>
 *   <li><b>Whether it is in the box.</b> Either everything is in it except what one
 *       hides, or only what one has clicked. In both cases everything is
 *       counted - whoever changes the selection later still finds the earlier
 *       finds there. Hiding deletes nothing.</li>
 *   <li><b>How it turns into money.</b> Instant sell, sell order or merchant, per
 *       item. Shards are sold instantly, a Deep Sea Orb is put into an order,
 *       and Enchanted Pumpkin is only taken by the NPC anyway. Without an own choice the
 *       default of the box applies.</li>
 * </ul>
 *
 * The time runs as in the Sea creature tracker: pause after inactivity, and the
 * waiting time since the last find is then subtracted again.
 */
public final class ProfitTracker {

    private static final long SAVE_INTERVAL_MILLIS = 15_000L;

    /** One row in the box: item, quantity, value of the whole stack */
    /**
     * One row of the box.
     *
     * The quantity is a whole number, even for converted goods: crafting happens in
     * whole pieces, and what is not enough for one stays behind. 400 Bones are
     * two Enchanted Bones and eighty Bones - not two and a half.
     */
    public record Row(String itemId, String name, long count, double value, boolean priced, SellMode mode) {
    }

    private static long lastTickMillis = 0L;
    private static long lastActivityMillis = 0L;
    /** Time since the last find that is not yet confirmed - is dropped on pause */
    private static long unconfirmedMillis = 0L;
    private static boolean paused = true;
    private static boolean dirty = false;
    private static long lastSaveMillis = 0L;
    /** Was one in the dungeon or in Kuudra on the last tick? For the moment in which one leaves */
    private static boolean wasInstance = false;

    private ProfitTracker() {
    }

    public static ProfitCategory cfg() {
        return ModConfig.INSTANCE.profit;
    }

    public static boolean enabled() {
        return cfg().enabled;
    }

    public static void register() {
        ItemChanges.listen(ProfitTracker::onGains);
        // Before the tracker's tick, so that it already has this tick's answer
        InstanceClock.register();
        ClientTickEvents.END_CLIENT_TICK.register(ProfitTracker::tick);
        // Read the days before the window needs them
        ProfitLog.preload();
    }

    /** A batch of additions from the inventory or from a sack */
    private static void onGains(Map<String, Integer> gains) {
        if (!enabled()) return;

        boolean counted = false;
        for (Map.Entry<String, Integer> entry : gains.entrySet()) {
            String itemId = entry.getKey();
            int amount = entry.getValue();
            if (itemId == null || amount <= 0) continue;
            // Only the first find of an item goes into the log. When mining, something drops
            // every second - line by line the log would be unreadable after an
            // hour, and it says no more than "this here was recognized"
            boolean first = !cfg().counts.containsKey(itemId);
            cfg().counts.merge(itemId, amount, Integer::sum);
            cfg().dayCounts.merge(itemId, amount, Integer::sum);
            cfg().totalCounts.merge(itemId, amount, Integer::sum);
            // The day remembers what the find is worth at the current price - that stays in the log. Without a price nothing is added;
            // when the day is closed, the price of that moment applies to such an item (frozenCoins)
            double unit = unitPrice(itemId, amount);
            if (unit > 0) cfg().dayCoins.merge(itemId, unit * amount, Double::sum);
            counted = true;
            // The name colour is only seen at the moment of the find - hold on to it
            // while it is there
            if (!cfg().colours.containsKey(itemId)) {
                int colour = ItemChanges.colourOf(itemId);
                if (colour != 0) cfg().colours.put(itemId, colour);
            }
            if (first) {
                ShokiMod.LOGGER.info("[Profit] first {} x{} via {}", itemId, amount, ItemChanges.lastSource());
            }
            playSound(itemId);
        }

        if (counted) {
            markActivity(ItemChanges.fensterMillis());
            dirty = true;
        }
    }

    /** This is how far back at most the credit at the start of a streak reaches: Hypixel batches the sacks in bursts of thirty seconds */
    static final long GUTSCHRIFT_MAX_MILLIS = 30_000L;

    /**
     * What the clock gets added at the first find of a streak. A sack message only comes once the thirty seconds are over, and names
     * its window ("Last 30s"): whoever starts fishing has already been working that long by then, but the clock was still stopped. In the middle of a streak
     * it is running anyway, there is nothing to credit there - otherwise the time would count twice. Nor without a running clock.
     *
     * From Schiggy's recording of 09.11.: in twelve streaks the clock was missing 18 to 58 seconds at the start, together almost a tenth of the play time.
     */
    static long startGutschrift(boolean pausiert, boolean uhrLaeuft, long fensterMillis, long seitLetztemFundMillis) {
        if (!pausiert || !uhrLaeuft || fensterMillis <= 0L) return 0L;
        // Never further back than the last find: up to there the previous streak has already counted the time
        long gutschrift = Math.min(fensterMillis, GUTSCHRIFT_MAX_MILLIS);
        return seitLetztemFundMillis > 0L ? Math.min(gutschrift, seitLetztemFundMillis) : gutschrift;
    }

    /** When the last find came (epoch, 0 = none yet) - for the limit of the credit */
    private static long lastFindMillis = 0L;

    /** For this long without a find the day still counts as running. Fixed, not configurable */
    private static final long DAY_PAUSE_MILLIS = 30_000L;
    private static boolean dayPaused = true;

    /** When [Pause] was clicked; 0 once a find has started the clock again */
    private static long handPausedAt = 0L;

    /** Is there a clock running that [Pause] can stop? In the dungeon and in Kuudra it always runs */
    public static boolean canPause() {
        return clockRuns() && !paused && !InstanceClock.inside();
    }

    /** [Pause] in the heading: the clock stops at once and goes on with the next find. What has run up to the click stays, the user was there until then */
    public static void pauseByHand() {
        long now = System.currentTimeMillis();
        unconfirmedMillis = 0L;
        lastActivityMillis = 0L;
        // The credit of the next sack message must not reach back behind the click
        lastFindMillis = now;
        handPausedAt = now;
        paused = true;
        dirty = true;
    }

    /** A sack message names what came in up to thirty seconds ago: if its window begins before the click on [Pause], it does not start the clock again */
    static boolean fromBeforePause(long now, long windowMillis, long pausedAt) {
        return pausedAt > 0L && windowMillis > 0L && now - windowMillis < pausedAt;
    }

    /**
     * Area change: the clock stops and only starts again at the next find.
     * The waiting time since the last find is not counted.
     */
    public static void pauseNow() {
        if (!paused) {
            cfg().uptimeMillis = Math.max(0L, cfg().uptimeMillis - unconfirmedMillis);
            cfg().totalUptimeMillis = Math.max(0L, cfg().totalUptimeMillis - unconfirmedMillis);
            paused = true;
            dirty = true;
        }
        unconfirmedMillis = 0L;
        lastActivityMillis = 0L;
    }

    /**
     * Is the clock of this run currently running? In the dungeon or in Kuudra always: neither the pause after inactivity nor a window in the background stops it there. Otherwise until
     * {@code pauseAfter} after the last find, as long as the window is in front; with "Pause after" 0 without end. Never without a clock or without a start.
     */
    static boolean clockActive(boolean clockRuns, long lastActivity, long now, long pauseAfter, boolean neverPause, boolean instance, boolean windowActive) {
        if (!clockRuns || lastActivity <= 0L) return false;
        return neverPause || instance || (now - lastActivity <= pauseAfter && windowActive);
    }

    /** Is the clock of the day running? In the dungeon or in Kuudra always, otherwise until thirty seconds after the last find, as long as the window is in front */
    static boolean dayClockActive(boolean instance, long lastActivity, long now, boolean windowActive) {
        return instance || (lastActivity > 0L && now - lastActivity <= DAY_PAUSE_MILLIS && windowActive);
    }

    /** The run starts at the door of the dungeon or Kuudra, not only with the first find */
    private static void startInstanceRun(long now) {
        if (cfg().startedAt <= 0L) cfg().startedAt = now;
        if (cfg().totalStartedAt <= 0L) cfg().totalStartedAt = now;
        paused = false;
        dayPaused = false;
        dirty = true;
    }

    private static void markActivity(long fensterMillis) {
        long now = System.currentTimeMillis();
        if (cfg().startedAt <= 0L) cfg().startedAt = now;
        if (cfg().totalStartedAt <= 0L) cfg().totalStartedAt = now;
        if (fromBeforePause(now, fensterMillis, handPausedAt)) return;
        handPausedAt = 0L;
        // Start of a streak: the time the sack message reaches back belongs to the clock (see startGutschrift)
        long gutschrift = startGutschrift(paused, clockRuns(), fensterMillis, lastFindMillis > 0L ? now - lastFindMillis : 0L);
        if (gutschrift > 0L) {
            cfg().uptimeMillis += gutschrift;
            cfg().totalUptimeMillis += gutschrift;
        }
        lastFindMillis = now;
        lastActivityMillis = now;
        unconfirmedMillis = 0L;
        paused = false;
        dayPaused = false;
    }

    private static void tick(Minecraft client) {
        long now = System.currentTimeMillis();
        long delta = lastTickMillis == 0L ? 0L : now - lastTickMillis;
        lastTickMillis = now;

        if (!enabled()) {
            paused = true;
            wasInstance = false;
            return;
        }

        // The prices should be there as soon as the box is visible
        if (client.player != null && com.shokiteufel.shokimod.data.GameState.Server.isSkyblock()) {
            ItemValue.BAZAAR.prefetch();
            ItemNames.prefetch();
        }

        rollDay(now);
        ProfitLog.tick(now);
        retryPendingPets(now);

        // Dungeon and Kuudra: the clock runs through from the door to the chest (see InstanceClock). Going by the finds alone it would only count from the first piece of loot, and
        // that comes at the end in the dungeon: profit/h with the chests would be based on a few seconds. What runs here is confirmed - none of it is calculated back on a pause
        boolean instance = InstanceClock.inside();
        if (instance) {
            lastActivityMillis = now;
            if (clockRuns()) {
                if (paused) startInstanceRun(now);
                unconfirmedMillis = 0L;
            }
            if (!wasInstance) ShokiMod.LOGGER.info("[Profit] in a dungeon or Kuudra - the clock runs until you leave");
        } else if (wasInstance) {
            // Out: the clock stops (the area change has usually done it already); nothing unconfirmed is outstanding
            pauseNow();
            ShokiMod.LOGGER.info("[Profit] left the dungeon or Kuudra - the clock stops");
        }
        wasInstance = instance;

        // With 0 the clock runs through: no stopping during silence, and not even when the
        // window is in the background. Whoever sets this wants a continuously running clock
        boolean neverPause = cfg().pauseAfterSeconds <= 0;
        long pauseAfter = Math.max(5, cfg().pauseAfterSeconds) * 1000L;
        boolean active = clockActive(clockRuns(), lastActivityMillis, now, pauseAfter, neverPause, instance, client.isWindowActive());

        // Without stopping there is also nothing to calculate back - otherwise a later
        // switch to "with pause" would subtract the whole run-through time again
        if (neverPause) unconfirmedMillis = 0L;

        if (active) {
            if (delta > 0 && delta < 5_000L) {
                cfg().uptimeMillis += delta;
                cfg().totalUptimeMillis += delta;
                unconfirmedMillis += delta;
            }
            paused = false;
        } else if (!paused) {
            // The waiting time since the last find is not counted
            cfg().uptimeMillis = Math.max(0L, cfg().uptimeMillis - unconfirmedMillis);
            cfg().totalUptimeMillis = Math.max(0L, cfg().totalUptimeMillis - unconfirmedMillis);
            unconfirmedMillis = 0L;
            paused = true;
            dirty = true;
        }

        // The clock of the day always runs, even when no time is shown in the box: otherwise
        // /shoki dayprofit would show "0m" for every day, and the question "how long was
        // I at it" is exactly the one the window is there for.
        //
        // And it runs differently from that of the run: what is added after a find stays.
        // Every find gives the day up to thirty seconds, and if two finds are closer
        // together, the clock runs through. The run calculates the waiting time
        // back so that profit per hour is not diluted - the day, however, wants to know
        // how long one was at it, and a single find was not zero after all.
        boolean dayActive = dayClockActive(instance, lastActivityMillis, now, client.isWindowActive());
        if (dayActive) {
            if (delta > 0 && delta < 5_000L) cfg().dayUptimeMillis += delta;
            dayPaused = false;
        } else if (!dayPaused) {
            dayPaused = true;
            dirty = true;
        }

        if (dirty && now - lastSaveMillis >= SAVE_INTERVAL_MILLIS) {
            dirty = false;
            lastSaveMillis = now;
            ModConfig.INSTANCE.saveNow();
        }
    }

    /** The default of the box */
    public static SellMode mode() {
        return cfg().priceMode == null ? SellMode.INSTANT_SELL : cfg().priceMode;
    }

    /** The sale type of this item - own choice, otherwise the default */
    public static SellMode modeOf(String itemId) {
        SellMode own = cfg().modes.get(itemId);
        return own == null ? mode() : own;
    }

    /** null resets the item to the default */
    public static void setMode(String itemId, SellMode mode) {
        if (mode == null) cfg().modes.remove(itemId);
        else cfg().modes.put(itemId, mode);
        invalidateRows();
        ModConfig.INSTANCE.saveNow();
    }

    /** Does this item have its own choice, or does it follow the box? */
    public static boolean hasOwnMode(String itemId) {
        return cfg().modes.containsKey(itemId);
    }

    /**
     * Is the item in the box?
     *
     * With "Everything" only what is not hidden counts; with "Only picked"
     * it must have been clicked.
     */
    public static boolean shown(String itemId) {
        if (cfg().selection == ModConfig.ProfitSelection.PICKED) return cfg().picked.contains(itemId);
        return !cfg().hidden.contains(itemId);
    }

    /**
     * Correct by hand.
     *
     * The box shows what was counted - not what dropped. Usually that is the
     * same, but when it is not, one should be able to straighten it out without
     * resetting everything. Nothing goes below zero; whoever sets an item to zero removes it
     * from the list.
     */
    /**
     * Is this a bait?
     *
     * All of them end in _BAIT. Only for them does the box go negative: used baits
     * are an expense, and it belongs in the calculation - whoever has fished away 600 and caught 200
     * has paid for 400 baits.
     */
    public static boolean isBait(String itemId) {
        return itemId != null && itemId.endsWith("_BAIT");
    }

    /**
     * May this item be below zero?
     *
     * Baits and corpse keys: both are money that was spent. The box then shows
     * the negative instead of concealing it.
     */
    public static boolean mayBeNegative(String itemId) {
        return isBait(itemId) || "PORTABLE_CAMPFIRE".equals(itemId) || com.shokiteufel.shokimod.scanner.CorpseKeys.isKey(itemId)
                || CHEST_COINS.equals(itemId) || SPAWN_COINS.equals(itemId) || "DUNGEON_CHEST_KEY".equals(itemId) || KuudraKeyCost.isKey(itemId);
    }

    /**
     * The coins a reward chest cost, as an entry in the box.
     *
     * Not an item but money: one piece is one coin, and the quantity is negative.
     */
    public static final String CHEST_COINS = "SHOKI_CHEST_COINS";
    /**
     * The coins the start of a slayer boss cost: one piece is one coin.
     *
     * Appears in the box as its own row "Spawn cost", not under "Negative", and is missing as long as
     * nothing was paid in the period shown.
     */
    public static final String SPAWN_COINS = "SHOKI_SPAWN_COINS";

    /**
     * An opened reward chest: loot added, cost and key gone.
     *
     * @param loot  ID -> quantity, as it lay in the chest
     * @param coins what the chest costs in coins, 0 if nothing
     * @param keyId the key it needs, or null
     */
    public static void chestOpened(Map<String, Integer> loot, long coins, String keyId) {
        if (!enabled()) return;
        if (cfg().countChestLoot) {
            for (Map.Entry<String, Integer> entry : loot.entrySet()) {
                // Armor that gets salvaged is not a find of its own: only its Essence is added
                if (cfg().kuudraArmorSalvage && isKuudraArmor(entry.getKey()) && entry.getValue() > 0) {
                    int essence = salvageEssence(cfg().kuudraArmorStars.getOrDefault(entry.getKey(), 0)) * entry.getValue();
                    adjust("ESSENCE_CRIMSON", essence);
                    cfg().kuudraSalvagePending += essence;
                    ShokiMod.LOGGER.info("[Profit] {} booked as {} Crimson Essence (salvage)", entry.getKey(), essence);
                } else {
                    adjust(entry.getKey(), entry.getValue());
                }
            }
            // The same loot reaches the inventory, the sacks and the Essence counter a moment later: it is counted here, not there again
            ItemChanges.chestBooked(loot);
        }
        if (cfg().countChestCost && coins > 0) {
            adjust(CHEST_COINS, (int) Math.min(Integer.MAX_VALUE, coins) * -1);
        }
        // Only a key with a price: without a price list it would stand there as an entry without value
        if (cfg().countChestKey && keyId != null && (KuudraKeyCost.isKey(keyId) ? KuudraKeyCost.price(keyId) : ItemValue.trackedUnitPrice(keyId, SellMode.INSTANT_SELL)) > 0) {
            adjust(keyId, -1);
        }
    }

    /**
     * A used corpse key: into the box as an expense.
     *
     * What is counted is what disappears from the inventory when a corpse is opened. The
     * key then stands there with a negative quantity and costs its price - as in
     * SkyHanni, where every looted corpse deducts the key of its kind.
     */
    /** Does the tracker count the keys as a cost? */
    public static boolean keysCounted() {
        return cfg().countCorpseKeys;
    }

    /** A Portable Campfire placed in the shaft: once into the box as an expense */
    public static void campfirePlaced() {
        if (!enabled()) return;
        adjust("PORTABLE_CAMPFIRE", -1);
        ShokiMod.LOGGER.info("[Profit] portable campfire placed -1");
    }

    /** "Resourceful" saved the key: strike the expense again */
    public static void keyRefunded(String keyId, int amount) {
        if (!enabled() || !cfg().countCorpseKeys || amount <= 0) return;
        adjust(keyId, amount);
        ShokiMod.LOGGER.info("[Profit] corpse key saved by Resourceful: {} +{}", keyId, amount);
    }

    public static void keySpent(String keyId, int amount) {
        if (!enabled() || !cfg().countCorpseKeys || amount <= 0) return;
        adjust(keyId, -amount);
        ShokiMod.LOGGER.info("[Profit] corpse key used: {} -{}", keyId, amount);
    }

    /**
     * The value of the day follows a change made by hand.
     *
     * What decreases shrinks proportionally: whoever subtracts 30 of 100 because of a miscount takes 30 percent of its
     * value from the day - at the price of back then, not the current one. What is added is added at the current price, like a find.
     */
    private static void bookDayCoins(String itemId, int before, int after) {
        if (after == 0) {
            cfg().dayCoins.remove(itemId);
            return;
        }
        boolean shrinks = before != 0 && Integer.signum(before) == Integer.signum(after) && Math.abs(after) < Math.abs(before);
        if (shrinks) {
            Double old = cfg().dayCoins.get(itemId);
            if (old != null) cfg().dayCoins.put(itemId, old * after / before);
            return;
        }
        double unit = unitPrice(itemId, after - before);
        if (unit > 0) cfg().dayCoins.merge(itemId, unit * (after - before), Double::sum);
    }

    /**
     * What the day is worth at the prices of its finds, in whole coins per item.
     *
     * An item for which no price was known at the time of the find gets the current one - if that is also unknown, it stays without an entry
     * and is later valued as before with the price of the day on which one looks.
     */
    public static Map<String, Long> frozenCoins(Map<String, Integer> counts, Map<String, Double> dayCoins) {
        Map<String, Long> out = new java.util.HashMap<>();
        for (Map.Entry<String, Integer> entry : counts.entrySet()) {
            int count = entry.getValue() == null ? 0 : entry.getValue();
            if (count == 0) continue;
            Double known = dayCoins.get(entry.getKey());
            if (known != null) {
                out.put(entry.getKey(), Math.round(known));
                continue;
            }
            double unit = unitPrice(entry.getKey(), count);
            if (unit > 0) out.put(entry.getKey(), Math.round(unit * count));
        }
        return out;
    }

    /** The same for old days without own prices: everything at the current price */
    public static Map<String, Long> frozenFromNow(Map<String, Integer> counts) {
        return frozenCoins(counts, Map.of());
    }

    /** A price outside the price lists changed: the rows are rebuilt */
    static void pricesChanged() {
        invalidateRows();
    }

    public static void adjust(String itemId, int delta) {
        if (itemId == null || delta == 0) return;

        int updated = adjustQuiet(itemId, delta);
        invalidateRows();
        ModConfig.INSTANCE.saveNow();
        ShokiMod.LOGGER.info("[Profit] {} {} by hand -> {}", delta > 0 ? "+" + delta : delta,
                itemId, Math.max(0, updated));
    }

    /**
     * Change the counters of all three periods by {@code delta} - without saving, logging or discarding the rows.
     *
     * In all three periods: what was counted wrongly here was also wrong in the day and in the total. Correcting only the displayed one
     * would mean leaving the error in the other two.
     *
     * @return the new count of the currently displayed period (can be below zero where the item must not be negative)
     */
    private static int adjustQuiet(String itemId, int delta) {
        int updated = 0;
        for (Map<String, Integer> zaehler : List.of(cfg().counts, cfg().dayCounts, cfg().totalCounts)) {
            Integer vorher = zaehler.get(itemId);
            int neu = (vorher == null ? 0 : vorher) + delta;
            if (zaehler == activeCounts()) updated = neu;
            // A bait may go below zero: it is money that was spent, and the
            // box then shows the negative instead of concealing it. Nothing else exists
            // in a negative quantity - that would be a counting error
            boolean bleibt = neu > 0 || (neu < 0 && mayBeNegative(itemId));
            if (bleibt) zaehler.put(itemId, neu);
            else zaehler.remove(itemId);
            if (zaehler == cfg().dayCounts) bookDayCoins(itemId, vorher == null ? 0 : vorher, bleibt ? neu : 0);
        }
        return updated;
    }

    /**
     * Subtract raw material that the compactor in the sacks has compressed into Enchanted (see {@code Verdichtung}): the Enchanted piece
     * stands in the box as a find, the raw material it was made from stops standing there. Without this deduction the same coal would be there twice
     * (user 19.11.: Coal x835k next to Enchanted Coal x4,441) - and without the Enchanted piece the box would show goods that are no longer in the sack
     * at all (user 19.11. evening: "now not even Enchanted Coal is in the tracker anymore, even though the normal one is always converted into Enchanted").
     *
     * Like every correction ({@link #adjust}) in all three periods, but without writing the config on every sack message: the counting
     * saves on its own cycle. No item goes below zero - the raw material may date from before the last reset.
     *
     * @param abzug ID and quantity to be removed (positive numbers)
     */
    public static void deduct(Map<String, Integer> abzug) {
        if (abzug == null || abzug.isEmpty() || !enabled()) return;
        for (Map.Entry<String, Integer> e : abzug.entrySet()) {
            if (e.getKey() == null || e.getValue() == null || e.getValue() <= 0) continue;
            adjustQuiet(e.getKey(), -e.getValue());
        }
        invalidateRows();
        dirty = true;
        ShokiMod.LOGGER.info("[Profit] raw items the Compactor used up, taken off: {}", abzug);
    }

    /**
     * A stack from the inventory, taken into the tracker by hand ("Add" in the box, see InventoryPick).
     *
     * Booked like every correction ({@link #adjust}: in all three periods) - and made visible: with "Only picked" the
     * item must be clicked, with "Everything but hidden" it must not be hidden. Whoever explicitly adds it wants to see it
     * in the box.
     */
    public static void takeIn(String itemId, int amount) {
        if (itemId == null || amount <= 0) return;
        adjust(itemId, amount);
        if (cfg().selection == ModConfig.ProfitSelection.PICKED) {
            if (!cfg().picked.contains(itemId)) cfg().picked.add(itemId);
        } else {
            cfg().hidden.remove(itemId);
        }
        invalidateRows();
        ModConfig.INSTANCE.saveNow();
    }

    /** The click in the list: off becomes on, on becomes off - in both modes */
    public static void toggle(String itemId) {
        if (itemId == null) return;
        if (cfg().selection == ModConfig.ProfitSelection.PICKED) {
            if (!cfg().picked.remove(itemId)) cfg().picked.add(itemId);
        } else {
            if (!cfg().hidden.remove(itemId)) cfg().hidden.add(itemId);
        }
        invalidateRows();
        ModConfig.INSTANCE.saveNow();
    }

    /** All IDs that have been added since the reset - including the hidden ones */
    public static List<String> seen() {
        return new ArrayList<>(activeCounts().keySet());
    }

    public static int countOf(String itemId) {
        Integer count = activeCounts().get(itemId);
        return count == null ? 0 : count;
    }

    /** The name as the game writes it - otherwise formed from the ID */
    public static String nameOf(String itemId) {
        if (ItemChanges.UNGEKLAERT.equals(itemId)) return "Unresolved sack items";
        if (CHEST_COINS.equals(itemId)) return "Chest cost (coins)";
        if (SPAWN_COINS.equals(itemId)) return "Spawn cost (coins)";
        Matcher maxed = MAXED_PET.matcher(itemId == null ? "" : itemId);
        if (maxed.matches()) {
            // Without the rarity in the name: that is in the colour of the row, just as in the
            // game - "[Lvl 100] Ender Dragon" in gold says both at once
            String pet = ItemNames.shortName(maxed.group("pet"));
            int klammer = pet.lastIndexOf(" (");
            if (klammer > 0 && pet.endsWith(")")) pet = pet.substring(0, klammer);
            return "[Lvl " + maxed.group("level") + "] " + pet;
        }
        return ItemNames.shortName(itemId);
    }

    /**
     * A pet at maximum level: "ENDER_DRAGON;4+100".
     *
     * The plus is not an invention for this box - Feesh writes it that way too, and
     * two mods that name the same item alike save the next reader a
     * translation. Before the plus stands the ordinary pet ID, after it the level.
     */
    private static final Pattern MAXED_PET = Pattern.compile(
            "^(?<pet>[A-Z_]+;(?<tier>[0-5]))\\+(?<level>100|200)$");

    /**
     * "Your Ender Dragon leveled up to level 100!"
     *
     * A pet that reaches the maximum level is the yield of many hours - and so far
     * nothing of it appeared in the box, because nothing ever dropped into the inventory. It is counted
     * with the price a finished specimen currently costs; the levels below
     * do not count, otherwise the same pet would be there a hundred times.
     *
     * The rarity is in the colour of the name - there is no other way to get it from
     * the line, and without it a legendary dragon would be worth as much as an epic one.
     */
    private static final Pattern LEVEL_UP = Pattern.compile(
            "^Your (?<pet>.+?) leveled up to level (?<level>\\d+)!$");

    /** The end of a slayer quest, with and without Auto Slayer. A player's chat line starts with a rank or a channel, never with this */
    private static final String SLAYER_DONE = "SLAYER QUEST COMPLETE!";

    /** A slayer boss is done: one more in all three periods */
    static void bossFinished() {
        cfg().slayerBosses++;
        cfg().daySlayerBosses++;
        cfg().totalSlayerBosses++;
        dirty = true;
    }

    /** The finished slayer bosses of the shown period */
    public static int bosses() {
        return switch (view()) {
            case DAY -> cfg().daySlayerBosses;
            case TOTAL -> cfg().totalSlayerBosses;
            case SESSION -> cfg().slayerBosses;
        };
    }

    /** Pure: "23" without a clock, "23 (11.5/h)" with one; below ten an hour with one decimal place */
    public static String bossesText(int bosses, long uptimeMillis, boolean perHour) {
        String count = String.format(java.util.Locale.ROOT, "%,d", bosses);
        if (!perHour || uptimeMillis < 1_000L) return count;
        double rate = bosses / (uptimeMillis / 3_600_000d);
        return count + " (" + String.format(java.util.Locale.ROOT, rate < 100 ? "%.1f" : "%,.0f", rate) + "/h)";
    }

    public static void onChatMessage(String formatted, String plain) {
        // No look at the switch of the box: the pop-up for a finished
        // pet does not depend on the tracker - whoever has it off still wants to see it
        if (plain == null) return;
        if (enabled() && plain.trim().startsWith(SLAYER_DONE)) bossFinished();

        Matcher matcher = LEVEL_UP.matcher(plain.trim());
        if (!matcher.matches()) return;

        int level;
        try {
            level = Integer.parseInt(matcher.group("level"));
        } catch (NumberFormatException e) {
            return;
        }
        // Below one hundred no pet is finished, and above that there are only the three dragons
        if (level != 100 && level != 200) return;

        String name = matcher.group("pet").trim();
        String petId = name.toUpperCase(Locale.ROOT).replace(' ', '_').replaceAll("[^A-Z_]", "");
        notePetLevel(petId, rarityOf(String.valueOf(tierFromColour(formatted, name))), level);
    }

    /**
     * A pet has reached a level - does it count?
     *
     * Only at its own maximum level. That is one hundred, except for Golden,
     * Jade and Rose Dragon: they go up to two hundred, and a Golden Dragon at one hundred
     * is not finished but half finished. Which level is the last one is in the
     * same numbers the pet profit is calculated from - a list of the three
     * dragons in the code would be wrong with the fourth.
     *
     * If the numbers are not there yet, the message is noted and checked again on the next
     * tick: a pet reaches its maximum level once, that must not get stuck on
     * a file that is just being fetched.
     */
    private static void notePetLevel(String petId, String rarity, int level) {
        PetLevels.Table table = PetLevels.tableFor(petId, rarity);
        if (table == null) {
            pendingPets.add(new PendingPet(petId, rarity, level, System.currentTimeMillis()));
            ShokiMod.LOGGER.info("[Profit] {} reached {} - waiting for the pet levels", petId, level);
            return;
        }
        if (level != table.maxLevel()) return;
        petMaxed(petId, rarity, level);
    }

    /**
     * A pet has arrived at its maximum level.
     *
     * Two things that do not belong together: the pop-up always applies, the entry
     * in the box only if the box is running.
     */
    private static void petMaxed(String petId, String rarity, int level) {
        PetMaxAlert.show(petId, rarity, level);
        if (!enabled()) return;

        String itemId = petId + ";" + tierOf(rarity) + "+" + level;
        adjust(itemId, 1);
        say(Component.literal(nameOf(itemId)).withStyle(ChatFormatting.WHITE)
                .append(Component.literal(" counts in the tracker.").withStyle(ChatFormatting.YELLOW)));
    }

    /** A message that is waiting for the level numbers */
    private record PendingPet(String petId, String rarity, int level, long at) {
    }

    private static final List<PendingPet> pendingPets = new ArrayList<>();
    /** This long the numbers are waited for, after that the message has expired */
    private static final long PENDING_MILLIS = 60_000L;

    /** Check noted messages again as soon as the numbers are there */
    private static void retryPendingPets(long now) {
        if (pendingPets.isEmpty()) return;

        for (PendingPet warte : new ArrayList<>(pendingPets)) {
            PetLevels.Table table = PetLevels.tableFor(warte.petId(), warte.rarity());
            if (table == null) {
                if (now - warte.at() > PENDING_MILLIS) {
                    pendingPets.remove(warte);
                    ShokiMod.LOGGER.info("[Profit] gave up on {} - no pet levels", warte.petId());
                }
                continue;
            }
            pendingPets.remove(warte);
            if (warte.level() != table.maxLevel()) continue;
            petMaxed(warte.petId(), warte.rarity(), warte.level());
        }
    }

    /** The digit of a rarity as it appears in the pet ID */
    private static int tierOf(String rarity) {
        return switch (rarity == null ? "" : rarity.toUpperCase(Locale.ROOT)) {
            case "UNCOMMON" -> 1;
            case "RARE" -> 2;
            case "EPIC" -> 3;
            case "LEGENDARY" -> 4;
            case "MYTHIC" -> 5;
            default -> 0;
        };
    }

    /** The rarity behind the digit of a pet ID */
    private static String rarityOf(String tier) {
        return switch (tier) {
            case "1" -> "UNCOMMON";
            case "2" -> "RARE";
            case "3" -> "EPIC";
            case "4" -> "LEGENDARY";
            case "5" -> "MYTHIC";
            default -> "COMMON";
        };
    }

    /**
     * The rarity from the colour before the pet name.
     *
     * Hypixel colours the name by rarity - green, blue, purple, gold, light purple.
     * If there is nothing there (because the line already arrived without colours), legendary applies: that is
     * the most frequent tier of a pet that someone plays up to one hundred.
     */
    private static int tierFromColour(String formatted, String name) {
        if (formatted != null) {
            int at = formatted.indexOf(name);
            if (at > 1) {
                char code = formatted.charAt(at - 1);
                int tier = switch (code) {
                    case 'f' -> 0;
                    case 'a' -> 1;
                    case '9' -> 2;
                    case '5' -> 3;
                    case '6' -> 4;
                    case 'd' -> 5;
                    default -> -1;
                };
                if (tier >= 0) return tier;
            }
        }
        return 4;
    }

    /**
     * The colour in which the name appears - the rarity of the item.
     *
     * What Hypixel's item list knows gets the colour of its rarity - and without a rarity in the list it is common, so white.
     * Only what the list does not know at all (shards, books, runes ...) takes the colour that was seen on the item itself at the find, or that
     * of this session; whatever is in none of them stays white.
     *
     * Up to 2.4.1 the remembered colour came first: the tracker remembered the first colour it saw on an item, and that could be a menu that
     * colours names to its own taste - Gold Ingot was in cyan (Divine), Enchanted Gold Ingot in red, Enchanted Coal and Enchanted Iron likewise
     * (user 20.11.), although the list has them as common and uncommon.
     */
    public static int colourOf(String itemId) {
        // A finished pet carries its rarity in the ID - the item list does not know
        // the ID, the colour of the row should show it anyway
        Matcher maxed = MAXED_PET.matcher(itemId == null ? "" : itemId);
        if (maxed.matches()) {
            int farbe = SkyBlockItems.rarityColour(rarityOf(maxed.group("tier")));
            if (farbe != 0) return farbe;
        }

        // Dyes are Divine, and that is in no list: Hypixel's item list knows
        // not a single Divine entry, and in the inventory the mod never sees a dye -
        // it comes via the chat line. Without this line a 200 million find would stand
        // in white among the bones
        if (itemId != null && itemId.startsWith("DYE_")) return SkyBlockItems.rarityColour("DIVINE");

        return farbeAus(ItemNames.displayName(itemId) != null, ItemNames.tier(itemId), cfg().colours.get(itemId), ItemChanges.colourOf(itemId));
    }

    /**
     * The decision, based on the four pieces of information - verifiable without the game.
     *
     * @param inListe     does Hypixel's item list know this ID?
     * @param tier        its rarity from the list, or null
     * @param gespeichert the colour remembered at the find, or null
     * @param beobachtet  the colour seen on the item in this session, or 0
     */
    static int farbeAus(boolean inListe, String tier, Integer gespeichert, int beobachtet) {
        // The list first: Hypixel's own rarity. One that is not a colour word (UNOBTAINABLE) tells the row nothing
        int ausListe = SkyBlockItems.rarityColour(tier);
        if (ausListe != 0) return ausListe;
        // In the list without a rarity: common stuff, white - no matter in which colour a menu currently writes the name
        if (inListe && tier == null) return 0xFFFFFFFF;
        // What the list does not know: the remembered colour, then the seen one
        if (gespeichert != null && gespeichert != 0) return gespeichert;
        if (beobachtet != 0) return beobachtet;
        return 0xFFFFFFFF;
    }

    /** The sound for an item, or "" */
    public static String soundOf(String itemId) {
        String name = cfg().sounds.get(itemId);
        return name == null ? "" : name;
    }

    /** Set a sound. Empty removes it again */
    public static void setSound(String itemId, String fileName) {
        if (itemId == null) return;
        if (fileName == null || fileName.isBlank()) cfg().sounds.remove(itemId);
        else cfg().sounds.put(itemId, fileName);
        ModConfig.INSTANCE.saveNow();
    }

    /**
     * Play the sound of an item, at most once per second.
     *
     * Whoever gets three hundred pieces in one sack burst would otherwise hear the same
     * sound three hundred times on top of itself. The lock applies per item: two different finds at the
     * same moment may both sound.
     */
    private static void playSound(String itemId) {
        String datei = soundOf(itemId);
        if (datei.isEmpty()) return;

        long now = System.currentTimeMillis();
        Long zuletzt = lastSound.get(itemId);
        if (zuletzt != null && now - zuletzt < SOUND_GAP_MILLIS) return;

        lastSound.put(itemId, now);
        com.shokiteufel.shokimod.util.CustomSoundPlayer.play(datei,
                com.shokiteufel.shokimod.util.AlertVolume.factor(), itemId);
    }

    /** When an item last sounded */
    private static final Map<String, Long> lastSound = new java.util.HashMap<>();
    private static final long SOUND_GAP_MILLIS = 1_000L;

    /** The self-entered price per piece, or 0 */
    public static double customPrice(String itemId) {
        Double own = cfg().customPrices.get(itemId);
        return own == null || own <= 0 ? 0 : own;
    }

    /**
     * 0 or less deletes the entry again.
     *
     * Nothing is written here: the field reports every keystroke, and putting the config
     * on disk on every letter would be a dozen write operations
     * per number. The value applies immediately, it is saved when the window is closed.
     */
    public static void setCustomPrice(String itemId, double coins) {
        if (itemId == null) return;
        if (coins > 0) cfg().customPrices.put(itemId, coins);
        else cfg().customPrices.remove(itemId);
        invalidateRows();
    }

    private static final Pattern KUUDRA_ARMOR = Pattern.compile("^(?:AURORA|CRIMSON|TERROR|FERVOR|HOLLOW)_(?:HELMET|CHESTPLATE|LEGGINGS|BOOTS)$");

    /** A piece of the armor a Kuudra chest gives, in its basic tier; the upgraded tiers (Hot to Infernal) are sold, not salvaged */
    static boolean isKuudraArmor(String itemId) {
        return itemId != null && KUUDRA_ARMOR.matcher(itemId).matches();
    }

    /**
     * The Crimson Essence a piece of Kuudra armor with this many stars salvages into: 108 for the piece and 63% of what its stars cost (25, 30, 35 ... per
     * star), rounded down. The numbers are the ones the IQ mod reckons with; Hypixel's item list does not name them.
     */
    static int salvageEssence(int stars) {
        int spent = 0;
        for (int star = 1; star <= Math.max(0, stars); star++) spent += 20 + star * 5;
        return 108 + (int) Math.floor(spent * 0.63);
    }

    /** A piece of Kuudra armor lay in a reward chest with this many stars */
    public static void armorSeen(String itemId, int stars) {
        if (!isKuudraArmor(itemId)) return;
        Integer before = cfg().kuudraArmorStars.put(itemId, stars);
        if (before == null || before != stars) invalidateRows();
    }

    /**
     * What one piece earns, or -1 if there is no number for it.
     *
     * The own price takes precedence - but only if one is entered. Whoever chooses Custom
     * and leaves the field empty still sees the market price instead of a zero.
     */
    public static double unitPrice(String itemId) {
        return unitPrice(itemId, 1);
    }

    /**
     * Like {@link #unitPrice(String)}, per piece on average for {@code amount} pieces: with instant sell the highest order only covers its own quantity, the rest goes to cheaper ones.
     * A quantity below zero (consumption) counts with its absolute value.
     */
    public static double unitPrice(String itemId, long amount) {
        if (CHEST_COINS.equals(itemId) || SPAWN_COINS.equals(itemId)) return 1.0;
        // The cut-off amount of a sack message that no line accounts for: unknown item, no price (stands in the box without a value)
        if (ItemChanges.UNGEKLAERT.equals(itemId)) return -1;
        if (modeOf(itemId) == SellMode.CUSTOM) {
            double own = customPrice(itemId);
            if (own > 0) return own;
        }
        // A Kuudra key is soulbound and in no price list: it costs what the emissary's shop showed
        if (KuudraKeyCost.isKey(itemId)) return KuudraKeyCost.price(itemId);

        // Kuudra armor from a reward chest is salvaged, not sold: then it is worth its Crimson Essence. Without an Essence price the usual way applies
        if (cfg().kuudraArmorSalvage && isKuudraArmor(itemId)) {
            int perPiece = salvageEssence(cfg().kuudraArmorStars.getOrDefault(itemId, 0));
            double perEssence = unitPrice("ESSENCE_CRIMSON", (long) perPiece * Math.max(1, Math.abs(amount)));
            if (perEssence > 0) return perEssence * perPiece;
        }

        // A used bait costs what a new one costs with instant buy (user 10.12.: "count baits at the insta-buy price"): instant sell is almost nothing for them
        // (Rare Bait 0.9 coins versus about 3,000 with instant buy), and what is used up has to be replaced. Without a price in the Bazaar the usual way applies
        if (valueAtBuyPrice(itemId, amount, hasOwnMode(itemId))) {
            double buy = ItemValue.instantBuyPrice(itemId);
            if (buy > 0) return buy;
        }

        // A finished pet is in no price list under this ID - its price
        // comes from the same evaluation that also fills /shoki petprofit
        Matcher maxed = MAXED_PET.matcher(itemId == null ? "" : itemId);
        if (maxed.matches()) {
            String rarity = rarityOf(maxed.group("tier"));
            String pet = maxed.group("pet");
            String art = pet.substring(0, pet.indexOf(';'));
            long preis = com.shokiteufel.shokimod.util.PetProfitData.maxedPrice(
                    art, rarity, Integer.parseInt(maxed.group("level")));
            // The list only knows a selection of finished pets. If it is missing here, it is still
            // in the auction prices: LVL_100_MYTHIC_ENDERMITE
            if (preis <= 0) {
                preis = Math.round(auctionPet(art, rarity, maxed.group("level")));
                if (preis <= 0) return -1;
            }

            // What a freshly hatched animal of the same kind costs is subtracted.
            //
            // The level one was already there before it was levelled up - often it is even
            // in the box itself because it came in as a find. If the full price of the finished
            // animal stood here, the same value would be counted twice. Only the difference
            // has grown, and that is the number that matters.
            //
            // If the list knows no entry price, the full one stays - better a number that is
            // too high than none at all
            long einser = com.shokiteufel.shokimod.util.PetProfitData.freshPrice(art, rarity);
            if (einser <= 0) einser = Math.round(auctionPet(art, rarity, "1"));
            return einser > 0 && einser < preis ? preis - einser : preis;
        }
        return ItemValue.trackedUnitPrice(itemId, modeOf(itemId), Math.abs(amount));
    }

    /**
     * Pure: does this quantity count at the instant buy price? Yes for consumption (quantity below zero) of a bait ({@link #isBait}) - only if the user has not given the item an own
     * sale type: Sell Order, NPC Sell and Custom from the items list stay as set. A found bait (quantity above zero) counts at the sell price.
     */
    static boolean valueAtBuyPrice(String itemId, long amount, boolean ownMode) {
        return amount < 0 && isBait(itemId) && !ownMode;
    }

    /** The lowest auction price of a pet: LVL_<level>_<RARITY>_<KIND>, or -1 */
    private static double auctionPet(String art, String rarity, String level) {
        if (art == null || rarity == null) return -1;
        String key = "LVL_" + level + "_" + rarity.toUpperCase(Locale.ROOT) + "_" + art.toUpperCase(Locale.ROOT);
        return ItemValue.unitPrice(List.of(key), SellMode.INSTANT_SELL);
    }

    /**
     * The count of the period that is currently in the box.
     *
     * Counting always happens in all three; the view only picks which of them
     * is displayed, corrected and reset.
     */
    public static Map<String, Integer> activeCounts() {
        return switch (view()) {
            case DAY -> cfg().dayCounts;
            case TOTAL -> cfg().totalCounts;
            case SESSION -> cfg().counts;
        };
    }

    public static ModConfig.ProfitView view() {
        return cfg().view == null ? ModConfig.ProfitView.SESSION : cfg().view;
    }

    /**
     * The completed days, newest first.
     *
     * The running day is not in it - that is in the box. Whoever wants to see it here too
     * gets it put in front by the window.
     */
    public static List<ModConfig.DayRecord> history() {
        return ProfitLog.days();
    }

    /**
     * What a completed day was worth: at the prices of back then, where the log has them.
     *
     * An item without a recorded price (no price known when the day ended) counts with today's, just as all days did
     * before the log.
     */
    public static double worthOf(ModConfig.DayRecord tag) {
        if (tag == null) return 0;

        double sum = 0;
        for (Map.Entry<String, Integer> entry : tag.counts.entrySet()) {
            sum += worthOf(tag, entry.getKey(), entry.getValue() == null ? 0 : entry.getValue());
        }
        return sum;
    }

    /** The value of an item on this day: the recorded one, otherwise today's (0 if that is missing too) */
    public static double worthOf(ModConfig.DayRecord tag, String itemId, int count) {
        if (tag == null || count == 0) return 0;
        Long frozen = tag.coins.get(itemId);
        if (frozen != null) return frozen;
        double unit = unitPrice(itemId, count);
        return unit > 0 ? unit * count : 0;
    }

    /** The click on the heading: run, day, all, run again */
    public static void cycleView() {
        ModConfig.ProfitView[] alle = ModConfig.ProfitView.values();
        cfg().view = alle[(view().ordinal() + 1) % alle.length];
        invalidateRows();
        ModConfig.INSTANCE.saveNow();
    }

    /**
     * The last computed rows, briefly remembered.
     *
     * The box is rebuilt four times per second and asks for the rows several times while doing so - and every request
     * went through all counted goods, with price, name and sorting per item. In the total that is not
     * twenty but often thousands: everything that ever came into the inventory. That cost milliseconds on
     * the render thread at every build and showed up as stuttering as soon as the box was set to "Total".
     *
     * One second is enough: new finds and prices do not arrive faster by themselves anyway, and every change made by
     * hand (selection, sale type, own price, conversion, correction, reset) clears the cache immediately.
     */
    private static volatile List<Row> rowsMemo = null;
    private static volatile long rowsMemoAt = 0L;
    private static volatile ModConfig.ProfitView rowsMemoView = null;
    private static final long ROWS_MEMO_MILLIS = 1_000L;

    /** After a change made by hand the remembered rows are no longer correct */
    public static void invalidateRows() {
        rowsMemo = null;
    }

    /** All visible rows, most valuable first. A copy: whoever shortens or sorts it does not change the cache */
    public static List<Row> rows() {
        long now = System.currentTimeMillis();
        ModConfig.ProfitView view = view();
        List<Row> memo = rowsMemo;
        if (memo != null && rowsMemoView == view && now - rowsMemoAt < ROWS_MEMO_MILLIS) {
            return new ArrayList<>(memo);
        }
        List<Row> fresh = computeRows();
        rowsMemoView = view;
        rowsMemoAt = now;
        rowsMemo = fresh;
        return new ArrayList<>(fresh);
    }

    private static List<Row> computeRows() {
        // The selection once as a set: shown() searches in a list, and does so for every item - with thousands
        // of items and hundreds hidden that would be hundreds of thousands of comparisons per computation
        boolean pickedOnly = cfg().selection == ModConfig.ProfitSelection.PICKED;
        java.util.Set<String> listed = new java.util.HashSet<>(pickedOnly ? cfg().picked : cfg().hidden);
        Map<String, Long> mengen = new LinkedHashMap<>();
        for (Map.Entry<String, Integer> entry : activeCounts().entrySet()) {
            String itemId = entry.getKey();
            int count = entry.getValue() == null ? 0 : entry.getValue();
            if (itemId != null && (count > 0 || (count < 0 && mayBeNegative(itemId)))) {
                mengen.merge(itemId, (long) count, Long::sum);
            }
        }
        craftUp(mengen);

        List<Row> out = new ArrayList<>();
        for (Map.Entry<String, Long> entry : mengen.entrySet()) {
            String itemId = entry.getKey();
            long count = entry.getValue();
            if (count == 0 || (count < 0 && !mayBeNegative(itemId))) continue;
            if (pickedOnly != listed.contains(itemId)) continue;

            double unit = unitPrice(itemId, count);
            out.add(new Row(itemId, nameOf(itemId), count, unit > 0 ? unit * count : 0,
                    unit > 0, modeOf(itemId)));
        }
        out.sort(Comparator.comparingDouble(Row::value).reversed().thenComparing(Row::name));
        return out;
    }

    /**
     * Merge what is to be converted - in whole pieces.
     *
     * Crafting does not happen in fractions: 400 Bones become two Enchanted Bones,
     * and the eighty left over still stand there as Bones. Only once
     * 160 have come together again do they move one tier up.
     *
     * Several passes, because tiers can follow one another: Magmafish become
     * silver ones, and the silver ones - own and just created - become gold ones. Five
     * passes are more than any chain in the game is long, and it still ends.
     */
    private static void craftUp(Map<String, Long> mengen) {
        for (int runde = 0; runde < 5; runde++) {
            boolean etwasGetan = false;
            for (String itemId : new ArrayList<>(mengen.keySet())) {
                String ziel = effectiveTarget(itemId);
                if (ziel == null) continue;

                // Tier by tier up to the set target, not in one jump:
                // whoever converts up to the block also sees the remaining Enchanted Bones as
                // Enchanted Bones - and not again as 320 loose Bones
                String unten = itemId;
                for (CollectionData.Step stufe : CollectionData.chain(itemId, ziel)) {
                    long vorrat = mengen.getOrDefault(unten, 0L);
                    long ganze = vorrat / Math.max(1, stufe.perStep());
                    if (ganze > 0) {
                        mengen.put(unten, vorrat - ganze * stufe.perStep());
                        mengen.merge(stufe.itemId(), ganze, Long::sum);
                        etwasGetan = true;
                    }
                    unten = stufe.itemId();
                }
            }
            if (!etwasGetan) return;
        }
    }

    private record Inherited(String target, long at) {
    }

    private static final Map<String, Inherited> inheritedMemo = new java.util.concurrent.ConcurrentHashMap<>();
    private static final long INHERIT_MEMO_MILLIS = 3_000L;

    /**
     * The target an item inherits from a tier above it.
     *
     * Whoever sets Enchanted Sunflower to Compacted means the whole family: the
     * Sunflower below should also merge into Compacted - otherwise 159 of 160 loose
     * Sunflowers would remain in the box that would never get there without the intermediate step. The
     * own setting of an item always takes precedence; inheritance only happens where there is none.
     *
     * Briefly remembered, because the screen asks this several times per second and the tier list
     * is not cheap.
     */
    public static String inheritedTarget(String itemId) {
        if (itemId == null || cfg().countAs.isEmpty() || countAsOf(itemId) != null) return null;
        long now = System.currentTimeMillis();
        Inherited memo = inheritedMemo.get(itemId);
        if (memo != null && now - memo.at() < INHERIT_MEMO_MILLIS) return memo.target();

        String found = null;
        for (String stufe : upgradeTiers(itemId)) {
            String ziel = countAsOf(stufe);
            if (ziel != null) {
                found = ziel;
                break;
            }
        }
        inheritedMemo.put(itemId, new Inherited(found, now));
        return found;
    }

    /** The own target of an item, otherwise the inherited one */
    public static String effectiveTarget(String itemId) {
        String own = countAsOf(itemId);
        return own != null ? own : inheritedTarget(itemId);
    }

    /**
     * As which item a found one is counted, or null.
     *
     * As long as the conversion is not there yet - the recipe is fetched in the background -
     * the item stays what it is. Better one row too many than a wrong number.
     */
    public static String countAsOf(String itemId) {
        String ziel = cfg().countAs.get(itemId);
        return ziel == null || ziel.isBlank() || ziel.equals(itemId) ? null : ziel;
    }

    /**
     * Set as what an item counts. Null or the same item undoes it again.
     *
     * @return the conversion, or -1 if the two have nothing to do with each other
     */
    public static long setCountAs(String itemId, String targetId) {
        if (itemId == null) return -1;
        if (targetId == null || targetId.isBlank() || targetId.equals(itemId)) {
            cfg().countAs.remove(itemId);
            inheritedMemo.clear();
            invalidateRows();
            ModConfig.INSTANCE.saveNow();
            return 1;
        }

        long teiler = CollectionData.ratio(itemId, targetId);
        if (teiler <= 0) return -1;

        cfg().countAs.put(itemId, targetId);
        inheritedMemo.clear();
        invalidateRows();
        ModConfig.INSTANCE.saveNow();
        ShokiMod.LOGGER.info("[Profit] {} counts as {} ({} to one)", itemId, targetId, teiler);
        return teiler;
    }

    /** What everything visible is worth together */
    public static double total() {
        double sum = 0;
        for (Row row : rows()) sum += row.value();
        return sum;
    }

    /**
     * The total of the Session, whatever the panel is showing (Day, Total) - for the party command "!sprofit". Computed freshly and past the memo of {@link #rows()}; only on the
     * client thread, because the view is switched for the moment of the computation.
     */
    public static double sessionTotal() {
        double sum = 0;
        for (Row row : sessionRows()) sum += row.value();
        return sum;
    }

    /** The rows of the Session, highest value first, whatever the panel is showing - see {@link #sessionTotal()} */
    public static List<Row> sessionRows() {
        return rowsOf(ModConfig.ProfitView.SESSION);
    }

    /** The rows of Session, Day or Total, highest value first, whatever the panel is showing. Only on the client thread, like {@link #sessionTotal()} */
    public static List<Row> rowsOf(ModConfig.ProfitView wanted) {
        if (view() == wanted) return rows();
        ModConfig.ProfitView shown = cfg().view;
        cfg().view = wanted;
        try {
            return computeRows();
        } finally {
            cfg().view = shown;
        }
    }

    /** The active time of Session, Day or Total */
    public static long uptimeMillisOf(ModConfig.ProfitView wanted) {
        return switch (wanted) {
            case DAY -> cfg().dayUptimeMillis;
            case TOTAL -> cfg().totalUptimeMillis;
            case SESSION -> cfg().uptimeMillis;
        };
    }

    /**
     * What has been deducted so far, by origin: chest (coins and keys), corpse keys,
     * campfires, baits. The values are negative; whatever cost nothing is missing.
     */
    public static Map<String, Double> negatives() {
        Map<String, Double> out = new LinkedHashMap<>();
        for (Row row : rows()) {
            if (row.count() >= 0 || row.value() >= 0 || SPAWN_COINS.equals(row.itemId())) continue;
            out.merge(negativeLabel(row), row.value(), Double::sum);
        }
        return out;
    }

    /** What the start of slayer bosses cost in the period shown (negative), or 0 */
    public static double spawnCost() {
        Integer coins = activeCounts().get(SPAWN_COINS);
        return coins == null || coins >= 0 || !shown(SPAWN_COINS) ? 0 : coins;
    }

    /**
     * How many pieces are behind each entry of {@link #negatives()}: used
     * baits, keys, campfires. What came back is already subtracted, it is the net quantity.
     * For the chest coins it is the number of coins, therefore it is missing there.
     */
    public static Map<String, Long> negativeCounts() {
        Map<String, Long> out = new LinkedHashMap<>();
        for (Row row : rows()) {
            if (row.count() >= 0 || row.value() >= 0 || CHEST_COINS.equals(row.itemId())
                    || SPAWN_COINS.equals(row.itemId())) continue;
            out.merge(negativeLabel(row), -row.count(), Long::sum);
        }
        return out;
    }

    private static String negativeLabel(Row row) {
        {
            String label = CHEST_COINS.equals(row.itemId()) || "DUNGEON_CHEST_KEY".equals(row.itemId())
                    ? "Dungeon chest"
                    : "PORTABLE_CAMPFIRE".equals(row.itemId()) ? "Campfire"
                    : com.shokiteufel.shokimod.scanner.CorpseKeys.isKey(row.itemId())
                            ? row.itemId().substring(0, row.itemId().indexOf('_')).charAt(0)
                                    + row.itemId().substring(1, row.itemId().indexOf('_')).toLowerCase(Locale.ROOT)
                                    + " key"
                    : row.name();
            return label;
        }
    }

    public static double negativeTotal() {
        double sum = 0;
        for (double v : negatives().values()) sum += v;
        return sum;
    }

    public static double perHour() {
        return perHour(total());
    }

    /** The same with an already computed total - the box has it at hand anyway */
    public static double perHour(double total) {
        long uptime = uptimeMillis();
        if (uptime < 1_000L) return 0;
        return total / (uptime / 3_600_000d);
    }

    /**
     * Is a clock running at all?
     *
     * Whoever displays neither the time nor profit/h only counts the items - then there
     * is no clock that could stop. It does not run along then either: a
     * time that keeps counting in the background would be too long by all the
     * pauses the next time it is switched on.
     */
    public static boolean clockRuns() {
        return cfg().timerEnabled && (cfg().showTime || cfg().showPerHour);
    }

    /**
     * Is the clock stopped because of a pause?
     *
     * Without a clock the answer is no and not yes: nothing is paused, there is just nothing
     * to count. Otherwise "(paused)" would stand above a box that shows no time.
     */
    public static boolean isPaused() {
        return clockRuns() && paused;
    }

    public static long uptimeMillis() {
        return uptimeMillisOf(view());
    }

    /**
     * Has a new day begun? Then the day counter starts again at zero.
     *
     * The day does not change at midnight but at the set hour - whoever plays until
     * three at night still wants to see that on yesterday's day. Run and
     * total remain unaffected.
     */
    private static void rollDay(long now) {
        long start = dayStart(now, cfg().dayResetHour);

        // A new SkyBlock year also breaks the day.
        //
        // Otherwise the whole day belongs to the year in which it started - and the
        // year change is almost never at the reset hour but somewhere in the middle
        // of it. On 03.10., therefore, everything of a player's whole day still sat
        // in year 517 although 518 was running, and in the year tab the new year did
        // not show up at all. That is not a cosmetic flaw: a year lasts 124
        // hours, that is five days - a wrongly assigned day is a fifth.
        int jahrJetzt = com.shokiteufel.shokimod.util.SkyBlockYear.yearOf(now);
        boolean neuesJahr = cfg().dayStartedAt > 0L && jahrJetzt > 0
                && jahrJetzt != com.shokiteufel.shokimod.util.SkyBlockYear.yearOf(cfg().dayStartedAt);
        if (neuesJahr) {
            // If both coincide, the later of the two points in time counts
            start = Math.max(start, com.shokiteufel.shokimod.util.SkyBlockYear.startOf(jahrJetzt));
        }
        if (cfg().dayStartedAt >= start) return;

        boolean stand = !cfg().dayCounts.isEmpty() || cfg().dayUptimeMillis > 0L;
        // The expired day moves into the log (config/shokimod/profit-days.log) instead of disappearing without replacement -
        // with what it was worth at the prices of its finds
        if (stand && cfg().dayStartedAt > 0L) {
            ProfitLog.archive(new ModConfig.DayRecord(
                    cfg().dayStartedAt, cfg().dayUptimeMillis, cfg().dayCounts,
                    com.shokiteufel.shokimod.util.SkyBlockYear.mayor(),
                    frozenCoins(cfg().dayCounts, cfg().dayCoins)));
        }
        cfg().dayCounts.clear();
        cfg().dayCoins.clear();
        cfg().dayUptimeMillis = 0L;
        cfg().daySlayerBosses = 0;
        cfg().dayStartedAt = start;
        dirty = true;
        if (stand) {
            ShokiMod.LOGGER.info(neuesJahr
                    ? "[Profit] SkyBlock year {} started, the day count is back to zero"
                    : "[Profit] a new day started, the day count is back to zero", jahrJetzt);
        }
        if (neuesJahr) sayYearSummary(jahrJetzt - 1);
    }

    /**
     * The start of the running day, in the time of this computer.
     *
     * If the hour is still ahead of one today, one still belongs to yesterday's day.
     * Kept separate so that the calculation can be followed without a running game.
     */
    static long dayStart(long now, int hour) {
        int stunde = Math.clamp(hour, 0, 23);
        java.time.ZonedDateTime jetzt = java.time.Instant.ofEpochMilli(now)
                .atZone(java.time.ZoneId.systemDefault());
        java.time.ZonedDateTime grenze = jetzt.toLocalDate().atTime(stunde, 0).atZone(jetzt.getZone());
        if (grenze.isAfter(jetzt)) grenze = grenze.minusDays(1);
        return grenze.toInstant().toEpochMilli();
    }

    /**
     * All goods the box knows - for the suggestion list of the command.
     *
     * From all three periods, because whoever straightens out a number means the item and
     * not the view in which it currently stands.
     */
    public static List<String> trackedNames() {
        java.util.LinkedHashSet<String> namen = new java.util.LinkedHashSet<>();
        for (Map<String, Integer> zaehler : List.of(cfg().counts, cfg().dayCounts, cfg().totalCounts)) {
            for (String id : zaehler.keySet()) namen.add(nameOf(id));
        }
        return new ArrayList<>(namen);
    }

    /**
     * If several goods have the same name, the one the Bazaar carries applies.
     *
     * "Enchanted Hay Bale" is the name of the traded ENCHANTED_HAY_BALE and also of the old ENCHANTED_HAY_BLOCK, which nobody
     * trades anymore and which comes first in the list. Whoever types the name means the one that can be calculated with. If the
     * Bazaar carries none of them (or its prices are not there yet), the first one stays.
     */
    private static String handelbare(List<String> ids) {
        if (ids.size() > 1) {
            for (String id : ids) {
                if (com.shokiteufel.shokimod.util.ItemValue.bazaarPrice(id) != null) return id;
            }
        }
        return ids.get(0);
    }

    /**
     * The ID for a typed name, or null.
     *
     * Three ways, in this order: Hypixel's item list, a name from the
     * box itself - which also contains goods the list does not carry -, and finally
     * the ID itself, in case someone types ENCHANTED_RAW_FISH.
     */
    static String idForName(String name) {
        if (name == null || name.isBlank()) return null;
        String gesucht = name.trim();

        List<String> ids = ItemNames.idsFor(gesucht);
        if (!ids.isEmpty()) return handelbare(ids);

        // "Enchanted_Bone" is meant like "Enchanted Bone": whoever has the ID in mind
        // types underscores, and the command should not fail because of that
        if (gesucht.indexOf('_') >= 0) {
            ids = ItemNames.idsFor(gesucht.replace('_', ' '));
            if (!ids.isEmpty()) return handelbare(ids);
        }

        // And the other way round: the ID itself, whether written in capitals or not. It is
        // valid if the item list knows a name for it - then the item exists too,
        // no matter whether the box already contains some of it
        String kennung = gesucht.replace(' ', '_').toUpperCase(Locale.ROOT);
        if (ItemNames.displayName(kennung) != null) return kennung;

        for (Map<String, Integer> zaehler : List.of(cfg().counts, cfg().dayCounts, cfg().totalCounts)) {
            for (String id : zaehler.keySet()) {
                if (nameOf(id).equalsIgnoreCase(gesucht) || id.equalsIgnoreCase(gesucht)) return id;
            }
        }

        // And finally the rows as they stand in the box. A converted row
        // is under none of these IDs: whoever has everything counted as Fine has
        // Rough and Flawed in the counters but sees "Fine Peridot x25" - and types exactly
        // that. Previously it then said "No item called fine Peridot", although it was right there
        for (Row row : rows()) {
            if (row.name().equalsIgnoreCase(gesucht)) return row.itemId();
        }
        return null;
    }

    /**
     * What is converted into the displayed row of this item - without the item itself.
     *
     * Whoever has everything counted as Fine has Rough and Flawed in the counters;
     * the row "Fine Peridot x25" only comes into being on display. A change to
     * this row must therefore also hit the goods it comes from - otherwise
     * one sets it to zero and it stands there unchanged in the next frame.
     */
    static List<String> feeding(String itemId) {
        if (itemId == null) return List.of();
        List<String> out = new ArrayList<>();
        for (Map<String, Integer> zaehler : List.of(cfg().counts, cfg().dayCounts, cfg().totalCounts)) {
            for (String quelle : zaehler.keySet()) {
                if (quelle.equals(itemId) || out.contains(quelle)) continue;
                if (itemId.equals(countAsOf(quelle))) out.add(quelle);
            }
        }
        return out;
    }

    /** The quantity as it stands in the box - with everything that is added by conversion */
    static int shownCount(String itemId) {
        for (Row row : rows()) {
            if (row.itemId().equals(itemId)) return (int) Math.min(Integer.MAX_VALUE, row.count());
        }
        return countOf(itemId);
    }

    /**
     * The next two tiers above an item - what the button in the window offers.
     *
     * The first place is "x1" (Bone to Enchanted Bone), the second "x2" (further to the block).
     * The search is not through the whole catalogue but among the few goods that are
     * named after this one and traded on the Bazaar - so it stays at three or four
     * recipes instead of forty, and Bone Necklace is not among them.
     *
     * While the recipes are being fetched, the list is shorter or empty. It is
     * therefore only remembered once something is in it.
     */
    /**
     * Tiers whose name does not follow from that of the item.
     *
     * Farming only - there the third tier often has a different name than the second, and no
     * composing of the name gets there. What is entered is where to search; whether the
     * recipe exists and with which number is in the recipe, not here.
     *
     * Wheat and seeds: Wheat -> Enchanted Wheat -> Enchanted Hay Bale and Seeds -> Enchanted
     * Seeds -> Box of Seeds, 160 pieces per tier each. Wheat was once not here, with
     * the reasoning that the NEU repository has no recipe for Enchanted Hay Bale. That applied
     * to ENCHANTED_HAY_BLOCK, the old item with the same name that nobody trades anymore. The
     * traded one is called ENCHANTED_HAY_BALE and has a recipe (five times 32 Enchanted Wheat).
     */
    private static final Map<String, List<String>> IRREGULAR_NEXT = Map.ofEntries(
            Map.entry("WHEAT", List.of("ENCHANTED_WHEAT", "ENCHANTED_HAY_BALE")),
            Map.entry("SEEDS", List.of("ENCHANTED_SEEDS", "BOX_OF_SEEDS")),
            Map.entry("PUMPKIN", List.of("POLISHED_PUMPKIN")),
            Map.entry("POTATO_ITEM", List.of("ENCHANTED_BAKED_POTATO")),
            Map.entry("NETHER_STALK", List.of("MUTANT_NETHER_STALK")),
            Map.entry("RED_MUSHROOM", List.of("ENCHANTED_RED_MUSHROOM", "ENCHANTED_HUGE_MUSHROOM_2")),
            Map.entry("BROWN_MUSHROOM", List.of("ENCHANTED_BROWN_MUSHROOM", "ENCHANTED_HUGE_MUSHROOM_1")),
            // The first tiers that are not called "Enchanted " + name: sugar cane becomes
            // Enchanted Sugar, cactus Enchanted Cactus Green, cocoa Enchanted Cocoa
            Map.entry("SUGAR_CANE", List.of("ENCHANTED_SUGAR", "ENCHANTED_SUGAR_CANE")),
            Map.entry("CACTUS", List.of("ENCHANTED_CACTUS_GREEN", "ENCHANTED_CACTUS")),
            Map.entry("INK_SACK:3", List.of("ENCHANTED_COCOA", "ENCHANTED_COOKIE")),
            Map.entry("CARROT_ITEM", List.of("ENCHANTED_GOLDEN_CARROT")),
            // And the tiers above, so that an enchanted item can also go further up -
            // whoever only has Enchanted Carrots in the box should be able to have them counted as Golden
            Map.entry("ENCHANTED_CARROT", List.of("ENCHANTED_GOLDEN_CARROT")),
            Map.entry("ENCHANTED_PUMPKIN", List.of("POLISHED_PUMPKIN")),
            Map.entry("ENCHANTED_POTATO", List.of("ENCHANTED_BAKED_POTATO")),
            Map.entry("ENCHANTED_MELON", List.of("ENCHANTED_MELON_BLOCK")),
            Map.entry("ENCHANTED_WHEAT", List.of("ENCHANTED_HAY_BALE")),
            Map.entry("ENCHANTED_SEEDS", List.of("BOX_OF_SEEDS")),
            Map.entry("ENCHANTED_SUGAR", List.of("ENCHANTED_SUGAR_CANE")),
            Map.entry("ENCHANTED_CACTUS_GREEN", List.of("ENCHANTED_CACTUS")),
            Map.entry("ENCHANTED_COCOA", List.of("ENCHANTED_COOKIE")),
            Map.entry("ENCHANTED_NETHER_STALK", List.of("MUTANT_NETHER_STALK")),
            Map.entry("ENCHANTED_RED_MUSHROOM", List.of("ENCHANTED_HUGE_MUSHROOM_2")),
            Map.entry("ENCHANTED_BROWN_MUSHROOM", List.of("ENCHANTED_HUGE_MUSHROOM_1")));

    /**
     * What is named after an item but never its next tier.
     *
     * Cropie boots, feather ring, Fermento artifact: they carry the name of the item because
     * they are built from it - but from four, twenty or a hundred and eight pieces, and that
     * reads for the comparison like a smaller tier than Enchanted. The button then
     * offered boots. Only the name-related way is blocked; what Hypixel really
     * carries as a tier (Enchanted, Compacted, Block) goes the other one.
     */
    private static final java.util.regex.Pattern EQUIPMENT = java.util.regex.Pattern.compile(
            "_(BOOTS|LEGGINGS|CHESTPLATE|HELMET|TALISMAN|RING|ARTIFACT|RELIC|CHARM|SWORD|PICKAXE|AXE|"
                    + "HOE|SHOVEL|ROD|NECKLACE|CLOAK|BELT|GLOVES|GAUNTLET|BRACELET|HAT|CAP|TUNIC|TROUSERS)$");

    /** Choose the first and second tier from a candidate list */
    private static List<String> tiersFrom(String itemId, Iterable<String> kandidaten) {
        String x1 = null;
        String x2 = null;
        long kleinsteStufe = Long.MAX_VALUE;
        long kleinsterWeg = Long.MAX_VALUE;
        List<CollectionData.Step> wegNachOben = List.of();
        for (String kandidat : kandidaten) {
            if (kandidat.equals(itemId) || MINION.matcher(kandidat).matches()) continue;

            List<CollectionData.Step> weg = CollectionData.chain(itemId, kandidat);
            if (weg.size() == 1 && weg.get(0).perStep() < kleinsteStufe) {
                kleinsteStufe = weg.get(0).perStep();
                x1 = kandidat;
            } else if (weg.size() == 2) {
                long gesamt = Math.max(1, weg.get(0).perStep()) * Math.max(1, weg.get(1).perStep());
                if (gesamt < kleinsterWeg) {
                    kleinsterWeg = gesamt;
                    x2 = kandidat;
                    wegNachOben = weg;
                }
            }
        }

        // Once the second tier is established, its own way says what the first one is. That is
        // more reliable than "the item with the smallest number": fewer Magmafish go into a Magmafish Hat
        // than into a silver one, but a hat is not a tier
        if (x2 != null && !wegNachOben.isEmpty()) x1 = wegNachOben.get(0).itemId();

        List<String> stufen = new ArrayList<>();
        if (x1 != null) stufen.add(x1);
        if (x2 != null) stufen.add(x2);
        return stufen;
    }

    private static final java.util.Set<String> tierLogged = java.util.concurrent.ConcurrentHashMap.newKeySet();

    /**
     * An interim result: an item for which not both tiers are there yet. Most goods never have two - a shard, a
     * dye, a pet - and for them the answer was computed anew on every call: a walk through all IDs of the game. With a
     * conversion in the box every item in the total asks for it every three seconds, with seven hundred goods that was 150 to
     * 570 milliseconds on the render thread - a freeze that was noticeable precisely in the total.
     */
    private record Partial(List<String> tiers, long at) {
    }

    private static final Map<String, Partial> partialTiers = new java.util.concurrent.ConcurrentHashMap<>();
    /** An interim result is valid for this long; after that it is asked again in case a recipe has arrived in the meantime */
    private static final long PARTIAL_MILLIS = 10_000L;

    public static List<String> upgradeTiers(String itemId) {
        if (itemId == null) return List.of();
        List<String> gemerkt = tierCache.get(itemId);
        if (gemerkt != null) return gemerkt;

        // The deadline per item is offset by up to eight seconds: if it expired for all at once, all would recompute at once
        long jetzt = System.currentTimeMillis();
        Partial zwischen = partialTiers.get(itemId);
        if (zwischen != null && jetzt - zwischen.at() < PARTIAL_MILLIS + (itemId.hashCode() & 0x1FFF)) {
            return zwischen.tiers();
        }

        java.util.LinkedHashSet<String> kandidaten = new java.util.LinkedHashSet<>();
        kandidaten.add("ENCHANTED_" + itemId);
        kandidaten.add("ENCHANTED_" + itemId + "_BLOCK");
        kandidaten.add(itemId + "_BLOCK");
        // Gemstones are not named one after another, each tier is named differently
        int gem = itemId.indexOf("_GEM");
        int strich = itemId.indexOf('_');
        if (gem > 0 && strich > 0 && strich < gem) {
            String sorte = itemId.substring(strich + 1, gem);
            for (String stufe : List.of("FLAWED", "FINE")) kandidaten.add(stufe + "_" + sorte + "_GEM");
        }
        // Via the display name, not via the ID: the IDs have grown
        // historically and for 36 of the 165 enchanted goods do not follow the
        // scheme. End Stone is called ENDER_STONE, but the tier above it
        // ENCHANTED_ENDSTONE - no composing of the ID gets there, and
        // therefore the window showed a dash instead of a button. Affected is
        // precisely what one often farms: carrots, cocoa, lapis, iron, gold, every
        // type of wood. The names, however, are uniform - "Enchanted " in front is enough,
        // and all 36 cases are resolved that way
        String anzeige = ItemNames.displayName(itemId);
        if (anzeige != null && !anzeige.isBlank()) {
            kandidaten.addAll(ItemNames.idsFor("Enchanted " + anzeige));
            kandidaten.addAll(ItemNames.idsFor("Enchanted " + anzeige + " Block"));
            kandidaten.addAll(ItemNames.idsFor(anzeige + " Block"));
            // The third tier of the Garden flowers is called Compacted: Sunflower, Moonflower
            // and Wild Rose have Enchanted and then Compacted, nothing in between
            kandidaten.addAll(ItemNames.idsFor("Compacted " + anzeige));
        }
        kandidaten.add("COMPACTED_" + itemId);
        // Fermento becomes Condensed Fermento: the same idea with a different prefix
        kandidaten.add("CONDENSED_" + itemId);
        // An enchanted item looks for its next tier under the name of the family:
        // ENCHANTED_SUNFLOWER -> COMPACTED_SUNFLOWER. Otherwise there would be no button for it
        // although the tier above exists
        if (itemId.startsWith("ENCHANTED_") && itemId.length() > "ENCHANTED_".length()) {
            String familie = itemId.substring("ENCHANTED_".length());
            kandidaten.add("COMPACTED_" + familie);
            kandidaten.add("CONDENSED_" + familie);
            kandidaten.add("ENCHANTED_" + familie + "_BLOCK");
        }
        // What cannot be derived from the name: Hypixel names some tiers differently
        // from the one before - Polished Pumpkin, Enchanted Baked Potato, Mutant Nether Wart,
        // plus the mushroom blocks under their Huge Mushroom ID. The list only says where
        // to search; whether the recipe really exists is decided by the recipe itself
        kandidaten.addAll(IRREGULAR_NEXT.getOrDefault(itemId, List.of()));

        // And what else is named after the item - Silver and Gold Magmafish for
        // example. At most eight, so that a name like BONE does not turn into a handful
        // of recipe queries for necklaces and boomerangs.
        //
        // Kept separate because it is the less certain way: "LEATHER_" also finds
        // LEATHER_BOOTS, and four leather in a boot looked like a smaller tier
        // than the 160 for Enchanted Leather - so the button offered boots
        java.util.LinkedHashSet<String> sekundaer = new java.util.LinkedHashSet<>();
        int weitere = 0;
        // From the index instead of from all IDs: the walk through all was the part that cost milliseconds per item
        for (String id : namePrefixes().getOrDefault(itemId, List.of())) {
            if (weitere >= 8) break;
            if (!kandidaten.contains(id) && !EQUIPMENT.matcher(id).find() && sekundaer.add(id)) weitere++;
        }

        // First the safe ways. Only if they yield nothing at all are the
        // name-related ones added - otherwise a boot tier wins against Enchanted Leather
        List<String> fertig = List.copyOf(tiersFrom(itemId, kandidaten));
        if (fertig.isEmpty() && !sekundaer.isEmpty()) {
            java.util.LinkedHashSet<String> alle = new java.util.LinkedHashSet<>(kandidaten);
            alle.addAll(sekundaer);
            fertig = List.copyOf(tiersFrom(itemId, alle));
        }
        // It is only remembered once both tiers are there: whoever remembers too early remembers
        // half the answer - and that then stayed, although the second tier arrived shortly
        // afterwards
        if (fertig.size() == 2) {
            tierCache.put(itemId, fertig);
            partialTiers.remove(itemId);
        } else {
            // Remembered briefly, not forever - see Partial
            partialTiers.put(itemId, new Partial(fertig, jetzt));
        }
        // Log once per item what was found: if a tier is missing, the reason is here
        if (tierLogged.add(itemId + "|" + fertig.size())) {
            ShokiMod.LOGGER.info("[Profit] crafted-up forms of {}: {} (from {} candidates)",
                    itemId, fertig, kandidaten.size());
        }
        return fertig;
    }

    /**
     * A minion is not a tier.
     *
     * Enchanted Hard Stones go into a Hard Stone Minion III, so to the
     * recipe it looks like the next tier above Hard Stone. But it is a device and
     * not an item one sells - and yet it stood in the button as "x2".
     */
    private static final java.util.regex.Pattern MINION =
            java.util.regex.Pattern.compile(".*_GENERATOR_\\d+$");

    /** Tiers found once stay - the recipes do not change during the game */
    private static final Map<String, List<String>> tierCache = new java.util.concurrent.ConcurrentHashMap<>();

    /**
     * Which IDs start with "<prefix>_", per prefix: "BONE" -> BONE_BLOCK, BONE_MEAL ...; "ENCHANTED_BONE" -> ENCHANTED_BONE_BLOCK.
     *
     * Built once from the item list and rebuilt when its size changes (it only arrives after startup and is fetched
     * anew daily). The order in each list is that of the item list - the same in which the walk through all IDs found them.
     */
    private static volatile Map<String, List<String>> prefixIndex = Map.of();
    private static volatile int prefixIndexSize = -1;

    private static Map<String, List<String>> namePrefixes() {
        java.util.Set<String> alle = ItemNames.allIds();
        int groesse = alle.size();
        if (groesse == prefixIndexSize) return prefixIndex;

        Map<String, List<String>> index = new java.util.HashMap<>();
        for (String id : alle) {
            for (int i = id.indexOf('_'); i > 0; i = id.indexOf('_', i + 1)) {
                index.computeIfAbsent(id.substring(0, i), k -> new ArrayList<>()).add(id);
            }
        }
        prefixIndex = index;
        prefixIndexSize = groesse;
        return index;
    }

    /**
     * Suggestions for what an item can be counted as.
     *
     * Suggested is what is named after it - Enchanted Bone and Enchanted Bone
     * Block are named after the Bone - and for gemstones the higher tiers of the same
     * type, which have different names. Whether it really fits is decided later by the recipe.
     */
    public static List<String> countAsCandidates(String itemName) {
        String itemId = idForName(itemName);
        if (itemId == null) return List.of();

        java.util.LinkedHashSet<String> ids = new java.util.LinkedHashSet<>();
        for (String id : ItemNames.allIds()) {
            // Whole word, not contained somewhere: otherwise the Bonemerang would be among
            // the suggestions for Bone, and Flexbone right next to it
            if (id.equals(itemId)) continue;
            if (id.startsWith(itemId + "_") || id.endsWith("_" + itemId)
                    || id.contains("_" + itemId + "_")) {
                ids.add(id);
            }
        }
        // Gemstones: Rough, Flawed, Fine and Flawless are not named one after another
        int gem = itemId.indexOf("_GEM");
        int strich = itemId.indexOf('_');
        if (gem > 0 && strich > 0 && strich < gem) {
            String sorte = itemId.substring(strich + 1, gem);
            for (String stufe : List.of("FLAWED", "FINE", "FLAWLESS")) {
                String id = stufe + "_" + sorte + "_GEM";
                if (!id.equals(itemId) && ItemNames.displayName(id) != null) ids.add(id);
            }
        }

        // The tiers that do not follow from the name (Enchanted Hay Bale for Wheat, Box of Seeds for Seeds) belong
        // in the same list as the buttons in the window: otherwise the command knows less than the window
        for (String id : IRREGULAR_NEXT.getOrDefault(itemId, List.of())) {
            if (!id.equals(itemId) && ItemNames.displayName(id) != null) ids.add(id);
        }

        // By name, and each only once: two IDs can carry the same one
        java.util.TreeSet<String> namen = new java.util.TreeSet<>(String.CASE_INSENSITIVE_ORDER);
        for (String id : ids) namen.add(nameOf(id));
        return new ArrayList<>(namen);
    }

    /**
     * The command /shoki profittracker <item> countas <target>.
     *
     * "none" undoes it. If the target does not fit the item - no recipe leads from the
     * one to the other -, everything stays as it was, and the chat says why.
     */
    public static void applyCountAs(String itemName, String targetName) {
        String itemId = idForName(itemName);
        if (itemId == null) {
            say(Component.literal("No item called ").withStyle(ChatFormatting.RED)
                    .append(Component.literal(itemName).withStyle(ChatFormatting.WHITE))
                    .append(Component.literal(".").withStyle(ChatFormatting.RED)));
            return;
        }

        String ziel = targetName == null ? "" : targetName.trim();
        if (ziel.isEmpty() || ziel.equalsIgnoreCase("none") || ziel.equalsIgnoreCase("off")) {
            setCountAs(itemId, null);
            say(Component.literal(nameOf(itemId)).withStyle(ChatFormatting.WHITE)
                    .append(Component.literal(" counts as itself again.").withStyle(ChatFormatting.YELLOW)));
            return;
        }

        String targetId = idForName(ziel);
        if (targetId == null) {
            say(Component.literal("No item called ").withStyle(ChatFormatting.RED)
                    .append(Component.literal(ziel).withStyle(ChatFormatting.WHITE))
                    .append(Component.literal(".").withStyle(ChatFormatting.RED)));
            return;
        }

        long teiler = setCountAs(itemId, targetId);
        if (teiler <= 0) {
            say(Component.literal("No recipe leads from ").withStyle(ChatFormatting.RED)
                    .append(Component.literal(nameOf(itemId)).withStyle(ChatFormatting.WHITE))
                    .append(Component.literal(" to ").withStyle(ChatFormatting.RED))
                    .append(Component.literal(nameOf(targetId)).withStyle(ChatFormatting.WHITE))
                    .append(Component.literal(" - or it is still being looked up. Try again in a moment.")
                            .withStyle(ChatFormatting.RED)));
            return;
        }

        say(Component.literal(nameOf(itemId)).withStyle(ChatFormatting.WHITE)
                .append(Component.literal(" now counts as ").withStyle(ChatFormatting.YELLOW))
                .append(Component.literal(nameOf(targetId)).withStyle(ChatFormatting.WHITE))
                .append(Component.literal(" - " + teiler + " to one.").withStyle(ChatFormatting.YELLOW)));
    }

    /** What the command is supposed to do with the number */
    public enum Change {
        SET, ADD, REMOVE
    }

    /**
     * The command /shoki profittracker.
     *
     * The calculation is done as a difference, not as a new count: "set" takes the distance to the
     * period shown and applies it to all three. Otherwise after a
     * "set 500" the total would also show 500, although thousands had been counted there.
     */
    public static void applyChange(String name, Change change, int amount) {
        // No look at the player: the reply line takes care of that itself, and
        // the calculation should also remain traceable without a running game
        String itemId = idForName(name);
        if (itemId == null) {
            say(Component.literal("No item called ").withStyle(ChatFormatting.RED)
                    .append(Component.literal(name).withStyle(ChatFormatting.WHITE))
                    .append(Component.literal(".").withStyle(ChatFormatting.RED)));
            return;
        }

        // The number that stands in the box - otherwise the reply reports "25 -> 0" as "0 -> 0"
        // if the row was converted
        int vorher = shownCount(itemId);
        if (change == Change.SET) {
            // All three to the same number. Whoever straightens out a number means the item -
            // and three different counts of the same item are exactly what one
            // wanted to get rid of
            setAll(itemId, amount);
            say(Component.literal(nameOf(itemId)).withStyle(ChatFormatting.WHITE)
                    .append(Component.literal(": " + vorher + " -> " + amount
                            + " in Session, Day and Total.").withStyle(ChatFormatting.YELLOW)));
            return;
        }

        if (change == Change.REMOVE) {
            int weg = removeShown(itemId, amount);
            say(Component.literal(nameOf(itemId)).withStyle(ChatFormatting.WHITE)
                    .append(Component.literal(": " + vorher + " -> " + Math.max(0, vorher - weg)
                            + " in " + view() + ", and the same step in the other two.")
                            .withStyle(ChatFormatting.YELLOW)));
            return;
        }

        int delta = change == Change.ADD ? amount : -amount;
        if (delta == 0) {
            say(Component.literal(nameOf(itemId)).withStyle(ChatFormatting.WHITE)
                    .append(Component.literal(" already stands at " + vorher + ".")
                            .withStyle(ChatFormatting.YELLOW)));
            return;
        }

        adjust(itemId, delta);
        say(Component.literal(nameOf(itemId)).withStyle(ChatFormatting.WHITE)
                .append(Component.literal(": " + vorher + " -> " + Math.max(0, vorher + delta)
                        + " in " + view() + ", and the same step in the other two.")
                        .withStyle(ChatFormatting.YELLOW)));
    }

    /**
     * The same number in all three periods. Zero means: out of the list.
     *
     * Together with what flows into this row by conversion: if the Rough stayed in
     * the counters, the row would be back in the next frame - and whoever straightens out
     * a number means the row one sees.
     */
    private static void setAll(String itemId, int amount) {
        for (String quelle : feeding(itemId)) {
            for (Map<String, Integer> zaehler : List.of(cfg().counts, cfg().dayCounts, cfg().totalCounts)) {
                zaehler.remove(quelle);
            }
            cfg().dayCoins.remove(quelle);
        }
        for (Map<String, Integer> zaehler : List.of(cfg().counts, cfg().dayCounts, cfg().totalCounts)) {
            Integer vorher = zaehler.get(itemId);
            if (amount > 0) zaehler.put(itemId, amount);
            else zaehler.remove(itemId);
            if (zaehler == cfg().dayCounts) bookDayCoins(itemId, vorher == null ? 0 : vorher, Math.max(0, amount));
        }
        invalidateRows();
        ModConfig.INSTANCE.saveNow();
        ShokiMod.LOGGER.info("[Profit] {} set to {} in all three", itemId, amount);
    }

    /**
     * Subtract what stands in the box - if necessary from the goods it is computed from.
     *
     * First the item itself, then the sources. A source is subtracted in its own unit:
     * a Fine Peridot is made from eighty Flawed, so one piece
     * less in the row costs eighty pieces less in the counter. The calculation is in whole
     * pieces - what does not divide evenly remains as a remainder, just as it also remains
     * when converting.
     *
     * @return how much was actually removed, in the unit of the row
     */
    private static int removeShown(String itemId, int amount) {
        int offen = amount;
        int direkt = Math.min(offen, countOf(itemId));
        if (direkt > 0) {
            adjust(itemId, -direkt);
            offen -= direkt;
        }
        for (String quelle : feeding(itemId)) {
            if (offen <= 0) break;
            long jeStueck = CollectionData.ratio(quelle, itemId);
            if (jeStueck <= 0) continue;
            long gebraucht = Math.min(countOf(quelle), (long) offen * jeStueck);
            long ganze = gebraucht / jeStueck;
            if (ganze <= 0) continue;
            adjust(quelle, (int) -(ganze * jeStueck));
            offen -= (int) ganze;
        }
        return amount - offen;
    }

    /**
     * What the expired SkyBlock year has brought in, as a line in the chat.
     *
     * A year lasts 124 hours; what came together in it otherwise disappears silently into
     * a tab that nobody looks at. The line is clickable and does not lead into
     * the year list but straight into the goods of this year - the question behind it
     * is not "how much" but "with what".
     *
     * Valued at the current prices, as everywhere in the box. If nothing was
     * in it, it stays silent: reporting a zero is not news.
     */
    private static void sayYearSummary(int jahr) {
        if (jahr <= 0) return;
        ModConfig.DayRecord satz = com.shokiteufel.shokimod.gui.DayProfitScreen.yearRecord(jahr);
        if (satz == null || satz.counts.isEmpty()) return;

        double wert = worthOf(satz);
        if (wert <= 0) return;

        String befehl = "/shoki dayprofit " + jahr;
        // Chat (Part 2) > Hide Clickable Hints: with the switch the button is missing, click and hover are on the whole line
        Component hinweis = Component.literal("[Click here]")
                .withStyle(ChatFormatting.AQUA, ChatFormatting.BOLD)
                .withStyle(style -> style
                        .withClickEvent(new net.minecraft.network.chat.ClickEvent.RunCommand(befehl))
                        .withHoverEvent(new net.minecraft.network.chat.HoverEvent.ShowText(
                                Component.literal(satz.counts.size()
                                        + " kinds of item - click for the list"))));
        say(com.shokiteufel.shokimod.chat.ClickableHints.attach(Component.literal("You earned ").withStyle(ChatFormatting.YELLOW)
                .append(Component.literal(ItemValue.format(Math.round(wert)))
                        .withStyle(ChatFormatting.GREEN))
                .append(Component.literal(" coins in SkyBlock Year " + jahr + ". ")
                        .withStyle(ChatFormatting.YELLOW)), hinweis));
    }

    /** A line of the mod in the chat */
    static void say(Component text) {
        Minecraft client = Minecraft.getInstance();
        if (client == null || client.player == null) return;
        client.player.sendSystemMessage(Component.literal("[ShokiMod] ")
                .withStyle(ChatFormatting.DARK_AQUA).append(text));
    }

    /**
     * The [X] on an item: ask first.
     *
     * The red cross removes the item from the box with a single click; the question saves an item that would otherwise be gone
     * with one mis-click. It is in a window as with the reset (see {@link com.shokiteufel.shokimod.gui.ResetConfirm}) and
     * not in the chat: the click happens in one's own inventory, and there the chat lies behind the window.
     */
    public static void askRemove(String itemId) {
        if (itemId == null || countOf(itemId) == 0) return;

        String name = nameOf(itemId);
        com.shokiteufel.shokimod.gui.ResetConfirm.confirm("Remove " + name + " x" + countOf(itemId) + "?",
                "Takes " + name + " out of the session, day and total count of the Profit tracker.",
                () -> {
                    remove(itemId);
                    say(Component.literal(name).withStyle(ChatFormatting.WHITE)
                            .append(Component.literal(" is out of the tracker.").withStyle(ChatFormatting.YELLOW)));
                });
    }

    /** The reset button, in the box as in the settings: ask first (switch "Ask before reset" in the HUD tab) */
    public static void askReset() {
        com.shokiteufel.shokimod.gui.ResetConfirm.ask("Profit tracker",
                "Clears the " + view() + " count and its timer. Your item choices stay.",
                () -> {
                    String was = view().toString();
                    reset();
                    say(Component.literal(was + " is back to zero.").withStyle(ChatFormatting.YELLOW));
                });
    }

    /**
     * Remove an item from the box entirely.
     *
     * From all three periods, just like the correction: what has no business
     * here has none in the day and in the total either.
     */
    public static void remove(String itemId) {
        if (itemId == null) return;
        cfg().counts.remove(itemId);
        cfg().dayCounts.remove(itemId);
        cfg().dayCoins.remove(itemId);
        cfg().totalCounts.remove(itemId);
        invalidateRows();
        ModConfig.INSTANCE.saveNow();
        ShokiMod.LOGGER.info("[Profit] {} removed by hand", itemId);
    }

    /**
     * The reset button: count and time to zero.
     *
     * The selection stays. Whoever has set up one's list wants to have it
     * again after the next run and not click it anew.
     */
    public static void reset() {
        // What is cleared is what one is currently looking at - anything else would be a surprise
        switch (view()) {
            case DAY -> clearDay();
            case TOTAL -> clearTotal();
            case SESSION -> clearSession();
        }
        lastActivityMillis = 0L;
        unconfirmedMillis = 0L;
        paused = true;
        dirty = false;
        invalidateRows();
        ModConfig.INSTANCE.saveNow();
        ShokiMod.LOGGER.info("[Profit] {} reset", view());
    }

    private static void clearDay() {
        cfg().daySlayerBosses = 0;
        cfg().dayCounts.clear();
        cfg().dayCoins.clear();
        cfg().dayUptimeMillis = 0L;
    }

    private static void clearTotal() {
        cfg().totalSlayerBosses = 0;
        cfg().totalCounts.clear();
        cfg().totalUptimeMillis = 0L;
        cfg().totalStartedAt = 0L;
    }

    private static void clearSession() {
        cfg().slayerBosses = 0;
        cfg().counts.clear();
        cfg().uptimeMillis = 0L;
        cfg().startedAt = 0L;
    }

    /**
     * Clear all three periods - the session, the day AND the total (Total) -, without saving. The selection of goods stays as with {@link #reset}. The part of
     * {@link #resetEverything} that can be tested without the disk.
     */
    static void clearAll() {
        clearSession();
        clearDay();
        clearTotal();
        lastActivityMillis = 0L;
        unconfirmedMillis = 0L;
        paused = true;
        dirty = false;
        invalidateRows();
    }

    /**
     * The reset of all trackers ({@code /shoki resettrackers}, {@link TrackerResetAll}): all three periods at once, not only the view that is currently open. The question is asked
     * there, not here.
     */
    public static void resetEverything() {
        clearAll();
        ModConfig.INSTANCE.saveNow();
        ShokiMod.LOGGER.info("[Profit] session, day and total reset (all trackers)");
    }
}
