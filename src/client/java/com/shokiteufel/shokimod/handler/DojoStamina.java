package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.ShokiMod;
import com.shokiteufel.shokimod.data.FeatureGate;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.world.phys.AABB;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Dojo > Stamina helper (idea and rules from Skyblocker, StaminaTestHelper): In the Test of Stamina walls with holes race towards the player, who has to run through them.
 * The helper colors in the holes: green as long as the hole is still coming towards you, orange once you are already through the wall (the hole is moving away).
 *
 * This is how the search works (every third tick): first the middle of the arena - the first block of chiseled stone nearby below your feet. Then all blocks in the
 * plane above it (30 x 30) that are not air: if at least 13 of them lie in one row (same x or same z), that is a wall, five blocks high. In each
 * wall the air blocks are searched that border stone above, left, right or below - from these come the corners of the holes. Comparing with the last time shows
 * from which direction a hole is coming (if it moves by one block, it is the old hole one position further on).
 *
 * The whole search is pure (a {@link Grid} instead of the world) and therefore testable on a test grid without the game; {@link #tick} reads the world and {@link #emitGizmos}
 * draws.
 */
public final class DojoStamina {

    /** How many blocks in a row make up a wall (Skyblocker: 13) and how high the wall reaches above its bottom row (5) */
    static final int WALL_THRESHOLD = 13;
    static final int WALL_HEIGHT = 5;
    /** The middle is searched for within this area around the player: horizontally +-10, the five blocks below their feet */
    static final int CENTRE_RADIUS = 10;
    static final int CENTRE_DEPTH = 5;
    /** The walls are searched for within this area around the middle: x and z from -15 to below +15 */
    static final int SCAN_RADIUS = 15;
    /** A search runs every this many ticks (Skyblocker: 3) */
    static final int UPDATE_TICKS = 3;
    /** Green (coming towards you) and orange (already through), both at 30% opacity as in Skyblocker */
    private static final int INCOMING_ARGB = 0x4D00FF00;
    private static final int OUTGOING_ARGB = 0x4DFFA300;
    private static final int LOG_MAX = 8;

    // ------------------------------------------------------------------ Building blocks of the search (pure)

    /** The world as the search sees it: air or not, and whether the block is chiseled stone (the middle) */
    interface Grid {
        boolean air(int x, int y, int z);

        boolean chiselled(int x, int y, int z);
    }

    record Pos(int x, int y, int z) {
    }

    /** A box of whole blocks: from minX to below maxX etc. (like a game AABB made of whole blocks) */
    record Box(int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {
        Box move(int dx, int dy, int dz) {
            return new Box(minX + dx, minY + dy, minZ + dz, maxX + dx, maxY + dy, maxZ + dz);
        }

        int sizeX() {
            return maxX - minX;
        }

        /** The smallest box of whole blocks that contains both blocks */
        static Box encapsulating(Pos a, Pos b) {
            return new Box(Math.min(a.x(), b.x()), Math.min(a.y(), b.y()), Math.min(a.z(), b.z()),
                    Math.max(a.x(), b.x()) + 1, Math.max(a.y(), b.y()) + 1, Math.max(a.z(), b.z()) + 1);
        }

        /** Extend upwards (dy > 0) or downwards (dy < 0) */
        Box expandY(int dy) {
            return dy < 0 ? new Box(minX, minY + dy, minZ, maxX, maxY, maxZ) : new Box(minX, minY, minZ, maxX, maxY + dy, maxZ);
        }
    }

    /** From which direction a hole is coming: POSITIVE_X = from the side with the larger x (it moves towards smaller x); NEW = not seen yet; UNCHANGED = standing still */
    enum Direction {
        POSITIVE_X, POSITIVE_Z, NEGATIVE_X, NEGATIVE_Z, NEW, UNCHANGED
    }

    private DojoStamina() {
    }

    /** The middle of the arena: the first block of chiseled stone in the area around the player (searched by x, then y, then z); null if none is there */
    static Pos findCentre(Grid grid, int px, int py, int pz) {
        for (int x = px - CENTRE_RADIUS; x < px + CENTRE_RADIUS; x++) {
            for (int y = py - CENTRE_DEPTH; y < py; y++) {
                for (int z = pz - CENTRE_RADIUS; z < pz + CENTRE_RADIUS; z++) {
                    if (grid.chiselled(x, y, z)) return new Pos(x, y, z);
                }
            }
        }
        return null;
    }

    /** The blocks in the plane above the middle (30 x 30) that are not air: the bottom row of the walls */
    static List<Pos> wallBottoms(Grid grid, Pos centre) {
        List<Pos> out = new ArrayList<>();
        int y = centre.y() + 1;
        for (int x = centre.x() - SCAN_RADIUS; x < centre.x() + SCAN_RADIUS; x++) {
            for (int z = centre.z() - SCAN_RADIUS; z < centre.z() + SCAN_RADIUS; z++) {
                if (!grid.air(x, y, z)) out.add(new Pos(x, y, z));
            }
        }
        return out;
    }

    /** The walls: every row of at least {@link #WALL_THRESHOLD} blocks with the same x or the same z, as a box five blocks high */
    static List<Box> walls(List<Pos> bottoms) {
        TreeMap<Integer, List<Pos>> byX = new TreeMap<>();
        TreeMap<Integer, List<Pos>> byZ = new TreeMap<>();
        for (Pos p : bottoms) {
            byX.computeIfAbsent(p.x(), k -> new ArrayList<>()).add(p);
            byZ.computeIfAbsent(p.z(), k -> new ArrayList<>()).add(p);
        }
        List<Box> out = new ArrayList<>();
        for (List<Pos> line : byX.values()) {
            if (line.size() >= WALL_THRESHOLD) out.add(wallBox(line));
        }
        for (List<Pos> line : byZ.values()) {
            if (line.size() >= WALL_THRESHOLD) out.add(wallBox(line));
        }
        return out;
    }

    private static Box wallBox(List<Pos> wall) {
        Pos first = wall.get(0);
        int minX = first.x();
        int minZ = first.z();
        int maxX = minX;
        int maxZ = minZ;
        for (Pos p : wall) {
            minX = Math.min(minX, p.x());
            minZ = Math.min(minZ, p.z());
            maxX = Math.max(maxX, p.x());
            maxZ = Math.max(maxZ, p.z());
        }
        return Box.encapsulating(new Pos(minX, first.y(), minZ), new Pos(maxX, first.y() + WALL_HEIGHT, maxZ));
    }

    /**
     * The holes in a wall. Air blocks are searched that border stone above (stone above them or top row), left or right (in the direction of the wall) or below:
     * top left and top right give the upper row of a hole, bottom left its lower edge. The corners are put together in order (Skyblocker:
     * the i-th with the i-th); the order of the search (z, then x, then y) keeps them together.
     */
    static List<Box> holesIn(Grid grid, Box wall) {
        List<Box> holes = new ArrayList<>();
        // The wall runs in the z direction if it is one block thick in x, otherwise in the x direction
        int dx = wall.sizeX() == 1 ? 0 : 1;
        int dz = wall.sizeX() == 1 ? 1 : 0;
        List<Pos> topLeft = new ArrayList<>();
        List<Pos> topRight = new ArrayList<>();
        List<Pos> bottomLeft = new ArrayList<>();
        for (int z = wall.minZ(); z < wall.maxZ(); z++) {
            for (int x = wall.minX(); x < wall.maxX(); x++) {
                for (int y = wall.minY(); y < wall.maxY(); y++) {
                    if (!grid.air(x, y, z)) continue;
                    boolean top = y == wall.maxY() - 1 || !grid.air(x, y + 1, z);
                    boolean bottom = !grid.air(x, y - 1, z);
                    boolean left = !grid.air(x + dx, y, z + dz);
                    boolean right = !grid.air(x - dx, y, z - dz);
                    if (top) {
                        if (left) topLeft.add(new Pos(x, y, z));
                        if (right) topRight.add(new Pos(x, y, z));
                    }
                    if (bottom && left) bottomLeft.add(new Pos(x, y, z));
                }
            }
        }
        for (int i = 0; i < topLeft.size(); i++) {
            // If a corner is missing, the search stops (as in Skyblocker)
            if (topRight.size() <= i || bottomLeft.size() <= i) break;
            Box top = Box.encapsulating(topLeft.get(i), topRight.get(i));
            holes.add(top.expandY(bottomLeft.get(i).y() - topLeft.get(i).y()));
        }
        return holes;
    }

    /** All holes of all walls around the middle */
    static List<Box> scan(Grid grid, Pos centre) {
        List<Box> holes = new ArrayList<>();
        for (Box wall : walls(wallBottoms(grid, centre))) holes.addAll(holesIn(grid, wall));
        return holes;
    }

    /**
     * From which direction is this hole coming, compared with the holes from last time? If it is where it was before: UNCHANGED. If before it was one block further in +x, it has moved towards
     * -x, so it comes from +x (POSITIVE_X), etc.; if it was nowhere: NEW.
     */
    static Direction directionOf(Box hole, Collection<Box> last) {
        if (last.contains(hole)) return Direction.UNCHANGED;
        if (last.contains(hole.move(1, 0, 0))) return Direction.POSITIVE_X;
        if (last.contains(hole.move(-1, 0, 0))) return Direction.NEGATIVE_X;
        if (last.contains(hole.move(0, 0, 1))) return Direction.POSITIVE_Z;
        if (last.contains(hole.move(0, 0, -1))) return Direction.NEGATIVE_Z;
        return Direction.NEW;
    }

    /** The directions of all holes: a hole that stands still keeps its old direction (if it was not known, NEW applies) */
    static Map<Box, Direction> updateDirections(List<Box> holes, List<Box> last, Map<Box, Direction> lastDirections) {
        Map<Box, Direction> out = new HashMap<>();
        for (Box hole : holes) {
            Direction d = directionOf(hole, last);
            out.put(hole, d == Direction.UNCHANGED ? lastDirections.getOrDefault(hole, Direction.NEW) : d);
        }
        return out;
    }

    /** Is the hole coming towards the player (are they standing in front of it)? A new or still hole without a known direction counts as coming */
    static boolean incoming(Box hole, Direction direction, int playerX, int playerZ) {
        return switch (direction) {
            case POSITIVE_X -> playerX < hole.minX();
            case POSITIVE_Z -> playerZ < hole.minZ();
            case NEGATIVE_X -> playerX > hole.maxX();
            case NEGATIVE_Z -> playerZ > hole.maxZ();
            default -> true;
        };
    }

    /** Is this the chiseled stone of the middle? By the name in the registry, not by a constant of the game */
    static boolean isChiselledPath(String path) {
        return "chiseled_stone_bricks".equals(path);
    }

    // ------------------------------------------------------------------ State

    private static Pos centre = null;
    private static List<Box> holes = new ArrayList<>();
    private static List<Box> lastHoles = new ArrayList<>();
    private static Map<Box, Direction> directions = new HashMap<>();
    private static int ticks = 0;
    private static int generation = -1;
    private static int logged = 0;
    private static String lastLog = "";

    static void clear() {
        centre = null;
        holes = new ArrayList<>();
        lastHoles = new ArrayList<>();
        directions = new HashMap<>();
        ticks = 0;
        generation = -1;
        logged = 0;
        lastLog = "";
    }

    /** A new test invalidates everything. Returns whether it was cleared */
    static boolean syncGeneration(int current) {
        if (current == generation) return false;
        clear();
        generation = current;
        return true;
    }

    static Pos centre() {
        return centre;
    }

    static List<Box> holes() {
        return holes;
    }

    // ------------------------------------------------------------------ Game

    /** Is the helper currently running: switched on, in the arena and in the Test of Stamina? */
    public static boolean active() {
        return FeatureGate.dojoStamina() && DojoState.inArena() && DojoState.challenge() == DojoState.Challenge.STAMINA;
    }

    private static Grid gridOf(ClientLevel level) {
        BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
        return new Grid() {
            @Override
            public boolean air(int x, int y, int z) {
                return level.getBlockState(at.set(x, y, z)).isAir();
            }

            @Override
            public boolean chiselled(int x, int y, int z) {
                return isChiselledPath(BuiltInRegistries.BLOCK.getKey(level.getBlockState(at.set(x, y, z)).getBlock()).getPath());
            }
        };
    }

    /** Called once per tick from the mob highlighting; a search runs on every third */
    public static void tick(Minecraft client) {
        if (client == null || client.level == null || client.player == null || !active()) return;
        syncGeneration(DojoState.generation());
        if (++ticks < UPDATE_TICKS) return;
        ticks = 0;

        Grid grid = gridOf(client.level);
        if (centre == null) {
            // First find the middle; the walls follow in the next pass
            BlockPos feet = client.player.blockPosition();
            centre = findCentre(grid, feet.getX(), feet.getY(), feet.getZ());
            if (centre != null && logged < LOG_MAX) {
                logged++;
                ShokiMod.LOGGER.info("[Dojo] Stamina: arena centre found at {} {} {}", centre.x(), centre.y(), centre.z());
            }
            return;
        }
        List<Box> wallList = walls(wallBottoms(grid, centre));
        List<Box> found = new ArrayList<>();
        for (Box wall : wallList) found.addAll(holesIn(grid, wall));
        lastHoles = holes;
        holes = found;
        directions = updateDirections(holes, lastHoles, directions);
        String key = holes.size() + "/" + wallList.size();
        if (!key.equals(lastLog) && logged < LOG_MAX) {
            lastLog = key;
            logged++;
            ShokiMod.LOGGER.info("[Dojo] Stamina: {} holes in {} walls", holes.size(), wallList.size());
        }
    }

    /** Draw the holes. Called from the frame (WorldTextRenderMixin) */
    public static void emitGizmos(Minecraft client) {
        if (client == null || client.level == null || client.player == null || holes.isEmpty() || !active()) return;
        syncGeneration(DojoState.generation());
        BlockPos feet = client.player.blockPosition();
        for (Box hole : holes) {
            Direction direction = directions.getOrDefault(hole, Direction.NEW);
            int argb = incoming(hole, direction, feet.getX(), feet.getZ()) ? INCOMING_ARGB : OUTGOING_ARGB;
            // Not through walls (without setAlwaysOnTop), as in Skyblocker
            Gizmos.cuboid(new AABB(hole.minX(), hole.minY(), hole.minZ(), hole.maxX(), hole.maxY(), hole.maxZ()), GizmoStyle.fill(argb));
        }
    }
}
