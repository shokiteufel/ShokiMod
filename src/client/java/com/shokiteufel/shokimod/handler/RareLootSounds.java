package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.util.AlertVolume;
import com.shokiteufel.shokimod.util.CustomSoundPlayer;

import java.util.ArrayList;
import java.util.List;

/**
 * The sounds of the Rare Loot alert when they are to play one after another (Rare Loot > Several sounds).
 *
 * A loot bundle or two lines in quick succession trigger several sounds. Here things are first collected for a moment - from a
 * bundle the finds come close together but not at the same instant, and the first should not already be playing while the others are still
 * arriving (the same pause as with the banners) -, then the highest tier comes first and the next only when the running one is over.
 * Whoever joins while a sound is playing queues up and is sorted in: the highest of those waiting is next.
 *
 * The same tier is only queued once: five identical finds from a bundle are not the same sound five times in a row.
 */
final class RareLootSounds {

    /** For this long after the last addition collecting continues before the first sound starts */
    private static final long GATHER_MILLIS = 200L;
    /** Emergency exit: if a sound does not report itself as finished for this long, the queue moves on - otherwise it would be stuck forever */
    private static final long MAX_PLAY_MILLIS = 20_000L;

    private record Entry(String file, String channel, double rank, double coins, long arrivedAt) {
    }

    /** The player's callback comes from a different thread than the tick: everything here goes through this lock */
    private static final Object LOCK = new Object();
    private static final List<Entry> waiting = new ArrayList<>();
    private static boolean playing = false;
    private static long playingSince = 0L;
    private static long lastArrival = 0L;
    /** Counts the started sounds: a callback of a sound that the emergency exit has already replaced no longer counts */
    private static long generation = 0L;

    private RareLootSounds() {
    }

    /**
     * Queues a sound.
     *
     * @param rank  what the queue is ordered by: the threshold of the tier, infinite for the dye alert
     * @param coins the value of the find - decides between two sounds of equal rank
     */
    static void add(String file, String channel, double rank, double coins) {
        long now = System.currentTimeMillis();
        synchronized (LOCK) {
            lastArrival = now;
            for (int i = 0; i < waiting.size(); i++) {
                Entry old = waiting.get(i);
                if (!old.channel().equals(channel)) continue;
                // The same tier is already queued: the more valuable find keeps the place
                if (coins > old.coins()) waiting.set(i, new Entry(file, channel, rank, coins, old.arrivedAt()));
                return;
            }
            waiting.add(new Entry(file, channel, rank, coins, now));
        }
    }

    /** Every tick: do the waiting ones start if nothing more has come in and nothing is running right now? */
    static void tick() {
        long now = System.currentTimeMillis();
        synchronized (LOCK) {
            if (playing && now - playingSince > MAX_PLAY_MILLIS) playing = false;
            if (!playing && !waiting.isEmpty() && now - lastArrival >= GATHER_MILLIS) startNext(now);
        }
    }

    /** After a world change nothing waiting counts anymore. A running sound plays to the end */
    static void clear() {
        synchronized (LOCK) {
            waiting.clear();
            playing = false;
            generation++;
        }
    }

    /** Plays the best of the waiting ones. The lock must be held */
    private static void startNext(long now) {
        Entry best = waiting.get(0);
        for (int i = 1; i < waiting.size(); i++) {
            if (better(waiting.get(i), best)) best = waiting.get(i);
        }
        waiting.remove(best);
        playing = true;
        playingSince = now;
        long mine = ++generation;
        // If the file is missing or the sound fails, the player calls the callback immediately: then it continues with the next one
        CustomSoundPlayer.playThen(best.file(), AlertVolume.factor(), best.channel(), () -> finished(mine));
    }

    private static void finished(long mine) {
        synchronized (LOCK) {
            if (mine != generation) return;
            playing = false;
            // Whoever joined during the sound gets a turn without another pause
            if (!waiting.isEmpty()) startNext(System.currentTimeMillis());
        }
    }

    /** Higher rank first, then the more valuable find, then the one that arrived earlier */
    private static boolean better(Entry a, Entry b) {
        int byRank = Double.compare(a.rank(), b.rank());
        if (byRank != 0) return byRank > 0;
        int byCoins = Double.compare(a.coins(), b.coins());
        if (byCoins != 0) return byCoins > 0;
        return a.arrivedAt() < b.arrivedAt();
    }
}
