package com.shokiteufel.shokimod.chat;

import com.shokiteufel.shokimod.chat.PartyActions.Action;
import com.shokiteufel.shokimod.chat.PartyPanelLines.Entry;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Kick by role: "Player Kick" is only there if according to Hypixel you are leader or moderator; otherwise the menu stays as it was */
class PartyActionsKickTest {

    @Test
    void withoutKickTheMenuOfAMemberLeavesOutPlayerKickAndKeepsTheRest() {
        assertEquals(List.of(Action.OPEN_PV, Action.TRADE), PartyActions.actionsFor(new Entry("Alex", false, false), true, false, false));
        assertEquals(List.of(Action.OPEN_PV, Action.TRADE, Action.ADD_FRIEND), PartyActions.actionsFor(new Entry("Alex", false, false), false, false, false));
    }

    @Test
    void transferIsUntouchedByKick() {
        assertEquals(List.of(Action.TRANSFER, Action.OPEN_PV, Action.TRADE), PartyActions.actionsFor(new Entry("Alex", false, false), true, true, false));
    }

    @Test
    void withKickTheMenuIsTheOldOneAndTheOldOverloadAgrees() {
        Entry alex = new Entry("Alex", false, false);
        assertEquals(List.of(Action.KICK, Action.OPEN_PV, Action.TRADE), PartyActions.actionsFor(alex, true, false, true));
        assertEquals(PartyActions.actionsFor(alex, true, false), PartyActions.actionsFor(alex, true, false, true));
        assertEquals(PartyActions.actionsFor(alex, false, true), PartyActions.actionsFor(alex, false, true, true));
    }

    @Test
    void theLeaderAndYourselfNeverGetKickWhateverTheFlagSays() {
        for (boolean kick : new boolean[] {true, false}) {
            assertEquals(List.of(Action.OPEN_PV, Action.TRADE), PartyActions.actionsFor(new Entry("Steve", true, false), true, false, kick));
            assertEquals(List.of(Action.OPEN_PV, Action.LEAVE), PartyActions.actionsFor(new Entry("Me", false, true), true, false, kick));
        }
    }

    @Test
    void noEntryStillMeansNoRows() {
        assertEquals(List.of(), PartyActions.actionsFor(null, false, false, false));
    }
}
