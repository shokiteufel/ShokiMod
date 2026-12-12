package com.shokiteufel.shokimod.mixin;

import io.github.notenoughupdates.moulconfig.gui.component.TextFieldComponent;

import net.minecraft.client.Minecraft;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Input fields of the settings that show their text completely.
 *
 * MoulConfig gives the number field next to a slider a fixed width of 20 pixels (and the
 * text field 80). Minus the padding, two characters remain in the number field: of "0.4" one got
 * to see "0.". The field only becomes wider there while one is typing.
 *
 * Here every field always grows far enough for its text to fit - never narrower than before,
 * and only up to a limit, so that it does not protrude into the description next to it. What then still
 * does not fit scrolls as before.
 */
@Mixin(TextFieldComponent.class)
public abstract class TextFieldFitMixin {

    /** A field does not get wider than this (in GUI pixels), as long as it is not already wider */
    private static final int MAX_FIT = 88;
    /** Padding left and right, as the field itself calculates it while typing */
    private static final int PADDING = 10;

    @Inject(method = "getWidth()I", at = @At("RETURN"), cancellable = true, require = 0)
    private void shokimod$fitText(CallbackInfoReturnable<Integer> cir) {
        String text = ((TextFieldComponent) (Object) this).getText().get();
        if (text == null || text.isEmpty()) return;
        int current = cir.getReturnValueI();
        int needed = Minecraft.getInstance().font.width(text) + PADDING;
        if (needed > current) cir.setReturnValue(Math.min(needed, Math.max(current, MAX_FIT)));
    }
}
