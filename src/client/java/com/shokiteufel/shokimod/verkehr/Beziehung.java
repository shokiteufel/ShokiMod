package com.shokiteufel.shokimod.verkehr;

import java.util.Locale;

/** The four kinds into which every received packet is classified. */
public enum Beziehung {
    /** Concerns the own player (own entity ID, own UUID or own state). */
    EIGEN,
    /** Concerns only other entities or players. */
    FREMD,
    /** Concerns the own player and others at the same time. */
    GEMISCHT,
    /** Has no subject (time, blocks, chunks, messages ...). */
    WELT;

    public String kurz() {
        return name().toLowerCase(Locale.ROOT);
    }
}
