package com.shokiteufel.shokimod.scanner;

import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.util.Gemstones;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * The gemstone veins in the shaft, read from the blocks themselves.
 *
 * A vein is a clump of coloured glass. It is not looked up in a point list
 * from outside, but where it lies: in the loaded blocks. That has three
 * advantages. It works in every layout, including those for which nobody has written
 * down a route. It shows what is really there, not what could be there. And it
 * also finds the veins in the wall that cannot be seen from outside - those have no
 * air neighbour and are labelled as such.
 *
 * So that this does not cost the game: a section of 16x16x16 blocks is first
 * asked whether it could contain such a block at all (maybeHas only checks the
 * section's palette, not its 4096 blocks). Almost all sections drop out
 * right away; only the rest is counted through, and that once a second.
 */
public final class OreVeins {

    /** A vein: what it is, where it lies, how big it is */
    public record Vein(Gemstones.Kind kind, BlockPos anchor, AABB box, int size, boolean hidden, double distance) {
    }

    /** Once a second is enough: veins do not wander */
    private static final int SCAN_INTERVAL_TICKS = 20;
    /**
     * Ticking off runs twice a second, not once.
     *
     * Searching still happens only once a second - looking through the blocks is the
     * work. Whether you are standing at an already found vein, on the other hand, is just a few
     * distances, and they decide how quickly the marker moves on. A vein is
     * large and stands still: twice a second hits it, there is no walking past here as with
     * a corpse spot.
     */
    private static final int REACHED_INTERVAL_TICKS = 10;
    /** Nobody looks at more than this any more - and a shaft never has that many */
    private static final int MAX_VEINS = 40;
    /**
     * How far the search goes, in blocks.
     *
     * Fixed, not configurable: forty covers a shaft without the search running every
     * second over sections you will never be in.
     */
    private static final int RANGE = 40;
    /**
     * From this many blocks on a clump counts as a vein.
     *
     * Fixed, not configurable: smaller remnants stand around in every shaft and turn
     * the guidance into a paper chase over nothing but single blocks. Filtering happens
     * here and not when drawing, so that the box counts the same veins that are also
     * marked.
     */
    private static final int MIN_BLOCKS = 10;

    private static List<Vein> veins = List.of();
    private static int ticks = 0;
    private static int reachedTicks = 0;

    /**
     * The veins you have already been to.
     *
     * Every vein has a fixed docking point - its topmost block. If you stand in front of it,
     * it counts as reached, and the guidance takes the next one. Without this memory
     * the line would always point to the closest one, so while mining
     * immovably to the one you are standing in.
     */
    private static final java.util.Set<BlockPos> reached = new java.util.HashSet<>();
    /** This close you have to get to the docking point for the vein to count as reached */
    private static final double REACHED_WITHIN = 4.0;

    private OreVeins() {
    }

    public static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(OreVeins::tick);
    }

    /** The found veins, nearest first */
    public static List<Vein> veins() {
        return veins;
    }

    // ---- Ignored veins (the crystal) ----

    private static String layoutKey() {
        return MineshaftState.type() + "_" + MineshaftState.variant();
    }

    /**
     * The crystals the mod already knows: one box per layout and variant, as with your own
     * ignored veins ("minX,minY,minZ,maxX,maxY,maxZ").
     *
     * The crystal of the Crystal variant stands at the same spot in every shaft of this layout (the
     * layouts are fixed worlds, as with the corpses). Whoever has ignored it once is thereby rid of it for
     * themselves - for everyone else it should be gone from the start.
     *
     * Jasper C: ShokiTeufel ignored it on 19.10.2026; the message named the topmost block, (-121, 20, -175),
     * and 182 blocks. The box is estimated from that, generously downwards and to the side, because a clump at the
     * edge of the search range is found in pieces, and their topmost block has to lie in it too. A more precise
     * figure comes with the next message "Ignoring the ... vein", which now names the box as well.
     */
    private static final java.util.Map<String, List<String>> KNOWN_CRYSTALS = java.util.Map.of(
            "JASP_C", List.of("-127,8,-181,-115,20,-169"));

    /** What lies in the boxes of the ignored veins is thrown out */
    private static List<Vein> withoutIgnored(List<Vein> found, ModConfig.MineshaftCategory cfg) {
        if (found.isEmpty() || !MineshaftState.inMineshaft()) return found;
        // Own boxes and, unless switched off, the known crystals of this layout
        List<String> ignored = new ArrayList<>();
        List<String> own = cfg.ignoredVeins.get(layoutKey());
        if (own != null) ignored.addAll(own);
        if (cfg.ignoreKnownCrystals) {
            List<String> known = KNOWN_CRYSTALS.get(layoutKey());
            if (known != null) ignored.addAll(known);
        }
        if (ignored.isEmpty()) return found;

        List<int[]> boxes = new ArrayList<>(ignored.size());
        for (String text : ignored) {
            String[] part = text.split(",");
            if (part.length != 6) continue;
            try {
                int[] box = new int[6];
                for (int i = 0; i < 6; i++) box[i] = Integer.parseInt(part[i].trim());
                boxes.add(box);
            } catch (NumberFormatException e) {
                // a broken entry does not disturb the others
            }
        }
        if (boxes.isEmpty()) return found;

        List<Vein> out = new ArrayList<>(found.size());
        for (Vein vein : found) {
            if (!insideAny(vein.anchor(), boxes)) out.add(vein);
        }
        return out;
    }

    /** Does the point lie in one of the boxes - with one block of air all around? */
    private static boolean insideAny(BlockPos p, List<int[]> boxes) {
        for (int[] b : boxes) {
            if (p.getX() >= b[0] - 1 && p.getX() <= b[3] + 1
                    && p.getY() >= b[1] - 1 && p.getY() <= b[4] + 1
                    && p.getZ() >= b[2] - 1 && p.getZ() <= b[5] + 1) return true;
        }
        return false;
    }

    /**
     * Put the nearest displayed vein on the list.
     *
     * @return what the player should be told
     */
    public static String ignoreNearest() {
        if (!MineshaftState.inMineshaft()) return "You are not in a mineshaft.";
        if (veins.isEmpty()) return "No vein is marked right now.";

        Vein vein = veins.get(0);
        AABB box = vein.box();
        String text = (int) Math.floor(box.minX) + "," + (int) Math.floor(box.minY) + "," + (int) Math.floor(box.minZ)
                + "," + (int) Math.floor(box.maxX) + "," + (int) Math.floor(box.maxY) + "," + (int) Math.floor(box.maxZ);
        ModConfig.INSTANCE.mining.mineshaft.ignoredVeins
                .computeIfAbsent(layoutKey(), k -> new ArrayList<>()).add(text);
        ModConfig.INSTANCE.saveNow();
        veins = withoutIgnored(veins, ModConfig.INSTANCE.mining.mineshaft);
        com.shokiteufel.shokimod.ShokiMod.LOGGER.info("[Veins] ignored {} vein ({} blocks) in {}, anchor {}, box {}",
                vein.kind(), vein.size(), layoutKey(), vein.anchor().toShortString(), text);
        return "Ignoring the " + vein.kind() + " vein (" + vein.size() + " blocks) at "
                + vein.anchor().getX() + " " + vein.anchor().getY() + " " + vein.anchor().getZ()
                + " in " + MineshaftState.readable(MineshaftState.type()) + " " + MineshaftState.variant()
                + " from now on. Box " + text + ".";
    }

    /** Allow all ignored veins of this layout again */
    public static String clearIgnored() {
        if (!MineshaftState.inMineshaft()) return "You are not in a mineshaft.";
        List<String> removed = ModConfig.INSTANCE.mining.mineshaft.ignoredVeins.remove(layoutKey());
        ModConfig.INSTANCE.saveNow();
        return removed == null || removed.isEmpty()
                ? "Nothing was ignored in this layout."
                : "Showing " + removed.size() + " ignored vein(s) of this layout again.";
    }

    /**
     * The sizes of the found veins, once per shaft into the log.
     *
     * A crystal is a large, free-standing clump of the same blocks. Which
     * size separates it from a real vein is written nowhere - the numbers here are meant to
     * show it before a limit is decided on.
     */
    private static void logSizes() {
        if (veins.isEmpty() || !MineshaftState.inMineshaft()) return;
        String key = layoutKey() + "|" + com.shokiteufel.shokimod.data.GameState.Server.id;
        if (key.equals(loggedFor)) return;
        loggedFor = key;
        StringBuilder sizes = new StringBuilder();
        for (Vein v : veins) sizes.append(v.kind()).append(':').append(v.size()).append(' ');
        com.shokiteufel.shokimod.ShokiMod.LOGGER.info("[Veins] {} vein sizes: {}", layoutKey(), sizes.toString().trim());
    }

    private static String loggedFor = "";

    /**
     * The vein you are guided to: the nearest one you have not been to yet.
     *
     * Null means: none open. Then nothing guides any more, but the boxes of the veins
     * stay there - there is still mining going on.
     */
    public static Vein target() {
        return pickTarget(veins, reached);
    }

    static Vein pickTarget(List<Vein> alle, java.util.Set<BlockPos> erledigt) {
        for (int i = 0; i < alle.size(); i++) {
            if (!erledigt.contains(alle.get(i).anchor())) return alle.get(i);
        }
        return null;
    }

    /** On a shaft change the round starts over */
    public static void forgetReached() {
        reached.clear();
    }

    /**
     * Is a Lapis corpse still open?
     *
     * Without corpse lines in the tab list the answer is no - better to show than to
     * withhold because of a missing number, as everywhere else.
     */
    static boolean lapisOpen(java.util.List<MiningState.Corpse> corpses) {
        for (int i = 0; i < corpses.size(); i++) {
            MiningState.Corpse corpse = corpses.get(i);
            if ("Lapis".equalsIgnoreCase(corpse.type()) && corpse.open() > 0) return true;
        }
        return false;
    }

    private static void tick(Minecraft client) {
        ModConfig.MineshaftCategory cfg = ModConfig.INSTANCE.mining.mineshaft;
        if (cfg.veins == ModConfig.VeinFilter.OFF || !MineshaftState.inMineshaft()
                || client.level == null || client.player == null) {
            veins = List.of();
            return;
        }
        // The rule decides whether the shaft is worth it - otherwise do not even search
        if (!cfg.shaftAllowed(MineshaftState.type())) {
            veins = List.of();
            return;
        }
        // Corpses first, then the stone: as long as a Lapis is open, show nothing
        if (cfg.veinAfterLapis && lapisOpen(MiningState.allCorpses())) {
            veins = List.of();
            return;
        }
        // Before the throttle: ticking off is cheap and should take effect early
        if (++reachedTicks >= REACHED_INTERVAL_TICKS) {
            reachedTicks = 0;
            noteReached(client);
        }

        if (++ticks < SCAN_INTERVAL_TICKS) return;
        ticks = 0;

        veins = withoutIgnored(scan(client, cfg), cfg);
        logSizes();
        noteReached(client);
    }

    /**
     * What is within reach of the docking point is ticked off.
     *
     * The distance is measured to the docking point, not to the vein: otherwise a long vein would already count
     * as reached when you brush its other end.
     */
    private static void noteReached(Minecraft client) {
        if (client.player == null) return;

        Vec3 auge = client.player.getEyePosition();
        double grenze = REACHED_WITHIN * REACHED_WITHIN;
        for (int i = 0; i < veins.size(); i++) {
            BlockPos anchor = veins.get(i).anchor();
            if (auge.distanceToSqr(anchor.getX() + 0.5, anchor.getY() + 0.5, anchor.getZ() + 0.5) <= grenze) {
                reached.add(anchor);
            }
        }
    }

    private static List<Vein> scan(Minecraft client, ModConfig.MineshaftCategory cfg) {
        Gemstones.Kind only = cfg.veins == ModConfig.VeinFilter.SHAFT
                ? Gemstones.ofShaft(MineshaftState.type())
                : null;
        // "Only the stone of this layout", but the layout has none - then there is nothing to show
        if (cfg.veins == ModConfig.VeinFilter.SHAFT && only == null) return List.of();

        Level level = client.level;
        Vec3 eye = client.player.getEyePosition();
        int range = RANGE;
        BlockPos middle = client.player.blockPosition();

        // A separate clump per kind: two colours that touch are two veins
        java.util.Map<Gemstones.Kind, Set<BlockPos>> found = new java.util.EnumMap<>(Gemstones.Kind.class);
        int chunkRadius = (range >> 4) + 1;
        int centerChunkX = middle.getX() >> 4;
        int centerChunkZ = middle.getZ() >> 4;

        for (int cx = centerChunkX - chunkRadius; cx <= centerChunkX + chunkRadius; cx++) {
            for (int cz = centerChunkZ - chunkRadius; cz <= centerChunkZ + chunkRadius; cz++) {
                LevelChunk chunk = level.getChunk(cx, cz);
                LevelChunkSection[] sections = chunk.getSections();

                for (int index = 0; index < sections.length; index++) {
                    LevelChunkSection section = sections[index];
                    if (section.hasOnlyAir()) continue;

                    int baseY = (level.getMinSectionY() + index) << 4;
                    // Far away from the player the section is not worth it
                    if (baseY + 16 < middle.getY() - range || baseY > middle.getY() + range) continue;
                    // Ask the section's palette, not its 4096 blocks
                    if (!section.maybeHas(state -> matches(state, only))) continue;

                    collect(section, cx << 4, baseY, cz << 4, only, middle, range, found);
                }
            }
        }
        if (found.isEmpty()) return List.of();

        List<Vein> out = new ArrayList<>();
        for (var entry : found.entrySet()) {
            for (Vein vein : cluster(entry.getKey(), entry.getValue(),
                    pos -> level.getBlockState(pos).isAir(), eye)) {
                if (vein.size() >= MIN_BLOCKS) out.add(vein);
            }
        }
        out.sort(Comparator.comparingDouble(Vein::distance));
        return out.size() > MAX_VEINS ? List.copyOf(out.subList(0, MAX_VEINS)) : List.copyOf(out);
    }

    /** Does the block fit? With "only this stone" only that one, otherwise every gemstone */
    private static boolean matches(net.minecraft.world.level.block.state.BlockState state, Gemstones.Kind only) {
        Gemstones.Kind kind = Gemstones.of(state);
        return kind != null && (only == null || kind == only);
    }

    private static void collect(LevelChunkSection section, int originX, int originY, int originZ,
                                Gemstones.Kind only, BlockPos middle, int range,
                                java.util.Map<Gemstones.Kind, Set<BlockPos>> found) {
        long rangeSquared = (long) range * range;
        for (int x = 0; x < 16; x++) {
            for (int y = 0; y < 16; y++) {
                for (int z = 0; z < 16; z++) {
                    Gemstones.Kind kind = Gemstones.of(section.getBlockState(x, y, z));
                    if (kind == null || (only != null && kind != only)) continue;

                    BlockPos pos = new BlockPos(originX + x, originY + y, originZ + z);
                    if (middle.distSqr(pos) > rangeSquared) continue;
                    found.computeIfAbsent(kind, k -> new HashSet<>()).add(pos);
                }
            }
        }
    }

    /**
     * Single blocks are turned into veins.
     *
     * What touches belongs together - also across corners, because a vein has
     * grown and was not built. While counting it is also noted whether any block
     * of the vein borders on air: if not, it is stuck in the wall.
     */
    static List<Vein> cluster(Gemstones.Kind kind, Set<BlockPos> found,
                              java.util.function.Predicate<BlockPos> isAir, Vec3 eye) {
        List<Vein> out = new ArrayList<>();
        Set<BlockPos> open = new HashSet<>(found);

        while (!open.isEmpty()) {
            BlockPos seed = open.iterator().next();
            open.remove(seed);

            List<BlockPos> vein = new ArrayList<>();
            Deque<BlockPos> todo = new ArrayDeque<>();
            todo.add(seed);
            vein.add(seed);

            while (!todo.isEmpty()) {
                BlockPos at = todo.poll();
                for (int dx = -1; dx <= 1; dx++) {
                    for (int dy = -1; dy <= 1; dy++) {
                        for (int dz = -1; dz <= 1; dz++) {
                            if (dx == 0 && dy == 0 && dz == 0) continue;
                            BlockPos next = at.offset(dx, dy, dz);
                            if (open.remove(next)) {
                                vein.add(next);
                                todo.add(next);
                            }
                        }
                    }
                }
            }
            out.add(build(kind, vein, isAir, eye));
        }
        return out;
    }

    private static Vein build(Gemstones.Kind kind, List<BlockPos> blocks,
                              java.util.function.Predicate<BlockPos> isAir, Vec3 eye) {
        BlockPos first = blocks.get(0);
        int minX = first.getX(), minY = first.getY(), minZ = first.getZ();
        int maxX = minX, maxY = minY, maxZ = minZ;
        BlockPos anchor = first;
        boolean open = false;

        for (BlockPos pos : blocks) {
            minX = Math.min(minX, pos.getX());
            minY = Math.min(minY, pos.getY());
            minZ = Math.min(minZ, pos.getZ());
            maxX = Math.max(maxX, pos.getX());
            maxY = Math.max(maxY, pos.getY());
            maxZ = Math.max(maxZ, pos.getZ());
            // The text hangs above the highest block, not in the middle of the vein
            if (pos.getY() > anchor.getY()) anchor = pos;
            if (!open) open = touchesAir(isAir, pos);
        }

        AABB box = new AABB(minX, minY, minZ, maxX + 1.0, maxY + 1.0, maxZ + 1.0);
        double distance = box.getCenter().distanceTo(eye);
        return new Vein(kind, anchor, box, blocks.size(), !open, distance);
    }

    /** Does the block border on air? Then you can reach it without digging */
    private static boolean touchesAir(java.util.function.Predicate<BlockPos> isAir, BlockPos pos) {
        for (net.minecraft.core.Direction side : net.minecraft.core.Direction.values()) {
            if (isAir.test(pos.relative(side))) return true;
        }
        return false;
    }
}
