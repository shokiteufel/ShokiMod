package com.shokiteufel.shokimod.render;

import com.shokiteufel.shokimod.handler.HotbarCooldown;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

import java.util.List;

/**
 * The cooldown numbers (Misc > Hotbar cooldowns) on the slots of the hotbar, see {@link HotbarCooldown}.
 *
 * Nothing is calculated in the frame: the tick builds texts, colors and widths ({@link HotbarCooldown#shown()}), the frame reads them and draws.
 *
 * The slots are where the game draws them: the bar is 182 wide and sits centered, the item of slot {@code i} is at
 * {@code Breite / 2 - 90 + i * 20 + 2} and 19 above the bottom edge, 16 by 16 in size. The number is centered on it. If an item has two
 * counters (two abilities), they are stacked, smaller.
 */
public final class HotbarCooldownHud {

    private static final int YELLOW = 0xFFFFFF55;
    private static final int RED = 0xFFFF5555;

    private HotbarCooldownHud() {
    }

    /** Misc > Ragnarock cast timer: twice the size of the game's text, under the crosshair */
    private static void cast(GuiGraphicsExtractor graphics) {
        if (!com.shokiteufel.shokimod.data.FeatureGate.ragnarockCast()) return;
        com.shokiteufel.shokimod.handler.RagnarockCast.Shown shown = com.shokiteufel.shokimod.handler.RagnarockCast.shown(System.currentTimeMillis());
        Minecraft client = Minecraft.getInstance();
        if (shown == null || client.gui.screen() != null) return;
        graphics.pose().pushMatrix();
        graphics.pose().translate(graphics.guiWidth() / 2f, graphics.guiHeight() / 2f + 14);
        graphics.pose().scale(2f, 2f);
        graphics.text(client.font, shown.text(), -client.font.width(shown.text()) / 2, 0, shown.cancelled() ? 0xFFFF5555 : YELLOW, true);
        graphics.pose().popMatrix();
    }

    /** One call per frame: without a running counter the list is empty and it stays at one look at it */
    public static void render(GuiGraphicsExtractor graphics) {
        cast(graphics);
        List<HotbarCooldown.Shown> list = HotbarCooldown.shown();
        if (list.isEmpty()) return;
        Minecraft client = Minecraft.getInstance();
        // With a window open the bar lies behind it
        if (client.gui.screen() != null) return;
        int left = graphics.guiWidth() / 2 - 90 + 2;
        int top = graphics.guiHeight() - 19;
        for (HotbarCooldown.Shown s : list) draw(graphics, client.font, s.rows(), left + s.slot() * 20, top);
    }

    private static void draw(GuiGraphicsExtractor graphics, Font font, List<HotbarCooldown.Row> rows, int x, int y) {
        float scale = rows.size() == 1 ? 1.0f : 0.7f;
        float block = rows.size() * font.lineHeight * scale;
        for (int i = 0; i < rows.size(); i++) {
            HotbarCooldown.Row row = rows.get(i);
            // A long number ("120") stays on the slot: narrower, instead of sticking out over the neighbors
            float s = row.width() * scale > 16f ? 16f / row.width() : scale;
            graphics.pose().pushMatrix();
            graphics.pose().translate(x + 8f, y + 8f - block / 2f + i * font.lineHeight * scale);
            graphics.pose().scale(s, s);
            graphics.text(font, row.text(), -row.width() / 2, 0, row.red() ? RED : YELLOW, true);
            graphics.pose().popMatrix();
        }
    }
}
