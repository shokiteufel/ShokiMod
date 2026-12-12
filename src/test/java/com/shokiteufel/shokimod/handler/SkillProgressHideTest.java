package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.data.GameState;
import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.data.ModConstants;
import com.shokiteufel.shokimod.util.ScoreboardUtils;

import net.minecraft.network.chat.Component;

import org.junit.jupiter.api.Test;

import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Skill progress > Hide in action bar (after SkyHanni, {@code SkillProgress.onActionBar}): the gain "+881.8 Fishing (99.61%)" is cut out of the action bar
 * - together with the spaces before it, the rest stays with its colour codes. Plus the path in the network handler: every reader sees the original exactly once,
 * and if the switch is off (or the gain is not in the box), the same component comes back.
 */
class SkillProgressHideTest {

    private static final String FRACTION = "+881.8 Fishing (2,008,973,929/0)";
    private static final String PERCENT = "+881.8 Fishing (99.61%)";

    // ---- stripSkillGain ----

    @Test
    void theFractionFormIsCutOutOfTheMiddleWithItsSpacesInFront() {
        String bar = "§c1,817/1,442❤   §a282§a❈ Defense   §3" + FRACTION + "   §b563/563✎ Mana";
        assertEquals("§c1,817/1,442❤   §a282§a❈ Defense   §b563/563✎ Mana", SkillProgress.stripSkillGain(bar));
    }

    @Test
    void thePercentFormIsCutOutToo() {
        String bar = "§c1,817/1,442❤   §a282§a❈ Defense   §3" + PERCENT + "   §b563/563✎ Mana";
        assertEquals("§c1,817/1,442❤   §a282§a❈ Defense   §b563/563✎ Mana", SkillProgress.stripSkillGain(bar));
    }

    @Test
    void theGainAtTheStartOrTheEndLeavesNoSpacesAtTheEdges() {
        assertEquals("§c1,817/1,442❤   §b563/563✎ Mana", SkillProgress.stripSkillGain("§3" + FRACTION + "   §c1,817/1,442❤   §b563/563✎ Mana"));
        assertEquals("§c1,817/1,442❤   §b563/563✎ Mana", SkillProgress.stripSkillGain("§c1,817/1,442❤   §b563/563✎ Mana   §3" + PERCENT));
        assertEquals("", SkillProgress.stripSkillGain("§3" + FRACTION));
        assertEquals("", SkillProgress.stripSkillGain("  " + PERCENT + "  "));
    }

    @Test
    void aResetBehindTheGainDoesNotLeaveSpacesAtTheFront() {
        assertEquals("§r§bMana 5", SkillProgress.stripSkillGain("§3" + PERCENT + "§r   §bMana 5"));
    }

    @Test
    void colourCodesBetweenTheCharactersOfTheGainAreAllowed() {
        // Hypixel usually colours the piece uniformly, but a code in the middle of it must not hide it
        String bar = "§a282❈ Defense   §3+881.8 §bFishing §3(§e2,008,973,929§3/§e0§3)   §b563/563✎ Mana";
        assertEquals("§a282❈ Defense   §b563/563✎ Mana", SkillProgress.stripSkillGain(bar));
    }

    @Test
    void withoutColourCodesTheBarWorksAsWell() {
        assertEquals("1,817/1,442❤  563/563✎ Mana", SkillProgress.stripSkillGain("1,817/1,442❤  " + FRACTION + "  563/563✎ Mana"));
        assertEquals("1,817/1,442❤", SkillProgress.stripSkillGain("1,817/1,442❤  +1.1 Mining (48.39%)"));
    }

    @Test
    void nothingToRemoveGivesTheSameString() {
        String[] bars = {
                "§c1,817/1,442❤   §a282§a❈ Defense   §b563/563✎ Mana",
                "§7+7 SkyBlock XP (Kill Combo) (45/100)",
                "+10 Farming Fortune (5%)",
                "§a+5 Wheat",
                "",
                "   ",
        };
        for (String bar : bars) assertSame(bar, SkillProgress.stripSkillGain(bar), "unveraendert: " + bar);
        assertEquals(null, SkillProgress.stripSkillGain(null));
    }

    @Test
    void onlyAGainOfAKnownSkillGoes() {
        // Not a gain of a skill: stays, even if the form matches
        String unknown = "§a282❈ Defense   §3+881.8 Basketweaving (99.61%)   §b563/563✎ Mana";
        assertSame(unknown, SkillProgress.stripSkillGain(unknown));
        assertTrue(SkillProgress.isGainSegment("+3.5 Mining (12,345/40,000)"));
        assertTrue(SkillProgress.isGainSegment("+1.1 Mining (48.39%)"));
        assertTrue(SkillProgress.isGainSegment("+3 Combat (1,234/75k)"));
        assertFalse(SkillProgress.isGainSegment("+3 Basketweaving (1,234/75k)"));
        assertFalse(SkillProgress.isGainSegment("+7 SkyBlock XP (Kill Combo) (45/100)"));
        assertFalse(SkillProgress.isGainSegment("1,817/1,442❤"));
        assertFalse(SkillProgress.isGainSegment(null));
    }

