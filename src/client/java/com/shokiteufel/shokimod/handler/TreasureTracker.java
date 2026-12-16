package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.data.GameState;
import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.data.RareLootParser;
import com.shokiteufel.shokimod.util.ItemNames;
import com.shokiteufel.shokimod.util.ItemValue;
import com.shokiteufel.shokimod.util.ScoreboardUtils;
import com.shokiteufel.shokimod.util.SkyBlockItems;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Fishing > Treasure: a tracker for treasure fishing.
 *
 * The user's request (15.12.): "an extra tracker for treasure fishing under Fishing > Treasure: it should count how many hooks you made, whether a sea creature was on them or not, and
 * how many Good / Great / Outstanding catches you had and which loot came together through them, only from treasure".
 *
 * <p>Two sources:
 * <ul>
 * <li>The hooks: Hypixel puts "!!!" above your own hook when something bites (the armor stand the Hook display reads). A hook that disappears while the "!!!" was there a moment ago
 * was reeled in with a catch - sea creature, fish or treasure. A hook that is pulled in without a bite, or after the bite has passed, does not count.</li>
 * <li>The treasure: the chat line " GOOD CATCH! You caught an Enchanted Lily Pad x2!" (also GREAT and OUTSTANDING; seen in the user's log of 14.12.). The item and its amount are read
 * by the reader of Rare Loot ({@link RareLootParser}), coins by a pattern of their own.</li>
 * </ul>
 *
 * The counts are kept in the settings file until they are reset. Nothing is read while the feature is off.
 */
public final class TreasureTracker {

    public enum Tier { GOOD, GREAT, OUTSTANDING }

    /** A row of loot for the panel: the name, how many, what that is worth now (0: no price) and the colour of the item's rarity (ARGB; 0: not known) */
    public record Loot(String name, long count, double value, int colour) {
        public Loot(String name, long count, double value) {
            this(name, count, value, 0);
        }
    }

    /** A bite counts for a reeled-in hook if the "!!!" was seen at most this long before the hook disappeared */
    static final long BITE_MILLIS = 2_000L;
    private static final int SAVE_EVERY_HOOKS = 10;
    private static final long VALUES_MILLIS = 5_000L;

    /** " GOOD CATCH! You caught ..." - a character of Hypixel's own font may precede it; a name before it ("Party > X: GOOD CATCH!") makes it someone else's line. With the Junk Sinker it is a "GOOD JUNK CATCH" (name from the wiki) */
    private static final Pattern TIER = Pattern.compile("^(?:[^A-Za-z0-9_\\s]\\s*)*(GOOD|GREAT|OUTSTANDING)(?: JUNK)? CATCH! You caught (.+?)!(?:\\s*\\(\\d+\\))?$");
    /** "25,000 Coins", "1 Coin" */
    private static final Pattern COINS = Pattern.compile("^([0-9][0-9,]*) Coins?$", Pattern.CASE_INSENSITIVE);

    private static final HookWatch watch = new HookWatch();
    private static int unsavedHooks = 0;
    private static List<Loot> valued = List.of();
    private static long valuedAt = 0L;

    private TreasureTracker() {
    }

    public static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(TreasureTracker::tick);
    }

    private static ModConfig.TreasureCategory cfg() {
        return ModConfig.INSTANCE.fishing.treasure;
    }

    // ------------------------------------------------------------------ hooks

    /** Pure: follows one hook after the other and says when one was reeled in with a bite on it */
    static final class HookWatch {
        private int hookId = -1;
        private long biteAt = 0L;

        /**
         * The state of this tick.
         *
         * @param currentHookId the ID of your own hook, -1 if none is out
         * @param bite          is the "!!!" above it right now?
         * @return true if the hook that was followed until now is gone and had a bite a moment ago
         */
        boolean observe(int currentHookId, boolean bite, long now) {
            boolean counted = false;
            if (currentHookId != hookId) {
                counted = hookId != -1 && biteAt > 0L && now - biteAt <= BITE_MILLIS;
                hookId = currentHookId;
                biteAt = 0L;
            }
            if (bite && currentHookId != -1) biteAt = now;
            return counted;
        }

        boolean following() {
            return hookId != -1;
        }

        void forget() {
            hookId = -1;
            biteAt = 0L;
        }
    }

    private static void tick(Minecraft client) {
        if (!cfg().enabled) {
            if (watch.following()) watch.forget();
            return;
        }
        LocalPlayer player = client.player;
        if (player == null || client.level == null || !GameState.Server.isSkyblock()) {
            watch.forget();
            return;
        }
        // Without a rod in hand and without a hook being followed there is nothing to look for (the search for the hook is an entity query)
        if (!watch.following() && !player.getMainHandItem().is(Items.FISHING_ROD)) return;
        FishingHook hook = OwnHook.of(player);
        boolean out = hook != null && !hook.isRemoved();
        if (watch.observe(out ? hook.getId() : -1, out && biteAbove(client, hook), System.currentTimeMillis())) {
            cfg().hooks++;
            if (++unsavedHooks >= SAVE_EVERY_HOOKS) save();
        }
    }

    /** Is Hypixel's "!!!" above this hook? The same armor stand the Hook display reads */
    private static boolean biteAbove(Minecraft client, FishingHook hook) {
        for (ArmorStand stand : client.level.getEntitiesOfClass(ArmorStand.class, hook.getBoundingBox().inflate(FishingHookDisplay.SEARCH_RANGE))) {
            Component name = stand.getCustomName();
            if (name == null) continue;
            FishingHookDisplay.Reading reading = FishingHookDisplay.read(ScoreboardUtils.toLegacyString(name));
            if (reading != null && reading.alert()) return true;
        }
        return false;
    }

    // ------------------------------------------------------------------ treasure lines

    /** What a treasure line says: the tier and what was caught, as it stands in the line ("Enchanted Lily Pad x2", "25,000 Coins") */
    record Catch(Tier tier, String what) {
    }

    /** Pure: the treasure line (without colour codes), or null if it is none */
    static Catch catchIn(String unformatted) {
        if (unformatted == null) return null;
        Matcher m = TIER.matcher(unformatted.trim());
        if (!m.matches()) return null;
        return new Catch(Tier.valueOf(m.group(1)), m.group(2).trim());
    }

    /** Pure: the coins of a catch ("25,000 Coins" -> 25000), or -1 if it is an item */
    static long coinsIn(String what) {
        Matcher m = COINS.matcher(what == null ? "" : what.trim());
        if (!m.matches()) return -1L;
        try {
            return Long.parseLong(m.group(1).replace(",", ""));
        } catch (NumberFormatException e) {
            return -1L;
        }
    }

    /** Every chat line: the line as the game sent it (for the colour of the heading) and the same without colour codes */
    public static void onChatMessage(Component message, String unformatted) {
        ModConfig.TreasureCategory c = cfg();
        if (!c.enabled || unformatted == null || !unformatted.contains("CATCH!")) return;
        Catch found = catchIn(unformatted);
        if (found == null) return;
        record(c, found, RareLootParser.parse(unformatted.trim()));
        int colour = headingColour(message);
        if (colour >= 0) {
            switch (found.tier()) {
                case GOOD -> c.goodColour = colour;
                case GREAT -> c.greatColour = colour;
                case OUTSTANDING -> c.outstandingColour = colour;
            }
        }
        save();
    }

    /** The colour (RGB) of the piece of the line that says "CATCH!", or -1 if it has none */
    static int headingColour(Component message) {
        if (message == null) return -1;
        return message.visit((style, part) -> part.contains("CATCH!") && style.getColor() != null
                ? java.util.Optional.of(style.getColor().getValue() & 0xFFFFFF) : java.util.Optional.<Integer>empty(),
                net.minecraft.network.chat.Style.EMPTY).orElse(-1);
    }

    /** The colour (ARGB) of a tier's heading, as Hypixel last wrote it */
    public static int colour(Tier tier) {
        ModConfig.TreasureCategory c = cfg();
        return 0xFF000000 | (switch (tier) {
            case GOOD -> c.goodColour;
            case GREAT -> c.greatColour;
            case OUTSTANDING -> c.outstandingColour;
        } & 0xFFFFFF);
    }

    /** Enters a catch into the counts; {@code drop} is what the Rare Loot reader made of the same line (null: it could not read it) */
    static void record(ModConfig.TreasureCategory c, Catch found, RareLootParser.Drop drop) {
        switch (found.tier()) {
            case GOOD -> c.good++;
            case GREAT -> c.great++;
            case OUTSTANDING -> c.outstanding++;
        }
        long coins = coinsIn(found.what());
        if (coins >= 0) {
            c.coins += coins;
            return;
        }
        String name = drop != null ? drop.displayName() : found.what();
        long amount = drop != null ? Math.max(1, drop.amount()) : 1;
        c.loot.merge(name, amount, Long::sum);
        if (drop != null && drop.itemIdCandidates() != null && !drop.itemIdCandidates().isEmpty()) {
            c.lootIds.put(name, new ArrayList<>(drop.itemIdCandidates()));
        }
        valuedAt = 0L;
    }

    // ------------------------------------------------------------------ for the panel

    public static long hooks() {
        return cfg().hooks;
    }

    public static int count(Tier tier) {
        ModConfig.TreasureCategory c = cfg();
        return switch (tier) {
            case GOOD -> c.good;
            case GREAT -> c.great;
            case OUTSTANDING -> c.outstanding;
        };
    }

    public static int treasures() {
        ModConfig.TreasureCategory c = cfg();
        return c.good + c.great + c.outstanding;
    }

    public static long coins() {
        return cfg().coins;
    }

    /** The loot with its value, most valuable first. The prices are asked at most every five seconds */
    public static List<Loot> loot() {
        long now = System.currentTimeMillis();
        if (now - valuedAt < VALUES_MILLIS) return valued;
        ModConfig.TreasureCategory c = cfg();
        ModConfig.RareLootCategory prices = ModConfig.INSTANCE.chat.rareLoot;
        List<Loot> out = new ArrayList<>(c.loot.size());
        for (Map.Entry<String, Long> entry : c.loot.entrySet()) {
            long count = entry.getValue() == null ? 0 : entry.getValue();
            if (count <= 0) continue;
            double value = 0;
            List<String> ids = candidates(ItemNames.idsFor(entry.getKey()), c.lootIds.get(entry.getKey()));
            if (!ids.isEmpty()) {
                ItemValue.Value one = ItemValue.resolve(ids, (int) Math.min(Integer.MAX_VALUE, count), prices.shardPriceMode, prices.bazaarPriceMode);
                if (one != null) value = one.coins();
            }
            int colour = 0;
            for (String id : ids) {
                colour = SkyBlockItems.rarityColour(ItemNames.tier(id));
                if (colour != 0) break;
            }
            out.add(new Loot(entry.getKey(), count, value, colour));
        }
        out.sort(Comparator.comparingDouble(Loot::value).reversed().thenComparing(Loot::name));
        valued = out;
        valuedAt = now;
        return out;
    }

    /**
     * Pure: the IDs under which a piece of loot is looked up. First the ones Hypixel's item list has for the name, then the ones guessed from the name: the list knows that
     * "Enchanted Lily Pad" is ENCHANTED_WATER_LILY, the guess makes ENCHANTED_LILY_PAD of it and finds no price (the user's report of 15.12.)
     */
    static List<String> candidates(List<String> fromList, List<String> guessed) {
        List<String> out = new ArrayList<>(3);
        if (fromList != null) for (String id : fromList) if (id != null && !id.isBlank() && !out.contains(id)) out.add(id);
        if (guessed != null) for (String id : guessed) if (id != null && !id.isBlank() && !out.contains(id)) out.add(id);
        return out;
    }

    // ------------------------------------------------------------------ saving and reset

    private static void save() {
        unsavedHooks = 0;
        ModConfig.INSTANCE.saveNow();
    }

    /** Empties the counts, without saving - the part of {@link #reset} that can be tested without a disk */
    static void clear(ModConfig.TreasureCategory c) {
        c.hooks = 0;
        c.good = 0;
        c.great = 0;
        c.outstanding = 0;
        c.coins = 0;
        c.loot.clear();
        c.lootIds.clear();
        valuedAt = 0L;
        valued = List.of();
    }

    public static void reset() {
        clear(cfg());
        save();
    }

    public static void askReset() {
        com.shokiteufel.shokimod.gui.ResetConfirm.ask("Treasure tracker", "Sets hooks, catches and treasure loot back to zero.", TreasureTracker::reset);
    }
}
