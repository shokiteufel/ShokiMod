package com.shokiteufel.shokimod.scanner;

import com.shokiteufel.shokimod.ShokiMod;
import com.shokiteufel.shokimod.data.FeatureGate;
import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.util.SkyBlockItems;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;

import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * The corpses that are really there - and the spots nobody has written down.
 *
 * A frozen corpse is an armor stand with a particular helmet: Lapis wears
 * LAPIS_ARMOR_HELMET, Umber ARMOR_OF_YOG_HELMET, Tungsten MINERAL_HELMET, Vanguard
 * VANGUARD_HELMET. That is a fact about Hypixel - looked up in SkyHanni, which
 * reads the same four helmets, but not a line was adopted from there.
 *
 * Two things come out of this. First, what is within view is no longer a
 * guess, but a corpse with type and location. Second, its spot is
 * kept: the list from the repo knows five layouts only in the first variant -
 * Amethyst 2 is empty there -, and there the mod previously showed nothing and also did not say
 * why. What one finds oneself is a known spot on the next visit.
 */
public final class CorpseFinder {

    /** Which helmet is which type. Other armor stands wear none of them */
    private static final Map<String, String> HELMETS = Map.of(
            "LAPIS_ARMOR_HELMET", "Lapis",
            "ARMOR_OF_YOG_HELMET", "Umber",
            "MINERAL_HELMET", "Tungsten",
            "VANGUARD_HELMET", "Vanguard");

    /** Every half second is enough: corpses do not run away */
    private static final int SCAN_INTERVAL_TICKS = 10;
    /** How far apart two finds must be to be two spots */
    private static final int SAME_SPOT_DISTANCE = 2;
    /** No layout has more spots than this. The limit protects the config from garbage */
    private static final int MAX_LEARNED = 40;

    /** A corpse that is currently visible */
    public record Corpse(String type, BlockPos pos) {
    }

    private static List<Corpse> visible = List.of();
    private static int ticks = 0;

    /**
     * The spots of the mineshaft, assembled once per second.
     *
     * They are now needed in every tick - when running past, a spot should
     * count as seen immediately - and rebuilding them from the stored text lines every time
     * would be work for nothing. The list may be one second old: new
     * spots come from a find, and that takes longer.
     */
    /**
     * One has to pass this close to a spot for it to count as seen.
     *
     * Fixed, not configurable: three blocks is the distance at which one looks
     * in the mineshaft - closer means "one has to step on it", farther erases spots that
     * one has only run past without having seen them.
     */
    private static final double VISIT_REACH = 3.0;
    /** Feet, torso and head of a corpse - one of them is enough to recognize it */
    private static final double[] BODY_POINTS = {0.5, 1.2, 1.7};
    /** This finely the line of sight is stepped along. Finer than half a block hits every wall */
    private static final double STEP = 0.25;

    /**
     * Every tick.
     *
     * Whoever runs past a spot is gone again in a tenth - and then the marker
     * stays although one was there. A few distance checks per tick cost nothing.
     */
    private static final int VISIT_INTERVAL_TICKS = 1;
    private static int visitTicks = 0;

    private static List<BlockPos> spotCache = null;
    private static long spotCacheAt = 0L;
    private static final long SPOT_CACHE_MILLIS = 1000L;

    /**
     * The spots of this mineshaft where one has already stood.
     *
     * Remembered only for this visit: in the next mineshaft the question is open again.
     * Whoever walks the five spots then sees only what is left - that is the
     * point of the markers, and completed markers that stay are its opposite.
     */
    private static final java.util.Set<BlockPos> visited = new java.util.HashSet<>();


    /**
     * The spots that have already gone into party chat.
     *
     * A corpse is shared exactly once. Sending the same spot twice is
     * no service to the party, but spam - and Hypixel sees it the same way.
     */
    private static final java.util.Set<BlockPos> shared = new java.util.HashSet<>();

    /**
     * What the party has reported: spot and type.
     *
     * A report from party chat is as good as one's own look - the other player has
     * the corpse in front of them, otherwise they could not name the spot. So it gets
     * the same marker in the color of its type, only with "(party)" after it, so that one
     * knows where it comes from.
     */
    private static final java.util.Map<BlockPos, String> reported = new java.util.LinkedHashMap<>();

