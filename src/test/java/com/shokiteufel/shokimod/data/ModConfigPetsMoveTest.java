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
 * Die Pet-Funktionen wohnen seit 2.12.7 alle unter Inventory > Pets (Auftrag des Users, 6.12.: "ja" auf die Frage, ob auch die Pet-Funktionen aus den anderen Reitern dorthin
 * sollen): der Pet-Kasten (vorher HUD > Pet), Pet maxed (vorher Alerts > Pet maxed) und das Pet-Protokoll (vorher Logs > Pet log). Eine alte Datei zieht beim Laden einmal um.
 */
class ModConfigPetsMoveTest {

    private static final String OLD_FILE = "{\"hud\":{\"pet\":{\"showHud\":true,\"hudX\":0.42}},"
            + "\"chat\":{\"petMax\":{\"enabled\":true,\"banner\":false}},"
            + "\"logs\":{\"petLog\":true}}";

    // ------------------------------------------------------------------ neue Heimat

    @Test
    void thePetFunctionsLiveUnderInventoryPetsWithTheirOldDefaults() {
        ModConfig c = new ModConfig();
        assertNotNull(c.inventory.pets.petHud);
        assertNotNull(c.inventory.pets.petMax);
        assertFalse(c.inventory.pets.petLog, "das Pet-Protokoll ist von Haus aus aus");
        assertFalse(c.inventory.pets.petHud.showHud, "der Pet-Kasten ist von Haus aus aus");
        assertFalse(c.inventory.pets.petMax.enabled, "Pet maxed ist von Haus aus aus");
    }

    @Test
    void theOldPlacesAreEmptyOnANewConfig() {
        ModConfig c = new ModConfig();
        assertNull(c.hud.pet, "HUD > Pet gibt es nicht mehr");
        assertNull(c.chat.petMax, "Alerts > Pet maxed gibt es nicht mehr");
        assertNull(c.logs.petLog, "Logs > Pet log gibt es nicht mehr");
    }

    // ------------------------------------------------------------------ Umzug einer alten Datei

    @Test
    void aFileFromBeforeMovesAllThreeOldPlaces() {
        ModConfig old = ModConfig.GSON.fromJson(OLD_FILE, ModConfig.class);
        assertTrue(ModConfig.migrateInventoryGroups(old), "es wurde etwas uebernommen: zu speichern");
        assertTrue(old.inventory.pets.petHud.showHud);
        assertEquals(0.42f, old.inventory.pets.petHud.hudX, 1e-6f, "auch Lage und Groesse des Kastens ziehen mit");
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
        assertFalse(ModConfig.migrateInventoryGroups(old), "ein zweiter Lauf findet nichts mehr");
        assertTrue(old.inventory.pets.petLog, "und laesst das Uebernommene stehen");
    }

    @Test
    void aStoredOffLogDoesNotSwitchTheNewOneOn() {
        ModConfig old = ModConfig.GSON.fromJson("{\"logs\":{\"petLog\":false}}", ModConfig.class);
        assertTrue(ModConfig.migrateInventoryGroups(old), "das alte Feld wird trotzdem geleert");
        assertFalse(old.inventory.pets.petLog);
        assertNull(old.logs.petLog);
    }

    @Test
    void aFileWithOnlyOneOldPlaceMovesJustThat() {
        ModConfig old = ModConfig.GSON.fromJson("{\"chat\":{\"petMax\":{\"enabled\":true}}}", ModConfig.class);
        assertTrue(ModConfig.migrateInventoryGroups(old));
        assertTrue(old.inventory.pets.petMax.enabled);
        assertFalse(old.inventory.pets.petHud.showHud, "der Pet-Kasten behaelt seine Vorgabe");
        assertFalse(old.inventory.pets.petLog);
    }

    @Test
    void aFileFromBeforeThatKnewNoneOfThemChangesNothing() {
        ModConfig old = ModConfig.GSON.fromJson("{\"profit\":{\"enabled\":true}}", ModConfig.class);
        assertFalse(ModConfig.migrateInventoryGroups(old));
        assertFalse(old.inventory.pets.petHud.showHud);
    }

