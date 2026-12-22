package com.shokiteufel.shokimod.data;

import io.github.notenoughupdates.moulconfig.processor.ConfigProcessorDriver;
import io.github.notenoughupdates.moulconfig.processor.MoulConfigProcessor;
import io.github.notenoughupdates.moulconfig.processor.ProcessedCategory;
import io.github.notenoughupdates.moulconfig.processor.ProcessedOption;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * How the editor sees the tabs that were added after SkyHanni since 2.4.10 (Fishing: Hook display, Bait display, Cocoon settings; Slayer: Cocoon and
 * Spawn particles; Skill progress with Progress bar and Overflow; Inventory with Auction house and Bazaar). The same way as when opening the window:
 * a mistake in the annotations (duplicate group, wrong field type, a third level) would break the window there - here it shows up beforehand.
 */
class ModConfigSkyHanniReiterTest {

    private static final class Ergebnis {
        LinkedHashMap<String, ? extends ProcessedCategory> kategorien;
        String fehlerausgabe;
    }

    private static Ergebnis verarbeiten() {
        ModConfig config = new ModConfig();
        PrintStream alt = System.err;
        ByteArrayOutputStream puffer = new ByteArrayOutputStream();
        Ergebnis e = new Ergebnis();
        try {
            System.setErr(new PrintStream(puffer, true));
            MoulConfigProcessor<ModConfig> prozessor = MoulConfigProcessor.withDefaults(config);
            new ConfigProcessorDriver(prozessor).processConfig(config);
            e.kategorien = prozessor.getAllCategories();
        } finally {
            System.setErr(alt);
        }
        e.fehlerausgabe = puffer.toString();
        return e;
    }

    private static ProcessedCategory nach(Ergebnis e, String teilDesFeldnamens) {
        for (var k : e.kategorien.entrySet()) {
            if (k.getKey().contains(teilDesFeldnamens)) return k.getValue();
        }
        return null;
    }

    @Test
    void theEditorReadsTheWholeConfigWithoutWarnings() {
        Ergebnis e = verarbeiten();
        assertFalse(e.fehlerausgabe.contains("double recursive"), e.fehlerausgabe);
        assertFalse(e.fehlerausgabe.contains("sub categories inside of an accordion"), e.fehlerausgabe);
        assertFalse(e.fehlerausgabe.contains("Cannot mix"), e.fehlerausgabe);
        assertFalse(e.fehlerausgabe.toLowerCase().contains("exception"), e.fehlerausgabe);
        assertFalse(e.fehlerausgabe.toLowerCase().contains("duplicate"), e.fehlerausgabe);
    }

    @Test
    void theNewFishingTabsAreSubCategoriesOfFishing() {
        Ergebnis e = verarbeiten();
        ProcessedCategory fishing = nach(e, "ModConfig.fishing");
        assertNotNull(fishing, "the Fishing tab");
        for (String name : new String[] {"FishingCategory.hookDisplay", "FishingCategory.baitDisplay", "FishingCategory.cocoon"}) {
            ProcessedCategory c = nach(e, name);
            assertNotNull(c, name);
            assertEquals(fishing.getIdentifier(), c.getParentCategoryId(), name + " is under Fishing");
        }
    }

    @Test
    void skillProgressHasTheBarAndOverflowBelowIt() {
        Ergebnis e = verarbeiten();
        ProcessedCategory skill = nach(e, "ModConfig.skillProgress");
        assertNotNull(skill, "the Skill progress tab");
        for (String name : new String[] {"SkillProgressCategory.bar", "SkillProgressCategory.overflow"}) {
            ProcessedCategory c = nach(e, name);
            assertNotNull(c, name);
            assertEquals(skill.getIdentifier(), c.getParentCategoryId(), name + " is under Skill progress");
        }
    }

