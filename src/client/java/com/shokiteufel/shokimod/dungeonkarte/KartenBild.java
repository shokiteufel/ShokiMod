package com.shokiteufel.shokimod.dungeonkarte;

import com.mojang.blaze3d.platform.NativeImage;
import com.shokiteufel.shokimod.ShokiMod;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;

/**
 * The image of the Funny Map (background, border, rooms, doors) as its own texture. It is only painted when something changes - the grid, the
 * settings, the height or the offset -, after that every frame only issues one draw call with the finished texture. The
 * checkmarks, texts and players still lie individually on top: they change with the player or are text.
 *
 * <p>If something goes wrong while creating or uploading (a different game version, no graphics memory), {@link #zeichnen} returns {@code false}, and the
 * display draws every area individually as before - the map stays visible.
 */
final class KartenBild {

    private static final Identifier ID = Identifier.fromNamespaceAndPath("shokimod", "dynamic/funny_map");

    private static final int[] PIXEL = new int[KartenMaler.BREITE * KartenMaler.HOEHE_MAX];
    private static DynamicTexture textur;
    private static boolean kaputt;

    // What the image was painted for
    private static Raster gemalFuer;
    private static int rasterStand = -1;
    private static KartenEinstellungen einstellungen;
    private static int hoehe = -1;
    private static int versch0;
    private static int versch1;
    /** How often it has been painted - for measuring how rarely that happens */
    private static int malungen;

    private KartenBild() {
    }

    /** Draws the image at position (0, 0) of the current coordinate system; {@code false} if it did not work (then please draw individually) */
    static boolean zeichnen(GuiGraphicsExtractor g, Raster raster, int[] versch, KartenEinstellungen e, int hoeheNeu) {
        if (kaputt) return false;
        try {
            if (textur == null) anlegen();
            if (raster != gemalFuer || raster.stand() != rasterStand || e != einstellungen || hoeheNeu != hoehe
                    || versch[0] != versch0 || versch[1] != versch1) {
                neuMalen(raster, versch, e, hoeheNeu);
            }
            g.blit(RenderPipelines.GUI_TEXTURED, ID, 0, 0, 0f, 0f, KartenMaler.BREITE, hoeheNeu,
                    KartenMaler.BREITE, KartenMaler.HOEHE_MAX, 0xFFFFFFFF);
            return true;
        } catch (Throwable t) {
            ausgefallen(t);
            return false;
        }
    }

    /** The path on a change: paint, upload, remember the keys - it is only taken when something has changed */
    private static void neuMalen(Raster raster, int[] versch, KartenEinstellungen e, int hoeheNeu) {
        KartenMaler.malen(PIXEL, hoeheNeu, raster, versch, e);
        hochladen();
        gemalFuer = raster;
        rasterStand = raster.stand();
        einstellungen = e;
        hoehe = hoeheNeu;
        versch0 = versch[0];
        versch1 = versch[1];
        malungen++;
        com.shokiteufel.shokimod.util.DungeonLog.zaehlen(com.shokiteufel.shokimod.util.DungeonLog.Zaehler.BILD_GEMALT);
    }

    private static void ausgefallen(Throwable t) {
        kaputt = true;
        ShokiMod.LOGGER.warn("[FunnyMap] the map image could not be used, drawing every tile on its own instead: {}", t.toString());
    }

    private static void anlegen() {
        NativeImage bild = new NativeImage(KartenMaler.BREITE, KartenMaler.HOEHE_MAX, true);
        textur = new DynamicTexture(() -> "ShokiMod Funny Map", bild);
        Minecraft.getInstance().getTextureManager().register(ID, textur);
    }

    private static void hochladen() {
        NativeImage bild = textur.getPixels();
        for (int y = 0; y < KartenMaler.HOEHE_MAX; y++) {
            int zeile = y * KartenMaler.BREITE;
            for (int x = 0; x < KartenMaler.BREITE; x++) bild.setPixel(x, y, PIXEL[zeile + x]);
        }
        textur.upload();
    }

    /** How often the image has been repainted so far (check and measurement) */
    static int malungen() {
        return malungen;
    }
}