    // ------------------------------------------------------------------ Speichern und Laden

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
        assertFalse(root.getAsJsonObject("hud").has("pet"), "HUD traegt den Kasten nicht mehr");
        assertFalse(root.getAsJsonObject("chat").has("petMax"), "Alerts traegt Pet maxed nicht mehr");
        assertFalse(root.getAsJsonObject("logs").has("petLog"), "Logs traegt das Pet-Protokoll nicht mehr");
    }

    @Test
    void theMovedValuesSurviveSavingAndLoading() {
        ModConfig old = ModConfig.GSON.fromJson(OLD_FILE, ModConfig.class);
        ModConfig.migrateInventoryGroups(old);
        ModConfig again = ModConfig.GSON.fromJson(ModConfig.GSON.toJson(old), ModConfig.class);
        assertFalse(ModConfig.migrateInventoryGroups(again), "die neu gespeicherte Datei braucht keinen Umzug");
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

    // ------------------------------------------------------------------ Pet Drop Rarity (seit 2.12.8)

    @Test
    void petDropRarityLivesUnderPetsOffFromTheStartAndTheOldPlaceIsEmpty() {
        ModConfig c = new ModConfig();
        assertFalse(c.inventory.pets.petRarity);
        assertNull(c.chatTab.rareDrop.petRarity, "Chat > Rare Drop Messages hat den Schalter nicht mehr");
    }

    @Test
    void aFileFromBeforeMovesPetDropRarityAndLeavesTheBookSwitchesWhereTheyAre() {
        ModConfig old = ModConfig.GSON.fromJson("{\"chatTab\":{\"rareDrop\":{\"petRarity\":true,\"enchantedBook\":true}}}", ModConfig.class);
        assertTrue(ModConfig.migrateInventoryGroups(old));
        assertTrue(old.inventory.pets.petRarity);
        assertNull(old.chatTab.rareDrop.petRarity);
        assertTrue(old.chatTab.rareDrop.enchantedBook, "die Buch-Schalter bleiben bei Chat");
        assertFalse(ModConfig.migrateInventoryGroups(old), "nur einmal");
    }

    @Test
    void aStoredOffPetDropRarityDoesNotSwitchTheNewOneOn() {
        ModConfig old = ModConfig.GSON.fromJson("{\"chatTab\":{\"rareDrop\":{\"petRarity\":false}}}", ModConfig.class);
        assertTrue(ModConfig.migrateInventoryGroups(old), "das alte Feld wird trotzdem geleert");
        assertFalse(old.inventory.pets.petRarity);
        assertNull(old.chatTab.rareDrop.petRarity);
    }

    @Test
    void theRareDropGroupOfChatNoLongerCountsPetDropRarity() {
        ModConfig c = new ModConfig();
        c.inventory.pets.petRarity = true;
        assertFalse(c.chatTab.rareDrop.any(), "Chat > Rare Drop Messages kennt nur noch die Buch-Schalter");
        assertFalse(c.chatTab.anyRewrite(), "die Chat-Umschreibung der Chat-Reiters laeuft dafuer nicht an - Pet Drop Rarity kommt als eigener Wert");
        c.chatTab.rareDrop.enchantedBook = true;
        assertTrue(c.chatTab.rareDrop.any());
    }

    @Test
    void savingWritesPetDropRarityOnlyUnderPets() {
        ModConfig c = new ModConfig();
        c.inventory.pets.petRarity = true;
        JsonObject root = JsonParser.parseString(ModConfig.GSON.toJson(c)).getAsJsonObject();
        assertTrue(root.getAsJsonObject("inventory").getAsJsonObject("pets").get("petRarity").getAsBoolean());
        assertFalse(root.getAsJsonObject("chatTab").getAsJsonObject("rareDrop").has("petRarity"), "Chat traegt den Schalter nicht mehr");
    }

    @Test
    void thePetDropRarityGateNeedsTheSwitchAndTheSwitchOf263AndOpensTheChatWay() {
        ModConfig saved = ModConfig.INSTANCE;
        try {
            ModConfig.INSTANCE = new ModConfig();
            assertFalse(FeatureGate.petRarity(), "Schalter aus");
            boolean chatWayBefore = FeatureGate.chatFilters();
            boolean placeBefore = FeatureGate.chatFiltersLocation();
            ModConfig.INSTANCE.inventory.pets.petRarity = true;
            assertTrue(FeatureGate.petRarity());
            assertTrue(FeatureGate.chatFilters(), "der Chat-Weg laeuft an, obwohl kein Schalter von Chat an ist");
            assertTrue(FeatureGate.chatFiltersLocation(), "und die Mod liest das Gebiet (Pet-Zeilen gelten nur in SkyBlock)");
            assertFalse(chatWayBefore || placeBefore, "vorher war beides aus");
            ModConfig.INSTANCE.update263.enabled = false;
            assertFalse(FeatureGate.petRarity(), "mit dem 26.3-Schalter aus ruht es");
            assertFalse(FeatureGate.chatFilters());
        } finally {
            ModConfig.INSTANCE = saved;
        }
    }

    // ------------------------------------------------------------------ das Menue

    @Test
    void theMenuHasNoLongerATabPetUnderHudNorPetMaxedUnderAlerts() throws NoSuchFieldException {
        ModConfig config = new ModConfig();
        MoulConfigProcessor<ModConfig> processor = MoulConfigProcessor.withDefaults(config);
        new ConfigProcessorDriver(processor).processConfig(config);
        List<String> names = new ArrayList<>();
        for (ProcessedCategory category : processor.getAllCategories().values()) names.add(category.getDisplayName().getText().trim());
        assertFalse(names.contains("Pet"), "den Reiter Pet unter HUD gibt es nicht mehr: " + names);
        assertFalse(names.contains("Pet maxed"), "den Reiter Pet maxed unter Alerts gibt es nicht mehr: " + names);
        assertTrue(names.contains("Pets"), "Inventory > Pets bleibt: " + names);
        // Die drei Eintraege stehen im Menue (als Ordner bzw. Schalter in Inventory > Pets)
        assertNotNull(processor.getOptionFromField(ModConfig.PetsCategory.class.getField("petHud")), "Pet panel");
        assertNotNull(processor.getOptionFromField(ModConfig.PetsCategory.class.getField("petMax")), "Pet maxed");
        assertNotNull(processor.getOptionFromField(ModConfig.PetsCategory.class.getField("petLog")), "Pet log");
        assertNotNull(processor.getOptionFromField(ModConfig.PetsCategory.class.getField("petRarity")), "Pet Drop Rarity");
    }
}
