package com.shokiteufel.shokimod.data;

import java.util.List;

/**
 * What is switched on, and may therefore do any work at all.
 *
 * Every scanner asks here first. If its area is off, it returns immediately -
 * without building lists, without reading the tab list, without touching the world. A
 * disabled feature should not make itself noticeable, not even in the
 * frame rate.
 *
 * The queries run every tick, so they allocate nothing: counted loops
 * instead of streams, cheap switches before expensive lists.
 */
public final class FeatureGate {

    private FeatureGate() {
    }

    /**
     * The 26.3 switch (ModConfig {@code update263}, since 2.6.2): Do the features that were added since the move to 26.3 (from 2.4.10) work? Off means: none of them does
     * anything - their own switches stay untouched. A missing entry (old file, tests) counts as on. Every query below that belongs to such a feature
     * asks here first; boxes do so via {@code SafariHud.Panel#visible()}.
     */
    public static boolean update263() {
        ModConfig config = ModConfig.INSTANCE;
        ModConfig.Update263Category c = config == null ? null : config.update263;
        return c == null || c.enabled;
    }

    /** Should any mob still be marked - own entry, rare individual or something from the Slayer tab? */
    public static boolean mobMarkers() {
        // The Slayer tab has its own switches and does not depend on the main switch of the mobs
        if (ModConfig.INSTANCE.slayer.anyMarker()) return true;
        // The Sven T5 Helper (ikohS) draws its line even without the switches there
        if (SvenT5.helper()) return true;
        // The pests in the Garden have their own switches and do not depend on the main switch of the mobs
        if (PestTarget.scanning()) return true;
        // The Runic Ghosts of the Mist also have their own switches
        if (RunicGhostTarget.scanning()) return true;
        // Likewise the star mobs in the dungeon (ikohS): they do not depend on the main switch of the mobs
        if (StarMobTarget.enabled()) return true;
        if (!ModConfig.INSTANCE.mobVisuals.masterEnabled) return false;
        if (ModConfig.INSTANCE.mobVisuals.safari.hideyhoFinder) return true;
        List<CustomMob> targets = ModConfig.INSTANCE.mobVisuals.customTargets;
        for (int i = 0; i < targets.size(); i++) {
            CustomMob mob = targets.get(i);
            if (mob != null && mob.isUsable() && mob.anyEnabled()) return true;
        }
        return SparklingTarget.INSTANCE.anyEnabled();
    }

    /** The Contest: the box itself or the warning sound before the end */
    public static boolean contest() {
        ModConfig.SafariCategory c = ModConfig.INSTANCE.safari;
        return c.showContestHud || c.contestWarning;
    }

    /** Anything from the Safari - boxes, markers or the logging */
    public static boolean safari() {
        ModConfig.SafariCategory c = ModConfig.INSTANCE.safari;
        return c.trackRuns || c.showProgressHud || c.showMissingHud
                || c.shinyAlertEnabled || c.sparklingEnabled
                || c.highlightSafariWalls || c.highlightMounds
                || c.highlightNests || c.enableFloorDrops;
    }

    /**
     * Should the inventory be watched at all?
     *
     * If the Profit Tracker is off, nothing is counted - and then reading out
     * the IDs, which otherwise happens on every change in the inventory, is
     * skipped.
     */
    public static boolean itemChanges() {
        // Also for the mineshaft balance: it counts the same additions and therefore needs
        // the same comparison. Whoever has the Mineshaft things on gets it without doing anything
        return ModConfig.INSTANCE.profit.enabled
                || rareLootBrauchtInventar()
                || mineshaftKnown();
    }

    /**
     * Does Rare Loot need the finds from the inventory? "Watch inventory" is on by default without the alert or sharing running: then
     * {@code RareLootHandler.onInventoryGains} throws everything away, and the packet core does not need to compute anything for it.
     */
    private static boolean rareLootBrauchtInventar() {
        ModConfig.RareLootCategory r = ModConfig.INSTANCE.chat.rareLoot;
        return r.watchInventory && (r.enabled || (r.shareEnabled && r.shareInventory));
    }

    /** The box with the mobs nearby */
    public static boolean nearbyPanel() {
        return ModConfig.INSTANCE.mobVisuals.masterEnabled && ModConfig.INSTANCE.mobVisuals.showNearbyHud;
    }

    /** At least one chat rule that can actually take effect */
    public static boolean chatRules() {
        List<ChatRule> rules = ModConfig.INSTANCE.chat.chatRules;
        for (int i = 0; i < rules.size(); i++) {
            ChatRule rule = rules.get(i);
            if (rule != null && rule.isUsable()) return true;
        }
        return false;
    }

    /** The guild events: off means no request and no box */
    public static boolean guildEvents() {
        return ModConfig.INSTANCE.guild.events.enabled;
    }

    /** The cake alert reads chat and tab list - only if it is on */
    public static boolean cakeReminder() {
        return ModConfig.INSTANCE.chat.reminder.cakeAlert;
    }

    /**
     * Alerts > Reminder > Ubik's Cube: read the "Split or Steal" window and the chat line with the remaining time - only if it is on. A feature of its own, not one of the 26.3 move: the
     * 26.3 switch is deliberately not asked here. Needs no location, only "in SkyBlock" (GameState.Server.isSkyblock).
     */
    public static boolean ubikReminder() {
        return ModConfig.INSTANCE.chat.reminder.ubikAlert;
    }

    /**
     * Ubik's Cube: read window and chat line if the message OR the box is on. The box needs the time even without the message. This is also not a feature of the
     * 26.3 move.
     */
    public static boolean ubikTracking() {
        ModConfig.ReminderCategory r = ModConfig.INSTANCE.chat.reminder;
        return r.ubikAlert || r.ubikHud;
    }

    /** Fishing hotspots: search for stands, read particles, draw circles - only if on */
    public static boolean hotspots() {
        return ModConfig.INSTANCE.fishing.hotspot.enabled;
    }

    /** Rare finds: alert or sharing. Off means: no price, no request */
    public static boolean rareLoot() {
        ModConfig.RareLootCategory c = ModConfig.INSTANCE.chat.rareLoot;
        return c.enabled || c.shareEnabled;
    }

