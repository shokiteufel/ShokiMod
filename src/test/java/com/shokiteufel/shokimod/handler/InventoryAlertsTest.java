package com.shokiteufel.shokimod.handler;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Rare Loot: the alarm of the inventory path and the chat line of the same find (the user's report 5.12.: "with a single boss there was now 2x a loot message and then Doubled afterwards").
 * Mob loot arrives in the inventory first, the chat line one to two seconds later; the chat line must then not alert again.
 */
class InventoryAlertsTest {

    private static final long WINDOW = 10_000L;
    private static final List<String> OVERFLUX = List.of("OVERFLUX_CAPACITOR");

    private static InventoryAlerts<String> alerts() {
        return new InventoryAlerts<>(WINDOW);
    }

    @Test
    void theChatLineTakesTheAlertOfTheInventoryWayAndGetsItsBanner() {
        InventoryAlerts<String> a = alerts();
        a.remember(OVERFLUX, 1_000L, "banner#1");
        // the chat line arrives one second later (as in the log of 6.12.: 21:51:59 arrival, 21:52:00 line)
        InventoryAlerts.Taken<String> taken = a.take(OVERFLUX, 2_000L);
        assertNotNull(taken, "no second alarm: the first one is picked up");
        assertEquals("banner#1", taken.payload(), "Double or Nothing changes the banner of the first alarm");
    }

    @Test
    void anAlertIsTakenOnlyOnce() {
        InventoryAlerts<String> a = alerts();
        a.remember(OVERFLUX, 1_000L, "banner#1");
        assertNotNull(a.take(OVERFLUX, 2_000L));
        assertNull(a.take(OVERFLUX, 2_500L), "a second drop of the same item is reported again");
        assertEquals(0, a.size());
    }

    @Test
    void withoutAnEarlierAlertTheChatLineAlertsAsBefore() {
        assertNull(alerts().take(OVERFLUX, 2_000L), "chat first (or nothing before): as before");
    }

    @Test
    void anAlertWithoutABannerIsStillAnAlert() {
        InventoryAlerts<String> a = alerts();
        a.remember(OVERFLUX, 1_000L, null);
        InventoryAlerts.Taken<String> taken = a.take(OVERFLUX, 1_500L);
        assertNotNull(taken, "an alarm without a banner (only chat line, sound) is also an alarm");
        assertNull(taken.payload());
    }

    @Test
    void anOldAlertIsNoLongerTaken() {
        InventoryAlerts<String> a = alerts();
        a.remember(OVERFLUX, 1_000L, "banner#1");
        assertNull(a.take(OVERFLUX, 1_000L + WINDOW + 1), "after the deadline it is a new drop");
        assertNotNull(a.take(OVERFLUX, 1_000L + WINDOW), "exactly at the limit it still counts");
    }

    @Test
    void aDifferentItemIsNotTaken() {
        InventoryAlerts<String> a = alerts();
        a.remember(OVERFLUX, 1_000L, "banner#1");
        assertNull(a.take(List.of("POINTY_EYE"), 1_500L));
        assertNotNull(a.take(OVERFLUX, 1_500L), "the alarm of the other item stayed");
    }

    @Test
    void oneSpellingInCommonIsEnoughAndTheWholeAlertIsGone() {
        // The inventory knows the item as an ID with several price spellings, the chat line under the name
        InventoryAlerts<String> a = alerts();
        a.remember(List.of("PET_ITEM_FORAGING_SKILL_BOOST_COMMON", "PET_ITEM_FORAGING_SKILL_BOOST_RARE"), 1_000L, "banner#1");
        assertEquals("banner#1", a.take(List.of("SOMETHING_ELSE", "PET_ITEM_FORAGING_SKILL_BOOST_RARE"), 1_200L).payload());
        assertNull(a.take(List.of("PET_ITEM_FORAGING_SKILL_BOOST_COMMON"), 1_300L), "the alarm is gone for all spellings");
        assertEquals(0, a.size());
    }

    @Test
    void aNewAlertForTheSameItemReplacesTheOldOne() {
        // The inventory path does not report the same item twice within 20 s; if it happens anyway, the newer one counts
        InventoryAlerts<String> a = alerts();
        a.remember(OVERFLUX, 1_000L, "banner#1");
        a.remember(OVERFLUX, 5_000L, "banner#2");
        assertEquals("banner#2", a.take(OVERFLUX, 5_500L).payload());
        assertNull(a.take(OVERFLUX, 5_600L));
    }

    @Test
    void nothingAndEmptyListsDoNothing() {
        InventoryAlerts<String> a = alerts();
        a.remember(null, 1_000L, "x");
        a.remember(List.of(), 1_000L, "x");
        a.remember(java.util.Arrays.asList((String) null), 1_000L, "x");
        assertNull(a.take(null, 1_500L));
        assertNull(a.take(List.of(), 1_500L));
        assertEquals(0, a.size(), "nothing remembered, no error");
    }

    @Test
    void clearForgetsEverything() {
        InventoryAlerts<String> a = alerts();
        a.remember(OVERFLUX, 1_000L, "banner#1");
        a.clear();
        assertEquals(0, a.size());
        assertNull(a.take(OVERFLUX, 1_500L), "after a world change no alarm applies any more");
    }

    @Test
    void theMemoryStaysSmallAndDropsWhatIsOldFirst() {
        InventoryAlerts<String> a = alerts();
        for (int i = 0; i < 150; i++) a.remember(List.of("OLD_" + i), 1_000L, "x");
        // everything old has expired when the limit is exceeded
        long later = 1_000L + WINDOW + 5_000L;
        for (int i = 0; i < 150; i++) a.remember(List.of("NEW_" + i), later, "y");
        assertTrue(a.size() <= 200, "at most 200 entries, is " + a.size());
        assertNotNull(a.take(List.of("NEW_149"), later + 100L));
        assertNull(a.take(List.of("OLD_0"), later + 100L));
    }
}
