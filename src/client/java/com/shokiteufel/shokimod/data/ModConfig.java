package com.shokiteufel.shokimod.data;

import com.shokiteufel.shokimod.chat.TranslatableLanguage;
import com.shokiteufel.shokimod.render.DropBanner;
import com.shokiteufel.shokimod.render.ShinyAlert;
import com.shokiteufel.shokimod.util.AlertVolume;
import com.shokiteufel.shokimod.util.ItemValue;
import com.shokiteufel.shokimod.util.ModPaths;
import com.shokiteufel.shokimod.gui.ColorPickerScreen;
import com.shokiteufel.shokimod.gui.ChatRuleScreen;
import com.shokiteufel.shokimod.gui.HudEditorScreen;
import com.shokiteufel.shokimod.gui.CustomMobScreen;
import com.shokiteufel.shokimod.gui.MarkerSettingsScreen;
import com.shokiteufel.shokimod.gui.BannerDesignScreen;
import com.shokiteufel.shokimod.gui.SoundPickerScreen;
import com.shokiteufel.shokimod.handler.CakeReminder;
import com.shokiteufel.shokimod.handler.DeployableReminder;
import com.shokiteufel.shokimod.handler.GuildEvents;
import com.shokiteufel.shokimod.handler.PestReminder;
import com.shokiteufel.shokimod.handler.ProfitTracker;
import com.shokiteufel.shokimod.handler.RareLootHandler;
import com.shokiteufel.shokimod.handler.VisitorReminder;
import com.shokiteufel.shokimod.scanner.GardenVisitors;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.annotations.Expose;
import com.google.gson.annotations.SerializedName;
import io.github.notenoughupdates.moulconfig.Config;
import io.github.notenoughupdates.moulconfig.annotations.*;
import io.github.notenoughupdates.moulconfig.common.text.StructuredText;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;
import net.minecraft.client.Minecraft;

import java.io.File;
import java.io.FileReader;
import java.io.FileWriter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.List;
import java.util.Optional;

public class ModConfig extends Config {

    // ★Fix 1: removed final so it can be overwritten with the data loaded from the file
    public static ModConfig INSTANCE = new ModConfig();

    /**
     * The background opacity that every box of the HUD starts with: zero, so just the text with no box behind it (the user's request, 4.12.: "background should generally be at 0% by default").
     * Before, each one started at 100%, four at 50%. Applies only to files that do not yet contain the value: what is already saved stays as it is.
     */
    public static final float HUD_BACKGROUND = 0.0f;

    // ★Fix 2: set up a Gson for save & load (configured to process only fields marked @Expose)
    /** Package-private so that reading old files (moves such as {@link #migrateForge}) can be tested with real JSON */
    static final Gson GSON = new GsonBuilder()
            .excludeFieldsWithoutExposeAnnotation()
            .setPrettyPrinting()
            .create();

    /**
     * The tab that was last open in the settings window - its identifier, as MoulConfig keeps it.
     *
     * The window remembers it when you switch and opens it again the next time. Empty means:
     * none remembered yet, so the first one applies. If the tab ever disappears, it silently stays with the first.
     */
    @Expose
    public String lastTab = null;

    /**
     * The text in the search field of the settings window, as it was when the window was closed.
     *
     * It comes back the next time you open it, along with the filtered list - and with it the hidden tabs that the
     * search field unlocks. Empty or missing means: no search text. It is in the file in plain text: whoever types the code word
     * of a hidden tab and closes the window will then have it there too.
     */
    @Expose
    public String lastSearch = null;

    /** What was chosen in /shoki minioncalculator */
    @Expose
    public com.shokiteufel.shokimod.gui.MinionCalcScreen.Choices minionCalc = new com.shokiteufel.shokimod.gui.MinionCalcScreen.Choices();

    // ★Fix 3: changed the save location to config/shokimod/shokimod_config.properties
    private static File getConfigFile() {
        // Build the path to the "config/shokimod" folder
        File dir = ModPaths.configDir().toFile();

        // If the "shokimod" folder does not exist, create it
        if (!dir.exists()) {
            dir.mkdirs();
        }

        // Point to "shokimod_config.properties" inside that folder
        return new File(dir, "shokimod_config.properties");
    }
    // ★Fix 4: improved the method that loads the file at startup
    /**
     * Until now, dyes got their channels from the drops: sharing to party and guild was one
     * switch for both. Whoever had "Share dyes" on gets the two checkboxes set once
     * the way they stood - so nothing changes for them, and from then on
     * drops and dyes can be set separately.
     */
    static void migrateDyeChannels(RareLootCategory c) {
        if (c == null || c.dyeChannelsMigrated) return;
        if (c.dyeShare) {
            c.dyeShareParty = c.shareParty;
            c.dyeShareGuild = c.shareGuild;
        }
        c.dyeChannelsMigrated = true;
    }

    /**
     * Up to 2.2.2 the Forge had a category of its own; it now lives under Mining > Forge. What was there (slots with their times,
     * position and size of the box, number of slots) moves over once, and the old field is emptied - an empty field is not
     * saved, so a second run finds nothing any more.
     *
     * Back then the Forge was on by default, now it is off by default. Whoever never touched it should therefore not keep it
     * unasked: the switch goes to off during the move and is turned on again when needed.
     *
     * @return whether anything was carried over (then a save is needed)
     */
    static boolean migrateForge(ModConfig config) {
        if (config == null || config.forge == null) return false;
        if (config.mining == null) config.mining = new MiningCategory();
        ForgeCategory old = config.forge;
        config.forge = null;
        config.mining.forge = old;
        old.enabled = false;
        return true;
    }

    /**
     * The Forge's early warning was set in minutes up to 2.4.7 (0 = no early warning, otherwise 1 to 5), now in seconds (10 to 600)
     * with a switch of its own. An old file still carries the minutes: 0 turns the early warning off and leaves the seconds as they
     * are; otherwise the minutes are turned into seconds. After that the old field is empty and is no longer written.
     *
     * @return whether anything was carried over (then a save is needed)
     */
    static boolean migrateForgeAlert(ForgeCategory forge) {
        if (forge == null || forge.alertBeforeMinutes == null) return false;
        int minutes = forge.alertBeforeMinutes;
        forge.alertBeforeMinutes = null;
        forge.alertEarly = minutes > 0;
        if (minutes > 0) forge.alertBeforeSeconds = minutes * 60;
        return true;
    }

    /**
     * The glow of the HUD text was on by default up to 2.4.8 and has not been since 2.4.9 (cost: nine passes per line, on a
     * large panel half the frame rate). Because the default is stored in the file, everyone who never touched the switch still has
     * "on" - and they are the ones losing frames to the panel. So it is set to off once; whoever likes it turns it on again
     * (now with four instead of eight offsets) and keeps it, because the marker prevents a second time.
     *
     * @return whether anything was changed (then a save is needed)
     */
    static boolean migrateHudGlow(HudCategory hud) {
        if (hud == null || hud.glowDefaultMoved) return false;
        hud.glowDefaultMoved = true;
        hud.glowingHudText = false;
        return true;
    }

    /**
     * The parts of Fishing that were added since 2.4.10 (Hook display, Bait display, Cocoon settings): a file from before does not know them, and
     * values damaged by hand are reset to what is allowed.
     */
    /** The cocoon settings of the Slayer tab (since 2.4.11): add missing parts */
    static void repairSlayerCocoon(SlayerCategory slayer) {
        if (slayer == null) return;
        if (slayer.cocoonBannerDesign == null) slayer.cocoonBannerDesign = BannerDesign.ALERT_BAND;
        if (slayer.cocoonSoundFile == null) slayer.cocoonSoundFile = "";
        if (slayer.spawnWhite == null) slayer.spawnWhite = SlayerCategory.SpawnParticleMode.AS_IS;
        if (slayer.spawnPurple == null) slayer.spawnPurple = SlayerCategory.SpawnParticleMode.AS_IS;
        if (slayer.spawnSlayer == null) slayer.spawnSlayer = SlayerCategory.SpawnParticleMode.AS_IS;
    }

    /** Skill progress (since 2.4.12): add missing parts, bring dimensions into the allowed range, write the color for the picker */
    static void repairSkillProgress(ModConfig c) {
        if (c == null) return;
        if (c.skillProgress == null) c.skillProgress = new SkillProgressCategory();
        SkillProgressCategory p = c.skillProgress;
        if (p.bar == null) p.bar = new SkillBarCategory();
        if (p.overflow == null) p.overflow = new SkillOverflowCategory();
        if (p.skills == null) p.skills = new HashMap<>();
        p.skills.values().removeIf(v -> v == null);
        if (p.lastSkill == null) p.lastSkill = "";
        p.bar.colour = ColourText.forPicker(p.bar.colour, 0xFF0000);
        p.bar.width = Math.max(100, Math.min(1000, p.bar.width));
        p.bar.height = Math.max(3, Math.min(15, p.bar.height));
    }

    /**
     * Inventory (since 2.11.9): the features for bazaar and auction house, sacks and pets live in sub-tabs of their own ({@link BazaarAuctionCategory}, {@link SacksCategory},
     * {@link PetsCategory}). An old file still carries them in {@link InventoryCategory} itself (inventory.auctions, inventory.searchOverlay ...): what is there moves over once,
     * and the old field is emptied - an empty field is not saved, so a second run finds nothing any more. If one of the three groups is missing (old or hand-edited
     * file), the default applies.
     *
     * @return whether anything was carried over (then a save is needed)
     */
    static boolean migrateInventoryGroups(ModConfig config) {
        if (config == null) return false;
        if (config.inventory == null) config.inventory = new InventoryCategory();
        InventoryCategory inv = config.inventory;
        if (inv.bazaarAuction == null) inv.bazaarAuction = new BazaarAuctionCategory();
        if (inv.sacks == null) inv.sacks = new SacksCategory();
        if (inv.pets == null) inv.pets = new PetsCategory();
        boolean moved = false;
        if (inv.auctions != null) {
            inv.bazaarAuction.auctions = inv.auctions;
            inv.auctions = null;
            moved = true;
        }
        if (inv.bazaar != null) {
            inv.bazaarAuction.bazaar = inv.bazaar;
            inv.bazaar = null;
            moved = true;
        }
        if (inv.flips != null) {
            inv.bazaarAuction.flips = inv.flips;
            inv.flips = null;
            moved = true;
        }
        if (inv.recipeCost != null) {
            inv.bazaarAuction.recipeCost = inv.recipeCost;
            inv.recipeCost = null;
            moved = true;
        }
        if (inv.itemSearch != null) {
            inv.bazaarAuction.itemSearch = inv.itemSearch;
            inv.itemSearch = null;
            moved = true;
        }
        if (inv.searchOverlay != null) {
            inv.bazaarAuction.searchOverlay = inv.searchOverlay;
            inv.searchOverlay = null;
            moved = true;
        }
        if (inv.quickSearch != null) {
            inv.bazaarAuction.quickSearch = inv.quickSearch;
            inv.quickSearch = null;
            moved = true;
        }
        if (inv.auctionDuration != null) {
            inv.bazaarAuction.auctionDuration = inv.auctionDuration;
            inv.auctionDuration = null;
            moved = true;
        }
        if (inv.sackValue != null) {
            inv.sacks.sackValue = inv.sackValue;
            inv.sackValue = null;
            moved = true;
        }
        if (inv.sackOverview != null) {
            inv.sacks.sackOverview = inv.sackOverview;
            inv.sackOverview = null;
            moved = true;
        }
        if (inv.chestValue != null) {
            inv.sacks.chestValue = inv.chestValue;
            inv.chestValue = null;
            moved = true;
        }
        if (inv.huntingBoxValue != null) {
            inv.sacks.huntingBoxValue = inv.huntingBoxValue;
            inv.huntingBoxValue = null;
            moved = true;
        }
        if (inv.petLevel != null) {
            inv.pets.petLevel = inv.petLevel;
            inv.petLevel = null;
            moved = true;
        }
        if (inv.petExpTooltip != null) {
            inv.pets.petExpTooltip = inv.petExpTooltip;
            inv.petExpTooltip = null;
            moved = true;
        }
        // Since 2.12.7 the pet features from HUD, Alerts and Logs are under Inventory > Pets
        if (config.hud != null && config.hud.pet != null) {
            inv.pets.petHud = config.hud.pet;
            config.hud.pet = null;
            moved = true;
        }
        if (config.chat != null && config.chat.petMax != null) {
            inv.pets.petMax = config.chat.petMax;
            config.chat.petMax = null;
            moved = true;
        }
        if (config.logs != null && config.logs.petLog != null) {
            // A saved "off" changes nothing (the default is off), an "on" moves along
            if (config.logs.petLog) inv.pets.petLog = true;
            config.logs.petLog = null;
            moved = true;
        }
        // Since 2.12.8 Pet Drop Rarity (previously Chat > Rare Drop Messages) is there too
        if (config.chatTab != null && config.chatTab.rareDrop != null && config.chatTab.rareDrop.petRarity != null) {
            if (config.chatTab.rareDrop.petRarity) inv.pets.petRarity = true;
            config.chatTab.rareDrop.petRarity = null;
            moved = true;
        }
        return moved;
    }

    /** Inventory (since 2.4.13): add missing parts */
    static void repairInventory(ModConfig c) {
        if (c == null) return;
        if (c.inventory == null) c.inventory = new InventoryCategory();
        // Since 2.11.9 many features live in sub-tabs: what an old file still carries in the old place moves first
        migrateInventoryGroups(c);
        if (c.inventory.bazaarAuction.auctions == null) c.inventory.bazaarAuction.auctions = new AuctionHouseHelpersCategory();
        // The colors of the markings in the auction house: in the picker's format (an old hex value is rewritten, anything unreadable replaced by the default)
        AuctionHouseHelpersCategory auctions = c.inventory.bazaarAuction.auctions;
        auctions.soldColour = ColourText.forPicker(auctions.soldColour, 0x55FF55);
        auctions.expiredColour = ColourText.forPicker(auctions.expiredColour, 0xFF5555);
        auctions.underbidColour = ColourText.forPicker(auctions.underbidColour, 0xFFAA00);
        if (c.inventory.bazaarAuction.bazaar == null) c.inventory.bazaarAuction.bazaar = new BazaarHelpersCategory();
        if (c.inventory.bazaarAuction.flips == null) c.inventory.bazaarAuction.flips = new BazaarCategory();
        if (c.inventory.bazaarAuction.flips.tax == null) c.inventory.bazaarAuction.flips.tax = SellTax.PLAIN;
        if (c.inventory.itemValue == null) c.inventory.itemValue = new EstimatedItemValueCategory();
        // NPC Shop Values: if the block or a value is missing (old or hand-edited file), the default applies; the number of entries stays between 3 and 20
        if (c.inventory.shopValue == null) c.inventory.shopValue = new ShopValueCategory();
        if (c.inventory.shopValue.source == null) c.inventory.shopValue.source = ShopValueSource.INSTANT_SELL;
        if (c.inventory.shopValue.position == null) c.inventory.shopValue.position = ShopValuePosition.LEFT_OF_WINDOW;
        c.inventory.shopValue.entries = Math.clamp(c.inventory.shopValue.entries, 3, 20);
        // Recipe cost: if the block or a value is missing (old or hand-edited file), the default applies
        if (c.inventory.bazaarAuction.recipeCost == null) c.inventory.bazaarAuction.recipeCost = new RecipeCostCategory();
        if (c.inventory.bazaarAuction.recipeCost.mode == null) c.inventory.bazaarAuction.recipeCost.mode = RecipeCostMode.INSTANT_BUY;
        if (c.inventory.bazaarAuction.recipeCost.position == null) c.inventory.bazaarAuction.recipeCost.position = RecipeCostPosition.ABOVE_WINDOW;
        if (c.inventory.bazaarAuction.itemSearch == null) c.inventory.bazaarAuction.itemSearch = new ItemSearchCategory();
        // Sack value: if the block or a value is missing (old or hand-edited file), the default applies; the number of entries stays between 3 and 20
        if (c.inventory.bookLevel == null) c.inventory.bookLevel = new BookLevelCategory();
        // Calendar real time: if the block is missing (old or hand-edited file), the default applies
        if (c.inventory.calendarRealTime == null) c.inventory.calendarRealTime = new CalendarRealTimeCategory();
        // Pet level number: if the block is missing (old or hand-edited file), the default applies
        if (c.inventory.pets.petLevel == null) c.inventory.pets.petLevel = new PetLevelCategory();
        if (c.inventory.pets.petCandy == null) c.inventory.pets.petCandy = new PetCandyCategory();
        // Pet exp tooltip: if the block is missing (old or hand-edited file), the default applies
        if (c.inventory.pets.petExpTooltip == null) c.inventory.pets.petExpTooltip = new PetExpTooltipCategory();
        // Pet panel and Pet maxed (here since 2.12.7): if the block is missing, the default applies
        if (c.inventory.pets.petHud == null) c.inventory.pets.petHud = new PetHudCategory();
        if (c.inventory.pets.petMax == null) c.inventory.pets.petMax = new PetMaxCategory();
        // Hunting Box value: if the block or a value is missing (old or hand-edited file), the default applies
        if (c.inventory.sacks.huntingBoxValue == null) c.inventory.sacks.huntingBoxValue = new HuntingBoxValueCategory();
        if (c.inventory.sacks.huntingBoxValue.mode == null) c.inventory.sacks.huntingBoxValue.mode = SackValueMode.INSTANT_SELL;
        if (c.inventory.sacks.huntingBoxValue.position == null) c.inventory.sacks.huntingBoxValue.position = ShopValuePosition.LEFT_OF_WINDOW;
        if (c.inventory.sacks.sackValue == null) c.inventory.sacks.sackValue = new SackValueCategory();
        if (c.inventory.sacks.sackValue.mode == null) c.inventory.sacks.sackValue.mode = SackValueMode.INSTANT_SELL;
        if (c.inventory.sacks.sackValue.position == null) c.inventory.sacks.sackValue.position = ShopValuePosition.LEFT_OF_WINDOW;
        c.inventory.sacks.sackValue.entries = Math.clamp(c.inventory.sacks.sackValue.entries, 3, 20);
        // Chest value: if the block or a value is missing (old or hand-edited file), the default applies
        if (c.inventory.sacks.chestValue == null) c.inventory.sacks.chestValue = new ChestValueCategory();
        if (c.inventory.sacks.chestValue.position == null) c.inventory.sacks.chestValue.position = ShopValuePosition.LEFT_OF_WINDOW;
        c.inventory.sacks.chestValue.entries = Math.clamp(c.inventory.sacks.chestValue.entries, 0, 20);
        // Sack overview: if the block or a value is missing (old or hand-edited file), the default applies
        if (c.inventory.sacks.sackOverview == null) c.inventory.sacks.sackOverview = new SackOverviewCategory();
        if (c.inventory.sacks.sackOverview.mode == null) c.inventory.sacks.sackOverview.mode = SackValueMode.INSTANT_SELL;
        c.inventory.sacks.sackOverview.pageSize = Math.clamp(c.inventory.sacks.sackOverview.pageSize, 5, 20);
        // Auction duration: if the block is missing (old or hand-edited file), the default applies; the days stay in the range 3 to 14
        if (c.inventory.bazaarAuction.auctionDuration == null) c.inventory.bazaarAuction.auctionDuration = new AuctionDurationCategory();
        c.inventory.bazaarAuction.auctionDuration.days = Math.clamp(c.inventory.bazaarAuction.auctionDuration.days, 3, 14);
        // Search overlay: if the block is missing (old or hand-edited file), the default applies; suggestions and history stay between 0 and 10, the lists are never null
        if (c.inventory.bazaarAuction.searchOverlay == null) c.inventory.bazaarAuction.searchOverlay = new SearchOverlayCategory();
        c.inventory.bazaarAuction.searchOverlay.maxSuggestions = Math.clamp(c.inventory.bazaarAuction.searchOverlay.maxSuggestions, 0, 10);
        c.inventory.bazaarAuction.searchOverlay.historyLength = Math.clamp(c.inventory.bazaarAuction.searchOverlay.historyLength, 0, 10);
        if (c.inventory.bazaarAuction.searchOverlay.bazaarHistory == null) c.inventory.bazaarAuction.searchOverlay.bazaarHistory = new ArrayList<>();
        if (c.inventory.bazaarAuction.searchOverlay.auctionHistory == null) c.inventory.bazaarAuction.searchOverlay.auctionHistory = new ArrayList<>();
        // Quick search: if the block is missing (old or hand-edited file), the default applies; the suggestions stay between 1 and 10; the lists are never null and obey the rules
        // (at most six names, cleaned up, without empty ones and without duplicates)
        if (c.inventory.bazaarAuction.quickSearch == null) c.inventory.bazaarAuction.quickSearch = new QuickSearchCategory();
        c.inventory.bazaarAuction.quickSearch.maxSuggestions = Math.clamp(c.inventory.bazaarAuction.quickSearch.maxSuggestions, 1, 10);
        c.inventory.bazaarAuction.quickSearch.bazaarButtons = com.shokiteufel.shokimod.util.QuickSearchRules.normalize(c.inventory.bazaarAuction.quickSearch.bazaarButtons);
        c.inventory.bazaarAuction.quickSearch.auctionButtons = com.shokiteufel.shokimod.util.QuickSearchRules.normalize(c.inventory.bazaarAuction.quickSearch.auctionButtons);
        // Heart perks: if the block is missing (old or hand-edited file), the default applies
        if (c.inventory.heartPerks == null) c.inventory.heartPerks = new HeartPerksCategory();
        // Stats tuning: if the block is missing (old or hand-edited file), the default applies
        if (c.inventory.statsTuning == null) c.inventory.statsTuning = new StatsTuningCategory();
        // Chocolate Factory: if the block is missing (old or hand-edited file), the default applies; the box's position stays on screen
        if (c.inventory.chocolateFactory == null) c.inventory.chocolateFactory = new ChocolateFactoryCategory();
        ChocolateFactoryCategory chocolate = c.inventory.chocolateFactory;
        chocolate.hudX = clampHud(chocolate.hudX, 0f, 1f, 0.02f);
        chocolate.hudY = clampHud(chocolate.hudY, 0f, 1f, 0.12f);
        chocolate.hudScale = clampHud(chocolate.hudScale, 0.5f, 3f, 1.0f);
        chocolate.hudAlpha = clampHud(chocolate.hudAlpha, 0f, 1f, HUD_BACKGROUND);
        EstimatedItemValueCategory v = c.inventory.itemValue;
        if (v.priceSource == null) v.priceSource = EivPriceSource.INSTANT_SELL;
        v.hoverDelay = Math.max(0, Math.min(2000, v.hoverDelay));
        v.enchantmentsCap = Math.max(1, Math.min(30, v.enchantmentsCap));
        v.starMaterialCap = Math.max(1, Math.min(15, v.starMaterialCap));
    }

    /** Misc (since 2.4.16): add missing parts, bring counters and format into the allowed range */
    static void repairMisc(ModConfig c) {
        if (c == null) return;
        if (c.misc == null) c.misc = new MiscCategory();
        if (c.misc.npcLimit == null) c.misc.npcLimit = new NpcDayLimitCategory();
        if (c.misc.legionBobbin == null) c.misc.legionBobbin = new LegionBobbinCategory();
        NpcDayLimitCategory n = c.misc.npcLimit;
        if (n.numberFormat == null) n.numberFormat = NpcNumberFormat.SHORT;
        n.soldCoins = Math.max(0L, n.soldCoins);
        n.gmtEpochDay = Math.max(0L, n.gmtEpochDay);
    }

    /** UI & Visuals: add missing parts (a file from before or a hand-written "null" does not know them) */
    static void repairUiVisuals(ModConfig c) {
        if (c == null) return;
        if (c.uiVisuals == null) c.uiVisuals = new UiVisualsCategory();
        if (c.uiVisuals.inputCalculator == null) c.uiVisuals.inputCalculator = new InputCalculatorCategory();
    }

    /**
     * 26.3 switch (since 2.6.2): a file from before does not know it - then the default (on) stays; only a hand-written "null" is replaced by it.
     * A saved "off" stays off.
     */
    static void repairUpdate263(ModConfig c) {
        if (c == null) return;
        if (c.update263 == null) c.update263 = new Update263Category();
    }

    /** Remembered player names (Chat > Tab Complete): never null, only valid names (up to 16 letters, digits and underscores), no duplicates, at most 5000 */
    static java.util.List<String> cleanNames(java.util.List<String> names) {
        java.util.LinkedHashSet<String> out = new java.util.LinkedHashSet<>();
        if (names != null) {
            for (String name : names) {
                if (name != null && name.matches("[A-Za-z0-9_]{1,16}")) out.add(name);
                if (out.size() >= 5000) break;
            }
        }
        return new java.util.ArrayList<>(out);
    }

    /**
     * The order of the parts of Player Messages from a file: unknown names (Gson turns them into null) and duplicates are dropped, the order of the others
     * stays. A part that is missing stays missing - whoever deleted it from the list does not want to see it. If nothing is left (or the list is missing), the default applies.
     */
    static List<MessagePart> cleanParts(List<MessagePart> parts) {
        List<MessagePart> out = new ArrayList<>();
        if (parts != null) {
            for (MessagePart part : parts) {
                if (part != null && !out.contains(part)) out.add(part);
            }
        }
        return out.isEmpty() ? PlayerMessagesCategory.defaultParts() : out;
    }

    /**
     * Once (since 2.9.2): empty the remembered friends and best friends. Up to 2.9.1 they were read with the letters of the color codes ("bThrowpoe" instead of "Throwpo"), and
     * such names cannot be told apart from correct ones - they would otherwise stay in the suggestion list forever. The mod relearns the list as soon as {@code /friend list}
     * is shown. The guild stays, it was read from the plain text. After that the marker is set, a second run changes nothing.
     *
     * @return whether anything was emptied (then a save is needed)
     */
    static boolean migrateFriendNames(ModConfig config) {
        if (config == null || config.chatTab == null || config.chatTab.tabComplete == null) return false;
        TabCompleteCategory tab = config.chatTab.tabComplete;
        if (tab.friendNamesVersion >= 1) return false;
        tab.knownFriends = new ArrayList<>();
        tab.knownBestFriends = new ArrayList<>();
        tab.friendNamesVersion = 1;
        return true;
    }

    /** Chat (since 2.4.18): add missing parts, bring unknown selections and sliders into the allowed range */
    static void repairChatTab(ModConfig c) {
        if (c == null) return;
        if (c.chatTab == null) c.chatTab = new ChatTabCategory();
        if (c.chatTab.filterTypes == null) c.chatTab.filterTypes = new ChatFilterTypesCategory();
        // Chat (part 2): the two subcategories (no selections in them, so nothing else to repair)
        if (c.chatTab.compactPotion == null) c.chatTab.compactPotion = new CompactPotionCategory();
        if (c.chatTab.rareDrop == null) c.chatTab.rareDrop = new RareDropMessagesCategory();
        // Chat (part 3): Sound Responses and Tab Complete; the remembered names must be player names
        if (c.chatTab.soundResponse == null) c.chatTab.soundResponse = new ChatSoundResponseCategory();
        if (c.chatTab.tabComplete == null) c.chatTab.tabComplete = new TabCompleteCategory();
        // Chat Tabs: if the block is missing (old file) or a number is damaged, the default or the allowed value applies
        if (c.chatTab.channelTabs == null) c.chatTab.channelTabs = new ChatTabsCategory();
        if (c.chatTab.channelTabs.position == null) c.chatTab.channelTabs.position = ChatTabsPosition.ABOVE;
        if (c.chatTab.channelTabs.customName == null) c.chatTab.channelTabs.customName = "Custom";
        c.chatTab.channelTabs.historyLines = Math.clamp(c.chatTab.channelTabs.historyLines, 100, 1000);
        // Chat (part 4): the order of the parts must be a list of valid parts; for the translator, a language and a code that is one
        if (c.chatTab.playerMessages == null) c.chatTab.playerMessages = new PlayerMessagesCategory();
        c.chatTab.playerMessages.partsOrder = cleanParts(c.chatTab.playerMessages.partsOrder);
        if (c.chatTab.translator == null) c.chatTab.translator = new TranslatorCategory();
        if (c.chatTab.translator.languageName == null) c.chatTab.translator.languageName = TranslatableLanguage.ENGLISH;
        c.chatTab.translator.languageCode = TranslatableLanguage.cleanCode(c.chatTab.translator.languageCode);
        TabCompleteCategory tab = c.chatTab.tabComplete;
        tab.knownFriends = cleanNames(tab.knownFriends);
        tab.knownBestFriends = cleanNames(tab.knownBestFriends);
        tab.knownGuildMembers = cleanNames(tab.knownGuildMembers);
        ChatFilterTypesCategory f = c.chatTab.filterTypes;
        if (f.powderGoblinEggs == null) f.powderGoblinEggs = PowderGoblinEggs.YELLOW_UP;
        if (f.powderRuby == null) f.powderRuby = PowderGemstones.FINE_UP;
        if (f.powderSapphire == null) f.powderSapphire = PowderGemstones.FINE_UP;
        if (f.powderAmber == null) f.powderAmber = PowderGemstones.FINE_UP;
        if (f.powderAmethyst == null) f.powderAmethyst = PowderGemstones.FINE_UP;
        if (f.powderJade == null) f.powderJade = PowderGemstones.FINE_UP;
        if (f.powderTopaz == null) f.powderTopaz = PowderGemstones.FINE_UP;
        if (f.powderJasper == null) f.powderJasper = PowderGemstones.FINE_UP;
        f.powderThreshold = Math.max(0, Math.min(60000, f.powderThreshold));
        f.essenceThreshold = Math.max(0, Math.min(20, f.essenceThreshold));
        f.stashHideLow = Math.max(0, Math.min(1_000_000, f.stashHideLow));
    }

    /**
     * The bazaar flips (tax, trades per day) had a top-level tab of their own up to 2.4.14 and now live under Inventory > Bazaar flips.
     * What was there moves over once, and the old field is emptied - an empty field is not saved, so a second run finds
     * nothing any more.
     *
     * @return whether anything was carried over (then a save is needed)
     */
    static boolean migrateBazaarFlips(ModConfig config) {
        if (config == null || config.bazaar == null) return false;
        if (config.inventory == null) config.inventory = new InventoryCategory();
        if (config.inventory.bazaarAuction == null) config.inventory.bazaarAuction = new BazaarAuctionCategory();
        config.inventory.bazaarAuction.flips = config.bazaar;
        config.bazaar = null;
        return true;
    }

    /** Mining > Map: if the block is missing (old file, null), the default is used; the size of a dot stays between 3 and 12 */
    static void repairCrystalMap(MiningCategory mining) {
        if (mining == null) return;
        if (mining.map == null) mining.map = new CrystalMapCategory();
        mining.map.markerSize = Math.clamp(mining.map.markerSize, 3, 12);
    }

    /**
     * The islands of Fishing > Lava to Water from a file: unknown names (Gson turns them into null) and duplicates are dropped, the order of the others stays. An empty list stays empty -
     * "no island" is a valid choice (and the default).
     */
    static List<LavaIsland> cleanIslands(List<LavaIsland> islands) {
        List<LavaIsland> out = new ArrayList<>();
        if (islands != null) {
            for (LavaIsland island : islands) {
                if (island != null && !out.contains(island)) out.add(island);
            }
        }
        return out;
    }

    static void repairFishingExtras(FishingCategory fishing) {
        if (fishing == null) return;
        // Gson turns a selection with an unknown name into null
        if (fishing.compactDoubleHookPosition == null) fishing.compactDoubleHookPosition = CompactDoubleHookPosition.LEFT;
        if (fishing.hookDisplay == null) fishing.hookDisplay = new HookDisplayCategory();
        if (fishing.hookDisplay.customAlertText == null) fishing.hookDisplay.customAlertText = "&c&l!!!";
        fishing.hookDisplay.customReelInTime = Math.max(0f, Math.min(1f, fishing.hookDisplay.customReelInTime));
        if (fishing.baitDisplay == null) fishing.baitDisplay = new BaitDisplayCategory();
        if (fishing.lavaToWater == null) fishing.lavaToWater = new LavaReplacementCategory();
        fishing.lavaToWater.islands = cleanIslands(fishing.lavaToWater.islands);
        if (fishing.cocoon == null) fishing.cocoon = new SeaCocoonCategory();
        if (fishing.cocoon.bannerDesign == null) fishing.cocoon.bannerDesign = BannerDesign.ALERT_BAND;
        if (fishing.cocoon.soundFile == null) fishing.cocoon.soundFile = "";
        if (fishing.cocoon.warnPicks == null) fishing.cocoon.warnPicks = new HashMap<>();
        if (fishing.cocoon.sharePicks == null) fishing.cocoon.sharePicks = new HashMap<>();
        fishing.cocoon.warnPicks.values().removeIf(v -> v == null);
        fishing.cocoon.sharePicks.values().removeIf(v -> v == null);
    }

    /**
     * The pause of the skill XP counter was 60 seconds by default in 0.2.0 and is now 30. A file that still carries the old 60 has
     * never touched the default (a hand-set value would be a different one) and gets the new one once.
     *
     * @return whether anything was changed (then a save is needed)
     */
    static boolean migrateSkillXpIdle(SkillXpCategory c) {
        if (c == null || c.idleDefaultMoved) return false;
        c.idleDefaultMoved = true;
        if (c.idleSeconds == 60) c.idleSeconds = 30;
        return true;
    }

    /**
     * Funny Map and The Mist are under ikohS. Old files still carry them in the old places (the Funny Map at the very top, The Mist under
     * Mining): what is there is carried over once and removed from the old place. After that both categories always exist.
     *
     * @return whether anything was carried over (then a save is needed)
     */
    static boolean migrateIkohS(ModConfig config) {
        boolean moved = false;
        if (config.ikohS == null) config.ikohS = new IkohSCategory();
        if (config.ikohS.dungeon == null) config.ikohS.dungeon = new DungeonCategory();
        // Very old files: the Funny Map at the top of the root -> as of 2.2.10: under ikohS -> now under ikohS > Dungeon
        if (config.funnyMap != null) {
            config.ikohS.funnyMap = config.funnyMap;
            config.funnyMap = null;
            moved = true;
        }
        if (config.ikohS.funnyMap != null) {
            config.ikohS.dungeon.funnyMap = config.ikohS.funnyMap;
            config.ikohS.funnyMap = null;
            moved = true;
        }
        if (config.ikohS.starMobs != null) {
            config.ikohS.dungeon.starMobs = config.ikohS.starMobs;
            config.ikohS.starMobs = null;
            moved = true;
        }
        if (config.mining != null && config.mining.mist != null) {
            config.ikohS.mist = config.mining.mist;
            config.mining.mist = null;
            moved = true;
        }
        // Up to 2.8.15 "Lava to Water" (Noamm) was under Fishing > Lava fishing: what is there is carried over once and removed from the old place
        if (config.fishing != null && config.fishing.lavaFishing != null) {
            config.ikohS.lavaToWater = config.fishing.lavaFishing;
            config.fishing.lavaFishing = null;
            moved = true;
        }
        if (config.ikohS.dungeon.funnyMap == null) config.ikohS.dungeon.funnyMap = new FunnyMapCategory();
        if (config.ikohS.dungeon.starMobs == null) config.ikohS.dungeon.starMobs = new StarMobsCategory();
        if (config.ikohS.dungeon.iHateDoors == null) config.ikohS.dungeon.iHateDoors = new IHateDoorsCategory();
        if (config.ikohS.mist == null) config.ikohS.mist = new MistCategory();
        // A file without the block or with an empty one ("lavaToWater": null) gets the defaults; the color must be one that the picker knows
        if (config.ikohS.lavaToWater == null) config.ikohS.lavaToWater = new LavaSeeThroughCategory();
        config.ikohS.lavaToWater.tintColour = ColourText.forPicker(config.ikohS.lavaToWater.tintColour, 0x3F76E4);
        return moved;
    }

    /** Straighten out the values of a hand-edited file: selections never empty, limits respected */
    static void clampFunnyMap(FunnyMapCategory c) {
        if (c.style == null) c.style = FunnyStyle.CHECKMARKS;
        if (c.playerNames == null) c.playerNames = FunnyPlayerNames.OFF;
        c.darken = Math.max(0, Math.min(100, c.darken));
        c.scale = Math.max(0.5f, Math.min(5f, c.scale));
        c.textScale = Math.max(0.4f, Math.min(1.5f, c.textScale));
        c.checkmarkScale = Math.max(0.3f, Math.min(1.5f, c.checkmarkScale));
        c.doorWidth = Math.max(6, Math.min(10, c.doorWidth));
        c.borderWidth = Math.max(1, Math.min(5, c.borderWidth));
        c.headScale = Math.max(0.3f, Math.min(1.5f, c.headScale));
        c.nameScale = Math.max(0.3f, Math.min(1.5f, c.nameScale));
    }

    /** Straighten out the values of a hand-edited file; always seven slots, never an empty entry */
    static void clampForge(ForgeCategory forge) {
        forge.slots = Math.max(1, Math.min(ForgeCategory.MAX_SLOTS, forge.slots));
        forge.shortlyMinutes = Math.max(1, Math.min(ForgeCategory.MAX_SHORTLY_MINUTES, forge.shortlyMinutes));
        forge.alertBeforeSeconds = Math.max(ForgeCategory.MIN_ALERT_SECONDS, Math.min(ForgeCategory.MAX_ALERT_SECONDS, forge.alertBeforeSeconds));
        if (forge.bannerDesign == null) forge.bannerDesign = BannerDesign.ALERT_BAND;
        if (forge.soundFile == null) forge.soundFile = "";
        if (forge.slotData == null) forge.slotData = new ArrayList<>();
        // Reading and the box access slots 1 to 7 without checking
        while (forge.slotData.size() < ForgeCategory.MAX_SLOTS) forge.slotData.add(new ForgeSlot());
        while (forge.slotData.size() > ForgeCategory.MAX_SLOTS) forge.slotData.removeLast();
        forge.slotData.replaceAll(slot -> slot == null ? new ForgeSlot() : slot);
        for (ForgeSlot slot : forge.slotData) {
            if (slot.state == null) slot.state = "";
            if (slot.item == null) slot.item = "";
        }
    }

    /**
     * Up to 1.15.14 the trap warning lived under Alerts > Reminder. Whoever had set something there
     * keeps it: the old values move once to Garden > Traps and are emptied there - an
     * empty field is not saved, so a second run finds nothing any more.
     *
     * "Away alert minutes" was a slider; now it is a switch with a fixed 60 minutes. Whoever had the
     * slider at 0 has the switch off, any other value means: on.
     *
     * @return whether anything was carried over (then a save is needed)
     */
    static boolean migratePestTraps(ReminderCategory old, GardenTrapsCategory traps) {
        if (old == null || traps == null) return false;
        boolean moved = false;
        if (old.pestTrapAlert != null) {
            traps.alert = old.pestTrapAlert;
            old.pestTrapAlert = null;
            moved = true;
        }
        if (old.pestTrapAt != null) {
            traps.warnAt = old.pestTrapAt;
            old.pestTrapAt = null;
            moved = true;
        }
        if (old.pestTrapRepeatMinutes != null) {
            traps.repeatMinutes = old.pestTrapRepeatMinutes;
            old.pestTrapRepeatMinutes = null;
            moved = true;
        }
        if (old.pestTrapAwayMinutes != null) {
            traps.alertOutside = old.pestTrapAwayMinutes > 0;
            old.pestTrapAwayMinutes = null;
            moved = true;
        }
        if (old.pestTrapCommand != null) {
            traps.command = old.pestTrapCommand;
            old.pestTrapCommand = null;
            moved = true;
        }
        if (old.pestTrapSound != null) {
            traps.sound = old.pestTrapSound;
            old.pestTrapSound = null;
            moved = true;
        }
        if (old.pestTrapSoundFile != null) {
            traps.soundFile = old.pestTrapSoundFile;
            old.pestTrapSoundFile = null;
            moved = true;
        }
        return moved;
    }

    /**
     * "Warn at" can no longer ask for more than there is: three traps stand in the garden, up to ten visitors
     * fit into the queue (you set its size yourself to 5 to 10; the visitor slider may be above
     * it, the warning then counts with the full queue). Up to 1.15.14 the slider
     * for the traps could be dragged to four - with four the warning never came.
     *
     * @return whether a value was straightened out (then a save is needed)
     */
    static boolean clampGarden(GardenCategory garden) {
        if (garden == null) return false;
        boolean changed = false;
        int traps = Math.max(1, Math.min(3, garden.traps.warnAt));
        if (traps != garden.traps.warnAt) {
            garden.traps.warnAt = traps;
            changed = true;
        }
        int queue = GardenVisitors.clampCapacity(garden.visitors.queueSize);
        if (queue != garden.visitors.queueSize) {
            garden.visitors.queueSize = queue;
            changed = true;
        }
        int visitors = Math.max(1, Math.min(GardenVisitors.MAX_CAPACITY, garden.visitors.warnAt));
        if (visitors != garden.visitors.warnAt) {
            garden.visitors.warnAt = visitors;
            changed = true;
        }
        return changed;
    }

    /** A value of the box (position, size, opacity) within the allowed range; anything unreadable (NaN) becomes the default */
    static float clampHud(float value, float min, float max, float fallback) {
        if (Float.isNaN(value) || Float.isInfinite(value)) return fallback;
        return Math.max(min, Math.min(max, value));
    }

    /**
     * The three parts of the garden that were added since 2.5.4 (Visitor Shopping List, Visitor Reward Warning, Garden Plots Widget): a file from before does not know them,
     * and numbers damaged by hand are reset to what is allowed.
     *
     * @return whether a value was straightened out (then a save is needed)
     */
    static boolean repairGardenTools(GardenCategory garden) {
        if (garden == null) return false;
        if (garden.shoppingList == null) garden.shoppingList = new GardenShoppingListCategory();
        if (garden.rewardWarning == null) garden.rewardWarning = new GardenRewardWarningCategory();
        if (garden.plots == null) garden.plots = new GardenPlotsCategory();
        // Visitor chat: if the block or the choice of price is missing (old or hand-edited file), the default applies
        if (garden.visitorChat == null) garden.visitorChat = new GardenVisitorChatCategory();
        if (garden.visitorChat.priceSource == null) garden.visitorChat.priceSource = VisitorPriceSource.NPC;
        boolean changed = false;

        GardenRewardWarningCategory w = garden.rewardWarning;
        // The old default 341 was Left Control before 26.3; the game now counts it as 224, so 341 matched no key at all
        if (w.bypassKey == 341) {
            w.bypassKey = 224;
            changed = true;
        }
        int perCopper = Math.max(1, Math.min(50_000, w.coinsPerCopperPrice));
        int loss = Math.max(1, Math.min(500_000, w.coinsLossThreshold));
        int transparency = Math.max(0, Math.min(255, w.transparency));
        changed |= perCopper != w.coinsPerCopperPrice || loss != w.coinsLossThreshold || transparency != w.transparency;
        w.coinsPerCopperPrice = perCopper;
        w.coinsLossThreshold = loss;
        w.transparency = transparency;

        GardenShoppingListCategory s = garden.shoppingList;
        float sx = clampHud(s.hudX, 0f, 1f, 0.12f);
        float sy = clampHud(s.hudY, 0f, 1f, 0.20f);
        float ss = clampHud(s.hudScale, 0.5f, 3f, 1.0f);
        float sa = clampHud(s.hudAlpha, 0f, 1f, HUD_BACKGROUND);
        changed |= sx != s.hudX || sy != s.hudY || ss != s.hudScale || sa != s.hudAlpha;
        s.hudX = sx;
        s.hudY = sy;
        s.hudScale = ss;
        s.hudAlpha = sa;

        GardenPlotsCategory p = garden.plots;
        float px = clampHud(p.hudX, 0f, 1f, 0.80f);
        float py = clampHud(p.hudY, 0f, 1f, 0.35f);
        float ps = clampHud(p.hudScale, 0.5f, 3f, 1.0f);
        float pa = clampHud(p.hudAlpha, 0f, 1f, HUD_BACKGROUND);
        changed |= px != p.hudX || py != p.hudY || ps != p.hudScale || pa != p.hudAlpha;
        p.hudX = px;
        p.hudY = py;
        p.hudScale = ps;
        p.hudAlpha = pa;
        // The remembered icons: exactly 25 slots (the barn and 24 plots); if the list is missing or has a different length, whatever fits is kept
        if (p.icons == null || p.icons.length != 25) {
            String[] fresh = new String[25];
            if (p.icons != null) System.arraycopy(p.icons, 0, fresh, 0, Math.min(p.icons.length, 25));
            p.icons = fresh;
            changed = true;
        }
        // Pest Timer: if the block is missing (old file) or a number is damaged, the default or the allowed value applies
        if (garden.pestTimer == null) {
            garden.pestTimer = new GardenPestTimerCategory();
            changed = true;
        }
        GardenPestTimerCategory t = garden.pestTimer;
        int warn = Math.clamp(t.warnBefore, 1, 30);
        int normal = Math.clamp(t.customCooldownTime, 30, 300);
        int finnegan = Math.clamp(t.customCooldownTimeFinnegan, 30, 300);
        float tx = clampHud(t.hudX, 0f, 1f, 0.02f);
        float ty = clampHud(t.hudY, 0f, 1f, 0.30f);
        float ts = clampHud(t.hudScale, 0.5f, 3f, 1.0f);
        float ta = clampHud(t.hudAlpha, 0f, 1f, HUD_BACKGROUND);
        changed |= warn != t.warnBefore || normal != t.customCooldownTime || finnegan != t.customCooldownTimeFinnegan
                || tx != t.hudX || ty != t.hudY || ts != t.hudScale || ta != t.hudAlpha;
        t.warnBefore = warn;
        t.customCooldownTime = normal;
        t.customCooldownTimeFinnegan = finnegan;
        t.hudX = tx;
        t.hudY = ty;
        t.hudScale = ts;
        t.hudAlpha = ta;
        if (t.soundFile == null) {
            t.soundFile = "";
            changed = true;
        }
        // Farming HUD: if the block is missing (old file) or a number is damaged, the default or the allowed value applies
        if (garden.farmingHud == null) {
            garden.farmingHud = new GardenFarmingHudCategory();
            changed = true;
        }
        GardenFarmingHudCategory f = garden.farmingHud;
        int decimals = Math.clamp(f.decimals, 0, 6);
        int bpsSeconds = Math.clamp(f.bpsSeconds, 2, 15);
        float fx = clampHud(f.hudX, 0f, 1f, 0.02f);
        float fy = clampHud(f.hudY, 0f, 1f, 0.40f);
        float fs = clampHud(f.hudScale, 0.5f, 3f, 1.0f);
        float fa = clampHud(f.hudAlpha, 0f, 1f, HUD_BACKGROUND);
        changed |= decimals != f.decimals || bpsSeconds != f.bpsSeconds || fx != f.hudX || fy != f.hudY || fs != f.hudScale || fa != f.hudAlpha;
        f.decimals = decimals;
        f.bpsSeconds = bpsSeconds;
        f.hudX = fx;
        f.hudY = fy;
        f.hudScale = fs;
        f.hudAlpha = fa;
        if (f.arrangement == null) {
            f.arrangement = HudArrangement.STACKED;
            changed = true;
        }
        return changed;
    }

    /** The "Pick" button of a sound file: opens the selection and writes the choice back */
    private static Runnable soundPicker(java.util.function.Supplier<String> get,
                                        java.util.function.Consumer<String> set) {
        return () -> Minecraft.getInstance().execute(() ->
                Minecraft.getInstance().setScreenAndShow(new SoundPickerScreen(
                        Minecraft.getInstance().gui.screen(), get, set, 1.0f)));
    }

    /** Read the file - null if it is missing, empty or broken */
    private static ModConfig read(File file) {
        try (FileReader reader = new FileReader(file, java.nio.charset.StandardCharsets.UTF_8)) {
            return GSON.fromJson(reader, ModConfig.class);
        } catch (Exception e) {
            return null;
        }
    }

    public static void load() {
        File file = getConfigFile();
        if (file.exists()) {
            ModConfig loaded = read(file);
            if (loaded == null) {
                // File empty or broken (for example after a crash): first try the backup and
                // set the broken file aside instead of overwriting it with default values
                File backup = new File(file.getParentFile(), file.getName() + ".bak");
                System.err.println("[ShokiMod] Config unreadable - trying the backup");
                try {
                    java.nio.file.Files.copy(file.toPath(), new File(file.getParentFile(),
                            file.getName() + ".corrupt").toPath(),
                            java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                } catch (Exception ignored) {
                    // setting it aside is just an extra
                }
                if (backup.exists()) loaded = read(backup);
            }
            if (loaded != null) INSTANCE = loaded;
        }

        // ★Very important: loading data with Gson wipes the transient (not saved) "button actions", so set them again here!
        if (INSTANCE.mobVisuals == null) INSTANCE.mobVisuals = new MobVisualsCategory();
        if (INSTANCE.chat == null) INSTANCE.chat = new ChatRulesCategory();
        if (INSTANCE.shortcuts == null) INSTANCE.shortcuts = new ArrayList<>();
        Shortcut.normalize(INSTANCE.shortcuts);
        // A file from before 2.5.13 does not know the aliases (then the empty list stays), a hand-edited one may have them as null
        if (INSTANCE.aliases == null) INSTANCE.aliases = new ArrayList<>();
        CommandAlias.normalize(INSTANCE.aliases);
        if (INSTANCE.safari == null) INSTANCE.safari = new SafariCategory();
        // The sub-tab can be null in a file from before 1.1.4
        if (INSTANCE.chat.rareLoot == null) INSTANCE.chat.rareLoot = new RareLootCategory();
        migrateDyeChannels(INSTANCE.chat.rareLoot);
        if (INSTANCE.chat.banner == null) INSTANCE.chat.banner = new BannerCategory();
        migrateBanners();
        if (INSTANCE.hunting == null) INSTANCE.hunting = new HuntingCategory();
        if (INSTANCE.guild == null) INSTANCE.guild = new GuildCategory();
        if (INSTANCE.guild.events == null) INSTANCE.guild.events = new GuildEventsCategory();
        // A config from before 2.0.18 does not know the party section yet
        if (INSTANCE.guild.party == null) INSTANCE.guild.party = new PartyInvitesCategory();
        if (INSTANCE.guild.party.inviteText == null) INSTANCE.guild.party.inviteText = "+";
        if (INSTANCE.guild.events.seenAnnouncements == null) INSTANCE.guild.events.seenAnnouncements = new ArrayList<>();
        // Whoever already had the mod before 1.2.11 has saved the field empty. The Gist is the
        // public source and should take effect in old files too without any action
        if (INSTANCE.guild.events.fallbackUrl == null || INSTANCE.guild.events.fallbackUrl.isBlank()) {
            INSTANCE.guild.events.fallbackUrl = GuildEventsCategory.DEFAULT_FALLBACK_URL;
        }
        if (INSTANCE.fishing == null) INSTANCE.fishing = new FishingCategory();
        if (INSTANCE.fishing.treasure == null) INSTANCE.fishing.treasure = new TreasureCategory();
        INSTANCE.fishing.treasure.repair();
        if (INSTANCE.effects == null) INSTANCE.effects = new EffectsCategory();
        if (INSTANCE.effects.list == null) INSTANCE.effects.list = new java.util.LinkedHashMap<>();
        // The Forge lived in a category of its own up to 2.2.2, now under Mining
        if (migrateForge(INSTANCE)) INSTANCE.saveNow();
        if (INSTANCE.mining.forge == null) INSTANCE.mining.forge = new ForgeCategory();
        migrateJungleSkip(INSTANCE.mining);
        if (INSTANCE.mining.corpseTracker == null) INSTANCE.mining.corpseTracker = new CorpseTrackerCategory();
        INSTANCE.mining.corpseTracker.repair();
        repairCrystalMap(INSTANCE.mining);
        // The Forge's early warning counted in minutes up to 2.4.7, now in seconds
        if (migrateForgeAlert(INSTANCE.mining.forge)) INSTANCE.saveNow();
        clampForge(INSTANCE.mining.forge);
        if (INSTANCE.skillXp == null) INSTANCE.skillXp = new SkillXpCategory();
        if (migrateSkillXpIdle(INSTANCE.skillXp)) INSTANCE.saveNow();
        INSTANCE.skillXp.idleSeconds = Math.max(10, Math.min(SkillXpCategory.MAX_IDLE_SECONDS, INSTANCE.skillXp.idleSeconds));
        INSTANCE.skillXp.maxRows = Math.max(1, Math.min(12, INSTANCE.skillXp.maxRows));
        // In the first version of 0.2.1 Funny Map and The Mist lived in other places, now under ikohS
        if (migrateIkohS(INSTANCE)) INSTANCE.saveNow();
        clampFunnyMap(INSTANCE.ikohS.dungeon.funnyMap);
        if (INSTANCE.fishing.hotspot == null) INSTANCE.fishing.hotspot = new HotspotCategory();
        if (INSTANCE.fishing.tracker == null) INSTANCE.fishing.tracker = new SeaTrackerCategory();
        if (INSTANCE.fishing.tracker.view == null) INSTANCE.fishing.tracker.view = SeaView.TOTAL;
        if (INSTANCE.fishing.tracker.mobs == null) INSTANCE.fishing.tracker.mobs = new HashMap<>();
        if (INSTANCE.fishing.tracker.counts == null) INSTANCE.fishing.tracker.counts = new HashMap<>();
        if (INSTANCE.fishing.tracker.areaCounts == null) INSTANCE.fishing.tracker.areaCounts = new HashMap<>();
        if (INSTANCE.fishing.nearby == null) INSTANCE.fishing.nearby = new NearbyRareCategory();
        if (INSTANCE.fishing.nearby.picks == null) INSTANCE.fishing.nearby.picks = new HashMap<>();
        INSTANCE.fishing.nearby.alertRange = Math.max(10, Math.min(48, INSTANCE.fishing.nearby.alertRange));
        INSTANCE.fishing.nearby.hitboxRange = Math.max(5, Math.min(48, INSTANCE.fishing.nearby.hitboxRange));
        if (INSTANCE.fishing.hp == null) INSTANCE.fishing.hp = new SeaHpCategory();
        if (INSTANCE.fishing.hp.picks == null) INSTANCE.fishing.hp.picks = new HashMap<>();
        if (INSTANCE.fishing.hp.sort == null) INSTANCE.fishing.hp.sort = SeaHpSort.LOWEST_HP;
        if (INSTANCE.fishing.hp.soundFile == null) INSTANCE.fishing.hp.soundFile = "";
        INSTANCE.fishing.hp.maxRows = Math.max(1, Math.min(20, INSTANCE.fishing.hp.maxRows));
        if (INSTANCE.fishing.books == null) INSTANCE.fishing.books = new TrashBooksCategory();
        if (INSTANCE.fishing.books.marks == null) INSTANCE.fishing.books.marks = new HashMap<>();
        INSTANCE.fishing.books.marks.replaceAll((name, mark) -> mark == null ? BookMark.NEUTRAL : mark);
        // Up to 1.16.6 it only said "checked or not": checked becomes red, the rest stays neutral
        if (INSTANCE.fishing.books.books != null) {
            for (Map.Entry<String, Boolean> entry : INSTANCE.fishing.books.books.entrySet()) {
                if (entry.getKey() == null) continue;
                INSTANCE.fishing.books.marks.putIfAbsent(entry.getKey(),
                        Boolean.TRUE.equals(entry.getValue()) ? BookMark.RED : BookMark.NEUTRAL);
            }
            INSTANCE.fishing.books.books = null;
            INSTANCE.saveNow();
        }
        if (INSTANCE.fishing.mute == null) INSTANCE.fishing.mute = new MuteCategory();
        if (INSTANCE.fishing.air == null) INSTANCE.fishing.air = new OutOfAirCategory();
        if (INSTANCE.fishing.air.bannerDesign == null) INSTANCE.fishing.air.bannerDesign = "Feesh";
        if (INSTANCE.fishing.air.soundFile == null) INSTANCE.fishing.air.soundFile = "";
        repairFishingExtras(INSTANCE.fishing);
        repairSlayerCocoon(INSTANCE.slayer);
        repairSkillProgress(INSTANCE);
        // The bazaar flips lived in a top-level tab of their own up to 2.4.14, now under Inventory
        if (migrateBazaarFlips(INSTANCE)) INSTANCE.saveNow();
        // Since 2.11.9 the features for bazaar and auction house, sacks and pets live in sub-tabs of Inventory
        if (migrateInventoryGroups(INSTANCE)) INSTANCE.saveNow();
        repairInventory(INSTANCE);
        repairMisc(INSTANCE);
        repairUiVisuals(INSTANCE);
        repairChatTab(INSTANCE);
        // Discard once the friends that were learned with color letters up to 2.9.1
        if (migrateFriendNames(INSTANCE)) INSTANCE.saveNow();
        repairUpdate263(INSTANCE);
        if (INSTANCE.logs == null) INSTANCE.logs = new LogsCategory();
        if (INSTANCE.mining.cold == null) INSTANCE.mining.cold = new ColdAlertCategory();
        if (INSTANCE.mining.cold.bannerDesign == null) INSTANCE.mining.cold.bannerDesign = BannerDesign.ALERT_BAND;
        if (INSTANCE.mining.cold.soundFile == null) INSTANCE.mining.cold.soundFile = "";
        INSTANCE.mining.cold.atCold = Math.max(10, Math.min(99, INSTANCE.mining.cold.atCold));
        if (INSTANCE.chat.reminder == null) INSTANCE.chat.reminder = new ReminderCategory();
        if (INSTANCE.chat.soundVolumes == null) INSTANCE.chat.soundVolumes = new HashMap<>();
        // Hand-edited file: only 0 to 99 are entries, everything else is "as usual"
        INSTANCE.chat.soundVolumes.values().removeIf(v -> v == null || v >= 100);
        INSTANCE.chat.soundVolumes.replaceAll((k, v) -> Math.max(0, v));
        if (INSTANCE.garden == null) INSTANCE.garden = new GardenCategory();
        if (INSTANCE.garden.traps == null) INSTANCE.garden.traps = new GardenTrapsCategory();
        if (INSTANCE.garden.visitors == null) INSTANCE.garden.visitors = new GardenVisitorsCategory();
        if (INSTANCE.garden.pests == null) INSTANCE.garden.pests = new GardenPestsCategory();
        // A config from before 2.1.0 does not know the choice of line yet
        if (INSTANCE.garden.pests.lineMode == null) INSTANCE.garden.pests.lineMode = PestLineMode.ALL;
        if (INSTANCE.deployables == null) INSTANCE.deployables = new DeployablesCategory();
        if (INSTANCE.deployables.umberellaAlert == null) INSTANCE.deployables.umberellaAlert = new UmberellaCategory();
        if (INSTANCE.deployables.endings == null) INSTANCE.deployables.endings = new DeployableEndingsCategory();
        if (INSTANCE.deployables.hud == null) INSTANCE.deployables.hud = new DeployableHudCategory();
        if (INSTANCE.deployables.hud.mode == null) INSTANCE.deployables.hud.mode = DeployableHudMode.OWN;
        INSTANCE.deployables.hud.nearbyRange = Math.max(10, Math.min(100, INSTANCE.deployables.hud.nearbyRange));
        INSTANCE.deployables.hud.maxRows = Math.max(1, Math.min(10, INSTANCE.deployables.hud.maxRows));
        INSTANCE.deployables.hud.ringOpacity = Math.max(10, Math.min(100, INSTANCE.deployables.hud.ringOpacity));
        if (INSTANCE.deployables.hud.ringColour == null) INSTANCE.deployables.hud.ringColour = ColourText.ofRgb(0x55FF55);
        if (INSTANCE.deployables.hud.ringColourOutside == null) INSTANCE.deployables.hud.ringColourOutside = ColourText.ofRgb(0xFFFFFF);
        // A config from before 2.1.17 does not know the shape yet
        if (INSTANCE.deployables.hud.ringShape == null) INSTANCE.deployables.hud.ringShape = RingShape.SPHERE;
        // Up to 1.15.17 the Umberella was a checkbox in the main tab: whoever had the alert on and had not
        // unchecked it now keeps it in its own tab
        if (INSTANCE.deployables.umberella != null) {
            INSTANCE.deployables.umberellaAlert.alert = INSTANCE.deployables.enabled && INSTANCE.deployables.umberella;
            INSTANCE.deployables.umberella = null;
            INSTANCE.saveNow();
        }
        // The trap warning lived under Alerts > Reminder up to 1.15.14
        boolean gardenChanged = migratePestTraps(INSTANCE.chat.reminder, INSTANCE.garden.traps);
        if (clampGarden(INSTANCE.garden)) gardenChanged = true;
        if (repairGardenTools(INSTANCE.garden)) gardenChanged = true;
        if (gardenChanged) INSTANCE.saveNow();
        if (INSTANCE.chat.reminder.cakes == null) INSTANCE.chat.reminder.cakes = new HashMap<>();
        // Ubik's Cube: position and size of the box - a damaged number falls back to the default
        ReminderCategory ubik = INSTANCE.chat.reminder;
        ubik.ubikHudX = clampHud(ubik.ubikHudX, 0f, 1f, 0.75f);
        ubik.ubikHudY = clampHud(ubik.ubikHudY, 0f, 1f, 0.30f);
        ubik.ubikHudScale = clampHud(ubik.ubikHudScale, 0.5f, 3f, 1.0f);
        ubik.ubikHudAlpha = clampHud(ubik.ubikHudAlpha, 0f, 1f, HUD_BACKGROUND);
        // The sub-tab is missing in files up to 1.1.17; until then the three values were one level higher
        MobVisualsCategory visuals = INSTANCE.mobVisuals;
        if (visuals.safari == null) visuals.safari = new MobVisualsCategory.SafariSecretCategory();
        if (visuals.mineshaft == null) visuals.mineshaft = new MobVisualsCategory.MineshaftSecretCategory();
        if (visuals.legacyShinyAlert != null) { visuals.safari.shinyAlert = visuals.legacyShinyAlert; visuals.legacyShinyAlert = null; }
        if (visuals.legacyShinyColour != null) { visuals.safari.shinyColour = visuals.legacyShinyColour; visuals.legacyShinyColour = null; }
        if (visuals.legacyHideyhoFinder != null) { visuals.safari.hideyhoFinder = visuals.legacyHideyhoFinder; visuals.legacyHideyhoFinder = null; }
        // The color picker shows only its own format; older files have six hex digits
        visuals.safari.shinyColour = ColourText.forPicker(visuals.safari.shinyColour, 0xFFD700);
        if (INSTANCE.odin == null) INSTANCE.odin = new OdinCategory();
        if (INSTANCE.odin.playerSize == null) INSTANCE.odin.playerSize = new PlayerSizeCategory();
        if (adoptLegacyPlayerSize(INSTANCE.legacyPlayerSize, INSTANCE.odin.playerSize)) {
            INSTANCE.legacyPlayerSize = null;
            INSTANCE.saveNow();
        }
        if (INSTANCE.slayer == null) INSTANCE.slayer = new SlayerCategory();
        INSTANCE.slayer.highlightColour = ColourText.forPicker(INSTANCE.slayer.highlightColour, 0xFF5555);
        INSTANCE.slayer.minibossColour = ColourText.forPicker(INSTANCE.slayer.minibossColour, 0x55FFFF);
        // The testers' request: the shiny alert should be on for everyone - set it once, after that your own choice counts
        if (!visuals.safari.defaultOnApplied) {
            visuals.safari.defaultOnApplied = true;
            visuals.safari.shinyAlert = true;
        }
        // The shiny switch moved here from the Safari tab; take the old state along once
        if (!visuals.shinyMoved) {
            visuals.shinyMoved = true;
            visuals.safari.shinyAlert = INSTANCE.safari.shinyAlertEnabled;
            if (INSTANCE.safari.shinyColor != null && !INSTANCE.safari.shinyColor.isBlank()) {
                visuals.safari.shinyColour = INSTANCE.safari.shinyColor;
            }
        }
        // Gson leaves an unknown enum word as null - then the default applies
        if (INSTANCE.chat.rareLoot.shardPriceMode == null) INSTANCE.chat.rareLoot.shardPriceMode = ItemValue.PriceMode.INSTANT_SELL;
        if (INSTANCE.chat.rareLoot.bazaarPriceMode == null) INSTANCE.chat.rareLoot.bazaarPriceMode = ItemValue.PriceMode.INSTANT_SELL;
        if (INSTANCE.chat.rareLoot.shareTemplate == null) INSTANCE.chat.rareLoot.shareTemplate = "{prefix} {item} {mf} {value}";
        if (INSTANCE.chat.rareLoot.shareTemplate1 == null) INSTANCE.chat.rareLoot.shareTemplate1 = "";
        if (INSTANCE.chat.rareLoot.shareTemplate2 == null) INSTANCE.chat.rareLoot.shareTemplate2 = "";
        if (INSTANCE.chat.rareLoot.shareTemplate3 == null) INSTANCE.chat.rareLoot.shareTemplate3 = "";
        if (INSTANCE.safari.shinyCallSoundFile == null) INSTANCE.safari.shinyCallSoundFile = "shiny-alert.mp3";

        adoptLegacyCategory();

        // Up to 1.7.11 the inventory route was off by default. That cost exactly the case
        // it was built for: a fished Moby-Duck, worth 1.4M, without a
        // chat line and therefore without an alert. The new default only reaches new files,
        // so it is actively applied once here
        if (INSTANCE.chat.rareLoot.watchVersion < 1) {
            INSTANCE.chat.rareLoot.watchVersion = 1;
            if (!INSTANCE.chat.rareLoot.watchInventory) {
                INSTANCE.chat.rareLoot.watchInventory = true;
                com.shokiteufel.shokimod.ShokiMod.LOGGER.info("[RareLoot] watch inventory switched on once - finds without a chat line now reach the tiers");
            }
            INSTANCE.saveNow();
        }

        // Up to 1.7.8 a rule was four minimum numbers plus "all or one". Now it is
        // one number and two checkboxes - whoever had already entered something keeps it
        boolean adopted = false;
        for (MineshaftRule rule : INSTANCE.mining.mineshaft.shaftRules.values()) {
            if (rule.adopt()) adopted = true;
        }
        if (adopted) INSTANCE.saveNow();

        // Up to 1.9.5 the number with checked types went up to eight. But a mineshaft never
        // has more than four corpses, so such a rule never showed anything
        boolean clamped = false;
        for (MineshaftRule rule : INSTANCE.mining.mineshaft.shaftRules.values()) {
            if (rule.clamp()) clamped = true;
        }
        if (clamped) INSTANCE.saveNow();

        // Since 1.9.12 the profit tracker counts run, day and total separately. Whoever
        // has already been counting does not start at zero for the total: their
        // current count is the only thing there is of it
        if (INSTANCE.profit.totalCounts.isEmpty() && !INSTANCE.profit.counts.isEmpty()) {
            INSTANCE.profit.totalCounts.putAll(INSTANCE.profit.counts);
            INSTANCE.profit.totalUptimeMillis = INSTANCE.profit.uptimeMillis;
            INSTANCE.profit.totalStartedAt = INSTANCE.profit.startedAt;
            INSTANCE.saveNow();
        }

        // The two corpse settings were in the Mining HUD up to 1.7.5. They belong
        // to the Mineshaft and are there now; whoever had set them keeps them
        // Since 1.8.20 the choice is back in the box, where it can also be seen
        if (INSTANCE.mining.mineshaft.corpses != CorpseFilter.OFF
                && INSTANCE.mining.hud.corpses == CorpseFilter.OFF) {
            INSTANCE.mining.hud.corpses = INSTANCE.mining.mineshaft.corpses;
            INSTANCE.mining.mineshaft.corpses = CorpseFilter.OFF;
        }
        if (INSTANCE.mining.hud.corpseCall != CorpseCall.OFF
                && INSTANCE.mining.mineshaft.corpseCall == CorpseCall.OFF) {
            INSTANCE.mining.mineshaft.corpseCall = INSTANCE.mining.hud.corpseCall;
            INSTANCE.mining.hud.corpseCall = CorpseCall.OFF;
        }

        // Whoever had the day box on should keep seeing the day - now in the
        // performance box. After that the old switch is done with
        if (INSTANCE.hud.day != null && INSTANCE.hud.day.showHud) {
            INSTANCE.hud.day.showHud = false;
            INSTANCE.hud.performance.showDay = true;
            INSTANCE.hud.performance.showHud = true;
        }

        // Since 1.19.4 the pet item is by default on a line of its own below the name. Once also for
        // everyone who had not turned it on so far - the switch stays, whoever turns it off afterwards keeps that
        PetHudCategory petHud = INSTANCE.inventory.pets.petHud;
        if (petHud != null && (petHud.heldItemIconScale < 0.4f || petHud.heldItemIconScale > 1.0f)) {
            petHud.heldItemIconScale = 0.75f;
        }
        if (petHud != null && petHud.heldItemLineVersion < 1) {
            petHud.showHeldItem = true;
            petHud.heldItemOwnLine = true;
            petHud.heldItemLineVersion = 1;
            INSTANCE.saveNow();
        }

        // Up to 1.6.14 the color of a shard came from the wrong half of the CHARM line
        // and therefore showed red in the box. It is saved anyway - empty it once,
        // the next drop enters it correctly
        if (INSTANCE.profit.colourVersion < 1) {
            INSTANCE.profit.colours.clear();
            INSTANCE.profit.colourVersion = 1;
        }
        // Up to 2.4.1 the tracker remembered the first color it saw on an item, even in menus that color names differently (Gold Ingot cyan,
        // Enchanted Gold Ingot red). The list now takes precedence; the remembered colors of the goods it does not know are emptied once and
        // remembered anew at the next drop from your own inventory
        if (INSTANCE.profit.colourVersion < 2) {
            INSTANCE.profit.colours.clear();
            INSTANCE.profit.colourVersion = 2;
        }

        // Up to 1.1.0 the glow setting was in the Safari. Whoever had turned it off there
        // should not see it come on again after the move
        if (INSTANCE.safari.glowingHudText != null) {
            INSTANCE.hud.glowingHudText = INSTANCE.safari.glowingHudText;
            INSTANCE.safari.glowingHudText = null;
        }
        // Since 2.4.9 the glow is off by default (on large panels it cost half the frame rate)
        if (migrateHudGlow(INSTANCE.hud)) INSTANCE.saveNow();

        INSTANCE.mobVisuals.resetNameplateScale =
                () -> INSTANCE.mobVisuals.nameplateScale = MobVisualsCategory.DEFAULT_NAMEPLATE_SCALE;
        INSTANCE.mobVisuals.openNearbyPicker = () -> Minecraft.getInstance().execute(() ->
                Minecraft.getInstance().setScreenAndShow(
                        new CustomMobScreen(Minecraft.getInstance().gui.screen(), true)));
        INSTANCE.mobVisuals.openCustomManager = () -> Minecraft.getInstance().execute(() ->
                Minecraft.getInstance().setScreenAndShow(
                        new CustomMobScreen(Minecraft.getInstance().gui.screen(), false)));
        INSTANCE.safari.openMarkerSettings = () -> Minecraft.getInstance().execute(() ->
                Minecraft.getInstance().setScreenAndShow(
                        new MarkerSettingsScreen(Minecraft.getInstance().gui.screen())));
        INSTANCE.hud.openHudEditor = () -> Minecraft.getInstance().execute(() ->
                Minecraft.getInstance().setScreenAndShow(
                        new HudEditorScreen(Minecraft.getInstance().gui.screen(), false)));
        INSTANCE.safari.openContestSound = () -> Minecraft.getInstance().execute(() ->
                Minecraft.getInstance().setScreenAndShow(new SoundPickerScreen(
                        Minecraft.getInstance().gui.screen(),
                        () -> INSTANCE.safari.contestWarningSound,
                        picked -> INSTANCE.safari.contestWarningSound = picked,
                        1.0f)));
        INSTANCE.chat.rareLoot.openTier1Sound = () -> Minecraft.getInstance().execute(() ->
                Minecraft.getInstance().setScreenAndShow(new SoundPickerScreen(
                        Minecraft.getInstance().gui.screen(),
                        () -> INSTANCE.chat.rareLoot.tier1Sound,
                        picked -> INSTANCE.chat.rareLoot.tier1Sound = picked,
                        1.0f)));
        INSTANCE.chat.rareLoot.testTier1 = () -> RareLootHandler.test(1);
        INSTANCE.chat.rareLoot.openDyeSound = () -> Minecraft.getInstance().execute(() ->
                Minecraft.getInstance().setScreenAndShow(new SoundPickerScreen(
                        Minecraft.getInstance().gui.screen(),
                        () -> INSTANCE.chat.rareLoot.dyeSound,
                        picked -> INSTANCE.chat.rareLoot.dyeSound = picked,
                        1.0f)));
        INSTANCE.chat.rareLoot.testDye = RareLootHandler::testDye;
        INSTANCE.chat.rareLoot.openTier2Sound = () -> Minecraft.getInstance().execute(() ->
                Minecraft.getInstance().setScreenAndShow(new SoundPickerScreen(
                        Minecraft.getInstance().gui.screen(),
                        () -> INSTANCE.chat.rareLoot.tier2Sound,
                        picked -> INSTANCE.chat.rareLoot.tier2Sound = picked,
                        1.0f)));
        INSTANCE.chat.rareLoot.testTier2 = () -> RareLootHandler.test(2);
        INSTANCE.chat.rareLoot.openTier3Sound = () -> Minecraft.getInstance().execute(() ->
                Minecraft.getInstance().setScreenAndShow(new SoundPickerScreen(
                        Minecraft.getInstance().gui.screen(),
                        () -> INSTANCE.chat.rareLoot.tier3Sound,
                        picked -> INSTANCE.chat.rareLoot.tier3Sound = picked,
                        1.0f)));
        INSTANCE.chat.rareLoot.testTier3 = () -> RareLootHandler.test(3);
        INSTANCE.chat.rareLoot.openTier4Sound = () -> Minecraft.getInstance().execute(() ->
                Minecraft.getInstance().setScreenAndShow(new SoundPickerScreen(
                        Minecraft.getInstance().gui.screen(),
                        () -> INSTANCE.chat.rareLoot.tier4Sound,
                        picked -> INSTANCE.chat.rareLoot.tier4Sound = picked,
                        1.0f)));
        INSTANCE.chat.rareLoot.testTier4 = () -> RareLootHandler.test(4);
        INSTANCE.logs.openDiagnostics = () -> Minecraft.getInstance().execute(RareLootHandler::writeDiagnostics);
        INSTANCE.fishing.rareCatch.openSound = () -> Minecraft.getInstance().execute(() ->
                Minecraft.getInstance().setScreenAndShow(new SoundPickerScreen(
                        Minecraft.getInstance().gui.screen(),
                        () -> INSTANCE.fishing.rareCatch.sound,
                        picked -> INSTANCE.fishing.rareCatch.sound = picked,
                        1.0f)));
        INSTANCE.inventory.pets.petMax.openSound = () -> Minecraft.getInstance().execute(() ->
                Minecraft.getInstance().setScreenAndShow(new SoundPickerScreen(
                        Minecraft.getInstance().gui.screen(),
                        () -> INSTANCE.inventory.pets.petMax.sound,
                        picked -> INSTANCE.inventory.pets.petMax.sound = picked,
                        1.0f)));
        INSTANCE.effects.openSound = () -> Minecraft.getInstance().execute(() ->
                Minecraft.getInstance().setScreenAndShow(new SoundPickerScreen(
                        Minecraft.getInstance().gui.screen(),
                        () -> INSTANCE.effects.sound,
                        picked -> INSTANCE.effects.sound = picked,
                        1.0f)));
        INSTANCE.effects.openList = () -> Minecraft.getInstance().execute(() ->
                Minecraft.getInstance().setScreenAndShow(new com.shokiteufel.shokimod.gui.EffectsScreen(
                        Minecraft.getInstance().gui.screen())));
        INSTANCE.effects.test = () -> Minecraft.getInstance().execute(
                com.shokiteufel.shokimod.handler.EffectsTracker::test);
        INSTANCE.mining.forge.forget = () -> Minecraft.getInstance().execute(
                com.shokiteufel.shokimod.handler.ForgeTracker::forget);
        INSTANCE.skillXp.reset = () -> Minecraft.getInstance().execute(
                com.shokiteufel.shokimod.handler.SkillXpTracker::askReset);
        INSTANCE.mining.forge.test = () -> Minecraft.getInstance().execute(
                com.shokiteufel.shokimod.handler.ForgeAlert::test);
        INSTANCE.mining.forge.openSound = soundPicker(() -> INSTANCE.mining.forge.soundFile,
                picked -> INSTANCE.mining.forge.soundFile = picked);
        INSTANCE.mining.forge.openMaps = () -> Minecraft.getInstance().execute(() ->
                Minecraft.getInstance().setScreenAndShow(new com.shokiteufel.shokimod.gui.AreaPickerScreen(
                        Minecraft.getInstance().gui.screen(), "Maps: Forge panel", INSTANCE.hud.areasFor("FORGE"),
                        "Nothing selected - the panel shows on every map", INSTANCE::saveNow)));
        INSTANCE.inventory.pets.petMax.test = () -> Minecraft.getInstance().execute(
                com.shokiteufel.shokimod.handler.PetMaxAlert::test);
        INSTANCE.bugHunt.testSound = () -> Minecraft.getInstance().execute(() ->
                com.shokiteufel.shokimod.util.ModSound.playUi(net.minecraft.sounds.SoundEvents.NOTE_BLOCK_PLING.value(), 1.0f,
                        com.shokiteufel.shokimod.util.AlertVolume.factor()));
        INSTANCE.bugHunt.soundSummary = () -> Minecraft.getInstance().execute(
                com.shokiteufel.shokimod.handler.SoundTracer::summary);
        INSTANCE.logs.particleSummary = () -> Minecraft.getInstance().execute(
                com.shokiteufel.shokimod.handler.ParticleTracer::summary);
        INSTANCE.odin.playerSize.reset = () -> {
            INSTANCE.odin.playerSize.sizeX = 1.0f;
            INSTANCE.odin.playerSize.sizeY = 1.0f;
            INSTANCE.odin.playerSize.sizeZ = 1.0f;
        };
        INSTANCE.fishing.rareCatch.openPicker = () -> Minecraft.getInstance().execute(() ->
                Minecraft.getInstance().setScreenAndShow(new com.shokiteufel.shokimod.gui.SeaCreatureScreen(
                        Minecraft.getInstance().gui.screen())));
        INSTANCE.fishing.rareCatch.test = () -> Minecraft.getInstance().execute(
                com.shokiteufel.shokimod.handler.RareCatchAlert::test);
        // The nearby alert takes the same selection window: one more column again
        INSTANCE.fishing.nearby.openPicker = INSTANCE.fishing.rareCatch.openPicker;
        INSTANCE.fishing.nearby.test = () -> Minecraft.getInstance().execute(
                com.shokiteufel.shokimod.handler.SeaCreatureNear::test);
        INSTANCE.fishing.tracker.openPicker = () -> Minecraft.getInstance().execute(() ->
                Minecraft.getInstance().setScreenAndShow(new com.shokiteufel.shokimod.gui.SeaTrackerScreen(
                        Minecraft.getInstance().gui.screen())));
        INSTANCE.fishing.tracker.resetTracker = () -> Minecraft.getInstance().execute(
                com.shokiteufel.shokimod.handler.SeaCreatureTracker::askReset);
        // The HP display takes the same selection window as the alert: one more column
        INSTANCE.fishing.hp.openPicker = INSTANCE.fishing.rareCatch.openPicker;
        INSTANCE.fishing.treasure.resetTracker = () -> Minecraft.getInstance().execute(com.shokiteufel.shokimod.handler.TreasureTracker::askReset);
        INSTANCE.fishing.frozenBlaze.openHideMobs =() -> Minecraft.getInstance().execute(() ->
                Minecraft.getInstance().setScreenAndShow(new com.shokiteufel.shokimod.gui.HideMobsScreen(
                        Minecraft.getInstance().gui.screen())));
        INSTANCE.fishing.hp.openSound = soundPicker(() -> INSTANCE.fishing.hp.soundFile,
                picked -> INSTANCE.fishing.hp.soundFile = picked);
        INSTANCE.fishing.hp.test = () -> Minecraft.getInstance().execute(
                com.shokiteufel.shokimod.handler.SeaCreatureHp::play);
        INSTANCE.fishing.air.test = () -> Minecraft.getInstance().execute(
                com.shokiteufel.shokimod.handler.OutOfAirAlert::test);
        INSTANCE.fishing.air.openSound = soundPicker(() -> INSTANCE.fishing.air.soundFile,
                picked -> INSTANCE.fishing.air.soundFile = picked);
        INSTANCE.fishing.cocoon.test = () -> Minecraft.getInstance().execute(
                com.shokiteufel.shokimod.handler.SeaCreatureCocoon::test);
        INSTANCE.fishing.cocoon.openSound = soundPicker(() -> INSTANCE.fishing.cocoon.soundFile,
                picked -> INSTANCE.fishing.cocoon.soundFile = picked);
        INSTANCE.fishing.cocoon.openList = () -> Minecraft.getInstance().execute(() ->
                Minecraft.getInstance().setScreenAndShow(new com.shokiteufel.shokimod.gui.CocoonScreen(
                        Minecraft.getInstance().gui.screen())));
        INSTANCE.mining.cold.test = () -> Minecraft.getInstance().execute(
                com.shokiteufel.shokimod.handler.ColdAlert::test);
        INSTANCE.mining.cold.openSound = soundPicker(() -> INSTANCE.mining.cold.soundFile,
                picked -> INSTANCE.mining.cold.soundFile = picked);
        INSTANCE.fishing.hotspot.shareTest = () -> Minecraft.getInstance().execute(
                com.shokiteufel.shokimod.handler.HotspotShare::test);
        INSTANCE.fishing.books.openPicker = () -> Minecraft.getInstance().execute(() ->
                Minecraft.getInstance().setScreenAndShow(new com.shokiteufel.shokimod.gui.TrashBooksScreen(
                        Minecraft.getInstance().gui.screen())));
        INSTANCE.chat.testAlertVolume = () -> Minecraft.getInstance().execute(AlertVolume::test);
        INSTANCE.chat.openSoundSettings = () -> Minecraft.getInstance().execute(() ->
                Minecraft.getInstance().setScreenAndShow(new com.shokiteufel.shokimod.gui.SoundSettingsScreen(
                        Minecraft.getInstance().gui.screen())));
        INSTANCE.guild.events.testBanner = () -> Minecraft.getInstance().execute(GuildEvents::testBanner);
        INSTANCE.slayer.test = () -> Minecraft.getInstance().execute(
                com.shokiteufel.shokimod.handler.SlayerBossSpawn::test);
        INSTANCE.slayer.resetKillTimes = () -> Minecraft.getInstance().execute(
                com.shokiteufel.shokimod.handler.SlayerKillTime::askReset);
        INSTANCE.slayer.testCocoon = () -> Minecraft.getInstance().execute(
                com.shokiteufel.shokimod.handler.SlayerCocoon::test);
        INSTANCE.slayer.openCocoonSound = soundPicker(() -> INSTANCE.slayer.cocoonSoundFile,
                picked -> INSTANCE.slayer.cocoonSoundFile = picked);
        INSTANCE.ikohS.dungeon.funnyMap.openNoammMap = () -> Minecraft.getInstance().execute(
                com.shokiteufel.shokimod.dungeonkarte.NoammBruecke::oeffnen);
        INSTANCE.profit.resetTracker = () -> Minecraft.getInstance().execute(ProfitTracker::askReset);
        INSTANCE.mining.corpseTracker.resetTracker = () -> Minecraft.getInstance().execute(com.shokiteufel.shokimod.handler.CorpseTracker::askReset);
        INSTANCE.profit.openItems = () -> Minecraft.getInstance().execute(() ->
                Minecraft.getInstance().setScreenAndShow(
                        new com.shokiteufel.shokimod.gui.ProfitItemScreen(Minecraft.getInstance().gui.screen())));
        INSTANCE.chat.reminder.testCake = () -> Minecraft.getInstance().execute(CakeReminder::test);
        INSTANCE.chat.reminder.testDarkAuction = () -> Minecraft.getInstance().execute(
                com.shokiteufel.shokimod.handler.DarkAuctionReminder::test);
        INSTANCE.chat.reminder.openDarkAuctionSound = soundPicker(() -> INSTANCE.chat.reminder.darkAuctionSoundFile,
                picked -> INSTANCE.chat.reminder.darkAuctionSoundFile = picked);
        INSTANCE.garden.traps.test = () -> Minecraft.getInstance().execute(PestReminder::test);
        INSTANCE.garden.traps.openSound = () -> Minecraft.getInstance().execute(() ->
                Minecraft.getInstance().setScreenAndShow(new SoundPickerScreen(
                        Minecraft.getInstance().gui.screen(),
                        () -> INSTANCE.garden.traps.soundFile,
                        picked -> INSTANCE.garden.traps.soundFile = picked,
                        1.0f)));
        INSTANCE.garden.visitors.test = () -> Minecraft.getInstance().execute(VisitorReminder::test);
        INSTANCE.garden.pestTimer.test = () -> Minecraft.getInstance().execute(com.shokiteufel.shokimod.handler.PestTimer::test);
        INSTANCE.garden.pestTimer.openSound = soundPicker(() -> INSTANCE.garden.pestTimer.soundFile,
                picked -> INSTANCE.garden.pestTimer.soundFile = picked);
        INSTANCE.garden.visitors.openSound = () -> Minecraft.getInstance().execute(() ->
                Minecraft.getInstance().setScreenAndShow(new SoundPickerScreen(
                        Minecraft.getInstance().gui.screen(),
                        () -> INSTANCE.garden.visitors.soundFile,
                        picked -> INSTANCE.garden.visitors.soundFile = picked,
                        1.0f)));
        INSTANCE.deployables.test = () -> Minecraft.getInstance().execute(DeployableReminder::test);
        INSTANCE.deployables.openSound = soundPicker(() -> INSTANCE.deployables.soundFile,
                picked -> INSTANCE.deployables.soundFile = picked);
        INSTANCE.deployables.umberellaAlert.test = () -> Minecraft.getInstance().execute(DeployableReminder::testUmberella);
        INSTANCE.deployables.umberellaAlert.openSound = soundPicker(
                () -> INSTANCE.deployables.umberellaAlert.soundFile,
                picked -> INSTANCE.deployables.umberellaAlert.soundFile = picked);
        INSTANCE.deployables.endings.test = () -> Minecraft.getInstance().execute(DeployableReminder::testEndings);
        INSTANCE.deployables.endings.openSound = soundPicker(
                () -> INSTANCE.deployables.endings.soundFile,
                picked -> INSTANCE.deployables.endings.soundFile = picked);
        INSTANCE.mining.mineshaft.openShaftRules = () -> Minecraft.getInstance().execute(() ->
                Minecraft.getInstance().setScreenAndShow(
                        new com.shokiteufel.shokimod.gui.MineshaftRuleScreen(Minecraft.getInstance().gui.screen())));
        INSTANCE.chat.reminder.clearCakes = () -> Minecraft.getInstance().execute(CakeReminder::clear);
        INSTANCE.chat.reminder.testUbik = () -> Minecraft.getInstance().execute(com.shokiteufel.shokimod.handler.UbikReminder::test);
        INSTANCE.chat.reminder.clearUbik = () -> Minecraft.getInstance().execute(com.shokiteufel.shokimod.handler.UbikReminder::clear);
        INSTANCE.chat.banner.openEditor = () -> Minecraft.getInstance().execute(() ->
                Minecraft.getInstance().setScreenAndShow(new HudEditorScreen(Minecraft.getInstance().gui.screen(), true)));
        INSTANCE.chat.banner.openSandbox = () -> Minecraft.getInstance().execute(() ->
                Minecraft.getInstance().setScreenAndShow(new BannerDesignScreen(Minecraft.getInstance().gui.screen())));
        INSTANCE.safari.openShinyCallSound = () -> Minecraft.getInstance().execute(() ->
                Minecraft.getInstance().setScreenAndShow(new SoundPickerScreen(
                        Minecraft.getInstance().gui.screen(),
                        () -> INSTANCE.safari.shinyCallSoundFile,
                        picked -> INSTANCE.safari.shinyCallSoundFile = picked,
                        1.0f)));
        INSTANCE.safari.testShinyCallSound = () -> Minecraft.getInstance().execute(ShinyAlert::testCallSound);
        INSTANCE.hunting.fusion.open = () -> Minecraft.getInstance().execute(() -> {
            // Kick off the fetch before the window opens - otherwise it only
            // says "Loading" at first
            com.shokiteufel.shokimod.util.ShardProfitData.prefetch();
            Minecraft.getInstance().setScreenAndShow(
                    new com.shokiteufel.shokimod.gui.ShardProfitScreen(Minecraft.getInstance().gui.screen()));
        });

        // Chat (part 4) > Translator: the "List of Language Codes" button opens Google's page (after the game's confirmation prompt)
        INSTANCE.chatTab.translator.langCodesUrl = () -> Minecraft.getInstance().execute(com.shokiteufel.shokimod.chat.Translator::openLanguageList);
        if (INSTANCE.mobVisuals.customTargets == null) INSTANCE.mobVisuals.customTargets = new ArrayList<>();
        if (INSTANCE.chat.chatRules == null) INSTANCE.chat.chatRules = new ArrayList<>();
        if (INSTANCE.chat.discoveredAreas == null) INSTANCE.chat.discoveredAreas = new ArrayList<>();
        INSTANCE.chat.chatRules.removeIf(r -> r == null);
        INSTANCE.chat.chatRules.forEach(r -> {
            // Rules from older versions do not have an identifier or a block list yet
            if (r.id == null || r.id.isBlank()) r.id = java.util.UUID.randomUUID().toString();
            if (r.blocks == null) r.blocks = new ArrayList<>();
            if (r.except == null) r.except = "";
        });
        INSTANCE.mobVisuals.customTargets.removeIf(m -> m == null);
        INSTANCE.mobVisuals.customTargets.forEach(m -> {
            m.pattern = CustomMob.normalize(m.pattern);
            // Fields added later are missing from old configs, so fill them in after loading
            if (m.mode == null) m.mode = CustomMob.Mode.NAME;
            if (m.typeId == null) m.typeId = "";
            if (m.variant == null) m.variant = "";
            if (m.label == null || m.label.isEmpty()) m.label = m.pattern;
            if (m.defaultLabel == null || m.defaultLabel.isEmpty()) m.defaultLabel = m.label;
        });
        INSTANCE.mobVisuals.customTargets.removeIf(m -> m.pattern.isEmpty() && m.typeId.isEmpty());

        adoptOldMinValues();

        INSTANCE.saveNow();
    }

    /**
     * The banner designs: create the templates on first start, take old settings along.
     *
     * Up to 1.1.16 there were fixed styles with one location each; now they are designs. Location, size
     * and color per style move into the template of the same name, the tiers point to its
     * name. After that the old storage is empty and disappears from the file.
     */
    private static void migrateBanners() {
        BannerCategory banner = INSTANCE.chat.banner;
        if (banner.designs == null) banner.designs = new ArrayList<>();
        banner.designs.removeIf(d -> d == null);
        banner.designs.forEach(BannerDesign::repair);

        if (banner.designs.isEmpty()) {
            banner.designs.addAll(BannerDesign.presets());
            if (banner.looks != null) {
                for (Map.Entry<String, BannerCategory.BannerLook> entry : banner.looks.entrySet()) {
                    BannerDesign target = banner.design(BannerDesign.presetNameFor(entry.getKey()));
                    BannerCategory.BannerLook look = entry.getValue();
                    if (target == null || look == null) continue;
                    target.x = look.x;
                    target.y = look.y;
                    target.scale = look.scale;
                    target.colour = look.colour == null ? "" : look.colour;
                }
            }
        }
        banner.looks = null;
        topUpPresets(banner);
        // The name in the catch alert was too small at 1.4x. Whoever never touched the template
        // gets the new size once; whoever changed it keeps their own
        if (!banner.plainCatchResized) {
            BannerDesign fang = banner.design(BannerDesign.PLAIN_CATCH);
            if (fang != null && Math.abs(fang.headlineSize - 1.4f) < 0.001f) fang.headlineSize = 2.4f;
            banner.plainCatchResized = true;
        }

        RareLootCategory rare = INSTANCE.chat.rareLoot;
        if (rare.tier1Style != null) { rare.tier1Design = BannerDesign.presetNameFor(rare.tier1Style); rare.tier1Style = null; }
        if (rare.tier2Style != null) { rare.tier2Design = BannerDesign.presetNameFor(rare.tier2Style); rare.tier2Style = null; }
        if (rare.tier3Style != null) { rare.tier3Design = BannerDesign.presetNameFor(rare.tier3Style); rare.tier3Style = null; }
        if (rare.tier1Design == null || rare.tier1Design.isBlank()) rare.tier1Design = "Classic band";
        if (rare.tier2Design == null || rare.tier2Design.isBlank()) rare.tier2Design = "Classic band";
        if (rare.tier3Design == null || rare.tier3Design.isBlank()) rare.tier3Design = "Classic band";
        // A config from before 2.1.7 does not know the order of the sounds yet
        if (rare.soundOrder == null) rare.soundOrder = RareLootCategory.SoundOrder.RICH_FIRST;
    }

    /**
     * Deliver new templates - but each one only once.
     *
     * Until now templates were only created on the very first start. Whoever had been using the mod
     * for months therefore did not see a single new one - the shapes and the big
     * entrance would have passed them by without them ever learning that
     * they exist.
     *
     * Deleted stays deleted: what has been delivered once is in the list and
     * does not come back. When switching to this list, whatever is there right now counts as
     * delivered - whoever had deleted an old template before sees it this one
     * time again and is then rid of it for good.
     */
    private static void topUpPresets(BannerCategory banner) {
        List<BannerDesign> vorlagen = BannerDesign.presets();
        java.util.Set<String> schon = new java.util.HashSet<>();
        if (banner.seededPresets == null) {
            for (BannerDesign d : banner.designs) {
                if (d.name != null) schon.add(d.name.toLowerCase(java.util.Locale.ROOT));
            }
        } else {
            for (String name : banner.seededPresets) {
                if (name != null) schon.add(name.toLowerCase(java.util.Locale.ROOT));
            }
        }
        for (BannerDesign vorlage : vorlagen) {
            if (schon.contains(vorlage.name.toLowerCase(java.util.Locale.ROOT))) continue;
            // A design of your own with the same name takes precedence - overwriting it
            // would be a loss nobody asked for
            if (banner.design(vorlage.name) != null) continue;
            banner.designs.add(vorlage);
        }
        banner.seededPresets = new ArrayList<>(vorlagen.size());
        for (BannerDesign vorlage : vorlagen) banner.seededPresets.add(vorlage.name);
    }

    /**
     * The minimum value from the chat rules moves once into the value alert.
     *
     * The old check read the largest number from the chat line; the new one reads the
     * bazaar price of the item that actually arrived. So only what can be
     * transferred is carried over: the highest configured threshold.
     * It is the most cautious choice - afterwards the alert reports at most less often
     * than before, not more often.
     *
     * The filter text stays in its rule: the rule itself still applies, just without
     * the value limit. Whoever does not want the alert turns it off - it starts
     * turned off only if a minimum value was never set.
     */
    /**
     * Up to 1.18.0 Player Size was directly in the main tab. Whoever had set something there keeps it: the values
     * are copied into the object under Odin (the object is not replaced - the buttons are attached to it).
     *
     * @return whether anything was carried over (then a save is needed and the old field must be emptied)
     */
    static boolean adoptLegacyPlayerSize(PlayerSizeCategory old, PlayerSizeCategory now) {
        if (old == null || now == null) return false;
        now.enabled = old.enabled;
        now.sizeX = old.sizeX;
        now.sizeY = old.sizeY;
        now.sizeZ = old.sizeZ;
        return true;
    }

    private static void adoptOldMinValues() {
        if (INSTANCE.chat.valueAlertMigrated) return;
        INSTANCE.chat.valueAlertMigrated = true;

        double highest = 0;
        for (ChatRule rule : INSTANCE.chat.chatRules) {
            if (rule.minValue == null) continue;
            highest = Math.max(highest, rule.minValue);
            rule.minValue = null;
        }
        if (highest <= 0) return;

        INSTANCE.chat.rareLoot.enabled = true;
        INSTANCE.chat.rareLoot.tier1Threshold = String.valueOf((long) highest);
    }

    /**
     * Up to 1.0.0 everything was in one category "ShokiTeufel". On the first start afterwards
     * the values are carried over into the three new tabs and the old storage is emptied.
     */
    private static void adoptLegacyCategory() {
        LegacyCustomize old = INSTANCE.customize;
        if (old == null) return;

        MobVisualsCategory visuals = INSTANCE.mobVisuals;
        ChatRulesCategory chat = INSTANCE.chat;
        SafariCategory safari = INSTANCE.safari;

        if (old.customTargets != null && visuals.customTargets.isEmpty()) {
            visuals.customTargets.addAll(old.customTargets);
        }
        if (old.pickRadius != null) visuals.pickRadius = old.pickRadius;
        if (old.debugLogging != null) INSTANCE.logs.mobGlowDiagnostics = old.debugLogging;

        if (old.chatRules != null && chat.chatRules.isEmpty()) chat.chatRules.addAll(old.chatRules);
        if (old.discoveredAreas != null && chat.discoveredAreas.isEmpty()) {
            chat.discoveredAreas.addAll(old.discoveredAreas);
        }

        if (old.shinyAlertEnabled != null) safari.shinyAlertEnabled = old.shinyAlertEnabled;
        if (old.shinyColor != null) safari.shinyColor = old.shinyColor;
        if (old.sparklingEnabled != null) safari.sparklingEnabled = old.sparklingEnabled;
        if (old.sparklingColor != null) safari.sparklingColor = old.sparklingColor;
        if (old.highlightSafariWalls != null) safari.highlightSafariWalls = old.highlightSafariWalls;
        if (old.safariBiomeOnly != null) safari.safariBiomeOnly = old.safariBiomeOnly;
        if (old.wallColor != null) safari.wallColor = old.wallColor;
        if (old.highlightMounds != null) safari.highlightMounds = old.highlightMounds;
        if (old.moundColor != null) safari.moundColor = old.moundColor;

        INSTANCE.customize = null;
    }

    @Override
    public StructuredText getTitle() {
        String version = getModVersion();
        return StructuredText.of("ShokiTeufel (Release: " + version + ")");
    }

    // ★ Added a dedicated method for getting the version
    private String getModVersion() {
        // Make the "shokimod" part match the "id" written in your fabric.mod.json
        Optional<ModContainer> container = FabricLoader.getInstance().getModContainer("shokimod");
        if (container.isPresent()) {
            // Get the version as a string from the module metadata
            return container.get().getMetadata().getVersion().getFriendlyString();
        }
        return "Unknown"; // Fallback in case retrieval fails
    }

    // ==========================================
    // ★Added: restored the body of the "save process" that had gone missing!
    // ==========================================
    @Override
    public synchronized void saveNow() {
        // The text is built here, on the caller's thread: only this way does it hold a consistent state while
        // counting goes on elsewhere. The disk, on the other hand, is handled by a separate thread. Forcing to disk (fsync), copying
        // the backup and swapping the file costs ten to several hundred milliseconds depending on the machine - and
        // the caller is often the game tick: the profit tracker saves every 15 seconds, the sea creature tracker
        // on every catch. That was the small freeze that was noticeable every few seconds in the total.
        //
        // If the thread is still writing, the newer text replaces the waiting one: the latest state always reaches the disk,
        // and when the game exits it is written in any case (flush)
        String json;
        try {
            json = GSON.toJson(this);
        } catch (Exception e) {
            System.err.println("Failed to save ShokiMod config!");
            e.printStackTrace();
            return;
        }
        PENDING_JSON.set(json);
        WRITER.execute(ModConfig::writePending);
    }

    /** The text that is to go to disk next - null if nothing is waiting */
    private static final java.util.concurrent.atomic.AtomicReference<String> PENDING_JSON =
            new java.util.concurrent.atomic.AtomicReference<>();
    /** One writer, never two at once: otherwise two would collide in the temporary file */
    private static final Object WRITE_LOCK = new Object();
    private static final java.util.concurrent.ExecutorService WRITER =
            java.util.concurrent.Executors.newSingleThreadExecutor(task -> {
                Thread thread = new Thread(task, "ShokiMod config writer");
                thread.setDaemon(true);
                return thread;
            });

    static {
        // Nothing still waiting may be lost on exit
        Runtime.getRuntime().addShutdownHook(new Thread(ModConfig::flush, "ShokiMod config flush"));
    }

    private static void writePending() {
        String json = PENDING_JSON.getAndSet(null);
        if (json == null) return; // a newer job has already taken the text along
        synchronized (WRITE_LOCK) {
            writeFile(json);
        }
    }

    /** Writes what is still waiting and returns only once it is on disk - for exiting and for tests */
    public static void flush() {
        String json = PENDING_JSON.getAndSet(null);
        synchronized (WRITE_LOCK) {
            if (json != null) writeFile(json);
        }
    }

    private static void writeFile(String json) {
        // Never directly into the file: a crash or power failure in the middle of writing would leave it
        // empty, and the mod would start with default values - daily profit and all counters gone.
        // So first into a temporary file, force it to disk and then swap in one go;
        // this way the file is always either entirely old or entirely new
        File file = getConfigFile();
        java.nio.file.Path target = file.toPath();
        java.nio.file.Path temp = target.resolveSibling(file.getName() + ".tmp");
        java.nio.file.Path backup = target.resolveSibling(file.getName() + ".bak");
        try {
            try (java.io.FileOutputStream out = new java.io.FileOutputStream(temp.toFile())) {
                out.write(json.getBytes(java.nio.charset.StandardCharsets.UTF_8));
                out.getFD().sync();
            }
            // A backup of the last good state, renewed at most every five minutes
            if (java.nio.file.Files.exists(target) && java.nio.file.Files.size(target) > 2
                    && (!java.nio.file.Files.exists(backup)
                    || System.currentTimeMillis() - backup.toFile().lastModified() > 5 * 60_000L)) {
                java.nio.file.Files.copy(target, backup, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            }
            try {
                java.nio.file.Files.move(temp, target, java.nio.file.StandardCopyOption.ATOMIC_MOVE,
                        java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            } catch (java.nio.file.AtomicMoveNotSupportedException e) {
                java.nio.file.Files.move(temp, target, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (Exception e) {
            System.err.println("Failed to save ShokiMod config!");
            e.printStackTrace();
        }
    }

    // ==========================================
    // Category definitions
    //
    // The order is that of the menu, and it follows the question "where am I
    // right now": first the islands and activities - Mining, Fishing, Hunting,
    // Safari -, then what lies above all of them: collections, profit, alerts, mobs,
    // guild. The HUD comes last, because it is not a feature but the question of where
    // the boxes of the others sit. SkyHanni and SkyOcean make the same
    // separation, and for the same reason: whoever looks for something looks for it by place.
    // ==========================================

    /**
     * Keys that send commands. Not a tab in the settings: the list is maintained in its
     * own window (/shoki shortcut), here it is only saved.
     */
    @Expose
    public List<Shortcut> shortcuts = new ArrayList<>();

    /**
     * Aliases: a short command that is replaced by a longer one when sent ({@code /g} sends {@code /warp garden}). Like the keys, not a tab in the
     * settings: the list is maintained in the second tab of the window {@code /shoki shortcut}. Empty means: nothing is replaced.
     */
    @Expose
    public List<CommandAlias> aliases = new ArrayList<>();

    @Expose
    @Category(name = "Mining", desc = "Mining island helpers: commissions, pickaxe ability, Sky Mall buff.")
    public MiningCategory mining = new MiningCategory();

    @Expose
    @Category(name = "Fishing", desc = "Fishing helpers.")
    public FishingCategory fishing = new FishingCategory();

    @Expose
    @Category(name = "Garden", desc = "Warnings for full pest traps and visitors waiting in line.")
    public GardenCategory garden = new GardenCategory();

    @Expose
    @Category(name = "Deployables", desc = "Warns when a Power Orb, Flare or other deployable runs out.")
    public DeployablesCategory deployables = new DeployablesCategory();

    @Expose
    @Category(name = "Hunting", desc = "Shard hunting.")
    public HuntingCategory hunting = new HuntingCategory();

    @Expose
    @Category(name = "Slayer", desc = "Slayer quests: your boss, minibosses, lines to them, spawn banner.")
    public SlayerCategory slayer = new SlayerCategory();

    @Expose
    @Category(name = "Safari", desc = "Markers for the Critter Safari.")
    public SafariCategory safari = new SafariCategory();

    @Expose
    @Category(name = "Dojo", desc = "Master Tao's Dojo helpers on the Crimson Isle, one switch per test.")
    public DojoCategory dojo = new DojoCategory();

    @Expose
    @Category(name = "Effects", desc = "Tracks non-God-Potion effects; pick them in /shoki effects.")
    public EffectsCategory effects = new EffectsCategory();

    @Expose
    @Category(name = "Skill XP", desc = "XP gained per skill this session and per hour.")
    public SkillXpCategory skillXp = new SkillXpCategory();

    @Expose
    @Category(name = "Skill progress", desc = "Skill level, progress bar and overflow levels while you gain XP.")
    public SkillProgressCategory skillProgress = new SkillProgressCategory();

    @Expose
    @Category(name = "Chat", desc = "Hides unwanted chat lines or swaps long blocks for one short line.")
    public ChatTabCategory chatTab = new ChatTabCategory();

    @Expose
    @Category(name = "Inventory", desc = "Auction house and Bazaar helpers, plus the Bazaar flips list.")
    public InventoryCategory inventory = new InventoryCategory();

    @Expose
    @Category(name = "Misc", desc = "Small helpers: NPC daily limit, Legion/Bobbin Overlay, warp commands.")
    public MiscCategory misc = new MiscCategory();

    @Expose
    @Category(name = "UI & Visuals", desc = "SkyBlock window helpers. Idea from Skyblocker.")
    public UiVisualsCategory uiVisuals = new UiVisualsCategory();

    @Expose
    @Category(name = "ikohS", desc = "ShokiMod's own functions: Dungeon tools and The Mist.")
    public IkohSCategory ikohS = new IkohSCategory();

    /**
     * In 0.2.1 (first version) the Funny Map lived in a category of its own at the very top. It is now under ikohS ({@link IkohSCategory#funnyMap});
     * this field only still exists so that old files can be read (see {@link #migrateIkohS}). Once carried over, it is null.
     */
    @Expose
    public FunnyMapCategory funnyMap = null;

    /**
     * Up to 2.2.2 the Forge had a category of its own. It now lives under Mining > Forge ({@link MiningCategory#forge});
     * this field only still exists so that old files can be read (see {@link #migrateForge}). Once carried over,
     * it is null and is no longer written.
     */
    @Expose
    public ForgeCategory forge = null;

    @Expose
    @Category(name = "Profit Tracker", desc = "Items a run brought in, priced one by one.")
    public ProfitCategory profit = new ProfitCategory();

    /**
     * Up to 2.4.14 bazaar flipping with your own orders (tax, trades per day) had a top-level tab of its own. It now lives under
     * Inventory > Bazaar / Auction House > Bazaar flips ({@link BazaarAuctionCategory#flips}); this field only still exists so that old files can be read
     * (see {@link #migrateBazaarFlips}). Once carried over, it is null and is no longer written.
     */
    @Expose
    public BazaarCategory bazaar = null;

    @Expose
    @Category(name = "Alerts", desc = "React to what happens: words in chat, and what lands in your inventory.")
    public ChatRulesCategory chat = new ChatRulesCategory();

    @Expose
    @Category(name = "Mob Visuals", desc = "Your own mobs and how every marker looks.")
    public MobVisualsCategory mobVisuals = new MobVisualsCategory();

    @Expose
    @Category(name = "Odin", desc = "Functions from the Odin mod (Odtheking): Player Size and more.")
    public OdinCategory odin = new OdinCategory();

    @Expose
    @Category(name = "IQ", desc = "Functions from the IQ mod, a Kuudra mod: Fire Veil Overlay.")
    public IqCategory iq = new IqCategory();

    /**
     * Up to 1.18.0 Player Size was a tab of its own and is stored in old files under "playerSize". Since then it has been
     * under Odin. This field only exists so that old files can be read (see adoptLegacyPlayerSize);
     * once carried over, it is null and is no longer written.
     */
    @Expose
    @SerializedName("playerSize")
    public PlayerSizeCategory legacyPlayerSize = null;

    @Expose
    @Category(name = "Particles", desc = "Which item makes which particles, so single items can be hidden.")
    public ParticlesCategory particles = new ParticlesCategory();

    /**
     * Tools for troubleshooting. Not in the list: the tab becomes visible when the
     * search field says "bug" (see ShokiConfigEditor). None of it is saved.
     */
    @Expose
    @Category(name = "Bug hunt", desc = "Tools for tracking down bugs. Nothing is saved; all off at start.")
    public BugHuntCategory bugHunt = new BugHuntCategory();

    /**
     * Everything that writes to a file or to the log. Not in the list: the tab becomes visible when the search field says "log"
     * (see ShokiConfigEditor). By default everything in it is off.
     */
    @Expose
    @Category(name = "Logs", desc = "Everything that writes into the log or a file. All off from the start.")
    public LogsCategory logs = new LogsCategory();

    @Expose
    @Category(name = "Guild / Party", desc = "Guild event banner and ranking, and party invite helpers.")
    public GuildCategory guild = new GuildCategory();

    @Expose
    @Category(name = "HUD", desc = "The panels on screen: where they sit, how big they are and how they look.")
    public HudCategory hud = new HudCategory();

    /**
     * The 26.3 switch (since 2.6.2): one switch for all features that were added since the move to 26.3 (from 2.4.10). It is at the very bottom, like the HUD: it is
     * not a feature but the question of whether the features of the other tabs are allowed to run. The settings of the features themselves stay in their tabs.
     */
    @Expose
    @Category(name = "26.3", desc = "One switch for the 26.3 functions: off, they all rest.")
    public Update263Category update263 = new Update263Category();

    /**
     * The day counter, as GanKura had it.
     *
     * What is counted is the world time divided by 24000. The old GanKura intercepted the number via
     * mixin directly from the server; that mixin no longer exists here, so it comes
     * from the client's world. In practice this is the same number - Hypixel keeps both
     * equal - only right after joining it can lag behind for a moment.
     */
    /** Now only storage for the old state - see HudCategory.day */
    public static class DayHudCategory {

        @Expose
        public boolean showHud = false;
        @Expose
        public HudVisibility visibility = HudVisibility.EVERYWHERE;
        @Expose
        public float hudX = 0.02f;
        @Expose
        public float hudY = 0.28f;
        @Expose
        public float hudScale = 1.0f;
        @Expose
        public float hudOpacity = HUD_BACKGROUND;
    }

    /** Which rarity color the pet name is shown in: like the pet, or a fixed choice */
    public enum NameColour {
        AUTO("Pet's own rarity"), COMMON("Common"), UNCOMMON("Uncommon"), RARE("Rare"),
        EPIC("Epic"), LEGENDARY("Legendary"), MYTHIC("Mythic");

        public final String label;

        NameColour(String label) {
            this.label = label;
        }

        @Override
        public String toString() {
            return label;
        }
    }

    /** Where the pet's image sits */
    public enum IconPlace {
        LEFT("In front"), RIGHT("Behind"), OWN_LINE("Own line");

        public final String label;

        IconPlace(String label) {
            this.label = label;
        }

        @Override
        public String toString() {
            return label;
        }
    }

    public static class PetHudCategory {

        @Expose
        @ConfigOption(name = "Show panel", desc = "The active pet with its level and progress. Move it with /shoki hud.")
        @ConfigEditorBoolean
        public boolean showHud = false;

        @Expose
        @ConfigOption(name = "Where", desc = "Everywhere in SkyBlock, or only on mining islands. Areas in the HUD editor override this.")
        @ConfigEditorDropdown
        public HudVisibility visibility = HudVisibility.EVERYWHERE;

        @ConfigOption(name = "What it shows", desc = "The parts of the pet panel: icon, name, level, overflow, held item and progress bar.")
        @ConfigEditorAccordion(id = 79)
        public transient boolean showsFolder = false;

        @Expose
        @ConfigOption(name = "Icon", desc = "The pet's item image, read from the pet menu.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 79)
        public boolean showIcon = true;

        @Expose
        @ConfigOption(name = "Pet name", desc = "The name, in the colour of its rarity.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 79)
        public boolean showName = true;

        @Expose
        @ConfigOption(name = "Name colour", desc = "Which rarity colour the pet name is drawn in. The pet's own rarity is read from the tab list.")
        @ConfigEditorDropdown
        @ConfigAccordionId(id = 79)
        public NameColour nameColour = NameColour.AUTO;

        @Expose
        @ConfigOption(name = "Pet level", desc = "The level in brackets, as the game writes it: [Lvl 100].")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 79)
        public boolean showLevel = true;

        @Expose
        @ConfigOption(name = "Overflow level", desc = "Level plus levels beyond the maximum: a level 200 dragon with 332 extra shows [532]. A calculation, not shown by Hypixel.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 79)
        public boolean showOverflowLevel = true;

        @Expose
        @ConfigOption(name = "Overflow XP", desc = "The experience collected beyond the maximum level.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 79)
        public boolean showOverflowXp = true;

        @Expose
        @ConfigOption(name = "Held item", desc = "The item the pet carries, if it has one. On from the start: with two pets of the same kind it is the quickest way to see which one is out.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 79)
        public boolean showHeldItem = true;

        @Expose
        @ConfigOption(name = "Held item on its own line",
                desc = "Puts the held item on the line under the pet, with 'Held Item:' in front. Only matters while the lines are joined. On from the start.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 79)
        public boolean heldItemOwnLine = true;

        /**
         * Up to 1.19.3 the item was off by default and, when on, was shown after the name. Whoever has two pets with
         * different items cannot see without the line which one is out - ShokiTeufel wanted it for
         * everyone. 1 means: switched over once; after that, what someone sets themselves applies.
         */
        @Expose
        public int heldItemLineVersion = 0;

        @Expose
        @ConfigOption(name = "Held item as image",
                desc = "Shows the held item's picture, a bit smaller than the pet's, under the pet's picture instead of its name.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 79)
        public boolean heldItemIcon = false;

        @Expose
        @ConfigOption(name = "Name next to the held item image",
                desc = "Keep the item's name beside its picture, in line with the pet's name. Only matters with \"Held item as image\".")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 79)
        public boolean heldItemIconWithName = false;

        @Expose
        @ConfigOption(name = "Held item image size",
                desc = "How big the item's picture is compared with the pet's picture. 1.0 is as big, 0.75 a quarter smaller.")
        @ConfigEditorSlider(minValue = 0.4f, maxValue = 1.0f, minStep = 0.05f)
        @ConfigAccordionId(id = 79)
        public float heldItemIconScale = 0.75f;

        @Expose
        @ConfigOption(name = "Progress bar", desc = "How far it is to the next level. Only shown below the maximum level.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 79)
        public boolean showProgress = true;

        /**
         * In which order the parts appear. The names are in
         * PetHud.Part; whatever is missing here is appended at the end, so that a new part
         * does not stay invisible after an update.
         */
        @Expose
        public List<String> order = new ArrayList<>();

        @Expose
        @ConfigOption(name = "Side by side", desc = "All parts in one line, or each on its own line below the other.")
        @ConfigEditorBoolean
        public boolean sameLine = true;

        @Expose
        @ConfigOption(name = "Labels", desc = "The words in front: Pet:, Level:, Name:. Off shows only the values.")
        @ConfigEditorBoolean
        public boolean showLabels = true;

        @Expose
        @ConfigOption(name = "Announce overflow", desc = "Writes a line into your own chat when the pet gains an overflow level. Nobody else sees it.")
        @ConfigEditorBoolean
        public boolean announceOverflow = true;

        @Expose
        @ConfigOption(name = "Icon position", desc = "Where the pet image sits: in front of the first line, behind it, or on a line of its own.")
        @ConfigEditorDropdown
        public IconPlace iconPlace = IconPlace.LEFT;

        @Expose
        @ConfigOption(name = "Icon size", desc = "Only the pet image, without changing the text. 1.0 is the usual sixteen pixels.")
        @ConfigEditorSlider(minValue = 0.5f, maxValue = 3.0f, minStep = 0.1f)
        public float iconScale = 1.0f;

        @Expose
        public float hudX = 0.02f;
        @Expose
        public float hudY = 0.40f;
        @Expose
        public float hudScale = 1.0f;
        @Expose
        public float hudOpacity = HUD_BACKGROUND;
    }

    /**
     * How the numbers are laid out in the box.
     *
     * Stacked, each number reads on its own; side by side the box needs
     * one line instead of four and fits at the screen edge where nothing else fits.
     */
    public enum HudArrangement {
        STACKED("Below each other"),
        INLINE("Side by side");

        private final String label;

        HudArrangement(String label) {
            this.label = label;
        }

        @Override
        public String toString() {
            return label;
        }
    }

    /** Where the tab bar sits (Chat > Chat Tabs) */
    public enum ChatTabsPosition {
        ABOVE("Above the chat"),
        UNDER("Under the chat"),
        RIGHT("Right of the chat");

        private final String label;

        ChatTabsPosition(String label) {
            this.label = label;
        }

        @Override
        public String toString() {
            return label;
        }
    }

    /**
     * Chat > Chat Tabs (since 2.12.10): a bar with tabs on the chat that each show only a part of the lines - All, General (only what players write), Party, Guild, DM and NPC (everything that
     * no player wrote). The user's request (6.12.): "please look at the Chat tabs by Skysoft, copy that as far as possible but also add a 'General' chat ... NPC then the opposite of
     * General". Modelled on Skysoft's Chat Tabs; state and calculation in {@link com.shokiteufel.shokimod.chat.ChatTabs}. Off by default.
     */
    public static class ChatTabsCategory {

        @ConfigOption(name = "Chat Tabs", desc = "Chat tabs that each show only part of the lines: All, General, Party, Guild, DM, NPC, Custom. Only in SkyBlock. Idea from Skysoft.")
        @ConfigEditorInfoText
        public transient String about = "";

        @Expose
        @ConfigOption(name = "Enabled", desc = "Shows the tabs when the chat is open and sorts the chat by them. Only in SkyBlock.")
        @ConfigEditorBoolean
        public boolean enabled = false;

        @Expose
        @ConfigOption(name = "Position", desc = "Where the tabs sit around the chat.")
        @ConfigEditorDropdown
        public ChatTabsPosition position = ChatTabsPosition.ABOVE;

        @Expose
        @ConfigOption(name = "Party tab: /chat party", desc = "Clicking the Party tab also sends /chat party, so what you type goes to the party.")
        @ConfigEditorBoolean
        public boolean autoChatParty = true;

        @Expose
        @ConfigOption(name = "Guild tab: /chat guild", desc = "Clicking the Guild tab also sends /chat guild, so what you type goes to the guild.")
        @ConfigEditorBoolean
        public boolean autoChatGuild = true;

        @Expose
        @ConfigOption(name = "All and General tab: /chat all", desc = "Clicking the All or General tab also sends /chat all, so what you type goes to everyone again.")
        @ConfigEditorBoolean
        public boolean autoChatAll = false;

        @Expose
        @ConfigOption(name = "Tab: All", desc = "Every line.")
        @ConfigEditorBoolean
        public boolean showAll = true;

        @Expose
        @ConfigOption(name = "Tab: General", desc = "Only what players wrote: public chat, party, guild, co-op and private messages. No NPC dialogue, no drop messages, no server messages.")
        @ConfigEditorBoolean
        public boolean showGeneral = true;

        @Expose
        @ConfigOption(name = "Tab: Party", desc = "The party chat and the server's party messages (invites, who joined or left).")
        @ConfigEditorBoolean
        public boolean showParty = true;

        @Expose
        @ConfigOption(name = "Tab: Guild", desc = "The guild chat, the officer chat and the server's guild messages (who joined or left).")
        @ConfigEditorBoolean
        public boolean showGuild = true;

        @Expose
        @ConfigOption(name = "Tab: DM", desc = "Private messages and the server's friend messages (requests, who joined). Off from the start.")
        @ConfigEditorBoolean
        public boolean showDirect = false;

        @Expose
        @ConfigOption(name = "Tab: NPC", desc = "The opposite of General: everything no player wrote - NPC dialogue, drop messages and the server's messages.")
        @ConfigEditorBoolean
        public boolean showNpc = true;

        @Expose
        @ConfigOption(name = "Tab: Custom", desc = "Your own tab: you pick below which kinds of lines it shows - for example only guild and party. Off from the start.")
        @ConfigEditorBoolean
        public boolean showCustom = false;

        @Expose
        @ConfigOption(name = "Custom tab name", desc = "What the button of the custom tab says (up to 12 characters).")
        @ConfigEditorText
        public String customName = "Custom";

        @Expose
        @ConfigOption(name = "Custom: Public chat", desc = "The custom tab shows what players write to everyone.")
        @ConfigEditorBoolean
        public boolean customPublic = false;

        @Expose
        @ConfigOption(name = "Custom: Party", desc = "The custom tab shows the party chat and the server's party messages.")
        @ConfigEditorBoolean
        public boolean customParty = true;

        @Expose
        @ConfigOption(name = "Custom: Guild", desc = "The custom tab shows the guild chat, the officer chat and the server's guild messages.")
        @ConfigEditorBoolean
        public boolean customGuild = true;

        @Expose
        @ConfigOption(name = "Custom: DM", desc = "The custom tab shows private messages and the server's friend messages.")
        @ConfigEditorBoolean
        public boolean customDirect = false;

        @Expose
        @ConfigOption(name = "Custom: Co-op", desc = "The custom tab shows the co-op chat.")
        @ConfigEditorBoolean
        public boolean customCoop = false;

        @Expose
        @ConfigOption(name = "Custom: Other", desc = "The custom tab shows everything no player wrote: NPC dialogue, drop messages and the server's other messages.")
        @ConfigEditorBoolean
        public boolean customOther = false;

        @Expose
        @ConfigOption(name = "History lines", desc = "How many chat lines the tabs keep (the game keeps 100). More lines keep old party messages in view longer.")
        @ConfigEditorSlider(minValue = 100f, maxValue = 1000f, minStep = 50f)
        public int historyLines = 500;
    }

    public static class PerformanceHudCategory {

        @Expose
        @ConfigOption(name = "Show panel", desc = "Frames, server ticks and ping on screen. Move it with /shoki hud.")
        @ConfigEditorBoolean
        public boolean showHud = false;

        @Expose
        @ConfigOption(name = "Show FPS", desc = "Frames per second, as Minecraft counts them.")
        @ConfigEditorBoolean
        public boolean showFps = true;

        @Expose
        @ConfigOption(name = "Show TPS", desc = "How fast the server is running. Measured from how often it sends its clock - twenty is full speed.")
        @ConfigEditorBoolean
        public boolean showTps = true;

        @Expose
        @ConfigOption(name = "Show ping", desc = "Round trip to the server, from the player list.")
        @ConfigEditorBoolean
        public boolean showPing = true;

        @Expose
        @ConfigOption(name = "Show day", desc = "The SkyBlock day count, in the same panel. Saves having a second box for one number - the separate Day panel can stay off then.")
        @ConfigEditorBoolean
        public boolean showDay = false;

        @Expose
        @ConfigOption(name = "Arrangement", desc = "Below each other, one per line - or side by side in a single line.")
        @ConfigEditorDropdown
        public HudArrangement arrangement = HudArrangement.STACKED;

        @Expose
        @ConfigOption(name = "Where", desc = "Everywhere in SkyBlock, or only on mining islands. Areas in the HUD editor override this.")
        @ConfigEditorDropdown
        public HudVisibility visibility = HudVisibility.EVERYWHERE;

        @Expose
        public float hudX = 0.02f;
        @Expose
        public float hudY = 0.52f;
        @Expose
        public float hudScale = 1.0f;
        @Expose
        public float hudOpacity = HUD_BACKGROUND;
    }

    /** Jungle Skip moved from Mining > Reminder to Mining > Nucleus runs (2.16.19): whoever had it on keeps it on */
    public static void migrateJungleSkip(MiningCategory mining) {
        if (mining.nucleus == null) mining.nucleus = new NucleusRunsCategory();
        if (mining.reminder == null) mining.reminder = new MiningReminderCategory();
        if (mining.reminder.jungleSkip != null) {
            if (mining.reminder.jungleSkip) mining.nucleus.jungleSkip = true;
            mining.reminder.jungleSkip = null;
        }
    }

    public static class MiningCategory {

        @Expose
        @ConfigOption(name = "Spawn route", desc = "Guides you point by point along the Glacite Tunnels round that spawns mineshafts. Own rounds: .json in config/shokimod/routes.")
        @ConfigEditorBoolean
        public boolean spawnRoute = false;

        @Expose
        @ConfigOption(name = "Coal route", desc = "Guides you point by point along a Crystal Hollows round with lots of coal. Only active in the Crystal Hollows.")
        @ConfigEditorBoolean
        public boolean coalRoute = false;

        @Expose
        @Category(name = "Mining HUD", desc = "One panel: commissions, pickaxe ability cooldown, Sky Mall buff.")
        public MiningHudCategory hud = new MiningHudCategory();

        @Expose
        @Category(name = "Mineshaft", desc = "Glacite Mineshafts: corpses, their keys and gemstone veins.")
        public MineshaftCategory mineshaft = new MineshaftCategory();

        @Expose
        @Category(name = "Cold alert", desc = "Warns when your cold nears freezing in Glacite Tunnels and Mineshaft.")
        public ColdAlertCategory cold = new ColdAlertCategory();

        @Expose
        @Category(name = "Reminder", desc = "Clickable mining chat lines that do the next step for you.")
        public MiningReminderCategory reminder = new MiningReminderCategory();

        @Expose
        @Category(name = "Nucleus runs", desc = "Crystal Nucleus runs: the time per run and the Jungle Temple skip.")
        public NucleusRunsCategory nucleus = new NucleusRunsCategory();

        @Expose
        @Category(name = "Forge", desc = "Forge in the Dwarven Mines: time of every slot in a panel.")
        public ForgeCategory forge = new ForgeCategory();

        @Expose
        @Category(name = "Corpse tracker", desc = "Coins per Glacite Mineshaft corpse, plus a list of all loot and keys.")
        public CorpseTrackerCategory corpseTracker = new CorpseTrackerCategory();

        // A feature of its own, not one from the 26.3 move: not listed in Update263Scope and never paused by the 26.3 switch
        @Expose
        @Category(name = "Map", desc = "Crystal Hollows map: found places, share via /shoki sharechwaypoints.")
        public CrystalMapCategory map = new CrystalMapCategory();

        /** Was here up to 0.2.1 (first version); now lives under ikohS and is moved there on loading (see {@link #migrateIkohS}) */
        @Expose
        public MistCategory mist = null;
    }

    /** Which frozen corpses should be in the Mining HUD */
    /** Which gemstone veins in the mineshaft are labelled */
    public enum VeinFilter {
        OFF("Off"),
        SHAFT("Only this shaft's gemstone"),
        ALL("Every gemstone");

        private final String label;

        VeinFilter(String label) {
            this.label = label;
        }

        @Override
        public String toString() {
            return label;
        }
    }

    public enum CorpseFilter {
        OFF("Off"),
        LAPIS_ONLY("Lapis only"),
        ALL("Lapis, Umber, Tungsten");

        private final String label;

        CorpseFilter(String label) {
            this.label = label;
        }

        @Override
        public String toString() {
            return label;
        }
    }

    /**
     * Which found corpses go into party chat.
     *
     * Vanguard is in no tier: a Vanguard corpse needs a Skeleton Key,
     * and you rarely have one with you. Giving away its location while you yourself cannot
     * get at it is nothing you should do by accident.
     */
    public enum CorpseShare {
        OFF("Off"),
        LAPIS("Lapis only"),
        ALL("All but Vanguard");

        private final String label;

        CorpseShare(String label) {
            this.label = label;
        }

        @Override
        public String toString() {
            return label;
        }
    }

    /** How you are told which mineshaft you have landed in */
    public enum ShaftAnnounce {
        OFF("Off"),
        CHAT("Chat"),
        BANNER("Banner"),
        BOTH("Chat and banner");

        private final String label;

        ShaftAnnounce(String label) {
            this.label = label;
        }

        public boolean chat() {
            return this == CHAT || this == BOTH;
        }

        public boolean banner() {
            return this == BANNER || this == BOTH;
        }

        @Override
        public String toString() {
            return label;
        }
    }

    /** From how many Lapis corpses on the party is notified */
    public enum CorpseCall {
        OFF("Off"),
        FROM_TWO("From 2 Lapis"),
        FROM_THREE("From 3 Lapis");

        private final String label;

        CorpseCall(String label) {
            this.label = label;
        }

        /** How many Lapis corpses are needed at least. 0 means: never call */
        public int threshold() {
            return switch (this) {
                case OFF -> 0;
                case FROM_TWO -> 2;
                case FROM_THREE -> 3;
            };
        }

        @Override
        public String toString() {
            return label;
        }
    }

    /** Where a box may appear - the same choice that SkyHanni offers for Sky Mall */
    public enum HudVisibility {
        MINING_ISLANDS("Mining islands"),
        EVERYWHERE("Everywhere");

        private final String label;

        HudVisibility(String label) {
            this.label = label;
        }

        @Override
        public String toString() {
            return label;
        }
    }

    /**
     * The Mining HUD.
     *
     * The values come from the tab list, and it only has them on the mining islands.
     * That is why the last state read stays when you leave the island -
     * otherwise the "Everywhere" setting would be worthless, because the box would stay empty there.
     */
    /**
     * Glacite Mineshafts.
     *
     * The mineshafts are sixteen fixed layouts; the corpses in them are always in
     * the same places. The sidebar says which layout it is.
     */
    public static class MineshaftCategory {

        @ConfigOption(name = "Mineshaft", desc = "Shows the possible corpse spots of your mineshaft layout. A shaft is one of sixteen layouts; the sidebar names yours.")
        @ConfigEditorInfoText
        public transient String about = "";

        @Expose
        @ConfigOption(name = "Announce the shaft", desc = "Says which Glacite Mineshaft you entered, once per shaft: in chat, as a banner, or both. Banner design: Alerts > Banner > Sandbox.")
        @ConfigEditorDropdown
        public ShaftAnnounce announce = ShaftAnnounce.CHAT;

        /** The design of the "Mineshaft" banner - chosen in the sandbox ("Use for" list) */
        @Expose
        public String announceBannerDesign = BannerDesign.ALERT_BAND;

        @Expose
        @ConfigOption(name = "Keys from sacks", desc = "Adds a clickable [Get Keys from Sacks] chat line in shafts with Umber or Tungsten corpses; it runs /gfs for the keys you lack.")
        @ConfigEditorBoolean
        public boolean keysFromSack = false;

        @Expose
        @ConfigOption(name = "Corpse spots", desc = "Marks every spot where a corpse can stand in this shaft. Not every spot has one - it is where to look, not where one is.")
        @ConfigEditorBoolean
        public boolean corpseWaypoints = false;

        /** As with the other markers: six digits, as the color picker writes them */
        @Expose
        public String corpseColor = "55FFFF";

        /**
         * Only for opening and closing; MoulConfig keeps the state itself.
         *
         * The category had twelve switches in the order in which they came into
         * being - markers, keys, veins and box all mixed up. Three foldouts now
         * separate what belongs together: everything about the corpses, everything about the veins, and what
         * goes into the box and party chat.
         */
        @ConfigOption(name = "Corpse details", desc = "Everything about the corpses: what gets marked, how it looks, and what the mod remembers.")
        @ConfigEditorAccordion(id = 40)
        public transient boolean corpseFolder = false;

        @Expose
        @ConfigOption(name = "Mark the ones you can see", desc = "Marks corpses within render distance with their kind: Lapis, Umber, Tungsten or Vanguard. Read from the helmet.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 40)
        public boolean corpseLive = true;

        @Expose
        @ConfigOption(name = "Recognise within", desc = "How close a corpse must be, in blocks, before its kind is marked.")
        @ConfigEditorSlider(minValue = 4f, maxValue = 48f, minStep = 2f)
        @ConfigAccordionId(id = 40)
        public int corpseLiveRange = 16;



        @Expose
        @ConfigOption(name = "Spots from the party", desc = "Marks corpse spots that party members post with this mod, in the color of their kind, labeled (party).")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 40)
        public boolean corpseFromParty = true;

        @Expose
        @ConfigOption(name = "Hide the rest when all are known", desc = "Hides the remaining possible spots once as many corpses are known as the tab list says are still open.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 40)
        public boolean corpseHideWhenDone = true;









        /** Per layout and variant, the locations you found yourself as "x,y,z" */
        @Expose
        public Map<String, java.util.List<String>> learnedCorpses = new HashMap<>();

        @Expose
        @ConfigOption(name = "Gemstone veins", desc = "Marks the gemstone veins in this shaft, read from the blocks, so it works in every layout.")
        @ConfigEditorDropdown
        public VeinFilter veins = VeinFilter.OFF;

        @ConfigOption(name = "Vein details", desc = "How the gemstone veins are marked.")
        @ConfigEditorAccordion(id = 41)
        public transient boolean veinFolder = false;

        @Expose
        @ConfigOption(name = "Line to the nearest", desc = "Draws a line from your crosshair to the nearest vein, and fills its box, so you see which way to walk. The label says how far it is.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 41)
        public boolean veinArrow = true;

        @Expose
        @ConfigOption(name = "Only after the Lapis", desc = "Holds the vein marks back until every Lapis corpse in the shaft is looted. Without corpse lines in the tab list they show anyway.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 41)
        public boolean veinAfterLapis = false;

        @Expose
        @ConfigOption(name = "Skip known crystals", desc = "Skips big crystals that look like veins but cannot be mined (Jasper C so far). Your own ignored veins stay in any case.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 41)
        public boolean ignoreKnownCrystals = true;


        @Expose
        @ConfigOption(name = "Line thickness", desc = "How thick the line to the nearest vein is drawn.")
        @ConfigEditorSlider(minValue = 1f, maxValue = 12f, minStep = 1f)
        @ConfigAccordionId(id = 41)
        public int veinLineWidth = 5;




        @ConfigOption(name = "Only mine shafts worth it", desc = "Marks veins of a layout only if enough corpses sit on them. Lapis always counts, Umber and Tungsten when on. Off: always mark.")
        @ConfigEditorButton(buttonText = "Open")
        public transient Runnable openShaftRules = () -> {
        };

        /** One rule per layout. Whatever is not in it lets everything through */
        @Expose
        public Map<String, MineshaftRule> shaftRules = new HashMap<>();

        /**
         * Veins that should not be labelled - per layout and variant ("AMET_C"),
         * each as a box "minX,minY,minZ,maxX,maxY,maxZ".
         *
         * Meant for the crystal in the mineshafts with the crystal variant: it consists of
         * the same blocks as a vein but cannot be mined. A vein whose
         * anchor point lies in one of these boxes is skipped.
         */
        @Expose
        public Map<String, java.util.List<String>> ignoredVeins = new HashMap<>();

        @ConfigOption(name = "Panel and party", desc = "What goes into the mining panel and into the party chat.")
        @ConfigEditorAccordion(id = 42)
        public transient boolean panelFolder = false;

        /**
         * Up to 1.8.19 the choice was here.
         *
         * It belongs to the box, not to the mineshaft: it is shown in the Mining box,
         * and that is where people look for it. The field only remains to hand the setting
         * back once.
         */
        @Expose
        public CorpseFilter corpses = CorpseFilter.OFF;

        @Expose
        @ConfigOption(name = "Tell the party", desc = "Writes a mineshaft's corpses into party chat once per shaft, if there are at least this many Lapis corpses.")
        @ConfigEditorDropdown
        @ConfigAccordionId(id = 42)
        public CorpseCall corpseCall = CorpseCall.OFF;

        @Expose
        @ConfigOption(name = "Tell about Vanguard", desc = "Tells the party once when the shaft holds a Vanguard corpse, whatever the Lapis count.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 42)
        public boolean vanguardCall = false;

        @Expose
        @ConfigOption(name = "Call the guild", desc = "In a Vanguard shaft from your own portal, calls the guild. For 30 seconds, each + answer gets a click-to-party-invite line.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 42)
        public boolean vanguardGuildCall = false;

        @Expose
        @ConfigOption(name = "Share Campfire", desc = "Writes your position into party chat when you place a Portable Campfire in a mineshaft, so others can find it.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 42)
        public boolean shareCampfire = false;

        @Expose
        @ConfigOption(name = "Share found corpses", desc = "Writes the spot of a corpse you really saw into party chat, once per corpse. Vanguard is never shared.")
        @ConfigEditorDropdown
        @ConfigAccordionId(id = 42)
        public CorpseShare corpseShare = CorpseShare.OFF;

        /**
         * Does the mineshaft you are in satisfy its rule?
         *
         * This is asked for the ore markers: whether mining it out is worthwhile is decided by
         * how much is in it. The corpse spots do not ask - they are always there
         * as long as "Corpse spots" is on.
         *
         * Without a rule - and without corpse lines in the tab list - the mineshaft counts as
         * satisfied: better to show than to hide because of a missing number.
         */
        public boolean shaftAllowed(String type) {
            if (type == null) return true;
            MineshaftRule rule = shaftRules.get(type);
            if (rule == null || rule.empty()) return true;
            // "Not at all" applies without ifs or buts - even without corpse lines in the
            // tab list. The safeguard "rather show than hide" applies to the question
            // "is the number enough", not to a choice that has already been made
            if (rule.never()) return false;

            java.util.List<com.shokiteufel.shokimod.scanner.MiningState.Corpse> corpses =
                    com.shokiteufel.shokimod.scanner.MiningState.allCorpses();
            if (corpses.isEmpty()) return true;
            return rule.matches(corpses);
        }

        public int corpseColorRGB() {
            try {
                return Integer.parseInt(corpseColor.trim().replace("#", ""), 16) & 0xFFFFFF;
            } catch (RuntimeException e) {
                return 0x55FFFF;
            }
        }
    }

    public static class MiningHudCategory {

        @Expose
        @ConfigOption(name = "Show panel", desc = "The mining panel on screen. Move it with /shoki hud.")
        @ConfigEditorBoolean
        public boolean showHud = false;

        @Expose
        @ConfigOption(name = "Show where", desc = "Mining islands: only in Dwarven Mines, Crystal Hollows, Mineshafts, Gold Mine. Everywhere: always. Areas in /shoki hud override.")
        @ConfigEditorDropdown
        public HudVisibility visibility = HudVisibility.MINING_ISLANDS;

        @ConfigOption(name = "What it shows", desc = "The parts of the mining panel.")
        @ConfigEditorAccordion(id = 80)
        public transient boolean showsFolder = false;

        @Expose
        @ConfigOption(name = "Commissions", desc = "The running commissions with their progress.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 80)
        public boolean showCommissions = true;

        @Expose
        @ConfigOption(name = "Ability name", desc = "Which pickaxe ability is equipped.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 80)
        public boolean showAbility = true;

        @Expose
        @ConfigOption(name = "Ability cooldown", desc = "Shows how long until the pickaxe ability is ready. In a Glacite Mineshaft, 'Ready' only shows after you used it once there.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 80)
        public boolean showCooldown = true;

        @Expose
        @ConfigOption(name = "Sky Mall", desc = "The Sky Mall buff of the day. Read from the chat message that announces it, so it appears once the day rolls over.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 80)
        public boolean showSkyMall = true;

        @Expose
        @ConfigOption(name = "Frozen corpses", desc = "The frozen corpses of the mineshaft you are in, and how many of each are still unlooted. Vanguard is never listed.")
        @ConfigEditorDropdown
        @ConfigAccordionId(id = 80)
        public CorpseFilter corpses = CorpseFilter.OFF;

        @Expose
        @ConfigOption(name = "Ready alert", desc = "Banner when the pickaxe ability is off cooldown. Not on entering a Glacite Mineshaft. Design: Alerts > Banner > Sandbox.")
        @ConfigEditorBoolean
        public boolean readyAlert = false;

        /** The design of the "Mining Ability Ready" banner - chosen in the sandbox ("Use for" list) */
        @Expose
        public String readyBannerDesign = BannerDesign.ALERT_BAND;

        /** Up to 1.7.5 the choice was here - see MineshaftCategory.corpseCall */
        @Expose
        public CorpseCall corpseCall = CorpseCall.OFF;

        @Expose
        public float hudX = 0.02f;
        @Expose
        public float hudY = 0.35f;
        @Expose
        public float hudScale = 1.0f;
        @Expose
        public float hudOpacity = HUD_BACKGROUND;

        /** The last state read, so the box does not go empty outside the mines */
        @Expose
        public List<String> lastCommissions = new ArrayList<>();
        @Expose
        public String lastAbility = "";
        @Expose
        public String lastSkyMall = "";
    }

    public static class FishingCategory {

        @ConfigOption(name = "Fishing", desc = "Settings for the catch chat lines: Shorten Fishing Message, Compact Double Hook. The rest is in the sub tabs.")
        @ConfigEditorInfoText
        public transient String about = "";

        @Expose
        @Category(name = "Hotspot", desc = "Marks fishing hotspots by bonus color; warns when yours vanishes.")
        public HotspotCategory hotspot = new HotspotCategory();

        @Expose
        @Category(name = "Rare catch", desc = "Announces rare sea creatures, yours and your party's.")
        public RareCatchCategory rareCatch = new RareCatchCategory();

        @Expose
        @Category(name = "Nearby rare", desc = "Alerts and marks rare sea creatures near you; pick in /shoki seacreatures.")
        public NearbyRareCategory nearby = new NearbyRareCategory();

        @Expose
        @Category(name = "Sea creature tracker", desc = "Counts your catches, Double Hooks and Blood Shots - as Feesh does.")
        public SeaTrackerCategory tracker = new SeaTrackerCategory();

        @Expose
        @Category(name = "Sea creature HP", desc = "Shows the HP of the sea creatures near you in a list. Ported from Feesh.")
        public SeaHpCategory hp = new SeaHpCategory();

        @Expose
        @Category(name = "Trash books", desc = "Marks enchanted books in your inventory you want to get rid of.")
        public TrashBooksCategory books = new TrashBooksCategory();

        @Expose
        @Category(name = "Mute", desc = "Silences two sounds that get in the way while fishing. Ported from Feesh.")
        public MuteCategory mute = new MuteCategory();

        @Expose
        @Category(name = "Hooks", desc = "Hides other players' fishing hooks and lines.")
        public HooksCategory hooks = new HooksCategory();

        @Expose
        @Category(name = "Out of air", desc = "Warns when you are about to run out of air while diving. Ported from Feesh.")
        public OutOfAirCategory air = new OutOfAirCategory();

        @Expose
        @Category(name = "Frozen Blaze", desc = "Fishing in full Frozen Blaze armor: clears the screen and chat.")
        public FrozenBlazeCategory frozenBlaze = new FrozenBlazeCategory();

        // A feature of its own, not one from the 26.3 move: never paused by the 26.3 switch
        @Expose
        @Category(name = "Treasure", desc = "Counts your hooks, the Good, Great and Outstanding catches and the loot that came from treasure.")
        public TreasureCategory treasure = new TreasureCategory();

        @Expose
        @Category(name = "Hook display", desc = "Big on-screen version of the timer Hypixel shows over your hook.")
        public HookDisplayCategory hookDisplay = new HookDisplayCategory();

        @Expose
        @Category(name = "Bait display", desc = "Your bait's icon, count and name while you hold a fishing rod.")
        public BaitDisplayCategory baitDisplay = new BaitDisplayCategory();

        @Expose
        @Category(name = "Cocoon settings", desc = "Title, sound and party line when your gear cocoons a sea creature.")
        public SeaCocoonCategory cocoon = new SeaCocoonCategory();

        // A feature of its own, not one from the 26.3 move: not listed in Update263Scope and never paused by the 26.3 switch
        @Expose
        @Category(name = "Lava to Water", desc = "Draws lava as opaque water. See-through version: ikohS.")
        public LavaReplacementCategory lavaToWater = new LavaReplacementCategory();

        /**
         * Up to 2.8.15 "Lava to Water" (from NoammAddons) was here under Fishing > Lava fishing. It now lives under ikohS > Lava to Water ({@link IkohSCategory#lavaToWater}); this
         * field only still exists so that old files can be read (see {@link #migrateIkohS}). Once carried over, it is null and is no longer written.
         */
        @Expose
        public LavaSeeThroughCategory lavaFishing = null;

        // A feature of its own, not one from the 26.3 move: not listed in Update263Scope and never paused by the 26.3 switch
        @Expose
        @ConfigOption(name = "Export for the profit calculator", desc = "Copies what your stat, Bestiary and attribute menus show into config/shokimod/calc-export.json while you have them open. The Fishing Profit calculator outside the game reads that file, so you do not type your stats in. /shoki fishingprofit does the same inside the game and does not need this switch. Nothing is sent anywhere.")
        @ConfigEditorBoolean
        public boolean calcExport = false;

        @Expose
        @ConfigOption(name = "Shorten Fishing Message", desc = "Shortens the sea creature catch line to 'You caught a Squid!', name in the creature's color. Idea from SkyHanni.")
        @ConfigEditorBoolean
        public boolean shortenFishingMessage = false;

        @Expose
        @ConfigOption(name = "Compact Double Hook", desc = "Puts DOUBLE HOOK! into the catch line and hides Hypixel's separate Double Hook line. Idea from SkyHanni.")
        @ConfigEditorBoolean
        public boolean compactDoubleHook = false;

        @Expose
        @ConfigOption(name = "Compact Double Hook Position", desc = "Puts DOUBLE HOOK! in front of the catch message (Left) or behind it (Right). Needs Compact Double Hook.")
        @ConfigEditorDropdown
        public CompactDoubleHookPosition compactDoubleHookPosition = CompactDoubleHookPosition.LEFT;

        /** Does one of the two switches affect the catch lines in chat? The chat path asks this before it reads the line */
        public boolean anyChatLine() {
            return shortenFishingMessage || compactDoubleHook;
        }
    }

    /**
     * Fishing > Lava to Water: the SkyHanni version (the user's request, 1.12.: "copy the Lava to Water from SH into the normal area"). Lava gets the texture of water and is drawn
     * opaque - you cannot see through it (unlike the NoammAddons version under ikohS). "Replace everywhere" and the list of islands decide where. The feature
     * is in {@link com.shokiteufel.shokimod.handler.LavaFishing}. Off by default.
     *
     * <p>Origin: SkyHanni (LGPL-2.1, {@code LavaReplacement}, {@code LavaReplacementConfig}). Taken over are the rule (lava, still and flowing, gets the model of water in the
     * opaque layer; only in SkyBlock; everywhere or only on the chosen islands), the three settings and the islands (Kuudra, Dungeons, Crimson Isle). The implementation is
     * our own work (see CREDITS.md).
     */
    public static class LavaReplacementCategory {

        @ConfigOption(name = "Lava to Water", desc = "Draws all lava as opaque water, only on your screen, only in SkyBlock. It still burns, so you cannot tell lava from water. Idea from SkyHanni.")
        @ConfigEditorInfoText
        public transient String about = "";

        @Expose
        @ConfigOption(name = "Enabled", desc = "Replace the lava texture with the water texture.")
        @ConfigEditorBoolean
        public boolean enabled = false;

        @Expose
        @ConfigOption(name = "Replace Everywhere", desc = "Replace the lava texture in all islands, regardless of the list below.")
        @ConfigEditorBoolean
        public boolean everywhere = true;

        @Expose
        @ConfigOption(name = "Islands", desc = "Islands to replace lava in. Only used when Replace Everywhere is off. Delete an island to leave its lava as it is, and add it back with +.")
        @ConfigEditorDraggableList
        public List<LavaIsland> islands = new ArrayList<>();
    }

    /** An island from the list of Fishing > Lava to Water > Islands (the names with SkyHanni's color codes) */
    public enum LavaIsland {
        KUUDRA("§4Kuudra"),
        DUNGEONS("§2Dungeons"),
        CRIMSON_ISLE("§cCrimson Isle");

        private final String label;

        LavaIsland(String label) {
            this.label = label;
        }

        @Override
        public String toString() {
            return label;
        }
    }

    /**
     * ikohS > Lava to Water (see-through): lava is drawn as water, you can see through it (the user's request, 29.11.: "Lava to Water" from NoammAddons, "so that you can also see through the
     * lava"). Up to 2.8.15 this was under Fishing > Lava fishing; since 2.8.16 under ikohS, because the normal area has the SkyHanni version (opaque). The feature
     * itself is in {@link com.shokiteufel.shokimod.handler.LavaFishing}. Off by default.
     */
    public static class LavaSeeThroughCategory {

        @ConfigOption(name = "Lava to Water (see-through)", desc = "Lava drawn as see-through water, with NoammAddons settings (Hide fog, Color tint). Needs Lava to Water. Wins over the Fishing version.")
        @ConfigEditorInfoText
        public transient String about = "";

        @Expose
        @ConfigOption(name = "Lava to Water", desc = "Draws all lava as see-through water, only on your screen. It still burns, so you cannot tell lava from water. Idea from NoammAddons.")
        @ConfigEditorBoolean
        public boolean lavaToWater = false;

        @Expose
        @ConfigOption(name = "Hide fog", desc = "Removes the thick fog while your eyes are inside lava. Only while Lava to Water is on.")
        @ConfigEditorBoolean
        public boolean hideFog = true;

        @Expose
        @ConfigOption(name = "Color tint", desc = "Gives the lava a colour of your own instead of the colour of water, on the blocks and for the view inside lava. Pick the colour below.")
        @ConfigEditorBoolean
        public boolean colorTint = false;

        @Expose
        @ConfigOption(name = "Tint colour", desc = "The colour of the lava when Color tint is on. Click the colour to pick one. Opacity and speed in the picker change nothing here.")
        @ConfigEditorColour
        public String tintColour = ColourText.ofRgb(0x3F76E4);
    }

    /** Fishing > Compact Double Hook Position: where "DOUBLE HOOK!" appears in the catch line */
    public enum CompactDoubleHookPosition {
        LEFT("Left"),
        RIGHT("Right");

        private final String label;

        CompactDoubleHookPosition(String label) {
            this.label = label;
        }

        @Override
        public String toString() {
            return label;
        }
    }

    /**
     * Fishing > Hook display: the time that Hypixel writes above the hook, large on the screen.
     *
     * The idea is from SkyHanni (LGPL-2.1, "Fishing Hook Display"): Hypixel places an armor stand above the hook whose name counts down from 3.0
     * and shows "!!!" when you should reel in. The same number is shown here, where you see it without looking at the hook.
     */
    public static class HookDisplayCategory {

        @ConfigOption(name = "Hook display", desc = "Shows the number over your hook (seconds to reel in, then !!!) big on screen. Move and resize it in /shoki hud.")
        @ConfigEditorInfoText
        public transient String about = "";

        @Expose
        @ConfigOption(name = "Enabled", desc = "Shows the hook timer on your screen.")
        @ConfigEditorBoolean
        public boolean enabled = false;

        @Expose
        @ConfigOption(name = "Custom alert", desc = "Replaces the red !!! of Hypixel with your own text. & is the colour sign: &c&l!!! is red and bold, &a&lNOW a green NOW.")
        @ConfigEditorText
        public String customAlertText = "&c&l!!!";

        @Expose
        @ConfigOption(name = "Custom reel in time", desc = "Shows your custom alert when the time to reel in is this many seconds or less. 0 waits for the number to reach 0.")
        @ConfigEditorSlider(minValue = 0f, maxValue = 1f, minStep = 0.1f)
        public float customReelInTime = 0f;

        @Expose
        @ConfigOption(name = "Alert from the bite sound", desc = "Also alerts on Hypixel's bite sound (note block pling) while your hook is out. Works even if the text over the hook cannot be read.")
        @ConfigEditorBoolean
        public boolean soundAlert = false;

        @Expose
        @ConfigOption(name = "Quiet other sounds", desc = "While your hook is out and you hold a rod, other sounds play quieter so the bite pling stands out. The pling and mod sounds stay.")
        @ConfigEditorBoolean
        public boolean quietOthers = false;

        @Expose
        @ConfigOption(name = "Quieter by (%)", desc = "How much quieter the other sounds get while you fish: 50 halves them, 100 mutes them. Only with Quiet other sounds on.")
        @ConfigEditorSlider(minValue = 50f, maxValue = 100f, minStep = 5f)
        public float quietOthersBy = 50f;

        @Expose
        @ConfigOption(name = "Pling louder by (%)", desc = "Makes the bite pling louder: 100 plays it twice as loud, 400 five times. 0 leaves it. Needs Quiet other sounds on.")
        @ConfigEditorSlider(minValue = 0f, maxValue = 400f, minStep = 25f)
        public float plingLouderBy = 0f;

        @Expose
        @ConfigOption(name = "Hide armor stand", desc = "Hides Hypixel's own text over the hook while the display on your screen is shown, so the number is not there twice.")
        @ConfigEditorBoolean
        public boolean hideArmorStand = true;

        @Expose
        @ConfigOption(name = "Show Timer over Inventory", desc = "Keeps the hook timer on screen while your inventory, a chest or a menu is open. Off hides it there so it does not cover items.")
        @ConfigEditorBoolean
        public boolean showOverInventory = false;

        // Position of the box, set via /shoki hud; no background (opacity 0), only the text
        @Expose
        public float hudX = 0.5f;
        @Expose
        public float hudY = 0.62f;
        @Expose
        public float hudScale = 3.0f;
        @Expose
        public float hudAlpha = HUD_BACKGROUND;
    }

    /**
     * Fishing > Bait display: the bait in the last hotbar slot, with image, amount and name, as long as you are holding a fishing rod.
     *
     * The idea is from SkyHanni (LGPL-2.1, "Fishing Bait Display"): the bait is in the ninth slot of the hotbar, and its description
     * says "Bait Remaining: 49".
     */
    public static class BaitDisplayCategory {

        @ConfigOption(name = "Bait display", desc = "Shows your bait's icon, count and name while you hold a fishing rod, read from the last hotbar slot. Move it in /shoki hud.")
        @ConfigEditorInfoText
        public transient String about = "";

        @Expose
        @ConfigOption(name = "Enabled", desc = "Shows the bait panel while you hold a fishing rod.")
        @ConfigEditorBoolean
        public boolean enabled = false;

        @Expose
        @ConfigOption(name = "Show bait icon", desc = "Draws the picture of the bait next to its name.")
        @ConfigEditorBoolean
        public boolean showIcon = true;

        // Position of the box, set via /shoki hud
        @Expose
        public float hudX = 0.62f;
        @Expose
        public float hudY = 0.93f;
        @Expose
        public float hudScale = 1.0f;
        @Expose
        public float hudAlpha = HUD_BACKGROUND;
    }

    /**
     * Fishing > Cocoon settings: what happens on a cocoon - title and sound for yourself, a line in the group chat for the others.
     *
     * The idea is from SkyHanni (LGPL-2.1, "Cocoon Settings"): Hypixel writes "CAUGHT! You cocooned a Yeti!" when the belt The Primordial
     * or the reforge Blood Shot wraps a sea creature in a cocoon. For each sea creature it is set individually whether it reports; without a choice of your own
     * the rare ones report.
     */
    public static class SeaCocoonCategory {

        @ConfigOption(name = "Cocoon settings", desc = "For sea creatures cocooned by your Primordial belt or Blood Shot reforge. Pick creatures in the list below; none picked = the rare ones.")
        @ConfigEditorInfoText
        public transient String about = "";

        @Expose
        @ConfigOption(name = "Send title", desc = "Shows a banner \"<creature> Has Been Cocooned\" for the creatures picked in the list - so you know what is in the cocoon.")
        @ConfigEditorBoolean
        public boolean warn = false;

        @Expose
        @ConfigOption(name = "Share in party chat", desc = "Writes 'My <creature> has been cocooned!' into party chat for the picked creatures. Without a party nothing else happens.")
        @ConfigEditorBoolean
        public boolean share = false;

        @ConfigOption(name = "Which creatures", desc = "Opens the list of sea creatures: for each one, whether it gets a title and whether it is shared. Same as /shoki cocoons.")
        @ConfigEditorButton(buttonText = "Open")
        public transient Runnable openList = () -> {
        };

        @ConfigOption(name = "Title and sound", desc = "How the title looks and which sound goes with it.")
        @ConfigEditorAccordion(id = 120)
        public transient boolean warnFolder = false;

        /** The design of the title - chosen in the sandbox ("Use for" list) */
        @Expose
        public String bannerDesign = BannerDesign.ALERT_BAND;

        @Expose
        @ConfigOption(name = "Sound", desc = "Plays a sound with the title: five pings in a row, or your own file below.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 120)
        public boolean sound = true;

        @ConfigOption(name = "Sound file", desc = "Your own file from config/shokimod/sounds. Empty plays the five pings.")
        @ConfigEditorButton(buttonText = "Pick")
        @ConfigAccordionId(id = 120)
        public transient Runnable openSound = () -> {
        };

        @Expose
        public String soundFile = "";

        @ConfigOption(name = "Test", desc = "Shows the title and plays the sound once, whether the title is switched on or not.")
        @ConfigEditorButton(buttonText = "Test")
        @ConfigAccordionId(id = 120)
        public transient Runnable test = () -> {
        };

        /** Per sea creature: is there a title? Without an entry, "rare" applies */
        @Expose
        public Map<String, Boolean> warnPicks = new HashMap<>();
        /** Per sea creature: does it go into the group chat? Without an entry, "rare" applies */
        @Expose
        public Map<String, Boolean> sharePicks = new HashMap<>();
    }

    /**
     * Fishing > Treasure: a tracker for treasure fishing (see TreasureTracker). The user's request (15.12.): count the hooks, whether a sea creature was on them or not, the Good / Great /
     * Outstanding catches and the loot that came from treasure alone.
     */
    public static class TreasureCategory {

        @ConfigOption(name = "Treasure tracker", desc = "Counts every hook you reel in, the GOOD, GREAT and OUTSTANDING CATCH lines and what they gave you. Only treasure loot, no sea creature drops.")
        @ConfigEditorInfoText
        public transient String about = "";

        @Expose
        @ConfigOption(name = "Enabled", desc = "Counts hooks and treasure catches. Off means nothing is read.")
        @ConfigEditorBoolean
        public boolean enabled = false;

        @Expose
        @ConfigOption(name = "Show panel", desc = "Shows the counts and the loot on screen. Move it in the HUD editor (/shoki hud).")
        @ConfigEditorBoolean
        public boolean showHud = true;

        @Expose
        @ConfigOption(name = "Loot rows", desc = "The most loot rows the panel shows, most valuable first. The rest is summed up in one line.")
        @ConfigEditorSlider(minValue = 1f, maxValue = 20f, minStep = 1f)
        public int maxRows = 8;

        @ConfigOption(name = "Reset", desc = "Sets hooks, catches and loot back to zero.")
        @ConfigEditorButton(buttonText = "Reset")
        public transient Runnable resetTracker = () -> {
        };

        /** Hooks reeled in after a bite - with a sea creature on them or not */
        @Expose
        public long hooks = 0;
        @Expose
        public int good = 0;
        @Expose
        public int great = 0;
        @Expose
        public int outstanding = 0;
        /**
         * The colours (RGB) in which Hypixel writes "GOOD CATCH!", "GREAT CATCH!" and "OUTSTANDING CATCH!" - taken from the chat line each time one comes, so that the panel follows the game.
         * From the start: gold for Good (the user's picture, 15.12.), gold for Great and pink for Outstanding (chat logs of November)
         */
        @Expose
        public int goodColour = 0xFFAA00;
        @Expose
        public int greatColour = 0xFFAA00;
        @Expose
        public int outstandingColour = 0xFF55FF;
        /** Coins that came as treasure */
        @Expose
        public long coins = 0;
        /** Name of the item -> how many of it came from treasure */
        @Expose
        public Map<String, Long> loot = new java.util.LinkedHashMap<>();
        /** Name of the item -> its possible IDs, for the price */
        @Expose
        public Map<String, List<String>> lootIds = new HashMap<>();

        // Position of the box, set via /shoki hud
        @Expose
        public float hudX = 0.02f;
        @Expose
        public float hudY = 0.55f;
        @Expose
        public float hudScale = 1.0f;
        @Expose
        public float hudAlpha = HUD_BACKGROUND;

        /** A damaged or missing part of the file falls back to its default */
        void repair() {
            if (loot == null) loot = new java.util.LinkedHashMap<>();
            if (lootIds == null) lootIds = new HashMap<>();
            maxRows = Math.max(1, Math.min(20, maxRows));
            hooks = Math.max(0, hooks);
            hudX = clampHud(hudX, 0f, 1f, 0.02f);
            hudY = clampHud(hudY, 0f, 1f, 0.55f);
            hudScale = clampHud(hudScale, 0.5f, 3f, 1.0f);
            hudAlpha = clampHud(hudAlpha, 0f, 1f, HUD_BACKGROUND);
        }
    }

    /**
     * Fishing in Frozen Blaze armor.
     *
     * The set bonus "Frozen Blazing Aura" damages all mobs within five blocks every second - while fishing it kills the
     * sea creatures on the hook by itself, and it gets crowded all around. What is here cleans up as long as you wear the whole set.
     * The detection of the set comes from Feesh (Apache-2.0, "isInFrozenBlaze").
     */
    public static class FrozenBlazeCategory {

        @ConfigOption(name = "Frozen Blaze", desc = "Everything here works only while you wear the full Frozen Blaze armor (all four pieces).")
        @ConfigEditorInfoText
        public transient String about = "";

        @Expose
        @ConfigOption(name = "Hide players", desc = "Hides other players in full Frozen Blaze armor; NPCs, mobs and you stay. With Only party members on, only party players.")
        @ConfigEditorBoolean
        public boolean hidePlayers = false;

        @Expose
        @ConfigOption(name = "Only party members", desc = "With Hide players on, hides only your party members; everyone else stays visible. Needs Hide players.")
        @ConfigEditorBoolean
        public boolean hidePlayersOnlyParty = false;

        @Expose
        @ConfigOption(name = "Hide lootshare messages", desc = "Hides the 'LOOT SHARE You received ... for assisting <player>!' lines in full Frozen Blaze armor. Rare loot alert still counts them. Idea from Feesh.")
        @ConfigEditorBoolean
        public boolean hideLootshare = false;

        @Expose
        @ConfigOption(name = "Still show Shard LS", desc = "With Hide lootshare messages on, lootshare lines that name a shard stay in chat ('... You received 3 Silkbreeze Shards for assisting <player>!'). Only listed while Hide lootshare messages is on.")
        @ConfigEditorBoolean
        public boolean stillShowShardLootshare = false;

        @Expose
        @ConfigOption(name = "Hide Tribe Member", desc = "Hides '[NPC] Tribe Member: ...' lines and the Agarimoo fumes line in full Frozen Blaze armor. Other chat stays.")
        @ConfigEditorBoolean
        public boolean hideTribeMember = false;

        @Expose
        @ConfigOption(name = "Hide trade requests", desc = "Hides trade request and expired-request chat lines in full Frozen Blaze armor. You will not see requests; turn off to answer one.")
        @ConfigEditorBoolean
        public boolean hideTradeRequests = false;

        @Expose
        @ConfigOption(name = "Hide damage numbers", desc = "Hides all floating damage numbers in full Frozen Blaze armor, yours and others'. The aura hits every mob each second. Idea from SkyHanni.")
        @ConfigEditorBoolean
        public boolean hideDamage = false;

        @Expose
        @ConfigOption(name = "Hide fishing mobs", desc = "Hides the sea creatures you pick, with their name tag, in full Frozen Blaze armor. They can still be hit and the aura still kills them.")
        @ConfigEditorBoolean
        public boolean hideMobs = false;

        @ConfigOption(name = "Pick mobs", desc = "Which sea creatures Hide fishing mobs hides. None is picked from the start.")
        @ConfigEditorButton(buttonText = "Open")
        public transient Runnable openHideMobs = () -> {
        };

        /** The names of the sea creatures that Hide fishing mobs hides (as in SeaCreatures) */
        @Expose
        public List<String> hiddenMobs = new ArrayList<>();

        @Expose
        @ConfigOption(name = "Aura timer", desc = "Shows how long the Blazing Aura keeps working: it goes off after 30 seconds without moving body and view. Only in full armor. Idea from Riccio Fishing Utils.")
        @ConfigEditorBoolean
        public boolean auraTimer = false;

        @Expose
        @ConfigOption(name = "Quiet other sounds", desc = "Plays other sounds quieter while the Blazing Aura is active in full Frozen Blaze armor. Mod sounds and the bite pling stay.")
        @ConfigEditorBoolean
        public boolean quietSounds = false;

        @Expose
        @ConfigOption(name = "Quieter by (%)", desc = "How much quieter other sounds get while the Blazing Aura is active: 50 halves them, 100 switches them off. Needs Quiet other sounds.")
        @ConfigEditorSlider(minValue = 50f, maxValue = 100f, minStep = 5f)
        public float quietSoundsBy = 100f;

        @Expose
        @ConfigOption(name = "Pling louder by (%)", desc = "Makes the bite pling louder while the Aura is active: 100 is twice as loud, 400 five times. 0 leaves it. Needs Quiet other sounds.")
        @ConfigEditorSlider(minValue = 0f, maxValue = 400f, minStep = 25f)
        public float plingLouderBy = 0f;

        // Position of the box, set via /shoki hud
        @Expose
        public float timerHudX = 0.5f;
        @Expose
        public float timerHudY = 0.4f;
        @Expose
        public float timerHudScale = 1.2f;
        @Expose
        public float timerHudAlpha = HUD_BACKGROUND;
    }

    /**
     * The Garden: warnings that come from the tab list - full pest traps and waiting visitors.
     *
     * Both follow the same rule (see GardenReminder): in the Garden as soon as the state is sufficient,
     * once on leaving, and - if "Alert outside of Garden" is on - one hour after
     * leaving if the state was not yet sufficient when leaving.
     */
    public static class GardenCategory {

        @ConfigOption(name = "Garden", desc = "Everything about the garden lives in the sub tabs on the left.")
        @ConfigEditorInfoText
        public transient String about = "";

        @Expose
        @Category(name = "Traps", desc = "Warns when your garden pest traps are full.")
        public GardenTrapsCategory traps = new GardenTrapsCategory();

        @Expose
        @Category(name = "Visitors", desc = "Warns when the visitors in your garden are queued up.")
        public GardenVisitorsCategory visitors = new GardenVisitorsCategory();

        @Expose
        @Category(name = "Pests", desc = "Marks every pest that spawns in your garden: an outline and a line to each one.")
        public GardenPestsCategory pests = new GardenPestsCategory();

        @Expose
        @Category(name = "Visitor Shopping List", desc = "Everything your garden visitors ask for, added up, with prices.")
        public GardenShoppingListCategory shoppingList = new GardenShoppingListCategory();

        @Expose
        @Category(name = "Visitor Reward Warning", desc = "Warns about wanted visitor rewards; can block Refuse Offer.")
        public GardenRewardWarningCategory rewardWarning = new GardenRewardWarningCategory();

        @Expose
        @Category(name = "Garden Plots Widget", desc = "Garden plot map with infested plots in red; click to teleport.")
        public GardenPlotsCategory plots = new GardenPlotsCategory();

        @Expose
        @Category(name = "Pest Timer", desc = "Time since the last pest, pest cooldown, warning and custom cooldown.")
        public GardenPestTimerCategory pestTimer = new GardenPestTimerCategory();

        // A feature of its own, not one from the 26.3 move: not listed in Update263Scope and never paused by the 26.3 switch
        @Expose
        @Category(name = "Visitor chat", desc = "Hides visitor talk, shortens reward lines, shows coins per Brass.")
        public GardenVisitorChatCategory visitorChat = new GardenVisitorChatCategory();

        // A feature of its own, not one from the 26.3 move: not listed in Update263Scope and never paused by the 26.3 switch
        @Expose
        @Category(name = "Farming HUD", desc = "Farming panel: yaw, pitch, blocks per second (BPS) and more.")
        public GardenFarmingHudCategory farmingHud = new GardenFarmingHudCategory();
    }

    /**
     * Garden > Pest Timer: how long ago the last pest was, how long the spawn cooldown still lasts, a warning shortly before the end and optionally a cooldown of your own (the user's request,
     * 3.12.: "for the Garden also take over the Pest Cooldown Timer with Alert from SkyHanni and the 'Custom Pest Cooldown' feature: 70 seconds with Finnegan with the Pest CD perk, 130
     * without the perk"). Modelled on SkyHanni's PestSpawnTimer ({@link com.shokiteufel.shokimod.handler.PestTimer}). Off by default.
     */
    public static class GardenPestTimerCategory {

        @ConfigOption(name = "Pest timer", desc = "Shows time since the last pest and the spawn cooldown, with a warning before pests may return. Needs the Pests widget: /widget. Idea from SkyHanni.")
        @ConfigEditorInfoText
        public transient String about = "";

        @Expose
        @ConfigOption(name = "Show timer", desc = "Shows the box with the time since the last pest and the cooldown, in the garden. Move it with /shoki hud.")
        @ConfigEditorBoolean
        public boolean enabled = false;

        @Expose
        @ConfigOption(name = "Cooldown alert", desc = "Warns in chat, with a sound, shortly before the pest spawn cooldown ends. Once for each cooldown.")
        @ConfigEditorBoolean
        public boolean alert = false;

        @Expose
        @ConfigOption(name = "Warn before end", desc = "Warn this many seconds before the cooldown is over.")
        @ConfigEditorSlider(minValue = 1f, maxValue = 30f, minStep = 1f)
        public int warnBefore = 5;

        @Expose
        @ConfigOption(name = "Custom Pest Cooldown", desc = "Counts the pest cooldown from a pest's spawn: 70 sec with Finnegan's Pest Eradicator perk, 130 sec without. Needs a pest since joining.")
        @ConfigEditorBoolean
        public boolean customCooldown = false;

        @Expose
        @ConfigOption(name = "Custom cooldown time", desc = "The cooldown in seconds without the Pest Eradicator perk (130 by default).")
        @ConfigEditorSlider(minValue = 30f, maxValue = 300f, minStep = 5f)
        public int customCooldownTime = 130;

        @Expose
        @ConfigOption(name = "Custom cooldown time (Finnegan)", desc = "Cooldown in seconds while Finnegan's Pest Eradicator perk is active (70 by default).")
        @ConfigEditorSlider(minValue = 30f, maxValue = 300f, minStep = 5f)
        public int customCooldownTimeFinnegan = 70;

        @Expose
        @ConfigOption(name = "Alert sound", desc = "Plays a sound with the warning, at the alert volume. Off: the warning stays silent.")
        @ConfigEditorBoolean
        public boolean sound = true;

        @ConfigOption(name = "Alert sound file", desc = "Your own file from config/shokimod/sounds. Empty (No sound) plays the standard ping.")
        @ConfigEditorButton(buttonText = "Pick")
        public transient Runnable openSound = () -> {
        };

        @Expose
        public String soundFile = "";

        @ConfigOption(name = "Test pest alert", desc = "Shows the warning line and plays the sound.")
        @ConfigEditorButton(buttonText = "Test")
        public transient Runnable test = () -> {
        };

        // Position of the box, set via /shoki hud
        @Expose
        public float hudX = 0.02f;
        @Expose
        public float hudY = 0.30f;
        @Expose
        public float hudScale = 1.0f;
        @Expose
        public float hudAlpha = HUD_BACKGROUND;
    }

    /**
     * Garden > Farming HUD (since 2.12.9): a small box for farming - yaw, pitch and BPS (blocks per second), optionally the counted blocks and the speed. The user's request (6.12.):
     * "please look at how SH reads out Yaw, Pitch + BPS and bring out a kind of Performance HUD for farming (Garden -> Farming Hud)". Modelled on SkyHanni (GardenYawAndPitch, GardenCropSpeed,
     * MovementSpeedDisplay) and Skyblocker (FarmingHud); state and calculation in {@link com.shokiteufel.shokimod.handler.FarmingHudState}. Off by default.
     */
    public static class GardenFarmingHudCategory {

        @ConfigOption(name = "Farming HUD", desc = "Shows yaw and pitch, and blocks broken per second (BPS) from your own crop hits. Optionally blocks so far and walking speed. Idea from SkyHanni and Skyblocker.")
        @ConfigEditorInfoText
        public transient String about = "";

        @Expose
        @ConfigOption(name = "Show Farming HUD", desc = "Shows the panel in the garden. Move it with /shoki hud.")
        @ConfigEditorBoolean
        public boolean enabled = false;

        @Expose
        @ConfigOption(name = "Only with a farming tool", desc = "Shows the panel only while you hold a farming tool (a hoe, Cactus Knife ...) or shortly after breaking a crop. Off: always in the garden.")
        @ConfigEditorBoolean
        public boolean onlyWithTool = true;

        @Expose
        @ConfigOption(name = "Show yaw", desc = "Where you look sideways, from -180 to 180 - read the same way as SkyHanni's Yaw and Pitch display.")
        @ConfigEditorBoolean
        public boolean showYaw = true;

        @Expose
        @ConfigOption(name = "Show pitch", desc = "How far you look up or down: -90 is straight up, 90 straight down.")
        @ConfigEditorBoolean
        public boolean showPitch = true;

        @Expose
        @ConfigOption(name = "Show BPS", desc = "Blocks you break per second, counted from your own hits on crops. The game breaks at most one block per tick, so the top is 20.")
        @ConfigEditorBoolean
        public boolean showBps = true;

        @Expose
        @ConfigOption(name = "Show blocks broken", desc = "How many crops you have broken since you came into the garden.")
        @ConfigEditorBoolean
        public boolean showBlocks = false;

        @Expose
        @ConfigOption(name = "Show speed", desc = "How fast you move over the ground, in blocks per second (SkyHanni's Movement Speed). Falling does not count.")
        @ConfigEditorBoolean
        public boolean showSpeed = false;

        @Expose
        @ConfigOption(name = "Angle decimals", desc = "How many digits after the point yaw and pitch show (SkyHanni shows 4).")
        @ConfigEditorSlider(minValue = 0f, maxValue = 6f, minStep = 1f)
        public int decimals = 2;

        @Expose
        @ConfigOption(name = "BPS average over", desc = "The number of seconds BPS is averaged over. Shorter reacts faster, longer is steadier.")
        @ConfigEditorSlider(minValue = 2f, maxValue = 15f, minStep = 1f)
        public int bpsSeconds = 5;

        @Expose
        @ConfigOption(name = "Arrangement", desc = "Below each other, one per line - or side by side in a single line.")
        @ConfigEditorDropdown
        public HudArrangement arrangement = HudArrangement.STACKED;

        // Position of the box, set via /shoki hud
        @Expose
        public float hudX = 0.02f;
        @Expose
        public float hudY = 0.40f;
        @Expose
        public float hudScale = 1.0f;
        @Expose
        public float hudAlpha = HUD_BACKGROUND;
    }

    /**
     * The pests in the Garden: an outline and a line to each one.
     *
     * Independent, without the switches of the mob list: the line there only goes to the nearest mob per entry, here every pest gets
     * its own. Runs only in the Garden (area from the tab list).
     */
    public static class GardenPestsCategory {

        @ConfigOption(name = "Pests", desc = "Marks every pest on the plot you stand on with an outline and a line. Outside the plot grid all pests are marked. Garden only.")
        @ConfigEditorInfoText
        public transient String about = "";

        @Expose
        @ConfigOption(name = "Mark pests", desc = "Switches the marking on.")
        @ConfigEditorBoolean
        public boolean enabled = true;

        @Expose
        @ConfigOption(name = "Highlight", desc = "Outlines every pest with a glow.")
        @ConfigEditorBoolean
        public boolean highlight = true;

        @ConfigOption(name = "Line to pest", desc = "Line from your crosshair to the pests. Switch it on or off, and pick every pest or only the nearest one.")
        @ConfigEditorAccordion(id = 98)
        public transient boolean lineFolder = false;

        @Expose
        @ConfigOption(name = "Enabled", desc = "Draws a line from the crosshair to the pests on your plot.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 98)
        public boolean line = true;

        @Expose
        @ConfigOption(name = "Line to", desc = "Nearest pest: one line, to the pest closest to you. All pests: a line to each one. Only counts while the line is enabled.")
        @ConfigEditorDropdown
        @ConfigAccordionId(id = 98)
        public PestLineMode lineMode = PestLineMode.ALL;

        @Expose
        @ConfigOption(name = "Name", desc = "Writes the pest's name over it, in the marking colour. The pests carry a name tag of their own, so this is off by default.")
        @ConfigEditorBoolean
        public boolean nameplate = false;

        @Expose
        @ConfigOption(name = "Box", desc = "Draws a box around every pest.")
        @ConfigEditorBoolean
        public boolean box = false;
    }

    /** The pest traps: read from the tab list widget */
    public static class GardenTrapsCategory {

        @ConfigOption(name = "Pest traps", desc = "Warns once your pest traps are full. Needs Hypixel's Pest Traps widget switched on.")
        @ConfigEditorInfoText
        public transient String about = "";

        @Expose
        @ConfigOption(name = "Full trap alert", desc = "Warns in chat when enough traps are full.")
        @ConfigEditorBoolean
        public boolean alert = false;

        @Expose
        @ConfigOption(name = "Warn at", desc = "How many full traps it takes. One warns at the first, three only once every trap is full.")
        @ConfigEditorSlider(minValue = 1f, maxValue = 3f, minStep = 1f)
        public int warnAt = 3;

        @Expose
        @ConfigOption(name = "Repeat minutes", desc = "How often the warning repeats while the traps stay full. 0: only once until you empty them.")
        @ConfigEditorSlider(minValue = 0f, maxValue = 60f, minStep = 1f)
        public int repeatMinutes = 10;

        @Expose
        @ConfigOption(name = "Alert outside of Garden", desc = "If you left the garden with traps not full yet, warns again after 60 minutes. Coming back cancels it.")
        @ConfigEditorBoolean
        public boolean alertOutside = true;

        @ConfigOption(name = "Command and sound", desc = "What a click on [Go] runs, and the sound with the warning.")
        @ConfigEditorAccordion(id = 54)
        public transient boolean reactionFolder = false;

        @Expose
        @ConfigOption(name = "Trap command", desc = "Runs when you click [Go] in the warning.")
        @ConfigEditorText
        @ConfigAccordionId(id = 54)
        public String command = "/warp garden";

        @Expose
        @ConfigOption(name = "Trap sound", desc = "Plays a sound with the warning, at the alert volume. Off: the warning stays silent.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 54)
        public boolean sound = true;

        @ConfigOption(name = "Trap sound file", desc = "Your own file from config/shokimod/sounds. Empty (No sound) plays the standard ping.")
        @ConfigEditorButton(buttonText = "Pick")
        @ConfigAccordionId(id = 54)
        public transient Runnable openSound = () -> {
        };

        @Expose
        public String soundFile = "";

        @ConfigOption(name = "Test trap warning", desc = "Shows the warning line with three full traps, and the one for after you left.")
        @ConfigEditorButton(buttonText = "Test")
        public transient Runnable test = () -> {
        };
    }

    /** The visitors: read from the tab list widget */
    public static class GardenVisitorsCategory {

        @ConfigOption(name = "Visitors", desc = "Warns once the visitors in your garden are queued up. Needs Hypixel's Visitors widget switched on.")
        @ConfigEditorInfoText
        public transient String about = "";

        @Expose
        @ConfigOption(name = "Full visitors alert", desc = "Warns in chat when enough visitors are waiting.")
        @ConfigEditorBoolean
        public boolean alert = false;

        @Expose
        @ConfigOption(name = "Queue size", desc = "How many visitors fit in the queue of your garden, 5 to 10. A full queue is where no new visitor arrives.")
        @ConfigEditorSlider(minValue = 5f, maxValue = 10f, minStep = 1f)
        public int queueSize = GardenVisitors.DEFAULT_CAPACITY;

        @Expose
        @ConfigOption(name = "Warn at", desc = "How many visitors it takes. One warns at the first, the queue size only once the queue is full. \"Queue Full!\" in the tab list always counts.")
        @ConfigEditorSlider(minValue = 1f, maxValue = 10f, minStep = 1f)
        public int warnAt = 6;

        @Expose
        @ConfigOption(name = "Repeat minutes", desc = "How often the warning repeats while the visitors stay queued. 0: only once until you have served them.")
        @ConfigEditorSlider(minValue = 0f, maxValue = 60f, minStep = 1f)
        public int repeatMinutes = 10;

        @Expose
        @ConfigOption(name = "Alert outside of Garden", desc = "Left the garden before the queue was full: warns again after 60 minutes, when it should be by now. Coming back to the garden cancels it.")
        @ConfigEditorBoolean
        public boolean alertOutside = true;

        @ConfigOption(name = "Command and sound", desc = "What a click on [Go] runs, and the sound with the warning.")
        @ConfigEditorAccordion(id = 55)
        public transient boolean reactionFolder = false;

        @Expose
        @ConfigOption(name = "Visitor command", desc = "Runs when you click [Go] in the warning.")
        @ConfigEditorText
        @ConfigAccordionId(id = 55)
        public String command = "/warp garden";

        @Expose
        @ConfigOption(name = "Visitor sound", desc = "Plays a sound with the warning, at the alert volume. Off: the warning stays silent.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 55)
        public boolean sound = true;

        @ConfigOption(name = "Visitor sound file", desc = "Your own file from config/shokimod/sounds. Empty (No sound) plays the standard ping.")
        @ConfigEditorButton(buttonText = "Pick")
        @ConfigAccordionId(id = 55)
        public transient Runnable openSound = () -> {
        };

        @Expose
        public String soundFile = "";

        @ConfigOption(name = "Test visitor warning", desc = "Shows the warning line with a full queue, and the one for after you left.")
        @ConfigEditorButton(buttonText = "Test")
        public transient Runnable test = () -> {
        };
    }

    /**
     * Garden > Visitor Shopping List: everything the visitors ask for, in one box of the HUD editor.
     *
     * Origin of the idea: SkyHanni (LGPL-2.1, {@code ShoppingListConfig}, {@code GardenVisitorShoppingList}). The switches and their names are the ones from there; missing are
     * Show Sack Count, Show Super Craft and Item Preview (see the description in the settings window). Everything off by default - except the sub-options, which only
     * do something with the main switch.
     */
    public static class GardenShoppingListCategory {

        @ConfigOption(name = "Visitor Shopping List", desc = "Adds up what your garden visitors ask for. Click a name to drop that visitor, an item to search the Bazaar. Needs Hypixel's Visitors widget. Idea from SkyHanni.")
        @ConfigEditorInfoText
        public transient String about = "";

        @Expose
        @ConfigOption(name = "Enable", desc = "Show all items required for the visitors.")
        @ConfigEditorBoolean
        public boolean enabled = false;

        @Expose
        @ConfigOption(name = "Only when Close", desc = "Only show the shopping list when close to the visitors: on the plot of the barn, in the middle of the garden.")
        @ConfigEditorBoolean
        public boolean onlyWhenClose = false;

        @Expose
        @ConfigOption(name = "Bazaar Alley", desc = "Shows the shopping list inside the Bazaar Alley in the Hub. Helps buy the right amount without a Booster Cookie buff.")
        @ConfigEditorBoolean
        public boolean inBazaarAlley = true;

        @Expose
        @ConfigOption(name = "Farming Areas", desc = "Shows the shopping list on the Farming Islands or in the Farm in the Hub. Helps farm the right amount early on.")
        @ConfigEditorBoolean
        public boolean inFarmingAreas = false;

        @Expose
        @ConfigOption(name = "Show Price", desc = "Show the coin price in the shopping list: the Bazaar price to buy the item (the lowest sell offer), or the lowest BIN.")
        @ConfigEditorBoolean
        public boolean showPrice = true;

        // Position of the box, set via /shoki hud
        @Expose
        public float hudX = 0.12f;
        @Expose
        public float hudY = 0.20f;
        @Expose
        public float hudScale = 1.0f;
        @Expose
        public float hudAlpha = HUD_BACKGROUND;
    }

    /**
     * Garden > Visitor Reward Warning: warning for visitors with a desired reward, and locking of the buttons in the visitor window.
     *
     * Origin of the idea: SkyHanni (LGPL-2.1, {@code RewardWarningConfig}, {@code VisitorRewardWarning}). The switches and their names are the ones from there; the draggable
     * list "Items" is an accordion here with one switch per reward ({@code VisitorReward}). Everything off by default; the numbers are SkyHanni's defaults.
     */
    public static class GardenRewardWarningCategory {

        @ConfigOption(name = "Visitor Reward Warning", desc = "Announces rewards you picked below and can lock Refuse Offer, so you do not send a good visitor away. Hold the bypass key to click anyway. Idea from SkyHanni.")
        @ConfigEditorInfoText
        public transient String about = "";

        @Expose
        @ConfigOption(name = "Notify in Chat", desc = "Send a chat message once you talk to a visitor with a reward you picked.")
        @ConfigEditorBoolean
        public boolean notifyInChat = false;

        @Expose
        @ConfigOption(name = "Show over Name", desc = "Shows the reward name above the visitor name in the world, for visitors whose window you opened. Only on the barn plot.")
        @ConfigEditorBoolean
        public boolean showOverName = false;

        @Expose
        @ConfigOption(name = "Block Refusing Reward", desc = "Prevent refusing visitors with a reward you picked below.")
        @ConfigEditorBoolean
        public boolean preventRefusing = false;

        @Expose
        @ConfigOption(name = "Bypass Key", desc = "Hold this key to bypass the blocking: the locked button can be clicked. Left Control until you pick another.")
        @ConfigEditorKeybind(defaultKey = 224)
        public int bypassKey = 224;

        @ConfigOption(name = "Items", desc = "Warn for these reward items. One switch for each reward a visitor can give.")
        @ConfigEditorAccordion(id = 140)
        public transient boolean itemsFolder = false;

        @Expose
        @ConfigOption(name = "Flowering Bouquet", desc = "Warns about this reward, and counts it for Block Refusing Reward.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 140)
        public boolean rewardFloweringBouquet = false;

        @Expose
        @ConfigOption(name = "Overgrown Grass", desc = "Warns about this reward, and counts it for Block Refusing Reward.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 140)
        public boolean rewardOvergrownGrass = true;

        @Expose
        @ConfigOption(name = "Green Bandana", desc = "Warns about this reward, and counts it for Block Refusing Reward.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 140)
        public boolean rewardGreenBandana = true;

        @Expose
        @ConfigOption(name = "Dedication IV", desc = "Warns about this reward, and counts it for Block Refusing Reward.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 140)
        public boolean rewardDedication = true;

        @Expose
        @ConfigOption(name = "Music Rune", desc = "Warns about this reward, and counts it for Block Refusing Reward.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 140)
        public boolean rewardMusicRune = true;

        @Expose
        @ConfigOption(name = "Space Helmet", desc = "Warns about this reward, and counts it for Block Refusing Reward.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 140)
        public boolean rewardSpaceHelmet = true;

        @Expose
        @ConfigOption(name = "Cultivating I", desc = "Warns about this reward, and counts it for Block Refusing Reward.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 140)
        public boolean rewardCultivating = true;

        @Expose
        @ConfigOption(name = "Replenish I", desc = "Warns about this reward, and counts it for Block Refusing Reward.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 140)
        public boolean rewardReplenish = true;

        @Expose
        @ConfigOption(name = "Delicate V", desc = "Warns about this reward, and counts it for Block Refusing Reward.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 140)
        public boolean rewardDelicate = false;

        @Expose
        @ConfigOption(name = "Copper Dye", desc = "Warns about this reward, and counts it for Block Refusing Reward.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 140)
        public boolean rewardCopperDye = true;

        @Expose
        @ConfigOption(name = "Jungle Key", desc = "Warns about this reward, and counts it for Block Refusing Reward.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 140)
        public boolean rewardJungleKey = false;

        @Expose
        @ConfigOption(name = "Fruit Bowl", desc = "Warns about this reward, and counts it for Block Refusing Reward.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 140)
        public boolean rewardFruitBowl = false;

        @Expose
        @ConfigOption(name = "Harvest Harbinger V", desc = "Warns about this reward, and counts it for Block Refusing Reward.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 140)
        public boolean rewardHarvestHarbinger = false;

        @Expose
        @ConfigOption(name = "Hypercharge Chip", desc = "Warns about this reward, and counts it for Block Refusing Reward.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 140)
        public boolean rewardHyperchargeChip = false;

        @Expose
        @ConfigOption(name = "Quickdraw Chip", desc = "Warns about this reward, and counts it for Block Refusing Reward.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 140)
        public boolean rewardQuickdrawChip = false;

        @Expose
        @ConfigOption(name = "Farming Exp Boost", desc = "Warns about this reward, and counts it for Block Refusing Reward.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 140)
        public boolean rewardFarmingExpBoostEpic = true;

        @Expose
        @ConfigOption(name = "Unfulfilled Jerryseed", desc = "Warns about this reward, and counts it for Block Refusing Reward.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 140)
        public boolean rewardUnfulfilledJerryseed = false;

        @Expose
        @ConfigOption(name = "Voter's Badge", desc = "Warns about this reward, and counts it for Block Refusing Reward.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 140)
        public boolean rewardVoterBadge = false;

        @Expose
        @ConfigOption(name = "VIP Voter's Badge", desc = "Warns about this reward, and counts it for Block Refusing Reward.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 140)
        public boolean rewardVoterBadgeVip = false;

        @Expose
        @ConfigOption(name = "Elite Voter's Badge", desc = "Warns about this reward, and counts it for Block Refusing Reward.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 140)
        public boolean rewardVoterBadgeElite = false;

        @Expose
        @ConfigOption(name = "Supreme Voter's Badge", desc = "Warns about this reward, and counts it for Block Refusing Reward.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 140)
        public boolean rewardVoterBadgeSupreme = false;

        @Expose
        @ConfigOption(name = "Wild Strawberry Dye", desc = "Warns about this reward, and counts it for Block Refusing Reward.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 140)
        public boolean rewardDyeWildStrawberry = true;

        @Expose
        @ConfigOption(name = "Velvet Top Hat", desc = "Warns about this reward, and counts it for Block Refusing Reward.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 140)
        public boolean rewardVelvetTopHat = false;

        @Expose
        @ConfigOption(name = "Cashmere Jacket", desc = "Warns about this reward, and counts it for Block Refusing Reward.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 140)
        public boolean rewardCashmereJacket = false;

        @Expose
        @ConfigOption(name = "Satin Trousers", desc = "Warns about this reward, and counts it for Block Refusing Reward.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 140)
        public boolean rewardSatinTrousers = false;

        @Expose
        @ConfigOption(name = "Oxford Shoes", desc = "Warns about this reward, and counts it for Block Refusing Reward.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 140)
        public boolean rewardOxfordShoes = false;

        @Expose
        @ConfigOption(name = "Carnival Ticket", desc = "Warns about this reward, and counts it for Block Refusing Reward.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 140)
        public boolean rewardCarnivalTicket = false;

        @Expose
        @ConfigOption(name = "Visitors' Gratitude", desc = "Warns about this reward, and counts it for Block Refusing Reward.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 140)
        public boolean rewardVisitorsGratitude = false;

        @Expose
        @ConfigOption(name = "Farming Contest Display", desc = "Warns about this reward, and counts it for Block Refusing Reward.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 140)
        public boolean rewardFarmingContestDisplay = false;

        @Expose
        @ConfigOption(name = "Astronaut Minion Skin", desc = "Warns about this reward, and counts it for Block Refusing Reward.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 140)
        public boolean rewardAstronautPersonality = false;

        @Expose
        @ConfigOption(name = "Fast Food Barn Skin", desc = "Warns about this reward, and counts it for Block Refusing Reward.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 140)
        public boolean rewardFastFoodBarnSkin = false;

        @Expose
        @ConfigOption(name = "Jelly Garden Greenhouse Skin", desc = "Warns about this reward, and counts it for Block Refusing Reward.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 140)
        public boolean rewardJellyGreenhouseSkin = false;

        @Expose
        @ConfigOption(name = "Coins per Brass", desc = "The price to use for the options below. Requires at least one of them to be on.")
        @ConfigEditorSlider(minValue = 1f, maxValue = 50_000f, minStep = 250f)
        public int coinsPerCopperPrice = 6_000;

        @Expose
        @ConfigOption(name = "Block Refusing Brass", desc = "Prevent refusing visitors with a coins per brass lower than the set value.")
        @ConfigEditorBoolean
        public boolean preventRefusingCopper = false;

        @Expose
        @ConfigOption(name = "Block Accepting Brass", desc = "Prevent accepting visitors with a coins per brass higher than the set value.")
        @ConfigEditorBoolean
        public boolean preventAcceptingCopper = false;

        @Expose
        @ConfigOption(name = "Acceptable Coin Loss", desc = "The price to use for the options below. Requires one of them to be on. The options above take precedence.")
        @ConfigEditorSlider(minValue = 1f, maxValue = 500_000f, minStep = 1_000f)
        public int coinsLossThreshold = 150_000;

        @Expose
        @ConfigOption(name = "Block Refusing Low Loss", desc = "Prevent refusing a visitor with a net loss lower than the set value.")
        @ConfigEditorBoolean
        public boolean preventRefusingLowLoss = false;

        @Expose
        @ConfigOption(name = "Block Accepting High Loss", desc = "Prevent accepting a visitor with a net loss higher than the set value.")
        @ConfigEditorBoolean
        public boolean preventAcceptingHighLoss = false;

        @Expose
        @ConfigOption(name = "Block Refusing New Visitors", desc = "Prevents refusing a visitor you have never completed an offer with.")
        @ConfigEditorBoolean
        public boolean preventRefusingNew = false;

        @Expose
        @ConfigOption(name = "Transparency", desc = "How opaque the dark cover on a blocked button is, from 0 (none) to 255 (solid).")
        @ConfigEditorSlider(minValue = 0f, maxValue = 255f, minStep = 5f)
        public int transparency = 180;

        @Expose
        @ConfigOption(name = "Outline", desc = "Add a red or green line around the better offer button while one is blocked.")
        @ConfigEditorBoolean
        public boolean optionOutline = true;
    }

    /**
     * Garden > Garden Plots Widget: the map of the plots as a box of the HUD editor.
     *
     * Origin of the idea: Skyblocker (LGPL-3.0, {@code GardenPlotsWidget}, settings {@code farming.plotsWidget}). There the map is to the right of the inventory; here
     * it is a box that you place in the HUD editor - with "Inventory only" (the choice per box in the HUD editor) it is only shown while the inventory is open, as with Skyblocker.
     */
    public static class GardenPlotsCategory {

        @ConfigOption(name = "Garden Plots Widget", desc = "Map of the 5 x 5 garden plots with your icons. Pest plots get a red frame; click a plot to teleport (/plottp). Needs Hypixel's Pests widget. Idea from Skyblocker.")
        @ConfigEditorInfoText
        public transient String about = "";

        @Expose
        @ConfigOption(name = "Enable Garden Plots Widget", desc = "Shows the plot map in the garden and lets you teleport with a click.")
        @ConfigEditorBoolean
        public boolean enabled = false;

        @Expose
        @ConfigOption(name = "Close Inventory on Teleport", desc = "Whether your inventory should automatically close when teleporting to a plot using the map.")
        @ConfigEditorBoolean
        public boolean closeScreenOnPlotClick = false;

        /**
         * The icons of the plots as they last appeared in the Configure Plots window: the item's identifier per plot (index 0 = barn, 1 to 24 the plots), or null
         * where none is known. Not a settings field - the mod fills it when you open the window ({@link com.shokiteufel.shokimod.garden.PlotIcons}).
         */
        @Expose
        public String[] icons = new String[25];

        // Position of the box, set via /shoki hud
        @Expose
        public float hudX = 0.80f;
        @Expose
        public float hudY = 0.35f;
        @Expose
        public float hudScale = 1.0f;
        @Expose
        public float hudAlpha = HUD_BACKGROUND;
    }

    /**
     * The deployables: Power Orb, Flare, Umberella, lantern, Totem of Corruption, Black Hole.
     *
     * You are told when one of your own expires - read from the chat line that Hypixel
     * then writes (see DeployableReminder). Which kinds is set here.
     */
    public static class DeployablesCategory {

        @ConfigOption(name = "Deployables", desc = "Warns when one of your own deployables runs out. Pick below which kinds you want to hear about.")
        @ConfigEditorInfoText
        public transient String about = "";

        @Expose
        @ConfigOption(name = "Deployable alert", desc = "Warns when a deployable of yours runs out. Off: nothing below does anything.")
        @ConfigEditorBoolean
        public boolean enabled = false;

        @ConfigOption(name = "Which deployables", desc = "Pick the kinds that warn you.")
        @ConfigEditorAccordion(id = 56)
        public transient boolean kindsFolder = false;

        @Expose
        @ConfigOption(name = "Power Orbs", desc = "Radiant, Mana Flux, Overflux and Plasmaflux.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 56)
        public boolean powerOrbs = true;

        @Expose
        @ConfigOption(name = "Flares", desc = "Warning, Alert and SOS Flare. Also when one vanishes because you moved too far away.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 56)
        public boolean flares = true;

        @Expose
        @ConfigOption(name = "Lanterns", desc = "Dwarven, Mithril, Titanium and Glacite Lantern, and the Will-o'-wisp.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 56)
        public boolean lanterns = true;

        @Expose
        @ConfigOption(name = "Totem of Corruption", desc = "The totem from fishing.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 56)
        public boolean totem = true;

        @Expose
        @ConfigOption(name = "Black Hole", desc = "The Black Hole.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 56)
        public boolean blackHole = true;

        @Expose
        @ConfigOption(name = "Warn before it ends", desc = "Seconds before a deployable ends that the warning comes. Only for ones in range that you can see. 0: only after it ran out.")
        @ConfigEditorSlider(minValue = 0f, maxValue = 60f, minStep = 1f)
        public int warnSeconds = 10;

        @Expose
        @ConfigOption(name = "Only my own", desc = "Early warning only for deployables you put down yourself, not for those of others nearby. Off: warns about every deployable in range.")
        @ConfigEditorBoolean
        public boolean ownOnly = true;

        @ConfigOption(name = "Banner and chat", desc = "The banner, the chat line, and hiding the line Hypixel writes itself.")
        @ConfigEditorAccordion(id = 57)
        public transient boolean bannerFolder = false;

        @Expose
        @ConfigOption(name = "Banner", desc = "Large text across the screen. Its design is picked in Alerts > Banner > Sandbox.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 57)
        public boolean banner = true;

        /** The design of the banner - it is chosen in the sandbox ("Use for" list), not here */
        @Expose
        public String bannerDesign = BannerDesign.ALERT_BAND;

        @Expose
        @ConfigOption(name = "Chat line", desc = "Writes a line into your chat. Hypixel already writes its own red one, so this is off by default.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 57)
        public boolean chatLine = false;

        @Expose
        @ConfigOption(name = "Hide Hypixel's line", desc = "Hides the red \"... despawned.\" line Hypixel writes when one of these runs out. Works with the alert switched off, too. Off by default.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 57)
        public boolean hideLine = false;

        @ConfigOption(name = "Sound", desc = "The sound with the warning, and your own file for it.")
        @ConfigEditorAccordion(id = 58)
        public transient boolean soundFolder = false;

        @Expose
        @ConfigOption(name = "Deployable sound", desc = "Plays a sound with the warning, at the alert volume. Off: the warning stays silent.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 58)
        public boolean sound = true;

        @ConfigOption(name = "Deployable sound file", desc = "Your own file from config/shokimod/sounds. Empty (No sound) plays the standard ping.")
        @ConfigEditorButton(buttonText = "Pick")
        @ConfigAccordionId(id = 58)
        public transient Runnable openSound = () -> {
        };

        @Expose
        public String soundFile = "";

        @ConfigOption(name = "Test deployable warning", desc = "Shows the warning once so you can see and hear what you set. Ignores the kinds above.")
        @ConfigEditorButton(buttonText = "Test")
        public transient Runnable test = () -> {
        };

        @Expose
        @Category(name = "Time panel", desc = "Time left on your deployables, or on all the ones near you.")
        public DeployableHudCategory hud = new DeployableHudCategory();

        @Expose
        @Category(name = "Umberella", desc = "Umberella (trophy fishing only): own switch, banner and sound.")
        public UmberellaCategory umberellaAlert = new UmberellaCategory();

        @Expose
        @Category(name = "Other endings", desc = "A deployable replaced by a new one, or a flare left behind.")
        public DeployableEndingsCategory endings = new DeployableEndingsCategory();

        /**
         * Up to 1.15.17 the Umberella was a checkbox in the main tab. The value is carried over once into its own
         * tab (see load) and is null afterwards - then it is no longer written.
         */
        @Expose
        public Boolean umberella = null;
    }

    /** Where the line of the pest marking in the Garden goes */
    public enum PestLineMode {
        NEAREST("Nearest pest"),
        ALL("All pests");

        private final String label;

        PestLineMode(String label) {
            this.label = label;
        }

        @Override
        public String toString() {
            return label;
        }
    }

    /** Which deployables the timer box shows */
    public enum DeployableHudMode {
        OWN("Only my own"),
        NEARBY("All nearby");

        private final String label;

        DeployableHudMode(String label) {
            this.label = label;
        }

        @Override
        public String toString() {
            return label;
        }
    }

    /** How the range of a deployable is drawn */
    public enum RingShape {
        SPHERE("Sphere"),
        RING("Flat ring");

        private final String label;

        RingShape(String label) {
            this.label = label;
        }

        @Override
        public String toString() {
            return label;
        }
    }

    /**
     * The deployables' timer box: how long your own - or all nearby - still last. The time counts down evenly
     * (see DeployableTimers), not in the jumps in which Hypixel changes the stand's name.
     */
    public static class DeployableHudCategory {

        @ConfigOption(name = "Deployable timers", desc = "A panel with the time left on your deployables, or on all near you, counting down smoothly. Move it with /shoki hud. SkyBlock only.")
        @ConfigEditorInfoText
        public transient String about = "";

        @Expose
        @ConfigOption(name = "Show panel", desc = "Shows the time panel while there is a deployable to list. In /shoki hud it always shows two example lines.")
        @ConfigEditorBoolean
        public boolean enabled = false;

        @Expose
        @ConfigOption(name = "Which", desc = "Only my own: the ones you put down yourself. All nearby: every deployable in range, yours in gold, the others in grey.")
        @ConfigEditorDropdown
        public DeployableHudMode mode = DeployableHudMode.OWN;

        @Expose
        @ConfigOption(name = "Only in range", desc = "Lists a deployable only while you are in reach: lantern and Umberella 30 blocks, flare 40, Black Hole 20, Power Orb 18 (Plasmaflux 20).")
        @ConfigEditorBoolean
        public boolean onlyInRange = true;

        @Expose
        @ConfigOption(name = "Range", desc = "For \"All nearby\": how far away a deployable may be, in blocks.")
        @ConfigEditorSlider(minValue = 10f, maxValue = 100f, minStep = 5f)
        public int nearbyRange = 40;

        @Expose
        @ConfigOption(name = "Rows", desc = "How many deployables the panel lists, the one that ends first on top.")
        @ConfigEditorSlider(minValue = 1f, maxValue = 10f, minStep = 1f)
        public int maxRows = 6;

        @Expose
        @ConfigOption(name = "Tenths of a second", desc = "Under a minute the time shows tenths (27.4s) and counts down smoothly. Off shows whole seconds (28s).")
        @ConfigEditorBoolean
        public boolean tenths = true;

        @ConfigOption(name = "Range ring", desc = "A sphere or ring that shows how far a deployable reaches.")
        @ConfigEditorAccordion(id = 99)
        public transient boolean ringFolder = false;

        @Expose
        @ConfigOption(name = "Show range ring", desc = "Draws the reach of a deployable around it, as a sphere or a flat ring. Follows Which above. Works without the time panel.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 99)
        public boolean rangeRing = false;

        @Expose
        @ConfigOption(name = "Shape", desc = "Sphere: a ball around the deployable with its reach as the radius. Flat ring: only the circle, at the height of the deployable.")
        @ConfigEditorDropdown
        @ConfigAccordionId(id = 99)
        public RingShape ringShape = RingShape.SPHERE;

        @Expose
        @ConfigOption(name = "Filled", desc = "Sphere only: also tints the ball when you look at it from outside. From inside you see only the rim. Off: only the rim.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 99)
        public boolean ringFilled = false;

        @Expose
        @ConfigOption(name = "Ring colour", desc = "Colour while you are within reach. The opacity is set below; the picker's own opacity slider changes nothing here.")
        @ConfigEditorColour
        @ConfigAccordionId(id = 99)
        public String ringColour = ColourText.ofRgb(0x55FF55);

        @Expose
        @ConfigOption(name = "Colour out of reach", desc = "Colour while you are outside the reach, so you see at a glance whether it reaches you. Same colour as above: no change.")
        @ConfigEditorColour
        @ConfigAccordionId(id = 99)
        public String ringColourOutside = ColourText.ofRgb(0xFFFFFF);

        @Expose
        @ConfigOption(name = "Ring opacity", desc = "How solid the ring is, in percent. The rings of other players' deployables are drawn at half of it.")
        @ConfigEditorSlider(minValue = 10f, maxValue = 100f, minStep = 5f)
        @ConfigAccordionId(id = 99)
        public int ringOpacity = 80;

        @Expose
        @ConfigOption(name = "Ring through walls", desc = "Draws the sphere or ring through blocks and walls, so the whole shape shows. Off: what lies behind terrain is hidden.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 99)
        public boolean ringThroughWalls = true;

        @Expose
        public float hudX = 0.02f;
        @Expose
        public float hudY = 0.22f;
        @Expose
        public float hudScale = 1.0f;
        @Expose
        public float hudAlpha = HUD_BACKGROUND;
    }

    /** The Umberella: only for Trophy Fishing, hence a tab of its own */
    public static class UmberellaCategory {

        @ConfigOption(name = "Umberella", desc = "Warns when your Umberella runs out. Own switch: it needs no Deployable alert in the main tab.")
        @ConfigEditorInfoText
        public transient String about = "";

        @Expose
        @ConfigOption(name = "Umberella alert", desc = "Warns when your Umberella runs out.")
        @ConfigEditorBoolean
        public boolean alert = false;

        @Expose
        @ConfigOption(name = "Warn before it ends", desc = "Seconds before the Umberella ends that the warning comes. Only works while you can see it. 0: only after it ran out.")
        @ConfigEditorSlider(minValue = 0f, maxValue = 60f, minStep = 1f)
        public int warnSeconds = 10;

        @ConfigOption(name = "Banner and chat", desc = "The banner, the chat line, and hiding the line Hypixel writes itself.")
        @ConfigEditorAccordion(id = 59)
        public transient boolean bannerFolder = false;

        @Expose
        @ConfigOption(name = "Banner", desc = "Large text across the screen. Its design is picked in Alerts > Banner > Sandbox.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 59)
        public boolean banner = true;

        /** The design of the banner - it is chosen in the sandbox ("Use for" list), not here */
        @Expose
        public String bannerDesign = BannerDesign.ALERT_BAND;

        @Expose
        @ConfigOption(name = "Chat line", desc = "Writes a line into your chat. Hypixel already writes its own red one, so this is off by default.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 59)
        public boolean chatLine = false;

        @Expose
        @ConfigOption(name = "Hide Hypixel's line", desc = "Hides the red \"Your Umberella despawned.\" line. Works with the alert switched off, too. Off by default.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 59)
        public boolean hideLine = false;

        @ConfigOption(name = "Sound", desc = "The sound with the warning, and your own file for it.")
        @ConfigEditorAccordion(id = 60)
        public transient boolean soundFolder = false;

        @Expose
        @ConfigOption(name = "Umberella sound", desc = "Plays a sound with the warning, at the alert volume. Off: the warning stays silent.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 60)
        public boolean sound = true;

        @ConfigOption(name = "Umberella sound file", desc = "Your own file from config/shokimod/sounds. Empty (No sound) plays the standard ping.")
        @ConfigEditorButton(buttonText = "Pick")
        @ConfigAccordionId(id = 60)
        public transient Runnable openSound = () -> {
        };

        @Expose
        public String soundFile = "";

        @ConfigOption(name = "Test Umberella warning", desc = "Shows the warning once so you can see and hear what you set.")
        @ConfigEditorButton(buttonText = "Test")
        public transient Runnable test = () -> {
        };
    }

    /**
     * The other ways a deployable ends: replaced by a new one, or the flare was left behind.
     *
     * When the map changes there is never a message - then everything you placed is left behind.
     */
    public static class DeployableEndingsCategory {

        @ConfigOption(name = "Other endings", desc = "Alerts when a new deployable replaces yours, or a flare is left behind. Each has its own switch. Changing the map never alerts.")
        @ConfigEditorInfoText
        public transient String about = "";

        @Expose
        @ConfigOption(name = "Flare too far away", desc = "Warns when a flare vanishes because you moved too far from it.")
        @ConfigEditorBoolean
        public boolean farAwayAlert = true;

        @Expose
        @ConfigOption(name = "Replaced by a new one", desc = "Warns when a deployable is removed because you put a new one down. Off by default - you did that yourself.")
        @ConfigEditorBoolean
        public boolean replacedAlert = false;

        @ConfigOption(name = "Banner and chat", desc = "The banner, the chat line, and hiding the lines Hypixel writes itself.")
        @ConfigEditorAccordion(id = 61)
        public transient boolean bannerFolder = false;

        @Expose
        @ConfigOption(name = "Banner", desc = "Large text across the screen. Its design is picked in Alerts > Banner > Sandbox.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 61)
        public boolean banner = true;

        /** The design of the banner - it is chosen in the sandbox ("Use for" list), not here */
        @Expose
        public String bannerDesign = BannerDesign.ALERT_BAND;

        @Expose
        @ConfigOption(name = "Chat line", desc = "Writes a line into your chat. Hypixel already writes its own one, so this is off by default.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 61)
        public boolean chatLine = false;

        @Expose
        @ConfigOption(name = "Hide Hypixel's lines", desc = "Hides both Hypixel lines: the one about a removed deployable and the one about a flare that disappeared. Works with the alerts off, too.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 61)
        public boolean hideLines = false;

        @ConfigOption(name = "Sound", desc = "The sound with the warning, and your own file for it.")
        @ConfigEditorAccordion(id = 62)
        public transient boolean soundFolder = false;

        @Expose
        @ConfigOption(name = "Endings sound", desc = "Plays a sound with the warning, at the alert volume. Off: the warning stays silent.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 62)
        public boolean sound = true;

        @ConfigOption(name = "Endings sound file", desc = "Your own file from config/shokimod/sounds. Empty (No sound) plays the standard ping.")
        @ConfigEditorButton(buttonText = "Pick")
        @ConfigAccordionId(id = 62)
        public transient Runnable openSound = () -> {
        };

        @Expose
        public String soundFile = "";

        @ConfigOption(name = "Test flare warning", desc = "Shows the warning once with a flare that was too far away, so you can see and hear what you set.")
        @ConfigEditorButton(buttonText = "Test")
        public transient Runnable test = () -> {
        };
    }

    /**
     * The counter for sea creatures: catches, Double Hooks (DH) and cocoons (CC).
     *
     * Borrowed from Feesh (Apache 2.0). Whatever is in the selection gets a line
     * of its own; everything else is added up under "Others".
     */
    public enum SeaView {
        TOTAL("Total"),
        SESSION("Session");

        private final String label;

        SeaView(String label) {
            this.label = label;
        }

        @Override
        public String toString() {
            return label;
        }
    }

    public static class SeaTrackerCategory {

        @ConfigOption(name = "Sea creature tracker", desc = "Counts what you catch: total, Double Hooks (DH) and Bloodshot cocoons (BS). Picked creatures get their own line, the rest is Others.")
        @ConfigEditorInfoText
        public transient String about = "";

        @Expose
        @ConfigOption(name = "Enabled", desc = "Count your sea creature catches. Off means nothing is counted.")
        @ConfigEditorBoolean
        public boolean enabled = false;

        @Expose
        @ConfigOption(name = "Show panel", desc = "The tracker panel on screen. Move it with /shoki hud.")
        @ConfigEditorBoolean
        public boolean showHud = true;

        @Expose
        @ConfigOption(name = "View", desc = "Total: everything since the last reset. Session: this game session, with fishing time and SC/h. Reset clears the selected view.")
        @ConfigEditorDropdown
        public SeaView view = SeaView.TOTAL;

        @Expose
        @ConfigOption(name = "Pause after", desc = "Seconds without a catch before the session timer pauses; the idle time is taken off. Set it above your usual gap between catches.")
        @ConfigEditorSlider(minValue = 10f, maxValue = 60f, minStep = 5f)
        public int pauseAfterSeconds = 30;

        @Expose
        @ConfigOption(name = "Answer HPH?", desc = "Answers 'HPH?' in party chat with your hooks per hour this session. Needs the tracker on and a few minutes of fishing.")
        @ConfigEditorBoolean
        public boolean answerHph = true;

        @ConfigOption(name = "What is counted", desc = "Which catches count, and which creatures.")
        @ConfigEditorAccordion(id = 63)
        public transient boolean countedFolder = false;

        @Expose
        @ConfigOption(name = "Only this area", desc = "Shows only the creatures you can catch in your current area. Events and hotspots count everywhere. Off shows everything caught.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 63)
        public boolean onlyThisArea = true;

        @Expose
        @ConfigOption(name = "Show Double Hooks", desc = "Adds a DH column: the Double Hooks of each creature and how often it came as one.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 63)
        public boolean showDoubleHooks = true;

        @Expose
        @ConfigOption(name = "Show Blood Shot", desc = "Adds BS, the number of creatures your Bloodshot reforge cocooned, under the total.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 63)
        public boolean showBloodShot = true;

        @Expose
        @ConfigOption(name = "Show Others", desc = "A last line that adds up every creature without a line of its own.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 63)
        public boolean showOthers = true;

        @ConfigOption(name = "Pick creatures", desc = "Which creatures get their own line. The rare ones are picked from the start; everything else counts under Others.")
        @ConfigEditorButton(buttonText = "Open")
        @ConfigAccordionId(id = 63)
        public transient Runnable openPicker = () -> {
        };

        @ConfigOption(name = "Reset", desc = "Sets every count back to zero.")
        @ConfigEditorButton(buttonText = "Reset")
        public transient Runnable resetTracker = () -> {
        };

        /** Which creatures have a line of their own; without an entry: the rare ones do */
        @Expose
        public Map<String, Boolean> mobs = new HashMap<>();

        /** The count per creature */
        @Expose
        public Map<String, com.shokiteufel.shokimod.handler.SeaCreatureTracker.Count> counts = new HashMap<>();

        /** The count per area and creature - what the Total view shows when "Total per area" is on */
        @Expose
        public Map<String, Map<String, com.shokiteufel.shokimod.handler.SeaCreatureTracker.Count>> areaCounts = new HashMap<>();

        @Expose
        @ConfigOption(name = "Hide when not fishing", desc = "Shows the panel only while you can fish here and had a rod in water or lava in the last 5 minutes. Windows always show it. Idea from Feesh.")
        @ConfigEditorBoolean
        public boolean hideWhenIdle = true;

        @Expose
        @ConfigOption(name = "Total per area", desc = "Total view shows only the area you are in; each area keeps its own numbers. Reset clears only that area. Off shows older catches, too.")
        @ConfigEditorBoolean
        public boolean perArea = true;

        @Expose
        public float hudX = 0.02f;
        @Expose
        public float hudY = 0.55f;
        @Expose
        public float hudScale = 1.0f;
        @Expose
        public float hudAlpha = HUD_BACKGROUND;
    }

    /**
     * The warning against freezing to death: in the icy areas (Glacite Tunnels, Mineshaft) the cold rises, at
     * 100 you die. You are warned once when it reaches the threshold - 90 by default. Like the other
     * warnings, off by default.
     */
    /** Mining > Reminder: clickable chat lines. So far one: the drill that is running out of fuel */
    public static class MiningReminderCategory {

        @Expose
        @ConfigOption(name = "Drill fuel", desc = "When a drill reports its fuel, adds a clickable [Refuel: 5 Oil Barrels] line. A click runs /gfs OIL_BARREL, then /call jotraeline.")
        @ConfigEditorBoolean
        public boolean drillRefuel = false;

        /** Jungle Skip was here in 2.16.17 and 2.16.18; it lives under Mining > Nucleus runs since 2.16.19 and is moved there on loading */
        @Expose
        public Boolean jungleSkip = null;
    }

    /** Mining > Nucleus runs: help for the runs through the Crystal Hollows (the user's sorting, 18 December) */
    public static class NucleusRunsCategory {

        @Expose
        @ConfigOption(name = "Run time", desc = "Writes how long a Nucleus run took, from one loot bundle to the next, with best time and rank. Over 10 minutes is not shown. /shoki topnucleusrun: top 3.")
        @ConfigEditorBoolean
        public boolean runTime = false;

        /** The fastest runs in milliseconds, ascending; at most 25 (see NucleusRunTime) */
        @Expose
        public List<Long> runTimes = new ArrayList<>();

        @Expose
        @ConfigOption(name = "Jungle Skip", desc = "At the Jungle Temple gate, once per lobby: a [Calculate Jungle Skip] line. A click writes the three skip points to chat and marks them as waypoints until you leave the lobby.")
        @ConfigEditorBoolean
        public boolean jungleSkip = false;
    }

    public static class ColdAlertCategory {

        @ConfigOption(name = "Cold alert", desc = "Warns when your cold nears freezing: banner, sound, optionally a chat line. At 100 you freeze to death; a campfire resets it. SkyBlock only.")
        @ConfigEditorInfoText
        public transient String about = "";

        @Expose
        @ConfigOption(name = "Enabled", desc = "Warn when your cold reaches the value below.")
        @ConfigEditorBoolean
        public boolean enabled = false;

        @Expose
        @ConfigOption(name = "Alert at", desc = "The cold value that sets off the warning. 90 leaves ten points, about as long as it takes to reach a campfire.")
        @ConfigEditorSlider(minValue = 10f, maxValue = 99f, minStep = 1f)
        public int atCold = 90;

        @ConfigOption(name = "Banner and chat", desc = "The big title in the middle of the screen and the chat line.")
        @ConfigEditorAccordion(id = 96)
        public transient boolean bannerFolder = false;

        @Expose
        @ConfigOption(name = "Banner", desc = "The big title in the middle of the screen. The design is picked in Alerts > Banner > Sandbox.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 96)
        public boolean banner = true;

        /** The design of the banner - chosen in the sandbox ("Use for" list) */
        @Expose
        public String bannerDesign = BannerDesign.ALERT_BAND;

        @Expose
        @ConfigOption(name = "Chat line", desc = "Also writes \"Your cold is at 90 - warm up at a campfire!\" into your chat.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 96)
        public boolean chatLine = false;

        @ConfigOption(name = "Sound", desc = "The sound with the warning, and your own file for it.")
        @ConfigEditorAccordion(id = 97)
        public transient boolean soundFolder = false;

        @Expose
        @ConfigOption(name = "Sound", desc = "Plays a sound with the warning.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 97)
        public boolean sound = true;

        @ConfigOption(name = "Sound file", desc = "Your own file from config/shokimod/sounds. Leave empty for the sound the game plays when you freeze.")
        @ConfigEditorButton(buttonText = "Pick")
        @ConfigAccordionId(id = 97)
        public transient Runnable openSound = () -> {
        };

        @Expose
        public String soundFile = "";

        @ConfigOption(name = "Test", desc = "Shows the warning once, so you can see and hear what you set.")
        @ConfigEditorButton(buttonText = "Test")
        public transient Runnable test = () -> {
        };
    }

    /**
     * The warning against drowning.
     *
     * From Feesh (Apache 2.0): "Alert when out of air soon" - a title and a sound when air is running low, in
     * Moonglade Marsh and in Torrhus Canyon. On by default, as there; the threshold (15 percent) is fixed.
     */
    public static class OutOfAirCategory {

        @ConfigOption(name = "Out of air", desc = "Shows a title and plays a sound when you are low on air. For Moonglade Marsh and Torrhus Canyon. Warns once at 15 percent air. Idea from Feesh.")
        @ConfigEditorInfoText
        public transient String about = "";

        @Expose
        @ConfigOption(name = "Enabled", desc = "Warn when you are low on air. On from the start, as in Feesh.")
        @ConfigEditorBoolean
        public boolean enabled = true;

        @ConfigOption(name = "Banner and chat", desc = "The big title in the middle of the screen and the chat line.")
        @ConfigEditorAccordion(id = 52)
        public transient boolean bannerFolder = false;

        @Expose
        @ConfigOption(name = "Banner", desc = "The big title in the middle of the screen.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 52)
        public boolean banner = true;

        @Expose
        @ConfigOption(name = "Banner design", desc = "Name of the banner design. Feesh uses the game's own title - that is the design \"Feesh\". Build your own in Alerts > Banner > Sandbox.")
        @ConfigEditorText
        @ConfigAccordionId(id = 52)
        public String bannerDesign = "Feesh";

        @Expose
        @ConfigOption(name = "Chat line", desc = "Writes \"You are almost out of air!\" into your chat, as Feesh does.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 52)
        public boolean chatLine = true;

        @ConfigOption(name = "Sound", desc = "The sound with the warning, and your own file for it.")
        @ConfigEditorAccordion(id = 53)
        public transient boolean soundFolder = false;

        @Expose
        @ConfigOption(name = "Sound", desc = "Plays a sound with the warning.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 53)
        public boolean sound = true;

        @ConfigOption(name = "Sound file", desc = "Your own file from config/shokimod/sounds. Leave empty for the drowning sound Feesh plays.")
        @ConfigEditorButton(buttonText = "Pick")
        @ConfigAccordionId(id = 53)
        public transient Runnable openSound = () -> {
        };

        @Expose
        public String soundFile = "";

        @ConfigOption(name = "Test", desc = "Shows the warning once, so you can see and hear what you set.")
        @ConfigEditorButton(buttonText = "Test")
        public transient Runnable test = () -> {
        };
    }

    /**
     * Mute two sounds: the Jade Dragon in its cave and the gifts of the Reindrake.
     *
     * From Feesh (Apache 2.0): there the switches are called "Mute Jade Dragon" and "Mute Reindrake gifts", both off.
     */
    public static class MuteCategory {

        @ConfigOption(name = "Mute", desc = "Silences two sounds that get in the way while fishing. The Sound Controller mod may override this. Idea from Feesh.")
        @ConfigEditorInfoText
        public transient String about = "";

        @Expose
        @ConfigOption(name = "Mute Jade Dragon", desc = "Mutes the Jade Dragon's sounds in its cave: Dragon's Lair and Murkwater Depths in the Moonglade Marsh. Sound Controller may override it.")
        @ConfigEditorBoolean
        public boolean jadeDragon = false;

        @Expose
        @ConfigOption(name = "Mute Reindrake gifts", desc = "Mutes the loud totem sound when you pick up Reindrake gifts in Jerry's Workshop. A real Totem of Undying stays audible.")
        @ConfigEditorBoolean
        public boolean reindrakeGifts = false;
    }

    /**
     * The fishing hooks of other players.
     *
     * From Feesh (Apache 2.0): "Hide other players' fishing hooks" - a hook whose owner is not yourself is not drawn
     * (including the line). Off by default, as there.
     */
    public static class HooksCategory {

        @ConfigOption(name = "Hooks", desc = "Ported from Feesh. Only the drawing changes: the other players' hooks are still there, and they still see yours.")
        @ConfigEditorInfoText
        public transient String about = "";

        @Expose
        @ConfigOption(name = "Hide other players' fishing hooks", desc = "Hides other players' bobbers and fishing lines, so you see only your own hook. Works in SkyBlock except where nobody fishes.")
        @ConfigEditorBoolean
        public boolean hideOthers = false;
    }

    /** How a book is colored: not at all, red (get rid of it) or green (good, highlight) */
    public enum BookMark {
        NEUTRAL("Neutral"),
        RED("Red"),
        GREEN("Green");

        private final String label;

        BookMark(String label) {
            this.label = label;
        }

        @Override
        public String toString() {
            return label;
        }
    }

    /**
     * The books that flood the inventory while fishing.
     *
     * From Feesh (Apache 2.0): slots with books you want to get rid of get a red background.
     * Feesh uses a text field with names for this; here it is a list with three states per book: neutral,
     * red, green - with green you highlight the good ones.
     */
    public static class TrashBooksCategory {

        @ConfigOption(name = "Trash books", desc = "Colours enchanted books in your inventory: red for ones to get rid of, green for good ones. You pick the colour per book from a list. Idea from Feesh.")
        @ConfigEditorInfoText
        public transient String about = "";

        @Expose
        @ConfigOption(name = "Enabled", desc = "Mark the books. Off means nothing is read and nothing is drawn.")
        @ConfigEditorBoolean
        public boolean enabled = false;

        @ConfigOption(name = "Pick books", desc = "Red and Green buttons for every book seen in your inventory, plus a field to add one. Levels count apart: Corruption I is not V.")
        @ConfigEditorButton(buttonText = "Open")
        public transient Runnable openPicker = () -> {
        };

        /**
         * Name -> color. A book is added when it is in the inventory for the first time - always neutral;
         * without an entry it is neutral too.
         */
        @Expose
        public Map<String, BookMark> marks = new HashMap<>();

        /**
         * Up to 1.16.6: name -> checked. On loading it is carried over into {@link #marks} (checked becomes red, the
         * rest neutral) and then drops out of the file, because an empty field is not written.
         */
        @Expose
        public Map<String, Boolean> books = null;
    }

    /** How the list of creatures with HP is ordered */
    public enum SeaHpSort {
        LOWEST_HP("Lowest HP first"),
        HIGHEST_RARITY("Highest rarity first");

        private final String label;

        SeaHpSort(String label) {
            this.label = label;
        }

        @Override
        public String toString() {
            return label;
        }
    }

    /**
     * The HP of nearby sea creatures.
     *
     * From Feesh (Apache 2.0): a list with name and health for as long as you are within the loot share
     * range. Which creatures appear in it is set in /shoki seacreatures.
     */
    public static class SeaHpCategory {

        @ConfigOption(name = "Sea creature HP", desc = "Shows the HP of the sea creatures you share loot with, within 30 blocks. Pick which ones in /shoki seacreatures, column HP. Idea from Feesh.")
        @ConfigEditorInfoText
        public transient String about = "";

        @Expose
        @ConfigOption(name = "Enabled", desc = "Show the list. Off means nothing is read.")
        @ConfigEditorBoolean
        public boolean enabled = false;

        @Expose
        @ConfigOption(name = "Rows", desc = "The most rows the list shows, to keep it from growing across the screen. Of the creatures nearby the first ones in the order below stay.")
        @ConfigEditorSlider(minValue = 1f, maxValue = 20f, minStep = 1f)
        public int maxRows = 7;

        @Expose
        @ConfigOption(name = "Order", desc = "Lowest HP first: the one that dies first on top. Highest rarity first: Mythic on top, same rarity by lowest HP.")
        @ConfigEditorDropdown
        public SeaHpSort sort = SeaHpSort.LOWEST_HP;

        @Expose
        @ConfigOption(name = "Rarity colours", desc = "Colours each name by rarity: common white, uncommon green, rare blue, epic purple, legendary gold, mythic pink. Off: name tag colours.")
        @ConfigEditorBoolean
        public boolean rarityColours = true;

        @ConfigOption(name = "Pick creatures", desc = "Which creatures show in the HP list. Feesh's picks are on from the start. Opens with /shoki seacreatures.")
        @ConfigEditorButton(buttonText = "Open")
        public transient Runnable openPicker = () -> {
        };

        /** Who is in the list. Without an entry, Feesh's default applies (see SeaCreatureHp) */
        @Expose
        public Map<String, Boolean> picks = new HashMap<>();

        @ConfigOption(name = "Sound", desc = "The sound when a creature shows up, and your own file for it.")
        @ConfigEditorAccordion(id = 64)
        public transient boolean soundFolder = false;

        @Expose
        @ConfigOption(name = "Sound", desc = "Plays a sound when a new creature joins the list - not when a Reindrake only comes back into view, as in Feesh.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 64)
        public boolean sound = false;

        @ConfigOption(name = "Sound file", desc = "Your own file from config/shokimod/sounds. Leave empty for the experience orb sound Feesh plays.")
        @ConfigEditorButton(buttonText = "Pick")
        @ConfigAccordionId(id = 64)
        public transient Runnable openSound = () -> {
        };

        @Expose
        public String soundFile = "";

        @ConfigOption(name = "Test", desc = "Plays the sound once.")
        @ConfigEditorButton(buttonText = "Test")
        public transient Runnable test = () -> {
        };

        @Expose
        public float hudX = 0.72f;
        @Expose
        public float hudY = 0.30f;
        @Expose
        public float hudScale = 1.0f;
        @Expose
        public float hudAlpha = HUD_BACKGROUND;
    }

    /**
     * The alert for rare sea creatures.
     *
     * The list of creatures and their catch messages comes from Feesh (Apache 2.0); the
     * popup is the same as for a rare drop.
     */
    public static class RareCatchCategory {

        @ConfigOption(name = "Rare catch", desc = "Announces when one of the rare sea creatures surfaces, like Water Hydra, Yeti, Reindrake or Grim Reaper.")
        @ConfigEditorInfoText
        public transient String about = "";

        @Expose
        @ConfigOption(name = "Enabled", desc = "Watch the chat for rare sea creatures.")
        @ConfigEditorBoolean
        public boolean enabled = false;

        @Expose
        @ConfigOption(name = "From your party", desc = "Also announces what your party reports; works with Feesh, SkyHanni and RFU. The list below decides which creatures count.")
        @ConfigEditorBoolean
        public boolean fromParty = true;

        @ConfigOption(name = "Pick creatures", desc = "Which of the ninety sea creatures say something, whether a party catch counts, and a sound for each one. Opens with /shoki seacreatures.")
        @ConfigEditorButton(buttonText = "Open")
        public transient Runnable openPicker = () -> {
        };

        /**
         * Which creatures report on a catch of your own.
         *
         * If a name is not in here, the default applies: the twenty-six
         * rare ones report, the others do not. This way a creature that
         * Hypixel adds later automatically gets the right setting - a list of all
         * ninety would be incomplete at the next addition.
         */
        @Expose
        public Map<String, Boolean> own = new HashMap<>();

        /** The same for catches from the group */
        @Expose
        public Map<String, Boolean> party = new HashMap<>();

        /** A sound of its own per creature - empty means: the general one from "Sound" */
        @Expose
        public Map<String, String> sounds = new HashMap<>();

        /**
         * Which catches are written into the group chat.
         *
         * Here the default is OFF, even for the rare ones: the other two
         * switches only change what is on your own screen; this one sends
         * something to other people. You only do that when you want to.
         */
        @Expose
        public Map<String, Boolean> share = new HashMap<>();

        @ConfigOption(name = "Banner and chat", desc = "The banner, its design and the chat line.")
        @ConfigEditorAccordion(id = 65)
        public transient boolean bannerFolder = false;

        @Expose
        @ConfigOption(name = "Banner", desc = "Large text across the screen, same as a rare drop.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 65)
        public boolean banner = true;

        @Expose
        @ConfigOption(name = "Banner design", desc = "Name of the banner design. Build one in Alerts > Banner > Sandbox. Empty uses 'Sea creature'.")
        @ConfigEditorText
        @ConfigAccordionId(id = 65)
        public String bannerDesign = "";

        @Expose
        @ConfigOption(name = "Chat line", desc = "Writes the creature into your chat.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 65)
        public boolean chatLine = true;

        @ConfigOption(name = "Sound", desc = "Your own file from config/shokimod/sounds. Leave empty for silence.")
        @ConfigEditorButton(buttonText = "Pick")
        public transient Runnable openSound = () -> {
        };

        @Expose
        public String sound = "";

        @ConfigOption(name = "Test", desc = "Fires the alert once with a Yeti, so you can see and hear what you set.")
        @ConfigEditorButton(buttonText = "Test")
        public transient Runnable test = () -> {
        };
    }

    /**
     * Rare sea creatures that appear nearby - read from the mobs around you, not from chat.
     *
     * The alert in the "Rare catch" tab relies on the messages in chat: it reports what you or the group have caught. This one
     * looks at the name tags of the nearby mobs - like the HP display - and also reports what someone else pulled up who writes nothing
     * into the group chat. In addition the mob gets a box that is also visible through walls, but only nearby.
     */
    public static class NearbyRareCategory {

        @ConfigOption(name = "Nearby rare", desc = "Announces a rare creature once when it comes into range and boxes it through walls. Pick which in /shoki seacreatures, column Near.")
        @ConfigEditorInfoText
        public transient String about = "";

        @Expose
        @ConfigOption(name = "Enabled", desc = "Look for rare sea creatures near you. Works in SkyBlock only. Off means nothing is scanned.")
        @ConfigEditorBoolean
        public boolean enabled = false;

        @Expose
        @ConfigOption(name = "Alert range", desc = "How close a creature has to be to be announced, in blocks. 30 is the range in which you share the loot.")
        @ConfigEditorSlider(minValue = 10f, maxValue = 48f, minStep = 1f)
        public int alertRange = 30;

        @ConfigOption(name = "Pick creatures", desc = "Which creatures count: the Near column of the creature list. Opens with /shoki seacreatures.")
        @ConfigEditorButton(buttonText = "Open")
        public transient Runnable openPicker = () -> {
        };

        /** Which creatures report and get a box. Without an entry: the rare ones do, the others do not */
        @Expose
        public Map<String, Boolean> picks = new HashMap<>();

        @ConfigOption(name = "Alert", desc = "How the announcement looks and sounds.")
        @ConfigEditorAccordion(id = 94)
        public transient boolean alertFolder = false;

        @Expose
        @ConfigOption(name = "Banner", desc = "Large text across the screen, in the design of Rare catch (Fishing > Rare catch > Banner design), with \"Nearby\" above the name.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 94)
        public boolean banner = true;

        @Expose
        @ConfigOption(name = "Chat line", desc = "Writes the creature and its distance into your chat.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 94)
        public boolean chatLine = true;

        @Expose
        @ConfigOption(name = "Sound", desc = "Plays the creature's sound (the note in /shoki seacreatures), or else the one under Fishing > Rare catch. Off keeps this alert silent.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 94)
        public boolean sound = true;

        @ConfigOption(name = "Hitbox", desc = "The box around the creature.")
        @ConfigEditorAccordion(id = 95)
        public transient boolean boxFolder = false;

        @Expose
        @ConfigOption(name = "Hitbox", desc = "Draws the creature's hit box in the colour of its rarity while it is within the range below.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 95)
        public boolean hitbox = true;

        @Expose
        @ConfigOption(name = "Hitbox range", desc = "How close a creature has to be for its box, in blocks. Kept small so you see what is next to you.")
        @ConfigEditorSlider(minValue = 5f, maxValue = 48f, minStep = 1f)
        @ConfigAccordionId(id = 95)
        public int hitboxRange = 20;

        @Expose
        @ConfigOption(name = "Through walls", desc = "Shows the box through blocks and walls. Off: it is hidden behind them like any other line.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 95)
        public boolean hitboxThroughWalls = true;

        @ConfigOption(name = "Test", desc = "Fires the alert once with a Yeti, so you can see and hear what you set. The box needs a real creature.")
        @ConfigEditorButton(buttonText = "Test")
        public transient Runnable test = () -> {
        };
    }

    /** The hotspot circle from SkyOcean (Modified MIT, meowdding), rebuilt with Minecraft's gizmos */
    public static class HotspotCategory {

        @Expose
        @ConfigOption(name = "Enabled", desc = "Track hotspots. Off means no scanning, no circles, no particle handling.")
        @ConfigEditorBoolean
        public boolean enabled = false;

        @ConfigOption(name = "Circle", desc = "How the circle on the hotspot looks.")
        @ConfigEditorAccordion(id = 66)
        public transient boolean circleFolder = false;

        @Expose
        @ConfigOption(name = "Circle surface", desc = "Fill the hotspot area on the water in the colour of its bonus.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 66)
        public boolean circleSurface = true;

        @Expose
        @ConfigOption(name = "Circle outline", desc = "Draw the rim of the hotspot.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 66)
        public boolean circleOutline = true;

        @Expose
        @ConfigOption(name = "Hide particles", desc = "Hide Hypixel's pink rim particles once the circle knows its size.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 66)
        public boolean hideParticles = true;

        @Expose
        @ConfigOption(name = "Surface opacity", desc = "Opacity of the filled area, in percent.")
        @ConfigEditorSlider(minValue = 0f, maxValue = 100f, minStep = 5f)
        @ConfigAccordionId(id = 66)
        public int surfaceAlpha = 50;

        @Expose
        @ConfigOption(name = "Outline opacity", desc = "Opacity of the rim, in percent.")
        @ConfigEditorSlider(minValue = 0f, maxValue = 100f, minStep = 5f)
        @ConfigAccordionId(id = 66)
        public int outlineAlpha = 100;

        @ConfigOption(name = "Warning", desc = "The warning when your hotspot despawns.")
        @ConfigEditorAccordion(id = 67)
        public transient boolean warningFolder = false;

        @Expose
        @ConfigOption(name = "Despawn warning", desc = "Chat line and banner when the hotspot you were fishing in disappears.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 67)
        public boolean warning = false;

        @Expose
        @ConfigOption(name = "Warning sound", desc = "A low note with the despawn warning, at the alert volume.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 67)
        public boolean warningSound = true;

        @Expose
        @ConfigOption(name = "Warning banner", desc = "Name of the banner design for the despawn warning. Pick it in Alerts > Banner > Sandbox, where a design can be ticked for each alert.")
        @ConfigEditorText
        @ConfigAccordionId(id = 67)
        public String warningDesign = "Classic band";

        @ConfigOption(name = "Sharing", desc = "Offering your hotspot to the party.")
        @ConfigEditorAccordion(id = 68)
        public transient boolean sharingFolder = false;

        @Expose
        @ConfigOption(name = "Share Hotspot", desc = "Offers a clickable chat message to share a Hotspot's location and perk to ALL or PARTY chat. Needs a rod in your hotbar, close to it. Idea from Feesh.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 68)
        public boolean offerShare = true;

        @Expose
        @ConfigOption(name = "Share sound", desc = "A short pling with the share offer, at the alert volume.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 68)
        public boolean shareSound = true;

        @Expose
        @ConfigOption(name = "Share key", desc = "Key to share the nearby hotspot to PARTY chat. Within 10 blocks, no rod needed. Works without Share Hotspot. Keyboard keys only.")
        @ConfigEditorKeybind(defaultKey = -1)
        @ConfigAccordionId(id = 68)
        public int shareKey = -1;

        /**
         * Is a keyboard key selected? MoulConfig stores "none" as -1 (GLFW_KEY_UNKNOWN) and the mouse buttons as
         * 0 to 7 ("Button 1" ...); the keyboard keys start at 32, the space bar. The key binding does not poll mouse buttons.
         */
        public boolean hasShareKey() {
            return shareKey >= 32;
        }

        @ConfigOption(name = "Share test", desc = "Shows the share offer once with your own position. The two buttons in the test line do nothing.")
        @ConfigEditorButton(buttonText = "Test")
        @ConfigAccordionId(id = 68)
        public transient Runnable shareTest = () -> {
        };
    }

    public static class GuildCategory {

        @ConfigOption(name = "Guild / Party", desc = "Guild events and party invites each live in their own sub tab on the left.")
        @ConfigEditorInfoText
        public transient String about = "";

        @Expose
        @Category(name = "Events", desc = "Live ranking of the running guild event, and a banner when one starts.")
        public GuildEventsCategory events = new GuildEventsCategory();

        @Expose
        @Category(name = "Party", desc = "Party invites by key or guild word, and a party panel with a right-click menu.")
        public PartyInvitesCategory party = new PartyInvitesCategory();
    }

    /**
     * Party invites (see PartyInvites): accept with one key, invite with one click.
     */
    public static class PartyInvitesCategory {

        @Expose
        @ConfigOption(name = "Accept key", desc = "Press this key to accept the waiting party invite, without opening the chat. An invite stays valid for 60 seconds. Keyboard keys only.")
        @ConfigEditorKeybind(defaultKey = -1)
        public int acceptKey = -1;

        /** Is a keyboard key selected? MoulConfig stores "none" as -1; the keyboard keys start at 32, the space bar */
        public boolean hasAcceptKey() {
            return acceptKey >= 32;
        }

        @Expose
        @ConfigOption(name = "Suggest invites", desc = "When someone writes the trigger text below in the guild chat, shows a button that invites them to your party. Guild chat only.")
        @ConfigEditorBoolean
        public boolean suggestInvites = false;

        @Expose
        @ConfigOption(name = "Trigger text", desc = "What someone has to write, on its own, in the guild chat. Capital letters do not matter. Empty switches the suggestion off.")
        @ConfigEditorText
        public String inviteText = "+";

        @Expose
        @ConfigOption(name = "Invite key", desc = "Press this key to invite everyone who wrote the trigger text above in the guild chat in the last 30 seconds. Works without Suggest invites.")
        @ConfigEditorKeybind(defaultKey = -1)
        public int inviteKey = -1;

        /** Is a keyboard key selected? As with the accept key: MoulConfig stores "none" as -1, the keyboard keys start at 32 */
        public boolean hasInviteKey() {
            return inviteKey >= 32;
        }

        @Expose
        @ConfigOption(name = "Show party panel", desc = "Shows everyone in your party: leader first (orange), then you, then others. Lost connection shows red. Move it with /shoki hud.")
        @ConfigEditorBoolean
        public boolean showPanel = false;

        @Expose
        @ConfigOption(name = "Read party on join", desc = "Sends /party list once, about five seconds after you enter SkyBlock, and hides the answer. Needs the party panel on. Idea from Skysoft.")
        @ConfigEditorBoolean
        public boolean autoList = true;

        @Expose
        @ConfigOption(name = "Right-click menu", desc = "Right click a name in the party panel (inventory or Party Finder open): Kick, Transfer (leader only), Open PV, Trade, Add Friend. On yourself: Leave Party.")
        @ConfigEditorBoolean
        public boolean rightClickMenu = true;

        @Expose
        @ConfigOption(name = "Show heads", desc = "Puts the player head in front of each name in the party panel. Unknown skins show a default head until they load. On from the start. Idea from Skysoft.")
        @ConfigEditorBoolean
        public boolean showHeads = true;

        @Expose
        @ConfigOption(name = "Kick by role", desc = "Shows Player Kick in the party menu only if you are leader or moderator. Needs the Fabric mod Hypixel Mod API; without it nothing changes.")
        @ConfigEditorBoolean
        public boolean kickByRole = false;

        @Expose
        @ConfigOption(name = "Chat name menu", desc = "Left click a player's name in chat for a menu: Party invite, View Profile, Guild invite, Msg Player. Shift + click works as before.")
        @ConfigEditorBoolean
        public boolean chatNameMenu = false;

        @Expose
        @ConfigOption(name = "Guild request profile", desc = "Click \"Name has requested to join the Guild!\" in chat to run /pv for that player. Click here to accept still accepts.")
        @ConfigEditorBoolean
        public boolean guildRequestProfile = false;

        @Expose
        @ConfigOption(name = "!sprofit", desc = "Write !sprofit in party chat to post your Profit Tracker Session there: total profit, profit/h, active time and top item. On from the start.")
        @ConfigEditorBoolean
        // On from the start (the user's request, 14.12.). The name of the field is new since 2.15.12, so that the "off" which 2.15.11 saved as its default does not stay
        public boolean sprofit = true;

        @Expose
        @ConfigOption(name = "!dprofit and !tprofit", desc = "Like !sprofit, for the Day (!dprofit) and the Total (!tprofit) of the Profit Tracker. On from the start.")
        @ConfigEditorBoolean
        // Party commands are on from the start (the user's request, 30.12.)
        public boolean dayTotalProfit = true;

        @Expose
        @ConfigOption(name = "Answer party members", desc = "Also answers when someone else in your party writes !sprofit, !dprofit or !tprofit (those switched on above). Off: only your own line counts. On from the start.")
        @ConfigEditorBoolean
        // On from the start (the user's request, 14.12.); the field is renamed since 2.15.13 for the same reason as the one above
        public boolean sprofitOthers = true;

        @Expose
        @ConfigOption(name = "Skip party chat without party", desc = "Mod messages to the party chat (rare loot, cocoon, shiny, ...) are skipped while Hypixel says you are in no party. Needs Hypixel Mod API.")
        @ConfigEditorBoolean
        public boolean skipPartyChat = false;

        @Expose
        @ConfigOption(name = "Party from Hypixel", desc = "The party panel and Only party members read the party from Hypixel's Mod API instead of /party list. Needs Hypixel Mod API.")
        @ConfigEditorBoolean
        public boolean partyFromHypixel = false;

        // Position of the box, set via /shoki hud
        @Expose
        public float hudX = 0.02f;
        @Expose
        public float hudY = 0.30f;
        @Expose
        public float hudScale = 1.0f;
        @Expose
        public float hudAlpha = HUD_BACKGROUND;
    }

    /**
     * The connection to the ShokiTeufelBot.
     *
     * Two addresses, fixed order: first the bot operator's PC (with the
     * shared key in the header), then the Gist as a fallback. Both empty: off.
     */
    public static class GuildEventsCategory {

        @Expose
        @ConfigOption(name = "Enabled", desc = "Fetch the event feed from the bot. Off means no request at all.")
        @ConfigEditorBoolean
        public boolean enabled = false;

        @ConfigOption(name = "Panel", desc = "The live ranking on screen.")
        @ConfigEditorAccordion(id = 69)
        public transient boolean panelFolder = false;

        @Expose
        @ConfigOption(name = "Show panel", desc = "The event panel: name, time left, top places and your own. Hidden while there is nothing to show. Move it with /shoki hud.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 69)
        public boolean showHud = true;

        /**
         * Whether the box already appears for an announced event.
         *
         * On means: as soon as the bot announces an event, it is shown in the box with a countdown.
         * Off means: the box only shows what is currently running and stays away until the start.
         */
        @Expose
        @ConfigOption(name = "Show announced", desc = "Shows the panel as soon as an event is announced, with a countdown to its start. Off means only running events appear.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 69)
        public boolean showUpcoming = true;

        @Expose
        @ConfigOption(name = "Top rows", desc = "How many places the panel lists.")
        @ConfigEditorSlider(minValue = 1f, maxValue = 10f, minStep = 1f)
        @ConfigAccordionId(id = 69)
        public int topRows = 3;

        @ConfigOption(name = "Banner", desc = "The banners when an event starts or ends.")
        @ConfigEditorAccordion(id = 70)
        public transient boolean bannerFolder = false;

        @Expose
        @ConfigOption(name = "Start banner", desc = "Banner when an event starts: Guild 'Kill Ender Dragon' Event Start.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 70)
        public boolean startBanner = true;

        @Expose
        @ConfigOption(name = "End banner", desc = "Banner when an event ends, with your final place.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 70)
        public boolean endBanner = true;

        @Expose
        @ConfigOption(name = "Banner design", desc = "Name of a design from Alerts > Banner.")
        @ConfigEditorText
        @ConfigAccordionId(id = 70)
        public String bannerDesign = "Classic band";

        @ConfigOption(name = "Test banner", desc = "Shows the start banner with an example event.")
        @ConfigEditorButton(buttonText = "Test")
        @ConfigAccordionId(id = 70)
        public transient Runnable testBanner = () -> {
        };

        /** The Gist that the bot writes - the default, so that it works without any action */
        public static final String DEFAULT_FALLBACK_URL =
                "https://gist.githubusercontent.com/shokiteufel/645fc250482ee832e484a56e328db125"
                        + "/raw/shokimod-events.json";

        @ConfigOption(name = "Connection", desc = "Where the data comes from and how often it is fetched.")
        @ConfigEditorAccordion(id = 71)
        public transient boolean connectionFolder = false;

        @Expose
        @ConfigOption(name = "Primary URL", desc = "The bot on ShokiTeufel's PC, e.g. https://xyz.trycloudflare.com/shokimod/events.json. Asked first. Empty: skipped.")
        @ConfigEditorText
        @ConfigAccordionId(id = 71)
        public String primaryUrl = "";

        @Expose
        @ConfigOption(name = "Fallback URL", desc = "Raw URL of the GitHub Gist the bot keeps updated. Asked when the primary does not answer. Empty: skipped.")
        @ConfigEditorText
        // Preset so that the events arrive without any setup: the Gist is
        // public and is written by the bot every ten minutes
        @ConfigAccordionId(id = 71)
        public String fallbackUrl = DEFAULT_FALLBACK_URL;

        @Expose
        @ConfigOption(name = "Shared key", desc = "The same word as shokimod_key in the bot's config.json. Sent to the primary URL as X-ShokiMod-Key.")
        @ConfigEditorText
        @ConfigAccordionId(id = 71)
        public String sharedKey = "";

        @Expose
        @ConfigOption(name = "Follow the bot", desc = "Ask exactly when the bot has fresh numbers: every ten minutes at xx:x4:50, ten seconds before Discord shows them. Off: the interval below.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 71)
        public boolean syncToBot = true;

        @Expose
        @ConfigOption(name = "Refresh seconds", desc = "Only without Follow the bot: how often to ask.")
        @ConfigEditorSlider(minValue = 15f, maxValue = 600f, minStep = 5f)
        @ConfigAccordionId(id = 71)
        public int refreshSeconds = 30;

        /** Announcements that have already run as a banner - each exactly once */
        @Expose
        public List<String> seenAnnouncements = new ArrayList<>();

        @Expose
        public float hudX = 0.75f;
        @Expose
        public float hudY = 0.65f;
        @Expose
        public float hudScale = 1.0f;
        @Expose
        public float hudAlpha = HUD_BACKGROUND;
    }

    /**
     * Which drops the profit tracker shows in the box.
     *
     * Two ways to the same goal: either everything is in it and you clear away what
     * bothers you, or nothing is in it and you click together what
     * interests you. Whoever is after one specific thing wants the second; whoever wants
     * to see what drops at all, the first.
     */
    public enum ProfitSelection {
        ALL("Everything but hidden"),
        PICKED("Only picked");

        private final String label;

        ProfitSelection(String label) {
            this.label = label;
        }

        @Override
        public String toString() {
            return label;
        }
    }

    /**
     * A completed day of the profit tracker.
     *
     * What is saved are the item counts and, since 2.0.6, what they were worth at the prices of that time
     * ({@link #coins}). The time is stored alongside so that "profit per hour" is also correct in retrospect.
     *
     * The completed days are no longer in the config but in a text file of their own
     * (see {@link com.shokiteufel.shokimod.handler.ProfitLog}); a record counts as final there and is no longer
     * changed - merging is done by creating a new record.
     */
    public static class DayRecord {
        /** Start of the day, in milliseconds - the configured hour, not midnight */
        @Expose
        public long start;
        @Expose
        public long uptimeMillis;
        @Expose
        public Map<String, Integer> counts = new HashMap<>();
        /**
         * What this day's drops were worth, in coins per item, at the prices of that time.
         *
         * An item without an entry has no recorded price (days from before the log, or no price known at
         * the time) and is valued at today's price.
         */
        @Expose
        public Map<String, Long> coins = new HashMap<>();
        /** Where the prices come from if not from the day itself: "migrated 2026-10-28" for days from before the log */
        @Expose
        public String note = "";
        /**
         * Who was in office on this day.
         *
         * Hypixel's election list only knows today's mayor, no
         * past - so it is recorded at the change of day. Days from before
         * this addition have nothing here, and that is more honest than a name
         * that was guessed.
         */
        @Expose
        public String mayor = "";
        /**
         * Only for combined rows: the last day contained in it.
         *
         * A term of office starts somewhere in the calendar and ends somewhere - only the last
         * counted day says how far it reached. For a single day the field
         * stays empty, since it only knows itself.
         */
        public transient long ende;

        public DayRecord() {
        }

        public DayRecord(long start, long uptimeMillis, Map<String, Integer> counts) {
            this(start, uptimeMillis, counts, "");
        }

        public DayRecord(long start, long uptimeMillis, Map<String, Integer> counts, String mayor) {
            this.start = start;
            this.uptimeMillis = uptimeMillis;
            this.counts = new HashMap<>(counts);
            this.mayor = mayor == null ? "" : mayor;
        }

        public DayRecord(long start, long uptimeMillis, Map<String, Integer> counts, String mayor, Map<String, Long> coins) {
            this(start, uptimeMillis, counts, mayor);
            if (coins != null) this.coins = new HashMap<>(coins);
        }

        /** Add another record onto this one: item counts, coins and time are summed */
        public void add(DayRecord other) {
            uptimeMillis += other.uptimeMillis;
            for (Map.Entry<String, Integer> entry : other.counts.entrySet()) {
                counts.merge(entry.getKey(), entry.getValue(), Integer::sum);
            }
            for (Map.Entry<String, Long> entry : other.coins.entrySet()) {
                coins.merge(entry.getKey(), entry.getValue(), Long::sum);
            }
            if ((mayor == null || mayor.isBlank()) && other.mayor != null) mayor = other.mayor;
            if ((note == null || note.isBlank()) && other.note != null) note = other.note;
        }

        /** A copy that nobody else touches - for merging without changing the saved record */
        public DayRecord copy() {
            DayRecord out = new DayRecord(start, uptimeMillis, counts, mayor, coins);
            out.note = note == null ? "" : note;
            out.ende = ende;
            return out;
        }
    }

    /** Which time period is shown in the profit box */
    public enum ProfitView {
        SESSION("Session"),
        DAY("Day"),
        TOTAL("Total");

        private final String label;

        ProfitView(String label) {
            this.label = label;
        }

        @Override
        public String toString() {
            return label;
        }
    }

    /**
     * The profit tracker.
     *
     * The count is kept here so that it survives a restart - until reset.
     * The selection and sale types likewise: they have nothing to do with a single run
     * and should outlast it.
     */
    /**
     * The popup when a pet is finished.
     *
     * Rebuilt from Feesh (Apache 2.0). The pet decides which level is the last:
     * 200 for the three dragons, otherwise 100.
     */
    /** A remembered effect */
    public static class EffectEntry {
        @Expose
        public String name = "";
        /** When it runs out, in milliseconds since 1970 - 0 means unknown */
        @Expose
        public long expiry = 0L;
        @Expose
        public boolean hud = true;
        @Expose
        public boolean alert = true;
        /**
         * Hidden: not in the list, not in the box, no alert. The entry stays
         * so that /effects does not remember it as new and fill the list again.
         */
        @Expose
        public boolean hidden = false;
        /**
         * Comes from the list of known mixins (see EffectsTracker.seedCatalogue) and has never been seen in game.
         * The first time /effects or the tab list names it, it becomes an ordinary entry with the real name.
         */
        @Expose
        public boolean seeded = false;
        /**
         * The areas (maps) in which the effect may be shown in the box - "Map" in the Effects window, the same selector as "Areas"
         * in the HUD editor. Empty: everywhere. Applies only to the box, not to the alert, and belongs to the effect, not to a
         * preset slot.
         */
        @Expose
        public List<String> areas = new ArrayList<>();
    }

    /**
     * A preset slot in the Effects window: which effects are in the box and which ones give an alert, by lowercased name.
     * This way you have different effects in the box for farming than for mining and switch with one click.
     */
    public static class EffectPreset {
        @Expose
        public String name = "";
        @Expose
        public List<String> hud = new ArrayList<>();
        @Expose
        public List<String> alert = new ArrayList<>();
        /** Already selected or saved once. A slot that has not been is empty: whoever selects it sees nothing checked at first */
        @Expose
        public boolean used = false;
    }

    public static class EffectsCategory {

        @ConfigOption(name = "Effects", desc = "Open /effects once so the mod remembers every effect with its time. Then pick here or in /shoki effects what shows and what warns you. Idea from SkyHanni.")
        @ConfigEditorInfoText
        public transient String about = "";

        @Expose
        @ConfigOption(name = "Enabled", desc = "Read the /effects menu and the tab list, show the panel and give alerts.")
        @ConfigEditorBoolean
        public boolean enabled = false;

        @Expose
        @ConfigOption(name = "Show panel", desc = "The panel with the remaining times on screen. Move it with /shoki hud.")
        @ConfigEditorBoolean
        public boolean showHud = true;

        @ConfigOption(name = "Pick effects", desc = "Which remembered effects are shown, which ones warn you, and which you hide. Opens with /shoki effects.")
        @ConfigEditorButton(buttonText = "Open")
        public transient Runnable openList = () -> {
        };

        @ConfigOption(name = "Alerts", desc = "When an effect warns you.")
        @ConfigEditorAccordion(id = 72)
        public transient boolean alertsFolder = false;

        @Expose
        @ConfigOption(name = "Alert before it runs out", desc = "Warns once when this many minutes are left. 0 turns the early warning off.")
        @ConfigEditorSlider(minValue = 0f, maxValue = 120f, minStep = 1f)
        @ConfigAccordionId(id = 72)
        public int alertMinutes = 5;

        @Expose
        @ConfigOption(name = "Alert when it is off", desc = "Warns once when an effect has run out.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 72)
        public boolean alertOnExpire = true;

        @Expose
        @ConfigOption(name = "Repeat while it is off", desc = "Keeps warning every few seconds until the effect is back - for the effects with Alert switched on.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 72)
        public boolean repeatExpired = false;

        @Expose
        @ConfigOption(name = "Repeat every (seconds)", desc = "How often the warning is repeated while an effect is off.")
        @ConfigEditorSlider(minValue = 5f, maxValue = 300f, minStep = 5f)
        @ConfigAccordionId(id = 72)
        public int repeatSeconds = 60;

        @ConfigOption(name = "Banner, chat and sound", desc = "How the warning shows up.")
        @ConfigEditorAccordion(id = 73)
        public transient boolean reactionFolder = false;

        @Expose
        @ConfigOption(name = "Banner", desc = "Large text across the screen. Its design is picked in Alerts > Banner > Sandbox.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 73)
        public boolean banner = true;

        /** The design of the banner - it is chosen in the sandbox ("Use for" list), not here */
        @Expose
        public String bannerDesign = BannerDesign.ALERT_BAND;

        @Expose
        @ConfigOption(name = "Chat line", desc = "Writes the warning into your chat.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 73)
        public boolean chatLine = true;

        @ConfigOption(name = "Sound", desc = "Your own file from config/shokimod/sounds. Leave empty for silence.")
        @ConfigEditorButton(buttonText = "Pick")
        @ConfigAccordionId(id = 73)
        public transient Runnable openSound = () -> {
        };

        @Expose
        public String sound = "";

        @ConfigOption(name = "Test", desc = "Fires the warning once so you can see and hear what you set.")
        @ConfigEditorButton(buttonText = "Test")
        public transient Runnable test = () -> {
        };

        /** The remembered effects: lowercased name -> entry */
        @Expose
        public Map<String, EffectEntry> list = new java.util.LinkedHashMap<>();

        /** Which version of the list of known mixins has already been entered - this way a forgotten entry does not come back by itself */
        @Expose
        public int catalogueVersion = 0;

        /** When the effects tracker last saw you in SkyBlock (milliseconds): the time since then does not count for the effects, they only run down while you are there. 0: not yet known */
        @Expose
        public long lastOnlineAt = 0L;

        /** The presets (at least five slots) and the currently selected one. Empty until the window needs them for the first time */
        @Expose
        public List<EffectPreset> presets = new ArrayList<>();
        @Expose
        public int activePreset = 0;

        @Expose
        public float hudX = 0.02f;
        @Expose
        public float hudY = 0.3f;
        @Expose
        public float hudScale = 1.0f;
        @Expose
        public float hudAlpha = HUD_BACKGROUND;
    }

    /**
     * A slot of the Forge, as the tab list last named it.
     *
     * {@code state}: empty = never seen, "EMPTY", "LOCKED" or "BUSY" (an item is in it). With BUSY,
     * {@code finishAt} is the point in time at which it is finished (milliseconds since 1970) - the end is saved, not
     * the remaining time, so that the clock keeps running on other maps and while the game is closed.
     */
    public static class ForgeSlot {
        @Expose
        public String state = "";
        @Expose
        public String item = "";
        @Expose
        public long finishAt = 0L;
        /** A warning has already been given for this item ("almost done") - so that the warning comes only once per item, even after a restart */
        @Expose
        public boolean warned = false;
        /** The "done" message has already come for this item */
        @Expose
        public boolean announced = false;
        /**
         * The end comes from the Forge window ("Time Remaining:", to the second) and not from the tab list (rounded up). Then it stays
         * as it is: the tab list no longer changes it as long as it names the same item.
         */
        @Expose
        public boolean exact = false;
    }

    /**
     * ikohS: ShokiMod's own features, separate from the normal ones - the Funny Map, The Mist and the starred mobs. The tab is not in the
     * list: it becomes visible when the search field contains the code word (see ShokiConfigEditor, as with Mob Visuals).
     */
    public static class IkohSCategory {

        @ConfigOption(name = "ikohS", desc = "ShokiMod's own functions, apart from the normal ones. Everything here is off until you turn it on.")
        @ConfigEditorInfoText
        public transient String about = "";

        @Expose
        @Category(name = "Dungeon", desc = "Everything for the Catacombs: the Funny Map and the Star mobs.")
        public DungeonCategory dungeon = new DungeonCategory();

        @Expose
        @Category(name = "The Mist", desc = "The Mist in the Dwarven Mines: shows invisible Ghosts, marks Runic Ghosts.")
        public MistCategory mist = new MistCategory();

        // A feature of its own, not one from the 26.3 move: not listed in Update263Scope and never paused by the 26.3 switch
        @Expose
        @Category(name = "Lava to Water (see-through)", desc = "Lava drawn as see-through water: Lava to Water, Hide fog, Color tint.")
        public LavaSeeThroughCategory lavaToWater = new LavaSeeThroughCategory();

        // The version up to 2.13.17: outline and line also stay on the boss's invisible hitbox (see SvenT5)
        @Expose
        @ConfigOption(name = "Sven T5 Helper", desc = "Outline and line on the real hitbox of your Sven tier V boss at all times, also while invisible. Colour as in Slayer. Your risk.")
        @ConfigEditorBoolean
        public boolean svenT5Helper = false;

        /**
         * Up to 2.2.10 the Funny Map and the starred mobs were directly under ikohS. They now live under ikohS > Dungeon
         * ({@link DungeonCategory}); these fields only still exist so that old files can be read (see {@link #migrateIkohS}).
         * Once carried over, they are null and are no longer written.
         */
        @Expose
        public FunnyMapCategory funnyMap = null;

        @Expose
        public StarMobsCategory starMobs = null;
    }

    /**
     * ikohS > Dungeon: all features for the Catacombs. MoulConfig only knows two levels of categories (tab and subcategory), which is why
     * the Funny Map and the starred mobs are collapsible groups here (a group inside a group works).
     */
    public static class DungeonCategory {

        @ConfigOption(name = "Dungeon", desc = "Everything for the Catacombs, in folders: the Funny Map, the Star mobs, I hate doors and the Leap menu.")
        @ConfigEditorInfoText
        public transient String about = "";

        @Expose
        @ConfigOption(name = "Funny Map", desc = "The whole dungeon map from the first seconds: every room, door and secret count. Lays over the NoammAddons map. Your choice and risk.")
        @Accordion
        public FunnyMapCategory funnyMap = new FunnyMapCategory();

        @Expose
        @ConfigOption(name = "Star mobs", desc = "Marks the star mobs of a dungeon room through walls, plus Shadow Assassins, Lost Adventurers, Diamond Guys, King Midas, Fels and bats. Idea from NoammAddons.")
        @Accordion
        public StarMobsCategory starMobs = new StarMobsCategory();

        @Expose
        @ConfigOption(name = "I hate doors", desc = "Visually replaces dungeon doors with glass, on your screen only; every door stays solid. Server rules apply: your risk. Idea from NoammAddons.")
        @Accordion
        public IHateDoorsCategory iHateDoors = new IHateDoorsCategory();

        @Expose
        @ConfigOption(name = "Leap menu", desc = "Own Spirit Leap menu: 2x2 grid, dungeon map or wheel, leap order, keys, leap message, hiding players after a leap. Idea from NoammAddons.")
        @Accordion
        public LeapMenuCategory leapMenu = new LeapMenuCategory();
    }

    /**
     * "I hate doors" from NoammAddons, one to one: the dungeon doors (entrance, wither, blood) are replaced with glass on the client, in the
     * color you choose. Only the rendering: the server builds nothing differently, the door stays as solid as it is.
     */
    public static class IHateDoorsCategory {

        @Expose
        @ConfigOption(name = "Enabled", desc = "Shows the doors chosen below as glass. Off from the start.")
        @ConfigEditorBoolean
        public boolean enabled = false;

        @Expose
        @ConfigOption(name = "Glass Entrance Door", desc = "The door of the entrance room (infested chiseled stone bricks) shows as glass.")
        @ConfigEditorBoolean
        public boolean glassEntrance = false;

        @Expose
        @ConfigOption(name = "Glass Wither Door", desc = "The Wither doors (coal blocks) show as glass.")
        @ConfigEditorBoolean
        public boolean glassWither = false;

        @Expose
        @ConfigOption(name = "Glass Blood Door", desc = "The Blood door (red terracotta) shows as glass.")
        @ConfigEditorBoolean
        public boolean glassBlood = false;

        @Expose
        @ConfigOption(name = "Entrance Door Glass", desc = "The glass for the entrance door. White by default, as at NoammAddons.")
        @ConfigEditorDropdown
        public GlassColour entranceGlass = GlassColour.WHITE;

        @Expose
        @ConfigOption(name = "Wither Door Glass", desc = "The glass for the Wither doors. Black by default, as at NoammAddons.")
        @ConfigEditorDropdown
        public GlassColour witherGlass = GlassColour.BLACK;

        @Expose
        @ConfigOption(name = "Blood Door Glass", desc = "The glass for the Blood door. Red by default, as at NoammAddons.")
        @ConfigEditorDropdown
        public GlassColour bloodGlass = GlassColour.RED;
    }

    /**
     * The Leap Menu from NoammAddons ({@code LeapMenu.kt}, CC0) with all settings, in the same groups and with the same defaults. In
     * Noamm the map mode depends on its own map (it only works with it on); here the Funny Map does the drawing. The custom order
     * ("/na leaporder" there, a text field here) is stored as a list in one field.
     */
    public static class LeapMenuCategory {

        @Expose
        @ConfigOption(name = "Enabled", desc = "Switches this whole folder on: the leap menu, the leap message and hiding players after a leap. Off from the start.")
        @ConfigEditorBoolean
        public boolean enabled = false;

        @Expose
        @ConfigOption(name = "Leap Menu", desc = "Replaces the Spirit Leap menu with this folder's menu. Catacombs only. On from the start when Enabled is on.")
        @ConfigEditorBoolean
        public boolean customMenu = true;

        @Expose
        @ConfigOption(name = "Render Mode", desc = "Default: 2x2 grid. Map: click a teammate's head on the Funny Map (needs it on). Wheel: all 5 players incl. you, order stays the same.")
        @ConfigEditorDropdown
        public LeapRender renderMode = LeapRender.DEFAULT;

        @Expose
        @ConfigOption(name = "Leap Order", desc = "A-Z Class: Archer, Berserk, Healer, Mage, Tank. Odin Sorting: by your class. Custom sorting: the order below. No Sorting: tab list order.")
        @ConfigEditorDropdown
        public LeapOrder sorting = LeapOrder.CLASS;

        @Expose
        @ConfigOption(name = "Custom Leap Type", desc = "For Custom sorting: whether the list below holds player names or classes.")
        @ConfigEditorDropdown
        public LeapCustomType customType = LeapCustomType.NAME;

        @Expose
        @ConfigOption(name = "Custom Leap Order", desc = "For Custom sorting: names (or classes) separated by commas, first = first place. Capitals do not matter. Others come after, A-Z.")
        @ConfigEditorText
        public String customOrder = "";

        @Expose
        @ConfigOption(name = "Left Click Only", desc = "Prevents leaping unless you click with the left mouse button.")
        @ConfigEditorBoolean
        public boolean leftClickOnly = false;

        @ConfigOption(name = "Default", desc = "The grid and the wheel.")
        @ConfigEditorAccordion(id = 110)
        public transient boolean defaultFolder = false;

        @Expose
        @ConfigOption(name = "Menu Scale", desc = "Size of the grid and of the wheel in percent.")
        @ConfigEditorSlider(minValue = 30f, maxValue = 100f, minStep = 1f)
        @ConfigAccordionId(id = 110)
        public float scale = 50f;

        @Expose
        @ConfigOption(name = "Show Last Door Opener", desc = "Colours the box of the player who opened the last Wither door grey (white when you point at it) until the Blood door is open.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 110)
        public boolean showLastDoorOpener = false;

        @Expose
        @ConfigOption(name = "Tint Dead Players", desc = "Colours the box of a dead player red.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 110)
        public boolean tintDeadPlayers = true;

        @Expose
        @ConfigOption(name = "Highlight Players in core", desc = "Highlights teammates in green if they are inside the core in F7/M7 S3 (from the moment the Core entrance opens).")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 110)
        public boolean highlightInCore = true;

        @ConfigOption(name = "Map", desc = "The Map mode.")
        @ConfigEditorAccordion(id = 111)
        public transient boolean mapFolder = false;

        @Expose
        @ConfigOption(name = "Map Leap Scale", desc = "Size of the map in the Map mode: 1 is 128 points wide.")
        @ConfigEditorSlider(minValue = 0.5f, maxValue = 3f, minStep = 0.1f)
        @ConfigAccordionId(id = 111)
        public float mapScale = 1.5f;

        @Expose
        @ConfigOption(name = "After Blood Only", desc = "Use the grid until the Blood opens, then switch to the map.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 111)
        public boolean mapAfterBlood = false;

        @ConfigOption(name = "Leap Keybinds", desc = "Leap with a key instead of a click.")
        @ConfigEditorAccordion(id = 112)
        public transient boolean keysFolder = false;

        @Expose
        @ConfigOption(name = "Leap Keybinds", desc = "Leaps with the keys below while the menu is open.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 112)
        public boolean keybinds = false;

        @Expose
        @ConfigOption(name = "Mode", desc = "Corners: one key per place in the menu (1 to 4 from the top left, line by line). Class: one key per class.")
        @ConfigEditorDropdown
        @ConfigAccordionId(id = 112)
        public LeapKeyMode keyMode = LeapKeyMode.CORNERS;

        @Expose
        @ConfigOption(name = "Slot 1", desc = "Corners mode: the first place (top left). Key 1 from the start.")
        @ConfigEditorKeybind(defaultKey = 49)
        @ConfigAccordionId(id = 112)
        public int slot1 = 49;

        @Expose
        @ConfigOption(name = "Slot 2", desc = "Corners mode: the second place (top right). Key 2 from the start.")
        @ConfigEditorKeybind(defaultKey = 50)
        @ConfigAccordionId(id = 112)
        public int slot2 = 50;

        @Expose
        @ConfigOption(name = "Slot 3", desc = "Corners mode: the third place (bottom left). Key 3 from the start.")
        @ConfigEditorKeybind(defaultKey = 51)
        @ConfigAccordionId(id = 112)
        public int slot3 = 51;

        @Expose
        @ConfigOption(name = "Slot 4", desc = "Corners mode: the fourth place (bottom right). Key 4 from the start.")
        @ConfigEditorKeybind(defaultKey = 52)
        @ConfigAccordionId(id = 112)
        public int slot4 = 52;

        @Expose
        @ConfigOption(name = "Archer", desc = "Class mode: the key for the Archer. No key is set from the start.")
        @ConfigEditorKeybind(defaultKey = -1)
        @ConfigAccordionId(id = 112)
        public int keyArcher = -1;

        @Expose
        @ConfigOption(name = "Berserk", desc = "Class mode: the key for the Berserk. No key is set from the start.")
        @ConfigEditorKeybind(defaultKey = -1)
        @ConfigAccordionId(id = 112)
        public int keyBerserk = -1;

        @Expose
        @ConfigOption(name = "Healer", desc = "Class mode: the key for the Healer. No key is set from the start.")
        @ConfigEditorKeybind(defaultKey = -1)
        @ConfigAccordionId(id = 112)
        public int keyHealer = -1;

        @Expose
        @ConfigOption(name = "Mage", desc = "Class mode: the key for the Mage. No key is set from the start.")
        @ConfigEditorKeybind(defaultKey = -1)
        @ConfigAccordionId(id = 112)
        public int keyMage = -1;

        @Expose
        @ConfigOption(name = "Tank", desc = "Class mode: the key for the Tank. No key is set from the start.")
        @ConfigEditorKeybind(defaultKey = -1)
        @ConfigAccordionId(id = 112)
        public int keyTank = -1;

        @ConfigOption(name = "Extras", desc = "The leap message and hiding players.")
        @ConfigEditorAccordion(id = 113)
        public transient boolean extrasFolder = false;

        @Expose
        @ConfigOption(name = "Announce Leap", desc = "Writes to the party chat when you have leaped (\"You have teleported to ...\"). On from the start, like at NoammAddons.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 113)
        public boolean announceLeap = true;

        @Expose
        @ConfigOption(name = "Leap Message", desc = "What is written. {name} becomes the player's name. Empty writes nothing.")
        @ConfigEditorText
        @ConfigAccordionId(id = 113)
        public String leapMessage = "Leaping to {name}";

        @Expose
        @ConfigOption(name = "Hide Players", desc = "Hides the players next to you for a certain time after you leap.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 113)
        public boolean hideAfterLeap = false;

        @Expose
        @ConfigOption(name = "Hide Time", desc = "How long the players stay hidden after a leap, in seconds.")
        @ConfigEditorSlider(minValue = 0.5f, maxValue = 5f, minStep = 0.1f)
        @ConfigAccordionId(id = 113)
        public float hideTime = 3.5f;

        /** The key of slot {@code i} (0 to 3), or 0 if none is selected (MoulConfig stores "none" as -1; the keyboard keys start at 32) */
        public int slotKey(int i) {
            int k = switch (i) {
                case 0 -> slot1;
                case 1 -> slot2;
                case 2 -> slot3;
                case 3 -> slot4;
                default -> -1;
            };
            return k >= 32 ? k : 0;
        }

        /** The key of a class (0 Archer, 1 Berserk, 2 Healer, 3 Mage, 4 Tank), or 0 */
        public int classKey(int klasse) {
            int k = switch (klasse) {
                case 0 -> keyArcher;
                case 1 -> keyBerserk;
                case 2 -> keyHealer;
                case 3 -> keyMage;
                case 4 -> keyTank;
                default -> -1;
            };
            return k >= 32 ? k : 0;
        }
    }

    /** What the Leap Menu looks like ("Render Mode" in NoammAddons) */
    public enum LeapRender {
        DEFAULT("Default"),
        MAP("Map"),
        WHEEL("Wheel");

        private final String label;

        LeapRender(String label) {
            this.label = label;
        }

        @Override
        public String toString() {
            return label;
        }
    }

    /** How the Leap Menu is sorted ("Leap Order" in NoammAddons) */
    public enum LeapOrder {
        CLASS("A-Z Class"),
        NAME("A-Z Name"),
        ODIN("Odin Sorting"),
        CUSTOM("Custom sorting"),
        NONE("No Sorting");

        private final String label;

        LeapOrder(String label) {
            this.label = label;
        }

        @Override
        public String toString() {
            return label;
        }
    }

    /** Whether the custom order names names or classes */
    public enum LeapCustomType {
        NAME("Name"),
        CLASS("Class");

        private final String label;

        LeapCustomType(String label) {
            this.label = label;
        }

        @Override
        public String toString() {
            return label;
        }
    }

    /** How the Leap Menu keys apply: per slot or per class */
    public enum LeapKeyMode {
        CORNERS("Corners"),
        CLASS("Class");

        private final String label;

        LeapKeyMode(String label) {
            this.label = label;
        }

        @Override
        public String toString() {
            return label;
        }
    }

    /** The glass types to choose from, in the order of NoammAddons: the ordinary glass and the 16 colors */
    public enum GlassColour {
        DEFAULT("Default", "glass"),
        WHITE("White", "white_stained_glass"),
        BLACK("Black", "black_stained_glass"),
        CYAN("Cyan", "cyan_stained_glass"),
        LIGHT_BLUE("Light Blue", "light_blue_stained_glass"),
        RED("Red", "red_stained_glass"),
        PINK("Pink", "pink_stained_glass"),
        ORANGE("Orange", "orange_stained_glass"),
        MAGENTA("Magenta", "magenta_stained_glass"),
        YELLOW("Yellow", "yellow_stained_glass"),
        LIME("Lime", "lime_stained_glass"),
        GRAY("Gray", "gray_stained_glass"),
        LIGHT_GRAY("Light Gray", "light_gray_stained_glass"),
        PURPLE("Purple", "purple_stained_glass"),
        BLUE("Blue", "blue_stained_glass"),
        BROWN("Brown", "brown_stained_glass"),
        GREEN("Green", "green_stained_glass");

        private final String label;
        private final String blockId;

        GlassColour(String label, String blockId) {
            this.label = label;
            this.blockId = blockId;
        }

        /** The name of the block in the registry (without "minecraft:") */
        public String blockId() {
            return blockId;
        }

        @Override
        public String toString() {
            return label;
        }
    }

    /** The starred mobs in the dungeon (lived under Odin up to 2.2.3; removed there so that they are off by default) */
    public static class StarMobsCategory {

        @Expose
        @ConfigOption(name = "Mark star mobs", desc = "Glows every mob with a star (✯) before its name, through walls. Only in the Catacombs. Off from the start.")
        @ConfigEditorBoolean
        public boolean enabled = false;

        @Expose
        @ConfigOption(name = "Line", desc = "Also draws a line from your crosshair to every star mob.")
        @ConfigEditorBoolean
        public boolean line = false;

        @Expose
        @ConfigOption(name = "Box", desc = "Also draws a box around every star mob.")
        @ConfigEditorBoolean
        public boolean box = false;

        @Expose
        @ConfigOption(name = "Highlight Bats", desc = "Also outlines the dungeon bats (100, 200, 400 or 800 health). Only counts while the star mobs are marked. On from the start.")
        @ConfigEditorBoolean
        public boolean highlightBats = true;

        @Expose
        @ConfigOption(name = "Star Mob Color", desc = "Outline colour of the star mobs and the others. Yellow by default. Click to pick; the picker's opacity slider changes nothing here.")
        @ConfigEditorColour
        public String starColour = ColourText.ofRgb(0xFFFF00);

        @Expose
        @ConfigOption(name = "Fel Color", desc = "The outline colour of the Fels (the star Endermen). Pink by default, as at NoammAddons.")
        @ConfigEditorColour
        public String felColour = ColourText.ofRgb(0xFFAFAF);

        @Expose
        @ConfigOption(name = "Bat Color", desc = "The outline colour of the highlighted bats. Green by default, as at NoammAddons.")
        @ConfigEditorColour
        public String batColour = ColourText.ofRgb(0x00FF00);

        @Expose
        @ConfigOption(name = "Only in my room", desc = "Marks only the star mobs of your own room. Where the room is unknown (start, boss room) all star mobs show.")
        @ConfigEditorBoolean
        public boolean onlyCurrentRoom = false;
    }

    /** The Mist in the Dwarven Mines */
    public static class MistCategory {

        @ConfigOption(name = "The Mist", desc = "The Mist in the Dwarven Mines. A Runic Ghost is told apart by health: 4,000,000 against 1,000,000. Needs no Mob Visuals switches.")
        @ConfigEditorInfoText
        public transient String about = "";

        @Expose
        @ConfigOption(name = "Show Ghosts as Creepers", desc = "Draws the invisible Mist Ghosts as the normal Creepers they are, so you see where they are. Creeper look only.")
        @ConfigEditorBoolean
        public boolean showGhosts = false;

        @Expose
        @ConfigOption(name = "Mark Runic ghosts", desc = "Outlines every Ghost that showed more than 1,500,000 health, through walls, and keeps it marked after you hit it below that.")
        @ConfigEditorBoolean
        public boolean runicGhosts = false;

        @Expose
        @ConfigOption(name = "Line", desc = "Also draws a line from your crosshair to the nearest marked Runic Ghost.")
        @ConfigEditorBoolean
        public boolean runicGhostsLine = false;

        @Expose
        @ConfigOption(name = "Box", desc = "Also draws a box around every marked Runic Ghost.")
        @ConfigEditorBoolean
        public boolean runicGhostsBox = false;

        @Expose
        @ConfigOption(name = "Floor", desc = "Shows the white glass floor of the Mist as gray or black glass, so white Ghosts are easier to see. Only on your screen. White: as built.")
        @ConfigEditorDropdown
        public MistFloor floor = MistFloor.WHITE;
    }

    /** What the floor of the Mist looks like */
    public enum MistFloor {
        WHITE("White (as built)"),
        GRAY("Gray glass"),
        BLACK("Black glass");

        private final String label;

        MistFloor(String label) {
            this.label = label;
        }

        @Override
        public String toString() {
            return label;
        }
    }

    /** What the Corpse tracker uses to value the loot and the key */
    public enum CorpsePriceSource {
        SELL_ORDER("Sell order"),
        INSTANT_SELL("Instant sell");

        private final String label;

        CorpsePriceSource(String label) {
            this.label = label;
        }

        @Override
        public String toString() {
            return label;
        }
    }

    /** One ware in the Corpse tracker: how many of it came out of the corpses and what they were worth when found */
    public static class CorpseItem {
        @Expose
        public String name = "";
        /** The ID under which the price was found; empty for a ware without a price (Powder, crystals) */
        @Expose
        public String id = "";
        @Expose
        public long amount = 0L;
        /** What all of these pieces were worth when found (price at that time times amount), in coins */
        @Expose
        public double value = 0.0;
    }

    /** The state of one kind of corpse in the Corpse tracker (for one tab of the window): the same numbers as the totals, only for this kind */
    public static class CorpseTypeStand {
        /** Opened corpses of this kind */
        @Expose
        public int corpses = 0;
        /** Used keys (one kind needs at most one type of key) */
        @Expose
        public int keysUsed = 0;
        /** What the used keys cost (price at the time of opening) */
        @Expose
        public double keysCost = 0.0;
        /** How often the Resourceful perk saved the key */
        @Expose
        public int keysSaved = 0;
        /** The wares, by name */
        @Expose
        public java.util.Map<String, CorpseItem> items = new java.util.LinkedHashMap<>();
        /** What all wares were worth when found */
        @Expose
        public double itemsValue = 0.0;
        /** How many wares had no price */
        @Expose
        public int unpriced = 0;

        /** Fill in missing parts of an old or damaged file */
        public void repair() {
            if (items == null) items = new java.util.LinkedHashMap<>();
            items.values().removeIf(v -> v == null);
        }
    }

    /** One of the latest corpses in the Corpse tracker */
    public static class CorpseRecent {
        @Expose
        public String type = "";
        @Expose
        public long at = 0L;
        /** Profit or loss of this corpse, the key already subtracted */
        @Expose
        public double profit = 0.0;
    }

    /**
     * Mining > Corpse tracker: counts what the corpses of the Glacite Mineshafts yield.
     *
     * The idea is Skyblocker's corpse profit tracker (LGPL-3.0, {@code /skyblocker rewardTrackers corpse list}); the implementation is original work. Not every
     * corpse is stored individually, but the state: how many of each kind, how many keys, what wares (with the value when found) - and the last ten corpses with their profit.
     */
    public static class CorpseTrackerCategory {

        /** This many corpses are remembered by the "recent" list */
        public static final int MAX_RECENT = 10;

        @ConfigOption(name = "Corpse tracker", desc = "Counts what Glacite Mineshaft corpses give you. /shoki corpsetracker opens a window; /shoki corpsetracker list prints it in chat. Idea from Skyblocker.")
        @ConfigEditorInfoText
        public transient String about = "";

        @Expose
        @ConfigOption(name = "Enabled", desc = "Reads the loot of every corpse you open and keeps the count. Off from the start: nothing in this section does anything until it is on.")
        @ConfigEditorBoolean
        public boolean enabled = false;

        @Expose
        @ConfigOption(name = "Chat message", desc = "One chat line after each corpse: your gain or loss with the key deducted. Hover for loot prices; click opens the list. Needs 'Enabled'.")
        @ConfigEditorBoolean
        public boolean message = true;

        @Expose
        @ConfigOption(name = "Prices", desc = "Sell order: what you get by listing the loot and waiting (also the key's cost). Instant sell: what you get now. No Bazaar price: lowest BIN.")
        @ConfigEditorDropdown
        public CorpsePriceSource source = CorpsePriceSource.SELL_ORDER;

        @ConfigOption(name = "Reset", desc = "Sets the count, the keys and the list back to zero.")
        @ConfigEditorButton(buttonText = "Reset")
        public transient Runnable resetTracker = () -> {
        };

        // The state. It is saved with the setting; the maps keep their order
        /** Corpses opened, per kind (LAPIS, UMBER, TUNGSTEN, VANGUARD) */
        @Expose
        public java.util.Map<String, Integer> corpses = new java.util.LinkedHashMap<>();
        /** Keys used, per key (UMBER_KEY, TUNGSTEN_KEY, SKELETON_KEY) */
        @Expose
        public java.util.Map<String, Integer> keysUsed = new java.util.LinkedHashMap<>();
        /** What the used keys cost altogether (price at the time of opening) */
        @Expose
        public double keysCost = 0.0;
        /** How often the Resourceful perk saved the key */
        @Expose
        public int keysSaved = 0;
        /** The wares, by name */
        @Expose
        public java.util.Map<String, CorpseItem> items = new java.util.LinkedHashMap<>();
        /** What all wares together were worth when found */
        @Expose
        public double itemsValue = 0.0;
        /** How many wares had no price (Powder and crystals never have one and do not count) */
        @Expose
        public int unpriced = 0;
        @Expose
        public java.util.List<CorpseRecent> recent = new java.util.ArrayList<>();
        /** Since when counting has been going on (milliseconds since 1970), 0 = nothing yet */
        @Expose
        public long since = 0L;
        /**
         * The state per kind (LAPIS, UMBER, TUNGSTEN, VANGUARD) for the tabs of the window (/shoki corpsetracker). It is only counted since the tabs exist: corpses from before are only
         * in the totals above (tab All).
         */
        @Expose
        public java.util.Map<String, CorpseTypeStand> byType = new java.util.LinkedHashMap<>();

        /** Fill in missing parts of an old or damaged file */
        public void repair() {
            if (corpses == null) corpses = new java.util.LinkedHashMap<>();
            if (keysUsed == null) keysUsed = new java.util.LinkedHashMap<>();
            if (items == null) items = new java.util.LinkedHashMap<>();
            if (recent == null) recent = new java.util.ArrayList<>();
            if (source == null) source = CorpsePriceSource.SELL_ORDER;
            if (byType == null) byType = new java.util.LinkedHashMap<>();
            byType.values().removeIf(v -> v == null);
            for (CorpseTypeStand stand : byType.values()) stand.repair();
        }

        /** Everything to zero */
        public void clear() {
            corpses.clear();
            keysUsed.clear();
            keysCost = 0.0;
            keysSaved = 0;
            items.clear();
            itemsValue = 0.0;
            unpriced = 0;
            recent.clear();
            since = 0L;
            if (byType != null) byType.clear();
        }
    }

    /**
     * Mining > Map: the map of the Crystal Hollows and the places on it (requested by the user, 30.11.: "a Crystalhollows map of our own ... under Mining > Map", plus "Mark your own
     * founds"). The idea is Skyblocker's Crystal Hollows map (LGPL-3.0); the places and their colours are the same, the exchange via a server is deliberately missing. The work
     * is in {@link com.shokiteufel.shokimod.handler.CrystalMap}. Off by default.
     */
    public static class CrystalMapCategory {

        @ConfigOption(name = "Map", desc = "A Crystal Hollows map with the places you found. Forgotten on lobby change. /shoki sharechwaypoints posts them to party chat. Idea from Skyblocker.")
        @ConfigEditorInfoText
        public transient String about = "";

        @Expose
        @ConfigOption(name = "Show map", desc = "Shows the map in the Crystal Hollows: a dot per found place and an arrow for you. Move it in /shoki hud ('Crystal Hollows map').")
        @ConfigEditorBoolean
        public boolean showMap = false;

        @Expose
        @ConfigOption(name = "Mark your own founds", desc = "Marks a place where you stand when you reach it. A marked place never moves. You can also mark one by hand: /shoki chwaypoint add.")
        @ConfigEditorBoolean
        public boolean markOwnFinds = false;

        @Expose
        @ConfigOption(name = "Get Structure Coordinates from Chat", desc = "Marks places from coordinates other players post in chat. With only numbers, click the place name to save it. Only in the Crystal Hollows.")
        @ConfigEditorBoolean
        public boolean fromChat = false;

        @Expose
        @ConfigOption(name = "Show names in the world", desc = "Shows name and distance in blocks over every marked place, in its colour, through walls. Only in the Crystal Hollows.")
        @ConfigEditorBoolean
        public boolean worldNames = true;

        @Expose
        @ConfigOption(name = "Marker size", desc = "Size of a place on the map, in points. Small places (Fairy Grotto, King Yolkar and others) get half of it.")
        @ConfigEditorSlider(minValue = 3f, maxValue = 12f, minStep = 1f)
        public int markerSize = 6;

        // Position of the box, set via /shoki hud
        @Expose
        public float hudX = 0.02f;
        @Expose
        public float hudY = 0.30f;
        @Expose
        public float hudScale = 1.0f;
        @Expose
        public float hudAlpha = HUD_BACKGROUND;
    }

    public static class ForgeCategory {

        public static final int MAX_SLOTS = 7;
        /** The time window "shortly before the end" reaches up to here, in minutes */
        public static final int MAX_SHORTLY_MINUTES = 5;
        /** The advance warning comes at the earliest 10 seconds and at the latest 10 minutes before the end (in seconds) */
        public static final int MIN_ALERT_SECONDS = 10;
        public static final int MAX_ALERT_SECONDS = 600;
        /** The gap between two messages: 0 (none) up to 2 minutes, in seconds */
        public static final int MAX_GAP_SECONDS = 120;

        @ConfigOption(name = "Forge", desc = "Open the Forge window once (/call fred) to read your slots; the panel and alert then count down to the second. Move the panel in /shoki hud.")
        @ConfigEditorInfoText
        public transient String about = "";

        @Expose
        @ConfigOption(name = "Enabled", desc = "Remembers your Forge slots. Nothing else in this section works until it is on.")
        @ConfigEditorBoolean
        public boolean enabled = false;

        @ConfigOption(name = "Panel", desc = "The panel with the slots and their time: whether it shows, on which maps, and when.")
        @ConfigEditorAccordion(id = 100)
        public transient boolean panelFolder = false;

        @Expose
        @ConfigOption(name = "Show panel", desc = "The panel with the slots and their time. It stays away until the forge has been seen once. Move it with /shoki hud.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 100)
        public boolean showHud = true;

        @ConfigOption(name = "Maps", desc = "The maps the panel shows on. Nothing selected: every map. The same choice is in the HUD editor (/shoki hud) under Areas.")
        @ConfigEditorButton(buttonText = "Pick")
        @ConfigAccordionId(id = 100)
        public transient Runnable openMaps = () -> {
        };

        @Expose
        @ConfigOption(name = "Slots shown", desc = "How many slots the panel lists, counted from slot 1. Slots that are still locked are never listed.")
        @ConfigEditorSlider(minValue = 1f, maxValue = 7f, minStep = 1f)
        @ConfigAccordionId(id = 100)
        public int slots = MAX_SLOTS;

        @Expose
        @ConfigOption(name = "Only shortly before", desc = "Panel shows only while a slot has a few minutes left or is ready, with just those slots. A done slot stays 10 minutes. Off: always shown.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 100)
        public boolean onlyShortly = false;

        @Expose
        @ConfigOption(name = "Show it for the last", desc = "How many minutes before the end a slot shows up: 1 to 5. Only counts with 'Only shortly before' on.")
        @ConfigEditorSlider(minValue = 1f, maxValue = 5f, minStep = 1f)
        @ConfigAccordionId(id = 100)
        public int shortlyMinutes = MAX_SHORTLY_MINUTES;

        @Expose
        @ConfigOption(name = "Hud keeps open when done", desc = "With 'Only shortly before' on: a done slot stays in the panel as 'Ready!' until you collect it, instead of leaving after 10 minutes.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 100)
        public boolean keepOpenWhenDone = false;

        @ConfigOption(name = "Alert", desc = "A banner and a sound when a slot is almost done and when it is ready. Works on every map, the time comes from what the mod remembers.")
        @ConfigEditorAccordion(id = 101)
        public transient boolean alertFolder = false;

        @Expose
        @ConfigOption(name = "Forge alert", desc = "Warns about your forge slots: shortly before one is done and when it is ready. Needs 'Enabled' above. Works in SkyBlock only.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 101)
        public boolean alert = false;

        @Expose
        @ConfigOption(name = "Early warning", desc = "Warns before a slot is done, as long before as 'Warn before' says. Off: no early warning, only the one when it is ready.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 101)
        public boolean alertEarly = true;

        @Expose
        @ConfigOption(name = "Warn before", desc = "How long before a slot is done the early warning comes, in seconds: 10 (10 seconds) to 600 (10 minutes). Needs 'Early warning'.")
        @ConfigEditorSlider(minValue = 10f, maxValue = 600f, minStep = 5f)
        @ConfigAccordionId(id = 101)
        public int alertBeforeSeconds = 60;

        /**
         * Up to 2.4.7 the advance warning was set in minutes (0 = none, 1 to 5). The field is now only read so that old files
         * come along: {@link ModConfig#migrateForgeAlert} turns it into seconds and empties it - an empty field is not saved.
         */
        @Expose
        public Integer alertBeforeMinutes = null;

        @Expose
        @ConfigOption(name = "Alert when ready", desc = "Also warns the moment a slot is done.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 101)
        public boolean alertWhenReady = true;

        @Expose
        @ConfigOption(name = "Alert gap", desc = "At most one alert in this many seconds. Slots that finish meanwhile come in one alert (e.g. '3 slots are ready!'). 0: no limit.")
        @ConfigEditorSlider(minValue = 0f, maxValue = 120f, minStep = 5f)
        @ConfigAccordionId(id = 101)
        public int alertGapSeconds = 20;

        @Expose
        @ConfigOption(name = "Banner", desc = "Shows a banner with the alert. The design is picked in Alerts > Banner > Sandbox. Off: the alert only plays its sound.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 101)
        public boolean banner = true;

        /** The design of the banner - chosen in the sandbox (list "Use for") */
        @Expose
        public String bannerDesign = BannerDesign.ALERT_BAND;

        @Expose
        @ConfigOption(name = "Sound", desc = "Plays a sound with the alert, at the alert volume. Off: the alert stays silent.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 101)
        public boolean sound = true;

        @ConfigOption(name = "Sound file", desc = "Your own file from config/shokimod/sounds. Empty (No sound) plays the standard ping.")
        @ConfigEditorButton(buttonText = "Pick")
        @ConfigAccordionId(id = 101)
        public transient Runnable openSound = () -> {
        };

        @Expose
        public String soundFile = "";

        @ConfigOption(name = "Test alert", desc = "Shows the alert once, as it would come when a slot is almost done.")
        @ConfigEditorButton(buttonText = "Test")
        @ConfigAccordionId(id = 101)
        public transient Runnable test = () -> {
        };

        @ConfigOption(name = "Forget saved times", desc = "Wipes the remembered Forge slot times, useful after switching profile. They are read again later from the Forges list in your tab list.")
        @ConfigEditorButton(buttonText = "Forget")
        public transient Runnable forget = () -> {
        };

        /** The seven slots, slot 1 first. Always seven entries (see load) */
        @Expose
        public List<ForgeSlot> slotData = new ArrayList<>();

        @Expose
        public float hudX = 0.8f;
        @Expose
        public float hudY = 0.2f;
        @Expose
        public float hudScale = 1.0f;
        @Expose
        public float hudAlpha = HUD_BACKGROUND;
    }

    /**
     * Experience per skill and hour. Off by default, like every new function. The state is not in the file: it applies to the
     * session (see {@link com.shokiteufel.shokimod.handler.SkillXpTracker}), the file only holds the settings and the position of the box.
     */
    /**
     * Skill progress: level and progress of the skill that is currently gaining experience, with progress bar and overflow.
     *
     * The idea is SkyHanni (LGPL-2.1, "Skill Progress": display, Progress Bar, Overflow). The numbers come from the action bar ("+3.5 Mining
     * (12,345/40,000)" or "+1.1 Mining (48.39%)"), for the percentage form plus the level from the tab list widget and the menu of the
     * skills. What was last read stays saved between sessions.
     */
    public static class SkillProgressCategory {

        @ConfigOption(name = "Skill progress", desc = "Shows level and progress of the skill that just gained XP. With the percent action bar it needs the Skills tab widget (or /skills once).")
        @ConfigEditorInfoText
        public transient String about = "";

        @Expose
        @ConfigOption(name = "Enabled", desc = "Shows the skill progress panel.")
        @ConfigEditorBoolean
        public boolean enabled = false;

        @Expose
        @ConfigOption(name = "Show level", desc = "Puts your level in front: [35].")
        @ConfigEditorBoolean
        public boolean showLevel = true;

        @Expose
        @ConfigOption(name = "Use icon", desc = "Shows the skill's icon in front of the text.")
        @ConfigEditorBoolean
        public boolean useIcon = true;

        @Expose
        @ConfigOption(name = "Use skill name", desc = "Writes the skill's name after the gain: +12.4 Mining.")
        @ConfigEditorBoolean
        public boolean useSkillName = false;

        @Expose
        @ConfigOption(name = "Use percentage", desc = "Shows the progress as a percentage instead of experience.")
        @ConfigEditorBoolean
        public boolean usePercentage = false;

        @Expose
        @ConfigOption(name = "Show action left", desc = "Adds how many more actions of the size of your last gain it takes to reach the next level.")
        @ConfigEditorBoolean
        public boolean showActionLeft = false;

        @Expose
        @ConfigOption(name = "Hide in action bar", desc = "Cuts the skill gain out of the Hypixel action bar so it is not shown twice. Needs Skill progress. On from the start.")
        @ConfigEditorBoolean
        public boolean hideInActionBar = true;

        @Expose
        @ConfigOption(name = "Always show", desc = "Keeps the panel on screen for the last skill you gained in. Off: it shows for three seconds after every gain.")
        @ConfigEditorBoolean
        public boolean alwaysShow = false;

        @Expose
        @Category(name = "Progress bar", desc = "A bar under the text that fills with the progress to the next level.")
        public SkillBarCategory bar = new SkillBarCategory();

        @Expose
        @Category(name = "Overflow", desc = "Keeps counting skill levels past the cap (60 for most).")
        public SkillOverflowCategory overflow = new SkillOverflowCategory();

        // Position of the two boxes, set via /shoki hud
        @Expose
        public float hudX = 0.5f;
        @Expose
        public float hudY = 0.8f;
        @Expose
        public float hudScale = 1.0f;
        @Expose
        public float hudAlpha = HUD_BACKGROUND;
        @Expose
        public float barHudX = 0.5f;
        @Expose
        public float barHudY = 0.84f;
        @Expose
        public float barHudScale = 1.0f;
        @Expose
        public float barHudAlpha = HUD_BACKGROUND;

        /** What was last read, per skill (name in lower case): this way the state is already there before the first experience arrives */
        @Expose
        public Map<String, SkillInfo> skills = new HashMap<>();
        /** The skill that last gained experience */
        @Expose
        public String lastSkill = "";

        /** Level and experience of a skill, once up to the cap, once with overflow */
        public static class SkillInfo {
            @Expose
            public int level = 0;
            @Expose
            public long totalXp = 0L;
            @Expose
            public long currentXp = 0L;
            @Expose
            public long currentXpMax = 0L;
            @Expose
            public int overflowLevel = 0;
            @Expose
            public long overflowCurrentXp = 0L;
            @Expose
            public long overflowCurrentXpMax = 0L;
            @Expose
            public long overflowTotalXp = 0L;
            /** The last gain, as the bar wrote it ("12.4") */
            @Expose
            public String lastGain = "";
        }
    }

    /** Skill progress > Progress bar: the bar, its colour and its size */
    public static class SkillBarCategory {

        @ConfigOption(name = "Progress bar", desc = "A bar with your progress to the next level of the skill in the panel. Needs Skill progress. Move and resize it in /shoki hud.")
        @ConfigEditorInfoText
        public transient String about = "";

        @Expose
        @ConfigOption(name = "Enabled", desc = "Shows the progress bar.")
        @ConfigEditorBoolean
        public boolean enabled = false;

        @Expose
        @ConfigOption(name = "Chroma", desc = "Lets the bar run through the rainbow, like the chroma of SkyblockAddons. If it is on, the bar colour is ignored.")
        @ConfigEditorBoolean
        public boolean chroma = false;

        @Expose
        @ConfigOption(name = "Bar colour", desc = "The colour of the bar. Ignored while Chroma is on.")
        @ConfigEditorColour
        public String colour = ColourText.ofRgb(0xFF0000);

        @Expose
        @ConfigOption(name = "Width", desc = "How wide the bar is, in pixels.")
        @ConfigEditorSlider(minValue = 100f, maxValue = 1000f, minStep = 1f)
        public int width = 182;

        @Expose
        @ConfigOption(name = "Height", desc = "How high the bar is, in pixels.")
        @ConfigEditorSlider(minValue = 3f, maxValue = 15f, minStep = 1f)
        public int height = 6;
    }

    /** Skill progress > Overflow: where the levels above the cap are counted too */
    public static class SkillOverflowCategory {

        @ConfigOption(name = "Overflow", desc = "Skill levels past the cap keep counting. These switches choose where those levels show up.")
        @ConfigEditorInfoText
        public transient String about = "";

        @Expose
        @ConfigOption(name = "Display", desc = "Uses the overflow level and its progress in the skill progress panel.")
        @ConfigEditorBoolean
        public boolean inDisplay = false;

        @Expose
        @ConfigOption(name = "Progress bar", desc = "Fills the progress bar with the progress to the next overflow level.")
        @ConfigEditorBoolean
        public boolean inProgressBar = false;

        @Expose
        @ConfigOption(name = "Skill menu stack size", desc = "Shows the overflow level as the number on the skill items in the Your Skills menu.")
        @ConfigEditorBoolean
        public boolean inSkillMenuStackSize = false;

        @Expose
        @ConfigOption(name = "Skill menu tooltips", desc = "Shows the overflow level, its progress and the overflow experience in the tooltips of the skills in the Your Skills menu.")
        @ConfigEditorBoolean
        public boolean inSkillMenuTooltip = false;

        @Expose
        @ConfigOption(name = "Chat", desc = "Writes a level-up message into the chat and plays the level-up sound when you gain an overflow level.")
        @ConfigEditorBoolean
        public boolean inChat = false;
    }

    /**
     * Inventory: helpers for SkyBlock's windows - sorted as in SkyHanni. Bazaar and Auction House, sacks and pets each have a sub-tab with one folder per function
     * ({@link BazaarAuctionCategory}, {@link SacksCategory}, {@link PetsCategory}); the tab "Bazaar flips" is a folder in it (up to 2.4.14 a tab of its own at the top, it calculates what buy
     * and sell orders bring in: /shoki flipprofit), "Bazaar" the helpers for trading itself.
     */
    public static class InventoryCategory {

        @ConfigOption(name = "Inventory", desc = "Helpers for the windows of SkyBlock. Everything lives in the sub tabs on the left.")
        @ConfigEditorInfoText
        public transient String about = "";

        @Expose
        @Category(name = "Bazaar / Auction House", desc = "Everything for the Bazaar and the Auction House, one folder for each function.")
        public BazaarAuctionCategory bazaarAuction = new BazaarAuctionCategory();

        @Expose
        @Category(name = "Sacks & storage", desc = "Sack value, Sack overview, Chest value and the Hunting Box value.")
        public SacksCategory sacks = new SacksCategory();

        @Expose
        @Category(name = "Pets", desc = "The level number in the pet icon and the experience tooltip.")
        public PetsCategory pets = new PetsCategory();

        @Expose
        @Category(name = "Estimated Item Value", desc = "What the item under your mouse is worth, with reforge, stars and enchants.")
        public EstimatedItemValueCategory itemValue = new EstimatedItemValueCategory();

        @Expose
        @Category(name = "Toggle Enchants", desc = "Tap Left Shift over an item: its enchants fold into one line, e.g. Flash 5 [+14].")
        public EnchantFoldCategory enchantFold = new EnchantFoldCategory();

        // Separate function, not one of the 26.3 transition ones: not listed in Update263Scope and never paused by the 26.3 switch
        @Expose
        @Category(name = "NPC Shop Values", desc = "In NPC shops like SkyMart: best items in coins per Brass, Pest, Bit.")
        public ShopValueCategory shopValue = new ShopValueCategory();

        // Separate function, not one of the 26.3 transition ones: not listed in Update263Scope and never paused by the 26.3 switch
        @Expose
        @Category(name = "Heart perks", desc = "In the /hotm and /hotf windows: perks coloured by state, with their level.")
        public HeartPerksCategory heartPerks = new HeartPerksCategory();

        // Separate function, not one of the 26.3 transition ones: not listed in Update263Scope and never paused by the 26.3 switch
        @Expose
        @Category(name = "Stats tuning", desc = "In Stats Tuning: points per stat and the free points as small numbers.")
        public StatsTuningCategory statsTuning = new StatsTuningCategory();

        // Separate function, not one of the 26.3 transition ones: not listed in Update263Scope and never paused by the 26.3 switch
        @Expose
        @Category(name = "Chocolate Factory", desc = "In the /cf window: a box with chocolate, production, barn and more.")
        public ChocolateFactoryCategory chocolateFactory = new ChocolateFactoryCategory();

        // Separate function, not one of the 26.3 transition ones: not listed in Update263Scope and never paused by the 26.3 switch
        @Expose
        @Category(name = "Book level", desc = "A small level number on every enchanted book, in the book's rarity colour.")
        public BookLevelCategory bookLevel = new BookLevelCategory();

        // Separate function, not one of the 26.3 transition ones: not listed in Update263Scope and never paused by the 26.3 switch
        @Expose
        @Category(name = "Calendar real time", desc = "In the calendar: the real-life start date and time under 'Starts in:'.")
        public CalendarRealTimeCategory calendarRealTime = new CalendarRealTimeCategory();

        /*
         * Up to 2.11.8 each of these functions had a sub-tab of its own here; since 2.11.9 they live in bazaarAuction, sacks and pets. These fields only still exist so that
         * old files can be read (see migrateInventoryGroups). Once the content has been taken over, they are null and are no longer written.
         */
        @Expose
        public AuctionHouseHelpersCategory auctions = null;

        @Expose
        public BazaarHelpersCategory bazaar = null;

        @Expose
        public BazaarCategory flips = null;

        @Expose
        public RecipeCostCategory recipeCost = null;

        @Expose
        public ItemSearchCategory itemSearch = null;

        @Expose
        public SearchOverlayCategory searchOverlay = null;

        @Expose
        public QuickSearchCategory quickSearch = null;

        @Expose
        public AuctionDurationCategory auctionDuration = null;

        @Expose
        public PetLevelCategory petLevel = null;

        @Expose
        public PetExpTooltipCategory petExpTooltip = null;

        @Expose
        public SackValueCategory sackValue = null;

        @Expose
        public SackOverviewCategory sackOverview = null;

        @Expose
        public ChestValueCategory chestValue = null;

        @Expose
        public HuntingBoxValueCategory huntingBoxValue = null;
    }

    /**
     * Inventory > Bazaar / Auction House: everything about the Bazaar and the Auction House.
     *
     * Since 2.11.9 the functions for one topic are together in one sub-tab, one folder per function (the user's request, 5.12.: "it is slowly getting too many functions -
     * Bazaar / AH in a category of their own, so Inventory -> Bazaar / AH -> subcategories, the same for all pet functions and other repeating things"). Before that,
     * each function had a sub-tab of its own under Inventory. MoulConfig has no third level of tabs - hence folders (accordion) in one tab.
     *
     * Where the settings used to be (inventory.auctions, inventory.searchOverlay ...), there is now nothing: the old fields in {@link InventoryCategory} only still exist
     * so that old files can be read ({@link ModConfig#migrateInventoryGroups}); what is there moves over once.
     */
    public static class BazaarAuctionCategory {

        @ConfigOption(name = "Bazaar / Auction House", desc = "Bazaar and Auction House functions, one folder each: Bazaar flips, Recipe cost, Item search, Search overlay, Quick search and more.")
        @ConfigEditorInfoText
        public transient String about = "";

        @Expose
        @ConfigOption(name = "Auction house", desc = "Helpers for the auction house. Idea from SkyHanni.")
        @Accordion
        public AuctionHouseHelpersCategory auctions = new AuctionHouseHelpersCategory();

        @Expose
        @ConfigOption(name = "Bazaar", desc = "Helpers for buying and selling at the bazaar: purchase helper, order helper, best sell method and cancelled buy order clipboard. Idea from SkyHanni.")
        @Accordion
        public BazaarHelpersCategory bazaar = new BazaarHelpersCategory();

        @Expose
        @ConfigOption(name = "Bazaar flips", desc = "Buy and sell with your own orders: shows what the spread leaves after tax and how fast an item trades. List: /shoki flipprofit.")
        @Accordion
        public BazaarCategory flips = new BazaarCategory();

        @Expose
        @ConfigOption(name = "Recipe cost", desc = "In a recipe window: a box above it with the ingredient cost at the Bazaar, and a button to switch Instant Buy and Buy Order.")
        @Accordion
        public RecipeCostCategory recipeCost = new RecipeCostCategory();

        @Expose
        @ConfigOption(name = "Item search", desc = "A key that opens the Bazaar or Auction House search for the item under your mouse.")
        @Accordion
        public ItemSearchCategory itemSearch = new ItemSearchCategory();

        @Expose
        @ConfigOption(name = "Search overlay", desc = "In the Bazaar and Auction House: a search window with suggestions and recent searches instead of the sign. Idea from Skyblocker.")
        @Accordion
        public SearchOverlayCategory searchOverlay = new SearchOverlayCategory();

        @Expose
        @ConfigOption(name = "Quick search", desc = "Up to six saved-search buttons above the Bazaar and Auction House window. Click to search, right-click to change or remove; + adds one.")
        @Accordion
        public QuickSearchCategory quickSearch = new QuickSearchCategory();

        @Expose
        @ConfigOption(name = "Auction duration", desc = "In the 'Auction Duration' window: a button next to 'Custom Duration' for the longest time (14 days), so you need not type it.")
        @Accordion
        public AuctionDurationCategory auctionDuration = new AuctionDurationCategory();
    }

    /**
     * Inventory > Sacks & storage: sacks, storage and the Hunting Box.
     *
     * Since 2.11.9 the functions for one topic are together in one sub-tab, one folder per function (the user's request, 5.12.: "it is slowly getting too many functions -
     * Bazaar / AH in a category of their own, so Inventory -> Bazaar / AH -> subcategories, the same for all pet functions and other repeating things"). Before that,
     * each function had a sub-tab of its own under Inventory. MoulConfig has no third level of tabs - hence folders (accordion) in one tab.
     *
     * Where the settings used to be (inventory.auctions, inventory.searchOverlay ...), there is now nothing: the old fields in {@link InventoryCategory} only still exist
     * so that old files can be read ({@link ModConfig#migrateInventoryGroups}); what is there moves over once.
     */
    public static class SacksCategory {

        @ConfigOption(name = "Sacks & storage", desc = "Sacks and storage, one folder each: Sack value, Sack overview, Chest value and Hunting Box value.")
        @ConfigEditorInfoText
        public transient String about = "";

        @Expose
        @ConfigOption(name = "Sack value", desc = "In a sack window: a list of the most valuable items and the total value, with a button for Insta Sell or Sell Order. Idea from SkyHanni.")
        @Accordion
        public SackValueCategory sackValue = new SackValueCategory();

        @Expose
        @ConfigOption(name = "Sack overview", desc = "In the 'Sell Sacks Now' tooltip: every item beyond the best ten, ten per page. Arrow keys: turn the page, switch Insta Sell or Sell Order.")
        @Accordion
        public SackOverviewCategory sackOverview = new SackOverviewCategory();

        @Expose
        @ConfigOption(name = "Chest value", desc = "On an Ender Chest or backpack page: a list of the most valuable items there and the total value of the page.")
        @Accordion
        public ChestValueCategory chestValue = new ChestValueCategory();

        @Expose
        @ConfigOption(name = "Hunting Box value", desc = "In the Hunting Box: shard prices in descriptions, and a list of the page's shards with a total and a button for Insta Sell or Sell Order.")
        @Accordion
        public HuntingBoxValueCategory huntingBoxValue = new HuntingBoxValueCategory();
    }

    /**
     * Inventory > Pets: the pet functions in the windows.
     *
     * Since 2.11.9 the functions for one topic are together in one sub-tab, one folder per function (the user's request, 5.12.: "it is slowly getting too many functions -
     * Bazaar / AH in a category of their own, so Inventory -> Bazaar / AH -> subcategories, the same for all pet functions and other repeating things"). Before that,
     * each function had a sub-tab of its own under Inventory. MoulConfig has no third level of tabs - hence folders (accordion) in one tab.
     *
     * Where the settings used to be (inventory.auctions, inventory.searchOverlay ...), there is now nothing: the old fields in {@link InventoryCategory} only still exist
     * so that old files can be read ({@link ModConfig#migrateInventoryGroups}); what is there moves over once.
     */
    public static class PetsCategory {

        @ConfigOption(name = "Pets", desc = "Pet functions, one folder each: pet panel, level number, experience tooltip, max level alert, pet log and drop rarity.")
        @ConfigEditorInfoText
        public transient String about = "";

        @Expose
        @ConfigOption(name = "Pet level number", desc = "A small level number on every pet below its highest level, e.g. in the Pets menu. Idea from SkyHanni and Skyblocker.")
        @Accordion
        public PetLevelCategory petLevel = new PetLevelCategory();

        @Expose
        @ConfigOption(name = "Pet candy number", desc = "A small number on every pet with the Pet Candy used on it, e.g. in the Auction House, the Pets menu or a trade.")
        @Accordion
        public PetCandyCategory petCandy = new PetCandyCategory();

        @Expose
        @ConfigOption(name = "Pet exp tooltip", desc = "Hold Shift over a pet: its description shows how much experience it has towards level 100 (or 200). Idea from SkyHanni.")
        @Accordion
        public PetExpTooltipCategory petExpTooltip = new PetExpTooltipCategory();

        /** The pet box: up to 2.12.6 a tab of its own "Pet" in the HUD, since 2.12.7 here (the user's request, 6.12.: all pet functions in one tab) */
        @Expose
        @ConfigOption(name = "Pet panel", desc = "Shows your active pet: name, level and progress to the next level. Progress updates when you open the pet menu. Move it in /shoki hud.")
        @Accordion
        public PetHudCategory petHud = new PetHudCategory();

        /** The message at max level: up to 2.12.6 a tab of its own "Pet maxed" under Alerts, since 2.12.7 here */
        @Expose
        @ConfigOption(name = "Pet maxed", desc = "Announces a pet reaching its highest level, with what levelling it brought. Ported from Feesh.")
        @Accordion
        public PetMaxCategory petMax = new PetMaxCategory();

        /** The pet log: up to 2.12.6 in the Logs tab, since 2.12.7 here (the Logs tab still shows up when searching for "log") */
        @Expose
        @ConfigOption(name = "Pet log", desc = "Writes what the mod reads about your pets into logs/shokimod-pet.log next to latest.log. Hand it over when the panel shows the wrong pet.")
        @ConfigEditorBoolean
        public boolean petLog = false;

        /** The rarity in the message about a pet drop: up to 2.12.7 under Chat > Rare Drop Messages, since 2.12.8 here. It works through the chat rewriting (chat/ChatRewrites) */
        @Expose
        @ConfigOption(name = "Pet Drop Rarity", desc = "Shows the rarity in the pet drop message, e.g. PET DROP! EPIC Slug (+1300). Also for pets you catch, claim or hear about. Idea from SkyHanni.")
        @ConfigEditorBoolean
        public boolean petRarity = false;
    }

    /**
     * Inventory > Pet level number: for every pet that is not yet at its max level, a small number with the level in the icon (requested by the user, 1.12., screenshot of the pet menu:
     * "for the pets that are not max lvl yet, the level number should be shown small in the icon; SH or Skyblocker had that"). Both have it (SkyHanni: Item Number "Pet
     * level", Skyblocker: PetLevelAdder). The name in the slot is read ({@link com.shokiteufel.shokimod.handler.PetLevelNumbers}). Off by default.
     */
    public static class PetLevelCategory {

        @ConfigOption(name = "Pet level number", desc = "Shows the level in the bottom right corner of every pet below its highest level, in any window with slots, e.g. the Pets menu.")
        @ConfigEditorInfoText
        public transient String about = "";

        @Expose
        @ConfigOption(name = "Enabled", desc = "Show the level on pets that are not on their highest level yet.")
        @ConfigEditorBoolean
        public boolean enabled = false;
    }

    /**
     * Inventory > Pet candy number: the Pet Candy used on a pet as a small number in its icon (requested by the user, 22.12.: shown in the auction house, the pet menu and
     * the trade window). Read from the pet's own data ({@link com.shokiteufel.shokimod.handler.PetCandyNumbers}). Off by default.
     */
    public static class PetCandyCategory {

        @ConfigOption(name = "Pet candy number", desc = "Shows how many Pet Candy were used on a pet in the top left corner of its icon, in any window with slots, e.g. the Auction House, the Pets menu or a trade.")
        @ConfigEditorInfoText
        public transient String about = "";

        @Expose
        @ConfigOption(name = "Enabled", desc = "Show the used Pet Candy on pets. A pet without candy gets no number.")
        @ConfigEditorBoolean
        public boolean enabled = false;

        @Expose
        @ConfigOption(name = "Only tooltip candy", desc = "Only number pets whose tooltip says \"Pet Candy Used\". The game leaves that line out on most max level pets.")
        @ConfigEditorBoolean
        public boolean onlyTooltip = false;
    }

    /**
     * Inventory > Calendar real time: below "Starts in: ..." in the calendar window it says when the event starts in real time (requested by the user, 1.12.: "in SkyBlock Calendar it always says
     * Event starts in xh ... SH also showed below it when it starts in real life; can you copy that"). Skyblocker has the line ("Date Calculator"), SkyHanni does
     * not. The calculation is in {@link com.shokiteufel.shokimod.util.CalendarDates}, the insertion in {@link com.shokiteufel.shokimod.handler.CalendarRealTime}. Off by default.
     */
    public static class CalendarRealTimeCategory {

        @ConfigOption(name = "Calendar real time", desc = "Under 'Starts in:' of an event in the SkyBlock calendar, a grey line shows the start in your computer's time zone. Can be a few seconds off.")
        @ConfigEditorInfoText
        public transient String about = "";

        @Expose
        @ConfigOption(name = "Enabled", desc = "Show the real-life date under \"Starts in:\" in the calendar.")
        @ConfigEditorBoolean
        public boolean enabled = false;

        @Expose
        @ConfigOption(name = "24-hour clock", desc = "On: \"07:55\", \"19:55\". Off: \"7:55 AM\", \"7:55 PM\".")
        @ConfigEditorBoolean
        public boolean hour24 = true;
    }

    /**
     * Inventory > Hunting Box value: the prices of the shards in the Hunting Box (requested by the user, 28.11.: "in the Hunting Box the price of the shards should be shown on the item as
     * Insta Sell and Sell Order; plus to the left of the window a Hunting Box Value for the page, this time of all shards, and a Total Price with a button for Insta Sell or Sell Order,
     * and again a glow when you point at the shard in the display"). What is in the window is read ({@link com.shokiteufel.shokimod.handler.HuntingBoxValue}). Off by default.
     */
    public static class HuntingBoxValueCategory {

        @ConfigOption(name = "Hunting Box value", desc = "Shows shard prices (Insta Sell, Sell Order) in the Hunting Box and a list of the page's shards with totals. The title button switches price.")
        @ConfigEditorInfoText
        public transient String about = "";

        @Expose
        @ConfigOption(name = "Enabled", desc = "Show the prices and the list in the Hunting Box.")
        @ConfigEditorBoolean
        public boolean enabled = false;

        @Expose
        @ConfigOption(name = "Price in description", desc = "Add the Insta Sell and Sell Order price to the description of every shard in the Hunting Box. Only counts while Enabled is on.")
        @ConfigEditorBoolean
        public boolean tooltip = true;

        @Expose
        @ConfigOption(name = "Price", desc = "Which Bazaar price the list and total use: Insta Sell (right now) or Sell Order (more coins, waits for a buyer).")
        @ConfigEditorDropdown
        public SackValueMode mode = SackValueMode.INSTANT_SELL;

        @Expose
        @ConfigOption(name = "Position", desc = "Left of the window: list next to the Hunting Box window at any GUI scale. Where I put it: the place set in /shoki hud ('Hunting Box value').")
        @ConfigEditorDropdown
        public ShopValuePosition position = ShopValuePosition.LEFT_OF_WINDOW;

        // Position of the box, set via /shoki hud (applies with "Where I put it", and always in the HUD editor)
        @Expose
        public float hudX = 0.02f;
        @Expose
        public float hudY = 0.20f;
        @Expose
        public float hudScale = 1.0f;
        @Expose
        public float hudAlpha = HUD_BACKGROUND;
    }

    /**
     * Inventory > Book level: for every enchanted book a small number with the level in the colour of the rarity (requested by the user, 28.11.: "for books there should be
     * a small number of the level at the icon, in the colour of the book's rarity"). What lies in the slot is read ({@link com.shokiteufel.shokimod.handler.BookLevels}). Off
     * by default.
     */
    public static class BookLevelCategory {

        @ConfigOption(name = "Book level", desc = "Shows the level in the bottom right of every enchanted book, in its rarity colour. Books with several enchantments get none.")
        @ConfigEditorInfoText
        public transient String about = "";

        @Expose
        @ConfigOption(name = "Enabled", desc = "Show the level on enchanted books.")
        @ConfigEditorBoolean
        public boolean enabled = false;
    }

    /** Which Bazaar price counts for the contents of a sack */
    public enum SackValueMode {
        INSTANT_SELL("Insta Sell"),
        SELL_ORDER("Sell Order");

        private final String label;

        SackValueMode(String label) {
            this.label = label;
        }

        /** The other kind - clicking the button in the box switches to it */
        public SackValueMode other() {
            return this == INSTANT_SELL ? SELL_ORDER : INSTANT_SELL;
        }

        @Override
        public String toString() {
            return label;
        }
    }

    /**
     * Inventory > Sack value: a list next to a sack's window with the most valuable entries and the total (requested by the user, 28.11.: "when you are in the sack, there should be a list on the left
     * side ... from expensive to cheaper, top 10, with a button for Insta Sell and Sell Order, Total Value below; hovering over an entry makes it light up
     * in the sack"). What is in the window is read ({@link com.shokiteufel.shokimod.handler.SackValue}). Off by default.
     */
    public static class SackValueCategory {

        @ConfigOption(name = "Sack value", desc = "Next to a sack window: the most valuable items and the total value. The title button switches Insta Sell and Sell Order.")
        @ConfigEditorInfoText
        public transient String about = "";

        @Expose
        @ConfigOption(name = "Enabled", desc = "Show the list next to the sack windows.")
        @ConfigEditorBoolean
        public boolean enabled = false;

        @Expose
        @ConfigOption(name = "Price", desc = "Which Bazaar price counts: Insta Sell (right now) or Sell Order (more coins, waits for a buyer). You can also click the box's title button.")
        @ConfigEditorDropdown
        public SackValueMode mode = SackValueMode.INSTANT_SELL;

        @Expose
        @ConfigOption(name = "Entries", desc = "How many items the list shows, the most valuable first. The total always counts every item in the sack.")
        @ConfigEditorSlider(minValue = 3f, maxValue = 20f, minStep = 1f)
        public int entries = 10;

        @Expose
        @ConfigOption(name = "Auction House prices", desc = "Items with no Bazaar price are valued at their lowest BIN. One listing is not a market; big stacks can be off. Also used by Sack overview.")
        @ConfigEditorBoolean
        public boolean auctionPrices = false;

        @Expose
        @ConfigOption(name = "Position", desc = "Left of the window: list next to the sack window at any GUI scale. Where I put it: the place set in /shoki hud ('Sack value').")
        @ConfigEditorDropdown
        public ShopValuePosition position = ShopValuePosition.LEFT_OF_WINDOW;

        @Expose
        @ConfigOption(name = "Stored value on Shift", desc = "In a sack, hold Shift while hovering an item: its tooltip adds what everything stored of it is worth (Insta Sell, Sell Order, NPC Sell). Works without the list above.")
        @ConfigEditorBoolean
        public boolean storedValueOnShift = false;

        // Position of the box, set via /shoki hud (applies with "Where I put it", and always in the HUD editor)
        @Expose
        public float hudX = 0.02f;
        @Expose
        public float hudY = 0.20f;
        @Expose
        public float hudScale = 1.0f;
        @Expose
        public float hudAlpha = HUD_BACKGROUND;
    }

    /**
     * Inventory > Sack overview: in the tooltip of "Sell Sacks Now" in the Bazaar, all further entries are listed below Hypixel's ten best ones, ten per page (requested by the user, 4.12.: "show all
     * items from Other, so that there are 10 per page and you go to page 2 with the arrow keys ... and switch from Insta Sell to Sell Order"). The entries come from the sacks that
     * have been opened ({@link com.shokiteufel.shokimod.handler.SackOverview}). Off by default.
     */
    public static class SackOverviewCategory {

        @ConfigOption(name = "Sack overview", desc = "In the 'Sell Sacks Now' tooltip: all items of your opened sacks beyond the best ten, ten per page. Arrow keys: page and price type. Idea from Skysoft and SkyHanni.")
        @ConfigEditorInfoText
        public transient String about = "";

        @Expose
        @ConfigOption(name = "Enabled", desc = "Add the list of other items to the tooltip of 'Sell Sacks Now', and remember the sacks you open.")
        @ConfigEditorBoolean
        public boolean enabled = false;

        @Expose
        @ConfigOption(name = "Price", desc = "Which Bazaar price counts in the list: Insta Sell or Sell Order. The up and down arrow keys switch it while you point at 'Sell Sacks Now'.")
        @ConfigEditorDropdown
        public SackValueMode mode = SackValueMode.INSTANT_SELL;

        @Expose
        @ConfigOption(name = "Mark missing sacks", desc = "In the 'Sack of Sacks' window (/sacks): a red square behind every sack you have not opened yet, so you see what the list lacks.")
        @ConfigEditorBoolean
        public boolean markMissing = true;

        @Expose
        @ConfigOption(name = "Items per page", desc = "How many items one page of the list shows in the tooltip of 'Sell Sacks Now' (5 to 20). The left and right arrow keys turn the page.")
        @ConfigEditorSlider(minValue = 5f, maxValue = 20f, minStep = 1f)
        public int pageSize = 10;

        @Expose
        @ConfigOption(name = "Refresh key", desc = "While you point at 'Sell Sacks Now': opens /pv of SkyBlockPv or BetterPV, reads all your sacks there and goes back to the Bazaar by itself. P until you pick another.")
        @ConfigEditorKeybind(defaultKey = com.mojang.blaze3d.platform.InputConstants.KEY_P)
        public int refreshKey = com.mojang.blaze3d.platform.InputConstants.KEY_P;

        /** Is a key chosen? "None" is -1. Since 26.3 the letters begin at 4, so a key is everything above zero */
        public boolean hasRefreshKey() {
            return refreshKey > 0;
        }
    }

    /**
     * Inventory > Auction duration: in the "Auction Duration" window there is a button for the longest time next to "Custom Duration" (requested by the user, 4.12.: "a button to put items
     * into the AH for 14 days - 2 Days is the highest normal button, for Max you have to press Custom and enter the time on a sign"). Off by default.
     */
    public static class AuctionDurationCategory {

        @ConfigOption(name = "Auction duration", desc = "A lapis block next to 'Custom Duration' in the 'Auction Duration' window picks the longest time and types the days. You still press Enter. Idea from Skyblocker.")
        @ConfigEditorInfoText
        public transient String about = "";

        @Expose
        @ConfigOption(name = "Enabled", desc = "Show the button in the 'Auction Duration' window.")
        @ConfigEditorBoolean
        public boolean enabled = false;

        @Expose
        @ConfigOption(name = "Days", desc = "How many days the button picks. 14 is the longest time the Auction House allows; the highest normal button is 2 days, so 3 to 14.")
        @ConfigEditorSlider(minValue = 3f, maxValue = 14f, minStep = 1f)
        public int days = 14;
    }

    /**
     * Inventory > Search overlay: instead of the search sign in the Bazaar or the Auction House, a window opens with the input field, suggestions to click and the recent searches
     * (requested by the user, 5.12., with the screenshot of Skyblocker's setting "AH/BZ Search Overlay": "please adopt it"). Off by default, can be switched on separately in three places.
     * Without Skyblocker's museum (the mod lacks the list of donations) and without its commands, pet level and stars.
     */
    public static class SearchOverlayCategory {

        @ConfigOption(name = "Search overlay", desc = "Opens a search window instead of the sign in the Bazaar and Auction House. Enter searches. Do not switch it on in both mods at once. Idea from Skyblocker.")
        @ConfigEditorInfoText
        public transient String about = "";

        @Expose
        @ConfigOption(name = "Enable for Bazaar", desc = "Show the search window when searching in the Bazaar.")
        @ConfigEditorBoolean
        public boolean enableBazaar = false;

        @Expose
        @ConfigOption(name = "Enable for Auction House", desc = "Show the search window when searching in the Auction House.")
        @ConfigEditorBoolean
        public boolean enableAuctionHouse = false;

        @Expose
        @ConfigOption(name = "Enable for Ironman Cosmetics Auction House", desc = "Show the search window when searching in the Cosmetics Auction House.")
        @ConfigEditorBoolean
        public boolean enableIronmanAuctionHouse = false;

        @Expose
        @ConfigOption(name = "Keep previous searches", desc = "Keep the text that is already on the sign when the window opens, instead of starting empty.")
        @ConfigEditorBoolean
        public boolean keepPreviousSearches = false;

        @Expose
        @ConfigOption(name = "Max suggestions", desc = "How many suggestions the window shows under the input. 0 shows none. Names that start with your text come first.")
        @ConfigEditorSlider(minValue = 0f, maxValue = 10f, minStep = 1f)
        public int maxSuggestions = 3;

        @Expose
        @ConfigOption(name = "History length", desc = "How many of your recent searches the window shows (and keeps) for each place. 0 shows none.")
        @ConfigEditorSlider(minValue = 0f, maxValue = 10f, minStep = 1f)
        public int historyLength = 3;

        /** The recent searches in the Bazaar, newest first. Only stored, not shown in the settings */
        @Expose
        public List<String> bazaarHistory = new ArrayList<>();

        /** The recent searches in the Auction House (also in the cosmetics Auction House), newest first. Only stored, not shown in the settings */
        @Expose
        public List<String> auctionHistory = new ArrayList<>();
    }

    /**
     * Inventory > Quick search: above the Bazaar and Auction House window up to six buttons with saved searches (requested by the user, 5.12.: "up to 6 buttons that you can
     * label yourself, with autocomplete like in the new item search, and the button should take over the item's icon"; an empty slot is a "+"). Off by default,
     * can be switched on separately in two places; one list of its own per place.
     */
    public static class QuickSearchCategory {

        @ConfigOption(name = "Quick search", desc = "Up to six buttons above the Bazaar and Auction House window. Click searches (/bz or /ahs), right-click changes or removes. + adds a button.")
        @ConfigEditorInfoText
        public transient String about = "";

        @Expose
        @ConfigOption(name = "Enable for Bazaar", desc = "Show the buttons above the windows of the Bazaar.")
        @ConfigEditorBoolean
        public boolean enableBazaar = false;

        @Expose
        @ConfigOption(name = "Enable for Auction House", desc = "Show the buttons above the windows of the Auction House.")
        @ConfigEditorBoolean
        public boolean enableAuctionHouse = false;

        @Expose
        @ConfigOption(name = "Max suggestions", desc = "How many suggestions show under the name when you add or change a button. Names that start with your text come first.")
        @ConfigEditorSlider(minValue = 1f, maxValue = 10f, minStep = 1f)
        public int maxSuggestions = 6;

        /** The buttons in the Bazaar, from left to right (at most six). Only stored, not shown in the settings */
        @Expose
        public List<String> bazaarButtons = new ArrayList<>();

        /** The buttons in the Auction House, from left to right (at most six). Only stored, not shown in the settings */
        @Expose
        public List<String> auctionButtons = new ArrayList<>();
    }

    /** Which price is used to calculate the items a visitor asks for (Garden > Visitor chat) */
    public enum VisitorPriceSource {
        NPC("NPC"),
        INSTA_BUY("Insta Buy");

        private final String label;

        VisitorPriceSource(String label) {
            this.label = label;
        }

        @Override
        public String toString() {
            return label;
        }
    }

    /**
     * Garden > Visitor chat: hide the visitors' speech lines, show the rewards after "OFFER ACCEPTED" in one line followed by the coins per Copper (requested by the user, 4.12.: "SH had
     * a function to hide visitor messages and get the reward listed more briefly, please copy it, so that you can set that after the Copper value it says how many coins
     * you paid per Copper, adjustable to material price NPC or Insta Buy, basis NPC"). Off by default.
     */
    public static class GardenVisitorChatCategory {

        @ConfigOption(name = "Visitor chat", desc = "Garden chat: 'Hide chat' hides visitor lines, 'Compact rewards' makes rewards one line, 'Coins per Brass' adds the price per Brass. Idea from SkyHanni.")
        @ConfigEditorInfoText
        public transient String about = "";

        @Expose
        @ConfigOption(name = "Enabled", desc = "Turn the visitor chat helpers on. Each one below can still be switched off by itself.")
        @ConfigEditorBoolean
        public boolean enabled = false;

        @Expose
        @ConfigOption(name = "Hide chat", desc = "Hides the lines visitors say. Jacob and other fixed NPCs stay. Only works for visitors the mod knows (open window, tab list).")
        @ConfigEditorBoolean
        public boolean hideChat = true;

        @Expose
        @ConfigOption(name = "Compact rewards", desc = "Show OFFER ACCEPTED, REWARDS and the reward lines as one line. Point at it to read the original lines.")
        @ConfigEditorBoolean
        public boolean compactRewards = true;

        @Expose
        @ConfigOption(name = "Coins per Brass", desc = "Behind the Brass in the short line: coins paid per Brass (required items at their price, divided by the Brass). Needs 'Compact rewards'.")
        @ConfigEditorBoolean
        public boolean coinsPerCopper = true;

        @Expose
        @ConfigOption(name = "Count extra items", desc = "Counts the reward's extra items (Honey Jar, Gold Essence) off the cost in coins per Brass. Items without a known price are left out.")
        @ConfigEditorBoolean
        public boolean valueExtraItems = true;

        @Expose
        @ConfigOption(name = "Show Garden Experience", desc = "Keep the Garden Experience in the short line.")
        @ConfigEditorBoolean
        public boolean showGardenExp = true;

        @Expose
        @ConfigOption(name = "Show Farming XP", desc = "Keep the Farming XP in the short line.")
        @ConfigEditorBoolean
        public boolean showFarmingXp = true;

        @Expose
        @ConfigOption(name = "Show Brass", desc = "Keep the Brass (with the coins per Brass) in the short line.")
        @ConfigEditorBoolean
        public boolean showCopper = true;

        @Expose
        @ConfigOption(name = "Show Bits", desc = "Keep the Bits in the short line.")
        @ConfigEditorBoolean
        public boolean showBits = true;

        @Expose
        @ConfigOption(name = "Show extra items", desc = "Keep the extra rewards (items like Honey Jar or Gold Essence) in the short line.")
        @ConfigEditorBoolean
        public boolean showExtraItems = true;

        @Expose
        @ConfigOption(name = "Coins per Brass in Accept Offer", desc = "In the Accept Offer tooltip: coins per Brass the visitor costs you, in brackets after the Brass. Hidden while a price is unknown.")
        @ConfigEditorBoolean
        public boolean copperRateInTooltip = true;

        @Expose
        @ConfigOption(name = "Price", desc = "Price used for the required items. NPC: what an NPC pays (Bazaar price if it has none). Insta Buy: what you pay at the Bazaar right now.")
        @ConfigEditorDropdown
        public VisitorPriceSource priceSource = VisitorPriceSource.NPC;
    }

    /**
     * Inventory > Heart perks: in the Heart of the Mountain and Heart of the Forest windows the perks get a coloured background and carry their level (requested by the user, 4.12.: "with SH or
     * Skyblocker the skills were highlighted in /hotm and /hotf and the level of the perk was shown too, please adopt that as well"). Off by default.
     */
    public static class EnchantFoldCategory {

        @ConfigOption(name = "Toggle Enchants", desc = "Tap Left Shift while the mouse is over an item to fold its enchants into one line: the ultimate enchant and how many others there are, e.g. Flash 5 [+14]. Tap again to unfold. The choice applies to every item and is kept.")
        @ConfigEditorInfoText
        public transient String about = "";

        @Expose
        @ConfigOption(name = "Enabled", desc = "Left Shift folds and unfolds the enchants in item descriptions. Shift-clicking an item does not count as a tap.")
        @ConfigEditorBoolean
        public boolean enabled = false;

        /** Whether the enchants are folded right now; changed with Left Shift */
        @Expose
        public boolean collapsed = false;
    }

    public static class HeartPerksCategory {

        @ConfigOption(name = "Heart perks", desc = "In the /hotm and /hotf windows each perk gets a colour square (grey locked, green enabled, red off) and a small level number. Idea from SkyHanni.")
        @ConfigEditorInfoText
        public transient String about = "";

        @Expose
        @ConfigOption(name = "Enabled", desc = "Colour the perks and show their level in the Heart of the Mountain and Heart of the Forest windows.")
        @ConfigEditorBoolean
        public boolean enabled = false;

        @Expose
        @ConfigOption(name = "Highlight perks", desc = "The coloured square behind each perk: dark grey = not unlocked yet, green = enabled (or the ability you selected), red = off.")
        @ConfigEditorBoolean
        public boolean highlight = true;

        @Expose
        @ConfigOption(name = "Show level", desc = "A small yellow number with the level in the corner of every enabled perk that is not on its highest level yet (like SkyHanni).")
        @ConfigEditorBoolean
        public boolean level = true;

        @Expose
        @ConfigOption(name = "Show max level", desc = "Also show the level of a perk on its highest level, in gold (like Skyblocker does). Off: a perk without a number is a finished one.")
        @ConfigEditorBoolean
        public boolean maxLevel = false;
    }

    /**
     * Inventory > Stats tuning: in the "Stats Tuning" window each stat has a small number with the points in it, and the item with the free points shows their number (requested by the user,
     * 5.12.: "in SH there is a Tuning Overlay that shows how many points you have distributed per stat and how many you still have free"). Off by default.
     */
    public static class StatsTuningCategory {

        @ConfigOption(name = "Stats tuning", desc = "In the Stats Tuning window: a small number per stat with the points put into it, and a gold number for the free points. Idea from SkyHanni and Skyblocker.")
        @ConfigEditorInfoText
        public transient String about = "";

        @Expose
        @ConfigOption(name = "Enabled", desc = "Show the points in the Stats Tuning window.")
        @ConfigEditorBoolean
        public boolean enabled = false;

        @Expose
        @ConfigOption(name = "Points per stat", desc = "A small white number on every stat: the points you have put into it.")
        @ConfigEditorBoolean
        public boolean assigned = true;

        @Expose
        @ConfigOption(name = "Free points", desc = "A small gold number on the item that tells how many tuning points you still have free.")
        @ConfigEditorBoolean
        public boolean free = true;

        @Expose
        @ConfigOption(name = "Show zero", desc = "Also write a 0 where there are no points. Off: a stat without points stays empty (like Skyblocker; SkyHanni shows the 0).")
        @ConfigEditorBoolean
        public boolean showZero = false;
    }

    /**
     * Inventory > Chocolate Factory: in the /cf window there is a box with the factory's numbers (requested by the user, 5.12.: "in the Chocolate Factory the numbers should be shown as with SH:
     * how many Tower Charges you have, how many Hitmans you can collect etc., everything from SH"). Off by default.
     */
    public static class ChocolateFactoryCategory {

        @ConfigOption(name = "Chocolate Factory", desc = "A box next to the /cf window with your chocolate, production, barn, Time Tower charges, leaderboard place and Rabbit Hitman. Idea from SkyHanni.")
        @ConfigEditorInfoText
        public transient String about = "";

        @Expose
        @ConfigOption(name = "Show stats", desc = "Switches the Chocolate Factory on: the box with the numbers, in the /cf window, and the numbers on the icons.")
        @ConfigEditorBoolean
        public boolean enabled = false;

        @Expose
        @ConfigOption(name = "Icon numbers", desc = "A small number on the icons in /cf: employee level (rank colour), upgrade tier and prestige; a green tick means max. Idea from SkyHanni.")
        @ConfigEditorBoolean
        public boolean iconNumbers = true;

        @Expose
        @ConfigOption(name = "Production", desc = "The chocolate per second, minute, hour and day.")
        @ConfigEditorBoolean
        public boolean production = true;

        @Expose
        @ConfigOption(name = "Barn", desc = "How many rabbits are in the barn, of how many.")
        @ConfigEditorBoolean
        public boolean barn = true;

        @Expose
        @ConfigOption(name = "Time Tower", desc = "How many Time Tower charges you have (also while it is running) and when it is full.")
        @ConfigEditorBoolean
        public boolean timeTower = true;

        @Expose
        @ConfigOption(name = "Leaderboard", desc = "Your place in the chocolate leaderboard.")
        @ConfigEditorBoolean
        public boolean leaderboard = true;

        @Expose
        @ConfigOption(name = "Rabbit Hitman", desc = "The eggs to collect, open slots and cooldowns of the Rabbit Hitman. Open the Rabbit Hitman window once to refresh the eggs.")
        @ConfigEditorBoolean
        public boolean hitman = true;

        // Fixed position of the box: it is not in the HUD editor (SafariHud.Panel#editable), the values apply as they are
        @Expose
        public float hudX = 0.02f;
        @Expose
        public float hudY = 0.12f;
        @Expose
        public float hudScale = 1.0f;
        @Expose
        public float hudAlpha = HUD_BACKGROUND;
    }

    /**
     * Inventory > Pet exp tooltip: if you hold Shift over a pet, its description says how much experience it already has beyond level 100 (or 200) (requested by the user,
     * 3.12.: "with one mod there should be a display of how much EXP the pet has from Lvl 100, as soon as you hover over a pet and press Shift"). Modelled on SkyHanni's
     * PetExpTooltip; the numbers come from the mod's pet tables ({@link com.shokiteufel.shokimod.handler.PetExpTooltip}). Off by default.
     */
    public static class PetExpTooltipCategory {

        @ConfigOption(name = "Pet exp tooltip", desc = "Hold Shift over a pet: its progress to level 100 in percent and an experience bar. Dragons that go on to level 200 show it after. Idea from SkyHanni.")
        @ConfigEditorInfoText
        public transient String about = "";

        @Expose
        @ConfigOption(name = "Enabled", desc = "Add the experience lines to the description of pets.")
        @ConfigEditorBoolean
        public boolean enabled = false;

        @Expose
        @ConfigOption(name = "Show always", desc = "Show the lines without holding Shift.")
        @ConfigEditorBoolean
        public boolean showAlways = false;
    }

    /**
     * Inventory > Chest value: a list next to the open page of an Ender Chest or a backpack with the most valuable items and the total of this page (requested by the
     * user, 3.12.: "when you have an Ender Chest open, you should see the Total Value of the chest, so that only the active chest page is shown, on the left side of the
     * Chest overlay"). What is in the window is read ({@link com.shokiteufel.shokimod.handler.ChestValue}), calculated with the calculator of Estimated Item Value. Off by default.
     */
    public static class ChestValueCategory {

        @ConfigOption(name = "Chest value", desc = "Next to an Ender Chest page or backpack: the most valuable items of that page and its total value. Uses Estimated Item Value. Idea from SkyHanni.")
        @ConfigEditorInfoText
        public transient String about = "";

        @Expose
        @ConfigOption(name = "Enabled", desc = "Show the list next to Ender Chest and backpack pages.")
        @ConfigEditorBoolean
        public boolean enabled = false;

        @Expose
        @ConfigOption(name = "Entries", desc = "How many items the list shows, the most valuable first; 0 shows only the total. The total always counts every item on the page.")
        @ConfigEditorSlider(minValue = 0f, maxValue = 20f, minStep = 1f)
        public int entries = 10;

        @Expose
        @ConfigOption(name = "Position", desc = "Left of the window: list next to the chest window at any GUI scale. Where I put it: the place set in /shoki hud ('Chest value').")
        @ConfigEditorDropdown
        public ShopValuePosition position = ShopValuePosition.LEFT_OF_WINDOW;

        // Position of the box, set via /shoki hud (applies with "Where I put it", and always in the HUD editor)
        @Expose
        public float hudX = 0.02f;
        @Expose
        public float hudY = 0.20f;
        @Expose
        public float hudScale = 1.0f;
        @Expose
        public float hudAlpha = HUD_BACKGROUND;
    }

    /**
     * Inventory > Item search: a key that opens the search in the Bazaar or the Auction House for the item under the pointer (requested by the user, 28.11.: "a BZ/AH search
     * connected to a hotkey; on the item you are currently hovering over, the BZ or AH search for it should open"). The choice between the two is made by {@link
     * com.shokiteufel.shokimod.handler.ItemSearch}. No key by default, so off.
     */
    public static class ItemSearchCategory {

        @ConfigOption(name = "Item search", desc = "Point at an item in any window and press the search key: opens the Bazaar search (/bz) if sold there, else the Auction House (/ahs).")
        @ConfigEditorInfoText
        public transient String about = "";

        @Expose
        @ConfigOption(name = "Search key", desc = "The key that searches the item under your mouse. Pick one that does nothing else in windows (not Q, E or the number keys).")
        @ConfigEditorKeybind(defaultKey = -1)
        public int searchKey = -1;

        /** Has a key been chosen? (Values below 32 are not keys) */
        public boolean hasKey() {
            return searchKey >= 32;
        }
    }

    /** Which Bazaar price counts for the ingredients of a recipe */
    public enum RecipeCostMode {
        INSTANT_BUY("Insta Buy"),
        BUY_ORDER("Buy Order");

        private final String label;

        RecipeCostMode(String label) {
            this.label = label;
        }

        /** The other kind - clicking the button in the box switches to it */
        public RecipeCostMode other() {
            return this == INSTANT_BUY ? BUY_ORDER : INSTANT_BUY;
        }

        @Override
        public String toString() {
            return label;
        }
    }

    /** Where the Recipe cost box is */
    public enum RecipeCostPosition {
        ABOVE_WINDOW("Above the window"),
        HUD_EDITOR("Where I put it (/shoki hud)");

        private final String label;

        RecipeCostPosition(String label) {
            this.label = label;
        }

        @Override
        public String toString() {
            return label;
        }
    }

    /**
     * Inventory > Recipe cost: a box above the recipe window (the window that shows a recipe: ingredients in the 3x3 grid, the crafting table next to it, the result
     * on the right) with the cost of the ingredients. What is in the window is read - it applies to every recipe, not to a list of certain items. Off by default.
     */
    public static class RecipeCostCategory {

        @ConfigOption(name = "Recipe cost", desc = "A box above the recipe window: each ingredient's cost at the Bazaar and the total. The title button switches Insta Buy and Buy Order.")
        @ConfigEditorInfoText
        public transient String about = "";

        @Expose
        @ConfigOption(name = "Enabled", desc = "Show the cost box above recipe windows.")
        @ConfigEditorBoolean
        public boolean enabled = false;

        @Expose
        @ConfigOption(name = "Price", desc = "Which Bazaar price counts for ingredients: Insta Buy or Buy Order (cheaper, but it waits for a fill). Or click the title button.")
        @ConfigEditorDropdown
        public RecipeCostMode mode = RecipeCostMode.INSTANT_BUY;

        @Expose
        @ConfigOption(name = "Position", desc = "Above the window: right above the recipe window (left of it if no room). Where I put it: set in /shoki hud (box 'Recipe cost').")
        @ConfigEditorDropdown
        public RecipeCostPosition position = RecipeCostPosition.ABOVE_WINDOW;

        // Position of the box, set via /shoki hud (applies with "Where I put it", and always in the HUD editor)
        @Expose
        public float hudX = 0.35f;
        @Expose
        public float hudY = 0.02f;
        @Expose
        public float hudScale = 1.0f;
        @Expose
        public float hudAlpha = HUD_BACKGROUND;
    }

    /** Where the NPC Shop Values box is */
    public enum ShopValuePosition {
        LEFT_OF_WINDOW("Left of the window"),
        HUD_EDITOR("Where I put it (/shoki hud)");

        private final String label;

        ShopValuePosition(String label) {
            this.label = label;
        }

        @Override
        public String toString() {
            return label;
        }
    }

    /** Which Bazaar price counts for the value of a piece */
    public enum ShopValueSource {
        INSTANT_SELL("BZ Instant Sell"),
        SELL_OFFER("BZ Sell Offer");

        private final String label;

        ShopValueSource(String label) {
            this.label = label;
        }

        @Override
        public String toString() {
            return label;
        }
    }

    /**
     * Inventory > NPC Shop Values: a list next to a merchant's window, the pieces by coins per currency (Copper, Pest, Candy, Coupon), the best at the top.
     *
     * Separate function ({@link com.shokiteufel.shokimod.util.ShopValue}); SkyHanni knows the idea ("SkyMart Copper Price", "Pesthunter Profit"). Off by default.
     */
    public static class ShopValueCategory {

        @ConfigOption(name = "NPC Shop Values", desc = "Opens a list next to shops that sell for Brass, Pests, Candy, Coupons, Kernels or Bits, ranked by coins per currency unit.")
        @ConfigEditorInfoText
        public transient String about = "";

        @Expose
        @ConfigOption(name = "Enabled", desc = "Show the list next to the shop windows.")
        @ConfigEditorBoolean
        public boolean enabled = false;

        @Expose
        @ConfigOption(name = "Entries", desc = "How many items each list shows, the best first.")
        @ConfigEditorSlider(minValue = 3f, maxValue = 20f, minStep = 1f)
        public int entries = 10;

        @Expose
        @ConfigOption(name = "Price source", desc = "Which Bazaar price counts for an item's value: Instant Sell, or a sell offer. Items not in the Bazaar use the lowest BIN.")
        @ConfigEditorDropdown
        public ShopValueSource source = ShopValueSource.INSTANT_SELL;

        @Expose
        @ConfigOption(name = "Subtract materials", desc = "On: extra materials (e.g. Enchanted Fig Log) are subtracted, so you see the real gain. Items with unpriced materials are left out.")
        @ConfigEditorBoolean
        public boolean subtractMaterials = true;

        @Expose
        @ConfigOption(name = "Position", desc = "Left of the window: the list sits next to the shop window at any GUI scale. Where I put it: set in /shoki hud (box 'Shop value').")
        @ConfigEditorDropdown
        public ShopValuePosition position = ShopValuePosition.LEFT_OF_WINDOW;

        // Position of the box, set via /shoki hud (applies with "Where I put it", and always in the HUD editor)
        @Expose
        public float hudX = 0.02f;
        @Expose
        public float hudY = 0.20f;
        @Expose
        public float hudScale = 1.0f;
        @Expose
        public float hudAlpha = HUD_BACKGROUND;
    }

    /**
     * Inventory > Auction house: the price for a bid just below the lowest one.
     *
     * The idea is SkyHanni (LGPL-2.1, {@code AuctionHouseCopyUnderbidPrice}): whoever lists a piece for instant purchase ("Create BIN Auction")
     * usually wants to be one coin below the cheapest offer. The price goes to the clipboard, you only have to paste it into the price field.
     */
    public static class AuctionHouseHelpersCategory {

        @ConfigOption(name = "Auction house", desc = "Marks your own auctions in Manage Auctions (sold, expired, underbid) and copies a price one coin below the cheapest offer.")
        @ConfigEditorInfoText
        public transient String about = "";

        @Expose
        @ConfigOption(name = "Highlight Auctions", desc = "In Manage Auctions, marks your own auctions that are sold (Sold Color) or expired (Expired Color).")
        @ConfigEditorBoolean
        public boolean highlightAuctions = false;

        @Expose
        @ConfigOption(name = "Sold Color", desc = "Colour of the sold auctions. Click the colour to pick one; the opacity slider of the picker changes nothing here.")
        @ConfigEditorColour
        public String soldColour = ColourText.ofRgb(0x55FF55);

        @Expose
        @ConfigOption(name = "Expired Color", desc = "Colour of the expired auctions. Click the colour to pick one; the opacity slider of the picker changes nothing here.")
        @ConfigEditorColour
        public String expiredColour = ColourText.ofRgb(0xFF5555);

        @Expose
        @ConfigOption(name = "Highlight Underbid Auctions", desc = "In Manage Auctions, marks your BIN auctions priced above the Estimated Item Value. Works without Highlight Auctions.")
        @ConfigEditorBoolean
        public boolean highlightUnderbid = false;

        @Expose
        @ConfigOption(name = "Underbid Color", desc = "Colour of the underbid auctions. Click the colour to pick one; the opacity slider of the picker changes nothing here.")
        @ConfigEditorColour
        public String underbidColour = ColourText.ofRgb(0xFFAA00);

        @Expose
        @ConfigOption(name = "Auto copy underbid price", desc = "Opening Create BIN Auction with an item copies its lowest BIN (times stack size) minus one coin and tells you in chat.")
        @ConfigEditorBoolean
        public boolean autoCopyUnderbid = false;

        @Expose
        @ConfigOption(name = "Copy underbid key", desc = "Hold the mouse over an auction (Auctions Browser, Manage Auctions, search) and press this key: its price minus one coin is copied.")
        @ConfigEditorKeybind(defaultKey = -1)
        public int copyUnderbidKey = -1;

        /** Has a key been chosen? (Values below 32 are not keys) */
        public boolean hasCopyKey() {
            return copyUnderbidKey >= 32;
        }
    }

    /**
     * Inventory > Bazaar: the helpers for trading in the Bazaar.
     *
     * The idea is SkyHanni (LGPL-2.1, Inventory > Bazaar: Purchase Helper, Order Helper, Best Sell Method, Cancelled Buy Order Clipboard). The tab
     * "Bazaar flips" next to it, by contrast, calculates what orders bring in (/shoki flipprofit).
     */
    public static class BazaarHelpersCategory {

        @ConfigOption(name = "Bazaar", desc = "Bazaar helpers: item marking, ready and outbid orders, instant sell vs offer, and re-ordering a cancelled buy order.")
        @ConfigEditorInfoText
        public transient String about = "";

        @Expose
        @ConfigOption(name = "Purchase helper", desc = "After /bz or /bazaar, marks the item you want to buy with a green square in the bazaar lists, until you buy it or set an order.")
        @ConfigEditorBoolean
        public boolean purchaseHelper = false;

        @Expose
        @ConfigOption(name = "Order helper", desc = "In Your Bazaar Orders (and co-op list), ready orders show green and outbid orders gold.")
        @ConfigEditorBoolean
        public boolean orderHelper = false;

        @Expose
        @ConfigOption(name = "Order icons", desc = "In Your Bazaar Orders (and co-op list), shows a small symbol per order: part bought, filled, about to expire, expired.")
        @ConfigEditorBoolean
        public boolean orderIcons = false;

        @Expose
        @ConfigOption(name = "Best sell method", desc = "Bazaar product window: shows what you lose by instant selling instead of using a sell offer. Move it in /shoki hud.")
        @ConfigEditorBoolean
        public boolean bestSellMethod = false;

        @Expose
        @ConfigOption(name = "Cancelled buy order clipboard", desc = "On cancelling a buy order, says how many items were missing. Click the line to search the item and copy the amount.")
        @ConfigEditorBoolean
        public boolean cancelledBuyOrderClipboard = false;

        @Expose
        @ConfigOption(name = "Order prices", desc = "Writes the bazaar prices under every order in Your Bazaar Orders and the co-op list: Bazaar Buy, Bazaar Sell and what an NPC pays.")
        @ConfigEditorBoolean
        public boolean orderPrices = false;

        @Expose
        @ConfigOption(name = "Custom icons", desc = "Clearer bazaar button icons: Create Buy Order and Create Sell Offer become Buy and Sell slips, the history button a clock.")
        @ConfigEditorBoolean
        public boolean customIcons = false;

        // Position of the box "Best sell method", set via /shoki hud
        @Expose
        public float hudX = 0.55f;
        @Expose
        public float hudY = 0.2f;
        @Expose
        public float hudScale = 1.0f;
        @Expose
        public float hudAlpha = HUD_BACKGROUND;
    }

    /** Which price counts for Estimated Item Value */
    public enum EivPriceSource {
        INSTANT_BUY("BZ Instant Buy"),
        INSTANT_SELL("BZ Instant Sell"),
        NPC_SELL("NPC Sell");

        private final String label;

        EivPriceSource(String label) {
            this.label = label;
        }

        @Override
        public String toString() {
            return label;
        }
    }

    /**
     * Inventory > Estimated Item Value: the value of the item under the mouse.
     *
     * The idea is SkyHanni (LGPL-2.1, Estimated Item Value). All switches are off by default; in SkyHanni "Show Always" and the
     * wardrobe totals are on by default.
     */
    public static class EstimatedItemValueCategory {

        @ConfigOption(name = "Estimated Item Value", desc = "Shows what the item under your mouse is worth, adding stars, scrolls, gemstones, runes and enchantments. Move it in /shoki hud.")
        @ConfigEditorInfoText
        public transient String about = "";

        @Expose
        @ConfigOption(name = "Enabled", desc = "Display an Estimated Item Value for the item you hover over.")
        @ConfigEditorBoolean
        public boolean enabled = false;

        @Expose
        @ConfigOption(name = "Show on Tooltip", desc = "Puts the estimated item value in the tooltip as one line (only for items worth more than their base price).")
        @ConfigEditorBoolean
        public boolean showTooltip = false;

        @Expose
        @ConfigOption(name = "Hotkey", desc = "Press this key to show the Estimated Item Value. No key until you pick one.")
        @ConfigEditorKeybind(defaultKey = -1)
        public int hotkey = -1;

        /** Has a key been chosen? (Values below 32 are not keys) */
        public boolean hasHotkey() {
            return hotkey >= 32;
        }

        @Expose
        @ConfigOption(name = "Show Always", desc = "Ignore the hotkey and always display the item value.")
        @ConfigEditorBoolean
        public boolean alwaysEnabled = true;

        @Expose
        @ConfigOption(name = "Hover Delay", desc = "How long to hover over a slot before the value shows, in milliseconds. Only for the first item after opening an inventory. 0 = off.")
        @ConfigEditorSlider(minValue = 0f, maxValue = 2000f, minStep = 50f)
        public int hoverDelay = 500;

        @Expose
        @ConfigOption(name = "Enchantments Cap", desc = "Only show the top # most expensive enchantments.")
        @ConfigEditorSlider(minValue = 1f, maxValue = 30f, minStep = 1f)
        public int enchantmentsCap = 7;

        @Expose
        @ConfigOption(name = "Star Material Cap", desc = "Only show the top # most expensive parts of star prices.")
        @ConfigEditorSlider(minValue = 1f, maxValue = 15f, minStep = 1f)
        public int starMaterialCap = 3;

        @Expose
        @ConfigOption(name = "Show Exact Price", desc = "Show the exact total price instead of the compact number.")
        @ConfigEditorBoolean
        public boolean exactPrice = false;

        @Expose
        @ConfigOption(name = "Show Armor Value", desc = "Show the value of the full armor set in the Wardrobe inventory: hover the button under a set.")
        @ConfigEditorBoolean
        public boolean armor = false;

        @Expose
        @ConfigOption(name = "Show Equipment Value", desc = "Show the value of the full equipment set in the Equipment Wardrobe inventory: hover the button under a set.")
        @ConfigEditorBoolean
        public boolean equipment = false;

        @Expose
        @ConfigOption(name = "Ignore Helmet Skins", desc = "Ignore helmet Skins from the total value.")
        @ConfigEditorBoolean
        public boolean ignoreHelmetSkins = false;

        @Expose
        @ConfigOption(name = "Ignore Armor Dyes", desc = "Ignore Armor Dyes from the total value.")
        @ConfigEditorBoolean
        public boolean ignoreArmorDyes = false;

        @Expose
        @ConfigOption(name = "Ignore Runes", desc = "Ignore Runes from the total value.")
        @ConfigEditorBoolean
        public boolean ignoreRunes = false;

        @Expose
        @ConfigOption(name = "Change Price Source", desc = "Change what price to use: Bazaar (instant buy or instant sell) or NPC.")
        @ConfigEditorDropdown
        public EivPriceSource priceSource = EivPriceSource.INSTANT_SELL;

        // Position of the box, set via /shoki hud
        @Expose
        public float hudX = 0.07f;
        @Expose
        public float hudY = 0.10f;
        @Expose
        public float hudScale = 1.0f;
        @Expose
        public float hudAlpha = HUD_BACKGROUND;
    }

    /**
     * Misc: small helpers that do not fit anywhere else - after SkyHanni (Misc and Commands): the NPC Daily Limit Tracker, shorter warp commands
     * and a remedy against double clicks. All off by default.
     */
    public static class MiscCategory {

        @ConfigOption(name = "Misc", desc = "Small helpers that fit nowhere else. The tracker and the Legion/Bobbin Overlay have sub tabs on the left. Idea from SkyHanni.")
        @ConfigEditorInfoText
        public transient String about = "";

        @Expose
        @Category(name = "NPC Daily Limit Tracker", desc = "Counts your NPC sales against the daily limit of 500 million coins.")
        public NpcDayLimitCategory npcLimit = new NpcDayLimitCategory();

        @Expose
        @Category(name = "Legion/Bobbin Overlay", desc = "Players and fishing hooks near you, and the Legion and Bobbin' Time buff.")
        public LegionBobbinCategory legionBobbin = new LegionBobbinCategory();

        @Expose
        @ConfigOption(name = "Shorten /warp", desc = "Warp without typing warp: /wizard instead of /warp wizard. Only the plain command counts. /jerry stays as is on your private island.")
        @ConfigEditorBoolean
        public boolean shortenWarp = false;

        @Expose
        @ConfigOption(name = "Replace /warp is", desc = "Turns /warp is into /is, the command that takes you to your island.")
        @ConfigEditorBoolean
        public boolean replaceWarpIs = false;

        /** Since 2.13.6, after SkyHanni ("Prevent Early Command Execution"): see {@code EarlyCommands} */
        @Expose
        @ConfigOption(name = "Prevent early commands", desc = "Right after joining a server Hypixel rejects some commands. Queues the command and sends it when the cooldown is over. Idea from SkyHanni.")
        @ConfigEditorBoolean
        public boolean preventEarlyCommands = false;

        /** Since 2.13.7, after SkyHanni ("Transfer Cooldown"): see {@code TransferCooldown} */
        @Expose
        @ConfigOption(name = "Transfer cooldown", desc = "Waits for the 3 s transfer cooldown after a server change before /is, /warp, /hub and /warpforge, then sends the last one. Idea from SkyHanni.")
        @ConfigEditorBoolean
        public boolean transferCooldown = false;

        @Expose
        @ConfigOption(name = "Transfer cooldown message", desc = "Tells you in chat when a command waits for the transfer cooldown and when it is sent. Needs Transfer cooldown.")
        @ConfigEditorBoolean
        public boolean transferCooldownMessage = false;

        @Expose
        @ConfigOption(name = "Fix item double clicks", desc = "Fixes a Hypixel double click on right-clicking a block with a blaze dagger or fishing rod (with autopet). Only the item click is sent.")
        @ConfigEditorBoolean
        public boolean fixDoubleClicks = false;

        /** Since 2.14.13 (requested by the user, idea SkyHanni "Item Ability Cooldown"): see {@code HotbarCooldown} */
        @Expose
        @ConfigOption(name = "Hotbar cooldowns", desc = "Counts down an ability's cooldown on its hotbar slot after you use it, e.g. Gyrokinetic Wand. Abilities without mana (Shadow Fury) start with their click. Under 2 s with one decimal.")
        @ConfigEditorBoolean
        public boolean hotbarCooldown = false;

        /** Requested by the user: the Ragnarock's "CASTING IN" from the action bar, large enough to see, see {@code RagnarockCast} */
        @Expose
        @ConfigOption(name = "Ragnarock cast timer", desc = "Shows the Ragnarock's cast and buff as a large countdown under the crosshair, and says when damage cancels it.")
        @ConfigEditorBoolean
        public boolean ragnarockCast = false;
    }

    /** How the NPC Daily Limit Tracker writes the numbers */
    public enum NpcNumberFormat {
        SHORT("Short (400k/500m)"),
        LONG("Long (400,000/500,000,000)");

        private final String label;

        NpcNumberFormat(String label) {
            this.label = label;
        }

        @Override
        public String toString() {
            return label;
        }
    }

    /**
     * Misc > NPC Daily Limit Tracker: how much you have sold to NPCs today.
     *
     * The idea is SkyHanni (LGPL-2.1, NpcDayLimitTracker): NPCs only buy up to 500 million coins per day, counted from midnight GMT. Hypixel
     * writes "You sold Cicada Symphony Vinyl x1 for 50,000 Coins!"; the total is shown in the box, something like 400k/500m. The counter is kept here so that it
     * survives a restart - until the day changes.
     */
    public static class NpcDayLimitCategory {

        @ConfigOption(name = "NPC Daily Limit Tracker", desc = "Shows how much of the NPCs' daily limit (500 million coins, from midnight GMT) you used, e.g. 400k/500m. Move it in /shoki hud.")
        @ConfigEditorInfoText
        public transient String about = "";

        @Expose
        @ConfigOption(name = "Enabled", desc = "Counts your NPC sales and shows the panel.")
        @ConfigEditorBoolean
        public boolean enabled = false;

        @Expose
        @ConfigOption(name = "Number format", desc = "Short: 400k/500m. Long: 400,000/500,000,000.")
        @ConfigEditorDropdown
        public NpcNumberFormat numberFormat = NpcNumberFormat.SHORT;

        /** The day (days since 1970, in GMT) the counter belongs to */
        @Expose
        public long gmtEpochDay = 0L;
        /** What has already been sold on this day */
        @Expose
        public long soldCoins = 0L;

        // Position of the box, set via /shoki hud
        @Expose
        public float hudX = 0.02f;
        @Expose
        public float hudY = 0.78f;
        @Expose
        public float hudScale = 1.0f;
        @Expose
        public float hudAlpha = HUD_BACKGROUND;
    }

    /**
     * Misc > Legion/Bobbin Overlay: how many players and fishing hooks are nearby and what the enchantments Legion and Bobbin' Time
     * make of that.
     *
     * The idea is SkyHanni (LGPL-2.1, "Legion/Bobbin Overlay"): Legion gives a bonus to all stats per player within a radius of 30 blocks (at most 20),
     * Bobbin' Time one to fishing speed per fishing hook within the radius (at most 5). The box shows the
     * count and the bonus in percent.
     */
    public static class LegionBobbinCategory {

        @ConfigOption(name = "Legion/Bobbin Overlay", desc = "Shows players (Legion) and hooks (Bobbin' Time) within 30 blocks and your bonus, e.g. Legion: 12 (4.2%). Move it in /shoki hud.")
        @ConfigEditorInfoText
        public transient String about = "";

        @Expose
        @ConfigOption(name = "Enabled", desc = "Show the current Legion and Bobbin' Time buff.")
        @ConfigEditorBoolean
        public boolean enabled = false;

        /** The Legion line on and off separately; on by default, so that a switched-on overlay shows both lines as before */
        @Expose
        @ConfigOption(name = "Show Legion", desc = "Show the Legion line: the players within 30 blocks and what they give. Turn it off to see only Bobbin' Time.")
        @ConfigEditorBoolean
        public boolean showLegion = true;

        /** The Bobbin' line on and off separately; on by default like the Legion line */
        @Expose
        @ConfigOption(name = "Show Bobbin' Time", desc = "Show the Bobbin' Time line: the fishing hooks within 30 blocks and what they give. Turn it off to see only Legion.")
        @ConfigEditorBoolean
        public boolean showBobbin = true;

        @Expose
        @ConfigOption(name = "Hide without enchant", desc = "Hide a line while your armor does not carry that enchantment: no Legion line without Legion, no Bobbin' line without Bobbin' Time.")
        @ConfigEditorBoolean
        public boolean hideWithoutEnchant = true;

        // Position of the box, set via /shoki hud
        @Expose
        public float hudX = 0.02f;
        @Expose
        public float hudY = 0.30f;
        @Expose
        public float hudScale = 1.0f;
        @Expose
        public float hudAlpha = HUD_BACKGROUND;
    }

    /**
     * UI & Visuals: helpers for SkyBlock's own windows - after Skyblocker (UI & Visuals). So far one subcategory: Input Calculator. All off by default.
     *
     * <p>Up to 2.5.13 there was also "Skyblock Inventory Screen" with "Show Equipment in Inventory" (2.5.7) here; it has been removed again at the user's request, another mod
     * does it better. A file from before that still knows the entry {@code inventoryScreen} loads without errors: Gson skips over what no longer exists.
     *
     * Origin of the idea: Skyblocker (LGPL-3.0, {@code UIAndVisualsConfig}, {@code UIAndVisualsCategory}). The name of the category and the subcategory come from there;
     * the implementation is original work: Java, the settings are in {@code uiVisuals.*}.
     */
    public static class UiVisualsCategory {

        @ConfigOption(name = "UI & Visuals", desc = "Helpers for SkyBlock's own windows. The Input Calculator lives in the sub tab on the left. Off until you turn it on. Idea from Skyblocker.")
        @ConfigEditorInfoText
        public transient String about = "";

        @Expose
        @Category(name = "Input Calculator", desc = "Calculate in number signs. Idea from Skyblocker.")
        public InputCalculatorCategory inputCalculator = new InputCalculatorCategory();
    }

    /**
     * 26.3: one switch for all functions that were added since the transition to 26.3 (from 2.4.10) - they were meant as a stopgap for as long as SkyHanni
     * and Skyblocker had no version for 26.3 (the user's request, 27.11.).
     *
     * <p>Off means: none of these functions does anything (see {@link FeatureGate#update263()}, {@code SafariHud.Panel#from263()} and the few places that read their
     * switch themselves). The switches in the tabs are not touched in the process: whoever turns the 26.3 switch back on has exactly what was on before.
     * Since 2.6.3, with the switch off the tabs, sub-tabs and entries of these functions also disappear from the menu (see {@code Update263Scope}), so that
     * it looks like before 2.4.10.
     * On by default, because the individual functions are all off by default - a switch that was off by default would turn everything off after the update for
     * anyone who had already set something up.
     */
    public static class Update263Category {

        @ConfigOption(name = "26.3", desc = "One switch for all functions added with 26.3 (2.4.10 and later). Off: their tabs and entries are hidden from this menu.")
        @ConfigEditorInfoText
        public transient String about = "";

        @Expose
        @ConfigOption(name = "Enable 26.3 features", desc = "On: the 26.3 functions work as set in their tabs. Off: none works and their tabs are hidden; settings stay. On from the start.")
        @ConfigEditorBoolean
        public boolean enabled = true;

        @ConfigOption(name = "What it covers", desc = "Covers the 2.4.10+ functions in Fishing, Slayer, Inventory, Chat, Garden and more, plus /shoki shortcut aliases. Not older functions.")
        @ConfigEditorInfoText
        public transient String covers = "";
    }

    /** UI & Visuals > Input Calculator: calculating on the number signs - see {@code handler.SignCalculator} and {@code util.InputCalculator} */
    public static class InputCalculatorCategory {

        @ConfigOption(name = "Input Calculator", desc = "Lets you calculate in SkyBlock's number signs (auction starting bid, bazaar price per unit and amount). Idea from Skyblocker.")
        @ConfigEditorInfoText
        public transient String about = "";

        @Expose
        @ConfigOption(name = "Calculate in Number Signs", desc = "Calculates in number signs: 45656445465 = 45,656,445,465. Enters the result when you finish. Knows + - * / % ^, brackets, k m b t. Idea from Skyblocker.")
        @ConfigEditorBoolean
        public boolean enabled = false;
    }

    /**
     * Chat (part 1, since 2.4.18): hide lines or replace them with a compact one - sorted as in SkyHanni (Chat and Chat > Chat Filter Types).
     * Chat (part 2): plus the functions that rewrite a line (Compact Potion/Bestiary/Enchanting/Jacob, Rare Drop Messages, Shorten Coin Amounts,
     * Show Actual Powder Gained, Dark Auction Item Display, SkyBlock XP in Chat, Hide Clickable Hints) - at the place where they are in SkyHanni. The two
     * subcategories (Rare Drop Messages, Compact Potion Messages) come after Chat Filter Types, in SkyHanni's order; subcategories are tabs of their own
     * and are therefore not between the switches.
     * Chat (part 3): plus Peek Chat, Copy Chat, Current Chat Display (with its box in the HUD editor), the subcategory Sound Responses (before Rare Drop Messages, as in
     * SkyHanni) and - as a subcategory of Chat instead of a separate category "Commands" - Tab Complete (at the very end).
     * Chat (part 4): plus the subcategories Player Messages (after Chat Filter Types) and Translator (after Compact Potion Messages, before Tab Complete).
     *
     * Not to be confused with the tab "Alerts" ({@link ChatRulesCategory}, field {@code chat}): there the mod reacts to lines, here it tidies up
     * the chat. All off by default; where SkyHanni presets a sub-option that only takes effect when its main switch is on, it stays that way.
     *
     * Origin of the idea: SkyHanni (LGPL-2.1, {@code ChatConfig}). The switches, their names and their order come from there; the implementation is
     * original work: Java, the drag list (Dungeon Filters) is an accordion with one switch per kind, and the rules are in {@code chat.*}.
     */
    public static class ChatTabCategory {

        @Expose
        @ConfigOption(name = "Peek Chat", desc = "Hold this key to show the chat in its tall size without opening it or taking the keyboard from the game. Idea from SkyHanni.")
        @ConfigEditorKeybind(defaultKey = -1)
        public int peekChat = -1;

        /** Has a key been chosen? (Values below 32 are not keys) */
        public boolean hasPeekKey() {
            return peekChat >= 32;
        }

        @ConfigOption(name = "Chat", desc = "Tidies up the chat: hides lines you do not want or swaps a long block for one short line. The sub tabs hold the rest. Idea from SkyHanni.")
        @ConfigEditorInfoText
        public transient String about = "";

        @ConfigOption(name = "Dungeon Filters", desc = "Hide specific message types in Dungeons. One switch for each kind.")
        @ConfigEditorAccordion(id = 130)
        public transient boolean dungeonFiltersFolder = false;

        @Expose
        @ConfigOption(name = "Preparation", desc = "Hides the lines before a run: the countdown, who is ready, the potion warnings and Mort asking you to ready up.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 130)
        public boolean dungeonPrepare = false;

        @Expose
        @ConfigOption(name = "Class Buffs / Mort Dialogue", desc = "Hides what Mort says when the run starts, and the lines with your class buffs, e.g. [Berserk] Melee Damage 48% -> 88%.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 130)
        public boolean dungeonStart = false;

        @Expose
        @ConfigOption(name = "Ambience", desc = "Hides 'A shiver runs down your spine...'.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 130)
        public boolean dungeonAmbience = false;

        @Expose
        @ConfigOption(name = "Pickup", desc = "Hides lines about picked up things, e.g. Superboom TNT and Revive Stone, plus orbs and what the fairies say.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 130)
        public boolean dungeonPickup = false;

        @Expose
        @ConfigOption(name = "Reminder", desc = "Hides the reminder that a key opens only one door.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 130)
        public boolean dungeonReminder = false;

        @Expose
        @ConfigOption(name = "Blessings", desc = "Hides the Blessing lines and the lines telling what a Blessing gave you.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 130)
        public boolean dungeonBuff = false;

        @Expose
        @ConfigOption(name = "Not possible", desc = "Hides the red 'you cannot do that' lines, e.g. blocks in the way or a chest already searched.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 130)
        public boolean dungeonNotPossible = false;

        @Expose
        @ConfigOption(name = "Damage", desc = "Hides the lines telling that something hit or struck you, and 'Mute silenced you!'.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 130)
        public boolean dungeonDamage = false;

        @Expose
        @ConfigOption(name = "Abilities", desc = "Hides the lines of class abilities: Guided Sheep, healing, tether, Spirit Pet, fairy, 'ability is on cooldown', 'ready to use' ...")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 130)
        public boolean dungeonAbility = false;

        @Expose
        @ConfigOption(name = "Puzzle / Quiz", desc = "Hides 'PUZZLE SOLVED!' and everything Oruo the Omniscient says in the quiz.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 130)
        public boolean dungeonPuzzle = false;

        @Expose
        @ConfigOption(name = "End (End of run spam)", desc = "Hides the essence lines and the Experience (Team Bonus) lines at the end of a run.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 130)
        public boolean dungeonEnd = false;

        @Expose
        @ConfigOption(name = "Copy Chat", desc = "Right click a chat message to copy it; hold Ctrl to copy only the line under the pointer. Idea from SkyHanni.")
        @ConfigEditorBoolean
        public boolean copyChat = false;

        @Expose
        @ConfigOption(name = "Dungeon Boss Messages", desc = "Hide messages from the Watcher and bosses in Dungeons.")
        @ConfigEditorBoolean
        public boolean dungeonBossMessages = false;

        @Expose
        @ConfigOption(name = "Hide Far Deaths", desc = "Hides death messages of players who are not nearby (not in Dungeons or Kuudra). Nearby = within 25 blocks in the last 30 seconds.")
        @ConfigEditorBoolean
        public boolean hideFarDeaths = false;

        @Expose
        @ConfigOption(name = "Current Chat Display", desc = "Shows which chat you are in (e.g. Party, Guild, Coop, All) while the chat is open and for two seconds after. Idea from SkyHanni.")
        @ConfigEditorBoolean
        public boolean currentChatDisplay = false;

        /** The chat of the last session (name of the ChatChannel): Hypixel keeps it over a restart, so the mod does too */
        @Expose
        public String lastChatChannel = "";

        @Expose
        @ConfigOption(name = "Current Chat Display In Chat Bar", desc = "Needs Current Chat Display. Writes the chat into the input line itself, in front of your text: Party: hello. The box above the input is then gone, unless Free Position is on.")
        @ConfigEditorBoolean
        public boolean currentChatInBar = false;

        @Expose
        @ConfigOption(name = "Current Chat Display Free Position", desc = "Off: the Current Chat Display sits above the chat input line, at the left edge. On: it sits where you put it with /shoki hud.")
        @ConfigEditorBoolean
        public boolean currentChatFreePosition = false;

        // Position of the box, set via /shoki hud (only applies when "Free Position" is on)
        @Expose
        public float currentChatHudX = 0.01f;
        @Expose
        public float currentChatHudY = 0.93f;
        @Expose
        public float currentChatHudScale = 1.0f;
        @Expose
        public float currentChatHudAlpha = HUD_BACKGROUND;

        @Expose
        @ConfigOption(name = "Compact Bestiary Messages", desc = "Shortens the Bestiary level up message; details show when you hover. The long line above the message stays.")
        @ConfigEditorBoolean
        public boolean compactBestiary = false;

        @Expose
        @ConfigOption(name = "Compact Enchanting Rewards", desc = "Compact the rewards gained from Add-ons and Experiments in the Experimentation Table, only showing additional information when hovering.")
        @ConfigEditorBoolean
        public boolean compactExperiments = false;

        @Expose
        @ConfigOption(name = "Compact Jacob Claim", desc = "Compact the Jacob Claim message (Garden), only showing full information when hovering.")
        @ConfigEditorBoolean
        public boolean compactJacobClaim = false;

        @Expose
        @ConfigOption(name = "Arachne Hider", desc = "Hide chat messages about the Arachne Fight while outside of Arachne's Sanctuary. The Venom Shot lines go everywhere in the Spider's Den.")
        @ConfigEditorBoolean
        public boolean hideArachne = false;

        @Expose
        @ConfigOption(name = "Sack Change Hider", desc = "Hides the sack change message. The profit tracker keeps counting. Use this instead of the toggle in Hypixel Settings.")
        @ConfigEditorBoolean
        public boolean hideSacksChange = false;

        @Expose
        @ConfigOption(name = "Only Hide on Garden", desc = "Only hide the sack change message in the Garden.")
        @ConfigEditorBoolean
        public boolean onlyHideSacksChangeOnGarden = false;

        @Expose
        @ConfigOption(name = "SkyBlock XP in Chat", desc = "Sends the SkyBlock XP messages, which Hypixel shows only briefly in the action bar, into the chat, once for each new value.")
        @ConfigEditorBoolean
        public boolean skyBlockXpInChat = false;

        @Expose
        @ConfigOption(name = "Anita's Accessories", desc = "Hide Anita's Accessories' fortune bonus messages outside the Garden.")
        @ConfigEditorBoolean
        public boolean hideAnita = false;

        @Expose
        @ConfigOption(name = "Sky Mall Messages", desc = "Hide the Sky Mall messages outside of Mining Islands.")
        @ConfigEditorBoolean
        public boolean hideSkyMall = false;

        @Expose
        @ConfigOption(name = "Show Actual Powder Gained", desc = "Shows base and actual Gemstone Powder in Crystal Hollows chests, e.g. x1,944 (x3,888). Ignores HOTM Powder Buff, shards, 2x event.")
        @ConfigEditorBoolean
        public boolean showEffectivePowder = false;

        @Expose
        @ConfigOption(name = "Hide Foraging Buff Messages", desc = "Hide the Lottery and Beekeeper messages outside of Foraging Islands.")
        @ConfigEditorBoolean
        public boolean hideForagingBuff = false;

        @Expose
        @ConfigOption(name = "Shorten Coin Amounts", desc = "Shortens coin amounts in chat, e.g. 5,100,000 Coins -> 5.1M Coins. Only amounts the server writes in gold are changed.")
        @ConfigEditorBoolean
        public boolean shortenCoinAmounts = false;

        @Expose
        @ConfigOption(name = "Hide Clickable Hints", desc = "Hides the 'Click to ...' hint at the end of the mod's own messages; they stay clickable. Named buttons like [Go] stay.")
        @ConfigEditorBoolean
        public boolean hideClickableHints = false;

        @Expose
        @ConfigOption(name = "Dark Auction Item Display", desc = "Adds the item name to the highest bidder message at the Dark Auction.")
        @ConfigEditorBoolean
        public boolean darkAuctionItemDisplay = false;

        @Expose
        @Category(name = "Chat Filter Types", desc = "Hides whole kinds of messages: Powder Mining, stash, Hoppity and more.")
        public ChatFilterTypesCategory filterTypes = new ChatFilterTypesCategory();

        @Expose
        @Category(name = "Player Messages", desc = "Changes how players' chat lines look: part order, level, name colour, ranks.")
        public PlayerMessagesCategory playerMessages = new PlayerMessagesCategory();

        @Expose
        @Category(name = "Sound Responses", desc = "Plays animal sounds when someone says 'meow', 'moo' or 'woof' in chat.")
        public ChatSoundResponseCategory soundResponse = new ChatSoundResponseCategory();

        @Expose
        @Category(name = "Rare Drop Messages", desc = "Rare pet and enchanted book messages say more: pet rarity, book name.")
        public RareDropMessagesCategory rareDrop = new RareDropMessagesCategory();

        @Expose
        @Category(name = "Compact Potion Messages", desc = "Shortens the chat messages about potion effects.")
        public CompactPotionCategory compactPotion = new CompactPotionCategory();

        @Expose
        @Category(name = "Translator", desc = "Click a chat line to translate it (sent to Google's translation service).")
        public TranslatorCategory translator = new TranslatorCategory();

        @Expose
        @Category(name = "Chat Tabs", desc = "Tabs at the chat: All, General, Party, Guild, DM, NPC. Only in SkyBlock.")
        public ChatTabsCategory channelTabs = new ChatTabsCategory();

        @Expose
        @Category(name = "Tab Complete", desc = "Suggests names behind commands, e.g. /call eli gives elizabeth. SkyBlock only.")
        public TabCompleteCategory tabComplete = new TabCompleteCategory();

        /** Is one of the eleven switches of the Dungeon Filters on? */
        public boolean anyDungeonFilter() {
            return dungeonPrepare || dungeonStart || dungeonAmbience || dungeonPickup || dungeonReminder || dungeonBuff
                    || dungeonNotPossible || dungeonDamage || dungeonAbility || dungeonPuzzle || dungeonEnd;
        }

        /** Does any switch of the tab act on the chat? The chat path asks this first: if not, a line costs nothing further */
        public boolean anyFilter() {
            return anyDungeonFilter() || dungeonBossMessages || hideFarDeaths || hideArachne || hideSacksChange || hideAnita || hideSkyMall
                    || hideForagingBuff || (filterTypes != null && filterTypes.anyOn()) || anyRewrite();
        }

        /** Chat (part 2): is one of the switches that shorten lines on (Potion, Bestiary, Enchanting, Jacob)? */
        public boolean anyCompact() {
            return (compactPotion != null && compactPotion.enabled) || compactBestiary || compactExperiments || compactJacobClaim;
        }

        /**
         * Chat (part 2): is one of the switches on that rewrite or shorten a chat line? Not "SkyBlock XP in Chat" and "Hide Clickable Hints": they read
         * the action bar and are in the mod's messages, not in a chat line from the server.
         */
        public boolean anyRewrite() {
            return anyCompact() || showEffectivePowder || shortenCoinAmounts || darkAuctionItemDisplay || (rareDrop != null && rareDrop.any())
                    // Chat (part 4): reassemble the players' lines, hide the rank, attach the click to translate
                    || (playerMessages != null && playerMessages.any()) || (translator != null && translator.translateOnClick);
        }

        /** Does a switched-on switch need the location (area line of the tab list)? Then it has to be read */
        public boolean needsLocation() {
            // Everything that rewrites only applies in SkyBlock - and the mod only knows that once it reads the location
            return anyDungeonFilter() || dungeonBossMessages || hideFarDeaths || hideArachne || (hideSacksChange && onlyHideSacksChangeOnGarden)
                    || hideAnita || hideSkyMall || hideForagingBuff || (filterTypes != null && filterTypes.needsLocation()) || anyRewrite();
        }

        /** Chat (part 2): does the chat tick have to run? It writes what is only certain later (Enchanting, Jacob, book name) and reads the Experimentation Table */
        public boolean needsTick() {
            return hideFarDeaths || compactExperiments || compactJacobClaim || (rareDrop != null && (rareDrop.enchantedBook || rareDrop.enchantedBookMissingMessage));
        }

        /** Does a switched-on switch ask whether you are in a dungeon? Then {@code DungeonLauf} has to read along */
        public boolean needsDungeon() {
            return anyDungeonFilter() || dungeonBossMessages || hideFarDeaths;
        }
    }

    /** A part of the name before the colon of a player line (Chat > Player Messages > Part Order) */
    public enum MessagePart {
        SKYBLOCK_LEVEL("SkyBlock Level"),
        EMBLEM("Emblem"),
        PLAYER_NAME("§bPlayer Name"),
        GUILD_RANK("Guild Rank"),
        PRIVATE_ISLAND_RANK("Private Island Rank"),
        PRIVATE_ISLAND_GUEST("Private Island Guest"),
        CRIMSON_FACTION("Crimson Faction"),
        MODE_IRONMAN("Ironman Mode");

        private final String label;

        MessagePart(String label) {
            this.label = label;
        }

        @Override
        public String toString() {
            return label;
        }
    }

    /**
     * Chat > Player Messages: what a player's chat line looks like. All off by default; "Same Chat Color" is on in SkyHanni, off here.
     *
     * Origin of the idea: SkyHanni (LGPL-2.1, {@code PlayerMessagesConfig}). The eight switches, their names, their order and the default
     * order of the parts (level, island rank, guest, name, guild rank, emblem) come from there. The implementation is original work: Java; the rules are in {@code
     * chat.PlayerChatParser} and {@code chat.PlayerChatFormatter}. Not built: the part "Bingo Level" (the symbols and ranks are in a file of
     * SkyHanni's repo, not in the source code).
     */
    public static class PlayerMessagesCategory {

        @ConfigOption(name = "Player Messages", desc = "Changes how players' chat lines look: part order, level, name colour, ranks. Needs Enable Chat Formatting. Only in SkyBlock. Idea from SkyHanni.")
        @ConfigEditorInfoText
        public transient String about = "";

        @Expose
        @ConfigOption(name = "Enable Chat Formatting", desc = "Turns on player chat modifications. Needed for all settings below; only Player Rank Hider also works on its own.")
        @ConfigEditorBoolean
        public boolean enable = false;

        @Expose
        @ConfigOption(name = "Part Order", desc = "Drag text to change the order of the parts of a chat message. Delete a part to hide it, and add it back with +.")
        @ConfigEditorDraggableList
        public List<MessagePart> partsOrder = defaultParts();

        @Expose
        @ConfigOption(name = "Hide Level Brackets", desc = "Hide the gray brackets in front of and behind the level numbers.")
        @ConfigEditorBoolean
        public boolean hideLevelBrackets = false;

        @Expose
        @ConfigOption(name = "Level Color As Name", desc = "Use the color of the SkyBlock level for the player color.")
        @ConfigEditorBoolean
        public boolean useLevelColorForName = false;

        @Expose
        @ConfigOption(name = "Player Rank Hider", desc = "Hides player ranks in chat: [MVP+] Name becomes Name in aqua. Player chat lines also need Enable Chat Formatting.")
        @ConfigEditorBoolean
        public boolean playerRankHider = false;

        @Expose
        @ConfigOption(name = "Ignore YouTube Rank", desc = "Do not remove the YouTube rank from chat.")
        @ConfigEditorBoolean
        public boolean ignoreYouTube = false;

        @Expose
        @ConfigOption(name = "Chat Filter", desc = "Grays out public chat messages that contain blacklisted words. Needs Enable Chat Formatting. The word list is small and the mod's own.")
        @ConfigEditorBoolean
        public boolean chatFilter = false;

        @Expose
        @ConfigOption(name = "Same Chat Color", desc = "Makes public and private chat white regardless of rank. Needs Enable Chat Formatting. Messages grayed by Chat Filter stay gray.")
        @ConfigEditorBoolean
        public boolean sameChatColor = false;

        /** Is one of the switches that act on a line on? (The rank hider also works without "Enable Chat Formatting" on lines that are not player chat) */
        public boolean any() {
            return enable || playerRankHider;
        }

        /** The default order: as in SkyHanni (level, island rank, guest, name, guild rank, emblem) */
        public static List<MessagePart> defaultParts() {
            return new ArrayList<>(List.of(MessagePart.SKYBLOCK_LEVEL, MessagePart.PRIVATE_ISLAND_RANK, MessagePart.PRIVATE_ISLAND_GUEST, MessagePart.PLAYER_NAME,
                    MessagePart.GUILD_RANK, MessagePart.EMBLEM));
        }
    }

    /**
     * Chat > Translator: translate player lines with a click. Off by default.
     *
     * Origin of the idea: SkyHanni (LGPL-2.1, {@code TranslatorConfig}). The four settings and their names come from there. The implementation is original work: Java;
     * the way is in {@code chat.Translator}. Deviation: the field "Language Code" is empty by default (in SkyHanni "en") and wins when it is filled; if
     * it is empty, the selection counts - this way the two need no synchronisation with each other.
     */
    public static class TranslatorCategory {

        @ConfigOption(name = "Translator", desc = "Translates a clicked chat line into your language (sent to Google's translation service). Needs Translate On Click. Idea from SkyHanni.")
        @ConfigEditorInfoText
        public transient String about = "";

        @Expose
        @ConfigOption(name = "Translate On Click", desc = "Click a message to translate it (sent to Google's translation service). /shoki translate <language code> <text> translates your own text.")
        @ConfigEditorBoolean
        public boolean translateOnClick = false;

        @Expose
        @ConfigOption(name = "Your Language", desc = "The language that messages should be translated to.")
        @ConfigEditorDropdown
        public TranslatableLanguage languageName = TranslatableLanguage.ENGLISH;

        @Expose
        @ConfigOption(name = "Language Code", desc = "Your language code if it is not in the dropdown, e.g. 'es' or 'de'. It wins over the dropdown; empty uses the dropdown.")
        @ConfigEditorText
        public String languageCode = "";

        @ConfigOption(name = "List of Language Codes", desc = "A list of Google Translate's supported language codes. The game asks before it opens the page in your browser.")
        @ConfigEditorButton(buttonText = "Open")
        public transient Runnable langCodesUrl = () -> {
        };

        /** Which language to translate into: the field if it contains a code, otherwise the selection, otherwise English */
        public String targetCode() {
            return TranslatableLanguage.targetCode(languageName, languageCode);
        }
    }

    /**
     * Chat > Rare Drop Messages: make the messages about rare pets and books more precise. All off by default.
     *
     * Origin of the idea: SkyHanni (LGPL-2.1, {@code RareDropMessagesConfig}). The three switches, their names and their order come from there; SkyHanni has
     * two of them on by default, here all are off. The implementation is original work: Java.
     */
    public static class RareDropMessagesCategory {

        @ConfigOption(name = "Rare Drop Messages", desc = "Makes the messages about rare enchanted books say more. Idea from SkyHanni.")
        @ConfigEditorInfoText
        public transient String about = "";

        /**
         * Up to 2.12.7 the switch was here; since 2.12.8 it is under Inventory > Pets > Pet Drop Rarity ({@link PetsCategory#petRarity}). Only still there to read old files
         * ({@link ModConfig#migrateInventoryGroups}): a saved "on" moves over once, after that the field is empty and is no longer saved.
         */
        @Expose
        public Boolean petRarity = null;

        @Expose
        @ConfigOption(name = "Enchanted Book Name", desc = "Shows which enchantment a dropped book has. The 'RARE DROP! Enchanted Book' line waits up to 1.5 seconds for the book to arrive.")
        @ConfigEditorBoolean
        public boolean enchantedBook = false;

        @Expose
        @ConfigOption(name = "Missing Enchanted Book Message", desc = "Sends a custom Rare Drop message when you get a slayer enchanted book (e.g. Smite VI, Mana Steal I) without a message in chat.")
        @ConfigEditorBoolean
        public boolean enchantedBookMissingMessage = false;

        /** Is one of the two switches on? (Pet Drop Rarity has been under Inventory > Pets since 2.12.8 and comes into the chat rewriting as a value of its own) */
        public boolean any() {
            return enchantedBook || enchantedBookMissingMessage;
        }
    }

    /**
     * Chat > Compact Potion Messages: shorten the messages about potions.
     *
     * Origin of the idea: SkyHanni (LGPL-2.1, {@code CompactPotionConfig}). The two switches, their names and their defaults come from there; SkyHanni has "Enabled" on
     * by default, here it is off ("Clickable Chat Message" keeps the default, it only takes effect when "Enabled" is on). The implementation is original work: Java.
     */
    public static class CompactPotionCategory {

        @ConfigOption(name = "Compact Potion Messages", desc = "Shorten chat messages about potion effects: 'Potion Effect! Speed IV by Name'. Off until you turn it on. Idea from SkyHanni.")
        @ConfigEditorInfoText
        public transient String about = "";

        @Expose
        @ConfigOption(name = "Enabled", desc = "Shorten chat messages about player potion effects.")
        @ConfigEditorBoolean
        public boolean enabled = false;

        @Expose
        @ConfigOption(name = "Clickable Chat Message", desc = "Make the Compact Potion message open the Potion effects menu on click.")
        @ConfigEditorBoolean
        public boolean clickableChatMessage = true;
    }

    /**
     * Chat > Sound Responses: animal sounds that the mod plays when someone writes "meow" or "moo" in chat. Off by default. The switches of the individual kinds
     * are on by default - in SkyHanni the list contains all kinds from the start - and only take effect when "Enabled" is on.
     *
     * Origin of the idea: SkyHanni (LGPL-2.1, {@code ChatSoundResponseConfig}). "Enabled" and the fifteen kinds come from there (in SkyHanni a drag
     * list, here an accordion with one switch per kind); the implementation is original work: Java; the rules are in {@code chat.SoundResponseType}.
     */
    public static class ChatSoundResponseCategory {

        @ConfigOption(name = "Sound Responses", desc = "Plays animal sounds for words in chat, e.g. a moo for 'moo'. The word must stand alone. Only in SkyBlock. Volume: Alerts > Alert volume. Idea from SkyHanni.")
        @ConfigEditorInfoText
        public transient String about = "";

        @Expose
        @ConfigOption(name = "Enabled", desc = "Enable sound responses which play animal sounds when they are said in chat.")
        @ConfigEditorBoolean
        public boolean enabled = false;

        @ConfigOption(name = "Sound Responses", desc = "Add animal sounds to play when certain words are said in chat. One switch for each sound.")
        @ConfigEditorAccordion(id = 136)
        public transient boolean soundsFolder = false;

        @Expose
        @ConfigOption(name = "Cat Meow", desc = "Plays a cat's meow when 'meow' is said in chat.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 136)
        public boolean cat = true;

        @Expose
        @ConfigOption(name = "Cat Purr", desc = "Plays a cat's purr when 'purr' is said in chat.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 136)
        public boolean catPurr = true;

        @Expose
        @ConfigOption(name = "Cat Purreow", desc = "Plays a cat's purreow when 'mrow' is said in chat.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 136)
        public boolean catPurreow = true;

        @Expose
        @ConfigOption(name = "Cat Hiss", desc = "Plays a cat's hiss when 'hiss' is said in chat.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 136)
        public boolean catHiss = true;

        @Expose
        @ConfigOption(name = "Dog Bark", desc = "Plays a wolf's bark when 'bark', 'woof' or 'arf' is said in chat.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 136)
        public boolean dog = true;

        @Expose
        @ConfigOption(name = "Dog Growl", desc = "Plays a wolf's growl when 'grr' is said in chat.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 136)
        public boolean dogGrowl = true;

        @Expose
        @ConfigOption(name = "Dog Howl", desc = "Plays a wolf's howl when 'awoo' is said in chat.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 136)
        public boolean dogHowl = true;

        @Expose
        @ConfigOption(name = "Sheep", desc = "Plays a sheep's bleat when 'baa' is said in chat.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 136)
        public boolean sheep = true;

        @Expose
        @ConfigOption(name = "Cow", desc = "Plays a cow's moo when 'moo' is said in chat.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 136)
        public boolean cow = true;

        @Expose
        @ConfigOption(name = "Pig", desc = "Plays a pig's oink when 'oink' is said in chat.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 136)
        public boolean pig = true;

        @Expose
        @ConfigOption(name = "Chicken", desc = "Plays a chicken's cluck when 'cluck' is said in chat.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 136)
        public boolean chicken = true;

        @Expose
        @ConfigOption(name = "Frog", desc = "Plays a frog's croak when 'ribbit' is said in chat.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 136)
        public boolean frog = true;

        @Expose
        @ConfigOption(name = "Horse", desc = "Plays a horse's neigh when 'neigh' is said in chat.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 136)
        public boolean horse = true;

        @Expose
        @ConfigOption(name = "Goat", desc = "Plays a goat's scream when 'bleat' is said in chat.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 136)
        public boolean goat = true;

        @Expose
        @ConfigOption(name = "Fox", desc = "Plays a fox's yip when 'yip' is said in chat.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 136)
        public boolean fox = true;

        /** Is at least one kind switched on? */
        public boolean anyType() {
            return cat || catPurr || catPurreow || catHiss || dog || dogGrowl || dogHowl || sheep || cow || pig || chicken || frog || horse || goat || fox;
        }
    }

    /**
     * Chat > Tab Complete: suggest names after a command ("/call eli" gives "elizabeth"). All off by default - in SkyHanni most of them are on.
     *
     * Origin of the idea: SkyHanni (LGPL-2.1, {@code TabCompleteConfig}, {@code StashConfig.tabCompleteStashCommand}). The switches, their names and
     * their order come from there. The implementation is original work: Java; the rules are in {@code chat.TabCompleteRules}, the way into the game (a mixin in Brigadier's
     * suggestion list, as in SkyHanni) in {@code chat.TabCompleteCommands} and {@code mixin.CommandDispatcherMixin}. Not built: "Carry Customers" (needs the customers of SkyHanni's Carry Tracker, which does not exist here).
     *
     * <p>The three lists at the end are not settings: the mod remembers there whom it has read from {@code /friend list} and {@code /guild list}.
     */
    public static class TabCompleteCategory {

        @ConfigOption(name = "Tab Complete", desc = "Type a name start behind a command, then press Tab. Only in SkyBlock. Friends and guild are learned from /friend list and /guild list. Idea from SkyHanni.")
        @ConfigEditorInfoText
        public transient String about = "";

        @Expose
        @ConfigOption(name = "Warps", desc = "Tab-complete /warp warp points.")
        @ConfigEditorBoolean
        public boolean warps = false;

        @Expose
        @ConfigOption(name = "Island Players", desc = "Tab-complete other players on the same island (the ones near enough for the game to know them).")
        @ConfigEditorBoolean
        public boolean islandPlayers = false;

        @Expose
        @ConfigOption(name = "Friends", desc = "Tab-complete friends from your friends list. The mod learns the list when you run /friend list.")
        @ConfigEditorBoolean
        public boolean friends = false;

        @Expose
        @ConfigOption(name = "Only Best Friends", desc = "Only tab-complete best friends.")
        @ConfigEditorBoolean
        public boolean onlyBestFriends = false;

        @Expose
        @ConfigOption(name = "Party", desc = "Tab-complete Party Members.")
        @ConfigEditorBoolean
        public boolean party = false;

        @Expose
        @ConfigOption(name = "Guild", desc = "Tab-complete Guild Members. The mod learns the list when you run /guild list.")
        @ConfigEditorBoolean
        public boolean guild = false;

        @Expose
        @ConfigOption(name = "VIP Visits", desc = "Tab-completes /visit with the players whose islands hold cake souls, e.g. prtlhub and PortalHub.")
        @ConfigEditorBoolean
        public boolean vipVisits = false;

        @Expose
        @ConfigOption(name = "/gfs Sack", desc = "Tab-completes /gfs with sack items like ENCHANTED_COAL; any part of a name counts. Underscores in sack item names become spaces when sent.")
        @ConfigEditorBoolean
        public boolean gfsSack = false;

        @Expose
        @ConfigOption(name = "View Recipe", desc = "Tab-completes item IDs in /viewrecipe. Only items with recipes are completed (every item until recipes are loaded).")
        @ConfigEditorBoolean
        public boolean viewRecipe = false;

        @Expose
        @ConfigOption(name = "Show Item", desc = "Tab-complete the /show command (item, helmet, chestplate ...).")
        @ConfigEditorBoolean
        public boolean showItem = false;

        @Expose
        @ConfigOption(name = "Call", desc = "Tab-completes /call with Abiphone contacts, e.g. /call alch reaches the Alchemist. A contact added later is missing until learned.")
        @ConfigEditorBoolean
        public boolean call = false;

        @Expose
        @ConfigOption(name = "Tab Complete Stash Command", desc = "Tab-complete /viewstash with item and material.")
        @ConfigEditorBoolean
        public boolean stashCommand = false;

        @Expose
        @ConfigOption(name = "Item Search (/ahs, /bz)", desc = "Tab-completes item names behind /ahs (Auction House search) and /bz (Bazaar search). Without this the server only suggests players.")
        @ConfigEditorBoolean
        public boolean searchItems = false;

        /** What the mod has read from {@code /friend list}: all friends. Not a setting */
        @Expose
        public java.util.List<String> knownFriends = new java.util.ArrayList<>();
        /** Of those, the best friends */
        @Expose
        public java.util.List<String> knownBestFriends = new java.util.ArrayList<>();
        /** What the mod has read from {@code /guild list} */
        @Expose
        public java.util.List<String> knownGuildMembers = new java.util.ArrayList<>();
        /**
         * How often the remembered friends have been cleaned up (since 2.9.2: 1). Up to 2.9.1 the names there had the letters of the colour codes in front of and behind them ("bThrowpoe"), because the
         * hover text of the list carries colour codes; such names cannot be told apart from real ones. Not a setting - and deliberately not a boolean: the checks count the
         * switches of this category by its boolean fields.
         */
        @Expose
        public int friendNamesVersion = 0;

        /** Is any switch on? ("Only Best Friends" alone does nothing) */
        public boolean any() {
            return warps || islandPlayers || friends || party || guild || vipVisits || gfsSack || viewRecipe || showItem || call || stashCommand || searchItems;
        }
    }

    /** Chat Filter Types > Powder Mining > Goblin Egg: from which colour on an egg is shown (the order is that of the selection) */
    public enum PowderGoblinEggs {
        SHOW_ALL("Show all"),
        HIDE_ALL("Hide all"),
        GREEN_UP("Show Green and up"),
        YELLOW_UP("Show Yellow and up"),
        RED_UP("Show Red and up"),
        BLUE_ONLY("Show Blue only");

        private final String label;

        PowderGoblinEggs(String label) {
            this.label = label;
        }

        @Override
        public String toString() {
            return label;
        }
    }

    /** Chat Filter Types > Powder Mining > Gemstones: from which quality on a stone is shown (the order is that of the selection) */
    public enum PowderGemstones {
        SHOW_ALL("Show all"),
        HIDE_ALL("Hide all"),
        FLAWED_UP("Show Flawed or higher"),
        FINE_UP("Show Fine or higher"),
        FLAWLESS_ONLY("Show Flawless only");

        private final String label;

        PowderGemstones(String label) {
            this.label = label;
        }

        @Override
        public String toString() {
            return label;
        }
    }

    /**
     * Chat > Chat Filter Types: hide whole kinds of messages - in the order of SkyHanni's {@code FilterTypesConfig}.
     *
     * Powder Mining, Crystal Nucleus, Foraging, Hunting and Stash Messages each sit in an accordion; SkyHanni's selection lists are one
     * switch per entry here. By default every main switch is off; the sub-options of an accordion keep SkyHanni's default, because they only take effect
     * when their main switch is on.
     *
     * Origin of the idea: SkyHanni (LGPL-2.1, {@code FilterTypesConfig}, {@code PowderMiningConfig}, {@code CrystalNucleusConfig}, {@code StashConfig}).
     * The switches, their names, descriptions and the defaults of the sub-options come from there; the implementation is original work: Java, a nested
     * accordion ("Hide Dupe Warnings", "Gemstones") is flat here, and "Disable Empty Warnings" and "Tab Complete Stash Command" are missing.
     */
    public static class ChatFilterTypesCategory {

        @ConfigOption(name = "Chat Filter Types", desc = "Hides whole kinds of messages. The five fold-out sections have a main switch each; the plain switches below hide one kind. Idea from SkyHanni.")
        @ConfigEditorInfoText
        public transient String about = "";

        // ---- Powder Mining ----

        @ConfigOption(name = "Powder Mining", desc = "Chests of the mining islands (Crystal Hollows ...): hide what you do not care about, and show the rewards you keep as one short line each.")
        @ConfigEditorAccordion(id = 131)
        public transient boolean powderFolder = false;

        @Expose
        @ConfigOption(name = "Enabled", desc = "Hide messages while opening chests in the Crystal Hollows. The rewards that stay are written as '+ 537 Gemstone Powder'.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 131)
        public boolean powderEnabled = false;

        @Expose
        @ConfigOption(name = "Powder", desc = "Hide Gemstone and Mithril Powder rewards under a certain amount. 0: show all. 60000: hide all.")
        @ConfigEditorSlider(minValue = 0f, maxValue = 60000f, minStep = 500f)
        @ConfigAccordionId(id = 131)
        public int powderThreshold = 1000;

        @Expose
        @ConfigOption(name = "Essence", desc = "Hide Gold and Diamond Essence rewards under a certain amount. 0: show all. 20: hide all.")
        @ConfigEditorSlider(minValue = 0f, maxValue = 20f, minStep = 1f)
        @ConfigAccordionId(id = 131)
        public int essenceThreshold = 5;

        @Expose
        @ConfigOption(name = "Ascension Rope", desc = "Hide the reward line of Ascension Rope.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 131)
        public boolean powderAscensionRope = true;

        @Expose
        @ConfigOption(name = "Wishing Compass", desc = "Hide the reward line of Wishing Compass.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 131)
        public boolean powderWishingCompass = true;

        @Expose
        @ConfigOption(name = "Oil Barrel", desc = "Hide the reward line of Oil Barrel.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 131)
        public boolean powderOilBarrel = true;

        @Expose
        @ConfigOption(name = "Prehistoric Egg", desc = "Hide the reward line of Prehistoric Egg.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 131)
        public boolean powderPrehistoricEgg = false;

        @Expose
        @ConfigOption(name = "Pickonimbus 2000", desc = "Hide the reward line of Pickonimbus 2000.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 131)
        public boolean powderPickonimbus = false;

        @Expose
        @ConfigOption(name = "Jungle Heart", desc = "Hide the reward line of Jungle Heart.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 131)
        public boolean powderJungleHeart = true;

        @Expose
        @ConfigOption(name = "Sludge Juice", desc = "Hide the reward line of Sludge Juice.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 131)
        public boolean powderSludgeJuice = true;

        @Expose
        @ConfigOption(name = "Yoggie", desc = "Hide the reward line of Yoggie.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 131)
        public boolean powderYoggie = true;

        @Expose
        @ConfigOption(name = "Robot Parts", desc = "Hides the reward lines of the robot parts (e.g. FTX 3070, Synthetic Heart).")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 131)
        public boolean powderRobotParts = false;

        @Expose
        @ConfigOption(name = "Treasurite", desc = "Hide the reward line of Treasurite.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 131)
        public boolean powderTreasurite = true;

        @Expose
        @ConfigOption(name = "Goblin Egg", desc = "Hide Goblin Egg rewards that are below a certain rarity.")
        @ConfigEditorDropdown
        @ConfigAccordionId(id = 131)
        public PowderGoblinEggs powderGoblinEggs = PowderGoblinEggs.YELLOW_UP;

        @Expose
        @ConfigOption(name = "Stronger Tool Messages", desc = "Hide 'You need a stronger tool..' (the Breaking Power warning).")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 131)
        public boolean powderStrongerTool = true;

        @Expose
        @ConfigOption(name = "Ruby", desc = "Hide Ruby gemstones under a certain quality.")
        @ConfigEditorDropdown
        @ConfigAccordionId(id = 131)
        public PowderGemstones powderRuby = PowderGemstones.FINE_UP;

        @Expose
        @ConfigOption(name = "Sapphire", desc = "Hide Sapphire gemstones under a certain quality.")
        @ConfigEditorDropdown
        @ConfigAccordionId(id = 131)
        public PowderGemstones powderSapphire = PowderGemstones.FINE_UP;

        @Expose
        @ConfigOption(name = "Amber", desc = "Hide Amber gemstones under a certain quality.")
        @ConfigEditorDropdown
        @ConfigAccordionId(id = 131)
        public PowderGemstones powderAmber = PowderGemstones.FINE_UP;

        @Expose
        @ConfigOption(name = "Amethyst", desc = "Hide Amethyst gemstones under a certain quality.")
        @ConfigEditorDropdown
        @ConfigAccordionId(id = 131)
        public PowderGemstones powderAmethyst = PowderGemstones.FINE_UP;

        @Expose
        @ConfigOption(name = "Jade", desc = "Hide Jade gemstones under a certain quality.")
        @ConfigEditorDropdown
        @ConfigAccordionId(id = 131)
        public PowderGemstones powderJade = PowderGemstones.FINE_UP;

        @Expose
        @ConfigOption(name = "Topaz", desc = "Hide Topaz gemstones under a certain quality.")
        @ConfigEditorDropdown
        @ConfigAccordionId(id = 131)
        public PowderGemstones powderTopaz = PowderGemstones.FINE_UP;

        @Expose
        @ConfigOption(name = "Jasper", desc = "Hide Jasper gemstones under a certain quality.")
        @ConfigEditorDropdown
        @ConfigAccordionId(id = 131)
        public PowderGemstones powderJasper = PowderGemstones.FINE_UP;

        // ---- Crystal Nucleus ----

        @ConfigOption(name = "Crystal Nucleus", desc = "The Crystal Nucleus runs of the Crystal Hollows: hide or shorten the messages that go with them.")
        @ConfigEditorAccordion(id = 132)
        public transient boolean nucleusFolder = false;

        @Expose
        @ConfigOption(name = "Enabled", desc = "Hide or compact messages relating to Crystal Nucleus runs in the Crystal Hollows.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 132)
        public boolean nucleusEnabled = false;

        @Expose
        @ConfigOption(name = "Run Completed Summary", desc = "Replace the big summary of a finished run by 'Crystal Nucleus Run complete!'. Important information still appears.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 132)
        public boolean nucleusRunCompleted = true;

        @Expose
        @ConfigOption(name = "Crystal Collected", desc = "Replace the block about a crystal you found by one line: the crystal and how many of five you have.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 132)
        public boolean nucleusCrystalCollected = true;

        @Expose
        @ConfigOption(name = "Crystal Placed", desc = "Replace 'You placed the X Crystal!' by a shorter line and hide 'Keep exploring the Crystal Hollows to find the rest!'.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 132)
        public boolean nucleusCrystalPlaced = true;

        @Expose
        @ConfigOption(name = "[NPC] Keepers (Mines of Divan)", desc = "Hide what the Keepers say; only 'All tools submitted.' stays.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 132)
        public boolean nucleusKeepers = true;

        @Expose
        @ConfigOption(name = "[NPC] Professor Robot", desc = "Hide what Professor Robot says; 'X submitted. N components left.' stays.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 132)
        public boolean nucleusProfRobot = true;

        @Expose
        @ConfigOption(name = "[NPC] King Yolkar", desc = "Shorten what King Yolkar says and hide the rest.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 132)
        public boolean nucleusKingYolkar = true;

        @Expose
        @ConfigOption(name = "[GUARD]s (Goblin Den)", desc = "Hide what the goblin guards shout and the line when the Goblin King's stench is gone.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 132)
        public boolean nucleusGoblinGuards = true;

        @Expose
        @ConfigOption(name = "Non-Tool Metal Detector loot", desc = "Hide the Metal Detector finds that are not a tool, and 'PICK IT UP!'.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 132)
        public boolean nucleusNonToolScavenge = true;

        // ---- Foraging ----

        @ConfigOption(name = "Foraging", desc = "Messages of the foraging islands.")
        @ConfigEditorAccordion(id = 133)
        public transient boolean foragingFolder = false;

        @Expose
        @ConfigOption(name = "Unmineable Trees", desc = "Hide messages from trying to cut down an unmineable tree (Moonglade Marsh and Torrhus Canyon).")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 133)
        public boolean unmineableTrees = false;

        // ---- Hunting ----

        @ConfigOption(name = "Hunting", desc = "Messages of the shard hunt.")
        @ConfigEditorAccordion(id = 134)
        public transient boolean huntingFolder = false;

        @Expose
        @ConfigOption(name = "Redundant Comments", desc = "Hide redundant comments from successfully hunting shards (Moonglade Marsh).")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 134)
        public boolean huntingRedundantComments = false;

        @Expose
        @ConfigOption(name = "Swoop Huntaxe", desc = "Hide Swoop's message about monsters only taking damage from axes.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 134)
        public boolean huntingSwoopAxe = false;

        // ---- Stash Messages ----

        @ConfigOption(name = "Stash Messages", desc = "The warnings about items and materials in your stash: one short line instead of five.")
        @ConfigEditorAccordion(id = 135)
        public transient boolean stashFolder = false;

        @Expose
        @ConfigOption(name = "Stash Warnings", desc = "Compact warnings relating to items/materials in your stash into one clickable line.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 135)
        public boolean stashEnabled = false;

        @ConfigOption(name = "Notice", desc = "Hypixel sends empty lines around the stash message. Switch on Empty below to hide them.")
        @ConfigEditorInfoText
        @ConfigAccordionId(id = 135)
        public transient String stashNotice = "";

        @Expose
        @ConfigOption(name = "Hide Dupe Warnings", desc = "Hide duplicate warnings for previously reported stash counts.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 135)
        public boolean stashHideDupes = true;

        @Expose
        @ConfigOption(name = "Hide Dupe Warnings: Once Per World", desc = "Show warnings even if the counts are previously reported, once per world change.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 135)
        public boolean stashOncePerWorld = true;

        @Expose
        @ConfigOption(name = "Hide Added Messages", desc = "Hide the messages when something is added to your stash.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 135)
        public boolean stashHideAdded = true;

        @Expose
        @ConfigOption(name = "Hide Low Warnings", desc = "Hide warnings with a total count below this number.")
        @ConfigEditorSlider(minValue = 0f, maxValue = 1000000f, minStep = 100f)
        @ConfigAccordionId(id = 135)
        public int stashHideLow = 0;

        @Expose
        @ConfigOption(name = "Use /ViewStash", desc = "Use /viewstash [type] instead of /pickupstash.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 135)
        public boolean stashUseViewStash = false;

        // ---- individual switches ----

        @Expose
        @ConfigOption(name = "Hypixel Lobbies", desc = "Hide announcements in Hypixel lobbies (player joins, loot boxes, prototype lobby messages, radiating generosity, Hypixel tournaments).")
        @ConfigEditorBoolean
        public boolean hypixelLobbies = false;

        @Expose
        @ConfigOption(name = "Empty", desc = "Hide all empty messages.")
        @ConfigEditorBoolean
        public boolean empty = false;

        @Expose
        @ConfigOption(name = "Warping", desc = "Hide 'Sending request to join...' and 'Warping...' messages.")
        @ConfigEditorBoolean
        public boolean warping = false;

        @Expose
        @ConfigOption(name = "Welcome", desc = "Hide the 'Welcome to SkyBlock' message.")
        @ConfigEditorBoolean
        public boolean welcome = false;

        @Expose
        @ConfigOption(name = "Guild/Event EXP", desc = "Hide Guild and Event EXP messages.")
        @ConfigEditorBoolean
        public boolean guildEventExp = false;

        @Expose
        @ConfigOption(name = "Friend Join/Left", desc = "Hide friend join/left messages.")
        @ConfigEditorBoolean
        public boolean friendJoinLeft = false;

        @Expose
        @ConfigOption(name = "Winter Gifts", desc = "Hide pointless Winter Gift messages.")
        @ConfigEditorBoolean
        public boolean winterGift = false;

        @Expose
        @ConfigOption(name = "Kill Combo", desc = "Hide messages about your Kill Combo from the Grandma Wolf pet.")
        @ConfigEditorBoolean
        public boolean killCombo = false;

        @Expose
        @ConfigOption(name = "Watchdog", desc = "Hide the message where Hypixel flexes about how many players they have banned over the last week.")
        @ConfigEditorBoolean
        public boolean watchdog = false;

        @Expose
        @ConfigOption(name = "Profile Join", desc = "Hide 'You are playing on profile' and 'Profile ID' chat messages.")
        @ConfigEditorBoolean
        public boolean profileJoin = false;

        @Expose
        @ConfigOption(name = "Fire Sale", desc = "Hide the repeating fire sale reminder chat messages.")
        @ConfigEditorBoolean
        public boolean fireSale = false;

        @Expose
        @ConfigOption(name = "Reward Bundles", desc = "Hide the reminders to claim seasonal reward bundles.")
        @ConfigEditorBoolean
        public boolean rewardBundles = false;

        @Expose
        @ConfigOption(name = "Event Level Up", desc = "Hide event level up messages. The line above the block cannot be told from other lines in plain text, so only the closing line goes with it.")
        @ConfigEditorBoolean
        public boolean eventLevelUp = false;

        @Expose
        @ConfigOption(name = "Diana", desc = "Hide chat messages around griffin burrow chains, griffin feather drops, and coin drops.")
        @ConfigEditorBoolean
        public boolean diana = false;

        @Expose
        @ConfigOption(name = "Factory Upgrade", desc = "Hide Hypixel's Chocolate Factory upgrade and employee promotion messages.")
        @ConfigEditorBoolean
        public boolean factoryUpgrade = false;

        @Expose
        @ConfigOption(name = "Hoppity's Hunt Begin", desc = "Hide \"Hoppity's Hunt has begun\" messages.")
        @ConfigEditorBoolean
        public boolean hoppityBegun = false;

        @Expose
        @ConfigOption(name = "Hoppity's Hunt Eggs", desc = "Hide \"An egg has appeared!\" messages during Hoppity's hunt.")
        @ConfigEditorBoolean
        public boolean hoppityEggs = false;

        @Expose
        @ConfigOption(name = "Sacrifice", desc = "Hide other players' sacrifice messages.")
        @ConfigEditorBoolean
        public boolean sacrifice = false;

        @Expose
        @ConfigOption(name = "Garden Pest", desc = "Hide the message of no pests on garden.")
        @ConfigEditorBoolean
        public boolean gardenNoPest = false;

        @Expose
        @ConfigOption(name = "Legacy Items Warning", desc = "Hide the legacy items in sacks/storage warning.")
        @ConfigEditorBoolean
        public boolean legacyItemsWarning = false;

        @Expose
        @ConfigOption(name = "Block Alpha Achievements", desc = "Hide achievement messages while on the Alpha network.")
        @ConfigEditorBoolean
        public boolean alphaAchievements = false;

        @Expose
        @ConfigOption(name = "Parkour Messages", desc = "Hide parkour messages (starting, stopping, reaching a checkpoint).")
        @ConfigEditorBoolean
        public boolean parkour = false;

        @Expose
        @ConfigOption(name = "Teleport Pad Messages", desc = "Hide annoying messages when using teleport pads.")
        @ConfigEditorBoolean
        public boolean teleportPads = false;

        @Expose
        @ConfigOption(name = "Feast Chef Ted", desc = "Hide annoying messages about Kernels getting added to your purse while farming.")
        @ConfigEditorBoolean
        public boolean masterChef = false;

        @Expose
        @ConfigOption(name = "Others", desc = "Hides other annoying messages: Bazaar and auction house 'Processing ...' lines, slayer quest lines, separators and more.")
        @ConfigEditorBoolean
        public boolean others = false;

        /** Is any switch of this group on? */
        public boolean anyOn() {
            return powderEnabled || nucleusEnabled || unmineableTrees || huntingRedundantComments || huntingSwoopAxe || stashEnabled
                    || hypixelLobbies || empty || warping || welcome || guildEventExp || friendJoinLeft || winterGift || killCombo || watchdog
                    || profileJoin || fireSale || rewardBundles || eventLevelUp || diana || factoryUpgrade || hoppityBegun || hoppityEggs
                    || sacrifice || gardenNoPest || legacyItemsWarning || alphaAchievements || parkour || teleportPads || masterChef || others;
        }

        /** Does a switched-on switch need the location? */
        public boolean needsLocation() {
            return powderEnabled || nucleusEnabled || unmineableTrees || huntingRedundantComments || stashEnabled || gardenNoPest;
        }
    }

    public static class SkillXpCategory {

        /** Longest pause that can be set, in seconds */
        public static final int MAX_IDLE_SECONDS = 600;

        @ConfigOption(name = "Skill XP", desc = "Counts the experience of every skill you train and the experience per hour; Reset clears it. Move the panel with /shoki hud.")
        @ConfigEditorInfoText
        public transient String about = "";

        @Expose
        @ConfigOption(name = "Enabled", desc = "Count the experience of your skills. Off from the start.")
        @ConfigEditorBoolean
        public boolean enabled = false;

        @Expose
        @ConfigOption(name = "Show panel", desc = "A panel with one line per skill: experience, time and experience per hour. It appears after the first gain. Move it with /shoki hud.")
        @ConfigEditorBoolean
        public boolean showHud = true;

        @Expose
        @ConfigOption(name = "Pause after", desc = "Seconds without a gain after which a skill's clock stops: 10 to 600. Time spent AFK does not drag the hourly rate down.")
        @ConfigEditorSlider(minValue = 10f, maxValue = 600f, minStep = 5f)
        public int idleSeconds = 30;

        /** Up to 0.2.0 the pause was 60 seconds by default, now 30: whoever never changed it (60 is still there) gets the new default once */
        @Expose
        public boolean idleDefaultMoved = false;

        @Expose
        @ConfigOption(name = "Lines shown", desc = "How many skills the panel lists, the one with the most experience first: 1 to 12.")
        @ConfigEditorSlider(minValue = 1f, maxValue = 12f, minStep = 1f)
        public int maxRows = 6;

        @ConfigOption(name = "Reset", desc = "Clears the experience and the timers of every skill in this session.")
        @ConfigEditorButton(buttonText = "Reset")
        public transient Runnable reset = () -> {
        };

        @Expose
        public float hudX = 0.02f;
        @Expose
        public float hudY = 0.45f;
        @Expose
        public float hudScale = 1.0f;
        @Expose
        public float hudAlpha = HUD_BACKGROUND;
    }

    /** What the Funny Map shows in a room: the same selection as in NoammAddons ("Checkmark Style"), in the same order */
    public enum FunnyStyle {
        CHECKMARKS("Checkmarks"),
        SECRETS("Secrets"),
        NAMES("Room Name"),
        NAMES_AND_SECRETS("Room Name + Secrets"),
        SECRETS_AND_PUZZLE_NAMES("Secrets + Puzzle Name");

        private final String label;

        FunnyStyle(String label) {
            this.label = label;
        }

        @Override
        public String toString() {
            return label;
        }
    }

    /** When the players' names are shown on the map: the same selection as in NoammAddons ("Show Player Names") */
    public enum FunnyPlayerNames {
        OFF("Off"),
        HOLDING_LEAP("Holding Leap"),
        ALWAYS("Always");

        private final String label;

        FunnyPlayerNames(String label) {
            this.label = label;
        }

        @Override
        public String toString() {
            return label;
        }
    }

    /**
     * The Funny Map: the whole dungeon on one map, from the first seconds on (see {@link com.shokiteufel.shokimod.dungeonkarte.FunnyKarte}).
     * Off by default. It does not replace a Hypixel map, it is a display of its own; whoever uses NoammAddons gets it at its
     * place and in its size.
     */
    public static class FunnyMapCategory {

        @Expose
        @ConfigOption(name = "Enabled", desc = "Show the Funny Map in dungeons. Off from the start.")
        @ConfigEditorBoolean
        public boolean enabled = false;

        @ConfigOption(name = "NoammAddons map settings", desc = "Opens the NoammAddons dungeon map settings window with preview. Same settings as below; with sync on, changes copy both ways.")
        @ConfigEditorButton(buttonText = "Open")
        public transient Runnable openNoammMap = () -> {
        };

        @ConfigOption(name = "Position and size", desc = "Where the map sits and how big it is.")
        @ConfigEditorAccordion(id = 103)
        public transient boolean positionFolder = false;

        @Expose
        @ConfigOption(name = "Sync with NoammAddons", desc = "Keeps the NoammAddons dungeon map and this map in step both ways (settings, position, size). Without NoammAddons, own values count.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 103)
        public boolean followNoamm = true;

        @Expose
        @ConfigOption(name = "Left", desc = "Distance from the left edge in GUI points. With the sync on, these follow NoammAddons (same numbers as in its HUD editor).")
        @ConfigEditorSlider(minValue = 0f, maxValue = 1000f, minStep = 1f)
        @ConfigAccordionId(id = 103)
        public float x = 20f;

        @Expose
        @ConfigOption(name = "Top", desc = "Distance from the top edge in GUI points. With the sync on, these follow NoammAddons (same numbers as in its HUD editor).")
        @ConfigEditorSlider(minValue = 0f, maxValue = 600f, minStep = 1f)
        @ConfigAccordionId(id = 103)
        public float y = 20f;

        @Expose
        @ConfigOption(name = "Size", desc = "Scale of the map: 1 is 128 points wide, like the map of Hypixel. With the sync on, it follows NoammAddons.")
        @ConfigEditorSlider(minValue = 0.5f, maxValue = 5f, minStep = 0.1f)
        @ConfigAccordionId(id = 103)
        public float scale = 1.0f;

        @ConfigOption(name = "General", desc = "What the map does in general.")
        @ConfigEditorAccordion(id = 104)
        public transient boolean generalFolder = false;

        @Expose
        @ConfigOption(name = "Hide In Boss", desc = "Takes the map away once you are in the boss room.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 104)
        public boolean hideInBoss = false;

        @Expose
        @ConfigOption(name = "Show Extra Info Under Map", desc = "A line under the map with the number of secrets in the rooms found, and how many rooms are still unknown.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 104)
        public boolean extraLine = false;

        @Expose
        @ConfigOption(name = "Show players (ShokiMod)", desc = "Marks you and the other players on the map. NoammAddons has no switch for this.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 104)
        public boolean showPlayers = true;

        @ConfigOption(name = "Size & Border", desc = "Text and checkmark size, door width, background and border.")
        @ConfigEditorAccordion(id = 105)
        public transient boolean sizeborderFolder = false;

        @Expose
        @ConfigOption(name = "Map Text Scale", desc = "Size of the text in the rooms.")
        @ConfigEditorSlider(minValue = 0.4f, maxValue = 1.5f, minStep = 0.1f)
        @ConfigAccordionId(id = 105)
        public float textScale = 1.0f;

        @Expose
        @ConfigOption(name = "Map Checkmark Scale", desc = "Size of the checkmarks and crosses in the rooms.")
        @ConfigEditorSlider(minValue = 0.3f, maxValue = 1.5f, minStep = 0.1f)
        @ConfigAccordionId(id = 105)
        public float checkmarkScale = 1.0f;

        @Expose
        @ConfigOption(name = "Door Width", desc = "How wide the doors between the rooms are drawn, in map points.")
        @ConfigEditorSlider(minValue = 6f, maxValue = 10f, minStep = 1f)
        @ConfigAccordionId(id = 105)
        public int doorWidth = 6;

        @Expose
        @ConfigOption(name = "Map Background Color", desc = "The colour behind the rooms, with its opacity (here the opacity slider of the picker counts).")
        @ConfigEditorColour
        @ConfigAccordionId(id = 105)
        public String backgroundColour = ColourText.ofArgb(0x32FFFFFF);

        @Expose
        @ConfigOption(name = "Map Border Color", desc = "The colour of the edge around the map.")
        @ConfigEditorColour
        @ConfigAccordionId(id = 105)
        public String borderColour = ColourText.ofArgb(0xFFFFFFFF);

        @Expose
        @ConfigOption(name = "Border Thickness", desc = "How thick the edge around the map is, in map points.")
        @ConfigEditorSlider(minValue = 1f, maxValue = 5f, minStep = 1f)
        @ConfigAccordionId(id = 105)
        public int borderWidth = 1;

        @ConfigOption(name = "Rooms", desc = "What the rooms show and how unvisited ones look.")
        @ConfigEditorAccordion(id = 106)
        public transient boolean roomsFolder = false;

        @Expose
        @ConfigOption(name = "Checkmark Style", desc = "What a room shows: a checkmark for its state, secrets found, its name, name and secrets, or secrets with puzzle names.")
        @ConfigEditorDropdown
        @ConfigAccordionId(id = 106)
        public FunnyStyle style = FunnyStyle.CHECKMARKS;

        @Expose
        @ConfigOption(name = "Center Checkmark/Text", desc = "Puts the checkmark or text in the middle of a room. Off: in its upper left corner.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 106)
        public boolean centerCheckmark = true;

        @Expose
        @ConfigOption(name = "Hide text/checkmark of Blood room", desc = "Shows nothing in the Blood room.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 106)
        public boolean hideBloodRoomText = false;

        @Expose
        @ConfigOption(name = "Hide Unknown Room Checkmark", desc = "Hides the question mark in rooms nobody has seen. Only with the style Checkmarks.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 106)
        public boolean hideUnknownCheckmark = false;

        @Expose
        @ConfigOption(name = "Limit Room Name Size", desc = "Shrinks long room names so they stay inside their room. Only with a style that shows names.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 106)
        public boolean limitRoomNameSize = true;

        @Expose
        @ConfigOption(name = "Undiscovered Room Tint", desc = "How far rooms nobody has entered are tinted towards the colour below, in percent. 0 shows them like visited ones.")
        @ConfigEditorSlider(minValue = 0f, maxValue = 100f, minStep = 1f)
        @ConfigAccordionId(id = 106)
        public int darken = 50;

        @Expose
        @ConfigOption(name = "Undiscovered Room", desc = "The colour unvisited rooms are tinted towards.")
        @ConfigEditorColour
        @ConfigAccordionId(id = 106)
        public String undiscoveredColour = ColourText.ofArgb(0xFF000000);

        @ConfigOption(name = "Players", desc = "Heads, names and the marker of the players.")
        @ConfigEditorAccordion(id = 107)
        public transient boolean playersFolder = false;

        @Expose
        @ConfigOption(name = "Show Player Names", desc = "When the name of a player stands next to the head: never, while you hold a leap item, or always.")
        @ConfigEditorDropdown
        @ConfigAccordionId(id = 107)
        public FunnyPlayerNames playerNames = FunnyPlayerNames.OFF;

        @Expose
        @ConfigOption(name = "Player Heads Scale", desc = "Size of the heads on the map.")
        @ConfigEditorSlider(minValue = 0.3f, maxValue = 1.5f, minStep = 0.1f)
        @ConfigAccordionId(id = 107)
        public float headScale = 1.0f;

        @Expose
        @ConfigOption(name = "Player Name Scale", desc = "Size of the names.")
        @ConfigEditorSlider(minValue = 0.3f, maxValue = 1.5f, minStep = 0.1f)
        @ConfigAccordionId(id = 107)
        public float nameScale = 0.5f;

        @Expose
        @ConfigOption(name = "Head Border", desc = "The colour of the frame around a head.")
        @ConfigEditorColour
        @ConfigAccordionId(id = 107)
        public String headBorderColour = ColourText.ofArgb(0xFF000000);

        @Expose
        @ConfigOption(name = "Head Border Class Base", desc = "Colours the frame by the dungeon class of the player instead.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 107)
        public boolean headBorderClass = false;

        @Expose
        @ConfigOption(name = "Player Names Class Base", desc = "Colours the names by the dungeon class of the player.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 107)
        public boolean namesClass = false;

        @Expose
        @ConfigOption(name = "Vanilla Head Marker", desc = "Draws yourself as the arrow of the normal map instead of a head.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 107)
        public boolean vanillaMarker = false;

        @Expose
        @ConfigOption(name = "Vanilla Head Marker Color", desc = "The colour of that arrow.")
        @ConfigEditorColour
        @ConfigAccordionId(id = 107)
        public String vanillaMarkerColour = ColourText.ofArgb(0xFF00FF00);

        @ConfigOption(name = "Room Colors", desc = "The colour of every kind of room.")
        @ConfigEditorAccordion(id = 108)
        public transient boolean roomcolorsFolder = false;

        @Expose
        @ConfigOption(name = "Unopened Room", desc = "Rooms the map only knows as closed.")
        @ConfigEditorColour
        @ConfigAccordionId(id = 108)
        public String roomUnopened = ColourText.ofArgb(0xFF414141);

        @Expose
        @ConfigOption(name = "Blood Room", desc = "The Blood room.")
        @ConfigEditorColour
        @ConfigAccordionId(id = 108)
        public String roomBlood = ColourText.ofArgb(0xFFFF0000);

        @Expose
        @ConfigOption(name = "Fairy Room", desc = "The Fairy room.")
        @ConfigEditorColour
        @ConfigAccordionId(id = 108)
        public String roomFairy = ColourText.ofArgb(0xFFF27FA5);

        @Expose
        @ConfigOption(name = "Rare Room", desc = "Rare rooms.")
        @ConfigEditorColour
        @ConfigAccordionId(id = 108)
        public String roomRare = ColourText.ofArgb(0xFFB2B2B2);

        @Expose
        @ConfigOption(name = "Miniboss Room", desc = "Rooms with a miniboss.")
        @ConfigEditorColour
        @ConfigAccordionId(id = 108)
        public String roomMiniboss = ColourText.ofArgb(0xFFE5E533);

        @Expose
        @ConfigOption(name = "Puzzle Room", desc = "Puzzle rooms.")
        @ConfigEditorColour
        @ConfigAccordionId(id = 108)
        public String roomPuzzle = ColourText.ofArgb(0xFFB24CD8);

        @Expose
        @ConfigOption(name = "Trap Room", desc = "Trap rooms.")
        @ConfigEditorColour
        @ConfigAccordionId(id = 108)
        public String roomTrap = ColourText.ofArgb(0xFFD87F33);

        @Expose
        @ConfigOption(name = "Normal Room", desc = "All other rooms.")
        @ConfigEditorColour
        @ConfigAccordionId(id = 108)
        public String roomNormal = ColourText.ofArgb(0xFF72431B);

        @Expose
        @ConfigOption(name = "Entrance Room", desc = "The entrance.")
        @ConfigEditorColour
        @ConfigAccordionId(id = 108)
        public String roomEntrance = ColourText.ofArgb(0xFF007C00);

        @ConfigOption(name = "Door Colors", desc = "The colour of every kind of door.")
        @ConfigEditorAccordion(id = 109)
        public transient boolean doorcolorsFolder = false;

        @Expose
        @ConfigOption(name = "Unopened Door", desc = "Doors the map only knows as closed.")
        @ConfigEditorColour
        @ConfigAccordionId(id = 109)
        public String doorUnopened = ColourText.ofArgb(0xFF414141);

        @Expose
        @ConfigOption(name = "Blood Door", desc = "The door of the Blood room.")
        @ConfigEditorColour
        @ConfigAccordionId(id = 109)
        public String doorBlood = ColourText.ofArgb(0xFFFF0000);

        @Expose
        @ConfigOption(name = "Wither Door", desc = "Wither doors that are still shut.")
        @ConfigEditorColour
        @ConfigAccordionId(id = 109)
        public String doorWither = ColourText.ofArgb(0xFF101010);

        @Expose
        @ConfigOption(name = "Normal Door", desc = "Doors between normal rooms.")
        @ConfigEditorColour
        @ConfigAccordionId(id = 109)
        public String doorNormal = ColourText.ofArgb(0xFF72431B);

        @Expose
        @ConfigOption(name = "Opened Wither Door", desc = "Wither doors that are open.")
        @ConfigEditorColour
        @ConfigAccordionId(id = 109)
        public String doorOpenWither = ColourText.ofArgb(0xFF72431B);

        @Expose
        @ConfigOption(name = "Entrance Door", desc = "The door of the entrance.")
        @ConfigEditorColour
        @ConfigAccordionId(id = 109)
        public String doorEntrance = ColourText.ofArgb(0xFF007C00);
    }

    public static class PetMaxCategory {

        @ConfigOption(name = "Pet maxed", desc = "Says so on screen and in chat when a pet reaches its highest level. The three dragons count at 200, everything else at 100.")
        @ConfigEditorInfoText
        public transient String about = "";

        @Expose
        @ConfigOption(name = "Enabled", desc = "Watch the chat for pets reaching their highest level.")
        @ConfigEditorBoolean
        public boolean enabled = false;

        @ConfigOption(name = "Banner and chat", desc = "The banner, its design, the chat line and what the levelling brought.")
        @ConfigEditorAccordion(id = 74)
        public transient boolean bannerFolder = false;

        @Expose
        @ConfigOption(name = "Banner", desc = "Large text across the screen, same as a rare drop.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 74)
        public boolean banner = true;

        @Expose
        @ConfigOption(name = "Banner design", desc = "Name of the banner design. Build one in Alerts > Banner > Sandbox. Empty uses the default.")
        @ConfigEditorText
        @ConfigAccordionId(id = 74)
        public String bannerDesign = "";

        @Expose
        @ConfigOption(name = "Chat line", desc = "Writes the pet into your chat.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 74)
        public boolean chatLine = true;

        @Expose
        @ConfigOption(name = "Show what it brought", desc = "A second line with what the finished pet is worth and what levelling it gained - the price of a fresh one taken off.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 74)
        public boolean showPrice = true;

        @ConfigOption(name = "Sound", desc = "Your own file from config/shokimod/sounds. Leave empty for silence.")
        @ConfigEditorButton(buttonText = "Pick")
        public transient Runnable openSound = () -> {
        };

        @Expose
        public String sound = "";

        @ConfigOption(name = "Test", desc = "Fires the alert once with a Golden Dragon, so you can see and hear what you set.")
        @ConfigEditorButton(buttonText = "Test")
        public transient Runnable test = () -> {
        };
    }

    /**
     * The tab "Odin": functions that come from the Odin mod (BSD-3-Clause, Odtheking). Each one is in its fold-out section or
     * a sub-tab; who comes from where is listed in CREDITS.md.
     */
    public static class OdinCategory {

        @ConfigOption(name = "Odin", desc = "Functions taken from the Odin mod (BSD-3-Clause, Odtheking). If you run Odin too, switch its twin of a function off here or there.")
        @ConfigEditorInfoText
        public transient String about = "";

        @ConfigOption(name = "Hide Players", desc = "Hides other players around you, so a crowded spot (or a dungeon) is easier to see through. From Odin's Hide Players.")
        @ConfigEditorAccordion(id = 90)
        public transient boolean hidePlayersFolder = false;

        @Expose
        @ConfigOption(name = "Enabled", desc = "Hides real players near you; NPCs, mobs and your own figure stay. If you run Odin too, switch its Hide Players off.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 90)
        public boolean hidePlayers = false;

        @Expose
        @ConfigOption(name = "Only party members", desc = "Hides only players in your party. The other settings (Only in Dungeons, Hide all, Distance) still apply. Needs Enabled.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 90)
        public boolean hidePlayersOnlyParty = false;

        @Expose
        @ConfigOption(name = "Only in Dungeons", desc = "Only hides players while you are in a dungeon (the Catacombs). Read from the tab list and the sidebar.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 90)
        public boolean hidePlayersOnlyInDungeons = false;

        @Expose
        @ConfigOption(name = "Hide all", desc = "Hides all players, regardless of distance.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 90)
        public boolean hidePlayersAll = false;

        @Expose
        @ConfigOption(name = "Distance", desc = "How many blocks around you players are hidden. Ignored with Hide all.")
        @ConfigEditorSlider(minValue = 0f, maxValue = 32f, minStep = 0.5f)
        @ConfigAccordionId(id = 90)
        public float hidePlayersDistance = 3.0f;

        @ConfigOption(name = "Camera", desc = "Keeps the camera from going to the front of your player. From Odin's Camera.")
        @ConfigEditorAccordion(id = 91)
        public transient boolean cameraFolder = false;

        @Expose
        @ConfigOption(name = "No Front View", desc = "Skips the front third-person view on the perspective key (F5). With Odin, switch its Camera off.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 91)
        public boolean noFrontCamera = false;

        @ConfigOption(name = "No Cursor Reset", desc = "Keeps the mouse pointer in place when one chest-style menu closes and another opens right after. From Odin's No Cursor Reset.")
        @ConfigEditorAccordion(id = 92)
        public transient boolean noCursorResetFolder = false;

        @Expose
        @ConfigOption(name = "Enabled", desc = "Keeps the pointer in place when a chest-style menu opens right after another one. With Odin, switch its No Cursor Reset off.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 92)
        public boolean noCursorReset = false;

        @Expose
        @ConfigOption(name = "Unhook Timeout", desc = "Milliseconds after a menu closes in which the next one still keeps the pointer position. 0 turns it off.")
        @ConfigEditorSlider(minValue = 0f, maxValue = 1000f, minStep = 10f)
        @ConfigAccordionId(id = 92)
        public int noCursorResetTimeout = 150;

        @Expose
        @Category(name = "Player Size", desc = "Makes your own player bigger, smaller, wider or upside down. Only you see it.")
        public PlayerSizeCategory playerSize = new PlayerSizeCategory();
    }

    /**
     * The tab "IQ": functions that come from the IQ mod (Apache-2.0, PeHenrii and DarkJota). Each one is in its fold-out section;
     * who comes from where is listed in CREDITS.md.
     */
    public static class IqCategory {

        /** How the area of effect of the Fire Veil Wand is drawn */
        public enum FireVeilRender {
            /** Nothing of our own: the game's flames stay as they are */
            DEFAULT("Default"),
            /** A grid of three rings and vertical strokes - a wall */
            WALL("Wall"),
            /** A thick ring on the ground */
            CIRCLE("Circle");

            private final String label;

            FireVeilRender(String label) {
                this.label = label;
            }

            @Override
            public String toString() {
                return label;
            }
        }

        @ConfigOption(name = "IQ", desc = "Functions taken from the IQ mod (Apache-2.0, PeHenrii and DarkJota). If you run IQ too, switch a twin off here or there.")
        @ConfigEditorInfoText
        public transient String about = "";

        @ConfigOption(name = "Fire Veil Overlay", desc = "Shows how far the Fire Veil Wand reaches after a cast, plus a countdown and a sound when it can be cast again. Idea from IQ.")
        @ConfigEditorAccordion(id = 93)
        public transient boolean fireVeilFolder = false;

        @Expose
        @ConfigOption(name = "Enabled", desc = "Draws the wand's reach for 5 seconds after a cast and hides the game's flames for 9 seconds. With IQ, switch its Fire Veil Overlay off.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 93)
        public boolean fireVeil = false;

        @Expose
        @ConfigOption(name = "Render", desc = "Circle: a thick ring on the ground. Wall: three rings with upright strokes, one block high. Default: nothing drawn, game flames stay.")
        @ConfigEditorDropdown
        @ConfigAccordionId(id = 93)
        public FireVeilRender fireVeilRender = FireVeilRender.CIRCLE;

        @Expose
        @ConfigOption(name = "Render colour", desc = "Colour of the ring or wall. Click the colour to pick one. The opacity is set below; the picker's own opacity slider changes nothing here.")
        @ConfigEditorColour
        @ConfigAccordionId(id = 93)
        public String fireVeilColour = ColourText.ofRgb(0xFFAA00);

        @Expose
        @ConfigOption(name = "Render opacity", desc = "How solid the ring or wall is, in percent. IQ's default is 78 (200 of 255).")
        @ConfigEditorSlider(minValue = 10f, maxValue = 100f, minStep = 1f)
        @ConfigAccordionId(id = 93)
        public int fireVeilOpacity = 78;

        @Expose
        @ConfigOption(name = "Render through walls", desc = "Draws the ring or wall through blocks, walls and mobs, so you see it when something stands in front.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 93)
        public boolean fireVeilThroughWalls = false;

        @Expose
        @ConfigOption(name = "Ability countdown", desc = "A panel counting the seconds until the Fire Veil ends and the wand can be cast again. Move and resize it in the HUD editor (/shoki hud).")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 93)
        public boolean fireVeilCountdown = true;

        @Expose
        @ConfigOption(name = "Sound when recast", desc = "A loud pling when the Fire Veil Wand is ready to be cast again.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 93)
        public boolean fireVeilSound = true;

        @ConfigOption(name = "Fire Veil Timer", desc = "Only the countdown for the Fire Veil Wand: no ring, no wall, the game's flames stay. Works without the overlay above.")
        @ConfigEditorAccordion(id = 142)
        public transient boolean fireVeilTimerFolder = false;

        @Expose
        @ConfigOption(name = "Enabled", desc = "Shows the seconds until the Fire Veil ends, then READY. Move it in the HUD editor (/shoki hud).")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 142)
        public boolean fireVeilTimer = false;

        @Expose
        @ConfigOption(name = "Sound when ready", desc = "A loud pling when the Fire Veil Wand can be cast again.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 142)
        public boolean fireVeilTimerSound = true;

        // Position of the box, set via /shoki hud (IQ's default position is just below the middle of the screen)
        @Expose
        public float fireVeilHudX = 0.5f;
        @Expose
        public float fireVeilHudY = 0.58f;
        @Expose
        public float fireVeilHudScale = 1.2f;
        @Expose
        public float fireVeilHudAlpha = HUD_BACKGROUND;
    }

    /**
     * The size of your own character - after Odin's "Player Size".
     *
     * Only applies to your own character and only on your own screen; what Odin additionally
     * fetches from the server for its developers does not exist here.
     */
    public static class PlayerSizeCategory {

        @ConfigOption(name = "Player Size", desc = "Changes how your own player looks to you: wider, taller, flat or upside down. Only you see it. With Odin, switch its Player Size off. Idea from Odin.")
        @ConfigEditorInfoText
        public transient String about = "";

        @Expose
        @ConfigOption(name = "Enabled", desc = "Applies the three sizes below to your own player.")
        @ConfigEditorBoolean
        public boolean enabled = false;

        @Expose
        @ConfigOption(name = "Size X", desc = "Width. 1.0 is normal.")
        @ConfigEditorSlider(minValue = -1.0f, maxValue = 3.0f, minStep = 0.1f)
        public float sizeX = 1.0f;

        @Expose
        @ConfigOption(name = "Size Y", desc = "Height. 1.0 is normal; below zero turns you upside down.")
        @ConfigEditorSlider(minValue = -1.0f, maxValue = 3.0f, minStep = 0.1f)
        public float sizeY = 1.0f;

        @Expose
        @ConfigOption(name = "Size Z", desc = "Depth. 1.0 is normal.")
        @ConfigEditorSlider(minValue = -1.0f, maxValue = 3.0f, minStep = 0.1f)
        public float sizeZ = 1.0f;

        @ConfigOption(name = "Reset", desc = "Sets all three sizes back to 1.0.")
        @ConfigEditorButton(buttonText = "Reset")
        public transient Runnable reset = () -> {
        };
    }

    /**
     * Everything that writes to a file or into the log - collected in one place and off by default.
     *
     * Not in the list: the tab becomes visible when the search field says "log" (see ShokiConfigEditor, like the tab "Bug hunt"
     * for "bug"). The pet log was in the pet box up to 1.19.12 and was on by default; the diagnostic switches were scattered across
     * Profit, Mob Visuals, Rare Loot and Particles. Whoever needs them types "log" into the search field.
     */
    public static class LogsCategory {

        @ConfigOption(name = "Logs", desc = "Everything that writes into the log or a file, for tracking down problems. Switch one on for one run, then send the file.")
        @ConfigEditorInfoText
        public transient String about = "";

        @Expose
        @ConfigOption(name = "Position log", desc = "For snap-backs: logs each server push over a quarter block into latest.log ([Rubberband]). Switch on, play, then send latest.log.")
        @ConfigEditorBoolean
        public boolean positionLog = false;

        /**
         * Up to 2.12.6 the switch was here; since 2.12.7 it is under Inventory > Pets > Pet log ({@link PetsCategory#petLog}). Only still there to read old files
         * ({@link ModConfig#migrateInventoryGroups}): a saved "on" moves over once, after that the field is empty and is no longer saved.
         */
        @Expose
        public Boolean petLog = null;

        @Expose
        @ConfigOption(name = "Profit diagnostics", desc = "Writes every counted, suppressed and window-delivered find into the log. For troubleshooting: switch on for one run, then send the log.")
        @ConfigEditorBoolean
        public boolean profitDiagnostics = false;

        @Expose
        @ConfigOption(name = "Performance log", desc = "For lag: once a minute, writes which part of ShokiMod took how much time into logs/shokimod-perf.log. Then send the file.")
        @ConfigEditorBoolean
        public boolean perfLog = false;

        @Expose
        @ConfigOption(name = "Dungeon log", desc = "Dungeon run only: logs run, rooms and map timings into logs/shokimod-dungeon.log. Switch on for one run, then send the file.")
        @ConfigEditorBoolean
        public boolean dungeonLog = false;

        @Expose
        @ConfigOption(name = "Profit core log", desc = "Writes each Profit Tracker decision into logs/shokimod-kern.jsonl. It grows every hour: one run, then send the file.")
        @ConfigEditorBoolean
        public boolean kernLog = false;

        @Expose
        @ConfigOption(name = "Mob glow log", desc = "Writes into the log why a custom mob does or does not glow. Only for troubleshooting.")
        @ConfigEditorBoolean
        public boolean mobGlowDiagnostics = false;

        @Expose
        @ConfigOption(name = "Deployable log", desc = "Logs how the mod reads your deployables into logs/shokimod-deployables.log. Put one down, wait for its time, then send the file.")
        @ConfigEditorBoolean
        public boolean deployableLog = false;

        @Expose
        @ConfigOption(name = "Fishing log", desc = "For a missing time above the hook: logs what the Hook display sees into logs/shokimod-fishing.log. Fish a few minutes, send the file.")
        @ConfigEditorBoolean
        public boolean fishingLog = false;

        @ConfigOption(name = "Rare loot diagnostics", desc = "Writes what the mod saw into logs/shokimod-diagnostics.txt and opens the folder. Send it with latest.log if something did not fire.")
        @ConfigEditorButton(buttonText = "Open")
        public transient Runnable openDiagnostics = () -> {
        };

        @ConfigOption(name = "Particle tracer", desc = "Writes the particles that reach you into a file, to find which particles an item makes. Send it to get a new item into the Particles list.")
        @ConfigEditorAccordion(id = 82)
        public transient boolean tracerFolder = false;

        @ConfigOption(name = "Particle tracer", desc = "Writes the particles that reach you, grouped by kind, into logs/shokimod-particles.log. The path shows in chat when you switch it on.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 82)
        public transient boolean particleTracer = false;

        @ConfigOption(name = "Particle radius", desc = "Only particles this close go into the file, in blocks (1 - 64). Raise it to measure long beams or trails, which show cut off otherwise.")
        @ConfigEditorText
        @ConfigAccordionId(id = 82)
        public transient String particleRadius = "16";

        @ConfigOption(name = "Particle summary", desc = "Writes the particle table since the last one to the file and into the chat, the most frequent kind first, and starts counting again.")
        @ConfigEditorButton(buttonText = "Show")
        @ConfigAccordionId(id = 82)
        public transient Runnable particleSummary = () -> {
        };
    }

    /**
     * Troubleshooting: what can only be clarified in the running game.
     *
     * None of this is saved - a forgotten switch should not keep writing to the log
     * on the next start.
     */
    public static class BugHuntCategory {

        @ConfigOption(name = "Bug hunt", desc = "For odd problems: switch a tracer on, wait for the problem, then send logs/latest.log. Nothing is saved; every start has all off.")
        @ConfigEditorInfoText
        public transient String about = "";

        @ConfigOption(name = "Sound tracer", desc = "Writes every sound that matches the filter into the log and says where it came from: the server, or which mod's jar.")
        @ConfigEditorBoolean
        public transient boolean soundTracer = false;

        @ConfigOption(name = "Sound filter", desc = "Only sounds whose name contains this text, e.g. pling or note_block. Empty traces every sound - far too many.")
        @ConfigEditorText
        public transient String soundFilter = "pling";

        @ConfigOption(name = "Show in chat", desc = "Also prints each traced sound into the chat, at most once a second, so you see it as it happens.")
        @ConfigEditorBoolean
        public transient boolean soundChat = true;

        @ConfigOption(name = "Play a pling", desc = "Plays one note block pling from here, to see how the tracer reports a sound this mod plays itself. Switch the tracer on first.")
        @ConfigEditorButton(buttonText = "Play")
        public transient Runnable testSound = () -> {
        };

        @ConfigOption(name = "Summary", desc = "Prints how often each source played a traced sound since the last summary, the most frequent first, and starts counting again.")
        @ConfigEditorButton(buttonText = "Show")
        public transient Runnable soundSummary = () -> {
        };

    }

    /**
     * Particles: set per item whether its particles are shown, only your own disappear or all of them - and the
     * recorder that measures what an item's sources can be recognised by. Up to 1.17.12 the recorder was
     * in the hidden tab "Bug hunt".
     *
     * The switches per item are saved; the recorder is not: a forgotten recorder should not keep writing to the file
     * on the next start.
     */
    public static class ParticlesCategory {

        /** What should happen with an item's particles */
        public enum HideMode {
            SHOW("Show"),
            OWN("Hide own"),
            ALL("Hide all"),
            /** Shows the item's particles even when Sodium Extra or another mod hides them */
            ALWAYS("Show always");

            private final String label;

            HideMode(String label) {
                this.label = label;
            }

            @Override
            public String toString() {
                return label;
            }
        }

        @com.google.gson.annotations.SerializedName(value = "hideCosmetics", alternate = "hidePumpkins")   // the name in 2.17.02
        @Expose
        @ConfigOption(name = "Hide cosmetic runes", desc = "Hides pumpkins, snowflakes, gifts, ornaments, candy, petals and orbs that cosmetics spawn around players, yours too.")
        @ConfigEditorBoolean
        public boolean hideCosmetics = false;

        @ConfigOption(name = "Particles", desc = "Hides particles per item. Show: untouched. Hide own: yours. Hide all: everyone's. Show always: even if Sodium Extra hides particles.")
        @ConfigEditorInfoText
        public transient String about = "";

        @Expose
        @ConfigOption(name = "Flaming Flay", desc = "Flaming Flay beam. Hide own: yours. Hide all: also other players' within ten blocks. Show always: even if Sodium Extra hides it.")
        @ConfigEditorDropdown
        public HideMode flayMode = HideMode.SHOW;

        @Expose
        @ConfigOption(name = "Divan armour", desc = "Orange and white sparks of Divan armour. Hide own: yours. Hide all: also other wearers'. Show always: even if Sodium Extra hides it.")
        @ConfigEditorDropdown
        public HideMode divanMode = HideMode.SHOW;

        @Expose
        @ConfigOption(name = "Spade trail", desc = "Spade trail to the next burrow. Hide own: yours. Hide all: also other players'. Show always: even if Sodium Extra hides particles.")
        @ConfigEditorDropdown
        public HideMode spadeMode = HideMode.SHOW;

        @Expose
        @ConfigOption(name = "Hyperion", desc = "Wither Impact blast of Hyperion, Astraea, Scylla and Valkyrie. Hide own: yours. Hide all: also others'. Show always: beats Sodium Extra.")
        @ConfigEditorDropdown
        public HideMode hyperionMode = HideMode.SHOW;

    }

    /**
     * Bazaar trading with your own orders.
     *
     * What is here applies to every sale and not only to one window - hence
     * a category of its own and not a row of switches in the window itself. Since 2.4.15 under Inventory > Bazaar flips (before that a tab at the top).
     */
    public static class BazaarCategory {

        @ConfigOption(name = "Bazaar flips", desc = "Flipping earns the spread between a buy order and a sell offer. Open the list with /shoki flipprofit.")
        @ConfigEditorInfoText
        public transient String about = "";

        @Expose
        @ConfigOption(name = "Sell tax", desc = "Hypixel takes this off every sale. 1.25% is the plain rate; the community upgrade makes it 1.125%, a maxed Bazaar Flipper perk 1%.")
        @ConfigEditorDropdown
        public SellTax tax = SellTax.PLAIN;

        @Expose
        @ConfigOption(name = "Trades per day", desc = "Hides goods traded less often than this per day, on either side. It is a seventh of Hypixel's count for the last week.")
        @ConfigEditorSlider(minValue = 0f, maxValue = 50000f, minStep = 100f)
        public float minPerDay = 1000f;
    }

    /** The three tax rates that actually exist in the game */
    public enum SellTax {
        PLAIN("1.25% - no upgrade", 1.25),
        COMMUNITY("1.125% - community upgrade", 1.125),
        FLIPPER("1% - Bazaar Flipper maxed", 1.0);

        private final String label;
        public final double percent;

        SellTax(String label, double percent) {
            this.label = label;
            this.percent = percent;
        }

        @Override
        public String toString() {
            return label;
        }
    }

    public static class ProfitCategory {

        @ConfigOption(name = "Profit Tracker", desc = "Counts what arrives in your inventory and sacks, including items Hypixel never announces.")
        @ConfigEditorInfoText
        public transient String about = "";

        @Expose
        @ConfigOption(name = "Enabled", desc = "Watch the inventory and count what comes in. Off means nothing is counted or priced.")
        @ConfigEditorBoolean
        public boolean enabled = false;

        @Expose
        @ConfigOption(name = "Show panel", desc = "The tracker panel on screen. Move it with /shoki hud.")
        @ConfigEditorBoolean
        public boolean showHud = true;

        @Expose
        @ConfigOption(name = "Hide in Dungeons", desc = "Hides the panel during a dungeon run (Catacombs) and brings it back after. Everything is still counted.")
        @ConfigEditorBoolean
        public boolean hideInDungeons = false;

        @ConfigOption(name = "Items", desc = "Which items the panel shows and how each one is sold - Instant Sell, Sell Order or the NPC.")
        @ConfigEditorButton(buttonText = "Open")
        public transient Runnable openItems = () -> {
        };

        @Expose
        @ConfigOption(name = "Panel shows", desc = "Everything but hidden lists every item and lets you remove single ones. Only picked starts empty; click an item in the list to add it.")
        @ConfigEditorDropdown
        public ProfitSelection selection = ProfitSelection.ALL;

        @Expose
        @ConfigOption(name = "Panel shows the", desc = "Time span the panel counts: current run, today, or everything since you started. Click the title in your inventory to switch.")
        @ConfigEditorDropdown
        public ProfitView view = ProfitView.SESSION;

        @Expose
        @ConfigOption(name = "New day at", desc = "The hour at which Day starts over, in your own time. 6 means the day runs from 6 in the morning to 6 the next morning.")
        @ConfigEditorSlider(minValue = 0f, maxValue = 23f, minStep = 1f)
        public int dayResetHour = 6;

        @Expose
        @ConfigOption(name = "Price", desc = "Default price source unless set in the item list. Instant Sell pays now, Sell Order when it fills, NPC Sell is the merchant's price.")
        @ConfigEditorDropdown
        public ItemValue.SellMode priceMode = ItemValue.SellMode.INSTANT_SELL;

        @Expose
        @ConfigOption(name = "Timer", desc = "Track the time for Profit/h. Off hides Time and Profit/h and counts only the items.")
        @ConfigEditorBoolean
        public boolean timerEnabled = true;

        /** Only for folding open and closed; MoulConfig keeps the state itself */
        @ConfigOption(name = "Timer details", desc = "Which of the two lines the panel shows, and when the clock pauses.")
        @ConfigEditorAccordion(id = 43)
        public transient boolean timerFolder = false;

        @Expose
        @ConfigAccordionId(id = 43)
        @ConfigOption(name = "Show Profit/h", desc = "The Profit/h line in the panel. Off leaves the time standing - useful when you only want to know how long you have been at it.")
        @ConfigEditorBoolean
        public boolean showPerHour = true;

        @Expose
        @ConfigAccordionId(id = 43)
        @ConfigOption(name = "Show slayer bosses", desc = "A Bosses line in the panel: how many slayer bosses you finished in the shown period. The Session view with the timer on also shows how many per hour.")
        @ConfigEditorBoolean
        public boolean showBosses = false;

        /** Finished slayer quests of the session, the day and in total; counted whether the line is shown or not */
        @Expose
        public int slayerBosses = 0;
        @Expose
        public int daySlayerBosses = 0;
        @Expose
        public int totalSlayerBosses = 0;

        @Expose
        @ConfigOption(name = "Show Active Time", desc = "The Active Time line in the panel - the time that actually counted, without the waiting before a pause.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 43)
        public boolean showTime = true;

        @Expose
        @ConfigOption(name = "Pause after", desc = "Seconds without a find before the timer pauses; the idle time is taken off. At 0 it never pauses. No effect if Time and Profit/h are hidden.")
        @ConfigEditorSlider(minValue = 0f, maxValue = 600f, minStep = 5f)
        public int pauseAfterSeconds = 120;

        /** Dungeon and Kuudra: the clock runs through from the door to the chest (requested by the user, 6.12.); on by default, while the tracker itself is off */
        @Expose
        @ConfigOption(name = "Run in Dungeons and Kuudra", desc = "In a dungeon or Kuudra's Hollow the timer runs from entering to leaving, so Profit/h covers the whole run. Needs the Timer on.")
        @ConfigEditorBoolean
        public boolean runInInstances = true;

        @Expose
        @ConfigOption(name = "Rows", desc = "How many items the panel lists, most valuable first.")
        @ConfigEditorSlider(minValue = 1f, maxValue = 20f, minStep = 1f)
        public int maxRows = 8;

        @Expose
        @ConfigOption(name = "Value of the rest", desc = "Shows the combined value of the items behind '+N more'. While a window is open, point at the line to list them with their worth.")
        @ConfigEditorBoolean
        public boolean showRestValue = true;

        @ConfigOption(name = "Reset", desc = "Clears the count and the timer. Your item choices stay.")
        @ConfigEditorButton(buttonText = "Reset")
        public transient Runnable resetTracker = () -> {
        };

        // Counter state, selection and time - no menu fields, only storage
        @Expose
        public Map<String, Integer> counts = new HashMap<>();
        /** What is not in the box with "Everything but hidden" */
        @Expose
        public List<String> hidden = new ArrayList<>();
        /** What is in the box with "Only picked" */
        @Expose
        public List<String> picked = new ArrayList<>();
        /** Own sale type per item. If the entry is missing, the preset applies */
        @Expose
        public Map<String, ItemValue.SellMode> modes = new HashMap<>();
        /**
         * The colour of the name, as the game writes it - that is, the rarity.
         *
         * Stored here because it would otherwise be lost with every restart: it is only
         * seen at the moment of the find, on the item itself or in the chat line.
         */
        /**
         * Per ware: as which one it is counted and valued.
         *
         * Whoever crafts their Bones up into Enchanted Bones anyway wants to see them
         * calculated that way too - and in one line, not in two. The key is the
         * ware found, the value the one it counts as.
         */
        @Expose
        public Map<String, String> countAs = new HashMap<>();

        /**
         * A sound of its own per ware that plays on the next find.
         *
         * The alarm for rare finds depends on price tiers - but whoever is waiting for a particular ware
         * wants to hear exactly that one, no matter what it costs. The key is the
         * ID, the value the file name from the sound folder.
         */
        @Expose
        public Map<String, String> sounds = new HashMap<>();

        /** Prices per piece entered by yourself, for the sale type Custom */
        @Expose
        public Map<String, Double> customPrices = new HashMap<>();
        @Expose
        public Map<String, Integer> colours = new HashMap<>();
        /**
         * How the colours came about.
         *
         * Up to 1.6.14 the CHARM line took the colour of the mob instead of that of the shard -
         * but that is already saved. If an older number is here, the
         * collection is emptied once and rebuilt on the next find.
         */
        @Expose
        public int colourVersion = 0;
        @Expose
        public long uptimeMillis = 0L;
        @Expose
        public long startedAt = 0L;

        /** The same counter state for the current day - emptied at the set hour */
        @Expose
        public Map<String, Integer> dayCounts = new HashMap<>();
        @Expose
        public long dayUptimeMillis = 0L;
        /**
         * When the current day began.
         *
         * Not midnight, but the set hour: whoever plays until three in the morning
         * still wants to see that on yesterday's day.
         */
        @Expose
        public long dayStartedAt = 0L;

        /**
         * What the current day is worth, at the prices at the moment of the finds: ware -> coins.
         *
         * On a find, quantity times price is added; at the change of day this moves into the log along with the quantities, and
         * there the price from back then stays.
         */
        @Expose
        public Map<String, Double> dayCoins = new HashMap<>();

        /** What each Kuudra key cost in the emissary's shop when it was last open: "COINS" and item IDs with their amounts (see KuudraKeyCost) */
        @Expose
        public Map<String, Map<String, Integer>> kuudraKeyCosts = new HashMap<>();

        /**
         * Whether the completed days are already in the log: 0 = still in {@link #history}, 1 = in the log.
         * The rewriting happens by itself as soon as prices are there, or on command (/shoki profitlog migrate).
         */
        @Expose
        public int dayLogVersion = 0;

        /**
         * The completed days, newest first - now only the legacy data from the time before 2.0.6.
         *
         * New days no longer come here, but into the log (config/shokimod/profit-days.log). What is still
         * here is rewritten there on the first start with prices and then emptied. The field stays so that
         * an old config can be read.
         */
        @Expose
        public List<DayRecord> history = new ArrayList<>();

        @Expose
        @ConfigOption(name = "Count reward chests (loot)",
                desc = "Books what a dungeon or Kuudra reward chest gives when you click Open Reward Chest. The loot goes into the tracker as found.")
        @ConfigEditorBoolean
        public boolean countChestLoot = true;

        @Expose
        @ConfigOption(name = "Chest cost as minus",
                desc = "The coins a reward chest costs show up as a minus line, so the profit is what is left after paying for the chest.")
        @ConfigEditorBoolean
        public boolean countChestCost = true;

        @Expose
        @ConfigOption(name = "Chest key as minus",
                desc = "The key a reward chest needs counts as spent. A Kuudra key costs what the emissary's key shop showed last (coins plus materials): open it once.")
        @ConfigEditorBoolean
        public boolean countChestKey = true;

        /** Essence already booked for armor from chests that was not salvaged yet: salvaging it must not count a second time */
        @Expose
        public long kuudraSalvagePending = 0;

        @Expose
        @ConfigOption(name = "Kuudra armor at salvage value",
                desc = "Aurora, Crimson, Terror, Fervor and Hollow armor from a chest is not listed as an item: the Crimson Essence it salvages into (108 plus 63% of its stars) is added instead.")
        @ConfigEditorBoolean
        public boolean kuudraArmorSalvage = false;

        /** The stars the last piece of a Kuudra armor from a reward chest had, by ID: the salvage value depends on them */
        @Expose
        public Map<String, Integer> kuudraArmorStars = new HashMap<>();

        @Expose
        @ConfigOption(name = "Essence bonus on reward chests",
                desc = "Adds your extra Essence to what a dungeon or Kuudra chest shows: the Essence shards known from /pv (open it once) and your best Kuudra pet (open the Pets menu or /pv once; it need not be equipped).")
        @ConfigEditorBoolean
        public boolean chestEssenceBonus = true;

        /** Shards syphoned into the Essence attributes and their echoes, as /pv showed them; only ever rises */
        @Expose
        public Map<String, Integer> essenceShards = new HashMap<>();

        /** What the best Kuudra pet ever seen adds to Crimson Essence in percent; owning it is enough. 0 as long as none was seen */
        @Expose
        public double kuudraPetEssencePercent = 0;

        @Expose
        @ConfigOption(name = "Count bait as cost",
                desc = "Bait you use up while fishing counts as a minus at its Insta Buy price; bait that falls back into the sack is taken off again.")
        @ConfigEditorBoolean
        public boolean countBait = false;

        @Expose
        @ConfigOption(name = "Count corpse keys as cost",
                desc = "A Tungsten, Umber or Skeleton key used up on a corpse counts against the profit at its price. The mineshaft summary subtracts them too.")
        @ConfigEditorBoolean
        public boolean countCorpseKeys = true;

        @Expose
        @ConfigOption(name = "Hide the sack line",
                desc = "Hides the [Sacks] line from chat. The tracker still reads it; it is the only word about what falls into a sack.")
        @ConfigEditorBoolean
        public boolean hideSackLine = false;

        /** /shoki dyerotation: the dye names in the colour of their factor instead of their own, switched in that window */
        @Expose
        public boolean dyeFactorColours = false;

        /**
         * Which colours dropped more often in which SkyBlock year: year -> colour -> factor.
         *
         * Not available in any interface, only in the chest of /dyes. Whoever opens it once a
         * year has the information for that year forever - that is why it is
         * kept and not fetched anew at every look.
         */
        @Expose
        public Map<Integer, Map<String, Integer>> dyeYears = new HashMap<>();

        /** Twelve years are about two months of real time - nobody asks further back */
        public static final int MAX_DYE_YEARS = 12;

        /** And everything together, since the tracker has existed. Only emptied by hand */
        @Expose
        public Map<String, Integer> totalCounts = new HashMap<>();
        @Expose
        public long totalUptimeMillis = 0L;
        @Expose
        public long totalStartedAt = 0L;

        // Position of the box, set via /shoki hud
        @Expose
        public float hudX = 0.75f;
        @Expose
        public float hudY = 0.6f;
        @Expose
        public float hudScale = 1.0f;
        @Expose
        public float hudAlpha = HUD_BACKGROUND;
    }

    /**
     * Slayer: your own boss among the bosses of others.
     *
     * The boss is recognised by the name on its sign. Whom it belongs to is told by the line "Spawned by: <Name>" next to it, and if that
     * is missing (as with your own boss), by the sidebar: "Slay the boss!" - see SlayerBossTarget.
     */
    public static class SlayerCategory {

        @ConfigOption(name = "Slayer", desc = "Helpers for your Slayer quests. In a crowded spot, other players' bosses stand next to yours - this marks the one that is yours.")
        @ConfigEditorInfoText
        public transient String about = "";

        @ConfigOption(name = "Own boss", desc = "Your own Slayer boss: the glow, its colour and the line.")
        @ConfigEditorAccordion(id = 75)
        public transient boolean ownFolder = false;

        @Expose
        @ConfigOption(name = "Highlight own Slayerboss", desc = "Glow on your own Slayer boss, to tell it from others. Sven V: on the wolf it hides in; nothing below 40M while invisible.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 75)
        public boolean highlightOwnBoss = false;

        @Expose
        @ConfigOption(name = "Highlight colour", desc = "Colour of the glow and the line for your boss. Click the colour to pick one. The opacity slider changes nothing here.")
        @ConfigEditorColour
        @ConfigAccordionId(id = 75)
        public String highlightColour = ColourText.ofRgb(0xFF5555);

        @Expose
        @ConfigOption(name = "Line to own Slayerboss", desc = "Line from your crosshair to your own Slayer boss. Sven V: points at the wolf it hides in, and pauses below 40M while invisible.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 75)
        public boolean lineToBoss = false;

        @ConfigOption(name = "Minibosses", desc = "The minibosses: the glow, their colour and the line.")
        @ConfigEditorAccordion(id = 76)
        public transient boolean minibossFolder = false;

        @Expose
        @ConfigOption(name = "Highlight minibosses", desc = "Outlines Slayer minibosses such as Revenant Sycophant and Pack Enforcer. Marks every one in sight. Only in SkyBlock.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 76)
        public boolean highlightMinibosses = false;

        @Expose
        @ConfigOption(name = "Miniboss colour", desc = "Colour of the glow and the line for minibosses. Click the colour to pick one. The opacity slider changes nothing here.")
        @ConfigEditorColour
        @ConfigAccordionId(id = 76)
        public String minibossColour = ColourText.ofRgb(0x55FFFF);

        @Expose
        @ConfigOption(name = "Line to minibosses", desc = "Line to the nearest Slayer miniboss. Only while your quest still needs kills: not without a quest and not while your boss is alive.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 76)
        public boolean lineToMinibosses = false;

        @ConfigOption(name = "Spawn banner", desc = "The banner when your boss appears.")
        @ConfigEditorAccordion(id = 77)
        public transient boolean spawnFolder = false;

        @Expose
        @ConfigOption(name = "Boss spawn banner", desc = "Shows a banner the moment your Slayer boss appears. It does not say which boss. Design: Alerts > Banner > Sandbox. Only in SkyBlock.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 77)
        public boolean spawnBanner = false;

        /** The design of the spawn banner - chosen in the sandbox (list "Use for") */
        @Expose
        public String spawnBannerDesign = BannerDesign.ALERT_BAND;

        @ConfigOption(name = "Test", desc = "Shows the spawn banner once, in the design you picked.")
        @ConfigEditorButton(buttonText = "Test")
        @ConfigAccordionId(id = 77)
        public transient Runnable test = () -> {
        };

        @ConfigOption(name = "Cocoon", desc = "When your Primordial belt or a Blood Shot reforge cocoons your Slayer boss: a title and a sound.")
        @ConfigEditorAccordion(id = 121)
        public transient boolean cocoonFolder = false;

        @Expose
        @ConfigOption(name = "Slayer Cocoon Title", desc = "Shows a banner 'Slayer Boss Cocooned!' when your Slayer boss is cocooned. Design: Alerts > Banner > Sandbox. Only in SkyBlock. Idea from SkyHanni.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 121)
        public boolean cocoonTitle = false;

        /** The design of the cocoon banner - chosen in the sandbox (list "Use for") */
        @Expose
        public String cocoonBannerDesign = BannerDesign.ALERT_BAND;

        @Expose
        @ConfigOption(name = "Slayer Cocoon Notification Sound", desc = "Plays a sound when your Slayer boss is cocooned: ten pings in a row, or your own file below. Works in SkyBlock only. Idea from SkyHanni.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 121)
        public boolean cocoonDing = false;

        @ConfigOption(name = "Cocoon sound file", desc = "Your own file from config/shokimod/sounds. Empty plays the ten pings.")
        @ConfigEditorButton(buttonText = "Pick")
        @ConfigAccordionId(id = 121)
        public transient Runnable openCocoonSound = () -> {
        };

        @Expose
        public String cocoonSoundFile = "";

        @ConfigOption(name = "Test cocoon", desc = "Shows the cocoon title and plays the sound once, whether they are switched on or not.")
        @ConfigEditorButton(buttonText = "Test")
        @ConfigAccordionId(id = 121)
        public transient Runnable testCocoon = () -> {
        };

        @ConfigOption(name = "Spawn particles", desc = "The particles that spring up where the last of your quest mobs died and your boss appears.")
        @ConfigEditorAccordion(id = 122)
        public transient boolean spawnParticleFolder = false;

        @Expose
        @ConfigOption(name = "White particles", desc = "White spawn sparkles after a mob dies in a Slayer quest. As is: game decides. Hide: not drawn. Show always: forced. Only in SkyBlock.")
        @ConfigEditorDropdown
        @ConfigAccordionId(id = 122)
        public SpawnParticleMode spawnWhite = SpawnParticleMode.AS_IS;

        @Expose
        @ConfigOption(name = "Purple particles", desc = "The purple swirls of the spawn (witch particles). As is, Hide or Show always - see White particles.")
        @ConfigEditorDropdown
        @ConfigAccordionId(id = 122)
        public SpawnParticleMode spawnPurple = SpawnParticleMode.AS_IS;

        @Expose
        @ConfigOption(name = "Slayer specific particles", desc = "The coloured cloud that is different for every Slayer (spell particles). As is, Hide or Show always - see White particles.")
        @ConfigEditorDropdown
        @ConfigAccordionId(id = 122)
        public SpawnParticleMode spawnSlayer = SpawnParticleMode.AS_IS;

        /** What happens with one kind of spawn particle */
        public enum SpawnParticleMode {
            AS_IS("As is"),
            HIDE("Hide"),
            SHOW_ALWAYS("Show always");

            private final String label;

            SpawnParticleMode(String label) {
                this.label = label;
            }

            @Override
            public String toString() {
                return label;
            }
        }

        /** Does one of the three settings take effect? (The particle packets ask this first: three field accesses) */
        public boolean anySpawnParticle() {
            return spawnWhite != SpawnParticleMode.AS_IS || spawnPurple != SpawnParticleMode.AS_IS || spawnSlayer != SpawnParticleMode.AS_IS;
        }

        @ConfigOption(name = "Kill time", desc = "Chat lines with how long your Slayer boss took.")
        @ConfigEditorAccordion(id = 114)
        public transient boolean killTimeFolder = false;

        @Expose
        @ConfigOption(name = "Boss kill time", desc = "Writes each boss fight time in chat, with your personal rank for that boss and tier and a mark for a new record. Only in SkyBlock.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 114)
        public boolean bossKillTime = false;

        @Expose
        @ConfigOption(name = "Quest kill time", desc = "Writes in chat the time from quest accepted to boss dead (a cocooned boss counts as dead), plus the session average. Accept the quest with the mod on. Only in SkyBlock.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 114)
        public boolean questKillTime = false;

        @ConfigOption(name = "Reset kill times", desc = "Deletes every personal kill time, so the ranks and the personal bests start from nothing. Asks first.")
        @ConfigEditorButton(buttonText = "Reset")
        @ConfigAccordionId(id = 114)
        public transient Runnable resetKillTimes = () -> {
        };

        /** The personal fight times per boss and tier ("Tarantula Broodfather V"), in milliseconds, the fastest first */
        @Expose
        public Map<String, List<Long>> killTimes = new HashMap<>();

        public int highlightColourRGB() {
            return ColourText.rgb(highlightColour, 0xFF5555);
        }

        public int minibossColourRGB() {
            return ColourText.rgb(minibossColour, 0x55FFFF);
        }

        /** Should any mob of this tab be marked? */
        public boolean anyMarker() {
            return highlightOwnBoss || highlightMinibosses || lineToBoss || lineToMinibosses;
        }
    }

    public static class HuntingCategory {

        @ConfigOption(name = "Hunting", desc = "Everything about shard hunting lives in the sub tab on the left.")
        @ConfigEditorInfoText
        public transient String about = "";

        @Expose
        @Category(name = "Fusions", desc = "Shard fusions that pay off, by bazaar price. List: /shoki shardprofit.")
        public FusionCategory fusion = new FusionCategory();
    }

    /**
     * The fusion list: which shards yield something when combined.
     *
     * The recipes come from SkyShards (MIT), the prices from the Bazaar; the calculation is done
     * on GitHub, because there are around 130,000 combinations.
     */
    public static class FusionCategory {

        /**
         * How the ingredients are obtained.
         *
         * The difference is not a rounding error: for the same fusion there can easily be two million
         * between the most expensive and the cheapest way. Whoever buys instantly
         * pays the price of the open offers; whoever places an order pays
         * less and waits until someone fills it.
         */
        public enum BuyMode {
            INSTANT_BUY("Instant Buy"),
            BUY_ORDER("Buy Order");

            private final String label;

            BuyMode(String label) {
                this.label = label;
            }

            @Override
            public String toString() {
                return label;
            }
        }

        @ConfigOption(name = "Fusions", desc = "Cost and profit per fusion, priced on the bazaar. The two settings below are independent of each other.")
        @ConfigEditorInfoText
        public transient String about = "";

        @Expose
        @ConfigOption(name = "Ingredients", desc = "How you get the two shards to fuse. Instant Buy takes open offers now; Buy Order costs less but waits until it fills.")
        @ConfigEditorDropdown
        public BuyMode ingredientMode = BuyMode.INSTANT_BUY;

        @Expose
        @ConfigOption(name = "Result", desc = "How you turn the fused shard into coins. Instant Sell pays right now; Sell Order brings more once it fills.")
        @ConfigEditorDropdown
        public ItemValue.PriceMode resultMode = ItemValue.PriceMode.INSTANT_SELL;

        /**
         * By how many percent your own Forge runs faster.
         *
         * The Quick Forge perk in the Heart of the Mountain shortens every Forge time. How
         * much it is for you is written in the perk - the number is entered
         * here instead of guessed: it depends on the perk level, and a
         * derived formula would be a claim about other people's numbers.
         *
         * Zero means: the times are shown as the directory knows them.
         */
        @Expose
        @ConfigOption(name = "Quick Forge", desc = "Percent your own forge is faster, from the Quick Forge perk. Read it off the perk in the Heart of the Mountain; 0 shows the base times.")
        @ConfigEditorSlider(minValue = 0, maxValue = 30, minStep = 1)
        public int quickForgePercent = 0;

        @ConfigOption(name = "Open the list", desc = "Same as /shoki shardprofit.")
        @ConfigEditorButton(buttonText = "Open")
        public transient Runnable open = () -> {
        };
    }


    /**
     * Up to 1.0.0 the three sections were accordions in a category "ShokiTeufel".
     * Only for taking over old settings - no longer carries a display.
     */
    @Expose
    public LegacyCustomize customize = null;

    public static class LegacyCustomize {
        @Expose public List<CustomMob> customTargets = null;
        @Expose public List<ChatRule> chatRules = null;
        @Expose public List<String> discoveredAreas = null;
        @Expose public String pickRadius = null;
        @Expose public Boolean debugLogging = null;
        @Expose public Boolean shinyAlertEnabled = null;
        @Expose public String shinyColor = null;
        @Expose public Boolean sparklingEnabled = null;
        @Expose public String sparklingColor = null;
        @Expose public Boolean highlightSafariWalls = null;
        @Expose public Boolean safariBiomeOnly = null;
        @Expose public String wallColor = null;
        @Expose public Boolean highlightMounds = null;
        @Expose public String moundColor = null;
    }

    /**
     * What applies to all boxes, regardless of what is in them.
     *
     * Position, size and appearance are not properties of the Safari or the mobs -
     * the same setting affects every box. In a tab next to the contents
     * you would search for it in vain as soon as you have the wrong content in mind.
     */
    public static class HudCategory {

        @ConfigOption(name = "Move Panels", desc = "Drag panels where you want them. Scroll over one to resize it. Click a panel and use the slider at the bottom for background transparency.")
        @ConfigEditorButton(buttonText = "Open")
        public transient Runnable openHudEditor = () -> {
        };

        @Expose
        @ConfigOption(name = "Editor key", desc = "Opens the panel editor, same as /shoki hud. Not in chat, on signs or typing windows. Enter cannot be used; avoid movement or hotbar keys.")
        @ConfigEditorKeybind(defaultKey = -1)
        public int editorKey = -1;

        /** Has a key for the HUD editor been chosen? (Values below 32 are not keys, as with the mod's other keys) */
        public boolean hasEditorKey() {
            return editorKey >= 32;
        }

        @Expose
        @ConfigOption(name = "Editor shows", desc = "In /shoki hud: only the panels that are on right now - or all of them (switch on), so you can place them before switching them on.")
        @ConfigEditorBoolean
        public boolean editorShowsAll = false;

        /**
         * The third choice of the "Show" button in the HUD editor (requested by the user, 7.12.: "in /shoki hud, besides Show only Active and Show All there should also be Show on map active"): only the boxes that are on
         * AND may appear on the map you are currently on ({@code SafariHud.Panel#showsHere}, so with the areas from the "Areas" button). Wins over {@link #editorShowsAll}. New field,
         * so that an old file with {@code editorShowsAll} keeps running unchanged.
         */
        @Expose
        @ConfigOption(name = "Editor map only", desc = "In /shoki hud: only the panels that are on and allowed on the map you are on (see Areas). Beats 'Editor shows'.")
        @ConfigEditorBoolean
        public boolean editorMapOnly = false;

        /** Which boxes the HUD editor shows: the three choices of the "Show" button, in the order the click cycles through them */
        public enum EditorShows {
            ACTIVE("Show: Active only"), ALL("Show: All panels"), MAP("Show: Map active");

            public final String label;

            EditorShows(String label) {
                this.label = label;
            }

            /** The state after one click: Active -> All -> Map -> Active again */
            public EditorShows next() {
                return switch (this) {
                    case ACTIVE -> ALL;
                    case ALL -> MAP;
                    case MAP -> ACTIVE;
                };
            }

            /**
             * Pure: does the editor show this box?
             *
             * @param on     the box is on ({@code SafariHud.Panel#visible})
             * @param here   the box may appear on the current map ({@code SafariHud.Panel#showsHere})
             * @param mobBox is it the mob box? It depends on the Mob Visuals and is shown even with "All" only when it is on
             */
            public boolean shows(boolean on, boolean here, boolean mobBox) {
                return switch (this) {
                    case ACTIVE -> on;
                    case ALL -> on || !mobBox;
                    case MAP -> on && here;
                };
            }
        }

        /** The chosen view of the editor: the map choice wins, then "All", otherwise only the active ones */
        public EditorShows editorMode() {
            if (editorMapOnly) return EditorShows.MAP;
            return editorShowsAll ? EditorShows.ALL : EditorShows.ACTIVE;
        }

        /** Sets the view so that exactly one of the two settings is on (or none with "Active only") */
        public void setEditorMode(EditorShows mode) {
            editorShowsAll = mode == EditorShows.ALL;
            editorMapOnly = mode == EditorShows.MAP;
        }

        @Expose
        @ConfigOption(name = "Ask before reset", desc = "Asks 'Reset the tracker?' before the Profit or Sea creature tracker is reset, from the panel or the settings. Off: reset right away.")
        @ConfigEditorBoolean
        public boolean confirmReset = true;

        /**
         * A box of its own up to 1.7.1.
         *
         * The day is now in the performance box - one number needs no frame of its
         * own, and certainly not two boxes for the same number. The field only stays
         * in order to take over the old setting once; it no longer shows up
         * in the menu.
         */
        @Expose
        public DayHudCategory day = new DayHudCategory();

        /**
         * Up to 2.12.6 a tab of its own "Pet" in the HUD; since 2.12.7 the box is under Inventory > Pets > Pet panel ({@link PetsCategory#petHud}). This field only still exists
         * so that old files can be read ({@link ModConfig#migrateInventoryGroups}); what is there moves over once, after that it is empty and is no longer saved.
         */
        @Expose
        public PetHudCategory pet = null;

        @Expose
        @Category(name = "Performance", desc = "Frames per second, server speed and ping, each on its own.")
        public PerformanceHudCategory performance = new PerformanceHudCategory();

        /**
         * Per box, the areas in which it may appear. An empty or missing list
         * means: the built-in default applies (Safari boxes only on the Safari, the rest
         * everywhere). This is set in the HUD editor, button "Areas".
         *
         * Deliberately a table instead of one field per box: new boxes then need no
         * new setting, they are included right away.
         */
        @Expose
        public Map<String, List<String>> panelAreas = new HashMap<>();

        /** The list of a box, always present - for editing in the picker */
        public List<String> areasFor(String panel) {
            if (panelAreas == null) panelAreas = new HashMap<>();
            return panelAreas.computeIfAbsent(panel, key -> new ArrayList<>());
        }

        /**
         * When a box can be seen: outside, with a window open, or always.
         *
         * Meant for boxes that are only of interest when looking into the inventory - an
         * overview that only takes up space in combat does not belong on the screen permanently.
         */
        public enum HudWhen {
            ALWAYS("Always"), WORLD("Outside only"), INVENTORY("Inventory only");

            public final String label;

            HudWhen(String label) {
                this.label = label;
            }
        }

        /** Per box, when it may appear. If the entry is missing, the box's default applies ({@link #defaultWhen}), almost always ALWAYS */
        @Expose
        public Map<String, String> panelWhen = new HashMap<>();

        /**
         * The default of a box as long as no choice of your own is saved: almost all always, the plot map only with a window open (requested by the user, 28.11.: "the
         * plots by default only in the Garden and only when the inventory is open"; in the Garden it is only there anyway). The name is that of the box ({@code SafariHud.Panel#name()}).
         */
        public static HudWhen defaultWhen(String panel) {
            return "GARDEN_PLOTS".equals(panel) ? HudWhen.INVENTORY : HudWhen.ALWAYS;
        }

        public HudWhen whenFor(String panel) {
            if (panelWhen == null) panelWhen = new HashMap<>();
            String stored = panelWhen.get(panel);
            if (stored == null) return defaultWhen(panel);
            try {
                return HudWhen.valueOf(stored);
            } catch (IllegalArgumentException e) {
                return defaultWhen(panel);
            }
        }

        /** Save the choice; if it is the box's default, the entry is dropped (so that a later change of the default stays effective) */
        public void setWhen(String panel, HudWhen when) {
            if (panelWhen == null) panelWhen = new HashMap<>();
            if (when == defaultWhen(panel)) panelWhen.remove(panel);
            else panelWhen.put(panel, when.name());
        }

        /** May the box appear here? Null means: no choice of your own made */
        public Boolean allowsHere(String panel, String area) {
            if (panelAreas == null) return null;
            return AreaFilter.allows(panelAreas.get(panel), area);
        }

        @Expose
        @ConfigOption(name = "Glowing text", desc = "Draws panel text with a dark outline in its own colour, like glow-ink signs. Costs frames: every line is drawn five times.")
        @ConfigEditorBoolean
        public boolean glowingHudText = false;

        /**
         * Bold print for the numbers in the boxes (amounts, prices, totals) - only when displaying, never in the value itself: chat, commands and
         * party messages still get the plain text. On by default; a boolean needs no repair on loading (if the field is missing
         * in an old file, the default applies).
         */
        @Expose
        @ConfigOption(name = "Bold numbers", desc = "Draws the amounts in the panels (profit, prices, values) in bold. The short form (k, M, B) stays.")
        @ConfigEditorBoolean
        public boolean boldNumbers = true;

        /**
         * Up to 2.4.8 the glow was on by default and cost half of the playtime with large panels; since 2.4.9 it is off by default.
         * An old file still carries the old "on" (the default was written along): {@link ModConfig#migrateHudGlow} sets it to off once.
         */
        @Expose
        public boolean glowDefaultMoved = false;
    }

    public static class MobVisualsCategory {

        @Expose
        @ConfigOption(name = "Mob Visuals", desc = "Master switch. Off pauses everything in this tab at once, without losing any setting.")
        @ConfigEditorBoolean
        public boolean masterEnabled = true;
        // Base size of the nameplate. 1.0 looks like GUI scale 4
        public static final float DEFAULT_NAMEPLATE_SCALE = 1.0f;
        public static final double MIN_RADIUS = 16.0;
        public static final double MAX_RADIUS = 1024.0;

        @Expose
        public List<CustomMob> customTargets = new ArrayList<>();

        // ------ Own mobs ------

        @Expose
        @ConfigOption(name = "Mob Name", desc = "Part of the mob name, for example Graveyard Zombie. Level and health in the nametag are ignored automatically.")
        @ConfigEditorText
        public String customInput = "";

        // Buttons are not saved, so make them transient without @Expose
        @ConfigOption(name = "Add", desc = "Adds the name above to your own list.")
        @ConfigEditorButton(buttonText = "Add")
        public transient Runnable addCustomInput = () -> {
            String cleaned = CustomMob.cleanPattern(customInput);
            if (cleaned.isEmpty()) return;
            boolean exists = customTargets.stream()
                    .anyMatch(m -> m.pattern.equalsIgnoreCase(cleaned));
            if (!exists) customTargets.add(CustomMob.byName(cleaned, CustomMob.DEFAULT_COLOR));
            customInput = "";
        };

        @ConfigOption(name = "Add Nearby", desc = "Pick from what is around you and keep it permanently.")
        @ConfigEditorButton(buttonText = "Nearby")
        public transient Runnable openNearbyPicker = () -> {
        };

        @ConfigOption(name = "Your Mobs", desc = "Shows your own list. Change name, colour, toggle or remove entries.")
        @ConfigEditorButton(buttonText = "Manage")
        public transient Runnable openCustomManager = () -> {
        };

        @ConfigOption(name = "Remove All", desc = "Empties your own list.")
        @ConfigEditorButton(buttonText = "None")
        public transient Runnable clearCustomTargets = () -> customTargets.clear();

        // MoulConfig sliders have a fixed 55px value box that cannot fit 4 digits, so use text input
        @Expose
        @ConfigOption(name = "Search Radius", desc = "How far the pickers look, in blocks (16 - 1024). Beyond about 128 blocks there is usually nothing to find.")
        @ConfigEditorText
        public String pickRadius = "48";

        // ------ Appearance of the markers ------

        @Expose
        @ConfigOption(name = "Highlight", desc = "Outlines the target mobs with a glow.")
        @ConfigEditorBoolean
        public boolean enableHighlight = true;

        @Expose
        @ConfigOption(name = "Tracer", desc = "Draws a line to the target mobs.")
        @ConfigEditorBoolean
        public boolean enableTracer = true;

        @Expose
        @ConfigOption(name = "Box", desc = "Box around Sparkling critters and the Hideyho finder. Your Mobs use the B button in their own row instead.")
        @ConfigEditorBoolean
        public boolean enableBox = false;

        @Expose
        @ConfigOption(name = "Nameplate", desc = "Shows a nameplate on the target mobs.")
        @ConfigEditorBoolean
        public boolean enableNameplate = true;

        @Expose
        @ConfigOption(name = "Nameplate Size", desc = "Changes nameplate text size.")
        @ConfigEditorSlider(minValue = 0.25f, maxValue = 3.0f, minStep = 0.05f)
        public float nameplateScale = DEFAULT_NAMEPLATE_SCALE;

        @ConfigOption(name = "Reset Nameplate Size", desc = "Reset to default.")
        @ConfigEditorButton(buttonText = "Reset")
        public transient Runnable resetNameplateScale = () -> nameplateScale = DEFAULT_NAMEPLATE_SCALE;

        @Expose
        @ConfigOption(name = "Nameplate Health", desc = "Shows the mob's health under its name.")
        @ConfigEditorBoolean
        public boolean showNameplateHealth = true;

        @Expose
        @ConfigOption(name = "Nearby panel", desc = "Lists the mobs around you while you play.\nA HUD cannot take clicks - press the key to open the same list and add from there.")
        @ConfigEditorBoolean
        public boolean showNearbyHud = false;

        @Expose
        @ConfigOption(name = "Nearby key hint", desc = "Shows which key opens the list, at the bottom of the panel.")
        @ConfigEditorBoolean
        public boolean showNearbyHint = true;

        @Expose
        public float nearbyHudX = 0.01f;
        @Expose
        public float nearbyHudY = 0.35f;
        @Expose
        public float nearbyHudScale = 1.0f;
        @Expose
        public float nearbyHudAlpha = HUD_BACKGROUND;

        /** The Safari helpers as a sub-tab of their own on the left - hidden like the tab itself */
        @Expose
        @Category(name = "Safari extras", desc = "Safari helpers: the shiny alert and the Hideyho finder.")
        public SafariSecretCategory safari = new SafariSecretCategory();

        /** The same for the shaft: what is here is here on purpose */
        @Expose
        @Category(name = "Mineshaft extras", desc = "Mineshaft helper: corpses recognised across the whole render distance.")
        public MineshaftSecretCategory mineshaft = new MineshaftSecretCategory();

        /** Up to 1.1.17 the three values were directly here; they are taken over into the sub-tab once */
        @Expose @SerializedName("shinyAlert") public Boolean legacyShinyAlert = null;
        @Expose @SerializedName("shinyColour") public String legacyShinyColour = null;
        @Expose @SerializedName("hideyhoFinder") public Boolean legacyHideyhoFinder = null;

        /** One-time takeover of the Shiny switch from the Safari tab */
        @Expose
        public boolean shinyMoved = false;

        public static class MineshaftSecretCategory {

            @ConfigOption(name = "Mineshaft extras", desc = "Normally a corpse is only marked once you are close enough to recognise it yourself. This lifts that limit.")
            @ConfigEditorInfoText
            public transient String about = "";

            /**
             * Recognise the corpses over the whole view distance.
             *
             * The scanner reads the helmet of an armour stand, and an armour stand is loaded
             * long before you can recognise it. So the kind is known at the other end of the shaft
             * before you have looked - that is more than the game gives away.
             * That is why a range applies otherwise, and this switch lifts it.
             */
            @Expose
            @ConfigOption(name = "Corpses at any distance", desc = "Marks every corpse the client knows about, as far as the render distance reaches - not only the ones close enough to make out.")
            @ConfigEditorBoolean
            public boolean corpseAnyDistance = false;
        }

        public static class SafariSecretCategory {

            @Expose
            @ConfigOption(name = "Shiny alert", desc = "Full-screen banner and party call when a Sparkling critter shows up. The banner's design is picked in Alerts > Banner > Sandbox.")
            @ConfigEditorBoolean
            public boolean shinyAlert = true;

            @Expose
            @ConfigOption(name = "Shiny colour", desc = "Colour of the SHINY banner. Click the colour to pick one. The opacity slider changes nothing here.")
            @ConfigEditorColour
            public String shinyColour = ColourText.ofRgb(0xFFD700);

            /** The design of the SHINY banner - chosen in the sandbox (list "Use for") */
            @Expose
            public String shinyBannerDesign = BannerDesign.ALERT_BAND_LONG;

            @Expose
            @ConfigOption(name = "Hideyho finder", desc = "Glow and a line to the nearest Hideyho, like a Your Mobs entry with Highlight and Line - without having to add one.")
            @ConfigEditorBoolean
            public boolean hideyhoFinder = false;

            /** One-time: from 1.1.18 on the Shiny alarm is on for everyone, also in old files */
            @Expose
            public boolean defaultOnApplied = false;
        }

        /** Inputs are free-form, therefore catch them when reading */
        public double pickRadiusBlocks() {
            try {
                double v = Double.parseDouble(pickRadius.trim());
                return Math.max(MIN_RADIUS, Math.min(MAX_RADIUS, v));
            } catch (RuntimeException e) {
                return 48.0;
            }
        }

        /** Which mobs get a Tracer. The display names are used directly as the options on the config screen */
    }

    public static class ChatRulesCategory {

        @Expose
        public List<ChatRule> chatRules = new ArrayList<>();

        /** The design of the banners of all chat rules - chosen in the sandbox (list "Use for") */
        @Expose
        public String announcementDesign = BannerDesign.ALERT_BAND;

        /** Area names discovered while playing. Supplements the fixed base set in KnownAreas */
        @Expose
        public List<String> discoveredAreas = new ArrayList<>();

        @Expose
        @ConfigOption(name = "Alert Volume", desc = "One knob for every alert sound: chat rules, rare loot tiers and the contest warning. A rule's own volume is scaled by this.")
        @ConfigEditorSlider(minValue = 0.0f, maxValue = 1.0f, minStep = 0.05f)
        public float alertVolume = 1.0f;

        @ConfigOption(name = "Test Volume", desc = "Plays one of your alert sounds at the volume above. Uses the first rare loot or contest sound you picked, or a note block if none.")
        @ConfigEditorButton(buttonText = "Test")
        public transient Runnable testAlertVolume = () -> {
        };

        @ConfigOption(name = "Sound Settings", desc = "Opens a window with a volume for every sound file in your sounds folder. It applies wherever the file is used, on top of Alert Volume.")
        @ConfigEditorButton(buttonText = "Open")
        public transient Runnable openSoundSettings = () -> {
        };

        /** File name -> volume in percent (0 to 99). Only files that differ from 100; see SoundVolumes */
        @Expose
        public Map<String, Integer> soundVolumes = new HashMap<>();

        // ==========================================
        // Rare finds as a tab of their own under Alerts. Hypixel's
        // "RARE DROP!" line is read, valued in the Bazaar and Auction House, reported in
        // three tiers - and shared with party or guild if wanted
        // ==========================================
        @Expose
        @Category(name = "Rare Loot", desc = "Rare drops, priced on bazaar and auction house. Three tiers, sharing.")
        public RareLootCategory rareLoot = new RareLootCategory();

        /**
         * Up to 2.12.6 a tab of its own "Pet maxed" under Alerts; since 2.12.7 the function is under Inventory > Pets > Pet maxed ({@link PetsCategory#petMax}). Only still there to read
         * old files ({@link ModConfig#migrateInventoryGroups}): what is there moves over once, after that it is empty.
         */
        @Expose
        public PetMaxCategory petMax = null;

        @Expose
        @Category(name = "Banner", desc = "Drop banner designs: try all twenty, then set each tier in the HUD editor.")
        public BannerCategory banner = new BannerCategory();

        @Expose
        @Category(name = "Reminder", desc = "Reminders for expired cakes, the Dark Auction before it opens, and Ubik's Cube in the Rift.")
        public ReminderCategory reminder = new ReminderCategory();

        /**
         * The threshold taken over from the old chat rules.
         *
         * So that the takeover runs exactly once: without the marker, a threshold later changed
         * by hand would be overwritten again on the next start.
         */
        @Expose
        public boolean valueAlertMigrated = false;
    }

    /** The banner designs: templates and custom builds, plus sandbox and editor */
    public static class BannerCategory {

        @ConfigOption(name = "Sandbox", desc = "Design your own banner: start from a template, change anything, preview it, assign it to a tier.")
        @ConfigEditorButton(buttonText = "Open")
        public transient Runnable openSandbox = () -> {
        };

        @ConfigOption(name = "Editor", desc = "Drag banners and panels into place. Same screen as /shoki hud.")
        @ConfigEditorButton(buttonText = "Open")
        public transient Runnable openEditor = () -> {
        };

        /**
         * What happens when several finds come at the same time.
         *
         * A Nucleus bundle drops four or five things at once. The overlay used to
         * hold only a single state: every new find overwrote the
         * running one, and what was left was whatever the order happened to bring last -
         * not necessarily the most valuable.
         */
        public enum MultiDrop {
            CHEAP_FIRST("One by one, cheap first"),
            RICH_FIRST("One by one, rich first"),
            STACKED("All at once, under each other"),
            NEWEST("Only the newest");

            public final String label;

            MultiDrop(String label) {
                this.label = label;
            }
        }

        @Expose
        @ConfigOption(name = "Several at once", desc = "What happens when a bundle drops several things worth showing: one banner after another, all under each other, or only the newest.")
        @ConfigEditorDropdown
        public MultiDrop multiDrop = MultiDrop.CHEAP_FIRST;

        /** All designs, the templates included. The name is the key */
        @Expose
        public List<BannerDesign> designs = new ArrayList<>();

        /**
         * Which templates have already been created once.
         *
         * Without this list, new templates would only go to those who start the mod for the first
         * time - until now they were created only when the design list was empty.
         * With it, every new template is added once, and whoever deletes it is rid of it
         * for good.
         */
        @Expose
        public List<String> seededPresets = null;

        /** The template "Plain catch" has been enlarged once from 1.4x to 2.4x */
        @Expose
        public boolean plainCatchResized = false;

        /** Old storage up to 1.1.16: place and colour per style. Only still for the takeover */
        @Expose
        public Map<String, BannerLook> looks = null;

        public static class BannerLook {
            @Expose public float x = 0.5f;
            @Expose public float y = 0.3f;
            @Expose public float scale = 1.0f;
            @Expose public String colour = "";
        }

        /** The design with this name, or null */
        public BannerDesign design(String name) {
            if (name == null || designs == null) return null;
            for (BannerDesign d : designs) {
                if (d != null && d.name != null && d.name.equalsIgnoreCase(name.trim())) return d;
            }
            return null;
        }

        /** The design with this name, otherwise the first one - a find should never be left without a banner */
        public BannerDesign designOrDefault(String name) {
            BannerDesign found = design(name);
            if (found != null) return found;
            if (designs != null && !designs.isEmpty() && designs.get(0) != null) return designs.get(0);
            return BannerDesign.presets().get(0);
        }
    }

    /**
     * Reminders. The cake alarm from RiccioFishingUtils, extended by the clickable text that
     * teleports to fetch the cake, and the alarm before the Dark Auction.
     *
     * Each reminder has its own fold-out section. A sub-tab in the tree view would be nicer,
     * but is not possible: MoulConfig knows two levels (tabs and sub-tabs), and Reminder is itself
     * already a sub-tab of Alerts - a third step fails with "double recursive sub category"
     * and the window does not open at all.
     */
    public static class ReminderCategory {

        @ConfigOption(name = "Cake", desc = "Warns in chat when your cake's 48 hours are over, with one click to get new ones. Idea from RiccioFishingUtils.")
        @ConfigEditorAccordion(id = 50)
        public transient boolean cakeFolder = false;

        @Expose
        @ConfigOption(name = "Outdated cake alert", desc = "Reads the Yum! line when you eat a cake and warns in chat once its 48 hours are over. Ported from RiccioFishingUtils.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 50)
        public boolean cakeAlert = false;

        @Expose
        @ConfigOption(name = "Get Cakes command", desc = "Runs when you click [Get Cakes!] in the reminder.")
        @ConfigEditorText
        @ConfigAccordionId(id = 50)
        public String cakeCommand = "/visit SchiggyMobil";

        @Expose
        @ConfigOption(name = "Repeat minutes", desc = "How often the reminder repeats while a cake stays expired. 0: only once per expired cake.")
        @ConfigEditorSlider(minValue = 0f, maxValue = 60f, minStep = 1f)
        @ConfigAccordionId(id = 50)
        public int cakeRepeatMinutes = 5;

        @Expose
        @ConfigOption(name = "Sound", desc = "A short ping with the reminder, at the alert volume.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 50)
        public boolean cakeSound = true;

        @Expose
        @ConfigOption(name = "Skip Ferocity Cake", desc = "For everyone who leaves the Ferocity cake out: the reminder ignores it and takes 19/20 cakes as complete, and the Ferocity cake on islands is painted bright red.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 50)
        public boolean skipFerocityCake = false;

        @ConfigOption(name = "Test", desc = "Shows the reminder line with the clickable [Get Cakes!].")
        @ConfigEditorButton(buttonText = "Test")
        @ConfigAccordionId(id = 50)
        public transient Runnable testCake = () -> {
        };

        @ConfigOption(name = "Clear cakes", desc = "Forgets every remembered cake - for example after eating on another profile.")
        @ConfigEditorButton(buttonText = "Clear")
        @ConfigAccordionId(id = 50)
        public transient Runnable clearCakes = () -> {
        };

        @ConfigOption(name = "Dark Auction", desc = "Warns shortly before the Dark Auction opens. It opens at minute 55 of every real-world hour - every third SkyBlock day.")
        @ConfigEditorAccordion(id = 51)
        public transient boolean darkAuctionFolder = false;

        @Expose
        @ConfigOption(name = "Dark Auction alert", desc = "Warns before the Dark Auction opens, with a banner and a sound. Works anywhere in SkyBlock.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 51)
        public boolean darkAuctionAlert = false;

        @Expose
        @ConfigOption(name = "Warn seconds before", desc = "How many seconds before the opening the alert comes: 10 to 60.")
        @ConfigEditorSlider(minValue = 10f, maxValue = 60f, minStep = 1f)
        @ConfigAccordionId(id = 51)
        public int darkAuctionLeadSeconds = 30;

        @Expose
        @ConfigOption(name = "Banner", desc = "Shows a banner with the alert. The design is picked in Alerts > Banner > Sandbox. Off: the alert only plays its sound.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 51)
        public boolean darkAuctionBanner = true;

        /** The design of the banner - chosen in the sandbox (list "Use for") */
        @Expose
        public String darkAuctionBannerDesign = BannerDesign.ALERT_BAND;

        @Expose
        @ConfigOption(name = "Sound", desc = "Plays a sound with the alert, at the alert volume. Off: the alert stays silent.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 51)
        public boolean darkAuctionSound = true;

        @ConfigOption(name = "Sound file", desc = "Your own file from config/shokimod/sounds. Empty (No sound) plays the standard ping.")
        @ConfigEditorButton(buttonText = "Pick")
        @ConfigAccordionId(id = 51)
        public transient Runnable openDarkAuctionSound = () -> {
        };

        @Expose
        public String darkAuctionSoundFile = "";

        @ConfigOption(name = "Test Dark Auction alert", desc = "Plays the alert once, as it would come before the opening.")
        @ConfigEditorButton(buttonText = "Test")
        @ConfigAccordionId(id = 51)
        public transient Runnable testDarkAuction = () -> {
        };

        @ConfigOption(name = "Dark Auction timer", desc = "A panel counting down to the next Dark Auction, always or only in the last seconds before it opens.")
        @ConfigEditorAccordion(id = 81)
        public transient boolean darkAuctionTimerFolder = false;

        @Expose
        @ConfigOption(name = "Timer panel", desc = "Shows minutes and seconds until the next Dark Auction in a panel. Move and resize it in the HUD editor (/shoki hud). Only in SkyBlock.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 81)
        public boolean darkAuctionHud = false;

        @Expose
        @ConfigOption(name = "Only shortly before", desc = "Shows the panel only in the last seconds before the opening, so it is not on screen all the time. Off: the panel is always there.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 81)
        public boolean darkAuctionHudOnlyLast = false;

        @Expose
        @ConfigOption(name = "Show it for the last", desc = "How many seconds before the opening the panel appears: 10 to 60. Only counts with 'Only shortly before' on.")
        @ConfigEditorSlider(minValue = 10f, maxValue = 60f, minStep = 1f)
        @ConfigAccordionId(id = 81)
        public int darkAuctionHudSeconds = 30;

        // Position of the box, set via /shoki hud
        @Expose
        public float darkAuctionHudX = 0.75f;
        @Expose
        public float darkAuctionHudY = 0.22f;
        @Expose
        public float darkAuctionHudScale = 1.0f;
        @Expose
        public float darkAuctionHudAlpha = HUD_BACKGROUND;

        // Up to 1.15.14 the warning about full pest traps was here too. It now lives under
        // Garden > Traps; these fields only still exist so that old files can be read
        // (see migratePestTraps). Once they have been taken over, they are null and are no longer
        // written
        @Expose
        public Boolean pestTrapAlert = null;
        @Expose
        public Integer pestTrapAt = null;
        @Expose
        public Integer pestTrapRepeatMinutes = null;
        @Expose
        public Integer pestTrapAwayMinutes = null;
        @Expose
        public String pestTrapCommand = null;
        @Expose
        public Boolean pestTrapSound = null;
        @Expose
        public String pestTrapSoundFile = null;

        /** Cakes and when it was eaten (milliseconds) */
        @Expose
        public Map<String, Long> cakes = new HashMap<>();

        @ConfigOption(name = "Ubik's Cube", desc = "Chat reminder and screen panel for Ubik's Cube in the Rift. /shoki ubik shows what the mod knows. Idea from SkyHanni.")
        @ConfigEditorAccordion(id = 141)
        public transient boolean ubikFolder = false;

        @Expose
        @ConfigOption(name = "Ubik's Cube reminder", desc = "Starts the 2 hour wait when you open Split or Steal and says so in chat when it is over. Ported from SkyHanni.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 141)
        public boolean ubikAlert = false;

        @Expose
        @ConfigOption(name = "Sound", desc = "A short ping with the reminder, at the alert volume.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 141)
        public boolean ubikSound = true;

        @Expose
        @ConfigOption(name = "Show panel", desc = "Shows the wait on screen: the time left, then READY. Move it in the HUD editor (/shoki hud). Works without the reminder.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 141)
        public boolean ubikHud = false;

        @Expose
        @ConfigOption(name = "Only when ready", desc = "Shows the panel only once Ubik's Cube can be played again. Off: the panel is always there, with the time left.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 141)
        public boolean ubikHudOnlyReady = false;

        @ConfigOption(name = "Test", desc = "Shows the reminder line once.")
        @ConfigEditorButton(buttonText = "Test")
        @ConfigAccordionId(id = 141)
        public transient Runnable testUbik = () -> {
        };

        @ConfigOption(name = "Forget wait", desc = "Forgets the remembered wait - for example after switching to another profile.")
        @ConfigEditorButton(buttonText = "Forget")
        @ConfigAccordionId(id = 141)
        public transient Runnable clearUbik = () -> {
        };

        /**
         * When Ubik's Cube can be played again (milliseconds since 1970); 0: nothing remembered. The point in time stays after the message (until the window opens again), so that
         * the box can show "READY" and {@code /shoki ubik} can give information; up to 2.14.17 it was set to 0 with the message.
         */
        @Expose
        public long ubikReadyAt = 0L;

        /** Has the remembered point in time already been dealt with (reported or passed without a message)? False again with every new point in time */
        @Expose
        public boolean ubikAnnounced = false;

        // Position of the box, set via /shoki hud
        @Expose
        public float ubikHudX = 0.75f;
        @Expose
        public float ubikHudY = 0.30f;
        @Expose
        public float ubikHudScale = 1.0f;
        @Expose
        public float ubikHudAlpha = HUD_BACKGROUND;
    }

    /**
     * Rare finds from the chat: three tiers and sharing.
     *
     * A find only triggers the highest tier it reaches: whoever finds 50M
     * gets the 50M alarm and not additionally the two below it. The tiers
     * may be in any order - what counts is the threshold, not
     * the number.
     *
     * The fields repeat three times because MoulConfig only knows flat fields in
     * a category. The handler sees none of this: {@link #tiers()} gives
     * it the three tiers as values.
     *
     * Rebuild of Skysoft's Rare Drop Titles and Rare Loot Sharing (LGPL-3.0).
     */
    public static class RareLootCategory {

        @Expose
        @ConfigOption(name = "Enabled", desc = "Prices Hypixel's RARE DROP! lines on the bazaar or, failing that, the auction house. Off means no price is requested.")
        @ConfigEditorBoolean
        public boolean enabled = false;

        /**
         * The second way to the find: looking instead of listening.
         *
         * Hypixel does not report every find. What falls into the inventory without a line is never seen
         * by the chat - and therefore not by this alarm either. With this switch the
         * inventory is watched in addition; the tiers apply unchanged, so
         * only what would be expensive enough anyway gets through.
         *
         * On by default, since 1.7.12. Off was the caution of not changing the behaviour without
         * notice - it cost exactly the case the switch was
         * built for: a fished Moby-Duck, 1.4M in the Auction House, triggered no
         * alarm because Hypixel writes no line for it. Whoever turns the alarm on
         * wants to see expensive finds and not have to know which of them Hypixel
         * announces. The tiers still decide, so only what is
         * expensive enough anyway gets through.
         */
        /**
         * How often the default has already been enforced.
         *
         * A changed default only helps new files: whoever had already saved the switch
         * once - and every version that knew the field does that - keeps
         * the old zero. That was exactly the reported case. That is why the change is
         * actively applied once; whoever turns it off themselves afterwards keeps that.
         */
        @Expose
        public int watchVersion = 0;

        @Expose
        @ConfigOption(name = "Watch inventory", desc = "Also alerts on items that appear in your inventory without a chat line, e.g. a fished Moby-Duck. Tier thresholds still decide.")
        @ConfigEditorBoolean
        public boolean watchInventory = true;

        @Expose
        @ConfigOption(name = "Shard price", desc = "Which bazaar price counts for shards. Instant Sell is what selling now pays; Sell Order is what a listed order brings once it fills.")
        @ConfigEditorDropdown
        public ItemValue.PriceMode shardPriceMode = ItemValue.PriceMode.INSTANT_SELL;

        @Expose
        @ConfigOption(name = "Bazaar price", desc = "Which bazaar price counts for every other bazaar item.")
        @ConfigEditorDropdown
        public ItemValue.PriceMode bazaarPriceMode = ItemValue.PriceMode.INSTANT_SELL;

        /**
         * Whether the Bazaar is fetched fresh all the time or only when looking.
         *
         * Hypixel resets the Bazaar every twenty seconds, and compressed it is
         * four hundred and eighty kilobytes - every fifteen seconds that makes about
         * a hundred megabytes per hour. For the profit windows this is worth it
         * as long as you are looking into them; around the clock for every find in chat it is
         * a lot of traffic for little: within ten minutes a Bazaar price usually
         * moves by a few percent, and whether a find is worth 41 or 42 million changes
         * nothing about the message.
         *
         * Whoever wants the accuracy anyway turns it on here.
         */
        @Expose
        @ConfigOption(name = "Live bazaar prices", desc = "Fetches bazaar prices every 15 seconds instead of every 10 minutes. Costs about 100 MB per hour.")
        @ConfigEditorBoolean
        public boolean liveBazaarAlways = false;

        /**
         * What happens when two finds trigger a sound almost at the same time (a loot bundle, two lines in a row).
         *
         * Since 2.1.6 each tier has its own channel, so the sounds overlap; before that the second cut off the first.
         * One after another means: the queue collects briefly, plays the highest tier first and the next one only when the current one
         * is finished. The dye alarm takes precedence over all tiers.
         */
        public enum SoundOrder {
            TOGETHER("All at once"),
            RICH_FIRST("One by one, rich first");

            private final String label;

            SoundOrder(String label) {
                this.label = label;
            }

            @Override
            public String toString() {
                return label;
            }
        }

        @Expose
        @ConfigOption(name = "Several sounds", desc = "What happens when two finds ring at about the same time: one after the other, richest tier first (dye alert always first), or all at once.")
        @ConfigEditorDropdown
        public SoundOrder soundOrder = SoundOrder.RICH_FIRST;

        /**
         * Only for folding open and closed. MoulConfig keeps the state itself and never
         * writes into this field - therefore no switch may hang on the header
         */
        @ConfigOption(name = "Dye alert", desc = "Gives dyes their own alert whatever their price, skipping the tiers, since a dye's worth says little.")
        @ConfigEditorAccordion(id = 26)
        public transient boolean dyeFolder = false;

        @Expose
        @ConfigOption(name = "Read dye drops", desc = "Hypixel announces dyes as \"WOW! ... found a Necron Dye!\" instead of RARE DROP!. Off means the mod ignores those lines entirely.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 26)
        public boolean dyeDrops = true;

        @Expose
        @ConfigOption(name = "Dyes from other players", desc = "The dye announcement goes to the whole server. Off means only your own dyes fire.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 26)
        public boolean dyeDropsFromOthers = false;

        @Expose
        @ConfigOption(name = "Own alert", desc = "On: every dye fires this alert, whatever it is worth. Off: dyes go through the ordinary tiers instead, and a dye below Tier 1 stays silent.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 26)
        public boolean dyeAlert = true;

        @Expose
        @ConfigOption(name = "Banner", desc = "Large text across the screen.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 26)
        public boolean dyeBanner = true;

        @Expose
        @ConfigOption(name = "Banner", desc = "Name of the banner design the dye alert shows. Build one in Alerts > Banner > Sandbox.")
        @ConfigEditorText
        @ConfigAccordionId(id = 26)
        public String dyeDesign = "Dye alert";

        @Expose
        @ConfigOption(name = "Toast", desc = "Small box in the top right corner.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 26)
        public boolean dyeToast = true;

        @Expose
        @ConfigOption(name = "Chat line", desc = "Writes the dye and its value into your chat.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 26)
        public boolean dyeChat = false;

        @ConfigOption(name = "Sound", desc = "Your own file from config/shokimod/sounds. Leave empty for silence.")
        @ConfigEditorButton(buttonText = "Pick")
        @ConfigAccordionId(id = 26)
        public transient Runnable openDyeSound = () -> {
        };

        @Expose
        public String dyeSound = "";

        @ConfigOption(name = "Test", desc = "Fires the dye alert once with a sample dye, so you can see and hear what you set.")
        @ConfigEditorButton(buttonText = "Test")
        @ConfigAccordionId(id = 26)
        public transient Runnable testDye = () -> {
        };


        /**
         * Only for folding open and closed. MoulConfig keeps the state itself and never
         * writes into this field - therefore no switch may hang on the header
         */
        @ConfigOption(name = "Tier 1", desc = "From the threshold below up. A drop that also clears a higher tier fires only that one.")
        @ConfigEditorAccordion(id = 21)
        public transient boolean tier1Folder = false;

        @Expose
        @ConfigOption(name = "Enabled", desc = "Off means this tier never fires, even if the drop reaches its threshold.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 21)
        public boolean tier1Enabled = true;

        @Expose
        @ConfigOption(name = "Threshold", desc = "Coins. Short forms work: 500k, 5M, 1.2B. Counted is the whole drop, so 3x counts three times.")
        @ConfigEditorText
        @ConfigAccordionId(id = 21)
        public String tier1Threshold = "1M";

        @Expose
        @ConfigOption(name = "Banner", desc = "Large text across the screen.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 21)
        public boolean tier1Banner = true;

        @Expose
        @ConfigOption(name = "Banner", desc = "Name of the banner design this tier shows. Pick or build one in Alerts > Banner > Sandbox, where Use for Tier sets this for you.")
        @ConfigEditorText
        @ConfigAccordionId(id = 21)
        public String tier1Design = "Classic band";

        /** Old storage up to 1.1.16, only for the takeover */
        @Expose
        public String tier1Style = null;


        @Expose
        @ConfigOption(name = "Toast", desc = "Small box in the top right corner.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 21)
        public boolean tier1Toast = true;

        @Expose
        @ConfigOption(name = "Chat line", desc = "Writes the drop and its value into your chat.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 21)
        public boolean tier1Chat = false;

        @ConfigOption(name = "Sound", desc = "Your own file from config/shokimod/sounds. Leave empty for silence.")
        @ConfigEditorButton(buttonText = "Pick")
        @ConfigAccordionId(id = 21)
        public transient Runnable openTier1Sound = () -> {
        };

        @Expose
        public String tier1Sound = "";

        @ConfigOption(name = "Test", desc = "Fires this tier once with a sample drop, so you can see and hear what you set.")
        @ConfigEditorButton(buttonText = "Test")
        @ConfigAccordionId(id = 21)
        public transient Runnable testTier1 = () -> {
        };

        /**
         * Only for folding open and closed. MoulConfig keeps the state itself and never
         * writes into this field - therefore no switch may hang on the header
         */
        @ConfigOption(name = "Tier 2", desc = "From the threshold below up. A drop that also clears a higher tier fires only that one.")
        @ConfigEditorAccordion(id = 22)
        public transient boolean tier2Folder = false;

        @Expose
        @ConfigOption(name = "Enabled", desc = "Off means this tier never fires, even if the drop reaches its threshold.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 22)
        public boolean tier2Enabled = true;

        @Expose
        @ConfigOption(name = "Threshold", desc = "Coins. Short forms work: 500k, 5M, 1.2B. Counted is the whole drop, so 3x counts three times.")
        @ConfigEditorText
        @ConfigAccordionId(id = 22)
        public String tier2Threshold = "25M";

        @Expose
        @ConfigOption(name = "Banner", desc = "Large text across the screen.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 22)
        public boolean tier2Banner = true;

        @Expose
        @ConfigOption(name = "Banner", desc = "Name of the banner design this tier shows. Pick or build one in Alerts > Banner > Sandbox, where Use for Tier sets this for you.")
        @ConfigEditorText
        @ConfigAccordionId(id = 22)
        public String tier2Design = "Classic band";

        /** Old storage up to 1.1.16, only for the takeover */
        @Expose
        public String tier2Style = null;


        @Expose
        @ConfigOption(name = "Toast", desc = "Small box in the top right corner.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 22)
        public boolean tier2Toast = true;

        @Expose
        @ConfigOption(name = "Chat line", desc = "Writes the drop and its value into your chat.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 22)
        public boolean tier2Chat = false;

        @ConfigOption(name = "Sound", desc = "Your own file from config/shokimod/sounds. Leave empty for silence.")
        @ConfigEditorButton(buttonText = "Pick")
        @ConfigAccordionId(id = 22)
        public transient Runnable openTier2Sound = () -> {
        };

        @Expose
        public String tier2Sound = "";

        @ConfigOption(name = "Test", desc = "Fires this tier once with a sample drop, so you can see and hear what you set.")
        @ConfigEditorButton(buttonText = "Test")
        @ConfigAccordionId(id = 22)
        public transient Runnable testTier2 = () -> {
        };

        /**
         * Only for folding open and closed. MoulConfig keeps the state itself and never
         * writes into this field - therefore no switch may hang on the header
         */
        @ConfigOption(name = "Tier 3", desc = "From the threshold below up. A drop that also clears a higher tier fires only that one.")
        @ConfigEditorAccordion(id = 23)
        public transient boolean tier3Folder = false;

        @Expose
        @ConfigOption(name = "Enabled", desc = "Off means this tier never fires, even if the drop reaches its threshold.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 23)
        public boolean tier3Enabled = true;

        @Expose
        @ConfigOption(name = "Threshold", desc = "Coins. Short forms work: 500k, 5M, 1.2B. Counted is the whole drop, so 3x counts three times.")
        @ConfigEditorText
        @ConfigAccordionId(id = 23)
        public String tier3Threshold = "50M";

        @Expose
        @ConfigOption(name = "Banner", desc = "Large text across the screen.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 23)
        public boolean tier3Banner = true;

        @Expose
        @ConfigOption(name = "Banner", desc = "Name of the banner design this tier shows. Pick or build one in Alerts > Banner > Sandbox, where Use for Tier sets this for you.")
        @ConfigEditorText
        @ConfigAccordionId(id = 23)
        public String tier3Design = "Classic band";


        /** Old storage up to 1.1.16, only for the takeover */
        @Expose
        public String tier3Style = null;


        @Expose
        @ConfigOption(name = "Toast", desc = "Small box in the top right corner.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 23)
        public boolean tier3Toast = true;

        @Expose
        @ConfigOption(name = "Chat line", desc = "Writes the drop and its value into your chat.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 23)
        public boolean tier3Chat = false;

        @ConfigOption(name = "Sound", desc = "Your own file from config/shokimod/sounds. Leave empty for silence.")
        @ConfigEditorButton(buttonText = "Pick")
        @ConfigAccordionId(id = 23)
        public transient Runnable openTier3Sound = () -> {
        };

        @Expose
        public String tier3Sound = "";

        @ConfigOption(name = "Test", desc = "Fires this tier once with a sample drop, so you can see and hear what you set.")
        @ConfigEditorButton(buttonText = "Test")
        @ConfigAccordionId(id = 23)
        public transient Runnable testTier3 = () -> {
        };

        /**
         * Only for folding open and closed. MoulConfig keeps the state itself and never
         * writes into this field - therefore no switch may hang on the header
         */
        @ConfigOption(name = "Tier 4", desc = "The top tier. From the threshold below up; a drop that reaches it fires only this one.")
        @ConfigEditorAccordion(id = 25)
        public transient boolean tier4Folder = false;

        @Expose
        @ConfigOption(name = "Enabled", desc = "Off means this tier never fires, even if the drop reaches its threshold.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 25)
        public boolean tier4Enabled = false;

        @Expose
        @ConfigOption(name = "Threshold", desc = "Coins. Short forms work: 500k, 5M, 1.2B. Counted is the whole drop, so 3x counts three times.")
        @ConfigEditorText
        @ConfigAccordionId(id = 25)
        public String tier4Threshold = "250M";

        @Expose
        @ConfigOption(name = "Banner", desc = "Large text across the screen.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 25)
        public boolean tier4Banner = true;

        @Expose
        @ConfigOption(name = "Banner", desc = "Name of the banner design this tier shows. Pick or build one in Alerts > Banner > Sandbox, where Use for Tier sets this for you.")
        @ConfigEditorText
        @ConfigAccordionId(id = 25)
        public String tier4Design = "Classic band";

        @Expose
        @ConfigOption(name = "Toast", desc = "Small box in the top right corner.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 25)
        public boolean tier4Toast = true;

        @Expose
        @ConfigOption(name = "Chat line", desc = "Writes the drop and its value into your chat.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 25)
        public boolean tier4Chat = false;

        @ConfigOption(name = "Sound", desc = "Your own file from config/shokimod/sounds. Leave empty for silence.")
        @ConfigEditorButton(buttonText = "Pick")
        @ConfigAccordionId(id = 25)
        public transient Runnable openTier4Sound = () -> {
        };

        @Expose
        public String tier4Sound = "";

        @ConfigOption(name = "Test", desc = "Fires this tier once with a sample drop, so you can see and hear what you set.")
        @ConfigEditorButton(buttonText = "Test")
        @ConfigAccordionId(id = 25)
        public transient Runnable testTier4 = () -> {
        };

        @ConfigOption(name = "Share drops", desc = "Sends valuable drops to your party or guild as RARE DROP! with the value. Your own shared line is never read again.")
        @ConfigEditorAccordion(id = 24)
        public transient boolean shareFolder = false;

        @Expose
        @ConfigOption(name = "Enabled", desc = "Switch the sharing on. Party and Guild below choose where it goes.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 24)
        public boolean shareEnabled = false;

        @Expose
        @ConfigOption(name = "Party", desc = "Send as /pc.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 24)
        public boolean shareParty = true;

        @Expose
        @ConfigOption(name = "Guild", desc = "Send as /gc.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 24)
        public boolean shareGuild = false;

        @Expose
        @ConfigOption(name = "Share from", desc = "Coins. 0 shares every rare drop, even without a known price. Counts for party chat, and guild chat too unless Guild from is set.")
        @ConfigEditorText
        @ConfigAccordionId(id = 24)
        public String shareThreshold = "1M";

        @Expose
        @ConfigOption(name = "Guild from", desc = "Coins, for guild chat only. Empty uses Share from. Set it higher to keep guild chat for big drops, e.g. 35M here and 10M above.")
        @ConfigEditorText
        @ConfigAccordionId(id = 24)
        public String shareGuildThreshold = "";

        @Expose
        @ConfigOption(name = "Share inventory finds", desc = "Also shares valuable finds that showed up in your inventory without a RARE DROP! line. Same chats and thresholds. Needs Watch inventory.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 24)
        public boolean shareInventory = true;

        @Expose
        @ConfigOption(name = "Share dyes", desc = "Posts a dye into the chats picked below whatever it is worth, even when sharing drops is off. Dyes have their own two switches.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 24)
        public boolean dyeShare = false;

        @Expose
        @ConfigOption(name = "Dye to party", desc = "Send a dye to the party chat. Needs Share dyes.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 24)
        public boolean dyeShareParty = false;

        @Expose
        @ConfigOption(name = "Dye to guild", desc = "Send a dye to the guild chat. Needs Share dyes.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 24)
        public boolean dyeShareGuild = false;

        /**
         * Whether the channels for dyes have already been taken over.
         *
         * Until then a dye followed the Party and Guild switches of the drops. Whoever had
         * set it that way should keep it: on the first load these switches are
         * copied once. After that both sides are independent.
         */
        @Expose
        public boolean dyeChannelsMigrated = false;

        @Expose
        @ConfigOption(name = "Message", desc = "Line to send. Placeholders: {prefix} {item} {name} {amount} {mf} {value} (in brackets) {coins} (bare value). Empty = default.")
        @ConfigEditorText
        @ConfigAccordionId(id = 24)
        public String shareTemplate = "{prefix} {item} {mf} {value}";

        @Expose
        @ConfigOption(name = "Show Magic Find", desc = "Fill {mf} with the Magic Find from the drop line, e.g. (+471 MF).")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 24)
        public boolean shareMagicFind = true;

        @Expose
        @ConfigOption(name = "Show value", desc = "Fill {value} and {coins} with the price, e.g. (+121.8k coins).")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 24)
        public boolean shareValue = true;

        @Expose
        @ConfigOption(name = "Message Tier 1", desc = "Used instead of Message when the drop reaches Tier 1. Same placeholders. Empty falls back to Message.")
        @ConfigEditorText
        @ConfigAccordionId(id = 24)
        public String shareTemplate1 = "";

        @Expose
        @ConfigOption(name = "Message Tier 2", desc = "Used when the drop reaches Tier 2. Empty falls back to Message.")
        @ConfigEditorText
        @ConfigAccordionId(id = 24)
        public String shareTemplate2 = "";

        @Expose
        @ConfigOption(name = "Message Tier 3", desc = "Used when the drop reaches Tier 3. Empty falls back to Message.")
        @ConfigEditorText
        @ConfigAccordionId(id = 24)
        public String shareTemplate3 = "";

        /** The template of the reached tier, otherwise the general one */
        public String shareTemplateFor(int tier) {
            String own = switch (tier) {
                case 1 -> shareTemplate1;
                case 2 -> shareTemplate2;
                case 3 -> shareTemplate3;
                default -> null;
            };
            return own == null || own.isBlank() ? shareTemplate : own;
        }

        /** The colour of a tier when none of your own is chosen: green, gold, violet */
        public static int defaultTierColour(int tier) {
            return switch (tier) {
                case 1 -> 0x55FF55;
                case 3 -> 0xFF55FF;
                default -> 0xFFD700;
            };
        }

        /**
         * The design name of a tier.
         *
         * The fourth tier was missing here when it was added: for it the third one was read
         * and written. As a result tier 4 used a design in the game that the sandbox
         * had never assigned, and whoever gave it one actually changed tier 3.
         */
        public String designFor(int tier) {
            return switch (tier) {
                case 1 -> tier1Design;
                case 2 -> tier2Design;
                case 3 -> tier3Design;
                default -> tier4Design;
            };
        }

        public void setDesign(int tier, String name) {
            switch (tier) {
                case 1 -> tier1Design = name;
                case 2 -> tier2Design = name;
                case 3 -> tier3Design = name;
                default -> tier4Design = name;
            }
        }

        /** A tier as the handler sees it */
        public record Tier(int number, boolean enabled, String threshold, boolean banner,
                           boolean toast, boolean chat, String sound, String design) {
        }

        public Tier tier(int number) {
            return switch (number) {
                case 1 -> new Tier(1, tier1Enabled, tier1Threshold, tier1Banner, tier1Toast, tier1Chat, tier1Sound, tier1Design);
                case 2 -> new Tier(2, tier2Enabled, tier2Threshold, tier2Banner, tier2Toast, tier2Chat, tier2Sound, tier2Design);
                case 3 -> new Tier(3, tier3Enabled, tier3Threshold, tier3Banner, tier3Toast, tier3Chat, tier3Sound, tier3Design);
                default -> new Tier(4, tier4Enabled, tier4Threshold, tier4Banner, tier4Toast, tier4Chat, tier4Sound, tier4Design);
            };
        }

        /** This is how many tiers there are - so that nobody elsewhere stops at three again */
        public static final int TIERS = 4;

        public List<Tier> tiers() {
            return List.of(tier(1), tier(2), tier(3), tier(4));
        }
    }


    /**
     * Dojo on the Crimson Isle (requested by the user, 6.12.: "the best solvers" from the mods, modelled on Skyblocker): one switch per test, all off by default.
     * The test itself is recognised by Master Tao's lines in chat (handler/DojoState).
     */
    public static class DojoCategory {

        @ConfigOption(name = "Dojo", desc = "Helpers for Master Tao's Dojo tests on the Crimson Isle (Challenges), one switch per test. Idea from Skyblocker.")
        @ConfigEditorInfoText
        public transient String about = "";

        @Expose
        @ConfigOption(name = "Discipline helper", desc = "Test of Discipline: outlines the zombies your held sword is right for (Wood, Iron, Gold, Diamond) in that sword's colour. Idea from Skyblocker.")
        @ConfigEditorBoolean
        public boolean discipline = false;

        @Expose
        @ConfigOption(name = "Force helper", desc = "Test of Force: shows the time each zombie has left (green, yellow from one second, red at zero). Point-costing zombies get a red outline. Idea from Skyblocker.")
        @ConfigEditorBoolean
        public boolean force = false;

        @Expose
        @ConfigOption(name = "Swiftness helper", desc = "Test of Swiftness: puts a green box, visible through walls, around the newest green wool block, the one to run to next. Idea from Skyblocker.")
        @ConfigEditorBoolean
        public boolean swiftness = false;

        @Expose
        @ConfigOption(name = "Mastery helper", desc = "Test of Mastery: draws a line to the green block to shoot first and the next, with seconds left above each (time to release the bow). Idea from Skyblocker.")
        @ConfigEditorBoolean
        public boolean mastery = false;

        @Expose
        @ConfigOption(name = "Control helper", desc = "Test of Control: draws a box where to aim at the wither skeleton, leading its run. It turns green when you aim at it. Idea from Skyblocker.")
        @ConfigEditorBoolean
        public boolean control = false;

        @Expose
        @ConfigOption(name = "Tenacity helper", desc = "Test of Tenacity: draws a red line along each fireball's path and colours the block it will hit red, so you know what to dodge. Idea from Skyblocker.")
        @ConfigEditorBoolean
        public boolean tenacity = false;

        @Expose
        @ConfigOption(name = "Stamina helper", desc = "Test of Stamina: colours the holes in the rushing walls: green while it is still coming at you, orange once you are through. Idea from Skyblocker.")
        @ConfigEditorBoolean
        public boolean stamina = false;
    }

    public static class SafariCategory {

        @Expose
        @ConfigOption(name = "Hideyho: answer Sure", desc = "When Hideyho asks to play, your key below answers [Sure]. Nothing is sent without the press.")
        @ConfigEditorBoolean
        public boolean hideyhoSure = false;

        @Expose
        @ConfigOption(name = "Hideyho Sure key", desc = "Left mouse button until you pick another. This window calls the left button \"Button 2\".")
        @ConfigEditorKeybind(defaultKey = 1)
        public int hideyhoSureKey = 1;

        @ConfigOption(name = "Marker Settings", desc = "Switch, name and colour side by side, one row per marker.")
        @ConfigEditorButton(buttonText = "Open")
        public transient Runnable openMarkerSettings = () -> {
        };

        @Expose
        @ConfigOption(name = "Hide cold overlay", desc = "No frost around the screen edge while you are in the Safari. The cold itself stays.")
        @ConfigEditorBoolean
        public boolean hideColdOverlay = false;

        // ==========================================
        // Run log and the displays
        // ==========================================

        @Expose
        @ConfigOption(name = "Contest panel", desc = "The running contest with score and remaining time. The clock works everywhere; the score only where the tab list shows it.")
        @ConfigEditorBoolean
        public boolean showContestHud = true;

        @Expose
        @ConfigOption(name = "Warn before the end", desc = "Plays a sound 60 seconds before the contest ends.")
        @ConfigEditorBoolean
        public boolean contestWarning = true;

        @ConfigOption(name = "Warning Sound", desc = "Your own file from config/shokimod/sounds.")
        @ConfigEditorButton(buttonText = "Pick")
        public transient Runnable openContestSound = () -> {
        };

        /**
         * Was here up to 1.1.0 and is now in the HUD tab.
         *
         * Stays as an empty slot so that a switched-off glow does not come back on during the
         * move. No display, only for the takeover.
         */
        @Expose
        public Boolean glowingHudText = null;

        @Expose
        @ConfigOption(name = "Progress HUD", desc = "The two Safari panels and what feeds them.")
        @ConfigEditorAccordion(id = 10)
        @ConfigEditorBoolean
        public boolean progressHudFolder = true;

        @Expose
        @ConfigOption(name = "Track runs", desc = "Read the chat to follow a Safari run: what the party caught, and how long it took.\nNothing is sent anywhere; the lines are only read.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 10)
        public boolean trackRuns = true;

        @Expose
        @ConfigOption(name = "Progress panel", desc = "Run timer, Critterdex for the party and for you, and a bar per biome.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 10)
        public boolean showProgressHud = true;

        @Expose
        @ConfigOption(name = "Missing panel", desc = "What is still uncaught in the biome you are standing in.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 10)
        public boolean showMissingHud = true;

        @Expose
        @ConfigOption(name = "First catch is enough", desc = "Counts a species as done at the first catch. Off: species with a fixed spawn count per run stay listed until all are caught.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 10)
        public boolean firstCatchIsEnough = false;

        @Expose
        @ConfigOption(name = "Per player", desc = "Show who caught how many, under the biome bars. Only with more than one player.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 10)
        public boolean showPerPlayer = true;

        @Expose
        @ConfigOption(name = "Count mounds", desc = "How many Rockmite mounds are standing near you, under the missing list.\nIt counts what is in range, not what is left in the Cavern.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 10)
        public boolean showMoundCount = true;

        @Expose
        @ConfigOption(name = "Count walls", desc = "How many breakable walls are still standing, under the missing list.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 10)
        public boolean showWallCount = true;

        @Expose
        @ConfigOption(name = "Count nests", desc = "How many bee nests are still to punch, under the missing list.\nOnly nests you have come across, not every nest on the map.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 10)
        public boolean showNestCount = true;

        // ==========================================
        // Remembered contest state. The tab list only carries it at the contest location,
        // but it should be shown everywhere - so store it here and keep it updated
        // ==========================================
        @Expose
        public String contestBracket = "";
        @Expose
        public int contestAmount = 0;
        @Expose
        public String contestNext = "";
        /** The learned threshold of the next bracket, not the distance to it */
        @Expose
        public int contestNextThreshold = 0;
        /** SkyBlock date this state belongs to, something like "Winter 7th" */
        @Expose
        public String contestDate = "";
        /** Day on which a warning has already been given - so that the sound comes once and not constantly */
        @Expose
        public String contestWarnedDate = "";
        @Expose
        public String contestWarningSound = "";
        /**
         * When the current phase ends, as a real point in time.
         *
         * Not as a remaining value: a remaining time would have to be updated constantly and
         * in doing so snaps to the coarse source. A fixed end time, on the other hand, can
         * simply be subtracted, and the countdown runs smoothly.
         */
        @Expose
        public long contestEndsAt = 0L;
        /** Whether the contest was running at this point in time or the break in between */
        @Expose
        public boolean contestRunning = true;

        // Position as a fraction of the screen size, so that it survives any resolution
        @Expose
        public float progressHudX = 0.01f;
        @Expose
        public float progressHudY = 0.02f;
        @Expose
        public float progressHudScale = 1.0f;

        @Expose
        public float missingHudX = 0.75f;
        @Expose
        public float missingHudY = 0.02f;
        @Expose
        public float missingHudScale = 1.0f;

        @Expose
        public float contestHudX = 0.4f;
        @Expose
        public float contestHudY = 0.02f;
        @Expose
        public float contestHudScale = 1.0f;

        // Opacity per box, 0.1 to 1.0. It is set in the move window
        @Expose
        public float progressHudAlpha = HUD_BACKGROUND;
        @Expose
        public float missingHudAlpha = HUD_BACKGROUND;
        @Expose
        public float contestHudAlpha = HUD_BACKGROUND;

        // ==========================================
        @ConfigOption(name = "Shiny party call", desc = "Tell the party when you spot a shiny, and hear it when someone else does.")
        @ConfigEditorAccordion(id = 30)
        public transient boolean shinyShareFolder = false;

        @Expose
        @ConfigOption(name = "Call the party", desc = "When a SHINY banner fires, send OMG!! WHO IS THAT SHINY?! as /pc. The text is fixed so every ShokiMod in the party recognises it.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 30)
        public boolean shinyCallParty = true;

        @Expose
        @ConfigOption(name = "Sound on call", desc = "Play a sound whenever someone else's OMG!! WHO IS THAT SHINY?! shows up in chat.")
        @ConfigEditorBoolean
        @ConfigAccordionId(id = 30)
        public boolean shinyCallSound = true;

        @ConfigOption(name = "Call sound", desc = "The file from config/shokimod/sounds. shiny-alert.mp3 comes with the mod and is placed there on first start; pick another if you like.")
        @ConfigEditorButton(buttonText = "Pick")
        @ConfigAccordionId(id = 30)
        public transient Runnable openShinyCallSound = () -> {
        };

        @Expose
        public String shinyCallSoundFile = "shiny-alert.mp3";

        @ConfigOption(name = "Test", desc = "Plays the call sound once.")
        @ConfigEditorButton(buttonText = "Test")
        @ConfigAccordionId(id = 30)
        public transient Runnable testShinyCallSound = () -> {
        };

        // Values without a row of their own. Everything is set via MarkerSettingsScreen
        // ==========================================

        @Expose
        public boolean shinyAlertEnabled = true;
        @Expose
        public String shinyColor = "FFD700";

        @Expose
        public boolean sparklingEnabled = true;
        @Expose
        public String sparklingColor = "FFFF55";

        @Expose
        public boolean highlightSafariWalls = true;
        /**
         * Only show Safari markers when standing in the matching biome.
         * Affects walls (Cavern / Icy) and Rockmite Mounds (Cavern). Can be turned off.
         */
        @Expose
        public boolean safariBiomeOnly = true;
        @Expose
        public String wallColor = "55FFFF";

        @Expose
        public boolean highlightMounds = true;
        @Expose
        public String moundColor = "3AB3DA";

        @Expose
        public boolean enableFloorDrops = true;
        @Expose
        public String floorDropColor = "55FFAA";

        @Expose
        public boolean highlightNests = true;
        @Expose
        public String nestColor = "55FF55";

        /** Frames around hidden critters: only close by and never through walls */
        @Expose
        public boolean markHideon = false;
        @Expose
        public String hideonColor = "5555FF";
        @Expose
        public boolean markDuplico = false;
        @Expose
        public String duplicoColor = "55FF55";

        public int hideonColorRGB() {
            return parseColor(hideonColor, 0x5555FF);
        }

        public int duplicoColorRGB() {
            return parseColor(duplicoColor, 0x55FF55);
        }

        public int shinyColorRGB() {
            return parseColor(shinyColor, 0xFFD700);
        }

        public int sparklingColorRGB() {
            return parseColor(sparklingColor, 0xFFFF55);
        }

        public int wallColorRGB() {
            return parseColor(wallColor, 0x55FFFF);
        }

        public int moundColorRGB() {
            return parseColor(moundColor, 0x3AB3DA);
        }

        public int floorDropColorRGB() {
            return parseColor(floorDropColor, 0x55FFAA);
        }

        public int nestColorRGB() {
            return parseColor(nestColor, 0x55FF55);
        }

        private static int parseColor(String text, int fallback) {
            try {
                return Integer.parseInt(text.trim().replace("#", ""), 16) & 0xFFFFFF;
            } catch (RuntimeException e) {
                return fallback;
            }
        }
    }
}
