package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.data.ModConfig.EffectEntry;
import com.shokiteufel.shokimod.data.ModConfig.EffectPreset;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** /shoki effects: the God Potion is one entry, and what is drunk or eaten adds its time without a look at /effects */
class EffectsConsumeTest {

    private static final long H = 3_600_000L, M = 60_000L;

    @Test
    void theGodPotionNamesItsTime() {
        for (String word : new String[]{"SIP", "SLURP", "GULP"}) {
            EffectsTracker.Consumed c = EffectsTracker.consumed(word + "! The God Potion grants you powers for 28h 48m!");
            assertEquals(new EffectsTracker.Consumed("God Potion", 28 * H + 48 * M, true), c);
        }
    }

    @Test
    void aMixinNamesItsTimeFreshAndExtended() {
        assertEquals(new EffectsTracker.Consumed("Glowing Mush Mixin", 86 * H + 24 * M, false),
                EffectsTracker.consumed("SCHLURP! The Glowing Mush Mixin grants you effects for 86h 24m! They will pause if your God Potion expires."));
        assertEquals(new EffectsTracker.Consumed("End Portal Fumes", 86 * H + 24 * M, false),
                EffectsTracker.consumed("SCHLURP! The effects of the End Portal Fumes have been extended by 86h 24m! They will pause if your God Potion expires."));
        assertEquals("celestial mason jar", EffectsTracker.baseOf(
                EffectsTracker.consumed("SCHLURP! The effects of the Celestial Mason Jar have been extended by 86h 24m! They will pause if your God Potion expires.").name()));
    }

    @Test
    void theGummyBearGivesAnHourOfPolarization() {
        assertEquals(new EffectsTracker.Consumed("Smoldering Polarization I", 60 * M, false), EffectsTracker.consumed("You ate a Re-heated Gummy Polar Bear!"));
    }

    @Test
    void theOceandyIsNotTheBrineTonic() {
        assertEquals(new EffectsTracker.Consumed("Oceandy", 72 * H, false, true), EffectsTracker.consumed("SALT! You can now charm Sea Creatures Shards for 3d!"));
    }

    @Test
    void theBrineTonicNamesHowLongItLastsFromNow() {
        assertEquals(new EffectsTracker.Consumed("Brine Tonic", 96 * H, false, true), EffectsTracker.consumed("SALT! You can now charm Galatea Sea Creatures Shards for 4d!"));
        assertNull(EffectsTracker.consumed("SALT! Salt overload!"));
        assertEquals(46 * H, EffectsTracker.consumed("SALT! You can now charm monster Shards for 46h!").millis());
        assertEquals(32 * 24 * H, EffectsTracker.consumed("SALT! You can now charm monster Shards for 1M 2d!").millis());
        // The user's log: "24h" and one tonic later "47h"; "46h" and one later "2d"
        assertEquals(47 * H + 30 * M, EffectsTracker.brineLeft(23 * H + 30 * M, 47 * H), "a day on top, inside what the line shows");
        assertEquals(70 * H + 10 * M, EffectsTracker.brineLeft(46 * H + 10 * M, 48 * H), "2d is anything from 48 hours to just under 72");
        assertEquals(96 * H, EffectsTracker.brineLeft(0, 96 * H), "nothing known before: what the line says");
    }

    @Test
    void otherLinesAreNothingConsumed() {
        assertNull(EffectsTracker.consumed("You bought God Potion!"));
        assertNull(EffectsTracker.consumed("God Potion expires in 30 Minutes"));
        assertNull(EffectsTracker.consumed("Party > [MVP+] Someone: GULP! The God Potion grants you powers for 28h 48m!"));
        assertNull(EffectsTracker.consumed("You consumed a Booster Cookie! Yummy!"));
        assertNull(EffectsTracker.consumed(null));
    }

    @Test
    void theTimeGoesOnTopOfARunningEffect() {
        assertEquals(1_000 + 5 * H + H, EffectsTracker.extended(1_000 + 5 * H, 1_000, H), "running: on top");
        assertEquals(1_000 + H, EffectsTracker.extended(500, 1_000, H), "run out: from now");
        assertEquals(1_000 + H, EffectsTracker.extended(0, 1_000, H), "unknown: from now");
    }

    @Test
    void theTimeMostEffectsShareIsTheTimeOfTheGodPotion() {
        assertEquals(20 * H, EffectsTracker.commonMillis(List.of(20 * H, 20 * H + 1_000, 30 * H, 20 * H)) / H * H);
        assertEquals(-1, EffectsTracker.commonMillis(List.of(20 * H)), "one alone proves nothing");
        assertEquals(-1, EffectsTracker.commonMillis(List.of()));
    }

    @Test
    void theTabListNamesTheGodPotionWithoutALevel() {
        assertEquals(28 * H, EffectsTracker.tabGodMillis(" God Potion: 1d 4h"));
        assertEquals(35 * M + 10_000, EffectsTracker.tabGodMillis("God Potion 35m 10s"));
        assertEquals(0, EffectsTracker.tabGodMillis(" Speed VIII: 1d 4h"));
        assertEquals(0, EffectsTracker.tabGodMillis("You have a God Potion active!"));
        // "1d 4h" is anything from 28 hours to just under 29: an estimate inside stays, one outside moves to the edge
        assertEquals(28 * H + 30 * M, EffectsTracker.fitted(28 * H + 30 * M, 28 * H));
        assertEquals(28 * H, EffectsTracker.fitted(20 * H, 28 * H));
        assertEquals(29 * H - 1_000, EffectsTracker.fitted(40 * H, 28 * H));
    }

    @Test
    void theEffectsOfTheGodPotionBecomeOneEntry() {
        long now = 1_000_000L;
        Map<String, EffectEntry> list = new LinkedHashMap<>();
        put(list, "Speed VIII", now + 10 * H, false, false);
        put(list, "Magic Find IV", now + 10 * H, true, false);
        put(list, "Haste IV", now + 10 * H, false, true);
        put(list, "Speed VI", now + H, true, true);
        put(list, "Spider Egg Mixin I", now + 2 * H, true, true);
        EffectPreset preset = new EffectPreset();
        preset.hud = new ArrayList<>(List.of("magic find iv", "speed vi"));
        preset.alert = new ArrayList<>(List.of("speed vi"));

        assertTrue(EffectsTracker.foldGodPotion(list, List.of(preset), now));
        assertEquals(List.of("speed vi", "spider egg mixin i", "god potion"), List.copyOf(list.keySet()));
        EffectEntry god = list.get("god potion");
        assertEquals("God Potion", god.name);
        assertTrue(god.hud, "one of them was in the panel");
        assertTrue(god.alert, "one of them gave an alert");
        assertEquals(now + 10 * H, god.expiry);
        assertEquals(List.of("speed vi", "god potion"), preset.hud);
        assertEquals(List.of("speed vi"), preset.alert);
        assertTrue(EffectsTracker.isGodEntry(god));
        // A second time there is nothing left to fold
        assertFalse(EffectsTracker.foldGodPotion(list, List.of(preset), now));
    }

    private static void put(Map<String, EffectEntry> list, String name, long expiry, boolean hud, boolean alert) {
        EffectEntry e = new EffectEntry();
        e.name = name;
        e.expiry = expiry;
        e.hud = hud;
        e.alert = alert;
        list.put(name.toLowerCase(Locale.ROOT), e);
    }
}
