package com.shokiteufel.shokimod.scanner;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * User report (19.11.): Since the new Personal Compactor the profit tracker counts the same coal twice - as Coal x835k and as
 * Enchanted Coal x4,441. The lines "COMPACT! You found an Enchanted Coal!" do NOT belong to the Compactor but to the Compact enchantment of the
 * pickaxe (small chance for the Enchanted form of the mined piece): a real find, one piece per line. The numbers are from his
 * latest.log of 19.11.
 */
class VerdichtungTest {

    private static final long S = 1_000_000_000L;

    @Test
    void readsTheLineOfTheEnchantment() {
        assertEquals("Enchanted Hard Stone", Verdichtung.lesen("COMPACT! You found an Enchanted Hard Stone!"));
        assertEquals("Enchanted Coal", Verdichtung.lesen("COMPACT! You found an Enchanted Coal!"));
        assertEquals("Enchanted Iron Ingot", Verdichtung.lesen("COMPACT! You found an Enchanted Iron Ingot!"));
        assertEquals("Enchanted Lapis Lazuli", Verdichtung.lesen("COMPACT! You found an Enchanted Lapis Lazuli!"));
    }

    @Test
    void readsItWithTheCounterAChatModAppends() {
        assertEquals("Enchanted Hard Stone", Verdichtung.lesen("COMPACT! You found an Enchanted Hard Stone! (2)"));
        assertEquals("Enchanted Hard Stone", Verdichtung.lesen("COMPACT! You found an Enchanted Hard Stone! (1828)"));
    }

    @Test
    void readsAnItemWithoutAnArticle() {
        assertEquals("Refined Mineral", Verdichtung.lesen("COMPACT! You found a Refined Mineral!"));
        assertEquals("Enchanted Coal", Verdichtung.lesen("COMPACT! You found Enchanted Coal!"));
    }

    @Test
    void otherLinesAreNoCompactLines() {
        assertNull(Verdichtung.lesen("You found an Enchanted Coal!"), "without a label");
        assertNull(Verdichtung.lesen("COMPACT!"));
        assertNull(Verdichtung.lesen("COMPACT! You found !"));
        assertNull(Verdichtung.lesen("RARE DROP! Hyperion (+500% Magic Find)"));
        assertNull(Verdichtung.lesen("[Sacks] +80,959 items, -33,888 items. (Last 30s.)"));
        assertNull(Verdichtung.lesen("Party > [MVP+] Anna: COMPACT! You found an Enchanted Coal!"), "lines of other channels have a prefix");
        assertNull(Verdichtung.lesen(""));
        assertNull(Verdichtung.lesen(null));
    }

    private static Verdichtung.Eintrag zeile(String id, long sekunden) {
        return new Verdichtung.Eintrag(List.of(id), sekunden * S);
    }

    /** Count without consuming: on a copy */
    private static int funde(List<Verdichtung.Eintrag> e, List<String> ids, long von, long bis) {
        return Verdichtung.nimmFunde(e == null ? null : new java.util.ArrayList<>(e), ids, von, bis, Integer.MAX_VALUE);
    }

    @Test
    void aLineBelongsToExactlyOneSackMessage() {
        // Two messages whose windows overlap at the seam: the line at 100 s is in both, but counts only once
        java.util.ArrayList<Verdichtung.Eintrag> e = new java.util.ArrayList<>(List.of(
                zeile("ENCHANTED_HARD_STONE", 90), zeile("ENCHANTED_HARD_STONE", 100), zeile("ENCHANTED_HARD_STONE", 120)));
        List<String> ids = List.of("ENCHANTED_HARD_STONE");
        int erste = Verdichtung.nimmFunde(e, ids, 65 * S, 103 * S, 50);     // Message at 95 s, window 30 s, 8 s before, 3 s after... up to 103 s
        int zweite = Verdichtung.nimmFunde(e, ids, 90 * S, 133 * S, 50);    // next message at 125 s: reaches back to 90 s
        assertEquals(2, erste, "the lines at 90 and 100 s");
        assertEquals(1, zweite, "only the one at 120 s: the other two are already counted");
        assertEquals(3, erste + zweite, "together exactly as many as there are lines");
    }

