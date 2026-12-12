package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.ShokiMod;
import com.shokiteufel.shokimod.data.FeatureGate;
import com.shokiteufel.shokimod.data.GameState;
import com.shokiteufel.shokimod.util.InputCalculator;
import com.shokiteufel.shokimod.util.SignInputRules;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

/**
 * UI & Visuals > Input Calculator: below "Edit Sign Message", "input = result" is shown in green (with thousands separators) while you are
 * typing on a number sign of SkyBlock (bid, price, amount) - and on finishing, the result replaces a calculation.
 *
 * Origin of the idea: Skyblocker (LGPL-3.0, {@code SignCalculator}, {@code AbstractSignEditScreenMixin}). How it calculates is described in {@link InputCalculator}, which sign
 * is a number sign in {@link SignInputRules}. The implementation is our own work: Java; the hook is a mixin in the non-required configuration
 * ({@link com.shokiteufel.shokimod.paket.mixin.SignCalculatorMixin}): an error here cannot prevent the start, only the display is then missing.
 *
 * <p>Deviations: no functions (sqrt, log ...) and no option "Requires Equals" and "Close Signs With Enter"; only the signs, no bid input of the auction
 * and no Bazaar quick amounts (the mod does not know those).
 */
public final class SignCalculator {

    /** The text is at height 55, centred - as in Skyblocker, below the title "Edit Sign Message" */
    private static final int TEXT_Y = 55;

    /** The input for which the text below was built, and the text (null: nothing to show). Rebuilt only for a different input, never per frame */
    private static String lastInput = null;
    private static Component shown = null;
    private static boolean failedOnce = false;

    private SignCalculator() {
    }

    private static boolean active() {
        return FeatureGate.inputCalculator() && GameState.Server.isSkyblock();
    }

    /** From the mixin, in every frame of the sign window: draws the line below the title */
    public static void draw(GuiGraphicsExtractor graphics, String[] lines) {
        try {
            if (!active() || !SignInputRules.isNumberSign(lines)) return;
            String input = lines[0] == null ? "" : lines[0];
            if (!input.equals(lastInput)) {
                lastInput = input;
                shown = build(input);
            }
            if (shown != null) graphics.centeredText(Minecraft.getInstance().font, shown, graphics.guiWidth() / 2, TEXT_Y, 0xFFFFFFFF);
        } catch (RuntimeException e) {
            warnOnce("drawing the result failed", e);
        }
    }

    /** From the mixin, when finishing the sign: a calculation is replaced by its result (the line is a field of the window that is changed here) */
    public static void onDone(String[] lines) {
        try {
            if (!active() || !SignInputRules.isNumberSign(lines) || lines[0] == null) return;
            lines[0] = InputCalculator.replacement(lines[0], SignInputRules.isPriceSign(lines));
        } catch (RuntimeException e) {
            warnOnce("replacing the input failed", e);
        }
    }

    /** The text for the input: green "input = result", red the error, null for empty input */
    static Component build(String input) {
        InputCalculator.Result result = InputCalculator.evaluate(input);
        if (result.isEmpty()) return null;
        if (!result.ok()) return Component.literal(result.error()).withStyle(ChatFormatting.RED);
        return Component.literal(input.trim() + " = " + InputCalculator.format(result.value())).withStyle(ChatFormatting.GREEN);
    }

    private static void warnOnce(String what, RuntimeException e) {
        if (failedOnce) return;
        failedOnce = true;
        ShokiMod.LOGGER.warn("[InputCalculator] {}: {}", what, e.toString());
    }
}
