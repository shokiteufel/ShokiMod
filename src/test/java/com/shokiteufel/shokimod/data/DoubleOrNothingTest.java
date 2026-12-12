package com.shokiteufel.shokimod.data;

import com.shokiteufel.shokimod.data.DoubleOrNothing.Kind;
import com.shokiteufel.shokimod.data.DoubleOrNothing.Offered;
import com.shokiteufel.shokimod.data.DoubleOrNothing.Outcome;
import com.shokiteufel.shokimod.data.DoubleOrNothing.Queue;
import com.shokiteufel.shokimod.data.DoubleOrNothing.Resolved;
import com.shokiteufel.shokimod.data.DoubleOrNothing.State;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Double or Nothing (High Class Archfiend Helmet), report from the user on 5.12. with screenshots: the lines in the tests are those from the chat in the screenshots. The rare loot message still reported a
 * deleted find and reported a doubled one only with the amount one.
 */
class DoubleOrNothingTest {

    private static final long NOW = 1_000_000L;

    // ---- reading lines

    @Test
    void aJackpotLineIsADoubledDrop() {
        Outcome o = DoubleOrNothing.parse("JACKPOT! You just DOUBLED a Shredded Sinew!");
        assertEquals(new Outcome(Kind.DOUBLED, "Shredded Sinew", 1), o);
        assertEquals(new Outcome(Kind.DOUBLED, "Enchanted Rotten Flesh", 1), DoubleOrNothing.parse("JACKPOT! You just DOUBLED a Enchanted Rotten Flesh!"));
    }

    @Test
    void aWompWompLineIsADeletedDrop() {
        assertEquals(new Outcome(Kind.DELETED, "Shredded Sinew", 1), DoubleOrNothing.parse("WOMP WOMP! You just DELETED a Shredded Sinew!"));
    }

    @Test
    void theAmountBehindTheNameIsTheAmountBefore() {
        assertEquals(new Outcome(Kind.DOUBLED, "Golden Ghoul Shard", 2), DoubleOrNothing.parse("JACKPOT! You just DOUBLED a Golden Ghoul Shard x2!"));
        assertEquals(new Outcome(Kind.DOUBLED, "Revenant Flesh", 156), DoubleOrNothing.parse("JACKPOT! You just DOUBLED a Revenant Flesh x156!"));
        assertEquals(new Outcome(Kind.DELETED, "Enchanted Rotten Flesh", 1_000), DoubleOrNothing.parse("WOMP WOMP! You just DELETED a Enchanted Rotten Flesh x1,000!"));
    }

    @Test
    void theLineIsReadWhateverTheCaseAndWithAnArticleOrACounter() {
        assertEquals(Kind.DOUBLED, DoubleOrNothing.parse("jackpot! you just doubled an Enchanted Egg!").kind());
        assertEquals("Shredded Sinew", DoubleOrNothing.parse("JACKPOT! You just DOUBLED a Shredded Sinew! (2)").item(), "a counter from chat mods does not matter");
        assertEquals("Shredded Sinew", DoubleOrNothing.parse("  JACKPOT! You just DOUBLED a Shredded Sinew  ").item());
    }

    @Test
    void anyOtherLineIsNoOutcome() {
        assertNull(DoubleOrNothing.parse("CRAZY RARE DROP! (Shredded Sinew)"));
        assertNull(DoubleOrNothing.parse("RARE DROP! Enchanted Rotten Flesh (+156★ Magic Find)"));
        assertNull(DoubleOrNothing.parse("JACKPOT!"));
        assertNull(DoubleOrNothing.parse("WOMP WOMP! You just"));
        assertNull(DoubleOrNothing.parse(""));
        assertNull(DoubleOrNothing.parse(null));
    }

    // ---- names, amounts, helmet

    @Test
    void theSameItemIsTheSameWhateverTheSpelling() {
        assertTrue(DoubleOrNothing.sameItem("Shredded Sinew", "shredded sinew"));
        assertTrue(DoubleOrNothing.sameItem("Golden Ghoul Shards", "Golden Ghoul Shard"));
        assertTrue(DoubleOrNothing.sameItem("Enchanted Rotten Flesh", "Enchanted  Rotten Flesh"));
        assertFalse(DoubleOrNothing.sameItem("Shredded Sinew", "Rotten Flesh"));
        assertFalse(DoubleOrNothing.sameItem(null, "Shredded Sinew"));
        assertFalse(DoubleOrNothing.sameItem("", ""));
    }

