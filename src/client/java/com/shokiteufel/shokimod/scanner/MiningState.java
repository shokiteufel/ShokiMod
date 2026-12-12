package com.shokiteufel.shokimod.scanner;

import com.shokiteufel.shokimod.data.GameState;
import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.data.ModConstants;
import com.shokiteufel.shokimod.ShokiMod;
import com.shokiteufel.shokimod.render.DropBanner;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * What counts in the mines: commissions, the pickaxe ability and the Sky Mall buff.
 *
 * This is what the section in the tab list looks like (measured in the Glacite Mineshafts):
 *
 * <pre>
 * Commissions:
 *  Mineshaft Explorer: 0%
 *  Scrap Collector: 0%
 * Pickaxe Ability:
 *  Pickobulus: 26s
 * </pre>
 *
 * Two things about it are important. First, "Pickaxe Ability:" is a heading and
 * not the value itself - name and cooldown are together in the line below.
 * Second, it is deliberately no longer checked which island the player is on:
 * Hypixel renames islands and adds new ones, the heading on the other hand is stable. If
 * "Commissions:" is in the list, you are somewhere with commissions.
 *
 * The Sky Mall buff does not come from the tab but from the chat line with which Hypixel
 * announces it at the start of the day.
 */
public final class MiningState {

    /** Headings of the two sections */
    private static final Pattern COMMISSION_HEADER =
            Pattern.compile("^Commissions?:?$", Pattern.CASE_INSENSITIVE);
    private static final Pattern ABILITY_HEADER =
            Pattern.compile("^(?:Pickaxe )?Ability:?$", Pattern.CASE_INSENSITIVE);

    /** "Mineshaft Explorer: 0%" or "Scrap Collector: DONE" */
    private static final Pattern COMMISSION_LINE = Pattern.compile(
            "^(?<name>[^:]{3,40}):\\s*(?<progress>DONE|\\d{1,3}(?:[.,]\\d+)?\\s*%)$",
            Pattern.CASE_INSENSITIVE);

    /**
     * The line below "Pickaxe Ability:": "Pickobulus: 26s".
     *
     * The cooldown is optional - if the ability is ready, depending on the situation there is
     * nothing there or a word like READY.
     */
    private static final Pattern ABILITY_LINE = Pattern.compile(
            "^(?<name>[A-Za-z][A-Za-z '-]{2,30})(?::\\s*(?<cooldown>.{1,20}))?$");

    /**
     * Heading and lines of the frozen corpses - these only exist in Mineshafts.
     *
     * <pre>
     * Frozen Corpses:
     *  Lapis: NOT LOOTED
     *  Umber: NOT LOOTED
     * </pre>
     *
     * The same type occurs several times, which is why they are counted instead of listed.
     */
    private static final Pattern CORPSE_HEADER =
            Pattern.compile("^Frozen Corpses?:?$", Pattern.CASE_INSENSITIVE);
    private static final Pattern CORPSE_LINE = Pattern.compile(
            "^(?<type>Lapis|Umber|Tungsten|Vanguard) *: *(?<state>.+)$", Pattern.CASE_INSENSITIVE);

    /** Parts of a duration: "1m 20s" consists of two of them */
    private static final Pattern DURATION = Pattern.compile("(?<value>[0-9]{1,4}) *(?<unit>[hms])");

    /** What a player has written is not an announcement */
    private static final Pattern PLAYER_LINE = Pattern.compile(
            "^(?:[A-Za-z-]+ > )?(?:\\[[^\\]]{1,20}\\] )*[A-Za-z0-9_]{3,16}: ");

    /**
     * The Sky Mall buffs, recognised by Hypixel's wording - the same text passages by which
     * SkyHanni identifies them too.
     */
    private static final List<SkyMall> SKY_MALL = List.of(
            new SkyMall("more Powder while mining", "+15% Powder"),
            new SkyMall("Pickaxe Ability cooldown", "-20% Ability cooldown"),
            new SkyMall("Golden and Diamond Goblin", "10x Goblin chance"),
            new SkyMall("Titanium drops", "5x Titanium"));

