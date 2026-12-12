package com.shokiteufel.shokimod.chat;

import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Chat (part 3) > Tab Complete: the entries of a page of {@code /friend list}, read from the click and hover of the component. */
class TabCompleteRostersTest {

    @BeforeEach
    @AfterEach
    void clean() {
        FriendRoster.INSTANCE.load(null, null);
        TabCompleteRosters.resetPageState();
    }

    private static MutableComponent entry(String shown, String hoverName, boolean bold) {
        return Component.literal(shown).withStyle(style -> style
                .withBold(bold)
                .withClickEvent(new ClickEvent.RunCommand("/viewprofile 11111111-1111-1111-1111-111111111111"))
                .withHoverEvent(new HoverEvent.ShowText(Component.literal("Click here to view " + hoverName + "'s profile"))));
    }

    @Test
    void everyEntryOfThePageIsReadFromItsClickAndItsHover() {
        Component page = Component.literal("-----\nFriends (Page 1 of 2)\n")
                .append(entry("[MVP+] Fred", "[MVP+] Fred", false))
                .append(Component.literal(" is in Skyblock\n"))
                .append(entry("Frida", "Frida", true))
                .append(Component.literal(" is offline\n"));
        assertTrue(TabCompleteRosters.readFriendList(page, false));
        assertEquals(List.of("Fred", "Frida"), FriendRoster.INSTANCE.friends());
        assertEquals(List.of("Frida"), FriendRoster.INSTANCE.bestFriends(), "written in bold means: best friend");
    }

    @Test
    void aRealPageWithTheArrowsInItsTitleIsRecognisedAndRead() {
        // The page the way Hypixel sends it (user's screenshot, 1.12.): title line with ">>", each entry with click and hover, up to 2.9.1 it was never read
        Component page = Component.literal("-----------------\n                  Friends (Page 1 of 4) >>\n")
                .append(entry("beamerboyy7", "beamerboyy7", false))
                .append(Component.literal(" is in SkyBlock - The Park\n"))
                .append(entry("[MVP+] Cobnick", "[MVP+] Cobnick", false))
                .append(Component.literal(" is in SkyBlock - Hub\n"))
                .append(entry("Bugzilla", "Bugzilla", false))
                .append(Component.literal(" is currently offline\n-----------------"));
        assertTrue(FriendRoster.isFriendListBlock(page.getString()), "the page counts as a list");
        assertTrue(FriendRoster.mightConcern(page.getString()));
        assertTrue(TabCompleteRosters.readFriendList(page, false));
        assertEquals(List.of("beamerboyy7", "Cobnick", "Bugzilla"), FriendRoster.INSTANCE.friends());
    }

    /** An entry as Hypixel sends it: colour codes in the text and in the hover, no formatting on the entry */
    private static MutableComponent rawEntry(String shown, String hoverText) {
        return Component.literal(shown).withStyle(style -> style
                .withClickEvent(new ClickEvent.RunCommand("/viewprofile 11111111-1111-1111-1111-111111111111"))
                .withHoverEvent(new HoverEvent.ShowText(Component.literal(hoverText))));
    }

    @Test
    void theNamesComeOutCleanWhenTheHoverTextCarriesColourCodes() {
        // The bug up to 2.9.1: from "§eClick here to view §7beamerboyy7§e's profile" the name became "7beamerboyy7e" - and "/p beam" never found it
        Component page = Component.literal("-----\nFriends (Page 1 of 4) >>\n")
                .append(rawEntry("§7beamerboyy7", "§eClick here to view §7beamerboyy7§e's profile"))
                .append(Component.literal(" §eis in SkyBlock - The Park\n"))
                .append(rawEntry("§b[MVP§c+§b] Cobnick", "§eClick here to view §b[MVP§c+§b] Cobnick§e's profile"))
                .append(Component.literal(" §eis in SkyBlock - Hub\n"));
        assertTrue(TabCompleteRosters.readFriendList(page, false));
        assertEquals(List.of("beamerboyy7", "Cobnick"), FriendRoster.INSTANCE.friends());
    }

