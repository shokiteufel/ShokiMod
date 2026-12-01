package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.data.ColourText;
import com.shokiteufel.shokimod.data.GameState;
import com.shokiteufel.shokimod.data.ModConfig;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.color.block.BlockTintSources;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.block.FluidModel;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import net.minecraft.client.renderer.fog.FogData;
import net.minecraft.client.renderer.fog.environment.WaterFogEnvironment;
import net.minecraft.util.ARGB;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;

import org.joml.Vector3fc;

import java.util.List;
import java.util.Locale;

/**
 * ikohS > Lava to Water (see-through): Lava wird als Wasser gezeichnet, man sieht hinein und hindurch (bis 2.8.15 unter Fishing > Lava fishing).
 *
 * <p>Wunsch des Users (29.11.): "bei dem Mod Noamm Version 1.3.2 ist ein Water to Lava replace" - und dann die Korrektur: "ich habe mich vertan, es soll Lava to Water sein, nicht
 * andersrum, so dass man auch durch die Lava gucken kann, quasi genau das von Noamm". Die Vorlage ist {@code LavaToWater} in NoammAddons (1.2.4 gelesen, Einstellungen "Color Tint", "Tint
 * Color", "Hide fog"); die Umsetzung hier ist eigene Arbeit (siehe CREDITS.md).
 *
 * <p><b>Das Modell:</b> Minecraft zeichnet eine Fluessigkeit nach einem {@code FluidModel} (Schicht, Texturen, Faerbung), das {@code FluidStateModelSet#get(FluidState)} je Fluessigkeit
 * liefert. {@code FluidStateModelSetMixin} haengt sich an den Rueckgabewert: Ist die Funktion an und die Fluessigkeit Lava (stehend oder fliessend), gibt er das Modell von Wasser zurueck
 * ({@link #tinted}: auf Wunsch mit eigener Farbe). Weil das Modell von Wasser in der durchsichtigen Schicht liegt, sieht man durch die Lava hindurch.
 *
 * <p><b>Der Nebel:</b> Steckt der Kopf in Lava, nimmt Minecraft den dichten roten Lava-Nebel ({@code LavaFogEnvironment}). {@code LavaFogEnvironmentMixin} nimmt mit "Hide fog" den
 * Nebel weg ({@link #hideFog}: Deckkraft 0, Anfang und Ende des Nebels in der Sichtweite) und gibt als Farbe der Sicht die von Wasser oder den eigenen Farbton ({@link #baseColor}).
 * Auf 26.3 liefert {@code getBaseColor} einen {@code Vector3fc} (bei Noamms 26.1.2 noch einen {@code int}), und der Nebel setzt auch {@code skyEnd} und {@code cloudEnd}.
 *
 * <p>Das ist rein optisch und nur auf diesem Rechner: Die Lava bleibt fuer das Spiel und den Server Lava - sie verbrennt wie sonst.
 *
 * <p><b>Beim Umschalten:</b> Fertig gebaute Abschnitte merken ihre Fluessigkeits-Modelle; ein Wechsel der Einstellung faellt erst auf, wenn ein Abschnitt neu gebaut wird. Darum schaut der
 * Tick auf den Zustand (an, Farbton, Farbe) und laesst die Abschnitte in Sichtweite neu bauen ({@code ClientLevel#setSectionRangeDirty}) - aber erst, wenn der Zustand eine halbe Sekunde
 * gleich geblieben ist: Zieht man im Farbwaehler an der Farbe, aendert sie sich in jedem Tick, und jedes Mal die ganze Sichtweite neu zu bauen, wuerde das Spiel ruckeln lassen. Beim
 * Betreten einer Welt mit eingeschalteter Funktion ist nichts neu zu bauen: Dort gilt der Zustand schon, wenn die Abschnitte entstehen.
 *
 * <p>Eigene Funktion, keine der 26.3-Umstellung ({@link com.shokiteufel.shokimod.data.FeatureGate#lavaToWater()}), von Haus aus aus.
 *
 * <p><b>Die zweite Fassung (seit 2.8.17, Fishing > Lava to Water):</b> die von SkyHanni ({@code LavaReplacement}). Lava bekommt ebenfalls das Modell von Wasser, aber in der
 * undurchsichtigen Schicht ({@link ChunkSectionLayer#SOLID}) - man sieht nicht hindurch, und der Nebel bleibt, wie er ist. Sie gilt nur in SkyBlock und je nach Einstellung ueberall oder auf den
 * gewaehlten Inseln ({@link #opaqueFor}); der Tick rechnet das einmal je Tick und merkt es sich ({@link #opaqueActive()}), die Mixins fragen nur das Gemerkte. Wechselt die Insel oder die Welt,
 * baut der Tick die Abschnitte neu ({@link Watch}): In einer neuen Welt beginnt der Zustand dort, wo er beim Bauen der ersten Abschnitte war ({@link Watch#reset}), und ein Wechsel danach
 * - die Insel wird erst von der Tab-Liste gemeldet - loest den Neubau aus. Sind beide Fassungen an, gilt die durchsichtige aus ikohS.
 */
