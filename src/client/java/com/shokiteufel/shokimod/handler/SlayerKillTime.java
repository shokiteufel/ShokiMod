package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.ShokiMod;
import com.shokiteufel.shokimod.data.FeatureGate;
import com.shokiteufel.shokimod.data.GameState;
import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.util.ScoreboardUtils;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Slayer: how long the boss took, into the chat.
 *
 * <p>After every boss come two lines (each can be switched on individually):
 * <ul>
 *   <li>"Boss Kill time": from the appearance of the boss to its death, with the personal rank among all times of this boss
 *       and this tier and "!!NEW PERSONAL BEST!!" for a record. These times stay saved beyond the session.</li>
 *   <li>"Quest Kill time": from accepting the quest to the death of the boss, with the average of this session behind it. The session
 *       starts over as soon as you switch lobbies, so that nothing is carried along for too long.</li>
 * </ul>
 *
 * <p>The clock itself ({@link SlayerKillClock}) and the numbers ({@link SlayerKillStats}) know no Minecraft; here are only the sources
 * (sidebar, chat), the storage and the output. As with SkyHanni and Skyblocker, the sidebar ("Slay the boss!") counts as the start of the
 * fight; the chat ("SLAYER BOSS! The X spawned!") did not come with every quest in the recordings. The end is, if present, the line "Your Slayer
 * Kill gave you ..." (the moment of death), otherwise the first death message in chat as with Skyblocker - see {@link SlayerKillClock}.
 */
public final class SlayerKillTime {

    /**
     * Read the sidebar every tick (50 ms grid, like Skyblocker): with "every five ticks" (0.25 s) the times ended up on ,00 ,25 ,99, because the
     * start came from this grid. The call costs little: SlayerSpawnCost reads the same sidebar every tick anyway.
     */
    private static final int READ_EVERY_TICKS = 1;
    /**
     * The lines come shortly after the completion message: Hypixel writes the "SLAYER QUEST COMPLETE ..." box with several lines for it, and
     * an insert in the middle of it would look wrong. Three quarters of a second later the box is there.
     */
    private static final int OUTPUT_DELAY_TICKS = 15;
    /**
     * If the fight was counted at the "Slayer Kill" line, the box only comes 1 to 7 s later: the lines wait for it (and then stand behind it),
     * but at most this long in case it fails to appear - twelve seconds.
     */
    private static final int WAIT_FOR_BOX_TICKS = 240;

    private static final Pattern QUEST_START = Pattern.compile("^SLAYER QUEST STARTED!");
    /**
     * "Your Slayer Kill gave you 200 HP healing for 10 seconds!": at the moment of death (in all 69 fights of the recordings of 20/21 Nov; in the
     * zombie log in the same second in which the boss nameplate shows "0/10M"). The most precise mark, but a perk of the slayer level: not everyone sees it.
     */
    static final Pattern KILL_PERK = Pattern.compile("^Your Slayer Kill gave you");
    /** "YOU COCOONED YOUR SLAYER BOSS": in 15 of 20 fights at the moment of death, but in 5 it was 8 to 9 s before it - on its own not a reliable end */
    static final Pattern BOSS_COCOON = Pattern.compile("^YOU COCOONED YOUR SLAYER BOSS");
    /** The final death message: 1 to 2 s after the death, after "COCOONED" 5 to 7 s; "SLAIN" did not come in any fight */
    static final Pattern BOSS_FINAL = Pattern.compile("^(?:NICE! SLAYER BOSS SLAIN!|SLAYER QUEST COMPLETE!)");
    /** The end of the quest, as with SkyHanni ({@code SlayerApi.questCompletePattern}): only this line, not "SLAYER BOSS SLAIN!" */
    static final Pattern QUEST_COMPLETE = Pattern.compile("^SLAYER QUEST COMPLETE!");
    static final Pattern QUEST_FAILED = Pattern.compile("^(?:SLAYER QUEST FAILED!|Your Slayer Quest has been cancelled!)");
    /** "SLAYER BOSS! The ☠ Packmaster Soul spawned!" - the symbol in front of it does not exist for every boss */
    static final Pattern BOSS_SPAWN = Pattern.compile("^SLAYER BOSS!\\s+The\\s+(?:\\S{1,2}\\s+)?(.+?)\\s+spawned!");

    private static final SlayerKillClock CLOCK = new SlayerKillClock();
    /** The average of this session, per boss and tier */
    private static final Map<String, SlayerKillStats.Session> SESSION = new HashMap<>();
    private static final List<Component> OUTBOX = new ArrayList<>();

    private static int ticks = 0;
    private static int outboxDelay = 0;
    private static Object lastLevel = null;

    private SlayerKillTime() {
    }

    public static boolean enabled() {
        return FeatureGate.slayerKillTime();
    }

