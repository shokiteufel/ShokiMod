package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.data.ModConfig.GardenVisitorsCategory;
import com.shokiteufel.shokimod.scanner.GardenVisitors;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

/**
 * The reminder when the visitors in the Garden are queuing up.
 *
 * If the queue is full, no further visitor comes until one has been served - every minute
 * after that is wasted. When to warn, and why only in the Garden and when leaving it, is described in
 * {@link GardenReminder}; here is what concerns only the visitors.
 */
public final class VisitorReminder extends GardenReminder {

    private static final VisitorReminder INSTANCE = new VisitorReminder();

    private VisitorReminder() {
    }

    private static GardenVisitorsCategory cfg() {
        return ModConfig.INSTANCE.garden.visitors;
    }

    public static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(INSTANCE::tick);
    }

    public static void reset() {
        INSTANCE.clear();
    }

    /** Button in the settings: the lines with an example */
    public static void test() {
        Minecraft client = Minecraft.getInstance();
        if (client.player == null) return;
        client.player.sendSystemMessage(INSTANCE.message(GardenVisitors.capacity(), false));
        client.player.sendSystemMessage(INSTANCE.awayMessage(AWAY_MINUTES, 3, GardenVisitors.capacity()));
        INSTANCE.sound(client);
    }

    @Override
    String tag() {
        return "[Visitors]";
    }

    @Override
    boolean isOn() {
        return cfg().alert;
    }

    @Override
    boolean available() {
        return GardenVisitors.available();
    }

    @Override
    int count() {
        return GardenVisitors.count();
    }

    /** The number of places in the queue. Without unlocked visitors there is nothing that could become full */
    @Override
    int total() {
        return GardenVisitors.notUnlocked() ? 0 : GardenVisitors.capacity();
    }

    /**
     * "Queue Full!" always counts: then it is full, even if "Warn at" is set higher. This also applies to a
     * number above the size of the queue: there is no more than full, so the full one is enough then.
     */
    @Override
    boolean reached() {
        if (GardenVisitors.notUnlocked()) return false;
        int needed = Math.max(1, Math.min(cfg().warnAt, GardenVisitors.capacity()));
        return GardenVisitors.queueFull() || GardenVisitors.count() >= needed;
    }

    @Override
    boolean awayOn() {
        return cfg().alertOutside;
    }

    @Override
    long repeatMillis() {
        return Math.max(0, cfg().repeatMinutes) * 60_000L;
    }

    @Override
    boolean soundOn() {
        return cfg().sound;
    }

    @Override
    String soundFile() {
        return cfg().soundFile;
    }

    @Override
    String command() {
        return cfg().command;
    }

    @Override
    boolean waitingForWidget() {
        return GardenVisitors.waitingForWidget();
    }

    @Override
    void hintIfMissing() {
        GardenVisitors.hintIfMissing();
    }

    @Override
    String widgetHint() {
        return "The visitor warning needs Hypixel's Visitors widget. "
                + "Switch it on here in the garden - the tab list settings only offer it here.";
    }

    @Override
    void resetScanner() {
        GardenVisitors.reset();
    }

    /** The line: how many are waiting, and a button to travel there */
    @Override
    Component message(int count, boolean afterLeaving) {
        StringBuilder hover = new StringBuilder("Visitors waiting: ").append(count)
                .append(" of ").append(GardenVisitors.capacity());
        if (afterLeaving && lastSeenAt > 0) hover.append(readAt());

        String text = afterLeaving
                ? "You left the garden with " + count + (count == 1 ? " visitor waiting" : " visitors waiting")
                : (count == 1 ? "1 visitor is waiting" : count + " visitors are waiting");

        return line(text, hover.toString());
    }

    /** The line after the deadline: the queue is presumably full */
    @Override
    Component awayMessage(long minutes, int count, int total) {
        String hover = "When you left: " + count + " of " + total + " visitors waiting"
                + "\nThe garden does not report while you are away - go and look";
        String text = "You left the garden " + minutes + (minutes == 1 ? " minute" : " minutes")
                + " ago - the visitors are probably queued up by now";

        return line(text, hover);
    }
}