    /**
     * "Gain +100 Mining Speed" - Hypixel's wording for the two stat buffs.
     *
     * The buff is not announced bare, however, but with an introduction:
     *
     *     New day! Your Sky Mall buff changed!
     *     New buff: Gain +100☘ Mining Speed.
     *
     * A pattern that required "Gain" at the start of the line never found that. Affected were
     * only the two stat buffs - the other four are recognised by the mod from a
     * text passage in the middle of the sentence and therefore always worked. That was exactly why
     * yesterday's buff stayed in the box.
     *
     * Now both are allowed: "Gain" at the start of the line or after "New buff:".
     * Read as multiline, because Hypixel sometimes sends the announcement as one
     * message, sometimes as two. The protection against guild chat remains: a "just got
     * 200 Mining Speed lol" carries neither of the two in front of it - and PLAYER_LINE filters out
     * lines with a player name beforehand anyway.
     */
    private static final Pattern SKY_MALL_STAT = Pattern.compile(
            "^(?:.*New buff: )?Gain [+]?(?<amount>[0-9]{1,4})[^A-Za-z0-9]{0,4} *Mining +(?<stat>Speed|Fortune)",
            Pattern.CASE_INSENSITIVE | Pattern.MULTILINE);

    /**
     * Hypixel's pickaxe abilities.
     *
     * Needed only for the case that the line carries no cooldown - then the
     * colon is missing, and without this list any random word below the heading would
     * pass as an ability. That is exactly how "Goblin" once ended up in the HUD.
     */
    private static final List<String> ABILITIES = List.of(
            "mining speed boost", "pickobulus", "vein seeker", "maniac miner",
            "anomalous desire", "sheer force", "gemstone infusion", "hazardous miner");

    private record SkyMall(String needle, String label) {
    }

    /**
     * When the ability is ready again. 0 means: nothing known.
     *
     * It is calculated against a fixed point in time, not against a tracked
     * remaining value - this way the number drops evenly, even if the tab list only updates every few
     * seconds. The contest counter does the same.
     */
    private static final int READY_ALERT_COLOUR = 0x55FFFF;
    /**
     * The banner comes half a second after readiness.
     *
     * Right at the moment of switching it gets lost while looking at the number; with the
     * short gap it stands out.
     */
    private static final long READY_ALERT_DELAY_MILLIS = 500L;

    /**
     * In the Mineshaft the ability is always ready on entering: Hypixel resets the cooldown. This readiness
     * says nothing, so it is neither shown nor announced - until the ability has been used there once. From then on
     * a real cooldown is running, and it applies as everywhere: number, "Ready" and banner.
     *
     * A "Ready" that comes more than this much before the expected end is a reset and not an expiry. If it happens shortly
     * after entering a world, it is not announced, even if the area in the tab list has not caught up yet.
     */
    private static final long RESET_EARLY_MILLIS = 3_000L;
    private static final long JOIN_WINDOW_MILLIS = 20_000L;
    private static long joinedAt = 0L;
    /**
     * Use in the Mineshaft: a cooldown showing in the first seconds after entering is still the rest from
     * outside, after that (and if it does not simply keep running) it is a use.
     */
    private static final long ENTRY_SETTLE_MILLIS = 3_000L;
    /** How far a number may deviate from the running calculation and still be the same cooldown */
    private static final long SAME_COUNTDOWN_SLACK_SECONDS = 3L;
    /** Whether the ability has already been used in this shaft. Reset with every new world */
    private static boolean usedInShaft = false;

    private static long readyAt = 0L;
    /**
     * What the tab list said last.
     *
     * Between its jumps the source stands still: if it says "26s", it may say so
     * for a whole second. Only at the moment of the jump does it carry new information -
     * then, and only then, is the target time set anew.
     */
    private static long lastStatedSeconds = Long.MIN_VALUE;
    /** Whether the current cycle has already been announced - otherwise the banner would come continuously */
    private static boolean readyAnnounced = true;
    /** When something last came from the tab list - for troubleshooting */
    private static long lastReadAt = 0L;

    private MiningState() {
    }

    private static ModConfig.MiningHudCategory cfg() {
        return ModConfig.INSTANCE.mining.hud;
    }

    /**
     * Is the player somewhere the tab list carries this information?
     *
     * It is judged by the result: if commissions have just been read, the player is there. That works
     * without a list of island names that would have to be updated with every new mine.
     */
    public static boolean onMiningIsland() {
        return System.currentTimeMillis() - lastReadAt < 30_000L;
    }

    /** What was read last, as text - for /shoki tab */
    public static String diagnostics() {
        long ago = lastReadAt == 0L ? -1 : (System.currentTimeMillis() - lastReadAt) / 1000L;
        return "area=" + GameState.Server.map
                + " lastRead=" + (ago < 0 ? "never" : ago + "s ago")
                + " commissions=" + commissions().size()
                + " ability=" + (ability().isBlank() ? "-" : ability())
                + " cooldown=" + (cooldown().isBlank() ? "-" : cooldown())
                + " shaft=" + (inShaft() ? (usedInShaft ? "used" : "fresh") : "no")
                + " skymall=" + (skyMall().isBlank() ? "-" : skyMall());
    }

