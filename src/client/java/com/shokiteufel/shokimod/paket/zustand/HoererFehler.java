package com.shokiteufel.shokimod.paket.zustand;

import com.mojang.logging.LogUtils;
import org.slf4j.Logger;

/**
 * Errors of listeners of the state mirrors. Every feature listens for itself: if one throws, the others are still
 * served and the mirror itself stays intact ("the mod must never crash"). Only the first errors are reported.
 */
final class HoererFehler {
    private static final Logger LOG = LogUtils.getLogger();
    private static final int MAX_GEMELDET = 10;
    private static int gemeldet;

    private HoererFehler() {
    }

    static void melden(String quelle, Throwable fehler) {
        if (gemeldet++ < MAX_GEMELDET) {
            LOG.error("ShokiMod packets: a listener of '{}' threw an error (the others continue to be served)", quelle, fehler);
        }
    }

    /** For tests only. */
    static int gemeldetFuerTests() {
        return gemeldet;
    }
}
