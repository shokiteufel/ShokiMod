package com.shokiteufel.shokimod.paket;

import com.shokiteufel.shokimod.verkehr.Einordnung;
import net.minecraft.network.ConnectionProtocol;

/**
 * When a packet is processed: the details that belong to every event of the {@link PaketBus}.
 *
 * @param laufendeNummer Counts <b>every</b> packet of a connection from 1, incoming and outgoing, in all phases (handshake,
 *                       login, configuration, play), in the order in which the bus delivers it on the main thread.
 *                       The number does not depend on who has subscribed. {@code VOR} and {@code NACH} of the same
 *                       packet carry the same number; sub-packets of a bundle count individually. Every new connection
 *                       starts at 1 again (start: the handshake packet); a server switch within the same
 *                       connection (proxy) keeps counting.
 * @param tick           Counter of client ticks since game start. Packets with the same value were processed in the
 *                       same tick ("arrived together").
 * @param nanos          {@code System.nanoTime()} at interception (only for intervals, never for the time of day)
 * @param phase          {@link PaketPhase#VOR} or {@link PaketPhase#NACH}
 * @param richtung       {@link PaketRichtung#EINGEHEND} (from the server) or {@link PaketRichtung#AUSGEHEND} (to the server)
 * @param protokoll      Connection phase of the packet (handshake, login, configuration, play, status); {@code null} if it
 *                       could not be determined. The same packet class can occur in several phases
 *                       (for example KeepAlive), in which case this field says in which one.
 * @param direkt         {@code true}: the game does not process this packet on the main thread around the bus, therefore
 *                       the bus delivers {@code VOR} and {@code NACH} immediately one after the other and the game state
 *                       in between is unchanged. Applies to all outgoing packets (delivered before the game sends
 *                       them off) and to incoming ones that vanilla has already processed on the network thread (ChunkBatch,
 *                       KeepAlive, Pong, Disconnect, custom payloads of unknown channels and others): the bus
 *                       inserts them into the order of the main thread at the point of their arrival, but their
 *                       processing by the game had already happened at that time.
 * @param einordnung     Does the packet belong to the own player ({@code EIGEN}), to others ({@code FREMD}), to both
 *                       ({@code GEMISCHT}) or to none ({@code WELT})? Plus the basis (what this follows from: entity ID,
 *                       UUID, kind of packet ...) and the subjects found ({@code ids}, {@code uuids}). Classified with the
 *                       state of own ID and UUID that applies in <b>bus order</b> (see {@code PaketEinordner}).
 *                       Outgoing packets are always {@code EIGEN}. {@code null} if the classification failed.
 */
public record PaketKopf(long laufendeNummer, long tick, long nanos, PaketPhase phase,
                        PaketRichtung richtung, ConnectionProtocol protokoll, boolean direkt, Einordnung einordnung) {

    /** Header without classification. */
    public PaketKopf(long laufendeNummer, long tick, long nanos, PaketPhase phase,
                     PaketRichtung richtung, ConnectionProtocol protokoll, boolean direkt) {
        this(laufendeNummer, tick, nanos, phase, richtung, protokoll, direkt, null);
    }

    /** Header of an incoming packet of the play phase that the game processes on the main thread (the original case). */
    public PaketKopf(long laufendeNummer, long tick, long nanos, PaketPhase phase) {
        this(laufendeNummer, tick, nanos, phase, PaketRichtung.EINGEHEND, ConnectionProtocol.PLAY, false, null);
    }
}
