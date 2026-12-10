package com.shokiteufel.shokimod.render.hud;

import com.shokiteufel.shokimod.data.FeatureGate;
import com.shokiteufel.shokimod.data.GameState;
import com.shokiteufel.shokimod.data.ModConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

import java.util.EnumMap;
import java.util.Map;

/**
 * Platziert die Kästen dieser Mod und zeichnet sie.
 *
 * Die Lage wird als Anteil der Bildschirmgröße gespeichert, nicht in Pixeln - sonst
 * wandert der Kasten beim Wechsel der Auflösung oder der GUI-Skalierung aus dem Bild.
 */
public final class SafariHud {

    /** Ein Kasten auf dem Bildschirm. Trägt seine eigene Lage und Größe in der Config */
    public enum Panel {
        PROGRESS, MISSING, CONTEST, NEARBY, GUILD, PROFIT, MINING, PET, PERFORMANCE, SEATRACKER, EFFECTS, SEAHP, DARK_AUCTION, FIRE_VEIL, DEPLOYABLES, FORGE, SKILL_XP, FROZEN_BLAZE, FISHING_HOOK, FISHING_BAIT, SKILL_PROGRESS, SKILL_BAR, BAZAAR_SELL, NPC_LIMIT, ITEM_VALUE, CURRENT_CHAT, VISITOR_LIST, GARDEN_PLOTS, LEGION_BOBBIN, SHOP_VALUE, RECIPE_COST, SACK_VALUE, HUNTING_BOX_VALUE, CRYSTAL_MAP, CHEST_VALUE, PEST_TIMER, CHOCOLATE_FACTORY, FARMING_HUD, PARTY_LIST, UBIK;

        /**
         * Gehört der Kasten zu einer Funktion, die seit der Umstellung auf 26.3 (ab 2.4.10) dazukam? Mit dem 26.3-Schalter aus ruht er ({@link #visible()}); die
         * Schalter der Funktion selbst bleiben dabei, wie sie sind.
         */
        public boolean from263() {
            return switch (this) {
                case FISHING_HOOK, FISHING_BAIT, SKILL_PROGRESS, SKILL_BAR, BAZAAR_SELL, NPC_LIMIT, ITEM_VALUE, CURRENT_CHAT, VISITOR_LIST, GARDEN_PLOTS,
                        LEGION_BOBBIN -> true;
                default -> false;
            };
        }

        /**
         * Liegt der Kasten bei einem Fenster mit Plätzen (Inventar, Kiste, Storage, Skysofts Lager-Übersicht ...) UNTER dem Fenster statt darüber? Skill progress und sein Balken: Sie lagen
         * über dem Storage und verdeckten Gegenstände (Meldung des Users, 4.12.: "exp bar soll unter inv. und storage sein"). Sie stehen weiter da, wo das Fenster sie nicht verdeckt.
         */
        public boolean belowWindows() {
            return this == SKILL_PROGRESS || this == SKILL_BAR;
        }

        /**
         * Lässt sich der Kasten im HUD-Editor ({@code /shoki hud}) verschieben? Der Kasten der Chocolate Factory nicht: Er steht immer an seiner Standardlage, damit der Editor nicht voll wird (Wunsch des
         * Users, 5.12.).
         */
        public boolean editable() {
            return this != CHOCOLATE_FACTORY;
        }

        public boolean visible() {
            // Zuerst der 26.3-Schalter: Ist er aus, wird auch das, was der Kasten sonst fragt (Fenster, Gebiet, Chat), nicht angefasst
            if (from263() && !FeatureGate.update263()) return false;
            ModConfig.SafariCategory c = ModConfig.INSTANCE.safari;
            return switch (this) {
                case PROGRESS -> c.showProgressHud;
                case MISSING -> c.showMissingHud;
                case CONTEST -> c.showContestHud;
                case NEARBY -> ModConfig.INSTANCE.mobVisuals.masterEnabled && ModConfig.INSTANCE.mobVisuals.showNearbyHud;
                case GUILD -> ModConfig.INSTANCE.guild.events.enabled && ModConfig.INSTANCE.guild.events.showHud;
                case PROFIT -> ModConfig.INSTANCE.profit.enabled && ModConfig.INSTANCE.profit.showHud
                        && !(ModConfig.INSTANCE.profit.hideInDungeons && com.shokiteufel.shokimod.handler.DungeonLauf.imDungeon());
                case MINING -> ModConfig.INSTANCE.mining.hud.showHud;
                case PET -> ModConfig.INSTANCE.inventory.pets.petHud.showHud;
                case PERFORMANCE -> ModConfig.INSTANCE.hud.performance.showHud;
                case SEATRACKER -> ModConfig.INSTANCE.fishing.tracker.enabled && ModConfig.INSTANCE.fishing.tracker.showHud
                        && com.shokiteufel.shokimod.handler.SeaCreatureTracker.shownNow();
                case EFFECTS -> ModConfig.INSTANCE.effects.enabled && ModConfig.INSTANCE.effects.showHud
                        && EffectsHud.hasRows();
                // Nur wenn gerade einer in der Nähe steht - im HUD-Editor immer, sonst liesse er sich nicht setzen
                case SEAHP -> ModConfig.INSTANCE.fishing.hp.enabled
                        && (com.shokiteufel.shokimod.handler.SeaCreatureHp.hasRows()
                        || Minecraft.getInstance().gui.screen() instanceof com.shokiteufel.shokimod.gui.HudEditorScreen);
                // Immer oder nur kurz vor der Eröffnung - je nach Einstellung; im HUD-Editor immer
                case DARK_AUCTION -> DarkAuctionHud.shownNow();
                // Während des Zaubers und der Bereit-Anzeige; im HUD-Editor immer
                case FIRE_VEIL -> FireVeilHud.shownNow();
                // Nur mit etwas darin (eigene oder nahe Deployables); im HUD-Editor immer
                case DEPLOYABLES -> DeployableHud.shownNow();
                // Erst, wenn die Forge einmal gelesen wurde; dann auf jeder Map, denn die Zeit liegt gemerkt vor
                case FORGE -> ModConfig.INSTANCE.mining.forge.enabled && ModConfig.INSTANCE.mining.forge.showHud && ForgeHud.hasRows();
                // Erst, wenn die erste Erfahrung gezählt wurde
                case SKILL_XP -> ModConfig.INSTANCE.skillXp.enabled && ModConfig.INSTANCE.skillXp.showHud && SkillXpHud.hasRows();
                // Nur mit dem ganzen Set am Körper; im HUD-Editor immer
                case FROZEN_BLAZE -> FrozenBlazeHud.shownNow();
                // Nur solange der Haken etwas sagt; im HUD-Editor immer
                case FISHING_HOOK -> FishingHookHud.shownNow();
                // Nur mit der Angel in der Hand; im HUD-Editor immer
                case FISHING_BAIT -> FishingBaitHud.shownNow();
                // Nach einem Zugewinn drei Sekunden (mit "Always show" immer); im HUD-Editor immer
                case SKILL_PROGRESS -> SkillProgressHud.shownNow();
                case SKILL_BAR -> SkillBarHud.shownNow();
                // Im Fenster eines Basar-Produkts mit etwas im Inventar; im HUD-Editor immer
                case BAZAAR_SELL -> BazaarSellHud.shownNow();
                // In SkyBlock, solange der Tracker an ist; im HUD-Editor immer
                case NPC_LIMIT -> NpcDayLimitHud.shownNow();
                // Solange die Maus auf einem Gegenstand liegt, der mehr wert ist als sein Grundpreis; im HUD-Editor immer
                case ITEM_VALUE -> EstimatedItemValueHud.shownNow();
                // Bei offenem Chat und zwei Sekunden danach; im HUD-Editor immer
                case CURRENT_CHAT -> CurrentChatHud.shownNow();
                // Im Garden, in der Bazaar Alley und auf dem Hof (je nach Einstellung); im HUD-Editor immer
                case VISITOR_LIST -> VisitorShoppingHud.shownNow();
                // Im Garden; im HUD-Editor immer
                case GARDEN_PLOTS -> GardenPlotsHud.shownNow();
                // In SkyBlock, solange eine Zeile etwas zu sagen hat (Legion oder Bobbin' an der Rüstung); im HUD-Editor immer
                case LEGION_BOBBIN -> LegionBobbinHud.shownNow();
                // Im Fenster eines Händlers mit einer Liste (SkyMart, Pesthunter, Fear Mongerer, Agatha, Miria, Junker Joel, Grand Bakery, Bits Shop); im HUD-Editor immer. Keine 26.3-Funktion: ruht nie mit dem 26.3-Schalter
                case SHOP_VALUE -> ShopValueHud.shownNow();
                // Im Rezept-Fenster eines Gegenstands (Zutaten im 3x3-Feld, Handwerkstisch daneben); im HUD-Editor immer. Keine 26.3-Funktion: ruht nie mit dem 26.3-Schalter
                case RECIPE_COST -> RecipeCostHud.shownNow();
                // Im Fenster eines Sacks mit mindestens einem Posten; im HUD-Editor immer. Keine 26.3-Funktion: ruht nie mit dem 26.3-Schalter
                case SACK_VALUE -> SackValueHud.shownNow();
                // In der Hunting Box mit mindestens einem Shard; im HUD-Editor immer. Keine 26.3-Funktion: ruht nie mit dem 26.3-Schalter
                case HUNTING_BOX_VALUE -> HuntingBoxValueHud.shownNow();
                // In den Crystal Hollows; im HUD-Editor immer. Keine 26.3-Funktion: ruht nie mit dem 26.3-Schalter
                case CRYSTAL_MAP -> CrystalMapHud.shownNow();
                // Auf der Seite einer Enderchest oder eines Rucksacks mit mindestens einem Gegenstand; im HUD-Editor immer. Keine 26.3-Funktion: ruht nie mit dem 26.3-Schalter
                case CHEST_VALUE -> ChestValueHud.shownNow();
                // Im Garden; im HUD-Editor immer. Keine 26.3-Funktion: ruht nie mit dem 26.3-Schalter
                case PEST_TIMER -> PestTimerHud.shownNow();
                // Im Fenster /cf und in den beiden, die ihren Stand weiterzeigen; nicht im HUD-Editor (feste Lage, siehe editable()). Keine 26.3-Funktion: ruht nie mit dem 26.3-Schalter
                case CHOCOLATE_FACTORY -> ChocolateFactoryHud.shownNow();
                // Im Garden mit einem Farming-Werkzeug in der Hand (oder kurz nach dem letzten Schlag); im HUD-Editor immer. Keine 26.3-Funktion: ruht nie mit dem 26.3-Schalter
                case FARMING_HUD -> FarmingHud.shownNow();
                // Solange die Mod eine Party kennt; im HUD-Editor immer. Keine 26.3-Funktion: ruht nie mit dem 26.3-Schalter
                case PARTY_LIST -> PartyHud.shownNow();
                // Je nach Wahl immer (mit der Restzeit) oder nur, wenn Ubik's Cube wieder spielbar ist; im HUD-Editor immer. Keine 26.3-Funktion: ruht nie mit dem 26.3-Schalter
                case UBIK -> UbikHud.shownNow();
            };
        }

