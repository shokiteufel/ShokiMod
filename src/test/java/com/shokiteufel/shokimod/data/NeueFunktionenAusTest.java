package com.shokiteufel.shokimod.data;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

/**
 * Vorgabe des Users (09.11.): Alles Neue und alle Log-Funktionen sind von Haus aus aus - bei einem schwächeren Rechner hat es sonst geruckelt.
 * Dieser Test hält das fest: Kommt ein neuer Schalter dazu, der von Haus aus an ist, fällt er hier auf.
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
            assertFalse(f.getBoolean(logs), "Log-Schalter muss von Haus aus aus sein: " + f.getName());
        }
        assertEquals(true, gezaehlt >= 5, "gefunden: " + gezaehlt + " Schalter (profitDiagnostics, mobGlowDiagnostics, deployableLog, perfLog, kernLog; der Pet-Schalter wohnt seit 2.12.7 unter Inventory > Pets)");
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
        assertEquals(ModConfig.MistFloor.WHITE, c.ikohS.mist.floor, "Boden der Mist: unveraendert");
        assertFalse(c.ikohS.dungeon.starMobs.enabled, "Stern-Mobs");
        assertFalse(c.ikohS.dungeon.starMobs.line, "Stern-Mobs Linie");
        assertFalse(c.ikohS.dungeon.starMobs.box, "Stern-Mobs Kasten");
        assertFalse(c.ikohS.dungeon.starMobs.onlyCurrentRoom, "Stern-Mobs nur im eigenen Raum");
        assertFalse(c.ikohS.dungeon.iHateDoors.enabled, "I hate doors");
        assertFalse(c.ikohS.svenT5Helper, "Sven T5 Helper");
        assertFalse(FeatureGate.iHateDoors(), "I hate doors (und die Dungeon-Abfrage dafuer)");
        assertFalse(FeatureGate.roomScan(), "der Welt-Scan der Funny Map fuer die Raum-Regel");
        assertFalse(c.mining.mineshaft.keysFromSack, "Keys from sacks");
        assertFalse(FeatureGate.mineshaftKeys(), "die Schluessel-Zeile (und das Lesen der Leichen dafuer)");
        assertFalse(c.fishing.frozenBlaze.auraTimer, "Frozen Blaze: Aura timer");
        assertFalse(c.fishing.hookDisplay.enabled, "Fishing: Hook display");
        assertFalse(c.fishing.hookDisplay.soundAlert, "Fishing: Alert from the bite sound");
        assertFalse(c.fishing.hookDisplay.quietOthers, "Fishing: Quiet other sounds");
        assertFalse(c.fishing.frozenBlaze.quietSounds, "Fishing: Frozen Blaze > Quiet other sounds");
        assertEquals(0f, c.fishing.hookDisplay.plingLouderBy, 1e-6f, "Fishing: Pling louder by (0 = unveraendert)");
        assertEquals(0f, c.fishing.frozenBlaze.plingLouderBy, 1e-6f, "Fishing: Frozen Blaze > Pling louder by (0 = unveraendert)");
        assertFalse(c.inventory.bazaarAuction.recipeCost.enabled, "Inventory: Recipe cost");
        assertFalse(FeatureGate.recipeCost(), "das Lesen des Rezept-Fensters");
        assertFalse(c.chatTab.tabComplete.searchItems, "Chat > Tab Complete > Item Search (/ahs, /bz)");
        assertFalse(c.mining.map.showMap, "Mining: Map > Show map");
        assertFalse(c.mining.map.markOwnFinds, "Mining: Map > Mark your own founds");
        assertFalse(c.mining.map.fromChat, "Mining: Map > Get Structure Coordinates from Chat");
        assertFalse(c.ikohS.lavaToWater.lavaToWater, "ikohS: Lava to Water (see-through) > Lava to Water");
        assertFalse(c.ikohS.lavaToWater.colorTint, "ikohS: Lava to Water (see-through) > Color tint");
        assertFalse(c.fishing.lavaToWater.enabled, "Fishing: Lava to Water > Enabled");
        assertFalse(FeatureGate.lavaReplacement(), "der Schalter der Fassung von SkyHanni");
        assertFalse(FeatureGate.lavaToWater(), "die Frage beim Bauen jedes Fluessigkeits-Blocks");
        assertFalse(FeatureGate.lavaToWaterHideFog(), "der Nebel faellt nur mit Lava to Water weg, auch wenn Hide fog an ist");
        assertFalse(c.hud.hasEditorKey(), "HUD: Editor key (keine Taste)");
        assertFalse(FeatureGate.hudEditorKey(), "die Abfrage der Taste fuer den HUD-Editor in jedem Tick");
        assertFalse(c.inventory.sacks.huntingBoxValue.enabled, "Inventory: Hunting Box value");
        assertFalse(FeatureGate.huntingBoxValue(), "das Lesen der Hunting Box und die Zeilen in der Beschreibung");
        assertFalse(c.inventory.sacks.chestValue.enabled, "Inventory: Chest value");
        assertFalse(FeatureGate.chestValue(), "das Lesen der Seite einer Enderchest oder eines Rucksacks");
        assertFalse(c.inventory.sacks.sackOverview.enabled, "Inventory: Sack overview");
        assertFalse(FeatureGate.sackOverview(), "das Merken der Saecke und der Zusatz im Tooltip von Sell Sacks Now");
        assertFalse(c.inventory.bazaarAuction.auctionDuration.enabled, "Inventory: Auction duration");
        assertFalse(FeatureGate.auctionDuration(), "der Knopf fuer die laengste Zeit und das Vorfuellen des Schildes");
        assertFalse(c.inventory.bazaarAuction.searchOverlay.enableBazaar, "Inventory: Search overlay: Bazaar");
        assertFalse(c.inventory.bazaarAuction.searchOverlay.enableAuctionHouse, "Inventory: Search overlay: Auction House");
        assertFalse(c.inventory.bazaarAuction.searchOverlay.enableIronmanAuctionHouse, "Inventory: Search overlay: Ironman Cosmetics Auction House");
        assertFalse(FeatureGate.searchOverlay(), "das Fenster statt des Suchschildes");
        assertFalse(c.inventory.bazaarAuction.quickSearch.enableBazaar, "Inventory: Quick search: Bazaar");
        assertFalse(c.inventory.bazaarAuction.quickSearch.enableAuctionHouse, "Inventory: Quick search: Auction House");
        assertFalse(FeatureGate.quickSearch(), "die Knoepfe ueber dem Fenster des Basars und des Auktionshauses");
        assertFalse(c.inventory.bazaarAuction.bazaar.customIcons, "Inventory: Bazaar: Custom icons");
        assertFalse(FeatureGate.bazaarCustomIcons(), "die anderen Bilder der Knoepfe im Fenster des Basars");
        assertFalse(c.inventory.heartPerks.enabled, "Inventory: Heart perks");
        assertFalse(FeatureGate.heartPerks(), "die Felder und Stufen in den Fenstern Heart of the Mountain und Heart of the Forest");
        assertFalse(c.inventory.statsTuning.enabled, "Inventory: Stats tuning");
        assertFalse(FeatureGate.statsTuning(), "die Punkte je Wert und die freien Punkte im Fenster Stats Tuning");
        assertFalse(c.inventory.chocolateFactory.enabled, "Inventory: Chocolate Factory");
        assertFalse(FeatureGate.chocolateFactory(), "das Lesen des Fensters /cf und der Kasten mit den Zahlen der Fabrik");
        assertFalse(c.garden.visitorChat.enabled, "Garden: Visitor chat");
        assertFalse(FeatureGate.visitorChat(), "das Ausblenden der Besucher-Zeilen und die kurze Zeile nach OFFER ACCEPTED");
        assertFalse(c.inventory.pets.petExpTooltip.enabled, "Inventory: Pet exp tooltip");
        assertFalse(c.inventory.pets.petExpTooltip.showAlways, "Pet exp tooltip: Show always");
        assertFalse(FeatureGate.petExpTooltip(), "die Frage bei jeder Beschreibung");
        assertFalse(c.garden.pestTimer.enabled, "Garden: Pest Timer, Kasten");
        assertFalse(c.garden.pestTimer.alert, "Garden: Pest Timer, Warnung");
        assertFalse(c.garden.pestTimer.customCooldown, "Garden: Pest Timer, Custom Pest Cooldown");
        assertFalse(FeatureGate.pestTimer(), "das Mitlesen der Chatzeilen und der Tab-Liste");
        assertFalse(c.garden.farmingHud.enabled, "Garden: Farming HUD");
        assertFalse(FeatureGate.farmingHud(), "das Zaehlen der Schlaege auf Erntebloecke und das Lesen von Winkel und Tempo");
        assertFalse(c.guild.party.showPanel, "Guild / Party: Show party panel");
        assertFalse(c.odin.hidePlayersOnlyParty, "Odin: Hide Players, Only party members");
        assertFalse(FeatureGate.partyPanel(), "der Party-Kasten");
        assertFalse(FeatureGate.hidePlayersOnlyParty(), "nur die Party ausblenden");
        assertFalse(FeatureGate.partyRoster(), "das Lesen der Party aus dem Chat");
        assertFalse(FeatureGate.partyAutoList(), "die eigene Abfrage /party list");
        assertFalse(FeatureGate.partyFriends(), "das Lesen der Freundesliste fuer Add Friend");
        assertFalse(c.fishing.frozenBlaze.hidePlayersOnlyParty, "Frozen Blaze: Hide players, Only party members");
        assertFalse(FeatureGate.frozenBlazeOnlyParty(), "nur die Party ausblenden im Frozen-Blaze-Set");
        assertFalse(c.inventory.bookLevel.enabled, "Inventory: Book level");
        assertFalse(FeatureGate.bookLevel(), "die Frage beim Zeichnen jedes Platzes");
        assertFalse(c.inventory.calendarRealTime.enabled, "Inventory: Calendar real time");
        assertFalse(FeatureGate.calendarRealTime(), "die Zeile mit dem Datum unter 'Starts in:' im Kalender");
        assertFalse(c.inventory.pets.petLevel.enabled, "Inventory: Pet level number");
        assertFalse(FeatureGate.petLevel(), "die Frage beim Zeichnen jedes Platzes");
        assertFalse(c.inventory.sacks.sackValue.enabled, "Inventory: Sack value");
        assertFalse(FeatureGate.sackValue(), "das Lesen des Sack-Fensters");
        assertFalse(c.inventory.bazaarAuction.itemSearch.hasKey(), "Inventory: Item search (keine Taste)");
        assertFalse(FeatureGate.itemSearch(), "die Abfrage der Such-Taste in jedem Tick");
        assertFalse(c.mining.corpseTracker.enabled, "Mining: Corpse tracker");
        assertFalse(FeatureGate.corpseTracker(), "das Lesen der Leichen-Chatzeilen");
        assertFalse(FeatureGate.auraSounds(), "die Anfrage bei jedem Ton fuer die Lautstaerke waehrend der Blazing Aura");
        assertFalse(FeatureGate.hookSounds(), "die Anfrage bei jedem Ton fuer die Lautstaerke beim Angeln");
        assertFalse(c.fishing.baitDisplay.enabled, "Fishing: Bait display");
        assertFalse(c.fishing.cocoon.warn, "Fishing: Cocoon title");
        assertFalse(c.fishing.cocoon.share, "Fishing: Cocoon share");
        assertFalse(c.misc.legionBobbin.enabled, "Misc: Legion/Bobbin Overlay");
        assertFalse(FeatureGate.legionBobbin(), "das Zaehlen von Spielern und Haken fuer das Overlay");
        assertFalse(c.dojo.discipline, "Dojo: Discipline helper");
        assertFalse(c.dojo.force, "Dojo: Force helper");
        assertFalse(c.dojo.swiftness, "Dojo: Swiftness helper");
        assertFalse(c.dojo.mastery, "Dojo: Mastery helper");
        assertFalse(c.dojo.control, "Dojo: Control helper");
        assertFalse(c.dojo.tenacity, "Dojo: Tenacity helper");
        assertFalse(c.dojo.stamina, "Dojo: Stamina helper");
        assertFalse(FeatureGate.dojo(), "das Lesen von Master Taos Zeilen im Chat");
        assertFalse(c.mining.reminder.drillRefuel, "Drill fuel");
        assertFalse(FeatureGate.drillRefuel(), "die Zeile zum Auftanken des Drills");
    }

    @Test
    void aFreshConfigNeedsNoneOfTheNewMachinery() {
        assertFalse(FeatureGate.itemChanges(), "der Paket-Kern rechnet nur bei Bedarf");
        assertFalse(FeatureGate.funnyMap(), "die Funny Map (und ihr Abgleich mit Noamm)");
        assertFalse(FeatureGate.forge(), "die Forge-Zeiten");
        assertFalse(FeatureGate.forgeAlert(), "der Forge-Alarm");
        assertFalse(FeatureGate.skillXp(), "der Skill-XP-Zaehler");
        assertFalse(FeatureGate.frozenBlaze(), "die Frozen-Blaze-Erkennung (Set, Aura-Zeitgeber)");
        assertFalse(StarMobTarget.enabled(), "die Stern-Mobs");
        assertFalse(RunicGhostTarget.enabled(), "die Runic Ghosts");
    }
}
