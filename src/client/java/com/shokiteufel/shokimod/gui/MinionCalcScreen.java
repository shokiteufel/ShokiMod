package com.shokiteufel.shokimod.gui;

import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.minion.MinionCalc;
import com.shokiteufel.shokimod.minion.MinionData;
import com.shokiteufel.shokimod.util.BazaarLive;
import com.shokiteufel.shokimod.util.ItemNames;
import com.shokiteufel.shokimod.util.ItemValue;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * /shoki minioncalculator: every minion with its profit a day, what it costs up to the chosen tier and after how many days it has paid for
 * itself. The sell route and the rest of the choices are kept in the settings file.
 */
public class MinionCalcScreen extends Screen {

    private static final int ROW_HEIGHT = 13;
    private static final int LIST_WIDTH = 480;
    private static final int LIST_TOP = 92;
    /** The Bazaar takes this part of every sale there (without the Bazaar Flipper upgrades) */
    private static final double BAZAAR_TAX = 0.0125;

    /** The choices, saved in the settings file */
    public static final class Choices {
        @com.google.gson.annotations.Expose
        public String sell = "SELL_ORDER";
        @com.google.gson.annotations.Expose
        public boolean buyOrder = false;
        @com.google.gson.annotations.Expose
        public int tier = 11;
        @com.google.gson.annotations.Expose
        public String fuel = "NONE";
        @com.google.gson.annotations.Expose
        public boolean compactor = true;
        @com.google.gson.annotations.Expose
        public int count = 1;
        @com.google.gson.annotations.Expose
        public boolean byPayback = false;
    }

    private final Screen parent;
    private List<MinionCalc.Row> rows = List.of();
    private long calculatedAt;
    private int scroll;

    public MinionCalcScreen(Screen parent) {
        super(Component.literal("Minion calculator"));
        this.parent = parent;
    }

    private static Choices choices() {
        return ModConfig.INSTANCE.minionCalc;
    }

    private static ItemValue.SellMode sellMode() {
        return switch (choices().sell) {
            case "INSTANT_SELL" -> ItemValue.SellMode.INSTANT_SELL;
            case "NPC_SELL" -> ItemValue.SellMode.NPC_SELL;
            default -> ItemValue.SellMode.SELL_ORDER;
        };
    }

    private static MinionCalc.Fuel fuel() {
        for (MinionCalc.Fuel fuel : MinionCalc.Fuel.values()) {
            if (fuel.name().equals(choices().fuel)) return fuel;
        }
        return MinionCalc.Fuel.NONE;
    }

    private static double sellPrice(String item) {
        if (sellMode() == ItemValue.SellMode.NPC_SELL) return ItemNames.npcSellPrice(item);
        double price = ItemValue.unitPrice(List.of(item), sellMode());
        return ItemValue.bazaarPrice(item) != null ? price * (1 - BAZAAR_TAX) : price;
    }

    private static double buyPrice(String item) {
        ItemValue.BazaarPrice bazaar = ItemValue.bazaarPrice(item);
        if (choices().buyOrder && bazaar != null && bazaar.highestBid() > 0) return bazaar.highestBid();
        double instant = ItemValue.instantBuyPrice(item);
        if (instant > 0) return instant;
        Double bin = ItemValue.LOWEST_BIN.get(item);
        return bin != null ? bin : -1;
    }

    private void calculate() {
        Choices c = choices();
        rows = MinionCalc.ranking(MinionData.get().minions, new MinionCalc.Settings(c.tier, fuel(), c.compactor, c.count),
                MinionCalcScreen::sellPrice, MinionCalcScreen::buyPrice, c.byPayback);
        calculatedAt = System.currentTimeMillis();
    }

    /** A choice was changed: save it, calculate anew and label the buttons anew */
    private void changed() {
        ModConfig.INSTANCE.saveNow();
        calculate();
        rebuildWidgets();
    }

