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
 * The round in the Glacite Tunnels: always the next point, then the one after that.
 *
 * A spawn round is walked in a circle until a shaft opens. That is why the
 * mod does not lead to the nearest point - that would be the one you are standing on -
 * but in order: point five, then six, then seven. After the last one
 * it starts over from the beginning.
 *
 * Which round applies is decided by distance: whoever stands near it walks it.
 * That way no area check is needed that hangs on a name which Hypixel may spell
 * differently tomorrow - and a second round for another area does not get in the way.
 */
public final class RouteGuide {

    /**
     * This close you have to get to a point for it to count as ticked off: two blocks all around.
     *
     * So the 5x5x5 around the point. Walking into it, it should switch early enough
     * that the line already points onward while you are still arriving.
     */
    private static final int REACHED_BLOCKS = 2;
    /** This far away the next round may be at most for it to apply at all */
    private static final double ROUTE_NEAR = 300.0;
    /**
     * Ten times per second.
     *
     * The point itself does not run away, but you walk past it: the less often
     * a look is taken, the later the line jumps onward although you are already there.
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

    /** The point currently being led to - or null */
    public static BlockPos target() {
        if (route == null || !enabled(route)) return null;
        return route.points().get(index % route.points().size());
    }

    /**
     * The point after that - or null.
     *
     * It is shown next to it in another color so that you can already see where it goes on
     * before you arrive at the next one. With a round made of a single point there is
     * no second one.
     */
    public static BlockPos following() {
        if (route == null || !enabled(route)) return null;
        if (route.points().size() < 2) return null;
        return route.points().get((index + 1) % route.points().size());
    }

    /** The color of the running round */
    public static int colour() {
        return route == null ? 0xFF55FF55 : route.argb();
    }

    /** Which point out of how many - for the label */
    public static String progress() {
        if (route == null) return "";
        return (index % route.points().size() + 1) + "/" + route.points().size();
    }

    /** Is the toggle of this round on? If the value is missing, that of the spawn round applies */
    static boolean enabled(SpawnRoutes.Route route) {
        if ("coal".equals(route.setting())) return ModConfig.INSTANCE.mining.coalRoute;
        return ModConfig.INSTANCE.mining.spawnRoute;
    }

    /** Does the round apply in this world? Empty means: in every one */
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
            // If you stand in the middle of a round and it still does not apply, it is due to the
            // area. Once per zone into the log, so the name can be looked up instead
            // of guessing how Hypixel currently writes the line
            if (route != null || nearest(at, List.of()) != null) meldeZone(sidebar);
            route = null;
            return;
        }
        if (route == null || !route.name().equals(passend.name())) {
            route = passend;
            // The start is at the nearest point: whoever joins midway
            // should not first be sent back to the beginning of the round
            index = closestIndex(passend, at);
            ShokiMod.LOGGER.info("[Route] {} taken up at point {}", passend.name(), index + 1);
        }

        BlockPos ziel = route.points().get(index % route.points().size());
        if (reached(client.player.blockPosition(), ziel)) {
            index = (index + 1) % route.points().size();
        }
    }

    /** The zone reported last - so that the same one is not in the log every second */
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

    /** Are you standing within the 3x3x3 around the point? */
    static boolean reached(BlockPos where, BlockPos point) {
        return Math.abs(where.getX() - point.getX()) <= REACHED_BLOCKS
                && Math.abs(where.getY() - point.getY()) <= REACHED_BLOCKS
                && Math.abs(where.getZ() - point.getZ()) <= REACHED_BLOCKS;
    }

    /**
     * Does the sidebar show the area of this round?
     *
     * The sidebar names the zone you are standing in - "⏣ Glacite Tunnels". A
     * round without an area falls back to distance; one with an area applies only
     * there, even if you get near it from outside.
     */
    static boolean inArea(List<String> areas, List<String> sidebar) {
        if (areas == null || areas.isEmpty()) return true;

        for (int i = 0; i < areas.size(); i++) {
            String gesucht = areas.get(i).toLowerCase(java.util.Locale.ROOT).trim();
            if (gesucht.isEmpty()) continue;
            for (int j = 0; j < sidebar.size(); j++) {
                // The sidebar comes with color codes: "§7⏣ §bGlacite §bTunnels". Without
                // removing them, no comparison ever finds a contiguous word
                String zeile = com.shokiteufel.shokimod.util.ScoreboardUtils
                        .stripColor(sidebar.get(j)).toLowerCase(java.util.Locale.ROOT);
                if (zeile.contains(gesucht)) return true;
            }
        }
        return false;
    }

    /** The round whose next point is nearest - or none */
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
            // A round with an area applies only there - no matter how close its points are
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

    /** The point of the round that is nearest */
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