public final class LavaFishing {

    /** Wie viele Ticks der Zustand gleich bleiben muss, bevor die Abschnitte neu gebaut werden (10 = eine halbe Sekunde) */
    static final int SETTLE_TICKS = 10;

    /** Die Vorgabe-Farbe von Noamm: 63 / 118 / 228 */
    static final int DEFAULT_TINT = 0x3F76E4;

    private static final Watch WATCH = new Watch();

    /** Der Farbton, den die Mixins lesen: -1 = kein Farbton. Der Tick fuehrt ihn nach, damit der Mixin beim Bauen keinen Text lesen muss */
    private static volatile int tintRgb = -1;

    /** Das zuletzt gebaute Modell mit Farbton; das Modell von Wasser darunter wird nur einmal geliefert, der Bau ginge sonst in jedem Aufruf neu los */
    private static volatile Tinted cache;

    private record Tinted(FluidModel base, int rgb, FluidModel result) {
    }

    /** Gilt die undurchsichtige Fassung (SkyHanni) gerade? Der Tick fuehrt es nach, damit der Mixin beim Bauen keine Insel nachschlagen muss */
    private static volatile boolean opaqueActive = false;

    /** Das zuletzt gebaute undurchsichtige Modell; das Modell von Wasser darunter wird nur einmal geliefert, der Bau ginge sonst in jedem Aufruf neu los */
    private static volatile Opaque opaqueCache;

    private record Opaque(FluidModel base, FluidModel result) {
    }

    /** Die Welt, mit der der Tick zuletzt rechnete: ein Wechsel der Welt setzt den Zustand des Neubaus zurueck */
    private static ClientLevel lastLevel;

    /** Das Nebel-Objekt von Wasser, erst beim ersten Gebrauch gebaut (nicht beim Laden dieser Klasse) */
    private static final class WaterFog {
        static final WaterFogEnvironment INSTANCE = new WaterFogEnvironment();
    }

    private LavaFishing() {
    }

