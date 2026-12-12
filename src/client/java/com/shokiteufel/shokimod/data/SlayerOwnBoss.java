package com.shokiteufel.shokimod.data;

import java.util.List;
import java.util.function.IntPredicate;

/**
 * Which of the Slayer bosses nearby is your own. You only have one quest, so at most one boss: exactly that one is marked, even if there is currently nothing to draw for it.
 *
 * <p>Report (08.12.): "when the 2nd phase started the line went over to someone else's boss". Up to 2.13.18 the mod only read the old line "Spawned by"; today
 * "Name's SLAYER BOSS" stands above the boss, and every boss without the old line counted as your own. If your own line rested, only the one to the foreign boss remained.
 */
public final class SlayerOwnBoss {

    /** What the lines above a boss say: mine, someone else's, or nothing */
    public enum Owner { MINE, OTHER, UNKNOWN }

    /** A boss tag nearby: its ID, whom it belongs to according to the lines, its distance (squared) to the player */
    public record Candidate(int id, Owner owner, double distanceSqr) {
    }

    /** The tag that last counted as your own, or -1 */
    private static int held = -1;

    private SlayerOwnBoss() {
    }

    /**
     * The tag of your own boss.
     *
     * <ol>
     *   <li>A boss with my name takes precedence, even without looking at the sidebar.</li>
     *   <li>Otherwise only as long as the sidebar shows "Slay the boss!", and never one with a foreign name.</li>
     *   <li>Among the nameless ones it stays with the previous one; if its tag still exists, the choice does not jump to another.</li>
     * </ol>
     *
     * @param stillThere is the tag with this ID still in the world?
     * @return the ID, or -1
     */
    public static int pick(List<Candidate> candidates, boolean bossPhase, IntPredicate stillThere) {
        Candidate best = nearest(candidates, Owner.MINE);
        if (best == null) {
            if (!bossPhase) {
                held = -1;
                return -1;
            }
            Candidate before = null;
            for (Candidate c : candidates) {
                if (c.id() == held) before = c;
            }
            if (before != null && before.owner() == Owner.UNKNOWN) return held;
            if (before == null && held >= 0 && stillThere.test(held)) return -1;
            best = nearest(candidates, Owner.UNKNOWN);
            if (best == null) return -1;
        }
        held = best.id();
        return held;
    }

    /** The previous one if it belongs to this kind, otherwise the nearest one */
    private static Candidate nearest(List<Candidate> candidates, Owner owner) {
        Candidate best = null;
        for (Candidate c : candidates) {
            if (c.owner() != owner) continue;
            if (c.id() == held) return c;
            if (best == null || c.distanceSqr() < best.distanceSqr()) best = c;
        }
        return best;
    }

    public static void reset() {
        held = -1;
    }
}
