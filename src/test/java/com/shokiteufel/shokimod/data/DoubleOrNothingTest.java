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
 * Double or Nothing (High Class Archfiend Helmet), Meldung des Users vom 5.12. mit Bildern: Die Zeilen der Tests sind die aus dem Chat auf den Bildern. Die Rare-Loot-Meldung meldete einen
 * geloeschten Fund trotzdem und einen verdoppelten nur mit der Menge eins.
 */
class DoubleOrNothingTest {

    private static final long NOW = 1_000_000L;

    // ---- Zeilen lesen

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
        assertEquals("Shredded Sinew", DoubleOrNothing.parse("JACKPOT! You just DOUBLED a Shredded Sinew! (2)").item(), "ein Zaehler von Chat-Mods stoert nicht");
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

    // ---- Namen, Mengen, Helm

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
        assertEquals(2, DoubleOrNothing.doubledAmount(1, 1), "ein Fund ohne Menge wird zwei");
        assertEquals(6, DoubleOrNothing.doubledAmount(3, 1));
        assertEquals(4, DoubleOrNothing.doubledAmount(1, 2), "die Zeile nennt 2 vorher");
        assertEquals(4, DoubleOrNothing.doubledAmount(4, 2), "wer schon die doppelte Menge hat (CHARM: received 4), wird nicht noch einmal verdoppelt");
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
        assertEquals("§72x Shredded Sinew", DoubleOrNothing.doubledSubtitle("Shredded Sinew", 2, ""), "ohne Wert keine Klammer");
        assertEquals("§72x Shredded Sinew", DoubleOrNothing.doubledSubtitle("Shredded Sinew", 2, null));
    }

    @Test
    void theAmountOfTheLastPictureIsDoubledOnceMore() {
        // Bild des Users: "VERY RARE DROP! (3x Foul Flesh)" und "JACKPOT! You just DOUBLED a Foul Flesh x3!" -> 6 Stueck
        Outcome o = DoubleOrNothing.parse("JACKPOT! You just DOUBLED a Foul Flesh x3!");
        assertEquals(6, DoubleOrNothing.doubledAmount(3, o.amount()));
        // und "CRAZY RARE DROP! (Shredded Sinew)" mit "JACKPOT! You just DOUBLED a Shredded Sinew!" -> 2 Stueck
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

    // ---- Warteschlange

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
        assertTrue(q.isEmpty(), "entschieden, nichts wartet mehr");
        assertTrue(q.expire(NOW + 10_000).isEmpty(), "und nichts geht spaeter noch einmal weiter");
    }

    @Test
    void anOutcomeBeforeTheDropWaitsForItAndDecidesIt() {
        Queue<String> q = queue();
        assertNull(q.outcome(new Outcome(Kind.DOUBLED, "Golden Ghoul Shard", 2), NOW));
        Offered offered = q.offer("shards", "Golden Ghoul Shards", NOW + 100, false);
        assertEquals(State.RESOLVED, offered.state());
        assertEquals(Kind.DOUBLED, offered.outcome().kind());
        // Einmal abgeholt, ist es weg
        assertEquals(State.PASS, q.offer("shards2", "Golden Ghoul Shards", NOW + 200, false).state());
    }

    @Test
    void anOutcomeIsForgottenAfterItsMemoryTime() {
        Queue<String> q = queue();
        q.outcome(new Outcome(Kind.DELETED, "Shredded Sinew", 1), NOW);
        assertEquals(State.PASS, q.offer("sinew", "Shredded Sinew", NOW + 2_500, false).state(), "zu spaet: ein anderer Fund, der Name allein genuegt nicht");
    }

    @Test
    void aDropThatWaitedInVainGoesOnUnchanged() {
        Queue<String> q = queue();
        q.offer("sinew", "Shredded Sinew", NOW, true);
        assertTrue(q.expire(NOW + 499).isEmpty(), "noch nicht lange genug");
        assertEquals(List.of("sinew"), q.expire(NOW + 500));
        assertTrue(q.isEmpty());
    }

    @Test
    void anOutcomeForAnotherItemDecidesNothing() {
        Queue<String> q = queue();
        q.offer("sinew", "Shredded Sinew", NOW, true);
        assertNull(q.outcome(new Outcome(Kind.DOUBLED, "Enchanted Rotten Flesh", 1), NOW + 10));
        assertFalse(q.isEmpty(), "der Fund wartet weiter");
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
        assertEquals(State.PASS, q.offer("flesh", "Revenant Flesh", NOW + 10, false).state(), "auch gemerkte Ergebnisse sind weg");
    }
}
