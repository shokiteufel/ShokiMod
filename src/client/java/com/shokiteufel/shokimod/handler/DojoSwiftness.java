package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.ShokiMod;
import com.shokiteufel.shokimod.data.FeatureGate;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.gizmos.GizmoProperties;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;

/**
 * Dojo > Swiftness helper (Idee und Regeln von Skyblocker, SwiftnessTestHelper): Im Test of Swiftness setzt Hypixel immer den naechsten gruenen Wollblock, zu dem man
 * laufen muss. Der Helfer legt einen gruenen Kasten, auch durch Waende zu sehen, um den neuesten.
 *
 * Die Bloecke kommen von {@link DojoBlocks} (Block-Updates); hier wird nur der neueste gemerkt und gezeichnet. Ein neuer Test vergisst den alten Block
 * (DojoState.generation()).
 */
public final class DojoSwiftness {

    /** Gruen, halb durchsichtig (Skyblocker: 0/1/0, Deckkraft 0,5) */
    private static final int FILL_ARGB = 0x8000FF00;
    /** So viele Bloecke schreibt das Protokoll je Test: Es soll zeigen, dass die Updates ankommen, nicht jeden Block aufzaehlen */
    private static final int LOG_MAX = 5;

    private static BlockPos lastBlock = null;
    private static int generation = -1;
    private static int logged = 0;

    private DojoSwiftness() {
    }

    /** Laeuft der Helfer gerade: eingeschaltet, in der Arena und im Test of Swiftness? */
    public static boolean active() {
        return FeatureGate.dojoSwiftness() && DojoState.inArena() && DojoState.challenge() == DojoState.Challenge.SWIFTNESS;
    }

    /** Ein neuer Test macht den alten Block ungueltig. Gibt zurueck, ob vergessen wurde */
    static boolean syncGeneration(int current) {
        if (current == generation) return false;
        generation = current;
        lastBlock = null;
        logged = 0;
        return true;
    }

    /** Der neueste gruene Block dieses Tests, oder null, wenn noch keiner kam (fuer den Test) */
    static BlockPos lastBlock() {
        return lastBlock;
    }

    static void clear() {
        lastBlock = null;
        generation = -1;
        logged = 0;
    }

    /** Ein Block-Update im laufenden Test: ein gruener Wollblock ist der neue Zielblock, alles andere aendert nichts */
    public static void onBlockUpdate(BlockPos pos, boolean limeWool) {
        syncGeneration(DojoState.generation());
        if (!limeWool || pos == null) return;
        // Das Paket reicht seine Position ggf. wieder und wieder weiter: eine eigene, feste Kopie
        lastBlock = pos.immutable();
        if (logged < LOG_MAX) {
            logged++;
            ShokiMod.LOGGER.info("[Dojo] Swiftness: new green block at {} {} {}", pos.getX(), pos.getY(), pos.getZ());
        }
    }

    /** Den Kasten um den neuesten Block zeichnen. Aus dem Bild gerufen (WorldTextRenderMixin) */
    public static void emitGizmos(Minecraft client) {
        if (client == null || client.level == null || !active()) return;
        syncGeneration(DojoState.generation());
        if (lastBlock == null) return;
        GizmoProperties box = Gizmos.cuboid(lastBlock, GizmoStyle.fill(FILL_ARGB));
        box.setAlwaysOnTop();
    }
}
