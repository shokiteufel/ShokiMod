package com.shokiteufel.shokimod.render.hud;

import com.shokiteufel.shokimod.data.ModConfig;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;

/** Guild / Party > Party > Chat name menu: which click means a player, and what the lines of the menu send */
class ChatNameMenuTest {

    @Test
    void offFromTheStart() {
        assertFalse(new ModConfig().guild.party.chatNameMenu);
    }

    @Test
    void theNameIsTheArgumentOfAProfileCommand() {
        assertEquals("0NE_HAND", ChatNameMenu.nameFrom("/socialoptions 0NE_HAND", null));
        assertEquals("21bkz", ChatNameMenu.nameFrom("/viewprofile 21bkz", null));
        assertEquals("FunnyZet", ChatNameMenu.nameFrom("pv FunnyZet", null));
        assertEquals("FunnyZet", ChatNameMenu.nameFrom("/sbpv pv FunnyZet", null));
    }

    @Test
    void anIdInTheCommandTakesTheNameFromTheHover() {
        String id = "/viewprofile 0b6c6f5e-1f4f-4c5a-9d0a-1234567890ab";
        assertEquals("21bkz", ChatNameMenu.nameFrom(id, "Click here to view 21bkz's profile"));
        assertEquals("0NE_HAND", ChatNameMenu.nameFrom("/viewprofile 0b6c6f5e1f4f4c5a9d0a1234567890ab",
                "Click to open 0NE_HAND's profile in SkyBlock Profile Viewer."));
        // The user's report (14.12., guild chat): the menu was headed "e" - the colour code before "'s profile"
        assertEquals("Zugut07", ChatNameMenu.nameFrom(id, "§eClick here to view §bZugut07§e's profile"));
        assertNull(ChatNameMenu.nameFrom(id, null));
        assertNull(ChatNameMenu.nameFrom(id, "Click here"));
    }

    @Test
    void otherClicksStayWhatTheyAre() {
        assertNull(ChatNameMenu.nameFrom("/party accept 21bkz", "Click to join 21bkz's party"));
        assertNull(ChatNameMenu.nameFrom("/shoki translateline 4", "Click to translate!"));
        assertNull(ChatNameMenu.nameFrom("/pickupstash", null));
        assertNull(ChatNameMenu.nameFrom("/socialoptions", null));
        assertNull(ChatNameMenu.nameFrom(null, "Click here to view 21bkz's profile"));
    }

    @Test
    void theLinesSendTheirCommand() {
        assertEquals("party invite 21bkz", ChatNameMenu.command(ChatNameMenu.Action.PARTY_INVITE, "21bkz"));
        assertEquals("pv 21bkz", ChatNameMenu.command(ChatNameMenu.Action.VIEW_PROFILE, "21bkz"));
        assertEquals("guild invite 21bkz", ChatNameMenu.command(ChatNameMenu.Action.GUILD_INVITE, "21bkz"));
        assertNull(ChatNameMenu.command(ChatNameMenu.Action.MESSAGE, "21bkz"));
        assertEquals("/msg 21bkz ", ChatNameMenu.messageDraft("21bkz"));
        // Nothing that is not a name goes into a command
        assertNull(ChatNameMenu.command(ChatNameMenu.Action.PARTY_INVITE, "a b; /gc x"));
        assertNull(ChatNameMenu.messageDraft("a b"));
    }

    @Test
    void theMenuHasTheFourLinesInTheAskedOrder() {
        assertEquals(java.util.List.of("Party invite", "View Profile", "Guild invite", "Msg Player"),
                ChatNameMenu.ACTIONS.stream().map(ChatNameMenu.Action::label).toList());
    }
}
