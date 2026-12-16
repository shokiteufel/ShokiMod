package com.shokiteufel.shokimod.scanner;

/** Lets the tests of the fishing profit window reach the rule for scrolled trees */
public final class CalcExportTreeAccess {

    private CalcExportTreeAccess() {
    }

    public static void keep(CalcExport.Screen before, CalcExport.Screen seen) {
        CalcExport.keepScrolledOut(before, seen);
    }
}