    @Test
    void theAmountIsDoubledOnceWhateverLineNamesIt() {
        assertEquals(2, DoubleOrNothing.doubledAmount(1, 1), "a find without an amount becomes two");
        assertEquals(6, DoubleOrNothing.doubledAmount(3, 1));
        assertEquals(4, DoubleOrNothing.doubledAmount(1, 2), "the line states 2 before");
        assertEquals(4, DoubleOrNothing.doubledAmount(4, 2), "whoever already has the doubled amount (CHARM: received 4) is not doubled again");
        assertEquals(312, DoubleOrNothing.doubledAmount(1, 156));
        assertEquals(2, DoubleOrNothing.doubledAmount(0, 1));
    }

    @Test
    void theHelmetIsRecognisedByItsAbilityLine() {
        assertTrue(DoubleOrNothing.hasAbility(List.of("Ability: Double or Nothing", "While worn, items obtained from the following sources have a 50%")));
        assertTrue(DoubleOrNothing.hasAbility(List.of("", "ABILITY: DOUBLE OR NOTHING")));
        assertFalse(DoubleOrNothing.hasAbility(List.of("Ability: Mana Regeneration")));
        assertFalse(DoubleOrNothing.hasAbility(List.of()));
        assertFalse(DoubleOrNothing.hasAbility(null));
    }

    @Test
    void aHeadlineShowsTheAmountFromTwoOn() {
        assertEquals("Shredded Sinew", DoubleOrNothing.baseHeadline("Shredded Sinew", 1));
        assertEquals("3x Foul Flesh", DoubleOrNothing.baseHeadline("Foul Flesh", 3));
        assertEquals("Foul Flesh", DoubleOrNothing.baseHeadline("Foul Flesh", 0));
    }

    @Test
    void theTitlesAreTheWordsOfTheUserInTheirColours() {
        assertEquals("DELETED!!", DoubleOrNothing.DELETED_TITLE);
        assertEquals("DOUBLED!!!", DoubleOrNothing.DOUBLED_TITLE);
        assertEquals(0xFF5555, DoubleOrNothing.DELETED_RGB, "rot");
        assertEquals(0x55FF55, DoubleOrNothing.DOUBLED_RGB, "gruen");
    }

    @Test
    void theLineUnderDeletedShowsTheLostFindStruckThrough() {
        assertEquals("§7§mShredded Sinew", DoubleOrNothing.deletedSubtitle("Shredded Sinew", 1));
        assertEquals("§7§m3x Foul Flesh", DoubleOrNothing.deletedSubtitle("Foul Flesh", 3));
    }

    @Test
    void theLineUnderDoubledShowsTheDoubledAmountAndItsWorth() {
        assertEquals("§76x Foul Flesh §8(11.6m)", DoubleOrNothing.doubledSubtitle("Foul Flesh", 6, "11.6m"));
        assertEquals("§72x Shredded Sinew", DoubleOrNothing.doubledSubtitle("Shredded Sinew", 2, ""), "no brackets without a value");
        assertEquals("§72x Shredded Sinew", DoubleOrNothing.doubledSubtitle("Shredded Sinew", 2, null));
    }

    @Test
    void theAmountOfTheLastPictureIsDoubledOnceMore() {
        // User's screenshot: "VERY RARE DROP! (3x Foul Flesh)" and "JACKPOT! You just DOUBLED a Foul Flesh x3!" -> 6 items
        Outcome o = DoubleOrNothing.parse("JACKPOT! You just DOUBLED a Foul Flesh x3!");
        assertEquals(6, DoubleOrNothing.doubledAmount(3, o.amount()));
        // and "CRAZY RARE DROP! (Shredded Sinew)" with "JACKPOT! You just DOUBLED a Shredded Sinew!" -> 2 items
        assertEquals(2, DoubleOrNothing.doubledAmount(1, DoubleOrNothing.parse("JACKPOT! You just DOUBLED a Shredded Sinew!").amount()));
    }

    @Test
    void theHelmetIsAlsoRecognisedByItsName() {
        assertTrue(DoubleOrNothing.isHelmetName("High Class Archfiend Helmet"));
        assertTrue(DoubleOrNothing.isHelmetName("§6High Class Archfiend Helmet"));
        assertFalse(DoubleOrNothing.isHelmetName("Archfiend Dice"));
        assertFalse(DoubleOrNothing.isHelmetName("Diamond Helmet"));
        assertFalse(DoubleOrNothing.isHelmetName(null));
    }