    /**
     * Does anything else need to know where you are?
     *
     * Area and server are in the tab list. Reading them means turning every line into
     * text - the most expensive operation of this mod, and without a consumer
     * pure waste. That is why cheap switches come first.
     */
    /** The corpse spots in the Mineshaft also read the sidebar */
    public static boolean mineshaftCorpses() {
        return ModConfig.INSTANCE.mining.mineshaft.corpseWaypoints;
    }

    /**
     * Does it need to be known at all which mineshaft you are in?
     *
     * Both need it: the corpse spots come per layout, and the ore markers
     * search for the stone the layout names. If neither of the two is on, the
     * sidebar does not need to be read either.
     */
    public static boolean mineshaftKnown() {
        return ModConfig.INSTANCE.mining.mineshaft.corpseWaypoints
                || ModConfig.INSTANCE.mining.mineshaft.veins != ModConfig.VeinFilter.OFF;
    }

    /**
     * The message saying which mineshaft you landed in also reads the sidebar - only if it is on.
     * It needs the location (only in SkyBlock), but not the corpses and veins: whoever has only this one on gets
     * neither their fetch nor the mineshaft balance (see mineshaftKnown).
     */
    public static boolean mineshaftAnnounce() {
        return ModConfig.INSTANCE.mining.mineshaft.announce != ModConfig.ShaftAnnounce.OFF;
    }

    /**
     * The line "[Get Keys from Sacks]" reads the corpses from the tab list - even without a mining box - and needs the location.
     * It has its own switch and does not depend on mineshaftKnown(): whoever has only this one on gets neither markers nor the fetch of the corpse list.
     */
    public static boolean mineshaftKeys() {
        return ModConfig.INSTANCE.mining.mineshaft.keysFromSack;
    }

    /** The line for refuelling the drill only reads the server's chat line - no location, no tab list, so also not in location() */
    public static boolean drillRefuel() {
        return ModConfig.INSTANCE.mining.reminder.drillRefuel;
    }

    /** The reminder about full pest traps also reads the tab list */
    public static boolean pestTraps() {
        return ModConfig.INSTANCE.garden.traps.alert;
    }

    /** The reminder about waiting visitors also reads the tab list */
    public static boolean gardenVisitors() {
        return ModConfig.INSTANCE.garden.visitors.alert;
    }

    /** Garden > Visitor Shopping List: keep track of the visitors and draw the list - only if it is on. Needs the location (only in SkyBlock) */
    public static boolean visitorShoppingList() {
        if (!update263()) return false;
        return ModConfig.INSTANCE.garden.shoppingList.enabled;
    }

    /** Garden > Visitor Reward Warning: one of the six locks for the buttons in the visitor window is on */
    public static boolean visitorBlocking() {
        if (!update263()) return false;
        ModConfig.GardenRewardWarningCategory c = ModConfig.INSTANCE.garden.rewardWarning;
        return c.preventRefusing || c.preventRefusingNew || c.preventRefusingCopper || c.preventAcceptingCopper
                || c.preventRefusingLowLoss || c.preventAcceptingHighLoss;
    }

    /** Garden > Visitor Reward Warning: read the visitor window - only if one of its features is on. Needs the location (only in SkyBlock) */
    public static boolean visitorRewardWarning() {
        if (!update263()) return false;
        ModConfig.GardenRewardWarningCategory c = ModConfig.INSTANCE.garden.rewardWarning;
        return c.notifyInChat || c.showOverName || visitorBlocking();
    }

    /** Keep track of the visitors in the Garden (names from the tab list, offers from the window): for the shopping list or the reward warning. Needs the location */
    public static boolean visitorBook() {
        return visitorShoppingList() || visitorRewardWarning();
    }

    /** Garden > Garden Plots Widget: read the infested plots from the tab list and draw the map - only if it is on. Needs the location (only in SkyBlock) */
    public static boolean gardenPlots() {
        if (!update263()) return false;
        return ModConfig.INSTANCE.garden.plots.enabled;
    }

    /** The Forge times come from the tab list: without the switch it is not read for them */
    public static boolean forge() {
        return ModConfig.INSTANCE.mining.forge.enabled;
    }

    /** The Forge warning looks at the remembered times every ten ticks - only if it is on (and the Forge is read). Needs the location */
    public static boolean forgeAlert() {
        return ModConfig.INSTANCE.mining.forge.enabled && ModConfig.INSTANCE.mining.forge.alert;
    }

    /** The Funny Map reads the world and the map every half second - only if it is on. Needs the location (only in SkyBlock) */
    public static boolean funnyMap() {
        return ModConfig.INSTANCE.ikohS.dungeon.funnyMap.enabled;
    }

    /** The Dungeon log only writes during a run - and queries the dungeon state for that (DungeonLauf), only if it is on */
    public static boolean dungeonLog() {
        return ModConfig.INSTANCE.logs.dungeonLog;
    }

    /** Fishing > Hook display > Quiet other sounds: every sound asks whether it should be quieter - only if it is on. Needs the location (only in SkyBlock) */
    public static boolean hookSounds() {
        if (!update263()) return false;
        return ModConfig.INSTANCE.fishing.hookDisplay.quietOthers;
    }

    /** The Fishing log reads the hook and the armor stands around it - only if it is on. Needs the location (only in SkyBlock), even with Hook display switched off */
    public static boolean fishingLog() {
        return ModConfig.INSTANCE.logs.fishingLog;
    }

    /** "I hate doors" replaces the doors in the dungeon with glass - only if it is on (then DungeonLauf asks whether you are in a dungeon) */
    public static boolean iHateDoors() {
        return ModConfig.INSTANCE.ikohS.dungeon.iHateDoors.enabled;
    }

    /** The Leap Menu (ikohS > Dungeon) reads the tab list and the chat in the dungeon - only if it is on (then DungeonLauf asks whether you are in a dungeon) */
    public static boolean leapMenu() {
        return ModConfig.INSTANCE.ikohS.dungeon.leapMenu.enabled;
    }

    /**
     * The world scan of the Funny Map (the rooms of the dungeon) runs for the map and for the star mobs (room rule, and the names of the rooms in
     * which the named figures do not count). The map itself is only drawn with {@link #funnyMap()}.
     */
    public static boolean roomScan() {
        ModConfig.DungeonCategory d = ModConfig.INSTANCE.ikohS.dungeon;
        return d.funnyMap.enabled || d.starMobs.enabled;
    }

