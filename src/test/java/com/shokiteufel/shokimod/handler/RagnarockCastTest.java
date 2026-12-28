package com.shokiteufel.shokimod.handler;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class RagnarockCastTest {
    @Test
    void countsTheCastAndTheBuff() {
        RagnarockCast.clear();
        RagnarockCast.read("1,500/1,500   CASTING IN 3s   300/300 Mana", 1_000);
        RagnarockCast.read("CASTING IN 3s", 1_500);
        assertEquals("Casting in 2.0s", RagnarockCast.shown(2_000).text());
        RagnarockCast.read("CASTING", 4_000);
        assertEquals("Ragnarock active 10.0s", RagnarockCast.shown(4_000).text());
        assertNull(RagnarockCast.shown(14_000));
    }

    @Test
    void damageCancelsIt() {
        RagnarockCast.clear();
        RagnarockCast.read("CANCELLED", 500);
        assertNull(RagnarockCast.shown(500), "nothing was being cast");
        RagnarockCast.read("CASTING IN 2s", 1_000);
        RagnarockCast.read("CANCELLED", 1_200);
        assertEquals("Ragnarock CANCELLED", RagnarockCast.shown(1_300).text());
        assertNull(RagnarockCast.shown(3_000));
    }
}
