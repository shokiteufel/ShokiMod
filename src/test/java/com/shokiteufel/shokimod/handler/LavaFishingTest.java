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
 * Fishing > Lava fishing > Lava to Water (29.11.2026): when a model is swapped, the model with a tint, the fog, the tint from the picker's text,
 * when the tick has a rebuild done and which square is rebuilt.
 */
class LavaFishingTest {

    /** The fluids are in Minecraft's registry */
    @BeforeAll
    static void minecraftStarten() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    // ------------------------------------------------------------------ what gets swapped

    @Test
    void lavaIsReplacedOnlyWithTheFunctionOn() {
        assertTrue(LavaFishing.shouldReplace(true, true));
        assertFalse(LavaFishing.shouldReplace(false, true), "without the feature lava stays lava");
    }

    @Test
    void waterAndEverythingElseIsNeverReplaced() {
        assertFalse(LavaFishing.shouldReplace(true, false), "water and empty fluid stay as they are");
        assertFalse(LavaFishing.shouldReplace(false, false));
    }

    @Test
    void bothFormsOfLavaAreLavaAndNothingElseIs() {
        assertTrue(LavaFishing.isLava(Fluids.LAVA), "still lava");
        assertTrue(LavaFishing.isLava(Fluids.FLOWING_LAVA), "fliessende Lava");
        assertFalse(LavaFishing.isLava(Fluids.WATER));
        assertFalse(LavaFishing.isLava(Fluids.FLOWING_WATER));
        assertFalse(LavaFishing.isLava(Fluids.EMPTY));
    }

    // ------------------------------------------------------------------ the model with a tint

    private static FluidModel model() {
        // The parts do not matter for the tint, as long as they are taken over unchanged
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
        assertEquals(0x3F76E4, tinted.tintSource().color(null), "the colour the block gets");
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
        assertNotSame(b, c, "a different model must not get the old result");
    }

    // ------------------------------------------------------------------ the fog

    @Test
    void hideFogMakesTheColourTransparentAndMovesTheFogToTheEndOfTheView() {
        FogData fog = new FogData();
        fog.color = new Vector4f(0.6f, 0.1f, 0.0f, 1.0f);
        fog.environmentalStart = 0.25f;
        fog.environmentalEnd = 1.0f;
        fog.skyEnd = 1.0f;
        fog.cloudEnd = 1.0f;

        LavaFishing.hideFog(fog, 192f);

        assertEquals(0f, fog.color.w, 0f, "transparent: no fog shade over the picture");
        assertEquals(0.6f, fog.color.x, 0f, "red, green and blue stay as they are");
        assertEquals(0.1f, fog.color.y, 0f);
        assertEquals(0.0f, fog.color.z, 0f);
        assertEquals(192f, fog.environmentalStart, 0f);
        assertEquals(192f, fog.environmentalEnd, 0f);
        assertEquals(192f, fog.skyEnd, 0f, "as in the original: sky and clouds too");
        assertEquals(192f, fog.cloudEnd, 0f);
    }

    @Test
    void theViewColourWithATintIsTheTintAsFloats() {
        Vector3fc c = LavaFishing.baseColor(0x3F76E4, null, null, 12, 0f);
        assertEquals(0x3F / 255f, c.x(), 1e-6f);
        assertEquals(0x76 / 255f, c.y(), 1e-6f);
        assertEquals(0xE4 / 255f, c.z(), 1e-6f);
    }

    // ------------------------------------------------------------------ the tint from the settings

    @Test
    void noTintWhenTheFunctionOrTheTintIsOff() {
        assertEquals(-1, LavaFishing.tintFor(false, true, "0:255:1:2:3"), "feature off");
        assertEquals(-1, LavaFishing.tintFor(true, false, "0:255:1:2:3"), "tint off");
        assertEquals(-1, LavaFishing.tintFor(false, false, "0:255:1:2:3"));
    }