    /**
     * Every corpse this mineshaft already knows about - seen oneself or reported.
     *
     * The question whether there is anything left to search depends on this: if as many are known as the
     * tab list names as open, the remaining spots can no longer hold any.
     */
    private static final java.util.Set<BlockPos> seen = new java.util.HashSet<>();

    /** "Party > [MVP+] Name: Lapis corpse at x: -184, y: 9, z: -178" - the form the mod has been sending since 2.0.14 (see ChatCoords) */
    private static final java.util.regex.Pattern PARTY_CORPSE = java.util.regex.Pattern.compile(
            "^Party > .*?: (?<type>Lapis|Umber|Tungsten|Vanguard) corpse at "
                    + "x: (?<x>-?\\d{1,7}), y: (?<y>-?\\d{1,4}), z: (?<z>-?\\d{1,7})$",
            java.util.regex.Pattern.CASE_INSENSITIVE);
    /** "Party > [MVP+] Name: Lapis corpse at -184 9 -178" - the form up to 2.0.13; whoever has not yet updated the mod still sends it */
    private static final java.util.regex.Pattern PARTY_CORPSE_OLD = java.util.regex.Pattern.compile(
            "^Party > .*?: (?<type>Lapis|Umber|Tungsten|Vanguard) corpse at "
                    + "(?<x>-?\\d{1,7}) (?<y>-?\\d{1,4}) (?<z>-?\\d{1,7})$",
            java.util.regex.Pattern.CASE_INSENSITIVE);

    /** The line for party chat: "Lapis corpse at x: -184, y: 9, z: -178" */
    public static String shareText(String type, BlockPos pos) {
        return type + " corpse at " + com.shokiteufel.shokimod.util.ChatCoords.format(pos);
    }
    /** Between two reports there is at least this pause */
    private static final long SHARE_GAP_MILLIS = 2500L;
    /** Nobody sends more than this from one mineshaft */
    private static final int MAX_SHARED = 8;
    private static long lastSharedAt = 0L;

    private CorpseFinder() {
    }

