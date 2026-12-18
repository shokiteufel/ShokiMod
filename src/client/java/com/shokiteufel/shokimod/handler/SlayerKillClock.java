package com.shokiteufel.shokimod.handler;

/**
 * The clock of a slayer fight: when the boss appeared, when the quest was accepted and when the boss died. No Minecraft types,
 * the time comes from outside (nanoTime) - that way it can be tested without the game.
 *
 * <p><b>Start</b> of the boss fight: the sidebar shows "Slay the boss!" ({@link #bossSeen}) or the chat reports "SLAYER BOSS! The X
 * spawned!" ({@link #chatSpawn}) - whichever comes first. Both ways are needed: in the recordings of 20/21 Nov the chat line did not come with every quest
 * (28 of 35, 23 of 30), the sidebar always did.
 *
 * <p><b>End</b> - the death of the boss. Hypixel writes several lines for it, and they are not close together. Measured on the three recordings
 * (69 fights, timestamps to the second):
 * <ul>
 *   <li>"Your Slayer Kill gave you ... HP healing" ({@link #killMark}) came in all 69, at the moment of death (in the zombie log: boss nameplate "0/10M" and
 *       this line in the same second). It is the most precise mark, but a perk of the slayer level: whoever does not have it does not see it.</li>
 *   <li>"SLAYER QUEST COMPLETE!" comes 1 to 2 s after the death, and after "COCOONED" only 5 to 7 s after it.</li>
 *   <li>"YOU COCOONED YOUR SLAYER BOSS" came in 20 of the 69 fights: in 15 at the moment of death, but in 5 it came 8 to 9 s before (the boss was only
 *       cocooned and died later). Since 2.16.25 it is the end all the same, as with Skyblocker: the user asked for it, because what follows is only the wait for the cocooned
 *       boss to appear.</li>
 *   <li>"NICE! SLAYER BOSS SLAIN!" did not come in any fight.</li>
 * </ul>
 * Therefore: "COCOONED" ends the fight at once ({@link #deathMessage}). Otherwise the "Slayer Kill" line is the end if it is there, and if it is missing, the completion
 * message ({@link #finished}); a "Slayer Kill" line that nothing follows is counted after {@link #GIVE_UP_NANOS}.
 *
 * <p>The sidebar does not decide the end: a gap in it (it is rebuilt line by line) ends nothing, and its grid (read every five
 * ticks = 0.25 s) had snapped the times to ,00 ,25 ,99 in 2.4.5. It only serves for the start and for discarding: "SLAYER QUEST FAILED!"
 * ({@link #failed}) or a line that is missing for too long ({@link #timeout}) discards the fight.
 *
 * <p><b>Quest</b>: "SLAYER QUEST STARTED!" ({@link #questStarted}) sets the start of the quest. Two times run from there: until the death of the boss
 * ({@code Kill.questNanos}, now only for the log) and - the one that is shown - until the line "SLAYER QUEST COMPLETE!" ({@link #questCompleted}), as with SkyHanni
 * ("Slayer quest took 9s to complete": from {@code SlayerApi.questStartTime} to the event of the completion message). Since 2.5.17 the second one applies, because otherwise the two mods
 * state different values for the same quest (death and completion message are 1 to 2 s apart, after "COCOONED" 5 to 7 s). If the start is missing (the feature was
 * switched on in the middle of the quest), there is no quest time, only the boss time.
 */
public final class SlayerKillClock {

    /**
     * A finished fight: name, time since the boss appeared, time since the quest was accepted (-1 if unknown) and whether the end was the line
     * "Your Slayer Kill ..." (otherwise the first death message)
     */
    public record Kill(String key, long bossNanos, long questNanos, boolean byKillLine) {
    }

    /** The quest is over ("SLAYER QUEST COMPLETE!"): name of the boss (with tier) and the time from acceptance until this line */
    public record QuestDone(String key, long nanos) {
    }

    /** This is how long a death message waits for the "Slayer Kill" line or the completion message; if a line is missing this long, the fight has ended for some other reason */
    static final long GIVE_UP_NANOS = 15_000_000_000L;