    @Test
    void inventoryHasTheGroupTabsAndTheFunctionsAreFoldersInThem() {
        Ergebnis e = verarbeiten();
        ProcessedCategory inventory = nach(e, "ModConfig.inventory");
        assertNotNull(inventory, "the Inventory tab");
        // Since 2.11.9: Bazaar and Auction House, sacks and pets each a sub-tab (there is no third level of tabs - the features inside are folders)
        for (String name : new String[] {"InventoryCategory.bazaarAuction", "InventoryCategory.sacks", "InventoryCategory.pets", "InventoryCategory.itemValue"}) {
            ProcessedCategory c = nach(e, name);
            assertNotNull(c, name);
            assertEquals(inventory.getIdentifier(), c.getParentCategoryId(), name + " is under Inventory");
        }
        // The old sub-tabs per feature no longer exist
        for (String name : new String[] {"InventoryCategory.auctions", "InventoryCategory.flips", "InventoryCategory.recipeCost", "InventoryCategory.searchOverlay",
                "InventoryCategory.quickSearch", "InventoryCategory.auctionDuration", "InventoryCategory.sackValue", "InventoryCategory.petLevel"}) {
            assertNull(nach(e, name), name + " is no longer a sub-tab");
        }
    }

    @Test
    void theGroupTabsHoldOneFolderForEachFunction() {
        Ergebnis e = verarbeiten();
        assertFalse(e.fehlerausgabe.contains("sub categories inside of an accordion"), e.fehlerausgabe);
        ProcessedCategory bazaar = nach(e, "InventoryCategory.bazaarAuction");
        assertNotNull(bazaar);
        assertEquals(List.of("Bazaar / Auction House", "Auction house", "Bazaar", "Bazaar flips", "Recipe cost", "Item search", "Search overlay", "Quick search", "Auction duration"),
                folderHeads(bazaar), "one folder per feature, in this order");
        ProcessedCategory sacks = nach(e, "InventoryCategory.sacks");
        assertNotNull(sacks);
        assertEquals(List.of("Sacks & storage", "Sack value", "Sack overview", "Chest value", "Hunting Box value"), folderHeads(sacks));
        ProcessedCategory pets = nach(e, "InventoryCategory.pets");
        assertNotNull(pets);
        // Since 2.12.7 also the pet features from HUD (Pet panel), Alerts (Pet maxed) and Logs (Pet log, a switch without a folder), since 2.12.8 Pet Drop Rarity from Chat (also a switch)
        assertEquals(List.of("Pets", "Pet level number", "Pet candy number", "Pet exp tooltip", "Pet panel", "Pet maxed", "Pet log", "Pet Drop Rarity"), folderHeads(pets));
    }

    /** The header lines of a tab: the info text and the header of each folder (the entries in the folder have a folder number, the header itself has none) */
    private static List<String> folderHeads(ProcessedCategory category) {
        List<String> heads = new ArrayList<>();
        for (ProcessedOption o : category.getOptions()) {
            if (o.getAccordionId() < 0) {
                String shown = String.valueOf(o.getName());
                heads.add(shown.startsWith("MoulConfigText(text=") && shown.endsWith(")") ? shown.substring("MoulConfigText(text=".length(), shown.length() - 1) : shown);
            }
        }
        return heads;
    }

    @Test
    void miscHasTheNpcTrackerBelowIt() {
        Ergebnis e = verarbeiten();
        ProcessedCategory misc = nach(e, "ModConfig.misc");
        assertNotNull(misc, "the Misc tab");
        ProcessedCategory npc = nach(e, "MiscCategory.npcLimit");
        assertNotNull(npc, "MiscCategory.npcLimit");
        assertEquals(misc.getIdentifier(), npc.getParentCategoryId(), "the tracker is under Misc");
        ProcessedCategory legion = nach(e, "MiscCategory.legionBobbin");
        assertNotNull(legion, "MiscCategory.legionBobbin");
        assertEquals(misc.getIdentifier(), legion.getParentCategoryId(), "the Legion/Bobbin Overlay is under Misc");
        assertEquals(5, legion.getOptions().size(), "Info, Enabled, Show Legion, Show Bobbin' Time, Hide without enchant");
        assertTrue(misc.getOptions().size() >= 4, "Info, Shorten /warp, Replace /warp is, Fix item double clicks");
    }

    private static int optionsInFoldOut(ProcessedCategory category, int accordionId) {
        int n = 0;
        for (ProcessedOption o : category.getOptions()) {
            if (o.getAccordionId() == accordionId) n++;
        }
        return n;
    }

