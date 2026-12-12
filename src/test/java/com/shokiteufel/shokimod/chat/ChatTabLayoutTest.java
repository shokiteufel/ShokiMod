package com.shokiteufel.shokimod.chat;

import com.shokiteufel.shokimod.chat.ChatTabLayout.Bounds;
import com.shokiteufel.shokimod.data.ModConfig.ChatTabsPosition;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Chat Tabs: where the buttons are (Skysoft's numbers: 40 from the bottom edge, 4 from the left, 18 high, 2 spacing) */
class ChatTabLayoutTest {

    private static final int GUI_HEIGHT = 240;
    private static final int CHAT_WIDTH = 320;
    private static final int CHAT_HEIGHT = 180;

    @Test
    void aboveTheChatTheButtonsSitInARowOverItsTopEdge() {
        List<Bounds> b = ChatTabLayout.layout(ChatTabsPosition.ABOVE, List.of(36, 50, 40), GUI_HEIGHT, CHAT_WIDTH, CHAT_HEIGHT);
        // Bottom edge of the chat: 240 - 40 = 200; top edge 20; the button (18) and the spacing (2) above it: y = 0
        assertEquals(new Bounds(4, 0, 36, 18), b.get(0));
        assertEquals(new Bounds(4 + 36 + 2, 0, 50, 18), b.get(1));
        assertEquals(new Bounds(4 + 36 + 2 + 50 + 2, 0, 40, 18), b.get(2));
    }

    @Test
    void aboveNeverGoesOffTheTopOfTheScreen() {
        List<Bounds> b = ChatTabLayout.layout(ChatTabsPosition.ABOVE, List.of(36), 100, CHAT_WIDTH, 400);
        assertEquals(0, b.get(0).y());
    }

    @Test
    void aboveSitsDirectlyOverTheChatWhenThereIsRoom() {
        List<Bounds> b = ChatTabLayout.layout(ChatTabsPosition.ABOVE, List.of(36), 540, CHAT_WIDTH, 100);
        // 540 - 40 = 500 bottom edge; chat 100 high: top edge 400; button and spacing: 400 - 18 - 2 = 380
        assertEquals(380, b.get(0).y());
    }

    @Test
    void underTheChatTheButtonsSitBelowItsBottomEdge() {
        List<Bounds> b = ChatTabLayout.layout(ChatTabsPosition.UNDER, List.of(36, 50), GUI_HEIGHT, CHAT_WIDTH, CHAT_HEIGHT);
        assertEquals(new Bounds(4, 202, 36, 18), b.get(0));
        assertEquals(new Bounds(42, 202, 50, 18), b.get(1));
    }

    @Test
    void rightOfTheChatTheButtonsStandInAColumnNextToIt() {
        List<Bounds> b = ChatTabLayout.layout(ChatTabsPosition.RIGHT, List.of(36, 50, 40), GUI_HEIGHT, CHAT_WIDTH, CHAT_HEIGHT);
        int x = 4 + CHAT_WIDTH + 2;
        assertEquals(x, b.get(0).x());
        assertEquals(x, b.get(2).x());
        // one below the other, 18 high and 2 spacing, starting from the top edge of the chat (20)
        assertEquals(20, b.get(0).y());
        assertEquals(20 + 20, b.get(1).y());
        assertEquals(20 + 40, b.get(2).y());
    }

    @Test
    void rightOfAShortChatTheColumnStillFitsAndStartsHighEnough() {
        List<Bounds> b = ChatTabLayout.layout(ChatTabsPosition.RIGHT, List.of(36, 36, 36, 36, 36, 36), GUI_HEIGHT, CHAT_WIDTH, 20);
        // six buttons: 6 * 18 + 5 * 2 = 118 high; the bottom edge stays at 200
        assertEquals(200 - 118, b.get(0).y());
        assertEquals(200 - 118 + 5 * 20, b.get(5).y());
    }

    @Test
    void aButtonIsAtLeastAsWideAsTheMinimumAndHoldsItsText() {
        assertEquals(ChatTabLayout.MIN_TAB_WIDTH, ChatTabLayout.buttonWidth(6));
        assertEquals(60 + ChatTabLayout.TAB_PADDING, ChatTabLayout.buttonWidth(60));
        assertTrue(ChatTabLayout.buttonWidth(0) >= ChatTabLayout.MIN_TAB_WIDTH);
    }

    @Test
    void noButtonsMeansNoBounds() {
        assertTrue(ChatTabLayout.layout(ChatTabsPosition.ABOVE, List.of(), GUI_HEIGHT, CHAT_WIDTH, CHAT_HEIGHT).isEmpty());
    }
}
