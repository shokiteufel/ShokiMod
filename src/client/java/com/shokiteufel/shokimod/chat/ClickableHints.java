package com.shokiteufel.shokimod.chat;

import com.shokiteufel.shokimod.data.FeatureGate;
import com.shokiteufel.shokimod.data.ModConfig;

import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;

/**
 * Chat > Hide Clickable Hints: Some of the mod's lines append a hint to click ("[Click to order again]", "[Click to invite Name]", "[Click here]").
 * With the switch the hint is missing; the click and the hover text then sit on the whole line.
 *
 * Origin of the idea: SkyHanni (LGPL-2.1, {@code ChatConfig.hideClickableHint}, {@code ChatUtils.clickToActionOrDisable}). The rule comes from there: The switch removes the
 * hint "[CLICK to ...]" below the mod's own messages, the message stays clickable and shows on hovering what the click does. The implementation is our own work: Java.
 * SkyHanni's hint is its own line below the message; in ShokiMod it is a button at the end of the line that carries the click itself - without it, click and
 * hover would move to the line.
 *
 * <p>Where it applies: the line for ordering again after a cancelled buy order in the Bazaar ({@code BazaarHelpers}), the two invite lines ({@code PartyInvites},
 * {@code VanguardGuildCall}) and the line for the year's profit of the profit tracker ({@code ProfitTracker}). The named buttons ([Get Cakes!], [Go], [Refuel ...], [Get Keys from
 * Sacks]) are not hints and stay.
 */
public final class ClickableHints {

    private ClickableHints() {
    }

    /** Is the switch on? With the 26.3 switch off, the hints stay as they were before this feature */
    public static boolean hidden() {
        return FeatureGate.update263() && ModConfig.INSTANCE.chatTab.hideClickableHints;
    }

    /** Appends the hint to the line - or, with the switch, only its click and hover to the whole line */
    public static MutableComponent attach(MutableComponent line, Component hint) {
        return attach(line, hint, hidden());
    }

    /** Like {@link #attach(MutableComponent, Component)}, with the choice passed in from outside (for the tests) */
    public static MutableComponent attach(MutableComponent line, Component hint, boolean hide) {
        if (!hide) return line.append(hint);
        Style s = hint.getStyle();
        ClickEvent click = s.getClickEvent();
        HoverEvent hover = s.getHoverEvent();
        if (click == null && hover == null) return line;
        return StyledText.withEvents(line, click, hover);
    }
}
