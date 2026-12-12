package com.shokiteufel.shokimod.paket;

import net.minecraft.network.protocol.Packet;

/**
 * Recipient of packet events. Called on the main thread (client thread), in the order in which the
 * game processes the packets, and may therefore read the game state.
 *
 * <p>The {@link PaketKopf} is only valid for this call; whoever wants to keep it copies the numbers. The packet itself
 * must not be modified (it belongs to the game, which still applies it afterwards).
 *
 * <p>A thrown error disturbs neither the game nor the other subscribers: the bus catches it, counts it and switches
 * the subscriber off after {@value PaketBus#MAX_FEHLER_JE_ABONNENT} errors.
 */
@FunctionalInterface
public interface PaketAbonnent<P extends Packet<?>> {

    void bei(P paket, PaketKopf kopf);
}