    public static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(LavaFishing::tick);
    }

    // ------------------------------------------------------------------ was getauscht wird

    /** Rein: Wird dieses Modell getauscht? Nur mit eingeschalteter Funktion und nur fuer Lava */
    public static boolean shouldReplace(boolean enabled, boolean lava) {
        return enabled && lava;
    }

    /** Ist das Lava - stehend oder fliessend? (Wasser bleibt Wasser) */
    public static boolean isLava(Fluid fluid) {
        return fluid == Fluids.LAVA || fluid == Fluids.FLOWING_LAVA;
    }

    /** Der Farbton, den die Mixins gerade lesen: -1 = kein Farbton */
    public static int tintRgb() {
        return tintRgb;
    }

    /** Das Modell von Wasser, auf Wunsch mit dem eigenen Farbton (der Tick fuehrt ihn nach) */
    public static FluidModel tinted(FluidModel water) {
        return tinted(water, tintRgb);
    }

    /**
     * Das Modell von Wasser mit konstanter Farbe {@code rgb} (Farbe und Partikelfarbe gleich, wie bei Noamm); {@code rgb < 0} liefert das Modell unveraendert. Dasselbe Modell kommt
     * wieder, solange Modell und Farbe dieselben sind - der Aufruf geschieht fuer jeden Fluessigkeits-Block beim Bauen eines Abschnitts, von mehreren Threads.
     */
    static FluidModel tinted(FluidModel water, int rgb) {
        if (rgb < 0) return water;
        Tinted c = cache;
        if (c != null && c.base == water && c.rgb == rgb) return c.result;
        FluidModel made = new FluidModel(water.layer(), water.stillMaterial(), water.flowingMaterial(), water.overlayMaterial(), BlockTintSources.constant(rgb, rgb));
        cache = new Tinted(water, rgb, made);
        return made;
    }

    // ------------------------------------------------------------------ die undurchsichtige Fassung (SkyHanni)

    /** Gilt die undurchsichtige Fassung gerade? Vom Mixin gefragt, einmal je Fluessigkeits-Block beim Bauen: nur ein Feldzugriff */
    public static boolean opaqueActive() {
        return opaqueActive;
    }

    /**
     * Das Modell von Wasser in der undurchsichtigen Schicht (Texturen und Faerbung unveraendert, wie SkyHanni es baut). Dasselbe Modell kommt wieder, solange das von Wasser dasselbe ist - der
     * Aufruf geschieht fuer jeden Fluessigkeits-Block beim Bauen eines Abschnitts, von mehreren Threads.
     */
    public static FluidModel opaque(FluidModel water) {
        Opaque c = opaqueCache;
        if (c != null && c.base == water) return c.result;
        FluidModel made = new FluidModel(ChunkSectionLayer.SOLID, water.stillMaterial(), water.flowingMaterial(), water.overlayMaterial(), water.tintSource());
        opaqueCache = new Opaque(water, made);
        return made;
    }

    /**
     * Rein: Gilt die undurchsichtige Fassung hier? Nur in SkyBlock und nur mit dem Schalter; dann ueberall oder auf einer der gewaehlten Inseln. Ein noch nicht gelesenes Gebiet ("Unknown", leer)
     * zaehlt zu keiner Insel.
     */
    static boolean opaqueFor(boolean skyblock, boolean enabled, boolean everywhere, List<ModConfig.LavaIsland> islands, String map) {
        if (!skyblock || !enabled) return false;
        if (everywhere) return true;
        if (islands == null) return false;
        for (ModConfig.LavaIsland island : islands) {
            if (inIsland(island, map)) return true;
        }
        return false;
    }

    /**
     * Rein: Ist das Gebiet der Tab-Liste diese Insel? Klein geschrieben verglichen, beide Schreibweisen der Gebietszeile ("Dungeons"/"Catacombs", "Kuudra's Hollow"/"Kuudra", wie bei
     * {@code HideOtherHooks}).
     */
    static boolean inIsland(ModConfig.LavaIsland island, String map) {
        if (island == null || map == null) return false;
        String m = map.trim().toLowerCase(Locale.ROOT);
        return switch (island) {
            case KUUDRA -> m.equals("kuudra's hollow") || m.equals("kuudra");
            case DUNGEONS -> m.equals("dungeons") || m.equals("dungeon") || m.equals("catacombs");
            case CRIMSON_ISLE -> m.equals("crimson isle");
        };
    }

    // ------------------------------------------------------------------ der Nebel

    /** Nimmt den Lava-Nebel weg: durchsichtige Farbe, Anfang und Ende des Nebels - auch fuer Himmel und Wolken - dort, wo die Sichtweite endet */
    public static void hideFog(FogData fog, float renderDistance) {
        fog.color.set(fog.color.x, fog.color.y, fog.color.z, 0f);
        fog.environmentalStart = renderDistance;
        fog.environmentalEnd = renderDistance;
        fog.skyEnd = renderDistance;
        fog.cloudEnd = renderDistance;
    }

    /** Die Farbe der Sicht in der Lava: der eigene Farbton, sonst die des Wassers */
    public static Vector3fc baseColor(ClientLevel level, Camera camera, int renderDistance, float partialTicks) {
        return baseColor(tintRgb, level, camera, renderDistance, partialTicks);
    }

    static Vector3fc baseColor(int rgb, ClientLevel level, Camera camera, int renderDistance, float partialTicks) {
        return rgb >= 0 ? ARGB.vector3fFromRGB24(rgb) : WaterFog.INSTANCE.getBaseColor(level, camera, renderDistance, partialTicks);
    }

    // ------------------------------------------------------------------ der Farbton

    /** Rein: Welcher Farbton gilt? -1, wenn die Funktion oder der Farbton aus ist, sonst die Farbe ohne Deckkraft */
    static int tintFor(boolean enabled, boolean colorTint, String colour) {
        return enabled && colorTint ? staticRgb(colour, DEFAULT_TINT) : -1;
    }

    /**
     * Rein: Die feste Farbe aus dem Text des Waehlers ("Tempo:Deckkraft:R:G:B") oder aus sechs Hexstellen. Das Tempo, mit dem der Waehler eine Farbe durch den Regenbogen laufen laesst,
     * zaehlt hier nicht: Eine Farbe, die sich je Tick aendert, liesse die Abschnitte je Tick neu bauen.
     */
    static int staticRgb(String text, int fallback) {
        if (text != null && text.indexOf(':') >= 0) {
            String[] p = text.trim().split(":");
            if (p.length != 5) return fallback;
            try {
                int r = Integer.parseInt(p[2].trim());
                int g = Integer.parseInt(p[3].trim());
                int b = Integer.parseInt(p[4].trim());
                if (r < 0 || r > 255 || g < 0 || g > 255 || b < 0 || b > 255) return fallback;
                return (r << 16) | (g << 8) | b;
            } catch (NumberFormatException e) {
                return fallback;
            }
        }
        return ColourText.rgb(text, fallback);
    }

    // ------------------------------------------------------------------ der Tick

    /** Rein: Ein Zahlenwert fuer den Zustand, der die Abschnitte beeinflusst: 0 = aus, sonst an (mit oder ohne Farbton, jede Farbe einzeln) */
    static long key(boolean enabled, int tint) {
        if (!enabled) return 0L;
        return 1L | ((tint >= 0 ? (long) (tint & 0xFFFFFF) + 1L : 0L) << 1);
    }

    /** Rein: Der Zahlenwert mit der undurchsichtigen Fassung: Gilt die durchsichtige, zaehlt nur sie (sie gewinnt); sonst ist die undurchsichtige ein eigener Zustand */
    static long key(boolean enabled, int tint, boolean opaque) {
        if (enabled) return key(true, tint);
        return opaque ? 1L << 40 : 0L;
    }

    /**
     * Merkt, was zuletzt umgesetzt wurde, und sagt, wann die Abschnitte neu zu bauen sind: Der Zustand muss sich von dem unterscheiden, womit zuletzt gebaut wurde, und
     * {@link #SETTLE_TICKS} Ticks lang gleich geblieben sein.
     */
    static final class Watch {
        long applied = 0L;
        private long seen = 0L;
        private int stable = 0;

        /** In einer neuen Welt: Die ersten Abschnitte entstehen mit dem Zustand von jetzt, es gibt nichts neu zu bauen - erst ein Wechsel danach loest es aus */
        void reset(long now) {
            applied = now;
            seen = now;
            stable = SETTLE_TICKS;
        }

        /** @return true, wenn jetzt neu zu bauen ist (einmal je Wechsel) */
        boolean tick(long now) {
            if (now != seen) {
                // Der Tick, in dem der neue Zustand zum ersten Mal da ist, zaehlt als erster gleicher Tick
                seen = now;
                stable = 1;
            } else if (stable < Integer.MAX_VALUE) {
                stable++;
            }
            if (now != applied && stable >= SETTLE_TICKS) {
                applied = now;
                return true;
            }
            return false;
        }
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
        ModConfig.LavaSeeThroughCategory c = ModConfig.INSTANCE.ikohS.lavaToWater;
        int tint = tintFor(c.lavaToWater, c.colorTint, c.tintColour);
        tintRgb = tint;
        ModConfig.LavaReplacementCategory r = ModConfig.INSTANCE.fishing.lavaToWater;
        boolean opaque = opaqueFor(GameState.Server.isSkyblock(), r.enabled, r.everywhere, r.islands, GameState.Server.map);
        opaqueActive = opaque;
        long key = key(c.lavaToWater, tint, opaque);
        if (client.level != lastLevel) {
            // Eine andere Welt (oder keine): ihre Abschnitte entstehen mit dem Zustand von jetzt
            lastLevel = client.level;
            WATCH.reset(key);
        } else if (WATCH.tick(key)) {
            rebuild(client);
        }
    }

    /** Alle Abschnitte in Sichtweite neu bauen lassen; ohne Welt oder Spieler gibt es nichts neu zu bauen (die naechste Welt entsteht schon mit dem Zustand) */
    private static void rebuild(Minecraft client) {
        ClientLevel level = client.level;
        if (level == null || client.player == null) return;
        int[] a = area(client.player.blockPosition().getX(), client.player.blockPosition().getZ(), client.options.getEffectiveRenderDistance());
        level.setSectionRangeDirty(a[0], level.getMinSectionY(), a[1], a[2], level.getMaxSectionY(), a[3]);
    }
}
