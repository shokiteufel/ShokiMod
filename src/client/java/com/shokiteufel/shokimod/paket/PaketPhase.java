package com.shokiteufel.shokimod.paket;

/**
 * When a subscriber sees a packet.
 *
 * <p>{@link #VOR}: the game has not yet applied the packet. Inventory, sidebar, player list and so on show
 * the old state; this allows comparing "before" and "after" directly.
 * <p>{@link #NACH}: the game has applied the packet (and with it everything that Fabric and other mods have
 * triggered in the process, for example the chat event of a system message).
 *
 * <p>For a bundle both apply to the whole bundle: {@code VOR} sees the state before the first sub-packet,
 * {@code NACH} the state after the last one.
 */
public enum PaketPhase {
    VOR,
    NACH
}