    @Test
    void moreLinesThanTheMessageHoldsStayForTheNextOne() {
        java.util.ArrayList<Verdichtung.Eintrag> e = new java.util.ArrayList<>(List.of(
                zeile("ENCHANTED_COAL", 80), zeile("ENCHANTED_COAL", 85), zeile("ENCHANTED_COAL", 90)));
        List<String> ids = List.of("ENCHANTED_COAL");
        assertEquals(2, Verdichtung.nimmFunde(e, ids, 70 * S, 103 * S, 2), "there cannot be more than the plus of the message");
        assertEquals(1, e.size(), "the third one stays");
        assertEquals(1, Verdichtung.nimmFunde(e, ids, 70 * S, 103 * S, 5));
        assertEquals(0, Verdichtung.nimmFunde(e, ids, 70 * S, 103 * S, 5), "nothing left");
        assertEquals(0, Verdichtung.nimmFunde(e, ids, 70 * S, 103 * S, 0));
    }

    @Test
    void linesOfAnotherItemAreNotUsedUp() {
        java.util.ArrayList<Verdichtung.Eintrag> e = new java.util.ArrayList<>(List.of(zeile("ENCHANTED_COAL", 85), zeile("ENCHANTED_HARD_STONE", 86)));
        assertEquals(1, Verdichtung.nimmFunde(e, List.of("ENCHANTED_COAL"), 70 * S, 103 * S, 5));
        assertEquals(1, e.size());
        assertEquals("ENCHANTED_HARD_STONE", e.get(0).ids().get(0));
    }

    @Test
    void countsOnePiecePerLineInTheWindow() {
        List<Verdichtung.Eintrag> e = List.of(zeile("ENCHANTED_HARD_STONE", 85), zeile("ENCHANTED_HARD_STONE", 90), zeile("ENCHANTED_HARD_STONE", 99),
                zeile("ENCHANTED_COAL", 91));
        assertEquals(3, funde(e, List.of("ENCHANTED_HARD_STONE"), 70 * S, 103 * S));
        assertEquals(1, funde(e, List.of("ENCHANTED_COAL"), 70 * S, 103 * S));
        assertEquals(4, funde(e, List.of("ENCHANTED_COAL", "ENCHANTED_HARD_STONE"), 70 * S, 103 * S), "a line counts only once, even with two matching IDs");
    }

    @Test
    void aLineOutsideTheWindowOrOfAnotherItemCountsNothing() {
        List<Verdichtung.Eintrag> e = List.of(zeile("ENCHANTED_COAL", 85));
        assertEquals(0, funde(e, List.of("ENCHANTED_COAL"), 90 * S, 103 * S), "the line came before the window");
        assertEquals(0, funde(e, List.of("ENCHANTED_COAL"), 60 * S, 80 * S), "the line came after the window");
        assertEquals(0, funde(e, List.of("ENCHANTED_HARD_STONE"), 70 * S, 103 * S), "a different kind");
        assertEquals(0, funde(e, List.of("COAL"), 70 * S, 103 * S), "the raw material is not a piece of the enchantment");
    }

    @Test
    void theEdgesOfTheWindowCount() {
        List<Verdichtung.Eintrag> e = List.of(zeile("ENCHANTED_COAL", 70));
        assertEquals(1, funde(e, List.of("ENCHANTED_COAL"), 70 * S, 103 * S));
        assertEquals(1, funde(e, List.of("ENCHANTED_COAL"), 40 * S, 70 * S));
    }

