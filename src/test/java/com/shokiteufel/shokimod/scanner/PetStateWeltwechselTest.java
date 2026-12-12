package com.shokiteufel.shokimod.scanner;

import net.minecraft.network.chat.Component;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The pet across a world change: In the dungeon there is no pet widget in the tab list (Schiggy, 09.11.: "in the dungeon the pet you have
 * outside should be recognized"). It stays until another one is reported; a different profile forgets it.
 */
class PetStateWeltwechselTest {

    private static final String PROFIL_A = "833f3e3c-e6e3-43ca-89eb-043e37f80b07";
    private static final String PROFIL_B = "11111111-2222-3333-4444-555555555555";

    @BeforeEach
    void leer() {
        PetState.reset();
        PetState.profilGesehen("");
    }

    @AfterEach
    void aufraeumen() {
        PetState.reset();
    }

    private static void autopet(String zeile) {
        PetState.onChatMessage(Component.literal(zeile), zeile);
    }

    @Test
    void thePetStaysAcrossAWorldChange() {
        autopet("Autopet equipped your [Lvl 200] Golden Dragon! VIEW RULE");
        assertTrue(PetState.known());
        assertEquals(200, PetState.level());

        PetState.worldJoined();   // Island -> Dungeon

        assertTrue(PetState.known(), "in the dungeon the tab list knows no pet - it stays anyway");
        assertEquals(200, PetState.level());
        assertTrue(PetState.status().contains("Golden Dragon"));
    }

    @Test
    void aNewAutopetLineInTheDungeonReplacesTheRememberedPet() {
        autopet("Autopet equipped your [Lvl 200] Golden Dragon! VIEW RULE");
        PetState.worldJoined();
        autopet("Autopet equipped your [Lvl 100] Flying Fish! VIEW RULE");
        assertEquals(100, PetState.level());
        assertTrue(PetState.status().contains("Flying Fish"));
    }

    @Test
    void theSameProfileKeepsThePetAndAnotherOneForgetsIt() {
        PetState.onChatMessage(Component.literal("Profile ID: " + PROFIL_A), "Profile ID: " + PROFIL_A);
        autopet("Autopet equipped your [Lvl 200] Golden Dragon! VIEW RULE");

        PetState.worldJoined();
        PetState.onChatMessage(Component.literal("Profile ID: " + PROFIL_A), "Profile ID: " + PROFIL_A);
        assertTrue(PetState.known(), "same profile: the pet stays");

        PetState.worldJoined();
        PetState.onChatMessage(Component.literal("Profile ID: " + PROFIL_B), "Profile ID: " + PROFIL_B);
        assertFalse(PetState.known(), "a different profile has a different pet: forgotten");
    }

    @Test
    void theFirstProfileLineOfASessionForgetsNothing() {
        autopet("Autopet equipped your [Lvl 200] Golden Dragon! VIEW RULE");
        PetState.onChatMessage(Component.literal("Profile ID: " + PROFIL_A), "Profile ID: " + PROFIL_A);
        assertTrue(PetState.known(), "no profile remembered yet: no change");
    }
}
