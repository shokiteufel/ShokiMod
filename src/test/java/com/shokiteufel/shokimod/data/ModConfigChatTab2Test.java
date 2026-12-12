package com.shokiteufel.shokimod.data;

import com.shokiteufel.shokimod.data.ModConfig.ChatTabCategory;
import com.shokiteufel.shokimod.data.ModConfig.CompactPotionCategory;
import com.shokiteufel.shokimod.data.ModConfig.RareDropMessagesCategory;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Chat (part 2): off by default, saving and loading, a file from before, a broken file, and what switches on the chat path, the place and the tick. The
 * part 1 test {@code ModConfigChatTabTest} checks over all switches of {@code ChatTabCategory} that each is off - the new ones are included.
 */
class ModConfigChatTab2Test {

    private static List<Field> booleans(Class<?> type) {
        List<Field> out = new ArrayList<>();
        for (Field f : type.getDeclaredFields()) {
            if (f.getType() == boolean.class && !Modifier.isStatic(f.getModifiers()) && !Modifier.isTransient(f.getModifiers())) out.add(f);
        }
        return out;
    }

    private static void withConfig(Consumer<ModConfig> change, Runnable then) {
        ModConfig saved = ModConfig.INSTANCE;
        try {
            ModConfig.INSTANCE = new ModConfig();
            change.accept(ModConfig.INSTANCE);
            then.run();
        } finally {
            ModConfig.INSTANCE = saved;
        }
    }

    @Test
    void everyNewSwitchIsOffFromTheStartExceptTheClickOfThePotionLine() throws Exception {
        ModConfig c = new ModConfig();
        for (Field f : booleans(RareDropMessagesCategory.class)) assertFalse(f.getBoolean(c.chatTab.rareDrop), "Rare Drop Messages: " + f.getName());
        assertEquals(2, booleans(RareDropMessagesCategory.class).size(), "the two book switches; Pet Drop Rarity lives under Inventory > Pets since 2.12.8");
        assertFalse(c.chatTab.compactPotion.enabled, "Compact Potion Messages: Enabled");
        // Only takes effect once "Enabled" is on: SkyHanni's default stays
        assertTrue(c.chatTab.compactPotion.clickableChatMessage);
        assertEquals(2, booleans(CompactPotionCategory.class).size());
        for (String name : new String[] {"compactBestiary", "compactExperiments", "compactJacobClaim", "skyBlockXpInChat", "showEffectivePowder", "shortenCoinAmounts",
                "hideClickableHints", "darkAuctionItemDisplay"}) {
            assertFalse(ChatTabCategory.class.getField(name).getBoolean(c.chatTab), name);
        }
        assertFalse(c.chatTab.anyRewrite());
        assertFalse(c.chatTab.anyCompact());
        assertFalse(c.chatTab.needsTick());
        withConfig(x -> {
        }, () -> {
            assertFalse(FeatureGate.chatFilters());
            assertFalse(FeatureGate.chatFiltersLocation());
            assertFalse(FeatureGate.chatTick());
            assertFalse(FeatureGate.skyblockXpInChat());
        });
    }

    @Test
    void theChoicesSurviveSavingAndLoading() {
        ModConfig c = new ModConfig();
        c.chatTab.compactBestiary = true;
        c.chatTab.compactJacobClaim = true;
        c.chatTab.skyBlockXpInChat = true;
        c.chatTab.shortenCoinAmounts = true;
        c.chatTab.hideClickableHints = true;
        c.chatTab.compactPotion.enabled = true;
        c.chatTab.compactPotion.clickableChatMessage = false;
        c.inventory.pets.petRarity = true;
        c.chatTab.rareDrop.enchantedBookMissingMessage = true;
        ModConfig again = ModConfig.GSON.fromJson(ModConfig.GSON.toJson(c), ModConfig.class);
        assertTrue(again.chatTab.compactBestiary);
        assertFalse(again.chatTab.compactExperiments);
        assertTrue(again.chatTab.compactJacobClaim);
        assertTrue(again.chatTab.skyBlockXpInChat);
        assertTrue(again.chatTab.shortenCoinAmounts);
        assertTrue(again.chatTab.hideClickableHints);
        assertFalse(again.chatTab.showEffectivePowder);
        assertFalse(again.chatTab.darkAuctionItemDisplay);
        assertTrue(again.chatTab.compactPotion.enabled);
        assertFalse(again.chatTab.compactPotion.clickableChatMessage);
        assertTrue(again.inventory.pets.petRarity, "under Inventory > Pets since 2.12.8");
        assertFalse(again.chatTab.rareDrop.enchantedBook);
        assertTrue(again.chatTab.rareDrop.enchantedBookMissingMessage);
    }

    @Test
    void theKeysInTheFileAreTheOnesTheModWrites() {
        String json = ModConfig.GSON.toJson(new ModConfig());
        for (String key : new String[] {"\"compactBestiary\"", "\"compactExperiments\"", "\"compactJacobClaim\"", "\"skyBlockXpInChat\"", "\"showEffectivePowder\"",
                "\"shortenCoinAmounts\"", "\"hideClickableHints\"", "\"darkAuctionItemDisplay\"", "\"rareDrop\"", "\"compactPotion\"", "\"petRarity\"",
                "\"enchantedBook\"", "\"enchantedBookMissingMessage\"", "\"clickableChatMessage\""}) {
            assertTrue(json.contains(key), key);
        }
        // The info texts of the subcategories are not saved
        assertFalse(json.contains("\"about\""));
    }

