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

/** Kästen und Beschriftungen, die in der Welt stehen statt auf dem Bildschirm. */
public class WorldTextRenderer {

    /**
     * Nur der Rahmen, keine Füllung - wie in crittermod.
     * Eine gefüllte Box verdeckt genau das, was man sehen will.
     */
    private static final float MARKER_LINE_WIDTH = 2.0F;
    /** Wie weit eine Leichen-Stelle noch angeschrieben wird, in Blöcken. Fest */
    private static final double CORPSE_RANGE = 80.0;
    /** Die Farbe des übernächsten Punktes einer Runde */
    private static final int ROUTE_NEXT = 0xFFFF5555;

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
    }

    /**
     * Die Orte der Crystal Hollows (Mining > Map): der Name mit der Entfernung über jedem gemerkten Ort, in seiner Farbe, ohne Kasten - wie bei Skyblocker. Die Texte liegen
     * fertig in den Orten und werden alle halbe Sekunde erneuert (CrystalMap), nicht in jedem Bild.
     */
    private static void renderCrystalPlaces() {
        if (!com.shokiteufel.shokimod.handler.CrystalMap.worldNames()) return;
        for (var found : com.shokiteufel.shokimod.handler.CrystalMap.snapshot()) {
            renderGizmoLabel(found.label(), found.pos, found.argb);
        }
    }

    /**
     * Der nächste Punkt der Spawn-Runde.
     *
     * Dieselbe Sprache wie bei den Adern - Linie vom Fadenkreuz, Block als Umriss -,
     * damit man nicht zwei Zeichensysteme im Kopf behalten muss. Die Nummer daneben
     * sagt, wo in der Runde man steht.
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

        // Der übernächste Punkt in Rot: Er sagt die Richtung, bevor man am nächsten
        // ankommt - ohne Linie, sonst zeigen zwei Striche gleichzeitig irgendwohin
        BlockPos danach = com.shokiteufel.shokimod.scanner.RouteGuide.following();
        if (danach != null && !danach.equals(ziel)) {
            GizmoProperties naechste = Gizmos.cuboid(danach, GizmoStyle.stroke(ROUTE_NEXT, staerke));
            naechste.setAlwaysOnTop();
        }
    }

    /**
     * Die Edelstein-Adern des Schachts.
     *
     * Jede Ader bekommt ihren Rahmen und ihren Namen in ihrer eigenen Farbe, die
     * nächste dazu die Entfernung und einen Strich vom Spieler dorthin - die Frage
     * beim Ausminen ist nicht, wo überall etwas liegt, sondern wohin man als
     * Nächstes läuft. Was in der Wand steckt, steht dabei, damit man weiß, dass
     * man graben muss.
     */
    private static void renderGemstoneVeins(Minecraft client) {
        ModConfig.MineshaftCategory cfg = ModConfig.INSTANCE.mining.mineshaft;
        if (cfg.veins == ModConfig.VeinFilter.OFF) return;

        // Gezeigt wird eine Ader, nicht alle: die, zu der geführt wird, bis man dort war.
        // Kästen um jede gefundene Ader standen im Schacht übereinander und liessen den
        // Blick nirgends mehr durch - und gebraucht wird ohnehin nur die nächste
        var ziel = com.shokiteufel.shokimod.scanner.OreVeins.target();
        if (ziel == null) return;

        int argb = ziel.kind().argb();
        BlockPos andock = ziel.anchor();
        float staerke = Math.max(1, cfg.veinLineWidth);

        // Der Block, auf den es zugeht - als Umriss, damit die Ader dahinter sichtbar bleibt
        GizmoProperties ende = Gizmos.cuboid(andock, GizmoStyle.stroke(argb, staerke));
        ende.setAlwaysOnTop();

        // Die Führungslinie beginnt am Fadenkreuz. Von den Füßen aus lief sie quer durchs
        // Bild und wanderte bei jedem Schritt mit; vom Blickpunkt aus zeigt sie dorthin, wo
        // man sowieso hinsieht. So macht es SkyHanni, und darum sieht es dort ruhig aus
        if (cfg.veinArrow) {
            Vec3 mitte = new Vec3(andock.getX() + 0.5, andock.getY() + 0.5, andock.getZ() + 0.5);
            GizmoProperties line = Gizmos.line(crosshair(), mitte, argb, staerke);
            line.setAlwaysOnTop();
        }
    }

    /**
     * Die möglichen Leichen-Stellen im Glacite Mineshaft.
     *
     * Gezeigt wird, wo eine stehen kann - nicht, wo eine steht. Das ist der Sinn der
     * Sache: Der Schacht hat ein festes Muster, und wer die fünf Stellen abgeht,
     * sucht nicht den ganzen Bau ab.
     */
    private static void renderMineshaftCorpses(Minecraft client) {
        if (!com.shokiteufel.shokimod.scanner.MineshaftState.inMineshaft()) return;

        ModConfig.MineshaftCategory cfg = ModConfig.INSTANCE.mining.mineshaft;
        int argb = 0xFF000000 | cfg.corpseColorRGB();
        double range = CORPSE_RANGE;
        double rangeSquared = range * range;
        Vec3 eye = client.player.position();

        // Was wirklich dasteht, zuerst: dort braucht es keine Vermutung mehr
        java.util.List<com.shokiteufel.shokimod.scanner.CorpseFinder.Corpse> real =
                cfg.corpseLive ? com.shokiteufel.shokimod.scanner.CorpseFinder.visible() : java.util.List.of();
        for (var corpse : real) {
            BlockPos pos = corpse.pos();
            if (eye.distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5) > rangeSquared) {
                continue;
            }
            // Jede Sorte in ihrer Farbe: Lapis blau, Umber gold, Tungsten grau, Vanguard
            // weiß - so sieht man schon von weitem, ob der Weg sich lohnt
            int colour = corpseColour(corpse.type(), argb);
            GizmoProperties box = Gizmos.cuboid(pos, GizmoStyle.stroke(colour, MARKER_LINE_WIDTH));
            box.setAlwaysOnTop();
            // Fehlt der Schlüssel, steht es dran, statt vor der Leiche aufzufallen
            String text = corpse.type()
                    + (com.shokiteufel.shokimod.scanner.CorpseKeys.missing(corpse.type()) ? " (no key)" : "");
            renderGizmoLabel(text, pos, colour);
        }

        // Was die Party gemeldet hat, in der Farbe seiner Sorte
        for (var entry : com.shokiteufel.shokimod.scanner.CorpseFinder.reported().entrySet()) {
            BlockPos pos = entry.getKey();
            if (eye.distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5) > rangeSquared) {
                continue;
            }
            // Sieht man sie selbst, gilt der eigene Marker
            if (standsThere(real, pos)) continue;

            int colour = corpseColour(entry.getValue(), argb);
            GizmoProperties box = Gizmos.cuboid(pos, GizmoStyle.stroke(colour, MARKER_LINE_WIDTH));
            box.setAlwaysOnTop();
            renderGizmoLabel(entry.getValue() + " (party)", pos, colour);
        }

        // Sind alle bekannt, tragen die restlichen Stellen keine mehr
        if (cfg.corpseHideWhenDone && com.shokiteufel.shokimod.scanner.CorpseFinder.allFound()) return;

        for (BlockPos pos : com.shokiteufel.shokimod.scanner.MineshaftState.corpses()) {
            if (eye.distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5) > rangeSquared) {
                continue;
            }
            // Steht dort schon eine erkannte Leiche, ist das Wort "Corpse" daneben nur Lärm
            if (standsThere(real, pos)) continue;
            // Wo man schon stand, ist die Frage beantwortet
            if (com.shokiteufel.shokimod.scanner.CorpseFinder.wasVisited(pos)) continue;

            GizmoProperties box = Gizmos.cuboid(pos, GizmoStyle.stroke(argb, MARKER_LINE_WIDTH));
            box.setAlwaysOnTop();
            renderGizmoLabel("Corpse", pos, argb);
        }
    }

    /**
     * Zwei Blöcke vor der Kamera - dort, wo das Fadenkreuz steht.
     *
     * Derselbe Ansatzpunkt, den SkyHanni für seine Wegweiser nimmt (abgelesen, kein
     * Code übernommen): Eine Linie, die am Blickpunkt beginnt, läuft mit dem Blick
     * statt quer durchs Bild.
     */
    public static Vec3 crosshair() {
        var camera = Minecraft.getInstance().gameRenderer.mainCamera();
        org.joml.Vector3f look = new org.joml.Vector3f(0.0F, 0.0F, -1.0F).rotate(camera.rotation());
        return camera.position().add(look.x() * 2.0, look.y() * 2.0, look.z() * 2.0);
    }

    /**
     * Die Farbe einer Leichensorte.
     *
     * Dieselbe Zuordnung, die auch Hypixel im Chat benutzt und die SkyHanni abliest:
     * Lapis blau, Tungsten grau, Umber gold, Vanguard weiß. Eine unbekannte Sorte
     * behält die eingestellte Farbe, statt geraten zu werden.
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

    /** Liegt auf dieser Stelle eine Leiche, die gerade zu sehen ist? */
    private static boolean standsThere(
            java.util.List<com.shokiteufel.shokimod.scanner.CorpseFinder.Corpse> real, BlockPos pos) {
        for (int i = 0; i < real.size(); i++) {
            if (real.get(i).pos().distSqr(pos) <= 4) return true;
        }
        return false;
    }

    // Bienenstöcke im Forest. Abgeerntete bleiben stehen, die zeigen wir nicht mehr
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

    /** Wie renderGizmoLabel, aber an einer Stelle der Welt statt über einem Block (Dojo: die Zeit über dem Zombie) */
    public static void renderGizmoLabelAt(String text, Vec3 pos, int argbColor) {
        // Die Größe folgt der Entfernung zur Kamera (die wird je Bild fortgeschrieben, die des Spielers nur je Tick): so bleibt der Text gleich groß und ruckelt nicht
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
