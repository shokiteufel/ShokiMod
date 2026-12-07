package com.shokiteufel.shokimod.scanner;

import com.shokiteufel.shokimod.ShokiMod;
import com.shokiteufel.shokimod.data.GameState;
import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.util.SpawnRoutes;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/**
 * Die Runde in den Glacite Tunnels: immer der nächste Punkt, dann der übernächste.
 *
 * Eine Spawn-Runde läuft man im Kreis, bis ein Schacht aufgeht. Deshalb führt die
 * Mod nicht zum nächstgelegenen Punkt - der wäre der, an dem man gerade steht -,
 * sondern der Reihe nach: Punkt fünf, dann sechs, dann sieben. Hinter dem letzten
 * fängt sie wieder vorn an.
 *
 * Welche Runde gilt, entscheidet die Entfernung: Wer in ihrer Nähe steht, läuft sie.
 * So braucht es keine Gebietsabfrage, die an einem Namen hängt, den Hypixel morgen
 * anders schreibt - und eine zweite Runde für ein anderes Gebiet stört nicht.
 */
public final class RouteGuide {

    /**
     * So nah muss man an einen Punkt, damit er als abgehakt gilt: zwei Blöcke ringsum.
     *
     * Also das 5x5x5 um den Punkt. Beim Hineinlaufen soll er früh genug umspringen,
     * damit die Linie schon weiterzeigt, während man noch ankommt.
     */
    private static final int REACHED_BLOCKS = 2;
    /** So weit darf die nächste Runde entfernt sein, damit sie überhaupt gilt */
    private static final double ROUTE_NEAR = 300.0;
    /**
     * Zehnmal je Sekunde.
     *
     * Der Punkt selbst läuft nicht weg, aber man läuft an ihm vorbei: Je seltener
     * gesehen wird, desto später springt die Linie weiter, obwohl man schon dort ist.
     */
    private static final int INTERVAL_TICKS = 2;

    private static SpawnRoutes.Route route = null;
    private static int index = 0;
    private static int ticks = 0;

    private RouteGuide() {
    }

