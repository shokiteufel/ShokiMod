package com.shokiteufel.shokimod.render.hud;

import com.shokiteufel.shokimod.gui.ShardProfitScreen;
import com.shokiteufel.shokimod.scanner.ShardStock;
import com.shokiteufel.shokimod.util.ShardProfitData;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * What stands above the Hunting Box when you look into it.
 *
 * Two pieces of information and one button. The information answers the question you ask
 * yourself exactly here - "do I have everything already?" -, and the button leads back to the list,
 * without the detour via the chat.
 *
 * <p>Only what is in the window is read: a page that nobody has opened
 * is not seen by the mod. Flipping through automatically would be the more convenient solution
 * and is out of the question - sending clicks into menus that nobody has triggered
 * counts as a macro on Hypixel. So instead the display says openly what is still
 * missing.
 */
public final class HuntingBoxOverlay {

    /** Where the panel sits: above the window, in the middle */
    private static final int WIDTH = 260;
    private static final int HEIGHT = 34;
    private static final int BUTTON_WIDTH = 74;
    private static final int BUTTON_HEIGHT = 14;

    private HuntingBoxOverlay() {
    }

    /** The two text lines, calculated for one state of the stock - new only when the stock changes, not in every frame */
    private static int textStand = -1;
    private static int erkanntGemerkt;
    private static int sortenGemerkt;
    private static String zeileGemerkt = "";
    private static String seitenGemerkt = "";
    private static boolean seitenUnvollstaendig;
    private static int fusionenBreite;
    private static Font textSchrift;

    private static void textePruefen(Font font) {
        // The fusion data belongs to the state too: if it arrives later than the stock, the number of recognised types changes
        int stand = ShardStock.stand() * 31 + ShardProfitData.combinations();
        if (stand == textStand && font == textSchrift) return;
        textStand = stand;
        textSchrift = font;
        erkanntGemerkt = ShardProfitData.matched(ShardStock.counts());
        sortenGemerkt = ShardStock.kinds();
        zeileGemerkt = sortenGemerkt == 0
                ? "No shards read yet"
                : erkanntGemerkt + " of " + sortenGemerkt + " shards recognised";
        String note = ShardStock.pageNote();
        seitenUnvollstaendig = ShardStock.incomplete();
        seitenGemerkt = note.isEmpty() ? "" : note + (seitenUnvollstaendig ? " - page on!" : " - all read");
        fusionenBreite = font.width("Fusions");
    }

    /** Only visible while the box is being read */
    public static boolean shown() {
        return ShardStock.inBox();
    }

    private static int left() {
        return (Minecraft.getInstance().getWindow().getGuiScaledWidth() - WIDTH) / 2;
    }

    private static int top() {
        return 4;
    }

    private static int buttonLeft() {
        return left() + WIDTH - BUTTON_WIDTH - 6;
    }

    private static int buttonTop() {
        return top() + HEIGHT - BUTTON_HEIGHT - 5;
    }

    public static void draw(GuiGraphicsExtractor graphics) {
        if (!shown()) return;
        Minecraft client = Minecraft.getInstance();
        Font font = client.font;
        int left = left();
        int top = top();

        graphics.fill(left, top, left + WIDTH, top + HEIGHT, 0xD0101010);
        graphics.fill(left, top, left + WIDTH, top + 1, 0xFF55FF55);

        textePruefen(font);
        int erkannt = erkanntGemerkt;
        int sorten = sortenGemerkt;
        graphics.text(font, zeileGemerkt, left + 6, top + 6,
                erkannt == 0 && sorten > 0 ? 0xFFFF5555 : 0xFF55FF55, false);

        // What is still missing. The box states its number of pages in its own title, so
        // this can be said exactly instead of just guessed
        if (!seitenGemerkt.isEmpty()) {
            graphics.text(font, seitenGemerkt,
                    left + 6, top + 19,
                    seitenUnvollstaendig ? 0xFFFFAA00 : 0xFF55FF55, false);
        } else if (sorten > 0) {
            graphics.text(font, "page on to read the rest", left + 6, top + 19, 0xFFAAAAAA, false);
        }

        boolean drauf = overButton(mouseX(), mouseY());
        int bl = buttonLeft();
        int bt = buttonTop();
        graphics.fill(bl, bt, bl + BUTTON_WIDTH, bt + BUTTON_HEIGHT, drauf ? 0xFF3C6E3C : 0xFF2A2A2A);
        graphics.fill(bl, bt, bl + BUTTON_WIDTH, bt + 1, 0xFF55FF55);
        graphics.text(font, "Fusions", bl + (BUTTON_WIDTH - fusionenBreite) / 2, bt + 3,
                0xFFFFFFFF, false);
    }

    private static double mouseX() {
        Minecraft client = Minecraft.getInstance();
        return client.mouseHandler.xpos() * client.getWindow().getGuiScaledWidth()
                / Math.max(1, client.getWindow().getScreenWidth());
    }

    private static double mouseY() {
        Minecraft client = Minecraft.getInstance();
        return client.mouseHandler.ypos() * client.getWindow().getGuiScaledHeight()
                / Math.max(1, client.getWindow().getScreenHeight());
    }

    private static boolean overButton(double x, double y) {
        int bl = buttonLeft();
        int bt = buttonTop();
        return x >= bl && x <= bl + BUTTON_WIDTH && y >= bt && y <= bt + BUTTON_HEIGHT;
    }

    /**
     * A click on the button leads back to the list.
     *
     * @return true if the click was consumed here - then the window underneath must not
     *         get it again, otherwise a shard moves on the side
     */
    public static boolean handleClick(double mouseX, double mouseY) {
        if (!shown() || !overButton(mouseX, mouseY)) return false;
        Minecraft client = Minecraft.getInstance();
        client.setScreenAndShow(new ShardProfitScreen(null));
        return true;
    }
}