    @Test
    void chatHasChatFilterTypesBelowItAndFoldOutsThatHoldTheirOptions() {
        Ergebnis e = verarbeiten();
        ProcessedCategory chat = nach(e, "ModConfig.chatTab");
        assertNotNull(chat, "the Chat tab (not Alerts: that is ModConfig.chat)");
        ProcessedCategory types = nach(e, "ChatTabCategory.filterTypes");
        assertNotNull(types, "ChatTabCategory.filterTypes");
        assertEquals(chat.getIdentifier(), types.getParentCategoryId(), "Chat Filter Types is under Chat");
        // Dungeon Filters: an accordion with the eleven types
        assertEquals(11, optionsInFoldOut(chat, 130), "Dungeon Filters: eleven types");
        // Chat Filter Types: Powder Mining (main switch, two sliders, ten list entries, Goblin Egg, Stronger Tool, seven gemstones)
        assertEquals(22, optionsInFoldOut(types, 131), "Powder Mining");
        assertEquals(9, optionsInFoldOut(types, 132), "Crystal Nucleus: main switch and eight types");
        assertEquals(1, optionsInFoldOut(types, 133), "Foraging");
        assertEquals(2, optionsInFoldOut(types, 134), "Hunting");
        assertEquals(7, optionsInFoldOut(types, 135), "Stash Messages");
        // The Alerts category (field chat) is untouched and a different one
        ProcessedCategory alerts = null;
        for (var k : e.kategorien.entrySet()) {
            if (k.getKey().contains("ModConfig.chat") && !k.getKey().contains("ModConfig.chatTab")) alerts = k.getValue();
        }
        assertNotNull(alerts, "the Alerts tab (ModConfig.chat) stays");
    }

    @Test
    void chatHasRareDropMessagesAndCompactPotionMessagesBelowItInTheOrderOfSkyHanni() {
        Ergebnis e = verarbeiten();
        ProcessedCategory chat = nach(e, "ModConfig.chatTab");
        assertNotNull(chat, "the Chat tab");
        ProcessedCategory rare = nach(e, "ChatTabCategory.rareDrop");
        ProcessedCategory potion = nach(e, "ChatTabCategory.compactPotion");
        assertNotNull(rare, "ChatTabCategory.rareDrop");
        assertNotNull(potion, "ChatTabCategory.compactPotion");
        assertEquals(chat.getIdentifier(), rare.getParentCategoryId(), "Rare Drop Messages is under Chat");
        assertEquals(chat.getIdentifier(), potion.getParentCategoryId(), "Compact Potion Messages is under Chat");
        assertEquals(3, rare.getOptions().size(), "info and two switches (the books; since 2.12.8 Pet Drop Rarity lives under Inventory > Pets)");
        assertEquals(3, potion.getOptions().size(), "info and two switches");

        // The sub-tabs are ordered as in SkyHanni: Chat Filter Types, then Rare Drop Messages, then Compact Potion Messages
        List<String> subTabs = new ArrayList<>();
        for (var k : e.kategorien.entrySet()) {
            if (chat.getIdentifier().equals(k.getValue().getParentCategoryId())) subTabs.add(k.getKey());
        }
        int types = indexOfKeyContaining(subTabs, "ChatTabCategory.filterTypes");
        int rareAt = indexOfKeyContaining(subTabs, "ChatTabCategory.rareDrop");
        int potionAt = indexOfKeyContaining(subTabs, "ChatTabCategory.compactPotion");
        assertTrue(types >= 0 && types < rareAt && rareAt < potionAt, "order of the sub-tabs: " + subTabs);

        // The switches of Chat are in the position that matches SkyHanni's order; the Dungeon Filters are still an accordion with eleven types
        assertEquals(11, optionsInFoldOut(chat, 130), "Dungeon Filters: eleven types");
        List<String> names = new ArrayList<>();
        // The name is a StructuredText; its toString() is "MoulConfigText(text=Name)"
        for (ProcessedOption o : chat.getOptions()) {
            String shown = String.valueOf(o.getName());
            names.add(shown.startsWith("MoulConfigText(text=") && shown.endsWith(")") ? shown.substring("MoulConfigText(text=".length(), shown.length() - 1) : shown);
        }
        String[] skyHanniOrder = {"Dungeon Boss Messages", "Hide Far Deaths", "Compact Bestiary Messages", "Compact Enchanting Rewards", "Compact Jacob Claim",
                "Arachne Hider", "Sack Change Hider", "Only Hide on Garden", "SkyBlock XP in Chat", "Anita's Accessories", "Sky Mall Messages",
                "Show Actual Powder Gained", "Hide Foraging Buff Messages", "Shorten Coin Amounts", "Hide Clickable Hints", "Dark Auction Item Display"};
        int last = -1;
        for (String name : skyHanniOrder) {
            int at = names.indexOf(name);
            assertTrue(at > last, name + " comes after the previous one (position " + at + ", previous " + last + "): " + names);
            last = at;
        }
    }

