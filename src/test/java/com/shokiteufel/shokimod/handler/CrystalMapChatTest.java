package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.handler.CrystalMap.ChatOutcome;
import com.shokiteufel.shokimod.util.CrystalPlaces.Place;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Mining > Map (30.11.2026), version 2: coordinates from chat (remember right away or ask) and /shoki sharechwaypoints (short lines into party chat, spaced apart).
 */
class CrystalMapChatTest {

    @BeforeEach
    void freshState() {
        ModConfig.INSTANCE = new ModConfig();
        CrystalMap.forgetForTests();
    }

    @AfterEach
    void restore() {
        CrystalMap.forgetForTests();
    }

    // ------------------------------------------------------------------ coordinates from chat

    @Test
    void aMessageThatNamesThePlaceMarksItAtOnce() {
        assertEquals(ChatOutcome.ADDED, CrystalMap.fromChat("Party > [MVP+] Someone: Jungle Temple: 500, 70, 400"));
        assertEquals(List.of(Place.JUNGLE_TEMPLE), CrystalMap.found());
        CrystalMap.Found f = CrystalMap.snapshot()[0];
        assertEquals(500, f.x);
        assertEquals(70, f.y);
        assertEquals(400, f.z);
        assertEquals(false, f.verified, "from chat: not confirmed at your own position");
    }

    @Test
    void aPlaceThatIsAlreadyMarkedIsNeverMovedByAMessage() {
        CrystalMap.add(Place.JUNGLE_TEMPLE, 300, 70, 300, true);
        assertEquals(ChatOutcome.NOTHING, CrystalMap.fromChat("[VIP] Someone: Jungle Temple: 500, 70, 400"));
        assertEquals(300, CrystalMap.snapshot()[0].x);
    }

    @Test
    void aMessageWithOnlyNumbersAsksWhatItIs() {
        assertEquals(ChatOutcome.MENU, CrystalMap.fromChat("[VIP] Someone: x: 500, y: 70, z: 400"));
        assertEquals(0, CrystalMap.snapshot().length, "nothing is remembered until the click");
    }

    @Test
    void theQuestionIsSilentWhenEveryPlaceIsMarkedAlready() {
        // The real places first: a named place nearby takes an "Unknown" with it (as in Skyblocker), so that comes last
        for (Place place : Place.values()) if (place.real()) CrystalMap.add(place, 300, 70, 300, false);
        CrystalMap.add(Place.UNKNOWN, 300, 70, 300, false);
        assertEquals(ChatOutcome.NOTHING, CrystalMap.fromChat("[VIP] Someone: 500, 70, 400"));
    }

    @Test
    void numbersOutsideTheHollowsAndOtherLinesDoNothing() {
        assertEquals(ChatOutcome.NOTHING, CrystalMap.fromChat("[VIP] Someone: Jungle Temple: 100, 70, 100"));
        assertEquals(ChatOutcome.NOTHING, CrystalMap.fromChat("[VIP] Someone: hello"));
        assertEquals(ChatOutcome.NOTHING, CrystalMap.fromChat("[ShokiMod] Marked Jungle Temple at 500 70 400 (from chat)."));
        assertEquals(ChatOutcome.NOTHING, CrystalMap.fromChat(null));
        assertEquals(0, CrystalMap.snapshot().length);
    }

    @Test
    void theLineTheModWritesItselfMarksTheSamePlaceOnAnotherPlayersGame() {
        // Player A shares, player B reads (here the same code, once with an empty state)
        CrystalMap.add(Place.KHAZAD_DUM, 310, 120, 780, false);
        String line = CrystalMap.shareLines(null).get(0);
        CrystalMap.forgetForTests();
        assertEquals(ChatOutcome.ADDED, CrystalMap.fromChat("Party > [MVP+] A: " + line));
        CrystalMap.Found f = CrystalMap.snapshot()[0];
        assertEquals(Place.KHAZAD_DUM, f.place);
        assertEquals(310, f.x);
        assertEquals(120, f.y);
        assertEquals(780, f.z);
    }

    // ------------------------------------------------------------------ sharing

    @Test
    void oneShortLinePerMarkedPlaceInTheOrderOfTheList() {
        CrystalMap.add(Place.XALX, 300, 60, 300, false);
        CrystalMap.add(Place.JUNGLE_TEMPLE, 500, 70, 400, false);
        assertEquals(List.of("Jungle Temple: 500, 70, 400", "Xalx: 300, 60, 300"), CrystalMap.shareLines(null));
    }

