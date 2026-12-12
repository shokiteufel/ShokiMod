package com.shokiteufel.shokimod.data;

import io.github.notenoughupdates.moulconfig.annotations.Category;
import io.github.notenoughupdates.moulconfig.annotations.ConfigOption;
import io.github.notenoughupdates.moulconfig.processor.ConfigProcessorDriver;
import io.github.notenoughupdates.moulconfig.processor.MoulConfigProcessor;
import io.github.notenoughupdates.moulconfig.processor.ProcessedCategory;
import io.github.notenoughupdates.moulconfig.processor.ProcessedOption;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * What in the menu belongs to 26.3 (since 2.6.3): with the switch in the "26.3" tab off, the tabs and entries of the features since 2.4.10 disappear, so that the menu
 * looks as before again. The settings themselves stay untouched. This is checked on the real MoulConfig menu structure (the same way as when opening it).
 */
class Update263ScopeTest {

    private static MoulConfigProcessor<ModConfig> process(ModConfig config) {
        MoulConfigProcessor<ModConfig> processor = MoulConfigProcessor.withDefaults(config);
        new ConfigProcessorDriver(processor).processConfig(config);
        return processor;
    }

    private static void withSwitch(boolean on, Runnable then) {
        ModConfig saved = ModConfig.INSTANCE;
        try {
            ModConfig.INSTANCE = new ModConfig();
            ModConfig.INSTANCE.update263.enabled = on;
            then.run();
        } finally {
            ModConfig.INSTANCE = saved;
        }
    }

    private static Set<String> hiddenCategoryNames(MoulConfigProcessor<ModConfig> processor) {
        Set<String> names = new TreeSet<>();
        for (ProcessedCategory category : processor.getAllCategories().values()) {
            if (Update263Scope.categoryHidden(category.getIdentifier(), category.getParentCategoryId())) {
                names.add(category.getDisplayName().getText().trim());
            }
        }
        return names;
    }

    private static List<ProcessedOption> allOptions(MoulConfigProcessor<ModConfig> processor) {
        List<ProcessedOption> all = new ArrayList<>();
        for (ProcessedCategory category : processor.getAllCategories().values()) all.addAll(category.getOptions());
        return all;
    }

    @Test
    void everyEntryOfTheListPointsAtARealField() {
        // The numbers are a guard: if an entry were dropped (field renamed), a 26.3 tab would silently stay in the menu
        assertEquals(12, Update263Scope.categoryFields().size(), "tabs and sub-tabs of the list (since 2.11.16 also Dojo)");
        assertEquals(8, Update263Scope.optionFields().size(), "individual entries of the list (since 2.11.9 also the Auction house and Bazaar folders, since 2.12.8 Pet Drop Rarity)");
        for (Field field : Update263Scope.categoryFields()) {
            assertTrue(field.isAnnotationPresent(Category.class), field + " is not a tab");
        }
        for (Field field : Update263Scope.optionFields()) {
            assertTrue(field.isAnnotationPresent(ConfigOption.class), field + " is not a menu entry");
        }
    }

    @Test
    void withTheSwitchOnNothingIsHidden() {
        withSwitch(true, () -> {
            MoulConfigProcessor<ModConfig> processor = process(ModConfig.INSTANCE);
            assertEquals(Set.of(), hiddenCategoryNames(processor));
        });
    }

    @Test
    void withTheSwitchOffExactlyTheTabsOf263AndTheirSubTabsAreHidden() {
        withSwitch(false, () -> {
            MoulConfigProcessor<ModConfig> processor = process(ModConfig.INSTANCE);
            Set<String> expected = new TreeSet<>(Set.of(
                    // whole tabs and what lies below them
                    "Chat", "Chat Filter Types", "Player Messages", "Sound Responses", "Rare Drop Messages", "Compact Potion Messages", "Translator", "Chat Tabs", "Tab Complete",
                    "Skill progress", "Progress bar", "Overflow",
                    "Misc", "NPC Daily Limit Tracker", "Legion/Bobbin Overlay",
                    "UI & Visuals", "Input Calculator",
                    "Dojo",
                    // sub-tabs in tabs that contain older things
                    "Hook display", "Bait display", "Cocoon settings",
                    "Visitor Shopping List", "Visitor Reward Warning", "Garden Plots Widget",
                    // (Auction house and Bazaar have been folders in the Bazaar / Auction House sub-tab since 2.11.9: they disappear as entries, not as tabs)
                    "Estimated Item Value"));
            assertEquals(expected, hiddenCategoryNames(processor));
        });
    }

