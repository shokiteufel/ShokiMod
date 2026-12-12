package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.data.ModConfig.LavaIsland;

import net.minecraft.SharedConstants;
import net.minecraft.client.renderer.block.FluidModel;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import net.minecraft.server.Bootstrap;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Fishing > Lava to Water, SkyHanni's version (1.12.2026, request of the user: "copy SH's Lava to Water into the normal section"): when it applies (SkyBlock, switch, everywhere or
 * on the selected islands), which model it delivers (that of water in the opaque layer) and when the tick has a rebuild done (also on a change of world and island).
 */
class LavaReplacementTest {

    @BeforeAll
    static void minecraftStarten() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    private static final List<LavaIsland> NONE = List.of();

    // ------------------------------------------------------------------ when it applies

    @Test
    void itNeverAppliesOutsideSkyBlockOrWithTheSwitchOff() {
        assertFalse(LavaFishing.opaqueFor(false, true, true, NONE, "Crimson Isle"), "not in SkyBlock");
        assertFalse(LavaFishing.opaqueFor(true, false, true, NONE, "Crimson Isle"), "switch off");
        assertFalse(LavaFishing.opaqueFor(false, false, true, NONE, "Crimson Isle"));
    }

    @Test
    void withReplaceEverywhereItAppliesOnEveryIslandEvenBeforeTheAreaIsRead() {
        assertTrue(LavaFishing.opaqueFor(true, true, true, NONE, "Hub"));
        assertTrue(LavaFishing.opaqueFor(true, true, true, NONE, "Unknown"));
        assertTrue(LavaFishing.opaqueFor(true, true, true, null, null));
    }

    @Test
    void withoutReplaceEverywhereOnlyTheChosenIslandsCount() {
        List<LavaIsland> crimson = List.of(LavaIsland.CRIMSON_ISLE);
        assertTrue(LavaFishing.opaqueFor(true, true, false, crimson, "Crimson Isle"));
        assertFalse(LavaFishing.opaqueFor(true, true, false, crimson, "Hub"));
        assertFalse(LavaFishing.opaqueFor(true, true, false, crimson, "Dungeons"));
        assertFalse(LavaFishing.opaqueFor(true, true, false, NONE, "Crimson Isle"), "no island selected: nowhere");
        assertFalse(LavaFishing.opaqueFor(true, true, false, null, "Crimson Isle"));
    }

    @Test
    void anAreaNotReadYetBelongsToNoIsland() {
        List<LavaIsland> all = List.of(LavaIsland.KUUDRA, LavaIsland.DUNGEONS, LavaIsland.CRIMSON_ISLE);
        assertFalse(LavaFishing.opaqueFor(true, true, false, all, "Unknown"));
        assertFalse(LavaFishing.opaqueFor(true, true, false, all, ""));
        assertFalse(LavaFishing.opaqueFor(true, true, false, all, null));
    }

    @Test
    void severalChosenIslandsAreAnyOf() {
        List<LavaIsland> two = List.of(LavaIsland.KUUDRA, LavaIsland.DUNGEONS);
        assertTrue(LavaFishing.opaqueFor(true, true, false, two, "Kuudra's Hollow"));
        assertTrue(LavaFishing.opaqueFor(true, true, false, two, "Dungeons"));
        assertFalse(LavaFishing.opaqueFor(true, true, false, two, "Crimson Isle"));
    }

    // ------------------------------------------------------------------ the islands by the name of the area line

    @Test
    void theIslandsAreReadFromBothSpellingsOfTheAreaLine() {
        assertTrue(LavaFishing.inIsland(LavaIsland.CRIMSON_ISLE, "Crimson Isle"));
        assertTrue(LavaFishing.inIsland(LavaIsland.KUUDRA, "Kuudra's Hollow"));
        assertTrue(LavaFishing.inIsland(LavaIsland.KUUDRA, "Kuudra"));
        assertTrue(LavaFishing.inIsland(LavaIsland.DUNGEONS, "Dungeons"));
        assertTrue(LavaFishing.inIsland(LavaIsland.DUNGEONS, "Dungeon"));
        assertTrue(LavaFishing.inIsland(LavaIsland.DUNGEONS, "Catacombs"));
    }

    @Test
    void capitalsAndSpacesDoNotMatter() {
        assertTrue(LavaFishing.inIsland(LavaIsland.CRIMSON_ISLE, "  crimson isle "));
        assertTrue(LavaFishing.inIsland(LavaIsland.DUNGEONS, "DUNGEONS"));
    }

    @Test
    void anotherIslandOrAHubOfTheSameNameIsNoMatch() {
        assertFalse(LavaFishing.inIsland(LavaIsland.DUNGEONS, "Dungeon Hub"), "the Dungeons lobby is not a dungeon");
        assertFalse(LavaFishing.inIsland(LavaIsland.CRIMSON_ISLE, "Dwarven Mines"));
        assertFalse(LavaFishing.inIsland(LavaIsland.KUUDRA, "Crimson Isle"));
        assertFalse(LavaFishing.inIsland(null, "Crimson Isle"));
        assertFalse(LavaFishing.inIsland(LavaIsland.KUUDRA, null));
    }