    /**
     * Evaluate the tab list. Called on every change, so it has to stay cheap.
     */
    public static void processTabList(List<String> lines) {
        List<String> commissions = new ArrayList<>();
        java.util.LinkedHashMap<String, int[]> foundCorpses = new java.util.LinkedHashMap<>();
        String ability = null;
        String cd = null;
        Section section = Section.NONE;

        for (String raw : lines) {
            String line = raw == null ? "" : raw.trim();
            if (line.isEmpty()) {
                section = Section.NONE;
                continue;
            }

            if (COMMISSION_HEADER.matcher(line).matches()) {
                section = Section.COMMISSIONS;
                continue;
            }
            if (ABILITY_HEADER.matcher(line).matches()) {
                section = Section.ABILITY;
                continue;
            }
            if (CORPSE_HEADER.matcher(line).matches()) {
                section = Section.CORPSES;
                continue;
            }

            if (section == Section.COMMISSIONS) {
                Matcher m = COMMISSION_LINE.matcher(line);
                if (m.matches()) {
                    commissions.add(m.group("name").trim() + ": "
                            + m.group("progress").replace(" ", "").toUpperCase(Locale.ROOT));
                }
                // The section only ends at the next heading, not already at
                // the first unrelated line: otherwise a single gap would cut off the remaining
                // commissions with it
                continue;
            }
            if (section == Section.CORPSES) {
                Matcher m = CORPSE_LINE.matcher(line);
                if (m.matches()) {
                    String type = m.group("type");
                    String key = Character.toUpperCase(type.charAt(0))
                            + type.substring(1).toLowerCase(Locale.ROOT);
                    boolean open = m.group("state").toUpperCase(Locale.ROOT).contains("NOT");
                    foundCorpses.merge(key, new int[]{open ? 1 : 0, 1},
                            (a, b) -> new int[]{a[0] + b[0], a[1] + b[1]});
                }
                continue;
            }
            if (section == Section.ABILITY) {
                Matcher m = ABILITY_LINE.matcher(line);
                if (m.matches()) {
                    String name = m.group("name").trim();
                    String time = m.group("cooldown") == null ? null : m.group("cooldown").trim();
                    // Without a cooldown only if the name really is an ability
                    if (time != null || ABILITIES.contains(name.toLowerCase(Locale.ROOT))) {
                        ability = name;
                        cd = time == null ? "Ready" : time;
                    }
                }
                // There is exactly one line below the heading
                section = Section.NONE;
                continue;
            }
        }

        // The corpses only exist in Mineshafts; elsewhere the list stays empty, and then
        // the old state should disappear too instead of staying
        List<Corpse> freshCorpses = new ArrayList<>(foundCorpses.size());
        for (var e : foundCorpses.entrySet()) {
            freshCorpses.add(new Corpse(e.getKey(), e.getValue()[0], e.getValue()[1]));
        }
        corpses = List.copyOf(freshCorpses);
        if (!freshCorpses.isEmpty()) {
            callParty(freshCorpses);
            // Umber and Tungsten need a key: the line for fetching it from the sack
            com.shokiteufel.shokimod.handler.MineshaftKeys.onCorpses(freshCorpses);
        }

        if (commissions.isEmpty() && ability == null && freshCorpses.isEmpty()) return;
        lastReadAt = System.currentTimeMillis();

        boolean changed = false;
        if (!commissions.isEmpty() && !commissions.equals(cfg().lastCommissions)) {
            cfg().lastCommissions = commissions;
            changed = true;
        }
        if (ability != null && !ability.equals(cfg().lastAbility)) {
            cfg().lastAbility = ability;
            changed = true;
        }
        if (cd != null) noteCooldown(cd);
        // The state only survives the island change if it also ends up on disk
        if (changed) ModConfig.INSTANCE.saveNow();
    }

    private enum Section {
        NONE, COMMISSIONS, ABILITY, CORPSES
    }

    /** Per type: how many are still open and how many there are in total */
    public record Corpse(String type, int open, int total) {
    }

    private static List<Corpse> corpses = List.of();
    /**
     * The shaft for which the party has already been called.
     *
     * Every Mineshaft is its own server instance, and its ID is in the
     * tab list. Remembering it is the simplest way to call exactly once per shaft -
     * even if the list runs through a hundred more times afterwards.
     */
    private static String calledFor = "";

