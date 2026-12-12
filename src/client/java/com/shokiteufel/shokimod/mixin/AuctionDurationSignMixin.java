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
 * Inventory > Auction duration: the sign that opens after the click on the clock. At the end of {@code init()} (checked via javap in the 26.3 jars: {@code protected void init()}
 * in {@code AbstractSignEditScreen} itself) {@link AuctionDuration#onSignOpened} writes the time into it, if one is pending. The text field ({@code signField}) writes into the line
 * and into the image of the sign at the same time; {@code messages} are the four lines.
 *
 * <p>Own, non-required configuration ({@code shokimod-dauer.mixins.json}), separate from the Input Calculator ({@code SignCalculatorMixin}): if the fields do not match in some version,
 * only the prefilling is lost.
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