        /**
         * Gehört der Kasten hierher?
         *
         * Zuerst zählt, was im HUD-Editor unter "Areas" gewählt wurde. Ist dort nichts
         * gesetzt, gilt die eingebaute Vorgabe: die beiden Safari-Kästen haben außerhalb
         * der Safari nichts zu sagen, der Rest läuft überall in SkyBlock.
         */
        /**
         * Passt der Kasten zu dem, was gerade auf dem Bildschirm ist?
         *
         * Manche Angaben will man nur beim Blick ins Inventar sehen, andere nur
         * draussen. Ohne eigene Wahl gilt: immer.
         */
        /** Wonach im Einstellungsfenster gesucht wird, um bei diesem Kasten zu landen */
        public String settingsSearch() {
            return switch (this) {
                case PROGRESS, MISSING -> "Safari";
                case CONTEST -> "Contest";
                case NEARBY -> "Mob";
                case GUILD -> "Guild";
                case PROFIT -> "Profit Tracker";
                case MINING -> "Mining HUD";
                case PET -> "Pet";
                case PERFORMANCE -> "Performance";
                case SEATRACKER -> "Sea creature";
                case EFFECTS -> "Effects";
                case SEAHP -> "Sea creature HP";
                case DARK_AUCTION -> "Dark Auction";
                case FIRE_VEIL -> "Fire Veil";
                case DEPLOYABLES -> "Time panel";
                case FORGE -> "Forge";
                case SKILL_XP -> "Skill XP";
                case FROZEN_BLAZE -> "Aura timer";
                case FISHING_HOOK -> "Hook display";
                case FISHING_BAIT -> "Bait display";
                case SKILL_PROGRESS -> "Skill progress";
                case SKILL_BAR -> "Skill progress";
                case BAZAAR_SELL -> "Best sell method";
                case NPC_LIMIT -> "NPC Daily Limit";
                case ITEM_VALUE -> "Estimated Item Value";
                case CURRENT_CHAT -> "Current Chat Display";
                case VISITOR_LIST -> "Visitor Shopping List";
                case GARDEN_PLOTS -> "Garden Plots Widget";
                case LEGION_BOBBIN -> "Legion/Bobbin Overlay";
                case SHOP_VALUE -> "NPC Shop Values";
                case RECIPE_COST -> "Recipe cost";
                case SACK_VALUE -> "Sack value";
                case HUNTING_BOX_VALUE -> "Hunting Box value";
                case CRYSTAL_MAP -> "Crystal Hollows map";
                case CHEST_VALUE -> "Chest value";
                case PEST_TIMER -> "Pest timer";
                case CHOCOLATE_FACTORY -> "Chocolate Factory";
                case FARMING_HUD -> "Farming HUD";
                case PARTY_LIST -> "Show party panel";
                case UBIK -> "Ubik's Cube";
            };
        }

        /**
         * Meint "Inventory only" bei diesem Kasten nur das eigene Inventar (das Fenster, das man mit der Taste für das Inventar öffnet) und nicht jedes offene Fenster? Bei der
         * Karte der Plots: Sie stand mit "jedes offene Fenster" auch im Basar, im Auktionshaus und im Handwerks-Fenster (Meldung des Users, 28.11.: "das Plot-Fenster soll sich nur
         * öffnen, wenn das normale Inventar auf ist"). "Outside only" bleibt bei allen Kästen: kein Fenster offen.
         */
        public boolean ownInventoryOnly() {
            return this == GARDEN_PLOTS;
        }

        /**
         * Rein: Zeigt sich ein Kasten bei dieser Wahl?
         *
         * @param when              die Wahl im HUD-Editor
         * @param menuOpen          ob irgendein Fenster außer dem Chat offen ist ({@link SafariHud#menuOpen})
         * @param ownInventoryOpen  ob das eigene Inventar offen ist
         * @param ownInventoryOnly  ob "Inventory only" bei diesem Kasten nur das eigene Inventar meint ({@link #ownInventoryOnly})
         */
        static boolean showsFor(ModConfig.HudCategory.HudWhen when, boolean menuOpen, boolean ownInventoryOpen, boolean ownInventoryOnly) {
            return switch (when) {
                case ALWAYS -> true;
                case WORLD -> !menuOpen;
                case INVENTORY -> ownInventoryOnly ? ownInventoryOpen : menuOpen;
            };
        }

        public boolean showsNow() {
            ModConfig.HudCategory.HudWhen when = ModConfig.INSTANCE.hud.whenFor(name());
            if (when == ModConfig.HudCategory.HudWhen.ALWAYS) return true;
            boolean ownOnly = ownInventoryOnly();
            return showsFor(when, menuOpen(), ownOnly && NearbyOverlay.interactive(), ownOnly);
        }

        public boolean showsHere() {
            Boolean chosen = ModConfig.INSTANCE.hud.allowsHere(name(), GameState.Server.map);
            if (chosen != null) return chosen;
            // Der Mining-Kasten folgt seiner eigenen Einstellung: nur in den Minen, oder
            // überall mit dem zuletzt gelesenen Stand
            if (this == MINING) {
                return ModConfig.INSTANCE.mining.hud.visibility == ModConfig.HudVisibility.EVERYWHERE
                        || com.shokiteufel.shokimod.scanner.MiningState.onMiningIsland();
            }
            if (this == PET) {
                return ModConfig.INSTANCE.inventory.pets.petHud.visibility == ModConfig.HudVisibility.EVERYWHERE
                        || com.shokiteufel.shokimod.scanner.MiningState.onMiningIsland();
            }
            if (this == PERFORMANCE) {
                return ModConfig.INSTANCE.hud.performance.visibility == ModConfig.HudVisibility.EVERYWHERE
                        || com.shokiteufel.shokimod.scanner.MiningState.onMiningIsland();
            }
            return this != PROGRESS && this != MISSING || GameState.Server.isSafari();
        }