    @Test
    void theTintIsTheColourOfThePickerWithoutOpacityAndSpeed() {
        assertEquals(0x010203, LavaFishing.tintFor(true, true, "0:255:1:2:3"));
        assertEquals(0x010203, LavaFishing.tintFor(true, true, "0:17:1:2:3"), "the opacity does not count");
        assertEquals(0x010203, LavaFishing.tintFor(true, true, "5:255:1:2:3"), "the speed does not count: the colour does not cycle through the rainbow");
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
        assertEquals(0x3F76E4, LavaFishing.staticRgb("0:255:1:2", 0x3F76E4), "four numbers instead of five");
        assertEquals(0x3F76E4, LavaFishing.staticRgb("0:255:1:2:x", 0x3F76E4));
        assertEquals(0x3F76E4, LavaFishing.staticRgb("0:255:1:2:256", 0x3F76E4), "above 255");
        assertEquals(0x3F76E4, LavaFishing.staticRgb("0:255:-1:2:3", 0x3F76E4), "below 0");
    }

    // ------------------------------------------------------------------ the tick

    @Test
    void theKeyIsZeroWhenOffAndDiffersPerStateWhenOn() {
        assertEquals(0L, LavaFishing.key(false, -1));
        assertEquals(0L, LavaFishing.key(false, 0x123456), "off is off, whatever the colour");
        long noTint = LavaFishing.key(true, -1);
        long red = LavaFishing.key(true, 0xFF0000);
        long black = LavaFishing.key(true, 0x000000);
        assertNotEquals(0L, noTint);
        assertNotEquals(noTint, red);
        assertNotEquals(noTint, black, "black is a tint, not no tint");
        assertNotEquals(red, black);
    }

    @Test
    void theRebuildComesOnlyAfterTheStateHasStayedTheSameForAWhile() {
        LavaFishing.Watch w = new LavaFishing.Watch();
        long on = LavaFishing.key(true, -1);
        for (int i = 1; i < LavaFishing.SETTLE_TICKS; i++) assertFalse(w.tick(on), "Tick " + i + ": not the same for long enough yet");
        assertTrue(w.tick(on), "after SETTLE_TICKS identical ticks the rebuild happens");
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
        assertEquals(2, rebuilds, "once when switching on, once when switching off");
    }

    @Test
    void draggingTheColourRebuildsNothingUntilItIsLetGo() {
        LavaFishing.Watch w = new LavaFishing.Watch();
        // switched on and applied
        for (int i = 0; i < 30; i++) w.tick(LavaFishing.key(true, 0x000000));
        // dragging: a different colour in every tick
        int rebuilds = 0;
        for (int i = 1; i <= 200; i++) if (w.tick(LavaFishing.key(true, i * 1000))) rebuilds++;
        assertEquals(0, rebuilds, "as long as the colour changes in every tick, nothing is rebuilt");
        // released
        for (int i = 0; i < 30; i++) if (w.tick(LavaFishing.key(true, 200 * 1000))) rebuilds++;
        assertEquals(1, rebuilds, "once after that");
    }

    @Test
    void aShortFlickerBackToTheAppliedStateRebuildsNothing() {
        LavaFishing.Watch w = new LavaFishing.Watch();
        long on = LavaFishing.key(true, -1);
        for (int i = 0; i < 30; i++) w.tick(on);
        int rebuilds = 0;
        for (int i = 0; i < 3; i++) if (w.tick(0L)) rebuilds++;
        for (int i = 0; i < 30; i++) if (w.tick(on)) rebuilds++;
        assertEquals(0, rebuilds, "back at the applied state: nothing to rebuild");
    }

    // ------------------------------------------------------------------ the square

    @Test
    void theAreaIsASquareAroundThePlayerAsWideAsTheRenderDistancePlusOne() {
        // Player at block (0, 0): section (0, 0); view distance 12 -> radius 13
        assertArrayEquals(new int[] {-13, -13, 13, 13}, LavaFishing.area(0, 0, 12));
    }

    @Test
    void theAreaUsesSectionCoordinatesOfTheBlockPosition() {
        // Block 40 is in section 2 (40 >> 4), block -1 in section -1
        assertArrayEquals(new int[] {2 - 3, -1 - 3, 2 + 3, -1 + 3}, LavaFishing.area(40, -1, 2));
    }

    @Test
    void theAreaForANegativeBlockRoundsDownLikeMinecraft() {
        // -17 >> 4 = -2 (not -1): the section is left of 0, as in the world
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
