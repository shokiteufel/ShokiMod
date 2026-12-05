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
 * Ende - ueber allem, auch ueber Skysofts Ebene - zeichnet {@link NearbyOverlay#drawIfMissed} Chest value, falls der gewoehnliche Weg nichts gezeichnet hat (und merkt sich das
 * Fenster). Lief er, geschieht hier nichts.
 *
 * <p>Seit 2.11.12 liegen alle anderen Kaesten HINTER der Uebersicht (Wunsch des Users, 5.12.: "von dem ganzen HUD soll alles hinter dem Storage overlay sein, nur die Chest value davor"):
 * Vor dem Aufruf {@code Screen.extractRenderState} - nach dem Hintergrund, vor Skysofts Ebene, die erst vor {@code extractDeferredElements} folgt - zeichnet
 * {@link NearbyOverlay#drawBehindOverlay} sie bei einem Fenster, dessen gewoehnlicher Weg im Bild davor abgebrochen wurde. Die Reihenfolge ist ohne Rangfolge der Mods fest: Beide
 * Stellen liegen an verschiedenen Aufrufen derselben Methode.
 *
 * <p>Diese Datei steht in {@code shokimod-overlay.mixins.json}, einer Konfiguration, die nicht zwingend ist: Gibt es die Methode in einer Fassung nicht so, passiert nichts - die
 * Kaesten fehlen dann nur dort, wo ein Fenster den gewoehnlichen Weg abbricht -, und das Spiel startet.
 */
@Mixin(Screen.class)
public class ScreenFallbackMixin {

    private static final String TARGET = "extractRenderStateWithTooltipAndSubtitles(Lnet/minecraft/client/gui/GuiGraphicsExtractor;IIF)V";
    /** Der Aufruf des Fensters selbst in dieser Methode (per javap: invokevirtual Screen.extractRenderState nach dem zweiten nextStratum) */
    private static final String BEHIND_TARGET = "Lnet/minecraft/client/gui/screens/Screen;extractRenderState(Lnet/minecraft/client/gui/GuiGraphicsExtractor;IIF)V";

    @Inject(method = TARGET, at = @At("HEAD"), require = 0)
    private void shokimod$frameStart(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick, CallbackInfo ci) {
        NearbyOverlay.frameStart();
    }

    @Inject(method = TARGET, at = @At(value = "INVOKE", target = BEHIND_TARGET), require = 0)
    private void shokimod$drawBehindOverlay(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick, CallbackInfo ci) {
        NearbyOverlay.drawBehindOverlay(graphics, (Screen) (Object) this);
    }

    @Inject(method = TARGET, at = @At("RETURN"), require = 0)
    private void shokimod$drawIfMissed(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick, CallbackInfo ci) {
        NearbyOverlay.drawIfMissed(graphics, (Screen) (Object) this);
    }
}