        public float x() {
            ModConfig.SafariCategory c = ModConfig.INSTANCE.safari;
            return switch (this) {
                case PROGRESS -> c.progressHudX;
                case MISSING -> c.missingHudX;
                case CONTEST -> c.contestHudX;
                case NEARBY -> ModConfig.INSTANCE.mobVisuals.nearbyHudX;
                case GUILD -> ModConfig.INSTANCE.guild.events.hudX;
                case PROFIT -> ModConfig.INSTANCE.profit.hudX;
                case MINING -> ModConfig.INSTANCE.mining.hud.hudX;
                case PET -> ModConfig.INSTANCE.inventory.pets.petHud.hudX;
                case PERFORMANCE -> ModConfig.INSTANCE.hud.performance.hudX;
                case SEATRACKER -> ModConfig.INSTANCE.fishing.tracker.hudX;
                case EFFECTS -> ModConfig.INSTANCE.effects.hudX;
                case SEAHP -> ModConfig.INSTANCE.fishing.hp.hudX;
                case DARK_AUCTION -> ModConfig.INSTANCE.chat.reminder.darkAuctionHudX;
                case FIRE_VEIL -> ModConfig.INSTANCE.iq.fireVeilHudX;
                case DEPLOYABLES -> ModConfig.INSTANCE.deployables.hud.hudX;
                case FORGE -> ModConfig.INSTANCE.mining.forge.hudX;
                case SKILL_XP -> ModConfig.INSTANCE.skillXp.hudX;
                case FROZEN_BLAZE -> ModConfig.INSTANCE.fishing.frozenBlaze.timerHudX;
                case FISHING_HOOK -> ModConfig.INSTANCE.fishing.hookDisplay.hudX;
                case FISHING_BAIT -> ModConfig.INSTANCE.fishing.baitDisplay.hudX;
                case SKILL_PROGRESS -> ModConfig.INSTANCE.skillProgress.hudX;
                case SKILL_BAR -> ModConfig.INSTANCE.skillProgress.barHudX;
                case BAZAAR_SELL -> ModConfig.INSTANCE.inventory.bazaarAuction.bazaar.hudX;
                case NPC_LIMIT -> ModConfig.INSTANCE.misc.npcLimit.hudX;
                case LEGION_BOBBIN -> ModConfig.INSTANCE.misc.legionBobbin.hudX;
                case ITEM_VALUE -> ModConfig.INSTANCE.inventory.itemValue.hudX;
                case CURRENT_CHAT -> CurrentChatHud.x();
                case VISITOR_LIST -> ModConfig.INSTANCE.garden.shoppingList.hudX;
                case GARDEN_PLOTS -> ModConfig.INSTANCE.garden.plots.hudX;
                case SHOP_VALUE -> ModConfig.INSTANCE.inventory.shopValue.hudX;
                case RECIPE_COST -> ModConfig.INSTANCE.inventory.bazaarAuction.recipeCost.hudX;
                case SACK_VALUE -> ModConfig.INSTANCE.inventory.sacks.sackValue.hudX;
                case HUNTING_BOX_VALUE -> ModConfig.INSTANCE.inventory.sacks.huntingBoxValue.hudX;
                case CHEST_VALUE -> ModConfig.INSTANCE.inventory.sacks.chestValue.hudX;
                case PEST_TIMER -> ModConfig.INSTANCE.garden.pestTimer.hudX;
                case CHOCOLATE_FACTORY -> ModConfig.INSTANCE.inventory.chocolateFactory.hudX;
                case CRYSTAL_MAP -> ModConfig.INSTANCE.mining.map.hudX;
                case FARMING_HUD -> ModConfig.INSTANCE.garden.farmingHud.hudX;
                case PARTY_LIST -> ModConfig.INSTANCE.guild.party.hudX;
                case UBIK -> ModConfig.INSTANCE.chat.reminder.ubikHudX;
            };
        }

        public float y() {
            ModConfig.SafariCategory c = ModConfig.INSTANCE.safari;
            return switch (this) {
                case PROGRESS -> c.progressHudY;
                case MISSING -> c.missingHudY;
                case CONTEST -> c.contestHudY;
                case NEARBY -> ModConfig.INSTANCE.mobVisuals.nearbyHudY;
                case GUILD -> ModConfig.INSTANCE.guild.events.hudY;
                case PROFIT -> ModConfig.INSTANCE.profit.hudY;
                case MINING -> ModConfig.INSTANCE.mining.hud.hudY;
                case PET -> ModConfig.INSTANCE.inventory.pets.petHud.hudY;
                case PERFORMANCE -> ModConfig.INSTANCE.hud.performance.hudY;
                case SEATRACKER -> ModConfig.INSTANCE.fishing.tracker.hudY;
                case EFFECTS -> ModConfig.INSTANCE.effects.hudY;
                case SEAHP -> ModConfig.INSTANCE.fishing.hp.hudY;
                case DARK_AUCTION -> ModConfig.INSTANCE.chat.reminder.darkAuctionHudY;
                case FIRE_VEIL -> ModConfig.INSTANCE.iq.fireVeilHudY;
                case DEPLOYABLES -> ModConfig.INSTANCE.deployables.hud.hudY;
                case FORGE -> ModConfig.INSTANCE.mining.forge.hudY;
                case SKILL_XP -> ModConfig.INSTANCE.skillXp.hudY;
                case FROZEN_BLAZE -> ModConfig.INSTANCE.fishing.frozenBlaze.timerHudY;
                case FISHING_HOOK -> ModConfig.INSTANCE.fishing.hookDisplay.hudY;
                case FISHING_BAIT -> ModConfig.INSTANCE.fishing.baitDisplay.hudY;
                case SKILL_PROGRESS -> ModConfig.INSTANCE.skillProgress.hudY;
                case SKILL_BAR -> ModConfig.INSTANCE.skillProgress.barHudY;
                case BAZAAR_SELL -> ModConfig.INSTANCE.inventory.bazaarAuction.bazaar.hudY;
                case NPC_LIMIT -> ModConfig.INSTANCE.misc.npcLimit.hudY;
                case LEGION_BOBBIN -> ModConfig.INSTANCE.misc.legionBobbin.hudY;
                case ITEM_VALUE -> ModConfig.INSTANCE.inventory.itemValue.hudY;
                case CURRENT_CHAT -> CurrentChatHud.y();
                case VISITOR_LIST -> ModConfig.INSTANCE.garden.shoppingList.hudY;
                case GARDEN_PLOTS -> ModConfig.INSTANCE.garden.plots.hudY;
                case SHOP_VALUE -> ModConfig.INSTANCE.inventory.shopValue.hudY;
                case RECIPE_COST -> ModConfig.INSTANCE.inventory.bazaarAuction.recipeCost.hudY;
                case SACK_VALUE -> ModConfig.INSTANCE.inventory.sacks.sackValue.hudY;
                case HUNTING_BOX_VALUE -> ModConfig.INSTANCE.inventory.sacks.huntingBoxValue.hudY;
                case CHEST_VALUE -> ModConfig.INSTANCE.inventory.sacks.chestValue.hudY;
                case PEST_TIMER -> ModConfig.INSTANCE.garden.pestTimer.hudY;
                case CHOCOLATE_FACTORY -> ModConfig.INSTANCE.inventory.chocolateFactory.hudY;
                case CRYSTAL_MAP -> ModConfig.INSTANCE.mining.map.hudY;
                case FARMING_HUD -> ModConfig.INSTANCE.garden.farmingHud.hudY;
                case PARTY_LIST -> ModConfig.INSTANCE.guild.party.hudY;
                case UBIK -> ModConfig.INSTANCE.chat.reminder.ubikHudY;
            };
        }

