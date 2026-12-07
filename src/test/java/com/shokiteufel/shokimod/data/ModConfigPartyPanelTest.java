package com.shokiteufel.shokimod.data;

import com.shokiteufel.shokimod.chat.PartyRoster;
import com.shokiteufel.shokimod.chat.TabCompleteRosters;
import com.shokiteufel.shokimod.render.hud.SafariHud;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Party panel (Guild / Party > Party) und Odin > Hide Players > Only party members (Wunsch des Users, 6.12.): von Haus aus aus, die Schalter, das Lesen der Party aus dem Chat,
 * speichern und laden, und keine Funktion der 26.3-Umstellung.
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
        assertTrue(c.guild.party.rightClickMenu, "das Menue zaehlt nur mit dem Kasten");
        withConfig(x -> {
        }, () -> {
            assertFalse(FeatureGate.partyPanel());
            assertFalse(FeatureGate.hidePlayersOnlyParty());
            assertFalse(FeatureGate.partyRoster(), "nichts liest die Party mit");
            assertFalse(SafariHud.Panel.PARTY_LIST.visible());
        });
    }

    @Test
    void thePanelSwitchReadsThePartyAndNeedsThePlace() {
        withConfig(c -> c.guild.party.showPanel = true, () -> {
            assertTrue(FeatureGate.partyPanel());
            assertTrue(FeatureGate.partyRoster());
            assertTrue(FeatureGate.location(), "der Kasten steht nur in SkyBlock: der Ort muss mitgelesen werden");
            assertFalse(FeatureGate.chatRosters(), "nur die Party, nicht Gilde und Freunde");
            assertFalse(FeatureGate.hidePlayersOnlyParty());
        });
    }

    @Test
    void onlyPartyMembersNeedsHidePlayersToBeOn() {
        withConfig(c -> c.odin.hidePlayersOnlyParty = true, () -> {
            assertFalse(FeatureGate.hidePlayersOnlyParty(), "allein tut es nichts");
            assertFalse(FeatureGate.partyRoster());
        });
        withConfig(c -> {
            c.odin.hidePlayers = true;
            c.odin.hidePlayersOnlyParty = true;
        }, () -> {
            assertTrue(FeatureGate.hidePlayersOnlyParty());
            assertTrue(FeatureGate.partyRoster(), "die Party muss aus dem Chat gelesen werden");
            assertFalse(FeatureGate.chatRosters(), "nur die Party");
            assertFalse(FeatureGate.partyPanel());
        });
    }

    @Test
    void frozenBlazeOnlyPartyMembersIsOffFromTheStartAndNeedsHidePlayers() {
        assertFalse(new ModConfig().fishing.frozenBlaze.hidePlayersOnlyParty);
        withConfig(x -> {
        }, () -> assertFalse(FeatureGate.frozenBlazeOnlyParty()));
        withConfig(c -> c.fishing.frozenBlaze.hidePlayersOnlyParty = true, () -> {
            assertFalse(FeatureGate.frozenBlazeOnlyParty(), "allein tut es nichts");
            assertFalse(FeatureGate.partyRoster());
        });
        withConfig(c -> {
            c.fishing.frozenBlaze.hidePlayers = true;
            c.fishing.frozenBlaze.hidePlayersOnlyParty = true;
        }, () -> {
            assertTrue(FeatureGate.frozenBlazeOnlyParty());
            assertTrue(FeatureGate.partyRoster(), "die Party muss aus dem Chat gelesen werden");
            assertTrue(FeatureGate.partyAutoList(), "auch hier fragt die Mod einmal selbst /party list");
            assertTrue(FeatureGate.location(), "SkyBlock kommt aus der Seitenleiste");
            assertFalse(FeatureGate.chatRosters(), "nur die Party");
            assertFalse(FeatureGate.hidePlayersOnlyParty(), "Odins Schalter bleibt unberuehrt");
            assertFalse(FeatureGate.partyPanel());
        });
    }

    @Test
    void readingThePartyOnJoinIsOnFromTheStartButDoesNothingAlone() {
        assertTrue(new ModConfig().guild.party.autoList);
        withConfig(x -> {
        }, () -> assertFalse(FeatureGate.partyAutoList(), "ohne Kasten und ohne Only party members fragt nichts"));
    }

    @Test
    void theAutomaticListNeedsAFeatureThatUsesTheParty() {
        withConfig(c -> c.guild.party.showPanel = true, () -> assertTrue(FeatureGate.partyAutoList()));
        withConfig(c -> {
            c.guild.party.showPanel = true;
            c.guild.party.autoList = false;
        }, () -> assertFalse(FeatureGate.partyAutoList(), "der Schalter ist aus"));
        withConfig(c -> {
            c.odin.hidePlayers = true;
            c.odin.hidePlayersOnlyParty = true;
        }, () -> assertTrue(FeatureGate.partyAutoList(), "auch Only party members braucht die Party"));
        withConfig(c -> c.odin.hidePlayersOnlyParty = true, () -> assertFalse(FeatureGate.partyAutoList(), "Only party members allein tut nichts"));
    }

    @Test
    void theAutomaticListNeedsThePlaceBecauseItOnlyAsksInSkyBlock() {
        withConfig(c -> {
            c.odin.hidePlayers = true;
            c.odin.hidePlayersOnlyParty = true;
        }, () -> assertTrue(FeatureGate.location(), "SkyBlock kommt aus der Seitenleiste, die nur laeuft, wenn ein Schalter den Ort braucht"));
    }

    @Test
    void theFriendListIsReadForAddFriendOnlyWithThePanelAndTheMenu() {
        withConfig(x -> {
        }, () -> assertFalse(FeatureGate.partyFriends()));
        withConfig(c -> c.guild.party.showPanel = true, () -> {
            assertTrue(FeatureGate.partyFriends(), "Kasten und Menue (Vorgabe an)");
            assertFalse(FeatureGate.chatRosters(), "nur die Freunde, nicht alles andere");
        });
        withConfig(c -> {
            c.guild.party.showPanel = true;
            c.guild.party.rightClickMenu = false;
        }, () -> assertFalse(FeatureGate.partyFriends(), "ohne Menue braucht niemand die Freunde"));
        withConfig(c -> c.guild.party.rightClickMenu = true, () -> assertFalse(FeatureGate.partyFriends(), "das Menue allein tut nichts"));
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
            withConfig(c -> c.guild.party.showPanel = true, () -> assertFalse(SafariHud.Panel.PARTY_LIST.visible(), "ohne Party kein Kasten"));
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
        assertTrue(new ModConfig().guild.party.showHeads, "die Koepfe zaehlen nur mit dem Kasten, der selbst aus ist");
        ModConfig c = new ModConfig();
        c.guild.party.showHeads = false;
        ModConfig again = ModConfig.GSON.fromJson(ModConfig.GSON.toJson(c), ModConfig.class);
        assertFalse(again.guild.party.showHeads);
        ModConfig old = ModConfig.GSON.fromJson("{\"guild\":{\"party\":{\"showPanel\":true}}}", ModConfig.class);
        assertTrue(old.guild.party.showPanel);
        assertTrue(old.guild.party.showHeads, "eine alte Datei ohne das Feld: Koepfe an");
    }
}
