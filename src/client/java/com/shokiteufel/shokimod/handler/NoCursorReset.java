package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.data.ModConfig;

import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;

/**
 * Leaves the mouse pointer where it is when a chest window closes and another one opens right away - after Odin's "No Cursor Reset".
 *
 * Origin: Odin (BSD-3-Clause, Odtheking), {@code features/impl/skyblock/NoCursorReset.kt} and {@code MouseHandlerMixin}. The
 * game puts the pointer in the middle every time a window opens; on servers like Hypixel, however, a menu often closes
 * and another one opens in the same breath, and the pointer jumps away every time. The same rule as in Odin: if a
 * chest window ({@link ContainerScreen}) opens less than the configured time after the last window closed,
 * the pointer goes back to the position where it was on closing.
 *
 * Unlike in Odin: the time is not updated every tick but taken in the mixin on closing (this is more accurate, and
 * a window that was open for only one tick still counts); the pointer is set via GLFW, because {@code InputConstants.releaseMouse}
 * does not exist in every version; and which window opens is learned by this handler from the Fabric event - access to the
 * current window is named differently per version, the event is not.
 *
 * Costs nothing as long as the feature is off: a switch in the mixin, nothing more is read.
 */
public final class NoCursorReset {

    /** Implemented by the mixin in {@code MouseHandler}: sets the pointer (and what the game knows about it) to a position */
    public interface Restorer {
        void shokimod$restoreCursor(double x, double y);
    }

    private static double beforeX;
    private static double beforeY;
    private static long closedAt = 0L;
    private static boolean pending = false;

    private NoCursorReset() {
    }

    public static void register() {
        ScreenEvents.AFTER_INIT.register((client, screen, scaledWidth, scaledHeight) -> onScreenInit(client, screen));
    }

    /** From the mixin: the mouse is about to be grabbed, a window is closing. Remembers position and time */
    public static void onGrab(double x, double y) {
        beforeX = x;
        beforeY = y;
        closedAt = System.currentTimeMillis();
        pending = false;
    }

    /** From the mixin: the mouse was released, a window is opening. Whether the pointer should go back is decided when the window is built */
    public static void onRelease() {
        ModConfig.OdinCategory cfg = ModConfig.INSTANCE.odin;
        pending = cfg.noCursorReset && System.currentTimeMillis() - closedAt < cfg.noCursorResetTimeout;
    }

    private static void onScreenInit(Minecraft client, Screen screen) {
        if (!pending) return;
        pending = false;
        if (!(screen instanceof ContainerScreen)) return;
        if (client.mouseHandler instanceof Restorer restorer) restorer.shokimod$restoreCursor(beforeX, beforeY);
    }
}
