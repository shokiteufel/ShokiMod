package com.shokiteufel.shokimod.chat;

import com.shokiteufel.shokimod.data.ModConfig.ChatTabsPosition;

import java.util.ArrayList;
import java.util.List;

/**
 * Wo die Knoepfe der Reiter stehen (Chat > Chat Tabs): ueber dem Chat, darunter oder rechts daneben.
 *
 * <p>Herkunft: Skysofts {@code ChatTabs.layout} (am Klon gelesen): Der Chat sitzt vierzig Punkte ueber dem unteren Rand ({@link #CHAT_BOTTOM_MARGIN}) und vier Punkte vom linken
 * ({@link #CHAT_LEFT}); der Knopf ist 18 Punkte hoch, zwischen zwei Knoepfen zwei Punkte. Anders als dort zaehlt hier die Groesse des Chats mit seiner Skalierung (Option "Chat Text Size"
 * kann ihn kleiner oder groesser machen), damit die Leiste dicht am Chat sitzt.
 *
 * <p>Rein: Alles kommt als Zahl.
 */
public final class ChatTabLayout {

    public static final int CHAT_LEFT = 4;
    public static final int CHAT_BOTTOM_MARGIN = 40;
    public static final int TAB_HEIGHT = 18;
    public static final int TAB_GAP = 2;
    public static final int TAB_PADDING = 12;
    public static final int MIN_TAB_WIDTH = 36;

    /** Lage und Groesse eines Knopfes in Bildpunkten */
    public record Bounds(int x, int y, int width, int height) {
    }

    private ChatTabLayout() {
    }

    /** Rein: Wie breit ist der Knopf zu einem Text von {@code textWidth} Punkten? */
    public static int buttonWidth(int textWidth) {
        return Math.max(textWidth + TAB_PADDING, MIN_TAB_WIDTH);
    }

    /**
     * Rein: Die Lage der Knoepfe, einer je Breite in {@code widths}, in dieser Reihenfolge.
     *
     * @param position   ueber dem Chat, darunter oder rechts daneben
     * @param widths     die Breiten der Knoepfe
     * @param guiHeight  die Hoehe des Bildschirms (in Punkten der Oberflaeche)
     * @param chatWidth  die Breite des Chats mit Skalierung
     * @param chatHeight die Hoehe des Chats mit Skalierung (der geoeffneten Fassung)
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
