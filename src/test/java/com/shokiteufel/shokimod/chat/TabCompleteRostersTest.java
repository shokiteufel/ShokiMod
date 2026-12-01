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

/** Chat (Teil 3) > Tab Complete: die Eintraege einer Seite von {@code /friend list}, gelesen aus Klick und Hover der Komponente. */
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
        assertEquals(List.of("Frida"), FriendRoster.INSTANCE.bestFriends(), "fett geschrieben heisst: bester Freund");
    }

    @Test
    void aRealPageWithTheArrowsInItsTitleIsRecognisedAndRead() {
        // Die Seite so, wie Hypixel sie schickt (Bild des Users, 1.12.): Titelzeile mit ">>", jeder Eintrag mit Klick und Hover, bis 2.9.1 wurde sie nie gelesen
        Component page = Component.literal("-----------------\n                  Friends (Page 1 of 4) >>\n")
                .append(entry("beamerboyy7", "beamerboyy7", false))
                .append(Component.literal(" is in SkyBlock - The Park\n"))
                .append(entry("[MVP+] Cobnick", "[MVP+] Cobnick", false))
                .append(Component.literal(" is in SkyBlock - Hub\n"))
                .append(entry("Bugzilla", "Bugzilla", false))
                .append(Component.literal(" is currently offline\n-----------------"));
        assertTrue(FriendRoster.isFriendListBlock(page.getString()), "die Seite gilt als Liste");
        assertTrue(FriendRoster.mightConcern(page.getString()));
        assertTrue(TabCompleteRosters.readFriendList(page, false));
        assertEquals(List.of("beamerboyy7", "Cobnick", "Bugzilla"), FriendRoster.INSTANCE.friends());
    }

    /** Ein Eintrag, wie Hypixel ihn schickt: Farbcodes im Text und im Hover, keine Formatierung am Eintrag */
    private static MutableComponent rawEntry(String shown, String hoverText) {
        return Component.literal(shown).withStyle(style -> style
                .withClickEvent(new ClickEvent.RunCommand("/viewprofile 11111111-1111-1111-1111-111111111111"))
                .withHoverEvent(new HoverEvent.ShowText(Component.literal(hoverText))));
    }

    @Test
    void theNamesComeOutCleanWhenTheHoverTextCarriesColourCodes() {
        // Der Fehler bis 2.9.1: Aus "§eClick here to view §7beamerboyy7§e's profile" wurde der Name "7beamerboyy7e" - und "/p beam" fand ihn nie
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
        // SkyHanni: das erste Wort des Textes enthaelt "§l"; die Formatierung des Eintrags kann leer sein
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
        assertFalse(TabCompleteRosters.boldCodeInFirstWord(Component.literal("§7Fred is §lhere")), "ein Wort weiter hinten ist nicht der Name");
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
        // Eine Zeile mit "Friends (Page", die nicht als Titel galt, wird mit ihrem Wortlaut genannt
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
        assertFalse(TabCompleteRosters.readFriendList(page, false), "dieselbe Seite noch einmal: nichts Neues, nichts zu speichern");
    }
}
