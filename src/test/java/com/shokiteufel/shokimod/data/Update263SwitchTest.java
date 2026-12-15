package com.shokiteufel.shokimod.data;

import com.google.gson.annotations.Expose;
import com.shokiteufel.shokimod.render.hud.SafariHud;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The 26.3 switch (since 2.6.2): one switch for all features added since the update to 26.3 (from 2.4.10 on). Off means: none of them does anything; the switches in
 * the tabs stay as they are - whoever turns it on again gets back exactly what was on.
 */
class Update263SwitchTest {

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

    /** Turn on everything in the file that is a switch (boolean with @Expose), in all categories; plus the two settings that are not switches (key, selection) */
    static void everythingOn(ModConfig c) {
        try {
            turnOn(c, new IdentityHashMap<>());
        } catch (IllegalAccessException e) {
            throw new AssertionError(e);
        }
        c.chatTab.peekChat = 80;
        c.slayer.spawnWhite = ModConfig.SlayerCategory.SpawnParticleMode.HIDE;
    }

    private static void turnOn(Object node, Map<Object, Boolean> seen) throws IllegalAccessException {
        if (node == null || seen.put(node, Boolean.TRUE) != null) return;
        for (Field f : node.getClass().getFields()) {
            if (Modifier.isStatic(f.getModifiers()) || Modifier.isFinal(f.getModifiers())) continue;
            if (f.getType() == boolean.class) {
                if (f.isAnnotationPresent(Expose.class)) f.setBoolean(node, true);
            } else if (f.getType().getEnclosingClass() == ModConfig.class) {
                turnOn(f.get(node), seen);
            }
        }
    }

    /** All FeatureGate queries that belong to a feature since 2.4.10 */
    private static Map<String, BooleanSupplier> gates() {
        Map<String, BooleanSupplier> g = new LinkedHashMap<>();
        g.put("visitorShoppingList", FeatureGate::visitorShoppingList);
        g.put("visitorBlocking", FeatureGate::visitorBlocking);
        g.put("visitorRewardWarning", FeatureGate::visitorRewardWarning);
        g.put("visitorBook", FeatureGate::visitorBook);
        g.put("gardenPlots", FeatureGate::gardenPlots);
        g.put("slayerCocoon", FeatureGate::slayerCocoon);
        g.put("slayerSpawnParticles", FeatureGate::slayerSpawnParticles);
        g.put("skillProgress", FeatureGate::skillProgress);
        g.put("hideSkillGain", FeatureGate::hideSkillGain);
        g.put("auctionHighlights", FeatureGate::auctionHighlights);
        g.put("auctionUnderbid", FeatureGate::auctionUnderbid);
        g.put("bazaarHelpers", FeatureGate::bazaarHelpers);
        g.put("estimatedItemValue", FeatureGate::estimatedItemValue);
        g.put("fishingLines", FeatureGate::fishingLines);
        g.put("hookDisplay", FeatureGate::hookDisplay);
        g.put("baitDisplay", FeatureGate::baitDisplay);
        g.put("seaCocoon", FeatureGate::seaCocoon);
        g.put("npcDayLimit", FeatureGate::npcDayLimit);
        g.put("legionBobbin", FeatureGate::legionBobbin);
        g.put("warpCommands", FeatureGate::warpCommands);
        g.put("fixDoubleClicks", FeatureGate::fixDoubleClicks);
        g.put("inputCalculator", FeatureGate::inputCalculator);
        g.put("dojo", FeatureGate::dojo);
        g.put("dojoDiscipline", FeatureGate::dojoDiscipline);
        g.put("dojoForce", FeatureGate::dojoForce);
        g.put("dojoSwiftness", FeatureGate::dojoSwiftness);
        g.put("dojoMastery", FeatureGate::dojoMastery);
        g.put("dojoControl", FeatureGate::dojoControl);
        g.put("dojoTenacity", FeatureGate::dojoTenacity);
        g.put("dojoStamina", FeatureGate::dojoStamina);
        g.put("chatFilters", FeatureGate::chatFilters);
        g.put("chatFiltersLocation", FeatureGate::chatFiltersLocation);
        g.put("chatFiltersDungeon", FeatureGate::chatFiltersDungeon);
        g.put("skyblockXpInChat", FeatureGate::skyblockXpInChat);
        g.put("chatTick", FeatureGate::chatTick);
        g.put("farDeaths", FeatureGate::farDeaths);
        g.put("chatPeek", FeatureGate::chatPeek);
        g.put("copyChat", FeatureGate::copyChat);
        g.put("currentChatDisplay", FeatureGate::currentChatDisplay);
        g.put("chatSoundResponses", FeatureGate::chatSoundResponses);
        g.put("chatTabComplete", FeatureGate::chatTabComplete);
        g.put("chatRosters", FeatureGate::chatRosters);
        g.put("chatPlayerMessages", FeatureGate::chatPlayerMessages);
        g.put("chatTranslator", FeatureGate::chatTranslator);
        g.put("petRarity", FeatureGate::petRarity);
        return g;
    }

