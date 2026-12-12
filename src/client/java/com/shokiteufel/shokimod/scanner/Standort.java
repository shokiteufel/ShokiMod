package com.shokiteufel.shokimod.scanner;

import com.shokiteufel.shokimod.util.TextCodes;
import com.shokiteufel.shokimod.data.ModConstants;
import java.util.List;

/**
 * Area, server ID and game mode from the lines Hypixel delivers. Pure (no Minecraft classes), so that a recording can test it.
 *
 * <p>Hypixel puts area and server into the tab list as display names of invisible entries ("Area: Garden", "Server: mini123A") and
 * repeats them about every second; the game mode is in the title of the sidebar ("SKYBLOCK"). The {@link LocationScanner} gets them from
 * the packets (display name changed, sidebar changed) and only polls as long as no packets arrive.
 */
final class Standort {

    /** Area and server ID from a list of lines; null per field if there is no matching line. */
    record Treffer(String gebiet, String serverId) {
    }

    private Standort() {
    }

    /** The area if the line is an Area line with content, otherwise null. */
    static String gebiet(String zeile) {
        return hinter(zeile, ModConstants.TAB_AREA_PREFIX);
    }

    /** The server ID if the line is a Server line with content, otherwise null. */
    static String serverId(String zeile) {
        return hinter(zeile, ModConstants.TAB_SERVER_PREFIX);
    }

    /** Does the line say anything about the location? Cheap pre-check before anyone does something with it. */
    static boolean istStandortZeile(String zeile) {
        return gebiet(zeile) != null || serverId(zeile) != null;
    }

    /** The first Area and the first Server line of the list (as the polling so far: the upper one wins). */
    static Treffer ausZeilen(List<String> zeilen) {
        String gebiet = null;
        String server = null;
        for (String zeile : zeilen) {
            if (gebiet == null) {
                gebiet = gebiet(zeile);
            }
            if (server == null) {
                server = serverId(zeile);
            }
            if (gebiet != null && server != null) {
                break;
            }
        }
        return new Treffer(gebiet, server);
    }

    /**
     * The game mode from the title of the sidebar: {@code SKYBLOCK}, otherwise {@code Unknown}. An empty title (shortly after a world change
     * there is no sidebar yet) says nothing and yields null: then the last value stays, otherwise the display would flicker.
     */
    static String spielart(String titel) {
        String sauber = titel == null ? "" : TextCodes.stripLegacy(titel).trim();
        if (sauber.isEmpty()) {
            return null;
        }
        return ModConstants.containsIgnoreCase(sauber, ModConstants.SIDEBAR_SKYBLOCK_TITLE) ? ModConstants.GAME_TYPE_SKYBLOCK : "Unknown";
    }

    private static String hinter(String zeile, String vorsilbe) {
        if (zeile == null) {
            return null;
        }
        String t = zeile.trim();
        if (!ModConstants.startsWithIgnoreCase(t, vorsilbe)) {
            return null;
        }
        String rest = t.substring(vorsilbe.length()).trim();
        return rest.isEmpty() ? null : rest;
    }
}
