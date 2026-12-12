package com.shokiteufel.shokimod.paket;

/** Makes the bus's resetter reachable for tests in other packages (it is deliberately not public). */
public final class PaketTestHilfe {
    private PaketTestHilfe() {
    }

    public static void zuruecksetzen() {
        PaketBus.zuruecksetzenFuerTests();
    }
}
