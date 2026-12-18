package com.shokiteufel.shokimod.render;

import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.handler.FloorDropHandler;
import com.shokiteufel.shokimod.scanner.NestTracker;
import com.shokiteufel.shokimod.scanner.SafariExtras;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.gizmos.GizmoProperties;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.gizmos.TextGizmo;
import net.minecraft.world.phys.Vec3;

/** Boxes and labels that are placed in the world instead of on the screen. */
public class WorldTextRenderer {

    /**
     * Only the frame, no fill - as in crittermod.
     * A filled box hides exactly what one wants to see.
     */
    private static final float MARKER_LINE_WIDTH = 2.0F;
    /** How far away a corpse spot is still labelled, in blocks. Fixed */
    private static final double CORPSE_RANGE = 80.0;
    /** The color of the point after next of a round */
    private static final int ROUTE_NEXT = 0xFFFF5555;
    private static final int JUNGLE_SKIP = 0xFF55FF55;
    private static final int FEROCITY_FILL = 0xD0FF0000;
    private static final int FEROCITY_EDGE = 0xFFFF0000;

    public static void render(Minecraft client) {
        if (client.player == null) return;
        renderSafariWalls();
        renderMounds();
        renderFloorDrops();
        renderNests();
        renderMineshaftCorpses(client);
        renderGemstoneVeins(client);
        renderSpawnRoute(client);
        renderCrystalPlaces();
        renderJungleSkip(client);
        renderFerocityCake();
    }

    /**
     * Alerts > Reminder > Cake > Skip Ferocity Cake: the cake that is to be left alone, painted bright red. Not through walls and without a text: it only shows where the cake
     * itself is in view (the user's wish, 18 December).
     */
    private static void renderFerocityCake() {
        for (var box : com.shokiteufel.shokimod.handler.FerocityCake.boxes()) {
            // A little larger than the head, so that the paint lies over it and does not flicker in its faces
            var around = box.inflate(0.03);
            Gizmos.cuboid(around, GizmoStyle.fill(FEROCITY_FILL));
            Gizmos.cuboid(around, GizmoStyle.stroke(FEROCITY_EDGE, MARKER_LINE_WIDTH));
        }
    }

    /** Mining > Nucleus runs > Jungle Skip: the three calculated points, each as a frame with its number and the distance, through walls - until the lobby is left */
    private static void renderJungleSkip(Minecraft client) {
        var points = com.shokiteufel.shokimod.handler.JungleSkip.waypoints();
        for (int i = 0; i < points.size(); i++) {
            var p = points.get(i);
            BlockPos pos = new BlockPos(p.x(), p.y(), p.z());
            GizmoProperties box = Gizmos.cuboid(pos, GizmoStyle.stroke(JUNGLE_SKIP, MARKER_LINE_WIDTH));
            box.setAlwaysOnTop();
            double distance = Math.sqrt(client.player.distanceToSqr(p.x() + 0.5, p.y() + 0.5, p.z() + 0.5));
            renderGizmoLabel(com.shokiteufel.shokimod.handler.JungleSkip.label(i + 1, distance), pos, JUNGLE_SKIP);
        }
    }

    /**
     * The locations of the Crystal Hollows (Mining > Map): the name with the distance above every remembered location, in its color, without a box - as in Skyblocker. The texts are
     * stored ready-made in the locations and are renewed every half second (CrystalMap), not in every frame.
     */
    private static void renderCrystalPlaces() {
        if (!com.shokiteufel.shokimod.handler.CrystalMap.worldNames()) return;
        for (var found : com.shokiteufel.shokimod.handler.CrystalMap.snapshot()) {
            renderGizmoLabel(found.label(), found.pos, found.argb);
        }
    }

