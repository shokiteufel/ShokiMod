package com.shokiteufel.shokimod.mixin;

import com.shokiteufel.shokimod.render.HudRenderer;
import net.minecraft.client.DeltaTracker;
// 26.2: extractRenderState(GuiGraphicsExtractor, DeltaTracker) ist von Gui nach Hud gewandert
import net.minecraft.client.gui.Hud;
import net.minecraft.client.gui.GuiGraphicsExtractor; // Replaced GuiGraphics
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Hud.class)
public class HudRenderMixin {

    /**
     * Einstieg ins Zeichnen ab 26.2 (vorher: Gui#extractRenderState):
     * public void extractRenderState(GuiGraphicsExtractor graphics, DeltaTracker deltaTracker)
     *
     * Am Ende, nicht am Anfang. Vorn gezeichnet liegen die Kästen unter allem, was das
     * Spiel danach noch über den Bildschirm legt - und dazu gehört die Vignette, der
     * dunkle Saum zu den Rändern hin. Genau dort sitzen die Kästen. Sie hat die Schrift
     * matt gefärbt, und zwar unterschiedlich stark, weil ihre Stärke am Lichtwert
     * hängt: in der Höhle dunkler als drüber.
     *
     * Bei offenem Fenster fiel das nie auf - dort zeichnet der NearbyOverlay die Kästen
     * über das Fenster, also nach allem. Genau so sahen sie aus, wie sie aussehen
     * sollen, und genau das ist jetzt auch ohne offenes Fenster der Fall.
     *
     * Seit 2.3.15 zeichnet das Ende des Bildes nur noch Banner und Namensschilder; die Kästen stehen davor, vor dem Chat und der Spielerliste
     * (siehe {@link #beforeChat}) - auch das liegt hinter der Vignette, die ganz vorn kommt.
     */
    @Inject(method = "extractRenderState", at = @At("TAIL"))
    private void onExtractRenderState(GuiGraphicsExtractor graphics, DeltaTracker deltaTracker, CallbackInfo ci) {
        // HudRenderer.render has also been updated to accept GuiGraphicsExtractor
        HudRenderer.render(graphics, deltaTracker);
    }

    /**
     * Die Kästen kommen vor den Chat, damit er und die Spielerliste (Taste Tab) über ihnen liegen (User 18.11. für die Spielerliste, 19.11. für
     * den Chat).
     *
     * In extractRenderState folgen aufeinander der Aufruf des privaten extractChat(GuiGraphicsExtractor, DeltaTracker) und der von
     * extractTabList; was davor extrahiert wird, liegt darunter. Der Chat beginnt dazu eine neue Ebene (nextStratum) - was ihm vorausgeht, kann
     * ihn also nie übermalen. Banner und Namensschilder bleiben am Ende des Bildes (siehe oben), damit ein Alarm auch bei gedruckter Taste zu
     * sehen ist. (Ein Chat im Eingabe-Zustand zeichnet extractChat nicht; dafür gibt es den ChatScreenPanelsMixin.)
     *
     * Das Ziel ist per javap in den Jars von 26.1, 26.2 und 26.3 nachgesehen: ein Aufruf, in 26.1 in Gui, ab 26.2 in Hud.
     */
    @Inject(method = "extractRenderState", require = 0, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/Hud;extractChat(Lnet/minecraft/client/gui/GuiGraphicsExtractor;Lnet/minecraft/client/DeltaTracker;)V"))
    private void beforeChat(GuiGraphicsExtractor graphics, DeltaTracker deltaTracker, CallbackInfo ci) {
        HudRenderer.renderPanelsBeforeChat(graphics);
    }
}