    /** The skill XP counter reads the action bar - only if it is on */
    public static boolean skillXp() {
        return ModConfig.INSTANCE.skillXp.enabled;
    }

    /** The message for when a deployable disappears only reads the chat. The Umberella has its own switch */
    public static boolean deployables() {
        return ModConfig.INSTANCE.deployables.enabled || ModConfig.INSTANCE.deployables.umberellaAlert.alert;
    }

    /**
     * The time box of the deployables reads the names of the armor stands it knows every tick and searches for new ones every ten ticks - only if it
     * is on. Needs the location (only in SkyBlock). The same list feeds the range ring, which also runs without the box.
     */
    public static boolean deployableHud() {
        return ModConfig.INSTANCE.deployables.hud.enabled || ModConfig.INSTANCE.deployables.hud.rangeRing;
    }

    /** The HP display of the sea creatures reads the name tags nearby - only if it is on */
    public static boolean seaHp() {
        return ModConfig.INSTANCE.fishing.hp.enabled;
    }

    /** The book marking reads the inventory and draws in the windows - only if it is on */
    public static boolean trashBooks() {
        return ModConfig.INSTANCE.fishing.books.enabled;
    }

    /** The drowning warning reads the air once a second - only if it is on */
    public static boolean outOfAir() {
        return ModConfig.INSTANCE.fishing.air.enabled;
    }

    /** The cold warning reads the sidebar four times a second - only if it is on. Needs the location (only in SkyBlock) */
    public static boolean coldAlert() {
        return ModConfig.INSTANCE.mining.cold.enabled;
    }

    /**
     * The pet box reads the pet's name, item and experience from the tab list - only if it is on.
     * Up to 1.19.4 it was missing from the location detection: whoever had nothing else switched on never got to see the tab list,
     * and the box only knew what chat and pet menu provided.
     */
    public static boolean petHud() {
        return ModConfig.INSTANCE.inventory.pets.petHud.showHud;
    }

    /** The share suggestion searches for the nearest hotspot every half second, the key asks every tick - only if one of them is on */
    public static boolean hotspotShare() {
        ModConfig.HotspotCategory c = ModConfig.INSTANCE.fishing.hotspot;
        return c.offerShare || c.hasShareKey();
    }

    /** The banner on boss spawn reads the sidebar every five ticks - only if it is on */
    public static boolean slayerSpawn() {
        return ModConfig.INSTANCE.slayer.spawnBanner;
    }

    /** The title and the sound on the Slayer boss's cocoon read the chat line - only if one of the two is on. Needs the location (only in SkyBlock) */
    public static boolean slayerCocoon() {
        if (!update263()) return false;
        return ModConfig.INSTANCE.slayer.cocoonTitle || ModConfig.INSTANCE.slayer.cocoonDing;
    }

    /** The Slayer's spawn particles: search for dead mobs and check particle packets - only if one of the three kinds is changed. Needs the location (only in SkyBlock) */
    public static boolean slayerSpawnParticles() {
        if (!update263()) return false;
        return ModConfig.INSTANCE.slayer.anySpawnParticle();
    }

    /** Skill progress reads the action bar, the tab list and the skills menu - only if it is on. Needs the location (only in SkyBlock) */
    public static boolean skillProgress() {
        if (!update263()) return false;
        return ModConfig.INSTANCE.skillProgress.enabled;
    }

    /** Skill progress > Hide in action bar: cut the gain out of the action bar - only if Skill progress AND the switch are on. Needs the location (only in SkyBlock; skillProgress() is already in location()) */
    public static boolean hideSkillGain() {
        if (!update263()) return false;
        ModConfig.SkillProgressCategory c = ModConfig.INSTANCE.skillProgress;
        return c.enabled && c.hideInActionBar;
    }

    /** Inventory > Auction house > Highlight Auctions and Highlight Underbid Auctions: read Manage Auctions and mark slots - only if one of the two is on. Needs the location (only in SkyBlock) */
    public static boolean auctionHighlights() {
        if (!update263()) return false;
        ModConfig.AuctionHouseHelpersCategory c = ModConfig.INSTANCE.inventory.bazaarAuction.auctions;
        return c.highlightAuctions || c.highlightUnderbid;
    }

    /** Fishing > Shorten Fishing Message and Compact Double Hook: read and rewrite the catch lines in the chat - only if one of the two is on. Needs the location (only in SkyBlock) */
    public static boolean fishingLines() {
        if (!update263()) return false;
        return ModConfig.INSTANCE.fishing.anyChatLine();
    }

    /** Inventory > Auction house: read the window for listing and watch for the key - only if one of the two is on. Needs the location (only in SkyBlock) */
    public static boolean auctionUnderbid() {
        if (!update263()) return false;
        ModConfig.AuctionHouseHelpersCategory c = ModConfig.INSTANCE.inventory.bazaarAuction.auctions;
        return c.autoCopyUnderbid || c.hasCopyKey();
    }

    /** Inventory > Bazaar: read the Bazaar windows, mark slots, log searches - only if one of the helpers is on (also Order icons and Order prices). Needs the location (only in SkyBlock) */
    public static boolean bazaarHelpers() {
        if (!update263()) return false;
        ModConfig.BazaarHelpersCategory c = ModConfig.INSTANCE.inventory.bazaarAuction.bazaar;
        return c.purchaseHelper || c.orderHelper || c.orderIcons || c.bestSellMethod || c.cancelledBuyOrderClipboard || c.orderPrices;
    }

    /**
     * Inventory > Bazaar > Custom icons: other images for Create Buy Order, Create Sell Offer and the map next to the torch in the Bazaar window - only if the switch is on. The
     * Bazaar folder belongs to the 26.3 move: with its switch off it rests. Needs the location (only in SkyBlock).
     */
    public static boolean bazaarCustomIcons() {
        if (!update263()) return false;
        return ModConfig.INSTANCE.inventory.bazaarAuction.bazaar.customIcons;
    }

    /**
     * Inventory > NPC Shop Values: the list next to a merchant's window - only if it is on. A feature of its own, not one of the 26.3 move: the 26.3 switch
     * is deliberately not asked here. Needs no location, only "in SkyBlock" (GameState.Server.isSkyblock).
     */
    public static boolean shopValue() {
        return ModConfig.INSTANCE.inventory.shopValue.enabled;
    }