    @Test
    void aFileFromBeforeKeepsTheDefaultsOfTheNewParts() {
        ModConfig loaded = ModConfig.GSON.fromJson("{\"chatTab\":{\"dungeonAmbience\":true}}", ModConfig.class);
        ModConfig.repairChatTab(loaded);
        assertTrue(loaded.chatTab.dungeonAmbience);
        assertNotNull(loaded.chatTab.rareDrop);
        assertNotNull(loaded.chatTab.compactPotion);
        assertTrue(loaded.chatTab.compactPotion.clickableChatMessage);
        assertFalse(loaded.chatTab.anyRewrite());
    }

    @Test
    void aBrokenFileGetsTheMissingPartsBack() {
        ModConfig loaded = ModConfig.GSON.fromJson("{\"chatTab\":{\"rareDrop\":null,\"compactPotion\":null}}", ModConfig.class);
        assertNull(loaded.chatTab.rareDrop);
        ModConfig.repairChatTab(loaded);
        assertNotNull(loaded.chatTab.rareDrop);
        assertNotNull(loaded.chatTab.compactPotion);
        assertFalse(loaded.chatTab.rareDrop.any());
        assertFalse(loaded.chatTab.compactPotion.enabled);
        // The whole category is missing too
        ModConfig empty = ModConfig.GSON.fromJson("{\"chatTab\":null}", ModConfig.class);
        ModConfig.repairChatTab(empty);
        assertNotNull(empty.chatTab.rareDrop);
        assertNotNull(empty.chatTab.compactPotion);
        // A switch with a wrong value (not a boolean) does not break reading: it stays off
        ModConfig weird = ModConfig.GSON.fromJson("{\"chatTab\":{\"rareDrop\":{\"petRarity\":true}}}", ModConfig.class);
        // A file from before still carries the switch here: it moves to Inventory > Pets on loading
        assertTrue(ModConfig.migrateInventoryGroups(weird));
        assertTrue(weird.inventory.pets.petRarity);
        assertFalse(weird.chatTab.rareDrop.enchantedBook);
    }

    @Test
    void everySwitchThatRewritesALineTurnsOnTheChatPathAndTheLocationReader() {
        List<Consumer<ModConfig>> rewriting = List.of(
                c -> c.chatTab.compactBestiary = true, c -> c.chatTab.compactExperiments = true, c -> c.chatTab.compactJacobClaim = true,
                c -> c.chatTab.showEffectivePowder = true, c -> c.chatTab.shortenCoinAmounts = true, c -> c.chatTab.darkAuctionItemDisplay = true,
                c -> c.chatTab.compactPotion.enabled = true, c -> c.inventory.pets.petRarity = true, c -> c.chatTab.rareDrop.enchantedBook = true,
                c -> c.chatTab.rareDrop.enchantedBookMissingMessage = true);
        for (int i = 0; i < rewriting.size(); i++) {
            int index = i;
            withConfig(rewriting.get(i), () -> {
                assertTrue(FeatureGate.chatFilters(), "switch " + index + " switches on the chat path");
                assertTrue(FeatureGate.chatFiltersLocation(), "switch " + index + " needs the place (only in SkyBlock)");
                assertTrue(FeatureGate.location(), "switch " + index + " reads the tab list");
            });
        }
        withConfig(c -> c.chatTab.compactPotion.clickableChatMessage = true, () -> assertFalse(FeatureGate.chatFilters(), "the click alone does nothing"));
    }

    @Test
    void skyBlockXpInChatReadsTheActionBarNotTheChatLines() {
        withConfig(c -> c.chatTab.skyBlockXpInChat = true, () -> {
            assertTrue(FeatureGate.skyblockXpInChat());
            assertFalse(FeatureGate.chatFilters(), "no chat line is read for it");
            assertFalse(FeatureGate.chatTick());
            assertTrue(FeatureGate.location(), "it needs to know whether you are in SkyBlock");
        });
    }

    @Test
    void hideClickableHintsTouchesNoGate() {
        // Other tabs may need the place by default: the comparison is with a fresh setting, not with "off"
        boolean[] baseline = new boolean[1];
        withConfig(c -> {
        }, () -> baseline[0] = FeatureGate.location());
        withConfig(c -> c.chatTab.hideClickableHints = true, () -> {
            assertFalse(FeatureGate.chatFilters());
            assertFalse(FeatureGate.chatFiltersLocation());
            assertFalse(FeatureGate.chatTick());
            assertFalse(FeatureGate.skyblockXpInChat());
            assertEquals(baseline[0], FeatureGate.location(), "no place needed for it");
        });
    }

    @Test
    void theTickRunsOnlyForTheSwitchesThatWriteLater() {
        for (Consumer<ModConfig> on : List.<Consumer<ModConfig>>of(c -> c.chatTab.compactExperiments = true, c -> c.chatTab.compactJacobClaim = true,
                c -> c.chatTab.rareDrop.enchantedBook = true, c -> c.chatTab.rareDrop.enchantedBookMissingMessage = true, c -> c.chatTab.hideFarDeaths = true)) {
            withConfig(on, () -> assertTrue(FeatureGate.chatTick()));
        }
        for (Consumer<ModConfig> off : List.<Consumer<ModConfig>>of(c -> c.chatTab.compactBestiary = true, c -> c.chatTab.compactPotion.enabled = true,
                c -> c.chatTab.shortenCoinAmounts = true, c -> c.chatTab.showEffectivePowder = true, c -> c.chatTab.darkAuctionItemDisplay = true,
                c -> c.inventory.pets.petRarity = true)) {
            withConfig(off, () -> assertFalse(FeatureGate.chatTick()));
        }
    }
}
