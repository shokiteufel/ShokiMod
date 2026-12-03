package com.shokiteufel.shokimod.mixin;

import com.shokiteufel.shokimod.render.hud.NearbyOverlay;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Der Rueckfall fuer die Kaesten (seit 2.9.13): Zeichnet sie, wenn ein Fenster den gewoehnlichen Weg abbricht.
 *
 * <p>Die Kaesten werden am Ende von {@code Screen.extractRenderState} gezeichnet ({@link NearbyOverlayMixin}). Skysofts Lager-Uebersicht (Storage Overlay) bricht diese Methode
 * am Anfang ab ({@code ScreenMixin.skysoftSuppressStorageOverlayWidgets}, {@code ci.cancel()}) und zeichnet ihr Bild erst spaeter, in einer eigenen Ebene, kurz vor den
 * verzoegerten Elementen. Der Einsprung am Ende von {@code extractRenderState} lief dort nie: Kein Kasten der Mod stand ueber der Uebersicht - auch Chest value nicht (Meldung des
 * Users mit {@code latest.log}: "[ChestValue] Ender Chest (9/9): 16 slots with an item, 7 of them with an item id" - gelesen, aber nirgends gezeichnet).
 *
 * <p>{@code Screen.extractRenderStateWithTooltipAndSubtitles} (im 26.3-Jar per javap: nextStratum, extractBackground, nextStratum, extractRenderState, extractDeferredElements)
 * ruft {@code extractRenderState} in jedem Bild genau einmal. Am Anfang wird gemerkt, dass in diesem Bild noch nichts gezeichnet ist ({@link NearbyOverlay#frameStart()}), am
 * Ende - hinter allem, auch hinter Skysofts Ebene - zeichnet {@link NearbyOverlay#drawIfMissed} die Kaesten, falls der gewoehnliche Weg sie nicht gezeichnet hat. Lief er, geschieht
 * hier nichts.
 *
 * <p>Diese Datei steht in {@code shokimod-overlay.mixins.json}, einer Konfiguration, die nicht zwingend ist: Gibt es die Methode in einer Fassung nicht so, passiert nichts - die
 * Kaesten fehlen dann nur dort, wo ein Fenster den gewoehnlichen Weg abbricht -, und das Spiel startet.
 */
@Mixin(Screen.class)
public class ScreenFallbackMixin {

    private static final String TARGET = "extractRenderStateWithTooltipAndSubtitles(Lnet/minecraft/client/gui/GuiGraphicsExtractor;IIF)V";

    @Inject(method = TARGET, at = @At("HEAD"), require = 0)
    private void shokimod$frameStart(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick, CallbackInfo ci) {
        NearbyOverlay.frameStart();
    }

    @Inject(method = TARGET, at = @At("RETURN"), require = 0)
    private void shokimod$drawIfMissed(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick, CallbackInfo ci) {
        NearbyOverlay.drawIfMissed(graphics, (Screen) (Object) this);
    }
}
