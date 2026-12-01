package com.shokiteufel.shokimod.data;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Bis 2.9.1 las die Mod die Freunde aus {@code /friend list} mit den Buchstaben der Farbcodes davor und dahinter ("bThrowpoe" statt "Throwpo"). Solche Namen sind von richtigen nicht zu
 * unterscheiden; darum werden die gemerkten Freunde einmal geleert, und die Gilde (aus dem Klartext gelesen) bleibt.
 */
class ModConfigFriendNamesTest {

    private static ModConfig loaded(String json) {
        ModConfig c = ModConfig.GSON.fromJson(json, ModConfig.class);
        ModConfig.repairChatTab(c);
        return c;
    }

    @Test
    void anOldFileLosesItsFriendsOnceAndKeepsTheGuild() {
        ModConfig c = loaded("{\"chatTab\":{\"tabComplete\":{\"knownFriends\":[\"7beamerboyy7e\",\"Fred\"],\"knownBestFriends\":[\"bThrowpoe\"],\"knownGuildMembers\":[\"Gus\"]}}}");
        assertTrue(ModConfig.migrateFriendNames(c), "etwas wurde geleert: zu speichern");
        assertEquals(List.of(), c.chatTab.tabComplete.knownFriends);
        assertEquals(List.of(), c.chatTab.tabComplete.knownBestFriends);
        assertEquals(List.of("Gus"), c.chatTab.tabComplete.knownGuildMembers, "die Gilde wurde aus dem Klartext gelesen und bleibt");
        assertEquals(1, c.chatTab.tabComplete.friendNamesVersion);
    }

    @Test
    void aSecondRunChangesNothing() {
        ModConfig c = loaded("{\"chatTab\":{\"tabComplete\":{\"knownFriends\":[\"7beamerboyy7e\"]}}}");
        assertTrue(ModConfig.migrateFriendNames(c));
        // Dazwischen lernt die Mod neue, richtige Namen
        c.chatTab.tabComplete.knownFriends = new java.util.ArrayList<>(List.of("beamerboyy7"));
        assertFalse(ModConfig.migrateFriendNames(c), "ein zweiter Lauf leert nichts mehr");
        assertEquals(List.of("beamerboyy7"), c.chatTab.tabComplete.knownFriends);
    }

    @Test
    void aFileThatAlreadyHasTheMarkKeepsItsFriends() {
        ModConfig c = loaded("{\"chatTab\":{\"tabComplete\":{\"friendNamesVersion\":1,\"knownFriends\":[\"beamerboyy7\",\"Cobnick\"]}}}");
        assertFalse(ModConfig.migrateFriendNames(c));
        assertEquals(List.of("beamerboyy7", "Cobnick"), c.chatTab.tabComplete.knownFriends);
    }

    @Test
    void theMarkSurvivesSavingAndLoading() {
        ModConfig c = new ModConfig();
        c.chatTab.tabComplete.friendNamesVersion = 1;
        ModConfig again = ModConfig.GSON.fromJson(ModConfig.GSON.toJson(c), ModConfig.class);
        assertEquals(1, again.chatTab.tabComplete.friendNamesVersion);
    }

    @Test
    void aFreshConfigStartsWithoutTheMark() {
        // Eine neue Datei kennt die Marke nicht; beim ersten Laden wird sie gesetzt (es gibt dann nichts zu leeren, die Listen sind leer)
        ModConfig c = new ModConfig();
        assertEquals(0, c.chatTab.tabComplete.friendNamesVersion);
        assertTrue(ModConfig.migrateFriendNames(c));
        assertEquals(1, c.chatTab.tabComplete.friendNamesVersion);
    }

    @Test
    void aBrokenConfigIsLeftAlone() {
        assertFalse(ModConfig.migrateFriendNames(null));
        ModConfig noChat = new ModConfig();
        noChat.chatTab = null;
        assertFalse(ModConfig.migrateFriendNames(noChat));
        ModConfig noTab = new ModConfig();
        noTab.chatTab.tabComplete = null;
        assertFalse(ModConfig.migrateFriendNames(noTab));
    }
}