        public float scale() {
            ModConfig.SafariCategory c = ModConfig.INSTANCE.safari;
            return switch (this) {
                case PROGRESS -> c.progressHudScale;
                case MISSING -> c.missingHudScale;
                case CONTEST -> c.contestHudScale;
                case NEARBY -> ModConfig.INSTANCE.mobVisuals.nearbyHudScale;
                case GUILD -> ModConfig.INSTANCE.guild.events.hudScale;
                case PROFIT -> ModConfig.INSTANCE.profit.hudScale;
                case MINING -> ModConfig.INSTANCE.mining.hud.hudScale;
                case PET -> ModConfig.INSTANCE.inventory.pets.petHud.hudScale;
                case PERFORMANCE -> ModConfig.INSTANCE.hud.performance.hudScale;
                case SEATRACKER -> ModConfig.INSTANCE.fishing.tracker.hudScale;
                case EFFECTS -> ModConfig.INSTANCE.effects.hudScale;
                case SEAHP -> ModConfig.INSTANCE.fishing.hp.hudScale;
                case DARK_AUCTION -> ModConfig.INSTANCE.chat.reminder.darkAuctionHudScale;
                case FIRE_VEIL -> ModConfig.INSTANCE.iq.fireVeilHudScale;
                case DEPLOYABLES -> ModConfig.INSTANCE.deployables.hud.hudScale;
                case FORGE -> ModConfig.INSTANCE.mining.forge.hudScale;
                case SKILL_XP -> ModConfig.INSTANCE.skillXp.hudScale;
                case FROZEN_BLAZE -> ModConfig.INSTANCE.fishing.frozenBlaze.timerHudScale;
                case FISHING_HOOK -> ModConfig.INSTANCE.fishing.hookDisplay.hudScale;
                case FISHING_BAIT -> ModConfig.INSTANCE.fishing.baitDisplay.hudScale;
                case SKILL_PROGRESS -> ModConfig.INSTANCE.skillProgress.hudScale;
                case SKILL_BAR -> ModConfig.INSTANCE.skillProgress.barHudScale;
                case BAZAAR_SELL -> ModConfig.INSTANCE.inventory.bazaarAuction.bazaar.hudScale;
                case NPC_LIMIT -> ModConfig.INSTANCE.misc.npcLimit.hudScale;
                case LEGION_BOBBIN -> ModConfig.INSTANCE.misc.legionBobbin.hudScale;
                case ITEM_VALUE -> ModConfig.INSTANCE.inventory.itemValue.hudScale;
                case CURRENT_CHAT -> ModConfig.INSTANCE.chatTab.currentChatHudScale;
                case VISITOR_LIST -> ModConfig.INSTANCE.garden.shoppingList.hudScale;
                case GARDEN_PLOTS -> ModConfig.INSTANCE.garden.plots.hudScale;
                case SHOP_VALUE -> ModConfig.INSTANCE.inventory.shopValue.hudScale;
                case RECIPE_COST -> ModConfig.INSTANCE.inventory.bazaarAuction.recipeCost.hudScale;
                case SACK_VALUE -> ModConfig.INSTANCE.inventory.sacks.sackValue.hudScale;
                case HUNTING_BOX_VALUE -> ModConfig.INSTANCE.inventory.sacks.huntingBoxValue.hudScale;
                case CHEST_VALUE -> ModConfig.INSTANCE.inventory.sacks.chestValue.hudScale;
                case PEST_TIMER -> ModConfig.INSTANCE.garden.pestTimer.hudScale;
                case CHOCOLATE_FACTORY -> ModConfig.INSTANCE.inventory.chocolateFactory.hudScale;
                case CRYSTAL_MAP -> ModConfig.INSTANCE.mining.map.hudScale;
                case FARMING_HUD -> ModConfig.INSTANCE.garden.farmingHud.hudScale;
                case PARTY_LIST -> ModConfig.INSTANCE.guild.party.hudScale;
                case UBIK -> ModConfig.INSTANCE.chat.reminder.ubikHudScale;
            };
        }

        public void setPosition(float x, float y) {
            ModConfig.SafariCategory c = ModConfig.INSTANCE.safari;
            switch (this) {
                case PROGRESS -> {
                    c.progressHudX = x;
                    c.progressHudY = y;
                }
                case MISSING -> {
                    c.missingHudX = x;
                    c.missingHudY = y;
                }
                case CONTEST -> {
                    c.contestHudX = x;
                    c.contestHudY = y;
                }
                case NEARBY -> {
                    ModConfig.INSTANCE.mobVisuals.nearbyHudX = x;
                    ModConfig.INSTANCE.mobVisuals.nearbyHudY = y;
                }
                case GUILD -> {
                    ModConfig.INSTANCE.guild.events.hudX = x;
                    ModConfig.INSTANCE.guild.events.hudY = y;
                }
                case PROFIT -> {
                    ModConfig.INSTANCE.profit.hudX = x;
                    ModConfig.INSTANCE.profit.hudY = y;
                }
                case MINING -> {
                    ModConfig.INSTANCE.mining.hud.hudX = x;
                    ModConfig.INSTANCE.mining.hud.hudY = y;
                }
                case PET -> {
                    ModConfig.INSTANCE.inventory.pets.petHud.hudX = x;
                    ModConfig.INSTANCE.inventory.pets.petHud.hudY = y;
                }
                case PERFORMANCE -> {
                    ModConfig.INSTANCE.hud.performance.hudX = x;
                    ModConfig.INSTANCE.hud.performance.hudY = y;
                }
                case SEATRACKER -> {
                    ModConfig.INSTANCE.fishing.tracker.hudX = x;
                    ModConfig.INSTANCE.fishing.tracker.hudY = y;
                }
                case EFFECTS -> {
                    ModConfig.INSTANCE.effects.hudX = x;
                    ModConfig.INSTANCE.effects.hudY = y;
                }
                case SEAHP -> {
                    ModConfig.INSTANCE.fishing.hp.hudX = x;
                    ModConfig.INSTANCE.fishing.hp.hudY = y;
                }
                case DARK_AUCTION -> {
                    ModConfig.INSTANCE.chat.reminder.darkAuctionHudX = x;
                    ModConfig.INSTANCE.chat.reminder.darkAuctionHudY = y;
                }
                case FIRE_VEIL -> {
                    ModConfig.INSTANCE.iq.fireVeilHudX = x;
                    ModConfig.INSTANCE.iq.fireVeilHudY = y;
                }
                case DEPLOYABLES -> {
                    ModConfig.INSTANCE.deployables.hud.hudX = x;
                    ModConfig.INSTANCE.deployables.hud.hudY = y;
                }
                case FORGE -> {
                    ModConfig.INSTANCE.mining.forge.hudX = x;
                    ModConfig.INSTANCE.mining.forge.hudY = y;
                }
                case SKILL_XP -> {
                    ModConfig.INSTANCE.skillXp.hudX = x;
                    ModConfig.INSTANCE.skillXp.hudY = y;
                }
                case FROZEN_BLAZE -> {
                    ModConfig.INSTANCE.fishing.frozenBlaze.timerHudX = x;
                    ModConfig.INSTANCE.fishing.frozenBlaze.timerHudY = y;
                }
                case FISHING_HOOK -> {
                    ModConfig.INSTANCE.fishing.hookDisplay.hudX = x;
                    ModConfig.INSTANCE.fishing.hookDisplay.hudY = y;
                }
                case FISHING_BAIT -> {
                    ModConfig.INSTANCE.fishing.baitDisplay.hudX = x;
                    ModConfig.INSTANCE.fishing.baitDisplay.hudY = y;
                }
                case SKILL_PROGRESS -> {
                    ModConfig.INSTANCE.skillProgress.hudX = x;
                    ModConfig.INSTANCE.skillProgress.hudY = y;
                }
                case SKILL_BAR -> {
                    ModConfig.INSTANCE.skillProgress.barHudX = x;
                    ModConfig.INSTANCE.skillProgress.barHudY = y;
                }
                case BAZAAR_SELL -> {
                    ModConfig.INSTANCE.inventory.bazaarAuction.bazaar.hudX = x;
                    ModConfig.INSTANCE.inventory.bazaarAuction.bazaar.hudY = y;
                }
                case NPC_LIMIT -> {
                    ModConfig.INSTANCE.misc.npcLimit.hudX = x;
                    ModConfig.INSTANCE.misc.npcLimit.hudY = y;
                }
                case ITEM_VALUE -> {
                    ModConfig.INSTANCE.inventory.itemValue.hudX = x;
                    ModConfig.INSTANCE.inventory.itemValue.hudY = y;
                }
                case CURRENT_CHAT -> {
                    ModConfig.INSTANCE.chatTab.currentChatHudX = x;
                    ModConfig.INSTANCE.chatTab.currentChatHudY = y;
                }
                case VISITOR_LIST -> {
                    ModConfig.INSTANCE.garden.shoppingList.hudX = x;
                    ModConfig.INSTANCE.garden.shoppingList.hudY = y;
                }
                case GARDEN_PLOTS -> {
                    ModConfig.INSTANCE.garden.plots.hudX = x;
                    ModConfig.INSTANCE.garden.plots.hudY = y;
                }
                case LEGION_BOBBIN -> {
                    ModConfig.INSTANCE.misc.legionBobbin.hudX = x;
                    ModConfig.INSTANCE.misc.legionBobbin.hudY = y;
                }
                case SHOP_VALUE -> {
                    ModConfig.INSTANCE.inventory.shopValue.hudX = x;
                    ModConfig.INSTANCE.inventory.shopValue.hudY = y;
                }
                case RECIPE_COST -> {
                    ModConfig.INSTANCE.inventory.bazaarAuction.recipeCost.hudX = x;
                    ModConfig.INSTANCE.inventory.bazaarAuction.recipeCost.hudY = y;
                }
                case SACK_VALUE -> {
                    ModConfig.INSTANCE.inventory.sacks.sackValue.hudX = x;
                    ModConfig.INSTANCE.inventory.sacks.sackValue.hudY = y;
                }
                case HUNTING_BOX_VALUE -> {
                    ModConfig.INSTANCE.inventory.sacks.huntingBoxValue.hudX = x;
                    ModConfig.INSTANCE.inventory.sacks.huntingBoxValue.hudY = y;
                }
                case CHEST_VALUE -> {
                    ModConfig.INSTANCE.inventory.sacks.chestValue.hudX = x;
                    ModConfig.INSTANCE.inventory.sacks.chestValue.hudY = y;
                }
                case PEST_TIMER -> {
                    ModConfig.INSTANCE.garden.pestTimer.hudX = x;
                    ModConfig.INSTANCE.garden.pestTimer.hudY = y;
                }
                case CHOCOLATE_FACTORY -> {
                    ModConfig.INSTANCE.inventory.chocolateFactory.hudX = x;
                    ModConfig.INSTANCE.inventory.chocolateFactory.hudY = y;
                }
                case CRYSTAL_MAP -> {
                    ModConfig.INSTANCE.mining.map.hudX = x;
                    ModConfig.INSTANCE.mining.map.hudY = y;
                }
                case FARMING_HUD -> {
                    ModConfig.INSTANCE.garden.farmingHud.hudX = x;
                    ModConfig.INSTANCE.garden.farmingHud.hudY = y;
                }
                case PARTY_LIST -> {
                    ModConfig.INSTANCE.guild.party.hudX = x;
                    ModConfig.INSTANCE.guild.party.hudY = y;
                }
                case UBIK -> {
                    ModConfig.INSTANCE.chat.reminder.ubikHudX = x;
                    ModConfig.INSTANCE.chat.reminder.ubikHudY = y;
                }
            }
        }

