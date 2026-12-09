package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.util.TextCodes;
import com.shokiteufel.shokimod.ShokiMod;
import com.shokiteufel.shokimod.data.FeatureGate;
import com.shokiteufel.shokimod.data.GameState;
import com.shokiteufel.shokimod.util.BazaarIconRules;
import com.shokiteufel.shokimod.util.BazaarIconRules.Info;
import com.shokiteufel.shokimod.util.BazaarIconRules.Kind;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/**
 * Inventory > Bazaar > Custom icons: Im Fenster des Basars bekommen einzelne Knöpfe ein Bild, das man auf einen Blick erkennt (Wunsch des Users, 5.12.): "Create Buy Order" und "Create
 * Sell Offer" jedes Produkts sind ein Zettel mit "Buy" und ein Zettel mit "Sell" statt der zwei Karten, und die Karte links von der Fackel in der unteren Reihe ist eine Uhr statt
 * einer Karte (für die Historie). Welcher Platz gemeint ist, sagen die Regeln in {@link BazaarIconRules}.
 *
 * <p><b>Es ändert nur, was man sieht.</b> Der Gegenstand im Platz bleibt der echte: Beschreibung (Tooltip) und Klick sind die des Knopfes, der Server merkt nichts. Gezeichnet wird in
 * zwei Schritten: Der Einsprung {@link com.shokiteufel.shokimod.mixin.BazaarIconsMixin} tauscht beim Zeichnen des Platzes den Gegenstand gegen ein Papier oder eine Uhr ({@link
 * #replace}, am Gegenstand selbst erkannt - dieselbe Instanz wie im Platz); danach schreibt {@link #onSlotDrawn} "Buy" oder "Sell" auf das Papier.
 *
 * <p>Gelesen wird in jedem Tick, solange ein Fenster des Basars offen ist (Hypixel füllt die Plätze erst nach dem Öffnen). Zeichen, Breiten und Papier stehen fertig in Feldern: Im
 * Zeichenaufruf wird nichts gebaut und nichts gemessen. Die Namen der Karten eines Fensters stehen einmal je Änderung im Log ({@code [BazaarIcons]}) - so steht dort auch, wie die
 * Karte neben der Fackel wirklich heißt.
 *
 * <p>Teil des Ordners Bazaar (Inventory > Bazaar / Auction House) und damit eine Funktion der 26.3-Umstellung: ruht mit dem 26.3-Schalter aus; von Haus aus aus.
 */
public final class BazaarCustomIcons {

    private static final int BUY_COLOUR = 0xFF1B7F1B;
    private static final int SELL_COLOUR = 0xFFB01818;
    private static final float LABEL_SCALE = 0.6f;
    private static final Component BUY_LABEL = Component.literal("Buy").withStyle(ChatFormatting.BOLD);
    private static final Component SELL_LABEL = Component.literal("Sell").withStyle(ChatFormatting.BOLD);

    /** Der Gegenstand im Platz (dieselbe Instanz) -> Bild. Im Tick neu gebaut, im Zeichnen nur gelesen */
    private static volatile Map<ItemStack, Kind> byStack = new IdentityHashMap<>();
    /** Nummer des Platzes -> Bild; null wo nichts ersetzt wird */
    private static volatile Kind[] bySlot = new Kind[0];
    private static ItemStack paper;
    private static ItemStack clock;
    /** Die Breite der Zeichen bei {@link #LABEL_SCALE}: im Tick gemessen (die Schrift ändert sich nicht), im Zeichnen nur gelesen */
    private static volatile float buyWidth;
    private static volatile float sellWidth;
    private static String lastLog = "";

    private BazaarCustomIcons() {
    }