    @Test
    void emptyInputsCountNothing() {
        assertEquals(0, funde(List.of(), List.of("ENCHANTED_COAL"), 0, 100 * S));
        assertEquals(0, funde(null, List.of("ENCHANTED_COAL"), 0, 100 * S));
        assertEquals(0, funde(List.of(zeile("ENCHANTED_COAL", 1)), List.of(), 0, 100 * S));
        assertEquals(0, funde(List.of(zeile("ENCHANTED_COAL", 1)), null, 0, 100 * S));
    }

    private static List<Verdichtung.Entnommen> minus(Object... paare) {
        java.util.ArrayList<Verdichtung.Entnommen> aus = new java.util.ArrayList<>();
        for (int i = 0; i < paare.length; i += 2) aus.add(new Verdichtung.Entnommen((String) paare[i], (Integer) paare[i + 1]));
        return aus;
    }

    @Test
    void theRawItemsInTheMinusMakeTheEnchantedPiecesACompaction() {
        // From the log of 19.11., 21:07:56: +1,825 Enchanted Redstone without a COMPACT! line, 292,000 Redstone in the minus
        assertEquals(1825, Verdichtung.aus("Enchanted Redstone", 1825, 0, minus("Redstone", 292_000, "Coal", 32_000)));
        // 21:02:44: 191 Enchanted Coal and 75 Enchanted Hard Stone, Coal and Hard Stone in the minus
        assertEquals(191, Verdichtung.aus("Enchanted Coal", 191, 0, minus("Coal", 30_560, "Hard Stone", 37_696)));
        assertEquals(75, Verdichtung.aus("Enchanted Hard Stone", 75, 0, minus("Coal", 30_560, "Hard Stone", 37_696)));
    }

    @Test
    void theCompactFindsOfTheEnchantmentStayFinds() {
        // Of 75 Enchanted Hard Stone, 9 came as a COMPACT! line (enchantment, real find): 66 are compacted
        assertEquals(66, Verdichtung.aus("Enchanted Hard Stone", 75, 9, minus("Hard Stone", 38_016)));
        // If all came as a line, nothing is compacted
        assertEquals(0, Verdichtung.aus("Enchanted Iron", 3, 3, minus("Iron Ingot", 40_000)));
        // More lines than plus (window edge): never below zero
        assertEquals(0, Verdichtung.aus("Enchanted Iron", 3, 5, minus("Iron Ingot", 40_000)));
    }

    @Test
    void ingotsAndDustAreMatchedByTheirName() {
        assertEquals(4, Verdichtung.aus("Enchanted Iron", 4, 0, minus("Iron Ingot", 640)));
        assertEquals(3, Verdichtung.aus("Enchanted Gold", 3, 0, minus("Gold Ingot", 480)));
        assertEquals(1, Verdichtung.aus("Enchanted Redstone Dust", 1, 0, minus("Redstone", 160)));
        assertEquals(1, Verdichtung.aus("Enchanted Lapis Lazuli", 1, 0, minus("Lapis Lazuli", 160)));
    }

    @Test
    void withoutTheRawItemInTheMinusNothingIsACompaction() {
        assertEquals(0, Verdichtung.aus("Enchanted Coal", 3, 0, minus()), "no minus: a real find");
        assertEquals(0, Verdichtung.aus("Enchanted Coal", 3, 0, minus("Hard Stone", 40_000)), "a different raw material");
        assertEquals(0, Verdichtung.aus("Enchanted Coal", 3, 0, null));
        assertEquals(0, Verdichtung.aus("Coal", 835_000, 0, minus("Coal", 710_560)), "the raw material itself remains a find");
        assertEquals(0, Verdichtung.aus("Hyperion", 1, 0, minus("Coal", 710_560)));
        assertEquals(0, Verdichtung.aus("Enchanted Coal", 0, 0, minus("Coal", 710_560)));
    }

    @Test
    void aSmallMinusOnlyCoversWhatItCanHold() {
        // 100 Coal are enough for a few pieces at most: of ten Enchanted Coal only five count as compacted, the rest remains a find
        assertEquals(5, Verdichtung.aus("Enchanted Coal", 10, 0, minus("Coal", 100)));
    }

