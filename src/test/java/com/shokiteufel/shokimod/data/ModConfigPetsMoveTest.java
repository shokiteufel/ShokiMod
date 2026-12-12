package com.shokiteufel.shokimod.data;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import io.github.notenoughupdates.moulconfig.processor.ConfigProcessorDriver;
import io.github.notenoughupdates.moulconfig.processor.MoulConfigProcessor;
import io.github.notenoughupdates.moulconfig.processor.ProcessedCategory;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Since 2.12.7 the pet features all live under Inventory > Pets (the user's assignment, 6.12.: "yes" to the question whether the pet features from the other tabs should
 * go there too): the pet box (previously HUD > Pet), Pet maxed (previously Alerts > Pet maxed) and the pet log (previously Logs > Pet log). An old file moves once on loading.
 */
class ModConfigPetsMoveTest {

    private static final String OLD_FILE = "{\"hud\":{\"pet\":{\"showHud\":true,\"hudX\":0.42}},"
            + "\"chat\":{\"petMax\":{\"enabled\":true,\"banner\":false}},"
            + "\"logs\":{\"petLog\":true}}";

    // ------------------------------------------------------------------ new home

    @Test
    void thePetFunctionsLiveUnderInventoryPetsWithTheirOldDefaults() {
        ModConfig c = new ModConfig();
        assertNotNull(c.inventory.pets.petHud);
        assertNotNull(c.inventory.pets.petMax);
        assertFalse(c.inventory.pets.petLog, "the pet log is off by default");
        assertFalse(c.inventory.pets.petHud.showHud, "the pet box is off by default");
        assertFalse(c.inventory.pets.petMax.enabled, "Pet maxed is off by default");
    }

    @Test
    void theOldPlacesAreEmptyOnANewConfig() {
        ModConfig c = new ModConfig();
        assertNull(c.hud.pet, "HUD > Pet no longer exists");
        assertNull(c.chat.petMax, "Alerts > Pet maxed no longer exists");
        assertNull(c.logs.petLog, "Logs > Pet log no longer exists");
    }

    // ------------------------------------------------------------------ moving an old file

    @Test
    void aFileFromBeforeMovesAllThreeOldPlaces() {
        ModConfig old = ModConfig.GSON.fromJson(OLD_FILE, ModConfig.class);
        assertTrue(ModConfig.migrateInventoryGroups(old), "something was carried over: needs saving");
        assertTrue(old.inventory.pets.petHud.showHud);
        assertEquals(0.42f, old.inventory.pets.petHud.hudX, 1e-6f, "the position and size of the box move along too");
        assertTrue(old.inventory.pets.petMax.enabled);
        assertFalse(old.inventory.pets.petMax.banner);
        assertTrue(old.inventory.pets.petLog);
        assertNull(old.hud.pet);
        assertNull(old.chat.petMax);
        assertNull(old.logs.petLog);
    }

    @Test
    void theMoveHappensOnlyOnce() {
        ModConfig old = ModConfig.GSON.fromJson(OLD_FILE, ModConfig.class);
        assertTrue(ModConfig.migrateInventoryGroups(old));
        assertFalse(ModConfig.migrateInventoryGroups(old), "a second run finds nothing more");
        assertTrue(old.inventory.pets.petLog, "and leaves what was carried over in place");
    }

    @Test
    void aStoredOffLogDoesNotSwitchTheNewOneOn() {
        ModConfig old = ModConfig.GSON.fromJson("{\"logs\":{\"petLog\":false}}", ModConfig.class);
        assertTrue(ModConfig.migrateInventoryGroups(old), "the old field is cleared anyway");
        assertFalse(old.inventory.pets.petLog);
        assertNull(old.logs.petLog);
    }

    @Test
    void aFileWithOnlyOneOldPlaceMovesJustThat() {
        ModConfig old = ModConfig.GSON.fromJson("{\"chat\":{\"petMax\":{\"enabled\":true}}}", ModConfig.class);
        assertTrue(ModConfig.migrateInventoryGroups(old));
        assertTrue(old.inventory.pets.petMax.enabled);
        assertFalse(old.inventory.pets.petHud.showHud, "the pet box keeps its default");
        assertFalse(old.inventory.pets.petLog);
    }

