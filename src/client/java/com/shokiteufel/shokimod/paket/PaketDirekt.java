package com.shokiteufel.shokimod.paket;

import com.mojang.logging.LogUtils;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BooleanSupplier;
import net.minecraft.client.Minecraft;
import net.minecraft.network.ConnectionProtocol;
import net.minecraft.network.DisconnectionDetails;
import net.minecraft.network.PacketListener;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.PacketType;
import net.minecraft.resources.Identifier;
import org.slf4j.Logger;

/**
 * Brings packets that the game does <b>not</b> process on the main thread (path 2, see
 * {@link PaketAbgriff}) into the {@link PaketBus} in the right order.
 *
 * <p>The problem: for every incoming packet vanilla first calls {@code handle} on the network thread. Most handlers
 * put the packet into the queue of the {@code PacketProcessor} in the process (that is where {@link PaketAbgriff} steps in). Some
 * do not and do everything right on the network thread: ChunkBatchStart/Finished, KeepAlive, PongResponse,
 * DebugSample, PlayerCombatEnter/End, LowDiskSpaceWarning, Disconnect, custom payloads of unknown channels and most
 * packets of the login and configuration phases. The bus never sees them on the usual path.
 *
 * <p>The solution, without changing the game's behavior: two mixins ({@code ConnectionMixin}, {@code PacketProcessorMixin})
 * record on the network thread for each packet whether the game has enqueued it. If not, {@link #ende} puts an
 * <b>own</b> entry ({@link Aufgabe}) into the same queue. It carries the packet only as payload; when the
 * main thread works through it, it reports the packet to the bus. Because the queue is a FIFO, the entry sits exactly
 * where the packet arrived, between the other packets. The packet itself is not processed again and nothing
 * is delayed or swallowed.
 *
 * <p>Crash protection: the hooks catch everything. The entry never throws (vanilla turns an exception in a packet handler
 * into a crash report). After {@value #MAX_FEHLER} errors this path switches itself off; the rest keeps running.
 */
public final class PaketDirekt {
    private static final Logger LOG = LogUtils.getLogger();
    private static final int MAX_FEHLER = 10;
    private static final AtomicInteger FEHLER = new AtomicInteger();
    private static volatile boolean aus;
    private static final Hoerer HOERER = new Hoerer();

    /** Per network thread: was the packet enqueued, and in which phase was the listener before it processed it? */
    private static final class Zustand {
        Packet<?> eingereiht;
        ConnectionProtocol protokoll;
    }

    private static final ThreadLocal<Zustand> ZUSTAND = ThreadLocal.withInitial(Zustand::new);

    /** Where the own entries go. In the game always the main thread's queue; only tests replace this. */
    @FunctionalInterface
    interface Warteschlange {
        void einreihen(Aufgabe aufgabe);
    }

    private static volatile Warteschlange warteschlange =
            aufgabe -> Minecraft.getInstance().packetProcessor().scheduleIfPossible(HOERER, aufgabe);
    private static volatile BooleanSupplier hauptThread =
            () -> Minecraft.getInstance().packetProcessor().isSameThread();

    private PaketDirekt() {
    }

    /** Whether the calling thread is the main thread (the thread that works through the queue). */
    static boolean imHauptThread() {
        return hauptThread.getAsBoolean();
    }

    /** For tests only: replaces queue and thread check (null = the game's ones again). */
    static void ersetzenFuerTests(Warteschlange neueWarteschlange, BooleanSupplier neuerHauptThread) {
        warteschlange = neueWarteschlange != null ? neueWarteschlange
                : aufgabe -> Minecraft.getInstance().packetProcessor().scheduleIfPossible(HOERER, aufgabe);
        hauptThread = neuerHauptThread != null ? neuerHauptThread
                : () -> Minecraft.getInstance().packetProcessor().isSameThread();
    }

    /** Network thread, start of {@code Connection.channelRead0}: records the phase of the listener before processing. */
    public static void beginn(PacketListener empfaenger) {
        try {
            Zustand z = ZUSTAND.get();
            z.eingereiht = null;
            z.protokoll = empfaenger == null ? null : empfaenger.protocol();
        } catch (Throwable t) {
            fehler(t);
        }
    }

