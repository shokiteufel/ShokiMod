package com.shokiteufel.shokimod.chat;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Chat (part 3): the guild from {@code /guild list}, the friends from the messages and the list, and the name from a piece of chat. */
class GuildAndFriendRosterTest {

    private static final String LINE = "-----------------------------------------------------";

    // ---- PlayerNames ----

    @Test
    void theNameLosesRankBracketsAndMarks() {
        assertEquals("Throwpo", PlayerNames.clean("[MVP+] Throwpo"));
        assertEquals("Throwpo", PlayerNames.clean("Throwpo"));
        assertEquals("Name", PlayerNames.clean("[VIP] Name ●"));
        assertEquals("Name", PlayerNames.clean("  Name  "));
        assertEquals("", PlayerNames.clean(" ● "));
        assertEquals("", PlayerNames.clean(null));
        assertEquals("a_b1", PlayerNames.clean("[MVP++] a_b1"));
        assertTrue(PlayerNames.isName("Throwpo"));
        assertFalse(PlayerNames.isName("has spaces"));
        assertFalse(PlayerNames.isName("waytoolongtobeaname1"));
        assertFalse(PlayerNames.isName(""));
        assertFalse(PlayerNames.isName(null));
    }

    // ---- guild ----

    @Test
    void theGuildListIsTakenWhenTheSeparatorClosesIt() {
        GuildRoster g = new GuildRoster();
        boolean[] changed = new boolean[1];
        for (String line : List.of(LINE, "Guild Name: Foo", "-- Guild Master --", "[MVP+] Alice ●", "-- Member --", "[VIP] Bob ● Carl ●",
                "Total Members: 3")) {
            changed[0] |= g.onLine(line);
        }
        assertFalse(changed[0], "as long as the line is missing, the list does not count");
        assertTrue(g.members().isEmpty());
        assertTrue(g.onLine(LINE), "the line closes the list");
        assertEquals(List.of("Alice", "Bob", "Carl"), g.members());
    }

    @Test
    void anOnlineListEndingWithOfflineMembersIsDiscarded() {
        GuildRoster g = new GuildRoster();
        g.load(List.of("Kept1"));
        for (String line : List.of("Guild Name: Foo", "[MVP+] Alice ●", "Offline Members: 5", LINE)) g.onLine(line);
        assertEquals(List.of("Kept1"), g.members(), "incomplete: the old list stays");
    }

    @Test
    void theGuildLinesOutsideTheListAreIgnoredAndDoublesDropOut() {
        GuildRoster g = new GuildRoster();
        g.onLine("[MVP+] Stranger ●");
        for (String line : List.of("Guild Name: Foo", "[MVP+] Alice ●", "Alice ●", LINE)) g.onLine(line);
        assertEquals(List.of("Alice"), g.members());
        assertFalse(g.mightConcern("You sold Wheat"));
        assertTrue(g.mightConcern("Guild Name: Foo"));
    }

    @Test
    void severalGuildLinesInOneTextAreReadOneByOne() {
        GuildRoster g = new GuildRoster();
        assertTrue(g.onLine(LINE + "\nGuild Name: Foo\n[MVP+] Alice ● [VIP] Bob ●\n" + LINE));
        assertEquals(List.of("Alice", "Bob"), g.members());
    }

    // ---- friends ----

    @Test
    void addingAndRemovingFriendsFromTheMessages() {
        FriendRoster f = new FriendRoster();
        assertTrue(f.onLine("You are now friends with [MVP+] Throwpo"));
        assertEquals(List.of("Throwpo"), f.friends());
        assertTrue(f.onLine("[MVP+] Throwpo is now a best friend!"));
        assertEquals(List.of("Throwpo"), f.bestFriends());
        assertTrue(f.onLine("[MVP+] Throwpo is no longer a best friend!"));
        assertTrue(f.bestFriends().isEmpty());
        assertTrue(f.onLine("You removed [MVP+] Throwpo from your friends list!"));
        assertTrue(f.friends().isEmpty());
        assertFalse(f.onLine("You removed [MVP+] Throwpo from your friends list!"), "a second time changes nothing");
    }

    @Test
    void aBestFriendIsAlsoAFriend() {
        FriendRoster f = new FriendRoster();
        f.onLine("[MVP+] hannibal2 is now a best friend!");
        assertEquals(List.of("hannibal2"), f.friends());
        assertEquals(List.of("hannibal2"), f.bestFriends());
    }

    @Test
    void aPlayerCannotFakeAFriendMessageInTheirChatLine() {
        FriendRoster f = new FriendRoster();
        assertFalse(f.onLine("[MVP+] Foo: You are now friends with Bar"));
        assertFalse(f.onLine("[MVP+] Foo: Bar is now a best friend!"));
        assertFalse(f.onLine("[MVP+] Foo: You removed Bar from your friends list!"));
        assertTrue(f.friends().isEmpty());
    }

    @Test
    void theNameComesFromTheHoverOfAListEntry() {
        assertEquals("Throwpo", FriendRoster.nameFromHover("Click here to view [MVP+] Throwpo's profile"));
        assertEquals("Throwpo", FriendRoster.nameFromHover("[MVP+] Throwpo\nSome info\nClick here to view Throwpo's profile"));
        assertNull(FriendRoster.nameFromHover("Something else"));
        assertNull(FriendRoster.nameFromHover(null));
    }