    // ------------------------------------------------------------------ by default

    @Test
    void theSwitchIsOnFromTheStartSoNobodyLosesWhatTheyAlreadySet() {
        assertTrue(new ModConfig().update263.enabled);
        withConfig(c -> {
        }, () -> assertTrue(FeatureGate.update263()));
    }

    @Test
    void aMissingEntryCountsAsOn() {
        withConfig(c -> c.update263 = null, () -> assertTrue(FeatureGate.update263()));
        ModConfig saved = ModConfig.INSTANCE;
        try {
            ModConfig.INSTANCE = null;
            assertTrue(FeatureGate.update263(), "without settings (startup, tests) it is: on");
        } finally {
            ModConfig.INSTANCE = saved;
        }
    }

    @Test
    void aFileFromBeforeKeepsTheDefaultAndAStoredOffStaysOff() {
        ModConfig old = ModConfig.GSON.fromJson("{}", ModConfig.class);
        ModConfig.repairUpdate263(old);
        assertNotNull(old.update263);
        assertTrue(old.update263.enabled, "a file without the entry stays on");

        ModConfig off = ModConfig.GSON.fromJson("{\"update263\":{\"enabled\":false}}", ModConfig.class);
        ModConfig.repairUpdate263(off);
        assertFalse(off.update263.enabled, "a saved off stays off");

        ModConfig nulled = ModConfig.GSON.fromJson("{\"update263\":null}", ModConfig.class);
        ModConfig.repairUpdate263(nulled);
        assertNotNull(nulled.update263, "a hand-written null is replaced");
        assertTrue(nulled.update263.enabled);
    }

    @Test
    void theSwitchIsSavedAndReadBack() {
        ModConfig c = new ModConfig();
        c.update263.enabled = false;
        String json = ModConfig.GSON.toJson(c);
        assertTrue(json.contains("\"update263\""), json.substring(0, Math.min(200, json.length())));
        assertFalse(ModConfig.GSON.fromJson(json, ModConfig.class).update263.enabled);
    }

    // ------------------------------------------------------------------ the features

    @Test
    void everyFunctionRunsWhenTheSwitchIsOnAndTheirOwnSwitchesAreOn() {
        withConfig(Update263SwitchTest::everythingOn, () -> {
            List<String> idle = new ArrayList<>();
            for (Map.Entry<String, BooleanSupplier> gate : gates().entrySet()) {
                if (!gate.getValue().getAsBoolean()) idle.add(gate.getKey());
            }
            // Proof that the check below is not running on nothing: with the switch on and everything turned on, each one works
            assertTrue(idle.isEmpty(), "these do not run despite everything (setup of the test): " + idle);
        });
    }

    @Test
    void withTheSwitchOffNoFunctionDoesAnythingEvenWithAllTheirSwitchesOn() {
        withConfig(c -> {
            everythingOn(c);
            c.update263.enabled = false;
        }, () -> {
            List<String> running = new ArrayList<>();
            for (Map.Entry<String, BooleanSupplier> gate : gates().entrySet()) {
                if (gate.getValue().getAsBoolean()) running.add(gate.getKey());
            }
            assertTrue(running.isEmpty(), "these keep working with the 26.3 switch off: " + running);
        });
    }

    @Test
    void turningTheSwitchOffAndOnTouchesNoSettingOfTheFunctions() {
        withConfig(Update263SwitchTest::everythingOn, () -> {
            String before = ModConfig.GSON.toJson(ModConfig.INSTANCE);
            ModConfig.INSTANCE.update263.enabled = false;
            String off = ModConfig.GSON.toJson(ModConfig.INSTANCE);
            assertTrue(ModConfig.INSTANCE.chatTab.copyChat, "the switches of the tabs stay as they were");
            assertTrue(ModConfig.INSTANCE.fishing.hookDisplay.enabled);
            assertTrue(ModConfig.INSTANCE.inventory.itemValue.enabled);
            assertFalse(before.equals(off), "only the 26.3 switch differs");
            ModConfig.INSTANCE.update263.enabled = true;
            assertEquals(before, ModConfig.GSON.toJson(ModConfig.INSTANCE), "on again: exactly the previous state");
        });
    }