        /** Deckkraft des Untergrunds, 0.0 bis 1.0. Die Schrift bleibt davon unberührt */
        public float alpha() {
            ModConfig.SafariCategory c = ModConfig.INSTANCE.safari;
            return switch (this) {
                case PROGRESS -> c.progressHudAlpha;
                case MISSING -> c.missingHudAlpha;
                case CONTEST -> c.contestHudAlpha;
                case NEARBY -> ModConfig.INSTANCE.mobVisuals.nearbyHudAlpha;
                case GUILD -> ModConfig.INSTANCE.guild.events.hudAlpha;
                case PROFIT -> ModConfig.INSTANCE.profit.hudAlpha;
                case MINING -> ModConfig.INSTANCE.mining.hud.hudOpacity;
                case PET -> ModConfig.INSTANCE.inventory.pets.petHud.hudOpacity;
                case PERFORMANCE -> ModConfig.INSTANCE.hud.performance.hudOpacity;
                case SEATRACKER -> ModConfig.INSTANCE.fishing.tracker.hudAlpha;
                case EFFECTS -> ModConfig.INSTANCE.effects.hudAlpha;
                case SEAHP -> ModConfig.INSTANCE.fishing.hp.hudAlpha;
                case DARK_AUCTION -> ModConfig.INSTANCE.chat.reminder.darkAuctionHudAlpha;
                case FIRE_VEIL -> ModConfig.INSTANCE.iq.fireVeilHudAlpha;
                case DEPLOYABLES -> ModConfig.INSTANCE.deployables.hud.hudAlpha;
                case FORGE -> ModConfig.INSTANCE.mining.forge.hudAlpha;
                case SKILL_XP -> ModConfig.INSTANCE.skillXp.hudAlpha;
                case FROZEN_BLAZE -> ModConfig.INSTANCE.fishing.frozenBlaze.timerHudAlpha;
                case FISHING_HOOK -> ModConfig.INSTANCE.fishing.hookDisplay.hudAlpha;
                case FISHING_BAIT -> ModConfig.INSTANCE.fishing.baitDisplay.hudAlpha;
                case SKILL_PROGRESS -> ModConfig.INSTANCE.skillProgress.hudAlpha;
                case SKILL_BAR -> ModConfig.INSTANCE.skillProgress.barHudAlpha;
                case BAZAAR_SELL -> ModConfig.INSTANCE.inventory.bazaarAuction.bazaar.hudAlpha;
                case NPC_LIMIT -> ModConfig.INSTANCE.misc.npcLimit.hudAlpha;
                case LEGION_BOBBIN -> ModConfig.INSTANCE.misc.legionBobbin.hudAlpha;
                case ITEM_VALUE -> ModConfig.INSTANCE.inventory.itemValue.hudAlpha;
                case CURRENT_CHAT -> ModConfig.INSTANCE.chatTab.currentChatHudAlpha;
                case VISITOR_LIST -> ModConfig.INSTANCE.garden.shoppingList.hudAlpha;
                case GARDEN_PLOTS -> ModConfig.INSTANCE.garden.plots.hudAlpha;
                case SHOP_VALUE -> ModConfig.INSTANCE.inventory.shopValue.hudAlpha;
                case RECIPE_COST -> ModConfig.INSTANCE.inventory.bazaarAuction.recipeCost.hudAlpha;
                case SACK_VALUE -> ModConfig.INSTANCE.inventory.sacks.sackValue.hudAlpha;
                case HUNTING_BOX_VALUE -> ModConfig.INSTANCE.inventory.sacks.huntingBoxValue.hudAlpha;
                case CHEST_VALUE -> ModConfig.INSTANCE.inventory.sacks.chestValue.hudAlpha;
                case PEST_TIMER -> ModConfig.INSTANCE.garden.pestTimer.hudAlpha;
                case CHOCOLATE_FACTORY -> ModConfig.INSTANCE.inventory.chocolateFactory.hudAlpha;
                case CRYSTAL_MAP -> ModConfig.INSTANCE.mining.map.hudAlpha;
                case FARMING_HUD -> ModConfig.INSTANCE.garden.farmingHud.hudAlpha;
                case PARTY_LIST -> ModConfig.INSTANCE.guild.party.hudAlpha;
                case UBIK -> ModConfig.INSTANCE.chat.reminder.ubikHudAlpha;
            };
        }