    /**
     * The next point of the spawn round.
     *
     * The same language as with the veins - line from the crosshair, block as an outline -,
     * so that one does not have to keep two sign systems in mind. The number next to it
     * tells where in the round one is.
     */
    private static void renderSpawnRoute(Minecraft client) {
        BlockPos ziel = com.shokiteufel.shokimod.scanner.RouteGuide.target();
        if (ziel == null) return;

        int argb = com.shokiteufel.shokimod.scanner.RouteGuide.colour();
        float staerke = Math.max(1, ModConfig.INSTANCE.mining.mineshaft.veinLineWidth);

        GizmoProperties box = Gizmos.cuboid(ziel, GizmoStyle.stroke(argb, staerke));
        box.setAlwaysOnTop();

        Vec3 mitte = new Vec3(ziel.getX() + 0.5, ziel.getY() + 0.5, ziel.getZ() + 0.5);
        GizmoProperties line = Gizmos.line(crosshair(), mitte, argb, staerke);
        line.setAlwaysOnTop();

        renderGizmoLabel(com.shokiteufel.shokimod.scanner.RouteGuide.progress(), ziel, argb);

        // The point after next in red: it tells the direction before one arrives at the
        // next one - without a line, otherwise two strokes point somewhere at the same time
        BlockPos danach = com.shokiteufel.shokimod.scanner.RouteGuide.following();
        if (danach != null && !danach.equals(ziel)) {
            GizmoProperties naechste = Gizmos.cuboid(danach, GizmoStyle.stroke(ROUTE_NEXT, staerke));
            naechste.setAlwaysOnTop();
        }
    }

    /**
     * The gemstone veins of the mineshaft.
     *
     * Each vein gets its frame and its name in its own color, the
     * nearest one additionally the distance and a line from the player to it - the question
     * while mining out is not where there is something everywhere, but where to walk
     * next. What is stuck in the wall is marked as such, so that one knows that
     * one has to dig.
     */
    private static void renderGemstoneVeins(Minecraft client) {
        ModConfig.MineshaftCategory cfg = ModConfig.INSTANCE.mining.mineshaft;
        if (cfg.veins == ModConfig.VeinFilter.OFF) return;

        // One vein is shown, not all: the one being guided to, until one has been there.
        // Boxes around every found vein lay on top of each other in the mineshaft and let the
        // view through nowhere - and only the next one is needed anyway
        var ziel = com.shokiteufel.shokimod.scanner.OreVeins.target();
        if (ziel == null) return;

        int argb = ziel.kind().argb();
        BlockPos andock = ziel.anchor();
        float staerke = Math.max(1, cfg.veinLineWidth);

        // The block being headed for - as an outline, so that the vein behind it stays visible
        GizmoProperties ende = Gizmos.cuboid(andock, GizmoStyle.stroke(argb, staerke));
        ende.setAlwaysOnTop();

        // The guide line starts at the crosshair. From the feet it ran straight across the
        // screen and moved along with every step; from the point of view it points to where
        // one is looking anyway. SkyHanni does it that way, and that is why it looks calm there
        if (cfg.veinArrow) {
            Vec3 mitte = new Vec3(andock.getX() + 0.5, andock.getY() + 0.5, andock.getZ() + 0.5);
            GizmoProperties line = Gizmos.line(crosshair(), mitte, argb, staerke);
            line.setAlwaysOnTop();
        }
    }

    /**
     * The possible corpse spots in the Glacite Mineshaft.
     *
     * What is shown is where one can be - not where one is. That is the point of the
     * thing: the mineshaft has a fixed pattern, and whoever walks past the five spots
     * does not have to search the whole structure.
     */
    private static void renderMineshaftCorpses(Minecraft client) {
        if (!com.shokiteufel.shokimod.scanner.MineshaftState.inMineshaft()) return;

        ModConfig.MineshaftCategory cfg = ModConfig.INSTANCE.mining.mineshaft;
        int argb = 0xFF000000 | cfg.corpseColorRGB();
        double range = CORPSE_RANGE;
        double rangeSquared = range * range;
        Vec3 eye = client.player.position();

        // What is really there, first: no more guessing is needed there
        java.util.List<com.shokiteufel.shokimod.scanner.CorpseFinder.Corpse> real =
                cfg.corpseLive ? com.shokiteufel.shokimod.scanner.CorpseFinder.visible() : java.util.List.of();
        for (var corpse : real) {
            BlockPos pos = corpse.pos();
            if (eye.distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5) > rangeSquared) {
                continue;
            }
            // Each type in its color: Lapis blue, Umber gold, Tungsten grey, Vanguard
            // white - this way one can see from afar whether the way is worth it
            int colour = corpseColour(corpse.type(), argb);
            GizmoProperties box = Gizmos.cuboid(pos, GizmoStyle.stroke(colour, MARKER_LINE_WIDTH));
            box.setAlwaysOnTop();
            // If the key is missing, it says so, instead of being noticed only in front of the corpse
            String text = corpse.type()
                    + (com.shokiteufel.shokimod.scanner.CorpseKeys.missing(corpse.type()) ? " (no key)" : "");
            renderGizmoLabel(text, pos, colour);
        }

