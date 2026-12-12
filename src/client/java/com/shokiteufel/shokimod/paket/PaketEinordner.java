package com.shokiteufel.shokimod.paket;

import com.shokiteufel.shokimod.verkehr.Auswertung;
import com.shokiteufel.shokimod.verkehr.Basis;
import com.shokiteufel.shokimod.verkehr.Beziehung;
import com.shokiteufel.shokimod.verkehr.Einordnung;
import com.shokiteufel.shokimod.verkehr.Kontext;
import com.shokiteufel.shokimod.verkehr.logik.Klassifizierer;
import java.util.UUID;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.User;
import net.minecraft.network.protocol.Packet;

/**
 * Gives every packet of the {@link PaketBus} its classification: does it belong to the own player (EIGEN), to others (FREMD),
 * to both (GEMISCHT) or to none (WELT)? This is the core of what the bus is for: features must be able to separate own from
 * foreign traffic, without the Hypixel API.
 *
 * <p>The rules are in the {@code Klassifizierer} (table of all packets); the classifying class asks it via {@link Auswertung}.
 *
 * <p><b>Why an own context:</b> the classification needs the own entity ID (from the login packet) and the own UUID
 * (from the player list). While, for example, a proxy like Hypixel switches servers, packets of the old
 * connection are still pending on the main thread. The bus therefore learns in <b>its</b> order, that is,
 * the one in which the game processes the packets; every packet is classified with the state that applies at that moment.
 *
 * <p>Outgoing packets are always {@link Beziehung#EIGEN} with {@link Basis#AUSGEHEND}: the client only sends for itself.
 *
 * <p>Main thread only. An error in the logic is reported as an error of the interception, the packet then arrives without
 * classification ({@code null}).
 */
final class PaketEinordner {
    private static final Einordnung AUSGEHEND = new Einordnung(Beziehung.EIGEN, Basis.AUSGEHEND, new int[0], new UUID[0]);

    private static final Kontext KONTEXT = new Kontext();
    private static final Auswertung STANDARD = new Auswertung() {
        @Override
        public Einordnung einordnen(Packet<?> paket, Kontext kontext) {
            return Klassifizierer.einordnen(paket, kontext);
        }

        @Override
        public void lernen(Packet<?> paket, Kontext kontext) {
            Klassifizierer.lernen(paket, kontext);
        }
    };
    private static Supplier<Auswertung> quelle = () -> STANDARD;

    /** VOR and NACH of the same packet usually come back to back: the result is computed once. */
    private static Packet<?> zuletztPaket;
    private static Einordnung zuletztErgebnis;

    private PaketEinordner() {
    }

    /** For every incoming packet, before it is delivered: learns own ID and UUID. Even without subscribers. */
    static void beobachten(Packet<?> paket) {
        Auswertung logik = null;
        try {
            logik = quelle.get();
            if (logik == null) {
                return;
            }
            if (KONTEXT.eigenerName() == null) {
                kontoLaden();
            }
            logik.lernen(paket, KONTEXT);
        } catch (Throwable t) {
            melden(logik, t);
        }
    }

    /**
     * The classification of the packet, or {@code null} if the logic is not running or failed. Outgoing packets are always
     * EIGEN. Incoming ones are classified with the bus's context (state: all packets before it have been learned).
     */
    static Einordnung einordnen(Packet<?> paket, PaketRichtung richtung) {
        if (richtung == PaketRichtung.AUSGEHEND) {
            return AUSGEHEND;
        }
        if (paket == zuletztPaket) {
            return zuletztErgebnis;
        }
        Auswertung logik = null;
        try {
            logik = quelle.get();
            if (logik == null) {
                return null;
            }
            if (KONTEXT.eigenerName() == null) {
                kontoLaden();
            }
            Einordnung ergebnis = logik.einordnen(paket, KONTEXT);
            zuletztPaket = paket;
            zuletztErgebnis = ergebnis;
            return ergebnis;
        } catch (Throwable t) {
            melden(logik, t);
            return null;
        }
    }

    /** A new connection begins or the old one ends: the own ID and UUID are no longer valid. */
    static void zuruecksetzen() {
        KONTEXT.zuruecksetzen();
        zuletztPaket = null;
        zuletztErgebnis = null;
    }

    private static void melden(Auswertung logik, Throwable t) {
        PaketBus.abgriffFehler(t);
    }

    /** Name and UUID of the logged-in account: prerequisite for recognizing the own UUID from the player list. */
    private static void kontoLaden() {
        try {
            User konto = Minecraft.getInstance().getUser();
            if (konto != null) {
                KONTEXT.setKonto(konto.getName(), konto.getProfileId());
            }
        } catch (Throwable t) {
            // Game not ready yet (or no game, as in tests): try again on the next packet
        }
    }

    /** For tests only: the default classification (the Klassifizierer). */
    static Auswertung standard() {
        return STANDARD;
    }

    /** For tests only: the bus's context. */
    static Kontext kontextFuerTests() {
        return KONTEXT;
    }

    /** For tests only: replaces the source of the logic (null = the default classification again) and empties the cache. */
    static void ersetzenFuerTests(Supplier<Auswertung> neueQuelle) {
        quelle = neueQuelle != null ? neueQuelle : () -> STANDARD;
        KONTEXT.zuruecksetzen();
        zuletztPaket = null;
        zuletztErgebnis = null;
    }
}
