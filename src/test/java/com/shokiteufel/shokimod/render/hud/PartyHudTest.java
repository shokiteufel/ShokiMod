package com.shokiteufel.shokimod.render.hud;

import com.shokiteufel.shokimod.chat.PartyPanelLines.Entry;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.function.ToIntFunction;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

/** Das Menue des Party-Kastens: wo es steht (immer ganz auf dem Bildschirm) und was es zeigt */
class PartyHudTest {

    @Test
    void theMenuStandsWhereTheClickWasIfThereIsRoom() {
        assertEquals(100, PartyHud.fit(100.4, 60, 400));
        assertEquals(100, PartyHud.fit(99.6, 60, 400), "gerundet");
    }

    @Test
    void theMenuIsPushedBackOntoTheScreenAtTheRightAndBottomEdge() {
        assertEquals(340, PartyHud.fit(390, 60, 400), "rechts: so weit zurueck, dass es endet, wo der Bildschirm endet");
        assertEquals(0, PartyHud.fit(-5, 60, 400), "nie vor den linken Rand");
    }

    @Test
    void aMenuLargerThanTheScreenStartsAtTheEdge() {
        assertEquals(0, PartyHud.fit(50, 500, 400));
    }

    @Test
    void theMenuHasTheNameAsTitleAndOneRowPerAction() {
        // Ueberschrift + drei Zeilen bei einem Mitglied, das schon Freund ist; Ueberschrift + zwei bei einem selbst (Open PV, Leave Party)
        assertEquals(4, PartyHud.menuPanel(new Entry("Alex", false, false), true, false, -1).rowCount());
        assertEquals(3, PartyHud.menuPanel(new Entry("Steve", true, false), true, false, -1).rowCount());
        assertEquals(3, PartyHud.menuPanel(new Entry("Me", false, true), true, false, -1).rowCount());
    }

    @Test
    void someoneWhoIsNoFriendYetGetsOneRowMoreForAddFriend() {
        assertEquals(5, PartyHud.menuPanel(new Entry("Alex", false, false), false, false, -1).rowCount());
        assertEquals(4, PartyHud.menuPanel(new Entry("Steve", true, false), false, false, -1).rowCount());
        assertEquals(3, PartyHud.menuPanel(new Entry("Me", false, true), false, false, -1).rowCount(), "bei einem selbst nie Add Friend - aber immer Leave Party");
    }

    @Test
    void whileYouLeadTheOthersGetOneRowMoreForTransfer() {
        assertEquals(5, PartyHud.menuPanel(new Entry("Alex", false, false), true, true, -1).rowCount(), "Ueberschrift + Kick, Transfer, PV, Trade");
        assertEquals(6, PartyHud.menuPanel(new Entry("Alex", false, false), false, true, -1).rowCount(), "und Add Friend");
        assertEquals(3, PartyHud.menuPanel(new Entry("Me", true, true), false, true, -1).rowCount(), "bei einem selbst nie Transfer");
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
        assertNull(panel.headAt(0), "die Ueberschrift hat keinen Kopf");
        for (int row = 1; row <= 3; row++) assertNotNull(panel.headAt(row));
        assertEquals(List.of("Steve", "Me", "Alex"), asked, "ein Kopf je Platz, in der Reihenfolge des Kastens");
    }

    @Test
    void withoutHeadsTheBoxIsAsItWasAndNoHeadIsEverLookedUp() {
        HudPanel panel = PartyHud.panel(ENTRIES, false, name -> {
            throw new AssertionError("ohne Koepfe wird keiner gesucht: " + name);
        });
        assertEquals(4, panel.rowCount());
        for (int row = 0; row < 4; row++) assertNull(panel.headAt(row));
    }

    @Test
    void theHeadsMakeTheBoxTenPointsWiderButNotHigher() {
        // Sechs Punkte je sichtbares Zeichen, Farbcodes ohne Breite; ein langer Name, damit er breiter ist als die Ueberschrift
        ToIntFunction<String> font = text -> text.replaceAll("§.", "").length() * 6;
        List<Entry> longName = List.of(new Entry("Wolfgang_Amadeus", true, false));
        HudPanel with = PartyHud.panel(longName, true, name -> null);
        HudPanel without = PartyHud.panel(longName, false, name -> null);
        assertEquals(without.contentWidth(font) + 10, with.contentWidth(font), "acht Punkte Kopf und zwei Abstand - auch ohne Bild bleibt der Platz frei");
        assertEquals(without.height(), with.height(), "die Zeile bleibt so hoch wie eine Textzeile");
    }
}
