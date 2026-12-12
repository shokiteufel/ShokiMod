package com.shokiteufel.shokimod.verkehr;

import java.util.Locale;

/** What the classification of a packet is derived from. Makes visible how reliable it is. */
public enum Basis {
    /** Entity IDs in the packet, compared with the own ID. */
    ID,
    /** Player UUIDs in the packet, compared with the own UUID. */
    UUID,
    /** By its nature the packet concerns the own player (health, inventory, position ...), without an ID. */
    IMPLIZIT,
    /** Checked: the packet has no subject. */
    KEINE,
    /** Protocol traffic (configuration, keep-alive, ping ...), no game content. */
    PROTOKOLL,
    /** Not in the table: a gap that has to be reviewed and classified. */
    UNBEKANNT,
    /** Packet sent by the own client: it always belongs to the own player. */
    AUSGEHEND;

    public String kurz() {
        return name().toLowerCase(Locale.ROOT);
    }
}
