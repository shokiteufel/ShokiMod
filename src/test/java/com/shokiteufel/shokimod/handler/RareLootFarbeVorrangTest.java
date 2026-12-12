package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.handler.RareLootHandler.DyeRoute;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Request of the user (18.11.): if a dye drops above the threshold (for example above 100M), both the dye post and the rare loot post reacted
 * with the value. The dye should always take precedence and be posted only once.
 */
class RareLootFarbeVorrangTest {

    private static ModConfig.RareLootCategory cfg(boolean drops, boolean alert, boolean share) {
        ModConfig.RareLootCategory c = new ModConfig().chat.rareLoot;
        c.dyeDrops = drops;
        c.dyeAlert = alert;
        c.dyeShare = share;
        return c;
    }

    private static void assertRoute(DyeRoute route, boolean dyeAlert, boolean tierAlert, boolean dyeShare, boolean ordinaryShare) {
        assertEquals(new DyeRoute(dyeAlert, tierAlert, dyeShare, ordinaryShare), route);
    }

    @Test
    void chatLineWithBothDyeSwitchesOnIsPostedOnlyAsDye() {
        assertRoute(RareLootHandler.dyeRoute(cfg(true, true, true), false), true, false, true, false);
    }

    @Test
    void dyeSharingNoLongerNeedsTheDyeAlert() {
        // Before, dye sharing was in the branch of the dye alert: without it the dye was not shared as a dye at all
        assertRoute(RareLootHandler.dyeRoute(cfg(true, false, true), false), false, true, true, false);
    }

    @Test
    void aSwitchThatIsOffFallsBackToTheOrdinaryRule() {
        assertRoute(RareLootHandler.dyeRoute(cfg(true, true, false), false), true, false, false, true);
        assertRoute(RareLootHandler.dyeRoute(cfg(true, false, false), false), false, true, false, true);
    }

    @Test
    void theInventoryLeavesTheDyeToItsChatLineWhenBothSwitchesAreOn() {
        assertRoute(RareLootHandler.dyeRoute(cfg(true, true, true), true), false, false, false, false);
    }

    @Test
    void theInventoryKeepsTheOrdinaryRuleForWhatTheDyeDoesNotOwn() {
        assertRoute(RareLootHandler.dyeRoute(cfg(true, true, false), true), false, false, false, true);
        assertRoute(RareLootHandler.dyeRoute(cfg(true, false, true), true), false, true, false, false);
    }

    @Test
    void withoutReadingDyeLinesTheInventoryWorksAsBefore() {
        assertRoute(RareLootHandler.dyeRoute(cfg(false, true, true), true), false, true, false, true);
    }

    @Test
    void aDyeIsNeverPostedTwiceInAnyCombination() {
        boolean[] both = {false, true};
        for (boolean drops : both) {
            for (boolean alert : both) {
                for (boolean share : both) {
                    String was = "drops=" + drops + " alert=" + alert + " share=" + share;
                    ModConfig.RareLootCategory c = cfg(drops, alert, share);
                    DyeRoute chat = RareLootHandler.dyeRoute(c, false);
                    DyeRoute inventory = RareLootHandler.dyeRoute(c, true);

                    // On one path: dye or tier, dye post or ordinary post - never both
                    assertFalse(chat.dyeAlert() && chat.tierAlert(), "alert twice in chat: " + was);
                    assertFalse(chat.dyeShare() && chat.ordinaryShare(), "post twice in chat: " + was);

                    // Across both paths: what the dye takes over, the inventory path must not do again (the dye line only exists
                    // when the dye lines are read)
                    if (drops && alert) assertFalse(inventory.tierAlert(), "tier alert in addition to the dye alert: " + was);
                    if (drops && share) assertFalse(inventory.ordinaryShare(), "ordinary post in addition to the dye post: " + was);
                    assertFalse(inventory.dyeAlert() || inventory.dyeShare(), "the inventory path never reports as a dye: " + was);
                }
            }
        }
    }

    @Test
    void recognisesDyesByTheirItemId() {
        assertTrue(RareLootHandler.isDyeItem(List.of("DYE_SANGRIA", "SANGRIA_DYE")));
        assertTrue(RareLootHandler.isDyeItem(List.of("DYE_NECRON")));
        assertFalse(RareLootHandler.isDyeItem(List.of("COMPACTED_DYE_SANGRIA")), "gecraftete Form");
        assertFalse(RareLootHandler.isDyeItem(List.of("DYE_SANGRIA_BLOCK")), "gecraftete Form");
        assertFalse(RareLootHandler.isDyeItem(List.of("HYPERION", "SHARD_WITHER_SPECTER")));
        assertFalse(RareLootHandler.isDyeItem(List.of()));
        assertFalse(RareLootHandler.isDyeItem(null));
        assertFalse(RareLootHandler.isDyeItem(Arrays.asList(null, "BONE")));
    }
}
