package com.shokiteufel.shokimod.paket;

import com.mojang.logging.LogUtils;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import com.shokiteufel.shokimod.verkehr.Einordnung;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.minecraft.network.ConnectionProtocol;
import net.minecraft.network.protocol.Packet;
import org.slf4j.Logger;

/**
 * The packet layer of ShokiMod v2 (experiment): features register for the packets they need, instead of polling inventory,
 * sidebar and player list every tick. A packet says directly what has changed, and the bus
 * delivers it in the order in which the game processes it, on the same thread and in the same tick as chat and
 * tick events. It only reads: it sends nothing and modifies no packet.
 *
 * <ul>
 *   <li>Subscription per packet type (exactly this class, no superclasses) and {@link PaketPhase}, plus "all packets".
 *       Order of the calls: first the subscribers of the type, then those for all, each in registration order.</li>
 *   <li>Costs: without a subscriber for a packet one counter and one table access, nothing is allocated. The
 *       {@link PaketKopf} is only created if someone has subscribed to the packet.</li>
 *   <li>Crash safe: errors of a subscriber are caught, counted and isolated (after
 *       {@value #MAX_FEHLER_JE_ABONNENT} errors it is switched off, after {@value #MAX_FEHLER_GESAMT} in total the whole
 *       bus). The same applies to errors of the interception itself.</li>
 *   <li>Only the main thread calls the bus (the interception sits where the game processes its packets).
 *       Subscribing and unsubscribing may come from any thread.</li>
 *   <li>It delivers <b>all</b> packets: incoming and outgoing, of all connection phases (handshake, login, configuration,
 *       play). The {@link PaketKopf} states direction, phase and whether the packet was delivered {@code direkt} (outgoing
 *       ones and the incoming packets handled on the network thread that are not processed around the bus).
 *       Whoever only wants a packet of the play phase subscribes to its class; whoever subscribes to all filters by the header.</li>
 * </ul>
 *
 * How packets get into the bus is described in {@link PaketAbgriff} (that is the only place that can differ per Minecraft
 * version).
 */
public final class PaketBus {
    public static final int MAX_FEHLER_JE_ABONNENT = 10;
    public static final int MAX_FEHLER_GESAMT = 200;

    private static final Logger LOG = LogUtils.getLogger();
    private static final Abo[] KEINE = new Abo[0];
    private static final Object SPERRE = new Object();

    /** A subscription. It ends with {@link #abmelden()}. */
    public static final class Abo {
        private final String name;
        private final Class<?> typ;
        private final PaketPhase phase;
        private final PaketAbonnent<Packet<?>> ziel;
        private int fehler;
        private volatile boolean aktiv = true;

        private Abo(String name, Class<?> typ, PaketPhase phase, PaketAbonnent<Packet<?>> ziel) {
            this.name = name;
            this.typ = typ;
            this.phase = phase;
            this.ziel = ziel;
        }

        public String name() {
            return this.name;
        }

        /** False after {@link #abmelden()} and after the bus has switched off the subscriber because of errors. */
        public boolean aktiv() {
            return this.aktiv;
        }

        public void abmelden() {
            entfernen(this);
        }
    }

    /** Immutable snapshot of all subscriptions; rebuilt and swapped on every subscribe and unsubscribe. */
    private static final class Tabelle {
        static final Tabelle LEER = new Tabelle(List.of());

        private final Map<Class<?>, Abo[]> vorTyp = new HashMap<>();
        private final Map<Class<?>, Abo[]> nachTyp = new HashMap<>();
        private Abo[] vorAlle = KEINE;
        private Abo[] nachAlle = KEINE;
        private final boolean leer;

        Tabelle(List<Abo> abos) {
            this.leer = abos.isEmpty();
            Map<Class<?>, List<Abo>> vor = new HashMap<>();
            Map<Class<?>, List<Abo>> nach = new HashMap<>();
            List<Abo> alleVor = new ArrayList<>();
            List<Abo> alleNach = new ArrayList<>();
            for (Abo abo : abos) {
                boolean istVor = abo.phase == PaketPhase.VOR;
                if (abo.typ == null) {
                    (istVor ? alleVor : alleNach).add(abo);
                } else {
                    (istVor ? vor : nach).computeIfAbsent(abo.typ, k -> new ArrayList<>()).add(abo);
                }
            }
            vor.forEach((k, v) -> this.vorTyp.put(k, v.toArray(KEINE)));
            nach.forEach((k, v) -> this.nachTyp.put(k, v.toArray(KEINE)));
            this.vorAlle = alleVor.toArray(KEINE);
            this.nachAlle = alleNach.toArray(KEINE);
        }

