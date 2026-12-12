package com.shokiteufel.shokimod.render.hud;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** The aura timer in the box: wording and color levels (green above ten seconds, yellow up to ten, red up to five and off) */
class FrozenBlazeHudTest {

    @Test
    void theColourFollowsTheSecondsLeft() {
        assertEquals(HudColours.GREEN, FrozenBlazeHud.colourFor(30));
        assertEquals(HudColours.GREEN, FrozenBlazeHud.colourFor(11));
        assertEquals(HudColours.YELLOW, FrozenBlazeHud.colourFor(10));
        assertEquals(HudColours.YELLOW, FrozenBlazeHud.colourFor(6));
        assertEquals(HudColours.RED, FrozenBlazeHud.colourFor(5));
        assertEquals(HudColours.RED, FrozenBlazeHud.colourFor(1));
        assertEquals(HudColours.RED, FrozenBlazeHud.colourFor(0));
    }

    @Test
    void theValueShowsSecondsOrTheHintWhenOff() {
        assertEquals("27s", FrozenBlazeHud.valueFor(27));
        assertEquals("1s", FrozenBlazeHud.valueFor(1));
        assertEquals("OFF - move!", FrozenBlazeHud.valueFor(0));
    }
}
