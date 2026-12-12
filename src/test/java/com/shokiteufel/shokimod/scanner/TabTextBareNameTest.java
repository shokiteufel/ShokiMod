package com.shokiteufel.shokimod.scanner;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Entries of the tab list that show only their raw profile name (2.6.14: they ended up as "visitors" in the shopping list).
 */
class TabTextBareNameTest {

    @Test
    void anEntryWithoutDisplayNameShowsItsProfileName() {
        assertTrue(TabText.isBareProfileName(false, "mmo7fa864z", "mmo7fa864z"));
        // The scanner trims, Hypixel likes to write non-breaking spaces
        assertTrue(TabText.isBareProfileName(false, " mmo7fa864z ", "mmo7fa864z"));
    }

    @Test
    void anEntryWithADisplayNameIsNeverBare() {
        assertFalse(TabText.isBareProfileName(true, "Sam", "Sam"));
        assertFalse(TabText.isBareProfileName(true, "mmo7fa864z", "mmo7fa864z"));
    }

    @Test
    void textThatDiffersFromTheProfileNameIsARealLine() {
        // A widget that sets its text via the team (display name missing) does not get in the way
        assertFalse(TabText.isBareProfileName(false, " Sam", "mmo7fa864z"));
        assertFalse(TabText.isBareProfileName(false, "Visitors: (2)", "kelzcty991"));
    }

    @Test
    void missingValuesAreNotBare() {
        assertFalse(TabText.isBareProfileName(false, null, "abc"));
        assertFalse(TabText.isBareProfileName(false, "abc", null));
        assertFalse(TabText.isBareProfileName(false, "", ""));
    }
}