    private long bossStart = -1L;
    private String key = null;
    private boolean keyFromSidebar = false;
    private long questStart = -1L;
    /**
     * The start of the quest for the total time of the quest - as with SkyHanni (SlayerApi.questStartTime to the event of the completion message): it runs until the line
     * "SLAYER QUEST COMPLETE!", not until the death of the boss. The death is before that, usually 1 to 2 s, after "COCOONED" 5 to 7 s. Separate from {@link #questStart}, which
     * ends with the fight: the boss time and the time until death do not change because of this.
     */
    private long completeStart = -1L;
    /**
     * When the boss of this quest was cocooned, or -1. Then the quest ends there and not at the completion message: that one only comes when the cocooned boss appears, 5 to 9 s
     * later, and that wait is not part of the fight (the user, 18 December: "YOU COCOONED YOUR SLAYER BOSS" is the finish).
     */
    private long cocoonEnd = -1L;
    /** Name (with tier) of the boss of the last quest, or null as long as no fight has been counted */
    private String lastKey = null;
    /** Since when the line "Slay the boss!" has been missing, or -1 */
    private long lostAt = -1L;
    /** When the line "Your Slayer Kill gave you ..." came, or -1 */
    private long killAt = -1L;
    /** When the first death message came, or -1 */
    private long deathAt = -1L;
    /**
     * The sidebar may only let a fight begin again once the line has been missing at least once. Otherwise the fight would start when the feature
     * is switched on in the middle of a fight (the start would be wrong), and right after the death, as long as the sidebar still shows the line
     * (a phantom fight that would falsify the time of the next one). A chat message "spawned!", on the other hand, is an explicit start.
     */
    private boolean waitAbsent = true;

    /** Is a boss fight currently running? */
    public boolean running() {
        return bossStart >= 0L;
    }

    /**
     * The name of the boss including the tier from the sidebar: the line directly above "Slay the boss!" ("Tarantula Broodfather V"). The times are
     * kept per boss and tier, because a tier 3 and a tier 5 cannot be compared; this way it also applies to every future boss
     * without having to maintain a list.
     *
     * @param lines the lines of the sidebar from top to bottom, without color codes
     * @param at    the position of "Slay the boss!"
     * @return the name, or null if something else is there (the header line "Slayer Quest", nothing)
     */
    public static String keyAbove(java.util.List<String> lines, int at) {
        if (lines == null || at <= 0 || at > lines.size()) {
            return null;
        }
        String above = lines.get(at - 1) == null ? "" : lines.get(at - 1).trim();
        if (above.isEmpty() || above.equalsIgnoreCase("Slayer Quest")) {
            return null;
        }
        return above;
    }

    /** "SLAYER QUEST STARTED!": the quest begins. A still running fight of the previous quest was then none any more */
    public void questStarted(long now) {
        questStart = now;
        completeStart = now;
        cocoonEnd = -1L;
        lastKey = null;
        cancelBoss();
    }

    /**
     * "SLAYER QUEST COMPLETE!": the quest is over. The time runs - as with SkyHanni ("Slayer quest took 9s to complete") - from acceptance until this line,
     * so somewhat longer than until the death of the boss. Call after {@link #finished}/{@link #deathMessage}: only there is it certain which boss it was.
     *
     * @return the time and the name of the boss, or null if no start is known (the feature was switched on in the middle of the quest) or the time does not
     *         count (the line came before the start); afterwards the quest is ticked off - a second call returns null
     */
    public QuestDone questCompleted(long now) {
        long start = completeStart;
        long end = cocoonEnd >= 0L ? cocoonEnd : now;
        String key = lastKey == null || lastKey.isEmpty() ? "Slayer boss" : lastKey;
        completeStart = -1L;
        cocoonEnd = -1L;
        lastKey = null;
        if (start < 0L || end <= start) {
            return null;
        }
        return new QuestDone(key, end - start);
    }

    /**
     * The sidebar shows "Slay the boss!".
     *
     * @param sidebarKey the line before it ("Tarantula Broodfather V": name and tier), or null
     */
    public void bossSeen(String sidebarKey, long now) {
        lostAt = -1L;
        if (bossStart < 0L) {
            if (waitAbsent) {
                return;
            }
            bossStart = now;
        }
        // The sidebar also states the tier; the chat name on its own is only good as long as that is missing
        if (sidebarKey != null && !sidebarKey.isBlank() && !keyFromSidebar) {
            key = sidebarKey.trim();
            keyFromSidebar = true;
        }
    }

    /** "SLAYER BOSS! The X spawned!": the boss is there. If the sidebar came first, its start remains */
    public void chatSpawn(String bossName, long now) {
        waitAbsent = false;
        if (bossStart < 0L) {
            bossStart = now;
            lostAt = -1L;
        }
        if (!keyFromSidebar && bossName != null && !bossName.isBlank()) {
            key = bossName.trim();
        }
    }