    private static int indexOfKeyContaining(List<String> keys, String part) {
        for (int i = 0; i < keys.size(); i++) {
            if (keys.get(i).contains(part)) return i;
        }
        return -1;
    }

    private static List<String> optionNames(ProcessedCategory category) {
        List<String> names = new ArrayList<>();
        // The name is a StructuredText; its toString() is "MoulConfigText(text=Name)"
        for (ProcessedOption o : category.getOptions()) {
            String shown = String.valueOf(o.getName());
            names.add(shown.startsWith("MoulConfigText(text=") && shown.endsWith(")") ? shown.substring("MoulConfigText(text=".length(), shown.length() - 1) : shown);
        }
        return names;
    }

    @Test
    void chatPart3PeekChatOnTopSoundResponsesBeforeRareDropAndTabCompleteAtTheEnd() {
        Ergebnis e = verarbeiten();
        assertFalse(e.fehlerausgabe.contains("sub categories inside of an accordion"), e.fehlerausgabe);
        assertFalse(e.fehlerausgabe.toLowerCase().contains("duplicate"), e.fehlerausgabe);
        ProcessedCategory chat = nach(e, "ModConfig.chatTab");
        assertNotNull(chat, "the Chat tab");

        // The sub-tabs in SkyHanni's order; Tab Complete ("Commands" in SkyHanni) at the very end
        List<String> subTabs = new ArrayList<>();
        for (var k : e.kategorien.entrySet()) {
            if (chat.getIdentifier().equals(k.getValue().getParentCategoryId())) subTabs.add(k.getKey());
        }
        int types = indexOfKeyContaining(subTabs, "ChatTabCategory.filterTypes");
        int sound = indexOfKeyContaining(subTabs, "ChatTabCategory.soundResponse");
        int rare = indexOfKeyContaining(subTabs, "ChatTabCategory.rareDrop");
        int potion = indexOfKeyContaining(subTabs, "ChatTabCategory.compactPotion");
        int tab = indexOfKeyContaining(subTabs, "ChatTabCategory.tabComplete");
        assertTrue(types >= 0 && types < sound && sound < rare && rare < potion && potion < tab, "order of the sub-tabs: " + subTabs);

        // Peek Chat is at the very top, Copy Chat after the Dungeon Filters, Current Chat Display after Hide Far Deaths
        List<String> names = optionNames(chat);
        assertEquals("Peek Chat", names.get(0), "at the very top: " + names);
        int dungeonBoss = names.indexOf("Dungeon Boss Messages");
        int copy = names.indexOf("Copy Chat");
        int lastDungeonSwitch = names.indexOf("End (End of run spam)");
        assertTrue(lastDungeonSwitch >= 0 && lastDungeonSwitch < copy && copy < dungeonBoss, "Copy Chat between the Dungeon Filters and Dungeon Boss Messages: " + names);
        int farDeaths = names.indexOf("Hide Far Deaths");
        int display = names.indexOf("Current Chat Display");
        int bestiary = names.indexOf("Compact Bestiary Messages");
        assertTrue(farDeaths >= 0 && farDeaths < display && display < bestiary, "Current Chat Display after Hide Far Deaths: " + names);
        assertEquals(11, optionsInFoldOut(chat, 130), "Dungeon Filters: still eleven types");

        // Sound Responses: Enabled and an accordion with fifteen types
        ProcessedCategory soundCategory = nach(e, "ChatTabCategory.soundResponse");
        assertNotNull(soundCategory);
        assertEquals(chat.getIdentifier(), soundCategory.getParentCategoryId(), "Sound Responses is under Chat");
        assertEquals(15, optionsInFoldOut(soundCategory, 136), "fifteen animal sounds");
        assertTrue(optionNames(soundCategory).contains("Enabled"));

        // Tab Complete: the info text and thirteen switches (Carry Customers is missing on purpose, it needs SkyHanni's Carry Tracker; "Item Search" has been added since 2.8.0, own work)
        ProcessedCategory tabCategory = nach(e, "ChatTabCategory.tabComplete");
        assertNotNull(tabCategory);
        assertEquals(chat.getIdentifier(), tabCategory.getParentCategoryId(), "Tab Complete is under Chat");
        assertEquals(14, tabCategory.getOptions().size(), "info and thirteen switches: " + optionNames(tabCategory));
        assertEquals(List.of("Tab Complete", "Warps", "Island Players", "Friends", "Only Best Friends", "Party", "Guild", "VIP Visits", "/gfs Sack", "View Recipe", "Show Item",
                "Call", "Tab Complete Stash Command", "Item Search (/ahs, /bz)"), optionNames(tabCategory), "in SkyHanni's order, the own option at the end");
    }

