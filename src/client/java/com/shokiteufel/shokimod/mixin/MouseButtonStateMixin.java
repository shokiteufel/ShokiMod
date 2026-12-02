package com.shokiteufel.shokimod.mixin;

import com.shokiteufel.shokimod.handler.MouseButtonState;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.input.MouseButtonInfo;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Merkt sich jeden Druck und jedes Loslassen einer Maustaste, damit ein Shortcut auch auf einer Maustaste liegen kann (seit 2.9.4). Das Spiel selbst hat den Stand nur fuer
 * links, Mitte und rechts; die Seitentasten fragt es nirgends ab.
 *
 * <p>{@code MouseHandler.onButton(long, MouseButtonInfo, int)} gibt es auf 26.3 genau einmal (per javap nachgesehen); der Einsprung steht am Anfang und aendert nichts am
 * Klick selbst. Die Beschreibung steht vollstaendig da (Vorgabe seit 2.1.5), und {@code MouseButtonStateMixinTest} gleicht sie mit der echten Klasse ab.
 *
 * <p>Diese Datei steht in {@code shokimod-maus.mixins.json}, einer Konfiguration, die nicht zwingend ist: Gibt es die Methode in einer Fassung nicht so, passiert
 * nichts - nur eine Maustaste als Taste eines Shortcuts reagiert dann nicht, und das Spiel startet.
 */
@Mixin(MouseHandler.class)
public class MouseButtonStateMixin {

    @Inject(method = "onButton(JLnet/minecraft/client/input/MouseButtonInfo;I)V", at = @At("HEAD"), require = 0)
    private void shokimod$noteButton(long window, MouseButtonInfo buttonInfo, int action, CallbackInfo ci) {
        MouseButtonState.onButton(buttonInfo.button(), action);
    }
}
