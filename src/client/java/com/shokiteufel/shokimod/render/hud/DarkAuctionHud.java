package com.shokiteufel.shokimod.render.hud;

import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.data.ModConfig.ReminderCategory;
import com.shokiteufel.shokimod.handler.DarkAuctionReminder;

import net.minecraft.client.Minecraft;

import java.util.Locale;

/**
 * The timer panel for the Dark Auction: how long it still takes, as minutes and seconds.
 *
 * The time comes from {@link DarkAuctionReminder#millisUntilOpening}, that is from the clock alone. The panel is
 * either always there or only in the last seconds before the opening - then it is gone most of the time
 * and does not get in the way. After the opening it counts down the next hour (or is, in the mode "only shortly
 * before", gone again).
 */
public final class DarkAuctionHud {

    private static final int LABEL_COLOUR = HudColours.GOLD;
    /** From here on the number turns yellow, from ten seconds red */
    private static final long WARN_MILLIS = 60_000L;
    private static final long URGENT_MILLIS = 10_000L;

    private DarkAuctionHud() {
    }

    private static ReminderCategory cfg() {
        return ModConfig.INSTANCE.chat.reminder;
    }

    /** Should the panel be drawn now? */
    public static boolean shownNow() {
        boolean editor = Minecraft.getInstance().gui.screen() instanceof com.shokiteufel.shokimod.gui.HudEditorScreen;
        return shownAt(System.currentTimeMillis(), editor);
    }

    /**
     * The same question for a given time. In the HUD editor it is always there, otherwise it could never be positioned in the
     * mode "only shortly before".
     */
    public static boolean shownAt(long now, boolean editorOpen) {
        ReminderCategory c = cfg();
        if (!c.darkAuctionHud) return false;
        if (!c.darkAuctionHudOnlyLast || editorOpen) return true;
        return DarkAuctionReminder.millisUntilOpening(now) <= seconds() * 1000L;
    }

    /** The set seconds, clamped to 10 to 60 */
    private static int seconds() {
        return Math.max(10, Math.min(60, cfg().darkAuctionHudSeconds));
    }

    /** "5:07" - rounded up, so that the display only shows 0:00 once it is really time */
    public static String countdown(long millis) {
        long s = Math.max(0L, (millis + 999L) / 1000L);
        return String.format(Locale.ROOT, "%d:%02d", s / 60L, s % 60L);
    }

    public static HudPanel build() {
        return build(System.currentTimeMillis());
    }

    public static HudPanel build(long now) {
        long left = DarkAuctionReminder.millisUntilOpening(now);
        int colour = left <= URGENT_MILLIS ? HudColours.RED : left <= WARN_MILLIS ? HudColours.YELLOW : HudColours.WHITE;
        HudPanel panel = new HudPanel();
        panel.pair("Dark Auction", countdown(left), LABEL_COLOUR, colour);
        return panel;
    }
}
