package com.shokiteufel.shokimod.render.hud;

import com.shokiteufel.shokimod.mixin.AbstractContainerScreenAccessor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;

/**
 * Keeps the panels off an open window with slots (the user's request, 16.12.: "that should not happen in general, please adjust it for all HUDs").
 *
 * <p>A panel that reaches onto the window gets as much smaller as it has to, inside the place it has anyway: so it cannot run into another panel. If less than half its size would
 * be left, it moves beside the window; if there is no room either, it is not shown until the window is closed.
 */
public final class WindowRoom {

    /** Place and size of a panel on the screen */
    public record Spot(float x, float y, float scale) {
    }

    /** A window on the screen: left, top, right and bottom edge */
    public record Window(int left, int top, int right, int bottom) {
    }

    private static final int GAP = 3;
    /** Smaller than this part of the chosen size nobody can read it */
    private static final float SMALLEST = 0.5f;

    private WindowRoom() {
    }

    /** The open window with slots, null without one */
    public static Window open() {
        if (!(Minecraft.getInstance().gui.screen() instanceof AbstractContainerScreen<?> screen)) return null;
        AbstractContainerScreenAccessor window = (AbstractContainerScreenAccessor) screen;
        int left = window.shokimod$leftPos(), top = window.shokimod$topPos();
        return new Window(left, top, left + window.shokimod$imageWidth(), top + window.shokimod$imageHeight());
    }

    /**
     * Pure: where a panel goes while the window is open.
     *
     * @param wide the width of the panel at size 1, high its height
     * @return the place, unchanged if the panel does not touch the window; null if there is none
     */
    public static Spot fit(Spot own, float wide, float high, Window window, int screenWidth) {
        float w = wide * own.scale, h = high * own.scale, right = own.x + w, bottom = own.y + h;
        if (w <= 0 || h <= 0) return own;
        // One pixel does not count: panels that sit right beside the window are rounded
        if (own.x >= window.right - 1 || right <= window.left + 1 || own.y >= window.bottom - 1 || bottom <= window.top + 1) return own;

        float beforeLeft = (window.left - GAP - own.x) / w, behindRight = (right - window.right - GAP) / w;
        float above = (window.top - GAP - own.y) / h, below = (bottom - window.bottom - GAP) / h;
        float best = Math.max(Math.max(beforeLeft, behindRight), Math.max(above, below));
        if (best >= SMALLEST) {
            float x = best == behindRight ? right - w * best : own.x;
            float y = best == below && best != behindRight && best != beforeLeft && best != above ? bottom - h * best : own.y;
            return new Spot(x, y, own.scale * best);
        }
        // Beside the window, on the side the panel is nearer to, otherwise on the other one
        boolean leftFirst = own.x + right <= window.left + window.right;
        Spot first = beside(own, w, window, screenWidth, leftFirst);
        return first != null ? first : beside(own, w, window, screenWidth, !leftFirst);
    }

    private static Spot beside(Spot own, float w, Window window, int screenWidth, boolean left) {
        float room = left ? window.left - GAP : screenWidth - window.right - GAP;
        float part = Math.min(1, room / w);
        if (part < SMALLEST) return null;
        return new Spot(left ? window.left - GAP - w * part : window.right + GAP, own.y, own.scale * part);
    }
}
