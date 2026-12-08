package com.shokiteufel.shokimod.handler;

import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Der Pet Luck Cake ist jetzt der Pet Growth Cake (2.14.3). */
class CakeReminderTest {

    @Test
    void theCakeIsReadFromTheYumLine() {
        assertEquals("Pet Growth", CakeReminder.cakeOf("Big Yum! You refresh +1☘ Pet Growth for 48 hours!"));
        assertEquals("Pet Growth", CakeReminder.cakeOf("Yum! You gain +1♣ Pet Luck for 48 hours!"), "unter dem heutigen Namen");
        assertEquals("Health", CakeReminder.cakeOf("Yum! You gain +10❤ Health for 48 hours!"));
        assertEquals("Magic Find", CakeReminder.cakeOf("Big Yum! You refresh +1✯️ Magic Find for 48 hours!"), "Zeichen aus zwei Teilen");
        assertNull(CakeReminder.cakeOf("Big Yum! You refresh +1☘ Pet Growth for 24 hours!"));
        assertNull(CakeReminder.cakeOf("[MVP+] Someone: Yum! You gain +1♣ Pet Luck for 48 hours!"));
        assertNull(CakeReminder.cakeOf(null));
    }

    @Test
    void aRememberedPetLuckCakeBecomesThePetGrowthCake() {
        Map<String, Long> cakes = new HashMap<>(Map.of("Pet Luck", 100L, "Health", 5L));
        assertTrue(CakeReminder.renameCakes(cakes));
        assertEquals(Map.of("Pet Growth", 100L, "Health", 5L), cakes);
        assertFalse(CakeReminder.renameCakes(cakes), "nichts mehr zu tun");
    }

    @Test
    void theLaterTimeWinsWhenBothAreRemembered() {
        Map<String, Long> cakes = new HashMap<>(Map.of("Pet Luck", 100L, "Pet Growth", 900L));
        assertTrue(CakeReminder.renameCakes(cakes));
        assertEquals(Map.of("Pet Growth", 900L), cakes);
        assertFalse(CakeReminder.renameCakes(null));
    }
}
