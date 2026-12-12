package com.shokiteufel.shokimod.garden;

import com.shokiteufel.shokimod.util.TextCodes;
import com.shokiteufel.shokimod.data.ModConfig;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

/**
 * "Visitor Reward Warning": whether a button in the visitor window gets blocked.
 *
 * Source of the idea: SkyHanni (LGPL-2.1, {@code VisitorApi.blockReason}, {@code VisitorRewardWarning}). The rule comes from there, point by point and in this
 * order, the first match wins:
 * <ol>
 * <li>"Block Refusing Reward" and one of the chosen rewards is in the offer: refusing blocked.</li>
 * <li>"Block Refusing New Visitors" and you have never completed an offer with them ("Offers Accepted: 0"; not in a Bingo profile): refusing blocked.</li>
 * <li>"Block Refusing Copper" and the price per Copper is at or below "Coins per Copper": refusing blocked (cheap Copper).</li>
 * <li>"Block Accepting Copper" and the price per Copper is above "Coins per Copper": accepting blocked (expensive Copper).</li>
 * <li>"Block Refusing Low Loss" and the loss (price of the items minus value of the Copper) is at or below "Acceptable Coin Loss": refusing blocked.</li>
 * <li>"Block Accepting High Loss" and the loss is above it: accepting blocked.</li>
 * </ol>
 * The implementation is our own work: Java, everything here is pure (no game state), the rules come from the settings as {@link Rules}. Unlike SkyHanni, where
 * an offer without a Copper line throws an error, points three to six then simply do not count.
 */
public final class VisitorDecision {

    /** Why a button is blocked, with the text for the player and the side it affects */
    public enum BlockReason {
        NEVER_ACCEPTED("Never accepted", true),
        RARE_REWARD("Rare visitor reward found", true),
        CHEAP_COPPER("Cheap Brass", true),
        EXPENSIVE_COPPER("Expensive Brass", false),
        LOW_LOSS("Low loss", true),
        HIGH_LOSS("High loss", false);

        private final String description;
        private final boolean blockRefusing;

        BlockReason(String description, boolean blockRefusing) {
            this.description = description;
            this.blockRefusing = blockRefusing;
        }

        public String description() {
            return description;
        }

        /** True: refusing is what is blocked. False: accepting is what is blocked */
        public boolean blockRefusing() {
            return blockRefusing;
        }
    }

    /** Which button of the window is meant */
    public enum Button {
        ACCEPT, REFUSE, OTHER;

        /** The button for the name the slot carries (without colour codes); everything else is {@link #OTHER} */
        public static Button of(String plainName) {
            if (plainName == null) return OTHER;
            String name = TextCodes.strip(plainName).trim();
            if (name.equals(VisitorOffer.ACCEPT_NAME)) return ACCEPT;
            if (name.equals(VisitorOffer.REFUSE_NAME)) return REFUSE;
            return OTHER;
        }
    }

    /**
     * The switches and numbers from the settings that the rule needs.
     *
     * @param bingo whether the profile is a Bingo profile ("Block Refusing New Visitors" does not apply there); the mod does not know this and passes false
     */
    public record Rules(boolean preventRefusing, boolean preventRefusingNew, boolean preventRefusingCopper, boolean preventAcceptingCopper,
                        boolean preventRefusingLowLoss, boolean preventAcceptingHighLoss, int coinsPerCopper, int lossThreshold, boolean bingo) {

        /** Is any block switched on at all? */
        public boolean any() {
            return preventRefusing || preventRefusingNew || preventRefusingCopper || preventAcceptingCopper || preventRefusingLowLoss || preventAcceptingHighLoss;
        }
    }

    /**
     * What is known about an offer.
     *
     * @param hasWarnedReward  is one of the chosen rewards in the offer?
     * @param offersAccepted   how many offers you have already completed for them, or -1 if that is not known
     * @param hasCopper        did the description name Copper, and are the prices of the required items and the value of the Copper known (otherwise there is no
     *                         price per Copper and no loss that one could rely on)
     * @param pricePerCopper   coins per Copper
     * @param totalPrice       the price of the required items minus the rewards, never below zero
     * @param totalReward      the value of the Copper in coins
     */
    public record Facts(boolean hasWarnedReward, int offersAccepted, boolean hasCopper, int pricePerCopper, double totalPrice, double totalReward) {

