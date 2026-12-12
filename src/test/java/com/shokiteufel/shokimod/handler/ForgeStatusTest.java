package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.handler.ForgeWindowParser.Entry;
import com.shokiteufel.shokimod.handler.ForgeWindowParser.Kind;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** {@code /shoki forge}: the lines that show what the mod knows about the forge and whether the warning is checked (29.11.2026) */
class ForgeStatusTest {

    private static final long SEC = 1_000L;
    private static final long MIN = 60_000L;
    private static final long T0 = 1_000_000_000_000L;

    @BeforeEach
    void frischeConfig() {
        ModConfig.INSTANCE = new ModConfig();
        ForgeTracker.speichern = () -> {
        };
        ForgeTracker.forget();
        ForgeTracker.windowClosed();
    }

    private static void running(long now, long restMs) {
        ForgeTracker.processWindow(List.of(new Entry(1, Kind.RUNNING, "Refined Diamond", restMs, "")), true, now);
    }

    // ------------------------------------------------------------------ the switches

    @Test
    void theFirstLineShowsEverySwitchOfTheAlert() {
        ModConfig.INSTANCE.mining.forge.enabled = true;
        ModConfig.INSTANCE.mining.forge.alert = true;
        String line = ForgeTracker.status(T0, true).get(0);
        assertEquals("enabled=true, alert=true, early=true (60s), when ready=true, banner=true, sound=true", line);
    }

    @Test
    void anAlertThatIsOffSaysSoAndNoEarlyWarningShowsZeroSeconds() {
        ModConfig.INSTANCE.mining.forge.alertEarly = false;
        String line = ForgeTracker.status(T0, true).get(0);
        assertTrue(line.startsWith("enabled=false, alert=false, early=false (0s)"), line);
    }

    @Test
    void theSecondLineSaysWhetherTheAlertIsChecked() {
        ModConfig.INSTANCE.mining.forge.enabled = true;
        ModConfig.INSTANCE.mining.forge.alert = true;
        assertTrue(ForgeTracker.status(T0, true).get(1).startsWith("in SkyBlock=true, the alert is checked=true"));
        assertTrue(ForgeTracker.status(T0, false).get(1).startsWith("in SkyBlock=false, the alert is checked=false"), "not checked when not in SkyBlock");
        ModConfig.INSTANCE.mining.forge.alert = false;
        assertTrue(ForgeTracker.status(T0, true).get(1).startsWith("in SkyBlock=true, the alert is checked=false"), "warning off: not checked");
        ModConfig.INSTANCE.mining.forge.alert = true;
        ModConfig.INSTANCE.mining.forge.enabled = false;
        assertTrue(ForgeTracker.status(T0, true).get(1).contains("the alert is checked=false"), "the forge is off: not checked");
    }

    // ------------------------------------------------------------------ the slots

    @Test
    void nothingSeenYetSaysHowToFillIt() {
        List<String> lines = ForgeTracker.status(T0, true);
        assertEquals(3, lines.size());
        assertTrue(lines.get(2).startsWith("no slot seen yet"), lines.get(2));
    }

    @Test
    void aRunningPieceShowsItsTimeAndTheMarks() {
        running(T0, 5 * MIN);
        List<String> lines = ForgeTracker.status(T0 + 48 * SEC, true);
        assertEquals("slot 1: Refined Diamond, 4m 12s left, warned=false, announced=false, exact=true", lines.get(2));
    }

    @Test
    void aFinishedPieceShowsSinceWhenAndThatItWasAnnounced() {
        running(T0, 2 * MIN);
        // One minute after the end: warned and reported is set by querying fällige
        ForgeTracker.faellige(T0 + 2 * MIN + 30 * SEC);
        List<String> lines = ForgeTracker.status(T0 + 3 * MIN + 30 * SEC, true);
        assertEquals("slot 1: Refined Diamond, ready since 1m 30s, warned=true, announced=true, exact=true", lines.get(2));
    }

    @Test
    void emptyAndLockedSlotsAreListed() {
        ForgeTracker.processSlots(ForgeTab.parse(List.of("Forges:", "1) EMPTY", "2) LOCKED")), T0);
        List<String> lines = ForgeTracker.status(T0, true);
        assertEquals("slot 1: empty", lines.get(2));
        assertEquals("slot 2: locked", lines.get(3));
        assertEquals(4, lines.size(), "a slot the mod has never seen is not listed");
    }
}
