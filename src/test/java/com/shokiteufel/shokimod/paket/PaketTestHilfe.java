package com.shokiteufel.shokimod.paket;

/** Macht den Zurücksetzer des Busses für Tests in anderen Paketen erreichbar (er ist bewusst nicht öffentlich). */
public final class PaketTestHilfe {
    private PaketTestHilfe() {
    }

    public static void zuruecksetzen() {
        PaketBus.zuruecksetzenFuerTests();
    }
}
