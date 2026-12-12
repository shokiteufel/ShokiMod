package com.shokiteufel.shokimod.paket;

import java.lang.management.ManagementFactory;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Proves the costs of the packet layer instead of claiming them (user rule "only what is necessary"): For a packet that nobody
 * has subscribed to, nothing is allocated. What is measured is the memory allocated on the thread, which is more stable than the time.
 */
class PaketKostenTest {
    private static final int DURCHLAEUFE = 200_000;

    private final com.sun.management.ThreadMXBean threads = (com.sun.management.ThreadMXBean) ManagementFactory.getThreadMXBean();

    @BeforeEach
    @AfterEach
    void zuruecksetzen() {
        PaketBus.zuruecksetzenFuerTests();
    }

    private long angelegteBytes(PaketBusTest.PaketA paket) {
        for (int i = 0; i < 20_000; i++) { // Warm up so that the JIT compilation is not measured along with it
            PaketAbgriff.vor(paket, true);
            PaketAbgriff.nach(paket);
        }
        long vorher = threads.getCurrentThreadAllocatedBytes();
        for (int i = 0; i < DURCHLAEUFE; i++) {
            PaketAbgriff.vor(paket, true);
            PaketAbgriff.nach(paket);
        }
        return threads.getCurrentThreadAllocatedBytes() - vorher;
    }

    @Test
    void aPacketNobodyListensToAllocatesNothingWithoutAnySubscriber() {
        long bytes = angelegteBytes(new PaketBusTest.PaketA());

        System.out.println("Cost without subscriber: " + bytes + " bytes for " + DURCHLAEUFE + " Pakete");
        assertTrue(bytes < DURCHLAEUFE / 10, "without a subscriber nothing may be allocated per packet, measured: " + bytes + " Byte");
    }

    @Test
    void aPacketNobodyListensToAllocatesNothingEvenWhenOtherTypesAreSubscribed() {
        PaketBus.abonnieren(PaketBusTest.PaketB.class, PaketPhase.VOR, "anderer", (p, k) -> { });
        PaketBus.abonnieren(PaketBusTest.PaketB.class, PaketPhase.NACH, "anderer", (p, k) -> { });

        long bytes = angelegteBytes(new PaketBusTest.PaketA());

        System.out.println("Cost with subscribers of other types: " + bytes + " bytes for " + DURCHLAEUFE + " Pakete");
        assertTrue(bytes < DURCHLAEUFE / 10, "subscribers of other types must not make a packet more expensive, measured: " + bytes + " Byte");
    }

    @Test
    void aSubscribedPacketCostsOnlyTheTwoHeaders() {
        long[] zaehler = new long[1];
        PaketBus.abonnieren(PaketBusTest.PaketA.class, PaketPhase.VOR, "a", (p, k) -> zaehler[0]++);
        PaketBus.abonnieren(PaketBusTest.PaketA.class, PaketPhase.NACH, "a", (p, k) -> zaehler[0]++);

        long bytes = angelegteBytes(new PaketBusTest.PaketA());

        long jePaket = bytes / DURCHLAEUFE;
        System.out.println("Cost with subscriber: " + jePaket + " bytes per packet (VOR and NACH)");
        // A head has 56 bytes (three long, phase, direction, connection phase, direct; 40 bytes before adding direction and phase)
        assertTrue(jePaket <= 128, "at most two small heads per packet, measured: " + jePaket + " Byte");
    }

    @Test
    void theSeamIsFastEvenWithoutSubscribers() {
        PaketBusTest.PaketA paket = new PaketBusTest.PaketA();
        for (int i = 0; i < 50_000; i++) {
            PaketAbgriff.vor(paket, true);
            PaketAbgriff.nach(paket);
        }
        long start = System.nanoTime();
        for (int i = 0; i < DURCHLAEUFE; i++) {
            PaketAbgriff.vor(paket, true);
            PaketAbgriff.nach(paket);
        }
        long jePaket = (System.nanoTime() - start) / DURCHLAEUFE;

        System.out.println("Time without subscriber: " + jePaket + " ns je Paket");
        assertTrue(jePaket < 5_000, "generous limit against regressions (hundreds of packets per second), measured: " + jePaket + " ns");
    }
}