        public void setAlpha(float alpha) {
            ModConfig.SafariCategory c = ModConfig.INSTANCE.safari;
            // Null ist erlaubt: Das nimmt den Kasten weg, nicht den Text. Geschrieben
            // wird ohnehin in voller Deckkraft, die Zahl gilt nur für den Untergrund
            float clamped = Math.clamp(alpha, 0.0f, 1.0f);
            switch (this) {
                case PROGRESS -> c.progressHudAlpha = clamped;
                case MISSING -> c.missingHudAlpha = clamped;
                case CONTEST -> c.contestHudAlpha = clamped;
                case NEARBY -> ModConfig.INSTANCE.mobVisuals.nearbyHudAlpha = clamped;
                case GUILD -> ModConfig.INSTANCE.guild.events.hudAlpha = clamped;
                case PROFIT -> ModConfig.INSTANCE.profit.hudAlpha = clamped;
                case MINING -> ModConfig.INSTANCE.mining.hud.hudOpacity = clamped;
                case PET -> ModConfig.INSTANCE.inventory.pets.petHud.hudOpacity = clamped;
                case PERFORMANCE -> ModConfig.INSTANCE.hud.performance.hudOpacity = clamped;
                case SEATRACKER -> ModConfig.INSTANCE.fishing.tracker.hudAlpha = clamped;
                case EFFECTS -> ModConfig.INSTANCE.effects.hudAlpha = clamped;
                case SEAHP -> ModConfig.INSTANCE.fishing.hp.hudAlpha = clamped;
                case DARK_AUCTION -> ModConfig.INSTANCE.chat.reminder.darkAuctionHudAlpha = clamped;
                case FIRE_VEIL -> ModConfig.INSTANCE.iq.fireVeilHudAlpha = clamped;
                case DEPLOYABLES -> ModConfig.INSTANCE.deployables.hud.hudAlpha = clamped;
                case FORGE -> ModConfig.INSTANCE.mining.forge.hudAlpha = clamped;
                case SKILL_XP -> ModConfig.INSTANCE.skillXp.hudAlpha = clamped;
                case FROZEN_BLAZE -> ModConfig.INSTANCE.fishing.frozenBlaze.timerHudAlpha = clamped;
                case FISHING_HOOK -> ModConfig.INSTANCE.fishing.hookDisplay.hudAlpha = clamped;
                case FISHING_BAIT -> ModConfig.INSTANCE.fishing.baitDisplay.hudAlpha = clamped;
                case SKILL_PROGRESS -> ModConfig.INSTANCE.skillProgress.hudAlpha = clamped;
                case SKILL_BAR -> ModConfig.INSTANCE.skillProgress.barHudAlpha = clamped;
                case BAZAAR_SELL -> ModConfig.INSTANCE.inventory.bazaarAuction.bazaar.hudAlpha = clamped;
                case NPC_LIMIT -> ModConfig.INSTANCE.misc.npcLimit.hudAlpha = clamped;
                case LEGION_BOBBIN -> ModConfig.INSTANCE.misc.legionBobbin.hudAlpha = clamped;
                case ITEM_VALUE -> ModConfig.INSTANCE.inventory.itemValue.hudAlpha = clamped;
                case CURRENT_CHAT -> ModConfig.INSTANCE.chatTab.currentChatHudAlpha = clamped;
                case VISITOR_LIST -> ModConfig.INSTANCE.garden.shoppingList.hudAlpha = clamped;
                case GARDEN_PLOTS -> ModConfig.INSTANCE.garden.plots.hudAlpha = clamped;
                case SHOP_VALUE -> ModConfig.INSTANCE.inventory.shopValue.hudAlpha = clamped;
                case RECIPE_COST -> ModConfig.INSTANCE.inventory.bazaarAuction.recipeCost.hudAlpha = clamped;
                case SACK_VALUE -> ModConfig.INSTANCE.inventory.sacks.sackValue.hudAlpha = clamped;
                case HUNTING_BOX_VALUE -> ModConfig.INSTANCE.inventory.sacks.huntingBoxValue.hudAlpha = clamped;
                case CHEST_VALUE -> ModConfig.INSTANCE.inventory.sacks.chestValue.hudAlpha = clamped;
                case PEST_TIMER -> ModConfig.INSTANCE.garden.pestTimer.hudAlpha = clamped;
                case CHOCOLATE_FACTORY -> ModConfig.INSTANCE.inventory.chocolateFactory.hudAlpha = clamped;
                case CRYSTAL_MAP -> ModConfig.INSTANCE.mining.map.hudAlpha = clamped;
                case FARMING_HUD -> ModConfig.INSTANCE.garden.farmingHud.hudAlpha = clamped;
                case PARTY_LIST -> ModConfig.INSTANCE.guild.party.hudAlpha = clamped;
                case UBIK -> ModConfig.INSTANCE.chat.reminder.ubikHudAlpha = clamped;
            }
        }

        public void setScale(float scale) {
            ModConfig.SafariCategory c = ModConfig.INSTANCE.safari;
            float clamped = Math.clamp(scale, 0.5f, 3.0f);
            switch (this) {
                case PROGRESS -> c.progressHudScale = clamped;
                case MISSING -> c.missingHudScale = clamped;
                case CONTEST -> c.contestHudScale = clamped;
                case NEARBY -> ModConfig.INSTANCE.mobVisuals.nearbyHudScale = clamped;
                case GUILD -> ModConfig.INSTANCE.guild.events.hudScale = clamped;
                case PROFIT -> ModConfig.INSTANCE.profit.hudScale = clamped;
                case MINING -> ModConfig.INSTANCE.mining.hud.hudScale = clamped;
                case PET -> ModConfig.INSTANCE.inventory.pets.petHud.hudScale = clamped;
                case PERFORMANCE -> ModConfig.INSTANCE.hud.performance.hudScale = clamped;
                case SEATRACKER -> ModConfig.INSTANCE.fishing.tracker.hudScale = clamped;
                case EFFECTS -> ModConfig.INSTANCE.effects.hudScale = clamped;
                case SEAHP -> ModConfig.INSTANCE.fishing.hp.hudScale = clamped;
                case DARK_AUCTION -> ModConfig.INSTANCE.chat.reminder.darkAuctionHudScale = clamped;
                case FIRE_VEIL -> ModConfig.INSTANCE.iq.fireVeilHudScale = clamped;
                case DEPLOYABLES -> ModConfig.INSTANCE.deployables.hud.hudScale = clamped;
                case FORGE -> ModConfig.INSTANCE.mining.forge.hudScale = clamped;
                case SKILL_XP -> ModConfig.INSTANCE.skillXp.hudScale = clamped;
                case FROZEN_BLAZE -> ModConfig.INSTANCE.fishing.frozenBlaze.timerHudScale = clamped;
                case FISHING_HOOK -> ModConfig.INSTANCE.fishing.hookDisplay.hudScale = clamped;
                case FISHING_BAIT -> ModConfig.INSTANCE.fishing.baitDisplay.hudScale = clamped;
                case SKILL_PROGRESS -> ModConfig.INSTANCE.skillProgress.hudScale = clamped;
                case SKILL_BAR -> ModConfig.INSTANCE.skillProgress.barHudScale = clamped;
                case BAZAAR_SELL -> ModConfig.INSTANCE.inventory.bazaarAuction.bazaar.hudScale = clamped;
                case NPC_LIMIT -> ModConfig.INSTANCE.misc.npcLimit.hudScale = clamped;
                case LEGION_BOBBIN -> ModConfig.INSTANCE.misc.legionBobbin.hudScale = clamped;
                case ITEM_VALUE -> ModConfig.INSTANCE.inventory.itemValue.hudScale = clamped;
                case CURRENT_CHAT -> ModConfig.INSTANCE.chatTab.currentChatHudScale = clamped;
                case VISITOR_LIST -> ModConfig.INSTANCE.garden.shoppingList.hudScale = clamped;
                case GARDEN_PLOTS -> ModConfig.INSTANCE.garden.plots.hudScale = clamped;
                case SHOP_VALUE -> ModConfig.INSTANCE.inventory.shopValue.hudScale = clamped;
                case RECIPE_COST -> ModConfig.INSTANCE.inventory.bazaarAuction.recipeCost.hudScale = clamped;
                case SACK_VALUE -> ModConfig.INSTANCE.inventory.sacks.sackValue.hudScale = clamped;
                case HUNTING_BOX_VALUE -> ModConfig.INSTANCE.inventory.sacks.huntingBoxValue.hudScale = clamped;
                case CHEST_VALUE -> ModConfig.INSTANCE.inventory.sacks.chestValue.hudScale = clamped;
                case PEST_TIMER -> ModConfig.INSTANCE.garden.pestTimer.hudScale = clamped;
                case CHOCOLATE_FACTORY -> ModConfig.INSTANCE.inventory.chocolateFactory.hudScale = clamped;
                case CRYSTAL_MAP -> ModConfig.INSTANCE.mining.map.hudScale = clamped;
                case FARMING_HUD -> ModConfig.INSTANCE.garden.farmingHud.hudScale = clamped;
                case PARTY_LIST -> ModConfig.INSTANCE.guild.party.hudScale = clamped;
                case UBIK -> ModConfig.INSTANCE.chat.reminder.ubikHudScale = clamped;
            }
        }

