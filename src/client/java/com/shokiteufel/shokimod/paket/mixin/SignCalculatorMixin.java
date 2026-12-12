package com.shokiteufel.shokimod.paket.mixin;

import com.shokiteufel.shokimod.handler.SignCalculator;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractSignEditScreen;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * UI & Visuals > Input Calculator: the injection into the sign window. Two spots, both in {@code AbstractSignEditScreen} (looked up with javap in the 26.3 jars):
 * The start of {@code extractRenderState(GuiGraphicsExtractor, int, int, float)} draws the green line below the title, the start of the private {@code onDone()}
 * replaces a calculation in the first line with its result before the window sends the lines to the server ({@code removed()}). The private field
 * {@code messages} is the field of the four lines.
 *
 * <p>Not required ({@code shokimod-pakete.mixins.json}, {@code require = 0}): if a spot does not match, only the calculating is missing. The rules are in
 * {@link SignCalculator}.
 */
@Mixin(AbstractSignEditScreen.class)
public abstract class SignCalculatorMixin {

    @Shadow
    @Final
    private String[] messages;

    @Inject(method = "extractRenderState(Lnet/minecraft/client/gui/GuiGraphicsExtractor;IIF)V", at = @At("HEAD"), require = 0)
    private void shokimod$drawResult(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick, CallbackInfo ci) {
        SignCalculator.draw(graphics, messages);
    }

    @Inject(method = "onDone()V", at = @At("HEAD"), require = 0)
    private void shokimod$replaceInput(CallbackInfo ci) {
        SignCalculator.onDone(messages);
    }
}
