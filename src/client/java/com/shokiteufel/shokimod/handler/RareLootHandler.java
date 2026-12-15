package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.ShokiMod;
import com.shokiteufel.shokimod.data.GameState;
import com.shokiteufel.shokimod.data.BannerDesign;
import com.shokiteufel.shokimod.data.DoubleOrNothing;
import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.data.ModConfig.RareLootCategory;
import com.shokiteufel.shokimod.data.ModConfig.RareLootCategory.Tier;
import com.shokiteufel.shokimod.data.RareLootParser;
import com.shokiteufel.shokimod.data.RareLootParser.Drop;
import com.shokiteufel.shokimod.render.DropBanner;
import com.shokiteufel.shokimod.render.ShokiModToast;
import com.shokiteufel.shokimod.util.AlertVolume;
import com.shokiteufel.shokimod.util.CustomSoundPlayer;
import com.shokiteufel.shokimod.util.ItemIcons;
import com.shokiteufel.shokimod.util.ItemNames;
import com.shokiteufel.shokimod.util.CollectionData;
import com.shokiteufel.shokimod.util.ItemValue;
import com.shokiteufel.shokimod.util.ItemValue.Value;
import com.shokiteufel.shokimod.util.SkyBlockItems;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Util;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.LinkedHashSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Rare finds from the chat: tier alert and sharing to party or guild.
 *
 * Hypixel reports every rare find as a "RARE DROP!" line, caught shards as
 * "CHARM!". The find is read from it, its value looked up in the Bazaar or Auction House,
 * and then the highest tier whose threshold it reaches takes effect -
 * with its own reaction. Whoever finds 50M gets the 50M alert and not
 * additionally the two below it.
 *
 * Sharing sends a message following one's own template to the party and on request
 * to the guild, from an own threshold on. If it comes back as "Party > ...",
 * it is not read again - otherwise the mod would share its own message.
 *
 * Every decision is recorded - in the log and in a short memory
 * that the diagnostics button writes to a file. The tester sees the game, not
 * the code; the file tells him what the mod saw and why it stayed silent.
 *
 * Rebuild of Skysoft's Rare Drop Titles and Rare Loot Sharing (LGPL-3.0,
 * Akinsoft), with three tiers instead of one.
 */
public final class RareLootHandler {

    private static final long TOAST_MILLIS = 5000L;
    /**
     * Shared loot comes right behind "LOOT SHARE You received loot for assisting ...": at the same moment and without another line in between
     * (see {@link #followLootShare}). A wider window made one's own drops count as shared whenever a party member's kill came just before.
     */
    private static final long LOOTSHARE_WINDOW_MILLIS = 500L;
    /** The same for a find that only shows up in the inventory: the recount runs a little behind the chat */
    private static final long LOOTSHARE_INVENTORY_WINDOW_MILLIS = 2000L;
    /** This many decisions stay in memory for the report */
    private static final int REMEMBERED_EVENTS = 40;
    private static final String DIAGNOSTICS_FILE = "shokimod-diagnostics.txt";

    /** The template if the field is empty - Skysoft's wording */
    public static final String DEFAULT_SHARE_TEMPLATE = "{prefix} {item} {mf} {value}";

    /** One colour per tier, so that one can already see from the banner which one it was */
    private static final int[] TIER_COLOURS = {0x55FF55, 0xFFD700, 0xFF55FF, 0x55FFFF};
    /** Hypixel writes dye names in chat in light purple - the alert stays with that */
    private static final int DYE_COLOUR = 0xFF55FF;

