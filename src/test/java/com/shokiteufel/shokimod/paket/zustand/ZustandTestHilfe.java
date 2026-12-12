package com.shokiteufel.shokimod.paket.zustand;

/** Makes registering and resetting the mirrors reachable for tests in other packages (both are deliberately not public). */
public final class ZustandTestHilfe {
    private ZustandTestHilfe() {
    }

    public static void anmelden() {
        PaketZustaende.anmelden();
    }

    public static void zuruecksetzen() {
        PaketZustaende.zuruecksetzenFuerTests();
    }
}
