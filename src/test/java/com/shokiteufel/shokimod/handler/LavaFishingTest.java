package com.shokiteufel.shokimod.handler;

import net.minecraft.SharedConstants;
import net.minecraft.client.renderer.block.FluidModel;
import net.minecraft.client.renderer.fog.FogData;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.material.Fluids;

import org.joml.Vector3fc;
import org.joml.Vector4f;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Fishing > Lava fishing > Lava to Water (29.11.2026): wann ein Modell getauscht wird, das Modell mit Farbton, der Nebel, der Farbton aus dem Text des Waehlers,
 * wann der Tick neu bauen laesst und welches Quadrat neu gebaut wird.
 */
class LavaFishingTest {

    /** Die Fluessigkeiten stehen in Minecrafts Register */
    @BeforeAll
    static void minecraftStarten() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    // ------------------------------------------------------------------ was getauscht wird

    @Test
    void lavaIsReplacedOnlyWithTheFunctionOn() {
        assertTrue(LavaFishing.shouldReplace(true, true));
        assertFalse(LavaFishing.shouldReplace(false, true), "ohne Funktion bleibt Lava Lava");
    }

    @Test
    void waterAndEverythingElseIsNeverReplaced() {
        assertFalse(LavaFishing.shouldReplace(true, false), "Wasser und leere Fluessigkeit bleiben, wie sie sind");
        assertFalse(LavaFishing.shouldReplace(false, false));
    }

    @Test
    void bothFormsOfLavaAreLavaAndNothingElseIs() {
        assertTrue(LavaFishing.isLava(Fluids.LAVA), "stehende Lava");
        assertTrue(LavaFishing.isLava(Fluids.FLOWING_LAVA), "fliessende Lava");
        assertFalse(LavaFishing.isLava(Fluids.WATER));
        assertFalse(LavaFishing.isLava(Fluids.FLOWING_WATER));
        assertFalse(LavaFishing.isLava(Fluids.EMPTY));
    }

    // ------------------------------------------------------------------ das Modell mit Farbton

    private static FluidModel model() {
        // Die Teile sind fuer den Farbton gleichgueltig, solange sie unveraendert uebernommen werden
        return new FluidModel(null, null, null, null, null);
    }

    @Test
    void withoutATintTheModelOfWaterComesBackUnchanged() {
        FluidModel water = model();
        assertSame(water, LavaFishing.tinted(water, -1));
    }

    @Test
    void withATintTheModelKeepsAllPartsAndGetsTheColourForBlocksAndParticles() {
        FluidModel water = model();
        FluidModel tinted = LavaFishing.tinted(water, 0x3F76E4);
        assertNotSame(water, tinted);
        assertSame(water.layer(), tinted.layer());
        assertSame(water.stillMaterial(), tinted.stillMaterial());
        assertSame(water.flowingMaterial(), tinted.flowingMaterial());
        assertSame(water.overlayMaterial(), tinted.overlayMaterial());
        assertEquals(0x3F76E4, tinted.tintSource().color(null), "die Farbe, die der Block bekommt");
    }

    @Test
    void theSameModelAndColourGiveTheSameResultSoNothingIsBuiltPerBlock() {
        FluidModel water = model();
        FluidModel first = LavaFishing.tinted(water, 0x112233);
        assertSame(first, LavaFishing.tinted(water, 0x112233));
        assertSame(first, LavaFishing.tinted(water, 0x112233));
    }

    @Test
    void aNewColourOrANewModelGivesANewResult() {
        FluidModel water = model();
        FluidModel a = LavaFishing.tinted(water, 0x112233);
        FluidModel b = LavaFishing.tinted(water, 0x445566);
        assertNotSame(a, b);
        assertEquals(0x445566, b.tintSource().color(null));
        FluidModel other = model();
        FluidModel c = LavaFishing.tinted(other, 0x445566);
        assertNotSame(b, c, "ein anderes Modell darf nicht das alte Ergebnis bekommen");
    }

    // ------------------------------------------------------------------ der Nebel

