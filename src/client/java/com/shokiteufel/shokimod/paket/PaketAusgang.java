package com.shokiteufel.shokimod.paket;

import net.minecraft.network.ConnectionProtocol;
import net.minecraft.network.PacketListener;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;

/**
 * Reports every packet that the client sends to the server to the {@link PaketBus} (path 2, see {@link PaketAbgriff}).
 * The hook sits in {@code Connection.sendPacket}, the one spot that every sent packet passes through (all
 * {@code send} variants, including those deferred before the connection is established).
 *
 * <p>Timing: right at sending, <b>before</b> the game sends the packet off. If the main thread sends (click in the
 * inventory, hotbar, movement, chat), the bus runs synchronously at this spot; this places the packet exactly before the server's
 * answers and within the tick that triggered it. If another thread sends (connection setup, answers
 * such as KeepAlive and ChunkBatchReceived from the network thread), it goes as an entry into the main thread's queue
 * ({@link PaketDirekt}) and sits there in the order of sending. {@code VOR} and {@code NACH} come immediately
 * one after the other ({@link PaketKopf#direkt()}).
 *
 * <p>Read only: the packet is neither modified nor held back. Only the client's packets count (the connection
 * of the integrated server in singleplayer sends packets to the client and is left out).
 *
 * <p>Crash protection: everything in try/catch; errors are counted by {@link PaketDirekt#fehler}.
 */
public final class PaketAusgang {
    private PaketAusgang() {
    }

    /**
     * Start of {@code Connection.sendPacket}.
     *
     * @param empfangeneRichtung the direction in which the connection receives ({@code CLIENTBOUND} = the client's connection)
     * @param empfaenger         the current listener of the connection (only for the phase of common packets), may be null
     */
    public static void gesendet(Packet<?> paket, PacketFlow empfangeneRichtung, PacketListener empfaenger) {
        if (paket == null || empfangeneRichtung != PacketFlow.CLIENTBOUND || PaketDirekt.abgeschaltet() || PaketBus.ausgeschaltet()) {
            return;
        }
        try {
            if (paket.type().flow() != PacketFlow.SERVERBOUND) {
                return;
            }
            ConnectionProtocol protokoll = PaketProtokoll.von(paket, empfaenger);
            if (PaketDirekt.imHauptThread()) {
                PaketAbgriff.direkt(paket, PaketRichtung.AUSGEHEND, protokoll);
            } else {
                PaketDirekt.einreihen(paket, PaketRichtung.AUSGEHEND, protokoll);
            }
        } catch (Throwable t) {
            PaketDirekt.fehler(t);
        }
    }
}
