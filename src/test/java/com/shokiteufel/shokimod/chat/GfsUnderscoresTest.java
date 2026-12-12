package com.shokiteufel.shokimod.chat;

import com.shokiteufel.shokimod.data.GameState;
import com.shokiteufel.shokimod.data.ModConfig;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** Chat > Tab Complete > /gfs Sack: on sending, underscores in sack names become spaces - only for typed commands, only for known names. */
class GfsUnderscoresTest {

    private static final Set<String> NAMES = Set.of("ENCHANTED COAL", "ENCHANTED COAL BLOCK", "OIL BARREL", "COAL");

    private ModConfig saved;

    @BeforeEach
    void setUp() {
        saved = ModConfig.INSTANCE;
        ModConfig.INSTANCE = new ModConfig();
        GameState.Server.gametype = "SKYBLOCK";
    }

    @AfterEach
    void tearDown() {
        ModConfig.INSTANCE = saved;
        GameState.resetAll();
    }

    // ---- the rule (like SkyHanni's handleUnderlineReplace)

    @Test
    void underscoresInAKnownSackNameBecomeSpaces() {
        assertEquals("gfs ENCHANTED COAL 64", GfsUnderscores.rewrite("gfs ENCHANTED_COAL 64", NAMES));
        assertEquals("getfromsacks ENCHANTED COAL 64", GfsUnderscores.rewrite("getfromsacks ENCHANTED_COAL 64", NAMES));
        assertEquals("GFS ENCHANTED COAL 64", GfsUnderscores.rewrite("GFS ENCHANTED_COAL 64", NAMES), "the command word in any spelling");
    }

    @Test
    void theNameKeepsTheCaseTheUserTyped() {
        assertEquals("gfs enchanted coal 64", GfsUnderscores.rewrite("gfs enchanted_coal 64", NAMES));
    }

    @Test
    void aMixOfSpacesAndUnderscoresIsRead() {
        assertEquals("gfs ENCHANTED COAL BLOCK 2", GfsUnderscores.rewrite("gfs ENCHANTED_COAL BLOCK 2", NAMES));
    }

    @Test
    void anythingElseGoesOutAsTyped() {
        assertEquals("gfs COAL 64", GfsUnderscores.rewrite("gfs COAL 64", NAMES), "no underscore");
        assertEquals("gfs NOT_A_SACK_ITEM 64", GfsUnderscores.rewrite("gfs NOT_A_SACK_ITEM 64", NAMES), "not a name from the list");
        assertEquals("gfs ENCHANTED_COAL", GfsUnderscores.rewrite("gfs ENCHANTED_COAL", NAMES), "two words: no amount, so no name to replace (like SkyHanni)");
        assertEquals("gfs", GfsUnderscores.rewrite("gfs", NAMES));
        assertEquals("", GfsUnderscores.rewrite("", NAMES));
        assertEquals("warp ENCHANTED_COAL 64", GfsUnderscores.rewrite("warp ENCHANTED_COAL 64", NAMES), "a different command");
        assertEquals("gfsx ENCHANTED_COAL 64", GfsUnderscores.rewrite("gfsx ENCHANTED_COAL 64", NAMES), "only gfs and getfromsacks");
    }

    // ---- switch and situation

    @Test
    void withTheSwitchOffNothingChanges() {
        assertEquals("gfs ENCHANTED_COAL 64", GfsUnderscores.modify("gfs ENCHANTED_COAL 64"));
    }

    @Test
    void withTheSwitchOnTheCommandIsRewrittenWithTheLiveList() {
        ModConfig.INSTANCE.chatTab.tabComplete.gfsSack = true;
        assertEquals("gfs ENCHANTED COAL 64", GfsUnderscores.modify("gfs ENCHANTED_COAL 64"));
    }

    @Test
    void outsideSkyBlockNothingChanges() {
        ModConfig.INSTANCE.chatTab.tabComplete.gfsSack = true;
        GameState.Server.gametype = "Unknown";
        assertEquals("gfs ENCHANTED_COAL 64", GfsUnderscores.modify("gfs ENCHANTED_COAL 64"));
    }

    @Test
    void withThe263SwitchOffNothingChanges() {
        ModConfig.INSTANCE.chatTab.tabComplete.gfsSack = true;
        ModConfig.INSTANCE.update263.enabled = false;
        assertEquals("gfs ENCHANTED_COAL 64", GfsUnderscores.modify("gfs ENCHANTED_COAL 64"));
    }

    @Test
    void anotherSwitchOfTabCompleteDoesNotTurnItOn() {
        ModConfig.INSTANCE.chatTab.tabComplete.call = true;
        assertEquals("gfs ENCHANTED_COAL 64", GfsUnderscores.modify("gfs ENCHANTED_COAL 64"));
    }

    // ---- the mod's own commands

    @Test
    void theCommandsTheModSendsItselfAreNeverRewritten() {
        ModConfig.INSTANCE.chatTab.tabComplete.gfsSack = true;
        // OIL_BARREL and UMBER_KEY are in the sack list; the mod sends them in exactly this proven form
        String[] sent = new String[2];
        GfsUnderscores.asOwn(() -> {
            sent[0] = GfsUnderscores.modify("gfs OIL_BARREL 5");
            sent[1] = GfsUnderscores.modify("gfs UMBER_KEY 2");
        });
        assertEquals("gfs OIL_BARREL 5", sent[0]);
        assertEquals("gfs UMBER_KEY 2", sent[1]);
        // For comparison: the same command, typed, is rewritten - that is why the marking is needed
        assertEquals("gfs OIL BARREL 5", GfsUnderscores.modify("gfs OIL_BARREL 5"));
    }

    @Test
    void theMarkIsOnlyForTheDurationOfTheSend() {
        ModConfig.INSTANCE.chatTab.tabComplete.gfsSack = true;
        GfsUnderscores.asOwn(() -> { });
        assertEquals("gfs OIL BARREL 5", GfsUnderscores.modify("gfs OIL_BARREL 5"), "after that, what is typed applies again");
    }

    @Test
    void theMarkIsRemovedEvenIfSendingFails() {
        ModConfig.INSTANCE.chatTab.tabComplete.gfsSack = true;
        assertThrows(IllegalStateException.class, () -> GfsUnderscores.asOwn(() -> {
            throw new IllegalStateException("send failed");
        }));
        assertEquals("gfs OIL BARREL 5", GfsUnderscores.modify("gfs OIL_BARREL 5"));
    }

    @Test
    void nestedOwnSendsKeepTheMarkUntilTheOuterOneEnds() {
        ModConfig.INSTANCE.chatTab.tabComplete.gfsSack = true;
        String[] sent = new String[1];
        GfsUnderscores.asOwn(() -> {
            GfsUnderscores.asOwn(() -> { });
            sent[0] = GfsUnderscores.modify("gfs OIL_BARREL 5");
        });
        assertEquals("gfs OIL_BARREL 5", sent[0]);
    }

    @Test
    void nullAndOddInputNeverThrow() {
        ModConfig.INSTANCE.chatTab.tabComplete.gfsSack = true;
        assertEquals(null, GfsUnderscores.modify(null));
        assertEquals("gfs  ", GfsUnderscores.modify("gfs  "));
        assertEquals("gfs _ 5", GfsUnderscores.modify("gfs _ 5"));
    }
}
