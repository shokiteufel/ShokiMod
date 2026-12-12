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
 * ikohS > Lava to Water (see-through): lava is drawn as water, one can look into and through it (until 2.8.15 under Fishing > Lava fishing).
 *
 * <p>Request of the user (29.11.): "in the mod Noamm version 1.3.2 there is a Water to Lava replace" - and then the correction: "I was wrong, it should be Lava to Water, not
 * the other way round, so that one can also look through the lava, basically exactly the one from Noamm". The model is {@code LavaToWater} in NoammAddons (1.2.4 read, settings "Color Tint", "Tint
 * Color", "Hide fog"); the implementation here is our own work (see CREDITS.md).
 *
 * <p><b>The model:</b> Minecraft draws a fluid according to a {@code FluidModel} (layer, textures, tinting), which {@code FluidStateModelSet#get(FluidState)} delivers per
 * fluid. {@code FluidStateModelSetMixin} hooks into the return value: if the feature is on and the fluid is lava (still or flowing), it returns the model of water
 * ({@link #tinted}: with a custom color if desired). Because the model of water is in the translucent layer, one can see through the lava.
 *
 * <p><b>The fog:</b> if the head is in lava, Minecraft takes the dense red lava fog ({@code LavaFogEnvironment}). With "Hide fog", {@code LavaFogEnvironmentMixin} removes the
 * fog ({@link #hideFog}: opacity 0, start and end of the fog at the view distance) and gives as the color of the view that of water or the custom tint ({@link #baseColor}).
 * On 26.3 {@code getBaseColor} returns a {@code Vector3fc} (in Noamm's 26.1.2 still an {@code int}), and the fog also sets {@code skyEnd} and {@code cloudEnd}.
 *
 * <p>This is purely visual and only on this computer: the lava remains lava for the game and the server - it burns as usual.
 *
 * <p><b>On switching:</b> finished sections remember their fluid models; a change of the setting is only noticed when a section is rebuilt. Therefore the
 * tick looks at the state (on, tint, color) and has the sections within view distance rebuilt ({@code ClientLevel#setSectionRangeDirty}) - but only once the state has stayed
 * the same for half a second: if one drags the color in the color picker, it changes in every tick, and rebuilding the whole view distance every time would make the game stutter. On
 * entering a world with the feature switched on there is nothing to rebuild: there the state already applies when the sections are created.
 *
 * <p>A feature of its own, none of the 26.3 switchover ({@link com.shokiteufel.shokimod.data.FeatureGate#lavaToWater()}), off by default.
 *
 * <p><b>The second version (since 2.8.17, Fishing > Lava to Water):</b> that of SkyHanni ({@code LavaReplacement}). Lava also gets the model of water, but in the
 * opaque layer ({@link ChunkSectionLayer#SOLID}) - one cannot see through, and the fog stays as it is. It applies only in SkyBlock and, depending on the setting, everywhere or on the
 * chosen islands ({@link #opaqueFor}); the tick computes this once per tick and remembers it ({@link #opaqueActive()}), the mixins only ask for the remembered value. If the island or the world changes,
 * the tick rebuilds the sections ({@link Watch}): in a new world the state starts where it was when the first sections were built ({@link Watch#reset}), and a change after that
 * - the island is only reported by the tab list later - triggers the rebuild. If both versions are on, the see-through one from ikohS applies.
 */
public final class LavaFishing {

    /** How many ticks the state has to stay the same before the sections are rebuilt (10 = half a second) */
    static final int SETTLE_TICKS = 10;

    /** The default color of Noamm: 63 / 118 / 228 */
    static final int DEFAULT_TINT = 0x3F76E4;

    private static final Watch WATCH = new Watch();

    /** The tint the mixins read: -1 = no tint. The tick keeps it up to date, so that the mixin does not have to read text while building */
    private static volatile int tintRgb = -1;

    /** The last built model with tint; the model of water beneath it is only delivered once, otherwise the build would start anew on every call */
    private static volatile Tinted cache;

    private record Tinted(FluidModel base, int rgb, FluidModel result) {
    }

    /** Does the opaque version (SkyHanni) currently apply? The tick keeps it up to date, so that the mixin does not have to look up an island while building */
    private static volatile boolean opaqueActive = false;

    /** The last built opaque model; the model of water beneath it is only delivered once, otherwise the build would start anew on every call */
    private static volatile Opaque opaqueCache;

    private record Opaque(FluidModel base, FluidModel result) {
    }

    /** The world the tick last computed with: a change of world resets the rebuild state */
    private static ClientLevel lastLevel;

    /** The fog object of water, built only on first use (not when this class is loaded) */
    private static final class WaterFog {
        static final WaterFogEnvironment INSTANCE = new WaterFogEnvironment();
    }

    private LavaFishing() {
    }

    public static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(LavaFishing::tick);
    }

    // ------------------------------------------------------------------ what gets swapped

    /** Pure: is this model swapped? Only with the feature switched on and only for lava */
    public static boolean shouldReplace(boolean enabled, boolean lava) {
        return enabled && lava;
    }

    /** Is this lava - still or flowing? (Water stays water) */
    public static boolean isLava(Fluid fluid) {
        return fluid == Fluids.LAVA || fluid == Fluids.FLOWING_LAVA;
    }

    /** The tint the mixins are currently reading: -1 = no tint */
    public static int tintRgb() {
        return tintRgb;
    }

    /** The model of water, with the custom tint if desired (the tick keeps it up to date) */
    public static FluidModel tinted(FluidModel water) {
        return tinted(water, tintRgb);
    }

    /**
     * The model of water with constant color {@code rgb} (color and particle color equal, as in Noamm); {@code rgb < 0} returns the model unchanged. The same model comes
     * back as long as model and color are the same - the call happens for every fluid block when building a section, from several threads.
     */
    static FluidModel tinted(FluidModel water, int rgb) {
        if (rgb < 0) return water;
        Tinted c = cache;
        if (c != null && c.base == water && c.rgb == rgb) return c.result;
        FluidModel made = new FluidModel(water.layer(), water.stillMaterial(), water.flowingMaterial(), water.overlayMaterial(), BlockTintSources.constant(rgb, rgb));
        cache = new Tinted(water, rgb, made);
        return made;
    }

    // ------------------------------------------------------------------ the opaque version (SkyHanni)

    /** Does the opaque version currently apply? Asked by the mixin, once per fluid block while building: just one field access */
    public static boolean opaqueActive() {
        return opaqueActive;
    }

    /**
     * The model of water in the opaque layer (textures and tinting unchanged, as SkyHanni builds it). The same model comes back as long as that of water is the same - the
     * call happens for every fluid block when building a section, from several threads.
     */
    public static FluidModel opaque(FluidModel water) {
        Opaque c = opaqueCache;
        if (c != null && c.base == water) return c.result;
        FluidModel made = new FluidModel(ChunkSectionLayer.SOLID, water.stillMaterial(), water.flowingMaterial(), water.overlayMaterial(), water.tintSource());
        opaqueCache = new Opaque(water, made);
        return made;
    }

    /**
     * Pure: does the opaque version apply here? Only in SkyBlock and only with the switch; then everywhere or on one of the chosen islands. An area not read yet ("Unknown", empty)
     * belongs to no island.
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
     * Pure: is the area of the tab list this island? Compared in lower case, both spellings of the area line ("Dungeons"/"Catacombs", "Kuudra's Hollow"/"Kuudra", as with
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

    // ------------------------------------------------------------------ the fog

    /** Removes the lava fog: transparent color, start and end of the fog - also for sky and clouds - where the view distance ends */
    public static void hideFog(FogData fog, float renderDistance) {
        fog.color.set(fog.color.x, fog.color.y, fog.color.z, 0f);
        fog.environmentalStart = renderDistance;
        fog.environmentalEnd = renderDistance;
        fog.skyEnd = renderDistance;
        fog.cloudEnd = renderDistance;
    }

    /** The color of the view in the lava: the custom tint, otherwise that of the water */
    public static Vector3fc baseColor(ClientLevel level, Camera camera, int renderDistance, float partialTicks) {
        return baseColor(tintRgb, level, camera, renderDistance, partialTicks);
    }

    static Vector3fc baseColor(int rgb, ClientLevel level, Camera camera, int renderDistance, float partialTicks) {
        return rgb >= 0 ? ARGB.vector3fFromRGB24(rgb) : WaterFog.INSTANCE.getBaseColor(level, camera, renderDistance, partialTicks);
    }

    // ------------------------------------------------------------------ the tint

    /** Pure: which tint applies? -1 if the feature or the tint is off, otherwise the color without opacity */
    static int tintFor(boolean enabled, boolean colorTint, String colour) {
        return enabled && colorTint ? staticRgb(colour, DEFAULT_TINT) : -1;
    }

    /**
     * Pure: the fixed color from the picker's text ("Tempo:Deckkraft:R:G:B") or from six hex digits. The speed with which the picker cycles a color through the rainbow
     * does not count here: a color that changes every tick would have the sections rebuilt every tick.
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

    // ------------------------------------------------------------------ the tick

    /** Pure: a numeric value for the state that affects the sections: 0 = off, otherwise on (with or without tint, each color separately) */
    static long key(boolean enabled, int tint) {
        if (!enabled) return 0L;
        return 1L | ((tint >= 0 ? (long) (tint & 0xFFFFFF) + 1L : 0L) << 1);
    }

    /** Pure: the numeric value with the opaque version: if the see-through one applies, only it counts (it wins); otherwise the opaque one is a state of its own */
    static long key(boolean enabled, int tint, boolean opaque) {
        if (enabled) return key(true, tint);
        return opaque ? 1L << 40 : 0L;
    }

    /**
     * Remembers what was applied last and says when the sections have to be rebuilt: the state has to differ from the one they were last built with, and
     * have stayed the same for {@link #SETTLE_TICKS} ticks.
     */
    static final class Watch {
        long applied = 0L;
        private long seen = 0L;
        private int stable = 0;

        /** In a new world: the first sections are created with the current state, there is nothing to rebuild - only a change after that triggers it */
        void reset(long now) {
            applied = now;
            seen = now;
            stable = SETTLE_TICKS;
        }

        /** @return true if a rebuild is due now (once per change) */
        boolean tick(long now) {
            if (now != seen) {
                // The tick in which the new state is there for the first time counts as the first equal tick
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
     * Pure: the sections that are to be rebuilt - a square around the player, as wide as the view distance (with one section of margin), in section coordinates
     * ({@code Position >> 4}). Returns {@code {minX, minZ, maxX, maxZ}}, both corners included.
     *
     * @param playerX    block X of the player
     * @param playerZ    block Z of the player
     * @param renderDist the view distance in sections (chunks)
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
            // A different world (or none): its sections are created with the current state
            lastLevel = client.level;
            WATCH.reset(key);
        } else if (WATCH.tick(key)) {
            rebuild(client);
        }
    }

    /** Have all sections within view distance rebuilt; without world or player there is nothing to rebuild (the next world is already created with the state) */
    private static void rebuild(Minecraft client) {
        ClientLevel level = client.level;
        if (level == null || client.player == null) return;
        int[] a = area(client.player.blockPosition().getX(), client.player.blockPosition().getZ(), client.options.getEffectiveRenderDistance());
        level.setSectionRangeDirty(a[0], level.getMinSectionY(), a[1], a[2], level.getMaxSectionY(), a[3]);
    }
}