        Map<Class<?>, Abo[]> typ(PaketPhase phase) {
            return phase == PaketPhase.VOR ? this.vorTyp : this.nachTyp;
        }

        Abo[] alle(PaketPhase phase) {
            return phase == PaketPhase.VOR ? this.vorAlle : this.nachAlle;
        }
    }

    private static final List<Abo> ABOS = new ArrayList<>();
    private static volatile Tabelle tabelle = Tabelle.LEER;
    private static volatile boolean aus;
    private static boolean initialisiert;

    // Read and written only on the main thread
    private static long laufendeNummer;
    private static long tick;
    private static int fehlerGesamt;
    private static Einordnung letzteEinordnung;

    private PaketBus() {
    }

    /**
     * Once at startup: counts the client ticks and restarts the numbering on every new connection.
     *
     * <p>The reset happens on <b>disconnect</b>, not on joining a world: the join event fires in the middle of
     * processing the login packet, which already has a number. A reset there would give the next packet
     * the same number again. If a proxy like Hypixel switches servers within the same connection (new
     * login packet), the numbering therefore continues.
     */
    public static void init() {
        if (initialisiert) {
            return;
        }
        initialisiert = true;
        ClientTickEvents.START_CLIENT_TICK.register(client -> tick++);
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> verbindungGetrennt());
    }

    /** The connection has ended: the next one starts at number 1 again. */
    static void verbindungGetrennt() {
        laufendeNummer = 0;
        PaketEinordner.zuruecksetzen();
    }

    // ------------------------------------------------------------------ Subscribing

    /**
     * Registers a subscriber for exactly this packet type.
     *
     * @param name for display in log messages (for example "Profit Tracker")
     */
    @SuppressWarnings("unchecked")
    public static <P extends Packet<?>> Abo abonnieren(Class<P> typ, PaketPhase phase, String name, PaketAbonnent<? super P> abonnent) {
        return anmelden(new Abo(name, typ, phase, (PaketAbonnent<Packet<?>>) (PaketAbonnent<?>) abonnent));
    }

    /** Registers a subscriber for all packets. Intended only for diagnostics and recordings: it costs on every packet. */
    public static Abo abonnierenAlle(PaketPhase phase, String name, PaketAbonnent<Packet<?>> abonnent) {
        return anmelden(new Abo(name, null, phase, abonnent));
    }

    private static Abo anmelden(Abo abo) {
        synchronized (SPERRE) {
            ABOS.add(abo);
            tabelle = new Tabelle(ABOS);
        }
        return abo;
    }

    private static void entfernen(Abo abo) {
        synchronized (SPERRE) {
            abo.aktiv = false;
            if (ABOS.remove(abo)) {
                tabelle = ABOS.isEmpty() ? Tabelle.LEER : new Tabelle(ABOS);
            }
        }
    }

    // ------------------------------------------------------------------ Delivery (main thread)

    /**
     * From the interception: the game is about to process this packet. Assigns the sequence number and delivers {@code VOR}.
     *
     * @return the sequence number of the packet (for {@link #nach})
     */
    static long vor(Packet<?> paket) {
        return vor(paket, PaketRichtung.EINGEHEND, ConnectionProtocol.PLAY, false);
    }

    /**
     * Like {@link #vor(Packet)}, with direction, connection phase and the indication of whether the packet is delivered {@code direkt}
     * (see {@link PaketKopf}). The sequence number counts in every case, even if nobody has subscribed to the packet.
     */
    static long vor(Packet<?> paket, PaketRichtung richtung, ConnectionProtocol protokoll, boolean direkt) {
        long nummer = ++laufendeNummer;
        if (richtung == PaketRichtung.EINGEHEND) {
            PaketEinordner.beobachten(paket); // every incoming packet teaches the context, even without a subscriber
        }
        // Remember only after distributing: a subscriber may itself send a packet during VOR (nested call)
        letzteEinordnung = verteilen(PaketPhase.VOR, paket, nummer, richtung, protokoll, direkt, null);
        return nummer;
    }

    /**
     * The classification that the last {@link #vor} delivered ({@code null} if there was no recipient). The interception remembers
     * it and passes it to {@code NACH}, so that VOR and NACH of a packet carry the same classification.
     */
    static Einordnung letzteEinordnung() {
        return letzteEinordnung;
    }

    /** From the interception: the game has processed this packet. Delivers {@code NACH} with the number from {@link #vor}. */
    static void nach(Packet<?> paket, long nummer) {
        nach(paket, nummer, PaketRichtung.EINGEHEND, ConnectionProtocol.PLAY, false, null);
    }

    static void nach(Packet<?> paket, long nummer, PaketRichtung richtung, ConnectionProtocol protokoll, boolean direkt,
                     Einordnung einordnungVonVor) {
        verteilen(PaketPhase.NACH, paket, nummer, richtung, protokoll, direkt, einordnungVonVor);
    }

    /** A new connection begins (handshake packet sent): the numbering starts at 1 again, own ID and UUID are no longer valid. */
    static void neueVerbindung() {
        laufendeNummer = 0;
        PaketEinordner.zuruecksetzen();
    }

    /** @return the classification that the header carried; {@code null} if nobody received the packet or there was no classification */
    private static Einordnung verteilen(PaketPhase phase, Packet<?> paket, long nummer,
                                        PaketRichtung richtung, ConnectionProtocol protokoll, boolean direkt, Einordnung einordnungVonVor) {
        Tabelle t = tabelle;
        if (t.leer || aus) {
            return einordnungVonVor;
        }
        Abo[] jeTyp = t.typ(phase).get(paket.getClass());
        Abo[] alle = t.alle(phase);
        if (jeTyp == null && alle.length == 0) {
            return einordnungVonVor;
        }
        // The classification is only computed if someone receives the packet; NACH takes over that of VOR
        Einordnung einordnung = einordnungVonVor != null ? einordnungVonVor : PaketEinordner.einordnen(paket, richtung);
        PaketKopf kopf = new PaketKopf(nummer, tick, System.nanoTime(), phase, richtung, protokoll, direkt, einordnung);
        if (jeTyp != null) {
            for (Abo abo : jeTyp) {
                aufrufen(abo, paket, kopf);
            }
        }
        for (Abo abo : alle) {
            aufrufen(abo, paket, kopf);
        }
        return einordnung;
    }

    private static void aufrufen(Abo abo, Packet<?> paket, PaketKopf kopf) {
        if (!abo.aktiv) {
            return;
        }
        try {
            abo.ziel.bei(paket, kopf);
        } catch (Throwable t) {
            fehler(abo, paket, t);
        }
    }

    private static void fehler(Abo abo, Packet<?> paket, Throwable t) {
        int jeAbonnent = ++abo.fehler;
        fehlerGesamt++;
        if (jeAbonnent <= 3) {
            LOG.error("ShokiMod packets: subscriber '{}' threw an error on {} ({} of {})", abo.name,
                    paket.getClass().getSimpleName(), jeAbonnent, MAX_FEHLER_JE_ABONNENT, t);
        }
        if (jeAbonnent >= MAX_FEHLER_JE_ABONNENT) {
            LOG.error("ShokiMod packets: subscriber '{}' switched off, the others keep running", abo.name);
            entfernen(abo);
        }
        gesamtPruefen();
    }

    /** From the interception: an error in the interception itself (not in a subscriber). */
    static void abgriffFehler(Throwable t) {
        fehlerGesamt++;
        if (fehlerGesamt <= 3) {
            LOG.error("ShokiMod packets: error in the interception (the game continues to process the packet)", t);
        }
        gesamtPruefen();
    }

    private static void gesamtPruefen() {
        if (fehlerGesamt >= MAX_FEHLER_GESAMT && !aus) {
            aus = true;
            LOG.error("ShokiMod packets: too many errors, the packet layer is switched off; ShokiMod keeps running without it");
        }
    }

    // ------------------------------------------------------------------ Information

    /** Whether the bus has been switched off because of too many errors. */
    public static boolean ausgeschaltet() {
        return aus;
    }

    /** Number of active subscriptions. */
    public static int abonnenten() {
        synchronized (SPERRE) {
            return ABOS.size();
        }
    }

    /** Number of the last processed packet of this connection (0 before the first one, 0 again after disconnect). Read only on the main thread. */
    public static long laufendeNummer() {
        return laufendeNummer;
    }

    /** Number of client ticks since game start. Read only on the main thread. */
    public static long tick() {
        return tick;
    }

    public static int fehlerGesamt() {
        return fehlerGesamt;
    }

    /** For tests only: resets everything (without registering the Fabric events again). */
    static void zuruecksetzenFuerTests() {
        synchronized (SPERRE) {
            for (Abo abo : ABOS) {
                abo.aktiv = false;
            }
            ABOS.clear();
            tabelle = Tabelle.LEER;
        }
        aus = false;
        laufendeNummer = 0;
        tick = 0;
        fehlerGesamt = 0;
        letzteEinordnung = null;
        PaketEinordner.ersetzenFuerTests(null);
    }

    /** For tests only: sets the tick counter (in the game the START_CLIENT_TICK event counts it). */
    static void tickFuerTests(long wert) {
        tick = wert;
    }
}