    @Test
    void hideFogMakesTheColourTransparentAndMovesTheFogToTheEndOfTheView() {
        FogData fog = new FogData();
        fog.color = new Vector4f(0.6f, 0.1f, 0.0f, 1.0f);
        fog.environmentalStart = 0.25f;
        fog.environmentalEnd = 1.0f;
        fog.skyEnd = 1.0f;
        fog.cloudEnd = 1.0f;

        LavaFishing.hideFog(fog, 192f);

        assertEquals(0f, fog.color.w, 0f, "durchsichtig: kein Nebelton ueber dem Bild");
        assertEquals(0.6f, fog.color.x, 0f, "Rot, Gruen und Blau bleiben, wie sie sind");
        assertEquals(0.1f, fog.color.y, 0f);
        assertEquals(0.0f, fog.color.z, 0f);
        assertEquals(192f, fog.environmentalStart, 0f);
        assertEquals(192f, fog.environmentalEnd, 0f);
        assertEquals(192f, fog.skyEnd, 0f, "wie im Original: auch Himmel und Wolken");
        assertEquals(192f, fog.cloudEnd, 0f);
    }

    @Test
    void theViewColourWithATintIsTheTintAsFloats() {
        Vector3fc c = LavaFishing.baseColor(0x3F76E4, null, null, 12, 0f);
        assertEquals(0x3F / 255f, c.x(), 1e-6f);
        assertEquals(0x76 / 255f, c.y(), 1e-6f);
        assertEquals(0xE4 / 255f, c.z(), 1e-6f);
    }

    // ------------------------------------------------------------------ der Farbton aus den Einstellungen

    @Test
    void noTintWhenTheFunctionOrTheTintIsOff() {
        assertEquals(-1, LavaFishing.tintFor(false, true, "0:255:1:2:3"), "Funktion aus");
        assertEquals(-1, LavaFishing.tintFor(true, false, "0:255:1:2:3"), "Farbton aus");
        assertEquals(-1, LavaFishing.tintFor(false, false, "0:255:1:2:3"));
    }

    @Test
    void theTintIsTheColourOfThePickerWithoutOpacityAndSpeed() {
        assertEquals(0x010203, LavaFishing.tintFor(true, true, "0:255:1:2:3"));
        assertEquals(0x010203, LavaFishing.tintFor(true, true, "0:17:1:2:3"), "die Deckkraft zaehlt nicht");
        assertEquals(0x010203, LavaFishing.tintFor(true, true, "5:255:1:2:3"), "das Tempo zaehlt nicht: die Farbe laeuft nicht durch den Regenbogen");
    }

    @Test
    void anOldHexValueIsReadToo() {
        assertEquals(0xABCDEF, LavaFishing.staticRgb("#ABCDEF", 0));
        assertEquals(0xABCDEF, LavaFishing.staticRgb("abcdef", 0));
    }

    @Test
    void unreadableTextGivesTheFallback() {
        assertEquals(0x3F76E4, LavaFishing.staticRgb(null, 0x3F76E4));
        assertEquals(0x3F76E4, LavaFishing.staticRgb("", 0x3F76E4));
        assertEquals(0x3F76E4, LavaFishing.staticRgb("blau", 0x3F76E4));
        assertEquals(0x3F76E4, LavaFishing.staticRgb("0:255:1:2", 0x3F76E4), "vier statt fuenf Zahlen");
        assertEquals(0x3F76E4, LavaFishing.staticRgb("0:255:1:2:x", 0x3F76E4));
        assertEquals(0x3F76E4, LavaFishing.staticRgb("0:255:1:2:256", 0x3F76E4), "ueber 255");
        assertEquals(0x3F76E4, LavaFishing.staticRgb("0:255:-1:2:3", 0x3F76E4), "unter 0");
    }

    // ------------------------------------------------------------------ der Tick

    @Test
    void theKeyIsZeroWhenOffAndDiffersPerStateWhenOn() {
        assertEquals(0L, LavaFishing.key(false, -1));
        assertEquals(0L, LavaFishing.key(false, 0x123456), "aus ist aus, gleich welche Farbe");
        long noTint = LavaFishing.key(true, -1);
        long red = LavaFishing.key(true, 0xFF0000);
        long black = LavaFishing.key(true, 0x000000);
        assertNotEquals(0L, noTint);
        assertNotEquals(noTint, red);
        assertNotEquals(noTint, black, "Schwarz ist ein Farbton, nicht kein Farbton");
        assertNotEquals(red, black);
    }

    @Test
    void theRebuildComesOnlyAfterTheStateHasStayedTheSameForAWhile() {
        LavaFishing.Watch w = new LavaFishing.Watch();
        long on = LavaFishing.key(true, -1);
        for (int i = 1; i < LavaFishing.SETTLE_TICKS; i++) assertFalse(w.tick(on), "Tick " + i + ": noch nicht lange genug gleich");
        assertTrue(w.tick(on), "nach SETTLE_TICKS gleichen Ticks wird neu gebaut");
    }

