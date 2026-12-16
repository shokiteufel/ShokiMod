package com.shokiteufel.shokimod.gui;

import com.mojang.blaze3d.platform.InputConstants;
import com.shokiteufel.shokimod.fishingprofit.View;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** The window has to understand the numbers the game really sends; up to 2.16.3 it waited for those of older versions */
class FishingProfitKeysTest {

    @Test
    void theNumbersOfTheGame() {
        assertEquals(View.Key.ESCAPE, FishingProfitScreen.keyOf(InputConstants.KEY_ESCAPE));
        assertEquals(View.Key.ENTER, FishingProfitScreen.keyOf(InputConstants.KEY_RETURN));
        assertEquals(View.Key.ENTER, FishingProfitScreen.keyOf(InputConstants.KEY_NUMPADENTER));
        assertEquals(View.Key.BACKSPACE, FishingProfitScreen.keyOf(InputConstants.KEY_BACKSPACE));
        assertEquals(View.Key.DELETE, FishingProfitScreen.keyOf(InputConstants.KEY_DELETE));
        assertEquals(View.Key.OTHER, FishingProfitScreen.keyOf(InputConstants.KEY_A));
    }
}