    /** Once per tick: read the sidebar and output the waiting lines */
    public static void tick(Minecraft client) {
        if (client == null || client.level == null || !enabled() || !GameState.Server.isSkyblock()) {
            return;
        }
        flush(client);
        // A new world (island, lobby) is a new session
        if (client.level != lastLevel) {
            if (lastLevel != null) {
                newLobby();
            }
            lastLevel = client.level;
        }
        if (++ticks % READ_EVERY_TICKS != 0) {
            return;
        }
        List<String> lines = ScoreboardUtils.getSidebarLines(client);
        // If the sidebar is not there right now, that is not an answer
        if (lines.isEmpty()) {
            return;
        }
        long now = System.nanoTime();
        int at = SlayerBossSpawn.bossLine(lines);
        if (at >= 0) {
            List<String> plain = new ArrayList<>(lines.size());
            for (String line : lines) {
                plain.add(ScoreboardUtils.stripColor(line));
            }
            CLOCK.bossSeen(SlayerKillClock.keyAbove(plain, at), now);
        } else {
            CLOCK.bossGone(now);
        }
        // A death message that waited in vain for the completion message (lobby switch) still counts
        finish(CLOCK.timeout(now), false);
    }

    /** From the chat: the start of the quest, the appearance of the boss, its death (the "Slayer Kill" line or the death messages), a failure */
    public static void onChatMessage(String plain) {
        if (plain == null || !enabled() || !GameState.Server.isSkyblock()) {
            return;
        }
        String line = plain.trim();
        // All lines that count here start with S (SLAYER ...), N (NICE!) or Y (YOU COCOONED, Your Slayer Quest ...)
        if (line.isEmpty() || "SNY".indexOf(line.charAt(0)) < 0) {
            return;
        }
        long now = System.nanoTime();
        if (QUEST_START.matcher(line).find()) {
            CLOCK.questStarted(now);
            return;
        }
        Matcher spawn = BOSS_SPAWN.matcher(line);
        if (spawn.find()) {
            CLOCK.chatSpawn(spawn.group(1), now);
            return;
        }
        if (QUEST_FAILED.matcher(line).find()) {
            CLOCK.failed();
            return;
        }
        if (KILL_PERK.matcher(line).find()) {
            finish(CLOCK.killMark(now), false);
            return;
        }
        if (BOSS_COCOON.matcher(line).find()) {
            finish(CLOCK.deathMessage(now, false), false);
            return;
        }
        if (BOSS_FINAL.matcher(line).find()) {
            finish(CLOCK.deathMessage(now, true), true);
            // The quest is over: its time runs until this line (as with SkyHanni), after the boss - only there is it certain which one it was
            if (QUEST_COMPLETE.matcher(line).find()) {
                finishQuest(CLOCK.questCompleted(now));
            }
            // The box is there: the waiting lines follow three quarters of a second later
            if (!OUTBOX.isEmpty()) {
                outboxDelay = OUTPUT_DELAY_TICKS;
            }
        }
    }

    /** A lobby switch: the session starts over, the personal times remain */
    public static void newLobby() {
        SESSION.clear();
        CLOCK.lobbyChanged();
        ShokiMod.LOGGER.info("[Slayer] new lobby - the kill time session starts over");
    }

    /**
     * {@code /shoki topslayer}: the three fastest boss times per slayer in chat, only of the highest tier (IV and V for the Vampire). What is read are the saved times of the "Boss Kill time" feature - the
     * command also works if its switch is off by now; without a saved time it says where they come from.
     */
    public static void showTop() {
        Minecraft client = Minecraft.getInstance();
        if (client == null || client.player == null) {
            return;
        }
        List<SlayerKillStats.Top> top = SlayerKillStats.top(records(), SlayerKillStats.TOP_COUNT);
        if (top.isEmpty()) {
            client.player.sendSystemMessage(prefix().append(Component.literal(
                    "No slayer kill times yet. Turn on Slayer > Boss Kill time and kill a boss - every boss gets its own list.").withStyle(ChatFormatting.GRAY)));
            return;
        }
        Locale locale = Locale.getDefault(Locale.Category.FORMAT);
        client.player.sendSystemMessage(prefix().append(Component.literal("Top " + SlayerKillStats.TOP_COUNT + " slayer kill times").withStyle(ChatFormatting.AQUA)));
        for (SlayerKillStats.Top entry : top) {
            MutableComponent line = Component.literal("  " + entry.key() + ": ").withStyle(ChatFormatting.WHITE);
            for (int i = 0; i < entry.best().size(); i++) {
                line.append(Component.literal(i == 0 ? "" : "  ").withStyle(ChatFormatting.GRAY));
                line.append(Component.literal("#" + (i + 1) + " ").withStyle(i == 0 ? ChatFormatting.GOLD : ChatFormatting.GRAY));
                line.append(Component.literal(SlayerKillStats.format(entry.best().get(i), locale)).withStyle(ChatFormatting.GREEN));
            }
            client.player.sendSystemMessage(line);
        }
    }

    /** The reset button: ask first, then delete all personal times */
    public static void askReset() {
        com.shokiteufel.shokimod.gui.ResetConfirm.ask("Slayer kill times",
                "Deletes every personal kill time, so the ranks and the personal bests start from nothing.",
                SlayerKillTime::resetRecords);
    }