    // ---- queue

    private static Queue<String> queue() {
        return new Queue<>(500L, 2_000L);
    }

    @Test
    void aDropWithoutAReasonToWaitGoesStraightOn() {
        Offered offered = queue().offer("sinew", "Shredded Sinew", NOW, false);
        assertEquals(State.PASS, offered.state());
        assertNull(offered.outcome());
    }

    @Test
    void aDropWaitsAndTheOutcomeAfterItDecidesIt() {
        Queue<String> q = queue();
        assertEquals(State.HELD, q.offer("sinew", "Shredded Sinew", NOW, true).state());
        assertFalse(q.isEmpty());
        Outcome deleted = new Outcome(Kind.DELETED, "Shredded Sinew", 1);
        Resolved<String> resolved = q.outcome(deleted, NOW + 50);
        assertEquals("sinew", resolved.value());
        assertEquals(deleted, resolved.outcome());
        assertTrue(q.isEmpty(), "decided, nothing waits any more");
        assertTrue(q.expire(NOW + 10_000).isEmpty(), "and nothing gets passed on again later");
    }

    @Test
    void anOutcomeBeforeTheDropWaitsForItAndDecidesIt() {
        Queue<String> q = queue();
        assertNull(q.outcome(new Outcome(Kind.DOUBLED, "Golden Ghoul Shard", 2), NOW));
        Offered offered = q.offer("shards", "Golden Ghoul Shards", NOW + 100, false);
        assertEquals(State.RESOLVED, offered.state());
        assertEquals(Kind.DOUBLED, offered.outcome().kind());
        // Once picked up, it is gone
        assertEquals(State.PASS, q.offer("shards2", "Golden Ghoul Shards", NOW + 200, false).state());
    }

    @Test
    void anOutcomeIsForgottenAfterItsMemoryTime() {
        Queue<String> q = queue();
        q.outcome(new Outcome(Kind.DELETED, "Shredded Sinew", 1), NOW);
        assertEquals(State.PASS, q.offer("sinew", "Shredded Sinew", NOW + 2_500, false).state(), "too late: a different find, the name alone is not enough");
    }

    @Test
    void aDropThatWaitedInVainGoesOnUnchanged() {
        Queue<String> q = queue();
        q.offer("sinew", "Shredded Sinew", NOW, true);
        assertTrue(q.expire(NOW + 499).isEmpty(), "not long enough yet");
        assertEquals(List.of("sinew"), q.expire(NOW + 500));
        assertTrue(q.isEmpty());
    }

    @Test
    void anOutcomeForAnotherItemDecidesNothing() {
        Queue<String> q = queue();
        q.offer("sinew", "Shredded Sinew", NOW, true);
        assertNull(q.outcome(new Outcome(Kind.DOUBLED, "Enchanted Rotten Flesh", 1), NOW + 10));
        assertFalse(q.isEmpty(), "the find keeps waiting");
    }

    @Test
    void twoDropsOfTheSameItemAreDecidedInTheOrderTheyCame() {
        Queue<String> q = queue();
        q.offer("first", "Shredded Sinew", NOW, true);
        q.offer("second", "Shredded Sinew", NOW + 10, true);
        assertEquals("first", q.outcome(new Outcome(Kind.DELETED, "Shredded Sinew", 1), NOW + 20).value());
        assertEquals("second", q.outcome(new Outcome(Kind.DOUBLED, "Shredded Sinew", 1), NOW + 30).value());
    }

    @Test
    void aWaitingDropCanBeAskedAboutAndEverythingCanBeCleared() {
        Queue<String> q = queue();
        q.offer("sinew", "Shredded Sinew", NOW, true);
        assertTrue(q.holds(v -> v.equals("sinew")));
        assertFalse(q.holds(v -> v.equals("other")));
        q.outcome(new Outcome(Kind.DOUBLED, "Revenant Flesh", 1), NOW);
        q.clear();
        assertTrue(q.isEmpty());
        assertEquals(State.PASS, q.offer("flesh", "Revenant Flesh", NOW + 10, false).state(), "remembered results are gone too");
    }
}
