package com.shokiteufel.shokimod.dungeonkarte;

/**
 * The sync of the map settings between NoammAddons and the Funny Map in both directions: if something changes on Noamm's side, the Funny
 * Map follows; if you change something on the Funny Map, Noamm follows. At the beginning, what Noamm has applies.
 *
 * The sync remembers what both sides looked like the last time ({@code letzterNoamm}, {@code letzterEigener}) and compares each side
 * with its own state from back then. So "changed" means what someone has changed - not what differs between the two sides because of
 * rounding (the Funny Map has some values as whole numbers, Noamm as decimal numbers). Pure computation, without Minecraft.
 */
public final class KartenAbgleich {

    private KartenAbgleich() {
    }

    /** All settings of the map including position (x, y and size of the display) */
    public record Stand(KartenEinstellungen einstellungen, float x, float y, float scale) {
        boolean gleich(Stand anderer) {
            return anderer != null
                    && einstellungen.gleich(anderer.einstellungen)
                    && Math.abs(x - anderer.x) <= 0.01f && Math.abs(y - anderer.y) <= 0.01f && Math.abs(scale - anderer.scale) <= 0.001f;
        }
    }

    public enum Richtung {
        /** Nothing has changed */
        NICHTS,
        /** Something has changed on Noamm's side (or it is the beginning): the Funny Map takes it over */
        NOAMM_NACH_UNS,
        /** Something has changed on the Funny Map: Noamm gets it */
        UNS_NACH_NOAMM
    }

    /**
     * What is to be done? At the start (nothing remembered yet) Noamm applies. If both sides changed at the same moment, Noamm wins: it holds
     * the settings that you had first.
     */
    public static Richtung entscheide(Stand letzterNoamm, Stand letzterEigener, Stand noammJetzt, Stand eigenerJetzt) {
        if (noammJetzt == null) return Richtung.NICHTS;
        if (letzterNoamm == null || letzterEigener == null) return Richtung.NOAMM_NACH_UNS;
        if (!noammJetzt.gleich(letzterNoamm)) return Richtung.NOAMM_NACH_UNS;
        if (eigenerJetzt != null && !eigenerJetzt.gleich(letzterEigener)) return Richtung.UNS_NACH_NOAMM;
        return Richtung.NICHTS;
    }
}
