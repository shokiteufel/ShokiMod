package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.handler.PartyInfoApi.Result;
import com.shokiteufel.shokimod.handler.PartyInfoApi.Role;
import com.shokiteufel.shokimod.handler.PartyInfoApi.State;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Hypixels Mod API als Quelle fuer die Party (optional): wer kicken darf, die Rollen, der Takt der Fragen und der gemerkte Stand - ohne die Klassen der Mod API */
class PartyInfoApiTest {

    private static final UUID ME = UUID.fromString("00000000-0000-0000-0000-000000000001");
    private static final UUID OTHER = UUID.fromString("00000000-0000-0000-0000-000000000002");

    private ModConfig saved;

    @BeforeEach
    void setUp() {
        saved = ModConfig.INSTANCE;
        ModConfig.INSTANCE = new ModConfig();
        PartyInfoApi.reset();
    }

    @AfterEach
    void tearDown() {
        PartyInfoApi.reset();
        ModConfig.INSTANCE = saved;
    }

    private static State inParty(Map<UUID, Role> members) {
        return new State(true, true, members);
    }

    // ------------------------------------------------------------------ wer kicken darf

    @Test
    void aPlainMemberMayNotKick() {
        assertFalse(PartyInfoApi.kickAllowed(inParty(Map.of(ME, Role.MEMBER, OTHER, Role.LEADER)), ME));
    }

    @Test
    void theLeaderAndAModeratorMayKick() {
        assertTrue(PartyInfoApi.kickAllowed(inParty(Map.of(ME, Role.LEADER, OTHER, Role.MEMBER)), ME));
        assertTrue(PartyInfoApi.kickAllowed(inParty(Map.of(ME, Role.MOD, OTHER, Role.LEADER)), ME));
    }

    @Test
    void whenNothingIsKnownKickStaysLikeBefore() {
        assertTrue(PartyInfoApi.kickAllowed(null, ME), "kein Stand");
        assertTrue(PartyInfoApi.kickAllowed(State.EMPTY, ME), "noch keine Antwort von Hypixel");
        assertTrue(PartyInfoApi.kickAllowed(new State(true, false, Map.of()), ME), "keine Party");
        assertTrue(PartyInfoApi.kickAllowed(inParty(Map.of(OTHER, Role.LEADER)), ME), "die eigene UUID steht nicht darin");
        assertTrue(PartyInfoApi.kickAllowed(inParty(Map.of(ME, Role.MEMBER)), null), "die eigene UUID ist nicht bekannt");
    }

    @Test
    void withoutTheSwitchKickIsAlwaysAllowed() {
        PartyInfoApi.update(true, Map.of(ME, Role.MEMBER));
        assertTrue(PartyInfoApi.kickAllowed(), "Kick by role ist aus");
        ModConfig.INSTANCE.guild.party.kickByRole = true;
        assertTrue(PartyInfoApi.kickAllowed(), "ohne eigene UUID (kein Spieler im Test) bleibt es wie bisher");
    }

    // ------------------------------------------------------------------ Rollen und Takt

    @Test
    void theRoleNamesInThePacketAreMappedAndAnUnknownOneIsNull() {
        assertEquals(Role.LEADER, PartyInfoApi.roleNamed("LEADER"));
        assertEquals(Role.MOD, PartyInfoApi.roleNamed("MOD"));
        assertEquals(Role.MEMBER, PartyInfoApi.roleNamed("MEMBER"));
        assertNull(PartyInfoApi.roleNamed("ADMIN"), "eine neue Rolle bei Hypixel darf nichts verstecken");
        assertNull(PartyInfoApi.roleNamed(null));
    }

    @Test
    void theNextQuestionDependsOnHowTheLastOneWent() {
        assertEquals(1_000L + 30_000L, PartyInfoApi.nextAfter(Result.SENT, 1_000L, 1_000L));
        assertEquals(2_000L + 5_000L, PartyInfoApi.nextAfter(Result.COOLDOWN, 4_000L, 2_000L), "sobald die fuenf Sekunden seit der letzten Frage um sind");
        assertEquals(9_000L + 5_000L, PartyInfoApi.nextAfter(Result.FAILED, 9_000L, 0L));
    }

    // ------------------------------------------------------------------ der gemerkte Stand

    @Test
    void theAnswerIsKeptAndLaterChangesToTheMapDoNotReachIt() {
        Map<UUID, Role> members = new HashMap<>();
        members.put(ME, Role.MOD);
        members.put(OTHER, Role.LEADER);
        PartyInfoApi.update(true, members);
        members.put(ME, Role.MEMBER);
        State s = PartyInfoApi.state();
        assertTrue(s.loaded());
        assertTrue(s.inParty());
        assertEquals(Role.MOD, s.roleOf(ME));
        assertEquals(Role.LEADER, s.roleOf(OTHER));
        assertNull(s.roleOf(UUID.randomUUID()));
        assertNull(s.roleOf(null));
        assertThrows(UnsupportedOperationException.class, () -> s.members().put(ME, Role.LEADER));
    }

    @Test
    void anAnswerWithoutAPartyClearsTheMembers() {
        PartyInfoApi.update(true, Map.of(ME, Role.LEADER));
        PartyInfoApi.update(false, Map.of(ME, Role.LEADER));
        State s = PartyInfoApi.state();
        assertTrue(s.loaded(), "Hypixel hat geantwortet: nicht in einer Party");
        assertFalse(s.inParty());
        assertTrue(s.members().isEmpty());
    }

    @Test
    void resetForgetsEverything() {
        PartyInfoApi.update(true, Map.of(ME, Role.LEADER));
        PartyInfoApi.reset();
        assertSame(State.EMPTY, PartyInfoApi.state());
        assertFalse(PartyInfoApi.state().loaded());
    }

    @Test
    void theModIdIsTheOneOfTheFabricMod() {
        assertEquals("hypixel-mod-api", PartyInfoApi.MOD_ID);
    }
}