    @Test
    void unknownIsNotShared() {
        CrystalMap.add(Place.UNKNOWN, 300, 60, 300, false);
        assertTrue(CrystalMap.shareLines(null).isEmpty(), "a place without a name tells nobody anything");
    }

    @Test
    void aSinglePlaceCanBeSharedByItself() {
        CrystalMap.add(Place.XALX, 300, 60, 300, false);
        CrystalMap.add(Place.JUNGLE_TEMPLE, 500, 70, 400, false);
        assertEquals(List.of("Xalx: 300, 60, 300"), CrystalMap.shareLines(Place.XALX));
        assertTrue(CrystalMap.shareLines(Place.ODAWA).isEmpty(), "a place that is not remembered gives no line");
    }

    @Test
    void theSuggestionsAreTheMarkedPlacesWithoutUnknown() {
        CrystalMap.add(Place.UNKNOWN, 300, 60, 300, false);
        CrystalMap.add(Place.JUNGLE_TEMPLE, 500, 70, 400, false);
        assertEquals(List.of("Jungle Temple"), CrystalMap.foundLabels());
    }

    @Test
    void theLinesGoOutOneAtATimeWithAGapBetween() {
        assertEquals(3, CrystalMap.enqueue(List.of("a", "b", "c")));
        assertEquals("a", CrystalMap.pollShare(), "the first one immediately");
        for (int i = 0; i < CrystalMap.SHARE_GAP_TICKS; i++) assertNull(CrystalMap.pollShare(), "Tick " + i + ": still spacing");
        assertEquals("b", CrystalMap.pollShare(), "the second one after the spacing");
        for (int i = 0; i < CrystalMap.SHARE_GAP_TICKS; i++) assertNull(CrystalMap.pollShare());
        assertEquals("c", CrystalMap.pollShare());
        assertNull(CrystalMap.pollShare(), "nothing more");
    }

    @Test
    void anEmptyQueueSendsNothing() {
        assertNull(CrystalMap.pollShare());
        assertEquals(0, CrystalMap.enqueue(List.of()));
        assertNull(CrystalMap.pollShare());
    }

    @Test
    void linesAddedLaterJoinTheQueueWithoutJumpingTheGap() {
        CrystalMap.enqueue(List.of("a"));
        assertEquals("a", CrystalMap.pollShare());
        CrystalMap.enqueue(List.of("b"));
        assertNull(CrystalMap.pollShare(), "the last line has just gone out: still spacing");
    }

    @Test
    void aNewLobbyDropsTheLinesThatWereStillWaiting() {
        CrystalMap.onLobby("mini12A");
        CrystalMap.enqueue(List.of("a", "b"));
        CrystalMap.onLobby("mini99Z");
        assertNull(CrystalMap.pollShare(), "they belonged to the old lobby");
    }

    @Test
    void theShareCommandQueuesTheLinesAndRefusesWhenThereIsNothing() {
        CrystalMap.commandShare("");
        assertNull(CrystalMap.pollShare(), "nothing remembered: nothing to send");
        CrystalMap.add(Place.XALX, 300, 60, 300, false);
        CrystalMap.add(Place.JUNGLE_TEMPLE, 500, 70, 400, false);
        CrystalMap.commandShare("");
        assertEquals("Jungle Temple: 500, 70, 400", CrystalMap.pollShare());
    }

    @Test
    void theShareCommandWithANameSendsOnlyThatPlace() {
        CrystalMap.add(Place.XALX, 300, 60, 300, false);
        CrystalMap.add(Place.JUNGLE_TEMPLE, 500, 70, 400, false);
        CrystalMap.commandShare("xalx");
        assertEquals("Xalx: 300, 60, 300", CrystalMap.pollShare());
        for (int i = 0; i < CrystalMap.SHARE_GAP_TICKS + 1; i++) assertNull(CrystalMap.pollShare(), "only one line");
    }

    @Test
    void theShareCommandRefusesAnUnknownNameAndAPlaceThatIsNotMarked() {
        CrystalMap.add(Place.XALX, 300, 60, 300, false);
        CrystalMap.commandShare("Crystal Nucleus");
        assertNull(CrystalMap.pollShare());
        CrystalMap.commandShare("Odawa");
        assertNull(CrystalMap.pollShare());
    }
}
