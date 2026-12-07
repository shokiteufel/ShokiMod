package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.handler.PartyApiRoster.Plan;
import com.shokiteufel.shokimod.handler.PartyInfoApi.Role;
import com.shokiteufel.shokimod.handler.PartyInfoApi.State;

import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Party from Hypixel: aus UUID und Rolle (Mod API) und den Namen wird die Liste der Party - ohne Minecraft */
class PartyApiRosterTest {

    private static final UUID ME = UUID.fromString("00000000-0000-0000-0000-000000000001");
    private static final UUID ALEX = UUID.fromString("00000000-0000-0000-0000-000000000002");
    private static final UUID BOB = UUID.fromString("00000000-0000-0000-0000-000000000003");
    private static final UUID CARA = UUID.fromString("00000000-0000-0000-0000-000000000004");

    private static final Map<UUID, String> NAMES = Map.of(ALEX, "Alex", BOB, "bob", CARA, "Cara");
    private static final Function<UUID, String> ALL_KNOWN = NAMES::get;

    private static State party(Map<UUID, Role> members) {
        return new State(true, true, members);
    }

    @Test
    void withoutAnAnswerOrWithoutYourOwnUuidNothingIsReadyYet() {
        assertFalse(PartyApiRoster.plan(null, ME, "Me", ALL_KNOWN).ready());
        assertFalse(PartyApiRoster.plan(State.EMPTY, ME, "Me", ALL_KNOWN).ready());
        assertFalse(PartyApiRoster.plan(party(Map.of(ME, Role.LEADER, ALEX, Role.MEMBER)), null, "Me", ALL_KNOWN).ready(), "ohne die eigene UUID wuerde man sich selbst in die Liste setzen");
    }

    @Test
    void noPartyIsReadyAndEmpty() {
        Plan plan = PartyApiRoster.plan(new State(true, false, Map.of()), ME, "Me", ALL_KNOWN);
        assertTrue(plan.ready());
        assertFalse(plan.inParty());
        assertTrue(plan.others().isEmpty());
        assertNull(plan.leader());
    }

    @Test
    void youAreNeverInTheListOfOthersAndTheLeaderIsTheOtherOne() {
        Plan plan = PartyApiRoster.plan(party(Map.of(ME, Role.MEMBER, ALEX, Role.LEADER, BOB, Role.MEMBER)), ME, "Me", ALL_KNOWN);
        assertTrue(plan.ready());
        assertTrue(plan.inParty());
        assertEquals(List.of("Alex", "bob"), plan.others());
        assertEquals("Alex", plan.leader());
    }

    @Test
    void whenYouLeadTheLeaderIsYourOwnName() {
        Plan plan = PartyApiRoster.plan(party(Map.of(ME, Role.LEADER, ALEX, Role.MEMBER)), ME, "Me", ALL_KNOWN);
        assertEquals("Me", plan.leader());
        assertEquals(List.of("Alex"), plan.others());
    }

    @Test
    void moderatorsComeBeforeMembersThenByNameIgnoringCase() {
        Map<UUID, Role> roles = new HashMap<>();
        roles.put(ME, Role.MEMBER);
        roles.put(ALEX, Role.MEMBER);
        roles.put(BOB, Role.MOD);
        roles.put(CARA, Role.LEADER);
        Plan plan = PartyApiRoster.plan(party(roles), ME, "Me", ALL_KNOWN);
        assertEquals(List.of("Cara", "bob", "Alex"), plan.others(), "Leiter, Moderator, Mitglied");
        assertEquals("Cara", plan.leader());
    }

    @Test
    void notReadyUntilEveryNameIsKnownAndEveryOneIsAskedAtOnce() {
        List<UUID> asked = new java.util.ArrayList<>();
        Function<UUID, String> unknownBob = id -> {
            asked.add(id);
            return id.equals(BOB) ? null : NAMES.get(id);
        };
        Plan plan = PartyApiRoster.plan(party(Map.of(ME, Role.MEMBER, BOB, Role.MEMBER, ALEX, Role.LEADER, CARA, Role.MEMBER)), ME, "Me", unknownBob);
        assertFalse(plan.ready());
        assertEquals(3, asked.size(), "auch nach dem fehlenden Namen wird nach den anderen gefragt (damit die Anfragen zugleich laufen)");
    }

    @Test
    void aPartyOfJustYouIsReadyWithNoOthers() {
        Plan plan = PartyApiRoster.plan(party(Map.of(ME, Role.LEADER)), ME, "Me", ALL_KNOWN);
        assertTrue(plan.ready());
        assertTrue(plan.others().isEmpty());
    }
}
