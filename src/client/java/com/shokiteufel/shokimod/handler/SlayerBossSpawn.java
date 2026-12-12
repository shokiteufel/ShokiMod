package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.ShokiMod;
import com.shokiteufel.shokimod.data.FeatureGate;
import com.shokiteufel.shokimod.data.GameState;
import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.render.DropBanner;
import com.shokiteufel.shokimod.util.ScoreboardUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.world.item.ItemStack;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Reports that your own slayer boss has appeared.
 *
 * Hypixel writes it into the sidebar: the "Slayer Quest" box first shows the progress
 * ("(2/12) Kills"), and as soon as the boss is there, "Slay the boss!" in the same place. The box
 * is the only hint the client gets - the particles of the spawn are no good for this: SkyHanni
 * only uses them in order to hide them. SkyHanni and Skyblocker read the same line to detect
 * the boss fight.
 *
 * It is reported once, when the line appears - only that the boss is there, not which one: you know
 * which slayer you called. So that nothing comes twice:
 * - Whatever is already there on the first read (world joined, switch turned on) is only the starting state.
 * - A short gap in the sidebar (it is rebuilt line by line) does not count as the end;
 *   only when the line has been missing for one second does the next boss count as new again.
 * - If the sidebar is missing entirely, nothing is concluded.
 */
public final class SlayerBossSpawn {

    private static final String BOSS_LINE = "Slay the boss!";
    /** Reading every five ticks is enough: the banner comes at most a quarter of a second after the line */
    private static final int READ_EVERY_TICKS = 5;
    /** This many reads without the line until the next boss is new again: one second */
    private static final int ABSENT_READS = 4;
    private static final int COLOUR = 0xFF5555;

    private static int ticks = 0;
    /** Has the starting state been read? */
    private static boolean known = false;
    /** May the next spawn be reported? */
    private static boolean armed = false;
    private static int absentReads = 0;
    private static Object lastLevel = null;
    /** For bossPhase: when it was last read and what came out of it */
    private static long phaseReadAt = 0L;
    private static boolean phase = false;
    private static String quest = null;
    private static boolean killsOpen = false;
    private static final Set<String> unreadQuests = new HashSet<>();

    private static final String QUEST_HEADER = "Slayer Quest";
    /** This many lines below the heading belong to the box: boss with tier, progress, one spare */
    private static final int QUEST_BOX_LINES = 3;
    private static final Pattern KILL_COUNT = Pattern.compile("\\d[\\d.,]*[kKmM]?\\s*/\\s*\\d[\\d.,]*[kKmM]?\\)?\\s*(?:Kills|Combat XP)");

    private SlayerBossSpawn() {
    }

    public static void tick(Minecraft client) {
        // Switched off or not in SkyBlock: read nothing, and start over next time
        if (client == null || client.level == null || !FeatureGate.slayerSpawn() || !GameState.Server.isSkyblock()) {
            known = false;
            return;
        }
        // A new world (island switched) is a new starting state
        if (client.level != lastLevel) {
            lastLevel = client.level;
            known = false;
        }
        if (++ticks % READ_EVERY_TICKS != 0) return;

        List<String> lines = ScoreboardUtils.getSidebarLines(client);
        // If the sidebar is not there right now, that is not an answer
        if (lines.isEmpty()) return;

        int at = bossLine(lines);
        boolean present = at >= 0;
        if (!known) {
            known = true;
            armed = !present;
            absentReads = 0;
            return;
        }
        if (present) {
            if (armed) {
                armed = false;
                announce();
            }
            absentReads = 0;
        } else if (++absentReads >= ABSENT_READS) {
            armed = true;
        }
    }

    /**
     * Is the sidebar currently showing "Slay the boss!" - is your own boss there?
     *
     * For marking the boss (EntityHighlightManager): Hypixel no longer writes a "Spawned by" line under the nameplate of
     * your own boss - only "SLAYER BOSS" and the remaining time (as seen on screenshots); the sidebar then says it. Read at
     * most four times per second; if the sidebar is not there right now, the last state applies.
     */
    public static boolean bossPhase(Minecraft client) {
        long now = System.currentTimeMillis();
        if (now - phaseReadAt < 250L) return phase;
        phaseReadAt = now;
        List<String> lines = ScoreboardUtils.getSidebarLines(client);
        if (!lines.isEmpty()) {
            int at = bossLine(lines);
            phase = at >= 0;
            quest = at < 0 ? null : SlayerKillClock.keyAbove(lines.stream().map(ScoreboardUtils::stripColor).toList(), at);
            killsOpen = killsOpen(lines);
            if (!phase && !killsOpen) noteUnreadQuest(lines);
        }
        return phase;
    }

    /** Do mobs for your own slayer quest still need to be killed right now? As {@link #bossPhase} last read the sidebar */
    public static boolean killsOpen(Minecraft client) {
        bossPhase(client);
        return killsOpen;
    }

    /** Pure: does the "Slayer Quest" box contain a count ("38/40 Kills", "(0/4.8k) Combat XP")? Without a quest, with the boss or after the boss there is none there */
    static boolean killsOpen(List<String> lines) {
        for (int i = 0; i < lines.size(); i++) {
            if (!QUEST_HEADER.equals(ScoreboardUtils.stripColor(lines.get(i)).trim())) continue;
            for (int j = i + 1; j <= i + QUEST_BOX_LINES && j < lines.size(); j++) {
                if (KILL_COUNT.matcher(ScoreboardUtils.stripColor(lines.get(j))).find()) return true;
            }
        }
        return false;
    }

    /** For the log: a "Slayer Quest" box without a boss and without an understood count, each wording once - that way a new spelling gets noticed */
    private static void noteUnreadQuest(List<String> lines) {
        for (int i = 0; i + 2 < lines.size(); i++) {
            if (!QUEST_HEADER.equals(ScoreboardUtils.stripColor(lines.get(i)).trim())) continue;
            String state = ScoreboardUtils.stripColor(lines.get(i + 2)).trim();
            if (unreadQuests.size() < 8 && unreadQuests.add(state)) {
                ShokiMod.LOGGER.info("[Slayer] quest box without a kill count: '{}' (no miniboss line)", state);
            }
        }
    }

    /** Boss and tier from the sidebar ("Sven Packmaster V"), as {@link #bossPhase} last read them; null without a boss */
    public static String bossQuest(Minecraft client) {
        bossPhase(client);
        return phase ? quest : null;
    }

    /** The position of the "Slay the boss!" line in the sidebar, or -1 */
    static int bossLine(List<String> lines) {
        for (int i = 0; i < lines.size(); i++) {
            if (BOSS_LINE.equals(ScoreboardUtils.stripColor(lines.get(i)).trim())) return i;
        }
        return -1;
    }

    private static void announce() {
        DropBanner.show(ModConfig.INSTANCE.chat.banner.designOrDefault(ModConfig.INSTANCE.slayer.spawnBannerDesign),
                "Slayer boss spawned!", "", "", COLOUR, ItemStack.EMPTY);
        ShokiMod.LOGGER.info("[Slayer] boss spawned - banner shown");
    }

    /** The test button: once, in the configured design */
    public static void test() {
        announce();
    }
}