    @Override
    protected void init() {
        ItemValue.prefetch();
        Choices c = choices();
        calculate();
        int left = width / 2 - LIST_WIDTH / 2;
        int third = LIST_WIDTH / 3;

        button("Sell: " + sellMode(), left, 36, third - 4, () -> c.sell = switch (sellMode()) {
            case SELL_ORDER -> "INSTANT_SELL";
            case INSTANT_SELL -> "NPC_SELL";
            default -> "SELL_ORDER";
        });
        button("Materials: " + (c.buyOrder ? "Buy Order" : "Insta Buy"), left + third, 36, third - 4, () -> c.buyOrder = !c.buyOrder);
        button("Compactor: " + (c.compactor ? "on" : "off"), left + 2 * third, 36, third - 4, () -> c.compactor = !c.compactor);

        button("-", left, 58, 18, () -> c.tier = c.tier <= 1 ? 12 : c.tier - 1);
        button("Tier " + c.tier, left + 20, 58, 60, () -> c.tier = c.tier >= 12 ? 1 : c.tier + 1);
        button("+", left + 82, 58, 18, () -> c.tier = c.tier >= 12 ? 1 : c.tier + 1);
        button("<", left + third, 58, 18, () -> c.fuel = step(-1));
        button(fuel().label, left + third + 20, 58, third - 44, () -> c.fuel = step(1));
        button(">", left + 2 * third - 22, 58, 18, () -> c.fuel = step(1));
        button("-", left + 2 * third, 58, 18, () -> c.count = c.count <= 1 ? 30 : c.count - 1);
        button("Minions: " + c.count, left + 2 * third + 20, 58, third - 42, () -> c.count = c.count >= 30 ? 1 : c.count + 5 - c.count % 5);
        button("+", left + LIST_WIDTH - 20, 58, 18, () -> c.count = c.count >= 30 ? 1 : c.count + 1);

        button("Best by: " + (c.byPayback ? "fastest payback" : "profit per day"), width / 2 - 156, height - 28, 200, () -> {
            c.byPayback = !c.byPayback;
            scroll = 0;
        });
        addRenderableWidget(Button.builder(Component.literal("Close"), b -> onClose()).bounds(width / 2 + 52, height - 28, 100, 20).build());
    }

    private static String step(int by) {
        MinionCalc.Fuel[] all = MinionCalc.Fuel.values();
        return all[Math.floorMod(fuel().ordinal() + by, all.length)].name();
    }

    private void button(String label, int x, int y, int w, Runnable action) {
        addRenderableWidget(Button.builder(Component.literal(label), b -> {
            action.run();
            changed();
        }).bounds(x, y, w, 20).build());
    }

    private int perPage() {
        return Math.max(1, (height - LIST_TOP - 36) / ROW_HEIGHT);
    }

    @Override
    public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
        scroll = Math.clamp(scroll - (int) Math.signum(vertical) * 3, 0, Math.max(0, rows.size() - perPage()));
        return true;
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        super.extractRenderState(graphics, mouseX, mouseY, partialTick);
        BazaarLive.wanted();
        // The prices arrive while the window is open: calculate again every few seconds
        if (System.currentTimeMillis() - calculatedAt > 3000) calculate();
        int left = width / 2 - LIST_WIDTH / 2;
        scroll = Math.clamp(scroll, 0, Math.max(0, rows.size() - perPage()));

        graphics.centeredText(font, "Minion calculator", width / 2, 10, 0xFFFFAA00);
        graphics.centeredText(font, "24h a day, coins per day of all minions, Bazaar tax taken off. Scroll for more.", width / 2, 22, 0xFFAAAAAA);
        boolean fuelled = fuel() != MinionCalc.Fuel.NONE;
        graphics.text(font, "Minion", left + 4, LIST_TOP - 11, 0xFF888888, false);
        graphics.text(font, "Profit/day", left + 150, LIST_TOP - 11, 0xFF888888, false);
        graphics.text(font, "Cost", left + 210, LIST_TOP - 11, 0xFF888888, false);
        graphics.text(font, "Pays off after", left + 275, LIST_TOP - 11, 0xFF888888, false);
        if (fuelled) graphics.text(font, "Fuel brings/day", left + 355, LIST_TOP - 11, 0xFF888888, false);

