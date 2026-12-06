package com.shokiteufel.shokimod.chat;

import com.shokiteufel.shokimod.chat.ChatTabLayout.Bounds;
import com.shokiteufel.shokimod.data.ModConfig.ChatTabsPosition;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Chat Tabs: wo die Knoepfe stehen (Zahlen von Skysoft: 40 vom unteren Rand, 4 vom linken, 18 hoch, 2 Abstand) */
class ChatTabLayoutTest {

    private static final int GUI_HEIGHT = 240;
    private static final int CHAT_WIDTH = 320;
    private static final int CHAT_HEIGHT = 180;

    @Test
    void aboveTheChatTheButtonsSitInARowOverItsTopEdge() {
        List<Bounds> b = ChatTabLayout.layout(ChatTabsPosition.ABOVE, List.of(36, 50, 40), GUI_HEIGHT, CHAT_WIDTH, CHAT_HEIGHT);
        // Unterkante des Chats: 240 - 40 = 200; Oberkante 20; der Knopf (18) und der Abstand (2) darueber: y = 0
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
        // 540 - 40 = 500 Unterkante; Chat 100 hoch: Oberkante 400; Knopf und Abstand: 400 - 18 - 2 = 380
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
        // untereinander, 18 hoch und 2 Abstand, von der Oberkante des Chats (20) an
        assertEquals(20, b.get(0).y());
        assertEquals(20 + 20, b.get(1).y());
        assertEquals(20 + 40, b.get(2).y());
    }

    @Test
    void rightOfAShortChatTheColumnStillFitsAndStartsHighEnough() {
        List<Bounds> b = ChatTabLayout.layout(ChatTabsPosition.RIGHT, List.of(36, 36, 36, 36, 36, 36), GUI_HEIGHT, CHAT_WIDTH, 20);
        // sechs Knoepfe: 6 * 18 + 5 * 2 = 118 hoch; die Unterkante bleibt bei 200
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
