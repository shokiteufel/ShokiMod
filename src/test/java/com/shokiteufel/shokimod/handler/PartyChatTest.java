package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.handler.PartyInfoApi.Role;
import com.shokiteufel.shokimod.handler.PartyInfoApi.State;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Skip party chat without party: wann die Mod in den Party-Chat schreibt und wann nicht - nur dann nicht, wenn Hypixel gesagt hat, dass man in keiner Party ist */
class PartyChatTest {

    private static final UUID ME = UUID.fromString("00000000-0000-0000-0000-000000000001");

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

    @Test
    void onlyAKnownNoPartyBlocksTheChat() {
        assertFalse(PartyChat.allowed(new State(true, false, Map.of())), "Hypixel sagt: keine Party");
        assertTrue(PartyChat.allowed(new State(true, true, Map.of(ME, Role.MEMBER))), "in einer Party");
        assertTrue(PartyChat.allowed(State.EMPTY), "noch keine Antwort von Hypixel");
        assertTrue(PartyChat.allowed((State) null), "kein Stand");
    }

    @Test
    void withoutTheSwitchEverythingGoesOutEvenWhenHypixelSaysNoParty() {
        PartyInfoApi.update(false, Map.of());
        assertTrue(PartyChat.allowed());
    }

    @Test
    void withTheSwitchNoPartyBlocksAndAPartyLetsItThrough() {
        ModConfig.INSTANCE.guild.party.skipPartyChat = true;
        assertTrue(PartyChat.allowed(), "noch keine Antwort: wie vorher");
        PartyInfoApi.update(false, Map.of());
        assertFalse(PartyChat.allowed());
        PartyInfoApi.update(true, Map.of(ME, Role.LEADER));
        assertTrue(PartyChat.allowed());
    }

    @Test
    void theMessageGoesOutAsPcWithTheTextAndNothingElse() {
        List<String> sent = new ArrayList<>();
        assertTrue(PartyChat.sendVia(sent::add, "--> A Yeti has spawned <--"));
        assertEquals(List.of("pc --> A Yeti has spawned <--"), sent);
    }

    @Test
    void aBlockedMessageIsNotSent() {
        ModConfig.INSTANCE.guild.party.skipPartyChat = true;
        PartyInfoApi.update(false, Map.of());
        List<String> sent = new ArrayList<>();
        assertFalse(PartyChat.sendVia(sent::add, "Shiny!"));
        assertTrue(sent.isEmpty(), "nichts geht hinaus");
    }

    @Test
    void noConnectionOrNoTextSendsNothing() {
        List<String> sent = new ArrayList<>();
        assertFalse(PartyChat.sendVia(null, "x"));
        assertFalse(PartyChat.sendVia(sent::add, null));
        assertFalse(PartyChat.send(null, "x"));
        assertTrue(sent.isEmpty());
    }
}
