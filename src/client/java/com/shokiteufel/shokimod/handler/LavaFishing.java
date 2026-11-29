package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.data.FeatureGate;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;

/**
 * Fishing > Lava fishing > Water to Lava: Wasser wird als Lava gezeichnet.
 *
 * <p>Wunsch des Users (29.11.): "bei dem Mod Noamm Version 1.3.2 ist ein Water to Lava replace - die Funktion haette ich gerne bei Shoki Fishing > Lava fishing". NoammAddons hat die
 * Umkehrung schon in 1.2.4 ("Lava to Water", {@code LavaToWater}: ersetzt Lava durch die Wasser-Textur); die Idee ist dieselbe, die Umsetzung hier eigene Arbeit.
 *
 * <p><b>Wie:</b> Minecraft zeichnet eine Fluessigkeit nach einem {@code FluidModel} (Texturen, Schicht, Faerbung), das {@code FluidStateModelSet#get(FluidState)} je Fluessigkeit
 * liefert. Der Mixin {@code FluidStateModelSetMixin} haengt sich an den Rueckgabewert dieser Methode: Ist die Funktion an und die Fluessigkeit Wasser (stehend oder fliessend), gibt er
 * das Modell von Lava zurueck. Das ist rein optisch und nur auf diesem Rechner: Das Wasser bleibt fuer das Spiel und den Server Wasser - Schwimmen, Angeln, Tod, alles wie sonst; es
 * sieht nur anders aus. Nicht angefasst werden der Nebel und das Bild unter Wasser (dort bleibt es blau): Das Lava-Bild haette die Sicht beim Tauchen auf wenige Bloecke genommen.
 *
 * <p><b>Beim Umschalten:</b> Die Bloecke einer Welt sind in fertig gebauten Abschnitten gemerkt; ein Wechsel der Einstellung faellt dort erst auf, wenn ein Abschnitt neu gebaut wird.
 * Darum fragt der Tick, ob sich der Schalter geaendert hat, und markiert dann alle Abschnitte in Sichtweite zum Neubauen ({@code ClientLevel#setSectionRangeDirty}) - einmal je Wechsel,
 * nicht je Bild. Beim Betreten einer Welt mit eingeschalteter Funktion ist nichts neu zu bauen: Dort gilt der Schalter schon, wenn die Abschnitte entstehen.
 *
 * <p>Eigene Funktion, keine der 26.3-Umstellung ({@link FeatureGate#waterToLava()}), von Haus aus aus.
 */
public final class LavaFishing {

    /** Was der Tick zuletzt umgesetzt hat; beim Start aus, wie die Einstellung */
    private static boolean applied = false;

    private LavaFishing() {
    }

    public static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(LavaFishing::tick);
    }

    /** Rein: Wird dieses Modell getauscht? Nur mit eingeschalteter Funktion und nur fuer Wasser */
    public static boolean shouldReplace(boolean enabled, boolean water) {
        return enabled && water;
    }

    /** Ist das Wasser - stehend oder fliessend? (Dieselben Fluessigkeiten, die Minecraft kennt; Lava bleibt Lava) */
    public static boolean isWater(Fluid fluid) {
        return fluid == Fluids.WATER || fluid == Fluids.FLOWING_WATER;
    }

    /** Rein: Muss der Tick die Abschnitte neu bauen lassen? Nur wenn sich der Schalter geaendert hat */
    static boolean changed(boolean enabledNow, boolean applied) {
        return enabledNow != applied;
    }

    /**
     * Rein: Die Abschnitte, die neu gebaut werden sollen - ein Quadrat um den Spieler, so breit wie die Sichtweite (mit einem Abschnitt Rand), in Abschnittskoordinaten
     * ({@code Position >> 4}). Gibt {@code {minX, minZ, maxX, maxZ}} zurueck, beide Ecken eingeschlossen.
     *
     * @param playerX    Block-X des Spielers
     * @param playerZ    Block-Z des Spielers
     * @param renderDist die Sichtweite in Abschnitten (Chunks)
     */
    static int[] area(int playerX, int playerZ, int renderDist) {
        int radius = Math.max(0, renderDist) + 1;
        int cx = playerX >> 4;
        int cz = playerZ >> 4;
        return new int[] {cx - radius, cz - radius, cx + radius, cz + radius};
    }

    private static void tick(Minecraft client) {
        boolean now = FeatureGate.waterToLava();
        if (!changed(now, applied)) return;
        applied = now;
        rebuild(client);
    }

    /** Alle Abschnitte in Sichtweite neu bauen lassen; ohne Welt oder Spieler gibt es nichts neu zu bauen (die naechste Welt entsteht schon mit dem Schalter) */
    private static void rebuild(Minecraft client) {
        ClientLevel level = client.level;
        if (level == null || client.player == null) return;
        int[] a = area(client.player.blockPosition().getX(), client.player.blockPosition().getZ(), client.options.getEffectiveRenderDistance());
        level.setSectionRangeDirty(a[0], level.getMinSectionY(), a[1], a[2], level.getMaxSectionY(), a[3]);
    }
}
