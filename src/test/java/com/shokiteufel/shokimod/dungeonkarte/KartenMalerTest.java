package com.shokiteufel.shokimod.dungeonkarte;

import org.junit.jupiter.api.Test;

import static com.shokiteufel.shokimod.dungeonkarte.KartenOption.BACKGROUND;
import static com.shokiteufel.shokimod.dungeonkarte.KartenOption.BORDER_COLOR;
import static com.shokiteufel.shokimod.dungeonkarte.KartenOption.BORDER_WIDTH;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The map image: background, border, rooms and doors are painted once into a pixel buffer (instead of being drawn area by area in every
 * frame). This checks that the result is the same as when drawing the areas.
 */
class KartenMalerTest {

    private static final int B = KartenMaler.BREITE;

    private static int[] puffer() {
        return new int[KartenMaler.BREITE * KartenMaler.HOEHE_MAX];
    }

    private static int punkt(int[] px, int x, int y) {
        return px[y * B + x];
    }

    private static Kachel raum(int spalte, int zeile) {
        return Kachel.raum(Raster.weltX(spalte), Raster.weltZ(zeile), RaumTabelle.standard().nachName("Default"));
    }

    private static KartenEinstellungen deckend() {
        // Background and border opaque, so that the colors in the points are easy to read off
        return KartenEinstellungen.standard().mit(BACKGROUND, 0xFF102030).mit(BORDER_COLOR, 0xFFAA0000).mit(BORDER_WIDTH, 2);
    }

    @Test
    void backgroundAndBorderAreInTheRightPlaces() {
        int[] px = puffer();
        KartenMaler.malen(px, 128, new Raster(), new int[] {0, 0}, deckend());

        assertEquals(0xFF102030, punkt(px, 60, 60), "the center is background");
        assertEquals(0xFFAA0000, punkt(px, 0, 0), "the corner is border");
        assertEquals(0xFFAA0000, punkt(px, 1, 60), "the border is two points thick");
        assertEquals(0xFF102030, punkt(px, 2, 60), "after that the background begins");
        assertEquals(0xFFAA0000, punkt(px, 127, 127), "bottom right is border");
        assertEquals(0xFFAA0000, punkt(px, 60, 126), "the bottom too");
    }

    @Test
    void theRowsBelowTheMapStayEmptyWithoutTheExtraLine() {
        int[] px = puffer();
        KartenMaler.malen(px, 128, new Raster(), new int[] {0, 0}, deckend());
        assertEquals(0, punkt(px, 60, 130), "below a map 128 high there is nothing");

        KartenMaler.malen(px, 140, new Raster(), new int[] {0, 0}, deckend());
        assertEquals(0xFF102030, punkt(px, 60, 130), "with the line the map is 140 high");
        assertEquals(0xFFAA0000, punkt(px, 60, 139), "and the border is at the very bottom");
    }

    @Test
    void aTileIsPaintedWhereItsRectangleIs() {
        Raster raster = new Raster();
        raster.set(0, raum(0, 0));
        KartenEinstellungen e = deckend();
        int[] r = KartenGeometrie.rechteck(0, 0, false, e.ganz(KartenOption.DOOR_WIDTH));
        int farbe = KartenFarben.kachel(raster.get(0), e);

        int[] px = puffer();
        KartenMaler.malen(px, 128, raster, new int[] {10, 10}, e);

        assertEquals(0xFF, farbe >>> 24, "the tile color is opaque (otherwise the comparison below would not be unambiguous)");
        assertEquals(farbe, punkt(px, 10 + r[0] + 1, 10 + r[1] + 1), "a point in the rectangle has the color of the tile");
        assertEquals(0xFF102030, punkt(px, 10 + r[0] + r[2] + 3, 10 + r[1] + 3), "to the right of it is background");
    }

    @Test
    void aTileOutsideTheCanvasIsCutOffAndDoesNotCrash() {
        Raster raster = new Raster();
        raster.set(0, raum(0, 0));
        int[] px = puffer();
        KartenMaler.malen(px, 128, raster, new int[] {-500, -500}, deckend());
        assertEquals(0xFF102030, punkt(px, 60, 60));
        KartenMaler.malen(px, 128, raster, new int[] {500, 500}, deckend());
        assertEquals(0xFF102030, punkt(px, 60, 60));
    }

    @Test
    void anOpaqueColourCoversWhatLiesBelow() {
        assertEquals(0xFF336699, KartenMaler.ueber(0xFF102030, 0xFF336699));
    }

    @Test
    void aFullyTransparentColourChangesNothing() {
        assertEquals(0xFF102030, KartenMaler.ueber(0xFF102030, 0x00336699));
    }

