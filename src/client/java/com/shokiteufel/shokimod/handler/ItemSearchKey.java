package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.data.FeatureGate;
import com.shokiteufel.shokimod.data.GameState;
import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.mixin.AbstractContainerScreenAccessor;
import com.shokiteufel.shokimod.util.SkyBlockItems;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/**
 * Inventory > Item search: Die Taste, die fuer den Gegenstand unter dem Zeiger die Suche im Basar oder im Auktionshaus oeffnet ({@link ItemSearch}).
 *
 * <p>Wunsch des Users (28.11.): "eine BZ/AH-Suche verbunden mit einem Hotkey - auf dem Item, ueber das man gerade hovert, soll die BZ- oder AH-Suche davon aufgehen". Gelten soll
 * sie in jedem Fenster mit Plaetzen (eigenes Inventar, Kisten, Basar, Auktionshaus, Rezept-Fenster ...), fuer jeden Platz, auf dem etwas liegt - der Zeiger-Platz kommt aus dem
 * Fenster selbst ({@code AbstractContainerScreenAccessor#shokimod$hoveredSlot}), wie bei der Taste "Copy underbid key" ({@link AuctionUnderbid}). Gefragt wird in jedem Tick; eine
 * Suche geht erst los, wenn die Taste von oben nach unten wechselt (einmal je Druck, nicht solange man sie haelt). Ohne gewaehlte Taste ({@link FeatureGate#itemSearch}) kostet der Tick
 * eine Abfrage.
 */
public final class ItemSearchKey {

    private static boolean keyWasDown = false;

    private ItemSearchKey() {
    }

    public static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(ItemSearchKey::tick);
    }

    /** Rein: Hat jemand die Taste gerade erst gedrueckt? Nur der Wechsel von oben nach unten zaehlt, nicht das Halten */
    static boolean pressed(boolean down, boolean wasDown) {
        return down && !wasDown;
    }

    private static void tick(Minecraft client) {
        if (!FeatureGate.itemSearch() || client.player == null || !GameState.Server.isSkyblock()
                || !(client.gui.screen() instanceof AbstractContainerScreen<?> screen)) {
            keyWasDown = false;
            return;
        }
        boolean down = ShortcutHandler.isDown(ModConfig.INSTANCE.inventory.bazaarAuction.itemSearch.searchKey);
        boolean press = pressed(down, keyWasDown);
        keyWasDown = down;
        if (!press) return;

        Slot slot = ((AbstractContainerScreenAccessor) screen).shokimod$hoveredSlot();
        if (slot == null) return;
        ItemStack stack = slot.getItem();
        if (stack.isEmpty()) return;
        ItemSearch.start(SkyBlockItems.idOf(stack), stack.getHoverName().getString());
    }
}