    @Test
    void aFileFromBeforeThatKnewNoneOfThemChangesNothing() {
        ModConfig old = ModConfig.GSON.fromJson("{\"profit\":{\"enabled\":true}}", ModConfig.class);
        assertFalse(ModConfig.migrateInventoryGroups(old));
        assertFalse(old.inventory.pets.petHud.showHud);
    }

    // ------------------------------------------------------------------ saving and loading

    @Test
    void savingWritesTheNewPlaceAndNotTheOldOnes() {
        ModConfig c = new ModConfig();
        c.inventory.pets.petLog = true;
        c.inventory.pets.petHud.showHud = true;
        JsonObject root = JsonParser.parseString(ModConfig.GSON.toJson(c)).getAsJsonObject();
        JsonObject pets = root.getAsJsonObject("inventory").getAsJsonObject("pets");
        assertTrue(pets.has("petHud"));
        assertTrue(pets.has("petMax"));
        assertTrue(pets.get("petLog").getAsBoolean());
        assertFalse(root.getAsJsonObject("hud").has("pet"), "HUD no longer carries the box");
        assertFalse(root.getAsJsonObject("chat").has("petMax"), "Alerts no longer carries Pet maxed");
        assertFalse(root.getAsJsonObject("logs").has("petLog"), "Logs no longer carries the pet log");
    }

    @Test
    void theMovedValuesSurviveSavingAndLoading() {
        ModConfig old = ModConfig.GSON.fromJson(OLD_FILE, ModConfig.class);
        ModConfig.migrateInventoryGroups(old);
        ModConfig again = ModConfig.GSON.fromJson(ModConfig.GSON.toJson(old), ModConfig.class);
        assertFalse(ModConfig.migrateInventoryGroups(again), "the newly saved file needs no move");
        assertTrue(again.inventory.pets.petHud.showHud);
        assertTrue(again.inventory.pets.petMax.enabled);
        assertTrue(again.inventory.pets.petLog);
    }

    @Test
    void aMissingBlockGetsItsDefaultBack() {
        ModConfig c = new ModConfig();
        c.inventory.pets.petHud = null;
        c.inventory.pets.petMax = null;
        ModConfig.repairInventory(c);
        assertNotNull(c.inventory.pets.petHud);
        assertNotNull(c.inventory.pets.petMax);
    }

    // ------------------------------------------------------------------ Pet Drop Rarity (since 2.12.8)

    @Test
    void petDropRarityLivesUnderPetsOffFromTheStartAndTheOldPlaceIsEmpty() {
        ModConfig c = new ModConfig();
        assertFalse(c.inventory.pets.petRarity);
        assertNull(c.chatTab.rareDrop.petRarity, "Chat > Rare Drop Messages no longer has the switch");
    }

    @Test
    void aFileFromBeforeMovesPetDropRarityAndLeavesTheBookSwitchesWhereTheyAre() {
        ModConfig old = ModConfig.GSON.fromJson("{\"chatTab\":{\"rareDrop\":{\"petRarity\":true,\"enchantedBook\":true}}}", ModConfig.class);
        assertTrue(ModConfig.migrateInventoryGroups(old));
        assertTrue(old.inventory.pets.petRarity);
        assertNull(old.chatTab.rareDrop.petRarity);
        assertTrue(old.chatTab.rareDrop.enchantedBook, "the book switches stay with Chat");
        assertFalse(ModConfig.migrateInventoryGroups(old), "only once");
    }

    @Test
    void aStoredOffPetDropRarityDoesNotSwitchTheNewOneOn() {
        ModConfig old = ModConfig.GSON.fromJson("{\"chatTab\":{\"rareDrop\":{\"petRarity\":false}}}", ModConfig.class);
        assertTrue(ModConfig.migrateInventoryGroups(old), "the old field is cleared anyway");
        assertFalse(old.inventory.pets.petRarity);
        assertNull(old.chatTab.rareDrop.petRarity);
    }

