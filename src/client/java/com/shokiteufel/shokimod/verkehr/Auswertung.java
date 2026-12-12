package com.shokiteufel.shokimod.verkehr;

import net.minecraft.network.protocol.Packet;

/**
 * The classification of packets that the packet bus attaches to every packet: does it belong to your own player, to others, to both or to neither
 * ({@link Einordnung})? The rules live in the {@code Klassifizierer}.
 *
 * The interface exists so that tests can plug in a dummy that records when learning and classifying happen.
 */
public interface Auswertung {

    /**
     * Classifies a packet <b>coming from the server</b> as own, other, mixed or world (see {@link Einordnung}). It is called by the
     * packet bus on the main thread, in exactly the order in which the game processes the packets. {@code kontext}
     * is the state of the bus (own ID and UUID, learned in the way the packets arrive in this order).
     */
    Einordnung einordnen(Packet<?> paket, Kontext kontext);

    /**
     * Learns the context from a packet coming from the server (the own entity ID from the login packet, the own UUID from the
     * player list), without classifying it. The packet bus calls this for <b>every</b> incoming packet, even if nobody has
     * subscribed to it, so that the context is right for a later subscriber.
     */
    void lernen(Packet<?> paket, Kontext kontext);
}