    private static final Pattern LOOTSHARE_RECEIPT = Pattern.compile(
            // The name may carry an emblem behind it ("dyedicated ∞!")
            "^LOOT SHARE!? You received(?: .+?)? for assisting (?<player>[A-Za-z0-9_]{1,16})(?: [^!]{1,4})?!(?: \\(\\d+\\))?$",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern MULTI_SPACE = Pattern.compile("\\s{2,}");

    /** Lines of other players and one's own shared messages */
    private static final String[] SKIPPED_PREFIXES = {"Party >", "Guild >", "Co-op >", "From ", "To "};

    /**
     * This is how long a started loot bundle from the Nucleus stays open. All lines arrive in
     * the same second; the deadline is only the safety net in case the closing line
     * is missing - otherwise the next chat line hours later would still count as a find.
     */
    private static final long BUNDLE_WINDOW_MILLIS = 10_000L;
    /** And at most this many lines, in case Hypixel ever changes the closing line */
    private static final int BUNDLE_MAX_LINES = 40;
    private static long bundleUntil = 0L;
    private static int bundleLines = 0;

    private static final DateTimeFormatter CLOCK = DateTimeFormatter.ofPattern("HH:mm:ss");

    private static final Deque<String> events = new ArrayDeque<>();
    private static long lastLootShareAt = 0L;
    /**
     * What has just been reported already, with its time.
     *
     * A find from the chat shortly afterwards also lands in the inventory. Without this
     * memory the same Hyperion would come twice: once from the line, once from the
     * recount.
     */
    private static final Map<String, Long> announced = new HashMap<>();
    private static final long DOUBLE_WINDOW_MILLIS = 20_000L;
    /**
     * The reverse case: mob loot comes into the inventory first, the chat line follows one to two seconds later. For this long after the alert of the inventory path the chat line
     * of the same find does not alert again (see {@link InventoryAlerts}; user's report 5.12.: "2x loot message and then after that Doubled").
     */
    private static final long INVENTORY_FIRST_WINDOW_MILLIS = 10_000L;
    private static final InventoryAlerts<BannerRef> inventoryAlerts = new InventoryAlerts<>(INVENTORY_FIRST_WINDOW_MILLIS);

    /**
     * What has already gone into a chat, separated by the path on which the find came.
     *
     * A find often comes twice: as a chat line and shortly afterwards as an addition in the inventory. Sharing happens on both paths - so that it does not stand
     * twice in the party, each path remembers its messages, and the other one skips what already stands there.
     */
    private static final Map<String, Long> sharedFromChat = new HashMap<>();
    private static final Map<String, Long> sharedFromInventory = new HashMap<>();
    /** Dyes that the inventory path has already reported as an ordinary find - so that the dye line afterwards does not report again */
    private static final Map<String, Long> dyeFromInventory = new HashMap<>();
    /** Dyes that the announcement ("WOW!"/"SUPER WOW!") has already handled - the proof line "LOOT SHARE! <dye>" does not report them again */
    private static final Map<String, Long> dyeFromLine = new HashMap<>();

    /**
     * Between two lines to the chat there is at least this pause.
     *
     * A loot bundle or a sack brings several valuable finds in the same tick. Sent as /pc one right after another, Hypixel throttles the
     * lines (or swallows them). The first goes out immediately, the others wait in the outbox.
     */
    private static final long SEND_GAP_MILLIS = 1500L;
    /** No more than this many lines wait; what goes beyond that is not shared anymore */
    private static final int OUTBOX_MAX = 10;
    private static final Deque<String> outbox = new ArrayDeque<>();
    private static long lastSentAt = 0L;

    /** The banner a find has triggered - so that it can change later if "JACKPOT!" or "WOMP WOMP!" follows (handle: the handle to exactly this banner, from {@link DropBanner#lastShown}) */
    private record BannerRef(String name, int amount, double coins, String iconId, Object handle) {
    }

    /** A find from the chat that is waiting for its "Double or Nothing" result: what is needed for sharing, whether sharing is waiting, and its banner (null: none) */
    private record Held(Drop drop, String clean, boolean dye, boolean lootshare, boolean shareHeld, BannerRef banner, long at) {
    }

    /**
     * A find whose share waits for the name tags: the chat called it shared loot, and whether only own creatures died around its line is known
     * {@link MobOwnership#DECIDE_AFTER_MILLIS} later (see {@link MobOwnership})
     */
    private record Recheck(Drop drop, String clean, boolean dye, long at) {
    }

    private static final java.util.ArrayDeque<Recheck> rechecks = new java.util.ArrayDeque<>();

    /** First the find, then the result: for this long the banner stands unchanged, counted from ITS start (it may be queued behind others), before it crumbles (the RNG animation, user's wish, 5.12.) */
    private static final long CRUMBLE_AFTER_MILLIS = 1_100L;
    /** For this long the banner crumbles; the large title begins when the tiles are almost gone */
    private static final long CRUMBLE_MILLIS = 900L;
    private static final long TITLE_DELAY_MILLIS = 600L;
    /** For this long the title "DELETED!!" or "DOUBLED!!!" is shown */
    private static final long TITLE_MILLIS = 2_000L;

    /** How long a find waits for the line "JACKPOT!" or "WOMP WOMP!": it follows it immediately, a few ticks are enough */
    private static final long OUTCOME_HOLD_MILLIS = 500L;
    /** How long a result waits for its find in case its line came before that of the find */
    private static final long OUTCOME_MEMORY_MILLIS = 2_000L;
    /** For this long after a result the mod keeps expecting more (even without recognizing the helmet on the armour) */
    private static final long OUTCOME_SESSION_MILLIS = 10 * 60_000L;
    private static final DoubleOrNothing.Queue<Held> outcomes = new DoubleOrNothing.Queue<>(OUTCOME_HOLD_MILLIS, OUTCOME_MEMORY_MILLIS);
    private static long lastOutcomeAt = 0L;

    private RareLootHandler() {
    }

    public static void register() {
        // The lists should be there before the first find drops. If everything is off,
        // nothing is triggered and nothing fetched here
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (client.player == null || !GameState.Server.isSkyblock()) return;
            if (!active()) return;
            ItemValue.prefetch();
        });
        // The second way to the find: what lands in the inventory without a chat line
        com.shokiteufel.shokimod.scanner.ItemChanges.listen(RareLootHandler::onInventoryGains);
        // The outbox of the shared lines: one per pause
        ClientTickEvents.END_CLIENT_TICK.register(RareLootHandler::drainOutbox);
        // Finds that have waited in vain for the "Double or Nothing" result continue unchanged
        ClientTickEvents.END_CLIENT_TICK.register(client -> tickOutcomes());
        // Whose creature died (own or loot share), and the shares that wait for that answer
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (!active()) return;
            MobOwnership.tick(client);
            tickRechecks();
        });
        // The sounds that are to play one after another (setting "Several sounds")
        ClientTickEvents.END_CLIENT_TICK.register(client -> RareLootSounds.tick());
    }

    private static RareLootCategory cfg() {
        return ModConfig.INSTANCE.chat.rareLoot;
    }

    /** Alert or sharing switched on? */
    public static boolean active() {
        RareLootCategory cfg = cfg();
        return cfg.enabled || cfg.shareEnabled;
    }

    /** After a world change no lootshare proof applies anymore */
    public static void reset() {
        lastLootShareAt = 0L;
        MobOwnership.reset();
        rechecks.clear();
        bundleUntil = 0L;
        bundleLines = 0;
        announced.clear();
        inventoryAlerts.clear();
        sharedFromChat.clear();
        sharedFromInventory.clear();
        dyeFromInventory.clear();
        dyeFromLine.clear();
        // A line that is waiting for another server no longer belongs there
        outbox.clear();
        outcomes.clear();
        lastOutcomeAt = 0L;
        RareLootSounds.clear();
    }

    /**
     * Additions from the inventory - finds about which Hypixel said nothing.
     *
     * They are valued exactly like a chat line: the same tiers, the same thresholds.
     * What lies below the lowest tier triggers nothing - and that is the
     * normal case, because every pebble comes through here too.
     *
     * Since 2.0.16 sharing happens from here too - if "Share inventory finds" is on, with
     * the same channels, thresholds and templates as a find from the chat. Up to 2.0.15 it
     * stayed at the banner: Hypixel says nothing at all in the style of "RARE DROP!" for some finds
     * (the parser does not read a "VERY RARE CROP!" line, for instance), and precisely those went
     * past the party with their value, although the box and the alert counted them.
     */
    public static void onInventoryGains(Map<String, Integer> gains) {
        RareLootCategory cfg = cfg();
        // Alert and sharing are two reasons to look; one is enough
        boolean sharing = cfg.shareEnabled && cfg.shareInventory;
        if (!cfg.watchInventory || (!cfg.enabled && !sharing)) return;
        if (!GameState.Server.isSkyblock()) return;

        long now = System.currentTimeMillis();
        for (Map.Entry<String, Integer> entry : gains.entrySet()) {
            String itemId = entry.getKey();
            int amount = entry.getValue() == null ? 0 : entry.getValue();
            if (itemId == null || amount <= 0) continue;
            // Essence is a currency, not a find: it keeps growing steadily while mining,
            // and a "rare find" call would be due again at the very next bone block.
            // The box and the shaft balance count it anyway
            if (itemId.startsWith("ESSENCE_")) continue;
            if (recentlyAnnounced(itemId, now)) continue;

            List<String> candidates = SkyBlockItems.priceCandidates(itemId);
            // If the same find in the chat is still waiting with sharing for its "Double or Nothing" result, the inventory path leaves the sharing to it (otherwise it would go out twice or for a deleted find)
            if (outcomes.holds(h -> h.shareHeld() && overlaps(candidatesFor(h.drop()), candidates))) {
                note("inventory " + itemId + " x" + amount + ": the chat line holds the share for Double or Nothing, left to it");
                continue;
            }
            // A dye is reported by its chat line ("WOW! ... found a ... Dye!"). If the dye has already
            // taken over alert and sharing completely, nothing is left for the inventory path to do: otherwise the same dye, if the addition
            // arrives before the line, would come a second time as an ordinary find
            if (isDyeItem(candidates)) {
                DyeRoute route = dyeRoute(cfg, true);
                if (!route.tierAlert() && !route.ordinaryShare()) {
                    note("dye " + itemId + " from the inventory: left to the dye line");
                    continue;
                }
            }
            Drop drop = new Drop(readableName(itemId), amount, "", candidates);
            evaluate(drop, "inventory " + itemId + " x" + amount, now, false, true);
        }
    }

    /** The own price of an item, if one is entered */
    private static Value ownPrice(List<String> candidates, int amount) {
        for (int i = 0; i < candidates.size(); i++) {
            String itemId = candidates.get(i);
            if (itemId == null) continue;

            double own = com.shokiteufel.shokimod.handler.ProfitTracker.customPrice(itemId);
            if (own > 0) return new Value(own * Math.max(1, amount), itemId, ItemValue.Source.CUSTOM);
        }
        return null;
    }

    /** The name as Hypixel's list writes it - otherwise formed from the ID */
    private static String readableName(String itemId) {
        String name = ItemNames.displayName(itemId);
        return name == null || name.isBlank() ? SkyBlockItems.readableName(itemId) : name;
    }

    private static boolean recentlyAnnounced(String itemId, long now) {
        Long at = announced.get(itemId);
        return at != null && now - at <= DOUBLE_WINDOW_MILLIS;
    }

    /** Remembers a reported find under all spellings that belong to it */
    private static void rememberAnnounced(List<String> candidates, long now) {
        if (announced.size() > 200) announced.clear();
        for (int i = 0; i < candidates.size(); i++) {
            if (candidates.get(i) != null) announced.put(candidates.get(i), now);
        }
    }

    /**
     * @param plain the chat line without colour codes
     */
    public static void onChatMessage(String plain) {
        if (plain == null || !active()) return;
        if (!GameState.Server.isSkyblock()) return;

        String clean = plain.trim();
        long now = System.currentTimeMillis();

        // Foreign lines are thrown out first, even before the bundle detection.
        //
        // Previously this check stood further down - a line in guild chat with the
        // wording of a bundle heading would thus have opened a bundle, and
        // what stood in the chat afterwards would have been rated as one's own find. As long as
        // it was only about the Nucleus, the heading was too long to retype; the
        // corpses report more briefly, and with that it became too easy
        for (String prefix : SKIPPED_PREFIXES) {
            if (clean.startsWith(prefix)) return;
        }

        followLootShare(clean, now);
        MobOwnership.onChatMessage(clean, now);

        // Double or Nothing: "JACKPOT! You just DOUBLED a X!" / "WOMP WOMP! You just DELETED a X!". The line is not a find; it decides about the find that was just reported
        DoubleOrNothing.Outcome outcome = DoubleOrNothing.parse(clean);
        if (outcome != null) {
            onOutcome(outcome, now);
            return;
        }

        // Dyes come before the bundle.
        //
        // Otherwise a dye message arriving during an open bundle would disappear into
        // its line counter - and there it would be read as a loot line,
        // which it is not
        RareLootParser.DyeFind farbe = RareLootParser.parseDye(clean);
        if (farbe != null) {
            if (!cfg().dyeDrops) {
                note("dye \"" + clean + "\": dye drops are off");
            } else if (!eigeneFarbe(farbe.player()) && !cfg().dyeDropsFromOthers) {
                note("dye by " + farbe.player() + ": not me, and other players' dyes are off");
            } else if (farbe.shared() && anyRecent(dyeFromLine, candidatesFor(farbe.drop()), now)) {
                // If the proof line came before the announcement, it has already reported the dye
                note("dye \"" + clean + "\": the lootshare line already dealt with it");
            } else {
                // Remembered, so that the proof line "LOOT SHARE! <dye>" right afterwards does not report again
                remember(dyeFromLine, candidatesFor(farbe.drop()), now);
                dispatch(farbe.drop(), clean, now, true);
            }
            return;
        }

        // "LOOT SHARE! Iceberg Dye": the dye was not enough for the finder, he shared it - and this line only goes to whoever
        // really received it. The announcement before it ("SUPER WOW! ... lootshared an Iceberg Dye!") goes to the whole server and
        // is readily skipped for other finders (switch "Dyes from other players" off) - one's own dye therefore must not
        // get lost
        Drop erhalten = RareLootParser.parseDyeShare(clean);
        if (erhalten != null) {
            if (!cfg().dyeDrops) {
                note("shared dye \"" + clean + "\": dye drops are off");
            } else if (anyRecent(dyeFromLine, candidatesFor(erhalten), now)) {
                note("shared dye \"" + clean + "\": the announcement line above already dealt with it");
            } else {
                note("shared dye \"" + clean + "\": received as a lootshare, counts as my own");
                remember(dyeFromLine, candidatesFor(erhalten), now);
                evaluate(erhalten, clean, now, true);
            }
            return;
        }

        // A WOW line that does not match is noted.
        //
        // Without this note a dye find that the pattern does not know would pass by completely
        // without a trace - the diagnostics would show nothing, and one could only guess.
        // This way the line is there, and next time it is clear what the cause was
        if (clean.regionMatches(true, 0, "WOW!", 0, 4) || clean.regionMatches(true, 0, "SUPER WOW!", 0, 10)) {
            note("unmatched WOW line: \"" + clean + "\"");
        }

        // The loot bundle from the Crystal Nucleus does not report its finds individually
        // but as a list under a heading. These lines carry none of the
        // markers ("RARE DROP!", "You dug out") that the parser otherwise listens for.
        if (RareLootParser.isBundleStart(clean)) {
            bundleUntil = now + BUNDLE_WINDOW_MILLIS;
            bundleLines = 0;
            note("nucleus bundle: start");
            return;
        }
        if (bundleUntil > 0L) {
            if (now > bundleUntil || RareLootParser.isBundleEnd(clean) || ++bundleLines > BUNDLE_MAX_LINES) {
                note("nucleus bundle: end after " + bundleLines + " line(s)");
                bundleUntil = 0L;
                bundleLines = 0;
            } else {
                Drop bundled = RareLootParser.parseBundleLine(clean);
                if (bundled != null) {
                    evaluate(bundled, clean, now);
                    return;
                }
                // Heading or blank line: the bundle goes on, but the line is
                // none for the other rules either - this is the end
                return;
            }
        }

        for (String prefix : SKIPPED_PREFIXES) {
            if (clean.startsWith(prefix)) return;
        }
        // Otherwise only the announcement of the following find. With shards, however, this line
        // is the only message - then it counts as a find itself and continues
        if (LOOTSHARE_RECEIPT.matcher(clean).matches() && RareLootParser.parse(clean) == null) return;

        Drop drop = RareLootParser.parse(clean);
        if (drop == null) return;
        dispatch(withoutGuessing(clean, drop), clean, now, false);
    }

    /**
     * Keeps track of whether the line before this one announced shared loot: the receipt opens the window, further drop lines leave it open,
     * any other line (an own catch above all) closes it.
     */
    static void followLootShare(String clean, long now) {
        if (clean.isEmpty()) return;
        // A line that is a find itself (the shard lines) announces nothing that follows
        if (RareLootParser.parse(clean) != null || clean.startsWith("RARE DROP") || clean.startsWith("PET DROP") || clean.startsWith("LOOT SHARE!")) return;
        lastLootShareAt = LOOTSHARE_RECEIPT.matcher(clean).matches() ? now : 0L;
    }

    /** Whether a find is shared loot: its own line says so, or the receipt came right before it */
    static boolean sharedLoot(String clean, long now, boolean fromInventory) {
        if (clean.startsWith("LOOT SHARE")) return true;
        long window = fromInventory ? LOOTSHARE_INVENTORY_WINDOW_MILLIS : LOOTSHARE_WINDOW_MILLIS;
        return lastLootShareAt > 0L && now - lastLootShareAt <= window;
    }

    /**
     * A pet without a rarity in the line: the IDs of all tiers are candidates, and the first with a price would be a guess (a Common Slug was reported as
     * Epic for 2.5m). Then only the lowest tier applies; the pet in the inventory, from which the profit tracker also reads, names the true one.
     */
    static Drop withoutGuessing(String clean, Drop drop) {
        if (!clean.startsWith("PET DROP!") || drop.itemIdCandidates().size() <= 1) return drop;
        return new Drop(drop.displayName(), drop.amount(), drop.context(), List.of(drop.itemIdCandidates().get(0)));
    }

    // ------------------------------------------------------------------ Double or Nothing

    /**
     * A find from the chat. The banner (alert) comes immediately, as always. If a "Double or Nothing" line follows - "JACKPOT! You just DOUBLED ..." or "WOMP WOMP! You just DELETED ..." -, it
     * changes shortly afterwards: it crumbles, and in the middle of the screen stands large "DELETED!!" in red or "DOUBLED!!!" in green, without a box (user's wish, 5.12.: "like an RNG animation").
     * Only the sharing to party and guild is held back, and only if a result is to be expected (helmet on, or one came just now): a sent line cannot be taken back.
     */
    private static void dispatch(Drop drop, String clean, long now, boolean dye) {
        String reason = expecting(now);
        boolean holdShare = reason != null && cfg().shareEnabled;
        // Decided now: a share held back for "Double or Nothing" goes out later, when other lines have passed
        boolean lootshare = sharedLoot(clean, now, false);
        // The chat says "shared" only because a receipt stood right before the line. If name tags are being read, the share waits a moment for
        // them: one's own creature may have died right after someone else's
        boolean recheck = !holdShare && lootshare && !clean.startsWith("LOOT SHARE") && MobOwnership.watching(now);
        BannerRef banner = evaluate(drop, clean, now, dye, false, true, !holdShare && !recheck, lootshare);
        if (recheck) rechecks.addLast(new Recheck(drop, clean, dye, now));
        Held held = new Held(drop, clean, dye, lootshare, holdShare, banner, now);
        DoubleOrNothing.Offered offered = outcomes.offer(held, drop.displayName(), now, true);
        if (offered.state() == DoubleOrNothing.State.RESOLVED) {
            resolve(held, offered.outcome(), now);
        } else {
            // Why there is (no) waiting is in the note: if the change in the banner is missing, one sees here whether there was a helmet and what it was
            note("drop \"" + clean + "\" waits for a Double or Nothing line (" + (holdShare ? "share held: " + reason : "share not held: " + headInfo()) + ")");
        }
    }

    /** A result comes in: if its find is waiting, it is now decided; otherwise it is briefly remembered until the find comes */
    private static void onOutcome(DoubleOrNothing.Outcome outcome, long now) {
        lastOutcomeAt = now;
        DoubleOrNothing.Resolved<Held> resolved = outcomes.outcome(outcome, now);
        if (resolved != null) {
            resolve(resolved.value(), resolved.outcome(), now);
        } else {
            note("Double or Nothing: " + outcome.kind() + " " + outcome.item() + " x" + outcome.amount() + " (its drop line has not come yet)");
        }
    }

    /** A find is decided: its banner is given the result (it crumbles when its time has come); the sharing that was waiting does not go out (DELETED) or goes out with the doubled amount (DOUBLED) */
    private static void resolve(Held held, DoubleOrNothing.Outcome outcome, long now) {
        Drop drop = held.drop();
        boolean deleted = outcome.kind() == DoubleOrNothing.Kind.DELETED;
        int amount = deleted ? drop.amount() : DoubleOrNothing.doubledAmount(drop.amount(), outcome.amount());
        note("drop \"" + held.clean() + "\": " + (deleted ? "deleted" : "doubled -> x" + amount) + " by Double or Nothing"
                + (held.banner() == null ? " (no banner to change)" : ""));
        if (held.banner() != null) armBanner(held.banner(), outcome);
        if (!held.shareHeld()) return;
        if (deleted) {
            note("  not shared: the find was deleted");
            return;
        }
        evaluate(new Drop(drop.displayName(), amount, drop.context(), drop.itemIdCandidates()), held.clean(), now, held.dye(), false, false, true,
                confirmedShare(held.lootshare(), held.clean(), held.at()));
    }

    /**
     * The chat's answer, corrected by the name tags: a find the chat calls shared is one's own if only own creatures died around its line
     * ({@link MobOwnership.Verdict#OWN}). Everything else stays as the chat says.
     */
    static boolean confirmedShare(boolean chatSaysShared, String clean, long lineAt) {
        if (!chatSaysShared || clean.startsWith("LOOT SHARE")) return chatSaysShared;
        MobOwnership.Verdict verdict = MobOwnership.verdict(lineAt);
        note("  loot share check for \"" + clean + "\": " + verdict + " (" + MobOwnership.describe(lineAt) + ")"
                + (verdict == MobOwnership.Verdict.OWN ? " - shared as my own drop" : " - stays a loot share"));
        return verdict != MobOwnership.Verdict.OWN;
    }

    /** Every tick: shares that waited for the name tags go out now */
    private static void tickRechecks() {
        if (rechecks.isEmpty()) return;
        long now = System.currentTimeMillis();
        while (!rechecks.isEmpty() && now - rechecks.peekFirst().at() >= MobOwnership.DECIDE_AFTER_MILLIS) {
            Recheck r = rechecks.removeFirst();
            evaluate(r.drop(), r.clean(), now, r.dye(), false, false, true, confirmedShare(true, r.clean(), r.at()));
        }
    }

    /** Every tick: finds that have waited in vain for their result are shared unchanged (if sharing was waiting) */
    private static void tickOutcomes() {
        // What the banner has to say about its course (crumbling, title, displacement) - without this one only sees in the note that it was "ready"
        for (String e = DropBanner.pollEvent(); e != null; e = DropBanner.pollEvent()) note("banner: " + e);
        if (outcomes.isEmpty()) return;
        long now = System.currentTimeMillis();
        for (Held held : outcomes.expire(now)) {
            if (!held.shareHeld()) continue;
            note("drop \"" + held.clean() + "\": no Double or Nothing line came, shared as it is");
            evaluate(held.drop(), held.clean(), now, held.dye(), false, false, true, confirmedShare(held.lootshare(), held.clean(), held.at()));
        }
    }

    /**
     * Attach the result to the banner: it crumbles {@link #CRUMBLE_AFTER_MILLIS} after ITS start, then "DELETED!!" in red or "DOUBLED!!!" in green stands large on the screen (with
     * the find small below it). The banner counts itself: it may be queued behind others, and the title should never come before it.
     */
    private static void armBanner(BannerRef banner, DoubleOrNothing.Outcome outcome) {
        boolean deleted = outcome.kind() == DoubleOrNothing.Kind.DELETED;
        String subtitle;
        if (deleted) {
            subtitle = DoubleOrNothing.deletedSubtitle(banner.name(), banner.amount());
        } else {
            int amount = DoubleOrNothing.doubledAmount(banner.amount(), outcome.amount());
            String worth = banner.coins() < 0 ? "" : ItemValue.format(banner.coins() * amount / Math.max(1, banner.amount()));
            subtitle = DoubleOrNothing.doubledSubtitle(banner.name(), amount, worth);
        }
        String title = deleted ? DoubleOrNothing.DELETED_TITLE : DoubleOrNothing.DOUBLED_TITLE;
        int rgb = deleted ? DoubleOrNothing.DELETED_RGB : DoubleOrNothing.DOUBLED_RGB;
        boolean armed = DropBanner.armOutcome(banner.handle(), CRUMBLE_AFTER_MILLIS, CRUMBLE_MILLIS, title, subtitle, rgb, TITLE_DELAY_MILLIS, TITLE_MILLIS);
        // If the banner is already gone, the title comes right away: the find was worth an alert, and the result belongs to it
        if (!armed) DropBanner.showTitle(title, subtitle, rgb, 0L, TITLE_MILLIS);
        note("banner for " + banner.name() + ": " + (armed ? "armed, crumbles " + CRUMBLE_AFTER_MILLIS + " ms after it starts" : "already gone or fading, title at once") + ", " + outcome.kind());
    }

    /** Is a "Double or Nothing" result to be expected? The helmet is on (ability in the description of the head piece) or one came in the last few minutes */
    private static String expecting(long now) {
        if (lastOutcomeAt > 0L && now - lastOutcomeAt <= OUTCOME_SESSION_MILLIS) return "a result came in the last minutes";
        Minecraft client = Minecraft.getInstance();
        if (client.player == null) return null;
        ItemStack head = client.player.getItemBySlot(EquipmentSlot.HEAD);
        if (head.isEmpty()) return null;
        if (DoubleOrNothing.hasAbility(SkyBlockItems.loreOf(head))) return "helmet ability";
        // The name is enough too, in case the description of the head piece does not arrive (or arrives differently)
        if (DoubleOrNothing.isHelmetName(head.getHoverName().getString())) return "helmet name";
        return null;
    }

    /** For the note: what is on the head, so that one can see why the helmet was recognized or not */
    private static String headInfo() {
        Minecraft client = Minecraft.getInstance();
        if (client.player == null) return "no player";
        ItemStack head = client.player.getItemBySlot(EquipmentSlot.HEAD);
        if (head.isEmpty()) return "head: empty";
        List<String> lore = SkyBlockItems.loreOf(head);
        return "head: '" + head.getHoverName().getString() + "', " + lore.size() + " lore lines, first: '" + (lore.isEmpty() ? "" : lore.get(0)) + "'";
    }

    private static boolean overlaps(List<String> a, List<String> b) {
        for (String id : a) {
            if (id != null && b.contains(id)) return true;
        }
        return false;
    }

    /**
     * Did one's own player find the dye?
     *
     * Without a known name it counts as foreign: better to miss one's own dye than to
     * go off for every foreign one - the message goes to the whole server.
     */
    private static boolean eigeneFarbe(String finder) {
        Minecraft client = Minecraft.getInstance();
        if (client.getUser() == null || finder == null) return false;
        return finder.equalsIgnoreCase(client.getUser().getName());
    }

    /**
     * Value a recognized find and report it.
     *
     * Deliberately stands on its own: a find from the Nucleus bundle should run through the same
     * prices, tiers and messages as an individually reported one, so that the two can never
     * drift apart.
     */
    private static void evaluate(Drop drop, String clean, long now) {
        evaluate(drop, clean, now, false, false);
    }

    private static void evaluate(Drop drop, String clean, long now, boolean dye) {
        evaluate(drop, clean, now, dye, false);
    }

    /**
     * @param dye         whether the find is a dye - it has its own alert
     * @param fromInventory whether the find comes from the recount instead of from the chat
     */
    private static void evaluate(Drop drop, String clean, long now, boolean dye, boolean fromInventory) {
        // A sack message sums up half a minute: a loot share receipt just before it says nothing about what is in it
        boolean summary = fromInventory && com.shokiteufel.shokimod.scanner.ItemChanges.fromSackMessage();
        evaluate(drop, clean, now, dye, fromInventory, true, true, !summary && sharedLoot(clean, now, fromInventory));
    }

    /**
     * @param alerts whether banner, toast, chat line and sound come (false: only share - the alert already came, the "Double or Nothing" result is now there)
     * @param shares whether sharing to party and guild is allowed (false: sharing is waiting for the result)
     * @param lootshare whether the shared line calls the find a lootshare
     * @return the banner that was shown in the process (so that it can change later), or null
     */
    private static BannerRef evaluate(Drop drop, String clean, long now, boolean dye, boolean fromInventory, boolean alerts, boolean shares, boolean lootshare) {
        RareLootCategory cfg = cfg();
        BannerRef banner = null;
        List<String> candidates = candidatesFor(drop);
        // A self-entered price takes precedence. It is in the list under
        // /shoki profit, and whoever sets it there says what the item is worth to him -
        // then the alert should not ask the market and arrive at a different number
        Value value = ownPrice(candidates, drop.amount());
        if (value == null) {
            value = ItemValue.resolve(candidates, drop.amount(), cfg.shardPriceMode, cfg.bazaarPriceMode);
        }
        note("drop \"" + clean + "\" -> name=" + drop.displayName() + " x" + drop.amount()
                + " ids=" + candidates
                + (value == null ? " value=UNKNOWN" : " value=" + ItemValue.format(value.coins())
                + " via " + value.itemId() + "/" + value.source()));

        Minecraft client = Minecraft.getInstance();

        // A dye - from its chat line or as an addition in the inventory - always goes through the dye rules first.
        // What they take over (alert, sharing) never runs again for this dye as an ordinary find
        boolean dyeFind = dye || (fromInventory && cfg.dyeDrops && isDyeItem(candidates));
        DyeRoute route = dyeFind ? dyeRoute(cfg, fromInventory) : null;

        if (!alerts) {
            // Share only: the alert already came
        } else if (route != null && route.dyeAlert()) {
            // Dyes do not go through the thresholds.
            //
            // Their value says little: a Tentacle Dye is in no auction today and
            // thus has no price at all - it falls through the tiers silently,
            // although it is precisely the one one wants to see. That is why the
            // dye alert always fires, and the price is only one more line in the banner
            note("  dye alert" + (value == null ? " (no price known - showing it anyway)" : ""));
            rememberAnnounced(candidates, now);
            announce(client, cfg.dyeBanner, cfg.dyeDesign, cfg.dyeToast, cfg.dyeChat, cfg.dyeSound, DYE_SOUND_RANK,
                    "Dye", DYE_COLOUR, headline(drop),
                    value == null ? -1 : value.coins(),
                    value == null ? firstId(candidates) : value.itemId());
            if (cfg.dyeBanner) banner = new BannerRef(drop.displayName(), drop.amount(), value == null ? -1 : value.coins(), value == null ? firstId(candidates) : value.itemId(), DropBanner.lastShown());
        } else if (cfg.enabled && (route == null || route.tierAlert())) {
            // Mob loot (slayer boss, RNG meter) comes into the inventory first, the chat line one to two seconds after. If the inventory path has already reported, the line only confirms: no
            // second alert, but the banner of the first one stays in hand so that "Double or Nothing" can still change it. Dyes have their own path (dyeFromInventory)
            InventoryAlerts.Taken<BannerRef> earlier = route == null && !fromInventory ? inventoryAlerts.take(candidates, now) : null;
            if (earlier != null) {
                note("  no alert: the inventory already announced this find, the chat line only confirms it");
                banner = earlier.payload();
            } else if (route != null && !fromInventory && anyRecent(dyeFromInventory, candidates, now)) {
                // The addition in the inventory was there before the dye line and has already reported
                note("  no alert: the inventory already announced this dye");
            } else if (value == null) {
                note("  no alert: no price known for any id");
            } else {
                Tier tier = tierFor(value.coins());
                if (tier == null) {
                    note("  no alert: below every enabled tier");
                } else {
                    note("  alert tier " + tier.number());
                    rememberAnnounced(candidates, now);
                    if (route != null && fromInventory) remember(dyeFromInventory, candidates, now);
                    announce(client, tier, headline(drop), value.coins(), value.itemId());
                    if (tier.banner()) banner = new BannerRef(drop.displayName(), drop.amount(), value.coins(), value.itemId(), DropBanner.lastShown());
                    // The alert of the inventory path: the chat line of the same find picks it up instead of alerting again
                    if (fromInventory && route == null) inventoryAlerts.remember(candidates, now, banner);
                }
            }
        }

        // A dye is shared if its own switch says so - even if sharing is otherwise off and even
        // without the dye alert. The channels remain the configured ones
        if (shares && route != null && route.dyeShare()) share(client, drop, value, lootshare, true);

        // A find from the inventory is only shared if "Share inventory finds" is on - see
        // onInventoryGains. If the dye already shares itself, the ordinary way is blocked for it:
        // the same line twice is spam, and the dye takes priority
        boolean farbeSchonGeteilt = route != null && !route.ordinaryShare();
        if (shares && cfg.shareEnabled && (!fromInventory || cfg.shareInventory) && !farbeSchonGeteilt) {
            // The same find is often there as a chat line and as an addition in the inventory. What the other path
            // has already shared, this one does not share again
            Map<String, Long> other = fromInventory ? sharedFromChat : sharedFromInventory;
            if (anyRecent(other, candidates, now)) {
                note("  not shared: the same find was already shared from the "
                        + (fromInventory ? "chat line" : "inventory"));
            } else if (share(client, drop, value, lootshare)) {
                remember(fromInventory ? sharedFromInventory : sharedFromChat, candidates, now);
            }
        }
        return banner;
    }

    /**
     * What a find that is a dye may trigger on a path.
     *
     * The dye rules take priority: if the dye alert takes over, there is no tier alert for this dye, and if the
     * dye sharing takes over, no ordinary share message via the threshold. That way a dye is never in the chat twice - neither doubled from
     * dye line and inventory, nor once as a dye and once as loot above the threshold.
     *
     * @param dyeAlert      the dye alert reports
     * @param tierAlert     the tier alert may report
     * @param dyeShare      the dye goes into the dye channels
     * @param ordinaryShare the ordinary share message (thresholds, template of the tier) may send
     */
    record DyeRoute(boolean dyeAlert, boolean tierAlert, boolean dyeShare, boolean ordinaryShare) {
    }

    /**
     * The path of a dye.
     *
     * From the chat line the dye reports and shares itself if its switches are on; what is off falls back to the ordinary
     * rules. From the inventory it never reports as a dye: its chat line is its message, and an addition without it (traded,
     * bought, taken from the chest) is not news. If alert and sharing of the dye are on (and the dye lines are read), nothing is left
     * for the inventory path; if one of the two is off, the ordinary rule applies there for that one, as before.
     */
    static DyeRoute dyeRoute(RareLootCategory cfg, boolean fromInventory) {
        if (fromInventory) {
            boolean ownsAlert = cfg.dyeDrops && cfg.dyeAlert;
            boolean ownsShare = cfg.dyeDrops && cfg.dyeShare;
            return new DyeRoute(false, !ownsAlert, false, !ownsShare);
        }
        return new DyeRoute(cfg.dyeAlert, !cfg.dyeAlert, cfg.dyeShare, !cfg.dyeShare);
    }

    /** Is one of these IDs a dye? ("DYE_SANGRIA" yes; "COMPACTED_DYE_SANGRIA" and "DYE_SANGRIA_BLOCK" are crafted and not one) */
    static boolean isDyeItem(List<String> candidates) {
        if (candidates == null) return false;
        for (int i = 0; i < candidates.size(); i++) {
            String id = candidates.get(i);
            if (id != null && id.startsWith("DYE_") && !id.endsWith("_BLOCK")) return true;
        }
        return false;
    }

    /** Is one of these spellings in this list, and is the entry still fresh? */
    private static boolean anyRecent(Map<String, Long> list, List<String> candidates, long now) {
        for (int i = 0; i < candidates.size(); i++) {
            String id = candidates.get(i);
            if (id == null) continue;
            Long at = list.get(id);
            if (at != null && now - at <= DOUBLE_WINDOW_MILLIS) return true;
        }
        return false;
    }

    private static void remember(Map<String, Long> list, List<String> candidates, long now) {
        if (list.size() > 200) list.clear();
        for (int i = 0; i < candidates.size(); i++) {
            if (candidates.get(i) != null) list.put(candidates.get(i), now);
        }
    }

    /**
     * Where the ID comes from: first Hypixel's item list, then guessing from the name.
     *
     * "Ghostly Boots" is called GHOST_BOOTS - that is only in the list. What the list
     * does not know, such as books and shards, the parser derives from the name.
     */
    /**
     * Is this a line from a chat and therefore not one's own message?
     *
     * The same list that also protects the alert: a line "Party > X: RARE DROP! ..."
     * is someone else's find, and it does not belong in one's own box.
     */
    public static boolean isChatLine(String clean) {
        if (clean == null) return false;
        for (String prefix : SKIPPED_PREFIXES) {
            if (clean.startsWith(prefix)) return true;
        }
        return false;
    }

    public static List<String> candidatesFor(Drop drop) {
        LinkedHashSet<String> out = new LinkedHashSet<>(ItemNames.idsFor(drop.displayName()));
        for (String candidate : drop.itemIdCandidates()) {
            // "Wither Spectre" is SHARD_WITHER_SPECTER in the Bazaar: the product list knows it
            out.add(ItemValue.canonicalShard(candidate));
        }
        return new ArrayList<>(out);
    }

    private static String headline(Drop drop) {
        return DoubleOrNothing.baseHeadline(drop.displayName(), drop.amount());
    }

    /**
     * The highest tier whose threshold the amount reaches - or null.
     *
     * Highest means highest threshold, not highest number: the order in the
     * menu is only a display. A tier without a valid threshold or with its
     * switch off does not count.
     */
    static Tier tierFor(double coins) {
        Tier best = null;
        double bestThreshold = 0;
        for (Tier tier : cfg().tiers()) {
            if (!tier.enabled()) continue;

            double threshold = ItemValue.parseAmount(tier.threshold());
            if (threshold <= 0 || coins < threshold) continue;
            if (best == null || threshold > bestThreshold) {
                best = tier;
                bestThreshold = threshold;
            }
        }
        return best;
    }

    /**
     * The test button: fires a tier once with an example.
     *
     * Without a real find, without a price list - exactly the reaction that is configured.
     * The amount is the threshold of the tier itself, so that one sees from when it takes effect.
     */
    public static void test(int number) {
        Tier tier = cfg().tier(number);
        double threshold = ItemValue.parseAmount(tier.threshold());
        Minecraft client = Minecraft.getInstance();
        client.execute(() -> {
            announce(client, tier, "Test: 3x Ghost Shard", Math.max(threshold, 0), "SHARD_GHOST");
            // When testing one should see which design is really drawn - and whether it has an
            // own colour or takes that of the tier
            BannerDesign used = ModConfig.INSTANCE.chat.banner.designOrDefault(tier.design());
            String wanted = tier.design() == null ? "" : tier.design().trim();
            String colourNote = used.colour == null || used.colour.isBlank() ? "tier colour" : "colour " + used.colour;
            String match = used.name.equalsIgnoreCase(wanted) ? "" : " (no design named " + wanted + " - took the first one)";
            if (client.player != null) client.player.sendSystemMessage(Component.literal(
                    "[ShokiMod] Tier " + number + " banner: " + used.name + ", " + colourNote + match));
        });
    }

    /**
     * The test button for the dye alert.
     *
     * With a dye without a price - because that is exactly what matters: the alert should also
     * come when nobody is currently offering one.
     */
    public static void testDye() {
        RareLootCategory cfg = cfg();
        Minecraft client = Minecraft.getInstance();
        client.execute(() -> announce(client, cfg.dyeBanner, cfg.dyeDesign, cfg.dyeToast,
                cfg.dyeChat, cfg.dyeSound, DYE_SOUND_RANK, "Dye", DYE_COLOUR,
                "Emerald Dye", 65_000_000d, "DYE_EMERALD"));
    }

    /** The name of the tier comes before it ("Tier 1", "Dye") - that is the channel in the CustomSoundPlayer */
    private static final String SOUND_CHANNEL_PREFIX = "rare-loot/";
    /**
     * The rank of the dye alert when sounds play one after another: before every tier. Its price says little (a Tentacle Dye may have none today) -
     * for that there is its own alert, and that is the one one wants to hear first
     */
    private static final double DYE_SOUND_RANK = Double.POSITIVE_INFINITY;

    private static void announce(Minecraft client, Tier tier, String headline, double coins, String itemId) {
        announce(client, tier.banner(), tier.design(), tier.toast(), tier.chat(), tier.sound(),
                ItemValue.parseAmount(tier.threshold()), "Tier " + tier.number(),
                TIER_COLOURS[Math.min(Math.max(tier.number() - 1, 0), TIER_COLOURS.length - 1)],
                headline, coins, itemId);
    }

    /**
     * The report itself - the same for every tier and for the dye alert.
     *
     * A tier used to stand here; but the dye alert is not one. Therefore the four reactions and
     * what stands in the banner are unpacked - that way there is still
     * exactly one path to the pop-up, instead of two that can drift apart.
     *
     * @param soundRank by what the sounds are ordered when they play one after another: the threshold of the tier;
     *                  the dye alert goes before all tiers
     * @param coins an amount below zero means: no price known. Then the
     *              value line stays empty instead of claiming a zero
     */
    private static void announce(Minecraft client, boolean banner, String design, boolean toast,
                                 boolean chat, String sound, double soundRank, String label, int colour,
                                 String headline, double coins, String itemId) {
        String worth = coins < 0 ? "" : ItemValue.format(coins);

        if (banner) {
            // The value goes along: if several drop at once, the pop-up orders by it
            DropBanner.show(ModConfig.INSTANCE.chat.banner.designOrDefault(design), "",
                    // Without parentheses: what stands left and right of the value belongs
                    // to the appearance and therefore into the design, not here
                    headline, worth, label, colour,
                    ItemIcons.stackFor(itemId), Math.max(coins, 0), 0L, itemId);
        }

        if (toast && client.gui.toastManager() != null) {
            client.gui.toastManager().addToast(new ShokiModToast(
                    Component.literal(worth.isEmpty() ? headline : headline + " (" + worth + ")"),
                    TOAST_MILLIS, null));
        }

        if (chat && client.player != null) {
            client.player.sendSystemMessage(Component.literal(
                    "§6" + headline + (worth.isEmpty() ? " " : " §e(" + worth + ") ") + "§8" + label));
        }

        if (sound != null && !sound.isBlank()) {
            // One channel per tier (and for the dye alert): two finds almost at the same time - Tier 1 and Tier 2 - should both be audible. With a
            // shared channel the later sound replaces the earlier one immediately, and one only hears one of the two. The same tier twice
            // still restarts instead of layering over itself
            String channel = SOUND_CHANNEL_PREFIX + label;
            if (cfg().soundOrder == RareLootCategory.SoundOrder.RICH_FIRST) {
                // One after another: the queue collects for a moment and then plays the highest tier first
                RareLootSounds.add(sound, channel, soundRank, Math.max(coins, 0));
            } else {
                CustomSoundPlayer.play(sound, AlertVolume.factor(), channel);
            }
        }
    }

    /** The first ID, so that at least the image is right when the price is missing */
    private static String firstId(List<String> candidates) {
        return candidates.isEmpty() ? "" : candidates.get(0);
    }

    /**
     * Sends the find to the chosen channels as soon as it reaches the share threshold.
     *
     * Threshold 0 means: share every find, even without a known value. Otherwise a value
     * is required - a find without a price is not "worthless", only unknown, and
     * is therefore not shared.
     */
    private static boolean share(Minecraft client, Drop drop, Value value, boolean lootshare) {
        return share(client, drop, value, lootshare, false);
    }

    /**
     * @param dye a dye goes past the threshold
     * @return whether the find went into at least one chat (or is waiting for that in the outbox)
     */
    private static boolean share(Minecraft client, Drop drop, Value value, boolean lootshare, boolean dye) {
        RareLootCategory cfg = cfg();
        // The template of the tier reached, so that a 50M find sounds different from a 1M find
        Tier reached = value == null ? null : tierFor(value.coins());
        String template = reached == null ? cfg.shareTemplate : cfg.shareTemplateFor(reached.number());
        String message = shareText(drop, value, lootshare, template, cfg.shareMagicFind, cfg.shareValue);

        Channels channels = shareChannels(cfg, value, dye);
        String blocked = channels.reason();
        if (blocked == null && (message == null || message.isBlank())) {
            blocked = "template produced an empty line";
        }
        if (blocked != null) {
            note("  not shared: " + blocked);
            return false;
        }

        ClientPacketListener connection = client.getConnection();
        if (connection == null) {
            note("  not shared: no connection");
            return false;
        }

        boolean sent = false;
        if (channels.party()) {
            if (!PartyChat.allowed()) {
                note("  not shared to party: Hypixel says you are in no party");
            } else {
                note("  sharing to party: " + message);
                sent |= send(connection, "pc " + message);
            }
        }
        if (channels.guild()) {
            note("  sharing to guild: " + message);
            sent |= send(connection, "gc " + message);
        }
        return sent;
    }

    /**
     * Sends a line to a chat - immediately if the pause since the last one is over and nothing is waiting, otherwise into the outbox.
     *
     * @return false if the outbox is full and the line was therefore discarded
     */
    private static boolean send(ClientPacketListener connection, String command) {
        long now = System.currentTimeMillis();
        if (outbox.isEmpty() && now - lastSentAt >= SEND_GAP_MILLIS) {
            connection.sendCommand(command);
            lastSentAt = now;
            return true;
        }
        if (outbox.size() >= OUTBOX_MAX) {
            note("  not shared: " + outbox.size() + " lines are already waiting to be sent");
            return false;
        }
        outbox.add(command);
        note("  waiting to be sent (" + outbox.size() + " in line): " + command);
        return true;
    }

    /** At most one waiting line per tick, and only after the pause */
    private static void drainOutbox(Minecraft client) {
        if (outbox.isEmpty()) return;
        ClientPacketListener connection = client.getConnection();
        if (connection == null) {
            outbox.clear();
            return;
        }
        long now = System.currentTimeMillis();
        if (now - lastSentAt < SEND_GAP_MILLIS) return;
        connection.sendCommand(outbox.poll());
        lastSentAt = now;
    }

    /** Which chat a find goes to - and, if to none, why not */
    record Channels(boolean party, boolean guild, String reason) {
    }

    /**
     * Which chats get this find.
     *
     * Every chat decides for itself. For drops each has its own threshold: party from
     * ten million and guild from thirty-five means that a find of twelve only goes to
     * the party and one of forty to both. Dyes have no threshold - their value
     * says little, a Tentacle Dye is in no auction today -, but instead two own
     * switches that are independent of those of the drops.
     */
    static Channels shareChannels(RareLootCategory cfg, Value value, boolean dye) {
        if (dye) {
            if (!cfg.dyeShareParty && !cfg.dyeShareGuild) return new Channels(false, false, "no dye channel chosen");
            return new Channels(cfg.dyeShareParty, cfg.dyeShareGuild, null);
        }
        if (!cfg.shareParty && !cfg.shareGuild) return new Channels(false, false, "no channel chosen");

        boolean party = cfg.shareParty && reaches(value, cfg.shareThreshold);
        boolean guild = cfg.shareGuild && reaches(value, guildThreshold(cfg));
        if (!party && !guild) {
            return new Channels(false, false, value == null && (parseThreshold(cfg.shareThreshold) > 0
                    || parseThreshold(guildThreshold(cfg)) > 0)
                    ? "no price known"
                    : "below the threshold of every chosen chat");
        }
        return new Channels(party, guild, null);
    }

    /** The threshold of the guild: its own field, and only if that is empty, the general one */
    static String guildThreshold(RareLootCategory cfg) {
        String own = cfg.shareGuildThreshold;
        return own == null || own.isBlank() ? cfg.shareThreshold : own;
    }

    private static double parseThreshold(String text) {
        return ItemValue.parseAmount(text);
    }

    /** Does the find reach this threshold? Zero means: everything, even without a known price */
    private static boolean reaches(Value value, String threshold) {
        double schwelle = parseThreshold(threshold);
        if (schwelle <= 0) return true;
        return value != null && value.coins() >= schwelle;
    }

    /**
     * Why this message does not go into the chats - or null if it may.
     *
     * Separated from sending, so that the decision can be verified without a running game.
     * A dye goes past the threshold: it often has no price at all, so it would get over
     * no threshold - and precisely it is the find one tells about. The channels
     * still apply, without a target nothing is sent.
     */
    static String shareBlocked(RareLootCategory cfg, Value value, boolean dye, String message) {
        String reason = shareChannels(cfg, value, dye).reason();
        if (reason != null) return reason;
        if (message == null || message.isBlank()) return "template produced an empty line";
        return null;
    }

    /**
     * The message following a template.
     *
     * Placeholders: {prefix} becomes "RARE DROP!" or "LOOTSHARE DROP!", {item} the find
     * with quantity, {name} only the name, {amount} only the number, {mf} the
     * Magic Find addition in parentheses, {value} the value in parentheses, {coins} the
     * bare amount. What is switched off or unknown becomes empty - and the
     * gap is closed so that no double spaces remain.
     */
    static String shareText(Drop drop, Value value, boolean lootshare, String template,
                            boolean withMagicFind, boolean withValue) {
        String pattern = template == null || template.isBlank() ? DEFAULT_SHARE_TEMPLATE : template;
        String mf = withMagicFind && drop.context() != null && !drop.context().isBlank()
                ? "(" + drop.context() + ")" : "";
        String coins = withValue && value != null ? ItemValue.format(value.coins()) : "";
        String worth = coins.isEmpty() ? "" : "(+" + coins + " coins)";

        String out = pattern
                .replace("{prefix}", lootshare ? "LOOTSHARE DROP!" : "RARE DROP!")
                .replace("{item}", headline(drop))
                .replace("{name}", drop.displayName())
                .replace("{amount}", String.valueOf(drop.amount()))
                .replace("{mf}", mf)
                .replace("{value}", worth)
                .replace("{coins}", coins);
        return MULTI_SPACE.matcher(out).replaceAll(" ").trim();
    }

    /** Into the log and into memory - both, so that the report says something even without the log */
    private static void note(String text) {
        ShokiMod.LOGGER.info("[RareLoot] {}", text);
        synchronized (events) {
            events.addLast(LocalDateTime.now().format(CLOCK) + " " + text);
            while (events.size() > REMEMBERED_EVENTS) events.removeFirst();
        }
    }

    /**
     * The diagnostics button: writes everything worth knowing next to latest.log and opens the folder.
     *
     * Version, location, settings, state of the three lists and the latest
     * decisions. A file that one can simply send on - the tester
     * does not have to search for anything or type anything off.
     */
    public static void writeDiagnostics() {
        Path logs = FabricLoader.getInstance().getGameDir().resolve("logs");
        Path file = logs.resolve(DIAGNOSTICS_FILE);
        String report = buildReport(logs);

        try {
            Files.createDirectories(logs);
            Files.writeString(file, report, StandardCharsets.UTF_8);
            ShokiMod.LOGGER.info("[RareLoot] diagnostics written to {}", file);
        } catch (IOException e) {
            ShokiMod.LOGGER.warn("[RareLoot] could not write diagnostics: {}", e.toString());
        }

        Minecraft client = Minecraft.getInstance();
        if (client.player != null) {
            client.player.sendSystemMessage(Component.literal("§6[ShokiMod] §eDiagnostics written to §f" + file));
        }
        com.mojang.blaze3d.Blaze3D.openPath(logs);
    }

    private static String buildReport(Path logs) {
        RareLootCategory cfg = cfg();
        StringBuilder out = new StringBuilder();
        String version = FabricLoader.getInstance().getModContainer("shokimod")
                .map(container -> container.getMetadata().getVersion().getFriendlyString())
                .orElse("unknown");

        out.append("ShokiMod ").append(version).append(" - Rare Loot diagnostics\n");
        out.append("written ").append(LocalDateTime.now()).append('\n');
        out.append("send this file together with ").append(logs.resolve("latest.log")).append("\n\n");

        out.append("[location]\n");
        out.append("skyblock=").append(GameState.Server.isSkyblock())
                .append(" area=").append(GameState.Server.map)
                .append(" server=").append(GameState.Server.id).append("\n\n");

        out.append("[settings]\n");
        out.append("enabled=").append(cfg.enabled)
                .append(" shardPrice=").append(cfg.shardPriceMode)
                .append(" bazaarPrice=").append(cfg.bazaarPriceMode)
                .append(" alertVolume=").append(AlertVolume.factor()).append('\n');
        out.append("tier1Design=").append(cfg.tier1Design)
                .append(" tier2Design=").append(cfg.tier2Design)
                .append(" tier3Design=").append(cfg.tier3Design).append("\n\n");

        out.append("[guild]\n").append(GuildEvents.status()).append("\n\n");

        out.append("[collections]\n").append(CollectionData.status()).append("\n\n");

        out.append("[banners]\n");
        List<BannerDesign> designs = ModConfig.INSTANCE.chat.banner.designs;
        if (designs == null || designs.isEmpty()) out.append("(none)\n");
        else for (BannerDesign d : designs) {
            out.append(d.name).append(": colour=").append(d.colour == null || d.colour.isBlank() ? "tier" : d.colour)
                    .append(" anchor=").append(d.anchor).append(" bg=").append(d.background)
                    .append(" x=").append(d.x).append(" y=").append(d.y).append(" scale=").append(d.scale).append('\n');
        }
        for (Tier tier : cfg.tiers()) {
            out.append("tier").append(tier.number())
                    .append(": enabled=").append(tier.enabled())
                    .append(" threshold=").append(tier.threshold())
                    .append(" (=").append((long) ItemValue.parseAmount(tier.threshold())).append(")")
                    .append(" banner=").append(tier.banner())
                    .append(" banner=").append(tier.design())
                    .append(" toast=").append(tier.toast())
                    .append(" chat=").append(tier.chat())
                    .append(" sound=").append(tier.sound()).append('\n');
        }
        out.append("share: enabled=").append(cfg.shareEnabled)
                .append(" inventory=").append(cfg.shareInventory)
                .append(" party=").append(cfg.shareParty)
                .append(" guild=").append(cfg.shareGuild)
                .append(" party-from=").append(cfg.shareThreshold)
                .append(" (=").append((long) ItemValue.parseAmount(cfg.shareThreshold)).append(")")
                .append(" guild-from=").append(guildThreshold(cfg))
                .append(" (=").append((long) ItemValue.parseAmount(guildThreshold(cfg))).append(")")
                .append(" dyes=").append(cfg.dyeShare)
                .append(" dye-party=").append(cfg.dyeShareParty)
                .append(" dye-guild=").append(cfg.dyeShareGuild)
                .append(" mf=").append(cfg.shareMagicFind)
                .append(" value=").append(cfg.shareValue)
                .append(" template=\"").append(cfg.shareTemplate).append("\"")
                .append(" tier1=\"").append(cfg.shareTemplate1).append("\"")
                .append(" tier2=\"").append(cfg.shareTemplate2).append("\"")
                .append(" tier3=\"").append(cfg.shareTemplate3).append("\"\n\n");

        out.append("[performance]\n")
           .append(com.shokiteufel.shokimod.scanner.PerformanceState.status()).append("\n\n");

        out.append("[pets]\n")
           .append(com.shokiteufel.shokimod.scanner.PetState.status()).append("\n")
           .append(com.shokiteufel.shokimod.util.PetProfitData.status()).append("\n\n");

        out.append("[shards]\n")
           .append(com.shokiteufel.shokimod.scanner.ShardStock.status()).append("\n")
           .append("  in the box: ")
           .append(com.shokiteufel.shokimod.scanner.ShardStock.amounts()).append("\n  ")
           .append("  one slot: ")
           .append(com.shokiteufel.shokimod.scanner.ShardStock.sample()).append("\n  ")
           .append("  first entries: ")
           .append(com.shokiteufel.shokimod.scanner.ShardStock.sample(8)).append("\n")
           .append(com.shokiteufel.shokimod.util.BazaarLive.status()).append("\n")
           .append(com.shokiteufel.shokimod.util.CraftProfitData.status()).append("\n")
           .append(com.shokiteufel.shokimod.util.ShardProfitData.status()).append("\n\n");

        out.append("[price lists]\n");
        for (String line : ItemValue.statusLines()) out.append(line).append('\n');
        out.append('\n');

        out.append("[recent decisions, oldest first]\n");
        synchronized (events) {
            if (events.isEmpty()) out.append("(none since start)\n");
            for (String event : events) out.append(event).append('\n');
        }
        return out.toString();
    }
}
