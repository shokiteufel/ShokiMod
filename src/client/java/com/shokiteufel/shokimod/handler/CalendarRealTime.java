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
 * Calendar real time: im Fenster "Calendar and Events" steht unter der Zeile "Starts in: 1d 14h 58m 9s" in grauer Schrift, wann das Ereignis in echt anfaengt ("Wed Dec 2 2026 07:55").
 *
 * <p>Wunsch des Users (1.12.): "in SkyBlock Calendar steht immer Event starts in xh ... bei SH wurde darunter noch angezeigt, wann in Reallife es startet; kannst du das kopieren". Die
 * Zeile gibt es aber nicht bei SkyHanni, sondern bei Skyblocker ({@code DateCalculatorTooltip}, "Date Calculator"); siehe CREDITS.md. Das Rechnen steht in {@link CalendarDates}.
 *
 * <p>Eigene Funktion, keine der 26.3-Umstellung ({@link FeatureGate#calendarRealTime()}), von Haus aus aus. Braucht keinen Ort, nur "in SkyBlock". Die Zeile kommt nur in der
 * Beschreibung eines Stuecks im Kalender-Fenster dazu; die Beschreibung selbst bleibt, wie sie ist.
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
            // Je Stueck ein Schluessel: zwei Ereignisse gleichen Namens bringen sich nicht durcheinander
            String key = lines.get(0).getString() + "#" + System.identityHashCode(stack);
            long now = System.currentTimeMillis();
            boolean hour24 = ModConfig.INSTANCE.inventory.calendarRealTime.hour24;
            for (int i = 1; i < lines.size(); i++) {
                String text = lines.get(i).getString();
                long seconds = CalendarDates.secondsUntil(text);
                if (seconds < 0) continue;
                long base = BASELINES.baseFor(screen, key, text, now);
                String date = CalendarDates.format(CalendarDates.startMillis(base, seconds), hour24, ZoneId.systemDefault());
                // Direkt unter der Zeile "Starts in:", grau und schraeg wie bei Skyblocker
                lines.add(i + 1, Component.literal(date).withStyle(ChatFormatting.ITALIC, ChatFormatting.DARK_GRAY));
                return;
            }
        } catch (RuntimeException e) {
            // Eine Beschreibung darf nie wegen dieser Zeile fehlen (zum Beispiel eine Liste, die sich nicht aendern laesst)
        }
    }
}