    /**
     * Inventory > Recipe cost: the box with the ingredient costs above the recipe window - only if it is on. A feature of its own, not one of the 26.3 move: the 26.3 switch
     * is deliberately not asked here. Needs no location, only "in SkyBlock" (GameState.Server.isSkyblock).
     */
    public static boolean recipeCost() {
        return ModConfig.INSTANCE.inventory.bazaarAuction.recipeCost.enabled;
    }

    /**
     * ikohS > Lava to Water (see-through): lava is drawn as water, see-through - only if the switch is on. A feature of its own, not one of the 26.3 move: the 26.3 switch is
     * deliberately not asked here. Asked while building every fluid block, therefore only a field access (no world, location or window query).
     */
    public static boolean lavaToWater() {
        return ModConfig.INSTANCE.ikohS.lavaToWater.lavaToWater;
    }

    /**
     * Fishing > Lava to Water (SkyHanni): the switch. A feature of its own, not one of the 26.3 move. This version needs the location (SkyBlock, island) - that is why it is also in
     * {@link #location()}; whether it currently applies is computed by the tick in {@code LavaFishing}, which remembers it for the mixins.
     */
    public static boolean lavaReplacement() {
        return ModConfig.INSTANCE.fishing.lavaToWater.enabled;
    }

    /** ikohS > Lava to Water (see-through) > Hide fog: the lava fog is removed - only with Lava to Water and the sub-switch. Asked every frame as long as you are in lava: two field accesses */
    public static boolean lavaToWaterHideFog() {
        ModConfig.LavaSeeThroughCategory c = ModConfig.INSTANCE.ikohS.lavaToWater;
        return c.lavaToWater && c.hideFog;
    }

    /**
     * HUD > Editor key: the key that opens the HUD editor - only if a key is chosen (none by default). A feature of its own, not one of the 26.3 move: the 26.3 switch is
     * deliberately not asked here. Needs no location: like the command {@code /shoki hud} it also applies outside of SkyBlock.
     */
    public static boolean hudEditorKey() {
        return ModConfig.INSTANCE.hud.hasEditorKey();
    }

    /**
     * Inventory > Hunting Box value: the prices and the list in the Hunting Box - only if it is on. A feature of its own, not one of the 26.3 move: the 26.3 switch is
     * deliberately not asked here. Needs no location, only "in SkyBlock" (GameState.Server.isSkyblock).
     */
    public static boolean huntingBoxValue() {
        return ModConfig.INSTANCE.inventory.sacks.huntingBoxValue.enabled;
    }

    /**
     * Inventory > Book level: the number with the level on enchanted books - only if it is on. A feature of its own, not one of the 26.3 move: the 26.3 switch is
     * deliberately not asked here. Asked while drawing every slot, therefore only a field access. Needs no location (the caller asks "in SkyBlock").
     */
    public static boolean bookLevel() {
        return ModConfig.INSTANCE.inventory.bookLevel.enabled;
    }

    /**
     * Inventory > Pet level number: the number with the level on pets that are not finished yet - only if it is on. A feature of its own, not one of the 26.3 move: the 26.3 switch is
     * deliberately not asked here. Asked while drawing every slot, therefore only a field access. Needs no location (the caller asks "in SkyBlock").
     */
    public static boolean petLevel() {
        return ModConfig.INSTANCE.inventory.pets.petLevel.enabled;
    }

    /** Inventory > Pet candy number: the used Pet Candy in the icon of a pet - only if it is on. Asked while drawing every slot, therefore only a field access */
    public static boolean petCandy() {
        return ModConfig.INSTANCE.inventory.pets.petCandy.enabled;
    }

    /**
     * Inventory > Calendar real time: the line with the date below "Starts in:" in the calendar window - only if it is on. A feature of its own, not one of the 26.3 move: the 26.3 switch
     * is deliberately not asked here. Asked while building every description, therefore only a field access. Needs no location (the caller asks "in SkyBlock").
     */
    public static boolean calendarRealTime() {
        return ModConfig.INSTANCE.inventory.calendarRealTime.enabled;
    }

    /**
     * Inventory > Sack value: the list next to a sack's window - only if it is on. A feature of its own, not one of the 26.3 move: the 26.3 switch is deliberately
     * not asked here. Needs no location, only "in SkyBlock" (GameState.Server.isSkyblock).
     */
    public static boolean sackValue() {
        return ModConfig.INSTANCE.inventory.sacks.sackValue.enabled;
    }

    /**
     * Inventory > Chest value: the list next to the page of an ender chest or a backpack - only if it is on. A feature of its own, not one of the 26.3 move: the 26.3 switch
     * is deliberately not asked here. Needs no location, only "in SkyBlock" (GameState.Server.isSkyblock).
     */
    public static boolean chestValue() {
        return ModConfig.INSTANCE.inventory.sacks.chestValue.enabled;
    }

    /**
     * Inventory > Sack overview: the list of the further items in the tooltip of "Sell Sacks Now" and remembering the opened sacks - only if it is on. A feature of its own, not one of the
     * 26.3 move: the 26.3 switch is deliberately not asked here.
     */
    public static boolean sackOverview() {
        return ModConfig.INSTANCE.inventory.sacks.sackOverview.enabled;
    }

    /**
     * Inventory > Auction duration: the button for the longest time in the "Auction Duration" window and pre-filling the sign - only if it is on. A feature of its own, not one of the
     * 26.3 move: the 26.3 switch is deliberately not asked here.
     */
    public static boolean auctionDuration() {
        return ModConfig.INSTANCE.inventory.bazaarAuction.auctionDuration.enabled;
    }

    /**
     * Inventory > Search overlay: the window instead of the search sign - only if at least one of the three places (Bazaar, Auction House, Cosmetics Auction House) is on; which place
     * it currently is only the title of the window tells ({@code SearchOverlayRules.placeFor}). A feature of its own, not one of the 26.3 move: the 26.3 switch is deliberately not
     * asked here.
     */
    public static boolean searchOverlay() {
        ModConfig.SearchOverlayCategory c = ModConfig.INSTANCE.inventory.bazaarAuction.searchOverlay;
        return c.enableBazaar || c.enableAuctionHouse || c.enableIronmanAuctionHouse;
    }