    @Test
    void aColourOverNothingStaysAsItIs() {
        assertEquals(0x80336699, KartenMaler.ueber(0, 0x80336699));
    }

    @Test
    void halfTransparentWhiteOverOpaqueBlackIsMidGrey() {
        int mix = KartenMaler.ueber(0xFF000000, 0x80FFFFFF);
        assertEquals(0xFF, mix >>> 24, "over something opaque it stays opaque");
        int grau = (mix >> 16) & 0xFF;
        assertTrue(grau >= 126 && grau <= 130, "half white over black is medium gray: " + grau);
        assertEquals(grau, (mix >> 8) & 0xFF);
        assertEquals(grau, mix & 0xFF);
    }

    @Test
    void twoHalfTransparentLayersGiveTheSameAsTheirSequentialMix() {
        // The map image layers the areas on top of each other and then goes over the world as a whole: that must be the same as laying each area
        // over the world individually. Checked against an opaque "world"
        int welt = 0xFF204060;
        int a = 0x80FF0000;
        int b = 0x4000FF00;
        int einzeln = KartenMaler.ueber(KartenMaler.ueber(welt, a), b);
        int gebuendelt = KartenMaler.ueber(welt, KartenMaler.ueber(a, b));
        for (int shift = 0; shift <= 16; shift += 8) {
            int x = (einzeln >> shift) & 0xFF;
            int y = (gebuendelt >> shift) & 0xFF;
            assertTrue(Math.abs(x - y) <= 2, "Channel " + shift + ": " + x + " vs " + y);
        }
    }

    @Test
    void theSamePictureComesOutWhenNothingChanged() {
        Raster raster = new Raster();
        raster.set(0, raum(0, 0));
        raster.set(4, raum(2, 0));
        int[] a = puffer();
        int[] b = puffer();
        KartenMaler.malen(a, 128, raster, new int[] {4, 4}, deckend());
        KartenMaler.malen(b, 128, raster, new int[] {4, 4}, deckend());
        assertTrue(java.util.Arrays.equals(a, b));
    }

    @Test
    void aChangeOfTheGridChangesThePicture() {
        Raster raster = new Raster();
        int[] vorher = puffer();
        KartenMaler.malen(vorher, 128, raster, new int[] {4, 4}, deckend());
        raster.set(0, raum(0, 0));
        int[] nachher = puffer();
        KartenMaler.malen(nachher, 128, raster, new int[] {4, 4}, deckend());
        assertTrue(!java.util.Arrays.equals(vorher, nachher));
    }

    @Test
    void theGridOnlyCountsWhenSomethingChanges() {
        Raster raster = new Raster();
        raster.set(0, raum(0, 0));
        int stand = raster.stand();

        KartenLeser.Zelle[] karte = new KartenLeser.Zelle[Raster.PLAETZE];
        for (int i = 0; i < karte.length; i++) karte[i] = new KartenLeser.Zelle(null, null, null, Zustand.UNENTDECKT);
        // The same map as it already stands in the grid: nothing changes, the revision stays
        karte[0] = new KartenLeser.Zelle(Kachel.Art.RAUM, RaumTyp.NORMAL, null, Zustand.UNENTDECKT);
        raster.vonKarte(karte);
        raster.vonKarte(karte);
        assertEquals(stand, raster.stand(), "a map with nothing new must not increase the revision");

        karte[0] = new KartenLeser.Zelle(Kachel.Art.RAUM, RaumTyp.NORMAL, null, Zustand.GRUEN);
        raster.vonKarte(karte);
        assertNotEquals(stand, raster.stand(), "a different state is a change");

        int nachGruen = raster.stand();
        raster.vonKarte(karte);
        assertEquals(nachGruen, raster.stand(), "and after that it is quiet again");

        raster.geaendert();
        assertEquals(nachGruen + 1, raster.stand(), "a change by hand (a door opens) counts");
    }

    @Test
    void aNewTileFromTheMapCountsAsAChange() {
        Raster raster = new Raster();
        int stand = raster.stand();
        KartenLeser.Zelle[] karte = new KartenLeser.Zelle[Raster.PLAETZE];
        for (int i = 0; i < karte.length; i++) karte[i] = new KartenLeser.Zelle(null, null, null, Zustand.UNENTDECKT);
        karte[0] = new KartenLeser.Zelle(Kachel.Art.RAUM, RaumTyp.NORMAL, null, Zustand.UNENTDECKT);
        raster.vonKarte(karte);
        assertNotEquals(stand, raster.stand());
        assertSame(raster.raeume(), raster.raeume());
    }
}