    @Test
    void aSingleSpaceDoesNotSplitTheParts() {
        // As when reading, only two spaces separate the parts: a part with an addition in front is not a gain
        String bar = "§c5 +881.8 Fishing (99.61%)";
        assertSame(bar, SkillProgress.stripSkillGain(bar));
    }

    @Test
    void severalPartsOfTheSameKindAllGo() {
        String bar = "§3+1 Mining (1%)   §a5❈ Defense   §3+2 Combat (2%)";
        assertEquals("§a5❈ Defense", SkillProgress.stripSkillGain(bar));
    }

    // ---- the path in the network handler ----

    private static void with(Consumer<ModConfig> change, Runnable then) {
        ModConfig saved = ModConfig.INSTANCE;
        String savedType = GameState.Server.gametype;
        try {
            ModConfig.INSTANCE = new ModConfig();
            GameState.Server.gametype = ModConstants.GAME_TYPE_SKYBLOCK;
            SkillProgress.resetForTest();
            change.accept(ModConfig.INSTANCE);
            then.run();
        } finally {
            SkillProgress.resetForTest();
            ModConfig.INSTANCE = saved;
            GameState.Server.gametype = savedType;
        }
    }

    private static Component bar(String legacy) {
        return Component.literal(legacy);
    }

    @Test
    void theSwitchIsOnFromTheStartButNeedsSkillProgress() {
        ModConfig c = new ModConfig();
        assertTrue(c.skillProgress.hideInActionBar);
        assertFalse(c.skillProgress.enabled);
        with(x -> {
        }, () -> {
            Component in = bar("§a282❈ Defense   §3" + FRACTION + "   §b563/563✎ Mana");
            assertSame(in, NetworkHandler.onActionBar(in), "Skill progress off: the bar stays as it is");
        });
    }

    @Test
    void withSkillProgressOnTheGainIsCutOutAndEveryReaderSeesTheOriginalOnce() {
        with(c -> c.skillProgress.enabled = true, () -> {
            int before = SkillProgress.version();
            Component in = bar("§a282❈ Defense   §3" + FRACTION + "   §b563/563✎ Mana");
            Component out = NetworkHandler.onActionBar(in);
            assertNotSame(in, out);
            assertEquals("§a282❈ Defense   §b563/563✎ Mana", ScoreboardUtils.toLegacyString(out));
            assertEquals("282❈ Defense   563/563✎ Mana", ScoreboardUtils.stripColor(out.getString()));
            // The reader of Skill progress has seen the bar with the gain (otherwise there would be no new state), and exactly once
            assertEquals(before + 1, SkillProgress.version());
            assertEquals("Fishing", ModConfig.INSTANCE.skillProgress.lastSkill);
            assertEquals("881.8", ModConfig.INSTANCE.skillProgress.skills.get("fishing").lastGain);
        });
    }

    @Test
    void withTheSwitchOffTheBarIsTheSameComponentButStillRead() {
        with(c -> {
            c.skillProgress.enabled = true;
            c.skillProgress.hideInActionBar = false;
        }, () -> {
            int before = SkillProgress.version();
            Component in = bar("§a282❈ Defense   §3" + FRACTION + "   §b563/563✎ Mana");
            assertSame(in, NetworkHandler.onActionBar(in));
            assertEquals(before + 1, SkillProgress.version(), "it is read anyway");
        });
    }

    @Test
    void aBarWithoutAGainIsTheSameComponent() {
        with(c -> c.skillProgress.enabled = true, () -> {
            Component in = bar("§c1,817/1,442❤   §a282§a❈ Defense   §b563/563✎ Mana");
            assertSame(in, NetworkHandler.onActionBar(in));
            Component sbxp = bar("§7+7 SkyBlock XP (Kill Combo) (45/100)   §c1,817/1,442❤");
            assertSame(sbxp, NetworkHandler.onActionBar(sbxp));
        });
    }

    @Test
    void theGainStaysWhenItDidNotReachThePanel() {
        // The percentage form without a level from the tab list: the box gets nothing, so the number stays in the bar
        with(c -> c.skillProgress.enabled = true, () -> {
            int before = SkillProgress.version();
            Component in = bar("§a282❈ Defense   §3" + PERCENT + "   §b563/563✎ Mana");
            assertSame(in, NetworkHandler.onActionBar(in));
            assertEquals(before, SkillProgress.version(), "not read");
        });
    }

    @Test
    void outsideSkyBlockNothingIsReadOrChanged() {
        with(c -> c.skillProgress.enabled = true, () -> {
            GameState.Server.gametype = "Unknown";
            int before = SkillProgress.version();
            Component in = bar("§a282❈ Defense   §3" + FRACTION + "   §b563/563✎ Mana");
            assertSame(in, NetworkHandler.onActionBar(in));
            assertEquals(before, SkillProgress.version());
        });
    }
}