    /**
     * Inventory > Quick search: the buttons above the window of the Bazaar and the Auction House - only if at least one of the two places is on; which one it currently is only
     * the title of the window tells ({@code SearchOverlayRules.placeFor}). A feature of its own, not one of the 26.3 move: the 26.3 switch is deliberately not asked here.
     */
    public static boolean quickSearch() {
        ModConfig.QuickSearchCategory c = ModConfig.INSTANCE.inventory.bazaarAuction.quickSearch;
        return c.enableBazaar || c.enableAuctionHouse;
    }

    /**
     * Inventory > Heart perks: the colored fields and the levels in the Heart of the Mountain and Heart of the Forest windows - only if it is on. A feature of its own, not one of the
     * 26.3 move: the 26.3 switch is deliberately not asked here.
     */
    public static boolean heartPerks() {
        return ModConfig.INSTANCE.inventory.heartPerks.enabled;
    }

    /**
     * Inventory > Stats tuning: the points per stat and the free points in the "Stats Tuning" window - only if it is on. A feature of its own, not one of the 26.3 move: the 26.3 switch is
     * deliberately not asked here.
     */
    public static boolean statsTuning() {
        return ModConfig.INSTANCE.inventory.statsTuning.enabled;
    }

    /**
     * Inventory > Chocolate Factory: reading the /cf window and the box with the numbers - only if it is on. A feature of its own, not one of the 26.3 move: the 26.3 switch is
     * deliberately not asked here.
     */
    public static boolean chocolateFactory() {
        return ModConfig.INSTANCE.inventory.chocolateFactory.enabled;
    }

    /**
     * Garden > Visitor chat: hide the visitor speech lines, the rewards in one line, the coins per copper - only if it is on. A feature of its own, not one of the 26.3 move: the
     * 26.3 switch is deliberately not asked here.
     */
    public static boolean visitorChat() {
        return ModConfig.INSTANCE.garden.visitorChat.enabled;
    }

    /**
     * Inventory > Pet exp tooltip: the lines with the experience in a pet's description - only if they are on. A feature of its own, not one of the 26.3 move: the 26.3 switch
     * is deliberately not asked here. Needs no location, only "in SkyBlock" (GameState.Server.isSkyblock).
     */
    public static boolean petExpTooltip() {
        return ModConfig.INSTANCE.inventory.pets.petExpTooltip.enabled;
    }

    /**
     * Garden > Pest Timer: the box, the warning and the own cooldown - if one of the two (box, warning) is on; they also read the chat lines and the tab list. A feature
     * of its own, not one of the 26.3 move: the 26.3 switch is deliberately not asked here.
     */
    public static boolean pestTimer() {
        ModConfig.GardenPestTimerCategory c = ModConfig.INSTANCE.garden.pestTimer;
        return c.enabled || c.alert;
    }

    /**
     * Garden > Farming HUD: count the hits on crop blocks, read angle and speed - only if the box is on. A feature of its own, not one of the 26.3 move: the 26.3 switch is
     * deliberately not asked here. Needs the location (only in the Garden, from the tab list).
     */
    public static boolean farmingHud() {
        return ModConfig.INSTANCE.garden.farmingHud.enabled;
    }

    /**
     * Guild / Party > Party > Show party panel: the box with the people of the party. A feature of its own, not one of the 26.3 move. Needs the location (only in SkyBlock) and the party from the chat
     * ({@link #partyRoster()}).
     */
    public static boolean partyPanel() {
        return ModConfig.INSTANCE.guild.party.showPanel;
    }

    /** Odin > Hide Players > Only party members: only with Hide Players on. Needs the party from the chat ({@link #partyRoster()}); it does not need a location */
    public static boolean hidePlayersOnlyParty() {
        ModConfig.OdinCategory o = ModConfig.INSTANCE.odin;
        return o.hidePlayers && o.hidePlayersOnlyParty;
    }

    /** Fishing > Frozen Blaze > Hide players > Only party members: only with Hide players on. Needs the party from the chat ({@link #partyRoster()}) */
    public static boolean frozenBlazeOnlyParty() {
        ModConfig.FrozenBlazeCategory c = ModConfig.INSTANCE.fishing.frozenBlaze;
        return c.hidePlayers && c.hidePlayersOnlyParty;
    }

    /** Read the party from the chat lines (join, leave, /party list) - for the party box and for Only party members (Odin and Frozen Blaze). Reads only the party, not guild and friends */
    public static boolean partyRoster() {
        return partyPanel() || hidePlayersOnlyParty() || frozenBlazeOnlyParty();
    }

    /**
     * Guild / Party > Party > Read party on join: send {@code /party list} yourself once (and hide the answer) when the mod does not know the party - only together with the box or
     * "Only party members". Needs SkyBlock and therefore the location ({@link #location()}).
     */
    public static boolean partyAutoList() {
        return partyRoster() && ModConfig.INSTANCE.guild.party.autoList;
    }

    /** Add Friend in the right-click menu of the party box needs the friends list from the chat (/friend list, "You are now friends with ...") - only with box and menu */
    public static boolean partyFriends() {
        ModConfig.PartyInvitesCategory p = ModConfig.INSTANCE.guild.party;
        return p.showPanel && p.rightClickMenu;
    }

    /** Guild / Party > Party > Kick by role: "Player Kick" in the menu of the party box only for leaders and moderators. Needs Hypixel's Mod API (PartyInfoApi) and the location */
    public static boolean partyKickByRole() {
        return ModConfig.INSTANCE.guild.party.kickByRole;
    }

    /** Does a feature need Hypixel's information about the party (Mod API)? Only then does the mod ask. Not a 26.3 feature: the 26.3 switch does not put it to rest */
    public static boolean partyInfoApi() {
        return partyKickByRole() || partySkipChat() || partyFromHypixel();
    }

    /**
     * Guild / Party > Party > Party from Hypixel: the party box and "Only party members" read the party from Hypixel's Mod API instead of from the chat (no {@code /party list}). Only together with something that
     * needs the party ({@link #partyRoster()}). Needs Hypixel's Mod API (PartyInfoApi)
     */
    public static boolean partyFromHypixel() {
        return ModConfig.INSTANCE.guild.party.partyFromHypixel && partyRoster();
    }