    @Test
    void theRebuildComesOncePerChangeNotEveryTick() {
        LavaFishing.Watch w = new LavaFishing.Watch();
        long on = LavaFishing.key(true, -1);
        int rebuilds = 0;
        for (int i = 0; i < 100; i++) if (w.tick(on)) rebuilds++;
        assertEquals(1, rebuilds);
    }

    @Test
    void nothingIsRebuiltWhileItStaysOff() {
        LavaFishing.Watch w = new LavaFishing.Watch();
        for (int i = 0; i < 100; i++) assertFalse(w.tick(0L));
    }

    @Test
    void switchingOffAgainRebuildsOnceMore() {
        LavaFishing.Watch w = new LavaFishing.Watch();
        long on = LavaFishing.key(true, -1);
        int rebuilds = 0;
        for (int i = 0; i < 30; i++) if (w.tick(on)) rebuilds++;
        for (int i = 0; i < 30; i++) if (w.tick(0L)) rebuilds++;
        assertEquals(2, rebuilds, "einmal beim Einschalten, einmal beim Ausschalten");
    }

    @Test
    void draggingTheColourRebuildsNothingUntilItIsLetGo() {
        LavaFishing.Watch w = new LavaFishing.Watch();
        // eingeschaltet und umgesetzt
        for (int i = 0; i < 30; i++) w.tick(LavaFishing.key(true, 0x000000));
        // ziehen: in jedem Tick eine andere Farbe
        int rebuilds = 0;
        for (int i = 1; i <= 200; i++) if (w.tick(LavaFishing.key(true, i * 1000))) rebuilds++;
        assertEquals(0, rebuilds, "solange sich die Farbe in jedem Tick aendert, wird nicht gebaut");
        // losgelassen
        for (int i = 0; i < 30; i++) if (w.tick(LavaFishing.key(true, 200 * 1000))) rebuilds++;
        assertEquals(1, rebuilds, "danach einmal");
    }

    @Test
    void aShortFlickerBackToTheAppliedStateRebuildsNothing() {
        LavaFishing.Watch w = new LavaFishing.Watch();
        long on = LavaFishing.key(true, -1);
        for (int i = 0; i < 30; i++) w.tick(on);
        int rebuilds = 0;
        for (int i = 0; i < 3; i++) if (w.tick(0L)) rebuilds++;
        for (int i = 0; i < 30; i++) if (w.tick(on)) rebuilds++;
        assertEquals(0, rebuilds, "wieder beim umgesetzten Zustand: nichts neu zu bauen");
    }

    // ------------------------------------------------------------------ das Quadrat

    @Test
    void theAreaIsASquareAroundThePlayerAsWideAsTheRenderDistancePlusOne() {
        // Spieler bei Block (0, 0): Abschnitt (0, 0); Sichtweite 12 -> Radius 13
        assertArrayEquals(new int[] {-13, -13, 13, 13}, LavaFishing.area(0, 0, 12));
    }

    @Test
    void theAreaUsesSectionCoordinatesOfTheBlockPosition() {
        // Block 40 liegt im Abschnitt 2 (40 >> 4), Block -1 im Abschnitt -1
        assertArrayEquals(new int[] {2 - 3, -1 - 3, 2 + 3, -1 + 3}, LavaFishing.area(40, -1, 2));
    }

    @Test
    void theAreaForANegativeBlockRoundsDownLikeMinecraft() {
        // -17 >> 4 = -2 (nicht -1): Der Abschnitt liegt links von 0, wie in der Welt
        assertEquals(-2 - 2, LavaFishing.area(-17, 0, 1)[0]);
        assertEquals(-2 + 2, LavaFishing.area(-17, 0, 1)[2]);
    }

    @Test
    void aNegativeRenderDistanceStillGivesTheSectionOfThePlayerWithItsBorder() {
        assertArrayEquals(new int[] {-1, -1, 1, 1}, LavaFishing.area(0, 0, -5));
    }

    @Test
    void theAreaIsSymmetricAroundThePlayer() {
        int[] a = LavaFishing.area(100, 200, 8);
        assertEquals(a[2] - (100 >> 4), (100 >> 4) - a[0]);
        assertEquals(a[3] - (200 >> 4), (200 >> 4) - a[1]);
    }
}
