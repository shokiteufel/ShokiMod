package com.shokiteufel.shokimod.data;

import com.google.gson.JsonObject;
import com.shokiteufel.shokimod.data.ModConfig.ForgeCategory;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Since 2.2.3 the Forge lives under Mining > Forge and is off by default; old files with its own category move along. */
class ModConfigForgeTest {

    /** This is what the file looked like up to 2.2.2: the Forge as its own category, on by default, with a running item in slot 2 */
    private static final String ALT = """
            {"forge":{"enabled":true,"showHud":true,"slots":5,
              "slotData":[{"state":"EMPTY","item":"","finishAt":0},
                          {"state":"BUSY","item":"Refined Diamond","finishAt":1794225000000}],
              "hudX":0.4,"hudY":0.3,"hudScale":1.5,"hudAlpha":0.8}}
            """;

    @Test
    void theForgeIsOffByDefaultAndLivesUnderMining() {
        ModConfig fresh = new ModConfig();
        assertNotNull(fresh.mining.forge);
        assertFalse(fresh.mining.forge.enabled);
        assertFalse(fresh.mining.forge.alert);
        assertFalse(fresh.mining.forge.onlyShortly);
        assertTrue(fresh.mining.forge.showHud, "together with 'Enabled' the box should be there");
        assertNull(fresh.forge, "the old category no longer exists");
    }

    @Test
    void anOldFileMovesItsForgeUnderMiningAndSwitchesItOff() {
        ModConfig loaded = ModConfig.GSON.fromJson(ALT, ModConfig.class);
        assertNotNull(loaded.forge, "the old field is still read");

        assertTrue(ModConfig.migrateForge(loaded));

        assertNull(loaded.forge);
        ForgeCategory forge = loaded.mining.forge;
        assertFalse(forge.enabled, "it was on by default, now it is off - whoever wants it switches it on");
        assertEquals(5, forge.slots);
        assertEquals(0.4f, forge.hudX);
        assertEquals(1.5f, forge.hudScale);
        assertEquals("Refined Diamond", forge.slotData.get(1).item);
        assertEquals(1794225000000L, forge.slotData.get(1).finishAt);

        assertFalse(ModConfig.migrateForge(loaded), "a second run finds nothing more");
    }

    @Test
    void theMovedForgeIsWrittenOnlyUnderMining() {
        ModConfig loaded = ModConfig.GSON.fromJson(ALT, ModConfig.class);
        ModConfig.migrateForge(loaded);
        JsonObject json = ModConfig.GSON.toJsonTree(loaded).getAsJsonObject();
        assertFalse(json.has("forge"), "nothing is left at the top");
        assertTrue(json.getAsJsonObject("mining").has("forge"));
    }

    @Test
    void aFileWithoutAnyForgeKeepsTheDefaults() {
        ModConfig loaded = ModConfig.GSON.fromJson("{}", ModConfig.class);
        assertFalse(ModConfig.migrateForge(loaded));
        assertFalse(loaded.mining.forge.enabled);
    }

    @Test
    void theSkillXpPauseIsThirtySecondsFromTheStart() {
        assertEquals(30, new ModConfig().skillXp.idleSeconds);
    }

    @Test
    void anOldFileThatStillHoldsTheOldDefaultOf60MovesToThirtyOnce() {
        ModConfig.SkillXpCategory c = new ModConfig.SkillXpCategory();
        c.idleSeconds = 60;
        assertTrue(ModConfig.migrateSkillXpIdle(c));
        assertEquals(30, c.idleSeconds);
        assertFalse(ModConfig.migrateSkillXpIdle(c), "a second run changes nothing more");
        c.idleSeconds = 60;   // now deliberately set to 60: stays
        assertFalse(ModConfig.migrateSkillXpIdle(c));
        assertEquals(60, c.idleSeconds);
    }

    @Test
    void aHandChosenPauseIsKeptWhenTheFlagIsSet() {
        ModConfig.SkillXpCategory c = new ModConfig.SkillXpCategory();
        c.idleSeconds = 120;
        assertTrue(ModConfig.migrateSkillXpIdle(c));
        assertEquals(120, c.idleSeconds);
    }

