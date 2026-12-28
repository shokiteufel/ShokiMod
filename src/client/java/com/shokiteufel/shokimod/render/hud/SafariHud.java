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
 * Places the panels of this mod and draws them.
 *
 * The position is stored as a share of the screen size, not in pixels - otherwise
 * the panel wanders out of the picture when the resolution or the GUI scaling changes.
 */
public final class SafariHud {

    /** A panel on the screen. Carries its own position and size in the config */
    public enum Panel {
        PROGRESS, MISSING, CONTEST, NEARBY, GUILD, PROFIT, MINING, PET, PERFORMANCE, SEATRACKER, EFFECTS, SEAHP, DARK_AUCTION, FIRE_VEIL, DEPLOYABLES, FORGE, SKILL_XP, FROZEN_BLAZE, FISHING_HOOK, FISHING_BAIT, SKILL_PROGRESS, SKILL_BAR, BAZAAR_SELL, NPC_LIMIT, ITEM_VALUE, CURRENT_CHAT, VISITOR_LIST, GARDEN_PLOTS, LEGION_BOBBIN, SHOP_VALUE, RECIPE_COST, SACK_VALUE, HUNTING_BOX_VALUE, CRYSTAL_MAP, CHEST_VALUE, PEST_TIMER, CHOCOLATE_FACTORY, FARMING_HUD, PARTY_LIST, UBIK, TREASURE;

        /**
         * Does the panel belong to a feature that was added since the migration to 26.3 (from 2.4.10 on)? With the 26.3 switch off it is dormant ({@link #visible()}); the
         * switches of the feature itself stay as they are.
         */
        public boolean from263() {
            return switch (this) {
                case FISHING_HOOK, FISHING_BAIT, SKILL_PROGRESS, SKILL_BAR, BAZAAR_SELL, NPC_LIMIT, ITEM_VALUE, CURRENT_CHAT, VISITOR_LIST, GARDEN_PLOTS,
                        LEGION_BOBBIN -> true;
                default -> false;
            };
        }

        /**
         * With a window with slots (inventory, chest, Storage, Skysoft's storage overview ...), does the panel lie BELOW the window instead of above it? Skill progress and its bar: they lay
         * over the Storage and covered items (the user's report, 4.12.: "exp bar should be below inv. and storage"). They are still there where the window does not cover them.
         */
        public boolean belowWindows() {
            return this == SKILL_PROGRESS || this == SKILL_BAR;
        }

        /**
         * Can the panel be moved in the HUD editor ({@code /shoki hud})? The panel of the Chocolate Factory cannot: it always stands at its default position, so that the editor does not get full (the user's
         * request, 5.12.).
         */
        public boolean editable() {
            return this != CHOCOLATE_FACTORY;
        }