    /** Guild / Party > Party > Skip party chat without party: messages of the mod to the party chat (/pc) are not sent out as long as Hypixel says that you are in no party. Needs Hypixel's Mod API (PartyInfoApi) */
    public static boolean partySkipChat() {
        return ModConfig.INSTANCE.guild.party.skipPartyChat;
    }

    /**
     * Inventory > Item search: the key for the search in the Bazaar or the Auction House - only if a key is chosen (none by default). A feature of its own, not one of the
     * 26.3 move: the 26.3 switch is deliberately not asked here. Needs no location, only "in SkyBlock" (GameState.Server.isSkyblock).
     */
    public static boolean itemSearch() {
        return ModConfig.INSTANCE.inventory.bazaarAuction.itemSearch.hasKey();
    }

    /** Misc > NPC Daily Limit Tracker: count the sell lines in the chat - only if it is on. Needs the location (only in SkyBlock) */
    public static boolean npcDayLimit() {
        if (!update263()) return false;
        return ModConfig.INSTANCE.misc.npcLimit.enabled;
    }

    /** Misc > Legion/Bobbin Overlay: count players and hooks around, read the armor - only if it is on and at least one of the two lines (Legion, Bobbin') is on. Needs the location (only in SkyBlock) */
    public static boolean legionBobbin() {
        if (!update263()) return false;
        ModConfig.LegionBobbinCategory c = ModConfig.INSTANCE.misc.legionBobbin;
        return c.enabled && (c.showLegion || c.showBobbin);
    }

    /** Profit Tracker: read the sidebar to see whether you are in the dungeon or in Kuudra, so that the clock keeps running there - only if the tracker and "Run in Dungeons and Kuudra" are on */
    public static boolean profitInstanceClock() {
        ModConfig.ProfitCategory c = ModConfig.INSTANCE.profit;
        return c.enabled && c.runInInstances;
    }

    /** Dojo: read Master Tao's lines in the chat (which test is running) - only if at least one helper is on. A line is added with every new helper */
    public static boolean dojo() {
        return dojoDiscipline() || dojoForce() || dojoSwiftness() || dojoMastery() || dojoControl() || dojoTenacity() || dojoStamina();
    }

    /** Dojo > Force helper: the time above every zombie and the red outline of the minus zombies. Needs neither the tab list nor the location (26.3) */
    public static boolean dojoForce() {
        if (!update263()) return false;
        return ModConfig.INSTANCE.dojo.force;
    }

    /** Dojo > Swiftness helper: the box around the newest green wool block; reads the block updates from the packet bus. Needs neither the tab list nor the location (26.3) */
    public static boolean dojoSwiftness() {
        if (!update263()) return false;
        return ModConfig.INSTANCE.dojo.swiftness;
    }

    /** Dojo > Mastery helper: the path to the green blocks and the time to release; reads the block updates from the packet bus and takes the ping. Needs neither the tab list nor the location (26.3) */
    public static boolean dojoMastery() {
        if (!update263()) return false;
        return ModConfig.INSTANCE.dojo.mastery;
    }

    /** Dojo > Control helper: the target box on the wither skeleton; measures every three ticks and takes the ping. Needs neither the tab list nor the location (26.3) */
    public static boolean dojoControl() {
        if (!update263()) return false;
        return ModConfig.INSTANCE.dojo.control;
    }

    /** Dojo > Tenacity helper: the paths of the fireballs and their impact blocks; reads the flame particles from the packet bus. Needs neither the tab list nor the location (26.3) */
    public static boolean dojoTenacity() {
        if (!update263()) return false;
        return ModConfig.INSTANCE.dojo.tenacity;
    }

    /** Dojo > Stamina helper: the holes in the walls; reads the blocks around the center of the arena every three ticks. Needs neither the tab list nor the location (26.3) */
    public static boolean dojoStamina() {
        if (!update263()) return false;
        return ModConfig.INSTANCE.dojo.stamina;
    }

    /** Dojo > Discipline helper: outline the zombies for the sword in hand. Needs neither the tab list nor the location (26.3) */
    public static boolean dojoDiscipline() {
        if (!update263()) return false;
        return ModConfig.INSTANCE.dojo.discipline;
    }

    /** Misc: shorten or replace warp commands - only if one of the two switches is on. Needs the location (only in SkyBlock) */
    public static boolean warpCommands() {
        if (!update263()) return false;
        ModConfig.MiscCategory c = ModConfig.INSTANCE.misc;
        return c.shortenWarp || c.replaceWarpIs;
    }

    /** Misc > Prevent early commands: intercept Hypixel's cooldown answer and resend the command later - only if it is on. Does not need the location (the answer exists in every lobby); not a 26.3 feature: never rests with the 26.3 switch */
    public static boolean preventEarlyCommands() {
        return ModConfig.INSTANCE.misc.preventEarlyCommands;
    }

    /** Misc > Transfer cooldown: hold /is, /warp, /hub and /warpforge shortly after the server change - only if it is on. Needs the location (only in SkyBlock); not a 26.3 feature: never rests with the 26.3 switch */
    public static boolean transferCooldown() {
        return ModConfig.INSTANCE.misc.transferCooldown;
    }

    /** Misc > Fix item double clicks: check every sent block packet - only if it is on. Needs the location (only in SkyBlock) */
    public static boolean fixDoubleClicks() {
        if (!update263()) return false;
        return ModConfig.INSTANCE.misc.fixDoubleClicks;
    }

    /**
     * UI & Visuals > Input Calculator: calculate on number signs and show the result - only if it is on. Needs the location (only in SkyBlock): without the entry in
     * {@link #location()} the location would stay unread, and the mod would not calculate on any server.
     */
    public static boolean inputCalculator() {
        if (!update263()) return false;
        return ModConfig.INSTANCE.uiVisuals.inputCalculator.enabled;
    }

    /** Inventory > Estimated Item Value: read the item under the mouse and calculate - only if the box, the tooltip line or a wardrobe total is on. Needs the location (only in SkyBlock) */
    public static boolean estimatedItemValue() {
        if (!update263()) return false;
        ModConfig.EstimatedItemValueCategory c = ModConfig.INSTANCE.inventory.itemValue;
        return c.enabled || c.showTooltip || c.armor || c.equipment;
    }

