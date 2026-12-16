package com.shokiteufel.shokimod.render.hud;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TitleButtonsTest {

    @Test
    void thePauseOnlyStandsThereWithAClockAndTheInventoryOpen() {
        assertTrue(TitleButtons.pause(true, false, true).endsWith("[Pause]"));
        assertTrue(TitleButtons.pause(true, true, true).endsWith("[Resume]"));
        assertEquals("", TitleButtons.pause(false, false, true));
        assertEquals("", TitleButtons.pause(true, true, false));
    }
}