        public boolean visible() {
            // First the 26.3 switch: if it is off, what the panel otherwise asks for (window, area, chat) is not touched either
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
                // Only if one is currently standing nearby - in the HUD editor always, otherwise it could not be placed
                case SEAHP -> ModConfig.INSTANCE.fishing.hp.enabled
                        && (com.shokiteufel.shokimod.handler.SeaCreatureHp.hasRows()
                        || Minecraft.getInstance().gui.screen() instanceof com.shokiteufel.shokimod.gui.HudEditorScreen);
                // Always or only shortly before the opening - depending on the setting; in the HUD editor always
                case DARK_AUCTION -> DarkAuctionHud.shownNow();
                // During the spell and the ready display; in the HUD editor always
                case FIRE_VEIL -> FireVeilHud.shownNow();
                // Only with something in it (own or nearby Deployables); in the HUD editor always
                case DEPLOYABLES -> DeployableHud.shownNow();
                // Only once the Forge has been read; then on every map, because the time is remembered
                case FORGE -> ModConfig.INSTANCE.mining.forge.enabled && ModConfig.INSTANCE.mining.forge.showHud && ForgeHud.hasRows();
                // Only once the first experience has been counted
                case SKILL_XP -> ModConfig.INSTANCE.skillXp.enabled && ModConfig.INSTANCE.skillXp.showHud && SkillXpHud.hasRows();
                // Only with the whole set on the body; in the HUD editor always
                case FROZEN_BLAZE -> FrozenBlazeHud.shownNow();
                // Only while the bobber says something; in the HUD editor always
                case FISHING_HOOK -> FishingHookHud.shownNow();
                // Only with the fishing rod in hand; in the HUD editor always
                case FISHING_BAIT -> FishingBaitHud.shownNow();
                // Three seconds after a gain (with "Always show" always); in the HUD editor always
                case SKILL_PROGRESS -> SkillProgressHud.shownNow();
                case SKILL_BAR -> SkillBarHud.shownNow();
                // In the window of a Bazaar product with something in the inventory; in the HUD editor always
                case BAZAAR_SELL -> BazaarSellHud.shownNow();
                // In SkyBlock, as long as the tracker is on; in the HUD editor always
                case NPC_LIMIT -> NpcDayLimitHud.shownNow();
                // As long as the mouse is on an item that is worth more than its base price; in the HUD editor always
                case ITEM_VALUE -> EstimatedItemValueHud.shownNow();
                // With the chat open and two seconds after; in the HUD editor always
                case CURRENT_CHAT -> CurrentChatHud.shownNow();
                // In the Garden, in the Bazaar Alley and on the farm (depending on the setting); in the HUD editor always
                case VISITOR_LIST -> VisitorShoppingHud.shownNow();
                // In the Garden; in the HUD editor always
                case GARDEN_PLOTS -> GardenPlotsHud.shownNow();
                // In SkyBlock, as long as a line has something to say (Legion or Bobbin' on the armour); in the HUD editor always
                case LEGION_BOBBIN -> LegionBobbinHud.shownNow();
                // In the window of a merchant with a list (SkyMart, Pesthunter, Fear Mongerer, Agatha, Miria, Junker Joel, Grand Bakery, Bits Shop); in the HUD editor always. Not a 26.3 feature: never dormant with the 26.3 switch
                case SHOP_VALUE -> ShopValueHud.shownNow();
                // In the recipe window of an item (ingredients in the 3x3 grid, crafting table next to it); in the HUD editor always. Not a 26.3 feature: never dormant with the 26.3 switch
                case RECIPE_COST -> RecipeCostHud.shownNow();
                // In the window of a sack with at least one item; in the HUD editor always. Not a 26.3 feature: never dormant with the 26.3 switch
                case SACK_VALUE -> SackValueHud.shownNow();
                // In the Hunting Box with at least one shard; in the HUD editor always. Not a 26.3 feature: never dormant with the 26.3 switch
                case HUNTING_BOX_VALUE -> HuntingBoxValueHud.shownNow();
                // In the Crystal Hollows; in the HUD editor always. Not a 26.3 feature: never dormant with the 26.3 switch
                case CRYSTAL_MAP -> CrystalMapHud.shownNow();
                // On the page of an ender chest or a backpack with at least one item; in the HUD editor always. Not a 26.3 feature: never dormant with the 26.3 switch
                case CHEST_VALUE -> ChestValueHud.shownNow();
                // In the Garden; in the HUD editor always. Not a 26.3 feature: never dormant with the 26.3 switch
                case PEST_TIMER -> PestTimerHud.shownNow();
                // In the /cf window and in the two that keep showing its state; not in the HUD editor (fixed position, see editable()). Not a 26.3 feature: never dormant with the 26.3 switch
                case CHOCOLATE_FACTORY -> ChocolateFactoryHud.shownNow();
                // In the Garden with a farming tool in hand (or shortly after the last swing); in the HUD editor always. Not a 26.3 feature: never dormant with the 26.3 switch
                case FARMING_HUD -> FarmingHud.shownNow();
                // As long as the mod knows a party; in the HUD editor always. Not a 26.3 feature: never dormant with the 26.3 switch
                case PARTY_LIST -> PartyHud.shownNow();
                // Depending on the choice always (with the remaining time) or only when Ubik's Cube is playable again; in the HUD editor always. Not a 26.3 feature: never dormant with the 26.3 switch
                case UBIK -> UbikHud.shownNow();
                // As long as the tracker and its panel are on; a feature of its own, never dormant with the 26.3 switch
                case TREASURE -> TreasureHud.shownNow();
            };
        }

