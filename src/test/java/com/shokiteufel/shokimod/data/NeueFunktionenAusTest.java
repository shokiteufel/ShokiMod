package com.shokiteufel.shokimod.data;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

/**
 * The user's requirement (09.11.): everything new and all log functions are off by default - on a weaker machine it had stuttered otherwise.
 * This test pins that down: if a new switch is added that is on by default, it shows up here.
 */
class NeueFunktionenAusTest {

    @BeforeEach
    void frischeConfig() {
        ModConfig.INSTANCE = new ModConfig();
    }

    @Test
    void everyLogSwitchIsOffFromTheStart() throws IllegalAccessException {
        ModConfig.LogsCategory logs = ModConfig.INSTANCE.logs;
        int gezaehlt = 0;
        for (Field f : ModConfig.LogsCategory.class.getFields()) {
            if (f.getType() != boolean.class || Modifier.isTransient(f.getModifiers()) || Modifier.isStatic(f.getModifiers())) continue;
            gezaehlt++;
            assertFalse(f.getBoolean(logs), "Log switches must be off by default: " + f.getName());
        }
        assertEquals(true, gezaehlt >= 5, "found: " + gezaehlt + " switches (profitDiagnostics, mobGlowDiagnostics, deployableLog, perfLog, kernLog; the pet switch has lived under Inventory > Pets since 2.12.7)");
    }

