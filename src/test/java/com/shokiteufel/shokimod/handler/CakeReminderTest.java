package com.shokiteufel.shokimod.handler;

import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The Pet Luck Cake is now the Pet Growth Cake (2.14.3). */
class CakeReminderTest {

    @Test
    void theCakeIsReadFromTheYumLine() {
        assertEquals("Pet Growth", CakeReminder.cakeOf("Big Yum! You refresh +1☘ Pet Growth for 48 hours!"));
        assertEquals("Pet Growth", CakeReminder.cakeOf("Yum! You gain +1♣ Pet Luck for 48 hours!"), "under today's name");
        assertEquals("Health", CakeReminder.cakeOf("Yum! You gain +10❤ Health for 48 hours!"));
        assertEquals("Magic Find", CakeReminder.cakeOf("Big Yum! You refresh +1✯️ Magic Find for 48 hours!"), "a character made of two parts");
        assertNull(CakeReminder.cakeOf("Big Yum! You refresh +1☘ Pet Growth for 24 hours!"));
        assertNull(CakeReminder.cakeOf("[MVP+] Someone: Yum! You gain +1♣ Pet Luck for 48 hours!"));
        assertNull(CakeReminder.cakeOf(null));
    }

    @Test
    void aRememberedPetLuckCakeBecomesThePetGrowthCake() {
        Map<String, Long> cakes = new HashMap<>(Map.of("Pet Luck", 100L, "Health", 5L));
        assertTrue(CakeReminder.renameCakes(cakes));
        assertEquals(Map.of("Pet Growth", 100L, "Health", 5L), cakes);
        assertFalse(CakeReminder.renameCakes(cakes), "nothing left to do");
    }

    @Test
    void withSkipFerocityCakeOneMissingCakeIsComplete() {
        assertTrue(CakeReminder.allActive(20, 20, false, false));
        assertFalse(CakeReminder.allActive(19, 20, false, false));
        assertTrue(CakeReminder.allActive(19, 20, true, false), "19/20 without the Ferocity cake");
        assertTrue(CakeReminder.allActive(20, 20, true, true));
        assertFalse(CakeReminder.allActive(18, 20, true, false));
        assertFalse(CakeReminder.allActive(19, 20, true, true), "Ferocity is on, so the missing one is another cake");
    }

    @Test
    void theFerocityCakeIsToldByItsHead() {
        String json = "{\"textures\":{\"SKIN\":{\"url\":\"http://textures.minecraft.net/texture/" + FerocityCake.TEXTURE + "\"}}}";
        assertTrue(FerocityCake.isFerocityCake(java.util.Base64.getEncoder().encodeToString(json.getBytes())));
        String other = json.replace(FerocityCake.TEXTURE, "50f144fd4d7c89e03f35d7efe41d39783968235916a009e4d0f882ec2c8e6eb7");
        assertFalse(FerocityCake.isFerocityCake(java.util.Base64.getEncoder().encodeToString(other.getBytes())));
        assertFalse(FerocityCake.isFerocityCake("not base64 !"));
        assertFalse(FerocityCake.isFerocityCake(null));
    }

    @Test
    void theLaterTimeWinsWhenBothAreRemembered() {
        Map<String, Long> cakes = new HashMap<>(Map.of("Pet Luck", 100L, "Pet Growth", 900L));
        assertTrue(CakeReminder.renameCakes(cakes));
        assertEquals(Map.of("Pet Growth", 900L), cakes);
        assertFalse(CakeReminder.renameCakes(null));
    }
}