    @Test
    void theTabOfTheSwitchItselfAndTheOlderTabsStay() {
        withSwitch(false, () -> {
            Set<String> hidden = hiddenCategoryNames(process(ModConfig.INSTANCE));
            // The switch has to stay reachable, otherwise you could never get back
            for (String stays : List.of("26.3", "Fishing", "Garden", "Inventory", "Slayer", "Mining", "HUD", "Hotspot", "Visitors", "Pests", "Alerts",
                    "Guild / Party", "Profit Tracker", "Hunting", "Bazaar / Auction House", "Sacks & storage", "Pets")) {
                assertFalse(hidden.contains(stays), stays + " stays in the menu");
            }
        });
    }

    @Test
    void unknownOrMissingIdentifiersAreNeverHidden() {
        withSwitch(false, () -> {
            assertFalse(Update263Scope.categoryHidden(null, null));
            assertFalse(Update263Scope.categoryHidden("irgendwas", null));
            assertFalse(Update263Scope.categoryHidden("irgendwas", "anderes"));
        });
    }

    @Test
    void theSingleEntriesAndTheFoldersOf263AreHiddenWithTheirContents() {
        MoulConfigProcessor<ModConfig> processor = process(new ModConfig());
        Set<ProcessedOption> hide = Update263Scope.optionsToHide(allOptions(processor), processor::getOptionFromField);
        Set<String> names = new TreeSet<>();
        for (ProcessedOption option : hide) names.add(((ProcessedOption.HasField) option).getField().getName());
        Set<String> expected = new TreeSet<>(Set.of(
                // Fishing
                "shortenFishingMessage", "compactDoubleHook", "compactDoubleHookPosition",
                // Slayer: the Cocoon folder with everything in it, the Spawn particles folder with everything in it
                "cocoonFolder", "cocoonTitle", "cocoonDing", "openCocoonSound", "testCocoon",
                "spawnParticleFolder", "spawnWhite", "spawnPurple", "spawnSlayer",
                // Inventory > Bazaar / Auction House: the Auction house and Bazaar folders
                "auctions", "bazaar",
                // Inventory > Pets: Pet Drop Rarity
                "petRarity"));
        // ... with everything in it (the entries of the two folders)
        for (Class<?> folder : List.of(ModConfig.AuctionHouseHelpersCategory.class, ModConfig.BazaarHelpersCategory.class)) {
            for (Field field : folder.getFields()) {
                if (field.isAnnotationPresent(ConfigOption.class)) expected.add(field.getName());
            }
        }
        assertEquals(expected, names);
        // The other folders of the sub-tab stay (Bazaar flips is older, the rest is not from 26.3)
        for (String stays : List.of("flips", "recipeCost", "itemSearch", "searchOverlay", "quickSearch", "auctionDuration")) {
            assertFalse(names.contains(stays), stays + " stays in the menu");
        }
    }

    @Test
    void otherFoldersOfTheSameTabsStayAsTheyWere() throws NoSuchFieldException {
        MoulConfigProcessor<ModConfig> processor = process(new ModConfig());
        Set<ProcessedOption> hide = Update263Scope.optionsToHide(allOptions(processor), processor::getOptionFromField);
        // The "Kill time" folder in the same Slayer tab is older and stays
        ProcessedOption killTime = processor.getOptionFromField(ModConfig.SlayerCategory.class.getField("killTimeFolder"));
        assertFalse(hide.contains(killTime), "Kill time stays");
        // The Fishing tab also has older things that remain
        for (ProcessedOption option : allOptions(processor)) {
            Field field = ((ProcessedOption.HasField) option).getField();
            if (field.getDeclaringClass() == ModConfig.FishingCategory.class && field.getName().equals("about")) {
                assertFalse(hide.contains(option), "the Fishing description stays");
            }
        }
    }

    @Test
    void theCocoonMessagesLeaveTheBannerListWithTheSwitchOff() {
        withSwitch(true, () -> {
            List<String> labels = BannerUses.all().stream().map(BannerUses.Use::label).toList();
            assertTrue(labels.contains("Cocoon"));
            assertTrue(labels.contains("Slayer cocoon"));
        });
        withSwitch(false, () -> {
            List<String> labels = BannerUses.all().stream().map(BannerUses.Use::label).toList();
            assertFalse(labels.contains("Cocoon"));
            assertFalse(labels.contains("Slayer cocoon"));
            assertTrue(labels.contains("Spot") || labels.contains("Hotspot gone"), "the older messages stay in the list");
        });
    }
}