    /**
     * The open corpses, filtered by the setting.
     *
     * Vanguard always stays out - the client does not care about it.
     */
    /**
     * All corpses of the shaft, without the display setting.
     *
     * The rule asks what is inside - not what the box should show of it. Whoever
     * only has Lapis displayed still wants to be able to set a rule about
     * Tungsten.
     */
    public static List<Corpse> allCorpses() {
        return List.copyOf(corpses);
    }

    public static List<Corpse> corpses() {
        ModConfig.CorpseFilter filter = ModConfig.INSTANCE.mining.hud.corpses;
        if (filter == ModConfig.CorpseFilter.OFF) return List.of();
        List<Corpse> out = new ArrayList<>(corpses.size());
        for (Corpse c : corpses) {
            String type = c.type().toLowerCase(Locale.ROOT);
            if (type.equals("vanguard")) continue;
            if (filter == ModConfig.CorpseFilter.LAPIS_ONLY && !type.equals("lapis")) continue;
            out.add(c);
        }
        return out;
    }

    /**
     * Tell the party what is in this shaft - once on entering.
     *
     * The call is only made if there are enough Lapis corpses: the other kinds come
     * along with it, but are no reason to message the party.
     */
    private static void callParty(List<Corpse> found) {
        ModConfig.MineshaftCategory cfg = ModConfig.INSTANCE.mining.mineshaft;
        int threshold = cfg.corpseCall.threshold();

        int lapis = 0;
        boolean vanguard = false;
        for (Corpse c : found) {
            if (c.type().equalsIgnoreCase("Lapis")) lapis += c.total();
            if (c.type().equalsIgnoreCase("Vanguard")) vanguard = true;
        }

        // The guild is called independently of the party: a Vanguard shaft is the occasion
        if (vanguard) com.shokiteufel.shokimod.handler.VanguardGuildCall.onVanguardShaft();

        // Two reasons to call the party, and they apply separately: enough Lapis, or a
        // Vanguard in the shaft. The second has no threshold - there is only one
        boolean wegenLapis = threshold > 0 && lapis >= threshold;
        boolean wegenVanguard = cfg.vanguardCall && vanguard;
        if (!wegenLapis && !wegenVanguard) return;

        String shaft = GameState.Server.id;
        if (shaft == null || shaft.isBlank() || shaft.equals(calledFor)) return;

        // Remember first, then send: if sending fails, it should still remain at
        // one attempt per shaft
        calledFor = shaft;

        StringBuilder text = new StringBuilder(wegenVanguard ? "Vanguard in this shaft! " : "Corpses here: ");
        boolean first = true;
        for (Corpse c : found) {
            // Vanguard is only in the line if it is the reason for the call
            if (c.type().equalsIgnoreCase("Vanguard") && !wegenVanguard) continue;
            if (!first) text.append(", ");
            text.append(c.total()).append("x ").append(c.type());
            first = false;
        }

        ClientPacketListener connection = Minecraft.getInstance().getConnection();
        if (connection == null) return;
        ShokiMod.LOGGER.info("[Mining] telling the party: {}", text);
        com.shokiteufel.shokimod.handler.PartyChat.send(connection, text.toString());
    }

    /** Check a chat line for the Sky Mall announcement */
    public static void onChatMessage(String plain) {
        if (plain == null || plain.isBlank()) return;
        // Otherwise anyone talking about Titanium in guild chat would set the buff of the day
        if (PLAYER_LINE.matcher(plain).find()) return;
        for (SkyMall buff : SKY_MALL) {
            if (plain.contains(buff.needle())) {
                remember(buff.label());
                return;
            }
        }
        Matcher stat = SKY_MALL_STAT.matcher(plain);
        if (stat.find()) {
            String name = stat.group("stat");
            remember("+" + stat.group("amount") + " Mining "
                    + Character.toUpperCase(name.charAt(0)) + name.substring(1).toLowerCase(Locale.ROOT));
        }
    }

    private static void remember(String label) {
        if (label.equals(cfg().lastSkyMall)) return;
        cfg().lastSkyMall = label;
        ModConfig.INSTANCE.saveNow();
    }

    public static List<String> commissions() {
        List<String> stored = cfg().lastCommissions;
        return stored == null ? List.of() : stored;
    }

    public static String ability() {
        return cfg().lastAbility == null ? "" : cfg().lastAbility;
    }