    /** Chat (part 1): does any switch intervene in the chat? The chat path asks this first for every line - if it is no, a line costs nothing further */
    public static boolean chatFilters() {
        if (!update263()) return false;
        // Fishing > Shorten Fishing Message / Compact Double Hook run over the same path, even if no switch of Chat is on
        return ModConfig.INSTANCE.chatTab.anyFilter() || fishingLines() || petRarity();
    }

    /**
     * Inventory > Pets > Pet Drop Rarity: write the rarity into the message about a pet drop. It runs via the chat rewriting (a chat line is rebuilt),
     * but is not listed under Chat: hence its own value for the chat path, and it switches that and the reading of the location (only in SkyBlock) on as well (26.3)
     */
    public static boolean petRarity() {
        if (!update263()) return false;
        return ModConfig.INSTANCE.inventory.pets.petRarity;
    }

    /** Chat (part 1): does a switched-on switch need the area? Then the mod reads the tab list (in SkyBlock) */
    public static boolean chatFiltersLocation() {
        if (!update263()) return false;
        return ModConfig.INSTANCE.chatTab.needsLocation() || petRarity();
    }

    /** Chat (part 1): does a switched-on switch ask whether you are in a dungeon? Then {@code DungeonLauf} reads along */
    public static boolean chatFiltersDungeon() {
        if (!update263()) return false;
        return ModConfig.INSTANCE.chatTab.needsDungeon();
    }

    /** Chat (part 2): SkyBlock XP in Chat reads the action bar - only if it is on. Needs the location (only in SkyBlock) */
    public static boolean skyblockXpInChat() {
        if (!update263()) return false;
        return ModConfig.INSTANCE.chatTab.skyBlockXpInChat;
    }

    /** Chat (part 2): does the chat tick have to run (Hide Far Deaths, Enchanting rewards, Jacob, book name, missing book message)? Only if one of them is on */
    public static boolean chatTick() {
        if (!update263()) return false;
        return ModConfig.INSTANCE.chatTab.needsTick();
    }

    /** Chat > Hide Far Deaths: read the players nearby once a second - only if it is on. Needs the location (only in SkyBlock) */
    public static boolean farDeaths() {
        if (!update263()) return false;
        return ModConfig.INSTANCE.chatTab.hideFarDeaths;
    }

    /** Chat (part 3) > Peek Chat: a key chosen? Then the two chat injection points ask whether it is held */
    public static boolean chatPeek() {
        if (!update263()) return false;
        return ModConfig.INSTANCE.chatTab.hasPeekKey();
    }

    /** Chat (part 3) > Copy Chat: a right click in the chat window copies the line - only if it is on */
    public static boolean copyChat() {
        if (!update263()) return false;
        return ModConfig.INSTANCE.chatTab.copyChat;
    }

    /** Chat (part 3) > Current Chat Display: remembers which chat you are in and shows the box - only if it is on. Needs the location (the box is only shown in SkyBlock) */
    public static boolean currentChatDisplay() {
        if (!update263()) return false;
        return ModConfig.INSTANCE.chatTab.currentChatDisplay;
    }

    /** Chat (part 3) > Sound Responses: read every chat line for the words of the animals - only if it is on and one kind. Needs the location (only in SkyBlock) */
    public static boolean chatSoundResponses() {
        if (!update263()) return false;
        ModConfig.ChatSoundResponseCategory c = ModConfig.INSTANCE.chatTab.soundResponse;
        return c != null && c.enabled && c.anyType();
    }

    /** Chat (part 3) > Tab Complete: the commands only execute if one of the switches is on. Needs the location (only in SkyBlock) */
    public static boolean chatTabComplete() {
        if (!update263()) return false;
        ModConfig.TabCompleteCategory c = ModConfig.INSTANCE.chatTab.tabComplete;
        return c != null && c.any();
    }

    /** Chat (part 3): read the lists of the party, the guild and the friends from the chat lines - for Tab Complete and for the party count in the Current Chat Display box */
    public static boolean chatRosters() {
        return chatTabComplete() || currentChatDisplay();
    }

    /** Chat (part 4) > Player Messages: reassemble the players' lines or hide the rank - only if one of the two switches is on. Needs the location (only in SkyBlock) */
    public static boolean chatPlayerMessages() {
        if (!update263()) return false;
        ModConfig.PlayerMessagesCategory c = ModConfig.INSTANCE.chatTab.playerMessages;
        return c != null && c.any();
    }

    /** Chat (part 4) > Translator: every player line gets the click for translating - only if "Translate On Click" is on. Needs the location (only in SkyBlock) */
    public static boolean chatTranslator() {
        if (!update263()) return false;
        ModConfig.TranslatorCategory c = ModConfig.INSTANCE.chatTab.translator;
        return c != null && c.translateOnClick;
    }

    /**
     * Chat > Chat Tabs: the bar on the chat and the filter by tab - only if they are on. Belongs to the Chat tab, so with the 26.3 switch. Needs the location (only in SkyBlock:
     * ChatTabs asks for it itself)
     */
    public static boolean chatTabs() {
        if (!update263()) return false;
        ModConfig.ChatTabsCategory c = ModConfig.INSTANCE.chatTab.channelTabs;
        return c != null && c.enabled;
    }

    /** The fight times of the Slayer bosses read the sidebar and the chat every five ticks - only if one of the lines is on */
    public static boolean slayerKillTime() {
        return ModConfig.INSTANCE.slayer.bossKillTime || ModConfig.INSTANCE.slayer.questKillTime;
    }

    /** The alert before the Dark Auction looks at the clock every tick - only if it is on */
    public static boolean darkAuction() {
        return ModConfig.INSTANCE.chat.reminder.darkAuctionAlert;
    }

    /** The time box of the Dark Auction needs the location (only in SkyBlock) - only if it is on */
    public static boolean darkAuctionTimer() {
        return ModConfig.INSTANCE.chat.reminder.darkAuctionHud;
    }

    /** "Hide Players" only in the dungeon has to know where you are: the tab list reader only runs when the location is needed */
    public static boolean hidePlayersDungeon() {
        ModConfig.OdinCategory o = ModConfig.INSTANCE.odin;
        return o.hidePlayers && o.hidePlayersOnlyInDungeons;
    }

    /** Fire Veil Overlay (IQ tab): detect the cast, draw the ring, particles and sound - only if it is on */
    public static boolean fireVeil() {
        return ModConfig.INSTANCE.iq.fireVeil;
    }

