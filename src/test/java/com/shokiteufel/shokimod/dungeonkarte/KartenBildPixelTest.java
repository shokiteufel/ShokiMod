package com.shokiteufel.shokimod.dungeonkarte;

import com.mojang.blaze3d.platform.NativeImage;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * The map image goes into the texture point by point via {@code NativeImage.setPixel}. This checks that {@code setPixel} really takes and returns
 * ARGB (not ABGR): otherwise the map's red and blue would be swapped. Without graphics, memory only.
 */
class KartenBildPixelTest {

    @Test
    void setPixelTakesAndGivesBackArgb() {
        try (NativeImage bild = new NativeImage(KartenMaler.BREITE, KartenMaler.HOEHE_MAX, true)) {
            int farbe = 0xFFAA5511;   // opaque, red 0xAA, green 0x55, blue 0x11
            bild.setPixel(3, 4, farbe);
            assertEquals(farbe, bild.getPixel(3, 4));
            // The same color as it is stored in memory: ABGR = alpha, blue, green, red
            assertEquals(0xFF1155AA, bild.getPixelsABGR()[4 * KartenMaler.BREITE + 3]);
        }
    }

    @Test
    void aTransparentPointStaysTransparent() {
        try (NativeImage bild = new NativeImage(KartenMaler.BREITE, KartenMaler.HOEHE_MAX, true)) {
            assertEquals(0, bild.getPixel(10, 10), "a fresh image is transparent");
            bild.setPixel(10, 10, 0x80336699);
            assertEquals(0x80336699, bild.getPixel(10, 10));
        }
    }
}
