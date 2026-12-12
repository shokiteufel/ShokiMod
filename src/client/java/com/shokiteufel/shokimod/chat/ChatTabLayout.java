package com.shokiteufel.shokimod.chat;

import com.shokiteufel.shokimod.data.ModConfig.ChatTabsPosition;

import java.util.ArrayList;
import java.util.List;

/**
 * Where the buttons of the tabs are (Chat > Chat Tabs): above the chat, below it or to its right.
 *
 * <p>Origin: Skysoft's {@code ChatTabs.layout} (read in the clone): the chat sits forty pixels above the bottom edge ({@link #CHAT_BOTTOM_MARGIN}) and four pixels from the left
 * ({@link #CHAT_LEFT}); the button is 18 pixels high, with two pixels between two buttons. Unlike there, the size of the chat including its scaling counts here (the option "Chat Text Size"
 * can make it smaller or larger), so that the bar sits close to the chat.
 *
 * <p>Pure: everything comes in as a number.
 */
public final class ChatTabLayout {

    public static final int CHAT_LEFT = 4;
    public static final int CHAT_BOTTOM_MARGIN = 40;
    public static final int TAB_HEIGHT = 18;
    public static final int TAB_GAP = 2;
    public static final int TAB_PADDING = 12;
    public static final int MIN_TAB_WIDTH = 36;

    /** Position and size of a button in pixels */
    public record Bounds(int x, int y, int width, int height) {
    }

    private ChatTabLayout() {
    }

    /** Pure: how wide is the button for a text of {@code textWidth} pixels? */
    public static int buttonWidth(int textWidth) {
        return Math.max(textWidth + TAB_PADDING, MIN_TAB_WIDTH);
    }

    /**
     * Pure: the position of the buttons, one per width in {@code widths}, in this order.
     *
     * @param position   above the chat, below it or to its right
     * @param widths     the widths of the buttons
     * @param guiHeight  the height of the screen (in GUI pixels)
     * @param chatWidth  the width of the chat with scaling
     * @param chatHeight the height of the chat with scaling (of the opened version)
     */
    public static List<Bounds> layout(ChatTabsPosition position, List<Integer> widths, int guiHeight, int chatWidth, int chatHeight) {
        List<Bounds> out = new ArrayList<>(widths.size());
        int chatBottom = guiHeight - CHAT_BOTTOM_MARGIN;
        switch (position) {
            case ABOVE, UNDER -> {
                int y = position == ChatTabsPosition.ABOVE ? Math.max(0, chatBottom - chatHeight - TAB_HEIGHT - TAB_GAP) : chatBottom + TAB_GAP;
                int x = CHAT_LEFT;
                for (int width : widths) {
                    out.add(new Bounds(x, y, width, TAB_HEIGHT));
                    x += width + TAB_GAP;
                }
            }
            case RIGHT -> {
                int total = widths.size() * TAB_HEIGHT + Math.max(0, widths.size() - 1) * TAB_GAP;
                int y = Math.max(0, chatBottom - Math.max(chatHeight, total));
                for (int width : widths) {
                    out.add(new Bounds(CHAT_LEFT + chatWidth + TAB_GAP, y, width, TAB_HEIGHT));
                    y += TAB_HEIGHT + TAB_GAP;
                }
            }
        }
        return out;
    }
}
