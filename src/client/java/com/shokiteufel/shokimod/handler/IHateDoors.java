package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.data.FeatureGate;
import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.data.ModConfig.GlassColour;
import com.shokiteufel.shokimod.data.ModConfig.IHateDoorsCategory;
import com.shokiteufel.shokimod.dungeonkarte.Raster;
import com.shokiteufel.shokimod.util.DungeonLog;

import java.util.HashMap;
import java.util.Map;
import java.util.Objects;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/**
 * "I hate doors": the doors of the dungeon (entrance, wither, blood) are replaced by glass in the client. One to one from NoammAddons
 * (CC0, {@code IHateDoors.kt} along with the mixins {@code MixinRenderSectionRegion} and {@code MixinSodiumLevelSlice}; there it belongs to the "cheat" build).
 *
 * <p>It is only the rendering: the mixins swap the block that the renderer of a chunk section reads while building the mesh
 * ({@code RenderSectionRegion.getBlockState}, with Sodium {@code LevelSlice.getBlockState}). The world, the collision and everything the server
 * sees stay as they are. Replacement happens only in the dungeon and not in the boss room, only at height 69 to 72 and only where a door slot of the
 * grid lies (every second slot in steps of 16 blocks, starting from the first room).
 *
 * <p>So that a change (setting, entering the dungeon) becomes visible, {@link #tick} marks the sections of the doors for redrawing -
 * just like in Noamm only where the block really renders differently.
 */
public final class IHateDoors {

    /** The distance between two grid slots: half a room size (in Noamm {@code DungeonScanner.roomSize / 2}) */
    static final int TUER_SCHRITT = Raster.RAUM / 2;
    private static final int UNTEN = 69;
    private static final int OBEN = 72;
    /** Ten slots in steps, plus the two blocks of a door behind the last slot (Noamm: {@code 10 * doorStep + 2}) */
    private static final int GRENZE = 10 * TUER_SCHRITT + 2;
    /** Height 69 to 72 lies in the section with index 4 (height 64 to 79) */
    private static final int ABSCHNITT_Y = 4;

    private static final Map<Block, BlockState> LEER = Map.of();
    /** Which block is drawn as which glass; swapped atomically, because the chunk render threads read along */
    private static volatile Map<Block, BlockState> ersatz = LEER;

    private static int ticks;
    private static int unterschrift = -1;
    private static Object letzteWelt;
    private static boolean warImDungeon;

    private IHateDoors() {
    }