    public static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(BazaarCustomIcons::tick);
    }

    private static void clear() {
        if (!byStack.isEmpty()) byStack = new IdentityHashMap<>();
        if (bySlot.length != 0) bySlot = new Kind[0];
        lastLog = "";
    }

    // ------------------------------------------------------------------ Lesen

    private static void tick(Minecraft client) {
        if (!FeatureGate.bazaarCustomIcons() || client.player == null || !GameState.Server.isSkyblock()
                || !(client.gui.screen() instanceof AbstractContainerScreen<?> screen)
                || !BazaarIconRules.isBazaarTitle(screen.getTitle().getString())) {
            clear();
            return;
        }
        if (buyWidth == 0f) {
            Font font = client.font;
            buyWidth = font.width(BUY_LABEL) * LABEL_SCALE;
            sellWidth = font.width(SELL_LABEL) * LABEL_SCALE;
        }
        List<Slot> slots = screen.getMenu().slots;
        List<Info> infos = new ArrayList<>(slots.size());
        int highest = -1;
        for (Slot slot : slots) {
            if (slot.container instanceof Inventory) continue;
            highest = Math.max(highest, slot.index);
            ItemStack stack = slot.getItem();
            if (stack.isEmpty()) continue;
            boolean map = stack.is(Items.FILLED_MAP) || stack.is(Items.MAP);
            boolean torch = stack.is(Items.TORCH) || stack.is(Items.REDSTONE_TORCH);
            infos.add(new Info(slot.index, map, torch, stack.getHoverName().getString()));
        }
        Map<Integer, Kind> found = BazaarIconRules.kinds(infos);
        IdentityHashMap<ItemStack, Kind> stacks = new IdentityHashMap<>();
        Kind[] kinds = new Kind[highest + 1];
        for (Slot slot : slots) {
            if (slot.container instanceof Inventory) continue;
            Kind kind = found.get(slot.index);
            if (kind == null) continue;
            kinds[slot.index] = kind;
            stacks.put(slot.getItem(), kind);
        }
        byStack = stacks;
        bySlot = kinds;
        log(screen.getTitle().getString(), infos, found);
    }

    /**
     * Einmal je Änderung ins Log: wie viele Zettel und welcher Platz die Historie ist - und alle Karten des Fensters mit Nummer und Namen, damit man sieht, wie die Karte neben der
     * Fackel wirklich heißt (höchstens sechs). Ein Fenster, das noch leer ist, wird nicht gemeldet.
     */
    private static void log(String title, List<Info> infos, Map<Integer, Kind> found) {
        if (infos.isEmpty()) return;
        int buy = 0;
        int sell = 0;
        String history = "none";
        for (Map.Entry<Integer, Kind> entry : found.entrySet()) {
            if (entry.getValue() == Kind.BUY) buy++;
            else if (entry.getValue() == Kind.SELL) sell++;
            else if (entry.getValue() == Kind.HISTORY) history = String.valueOf(entry.getKey());
        }
        StringBuilder maps = new StringBuilder();
        int shown = 0;
        for (Info info : infos) {
            if (!info.map() || shown++ >= 6) continue;
            maps.append(info.index()).append("='").append(TextCodes.strip(info.name())).append("' ");
        }
        String summary = "window \"" + TextCodes.strip(title) + "\": buy " + buy + ", sell " + sell + ", history slot " + history + "; maps: " + maps;
        if (!summary.equals(lastLog)) {
            lastLog = summary;
            ShokiMod.LOGGER.info("[BazaarIcons] {}", summary);
        }
    }

    // ------------------------------------------------------------------ Zeichnen

    /**
     * Vom Einsprung beim Zeichnen eines Platzes: der Gegenstand, der gezeichnet wird. Ein Knopf, der ein anderes Bild bekommt, liefert ein Papier (Buy, Sell) oder eine Uhr (Historie);
     * alles andere kommt unverändert zurück. Je Platz ein Blick in eine Tabelle - ohne offenes Fenster des Basars ist sie leer.
     */
    public static ItemStack replace(ItemStack stack) {
        Map<ItemStack, Kind> table = byStack;
        if (table.isEmpty() || stack == null) return stack;
        Kind kind = table.get(stack);
        if (kind == null) return stack;
        if (kind == Kind.HISTORY) {
            if (clock == null) clock = new ItemStack(Items.CLOCK); // frame-ok: einmal beim ersten Treffer, danach liegt es im Feld
            return clock;
        }
        if (paper == null) paper = new ItemStack(Items.PAPER); // frame-ok: einmal beim ersten Treffer, danach liegt es im Feld
        return paper;
    }

    /** Vom Einsprung nach dem Zeichnen eines Platzes: "Buy" (grün) oder "Sell" (rot) mittig auf das Papier */
    public static void onSlotDrawn(GuiGraphicsExtractor graphics, Slot slot) {
        Kind[] kinds = bySlot;
        int index = slot.index;
        if (index < 0 || index >= kinds.length) return;
        Kind kind = kinds[index];
        if ((kind != Kind.BUY && kind != Kind.SELL) || slot.container instanceof Inventory) return;
        // Der Gegenstand im Platz muss noch der sein, der gelesen wurde (ein Bild lang kann er gewechselt haben)
        if (byStack.get(slot.getItem()) != kind) return;
        boolean buy = kind == Kind.BUY;
        float width = buy ? buyWidth : sellWidth;
        graphics.pose().pushMatrix();
        graphics.pose().translate(slot.x + (16f - width) / 2f, slot.y + 8f - 9f * LABEL_SCALE / 2f + 1f);
        graphics.pose().scale(LABEL_SCALE, LABEL_SCALE);
        graphics.text(Minecraft.getInstance().font, buy ? BUY_LABEL : SELL_LABEL, 0, 0, buy ? BUY_COLOUR : SELL_COLOUR, false);
        graphics.pose().popMatrix();
    }
}