    @Test
    void theFunctionsOfBeforeThe263ErasKeepWorkingWithTheSwitchOff() {
        // The counter-check: the switch does not block everything. Features from before 2.4.10 (here the Safari box, the Profit Tracker, the Dark Auction alert) stay
        withConfig(c -> {
            everythingOn(c);
            c.update263.enabled = false;
        }, () -> {
            assertTrue(FeatureGate.cakeReminder());
            assertTrue(FeatureGate.darkAuction());
            assertTrue(FeatureGate.hotspots());
            assertTrue(FeatureGate.slayerKillTime(), "Slayer Kill time is from 2.4.5 and stays");
            assertTrue(FeatureGate.hideOtherHooks());
            assertTrue(FeatureGate.mute());
        });
    }

    @Test
    void aSleepingFunctionDoesNotMakeTheModReadTheLocation() {
        // The location (reading the tab list, the most expensive thing the mod does) is not needed for a sleeping feature
        boolean[] baseline = new boolean[1];
        withConfig(c -> {
        }, () -> baseline[0] = FeatureGate.location());
        withConfig(c -> {
            c.fishing.hookDisplay.enabled = true;
            c.misc.legionBobbin.enabled = true;
            c.update263.enabled = false;
        }, () -> assertEquals(baseline[0], FeatureGate.location(), "with the 26.3 switch off, two enabled features change nothing about the location"));
    }

    // ------------------------------------------------------------------ the boxes

    @Test
    void theElevenPanelsOfThe263FunctionsAreTheOnesThatRest() {
        Set<SafariHud.Panel> expected = EnumSet.of(SafariHud.Panel.FISHING_HOOK, SafariHud.Panel.FISHING_BAIT, SafariHud.Panel.SKILL_PROGRESS,
                SafariHud.Panel.SKILL_BAR, SafariHud.Panel.BAZAAR_SELL, SafariHud.Panel.NPC_LIMIT, SafariHud.Panel.ITEM_VALUE, SafariHud.Panel.CURRENT_CHAT,
                SafariHud.Panel.VISITOR_LIST, SafariHud.Panel.GARDEN_PLOTS, SafariHud.Panel.LEGION_BOBBIN);
        Set<SafariHud.Panel> actual = EnumSet.noneOf(SafariHud.Panel.class);
        for (SafariHud.Panel panel : SafariHud.Panel.values()) if (panel.from263()) actual.add(panel);
        assertEquals(expected, actual);
        assertEquals(11, actual.size());
    }

    @Test
    void withTheSwitchOffThosePanelsAreNotShownWhateverTheirOwnSwitchesSay() {
        withConfig(c -> {
            everythingOn(c);
            c.update263.enabled = false;
        }, () -> {
            for (SafariHud.Panel panel : SafariHud.Panel.values()) {
                if (panel.from263()) assertFalse(panel.visible(), panel + " must not appear with the 26.3 switch off");
            }
        });
    }

    @Test
    void aNewPanelIsNotCountedAs263WithoutSayingSo() {
        // Guards that a new box is classified deliberately: the list of boxes is known, each one here counts toward one side
        // 30: NPC Shop Values (SHOP_VALUE) was added - a feature of its own, not one since 2.4.10, so deliberately not in from263()
        // 31: Recipe cost (RECIPE_COST) was added - also a feature of its own, deliberately not in from263()
        // 32: Sack value (SACK_VALUE) was added - also a feature of its own, deliberately not in from263()
        // 33: Hunting Box value (HUNTING_BOX_VALUE) was added - also a feature of its own, deliberately not in from263()
        // 34: Crystal Hollows map (CRYSTAL_MAP) was added - also a feature of its own, deliberately not in from263()
        // 35: Chest value (CHEST_VALUE) was added - also a feature of its own, deliberately not in from263()
        // 36: Pest timer (PEST_TIMER) was added - also a feature of its own, deliberately not in from263()
        // 37: Chocolate Factory stats (CHOCOLATE_FACTORY) was added - also a feature of its own, deliberately not in from263()
        // 38: Farming HUD (FARMING_HUD) was added - also a feature of its own, deliberately not in from263()
        // 39: Party panel (PARTY_LIST) was added - also a feature of its own, deliberately not in from263()
        // 40: Ubik's Cube (UBIK) was added - also a feature of its own, deliberately not in from263()
        // 41: Treasure tracker (TREASURE) was added - also a feature of its own, deliberately not in from263()
        int known = 41;
        assertEquals(known, SafariHud.Panel.values().length,
                "a new box: does it belong to a feature since 2.4.10? Then add it in SafariHud.Panel#from263() and update the number here and the test above");
    }
}