        /**
         * Der fertige Kasten, gepuffert.
         *
         * Gezeichnet wird in jedem Bild. Neu gebaut werden muss dafür nichts: die
         * Inhalte ändern sich höchstens im Sekundentakt, das Ausmessen der Zeilen
         * ist aber teuer. Viermal je Sekunde genügt - auch für die Uhr im
         * Contest-Kasten, die im Sekundentakt weiterzählt.
         */
        public HudPanel build() {
            long now = System.currentTimeMillis();
            HudPanel panel = cache.get(this);
            if (panel != null && fresh(now)) {
                return panel;
            }

            panel = rebuild();
            cache.put(this, panel);
            cachedAt.put(this, tickBound() ? tickClock() : now);
            return panel;
        }

        /**
         * Ist der gemerkte Kasten noch aktuell? Meist heißt das: höchstens eine Viertelsekunde alt. Der Zeitkasten
         * des Fire Veil dagegen wird mit jedem Tick neu gebaut und nur dann: So zählen seine Hundertstel gleichmäßig
         * herunter, wie bei IQ, statt im Viertelsekundentakt zu springen.
         */
        private boolean fresh(long now) {
            long at = cachedAt.getOrDefault(this, 0L);
            return tickBound() ? at == tickClock() : now - at < REBUILD_INTERVAL_MILLIS;
        }

        /** Kästen, deren Zahlen mit jedem Tick gleichmäßig herunterlaufen und deshalb mit jedem Tick neu gebaut werden */
        private boolean tickBound() {
            return this == FIRE_VEIL || this == DEPLOYABLES || this == FISHING_HOOK || this == SKILL_BAR || this == FARMING_HUD;
        }

        /** Die Uhr des letzten Ticks, nach der ein tickgebundener Kasten gebaut wird */
        private long tickClock() {
            if (this == FISHING_HOOK) return com.shokiteufel.shokimod.handler.FishingHookDisplay.tickTime();
            if (this == SKILL_BAR) return com.shokiteufel.shokimod.handler.SkillProgress.tickTime();
            if (this == FARMING_HUD) return com.shokiteufel.shokimod.handler.FarmingHudState.tickTime();
            return this == FIRE_VEIL ? com.shokiteufel.shokimod.handler.FireVeil.tickTime()
                    : com.shokiteufel.shokimod.handler.DeployableTimers.tickTime();
        }

        private HudPanel rebuild() {
            return switch (this) {
                case PROGRESS -> ProgressHud.build();
                case MISSING -> MissingHud.build();
                case CONTEST -> ContestHud.build();
                case NEARBY -> NearbyHud.build();
                case GUILD -> GuildEventHud.build();
                case PROFIT -> ProfitHud.build();
                case MINING -> MiningHud.build();
                case PET -> PetHud.build();
                case PERFORMANCE -> PerformanceHud.build();
                case SEATRACKER -> SeaTrackerHud.build();
                case EFFECTS -> EffectsHud.build();
                case SEAHP -> SeaHpHud.build();
                case DARK_AUCTION -> DarkAuctionHud.build();
                case FIRE_VEIL -> FireVeilHud.build();
                case DEPLOYABLES -> DeployableHud.build();
                case FORGE -> ForgeHud.build();
                case SKILL_XP -> SkillXpHud.build();
                case FROZEN_BLAZE -> FrozenBlazeHud.build();
                case FISHING_HOOK -> FishingHookHud.build();
                case FISHING_BAIT -> FishingBaitHud.build();
                case SKILL_PROGRESS -> SkillProgressHud.build();
                case SKILL_BAR -> SkillBarHud.build();
                case BAZAAR_SELL -> BazaarSellHud.build();
                case NPC_LIMIT -> NpcDayLimitHud.build();
                case ITEM_VALUE -> EstimatedItemValueHud.build();
                case CURRENT_CHAT -> CurrentChatHud.build();
                case VISITOR_LIST -> VisitorShoppingHud.build();
                case GARDEN_PLOTS -> GardenPlotsHud.build();
                case LEGION_BOBBIN -> LegionBobbinHud.build();
                case SHOP_VALUE -> ShopValueHud.build();
                case RECIPE_COST -> RecipeCostHud.build();
                case SACK_VALUE -> SackValueHud.build();
                case HUNTING_BOX_VALUE -> HuntingBoxValueHud.build();
                case CHEST_VALUE -> ChestValueHud.build();
                case PEST_TIMER -> PestTimerHud.build();
                case CHOCOLATE_FACTORY -> ChocolateFactoryHud.build();
                case CRYSTAL_MAP -> CrystalMapHud.build();
                case FARMING_HUD -> FarmingHud.build();
                case PARTY_LIST -> PartyHud.build();
                case UBIK -> UbikHud.build();
            };
        }
    }

    /** Höchstens viermal je Sekunde neu bauen */
    private static final long REBUILD_INTERVAL_MILLIS = 250L;

    /**
     * Einmal geholt statt je Bild: values() gibt jedes Mal eine frische Kopie zurück,
     * und diese Schleife läuft in jedem Bild - zweimal, sobald ein Fenster offen ist
     */
    private static final Panel[] PANELS = Panel.values();

    private static final Map<Panel, HudPanel> cache = new EnumMap<>(Panel.class);
    private static final Map<Panel, Long> cachedAt = new EnumMap<>(Panel.class);

    private SafariHud() {
    }

    /** Die Kästen, ohne bei jedem Aufruf eine neue Kopie anzulegen */
    public static Panel[] panels() {
        return PANELS;
    }

    /**
     * Verdeckt das, was gerade offen ist, die Sicht?
     *
     * Der Chat nicht: Er legt sich in eine Ecke, die Welt bleibt sichtbar, und wer
     * etwas tippt, will die Kästen weiter sehen. Ein Inventar oder ein Menü schon.
     *
     * Diese eine Stelle beantwortet die Frage für alle - sonst laufen die
     * Zeichenwege auseinander, und ein Kasten fällt zwischen ihnen hindurch.
     */
    public static boolean menuOpen() {
        net.minecraft.client.gui.screens.Screen offen = Minecraft.getInstance().gui.screen();
        return offen != null
                && !(offen instanceof net.minecraft.client.gui.screens.ChatScreen);
    }

    /** Nach einer Änderung stimmt der gepufferte Kasten nicht mehr */
    public static void invalidate(Panel panel) {
        cache.remove(panel);
    }

    /**
     * Rein: Ist das ein Fenster mit Plätzen (Inventar, Kiste, Basar, das Lager ...)? Dann liegen die Kästen von {@link Panel#belowWindows} unter ihm. Der Chat, das Pausenmenü und die
     * Fenster dieser Mod sind keine. Die Klasse des Fensters, damit es ohne Spiel prüfbar ist.
     */
    public static boolean isWindowWithSlots(Class<?> screen) {
        return screen != null && net.minecraft.client.gui.screens.inventory.AbstractContainerScreen.class.isAssignableFrom(screen);
    }

    /** Ist gerade ein Fenster mit Plätzen offen? */
    public static boolean windowWithSlotsOpen() {
        net.minecraft.client.gui.screens.Screen open = Minecraft.getInstance().gui.screen();
        return open != null && isWindowWithSlots(open.getClass());
    }

    /**
     * Rein: Zeichnet dieser Durchgang den Kasten? Es gibt zwei: den gewöhnlichen (ohne Fenster im Spielbild, mit Fenster über dem Fenster) und den UNTER einem Fenster mit Plätzen
     * ({@code below}), der nur die Kästen von {@link Panel#belowWindows} zeichnet. Mit einem solchen Fenster offen zeichnet der gewöhnliche Durchgang sie nicht, der untere dafür nur sie:
     * Jeder Kasten wird in jedem Bild genau einmal gezeichnet, nie zweimal.
     */
    static boolean drawsInPass(Panel panel, boolean windowWithSlotsOpen, boolean below) {
        boolean lowerBox = windowWithSlotsOpen && panel.belowWindows();
        return below ? lowerBox : !lowerBox;
    }

    /** Beim Spielen: nur was eingeschaltet ist und an diesen Ort gehört */
    public static void render(GuiGraphicsExtractor graphics) {
        renderPass(graphics, false);
    }

    /**
     * Der Durchgang UNTER einem Fenster mit Plätzen: Skill progress und sein Balken. Er läuft im gewöhnlichen Spielbild (HudRenderer), das immer unter dem Fenster liegt - dort, wo bei offenem
     * Fenster sonst nichts mehr gezeichnet wird.
     */
    public static void renderBelowWindows(GuiGraphicsExtractor graphics) {
        renderPass(graphics, true);
    }