    /** Fire Veil Timer (IQ tab): only the time box and the sound, without ring and without hidden flames - a feature of its own, independent of the overlay */
    public static boolean fireVeilTimer() {
        return ModConfig.INSTANCE.iq.fireVeilTimer;
    }

    /** Does the cast of the Fire Veil Wand have to be detected? For the overlay or the timer: whoever has one of the two on */
    public static boolean fireVeilCast() {
        return fireVeil() || fireVeilTimer();
    }

    /** Misc > Hotbar cooldowns: the cooldown of an ability as a number on its slot of the hotbar - a feature of its own, not behind the 26.3 switch */
    public static boolean ragnarockCast() {
        return ModConfig.INSTANCE.misc.ragnarockCast;
    }

    /** Misc > Hotbar cooldowns: the cooldown of an ability as a number on its slot of the hotbar */
    public static boolean hotbarCooldown() {
        return ModConfig.INSTANCE.misc.hotbarCooldown;
    }

    /** Fishing > Nearby rare: read the mobs nearby - only if it is on. Needs the location (only in SkyBlock) */
    public static boolean nearbyRare() {
        return ModConfig.INSTANCE.fishing.nearby.enabled;
    }

    /** Mining > Corpse tracker: read the chat lines of the corpses - only if it is on. The heading "UMBER CORPSE LOOT!" is unambiguous, it does not need a location */
    public static boolean corpseTracker() {
        return ModConfig.INSTANCE.mining.corpseTracker.enabled;
    }

    /** Fishing > Frozen Blaze: the set is only detected as long as one of its features is on */
    public static boolean frozenBlaze() {
        ModConfig.FrozenBlazeCategory c = ModConfig.INSTANCE.fishing.frozenBlaze;
        return c.hidePlayers || c.hideLootshare || c.hideTribeMember || c.hideTradeRequests || c.hideDamage || c.hideMobs || c.auraTimer || c.quietSounds;
    }

    /**
     * Fishing > Frozen Blaze > Quiet other sounds: every sound asks whether it should be quieter while the Blazing Aura is active - only if it is on. Needs the location (only in SkyBlock)
     * and the set including the aura clock (FrozenBlaze, see {@link #frozenBlaze()}). Independent of {@link #hookSounds()}, and - like the whole category - not in the 26.3 switch.
     */
    public static boolean auraSounds() {
        return ModConfig.INSTANCE.fishing.frozenBlaze.quietSounds;
    }

    /** Fishing > Hooks: hide other players' hooks - only if on. Needs the location (only in SkyBlock, not where nobody fishes) */
    public static boolean hideOtherHooks() {
        return ModConfig.INSTANCE.fishing.hooks.hideOthers;
    }

    /** Fishing > Hook display: read the armor stands at your own hook every tick - only if it is on. Needs the location (only in SkyBlock) */
    public static boolean hookDisplay() {
        if (!update263()) return false;
        return ModConfig.INSTANCE.fishing.hookDisplay.enabled;
    }

    /** Fishing > Bait display: read the bait in the hotbar every five ticks - only if it is on. Needs the location (only in SkyBlock) */
    public static boolean baitDisplay() {
        if (!update263()) return false;
        return ModConfig.INSTANCE.fishing.baitDisplay.enabled;
    }

    /** Fishing > Cocoon settings: evaluate the chat line "CAUGHT! You cocooned ..." - only if title or sharing is on. Needs the location (only in SkyBlock) */
    public static boolean seaCocoon() {
        if (!update263()) return false;
        ModConfig.SeaCocoonCategory c = ModConfig.INSTANCE.fishing.cocoon;
        return c.warn || c.share;
    }

    /** The muting checks on every sound - only if at least one of the two switches is on */
    public static boolean mute() {
        ModConfig.MuteCategory c = ModConfig.INSTANCE.fishing.mute;
        return c.jadeDragon || c.reindrakeGifts;
    }

    public static boolean location() {
        return forge() || forgeAlert() || funnyMap() || contest() || safari() || nearbyPanel() || rareLoot() || mobMarkers() || chatRules()
                || cakeReminder() || hotspots() || pestTraps() || pestTimer() || farmingHud() || partyRoster() || gardenVisitors() || visitorBook() || gardenPlots() || seaHp() || mute() || outOfAir() || coldAlert() || petHud() || deployableHud() || hotspotShare()
                // The fight times need the server ID: the session starts anew when the lobby changes
                || slayerSpawn() || slayerKillTime() || darkAuction() || darkAuctionTimer() || hidePlayersDungeon() || nearbyRare() || ModConfig.INSTANCE.effects.enabled || mineshaftAnnounce()
                // The dungeon features query the tab list and the sidebar (DungeonLauf, Funny Map): without this line it would only be there as long as one of the features above is on
                || roomScan() || iHateDoors() || dungeonLog() || leapMenu() || hideOtherHooks() || mineshaftKeys()
                || hookDisplay() || hookSounds() || auraSounds() || fishingLog() || baitDisplay() || seaCocoon() || slayerCocoon() || slayerSpawnParticles() || skillProgress() || auctionUnderbid() || bazaarHelpers()
                || auctionHighlights() || fishingLines() || lavaReplacement()
                || npcDayLimit() || legionBobbin() || warpCommands() || fixDoubleClicks() || estimatedItemValue() || inputCalculator()
                // Misc > Transfer cooldown: whether you are in SkyBlock decides whether a command is held
                || transferCooldown()
                // Hypixel's party information (Mod API): it is only queried in SkyBlock
                || partyInfoApi()
                // Chat (part 1): the filters by location (Dungeon, Garden, mining, Foraging, Spider's Den, Crystal Hollows, Kuudra)
                // Chat (part 2): everything that rewrites, and SkyBlock XP in Chat apply only in SkyBlock (chatFiltersLocation includes the rewriting ones)
                || chatFiltersLocation() || skyblockXpInChat()
                // Chat (part 3): Sound Responses, the Current Chat Display box and Tab Complete apply only in SkyBlock
                || chatSoundResponses() || currentChatDisplay() || chatTabComplete()
                // Chat (part 4): Player Messages and the click for translating apply only in SkyBlock (chatFiltersLocation already includes them as rewriting features)
                || chatPlayerMessages() || chatTranslator() || chatTabs();
    }
}