    public static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(RouteGuide::tick);
    }

    /** Der Punkt, zu dem gerade geführt wird - oder null */
    public static BlockPos target() {
        if (route == null || !enabled(route)) return null;
        return route.points().get(index % route.points().size());
    }

    /**
     * Der Punkt danach - oder null.
     *
     * Er steht in einer anderen Farbe daneben, damit man schon sieht, wohin es weitergeht,
     * bevor man am nächsten ankommt. Bei einer Runde aus einem einzigen Punkt gibt es
     * keinen zweiten.
     */
    public static BlockPos following() {
        if (route == null || !enabled(route)) return null;
        if (route.points().size() < 2) return null;
        return route.points().get((index + 1) % route.points().size());
    }

    /** Die Farbe der laufenden Runde */
    public static int colour() {
        return route == null ? 0xFF55FF55 : route.argb();
    }

    /** Der wievielte Punkt von wie vielen - für die Beschriftung */
    public static String progress() {
        if (route == null) return "";
        return (index % route.points().size() + 1) + "/" + route.points().size();
    }

    /** Ist der Schalter dieser Runde an? Fehlt die Angabe, gilt der der Spawn-Runde */
    static boolean enabled(SpawnRoutes.Route route) {
        if ("coal".equals(route.setting())) return ModConfig.INSTANCE.mining.coalRoute;
        return ModConfig.INSTANCE.mining.spawnRoute;
    }

    /** Gilt die Runde in dieser Welt? Leer heißt: in jeder */
    static boolean inWorld(SpawnRoutes.Route route) {
        String world = route.world();
        if (world == null || world.isEmpty()) return true;
        String map = GameState.Server.map;
        return map != null && map.toLowerCase(java.util.Locale.ROOT).contains(world.toLowerCase(java.util.Locale.ROOT));
    }

    private static void tick(Minecraft client) {
        if (!(ModConfig.INSTANCE.mining.spawnRoute || ModConfig.INSTANCE.mining.coalRoute)
                || client.player == null || client.level == null || !GameState.Server.isSkyblock()) {
            route = null;
            return;
        }
        if (++ticks < INTERVAL_TICKS) return;
        ticks = 0;

        Vec3 at = client.player.position();
        List<String> sidebar = com.shokiteufel.shokimod.util.ScoreboardUtils.getSidebarLines(client);
        SpawnRoutes.Route passend = nearest(at, sidebar);
        if (passend == null) {
            // Steht man mitten in einer Runde und sie gilt trotzdem nicht, liegt es am
            // Gebiet. Einmal je Zone ins Log, damit man den Namen nachsehen kann statt
            // zu raten, wie Hypixel die Zeile gerade schreibt
            if (route != null || nearest(at, List.of()) != null) meldeZone(sidebar);
            route = null;
            return;
        }
        if (route == null || !route.name().equals(passend.name())) {
            route = passend;
            // Angefangen wird beim nächstgelegenen Punkt: Wer mittendrin einsteigt,
            // soll nicht erst zum Anfang der Runde zurückgeschickt werden
            index = closestIndex(passend, at);
            ShokiMod.LOGGER.info("[Route] {} taken up at point {}", passend.name(), index + 1);
        }

        BlockPos ziel = route.points().get(index % route.points().size());
        if (reached(client.player.blockPosition(), ziel)) {
            index = (index + 1) % route.points().size();
        }
    }

    /** Die zuletzt gemeldete Zone - damit dieselbe nicht in jeder Sekunde im Log steht */
    private static String gemeldet = "";

    private static void meldeZone(List<String> sidebar) {
        StringBuilder zonen = new StringBuilder();
        for (int i = 0; i < sidebar.size(); i++) {
            String zeile = com.shokiteufel.shokimod.util.ScoreboardUtils.stripColor(sidebar.get(i)).trim();
            if (zeile.isEmpty()) continue;
            if (!zonen.isEmpty()) zonen.append(" | ");
            zonen.append(zeile);
        }
        String text = zonen.toString();
        if (text.equals(gemeldet)) return;
        gemeldet = text;
        ShokiMod.LOGGER.info("[Route] a round is near but its area does not match. Sidebar: {}", text);
    }

    /** Steht man im 3x3x3 um den Punkt? */
    static boolean reached(BlockPos where, BlockPos point) {
        return Math.abs(where.getX() - point.getX()) <= REACHED_BLOCKS
                && Math.abs(where.getY() - point.getY()) <= REACHED_BLOCKS
                && Math.abs(where.getZ() - point.getZ()) <= REACHED_BLOCKS;
    }

    /**
     * Steht in der Seitenleiste das Gebiet dieser Runde?
     *
     * Die Seitenleiste nennt die Zone, in der man steht - "⏣ Glacite Tunnels". Eine
     * Runde ohne Gebietsangabe fällt auf die Entfernung zurück; eine mit Angabe gilt
     * nur dort, auch wenn man von außerhalb in ihre Nähe kommt.
     */
    static boolean inArea(List<String> areas, List<String> sidebar) {
        if (areas == null || areas.isEmpty()) return true;

        for (int i = 0; i < areas.size(); i++) {
            String gesucht = areas.get(i).toLowerCase(java.util.Locale.ROOT).trim();
            if (gesucht.isEmpty()) continue;
            for (int j = 0; j < sidebar.size(); j++) {
                // Die Seitenleiste kommt mit Farbcodes: "§7⏣ §bGlacite §bTunnels". Ohne
                // sie zu entfernen, findet kein Vergleich je ein zusammenhängendes Wort
                String zeile = com.shokiteufel.shokimod.util.ScoreboardUtils
                        .stripColor(sidebar.get(j)).toLowerCase(java.util.Locale.ROOT);
                if (zeile.contains(gesucht)) return true;
            }
        }
        return false;
    }

    /** Die Runde, deren nächster Punkt am nächsten liegt - oder keine */
    static SpawnRoutes.Route nearest(Vec3 at, Minecraft client) {
        List<String> sidebar = com.shokiteufel.shokimod.util.ScoreboardUtils.getSidebarLines(client);
        return nearest(at, sidebar);
    }

    static SpawnRoutes.Route nearest(Vec3 at, List<String> sidebar) {
        SpawnRoutes.Route beste = null;
        double bester = ROUTE_NEAR * ROUTE_NEAR;

        List<SpawnRoutes.Route> alle = SpawnRoutes.all();
        for (int i = 0; i < alle.size(); i++) {
            SpawnRoutes.Route kandidat = alle.get(i);
            // Eine Runde mit Gebiet gilt nur dort - egal wie nah ihre Punkte liegen
            if (!enabled(kandidat) || !inWorld(kandidat)) continue;
            if (!inArea(kandidat.areas(), sidebar)) continue;
            for (BlockPos point : kandidat.points()) {
                double abstand = at.distanceToSqr(point.getX() + 0.5, point.getY() + 0.5, point.getZ() + 0.5);
                if (abstand < bester) {
                    bester = abstand;
                    beste = kandidat;
                }
            }
        }
        return beste;
    }

    /** Der Punkt der Runde, der am nächsten liegt */
    static int closestIndex(SpawnRoutes.Route route, Vec3 at) {
        int beste = 0;
        double bester = Double.MAX_VALUE;
        for (int i = 0; i < route.points().size(); i++) {
            BlockPos point = route.points().get(i);
            double abstand = at.distanceToSqr(point.getX() + 0.5, point.getY() + 0.5, point.getZ() + 0.5);
            if (abstand < bester) {
                bester = abstand;
                beste = i;
            }
        }
        return beste;
    }
}