        MinionCalc.Row hovered = null;
        for (int i = 0; i < perPage() && scroll + i < rows.size(); i++) {
            MinionCalc.Row row = rows.get(scroll + i);
            int y = LIST_TOP + i * ROW_HEIGHT;
            boolean over = mouseX >= left && mouseX < left + LIST_WIDTH && mouseY >= y - 2 && mouseY < y + ROW_HEIGHT - 2;
            if (over) hovered = row;
            if (over || (i & 1) == 0) graphics.fill(left, y - 2, left + LIST_WIDTH, y + ROW_HEIGHT - 2, over ? 0x40FFFFFF : 0x30000000);
            boolean incomplete = !row.unpriced().isEmpty();
            // A minion without this tier counts with its highest one
            String name = (scroll + i + 1) + ". " + row.minion().name + (row.tier() < choices().tier ? " (T" + row.tier() + ")" : "");
            graphics.text(font, name, left + 4, y, 0xFFFFCC66, false);
            graphics.text(font, ItemValue.format(row.perDay()), left + 150, y, row.perDay() < 0 ? 0xFFFF5555 : 0xFF55FF55, false);
            graphics.text(font, ItemValue.format(row.cost()) + (incomplete ? " +?" : ""), left + 210, y, 0xFFFF7777, false);
            graphics.text(font, (incomplete ? "> " : "") + days(row.days()), left + 275, y, incomplete ? 0xFFAAAAAA : 0xFFFFFFFF, false);
            if (fuelled) {
                // With "best fuel" the line says which one that is; none means that no fuel pays off
                String which = fuel() != MinionCalc.Fuel.BEST ? ""
                        : row.fuel() == MinionCalc.Fuel.NONE ? " none" : " " + row.fuel().label;
                graphics.text(font, signed(row.gain()) + which, left + 355, y, row.gain() > 0 ? 0xFF55FF55 : row.gain() < 0 ? 0xFFFF5555 : 0xFF888888, false);
            }
        }
        if (hovered != null) drawTooltip(graphics, hovered, mouseX, mouseY);
    }

    private static String signed(double coins) {
        return (coins > 0 ? "+" : coins < 0 ? "-" : "") + ItemValue.format(Math.abs(coins));
    }

    static String days(double days) {
        if (!Double.isFinite(days)) return "never";
        if (days >= 9999) return "9999+ days";
        return String.format(Locale.ROOT, days < 10 ? "%.1f days" : "%.0f days", days);
    }

    private static String itemName(String item) {
        return ItemNames.shortName(item);
    }

    private void drawTooltip(GuiGraphicsExtractor graphics, MinionCalc.Row row, int mouseX, int mouseY) {
        List<String> lines = new ArrayList<>();
        lines.add("§6" + row.minion().name + " Minion, tier " + row.tier());
        lines.add("§7Sold in a day:");
        for (MinionCalc.Sale sale : row.sales()) {
            lines.add(" §f" + ItemValue.format(sale.amount()) + "x " + itemName(sale.item()) + " §a" + ItemValue.format(sale.coins()));
        }
        lines.add("§7Materials up to this tier:");
        int shown = 0;
        for (Map.Entry<String, Double> part : row.materials().entrySet()) {
            if (++shown > 14) {
                lines.add(" §8...");
                break;
            }
            String name = part.getKey().equals("COIN") ? "Coins" : itemName(part.getKey());
            lines.add((row.unpriced().contains(part.getKey()) ? " §c? " : " §f") + ItemValue.format(part.getValue()) + "x " + name);
        }
        if (!row.unpriced().isEmpty()) lines.add("§cRed: no price - the cost is higher than shown");
        if (row.fuelDay() > 0) lines.add("§7" + row.fuel().label + " used in a day: §c-" + ItemValue.format(row.fuelDay()));
        Choices c = choices();
        List<MinionCalc.Row> fuels = MinionCalc.fuels(row.minion(), new MinionCalc.Settings(c.tier, MinionCalc.Fuel.NONE, c.compactor, c.count),
                MinionCalcScreen::sellPrice, MinionCalcScreen::buyPrice);
        lines.add("§7Fuel compared with none, per day:");
        for (MinionCalc.Row other : fuels) {
            lines.add((other.gain() > 0 ? " §a" : " §c") + signed(other.gain()) + " §f" + other.fuel().label
                    + (other.fuel().temporary() ? "" : " §8(once " + ItemValue.format(buyPrice(other.fuel().item) * c.count) + ")"));
        }

        int w = 0;
        for (String line : lines) w = Math.max(w, font.width(line));
        int h = lines.size() * 10;
        int x = mouseX + 12 + w > width ? Math.max(4, mouseX - w - 12) : mouseX + 12;
        int y = Math.max(4, Math.min(mouseY + 10, height - h - 4));
        graphics.fill(x - 3, y - 3, x + w + 3, y + h + 1, 0xF0100010);
        for (int i = 0; i < lines.size(); i++) graphics.text(font, lines.get(i), x, y + i * 10, 0xFFFFFFFF, true);
    }

    @Override
    public void onClose() {
        if (minecraft != null) minecraft.setScreenAndShow(parent);
    }
}
