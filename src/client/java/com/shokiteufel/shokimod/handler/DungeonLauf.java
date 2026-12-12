package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.data.FeatureGate;
import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.dungeonkarte.Raster;
import com.shokiteufel.shokimod.dungeonkarte.Stockwerk;
import com.shokiteufel.shokimod.scanner.TabListScanner;
import com.shokiteufel.shokimod.util.ScoreboardUtils;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;

import java.util.List;

/**
 * Are you currently in a dungeon run? The answer for displays that should give way during a run (Profit Tracker: "Hide in Dungeons")
 * and for the dungeon log - plus whether you are in the boss room (outside the grid rectangle) and on which floor.
 *
 * The dungeon is detected as for "Hide Players" ({@link HidePlayers#detectDungeon}): tab list "Dungeon: Catacombs" or sidebar
 * "The Catacombs (F7)". It is read five times a second and only while a setting needs the answer - otherwise it costs nothing.
 */
public final class DungeonLauf {

    private static final int CHECK_TICKS = 4;
    /** Outside this rectangle (blocks) you are no longer in the grid but in the boss room or somewhere else (as in the Funny Map) */
    private static final int BOSS_GRENZE_MIN = Raster.START - 40;
    private static final int BOSS_GRENZE_MAX = Raster.START + 10 * (Raster.RAUM / 2) + 40;

    // Read by the chunk drawing threads (I hate doors): hence volatile
    private static volatile boolean drin;
    private static volatile boolean imBoss;
    private static Integer stockwerk;
    private static int ticks;

    private DungeonLauf() {
    }

    public static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(DungeonLauf::tick);
    }

    /** Does a setting currently need the answer? */
    private static boolean gebraucht() {
        return ModConfig.INSTANCE.profit.hideInDungeons || FeatureGate.dungeonLog() || FeatureGate.iHateDoors() || FeatureGate.leapMenu()
                || FeatureGate.chatFiltersDungeon();
    }

    private static void tick(Minecraft client) {
        if (!gebraucht()) {
            zuruecksetzen();
            return;
        }
        if (++ticks < CHECK_TICKS) return;
        ticks = 0;
        if (client == null || client.level == null || client.player == null) {
            zuruecksetzen();
            return;
        }
        List<String> seite = ScoreboardUtils.getSidebarLines(client);
        drin = HidePlayers.detectDungeon(TabListScanner.lastLines(), seite);
        if (!drin) {
            imBoss = false;
            stockwerk = null;
            return;
        }
        double x = client.player.getX();
        double z = client.player.getZ();
        imBoss = x < BOSS_GRENZE_MIN || x > BOSS_GRENZE_MAX || z < BOSS_GRENZE_MIN || z > BOSS_GRENZE_MAX;
        for (String zeile : seite) {
            Integer f = Stockwerk.aus(ScoreboardUtils.stripColor(zeile));
            if (f != null) {
                stockwerk = f;
                break;
            }
        }
    }

    private static void zuruecksetzen() {
        drin = false;
        imBoss = false;
        stockwerk = null;
    }

    /** Are you in a dungeon? Only valid while a setting asks about it; otherwise always false */
    public static boolean imDungeon() {
        return drin;
    }

    /** Are you in the boss room (outside the grid)? Only valid in the dungeon and while a setting asks about it */
    public static boolean imBoss() {
        return imBoss;
    }

    /** The floor (0 = Entrance, 1 to 7), or null if unknown or not in the dungeon */
    public static Integer stockwerk() {
        return stockwerk;
    }
}
