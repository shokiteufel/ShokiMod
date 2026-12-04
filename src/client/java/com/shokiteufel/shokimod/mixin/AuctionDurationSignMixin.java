package com.shokiteufel.shokimod.mixin;

import com.shokiteufel.shokimod.handler.AuctionDuration;

import net.minecraft.client.gui.font.TextFieldHelper;
import net.minecraft.client.gui.screens.inventory.AbstractSignEditScreen;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Inventory > Auction duration: das Schild, das nach dem Klick auf die Uhr aufgeht. Am Ende von {@code init()} (per javap in den Jars von 26.3 nachgesehen: {@code protected void init()}
 * in {@code AbstractSignEditScreen} selbst) schreibt {@link AuctionDuration#onSignOpened} die Zeit hinein, wenn eine vorgemerkt ist. Das Textfeld ({@code signField}) schreibt in die Zeile
 * und in das Bild des Schildes zugleich; {@code messages} sind die vier Zeilen.
 *
 * <p>Eigene, nicht zwingende Konfiguration ({@code shokimod-dauer.mixins.json}), getrennt vom Input Calculator ({@code SignCalculatorMixin}): Passen die Felder in einer Version nicht,
 * faellt nur das Vorfuellen aus.
 */
@Mixin(AbstractSignEditScreen.class)
public abstract class AuctionDurationSignMixin {

    @Shadow
    @Final
    private String[] messages;

    @Shadow
    @Final
    private TextFieldHelper signField;

    @Inject(method = "init()V", at = @At("TAIL"), require = 0)
    private void shokimod$prefill(CallbackInfo ci) {
        AuctionDuration.onSignOpened(messages, signField);
    }
}