    // ---- Chat (part 4): Player Messages and Translator, and the whole order of SkyHanni's ChatConfig ----

    /** The options of a category in the given order: each name comes after the previous one (other options in between are allowed) */
    private static void assertInOrder(List<String> names, String... expected) {
        int last = -1;
        for (String name : expected) {
            int at = names.indexOf(name);
            assertTrue(at > last, name + " comes after the previous one (position " + at + ", previous " + last + "): " + names);
            last = at;
        }
    }

    @Test
    void chatHasAllItsSubTabsAndOptionsInTheOrderOfSkyHannisChatConfig() {
        Ergebnis e = verarbeiten();
        assertFalse(e.fehlerausgabe.contains("sub categories inside of an accordion"), e.fehlerausgabe);
        assertFalse(e.fehlerausgabe.contains("double recursive"), e.fehlerausgabe);
        assertFalse(e.fehlerausgabe.toLowerCase().contains("duplicate"), e.fehlerausgabe);
        ProcessedCategory chat = nach(e, "ModConfig.chatTab");
        assertNotNull(chat, "the Chat tab");

        // The sub-tabs (tabs of their own, so not between the switches): Chat Filter Types, Player Messages, Sound Responses, Rare Drop Messages,
        // Compact Potion Messages, Translator, Chat Tabs (since 2.12.10) - and Tab Complete ("Commands" in SkyHanni) at the very end
        List<String> subTabs = new ArrayList<>();
        for (var k : e.kategorien.entrySet()) {
            if (chat.getIdentifier().equals(k.getValue().getParentCategoryId())) subTabs.add(k.getKey());
        }
        String[] expectedTabs = {"filterTypes", "playerMessages", "soundResponse", "rareDrop", "compactPotion", "translator", "channelTabs", "tabComplete"};
        assertEquals(expectedTabs.length, subTabs.size(), "exactly these sub-tabs: " + subTabs);
        int last = -1;
        for (String tab : expectedTabs) {
            int at = indexOfKeyContaining(subTabs, "ChatTabCategory." + tab);
            assertTrue(at > last, tab + " comes after the previous one: " + subTabs);
            last = at;
        }

        // The switches in the tab itself: Peek Chat, Dungeon Filters, Copy Chat, Dungeon Boss Messages, Hide Far Deaths, Current Chat Display, Compact Bestiary,
        // Compact Enchanting Rewards, Compact Jacob Claim, Arachne Hider, Sack Change Hider, Only Hide on Garden, SkyBlock XP in Chat, Anita's Accessories,
        // Sky Mall, Show Actual Powder Gained, Foraging Buff, Shorten Coin Amounts, Hide Clickable Hints, Dark Auction Item Display
        assertInOrder(optionNames(chat), "Peek Chat", "Dungeon Filters", "Copy Chat", "Dungeon Boss Messages", "Hide Far Deaths", "Current Chat Display",
                "Compact Bestiary Messages", "Compact Enchanting Rewards", "Compact Jacob Claim", "Arachne Hider", "Sack Change Hider", "Only Hide on Garden",
                "SkyBlock XP in Chat", "Anita's Accessories", "Sky Mall Messages", "Show Actual Powder Gained", "Hide Foraging Buff Messages",
                "Shorten Coin Amounts", "Hide Clickable Hints", "Dark Auction Item Display");
    }

