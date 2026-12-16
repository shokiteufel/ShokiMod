package com.shokiteufel.shokimod.render.hud;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TitleButtonsTest {

    @Test
    void thePauseOnlyStandsThereWhileAClockRunsAndTheInventoryIsOpen() {
        assertTrue(TitleButtons.pause(true, true).endsWith("[Pause]"));
        assertEquals("", TitleButtons.pause(false, true));
        assertEquals("", TitleButtons.pause(true, false));
    }
}