    public static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(IHateDoors::tick);
    }

    // ------------------------------------------------------------------ the hook of the mixins (called by the render threads)

    /**
     * The block that the renderer should see at this position. Called for every block the renderer reads: therefore first the cheap
     * questions (is something set, is the height right), then the mapping of the block, and the location last.
     */
    public static BlockState renderState(int x, int y, int z, BlockState original) {
        Map<Block, BlockState> karte = ersatz;
        if (karte == LEER) return original;
        if (y < UNTEN || y > OBEN) return original;
        BlockState glas = karte.get(original.getBlock());
        if (glas == null) return original;
        if (!DungeonLauf.imDungeon() || DungeonLauf.imBoss()) return original;
        return tuerPlatz(x, y, z) ? glas : original;
    }

    /**
     * Does this position lie on a door slot of the grid? Noamm's calculation: from the corner of the first room (one before it) in steps of
     * 16 blocks; a slot counts as a door if row and column together are odd, and the door is three blocks wide.
     */
    static boolean tuerPlatz(int x, int y, int z) {
        if (y < UNTEN || y > OBEN) return false;
        int gitterX = x - Raster.START + 1;
        int gitterZ = z - Raster.START + 1;
        if (gitterX < 0 || gitterX > GRENZE) return false;
        if (gitterZ < 0 || gitterZ > GRENZE) return false;
        if (gitterX % TUER_SCHRITT > 2) return false;
        if (gitterZ % TUER_SCHRITT > 2) return false;
        return ((gitterX / TUER_SCHRITT + gitterZ / TUER_SCHRITT) & 1) != 0;
    }

    // ------------------------------------------------------------------ settings and redrawing

    private static void tick(Minecraft client) {
        if (++ticks % 10 != 0) return;
        ClientLevel welt = client.level;
        if (welt == null || !FeatureGate.iHateDoors()) {
            // Switched off: the glass has to turn back into a door - have the already built sections redrawn (only if one was in the dungeon)
            Map<Block, BlockState> vorher = ersatz;
            if (vorher != LEER) {
                ersatz = LEER;
                if (welt != null && warImDungeon) tuerenNeuZeichnen(welt, vorher, LEER);
            }
            unterschrift = -1;
            warImDungeon = false;
            return;
        }
        if (welt != letzteWelt) {
            letzteWelt = welt;
            warImDungeon = false;
        }
        IHateDoorsCategory c = ModConfig.INSTANCE.ikohS.dungeon.iHateDoors;
        int neueUnterschrift = unterschrift(c);
        boolean imDungeon = DungeonLauf.imDungeon();
        if (neueUnterschrift != unterschrift) {
            unterschrift = neueUnterschrift;
            Map<Block, BlockState> vorher = ersatz;
            Map<Block, BlockState> nachher = bauen(c);
            ersatz = nachher;
            // Noamm: a change of the setting marks the doors only in the dungeon (outside there are none)
            if (imDungeon) tuerenNeuZeichnen(welt, vorher, nachher);
        } else if (imDungeon && !warImDungeon && ersatz != LEER) {
            // On entering the dungeon the first chunk sections had already been built before it was clear that one is in the dungeon
            tuerenNeuZeichnen(welt, LEER, ersatz);
        }
        warImDungeon = imDungeon;
    }

    /** A numeric value that changes as soon as something changes in the settings - so the map is not rebuilt in every tick */
    private static int unterschrift(IHateDoorsCategory c) {
        int u = (c.glassEntrance ? 1 : 0) | (c.glassWither ? 2 : 0) | (c.glassBlood ? 4 : 0);
        u = u * 32 + ordinal(c.entranceGlass);
        u = u * 32 + ordinal(c.witherGlass);
        u = u * 32 + ordinal(c.bloodGlass);
        return u;
    }

    private static int ordinal(GlassColour g) {
        return g == null ? GlassColour.DEFAULT.ordinal() : g.ordinal();
    }

    /** Which block is drawn as which glass, according to the settings (empty if no door type is chosen) */
    private static Map<Block, BlockState> bauen(IHateDoorsCategory c) {
        Map<Block, BlockState> karte = new HashMap<>();
        if (c.glassEntrance) karte.put(block("infested_chiseled_stone_bricks"), glas(c.entranceGlass));
        if (c.glassWither) karte.put(block("coal_block"), glas(c.witherGlass));
        if (c.glassBlood) karte.put(block("red_terracotta"), glas(c.bloodGlass));
        return karte.isEmpty() ? LEER : Map.copyOf(karte);
    }

    /** A block by its name: 26.1 has a field per color in {@code Blocks}, 26.2 a color collection - only the registry knows the same way in all versions */
    private static Block block(String name) {
        return BuiltInRegistries.BLOCK.getValue(Identifier.parse("minecraft:" + name));
    }

    private static BlockState glas(GlassColour farbe) {
        return block((farbe == null ? GlassColour.DEFAULT : farbe).blockId()).defaultBlockState();
    }

    /**
     * Have the sections of the doors redrawn whose blocks differ in rendering (before against after) - like
     * {@code invalidateDoors} in Noamm. A door is three by three blocks wide and four high (height 69 to 72).
     */
    private static void tuerenNeuZeichnen(ClientLevel welt, Map<Block, BlockState> vorher, Map<Block, BlockState> nachher) {
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int zeile = 0; zeile <= 10; zeile++) {
            for (int spalte = 0; spalte <= 10; spalte++) {
                if (((zeile + spalte) & 1) == 0) continue;
                int x = Raster.START + spalte * TUER_SCHRITT;
                int z = Raster.START + zeile * TUER_SCHRITT;
                if (welt.getChunkSource().getChunkNow(x >> 4, z >> 4) == null) continue;
                suchen:
                for (int px = x - 1; px <= x + 1; px++) {
                    for (int py = UNTEN; py <= OBEN; py++) {
                        for (int pz = z - 1; pz <= z + 1; pz++) {
                            Block b = welt.getBlockState(pos.set(px, py, pz)).getBlock();
                            if (Objects.equals(vorher.get(b), nachher.get(b))) continue;
                            welt.setSectionDirtyWithNeighbors(x >> 4, ABSCHNITT_Y, z >> 4);
                            DungeonLog.zaehlen(DungeonLog.Zaehler.TUEREN_NEU_GEZEICHNET);
                            break suchen;
                        }
                    }
                }
            }
        }
    }
}