    /**
     * Catch the moment in which the ability becomes ready.
     *
     * Called in the tick, not when reading the tab list: the target time elapses
     * locally, the tab list does not need to move for that.
     */
    public static void tick() {
        if (!ModConfig.INSTANCE.mining.hud.readyAlert) return;
        if (readyAnnounced || readyAt <= 0L) return;
        // In the Mineshaft it is always ready on entering - that should not be a banner as long as it has not been used there
        if (readyMeansNothing()) {
            readyAnnounced = true;
            return;
        }
        if (System.currentTimeMillis() < readyAt + READY_ALERT_DELAY_MILLIS) return;

        readyAnnounced = true;
        String name = ability();
        DropBanner.show(ModConfig.INSTANCE.chat.banner.designOrDefault(ModConfig.INSTANCE.mining.hud.readyBannerDesign),
                "Mining Ability Ready!!!", name.isBlank() ? "" : name, "", READY_ALERT_COLOUR, ItemStack.EMPTY);
    }

    /** A server change: when you enter a Mineshaft, Hypixel resets the cooldown (see RESET_EARLY_MILLIS) */
    public static void worldJoined() {
        joinedAt = System.currentTimeMillis();
        usedInShaft = false;
    }

    /**
     * Are you standing in a Glacite Mineshaft? The area comes from the tab list, the shaft from the sidebar.
     *
     * Public because the deployables' time box needs to know it too: the sidebar is only read if a
     * shaft feature is on, the area from the tab list on the other hand always - which is why both count here.
     */
    public static boolean inShaft() {
        return ModConstants.MAP_GLACITE_MINESHAFTS.equals(GameState.Server.map) || MineshaftState.inMineshaft();
    }

    /** In the Mineshaft, before the ability has been used there: readiness is then only the state after entering */
    private static boolean readyMeansNothing() {
        return !usedInShaft && inShaft();
    }

    /** The remaining time, calculated continuously: "26s", "1m 20s" or "Ready" - in a fresh Mineshaft without the "Ready" that says nothing there */
    public static String cooldown() {
        if (readyAt <= 0L) return "";
        long left = (readyAt - System.currentTimeMillis() + 999L) / 1000L;
        if (left <= 0L) return readyMeansNothing() ? "" : "Ready";
        if (left < 60L) return left + "s";
        return (left / 60L) + "m " + (left % 60L) + "s";
    }

    /**
     * Set the target time from what the tab list says.
     *
     * Only when the source jumps - otherwise the time would drift back a bit on every
     * pass, and the display would stand still.
     */
    private static void noteCooldown(String text) {
        long seconds = parseSeconds(text);
        if (seconds < 0L) return;
        if (seconds == lastStatedSeconds) return;
        lastStatedSeconds = seconds;
        long now = System.currentTimeMillis();
        // A cooldown in the Mineshaft that is not simply the one from outside continuing to run: used there
        if (seconds > 0L && inShaft() && now - joinedAt > ENTRY_SETTLE_MILLIS
                && (readyAt <= now || seconds > (readyAt - now) / 1000L + SAME_COUNTDOWN_SLACK_SECONDS)) {
            usedInShaft = true;
        }
        // Ready too early: reset, not expired - in a fresh Mineshaft, or shortly after entering a world
        boolean reset = seconds == 0L && readyAt > now + RESET_EARLY_MILLIS
                && (readyMeansNothing() || now - joinedAt < JOIN_WINDOW_MILLIS);
        readyAt = now + seconds * 1000L;
        // A new cooldown means: the next readiness is worth a message again
        if (seconds > 0L) readyAnnounced = false;
        else if (reset) readyAnnounced = true;
    }

    /** "26s", "1m 20s", "2m" or "Ready" in seconds. -1 if none of them fits */
    private static long parseSeconds(String text) {
        String clean = text.trim().toLowerCase(Locale.ROOT);
        if (clean.isEmpty() || clean.startsWith("ready") || clean.startsWith("available")) return 0L;
        Matcher m = DURATION.matcher(clean);
        long total = -1L;
        while (m.find()) {
            long value = Long.parseLong(m.group("value"));
            String unit = m.group("unit");
            long factor = switch (unit) {
                case "h" -> 3600L;
                case "m" -> 60L;
                default -> 1L;
            };
            total = (total < 0 ? 0 : total) + value * factor;
        }
        return total;
    }

    public static String skyMall() {
        return cfg().lastSkyMall == null ? "" : cfg().lastSkyMall;
    }
}
