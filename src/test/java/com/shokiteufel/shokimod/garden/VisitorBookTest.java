package com.shokiteufel.shokimod.garden;

import com.shokiteufel.shokimod.data.ModConfig;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.function.ToDoubleFunction;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The visitor book: names from the tab list, offers from the window, prices (buy price of the items, value of Copper), the total of the shopping list.
 */
class VisitorBookTest {

    private static final Map<String, Double> PRICES = Map.of("Enchanted Carrot", 1000.0, "Enchanted Cocoa Bean", 2500.0, "Overgrown Grass", 500.0);
    private static final ToDoubleFunction<String> PRICE = name -> PRICES.getOrDefault(name, -1.0);
    private static final List<String> LORE = List.of("Items Required:", "Enchanted Carrot x3", "", "Rewards:", "+20 Copper", "Overgrown Grass", "", "Click to give!");

    private final ModConfig.GardenRewardWarningCategory chosen = new ModConfig.GardenRewardWarningCategory();

    private List<VisitorReward> apply(VisitorBook.Entry entry, List<String> lore, double copperValue) {
        return entry.applyOffer(lore, VisitorOffer.parse(lore), PRICE, copperValue, chosen);
    }

    // ---- the tab list ----

    @Test
    void namesFromTheTabListComeInAsNewVisitors() {
        VisitorBook book = new VisitorBook();
        assertTrue(book.sync(List.of("Jacob", "Spaceman"), true));
        assertEquals(2, book.size());
        for (VisitorBook.Entry e : book.entries()) {
            assertEquals(VisitorBook.Status.NEW, e.status());
            assertFalse(e.known(), "his window had not been open yet");
        }
        assertFalse(book.sync(List.of("Jacob", "Spaceman"), true), "nothing new");
    }

    @Test
    void aNameMissingFromACompleteListIsGone() {
        VisitorBook book = new VisitorBook();
        book.sync(List.of("Jacob", "Spaceman"), true);
        assertTrue(book.sync(List.of("Jacob"), true));
        assertEquals(1, book.size());
        assertNull(book.get("Spaceman"));
    }

    @Test
    void anIncompleteListNeverRemovesAnybody() {
        VisitorBook book = new VisitorBook();
        book.sync(List.of("Jacob", "Spaceman"), true);
        // The list is in the middle of being built: only one is there yet
        assertFalse(book.sync(List.of("Jacob"), false));
        assertEquals(2, book.size(), "what was read about Spaceman is not lost because of a half-built frame");
        assertTrue(book.sync(List.of("Jacob", "Anita"), false), "new names, in contrast, are added immediately");
        assertEquals(3, book.size());
    }

    // ---- the offer ----

    @Test
    void anOfferFillsTheEntryAndPricesIt() {
        VisitorBook book = new VisitorBook();
        VisitorBook.Entry jacob = book.getOrCreate("Jacob");
        apply(jacob, LORE, 5.0);
        assertTrue(jacob.known());
        assertEquals(Map.of("Enchanted Carrot", 3), jacob.required());
        assertEquals(VisitorBook.Status.READY, jacob.status(), "Click to give! is there");
        // 3 times 1000 minus the grass at 500: 2500; 20 Copper: 125 per Copper; one Copper is worth 5 coins
        assertEquals(2500.0, jacob.totalPrice());
        assertTrue(jacob.hasCopper());
        assertEquals(125, jacob.pricePerCopper());
        assertEquals(100.0, jacob.totalReward());
        assertEquals(List.of("Overgrown Grass"), jacob.rewardNames());
        assertTrue(jacob.pricesKnown());
    }

    @Test
    void withoutClickToGiveTheVisitorIsWaiting() {
        VisitorBook.Entry e = new VisitorBook().getOrCreate("Jacob");
        apply(e, List.of("Items Required:", "Enchanted Carrot x3", "", "Rewards:", "+20 Copper"), 5.0);
        assertEquals(VisitorBook.Status.WAITING, e.status());
    }