    /** Network thread, start of {@code PacketProcessor.scheduleIfPossible}: the game is enqueuing this packet. */
    public static void eingereiht(Packet<?> paket) {
        try {
            ZUSTAND.get().eingereiht = paket;
        } catch (Throwable t) {
            fehler(t);
        }
    }

    /**
     * Network thread, end of {@code Connection.channelRead0}: if the game has not enqueued the packet, it has already processed
     * the packet, and it goes into the queue as its own entry.
     */
    public static void ende(Packet<?> paket) {
        try {
            Zustand z = ZUSTAND.get();
            boolean eingereiht = z.eingereiht == paket;
            ConnectionProtocol protokoll = z.protokoll;
            z.eingereiht = null;
            z.protokoll = null;
            if (eingereiht || paket == null || aus || PaketBus.ausgeschaltet()) {
                return;
            }
            einreihen(paket, PaketRichtung.EINGEHEND, protokoll);
        } catch (Throwable t) {
            fehler(t);
        }
    }

    /**
     * Puts a packet as its own entry into the main thread's queue (from any thread). Never throws.
     * Also for outgoing packets that are not sent by the main thread (for example the connection setup).
     */
    static void einreihen(Packet<?> paket, PaketRichtung richtung, ConnectionProtocol protokoll) {
        try {
            if (aus || PaketBus.ausgeschaltet()) {
                return;
            }
            warteschlange.einreihen(new Aufgabe(paket, richtung, protokoll));
        } catch (RejectedExecutionException e) {
            // The game is shutting down: nothing left to report
        } catch (Throwable t) {
            fehler(t);
        }
    }

    /** Counts an error of this path (from any thread); after {@value #MAX_FEHLER} it is switched off. */
    static void fehler(Throwable t) {
        int n = FEHLER.incrementAndGet();
        if (n <= 3) {
            LOG.error("ShokiMod packets: error in the direct path (the game continues to process the packet unchanged), error {}", n, t);
        }
        if (n >= MAX_FEHLER && !aus) {
            aus = true;
            LOG.error("ShokiMod packets: direct path switched off after {} errors; incoming packets of the main thread and the bus keep running", n);
        }
    }

    /** Whether this path has been switched off because of errors. */
    public static boolean abgeschaltet() {
        return aus;
    }

    /** Number of errors of this path so far. */
    public static int fehlerAnzahl() {
        return FEHLER.get();
    }

    /** For tests only. */
    static void zuruecksetzenFuerTests() {
        aus = false;
        FEHLER.set(0);
    }

    // ------------------------------------------------------------------ the own queue entry

    /**
     * The listener of the own entry. Does nothing except: never pass on an error. (Otherwise vanilla throws a crash report
     * on an exception in the handler.)
     */
    public static final class Hoerer implements PacketListener {
        @Override
        public PacketFlow flow() {
            return PacketFlow.CLIENTBOUND;
        }

        @Override
        public ConnectionProtocol protocol() {
            return ConnectionProtocol.PLAY;
        }

        @Override
        public void onDisconnect(DisconnectionDetails details) {
        }

        @Override
        public boolean isAcceptingMessages() {
            return true;
        }

        @SuppressWarnings("rawtypes")
        @Override
        public void onPacketError(Packet paket, Exception ausnahme) {
            PaketDirekt.fehler(ausnahme); // swallow instead of producing a crash report
        }
    }

    /** The own entry: carries an already processed or outgoing packet to the bus. */
    public static final class Aufgabe implements Packet<Hoerer> {
        private static final PacketType<Aufgabe> TYP =
                new PacketType<>(PacketFlow.CLIENTBOUND, Identifier.fromNamespaceAndPath("shokimod", "verkehr_direkt"));

        private final Packet<?> paket;
        private final PaketRichtung richtung;
        private final ConnectionProtocol protokoll;

        Aufgabe(Packet<?> paket, PaketRichtung richtung, ConnectionProtocol protokoll) {
            this.paket = paket;
            this.richtung = richtung;
            this.protokoll = protokoll;
        }

        @Override
        public PacketType<Aufgabe> type() {
            return TYP;
        }

        @Override
        public void handle(Hoerer hoerer) {
            try {
                PaketAbgriff.direkt(this.paket, this.richtung, this.protokoll);
            } catch (Throwable t) {
                fehler(t); // never rethrow
            }
        }
    }
}
