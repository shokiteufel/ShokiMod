package com.shokiteufel.shokimod.util;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Which signs are number signs: the two from the user's pictures (auction, Bazaar), short form, search signs, name sign, ordinary signs. */
class SignInputRulesTest {

    private static final String ARROWS = "^^^^^^^^^^^^^^^";

    private static String[] sign(String typed, String marker, String third, String fourth) {
        return new String[]{typed, marker, third, fourth};
    }

    @Test
    void theAuctionStartingBidSignIsANumberSign() {
        String[] lines = sign("434234324", ARROWS, "Your auction", "starting bid");
        assertTrue(SignInputRules.isNumberSign(lines));
        assertFalse(SignInputRules.isPriceSign(lines), "a bid is a whole number");
    }

    @Test
    void theBazaarPriceSignIsANumberSignAndAPriceSign() {
        String[] lines = sign("45656445465", ARROWS, "Enter price", "per unit");
        assertTrue(SignInputRules.isNumberSign(lines));
        assertTrue(SignInputRules.isPriceSign(lines));
    }

    @Test
    void anAmountSignIsANumberSignButNoPriceSign() {
        String[] lines = sign("64", ARROWS, "Enter amount", "to order");
        assertTrue(SignInputRules.isNumberSign(lines));
        assertFalse(SignInputRules.isPriceSign(lines));
    }

    @Test
    void theShortArrowFormCountsToo() {
        assertTrue(SignInputRules.isNumberSign(sign("", "^^^^^^", "Enter amount", "")));
        assertEquals(6, SignInputRules.ALT_INPUT_MARKER.length());
        assertEquals(15, SignInputRules.INPUT_MARKER.length());
    }

    @Test
    void searchSignsAreNoNumberSigns() {
        assertFalse(SignInputRules.isNumberSign(sign("", ARROWS, "Enter your", "search query")));
        assertFalse(SignInputRules.isNumberSign(sign("", ARROWS, "Enter search query", "")), "the third line decides: whether it ends in query");
        assertTrue(SignInputRules.isNumberSign(sign("", ARROWS, "Enter price", "query")), "only the third line counts, not the fourth");
        assertFalse(SignInputRules.isNumberSign(sign("", "^^^^^^", "Enter your", "")));
        assertFalse(SignInputRules.isNumberSign(sign("", ARROWS, "Type your", "recipe")));
    }

    @Test
    void theNameSignIsNoNumberSign() {
        assertFalse(SignInputRules.isNumberSign(sign("", ARROWS, "Enter name", "")));
    }

    @Test
    void anOrdinarySignOrBrokenInputIsNoNumberSign() {
        assertFalse(SignInputRules.isNumberSign(sign("Hello", "", "", "")));
        assertFalse(SignInputRules.isNumberSign(sign("5", "^^^", "Enter price", "per unit")), "a different number of arrows");
        assertFalse(SignInputRules.isNumberSign(new String[]{"5", ARROWS, "Enter price"}), "too few lines");
        assertFalse(SignInputRules.isNumberSign(new String[]{"5", null, "Enter price", "per unit"}));
        assertFalse(SignInputRules.isNumberSign(new String[]{"5", ARROWS, null, "per unit"}));
        assertFalse(SignInputRules.isNumberSign(null));
        assertFalse(SignInputRules.isPriceSign(null));
        assertFalse(SignInputRules.isPriceSign(new String[]{"5", ARROWS}));
    }
}
