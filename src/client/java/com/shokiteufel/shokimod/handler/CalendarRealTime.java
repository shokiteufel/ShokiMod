package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.data.FeatureGate;
import com.shokiteufel.shokimod.data.GameState;
import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.util.CalendarDates;

import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

import java.time.ZoneId;
import java.util.List;

/**
 * Calendar real time: in the "Calendar and Events" window, below the line "Starts in: 1d 14h 58m 9s", grey text shows when the event starts in real time ("Wed Dec 2 2026 07:55").
 *
 * <p>Request from the user (1.12.): "the SkyBlock Calendar always says Event starts in xh ... SH additionally showed underneath when it starts in real life; can you copy that". However, the
 * line does not exist in SkyHanni but in Skyblocker ({@code DateCalculatorTooltip}, "Date Calculator"); see CREDITS.md. The calculation is in {@link CalendarDates}.
 *
 * <p>A feature of its own, not one of the 26.3 transition ({@link FeatureGate#calendarRealTime()}), off by default. Needs no location, only "in SkyBlock". The line is only added to the
 * description of an item in the calendar window; the description itself stays as it is.
 */
public final class CalendarRealTime {

    private static final CalendarDates.Baselines BASELINES = new CalendarDates.Baselines();

    private CalendarRealTime() {
    }

    public static void register() {
        ItemTooltipCallback.EVENT.register((stack, context, flag, lines) -> onTooltip(stack, lines));
    }

    private static void onTooltip(ItemStack stack, List<Component> lines) {
        if (lines == null || stack == null || stack.isEmpty() || lines.size() < 2 || !FeatureGate.calendarRealTime() || !GameState.Server.isSkyblock()) return;
        if (!(Minecraft.getInstance().gui.screen() instanceof AbstractContainerScreen<?> screen) || !CalendarDates.isCalendarTitle(screen.getTitle().getString())) return;
        try {
            // One key per item: two events with the same name do not get in each other's way
            String key = lines.get(0).getString() + "#" + System.identityHashCode(stack);
            long now = System.currentTimeMillis();
            boolean hour24 = ModConfig.INSTANCE.inventory.calendarRealTime.hour24;
            for (int i = 1; i < lines.size(); i++) {
                String text = lines.get(i).getString();
                long seconds = CalendarDates.secondsUntil(text);
                if (seconds < 0) continue;
                long base = BASELINES.baseFor(screen, key, text, now);
                String date = CalendarDates.format(CalendarDates.startMillis(base, seconds), hour24, ZoneId.systemDefault());
                // Directly below the "Starts in:" line, grey and italic as in Skyblocker
                lines.add(i + 1, Component.literal(date).withStyle(ChatFormatting.ITALIC, ChatFormatting.DARK_GRAY));
                return;
            }
        } catch (RuntimeException e) {
            // A description must never go missing because of this line (for example a list that cannot be modified)
        }
    }
}