    /** The sidebar does not show "Slay the boss!" (any more) */
    public void bossGone(long now) {
        waitAbsent = false;
        if (bossStart >= 0L && lostAt < 0L) {
            lostAt = now;
        }
    }

    /**
     * Called periodically: a fight whose line has been missing too long without a death message is discarded; a fight whose first death message has been waiting too long for the
     * completion message (lobby switch, abort) is counted with what is there.
     *
     * @return the fight if it is counted now, otherwise null
     */
    public Kill timeout(long now) {
        if (bossStart < 0L) {
            return null;
        }
        // A death mark without a completion message (lobby switch, abort): the boss died, the fight counts
        long marked = deathAt >= 0L && killAt >= 0L ? Math.min(deathAt, killAt) : Math.max(deathAt, killAt);
        if (marked >= 0L && now - marked > GIVE_UP_NANOS) {
            return finishAt(killAt >= 0L ? killAt : deathAt, killAt >= 0L);
        }
        if (lostAt >= 0L && now - lostAt > GIVE_UP_NANOS) {
            cancelBoss();
        }
        return null;
    }

    /** "SLAYER QUEST FAILED!": neither boss time nor quest time count */
    public void failed() {
        cancelBoss();
        questStart = -1L;
        completeStart = -1L;
        cocoonEnd = -1L;
        lastKey = null;
    }

    /** New lobby: the boss belongs to the old one, the quest keeps running (its time counts, the session does not) */
    public void lobbyChanged() {
        cancelBoss();
    }

    /**
     * "Your Slayer Kill gave you ... HP healing": the boss has just died. If there was already a death message waiting for this line
     * ("COCOONED"), the fight is counted now, with the time of this line.
     *
     * @return the fight if it is counted now, otherwise null (outside of a fight, or the death message is still to come)
     */
    public Kill killMark(long now) {
        if (bossStart < 0L || killAt >= 0L) {
            return null;
        }
        killAt = now;
        return deathAt >= 0L ? finishAt(killAt, true) : null;
    }

    /**
     * A death message in chat: "YOU COCOONED YOUR SLAYER BOSS" ({@code last} = false: the boss may still be alive afterwards) or "NICE! SLAYER BOSS
     * SLAIN!" and "SLAYER QUEST COMPLETE!" ({@code last} = true: the fight is over).
     *
     * <p>Without the "Slayer Kill" line the first death message counts. A non-final message waits for the line or the final one.
     *
     * @return the fight, or null if no start is known (the feature was switched on in the middle of the fight), the fight is already counted
     *         (the completion message after "Slayer Kill") or it is still waiting for the line
     */
    public Kill deathMessage(long now, boolean last) {
        if (!last) {
            // Cocooned: the fight is over here, for the boss time and for the quest time. Only a "Slayer Kill" line that came just before is the more precise mark
            long end = killAt >= 0L ? killAt : now;
            if (completeStart >= 0L && cocoonEnd < 0L) {
                cocoonEnd = end;
            }
            return bossStart < 0L ? null : finishAt(end, killAt >= 0L);
        }
        if (bossStart < 0L) {
            // Nothing is running: the completion message now only ends the quest (the sidebar still shows the line for a moment)
            if (last) {
                cancelBoss();
                questStart = -1L;
            }
            return null;
        }
        if (deathAt < 0L) {
            deathAt = now;
        }
        return finishAt(killAt >= 0L ? killAt : deathAt, killAt >= 0L);
    }

    /** "SLAYER QUEST COMPLETE!": the final death message */
    public Kill finished(long now) {
        return deathMessage(now, true);
    }

    private Kill finishAt(long end, boolean byKillLine) {
        long start = bossStart;
        String name = key;
        long quest = questStart;
        cancelBoss();
        questStart = -1L;
        if (start < 0L || end <= start) {
            return null;
        }
        long questNanos = quest >= 0L && end > quest ? end - quest : -1L;
        String shownName = name == null || name.isEmpty() ? "Slayer boss" : name;
        // For the total time of the quest: which boss it was (the time itself keeps running until the completion message)
        lastKey = shownName;
        return new Kill(shownName, end - start, questNanos, byKillLine);
    }

    /** Ends the fight (death, failure, new quest, new lobby): the line has to be missing first before a new one begins */
    private void cancelBoss() {
        bossStart = -1L;
        key = null;
        keyFromSidebar = false;
        lostAt = -1L;
        killAt = -1L;
        deathAt = -1L;
        waitAbsent = true;
    }
}
