package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.ShokiMod;
import com.shokiteufel.shokimod.data.AreaFilter;
import com.shokiteufel.shokimod.data.GameState;
import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.data.ModConfig.EffectEntry;
import com.shokiteufel.shokimod.render.DropBanner;
import com.shokiteufel.shokimod.scanner.TabListScanner;
import com.shokiteufel.shokimod.util.AlertVolume;
import com.shokiteufel.shokimod.util.CustomSoundPlayer;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Remembers the potions and effects that are not a God Potion, and tells you when one
 * runs out - modeled on SkyHanni's "Non-God Pot Effects" (LGPL-3.0).
 *
 * Reading happens in two ways that SkyHanni also takes: the /effects menu ("Active Effects"),
 * in which "Remaining: 12:34:56" is shown for each effect, and the tab list, which roughly updates the time
 * on every cycle. Every effect that appears in the menu is remembered;
 * what is shown and when there is an alarm is set per effect (/shoki effects). The list there
 * separates what the God Potion grants from everything else (see groups).
 *
 * The time of the end is stored, not the remaining time. Potions only run down while you are in SkyBlock (the user's request of 15.12.; guides say the same of the God Potion), so
 * the time in which this tracker saw nobody in SkyBlock - game closed, another lobby - is added to every end that was still ahead ({@link #afterPause}). On the private island and in a dungeon they stand still as well. Mixins are entries of the same list and follow the same clock.
 */
public final class EffectsTracker {

    private static final Pattern INVENTORY_TITLE = Pattern.compile("^(?:\\(\\d+/\\d+\\) )?Active Effects$");
    private static final Pattern REMAINING = Pattern.compile("^Remaining: (?<time>[\\d:]+)$");
    private static final Pattern TAB_EFFECT = Pattern.compile(
            " *(?<effect>[\\w\\-' ]+ (?<tier>[IVXLC]+)) ?(?:|[: ])+(?<time>[dhms0-9 ]+)");
    private static final Pattern DURATION_PART = Pattern.compile("(\\d+)([Mdhms])");
    private static final Pattern COLOUR_CODE = Pattern.compile("(?i)§[0-9A-FK-OR]");
    private static final String GOD_FILTER = "▶ God Potion Effects";
    private static final String CLEARED = "You cleared all of your active effects!";

    private static final long MENU_GAP_MILLIS = 500L;
    private static long lastMenuLook = 0L;
    private static long lastSecond = 0L;
    private static String lastOddTitle = "";

    /** The advance alarm ("x minutes left") has already come for this effect */
    private static final Set<String> earlyFired = new HashSet<>();
    /** The "has run out" alarm has already come */
    private static final Set<String> expiredFired = new HashSet<>();
    /** When it was last repeated */
    private static final Map<String, Long> lastRepeat = new HashMap<>();

    private EffectsTracker() {
    }

    private static ModConfig.EffectsCategory cfg() {
        return ModConfig.INSTANCE.effects;
    }

    // ------------------------------------------------------------------ Access

    /** All remembered effects that are not hidden, by name */
    public static List<EffectEntry> entries() {
        return sorted(false);
    }

    /** The hidden effects, by name */
    public static List<EffectEntry> hiddenEntries() {
        return sorted(true);
    }

    private static List<EffectEntry> sorted(boolean hidden) {
        List<EffectEntry> out = new ArrayList<>();
        for (EffectEntry e : cfg().list.values()) {
            if (e.hidden == hidden) out.add(e);
        }
        out.sort(Comparator.comparing((EffectEntry e) -> e.name.toLowerCase(Locale.ROOT)));
        return out;
    }

    /** A group of the list: its name and the effects under it */
    public record Group(String name, List<EffectEntry> entries) {
    }

    public static final String NON_GOD_GROUP = "Non-God Potion";
    public static final String GOD_GROUP = "God Potion";

    /**
     * What the God Potion grants, with level - this is how the wiki lists it (hypixelskyblock.minecraft.wiki/w/God_Potion)
     * and this is also what the effects are called in the menu and in the tab list. In lower case, so that a comparison
     * does not depend on the spelling.
     */
    private static final Set<String> GOD_POTION_EFFECTS = Set.of(
            "critical iv", "regeneration ix", "strength viii", "agility iv", "night vision i", "absorption viii",
            "burning iv", "stun iv", "dodge iv", "experience iv", "mana viii", "speed viii", "water breathing vi",
            "alchemy xp boost iii", "combat xp boost iii", "enchanting xp boost iii", "farming xp boost iii",
            "fishing xp boost iii", "foraging xp boost iii", "mining xp boost iii", "rabbit vi", "resistance viii",
            "archery iv", "jump boost iv", "magic find iv", "spirit iv", "spelunker v",
            "adrenaline viii", "fire resistance i", "haste iv", "true resistance iv",
            // Feedback Dec 8: Pet Growth belongs to the God Potion; Pet Luck, which was listed here, no longer exists (see GONE)
            "pet growth iv",
            // The wiki lists Regeneration IX; in the game it also appears as Healing IX (feedback from Cobnick 2026-11-11: same remaining time as Jerry Candy)
            "healing ix");

    /**
     * Effects that the wiki lists without a level: in the game it says "Jerry Candy I", the wiki only writes "Jerry Candy".
     * Here the name alone counts, whatever level follows it.
     */
    private static final Set<String> GOD_POTION_ANY_LEVEL = Set.of("jerry candy");

    /**
     * Does the effect belong to the God Potion? Name and level have to match: a "Speed VI" from an
     * ordinary potion stays with the others, a "Speed VIII" counts towards the God Potion.
     * Exception: effects without a level in the wiki (GOD_POTION_ANY_LEVEL) count at any level.
     */
    public static boolean isGodPotion(String name) {
        if (name == null) return false;
        String n = name.trim().replaceAll("\\s+", " ").toLowerCase(Locale.ROOT);
        return GOD_POTION_EFFECTS.contains(n) || GOD_POTION_ANY_LEVEL.contains(baseOf(n));
    }

    // ------------------------------------------------------------------ The God Potion as one entry

    /**
     * The God Potion is ONE entry since 2.16.21 (user request, 19 December: "take all the effects that are in the God Potion simply as 'Godpot', so that you do not have to switch
     * 33 effects on and off"). Its effects are no longer remembered one by one; their common remaining time in /effects is the time of the potion.
     */
    public static final String GOD_NAME = "God Potion";
    static final String GOD_KEY = "god potion";

    public static boolean isGodEntry(EffectEntry entry) {
        return entry != null && entry.name != null && GOD_KEY.equals(key(entry.name));
    }

    /** The remaining time most of these have in common (to five seconds), or -1 if no two agree: one effect may have been extended by a potion of its own */
    static long commonMillis(List<Long> remaining) {
        Map<Long, Integer> buckets = new HashMap<>();
        long best = -1L;
        int bestCount = 1;
        for (Long ms : remaining) {
            if (ms == null || ms <= 0L) continue;
            long bucket = ms / 5000L;
            int count = buckets.merge(bucket, 1, Integer::sum);
            if (count > bestCount) {
                bestCount = count;
                best = ms;
            }
        }
        return best;
    }

    /**
     * Pure: folds the remembered effects of the God Potion into the one entry. It is in the panel or gives an alert if one of them did; a preset slot that held one of them holds
     * the entry instead. Its end is the one most of them had in common.
     *
     * @return whether anything changed
     */
    static boolean foldGodPotion(Map<String, EffectEntry> list, List<ModConfig.EffectPreset> presets, long now) {
        List<String> old = new ArrayList<>();
        boolean hud = false, alert = false;
        List<Long> ends = new ArrayList<>();
        for (Map.Entry<String, EffectEntry> found : list.entrySet()) {
            EffectEntry e = found.getValue();
            if (isGodEntry(e) || !isGodPotion(e.name)) continue;
            old.add(found.getKey());
            if (!e.hidden) {
                hud |= e.hud;
                alert |= e.alert;
            }
            if (e.expiry > now) ends.add(e.expiry - now);
        }
        if (old.isEmpty()) return false;
        for (String k : old) list.remove(k);
        if (!list.containsKey(GOD_KEY)) {
            EffectEntry god = new EffectEntry();
            god.name = GOD_NAME;
            god.hud = hud;
            god.alert = alert;
            long common = commonMillis(ends);
            god.expiry = common > 0L ? now + common : 0L;
            list.put(GOD_KEY, god);
        }
        for (ModConfig.EffectPreset p : presets) {
            for (List<String> names : List.of(p.hud, p.alert)) {
                if (names.removeAll(old) && !names.contains(GOD_KEY)) names.add(GOD_KEY);
            }
        }
        return true;
    }

    private static boolean godFolded = false;

    /** Once per game start */
    private static void foldGodPotionOnce() {
        if (godFolded) return;
        godFolded = true;
        if (foldGodPotion(cfg().list, cfg().presets, System.currentTimeMillis())) {
            ModConfig.INSTANCE.saveNow();
            ShokiMod.LOGGER.info("[Effects] the effects of the God Potion are one entry now");
        }
    }

    /** The entry of the God Potion; a new one is in the panel and gives an alert, like every newly remembered effect */
    private static EffectEntry godEntry() {
        EffectEntry god = cfg().list.get(GOD_KEY);
        if (god == null) {
            god = new EffectEntry();
            god.name = GOD_NAME;
            cfg().list.put(GOD_KEY, god);
            captureQuiet();
        }
        return god;
    }

    // ------------------------------------------------------------------ Drinking and eating

    /**
     * Something consumed: whose time grows by how much. {@code god}: the God Potion. {@code total}: the line names how long the effect lasts from now, not what was added
     * (the Brine Tonic: "You can now charm ... for 4d!").
     */
    record Consumed(String name, long millis, boolean god, boolean total) {
        Consumed(String name, long millis, boolean god) {
            this(name, millis, god, false);
        }
    }

    /**
     * "SALT! You can now charm Galatea Sea Creatures Shards for 4d!" - the Brine Tonic. From the user's logs (224 lines, 19 December): the time is what is left in total, cut off
     * after its largest unit, also as "46h" and "1M 2d"; two tonics in a row went from "24h" to "47h" and from "46h" to "2d", so one tonic is 24 hours.
     */
    private static final Pattern BRINE_DRUNK = Pattern.compile("^SALT! You can now charm .+ for (?<time>[0-9dhmsM ]+)!");
    /** "SALT! You can now charm Sea Creatures Shards for 3d!" - the Oceandy (the user's screenshot), 12 hours each by its description */
    private static final Pattern OCEANDY_DRUNK = Pattern.compile("^SALT! You can now charm Sea Creatures Shards for (?<time>[0-9dhmsM ]+)!");
    static final String OCEANDY_NAME = "Oceandy";
    static final long OCEANDY_MILLIS = 12L * 3_600_000L;
    static final String BRINE_NAME = "Brine Tonic";
    static final long BRINE_MILLIS = 24L * 3_600_000L;

    /** Pure: the remaining time after a tonic: what was left plus a day, kept inside the range the line allows */
    static long brineLeft(long leftBefore, long shown) {
        return saltLeft(leftBefore, shown, BRINE_MILLIS);
    }

    /** Pure: the same for any salt, which adds its own length */
    static long saltLeft(long leftBefore, long shown, long added) {
        return fitted(Math.max(0L, leftBefore) + added, shown);
    }

    /** "SIP! The God Potion grants you powers for 28h 48m!" - the first word changes (SIP, SLURP, GULP) */
    private static final Pattern GOD_DRUNK = Pattern.compile("^[A-Z]+! The God Potion grants you powers for (?<time>[0-9dhms ]+)!");
    /** "SCHLURP! The Glowing Mush Mixin grants you effects for 86h 24m! ..." and "SCHLURP! The effects of the Wolf Fur Mixin have been extended by 86h 24m! ..." */
    private static final Pattern MIXIN_DRUNK = Pattern.compile(
            "^[A-Z]+! (?:The (?<fresh>.+?) grants you effects for|The effects of the (?<more>.+?) have been extended by) (?<time>[0-9dhms ]+)!");
    /** The gummy bear names no time: it gives Smoldering Polarization I for an hour */
    private static final String GUMMY_EATEN = "You ate a Re-heated Gummy Polar Bear!";
    static final String GUMMY_EFFECT = "Smoldering Polarization I";
    static final long GUMMY_MILLIS = 60L * 60_000L;

    /** Pure: what this chat line says was consumed, or null. The lines are from the user's logs (19 December) */
    static Consumed consumed(String plain) {
        if (plain == null) return null;
        String line = plain.trim();
        if (line.equals(GUMMY_EATEN)) return new Consumed(GUMMY_EFFECT, GUMMY_MILLIS, false);
        Matcher god = GOD_DRUNK.matcher(line);
        if (god.find()) {
            long ms = durationOf(god.group("time"));
            return ms > 0L ? new Consumed(GOD_NAME, ms, true) : null;
        }
        Matcher oceandy = OCEANDY_DRUNK.matcher(line);
        if (oceandy.find()) {
            long ms = durationOf(oceandy.group("time"));
            return ms > 0L ? new Consumed(OCEANDY_NAME, ms, false, true) : null;
        }
        Matcher brine = BRINE_DRUNK.matcher(line);
        if (brine.find()) {
            long ms = durationOf(brine.group("time"));
            return ms > 0L ? new Consumed(BRINE_NAME, ms, false, true) : null;
        }
        Matcher mixin = MIXIN_DRUNK.matcher(line);
        if (mixin.find()) {
            long ms = durationOf(mixin.group("time"));
            String name = mixin.group("fresh") != null ? mixin.group("fresh") : mixin.group("more");
            return ms > 0L ? new Consumed(name.trim(), ms, false) : null;
        }
        return null;
    }

    /** Pure: the new end. A running effect gets the time on top, one that has run out (or is unknown) starts now */
    static long extended(long expiry, long now, long add) {
        return Math.max(expiry, now) + add;
    }

    /** The entry for something consumed: the one with the same name without level and "Mixin", otherwise a new one */
    private static EffectEntry entryFor(Consumed c) {
        if (c.god()) return godEntry();
        String base = baseOf(c.name());
        for (EffectEntry e : cfg().list.values()) {
            if (isGodEntry(e) || !baseOf(e.name).equals(base)) continue;
            // A mixin from the list that nobody has ticked or hidden yet: drunk for the first time, it comes with panel and alert like every new effect
            if (e.seeded && !e.hud && !e.alert && !e.hidden) {
                e.hud = true;
                e.alert = true;
                captureQuiet();
            }
            return e;
        }
        EffectEntry e = new EffectEntry();
        e.name = c.name();
        // A mixin's line names it without its level: the first look at /effects or the tab list gives it the real name (see adoptSeeded)
        e.seeded = !c.name().equals(GUMMY_EFFECT);
        cfg().list.put(key(e.name), e);
        captureQuiet();
        return e;
    }

    private static void consume(Consumed c, long now) {
        EffectEntry entry = entryFor(c);
        entry.expiry = c.total() ? now + saltLeft(entry.expiry - now, c.millis(), c.name().equals(OCEANDY_NAME) ? OCEANDY_MILLIS : BRINE_MILLIS) : extended(entry.expiry, now, c.millis());
        forget(key(entry.name));
        ModConfig.INSTANCE.saveNow();
        ShokiMod.LOGGER.info("[Effects] consumed {}: +{} -> {} left", c.name(), com.shokiteufel.shokimod.render.hud.EffectsHud.format(c.millis()),
                com.shokiteufel.shokimod.render.hud.EffectsHud.format(entry.expiry - now));
    }

    /** The effects in two groups: what the God Potion grants and everything else. An empty group is left out */
    public static List<Group> groups(boolean hidden) {
        return groups(hidden, Tab.ALL);
    }

    /** The tabs of the list. "All" is the list with both groups, the others each show one type */
    public enum Tab {
        ALL("All"),
        MIXINS("Mixins"),
        OTHER("Other"),
        GOD("God Potion");

        public final String label;

        Tab(String label) {
            this.label = label;
        }
    }

    /**
     * The mixins as the wiki lists them (hypixelskyblock.minecraft.wiki/w/Mixins), including the tonics, jars and bottles that it
     * counts among them there, and what SkyHanni treats as a mixin. The /effects menu writes the names with level ("Spider Egg Mixin I"); comparison is
     * without level and without the word "Mixin" (see baseOf), because not every name carries it.
     */
    private static final List<String> MIXINS = List.of(
            "Zombie Brain Mixin", "Spider Egg Mixin", "Wolf Fur Mixin", "End Portal Fumes", "Gabagoey", "Deepterror",
            "Glowing Mush Mixin", "Hot Chocolate Mixin", "Blended Fish Mixin", "Pig Brain Mixin", "Melon Juice Mixin",
            "Hotspot Tonic", "Scatha-in-a-Bottle", "Blizzard in a Bottle", "Celestial Mason Jar");

    private static final Set<String> MIXIN_BASES = new HashSet<>();

    static {
        for (String name : MIXINS) MIXIN_BASES.add(baseOf(name));
    }

    /** Which version of the list above applies: when mixins are added it is counted up, and the new ones are entered once */
    private static final int CATALOGUE_VERSION = 1;

    /** The name without level ("I", "IV") and without the word "Mixin", in lower case: "Spider Egg Mixin I" and "Spider Egg" are the same effect */
    static String baseOf(String name) {
        if (name == null) return "";
        String s = name.toLowerCase(Locale.ROOT).trim().replaceAll("\\s+", " ");
        s = s.replaceAll(" [ivxlc]+$", "");
        s = s.replaceAll(" mixin$", "");
        return s;
    }

    /**
     * Is this a mixin? The list above decides; what it does not know but has "Mixin" in its name or is a jar or a bottle
     * counts too - Hypixel brings out new ones, and they belong in the same tab. The Fiesta Flask is not one: it stands under Other.
     */
    public static boolean isMixin(String name) {
        if (name == null) return false;
        if (MIXIN_BASES.contains(baseOf(name))) return true;
        String n = name.toLowerCase(Locale.ROOT);
        return n.contains("mixin") || n.contains(" jar") || n.contains("in-a-bottle") || n.contains("in a bottle");
    }

    /**
     * Enter the mixins of the list so that they are in the tab before you have drunk them: one entry per mixin, without ticks (neither box
     * nor alarm), with time "?" - until /effects or the tab list names it for the first time. Once per version of the list.
     */
    public static void seedCatalogue() {
        ModConfig.EffectsCategory c = cfg();
        removeGoneOnce(c);
        if (c.catalogueVersion >= CATALOGUE_VERSION) return;

        Set<String> have = new HashSet<>();
        for (EffectEntry e : c.list.values()) have.add(baseOf(e.name));
        int added = 0;
        for (String name : MIXINS) {
            if (have.contains(baseOf(name))) continue;
            EffectEntry e = new EffectEntry();
            e.name = name + " I";
            e.hud = false;
            e.alert = false;
            e.seeded = true;
            c.list.put(key(e.name), e);
            added++;
        }
        c.catalogueVersion = CATALOGUE_VERSION;
        ModConfig.INSTANCE.saveNow();
        ShokiMod.LOGGER.info("[Effects] {} known mixins listed from the start", added);
    }

    /** Effects whose potions no longer exist (without level): whatever of them is still in the list is taken out */
    private static final Set<String> GONE = Set.of("pet luck");

    private static boolean goneRemoved = false;

    /** Once per game start */
    private static void removeGoneOnce(ModConfig.EffectsCategory c) {
        if (goneRemoved) return;
        goneRemoved = true;
        List<String> removed = removeGone(c.list, System.currentTimeMillis());
        if (removed.isEmpty()) return;
        for (ModConfig.EffectPreset p : c.presets) {
            p.hud.removeAll(removed);
            p.alert.removeAll(removed);
        }
        ModConfig.INSTANCE.saveNow();
        ShokiMod.LOGGER.info("[Effects] removed effects that no longer exist: {}", removed);
    }

    /** Pure: takes out the effects from {@link #GONE} that are not currently running, and names their keys */
    static List<String> removeGone(Map<String, EffectEntry> list, long now) {
        List<String> removed = new ArrayList<>();
        for (java.util.Iterator<Map.Entry<String, EffectEntry>> it = list.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<String, EffectEntry> found = it.next();
            EffectEntry e = found.getValue();
            if (!GONE.contains(baseOf(e.name)) || e.expiry > now) continue;
            removed.add(found.getKey());
            it.remove();
        }
        return removed;
    }

    /**
     * The game names an effect that is already in the list as a mixin (never seen before): it gets the real name. Whoever had
     * neither ticked nor hidden it before gets it with box and alarm, like every newly remembered effect.
     */
    private static EffectEntry adoptSeeded(String realName) {
        String base = baseOf(realName);
        for (java.util.Iterator<Map.Entry<String, EffectEntry>> it = cfg().list.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<String, EffectEntry> found = it.next();
            EffectEntry e = found.getValue();
            if (!e.seeded || !baseOf(e.name).equals(base)) continue;
            String oldKey = found.getKey();
            it.remove();
            boolean untouched = !e.hud && !e.alert && !e.hidden;
            e.name = realName;
            e.seeded = false;
            if (untouched) {
                e.hud = true;
                e.alert = true;
            }
            cfg().list.put(key(realName), e);
            // The presets know the effect under the old name; and a newly seen mixin is not ticked in any slot
            renameInPresets(oldKey, key(realName));
            if (untouched) captureQuiet();
            return e;
        }
        return null;
    }

    /** The effects by tab: "All" shows both groups, the others only their type. An empty group is left out */
    public static List<Group> groups(boolean hidden, Tab tab) {
        List<EffectEntry> god = new ArrayList<>();
        List<EffectEntry> mixins = new ArrayList<>();
        List<EffectEntry> other = new ArrayList<>();
        for (EffectEntry e : sorted(hidden)) {
            if (isGodEntry(e) || isGodPotion(e.name)) god.add(e);
            else {
                (isMixin(e.name) ? mixins : other).add(e);
            }
        }
        List<Group> out = new ArrayList<>();
        switch (tab) {
            case MIXINS -> {
                if (!mixins.isEmpty()) out.add(new Group("Mixins", mixins));
            }
            case OTHER -> {
                if (!other.isEmpty()) out.add(new Group("Other effects", other));
            }
            case GOD -> {
                if (!god.isEmpty()) out.add(new Group(GOD_GROUP, god));
            }
            default -> {
                // First the effects this is about: the potions without God Potion
                List<EffectEntry> nonGod = new ArrayList<>(mixins);
                nonGod.addAll(other);
                nonGod.sort(Comparator.comparing((EffectEntry e) -> e.name.toLowerCase(Locale.ROOT)));
                if (!nonGod.isEmpty()) out.add(new Group(NON_GOD_GROUP, nonGod));
                if (!god.isEmpty()) out.add(new Group(GOD_GROUP, god));
            }
        }
        return out;
    }

    /** How many effects are in a tab */
    public static int count(boolean hidden, Tab tab) {
        int n = 0;
        for (Group g : groups(hidden, tab)) n += g.entries().size();
        return n;
    }

    /** How much longer the effect runs, in milliseconds - negative if it has run out; null if unknown */
    public static Long remaining(EffectEntry entry) {
        return entry.expiry <= 0L ? null : entry.expiry - System.currentTimeMillis();
    }

    /** The areas (maps) of an effect, always present - for editing in the picker */
    public static List<String> areasOf(EffectEntry entry) {
        if (entry.areas == null) entry.areas = new ArrayList<>();
        return entry.areas;
    }

    /**
     * May the effect be in the box on the map you are currently on?
     *
     * Without a selection, everywhere. With a selection, only there, and if the map is not yet known, nowhere - as for the
     * boxes in the HUD editor. The alarm does not ask this: a map choice moves what you see, not what you are warned about.
     */
    public static boolean showsHere(EffectEntry entry) {
        Boolean chosen = AreaFilter.allows(entry.areas, GameState.Server.map);
        return chosen == null || chosen;
    }

    public static void remove(EffectEntry entry) {
        cfg().list.remove(key(entry.name));
        forget(key(entry.name));
        ModConfig.INSTANCE.saveNow();
    }

    /**
     * Hides an effect: gone from list and box, no more alarm. The entry stays so that
     * /effects does not remember it again as new - removing alone brought it back the next time
     * it was opened.
     */
    public static void hide(EffectEntry entry) {
        hideQuietly(entry);
        captureQuiet();
        ModConfig.INSTANCE.saveNow();
    }

    private static void hideQuietly(EffectEntry entry) {
        entry.hidden = true;
        entry.hud = false;
        entry.alert = false;
        forget(key(entry.name));
    }

    /** Brings back a hidden effect. HUD and alarm stay off until you tick them again */
    public static void unhide(EffectEntry entry) {
        entry.hidden = false;
        captureQuiet();
        ModConfig.INSTANCE.saveNow();
    }

    /**
     * Hides everything that is neither in the box nor gives an alarm - that is, everything you have never
     * picked. Meant for the case that /effects has remembered a long list all at once.
     *
     * @return how many were hidden
     */
    public static int hideUnused() {
        int hidden = 0;
        for (EffectEntry e : cfg().list.values()) {
            if (e.hidden || e.hud || e.alert) continue;
            hideQuietly(e);
            hidden++;
        }
        if (hidden > 0) {
            captureQuiet();
            ModConfig.INSTANCE.saveNow();
        }
        return hidden;
    }

    public static void toggleHud(EffectEntry entry) {
        entry.hud = !entry.hud;
        captureQuiet();
        ModConfig.INSTANCE.saveNow();
    }

    public static void toggleAlert(EffectEntry entry) {
        entry.alert = !entry.alert;
        forget(key(entry.name));
        captureQuiet();
        ModConfig.INSTANCE.saveNow();
    }

    // ------------------------------------------------------------------ Presets

    /** This many slots exist from the start */
    public static final int PRESET_SLOTS = 5;
    /** This many there are at most - more do not fit into the column on the left of the window */
    public static final int PRESET_MAX = 8;
    public static final int PRESET_NAME_MAX = 14;

    /**
     * The preset slots, at least five. The first time, the current state becomes the first slot: whoever has already set ticks
     * does not lose them.
     */
    public static List<ModConfig.EffectPreset> presets() {
        ModConfig.EffectsCategory c = cfg();
        boolean first = c.presets.isEmpty();
        while (c.presets.size() < PRESET_SLOTS) {
            ModConfig.EffectPreset p = new ModConfig.EffectPreset();
            p.name = "Preset " + (c.presets.size() + 1);
            c.presets.add(p);
        }
        c.activePreset = Math.clamp(c.activePreset, 0, c.presets.size() - 1);
        if (first) snapshot(c.presets.get(c.activePreset));
        return c.presets;
    }

    public static int activePreset() {
        presets();
        return cfg().activePreset;
    }

    /** Write the current state (box and alarm per effect) into a slot. Hidden effects belong to no slot */
    private static void snapshot(ModConfig.EffectPreset p) {
        p.hud.clear();
        p.alert.clear();
        for (EffectEntry e : cfg().list.values()) {
            if (e.hidden) continue;
            String k = key(e.name);
            if (e.hud) p.hud.add(k);
            if (e.alert) p.alert.add(k);
        }
        p.used = true;
    }

    /** Ticks or hiding have changed: the selected slot follows. If there are no slots yet, there is nothing to save */
    private static void captureQuiet() {
        ModConfig.EffectsCategory c = cfg();
        if (c.presets.isEmpty()) return;
        snapshot(presets().get(c.activePreset));
    }

    /** Save the selected slot, for example when closing the window */
    public static void captureActive() {
        snapshot(presets().get(cfg().activePreset));
        ModConfig.INSTANCE.saveNow();
    }

    /**
     * Select a different slot: the previous one saves the current state, then the ticks of the new one apply. A slot that has never been
     * used switches everything off at first - whoever wants to see other effects for mining fills it from there.
     */
    public static void selectPreset(int index) {
        List<ModConfig.EffectPreset> slots = presets();
        if (index < 0 || index >= slots.size() || index == cfg().activePreset) return;

        snapshot(slots.get(cfg().activePreset));
        ModConfig.EffectPreset target = slots.get(index);
        cfg().activePreset = index;
        for (EffectEntry e : cfg().list.values()) {
            if (e.hidden) continue;
            String k = key(e.name);
            boolean hud = target.hud.contains(k);
            boolean alert = target.alert.contains(k);
            // An alarm that is newly switched on may go off again right away
            if (e.alert != alert) forget(k);
            e.hud = hud;
            e.alert = alert;
        }
        target.used = true;
        ModConfig.INSTANCE.saveNow();
        ShokiMod.LOGGER.info("[Effects] preset {} \"{}\" selected: {} in the panel, {} with alert", index + 1, target.name,
                target.hud.size(), target.alert.size());
    }

    /** Create and select another slot. False if there are already as many as fit into the column */
    public static boolean addPreset() {
        List<ModConfig.EffectPreset> slots = presets();
        if (slots.size() >= PRESET_MAX) return false;
        ModConfig.EffectPreset p = new ModConfig.EffectPreset();
        p.name = "Preset " + (slots.size() + 1);
        slots.add(p);
        selectPreset(slots.size() - 1);
        return true;
    }

    /** Change the name of a slot - it is saved when the window is closed (the name is reported continuously while typing) */
    public static void renamePreset(int index, String name) {
        List<ModConfig.EffectPreset> slots = presets();
        if (index < 0 || index >= slots.size()) return;
        String clean = name == null ? "" : name.trim();
        if (clean.length() > PRESET_NAME_MAX) clean = clean.substring(0, PRESET_NAME_MAX);
        slots.get(index).name = clean.isEmpty() ? "Preset " + (index + 1) : clean;
    }

    /** An effect gets a different name (a mixin from the list is seen for the first time): the slots follow it */
    private static void renameInPresets(String from, String to) {
        for (ModConfig.EffectPreset p : cfg().presets) {
            for (List<String> names : List.of(p.hud, p.alert)) {
                int i = names.indexOf(from);
                if (i >= 0) names.set(i, to);
            }
        }
    }

    private static void forget(String key) {
        earlyFired.remove(key);
        expiredFired.remove(key);
        lastRepeat.remove(key);
    }

    /** The end has to slip back by this much for it to count as freshly renewed */
    private static final long REFRESH_MILLIS = 15_000L;

    private static String key(String name) {
        return name.toLowerCase(Locale.ROOT).trim();
    }

    // ------------------------------------------------------------------ Timing

    public static void tick(Minecraft client) {
        if (client == null || client.player == null || client.level == null) return;
        long now = System.currentTimeMillis();
        foldGodPotionOnce();
        if (cfg().enabled) seedCatalogue();

        if (client.gui.screen() instanceof AbstractContainerScreen<?> screen && now - lastMenuLook >= MENU_GAP_MILLIS) {
            lastMenuLook = now;
            // The menu is read even with the feature switched off: whoever opens /effects
            // wants it to be remembered, and switches on the rest afterwards
            readMenu(screen, now);
        }
        if (!cfg().enabled) return;

        if (now - lastSecond < 1000L) return;
        lastSecond = now;
        if (!GameState.Server.isSkyblock()) return;
        countOnlineOnly(now);
        readTab(now);
        checkAlerts(now);
    }

    /** A pause shorter than this is a change of island or a short hitch, and the effects ran on through it */
    static final long PAUSE_MILLIS = 30_000L;
    private static final long ONLINE_SAVE_MILLIS = 30_000L;
    private static long onlineSavedAt = 0L;

    /**
     * Pure: the end of an effect after a pause in which nobody was in SkyBlock. The pause is added if the effect was still running when it began; an end that was already past,
     * a pause below {@link #PAUSE_MILLIS}, no remembered time ({@code lastOnline} 0) or a clock that went backwards change nothing.
     */
    static long afterPause(long expiry, long lastOnline, long now) {
        return afterPause(expiry, lastOnline, now, false);
    }

    /**
     * Like {@link #afterPause(long, long, long)}; {@code standing}: the effects stand still right now (the private island - the user, 15.12.: "the effects do not run on on your
     * own island, everywhere else while you are online in SkyBlock; the same for mixins"). Then every bit of time since the last look is added, however short.
     */
    static long afterPause(long expiry, long lastOnline, long now, boolean standing) {
        if (lastOnline <= 0L || expiry <= lastOnline) return expiry;
        long pause = now - lastOnline;
        if (pause <= 0L) return expiry;
        return !standing && pause < PAUSE_MILLIS ? expiry : expiry + pause;
    }

    /** Once per second in SkyBlock: pushes the ends back by a pause that has just ended, and remembers that you are there now */
    private static void countOnlineOnly(long now) {
        ModConfig.EffectsCategory c = cfg();
        long last = c.lastOnlineAt;
        c.lastOnlineAt = now;
        // The private island, and a dungeon (the user, 15.12.: "in the dungeon mixins and the God Potion do not run down either, just tested")
        boolean standing = "Private Island".equals(GameState.Server.map)
                || HidePlayers.detectDungeon(TabListScanner.lastLines(), com.shokiteufel.shokimod.util.ScoreboardUtils.getSidebarLines(Minecraft.getInstance()));
        boolean paused = last > 0L && now - last >= PAUSE_MILLIS;
        if (paused || standing) {
            for (EffectEntry e : c.list.values()) e.expiry = afterPause(e.expiry, last, now, standing);
        } else {
            // Hypixel: "They will pause if your God Potion expires." - a mixin stands still while the God Potion is known to have run out
            EffectEntry god = c.list.get(GOD_KEY);
            if (god != null && god.expiry > 0L && god.expiry <= last) {
                for (EffectEntry e : c.list.values()) {
                    if (isMixin(e.name)) e.expiry = afterPause(e.expiry, last, now, true);
                }
            }
        }
        if (paused || now - onlineSavedAt >= ONLINE_SAVE_MILLIS) {
            onlineSavedAt = now;
            ModConfig.INSTANCE.saveNow();
        }
    }

    public static void onChatMessage(String plain) {
        if (plain == null) return;
        // Like the menu, also with the feature off: what was drunk is remembered, and whoever switches the panel on later has the times
        Consumed consumed = consumed(plain);
        if (consumed != null) {
            consume(consumed, System.currentTimeMillis());
            return;
        }
        if (!cfg().enabled || !CLEARED.equals(plain.trim())) return;
        for (EffectEntry e : cfg().list.values()) e.expiry = 0L;
        earlyFired.clear();
        expiredFired.clear();
        lastRepeat.clear();
        ModConfig.INSTANCE.saveNow();
    }

    // ------------------------------------------------------------------ Reading

    /** The /effects menu: every effect with "Remaining: ..." is remembered or refreshed */
    private static void readMenu(AbstractContainerScreen<?> screen, long now) {
        String title = clean(screen.getTitle().getString());
        if (!INVENTORY_TITLE.matcher(title).matches()) {
            if (title.toLowerCase(Locale.ROOT).contains("effect") && !title.equals(lastOddTitle)) {
                lastOddTitle = title;
                ShokiMod.LOGGER.info("[Effects] menu title not recognised: '{}'", title);
            }
            return;
        }

        // If the filter shows the God Potion, only its time is read here
        boolean godOnly = false;
        for (Slot slot : screen.getMenu().slots) {
            ItemStack stack = slot.getItem();
            if (stack.isEmpty()) continue;
            if (clean(stack.getHoverName().getString()).equals("Filter")
                    && lore(stack).stream().anyMatch(GOD_FILTER::equals)) {
                godOnly = true;
            }
        }

        boolean changed = false;
        List<Long> godTimes = new ArrayList<>();
        for (Slot slot : screen.getMenu().slots) {
            ItemStack stack = slot.getItem();
            if (stack.isEmpty()) continue;
            Long ms = remainingOf(lore(stack));
            if (ms == null) continue;

            String name = clean(stack.getHoverName().getString());
            if (name.isEmpty()) continue;
            // The effects of the God Potion are one entry: their common time is its time
            if (isGodPotion(name)) {
                godTimes.add(ms);
                continue;
            }
            if (godOnly) continue;
            EffectEntry entry = cfg().list.get(key(name));
            if (entry == null) {
                // A mixin that was already there from the list: it gets the name the game gives it
                entry = adoptSeeded(name);
                if (entry != null) {
                    ShokiMod.LOGGER.info("[Effects] remembered {} - it was listed from the start", name);
                    changed = true;
                }
            }
            if (entry == null) {
                entry = new EffectEntry();
                entry.name = name;
                cfg().list.put(key(name), entry);
                ShokiMod.LOGGER.info("[Effects] remembered {} ({})", name, isGodPotion(name) ? GOD_GROUP : NON_GOD_GROUP);
                changed = true;
            }
            long end = now + ms;
            if (Math.abs(entry.expiry - end) > 2000L) {
                entry.expiry = end;
                forget(key(name));
                changed = true;
            }
        }
        long godMillis = commonMillis(godTimes);
        if (godMillis > 0L) {
            EffectEntry god = godEntry();
            if (Math.abs(god.expiry - (now + godMillis)) > 5000L) {
                god.expiry = now + godMillis;
                forget(GOD_KEY);
                changed = true;
            }
        }
        if (changed) {
            captureQuiet();
            ModConfig.INSTANCE.saveNow();
        }
    }

    /** The tab list: only for effects that are already remembered. The time there is truncated to the last unit */
    private static void readTab(long now) {
        boolean changed = false;
        for (String line : TabListScanner.lastLines()) {
            Matcher m = TAB_EFFECT.matcher(line);
            if (!m.matches()) {
                // The God Potion has no level, so the pattern above does not know it: " God Potion: 1d 4h"
                long god = tabGodMillis(line);
                if (god > 0L) changed |= fitToTab(godEntry(), god, now);
                continue;
            }
            EffectEntry entry = cfg().list.get(key(m.group("effect")));
            // A mixin from the list that appears in the tab list for the first time: from now on with the name from the game
            if (entry == null && isMixin(m.group("effect"))) {
                entry = adoptSeeded(m.group("effect"));
                if (entry != null) changed = true;
            }
            if (entry == null) continue;

            long shown = durationOf(m.group("time"));
            if (shown <= 0L) continue;
            changed |= fitToTab(entry, shown, now);
        }
        if (changed) {
            captureQuiet();
            ModConfig.INSTANCE.saveNow();
        }
    }

    private static final Pattern TAB_GOD = Pattern.compile("^ *God Potion ?:? *(?<time>(?:\\d+[dhms] ?)+)$");

    /** Pure: the time behind "God Potion" in a line of the tab list, or 0 if the line is another one */
    static long tabGodMillis(String line) {
        if (line == null || line.indexOf("God Potion") < 0) return 0L;
        Matcher m = TAB_GOD.matcher(line.trim());
        return m.matches() ? durationOf(m.group("time")) : 0L;
    }

    /**
     * Pure: where the remaining time lands if the tab list shows {@code shown}. The display is cut off after its last unit ("1d 4h" is anything from 28 to just under 29 hours):
     * an estimate inside that range stays, one outside moves to its edge.
     */
    static long fitted(long estimate, long shown) {
        long unit = shown % 60_000L != 0L ? 1000L
                : shown % 3_600_000L != 0L ? 60_000L
                : shown % 86_400_000L != 0L ? 3_600_000L : 86_400_000L;
        long upper = shown + unit;
        return estimate < shown ? shown : estimate >= upper ? upper - 1000L : estimate;
    }

    /** The end of an effect follows what the tab list shows. @return whether it moved */
    private static boolean fitToTab(EffectEntry entry, long shown, long now) {
        long estimate = entry.expiry <= 0L ? 0L : entry.expiry - now;
        long fixed = fitted(estimate, shown);
        if (Math.abs(fixed - estimate) <= 1000L && entry.expiry > 0L) return false;
        long before = entry.expiry;
        entry.expiry = now + fixed;
        // The alarms apply again once the effect has really been renewed. A display
        // that stands still (Smoldering Polarization does not always count down) only pushes
        // the end back second by second - that is not a new effect, and
        // every reset made the alarm go off again every second
        if (before <= 0L || entry.expiry - before > REFRESH_MILLIS) forget(key(entry.name));
        return true;
    }

    /** "Remaining: 105:01:34" from the description, in milliseconds */
    static Long remainingOf(List<String> lore) {
        for (String line : lore) {
            Matcher m = REMAINING.matcher(line.trim());
            if (!m.matches()) continue;
            String[] parts = m.group("time").split(":");
            long total = 0L;
            try {
                if (parts.length == 4) {
                    // days:hours:minutes:seconds
                    total = ((Long.parseLong(parts[0]) * 24L + Long.parseLong(parts[1])) * 60L
                            + Long.parseLong(parts[2])) * 60L + Long.parseLong(parts[3]);
                } else {
                    for (String part : parts) total = total * 60L + Long.parseLong(part);
                }
            } catch (NumberFormatException e) {
                return null;
            }
            return total * 1000L;
        }
        return null;
    }

    /** "1d 2h 3m 4s" in milliseconds, 0 if nothing is recognized */
    static long durationOf(String text) {
        long total = 0L;
        Matcher m = DURATION_PART.matcher(text == null ? "" : text);
        while (m.find()) {
            long n = Long.parseLong(m.group(1));
            total += switch (m.group(2)) {
                // A month in the game's notation ("1M 2d"); thirty days, the tab list corrects the rest
                case "M" -> n * 30L * 86_400_000L;
                case "d" -> n * 86_400_000L;
                case "h" -> n * 3_600_000L;
                case "m" -> n * 60_000L;
                default -> n * 1000L;
            };
        }
        return total;
    }

    private static List<String> lore(ItemStack stack) {
        List<String> out = new ArrayList<>();
        net.minecraft.world.item.component.ItemLore lore =
                stack.get(net.minecraft.core.component.DataComponents.LORE);
        if (lore == null) return out;
        for (Component line : lore.lines()) out.add(clean(line.getString()));
        return out;
    }

    private static String clean(String text) {
        return text == null ? "" : COLOUR_CODE.matcher(text).replaceAll("").trim();
    }

    // ------------------------------------------------------------------ Alarm

    private static void checkAlerts(long now) {
        ModConfig.EffectsCategory c = cfg();
        long early = c.alertMinutes * 60_000L;
        for (EffectEntry e : c.list.values()) {
            if (e.hidden || !e.alert || e.expiry <= 0L) continue;
            String k = key(e.name);
            long left = e.expiry - now;

            if (left > 0L) {
                expiredFired.remove(k);
                lastRepeat.remove(k);
                if (early > 0L && left <= early) {
                    if (earlyFired.add(k)) {
                        fire(e, "Effect running out", minutes(left) + " left", 0xFFAA00,
                                " runs out in " + minutesLong(left) + ".");
                    }
                } else {
                    earlyFired.remove(k);
                }
                continue;
            }

            if (!c.alertOnExpire && !c.repeatExpired) continue;
            if (expiredFired.add(k)) {
                lastRepeat.put(k, now);
                if (c.alertOnExpire) fire(e, "Effect ran out", "renew it", 0xFF5555, " has run out.");
            } else if (c.repeatExpired
                    && now - lastRepeat.getOrDefault(k, 0L) >= Math.max(5, c.repeatSeconds) * 1000L) {
                lastRepeat.put(k, now);
                fire(e, "Effect is still off", "renew it", 0xFF5555, " is still off.");
            }
            earlyFired.add(k);
        }
    }

    /** "5 minutes", "1 minute" - for the chat line */
    private static String minutesLong(long millis) {
        long minutes = Math.max(1L, Math.round(millis / 60_000.0));
        return minutes + (minutes == 1L ? " minute" : " minutes");
    }

    private static String minutes(long millis) {
        long minutes = Math.max(1L, Math.round(millis / 60_000.0));
        return minutes + " min";
    }

    private static void fire(EffectEntry entry, String headline, String detail, int rgb, String chatText) {
        ModConfig.EffectsCategory c = cfg();
        if (c.banner) {
            DropBanner.show(ModConfig.INSTANCE.chat.banner.designOrDefault(c.bannerDesign),
                    headline, entry.name, detail, rgb, ItemStack.EMPTY);
        }
        if (c.chatLine) {
            Minecraft client = Minecraft.getInstance();
            if (client != null && client.player != null) {
                client.player.sendSystemMessage(Component.literal("[ShokiMod] ")
                        .withStyle(ChatFormatting.DARK_AQUA)
                        .append(Component.literal(entry.name).withStyle(ChatFormatting.WHITE))
                        .append(Component.literal(chatText).withStyle(ChatFormatting.YELLOW)));
            }
        }
        String ton = c.sound;
        if (ton != null && !ton.isBlank()) {
            CustomSoundPlayer.play(ton, AlertVolume.factor(), EffectsTracker.class);
        }
        ShokiMod.LOGGER.info("[Effects] {}: {} - {}", entry.name, headline, detail);
    }

    /** The button in the settings: demonstrate once */
    public static void test() {
        EffectEntry probe = new EffectEntry();
        probe.name = "Spelunker V";
        fire(probe, "Effect running out", "5 min left", 0xFFAA00, " runs out in 5 minutes.");
    }
}