    @Test
    void theSameLoreTwiceChangesNothingAndAnnouncesNothing() {
        VisitorBook.Entry e = new VisitorBook().getOrCreate("Jacob");
        assertEquals(List.of(VisitorReward.OVERGROWN_GRASS), apply(e, LORE, 5.0));
        e.status(VisitorBook.Status.ACCEPTED);
        assertTrue(apply(e, LORE, 5.0).isEmpty());
        assertEquals(VisitorBook.Status.ACCEPTED, e.status(), "an unchanged description does not touch the state");
    }

    @Test
    void anAcceptedVisitorStaysAcceptedWhenTheWindowIsReadAgain() {
        VisitorBook.Entry e = new VisitorBook().getOrCreate("Jacob");
        apply(e, LORE, 5.0);
        e.status(VisitorBook.Status.ACCEPTED);
        apply(e, List.of("Items Required:", "Enchanted Carrot x4", "", "Rewards:", "+20 Copper"), 5.0);
        assertEquals(VisitorBook.Status.ACCEPTED, e.status(), "a later read does not turn him back into a waiting one");
        assertEquals(Map.of("Enchanted Carrot", 4), e.required(), "it is read anyway");
        e.status(VisitorBook.Status.REFUSED);
        apply(e, List.of("Items Required:", "Enchanted Carrot x5"), 5.0);
        assertEquals(VisitorBook.Status.REFUSED, e.status());
    }

    @Test
    void aRewardIsAnnouncedOnceWhenItFirstShowsUp() {
        VisitorBook.Entry e = new VisitorBook().getOrCreate("Jacob");
        assertEquals(List.of(VisitorReward.OVERGROWN_GRASS), apply(e, LORE, 5.0));
        // Later a different description (the "Click to give!" dropped away): do not report again
        assertTrue(apply(e, List.of("Items Required:", "Enchanted Carrot x3", "", "Rewards:", "+20 Copper", "Overgrown Grass"), 5.0).isEmpty());
        assertEquals(List.of(VisitorReward.OVERGROWN_GRASS), e.warned(), "the warning stays on the visitor");
    }

    @Test
    void aRewardNotChosenIsNotAnnounced() {
        VisitorBook.Entry e = new VisitorBook().getOrCreate("Jacob");
        List<String> lore = List.of("Items Required:", "Enchanted Carrot x3", "", "Rewards:", "+20 Copper", "Delicate V");
        assertTrue(apply(e, lore, 5.0).isEmpty());
        assertTrue(e.warned().isEmpty());
        assertEquals(List.of("Delicate V"), e.rewardNames());
    }

    @Test
    void anUnknownPriceMeansTheOfferCannotBeJudgedByPrice() {
        VisitorBook.Entry e = new VisitorBook().getOrCreate("Jacob");
        // The cocoa has no price
        apply(e, List.of("Items Required:", "Enchanted Carrot x3", "Mystery Item x1", "", "Rewards:", "+20 Copper"), 5.0);
        assertFalse(e.pricesKnown());
        assertFalse(e.facts().hasCopper(), "without all prices no price rule");
        VisitorDecision.Rules all = new VisitorDecision.Rules(false, false, true, true, true, true, 6000, 150_000, false);
        e.decide(all);
        assertNull(e.block());
    }

    @Test
    void anUnknownCopperValueMeansTheSameAndSoDoesNoCopperAtAll() {
        VisitorBook.Entry e = new VisitorBook().getOrCreate("Jacob");
        apply(e, LORE, -1.0);
        assertFalse(e.pricesKnown());
        VisitorBook.Entry none = new VisitorBook().getOrCreate("Anita");
        apply(none, List.of("Items Required:", "Enchanted Carrot x3", "", "Rewards:", "+15 Garden Experience"), 5.0);
        assertFalse(none.hasCopper());
        assertFalse(none.facts().hasCopper());
    }