    @Test
    void clampingFixesHandEditedValuesAndAlwaysKeepsSevenSlots() {
        ForgeCategory forge = new ForgeCategory();
        forge.slots = 99;
        forge.shortlyMinutes = 0;
        forge.alertBeforeSeconds = 99_999;
        forge.bannerDesign = null;
        forge.soundFile = null;
        forge.slotData = null;

        ModConfig.clampForge(forge);

        assertEquals(7, forge.slots);
        assertEquals(1, forge.shortlyMinutes);
        assertEquals(600, forge.alertBeforeSeconds, "at most ten minutes");
        assertEquals(BannerDesign.ALERT_BAND, forge.bannerDesign);
        assertEquals("", forge.soundFile);
        assertEquals(7, forge.slotData.size());

        forge.alertBeforeSeconds = 2;
        ModConfig.clampForge(forge);
        assertEquals(10, forge.alertBeforeSeconds, "at least ten seconds");
    }

    // ------------------------------------------------------------ advance warning in seconds (2.4.8)

    @Test
    void theWarningWasInMinutesBeforeAndMovesToSeconds() {
        ForgeCategory forge = ModConfig.GSON.fromJson("{\"alertBeforeMinutes\":3}", ForgeCategory.class);
        assertEquals(3, forge.alertBeforeMinutes, "the old field is still read");

        assertTrue(ModConfig.migrateForgeAlert(forge));

        assertNull(forge.alertBeforeMinutes);
        assertTrue(forge.alertEarly);
        assertEquals(180, forge.alertBeforeSeconds);
        assertFalse(ModConfig.migrateForgeAlert(forge), "a second run finds nothing more");
    }

    @Test
    void zeroMinutesBecameNoEarlyWarning() {
        ForgeCategory forge = ModConfig.GSON.fromJson("{\"alertBeforeMinutes\":0}", ForgeCategory.class);
        assertTrue(ModConfig.migrateForgeAlert(forge));
        assertFalse(forge.alertEarly);
        assertEquals(60, forge.alertBeforeSeconds, "the seconds stay in case the advance warning is switched on again");
    }

    @Test
    void theOldDefaultOfOneMinuteStaysOneMinute() {
        ForgeCategory forge = ModConfig.GSON.fromJson("{\"alertBeforeMinutes\":1}", ForgeCategory.class);
        ModConfig.migrateForgeAlert(forge);
        assertTrue(forge.alertEarly);
        assertEquals(60, forge.alertBeforeSeconds);
    }

    @Test
    void aFileWithoutTheOldFieldIsLeftAlone() {
        ForgeCategory forge = ModConfig.GSON.fromJson("{\"alertBeforeSeconds\":45,\"alertEarly\":false}", ForgeCategory.class);
        assertFalse(ModConfig.migrateForgeAlert(forge));
        assertEquals(45, forge.alertBeforeSeconds);
        assertFalse(forge.alertEarly);
    }

    @Test
    void theOldFieldIsNotWrittenAfterTheMove() {
        ForgeCategory forge = ModConfig.GSON.fromJson("{\"alertBeforeMinutes\":2}", ForgeCategory.class);
        ModConfig.migrateForgeAlert(forge);
        JsonObject json = ModConfig.GSON.toJsonTree(forge).getAsJsonObject();
        assertFalse(json.has("alertBeforeMinutes"), "an empty field is not saved");
        assertEquals(120, json.get("alertBeforeSeconds").getAsInt());
    }

    @Test
    void anOldFileWithTheForgeInItsOwnCategoryAlsoGetsTheNewWarning() {
        ModConfig loaded = ModConfig.GSON.fromJson(
                "{\"forge\":{\"alertBeforeMinutes\":4,\"slotData\":[]}}", ModConfig.class);
        ModConfig.migrateForge(loaded);
        assertTrue(ModConfig.migrateForgeAlert(loaded.mining.forge));
        assertEquals(240, loaded.mining.forge.alertBeforeSeconds);
    }
}