    // ------------------------------------------------------------------ the model

    private static FluidModel model() {
        // The parts do not matter for swapping the layer, as long as they are taken over unchanged
        return new FluidModel(null, null, null, null, null);
    }

    @Test
    void theOpaqueModelKeepsAllPartsOfWaterButSitsInTheSolidLayer() {
        FluidModel water = model();
        FluidModel opaque = LavaFishing.opaque(water);
        assertNotSame(water, opaque);
        assertSame(ChunkSectionLayer.SOLID, opaque.layer(), "opaque: you cannot see through it");
        assertSame(water.stillMaterial(), opaque.stillMaterial());
        assertSame(water.flowingMaterial(), opaque.flowingMaterial());
        assertSame(water.overlayMaterial(), opaque.overlayMaterial());
        assertSame(water.tintSource(), opaque.tintSource(), "the tinting of water stays (unlike with the tint by ikohS)");
    }

    @Test
    void theSameModelGivesTheSameResultSoNothingIsBuiltPerBlock() {
        FluidModel water = model();
        FluidModel first = LavaFishing.opaque(water);
        assertSame(first, LavaFishing.opaque(water));
        assertSame(first, LavaFishing.opaque(water));
    }

    @Test
    void aNewModelOfWaterGivesANewResult() {
        FluidModel a = model();
        FluidModel resultA = LavaFishing.opaque(a);
        FluidModel b = model();
        FluidModel resultB = LavaFishing.opaque(b);
        assertNotSame(resultA, resultB, "after reloading the models (resource pack) there is a new water model");
    }

    // ------------------------------------------------------------------ the numeric value and the rebuild

    @Test
    void theKeyOfTheOpaqueVersionIsItsOwnStateAndZeroWhenOff() {
        assertEquals(0L, LavaFishing.key(false, -1, false));
        long opaque = LavaFishing.key(false, -1, true);
        assertNotEquals(0L, opaque);
        assertNotEquals(opaque, LavaFishing.key(true, -1, false), "the transparent one is a different state");
    }

    @Test
    void theSeeThroughVersionWinsWhenBothAreOn() {
        assertEquals(LavaFishing.key(true, 0xFF0000), LavaFishing.key(true, 0xFF0000, true), "with the transparent one on, the opaque one does not count");
        assertEquals(LavaFishing.key(true, -1), LavaFishing.key(true, -1, false));
    }

    @Test
    void switchingTheOpaqueVersionOnRebuildsOnceAfterAWhile() {
        LavaFishing.Watch w = new LavaFishing.Watch();
        long on = LavaFishing.key(false, -1, true);
        int rebuilds = 0;
        for (int i = 0; i < 100; i++) if (w.tick(on)) rebuilds++;
        assertEquals(1, rebuilds);
    }

    @Test
    void leavingTheChosenIslandRebuildsOnceMore() {
        LavaFishing.Watch w = new LavaFishing.Watch();
        long on = LavaFishing.key(false, -1, true);
        int rebuilds = 0;
        for (int i = 0; i < 30; i++) if (w.tick(on)) rebuilds++;
        for (int i = 0; i < 30; i++) if (w.tick(0L)) rebuilds++;
        assertEquals(2, rebuilds, "once when entering the island, once when leaving");
    }

    @Test
    void aNewWorldStartsWithTheStateOfNowSoNothingIsRebuiltFirst() {
        LavaFishing.Watch w = new LavaFishing.Watch();
        long on = LavaFishing.key(false, -1, true);
        for (int i = 0; i < 30; i++) w.tick(on);
        // a new world in which the current state applies
        w.reset(on);
        int rebuilds = 0;
        for (int i = 0; i < 100; i++) if (w.tick(on)) rebuilds++;
        assertEquals(0, rebuilds, "the first sections of the new world are already built with the state");
    }

    @Test
    void theIslandThatTheTabListReportsLaterTriggersTheRebuildInTheNewWorld() {
        LavaFishing.Watch w = new LavaFishing.Watch();
        long on = LavaFishing.key(false, -1, true);
        for (int i = 0; i < 30; i++) w.tick(on);
        // changed world, the island has not been read yet: off; then the tab list reports the island
        w.reset(0L);
        int rebuilds = 0;
        for (int i = 0; i < 5; i++) if (w.tick(0L)) rebuilds++;
        for (int i = 0; i < 30; i++) if (w.tick(on)) rebuilds++;
        assertEquals(1, rebuilds, "the lava of this world was built without the swap: rebuild once");
    }

    @Test
    void aShortFlickerAfterTheResetBackToTheStartStateRebuildsNothing() {
        LavaFishing.Watch w = new LavaFishing.Watch();
        w.reset(0L);
        long on = LavaFishing.key(false, -1, true);
        int rebuilds = 0;
        for (int i = 0; i < 3; i++) if (w.tick(on)) rebuilds++;
        for (int i = 0; i < 30; i++) if (w.tick(0L)) rebuilds++;
        assertEquals(0, rebuilds);
    }
}
