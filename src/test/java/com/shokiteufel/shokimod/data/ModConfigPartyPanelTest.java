package com.shokiteufel.shokimod.data;

import com.shokiteufel.shokimod.chat.PartyRoster;
import com.shokiteufel.shokimod.chat.TabCompleteRosters;
import com.shokiteufel.shokimod.render.hud.SafariHud;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Party panel (Guild / Party > Party) and Odin > Hide Players > Only party members (the user's request, 6.12.): off by default, the switches, reading the party from the chat,
 * saving and loading, and not a feature of the 26.3 switchover.
 */
class ModConfigPartyPanelTest {

    private static void withConfig(java.util.function.Consumer<ModConfig> change, Runnable then) {
        ModConfig saved = ModConfig.INSTANCE;
        try {
            ModConfig c = new ModConfig();
            change.accept(c);
            ModConfig.INSTANCE = c;
            then.run();
        } finally {
            ModConfig.INSTANCE = saved;
        }
    }

    @Test
    void everythingIsOffFromTheStart() {
        ModConfig c = new ModConfig();
        assertFalse(c.guild.party.showPanel);
        assertFalse(c.odin.hidePlayersOnlyParty);
        assertTrue(c.guild.party.rightClickMenu, "the menu only counts with the box");
        withConfig(x -> {
        }, () -> {
            assertFalse(FeatureGate.partyPanel());
            assertFalse(FeatureGate.hidePlayersOnlyParty());
            assertFalse(FeatureGate.partyRoster(), "nothing reads the party");
            assertFalse(SafariHud.Panel.PARTY_LIST.visible());
        });
    }

    @Test
    void thePanelSwitchReadsThePartyAndNeedsThePlace() {
        withConfig(c -> c.guild.party.showPanel = true, () -> {
            assertTrue(FeatureGate.partyPanel());
            assertTrue(FeatureGate.partyRoster());
            assertTrue(FeatureGate.location(), "the box is only shown in SkyBlock: the location has to be read");
            assertFalse(FeatureGate.chatRosters(), "only the party, not guild and friends");
            assertFalse(FeatureGate.hidePlayersOnlyParty());
        });
    }

    @Test
    void onlyPartyMembersNeedsHidePlayersToBeOn() {
        withConfig(c -> c.odin.hidePlayersOnlyParty = true, () -> {
            assertFalse(FeatureGate.hidePlayersOnlyParty(), "alone it does nothing");
            assertFalse(FeatureGate.partyRoster());
        });
        withConfig(c -> {
            c.odin.hidePlayers = true;
            c.odin.hidePlayersOnlyParty = true;
        }, () -> {
            assertTrue(FeatureGate.hidePlayersOnlyParty());
            assertTrue(FeatureGate.partyRoster(), "the party has to be read from the chat");
            assertFalse(FeatureGate.chatRosters(), "only the party");
            assertFalse(FeatureGate.partyPanel());
        });
    }

    @Test
    void frozenBlazeOnlyPartyMembersIsOffFromTheStartAndNeedsHidePlayers() {
        assertFalse(new ModConfig().fishing.frozenBlaze.hidePlayersOnlyParty);
        withConfig(x -> {
        }, () -> assertFalse(FeatureGate.frozenBlazeOnlyParty()));
        withConfig(c -> c.fishing.frozenBlaze.hidePlayersOnlyParty = true, () -> {
            assertFalse(FeatureGate.frozenBlazeOnlyParty(), "alone it does nothing");
            assertFalse(FeatureGate.partyRoster());
        });
        withConfig(c -> {
            c.fishing.frozenBlaze.hidePlayers = true;
            c.fishing.frozenBlaze.hidePlayersOnlyParty = true;
        }, () -> {
            assertTrue(FeatureGate.frozenBlazeOnlyParty());
            assertTrue(FeatureGate.partyRoster(), "the party has to be read from the chat");
            assertTrue(FeatureGate.partyAutoList(), "here too the mod asks /party list itself once");
            assertTrue(FeatureGate.location(), "SkyBlock comes from the sidebar");
            assertFalse(FeatureGate.chatRosters(), "only the party");
            assertFalse(FeatureGate.hidePlayersOnlyParty(), "Odin's switch stays untouched");
            assertFalse(FeatureGate.partyPanel());
        });
    }

    @Test
    void readingThePartyOnJoinIsOnFromTheStartButDoesNothingAlone() {
        assertTrue(new ModConfig().guild.party.autoList);
        withConfig(x -> {
        }, () -> assertFalse(FeatureGate.partyAutoList(), "without the box and without Only party members nothing asks"));
    }

    @Test
    void theAutomaticListNeedsAFeatureThatUsesTheParty() {
        withConfig(c -> c.guild.party.showPanel = true, () -> assertTrue(FeatureGate.partyAutoList()));
        withConfig(c -> {
            c.guild.party.showPanel = true;
            c.guild.party.autoList = false;
        }, () -> assertFalse(FeatureGate.partyAutoList(), "the switch is off"));
        withConfig(c -> {
            c.odin.hidePlayers = true;
            c.odin.hidePlayersOnlyParty = true;
        }, () -> assertTrue(FeatureGate.partyAutoList(), "Only party members needs the party too"));
        withConfig(c -> c.odin.hidePlayersOnlyParty = true, () -> assertFalse(FeatureGate.partyAutoList(), "Only party members alone does nothing"));
    }

    @Test
    void theAutomaticListNeedsThePlaceBecauseItOnlyAsksInSkyBlock() {
        withConfig(c -> {
            c.odin.hidePlayers = true;
            c.odin.hidePlayersOnlyParty = true;
        }, () -> assertTrue(FeatureGate.location(), "SkyBlock comes from the sidebar, which only runs when a switch needs the location"));
    }

    @Test
    void theFriendListIsReadForAddFriendOnlyWithThePanelAndTheMenu() {
        withConfig(x -> {
        }, () -> assertFalse(FeatureGate.partyFriends()));
        withConfig(c -> c.guild.party.showPanel = true, () -> {
            assertTrue(FeatureGate.partyFriends(), "box and menu (default on)");
            assertFalse(FeatureGate.chatRosters(), "only the friends, not everything else");
        });
        withConfig(c -> {
            c.guild.party.showPanel = true;
            c.guild.party.rightClickMenu = false;
        }, () -> assertFalse(FeatureGate.partyFriends(), "without the menu nobody needs the friends"));
        withConfig(c -> c.guild.party.rightClickMenu = true, () -> assertFalse(FeatureGate.partyFriends(), "the menu alone does nothing"));
    }

    @Test
    void thePanelIsNotAFunctionOfThe263Switch() {
        assertFalse(SafariHud.Panel.PARTY_LIST.from263());
        assertEquals(ModConfig.HudCategory.HudWhen.ALWAYS, ModConfig.HudCategory.defaultWhen("PARTY_LIST"));
    }

    @Test
    void thePanelHasItsPlaceSizeAndBackgroundInTheConfig() {
        withConfig(c -> {
            c.guild.party.hudX = 0.25f;
            c.guild.party.hudY = 0.5f;
            c.guild.party.hudScale = 1.5f;
            c.guild.party.hudAlpha = 0.4f;
        }, () -> {
            SafariHud.Panel panel = SafariHud.Panel.PARTY_LIST;
            assertEquals(0.25f, panel.x());
            assertEquals(0.5f, panel.y());
            assertEquals(1.5f, panel.scale());
            assertEquals(0.4f, panel.alpha());
            panel.setPosition(0.1f, 0.2f);
            panel.setScale(2.0f);
            panel.setAlpha(0.7f);
            assertEquals(0.1f, ModConfig.INSTANCE.guild.party.hudX);
            assertEquals(0.2f, ModConfig.INSTANCE.guild.party.hudY);
            assertEquals(2.0f, ModConfig.INSTANCE.guild.party.hudScale);
            assertEquals(0.7f, ModConfig.INSTANCE.guild.party.hudAlpha);
        });
    }

    @Test
    void thePanelShowsOnlyWhileThePartyIsKnown() {
        PartyRoster.INSTANCE.clear();
        try {
            withConfig(c -> c.guild.party.showPanel = true, () -> assertFalse(SafariHud.Panel.PARTY_LIST.visible(), "no box without a party"));
        } finally {
            PartyRoster.INSTANCE.clear();
        }
    }

    @Test
    void onlyTheReaderOfThePartyFeedsThePartyList() {
        PartyRoster.INSTANCE.clear();
        try {
            TabCompleteRosters.onPartyLine("[VIP] Second joined the party.");
            assertTrue(PartyRoster.INSTANCE.contains("Second"));
            TabCompleteRosters.onPartyLine("Some ordinary line");
            TabCompleteRosters.onPartyLine(null);
            TabCompleteRosters.onPartyLine("");
            assertEquals(1, PartyRoster.INSTANCE.members().size());
        } finally {
            PartyRoster.INSTANCE.clear();
        }
    }

    @Test
    void itSurvivesSavingAndLoading() {
        ModConfig c = new ModConfig();
        c.guild.party.showPanel = true;
        c.guild.party.rightClickMenu = false;
        c.guild.party.autoList = false;
        c.guild.party.hudX = 0.3f;
        c.odin.hidePlayers = true;
        c.odin.hidePlayersOnlyParty = true;
        c.fishing.frozenBlaze.hidePlayers = true;
        c.fishing.frozenBlaze.hidePlayersOnlyParty = true;
        ModConfig again = ModConfig.GSON.fromJson(ModConfig.GSON.toJson(c), ModConfig.class);
        assertTrue(again.guild.party.showPanel);
        assertFalse(again.guild.party.rightClickMenu);
        assertFalse(again.guild.party.autoList);
        assertEquals(0.3f, again.guild.party.hudX);
        assertTrue(again.odin.hidePlayersOnlyParty);
        assertTrue(again.fishing.frozenBlaze.hidePlayersOnlyParty);
    }

    @Test
    void anOldFileWithoutTheNewFieldsKeepsTheDefaults() {
        ModConfig again = ModConfig.GSON.fromJson("{\"guild\":{\"party\":{\"acceptKey\":70}},\"odin\":{\"hidePlayers\":true}}", ModConfig.class);
        assertFalse(again.guild.party.showPanel);
        assertTrue(again.guild.party.rightClickMenu);
        assertTrue(again.guild.party.autoList);
        assertEquals(70, again.guild.party.acceptKey);
        assertTrue(again.odin.hidePlayers);
        assertFalse(again.odin.hidePlayersOnlyParty);
        assertFalse(again.fishing.frozenBlaze.hidePlayersOnlyParty);
    }

    @Test
    void theHeadsAreOnFromTheStartAndFollowTheSavedFile() {
        assertTrue(new ModConfig().guild.party.showHeads, "the heads only count with the box, which itself is off");
        ModConfig c = new ModConfig();
        c.guild.party.showHeads = false;
        ModConfig again = ModConfig.GSON.fromJson(ModConfig.GSON.toJson(c), ModConfig.class);
        assertFalse(again.guild.party.showHeads);
        ModConfig old = ModConfig.GSON.fromJson("{\"guild\":{\"party\":{\"showPanel\":true}}}", ModConfig.class);
        assertTrue(old.guild.party.showPanel);
        assertTrue(old.guild.party.showHeads, "an old file without the field: heads on");
    }
}