    static void resetRecords() {
        records().clear();
        SESSION.clear();
        ModConfig.INSTANCE.saveNow();
    }

    private static Map<String, List<Long>> records() {
        ModConfig.SlayerCategory slayer = ModConfig.INSTANCE.slayer;
        if (slayer.killTimes == null) {
            slayer.killTimes = new LinkedHashMap<>();
        }
        return slayer.killTimes;
    }

    /**
     * @param boxSeen whether the completion message ("SLAYER QUEST COMPLETE!") is already there: then the lines follow right away, otherwise they wait for their box
     */
    private static void finish(SlayerKillClock.Kill kill, boolean boxSeen) {
        // No time: no start known, the fight is still waiting for its line, or it is already counted (the completion message after "Slayer Kill")
        if (kill == null) {
            return;
        }
        long bossMillis = kill.bossNanos() / 1_000_000L;
        // The time from acceptance until death - only for the log; what is shown is the one until the completion message (finishQuest)
        long questToDeathMillis = kill.questNanos() < 0L ? -1L : kill.questNanos() / 1_000_000L;
        if (!SlayerKillStats.plausible(bossMillis)) {
            ShokiMod.LOGGER.info("[Slayer] kill time {} ms of '{}' is out of range - ignored", bossMillis, kill.key());
            return;
        }
        Locale locale = Locale.getDefault(Locale.Category.FORMAT);
        ModConfig.SlayerCategory cfg = ModConfig.INSTANCE.slayer;

        List<Long> times = records().computeIfAbsent(kill.key(), k -> new ArrayList<>());
        SlayerKillStats.Standing standing = SlayerKillStats.record(times, bossMillis);
        ModConfig.INSTANCE.saveNow();
        ShokiMod.LOGGER.info("[Slayer] {}: {} (end: {}; quest accepted to death: {} ms)", kill.key(), SlayerKillStats.bossLine(bossMillis, standing, locale),
                kill.byKillLine() ? "'Your Slayer Kill' line" : "first death message", questToDeathMillis);

        if (cfg.bossKillTime) {
            OUTBOX.add(prefix().append(Component.literal("Boss Kill time: ").withStyle(ChatFormatting.AQUA))
                    .append(Component.literal(SlayerKillStats.format(bossMillis, locale)).withStyle(ChatFormatting.GREEN))
                    .append(standing.best()
                            ? Component.literal("  " + SlayerKillStats.BEST_TEXT).withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD)
                            : Component.empty())
                    .append(Component.literal("  (" + SlayerKillStats.rankText(standing) + ")").withStyle(ChatFormatting.GRAY)));
        }
        outboxDelay = boxSeen ? OUTPUT_DELAY_TICKS : WAIT_FOR_BOX_TICKS;
    }

    /**
     * The time of the whole quest: from acceptance until the line "SLAYER QUEST COMPLETE!" (as with SkyHanni), with the average of the session behind it.
     * If the quest took longer than two minutes, it is shown as "not counted" and does not go into the average.
     *
     * @param done the quest, or null (no start known)
     */
    private static void finishQuest(SlayerKillClock.QuestDone done) {
        if (done == null) {
            return;
        }
        long questMillis = done.nanos() / 1_000_000L;
        Locale locale = Locale.getDefault(Locale.Category.FORMAT);
        SlayerKillStats.Session session = SESSION.computeIfAbsent(done.key(), k -> new SlayerKillStats.Session());
        // A quest over two minutes is "not counted": it appears in chat but does not go into the average
        boolean counted = session.addQuest(questMillis);
        long average = session.average();
        ShokiMod.LOGGER.info("[Slayer] {}: {}", done.key(), SlayerKillStats.questLine(questMillis, average, counted, locale));
        if (!ModConfig.INSTANCE.slayer.questKillTime) {
            return;
        }
        MutableComponent line = prefix().append(Component.literal("Quest Kill time: ").withStyle(ChatFormatting.AQUA))
                .append(Component.literal(SlayerKillStats.format(questMillis, locale)).withStyle(ChatFormatting.GREEN));
        if (!counted) {
            line.append(Component.literal("  (" + SlayerKillStats.NOT_COUNTED_TEXT + ")").withStyle(ChatFormatting.RED));
        }
        if (average >= 0L) {
            line.append(Component.literal("  (Avg. Time this Session: " + SlayerKillStats.format(average, locale) + ")").withStyle(ChatFormatting.GRAY));
        }
        OUTBOX.add(line);
    }

    private static MutableComponent prefix() {
        return Component.literal("[ShokiMod] ").withStyle(ChatFormatting.DARK_AQUA);
    }

    private static void flush(Minecraft client) {
        if (OUTBOX.isEmpty() || --outboxDelay > 0) {
            return;
        }
        if (client.player != null) {
            for (Component line : OUTBOX) {
                client.player.sendSystemMessage(line);
            }
        }
        OUTBOX.clear();
    }
}