    @Test
    void theRawItemsOfTheCompactedPiecesComeOffTheTracker() {
        // 191 Enchanted Coal compacted; 30,560 Coal and 37,696 Hard Stone in the minus: only the Coal are deducted for the Enchanted Coal
        List<Verdichtung.Entnommen> entfernt = minus("Coal", 30_560, "Hard Stone", 37_696);
        int[] uebrig = {30_560, 37_696};
        List<Verdichtung.Entnommen> roh = Verdichtung.rohwareFuer("Enchanted Coal", 191, uebrig, entfernt);
        assertEquals(List.of(new Verdichtung.Entnommen("Coal", 30_560)), roh);
        assertEquals(0, uebrig[0], "the withdrawal is allocated");
        assertEquals(37_696, uebrig[1], "the other one stays untouched");
    }

    @Test
    void theRawItemsAreCappedByTheBiggestRecipe() {
        // If the player takes 100,000 Coal from the sack on the side, at most 3 times 576 are deducted for three compacted pieces
        int[] uebrig = {100_000};
        List<Verdichtung.Entnommen> roh = Verdichtung.rohwareFuer("Enchanted Coal", 3, uebrig, minus("Coal", 100_000));
        assertEquals(List.of(new Verdichtung.Entnommen("Coal", 1_728)), roh);
        assertEquals(100_000 - 1_728, uebrig[0]);
    }

    @Test
    void twoPiecesShareOneWithdrawalOnlyOnce() {
        // Enchanted Coal and a second entry of the same raw material: the withdrawal is not enough for both in full
        int[] uebrig = {1_000};
        List<Verdichtung.Entnommen> erster = Verdichtung.rohwareFuer("Enchanted Coal", 1, uebrig, minus("Coal", 1_000));
        List<Verdichtung.Entnommen> zweiter = Verdichtung.rohwareFuer("Enchanted Coal", 1, uebrig, minus("Coal", 1_000));
        assertEquals(576, erster.get(0).menge());
        assertEquals(424, zweiter.get(0).menge(), "only the rest");
        assertEquals(0, uebrig[0]);
    }

    @Test
    void nothingComesOffWithoutACompaction() {
        assertTrue(Verdichtung.rohwareFuer("Enchanted Coal", 0, new int[]{100}, minus("Coal", 100)).isEmpty());
        assertTrue(Verdichtung.rohwareFuer("Coal", 5, new int[]{100}, minus("Coal", 100)).isEmpty(), "the raw material itself");
        assertTrue(Verdichtung.rohwareFuer("Enchanted Coal", 5, new int[]{100}, minus("Hard Stone", 100)).isEmpty(), "a different raw material");
        assertTrue(Verdichtung.rohwareFuer("Enchanted Coal", 5, new int[]{0}, minus("Coal", 100)).isEmpty(), "already allocated");
        assertTrue(Verdichtung.rohwareFuer("Enchanted Coal", 5, new int[]{100, 5}, minus("Coal", 100)).isEmpty(), "the positions do not match up");
        assertTrue(Verdichtung.rohwareFuer("Enchanted Coal", 5, null, minus("Coal", 100)).isEmpty());
        assertTrue(Verdichtung.rohwareFuer(null, 5, new int[]{100}, minus("Coal", 100)).isEmpty());
    }

    @Test
    void namesMatchOnWholeWordsOnly() {
        assertTrue(Verdichtung.gehoert("Iron", "Iron Ingot"));
        assertTrue(Verdichtung.gehoert("Redstone Dust", "Redstone"));
        assertTrue(Verdichtung.gehoert("coal", "COAL"));
        assertFalse(Verdichtung.gehoert("Iron", "Ironwood Log"), "only whole words");
        assertFalse(Verdichtung.gehoert("Coal", "Hard Stone"));
        assertFalse(Verdichtung.gehoert("", "Coal"));
        assertFalse(Verdichtung.gehoert("Coal", null));
    }
}