    @Test
    void aBestFriendIsAlsoRecognisedByTheBoldCodeInTheText() {
        // SkyHanni: the first word of the text contains "§l"; the formatting of the entry can be empty
        Component page = Component.literal("")
                .append(rawEntry("§b§lFrida", "§eClick here to view §bFrida§e's profile"))
                .append(rawEntry("§7Fred", "§eClick here to view §7Fred§e's profile"));
        assertTrue(TabCompleteRosters.readFriendList(page, false));
        assertEquals(List.of("Frida", "Fred"), FriendRoster.INSTANCE.friends());
        assertEquals(List.of("Frida"), FriendRoster.INSTANCE.bestFriends());
    }

    @Test
    void theCodeForBoldOnlyCountsInTheFirstWord() {
        assertTrue(TabCompleteRosters.boldCodeInFirstWord(Component.literal("§b§l[MVP+] Frida")));
        assertTrue(TabCompleteRosters.boldCodeInFirstWord(Component.literal("§lFrida")));
        assertFalse(TabCompleteRosters.boldCodeInFirstWord(Component.literal("§7Fred is §lhere")), "a word further back is not the name");
        assertFalse(TabCompleteRosters.boldCodeInFirstWord(Component.literal("Fred")));
    }

    @Test
    void theClickWithoutTheSlashIsReadToo() {
        Component noSlash = Component.literal("Fred").withStyle(style -> style
                .withClickEvent(new ClickEvent.RunCommand("viewprofile 11111111-1111-1111-1111-111111111111"))
                .withHoverEvent(new HoverEvent.ShowText(Component.literal("Click here to view Fred's profile"))));
        assertTrue(TabCompleteRosters.readFriendList(noSlash, false));
        assertEquals(List.of("Fred"), FriendRoster.INSTANCE.friends());
    }

    @Test
    void theStatusLineSaysWhatHappenedToThePages() {
        TabCompleteRosters.resetPageState();
        assertTrue(TabCompleteRosters.pageStatus(0).contains("no page of /friend list seen"));
        // A line with "Friends (Page" that did not count as a title is named with its wording
        TabCompleteRosters.noteMissedTitle("-----\n  Something odd (Page 1 of 4) Friends\nFoo is in SkyBlock");
        assertTrue(TabCompleteRosters.pageStatus(0).contains("title line was not recognised: \"Something odd (Page 1 of 4) Friends\""));
        TabCompleteRosters.resetPageState();
        assertTrue(TabCompleteRosters.pageStatus(0).contains("no page of /friend list seen"), "zurueckgesetzt");
    }

    @Test
    void theBoldStyleOfAParentCarriesDownToItsParts() {
        MutableComponent inner = Component.literal("Bert").withStyle(style -> style
                .withClickEvent(new ClickEvent.RunCommand("/viewprofile 22222222-2222-2222-2222-222222222222"))
                .withHoverEvent(new HoverEvent.ShowText(Component.literal("Click here to view Bert's profile"))));
        Component page = Component.literal("").withStyle(style -> style.withBold(true)).append(inner);
        assertTrue(TabCompleteRosters.readFriendList(page, false));
        assertEquals(List.of("Bert"), FriendRoster.INSTANCE.bestFriends());
    }

    @Test
    void aPartWithoutTheProfileClickOrWithAnotherHoverIsLeftAlone() {
        Component noClick = Component.literal("Foo").withStyle(style -> style
                .withHoverEvent(new HoverEvent.ShowText(Component.literal("Click here to view Foo's profile"))));
        Component otherClick = Component.literal("Bar").withStyle(style -> style
                .withClickEvent(new ClickEvent.RunCommand("/msg Bar hi"))
                .withHoverEvent(new HoverEvent.ShowText(Component.literal("Click here to view Bar's profile"))));
        Component noName = Component.literal("Baz").withStyle(style -> style
                .withClickEvent(new ClickEvent.RunCommand("/viewprofile 33333333-3333-3333-3333-333333333333"))
                .withHoverEvent(new HoverEvent.ShowText(Component.literal("Something else"))));
        Component page = Component.literal("").append(noClick).append(otherClick).append(noName);
        assertFalse(TabCompleteRosters.readFriendList(page, false));
        assertTrue(FriendRoster.INSTANCE.friends().isEmpty());
    }

    @Test
    void readingThePageAgainChangesNothing() {
        Component page = Component.literal("").append(entry("Fred", "Fred", false));
        assertTrue(TabCompleteRosters.readFriendList(page, false));
        assertFalse(TabCompleteRosters.readFriendList(page, false), "the same page again: nothing new, nothing to save");
    }
}