        // What the party has reported, in the color of its type
        for (var entry : com.shokiteufel.shokimod.scanner.CorpseFinder.reported().entrySet()) {
            BlockPos pos = entry.getKey();
            if (eye.distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5) > rangeSquared) {
                continue;
            }
            // If one sees it oneself, one's own marker applies
            if (standsThere(real, pos)) continue;

            int colour = corpseColour(entry.getValue(), argb);
            GizmoProperties box = Gizmos.cuboid(pos, GizmoStyle.stroke(colour, MARKER_LINE_WIDTH));
            box.setAlwaysOnTop();
            renderGizmoLabel(entry.getValue() + " (party)", pos, colour);
        }

        // If all are known, the remaining spots can no longer hold any
        if (cfg.corpseHideWhenDone && com.shokiteufel.shokimod.scanner.CorpseFinder.allFound()) return;

        for (BlockPos pos : com.shokiteufel.shokimod.scanner.MineshaftState.corpses()) {
            if (eye.distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5) > rangeSquared) {
                continue;
            }
            // If a recognized corpse is already there, the word "Corpse" next to it is only noise
            if (standsThere(real, pos)) continue;
            // Where one has already stood, the question is answered
            if (com.shokiteufel.shokimod.scanner.CorpseFinder.wasVisited(pos)) continue;

            GizmoProperties box = Gizmos.cuboid(pos, GizmoStyle.stroke(argb, MARKER_LINE_WIDTH));
            box.setAlwaysOnTop();
            renderGizmoLabel("Corpse", pos, argb);
        }
    }

    /**
     * Two blocks in front of the camera - where the crosshair is.
     *
     * The same starting point that SkyHanni takes for its waypoints (observed, no
     * code adopted): a line that begins at the point of view moves with the view
     * instead of straight across the screen.
     */
    public static Vec3 crosshair() {
        var camera = Minecraft.getInstance().gameRenderer.mainCamera();
        org.joml.Vector3f look = new org.joml.Vector3f(0.0F, 0.0F, -1.0F).rotate(camera.rotation());
        return camera.position().add(look.x() * 2.0, look.y() * 2.0, look.z() * 2.0);
    }

    /**
     * The color of a corpse type.
     *
     * The same assignment that Hypixel also uses in chat and that SkyHanni reads off:
     * Lapis blue, Tungsten grey, Umber gold, Vanguard white. An unknown type
     * keeps the configured color instead of being guessed.
     */
    private static int corpseColour(String type, int fallback) {
        if (type == null) return fallback;
        return switch (type.toLowerCase(java.util.Locale.ROOT)) {
            case "lapis" -> 0xFF5555FF;
            case "tungsten" -> 0xFFAAAAAA;
            case "umber" -> 0xFFFFAA00;
            case "vanguard" -> 0xFFFFFFFF;
            default -> fallback;
        };
    }

    /** Is there a corpse on this spot that is currently visible? */
    private static boolean standsThere(
            java.util.List<com.shokiteufel.shokimod.scanner.CorpseFinder.Corpse> real, BlockPos pos) {
        for (int i = 0; i < real.size(); i++) {
            if (real.get(i).pos().distSqr(pos) <= 4) return true;
        }
        return false;
    }

    // Beehives in the Forest. Harvested ones stay in place, we no longer show those
    private static void renderNests() {
        if (!NestTracker.isActive()) return;

        int argb = 0xFF000000 | ModConfig.INSTANCE.safari.nestColorRGB();
        for (NestTracker.Nest nest : NestTracker.nests()) {
            if (!nest.unpunched()) continue;
            GizmoProperties box = Gizmos.cuboid(nest.pos(), GizmoStyle.stroke(argb, MARKER_LINE_WIDTH));
            box.setAlwaysOnTop();
            renderGizmoLabel("Nest", nest.pos(), argb);
        }
    }

    // Gatherables lying on the ground. No block is placed; the visual is overlapping ItemDisplays
    private static void renderFloorDrops() {
        if (!FloorDropHandler.isActive()) return;

        int argb = 0xFF000000 | ModConfig.INSTANCE.safari.floorDropColorRGB();
        for (BlockPos pos : FloorDropHandler.positions()) {
            GizmoProperties box = Gizmos.cuboid(pos, GizmoStyle.stroke(argb, MARKER_LINE_WIDTH));
            box.setAlwaysOnTop();
            renderGizmoLabel("Floor Drop", pos, argb);
        }
    }

    // Breakable walls. Only show the ones still standing
    private static void renderSafariWalls() {
        if (!SafariExtras.wallsActive()) return;

        Minecraft client = Minecraft.getInstance();
        int argb = 0xFF000000 | ModConfig.INSTANCE.safari.wallColorRGB();
        for (BlockPos pos : SafariExtras.intactWalls(client)) {
            GizmoProperties box = Gizmos.cuboid(pos, GizmoStyle.stroke(argb, MARKER_LINE_WIDTH));
            box.setAlwaysOnTop();
            renderGizmoLabel("Wall", pos, argb);
        }
    }

    // Rockmite Mound. Found from hitboxes, so it works independently of the texture check
    private static void renderMounds() {
        if (!SafariExtras.moundsActive()) return;

        Minecraft client = Minecraft.getInstance();
        int argb = 0xFF000000 | ModConfig.INSTANCE.safari.moundColorRGB();
        for (BlockPos pos : SafariExtras.mounds(client)) {
            GizmoProperties box = Gizmos.cuboid(pos, GizmoStyle.stroke(argb, MARKER_LINE_WIDTH));
            box.setAlwaysOnTop();
            renderGizmoLabel("Mound", pos, argb);
        }
    }

    /** Like renderGizmoLabel, but at a position in the world instead of above a block (Dojo: the time above the zombie) */
    public static void renderGizmoLabelAt(String text, Vec3 pos, int argbColor) {
        // The size follows the distance to the camera (which is updated every frame, the player's only every tick): this way the text stays the same size and does not stutter
        Vec3 cameraPos = Minecraft.getInstance().gameRenderer.mainCamera().position();
        float textScale = (float) Math.max(0.02, cameraPos.distanceTo(pos) * 0.0025);
        TextGizmo.Style style = TextGizmo.Style.forColorAndCentered(argbColor).withScale(textScale * 20.0F);
        GizmoProperties properties = Gizmos.billboardText(text, pos, style);
        properties.setAlwaysOnTop();
    }

    public static Vec3 labelPos(BlockPos renderPos) {
        return new Vec3(renderPos.getX() + 0.5, renderPos.getY() + 1.5, renderPos.getZ() + 0.5);
    }

    public static void renderGizmoLabel(String text, BlockPos renderPos, int argbColor) {
        Vec3 pos = labelPos(renderPos);

        // Scale up in proportion to distance to keep the apparent size constant.
        // Using the player's tick position would update the scale only 20 times/sec and stutter,
        // so use the camera position, which is interpolated every frame
        Vec3 cameraPos = Minecraft.getInstance().gameRenderer.mainCamera().position();
        float textScale = (float) Math.max(0.02, cameraPos.distanceTo(pos) * 0.0025);

        TextGizmo.Style style = TextGizmo.Style.forColorAndCentered(argbColor)
                .withScale(textScale * 20.0F);
        GizmoProperties properties = Gizmos.billboardText(text, pos, style);
        properties.setAlwaysOnTop();
    }
}
