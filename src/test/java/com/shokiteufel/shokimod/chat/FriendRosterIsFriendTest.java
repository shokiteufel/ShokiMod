package com.shokiteufel.shokimod.chat;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** "Add Friend" im Menue des Party-Kastens fragt die Freundesliste: Wer steht drauf? */
class FriendRosterIsFriendTest {

    @Test
    void aFriendIsFoundWhateverTheSpelling() {
        FriendRoster r = new FriendRoster();
        r.addFriend("Throwpo", false);
        assertTrue(r.isFriend("Throwpo"));
        assertTrue(r.isFriend("throwpo"));
        assertTrue(r.isFriend("THROWPO"));
    }

    @Test
    void aBestFriendIsAFriend() {
        FriendRoster r = new FriendRoster();
        r.addFriend("Throwpo", true);
        assertTrue(r.isFriend("Throwpo"));
    }

    @Test
    void someoneElseIsNoFriend() {
        FriendRoster r = new FriendRoster();
        r.addFriend("Throwpo", false);
        assertFalse(r.isFriend("Stranger"));
        assertFalse(r.isFriend("Throw"), "ein Name ist kein Teilwort");
    }

    @Test
    void aModThatKnowsNoFriendSaysNoToEveryone() {
        FriendRoster r = new FriendRoster();
        assertFalse(r.isFriend("Anyone"));
        assertFalse(r.isFriend(null));
    }

    @Test
    void theSavedListsAreUsed() {
        FriendRoster r = new FriendRoster();
        r.load(List.of("Alex"), List.of("Steve"));
        assertTrue(r.isFriend("alex"));
        assertTrue(r.isFriend("steve"));
        assertFalse(r.isFriend("Notch"));
    }

    @Test
    void aFriendWhoWasRemovedIsNoFriendAnymore() {
        FriendRoster r = new FriendRoster();
        r.onLine("You are now friends with [VIP] Second");
        assertTrue(r.isFriend("Second"));
        r.onLine("You removed [VIP] Second from your friends list!");
        assertFalse(r.isFriend("Second"));
    }
}
