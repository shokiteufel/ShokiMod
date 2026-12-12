package com.shokiteufel.shokimod.dungeonkarte;

/**
 * How far along a room is. The order is important: what can happen to a room is listed from "everything done" to "never seen" -
 * {@link Raster#vonKarte} only adopts a state of the Hypixel map if it is further to the front than the remembered one.
 */
public enum Zustand {
    GRUEN, GERAEUMT, ENTDECKT, FEHLGESCHLAGEN, GESCHLOSSEN, UNENTDECKT
}