    @Test
    void thePriceOfTheOfferIsNeverBelowZero() {
        VisitorBook.Entry e = new VisitorBook().getOrCreate("Jacob");
        // The reward is worth more than what is demanded
        apply(e, List.of("Items Required:", "Overgrown Grass x1", "", "Rewards:", "+20 Copper", "Enchanted Cocoa Bean x4"), 5.0);
        assertEquals(0.0, e.totalPrice());
        assertEquals(0, e.pricePerCopper());
    }

    @Test
    void theDecisionFollowsTheRulesEvenWhenTheyChangeLater() {
        VisitorBook.Entry e = new VisitorBook().getOrCreate("Jacob");
        apply(e, LORE, 5.0);
        e.offersAccepted(0);
        assertNull(e.block(), "not decided yet");
        VisitorDecision.Rules fresh = new VisitorDecision.Rules(false, true, false, false, false, false, 6000, 150_000, false);
        e.decide(fresh);
        assertEquals(VisitorDecision.BlockReason.NEVER_ACCEPTED, e.block());
        e.decide(new VisitorDecision.Rules(true, true, false, false, false, false, 6000, 150_000, false));
        assertEquals(VisitorDecision.BlockReason.RARE_REWARD, e.block(), "the visitor has a selected reward");
        e.decide(new VisitorDecision.Rules(false, false, false, false, false, false, 6000, 150_000, false));
        assertNull(e.block());
    }

    // ---- the total of the shopping list ----

    @Test
    void theShoppingListAddsUpWhatTheVisitorsAskFor() {
        VisitorBook book = new VisitorBook();
        apply(book.getOrCreate("Jacob"), List.of("Items Required:", "Enchanted Carrot x3", "Enchanted Cocoa Bean x2"), 5.0);
        apply(book.getOrCreate("Spaceman"), List.of("Items Required:", "Enchanted Carrot x5"), 5.0);
        book.getOrCreate("Anita");
        assertEquals(Map.of("Enchanted Carrot", 8, "Enchanted Cocoa Bean", 2), book.shoppingTotals());
        assertEquals(3, book.activeCount());
    }

    @Test
    void anAcceptedOrRefusedVisitorIsNoLongerCounted() {
        VisitorBook book = new VisitorBook();
        VisitorBook.Entry jacob = book.getOrCreate("Jacob");
        VisitorBook.Entry spaceman = book.getOrCreate("Spaceman");
        apply(jacob, List.of("Items Required:", "Enchanted Carrot x3"), 5.0);
        apply(spaceman, List.of("Items Required:", "Enchanted Carrot x5"), 5.0);
        jacob.status(VisitorBook.Status.ACCEPTED);
        assertEquals(Map.of("Enchanted Carrot", 5), book.shoppingTotals());
        spaceman.status(VisitorBook.Status.REFUSED);
        assertTrue(book.shoppingTotals().isEmpty());
        assertEquals(0, book.activeCount());
    }

    @Test
    void anIgnoredVisitorIsLeftOutOfTheSumAndStaysIgnoredWhenHeComesBack() {
        VisitorBook book = new VisitorBook();
        VisitorBook.Entry jacob = book.getOrCreate("Jacob");
        apply(jacob, List.of("Items Required:", "Enchanted Carrot x3"), 5.0);
        book.toggleIgnored("Jacob");
        assertTrue(jacob.ignored());
        assertTrue(book.shoppingTotals().isEmpty());
        // He leaves and comes back (new entry)
        book.sync(List.of(), true);
        assertNull(book.get("Jacob"));
        assertTrue(book.getOrCreate("Jacob").ignored(), "the choice applies to the name");
        book.toggleIgnored("Jacob");
        assertFalse(book.get("Jacob").ignored());
        // Even a visitor who is not in the book yet can be marked in advance
        book.toggleIgnored("Anita");
        assertTrue(book.getOrCreate("Anita").ignored());
    }

    @Test
    void clearEmptiesTheBook() {
        VisitorBook book = new VisitorBook();
        book.getOrCreate("Jacob");
        book.clear();
        assertEquals(0, book.size());
        assertTrue(book.entries().isEmpty());
    }
}