        public double loss() {
            return totalPrice - totalReward;
        }
    }

    private VisitorDecision() {
    }

    /** The rules from the settings */
    public static Rules rulesOf(ModConfig.GardenRewardWarningCategory c) {
        return new Rules(c.preventRefusing, c.preventRefusingNew, c.preventRefusingCopper, c.preventAcceptingCopper,
                c.preventRefusingLowLoss, c.preventAcceptingHighLoss, c.coinsPerCopperPrice, c.coinsLossThreshold, false);
    }

    /** Why the offer blocks a button, or null if it blocks none */
    public static BlockReason decide(Rules r, Facts f) {
        if (r == null || f == null) return null;
        if (r.preventRefusing() && f.hasWarnedReward()) return BlockReason.RARE_REWARD;
        if (r.preventRefusingNew() && !r.bingo() && f.offersAccepted() == 0) return BlockReason.NEVER_ACCEPTED;
        if (f.hasCopper()) {
            if (r.preventRefusingCopper() && f.pricePerCopper() <= r.coinsPerCopper()) return BlockReason.CHEAP_COPPER;
            if (r.preventAcceptingCopper() && f.pricePerCopper() > r.coinsPerCopper()) return BlockReason.EXPENSIVE_COPPER;
            if (r.preventRefusingLowLoss() && f.loss() <= r.lossThreshold()) return BlockReason.LOW_LOSS;
            if (r.preventAcceptingHighLoss() && f.loss() > r.lossThreshold()) return BlockReason.HIGH_LOSS;
        }
        return null;
    }

    /**
     * Is a click on this button swallowed? Only the button the reason applies to, and only without the bypass key held.
     */
    public static boolean blocks(BlockReason reason, Button button, boolean bypassHeld) {
        if (reason == null || bypassHeld || button == null || button == Button.OTHER) return false;
        return reason.blockRefusing() ? button == Button.REFUSE : button == Button.ACCEPT;
    }

    /**
     * The sentence for the player: the reason and, for the price rules, the number that goes with it ("Cheap copper (paying 4.5k per)", "Low loss (120k loss)").
     *
     * @param format writes a sum in short form ("12.3k")
     */
    public static String describe(BlockReason reason, int pricePerCopper, double loss, java.util.function.DoubleFunction<String> format) {
        if (reason == null) return "";
        return switch (reason) {
            case CHEAP_COPPER, EXPENSIVE_COPPER -> reason.description() + " (paying " + format.apply(pricePerCopper) + " per)";
            case LOW_LOSS, HIGH_LOSS -> reason.description() + " (" + format.apply(Math.abs(loss)) + (loss > 0 ? " loss" : " profit") + ")";
            default -> reason.description();
        };
    }

    /** The slot of the blocked button in the window, or -1 without a reason */
    public static int blockedSlot(BlockReason reason) {
        if (reason == null) return -1;
        return reason.blockRefusing() ? VisitorOffer.REFUSE_SLOT : VisitorOffer.ACCEPT_SLOT;
    }

    /** The slot of the other button (the better way): the one that is not blocked; -1 without a reason */
    public static int bestSlot(BlockReason reason) {
        if (reason == null) return -1;
        return reason.blockRefusing() ? VisitorOffer.ACCEPT_SLOT : VisitorOffer.REFUSE_SLOT;
    }

    /** The rewards of the offer that the player has chosen, in the order of the description and without duplicates */
    public static List<VisitorReward> warnedRewards(Collection<String> rewardNames, ModConfig.GardenRewardWarningCategory chosen) {
        List<VisitorReward> out = new ArrayList<>();
        if (rewardNames == null) return out;
        for (String name : rewardNames) {
            VisitorReward reward = VisitorReward.byName(name);
            if (reward != null && reward.chosen(chosen) && !out.contains(reward)) out.add(reward);
        }
        return out;
    }
}
