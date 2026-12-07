package com.shokiteufel.shokimod.paket.zustand;

/** Macht Anmelden und Zurücksetzen der Spiegel für Tests in anderen Paketen erreichbar (beides ist bewusst nicht öffentlich). */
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