    @Test
    void theNewFunctionsAreOffFromTheStart() {
        ModConfig c = ModConfig.INSTANCE;
        assertFalse(c.profit.enabled, "Profit Tracker");
        assertFalse(c.profit.hideInDungeons, "Hide in Dungeons");
        assertFalse(c.skillXp.enabled, "Skill XP");
        assertFalse(c.mining.forge.enabled, "Forge");
        assertFalse(c.mining.forge.alert, "Forge-Alarm");
        assertFalse(c.ikohS.dungeon.funnyMap.enabled, "Funny Map");
        assertFalse(c.ikohS.mist.showGhosts, "Show Ghosts");
        assertFalse(c.ikohS.mist.runicGhosts, "Runic Ghosts");
        assertEquals(ModConfig.MistFloor.WHITE, c.ikohS.mist.floor, "Floor of the Mist: unchanged");
        assertFalse(c.ikohS.dungeon.starMobs.enabled, "Stern-Mobs");
        assertFalse(c.ikohS.dungeon.starMobs.line, "Star mobs line");
        assertFalse(c.ikohS.dungeon.starMobs.box, "Star mobs box");
        assertFalse(c.ikohS.dungeon.starMobs.onlyCurrentRoom, "Star mobs only in own room");
        assertFalse(c.ikohS.dungeon.iHateDoors.enabled, "I hate doors");
        assertFalse(c.ikohS.svenT5Helper, "Sven T5 Helper");
        assertFalse(FeatureGate.iHateDoors(), "I hate doors (and the dungeon check for it)");
        assertFalse(FeatureGate.roomScan(), "the Funny Map's world scan for the room rule");
        assertFalse(c.mining.mineshaft.keysFromSack, "Keys from sacks");
        assertFalse(FeatureGate.mineshaftKeys(), "the key line (and reading the corpses for it)");
        assertFalse(c.fishing.frozenBlaze.auraTimer, "Frozen Blaze: Aura timer");
        assertFalse(c.fishing.hookDisplay.enabled, "Fishing: Hook display");
        assertFalse(c.fishing.hookDisplay.soundAlert, "Fishing: Alert from the bite sound");
        assertFalse(c.fishing.hookDisplay.quietOthers, "Fishing: Quiet other sounds");
        assertFalse(c.fishing.frozenBlaze.quietSounds, "Fishing: Frozen Blaze > Quiet other sounds");
        assertEquals(0f, c.fishing.hookDisplay.plingLouderBy, 1e-6f, "Fishing: Pling louder by (0 = unveraendert)");
        assertEquals(0f, c.fishing.frozenBlaze.plingLouderBy, 1e-6f, "Fishing: Frozen Blaze > Pling louder by (0 = unveraendert)");
        assertFalse(c.inventory.bazaarAuction.recipeCost.enabled, "Inventory: Recipe cost");
        assertFalse(FeatureGate.recipeCost(), "reading the recipe window");
        assertFalse(c.chatTab.tabComplete.searchItems, "Chat > Tab Complete > Item Search (/ahs, /bz)");
        assertFalse(c.mining.map.showMap, "Mining: Map > Show map");
        assertFalse(c.mining.map.markOwnFinds, "Mining: Map > Mark your own founds");
        assertFalse(c.mining.map.fromChat, "Mining: Map > Get Structure Coordinates from Chat");
        assertFalse(c.ikohS.lavaToWater.lavaToWater, "ikohS: Lava to Water (see-through) > Lava to Water");
        assertFalse(c.ikohS.lavaToWater.colorTint, "ikohS: Lava to Water (see-through) > Color tint");
        assertFalse(c.fishing.lavaToWater.enabled, "Fishing: Lava to Water > Enabled");
        assertFalse(FeatureGate.lavaReplacement(), "the switch of SkyHanni's version");
        assertFalse(FeatureGate.lavaToWater(), "the query when building every fluid block");
        assertFalse(FeatureGate.lavaToWaterHideFog(), "the fog is only removed with Lava to Water, even when Hide fog is on");
        assertFalse(c.hud.hasEditorKey(), "HUD: Editor key (no key)");
        assertFalse(FeatureGate.hudEditorKey(), "the check of the HUD editor key on every tick");
        assertFalse(c.inventory.sacks.huntingBoxValue.enabled, "Inventory: Hunting Box value");
        assertFalse(FeatureGate.huntingBoxValue(), "reading the Hunting Box and the lines in the description");
        assertFalse(c.inventory.sacks.chestValue.enabled, "Inventory: Chest value");
        assertFalse(FeatureGate.chestValue(), "reading the page of an Ender Chest or a backpack");
        assertFalse(c.inventory.sacks.sackOverview.enabled, "Inventory: Sack overview");
        assertFalse(FeatureGate.sackOverview(), "remembering the sacks and the addition to the Sell Sacks Now tooltip");
        assertFalse(c.inventory.bazaarAuction.auctionDuration.enabled, "Inventory: Auction duration");
        assertFalse(FeatureGate.auctionDuration(), "the button for the longest duration and pre-filling the sign");
        assertFalse(c.inventory.bazaarAuction.searchOverlay.enableBazaar, "Inventory: Search overlay: Bazaar");
        assertFalse(c.inventory.bazaarAuction.searchOverlay.enableAuctionHouse, "Inventory: Search overlay: Auction House");
        assertFalse(c.inventory.bazaarAuction.searchOverlay.enableIronmanAuctionHouse, "Inventory: Search overlay: Ironman Cosmetics Auction House");
        assertFalse(FeatureGate.searchOverlay(), "the window instead of the search sign");
        assertFalse(c.inventory.bazaarAuction.quickSearch.enableBazaar, "Inventory: Quick search: Bazaar");
        assertFalse(c.inventory.bazaarAuction.quickSearch.enableAuctionHouse, "Inventory: Quick search: Auction House");
        assertFalse(FeatureGate.quickSearch(), "the buttons above the Bazaar and Auction House windows");
        assertFalse(c.inventory.bazaarAuction.bazaar.customIcons, "Inventory: Bazaar: Custom icons");
        assertFalse(FeatureGate.bazaarCustomIcons(), "the other button images in the Bazaar window");
        assertFalse(c.inventory.heartPerks.enabled, "Inventory: Heart perks");
        assertFalse(FeatureGate.heartPerks(), "the fields and levels in the Heart of the Mountain and Heart of the Forest windows");
        assertFalse(c.inventory.statsTuning.enabled, "Inventory: Stats tuning");
        assertFalse(FeatureGate.statsTuning(), "the points per stat and the free points in the Stats Tuning window");
        assertFalse(c.inventory.chocolateFactory.enabled, "Inventory: Chocolate Factory");
        assertFalse(FeatureGate.chocolateFactory(), "reading the /cf window and the box with the factory's numbers");
        assertFalse(c.garden.visitorChat.enabled, "Garden: Visitor chat");
        assertFalse(FeatureGate.visitorChat(), "hiding the visitor lines and the short line after OFFER ACCEPTED");
        assertFalse(c.inventory.pets.petExpTooltip.enabled, "Inventory: Pet exp tooltip");
        assertFalse(c.inventory.pets.petExpTooltip.showAlways, "Pet exp tooltip: Show always");
        assertFalse(FeatureGate.petExpTooltip(), "the query on every description");
        assertFalse(c.garden.pestTimer.enabled, "Garden: Pest Timer, Kasten");
        assertFalse(c.garden.pestTimer.alert, "Garden: Pest Timer, alert");
        assertFalse(c.garden.pestTimer.customCooldown, "Garden: Pest Timer, Custom Pest Cooldown");
        assertFalse(FeatureGate.pestTimer(), "reading along with the chat lines and the tab list");
        assertFalse(c.garden.farmingHud.enabled, "Garden: Farming HUD");
        assertFalse(FeatureGate.farmingHud(), "counting the hits on crop blocks and reading angle and speed");
        assertFalse(c.guild.party.showPanel, "Guild / Party: Show party panel");
        assertFalse(c.odin.hidePlayersOnlyParty, "Odin: Hide Players, Only party members");
        assertFalse(FeatureGate.partyPanel(), "the party box");
        assertFalse(FeatureGate.hidePlayersOnlyParty(), "hide only the party");
        assertFalse(FeatureGate.partyRoster(), "reading the party from chat");
        assertFalse(FeatureGate.partyAutoList(), "the mod's own /party list query");
        assertFalse(FeatureGate.partyFriends(), "reading the friend list for Add Friend");
        assertFalse(c.fishing.frozenBlaze.hidePlayersOnlyParty, "Frozen Blaze: Hide players, Only party members");
        assertFalse(FeatureGate.frozenBlazeOnlyParty(), "hide only the party in the Frozen Blaze set");
        assertFalse(c.inventory.bookLevel.enabled, "Inventory: Book level");
        assertFalse(FeatureGate.bookLevel(), "the query when drawing every slot");
        assertFalse(c.inventory.calendarRealTime.enabled, "Inventory: Calendar real time");
        assertFalse(FeatureGate.calendarRealTime(), "the line with the date under 'Starts in:' in the calendar");
        assertFalse(c.inventory.pets.petLevel.enabled, "Inventory: Pet level number");
        assertFalse(FeatureGate.petLevel(), "the query when drawing every slot");
        assertFalse(c.inventory.sacks.sackValue.enabled, "Inventory: Sack value");
        assertFalse(FeatureGate.sackValue(), "reading the sack window");
        assertFalse(c.inventory.bazaarAuction.itemSearch.hasKey(), "Inventory: Item search (no key)");
        assertFalse(FeatureGate.itemSearch(), "the check of the search key on every tick");
        assertFalse(c.mining.corpseTracker.enabled, "Mining: Corpse tracker");
        assertFalse(FeatureGate.corpseTracker(), "reading the corpse chat lines");
        assertFalse(FeatureGate.auraSounds(), "the request on every sound for the volume during Blazing Aura");
        assertFalse(FeatureGate.hookSounds(), "the request on every sound for the volume while fishing");
        assertFalse(c.fishing.baitDisplay.enabled, "Fishing: Bait display");
        assertFalse(c.fishing.cocoon.warn, "Fishing: Cocoon title");
        assertFalse(c.fishing.cocoon.share, "Fishing: Cocoon share");
        assertFalse(c.misc.legionBobbin.enabled, "Misc: Legion/Bobbin Overlay");
        assertFalse(FeatureGate.legionBobbin(), "counting players and hooks for the overlay");
        assertFalse(c.dojo.discipline, "Dojo: Discipline helper");
        assertFalse(c.dojo.force, "Dojo: Force helper");
        assertFalse(c.dojo.swiftness, "Dojo: Swiftness helper");
        assertFalse(c.dojo.mastery, "Dojo: Mastery helper");
        assertFalse(c.dojo.control, "Dojo: Control helper");
        assertFalse(c.dojo.tenacity, "Dojo: Tenacity helper");
        assertFalse(c.dojo.stamina, "Dojo: Stamina helper");
        assertFalse(FeatureGate.dojo(), "reading Master Tao's lines in chat");
        assertFalse(c.mining.reminder.drillRefuel, "Drill fuel");
        assertFalse(FeatureGate.drillRefuel(), "the line for refueling the drill");
    }

    @Test
    void aFreshConfigNeedsNoneOfTheNewMachinery() {
        assertFalse(FeatureGate.itemChanges(), "the packet core only computes when needed");
        assertFalse(FeatureGate.funnyMap(), "the Funny Map (and its sync with Noamm)");
        assertFalse(FeatureGate.forge(), "the Forge times");
        assertFalse(FeatureGate.forgeAlert(), "the Forge alert");
        assertFalse(FeatureGate.skillXp(), "the Skill XP counter");
        assertFalse(FeatureGate.frozenBlaze(), "the Frozen Blaze detection (set, aura timer)");
        assertFalse(StarMobTarget.enabled(), "the star mobs");
        assertFalse(RunicGhostTarget.enabled(), "the Runic Ghosts");
    }
}
