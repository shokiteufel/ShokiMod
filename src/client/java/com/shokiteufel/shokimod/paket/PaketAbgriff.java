package com.shokiteufel.shokimod.paket;

import com.shokiteufel.shokimod.verkehr.Einordnung;
import java.util.Arrays;
import net.minecraft.network.ConnectionProtocol;
import net.minecraft.network.PacketListener;
import net.minecraft.network.protocol.BundlePacket;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.handshake.ClientIntentionPacket;

/**
 * How packets get into the {@link PaketBus}. Together with the mixins in {@code paket.mixin} (and {@link PaketDirekt},
 * {@link PaketAusgang}) the <b>only place that can differ per Minecraft version</b> (like {@code ParticlePacketView}):
 * on each branch only these files differ, the bus and everything that uses it stays the same.
 *
 * <p><b>Path 1, incoming packets that the game processes on the main thread</b> ({@link #vor(Packet, PacketListener)}): the
 * game puts them into a {@code PacketProcessor} and then calls {@code packet.handle(listener)} on the main thread,
 * exactly once per packet and in order of arrival. The mixin reports {@link #vor} and {@link #nach} there. (The methods of the
 * {@code ClientPacketListener}, in contrast, run twice, first on the network thread, then on the main thread; hooking in there
 * would count every packet twice.)
 *
 * <p><b>Path 2, everything else</b> ({@link #direkt}): incoming packets that vanilla already processes on the network thread and never
 * puts into the {@code PacketProcessor} (ChunkBatch, KeepAlive, Pong, Disconnect, custom payloads of unknown channels,
 * packets of the login and configuration phases), and all outgoing packets. They go as their own entry into the same
 * queue of the {@code PacketProcessor} (see {@link PaketDirekt}) and are thus placed in exactly the order of arrival
 * between the other packets; outgoing packets from the main thread are delivered right at sending time
 * ({@link PaketAusgang}). {@code VOR} and {@code NACH} come immediately one after the other there ({@link PaketKopf#direkt()}).
 *
 * <p>Bundles: Hypixel sends many packets as {@code ClientboundBundlePacket}. The game calls their sub-packets
 * directly, without passing the central spot. The interception therefore unpacks a bundle and reports every sub-packet with
 * its own sequence number: {@code VOR} of all sub-packets before the bundle, {@code NACH} of all of them after it. The bundle itself and
 * the delimiter packets ({@code BundleDelimiter}) do not appear.
 *
 * <p>Everything here runs on the main thread. Errors are caught; an error in the interception must never disturb the game's
 * processing of a packet.
 */
public final class PaketAbgriff {
    /** The packet (or bundle) currently being processed; null if nothing has been reported. */
    private static Packet<?> aktuell;
    private static ConnectionProtocol aktuellesProtokoll;
    private static Packet<?>[] teile = new Packet<?>[8];
    /** The assigned numbers per sub-packet: if a subscriber sends a packet itself during {@code VOR}, that packet's number lands in the middle. */
    private static long[] nummern = new long[8];
    /** The classification per sub-packet, as {@code VOR} delivered it (null if there was no recipient). */
    private static Einordnung[] einordnungen = new Einordnung[8];
    private static int anzahl;

    private PaketAbgriff() {
    }

    /**
     * The game is about to process this packet (path 1). Only reports packets that a client listener processes; entries
     * of the server in singleplayer and the own entries of {@link PaketDirekt} are not reported.
     */
    public static void vor(Packet<?> paket, PacketListener empfaenger) {
        ConnectionProtocol protokoll = null;
        boolean gemeldet = false;
        try {
            if (empfaenger != null && empfaenger.flow() == PacketFlow.CLIENTBOUND && !(paket instanceof PaketDirekt.Aufgabe)) {
                protokoll = empfaenger.protocol();
                gemeldet = true;
            }
        } catch (Throwable t) {
            PaketBus.abgriffFehler(t);
        }
        vorIntern(paket, gemeldet, protokoll);
    }

    /**
     * Like {@link #vor(Packet, PacketListener)}, when the caller already knows whether it is a packet of the client's play phase
     * (others are not reported).
     */
    public static void vor(Packet<?> paket, boolean spielPhase) {
        vorIntern(paket, spielPhase, ConnectionProtocol.PLAY);
    }

    private static void vorIntern(Packet<?> paket, boolean melden, ConnectionProtocol protokoll) {
        aktuell = null;
        if (!melden || paket == null || PaketBus.ausgeschaltet()) {
            return;
        }
        try {
            anzahl = 0;
            if (paket instanceof BundlePacket<?> buendel) {
                for (Packet<?> teil : buendel.subPackets()) {
                    hinzufuegen(teil);
                }
            } else {
                hinzufuegen(paket);
            }
            if (anzahl == 0) {
                return;
            }
            aktuell = paket;
            aktuellesProtokoll = protokoll;
            // Count and parts are fixed before a subscriber runs; a subscriber may therefore send without disturbing the list
            int n = anzahl;
            Packet<?>[] meine = teile;
            long[] nr = nummern;
            Einordnung[] eo = einordnungen;
            for (int i = 0; i < n; i++) {
                nr[i] = PaketBus.vor(meine[i], PaketRichtung.EINGEHEND, protokoll, false);
                eo[i] = PaketBus.letzteEinordnung(); // for NACH: VOR and NACH carry the same classification
            }
        } catch (Throwable t) {
            aktuell = null;
            leeren();
            PaketBus.abgriffFehler(t);
        }
    }

    /** The game has processed the packet. Not reported if the processing threw an error. */
    public static void nach(Packet<?> paket) {
        if (aktuell == null || aktuell != paket) {
            return;
        }
        aktuell = null;
        try {
            for (int i = 0; i < anzahl; i++) {
                PaketBus.nach(teile[i], nummern[i], PaketRichtung.EINGEHEND, aktuellesProtokoll, false, einordnungen[i]);
            }
        } catch (Throwable t) {
            PaketBus.abgriffFehler(t);
        } finally {
            leeren();
        }
    }

    /**
     * Path 2: delivers a packet that the game does not process on the main thread around the bus, with {@code VOR} and
     * {@code NACH} immediately one after the other. Call only on the main thread. Never throws.
     *
     * @param protokoll connection phase of the packet, {@code null} if unknown
     */
    static void direkt(Packet<?> paket, PaketRichtung richtung, ConnectionProtocol protokoll) {
        if (paket == null || PaketBus.ausgeschaltet()) {
            return;
        }
        try {
            if (richtung == PaketRichtung.AUSGEHEND && paket instanceof ClientIntentionPacket) {
                PaketBus.neueVerbindung(); // the handshake packet opens a connection and carries the number 1 again
            }
            long nummer = PaketBus.vor(paket, richtung, protokoll, true);
            PaketBus.nach(paket, nummer, richtung, protokoll, true, PaketBus.letzteEinordnung());
        } catch (Throwable t) {
            PaketBus.abgriffFehler(t);
        }
    }

    private static void hinzufuegen(Packet<?> teil) {
        if (anzahl == teile.length) {
            teile = Arrays.copyOf(teile, teile.length * 2);
            nummern = Arrays.copyOf(nummern, nummern.length * 2);
            einordnungen = Arrays.copyOf(einordnungen, einordnungen.length * 2);
        }
        teile[anzahl++] = teil;
    }

    /** Releases the remembered packets so that the interception does not hold on to any. */
    private static void leeren() {
        Arrays.fill(teile, 0, anzahl, null);
        Arrays.fill(einordnungen, 0, anzahl, null);
        anzahl = 0;
    }
}