    @Test
    void playerMessagesHasTheOptionsOfSkyHanniInTheirOrder() {
        Ergebnis e = verarbeiten();
        ProcessedCategory chat = nach(e, "ModConfig.chatTab");
        ProcessedCategory pm = nach(e, "ChatTabCategory.playerMessages");
        assertNotNull(pm, "ChatTabCategory.playerMessages");
        assertEquals(chat.getIdentifier(), pm.getParentCategoryId(), "Player Messages is under Chat");
        assertEquals(List.of("Player Messages", "Enable Chat Formatting", "Part Order", "Hide Level Brackets", "Level Color As Name", "Player Rank Hider",
                "Ignore YouTube Rank", "Chat Filter", "Same Chat Color"), optionNames(pm));
    }

    @Test
    void translatorHasTheOptionsOfSkyHanniInTheirOrder() {
        Ergebnis e = verarbeiten();
        ProcessedCategory chat = nach(e, "ModConfig.chatTab");
        ProcessedCategory tr = nach(e, "ChatTabCategory.translator");
        assertNotNull(tr, "ChatTabCategory.translator");
        assertEquals(chat.getIdentifier(), tr.getParentCategoryId(), "Translator is under Chat");
        assertEquals(List.of("Translator", "Translate On Click", "Your Language", "Language Code", "List of Language Codes"), optionNames(tr));
    }

    @Test
    void thePartOrderIsADraggableListTheEditorCanReadWithoutAWarning() throws Exception {
        Ergebnis e = verarbeiten();
        assertFalse(e.fehlerausgabe.contains("Could not find draggable list object"), e.fehlerausgabe);
        ProcessedCategory pm = nach(e, "ChatTabCategory.playerMessages");
        int orderAt = optionNames(pm).indexOf("Part Order");
        assertTrue(orderAt >= 0, "Part Order");
        ProcessedOption order = pm.getOptions().get(orderAt);
        // The editor is the draggable list, and it gets the setting's list itself (no copy): changes in the window end up in the setting
        assertEquals("GuiOptionEditorDraggableList", order.getEditor().getClass().getSimpleName());
        assertTrue(order.get() instanceof List<?>, "the value is a list");
        List<?> live = (List<?>) order.get();
        assertEquals(new ModConfig().chatTab.playerMessages.partsOrder, live, "the default");

        // The editor looks up each element of the list and each part available for adding by its label - if it does not find one, it warns while drawing
        java.lang.reflect.Method lookup = order.getEditor().getClass().getDeclaredMethod("getExampleText", Object.class);
        lookup.setAccessible(true);
        for (ModConfig.MessagePart part : ModConfig.MessagePart.values()) {
            String shown = String.valueOf(lookup.invoke(order.getEditor(), part));
            assertFalse(shown.contains("<unknown"), "label for " + part + ": " + shown);
        }
        // Every element of the default is a part the editor knows (it does not know a null from a file - that is why repairChatTab removes it, and that it does so
        // is checked by ModConfigChatTab4Test; the editor's own warning cannot be triggered without a window)
        for (Object element : live) {
            assertTrue(element instanceof ModConfig.MessagePart, "Element " + element);
            assertFalse(String.valueOf(lookup.invoke(order.getEditor(), element)).contains("<unknown"), "label for " + element);
        }
    }

    @Test
    void theSlayerGroupsForCocoonAndSpawnParticlesHoldTheirOptions() {
        Ergebnis e = verarbeiten();
        ProcessedCategory slayer = nach(e, "ModConfig.slayer");
        assertNotNull(slayer, "the Slayer tab");
        int cocoonOptions = 0;
        int particleOptions = 0;
        for (ProcessedOption o : slayer.getOptions()) {
            if (o.getAccordionId() == 121) cocoonOptions++;
            if (o.getAccordionId() == 122) particleOptions++;
        }
        assertTrue(cocoonOptions >= 4, "Cocoon: title, sound, file, test - counted " + cocoonOptions);
        assertEquals(3, particleOptions, "three types of spawn particles");
    }
}
