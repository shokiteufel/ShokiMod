package com.shokiteufel.shokimod.data;

import java.util.List;
import java.util.function.IntPredicate;

/**
 * Welcher der Slayer-Bosse in der Nähe der eigene ist. Man hat nur eine Quest, also höchstens einen Boss: Genau er wird markiert, auch wenn für ihn gerade nichts zu zeichnen ist.
 *
 * <p>Meldung (08.12.): "als die 2. phase angefangen hat ging die linie auf den boss von jemand anderen rüber". Bis 2.13.18 las die Mod nur die alte Zeile "Spawned by"; heute steht
 * "Name's SLAYER BOSS" über dem Boss, und jeder Boss ohne die alte Zeile galt als der eigene. Ruhte die eigene Linie, blieb nur die zum fremden.
 */
public final class SlayerOwnBoss {

    /** Was die Zeilen über einem Boss sagen: meiner, der eines anderen, oder nichts */
    public enum Owner { MINE, OTHER, UNKNOWN }

    /** Ein Boss-Schild in der Nähe: seine Kennung, wem er laut Zeilen gehört, sein Abstand (im Quadrat) zum Spieler */
    public record Candidate(int id, Owner owner, double distanceSqr) {
    }

    /** Das Schild, das zuletzt als eigenes galt, oder -1 */
    private static int held = -1;

    private SlayerOwnBoss() {
    }

    /**
     * Das Schild des eigenen Bosses.
     *
     * <ol>
     *   <li>Ein Boss mit meinem Namen geht vor, auch ohne Blick auf die Seitenleiste.</li>
     *   <li>Sonst nur, solange die Seitenleiste "Slay the boss!" zeigt, und nie einer mit fremdem Namen.</li>
     *   <li>Unter den namenlosen bleibt es bei dem bisherigen; gibt es sein Schild noch, springt die Wahl nicht auf ein anderes.</li>
     * </ol>
     *
     * @param stillThere steht das Schild mit dieser Kennung noch in der Welt?
     * @return die Kennung, oder -1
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

    /** Der bisherige, wenn er zu dieser Sorte gehört, sonst der nächste */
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
