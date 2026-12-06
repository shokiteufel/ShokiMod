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
 * Dojo > Stamina helper (Idee und Regeln von Skyblocker, StaminaTestHelper): Im Test of Stamina rasen Waende mit Loechern auf den Spieler zu, durch die er laufen muss.
 * Der Helfer faerbt die Loecher ein: gruen, solange das Loch noch auf einen zukommt, orange, sobald man schon durch die Wand ist (das Loch entfernt sich).
 *
 * So wird gesucht (jede dritte Tick): Zuerst die Mitte der Arena - der erste Block aus gemeisseltem Stein in der Naehe unter den Fuessen. Dann alle Bloecke in der
 * Ebene ueber ihr (30 x 30), die nicht Luft sind: Liegen davon mindestens 13 in einer Reihe (gleiches x oder gleiches z), ist das eine Wand, fuenf Bloecke hoch. In jeder
 * Wand werden die Luftbloecke gesucht, die oben, links, rechts oder unten an Stein stossen - daraus die Ecken der Loecher. Aus dem Vergleich mit dem letzten Mal folgt,
 * aus welcher Richtung ein Loch kommt (bewegt es sich um einen Block, ist es das alte Loch eine Stelle weiter).
 *
 * Die ganze Suche ist rein (ein {@link Grid} statt der Welt) und deshalb ohne Spiel an einem Testgitter pruefbar; {@link #tick} liest die Welt und {@link #emitGizmos}
 * zeichnet.
 */
public final class DojoStamina {

    /** Wie viele Bloecke in einer Reihe eine Wand ausmachen (Skyblocker: 13) und wie hoch die Wand ueber ihrer untersten Reihe reicht (5) */
    static final int WALL_THRESHOLD = 13;
    static final int WALL_HEIGHT = 5;
    /** Die Mitte wird in diesem Umkreis um den Spieler gesucht: waagrecht +-10, die fuenf Bloecke unter seinen Fuessen */
    static final int CENTRE_RADIUS = 10;
    static final int CENTRE_DEPTH = 5;
    /** Die Waende werden in diesem Umkreis um die Mitte gesucht: x und z von -15 bis unter +15 */
    static final int SCAN_RADIUS = 15;
    /** Alle so viele Ticks wird gesucht (Skyblocker: 3) */
    static final int UPDATE_TICKS = 3;
    /** Gruen (kommt auf einen zu) und orange (schon durch), beide mit 30 % Deckkraft wie bei Skyblocker */
    private static final int INCOMING_ARGB = 0x4D00FF00;
    private static final int OUTGOING_ARGB = 0x4DFFA300;
    private static final int LOG_MAX = 8;

    // ------------------------------------------------------------------ Bausteine der Suche (rein)

    /** Die Welt, wie die Suche sie sieht: Luft oder nicht, und ob der Block gemeisselter Stein ist (die Mitte) */
    interface Grid {
        boolean air(int x, int y, int z);

        boolean chiselled(int x, int y, int z);
    }

    record Pos(int x, int y, int z) {
    }

    /** Ein Kasten aus ganzen Bloecken: von minX bis unter maxX usw. (so wie ein Spiel-AABB aus ganzen Bloecken) */
    record Box(int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {
        Box move(int dx, int dy, int dz) {
            return new Box(minX + dx, minY + dy, minZ + dz, maxX + dx, maxY + dy, maxZ + dz);
        }

        int sizeX() {
            return maxX - minX;
        }

        /** Der kleinste Kasten aus ganzen Bloecken, der beide Bloecke enthaelt */
        static Box encapsulating(Pos a, Pos b) {
            return new Box(Math.min(a.x(), b.x()), Math.min(a.y(), b.y()), Math.min(a.z(), b.z()),
                    Math.max(a.x(), b.x()) + 1, Math.max(a.y(), b.y()) + 1, Math.max(a.z(), b.z()) + 1);
        }

        /** Nach oben (dy > 0) oder unten (dy < 0) verlaengern */
        Box expandY(int dy) {
            return dy < 0 ? new Box(minX, minY + dy, minZ, maxX, maxY, maxZ) : new Box(minX, minY, minZ, maxX, maxY + dy, maxZ);
        }
    }

    /** Aus welcher Richtung ein Loch kommt: POSITIVE_X = von der Seite mit dem groesseren x (es wandert zu kleinerem x); NEW = noch nicht gesehen; UNCHANGED = steht still */
    enum Direction {
        POSITIVE_X, POSITIVE_Z, NEGATIVE_X, NEGATIVE_Z, NEW, UNCHANGED
    }

    private DojoStamina() {
    }

    /** Die Mitte der Arena: der erste Block aus gemeisseltem Stein im Umkreis um den Spieler (x, dann y, dann z durchsucht); null, wenn keiner da ist */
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

    /** Die Bloecke in der Ebene ueber der Mitte (30 x 30), die nicht Luft sind: die unterste Reihe der Waende */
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

    /** Die Waende: jede Reihe aus mindestens {@link #WALL_THRESHOLD} Bloecken mit gleichem x oder gleichem z, als Kasten fuenf Bloecke hoch */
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
     * Die Loecher in einer Wand. Gesucht werden Luftbloecke, die oben (Stein darueber oder oberste Reihe), links oder rechts (in Richtung der Wand) oder unten an Stein
     * stossen: oben links und oben rechts geben die obere Reihe eines Lochs, unten links seine Unterkante. Die Ecken werden der Reihe nach zusammengesetzt (Skyblocker:
     * die i-te mit der i-ten); die Reihenfolge der Suche (z, dann x, dann y) haelt sie beieinander.
     */
    static List<Box> holesIn(Grid grid, Box wall) {
        List<Box> holes = new ArrayList<>();
        // Die Wand verlaeuft in z-Richtung, wenn sie einen Block dick in x ist, sonst in x-Richtung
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
            // Fehlt eine Ecke, hoert die Suche auf (wie bei Skyblocker)
            if (topRight.size() <= i || bottomLeft.size() <= i) break;
            Box top = Box.encapsulating(topLeft.get(i), topRight.get(i));
            holes.add(top.expandY(bottomLeft.get(i).y() - topLeft.get(i).y()));
        }
        return holes;
    }

    /** Alle Loecher aller Waende rund um die Mitte */
    static List<Box> scan(Grid grid, Pos centre) {
        List<Box> holes = new ArrayList<>();
        for (Box wall : walls(wallBottoms(grid, centre))) holes.addAll(holesIn(grid, wall));
        return holes;
    }

    /**
     * Aus welcher Richtung kommt dieses Loch, verglichen mit den Loechern vom letzten Mal? Steht es wie vorher: UNCHANGED. War es vorher einen Block weiter in +x, ist es nach
     * -x gewandert, kommt also von +x (POSITIVE_X), usw.; war es nirgends: NEW.
     */
    static Direction directionOf(Box hole, Collection<Box> last) {
        if (last.contains(hole)) return Direction.UNCHANGED;
        if (last.contains(hole.move(1, 0, 0))) return Direction.POSITIVE_X;
        if (last.contains(hole.move(-1, 0, 0))) return Direction.NEGATIVE_X;
        if (last.contains(hole.move(0, 0, 1))) return Direction.POSITIVE_Z;
        if (last.contains(hole.move(0, 0, -1))) return Direction.NEGATIVE_Z;
        return Direction.NEW;
    }

    /** Die Richtungen aller Loecher: ein Loch, das still steht, behaelt seine alte Richtung (kannte man es nicht, gilt NEW) */
    static Map<Box, Direction> updateDirections(List<Box> holes, List<Box> last, Map<Box, Direction> lastDirections) {
        Map<Box, Direction> out = new HashMap<>();
        for (Box hole : holes) {
            Direction d = directionOf(hole, last);
            out.put(hole, d == Direction.UNCHANGED ? lastDirections.getOrDefault(hole, Direction.NEW) : d);
        }
        return out;
    }

    /** Kommt das Loch auf den Spieler zu (steht er vor ihm)? Ein neues oder stilles Loch ohne bekannte Richtung gilt als kommend */
    static boolean incoming(Box hole, Direction direction, int playerX, int playerZ) {
        return switch (direction) {
            case POSITIVE_X -> playerX < hole.minX();
            case POSITIVE_Z -> playerZ < hole.minZ();
            case NEGATIVE_X -> playerX > hole.maxX();
            case NEGATIVE_Z -> playerZ > hole.maxZ();
            default -> true;
        };
    }

    /** Ist das der gemeisselte Stein der Mitte? Nach dem Namen im Register, nicht nach einer Konstante des Spiels */
    static boolean isChiselledPath(String path) {
        return "chiseled_stone_bricks".equals(path);
    }

    // ------------------------------------------------------------------ Stand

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

    /** Ein neuer Test macht alles ungueltig. Gibt zurueck, ob geleert wurde */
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

    // ------------------------------------------------------------------ Spiel

    /** Laeuft der Helfer gerade: eingeschaltet, in der Arena und im Test of Stamina? */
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

    /** Einmal je Tick aus der Mob-Markierung gerufen; gesucht wird bei jedem dritten */
    public static void tick(Minecraft client) {
        if (client == null || client.level == null || client.player == null || !active()) return;
        syncGeneration(DojoState.generation());
        if (++ticks < UPDATE_TICKS) return;
        ticks = 0;

        Grid grid = gridOf(client.level);
        if (centre == null) {
            // Erst die Mitte finden; die Waende folgen im naechsten Durchgang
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

    /** Die Loecher zeichnen. Aus dem Bild gerufen (WorldTextRenderMixin) */
    public static void emitGizmos(Minecraft client) {
        if (client == null || client.level == null || client.player == null || holes.isEmpty() || !active()) return;
        syncGeneration(DojoState.generation());
        BlockPos feet = client.player.blockPosition();
        for (Box hole : holes) {
            Direction direction = directions.getOrDefault(hole, Direction.NEW);
            int argb = incoming(hole, direction, feet.getX(), feet.getZ()) ? INCOMING_ARGB : OUTGOING_ARGB;
            // Nicht durch Waende (ohne setAlwaysOnTop), wie bei Skyblocker
            Gizmos.cuboid(new AABB(hole.minX(), hole.minY(), hole.minZ(), hole.maxX(), hole.maxY(), hole.maxZ()), GizmoStyle.fill(argb));
        }
    }
}