        /**
         * Does the panel belong here?
         *
         * First what was chosen in the HUD editor under "Areas" counts. If nothing is
         * set there, the built-in default applies: the two safari panels have nothing to say
         * outside the safari, the rest runs everywhere in SkyBlock.
         */
        /**
         * Does the panel fit what is currently on the screen?
         *
         * Some information you only want to see when looking into the inventory, other information only
         * outside. Without your own choice the following applies: always.
         */
        /** What is searched for in the settings window in order to end up at this panel */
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
                case TREASURE -> "Treasure tracker";
            };
        }

        /**
         * With this panel, does "Inventory only" mean only your own inventory (the window you open with the inventory key) and not every open window? With the
         * plot map: with "every open window" it also stood in the Bazaar, in the Auction House and in the crafting window (the user's report, 28.11.: "the plot window should only
         * open when the normal inventory is open"). "Outside only" stays the same for all panels: no window open.
         */
        public boolean ownInventoryOnly() {
            return this == GARDEN_PLOTS;
        }

        /**
         * Pure: does a panel show with this choice?
         *
         * @param when              the choice in the HUD editor
         * @param menuOpen          whether any window other than the chat is open ({@link SafariHud#menuOpen})
         * @param ownInventoryOpen  whether your own inventory is open
         * @param ownInventoryOnly  whether "Inventory only" means only your own inventory for this panel ({@link #ownInventoryOnly})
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
            // The mining panel follows its own setting: only in the mines, or
            // everywhere with the last read state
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
                case TREASURE -> ModConfig.INSTANCE.fishing.treasure.hudX;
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
                case TREASURE -> ModConfig.INSTANCE.fishing.treasure.hudY;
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
                case TREASURE -> ModConfig.INSTANCE.fishing.treasure.hudScale;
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
                case TREASURE -> {
                    ModConfig.INSTANCE.fishing.treasure.hudX = x;
                    ModConfig.INSTANCE.fishing.treasure.hudY = y;
                }
            }
        }

        /** Opacity of the background, 0.0 to 1.0. The text remains unaffected by it */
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
                case TREASURE -> ModConfig.INSTANCE.fishing.treasure.hudAlpha;
            };
        }

        public void setAlpha(float alpha) {
            ModConfig.SafariCategory c = ModConfig.INSTANCE.safari;
            // Zero is allowed: that takes away the panel, not the text. Writing
            // is done in full opacity anyway, the number only applies to the background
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
                case TREASURE -> ModConfig.INSTANCE.fishing.treasure.hudAlpha = clamped;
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
                case TREASURE -> ModConfig.INSTANCE.fishing.treasure.hudScale = clamped;
            }
        }

        /**
         * The finished panel, buffered.
         *
         * Drawing happens in every frame. Nothing has to be rebuilt for that: the
         * contents change at most once a second, but measuring the lines
         * is expensive. Four times a second is enough - also for the clock in the
         * contest panel, which counts on in seconds.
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
         * Is the remembered panel still current? Mostly that means: at most a quarter of a second old. The time panel
         * of the Fire Veil, however, is rebuilt with every tick and only then: this way its hundredths count down
         * evenly, as with IQ, instead of jumping in quarter-second steps.
         */
        private boolean fresh(long now) {
            long at = cachedAt.getOrDefault(this, 0L);
            return tickBound() ? at == tickClock() : now - at < REBUILD_INTERVAL_MILLIS;
        }

        /** Panels whose numbers run down evenly with every tick and are therefore rebuilt with every tick */
        private boolean tickBound() {
            return this == FIRE_VEIL || this == DEPLOYABLES || this == FISHING_HOOK || this == SKILL_BAR || this == FARMING_HUD;
        }

        /** The clock of the last tick, after which a tick-bound panel is built */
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
                case TREASURE -> TreasureHud.build();
            };
        }
    }

    /** Rebuild at most four times a second */
    private static final long REBUILD_INTERVAL_MILLIS = 250L;

    /**
     * Fetched once instead of per frame: values() returns a fresh copy every time,
     * and this loop runs in every frame - twice as soon as a window is open
     */
    private static final Panel[] PANELS = Panel.values();

    private static final Map<Panel, HudPanel> cache = new EnumMap<>(Panel.class);
    private static final Map<Panel, Long> cachedAt = new EnumMap<>(Panel.class);

    private SafariHud() {
    }

    /** The panels, without creating a new copy on every call */
    public static Panel[] panels() {
        return PANELS;
    }

    /**
     * Does what is currently open block the view?
     *
     * The chat does not: it sits in a corner, the world stays visible, and whoever
     * types something wants to keep seeing the panels. An inventory or a menu does.
     *
     * This one place answers the question for everyone - otherwise the
     * drawing paths diverge, and a panel falls through between them.
     */
    public static boolean menuOpen() {
        net.minecraft.client.gui.screens.Screen offen = Minecraft.getInstance().gui.screen();
        return offen != null
                && !(offen instanceof net.minecraft.client.gui.screens.ChatScreen);
    }

    /** After a change the buffered panel is no longer correct */
    public static void invalidate(Panel panel) {
        cache.remove(panel);
    }

    /**
     * Pure: is this a window with slots (inventory, chest, Bazaar, the storage ...)? Then the panels of {@link Panel#belowWindows} lie below it. The chat, the pause menu and the
     * windows of this mod are not. The class of the window, so that it can be tested without the game.
     */
    public static boolean isWindowWithSlots(Class<?> screen) {
        return screen != null && net.minecraft.client.gui.screens.inventory.AbstractContainerScreen.class.isAssignableFrom(screen);
    }

    /** Is a window with slots currently open? */
    public static boolean windowWithSlotsOpen() {
        net.minecraft.client.gui.screens.Screen open = Minecraft.getInstance().gui.screen();
        return open != null && isWindowWithSlots(open.getClass());
    }

    /**
     * Pure: does this pass draw the panel? There are two: the ordinary one (without a window in the game picture, with a window above the window) and the one BELOW a window with slots
     * ({@code below}), which only draws the panels of {@link Panel#belowWindows}. With such a window open the ordinary pass does not draw them, the lower one in turn only them:
     * every panel is drawn exactly once in every frame, never twice.
     */
    static boolean drawsInPass(Panel panel, boolean windowWithSlotsOpen, boolean below) {
        boolean lowerBox = windowWithSlotsOpen && panel.belowWindows();
        return below ? lowerBox : !lowerBox;
    }

    /** While playing: only what is switched on and belongs in this place */
    public static void render(GuiGraphicsExtractor graphics) {
        renderPass(graphics, false);
    }

    /**
     * The pass BELOW a window with slots: Skill progress and its bar. It runs in the ordinary game picture (HudRenderer), which always lies below the window - there, where with an open
     * window otherwise nothing is drawn anymore.
     */
    public static void renderBelowWindows(GuiGraphicsExtractor graphics) {
        renderPass(graphics, true);
    }

    private static void renderPass(GuiGraphicsExtractor graphics, boolean below) {
        Minecraft client = Minecraft.getInstance();
        if (client.player == null || client.gui.hud.isHidden()) return;
        if (!GameState.Server.isSkyblock()) return;

        boolean windowOpen = windowWithSlotsOpen();
        WindowRoom.Window window = windowOpen && !below ? WindowRoom.open() : null;
        for (Panel panel : PANELS) {
            if (!drawsInPass(panel, windowOpen, below)) continue;
            drawIfShown(graphics, client, panel, window);
        }
    }

    /**
     * Pure: does this pass draw the panel when a storage overview (Skysoft's Storage Overlay) covers the window? There are two: the one BEHIND the overview ({@code behind}) with all panels
     * except Chest value and the one IN FRONT only with Chest value (the user's request, 5.12.: "of the whole HUD everything should be behind the Storage overlay, only the Chest value in front of it"). Skill progress and its
     * bar ({@link Panel#belowWindows}) are already in the pass below the window and are missing in both. This way every panel is in exactly one pass: below the window, behind or in front.
     */
    static boolean drawsAtStorage(Panel panel, boolean behind) {
        if (panel.belowWindows()) return false;
        boolean front = panel == Panel.CHEST_VALUE;
        return behind ? !front : front;
    }

    /** Behind the storage overview: all panels except Chest value (and Skill progress, which lies below the window) */
    public static void renderBehindOverlay(GuiGraphicsExtractor graphics) {
        renderAtStorage(graphics, true);
    }

    /** In front of the storage overview: only Chest value */
    public static void renderFrontOverlay(GuiGraphicsExtractor graphics) {
        renderAtStorage(graphics, false);
    }

    private static void renderAtStorage(GuiGraphicsExtractor graphics, boolean behind) {
        Minecraft client = Minecraft.getInstance();
        if (client.player == null || client.gui.hud.isHidden()) return;
        if (!GameState.Server.isSkyblock()) return;

        for (Panel panel : PANELS) {
            if (!drawsAtStorage(panel, behind)) continue;
            drawIfShown(graphics, client, panel, null);
        }
    }

    /** Draws the panel if it is on, belongs here and has something to show. "window": the open window it must stay clear of, null without one */
    private static void drawIfShown(GuiGraphicsExtractor graphics, Minecraft client, Panel panel, WindowRoom.Window window) {
        if (!panel.visible() || !panel.showsHere() || !panel.showsNow()) return;
        // The guild panel only if there is something to show: a running event, or
        // an announced one, provided the setting wants that. "No event running" in the
        // corner says nothing one would need to know. Here and not in build(): the
        // HUD editor builds the panel too - there it has to stay visible for placing
        if (panel == Panel.GUILD && !com.shokiteufel.shokimod.handler.GuildEvents.panelWanted()) return;
        draw(graphics, client.font, panel, panel.build(), window);
        // The menu of the party panel (right-click on a name) right afterwards: the panel is the last in the list, so it lies above all of them
        if (panel == Panel.PARTY_LIST) PartyHud.drawMenu(graphics, client);
    }

    /** The panels that gave way to the open window, with the place where they were drawn last: clicks have to look there too */
    private static final Map<Panel, WindowRoom.Spot> moved = new EnumMap<>(Panel.class);
    private static final WindowRoom.Spot AWAY = new WindowRoom.Spot(-100_000, -100_000, 1);

    /** The place a panel had to take because of the open window, null if it stands where it always does */
    private static WindowRoom.Spot movedTo(Panel panel) {
        WindowRoom.Spot spot = moved.get(panel);
        return spot != null && windowWithSlotsOpen() ? spot : null;
    }

    /** The size a panel is drawn in right now; "own" is the one it has without giving way to a window */
    public static float scaleNow(Panel panel, float own) {
        WindowRoom.Spot spot = movedTo(panel);
        return spot == null ? own : spot.scale();
    }

    /** Does the panel make room by itself, or is it wanted over the window? */
    private static boolean staysOnWindow(Panel panel) {
        return panel == Panel.VISITOR_LIST || panel == Panel.FISHING_HOOK && ModConfig.INSTANCE.fishing.hookDisplay.showOverInventory;
    }

    /** Draws a panel at its place, in its size */
    public static void draw(GuiGraphicsExtractor graphics, Font font, Panel panel, HudPanel content) {
        draw(graphics, font, panel, content, null);
    }

    private static void draw(GuiGraphicsExtractor graphics, Font font, Panel panel, HudPanel content, WindowRoom.Window window) {
        moved.remove(panel);
        if (content.isEmpty()) return;

        // NPC Shop Values next to the window: as small as necessary so that it does not protrude onto the window
        // Recipe cost above the window: as small as necessary so that it fits into the space above the window
        // Sack value next to the window of a sack: likewise
        float scale = panel == Panel.SHOP_VALUE ? ShopValueHud.effectiveScale(panel)
                : panel == Panel.RECIPE_COST ? RecipeCostHud.effectiveScale(panel)
                : panel == Panel.SACK_VALUE ? SackValueHud.effectiveScale(panel)
                : panel == Panel.HUNTING_BOX_VALUE ? HuntingBoxValueHud.effectiveScale(panel)
                : panel == Panel.CHEST_VALUE ? ChestValueHud.effectiveScale(panel) : panel.scale();
        float x = originX(panel), y = originY(panel);
        // The shopping list of the visitors with an open window: to the left of the window, never on it
        if (panel == Panel.VISITOR_LIST) {
            VisitorShoppingHud.Placement placed = VisitorShoppingHud.placement(content, font);
            x = placed.x();
            scale = placed.scale();
        }
        if (window != null && !staysOnWindow(panel)) {
            WindowRoom.Spot own = new WindowRoom.Spot(x, y, scale);
            WindowRoom.Spot spot = WindowRoom.fit(own, content.width(font), content.height(), window, graphics.guiWidth());
            if (spot != own) {
                // Whole pixels, as with every other panel: otherwise the text gets blurred
                moved.put(panel, spot == null ? AWAY : new WindowRoom.Spot(Math.round(spot.x()), Math.round(spot.y()), spot.scale()));
                if (spot == null) return;
                x = Math.round(spot.x());
                y = Math.round(spot.y());
                scale = spot.scale();
            }
        }
        if (panel == Panel.CHEST_VALUE) {
            WindowRoom.Spot fitted = ChestValueHud.onScreen(new WindowRoom.Spot(x, y, scale), content.width(font), graphics.guiWidth());
            x = fitted.x();
            scale = fitted.scale();
        }
        graphics.pose().pushMatrix();
        graphics.pose().translate(x, y);
        graphics.pose().scale(scale, scale);
        // Draw once, not twice.
        //
        // The panel is only drawn once per frame anyway: without an open window
        // in the ordinary pass, with an open window above the window - the
        // ordinary pass then stops beforehand (HudRenderer). A second layer
        // does not make the text stronger, but muddier: the dark outline of the
        // second pass lays itself over the edges of the text of the first
        content.render(graphics, font, 0, 0, panel.alpha());
        graphics.pose().popMatrix();
    }

    public static int originX(Panel panel) {
        WindowRoom.Spot spot = movedTo(panel);
        if (spot != null) return (int) spot.x();
        // NPC Shop Values stands, depending on the setting, close to the left of the merchant's window
        if (panel == Panel.SHOP_VALUE) {
            Integer anchored = ShopValueHud.anchoredX(panel);
            if (anchored != null) return anchored;
        }
        // Recipe cost stands, depending on the setting, close above the recipe window
        if (panel == Panel.RECIPE_COST) {
            Integer anchored = RecipeCostHud.anchoredX(panel);
            if (anchored != null) return anchored;
        }
        // Sack value stands, depending on the setting, close to the left of the window of the sack
        if (panel == Panel.SACK_VALUE) {
            Integer anchored = SackValueHud.anchoredX(panel);
            if (anchored != null) return anchored;
        }
        // Hunting Box value stands, depending on the setting, close to the left of the window of the box
        if (panel == Panel.HUNTING_BOX_VALUE) {
            Integer anchored = HuntingBoxValueHud.anchoredX(panel);
            if (anchored != null) return anchored;
        }
        // Chest value stands, depending on the setting, close to the left of the window of the page
        if (panel == Panel.CHEST_VALUE) {
            Integer anchored = ChestValueHud.anchoredX(panel);
            if (anchored != null) return anchored;
        }
        return Math.round(panel.x() * Minecraft.getInstance().getWindow().getGuiScaledWidth());
    }

    public static int originY(Panel panel) {
        WindowRoom.Spot spot = movedTo(panel);
        if (spot != null) return (int) spot.y();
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

    /** Size of the panel on the screen, with scaling */
    public static int scaledWidth(Panel panel, HudPanel content, Font font) {
        return Math.round(content.width(font) * panel.scale());
    }

    public static int scaledHeight(Panel panel, HudPanel content) {
        return Math.round(content.height() * panel.scale());
    }
}