    @Test
    void theHoverTextOfHypixelCarriesColourCodesAndTheNameStaysClean() {
        // This is how it looks on Hypixel (SkyHanni, FriendApi: REGEX-TEST "§eClick here to view §bThrowpo§e's profile"); up to 2.9.1 this became "bThrowpoe"
        assertEquals("Throwpo", FriendRoster.nameFromHover("\n§eClick here to view §bThrowpo§e's profile"));
        assertEquals("beamerboyy7", FriendRoster.nameFromHover("§eClick here to view §7beamerboyy7§e's profile"));
        assertEquals("Throwpo", FriendRoster.nameFromHover("§eClick here to view §b[MVP§c+§b] Throwpo§e's profile"));
    }

    @Test
    void colourCodesNeverEndUpInAName() {
        assertEquals("Throwpo", PlayerNames.clean("§b[MVP§c+§b] Throwpo"));
        assertEquals("beamerboyy7", PlayerNames.clean("§7beamerboyy7§e"));
        assertEquals("Name", PlayerNames.clean("§a§lName"));
        assertEquals("", PlayerNames.clean("§7 ● "));
    }

    @Test
    void onlyAPageOfTheFriendListCountsAsAList() {
        assertTrue(FriendRoster.isFriendListBlock("-----------\nFriends (Page 1 of 4)\n \n[MVP+] Foo is in Skyblock"));
        assertTrue(FriendRoster.isFriendListBlock("Friends"));
        assertFalse(FriendRoster.isFriendListBlock("[MVP+] Foo: Friends (Page 1 of 4)"), "a player's chat is not a list");
        assertFalse(FriendRoster.isFriendListBlock("Foo: Friends"));
        assertFalse(FriendRoster.isFriendListBlock("My Friends are great"));
        assertFalse(FriendRoster.isFriendListBlock(null));
    }

    @Test
    void theTitleLineWithTheArrowsOfARealPageCounts() {
        // This is how the line looks on Hypixel (user's screenshot, 1.12.): first page with ">>", pages in the middle with both, the last with "<<"
        assertTrue(FriendRoster.isFriendListBlock("-----------------\n                  Friends (Page 1 of 4) >>\nbeamerboyy7 is in SkyBlock - The Park\n-----------------"));
        assertTrue(FriendRoster.isFriendListBlock("-----\n<< Friends (Page 2 of 4) >>\nCobnick is in SkyBlock - Hub"));
        assertTrue(FriendRoster.isFriendListBlock("-----\n<< Friends (Page 4 of 4)\nBugzilla is currently offline"));
        assertTrue(FriendRoster.isFriendListBlock("Friends (Page 1 of 1)  >>  "), "space around it does not matter");
    }

    @Test
    void theArrowsMayBeTheSingleCharacters() {
        assertTrue(FriendRoster.isFriendListBlock("Friends (Page 1 of 4) \u00bb"));
        assertTrue(FriendRoster.isFriendListBlock("\u00ab Friends (Page 2 of 4) \u00bb"));
    }

    @Test
    void theListOfBestFriendsIsAListToo() {
        assertTrue(FriendRoster.isFriendListBlock("-----\n<< Best Friends (Page 1 of 2) >>\nFred is in SkyBlock - Hub"));
        assertTrue(FriendRoster.isFriendListBlock("Best Friends (Page 1 of 1)"));
    }

    @Test
    void aLineOfAPlayerStaysNoListWhateverIsAroundIt() {
        assertFalse(FriendRoster.isFriendListBlock("[MVP+] Foo: Friends (Page 1 of 4) >>"));
        assertFalse(FriendRoster.isFriendListBlock("[MVP+] Foo: << Friends (Page 2 of 4) >>"));
        assertFalse(FriendRoster.isFriendListBlock("Foo >> Friends"), "a letter in front");
        assertFalse(FriendRoster.isFriendListBlock("5 Friends (Page 1 of 4)"), "a digit in front");
        assertFalse(FriendRoster.isFriendListBlock("Friends (Page 1 of 4) are great >>"), "text after it");
        assertFalse(FriendRoster.isFriendListBlock("Friends are great >>"));
    }

    @Test
    void addFriendWithTheBestFlagSetsAndClearsIt() {
        FriendRoster f = new FriendRoster();
        assertTrue(f.addFriend("Fred", true));
        assertEquals(List.of("Fred"), f.bestFriends());
        assertFalse(f.addFriend("Fred", true), "no change");
        assertTrue(f.addFriend("Fred", false));
        assertTrue(f.bestFriends().isEmpty());
        assertEquals(List.of("Fred"), f.friends());
        assertFalse(f.addFriend("not a name", false));
    }

    @Test
    void theSavedListsAreLoadedAndOnlyNamesSurvive() {
        FriendRoster f = new FriendRoster();
        f.load(List.of("Fred", "bad name", "Frida"), List.of("Frida", "Bert", "also bad"));
        assertEquals(List.of("Fred", "Frida", "Bert"), f.friends(), "a best friend is also a friend");
        assertEquals(List.of("Frida", "Bert"), f.bestFriends());
        f.load(null, null);
        assertTrue(f.friends().isEmpty());
    }

    @Test
    void theCheapLook() {
        assertTrue(FriendRoster.mightConcern("You are now friends with Foo"));
        assertTrue(FriendRoster.mightConcern("Friends (Page 1 of 2)"));
        assertFalse(FriendRoster.mightConcern("You sold Wheat"));
    }
}