    public static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(CorpseFinder::tick);
    }

    /** The corpses within view, with type and location */
    public static List<Corpse> visible() {
        return visible;
    }

    /** The spots the party has reported, with their type */
    public static java.util.Map<BlockPos, String> reported() {
        return reported;
    }

    /**
     * Are all corpses of the mineshaft known?
     *
     * It is checked against the tab list: it says how many are still open. If one knows of
     * that many - seen oneself or from the party -, the remaining spots can no longer hold
     * any, and showing them means making someone walk for nothing.
     *
     * Without information in the tab list the answer stays no: better to show the spots than
     * to withhold them because of a missing number.
     */
    public static boolean allFound() {
        java.util.List<MiningState.Corpse> corpses = MiningState.allCorpses();
        if (corpses.isEmpty()) return false;

        int total = 0;
        int open = 0;
        for (int i = 0; i < corpses.size(); i++) {
            total += corpses.get(i).total();
            open += corpses.get(i).open();
        }
        if (total <= 0) return false;
        return seen.size() >= open;
    }

    /**
     * A corpse report from party chat.
     *
     * Exactly the form that this mod sends itself is read. One's own report comes back
     * from the server and ends up here too - that does no harm: the spot is already
     * known by then, and entering the same spot twice changes nothing.
     */
    public static void onChatMessage(String plain) {
        if (plain == null || !ModConfig.INSTANCE.mining.mineshaft.corpseFromParty) return;

        String line = plain.trim();
        java.util.regex.Matcher m = PARTY_CORPSE.matcher(line);
        if (!m.matches()) {
            m = PARTY_CORPSE_OLD.matcher(line);
            if (!m.matches()) return;
        }

        try {
            BlockPos pos = new BlockPos(Integer.parseInt(m.group("x")),
                    Integer.parseInt(m.group("y")), Integer.parseInt(m.group("z")));
            String type = m.group("type");
            String kind = Character.toUpperCase(type.charAt(0))
                    + type.substring(1).toLowerCase(java.util.Locale.ROOT);
            if (reported.put(pos, kind) == null) {
                seen.add(pos);
                ShokiMod.LOGGER.info("[Mineshaft] the party reported a {} corpse at {}", kind, pos);
            }
        } catch (NumberFormatException e) {
            // A malformed number is not a spot - then just no marker
        }
    }

    /** The spots of this mineshaft - repo and own finds, at most one second old */
    public static List<BlockPos> spots() {
        long now = System.currentTimeMillis();
        if (spotCache == null || now - spotCacheAt > SPOT_CACHE_MILLIS) {
            spotCache = allSpots(MineshaftState.type(), MineshaftState.variant());
            spotCacheAt = now;
        }
        return spotCache;
    }

    /** Has one already been at this spot? */
    public static boolean wasVisited(BlockPos pos) {
        return visited.contains(pos);
    }

    /** When the mineshaft changes, the question is open again */
    public static void forgetVisited() {
        visited.clear();
        shared.clear();
        reported.clear();
        seen.clear();
        spotCache = null;
    }

    /**
     * The self-found spots of this mineshaft.
     *
     * They are remembered per layout and variant, because exactly that determines the structure -
     * "AMET_2" is a different mineshaft than "AMET_1".
     */
    public static List<BlockPos> learned(String type, String variant) {
        if (type == null || variant == null) return List.of();
        List<String> saved = ModConfig.INSTANCE.mining.mineshaft.learnedCorpses.get(key(type, variant));
        if (saved == null || saved.isEmpty()) return List.of();

        List<BlockPos> out = new ArrayList<>(saved.size());
        for (String point : saved) {
            BlockPos pos = parse(point);
            if (pos != null) out.add(pos);
        }
        return out;
    }

    /** How many spots have been collected by oneself for this mineshaft */
    public static int learnedCount(String type, String variant) {
        List<String> saved = ModConfig.INSTANCE.mining.mineshaft.learnedCorpses.get(key(type, variant));
        return saved == null ? 0 : saved.size();
    }

    static String key(String type, String variant) {
        return type.toUpperCase(Locale.ROOT) + "_" + variant.toUpperCase(Locale.ROOT);
    }

    private static void tick(Minecraft client) {
        if (!FeatureGate.mineshaftCorpses() || !MineshaftState.inMineshaft()) {
            visible = List.of();
            return;
        }
        if (client.level == null || client.player == null) {
            visible = List.of();
            return;
        }
        // Before the throttle: whoever walks past a spot is gone again in
        // half a second. The few distance checks cost nothing, searching the entities does
        if (++visitTicks >= VISIT_INTERVAL_TICKS) {
            visitTicks = 0;
            noteVisited(client);
        }

        if (++ticks < SCAN_INTERVAL_TICKS) return;
        ticks = 0;

        List<Corpse> found = new ArrayList<>();
        for (Entity entity : client.level.entitiesForRendering()) {
            if (!(entity instanceof ArmorStand stand)) continue;

            ItemStack helmet = stand.getItemBySlot(EquipmentSlot.HEAD);
            String id = SkyBlockItems.idOf(helmet);
            if (id == null) continue;

            String type = HELMETS.get(id.toUpperCase(Locale.ROOT));
            if (type != null) found.add(new Corpse(type, stand.blockPosition()));
        }

        // Only what one could recognize oneself is detected. Without this limit the
        // type of a corpse at the other end of the mineshaft is established before one has looked.
        // Everything further depends on this selection, not on the raw find: what one cannot
        // recognize must not be remembered, shared or counted either
        boolean durchWaende = ModConfig.INSTANCE.mobVisuals.mineshaft.corpseAnyDistance;
        net.minecraft.world.phys.Vec3 auge = client.player.getEyePosition();
        List<Corpse> nah = withinReach(found, auge, durchWaende
                ? Double.MAX_VALUE
                : Math.max(4, ModConfig.INSTANCE.mining.mineshaft.corpseLiveRange));
        // Close enough is not the same as seen: behind a wall the corpse is
        // within range, but one cannot recognize it. Only in hidden
        // operation does it count anyway - there everything is explicitly meant
        if (!durchWaende) nah = inSight(client, nah, auge);
        visible = nah;
        for (int i = 0; i < nah.size(); i++) seen.add(nah.get(i).pos());

        share(nah);

        // It is always remembered: the shared list knows five layouts only in their
        // first variant, and what one finds oneself fills exactly this gap
        remember(nah);
    }

    /**
     * Write a seen corpse into party chat.
     *
     * Only what is really there is shared - the armor stand with its helmet, not a
     * spot from the list where there might perhaps be one. That is the difference
     * between a message someone can rely on and a guess
     * for which someone walks for nothing.
     *
     * Vanguard never goes out, not even with "All": for that one needs a Skeleton Key,
     * and whoever has none only gives away their own chance with it.
     */
    private static void share(List<Corpse> found) {
        long now = System.currentTimeMillis();
        // One per pass: the rest comes in the next few seconds
        Corpse corpse = pickToShare(found, ModConfig.INSTANCE.mining.mineshaft.corpseShare, now);
        if (corpse == null) return;

        Minecraft client = Minecraft.getInstance();
        var connection = client == null ? null : client.getConnection();
        if (connection == null) return;

        shared.add(corpse.pos());
        lastSharedAt = now;

        String text = shareText(corpse.type(), corpse.pos());
        ShokiMod.LOGGER.info("[Mineshaft] telling the party: {}", text);
        com.shokiteufel.shokimod.handler.PartyChat.send(connection, text);
    }

    /**
     * Which of the seen corpses would go to the party now - or none.
     *
     * Separate from sending, so that the selection can be verified without a running game:
     * what is shared is a decision, and decisions should be tested.
     */
    static Corpse pickToShare(List<Corpse> found, ModConfig.CorpseShare mode, long now) {
        if (mode == null || mode == ModConfig.CorpseShare.OFF || found == null || found.isEmpty()) return null;
        if (shared.size() >= MAX_SHARED) return null;
        if (now - lastSharedAt < SHARE_GAP_MILLIS) return null;

        for (Corpse corpse : found) {
            if (shared.contains(corpse.pos())) continue;

            String type = corpse.type();
            if ("Vanguard".equalsIgnoreCase(type)) continue;
            if (mode == ModConfig.CorpseShare.LAPIS && !"Lapis".equalsIgnoreCase(type)) continue;
            return corpse;
        }
        return null;
    }

    /**
     * Only the corpses within range.
     *
     * Separate from searching, so that the limit can be verified without a running game.
     * It is measured from the eye to the block center - so a corpse that is two blocks
     * in front of one also counts when its foot is one block lower.
     */
    static List<Corpse> withinReach(List<Corpse> found, net.minecraft.world.phys.Vec3 eye, double reach) {
        if (found.isEmpty()) return List.of();
        if (reach >= Double.MAX_VALUE) return List.copyOf(found);

        double squared = reach * reach;
        List<Corpse> out = new ArrayList<>(found.size());
        for (Corpse corpse : found) {
            BlockPos pos = corpse.pos();
            if (eye.distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5) <= squared) {
                out.add(corpse);
            }
        }
        return List.copyOf(out);
    }

    /**
     * Only the corpses to which the view is clear.
     *
     * Three points are checked - feet, torso and head -, because a corpse in a
     * niche is already recognizable when one sees a part of it. If one of them is
     * enough, it counts as seen.
     */
    private static List<Corpse> inSight(Minecraft client, List<Corpse> nah,
                                        net.minecraft.world.phys.Vec3 auge) {
        if (nah.isEmpty() || client.level == null) return nah;

        java.util.function.Predicate<BlockPos> wand =
                pos -> client.level.getBlockState(pos).canOcclude();
        List<Corpse> out = new ArrayList<>(nah.size());
        for (Corpse corpse : nah) {
            BlockPos pos = corpse.pos();
            boolean frei = false;
            for (double hoehe : BODY_POINTS) {
                net.minecraft.world.phys.Vec3 ziel = new net.minecraft.world.phys.Vec3(
                        pos.getX() + 0.5, pos.getY() + hoehe, pos.getZ() + 0.5);
                if (clearLine(auge, ziel, wand)) {
                    frei = true;
                    break;
                }
            }
            if (frei) out.add(corpse);
        }
        return List.copyOf(out);
    }

    /**
     * Is there a wall between two points?
     *
     * The distance is stepped along in small steps; every block on it is asked
     * once whether it blocks the view. What is asked for is {@code canOcclude} and
     * not whether there is anything there at all: glass and gemstone veins are a wall
     * for the foot, but not for the eye, and through them one sees the corpse.
     *
     * The first and the last block do not count - in one's own head and in the
     * corpse itself there is no wall that hides anything.
     *
     * Separate from the game, so that the distance can be verified without a running world.
     */
    static boolean clearLine(net.minecraft.world.phys.Vec3 von, net.minecraft.world.phys.Vec3 nach,
                             java.util.function.Predicate<BlockPos> wand) {
        double dx = nach.x - von.x;
        double dy = nach.y - von.y;
        double dz = nach.z - von.z;
        double laenge = Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (laenge < 0.001) return true;

        BlockPos start = BlockPos.containing(von);
        BlockPos ziel = BlockPos.containing(nach);
        int schritte = (int) Math.ceil(laenge / STEP);
        BlockPos letzter = null;
        for (int i = 1; i < schritte; i++) {
            double t = i * STEP / laenge;
            BlockPos pos = BlockPos.containing(von.x + dx * t, von.y + dy * t, von.z + dz * t);
            if (pos.equals(letzter) || pos.equals(start) || pos.equals(ziel)) continue;
            letzter = pos;
            if (wand.test(pos)) return false;
        }
        return true;
    }

    /** Remember spots where one is currently standing as seen */
    private static void noteVisited(Minecraft client) {
        net.minecraft.world.phys.Vec3 at = client.player.position();
        double reach = VISIT_REACH * VISIT_REACH;
        for (BlockPos pos : spots()) {
            if (visited.contains(pos)) continue;
            if (at.distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5) <= reach) {
                visited.add(pos);
            }
        }
    }

    /**
     * Write new spots into the config.
     *
     * Two finds one block apart are the same spot: an armor stand does not stand
     * to the centimeter where the next one stood, and the corpse is later
     * clicked, not measured.
     */
    private static void remember(List<Corpse> found) {
        if (found.isEmpty()) return;

        String key = key(MineshaftState.type(), MineshaftState.variant());
        Map<String, List<String>> all = ModConfig.INSTANCE.mining.mineshaft.learnedCorpses;
        List<String> saved = all.computeIfAbsent(key, k -> new ArrayList<>());

        List<BlockPos> known = new ArrayList<>();
        for (String point : saved) {
            BlockPos pos = parse(point);
            if (pos != null) known.add(pos);
        }
        // The list from the repo counts too: what is there need not be here a second time
        known.addAll(com.shokiteufel.shokimod.util.MineshaftCorpses.forShaft(
                MineshaftState.type(), MineshaftState.variant()));

        int added = 0;
        for (Corpse corpse : found) {
            if (saved.size() >= MAX_LEARNED) break;
            if (near(known, corpse.pos())) continue;

            saved.add(corpse.pos().getX() + "," + corpse.pos().getY() + "," + corpse.pos().getZ());
            known.add(corpse.pos());
            added++;
        }
        if (added > 0) {
            spotCache = null;
            ShokiMod.LOGGER.info("[Mineshaft] {}: {} new corpse spot(s) remembered, {} in total",
                    key, added, saved.size());
            ModConfig.INSTANCE.saveNow();
        }
    }

    private static boolean near(List<BlockPos> known, BlockPos pos) {
        for (int i = 0; i < known.size(); i++) {
            if (known.get(i).distSqr(pos) <= SAME_SPOT_DISTANCE * SAME_SPOT_DISTANCE) return true;
        }
        return false;
    }

    /** "x,y,z" - the same notation as in the repo, so that both can be compared */
    static BlockPos parse(String point) {
        if (point == null) return null;
        String[] parts = point.split(",");
        if (parts.length != 3) return null;
        try {
            return new BlockPos(Integer.parseInt(parts[0].trim()),
                    Integer.parseInt(parts[1].trim()),
                    Integer.parseInt(parts[2].trim()));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /**
     * All spots of this mineshaft: those from the repo and the self-found ones.
     *
     * The order is intentional - the repo first, so that the familiar markers are where
     * they have always been, and one's own finds are added at the end.
     */
    public static List<BlockPos> allSpots(String type, String variant) {
        List<BlockPos> merged = new ArrayList<>(
                com.shokiteufel.shokimod.util.MineshaftCorpses.forShaft(type, variant));
        for (BlockPos pos : learned(type, variant)) {
            if (!near(merged, pos)) merged.add(pos);
        }
        return merged;
    }
}
