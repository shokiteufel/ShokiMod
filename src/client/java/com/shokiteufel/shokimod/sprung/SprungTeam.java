package com.shokiteufel.shokimod.sprung;

import com.shokiteufel.shokimod.data.FeatureGate;
import com.shokiteufel.shokimod.handler.DungeonLauf;
import com.shokiteufel.shokimod.scanner.TabListScanner;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.PlayerInfo;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The dungeon teammates for the Leap Menu, like {@code DungeonListener.dungeonTeammates} in NoammAddons: from the tab list
 * ("[420] [MVP+] Name (Mage XXV)"), in the order in which they first appeared there; a dead player has "(DEAD)" instead of the class and keeps
 * the one they had. Independent of the Funny Map: the menu only needs its map in map mode.
 *
 * <p>It is read five times per second, and only while the Leap Menu is on and you are in a dungeon - otherwise the list stays empty.
 */
public final class SprungTeam {

    private static final Pattern ZEILE = Pattern.compile("^\\[\\d+\\] (?:\\[[^\\]]+\\] )*([A-Za-z0-9_]{1,16}) .*\\((\\w+)(?: (\\w+))?\\)$");
    private static final int TAKT = 4;
    /** The image of a head is re-read from the player list at most every two seconds */
    private static final long HAUT_NANOS = 2_000_000_000L;

    private static final List<SprungSpieler> TEAM = new ArrayList<>();
    private static int ticks;
    private static String ich = "";

    private SprungTeam() {
    }

    public static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(SprungTeam::tick);
    }

    private static void tick(Minecraft client) {
        if (!FeatureGate.leapMenu() || client == null || client.level == null || client.player == null || !DungeonLauf.imDungeon()) {
            if (!TEAM.isEmpty()) {
                TEAM.clear();
                SprungMenue.dungeonVorbei();
            }
            return;
        }
        if (++ticks < TAKT) return;
        ticks = 0;
        ich = client.getUser() == null ? "" : client.getUser().getName();
        lesen(TEAM, TabListScanner.lastLines());
        long jetzt = System.nanoTime();
        for (int i = 0, n = TEAM.size(); i < n; i++) {
            SprungSpieler s = TEAM.get(i);
            if (s.haut != null && jetzt - s.hautGelesen < HAUT_NANOS) continue;
            if (client.getConnection() == null) break;
            PlayerInfo info = client.getConnection().getPlayerInfo(s.name);
            if (info != null) {
                s.haut = info.getSkin();
                s.hautGelesen = jetzt;
            }
        }
    }

    /**
     * Read the lines of the tab list into the list: new ones are appended at the end, known ones are set to alive or dead, and a named
     * class replaces the old one (with "(DEAD)" the old one stays). Pure calculation.
     */
    static void lesen(List<SprungSpieler> bestand, List<String> zeilen) {
        if (zeilen == null) return;
        for (String zeile : zeilen) {
            if (zeile == null) continue;
            Matcher m = ZEILE.matcher(zeile.strip());
            if (!m.matches()) continue;
            String name = m.group(1);
            boolean tot = "DEAD".equals(m.group(2));
            SprungSpieler s = finden(bestand, name);
            if (s == null) {
                bestand.add(new SprungSpieler(name, tot ? SprungKlasse.LEER : SprungKlasse.aus(m.group(2)), tot));
            } else {
                if (!tot) s.klasse = SprungKlasse.aus(m.group(2));
                s.tot = tot;
            }
        }
    }

    private static SprungSpieler finden(List<SprungSpieler> bestand, String name) {
        for (SprungSpieler s : bestand) {
            if (s.name.equals(name)) return s;
        }
        return null;
    }

    /** All teammates in the order of the tab list, yourself included (do not modify) */
    public static List<SprungSpieler> alle() {
        return TEAM;
    }

    /** Yourself, or null (not in the tab list yet) */
    public static SprungSpieler ich() {
        return finden(TEAM, ich);
    }

    /** The other teammates in the order of the tab list (a new list) */
    public static List<SprungSpieler> andere() {
        List<SprungSpieler> aus = new ArrayList<>(TEAM.size());
        for (SprungSpieler s : TEAM) {
            if (!s.name.equals(ich)) aus.add(s);
        }
        return aus;
    }

    /** The teammate with this name (ignoring upper and lower case), or null */
    public static SprungSpieler mitName(String name) {
        for (SprungSpieler s : TEAM) {
            if (s.name.equalsIgnoreCase(name)) return s;
        }
        return null;
    }
}