    @Test
    void theRareDropGroupOfChatNoLongerCountsPetDropRarity() {
        ModConfig c = new ModConfig();
        c.inventory.pets.petRarity = true;
        assertFalse(c.chatTab.rareDrop.any(), "Chat > Rare Drop Messages only knows the book switches now");
        assertFalse(c.chatTab.anyRewrite(), "the chat rewriting of the Chat tab does not start for this - Pet Drop Rarity comes as a value of its own");
        c.chatTab.rareDrop.enchantedBook = true;
        assertTrue(c.chatTab.rareDrop.any());
    }

    @Test
    void savingWritesPetDropRarityOnlyUnderPets() {
        ModConfig c = new ModConfig();
        c.inventory.pets.petRarity = true;
        JsonObject root = JsonParser.parseString(ModConfig.GSON.toJson(c)).getAsJsonObject();
        assertTrue(root.getAsJsonObject("inventory").getAsJsonObject("pets").get("petRarity").getAsBoolean());
        assertFalse(root.getAsJsonObject("chatTab").getAsJsonObject("rareDrop").has("petRarity"), "Chat no longer carries the switch");
    }

    @Test
    void thePetDropRarityGateNeedsTheSwitchAndTheSwitchOf263AndOpensTheChatWay() {
        ModConfig saved = ModConfig.INSTANCE;
        try {
            ModConfig.INSTANCE = new ModConfig();
            assertFalse(FeatureGate.petRarity(), "switch off");
            boolean chatWayBefore = FeatureGate.chatFilters();
            boolean placeBefore = FeatureGate.chatFiltersLocation();
            ModConfig.INSTANCE.inventory.pets.petRarity = true;
            assertTrue(FeatureGate.petRarity());
            assertTrue(FeatureGate.chatFilters(), "the chat path starts although no switch of Chat is on");
            assertTrue(FeatureGate.chatFiltersLocation(), "and the mod reads the area (pet lines only apply in SkyBlock)");
            assertFalse(chatWayBefore || placeBefore, "both were off before");
            ModConfig.INSTANCE.update263.enabled = false;
            assertFalse(FeatureGate.petRarity(), "with the 26.3 switch off it is dormant");
            assertFalse(FeatureGate.chatFilters());
        } finally {
            ModConfig.INSTANCE = saved;
        }
    }

    // ------------------------------------------------------------------ the menu

    @Test
    void theMenuHasNoLongerATabPetUnderHudNorPetMaxedUnderAlerts() throws NoSuchFieldException {
        ModConfig config = new ModConfig();
        MoulConfigProcessor<ModConfig> processor = MoulConfigProcessor.withDefaults(config);
        new ConfigProcessorDriver(processor).processConfig(config);
        List<String> names = new ArrayList<>();
        for (ProcessedCategory category : processor.getAllCategories().values()) names.add(category.getDisplayName().getText().trim());
        assertFalse(names.contains("Pet"), "the Pet tab under HUD no longer exists: " + names);
        assertFalse(names.contains("Pet maxed"), "the Pet maxed tab under Alerts no longer exists: " + names);
        assertTrue(names.contains("Pets"), "Inventory > Pets stays: " + names);
        // The three entries are in the menu (as a folder or switch in Inventory > Pets)
        assertNotNull(processor.getOptionFromField(ModConfig.PetsCategory.class.getField("petHud")), "Pet panel");
        assertNotNull(processor.getOptionFromField(ModConfig.PetsCategory.class.getField("petMax")), "Pet maxed");
        assertNotNull(processor.getOptionFromField(ModConfig.PetsCategory.class.getField("petLog")), "Pet log");
        assertNotNull(processor.getOptionFromField(ModConfig.PetsCategory.class.getField("petRarity")), "Pet Drop Rarity");
    }
}
