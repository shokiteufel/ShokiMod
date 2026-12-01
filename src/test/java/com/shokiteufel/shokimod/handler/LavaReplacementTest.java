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
 * Fishing > Lava to Water, die Fassung von SkyHanni (1.12.2026, Wunsch des Users: "in normalen Bereich das Lava to Water von SH kopieren"): wann sie gilt (SkyBlock, Schalter, ueberall oder
 * auf den gewaehlten Inseln), welches Modell sie liefert (das von Wasser in der undurchsichtigen Schicht) und wann der Tick neu bauen laesst (auch beim Wechsel der Welt und der Insel).
 */
class LavaReplacementTest {

    @BeforeAll
    static void minecraftStarten() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    private static final List<LavaIsland> NONE = List.of();

    // ------------------------------------------------------------------ wann sie gilt

    @Test
    void itNeverAppliesOutsideSkyBlockOrWithTheSwitchOff() {
        assertFalse(LavaFishing.opaqueFor(false, true, true, NONE, "Crimson Isle"), "nicht in SkyBlock");
        assertFalse(LavaFishing.opaqueFor(true, false, true, NONE, "Crimson Isle"), "Schalter aus");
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
        assertFalse(LavaFishing.opaqueFor(true, true, false, NONE, "Crimson Isle"), "keine Insel gewaehlt: nirgends");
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

    // ------------------------------------------------------------------ die Inseln beim Namen der Gebietszeile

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
        assertFalse(LavaFishing.inIsland(LavaIsland.DUNGEONS, "Dungeon Hub"), "die Lobby der Dungeons ist kein Dungeon");
        assertFalse(LavaFishing.inIsland(LavaIsland.CRIMSON_ISLE, "Dwarven Mines"));
        assertFalse(LavaFishing.inIsland(LavaIsland.KUUDRA, "Crimson Isle"));
        assertFalse(LavaFishing.inIsland(null, "Crimson Isle"));
        assertFalse(LavaFishing.inIsland(LavaIsland.KUUDRA, null));
    }

    // ------------------------------------------------------------------ das Modell

    private static FluidModel model() {
        // Die Teile sind fuer den Austausch der Schicht gleichgueltig, solange sie unveraendert uebernommen werden
        return new FluidModel(null, null, null, null, null);
    }

    @Test
    void theOpaqueModelKeepsAllPartsOfWaterButSitsInTheSolidLayer() {
        FluidModel water = model();
        FluidModel opaque = LavaFishing.opaque(water);
        assertNotSame(water, opaque);
        assertSame(ChunkSectionLayer.SOLID, opaque.layer(), "undurchsichtig: man sieht nicht hindurch");
        assertSame(water.stillMaterial(), opaque.stillMaterial());
        assertSame(water.flowingMaterial(), opaque.flowingMaterial());
        assertSame(water.overlayMaterial(), opaque.overlayMaterial());
        assertSame(water.tintSource(), opaque.tintSource(), "die Faerbung von Wasser bleibt (anders als beim Farbton von ikohS)");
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
        assertNotSame(resultA, resultB, "nach dem Neuladen der Modelle (Resourcepack) gibt es ein neues Modell von Wasser");
    }

    // ------------------------------------------------------------------ der Zahlenwert und der Neubau

    @Test
    void theKeyOfTheOpaqueVersionIsItsOwnStateAndZeroWhenOff() {
        assertEquals(0L, LavaFishing.key(false, -1, false));
        long opaque = LavaFishing.key(false, -1, true);
        assertNotEquals(0L, opaque);
        assertNotEquals(opaque, LavaFishing.key(true, -1, false), "die durchsichtige ist ein anderer Zustand");
    }

    @Test
    void theSeeThroughVersionWinsWhenBothAreOn() {
        assertEquals(LavaFishing.key(true, 0xFF0000), LavaFishing.key(true, 0xFF0000, true), "mit der durchsichtigen an zaehlt die undurchsichtige nicht");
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
        assertEquals(2, rebuilds, "einmal beim Betreten der Insel, einmal beim Verlassen");
    }

    @Test
    void aNewWorldStartsWithTheStateOfNowSoNothingIsRebuiltFirst() {
        LavaFishing.Watch w = new LavaFishing.Watch();
        long on = LavaFishing.key(false, -1, true);
        for (int i = 0; i < 30; i++) w.tick(on);
        // eine neue Welt, in der der Zustand von jetzt gilt
        w.reset(on);
        int rebuilds = 0;
        for (int i = 0; i < 100; i++) if (w.tick(on)) rebuilds++;
        assertEquals(0, rebuilds, "die ersten Abschnitte der neuen Welt entstehen schon mit dem Zustand");
    }

    @Test
    void theIslandThatTheTabListReportsLaterTriggersTheRebuildInTheNewWorld() {
        LavaFishing.Watch w = new LavaFishing.Watch();
        long on = LavaFishing.key(false, -1, true);
        for (int i = 0; i < 30; i++) w.tick(on);
        // Welt gewechselt, die Insel ist noch nicht gelesen: aus; dann meldet die Tab-Liste die Insel
        w.reset(0L);
        int rebuilds = 0;
        for (int i = 0; i < 5; i++) if (w.tick(0L)) rebuilds++;
        for (int i = 0; i < 30; i++) if (w.tick(on)) rebuilds++;
        assertEquals(1, rebuilds, "die Lava dieser Welt wurde ohne den Austausch gebaut: einmal neu");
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