    private static void renderPass(GuiGraphicsExtractor graphics, boolean below) {
        Minecraft client = Minecraft.getInstance();
        if (client.player == null || client.gui.hud.isHidden()) return;
        if (!GameState.Server.isSkyblock()) return;

        boolean windowOpen = windowWithSlotsOpen();
        for (Panel panel : PANELS) {
            if (!drawsInPass(panel, windowOpen, below)) continue;
            drawIfShown(graphics, client, panel);
        }
    }

    /**
     * Rein: Zeichnet dieser Durchgang den Kasten, wenn eine Lager-Übersicht (Skysofts Storage Overlay) das Fenster verdeckt? Es gibt zwei: den HINTER der Übersicht ({@code behind}) mit allen Kästen
     * außer Chest value und den DAVOR nur mit Chest value (Wunsch des Users, 5.12.: "von dem ganzen HUD soll alles hinter dem Storage overlay sein, nur die Chest value davor"). Skill progress und sein
     * Balken ({@link Panel#belowWindows}) liegen schon im Durchgang unter dem Fenster und fehlen in beiden. Jeder Kasten ist so in genau einem Durchgang: unter dem Fenster, dahinter oder davor.
     */
    static boolean drawsAtStorage(Panel panel, boolean behind) {
        if (panel.belowWindows()) return false;
        boolean front = panel == Panel.CHEST_VALUE;
        return behind ? !front : front;
    }

    /** Hinter der Lager-Übersicht: alle Kästen außer Chest value (und Skill progress, der unter dem Fenster liegt) */
    public static void renderBehindOverlay(GuiGraphicsExtractor graphics) {
        renderAtStorage(graphics, true);
    }

    /** Vor der Lager-Übersicht: nur Chest value */
    public static void renderFrontOverlay(GuiGraphicsExtractor graphics) {
        renderAtStorage(graphics, false);
    }

    private static void renderAtStorage(GuiGraphicsExtractor graphics, boolean behind) {
        Minecraft client = Minecraft.getInstance();
        if (client.player == null || client.gui.hud.isHidden()) return;
        if (!GameState.Server.isSkyblock()) return;

        for (Panel panel : PANELS) {
            if (!drawsAtStorage(panel, behind)) continue;
            drawIfShown(graphics, client, panel);
        }
    }

    /** Zeichnet den Kasten, wenn er an ist, hierher gehört und etwas zu zeigen hat */
    private static void drawIfShown(GuiGraphicsExtractor graphics, Minecraft client, Panel panel) {
        if (!panel.visible() || !panel.showsHere() || !panel.showsNow()) return;
        // Der Gilden-Kasten nur, wenn es etwas zu zeigen gibt: ein laufendes Event, oder
        // ein angekündigtes, sofern die Einstellung das will. "No event running" in der
        // Ecke sagt nichts, was man wissen müsste. Hier und nicht in build(): Der
        // HUD-Editor baut den Kasten auch - dort muss er zum Platzieren sichtbar bleiben
        if (panel == Panel.GUILD && !com.shokiteufel.shokimod.handler.GuildEvents.panelWanted()) return;
        draw(graphics, client.font, panel, panel.build());
        // Das Menü des Party-Kastens (Rechtsklick auf einen Namen) gleich danach: Der Kasten ist der letzte der Liste, es liegt also über allen
        if (panel == Panel.PARTY_LIST) PartyHud.drawMenu(graphics, client);
    }

    /** Zeichnet einen Kasten an seiner Stelle, in seiner Größe */
    public static void draw(GuiGraphicsExtractor graphics, Font font, Panel panel, HudPanel content) {
        if (content.isEmpty()) return;

        // NPC Shop Values neben dem Fenster: so klein wie nötig, damit er nicht auf das Fenster ragt
        // Recipe cost über dem Fenster: so klein wie nötig, damit er in den Platz über dem Fenster passt
        // Sack value neben dem Fenster eines Sacks: ebenso
        float scale = panel == Panel.SHOP_VALUE ? ShopValueHud.effectiveScale(panel)
                : panel == Panel.RECIPE_COST ? RecipeCostHud.effectiveScale(panel)
                : panel == Panel.SACK_VALUE ? SackValueHud.effectiveScale(panel)
                : panel == Panel.HUNTING_BOX_VALUE ? HuntingBoxValueHud.effectiveScale(panel)
                : panel == Panel.CHEST_VALUE ? ChestValueHud.effectiveScale(panel) : panel.scale();
        int x = originX(panel);
        // Die Einkaufsliste der Besucher bei offenem Fenster: links neben dem Fenster, nie darauf
        if (panel == Panel.VISITOR_LIST) {
            VisitorShoppingHud.Placement placed = VisitorShoppingHud.placement(content, font);
            x = placed.x();
            scale = placed.scale();
        }
        graphics.pose().pushMatrix();
        graphics.pose().translate(x, originY(panel));
        graphics.pose().scale(scale, scale);
        // Einmal zeichnen, nicht zweimal.
        //
        // Der Kasten wird ohnehin nur einmal je Bild gezeichnet: ohne offenes Fenster
        // im gewöhnlichen Durchgang, mit offenem Fenster über dem Fenster - der
        // gewöhnliche Durchgang hört dann vorher auf (HudRenderer). Eine zweite Lage
        // macht die Schrift nicht kräftiger, sondern matschiger: der dunkle Umriss des
        // zweiten Durchgangs legt sich auf die Ränder der Schrift des ersten
        content.render(graphics, font, 0, 0, panel.alpha());
        graphics.pose().popMatrix();
    }

    public static int originX(Panel panel) {
        // NPC Shop Values steht je nach Einstellung dicht links neben dem Fenster des Händlers
        if (panel == Panel.SHOP_VALUE) {
            Integer anchored = ShopValueHud.anchoredX(panel);
            if (anchored != null) return anchored;
        }
        // Recipe cost steht je nach Einstellung dicht über dem Rezept-Fenster
        if (panel == Panel.RECIPE_COST) {
            Integer anchored = RecipeCostHud.anchoredX(panel);
            if (anchored != null) return anchored;
        }
        // Sack value steht je nach Einstellung dicht links neben dem Fenster des Sacks
        if (panel == Panel.SACK_VALUE) {
            Integer anchored = SackValueHud.anchoredX(panel);
            if (anchored != null) return anchored;
        }
        // Hunting Box value steht je nach Einstellung dicht links neben dem Fenster der Box
        if (panel == Panel.HUNTING_BOX_VALUE) {
            Integer anchored = HuntingBoxValueHud.anchoredX(panel);
            if (anchored != null) return anchored;
        }
        // Chest value steht je nach Einstellung dicht links neben dem Fenster der Seite
        if (panel == Panel.CHEST_VALUE) {
            Integer anchored = ChestValueHud.anchoredX(panel);
            if (anchored != null) return anchored;
        }
        return Math.round(panel.x() * Minecraft.getInstance().getWindow().getGuiScaledWidth());
    }

    public static int originY(Panel panel) {
        if (panel == Panel.SHOP_VALUE) {
            Integer anchored = ShopValueHud.anchoredY();
            if (anchored != null) return anchored;
        }
        if (panel == Panel.RECIPE_COST) {
            Integer anchored = RecipeCostHud.anchoredY(panel);
            if (anchored != null) return anchored;
        }
        if (panel == Panel.SACK_VALUE) {
            Integer anchored = SackValueHud.anchoredY();
            if (anchored != null) return anchored;
        }
        if (panel == Panel.HUNTING_BOX_VALUE) {
            Integer anchored = HuntingBoxValueHud.anchoredY();
            if (anchored != null) return anchored;
        }
        if (panel == Panel.CHEST_VALUE) {
            Integer anchored = ChestValueHud.anchoredY();
            if (anchored != null) return anchored;
        }
        return Math.round(panel.y() * Minecraft.getInstance().getWindow().getGuiScaledHeight());
    }

    /** Größe des Kastens auf dem Bildschirm, mit Skalierung */
    public static int scaledWidth(Panel panel, HudPanel content, Font font) {
        return Math.round(content.width(font) * panel.scale());
    }

    public static int scaledHeight(Panel panel, HudPanel content) {
        return Math.round(content.height() * panel.scale());
    }
}
