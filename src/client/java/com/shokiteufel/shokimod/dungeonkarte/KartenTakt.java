package com.shokiteufel.shokimod.dungeonkarte;

/**
 * When the Funny Map reads the map from Hypixel. NoammAddons only reads it when a map packet arrived ({@code MapUpdater}); before, the
 * Funny Map asked four times per second, even when nothing had changed. Now: the first time, on every map packet, and as a safeguard
 * every {@link #SICHERHEIT} passes (in case a packet was missed). If the packet layer is not running, it stays at every pass.
 */
final class KartenTakt {

    /** Every this many passes (a quarter of a second each) it is also read without a packet: about every two and a half seconds */
    static final int SICHERHEIT = 10;

    private boolean neu = true;
    private int seitdem;

    /** A map packet has arrived (the game has already processed it): read at the next pass */
    void paket() {
        neu = true;
    }

    /** Should it be read on this pass? {@code ohnePakete}: the packet layer is not running, then on every one */
    boolean lesen(boolean ohnePakete) {
        if (ohnePakete || neu || ++seitdem >= SICHERHEIT) {
            neu = false;
            seitdem = 0;
            return true;
        }
        return false;
    }
}
