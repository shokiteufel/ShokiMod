package com.shokiteufel.shokimod.render.hud;

import com.shokiteufel.shokimod.chat.PartyPanelLines.Entry;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.function.ToIntFunction;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

/** The menu of the party box: where it is placed (always entirely on the screen) and what it shows */
class PartyHudTest {

    @Test
    void theMenuStandsWhereTheClickWasIfThereIsRoom() {
        assertEquals(100, PartyHud.fit(100.4, 60, 400));
        assertEquals(100, PartyHud.fit(99.6, 60, 400), "gerundet");
    }

    @Test
    void theMenuIsPushedBackOntoTheScreenAtTheRightAndBottomEdge() {
        assertEquals(340, PartyHud.fit(390, 60, 400), "right: moved back far enough that it ends where the screen ends");
        assertEquals(0, PartyHud.fit(-5, 60, 400), "never past the left edge");
    }

    @Test
    void aMenuLargerThanTheScreenStartsAtTheEdge() {
        assertEquals(0, PartyHud.fit(50, 500, 400));
    }

    @Test
    void theMenuHasTheNameAsTitleAndOneRowPerAction() {
        // Heading + three lines for a member who is already a friend; heading + two for yourself (Open PV, Leave Party)
        assertEquals(4, PartyHud.menuPanel(new Entry("Alex", false, false), true, false, -1).rowCount());
        assertEquals(3, PartyHud.menuPanel(new Entry("Steve", true, false), true, false, -1).rowCount());
        assertEquals(3, PartyHud.menuPanel(new Entry("Me", false, true), true, false, -1).rowCount());
    }

    @Test
    void someoneWhoIsNoFriendYetGetsOneRowMoreForAddFriend() {
        assertEquals(5, PartyHud.menuPanel(new Entry("Alex", false, false), false, false, -1).rowCount());
        assertEquals(4, PartyHud.menuPanel(new Entry("Steve", true, false), false, false, -1).rowCount());
        assertEquals(3, PartyHud.menuPanel(new Entry("Me", false, true), false, false, -1).rowCount(), "never Add Friend for yourself - but always Leave Party");
    }

    @Test
    void whileYouLeadTheOthersGetOneRowMoreForTransfer() {
        assertEquals(5, PartyHud.menuPanel(new Entry("Alex", false, false), true, true, -1).rowCount(), "Ueberschrift + Kick, Transfer, PV, Trade");
        assertEquals(6, PartyHud.menuPanel(new Entry("Alex", false, false), false, true, -1).rowCount(), "and Add Friend");
        assertEquals(3, PartyHud.menuPanel(new Entry("Me", true, true), false, true, -1).rowCount(), "never Transfer for yourself");
    }

    private static final List<Entry> ENTRIES = List.of(new Entry("Steve", true, false), new Entry("Me", false, true), new Entry("Alex", false, false));

    @Test
    void withHeadsEveryNameGetsOneAndTheTitleDoesNot() {
        List<String> asked = new ArrayList<>();
        HudPanel panel = PartyHud.panel(ENTRIES, true, name -> {
            asked.add(name);
            return (graphics, x, y, size) -> {
            };
        });
        assertEquals(4, panel.rowCount());
        assertNull(panel.headAt(0), "the heading has no head");
        for (int row = 1; row <= 3; row++) assertNotNull(panel.headAt(row));
        assertEquals(List.of("Steve", "Me", "Alex"), asked, "one head per slot, in the order of the box");
    }

    @Test
    void withoutHeadsTheBoxIsAsItWasAndNoHeadIsEverLookedUp() {
        HudPanel panel = PartyHud.panel(ENTRIES, false, name -> {
            throw new AssertionError("without heads none is looked up: " + name);
        });
        assertEquals(4, panel.rowCount());
        for (int row = 0; row < 4; row++) assertNull(panel.headAt(row));
    }

    @Test
    void theHeadsMakeTheBoxTenPointsWiderButNotHigher() {
        // Six pixels per visible character, color codes without width; a long name so that it is wider than the heading
        ToIntFunction<String> font = text -> text.replaceAll("§.", "").length() * 6;
        List<Entry> longName = List.of(new Entry("Wolfgang_Amadeus", true, false));
        HudPanel with = PartyHud.panel(longName, true, name -> null);
        HudPanel without = PartyHud.panel(longName, false, name -> null);
        assertEquals(without.contentWidth(font) + 10, with.contentWidth(font), "eight pixels of head and two of spacing - without an image the space stays free too");
        assertEquals(without.height(), with.height(), "the line stays as tall as a text line");
    }
}
