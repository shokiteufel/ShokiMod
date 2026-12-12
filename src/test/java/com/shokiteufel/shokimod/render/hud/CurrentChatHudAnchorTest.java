package com.shokiteufel.shokimod.render.hud;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The "Current Chat Display" box sits (by default) just above the chat input: on the left at the edge of the chat, with two pixels of space above the game's input field, which
 * begins 14 pixels above the bottom edge. The position depends on the screen height in game pixels, not on a fixed fraction.
 */
class CurrentChatHudAnchorTest {

    /** How the drawing calculates it (SafariHud.originX / originY): fraction times size, rounded */
    private static int origin(float fraction, int size) {
        return Math.round(fraction * size);
    }

    @Test
    void theBoxStartsAtTheLeftEdgeOfTheChatOnEveryScreenWidth() {
        for (int width : new int[]{240, 320, 427, 480, 640, 854, 960, 1280, 1920}) {
            assertEquals(CurrentChatHud.LEFT_EDGE, origin(CurrentChatHud.anchoredX(width), width), "Breite " + width);
        }
        assertEquals(4, CurrentChatHud.LEFT_EDGE, "the text of the chat lines begins at four pixels");
    }

    @Test
    void theBoxSitsOnTheChatInputWithTwoPointsOfAirOnEveryScreenHeight() {
        int box = CurrentChatHud.boxHeight(1.0f);
        assertEquals(18, box, "one line (10) and four pixels of border on each side");
        for (int height = 135; height <= 1080; height += 7) {
            int top = origin(CurrentChatHud.anchoredY(height, box), height);
            // The bottom edge of the box is two pixels above the input field (height - 14)
            assertEquals(height - CurrentChatHud.INPUT_HEIGHT - CurrentChatHud.GAP, top + box, "Hoehe " + height);
            assertTrue(top + box < height - CurrentChatHud.INPUT_HEIGHT, "never on the input field");
        }
    }

    @Test
    void aBiggerBoxGrowsUpwardsAndKeepsItsBottomEdge() {
        int height = 270;
        for (float scale : new float[]{0.5f, 1.0f, 1.5f, 2.0f, 3.0f}) {
            int box = CurrentChatHud.boxHeight(scale);
            int top = origin(CurrentChatHud.anchoredY(height, box), height);
            assertEquals(height - 16, top + box, "scale " + scale);
        }
        assertEquals(36, CurrentChatHud.boxHeight(2.0f));
    }

    @Test
    void theBoxStaysBelowTheLastChatLineAtTheNormalScale() {
        // The game's last chat line ends about 40 pixels above the bottom edge: at scale 1 the box fits in between
        int height = 270;
        int top = origin(CurrentChatHud.anchoredY(height, CurrentChatHud.boxHeight(1.0f)), height);
        assertTrue(top >= height - 40, "below the chat lines: " + top);
    }

    @Test
    void theFractionsAreInsideTheScreen() {
        for (int size : new int[]{135, 270, 540, 1080}) {
            float y = CurrentChatHud.anchoredY(size, CurrentChatHud.boxHeight(1.0f));
            assertTrue(y > 0f && y < 1f);
            float x = CurrentChatHud.anchoredX(size);
            assertTrue(x > 0f && x < 1f);
        }
    }
}
