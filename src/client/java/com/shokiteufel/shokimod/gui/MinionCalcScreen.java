package com.shokiteufel.shokimod.gui;

import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.minion.MinionCalc;
import com.shokiteufel.shokimod.minion.MinionData;
import com.shokiteufel.shokimod.util.BazaarLive;
import com.shokiteufel.shokimod.util.ItemIcons;
import com.shokiteufel.shokimod.util.ItemNames;
import com.shokiteufel.shokimod.util.ItemValue;
import com.shokiteufel.shokimod.handler.MouseButtons;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.IntConsumer;
import java.util.function.Supplier;

/**
 * /shoki minioncalculator: every minion with its profit a day, what it costs up to the chosen tier and after how many days it has paid for
 * itself. The sell route and the rest of the choices are kept in the settings file.
 */
public class MinionCalcScreen extends Screen {

    private static final int ROW_HEIGHT = 14;
    private static final int LIST_WIDTH = 480;
    /** The table spreads up to this width if the window has it */
    private static final int TABLE_WIDTH = 640;
    /** Where the slots of the minion menu start, past the names of its rows */
    private static final int SLOTS_AT = 68;
    private static final int LIST_TOP = 126;
    /** The minion menu at the top left, and how high one line of an open list is */
    private static final int MENU_WIDTH = 206;
    private static final int OPTION_HEIGHT = 18;
    /** 33 can be had today; two more for what an update may bring */
    private static final int MAX_MINIONS = 35;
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
        @com.google.gson.annotations.Expose
        public boolean collection = false;
        @com.google.gson.annotations.Expose
        public boolean collectionByPayback = false;
        @com.google.gson.annotations.Expose
        public String chest = "NONE";
        @com.google.gson.annotations.Expose
        public String upgrade1 = "NONE";
        @com.google.gson.annotations.Expose
        public String upgrade2 = "NONE";
        @com.google.gson.annotations.Expose
        public int beacon = 0;
        @com.google.gson.annotations.Expose
        public boolean crystal = false;
        @com.google.gson.annotations.Expose
        public boolean infusion = false;
        @com.google.gson.annotations.Expose
        public boolean freeWill = false;
        @com.google.gson.annotations.Expose
        public boolean postcard = false;
    }

    /** One line of an open list */
    private record Option(String icon, String label, String hint, boolean selected, Runnable pick) {
    }

    /** A field that opens a list: a slot of the minion menu, or a drop-down with its label */
    private record Control(int x, int y, int w, int h, boolean slot, String title, String label, String icon, Supplier<List<Option>> options) {
        boolean over(double mouseX, double mouseY) {
            return mouseX >= x && mouseX < x + w && mouseY >= y && mouseY < y + h;
        }
    }

    private final Screen parent;
    private final List<Control> controls = new ArrayList<>();
    private EditBox searchField;
    private String search = "";
    /** The list that is open, or null; its place and how far it is scrolled */
    private Control open;
    private List<Option> options = List.of();
    private int popupX, popupY, popupWidth, popupLines, popupScroll;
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

    private static MinionCalc.Upgrade upgrade(String name) {
        for (MinionCalc.Upgrade upgrade : MinionCalc.Upgrade.values()) {
            if (upgrade.name().equals(name)) return upgrade;
        }
        return MinionCalc.Upgrade.NONE;
    }

    private static MinionCalc.Chest chest() {
        for (MinionCalc.Chest chest : MinionCalc.Chest.values()) {
            if (chest.name().equals(choices().chest)) return chest;
        }
        return MinionCalc.Chest.NONE;
    }

    private static MinionCalc.Settings settings(MinionCalc.Fuel fuel) {
        Choices c = choices();
        MinionCalc.Extras extras = new MinionCalc.Extras(upgrade(c.upgrade1), upgrade(c.upgrade2), Math.clamp(c.beacon, 0, 5),
                c.crystal, c.infusion, c.freeWill, c.postcard);
        return new MinionCalc.Settings(c.tier, fuel, c.compactor, count(), extras, c.collection, chest());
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
        rows = c.collection
                ? MinionCalc.collectionRanking(MinionData.get().minions, settings(fuel()), MinionCalcScreen::sellPrice, MinionCalcScreen::buyPrice, c.collectionByPayback)
                : MinionCalc.ranking(MinionData.get().minions, settings(fuel()), MinionCalcScreen::sellPrice, MinionCalcScreen::buyPrice, c.byPayback);
        calculatedAt = System.currentTimeMillis();
    }

    /** A choice was changed: save it, calculate anew and label the buttons anew */
    private void changed() {
        ModConfig.INSTANCE.saveNow();
        calculate();
        layout();
    }

    @Override
    protected void init() {
        ItemValue.prefetch();
        calculate();
        int left = width / 2 - LIST_WIDTH / 2;
        searchField = new EditBox(font, left, 96, MENU_WIDTH, 14, Component.literal("Search"));
        searchField.setMaxLength(30);
        searchField.setValue(search);
        searchField.setHint(Component.literal("Search minion..."));
        searchField.setResponder(text -> {
            search = text == null ? "" : text;
            scroll = 0;
        });
        addRenderableWidget(searchField);
        addRenderableWidget(Button.builder(Component.literal("Close"), b -> onClose()).bounds(width / 2 - 50, height - 28, 100, 20).build());
        layout();
    }

    /** The slots of the minion menu and the drop-downs beside it, with what they show now */
    private void layout() {
        controls.clear();
        open = null;
        Choices c = choices();
        int left = width / 2 - LIST_WIDTH / 2;

        int first = 40, second = 68;
        slot(left, 0, first, "Fuel", fuel().label, fuelIcon(fuel()), "lime", this::fuelOptions);
        slot(left, 1, first, "Upgrade 1", upgrade(c.upgrade1).label, upgradeIcon(upgrade(c.upgrade1)), "light_blue",
                () -> upgradeOptions(false));
        slot(left, 2, first, "Upgrade 2", c.compactor ? "Super Compactor 3000" : upgrade(c.upgrade2).label,
                c.compactor ? "SUPER_COMPACTOR_3000" : upgradeIcon(upgrade(c.upgrade2)), "light_blue", () -> upgradeOptions(true));
        slot(left, 3, first, "Storage chest", chest().label, chestIcon(chest()), "brown", this::chestOptions);

        slot(left, 0, second, "Beacon", c.beacon <= 0 ? "none" : "level " + c.beacon, c.beacon > 0 ? "minecraft:beacon" : null, "cyan",
                this::beaconOptions);
        slot(left, 1, second, "Minion Crystal", onOff(c.crystal), c.crystal ? "minecraft:end_crystal" : null, "gray",
                () -> toggle("Minion Crystal", "minecraft:end_crystal", "+10% (winter +5%)", c.crystal, on -> c.crystal = on));
        slot(left, 4, first, "Mithril Infusion", onOff(c.infusion), c.infusion ? "MITHRIL_INFUSION" : null, "gray",
                () -> toggle("Mithril Infusion", "MITHRIL_INFUSION", "+10%", c.infusion, on -> c.infusion = on));
        slot(left, 5, first, "Free Will", onOff(c.freeWill), c.freeWill ? "FREE_WILL" : null, "gray",
                () -> toggle("Free Will", "FREE_WILL", "+10%", c.freeWill, on -> c.freeWill = on));
        slot(left, 2, second, "Postcard", onOff(c.postcard), c.postcard ? "POSTCARD" : null, "gray",
                () -> toggle("Postcard", "POSTCARD", "+5%", c.postcard, on -> c.postcard = on));

        int x = left + MENU_WIDTH + 6, half = (LIST_WIDTH - MENU_WIDTH - 6) / 2;
        dropdown(x, 26, half - 4, "Sell", sellLabel(sellMode()), () -> List.of(
                option(null, "Sell order", sellMode() == ItemValue.SellMode.SELL_ORDER, () -> c.sell = "SELL_ORDER"),
                option(null, "Instant sell", sellMode() == ItemValue.SellMode.INSTANT_SELL, () -> c.sell = "INSTANT_SELL"),
                option(null, "NPC", sellMode() == ItemValue.SellMode.NPC_SELL, () -> c.sell = "NPC_SELL")));
        dropdown(x + half, 26, half - 4, "Materials", c.buyOrder ? "Buy order" : "Insta buy", () -> List.of(
                option(null, "Insta buy", !c.buyOrder, () -> c.buyOrder = false),
                option(null, "Buy order", c.buyOrder, () -> c.buyOrder = true)));
        dropdown(x, 46, half - 4, "Tier", String.valueOf(c.tier), () -> numbers(12, "Tier ", c.tier, n -> c.tier = n));
        dropdown(x + half, 46, half - 4, "Minions", String.valueOf(count()), () -> numbers(MAX_MINIONS, "", count(), n -> c.count = n));
        dropdown(x, 66, half - 4, "View", c.collection ? "Collection" : "Coins", () -> List.of(
                option("minecraft:gold_ingot", "Coins", !c.collection, () -> c.collection = false),
                option("minecraft:chest", "Collection", c.collection, () -> c.collection = true)));
        boolean payback = c.collection ? c.collectionByPayback : c.byPayback;
        String most = c.collection ? "Items per day" : "Profit per day";
        dropdown(x + half, 66, half - 4, "Sort", payback ? "Fastest payback" : most, () -> List.of(
                option(null, most, !payback, () -> sortByPayback(false)),
                option(null, "Fastest payback", payback, () -> sortByPayback(true))));
    }

    private void sortByPayback(boolean payback) {
        if (choices().collection) choices().collectionByPayback = payback;
        else choices().byPayback = payback;
    }

    private void slot(int left, int column, int y, String title, String current, String icon, String pane, Supplier<List<Option>> list) {
        controls.add(new Control(left + SLOTS_AT + column * 22, y, 20, 20, true, title, current,
                icon != null ? icon : "minecraft:" + pane + "_stained_glass_pane", list));
    }

    private void dropdown(int x, int y, int w, String title, String current, Supplier<List<Option>> list) {
        controls.add(new Control(x, y, w, 16, false, title, current, null, list));
    }

    private static Option option(String icon, String label, boolean selected, Runnable pick) {
        return new Option(icon, label, "", selected, pick);
    }

    private static List<Option> numbers(int to, String prefix, int chosen, IntConsumer pick) {
        List<Option> list = new ArrayList<>();
        for (int i = 1; i <= to; i++) {
            int n = i;
            list.add(option(null, prefix + n, n == chosen, () -> pick.accept(n)));
        }
        return list;
    }

    private static List<Option> toggle(String name, String icon, String effect, boolean on, Consumer<Boolean> set) {
        return List.of(new Option(null, "None", "", !on, () -> set.accept(false)), new Option(icon, name, effect, on, () -> set.accept(true)));
    }

    private static String priceHint(String item) {
        double price = buyPrice(item);
        return price > 0 ? ItemValue.format(price) : "no price";
    }

    private List<Option> fuelOptions() {
        List<Option> list = new ArrayList<>();
        for (MinionCalc.Fuel fuel : MinionCalc.Fuel.values()) {
            String hint = fuel == MinionCalc.Fuel.BEST ? (choices().collection ? "most items" : "most coins")
                    : fuel.item == null ? ""
                    : priceHint(fuel.item) + (fuel.temporary() ? " / " + Math.round(fuel.hours) + "h" : " once");
            list.add(new Option(fuelIcon(fuel), fuel.label, hint, fuel == fuel(), () -> choices().fuel = fuel.name()));
        }
        return list;
    }

    private List<Option> upgradeOptions(boolean second) {
        Choices c = choices();
        List<Option> list = new ArrayList<>();
        if (second) {
            list.add(new Option("SUPER_COMPACTOR_3000", "Super Compactor 3000", priceHint("SUPER_COMPACTOR_3000"), c.compactor,
                    () -> c.compactor = true));
        }
        for (MinionCalc.Upgrade upgrade : MinionCalc.Upgrade.values()) {
            boolean selected = second ? !c.compactor && upgrade(c.upgrade2) == upgrade : upgrade(c.upgrade1) == upgrade;
            String label = upgrade == MinionCalc.Upgrade.NONE ? "None" : upgrade.label;
            list.add(new Option(upgradeIcon(upgrade), label, upgrade.item == null ? "" : priceHint(upgrade.item), selected, () -> {
                if (second) {
                    c.compactor = false;
                    c.upgrade2 = upgrade.name();
                } else {
                    c.upgrade1 = upgrade.name();
                }
            }));
        }
        return list;
    }

    private List<Option> chestOptions() {
        List<Option> list = new ArrayList<>();
        for (MinionCalc.Chest chest : MinionCalc.Chest.values()) {
            double cost = 0;
            for (Map.Entry<String, Double> part : chest.materials.entrySet()) cost += Math.max(0, buyPrice(part.getKey())) * part.getValue();
            String hint = chest == MinionCalc.Chest.NONE ? "" : "+" + chest.slots + " slots, " + ItemValue.format(cost);
            String label = chest == MinionCalc.Chest.NONE ? "None" : chest.label + " Storage";
            list.add(new Option(chestIcon(chest), label, hint, chest == chest(), () -> choices().chest = chest.name()));
        }
        return list;
    }

    private List<Option> beaconOptions() {
        List<Option> list = new ArrayList<>();
        for (int i = 0; i <= 5; i++) {
            int level = i;
            list.add(new Option(i == 0 ? null : "minecraft:beacon", i == 0 ? "None" : "Beacon " + i, i == 0 ? "" : "+" + 2 * i + "%",
                    choices().beacon == i, () -> choices().beacon = level));
        }
        return list;
    }

    private static String fuelIcon(MinionCalc.Fuel fuel) {
        if (fuel == MinionCalc.Fuel.BEST) return "minecraft:clock";
        return fuel.item;
    }

    private static String upgradeIcon(MinionCalc.Upgrade upgrade) {
        // Hypixel's item list does not have this one
        return upgrade == MinionCalc.Upgrade.SHEARS ? "minecraft:shears" : upgrade.item;
    }

    private static String chestIcon(MinionCalc.Chest chest) {
        return switch (chest) {
            case NONE -> null;
            case SMALL -> "SMALL_ENCHANTED_CHEST";
            case MEDIUM -> "MEDIUM_ENCHANTED_CHEST";
            case LARGE -> "LARGE_ENCHANTED_CHEST";
            case XLARGE -> "XLARGE_ENCHANTED_CHEST";
            case XXLARGE -> "XXLARGE_ENCHANTED_CHEST";
        };
    }

    private static String sellLabel(ItemValue.SellMode mode) {
        return mode == ItemValue.SellMode.NPC_SELL ? "NPC" : mode == ItemValue.SellMode.INSTANT_SELL ? "Instant sell" : "Sell order";
    }

    private static int count() {
        return Math.clamp(choices().count, 1, MAX_MINIONS);
    }

    private void openList(Control control) {
        open = control;
        options = control.options().get();
        int wide = control.w();
        for (Option option : options) wide = Math.max(wide, font.width(option.label()) + font.width(option.hint()) + 40);
        popupWidth = wide;
        popupLines = Math.min(options.size(), Math.max(1, (height - 12) / OPTION_HEIGHT));
        popupX = Math.max(4, Math.min(control.x(), width - wide - 4));
        popupY = Math.max(4, Math.min(control.y() + control.h() + 1, height - popupLines * OPTION_HEIGHT - 6));
        int chosen = 0;
        for (int i = 0; i < options.size(); i++) if (options.get(i).selected()) chosen = i;
        popupScroll = Math.clamp(chosen - popupLines / 2, 0, options.size() - popupLines);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        double x = event.x(), y = event.y();
        if (open != null) {
            // A click into the list picks, any other one only closes it
            int line = (int) Math.floor((y - popupY - 2) / OPTION_HEIGHT);
            boolean inside = x >= popupX && x < popupX + popupWidth && line >= 0 && line < popupLines;
            if (inside && MouseButtons.isLeft(event.button())) {
                options.get(popupScroll + line).pick().run();
                changed();
            }
            open = null;
            return true;
        }
        if (MouseButtons.isLeft(event.button())) {
            for (Control control : controls) {
                if (control.over(x, y)) {
                    openList(control);
                    return true;
                }
            }
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (open != null && event.isEscape()) {
            open = null;
            return true;
        }
        return super.keyPressed(event);
    }

    private void drawControls(GuiGraphicsExtractor graphics, int left, int mouseX, int mouseY) {
        graphics.fill(left, 26, left + MENU_WIDTH, 92, 0xF0202020);
        graphics.text(font, "Minion setup", left + 6, 29, 0xFFBBBBBB, false);
        graphics.text(font, "Per minion", left + 6, 46, 0xFF888888, false);
        // The line between what every minion needs and what is set up only once
        graphics.fill(left + 4, 63, left + MENU_WIDTH - 4, 64, 0xFF666666);
        graphics.text(font, "Only once", left + 6, 74, 0xFF888888, false);
        for (Control control : controls) {
            boolean over = open == null && control.over(mouseX, mouseY);
            if (control.slot()) {
                graphics.fill(control.x(), control.y(), control.x() + control.w(), control.y() + control.h(), over ? 0xFFAAAAAA : 0xFF555555);
                graphics.fill(control.x() + 1, control.y() + 1, control.x() + control.w() - 1, control.y() + control.h() - 1, 0xFF2E2E2E);
                drawItem(graphics, control.icon(), control.x() + 2, control.y() + 2, 1f);
            } else {
                graphics.fill(control.x(), control.y(), control.x() + control.w(), control.y() + control.h(), over ? 0xFFAAAAAA : 0xFF555555);
                graphics.fill(control.x() + 1, control.y() + 1, control.x() + control.w() - 1, control.y() + control.h() - 1, 0xFF101014);
                graphics.text(font, control.title() + ": §f" + control.label(), control.x() + 5, control.y() + 4, 0xFFAAAAAA, false);
                graphics.text(font, "v", control.x() + control.w() - 10, control.y() + 3, 0xFFAAAAAA, false);
            }
        }
    }

    /** The open list, or what the slot under the mouse holds - above everything else */
    private void drawOnTop(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        if (open == null) {
            for (Control control : controls) {
                if (!control.slot() || !control.over(mouseX, mouseY)) continue;
                graphics.nextStratum();
                box(graphics, List.of("§6" + control.title(), "§f" + control.label(), "§8Click to choose"), mouseX, mouseY);
            }
            return;
        }
        graphics.nextStratum();
        graphics.fill(popupX - 1, popupY - 1, popupX + popupWidth + 1, popupY + popupLines * OPTION_HEIGHT + 5, 0xFF777777);
        graphics.fill(popupX, popupY, popupX + popupWidth, popupY + popupLines * OPTION_HEIGHT + 4, 0xFF101014);
        for (int i = 0; i < popupLines; i++) {
            Option option = options.get(popupScroll + i);
            int y = popupY + 2 + i * OPTION_HEIGHT;
            boolean over = mouseX >= popupX && mouseX < popupX + popupWidth && mouseY >= y && mouseY < y + OPTION_HEIGHT;
            if (over || option.selected()) graphics.fill(popupX + 1, y, popupX + popupWidth - 1, y + OPTION_HEIGHT, over ? 0x60FFFFFF : 0x40FFAA00);
            drawItem(graphics, option.icon(), popupX + 3, y + 1, 1f);
            graphics.text(font, option.label(), popupX + 23, y + 5, 0xFFFFFFFF, false);
            graphics.text(font, option.hint(), popupX + popupWidth - 5 - font.width(option.hint()), y + 5, 0xFFAAAAAA, false);
        }
    }

    /** A vanilla item ("minecraft:...") or a SkyBlock id */
    private static void drawItem(GuiGraphicsExtractor graphics, String icon, int x, int y, float scale) {
        if (icon == null) return;
        ItemStack stack = icon.startsWith("minecraft:")
                ? new ItemStack(BuiltInRegistries.ITEM.getValue(Identifier.parse(icon)))
                : ItemIcons.stackFor(icon);
        graphics.pose().pushMatrix();
        graphics.pose().translate(x, y);
        graphics.pose().scale(scale, scale);
        graphics.fakeItem(stack, 0, 0);
        graphics.pose().popMatrix();
    }

    /** The places in the ranking whose minion the search asks for */
    private List<Integer> found() {
        String wanted = search.trim().toLowerCase(Locale.ROOT);
        List<Integer> found = new ArrayList<>();
        for (int i = 0; i < rows.size(); i++) {
            if (rows.get(i).minion().name.toLowerCase(Locale.ROOT).contains(wanted)) found.add(i);
        }
        return found;
    }

    private static String onOff(boolean on) {
        return on ? "on" : "off";
    }

    private int perPage() {
        return Math.max(1, (height - LIST_TOP - 36) / ROW_HEIGHT);
    }

    @Override
    public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
        if (open != null) {
            popupScroll = Math.clamp(popupScroll - (int) Math.signum(vertical) * 2, 0, options.size() - popupLines);
            return true;
        }
        scroll = Math.clamp(scroll - (int) Math.signum(vertical) * 3, 0, Math.max(0, found().size() - perPage()));
        return true;
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        super.extractRenderState(graphics, mouseX, mouseY, partialTick);
        BazaarLive.wanted();
        // The prices arrive while the window is open: calculate again every few seconds
        if (System.currentTimeMillis() - calculatedAt > 3000) calculate();
        int left = width / 2 - LIST_WIDTH / 2;
        List<Integer> found = found();
        scroll = Math.clamp(scroll, 0, Math.max(0, found.size() - perPage()));
        drawControls(graphics, left, mouseX, mouseY);

        boolean collection = choices().collection;
        graphics.centeredText(font, "Minion calculator", width / 2, 4, 0xFFFFAA00);
        graphics.centeredText(font, collection ? "Items per day of all minions that count for the collection. Scroll for more."
                : "24h a day, coins per day of all minions, Bazaar tax taken off. Scroll for more.", width / 2, 15, 0xFFAAAAAA);
        drawTable(graphics, found, collection, open == null ? mouseX : -1, mouseY, mouseX);
        drawOnTop(graphics, mouseX, mouseY);
    }

    /** A column of the table: its headline and what a line shows there, with its colour */
    private record Column(String head, Function<MinionCalc.Row, Cell> cell) {
    }

    private record Cell(String text, int colour) {
    }

    private List<Column> columns(boolean collection) {
        List<Column> columns = new ArrayList<>();
        boolean full = !choices().compactor;
        boolean fuelled = fuel() != MinionCalc.Fuel.NONE;
        Column payOff = new Column("Pay off in", row -> row.unpriced().isEmpty()
                ? new Cell(days(row.days()), 0xFFFFFFFF) : new Cell("> " + days(row.days()), 0xFFAAAAAA));
        Column fullIn = new Column("Full in", row -> new Cell(fillTime(row.fullDays()), 0xFFFFFFFF));
        if (collection) {
            columns.add(new Column("Collection", row -> row.mainCollection() == null ? new Cell("no collection", 0xFF888888)
                    : new Cell(collectionName(row.mainCollection()), 0xFFFFFFFF)));
            columns.add(new Column("Per day", row -> new Cell(row.mainCollection() == null ? "" : ItemValue.format(row.mainAmount()), 0xFF55FF55)));
            columns.add(new Column("30 days", row -> new Cell(row.mainCollection() == null ? "" : ItemValue.format(row.mainAmount() * 30), 0xFF55FF55)));
            columns.add(payOff);
            if (full) columns.add(fullIn);
            if (fuelled) {
                columns.add(new Column("Fuel, cost/day", row -> new Cell(row.fuel() == MinionCalc.Fuel.NONE ? ""
                        : fuel() == MinionCalc.Fuel.BEST ? row.fuel().label
                        : row.fuelDay() > 0 ? "-" + ItemValue.format(row.fuelDay()) : "", 0xFFFF7777)));
            }
            return columns;
        }
        columns.add(new Column("Profit/day", row -> new Cell(ItemValue.format(row.perDay()), row.perDay() < 0 ? 0xFFFF5555 : 0xFF55FF55)));
        columns.add(new Column(costHeader(), row -> new Cell(ItemValue.format(row.cost()) + (row.unpriced().isEmpty() ? "" : " +?"), 0xFFFF7777)));
        columns.add(payOff);
        if (full) columns.add(fullIn);
        if (fuelled) {
            columns.add(new Column("Fuel brings/day", row -> {
                // With "best fuel" the line says which one that is; none means that no fuel pays off
                String which = fuel() != MinionCalc.Fuel.BEST ? "" : row.fuel() == MinionCalc.Fuel.NONE ? " none" : " " + row.fuel().label;
                return new Cell(signed(row.gain()) + which, row.gain() > 0 ? 0xFF55FF55 : row.gain() < 0 ? 0xFFFF5555 : 0xFF888888);
            }));
        }
        return columns;
    }

    private String lineName(int place) {
        MinionCalc.Row row = rows.get(place);
        // A minion without this tier counts with its highest one
        return (place + 1) + ". " + row.minion().name + (row.tier() < choices().tier ? " (T" + row.tier() + ")" : "");
    }

    private void drawTable(GuiGraphicsExtractor graphics, List<Integer> found, boolean collection, int listX, int mouseY, int mouseX) {
        List<Column> columns = columns(collection);
        // Over all lines, not only the visible ones: the columns must not jump while scrolling
        int[] widths = new int[columns.size() + 1];
        widths[0] = font.width("Minion");
        for (int i = 0; i < columns.size(); i++) widths[i + 1] = font.width(columns.get(i).head());
        for (int place = 0; place < rows.size(); place++) {
            widths[0] = Math.max(widths[0], 13 + font.width(lineName(place)));
            for (int i = 0; i < columns.size(); i++) {
                widths[i + 1] = Math.max(widths[i + 1], font.width(columns.get(i).cell().apply(rows.get(place)).text()));
            }
        }
        int sum = 0;
        for (int wide : widths) sum += wide;
        // Room that is left goes between the columns
        int space = Math.clamp((Math.min(TABLE_WIDTH, width - 8) - sum - 8) / columns.size(), 6, 34);
        int table = sum + space * columns.size() + 8;
        int left = Math.max(2, width / 2 - table / 2);
        int[] at = new int[widths.length];
        at[0] = left + 4;
        for (int i = 1; i < at.length; i++) at[i] = at[i - 1] + widths[i - 1] + space;

        graphics.text(font, "Minion", at[0], LIST_TOP - 11, 0xFF888888, false);
        for (int i = 0; i < columns.size(); i++) graphics.text(font, columns.get(i).head(), at[i + 1], LIST_TOP - 11, 0xFF888888, false);

        MinionCalc.Row hovered = null;
        for (int i = 0; i < perPage() && scroll + i < found.size(); i++) {
            int place = found.get(scroll + i);
            MinionCalc.Row row = rows.get(place);
            int y = LIST_TOP + i * ROW_HEIGHT;
            boolean over = listX >= left && listX < left + table && mouseY >= y - 3 && mouseY < y + ROW_HEIGHT - 3;
            if (over) hovered = row;
            if (over || (i & 1) == 0) graphics.fill(left, y - 3, left + table, y + ROW_HEIGHT - 3, over ? 0x60FFFFFF : 0x80000000);
            icon(graphics, row.minion(), at[0] - 2, y);
            graphics.text(font, lineName(place), at[0] + 11, y, 0xFFFFCC66, false);
            for (int column = 0; column < columns.size(); column++) {
                Cell cell = columns.get(column).cell().apply(row);
                graphics.text(font, cell.text(), at[column + 1], y, cell.colour(), false);
            }
        }
        if (hovered == null) return;
        if (collection) drawCollectionTooltip(graphics, hovered, mouseX, mouseY);
        else drawTooltip(graphics, hovered, mouseX, mouseY);
    }

    private static String collectionName(String id) {
        return id.equals("MUSHROOM_COLLECTION") ? "Mushroom" : ItemNames.shortName(id);
    }

    private void drawCollectionTooltip(GuiGraphicsExtractor graphics, MinionCalc.Row row, int mouseX, int mouseY) {
        List<String> lines = new ArrayList<>();
        lines.add("§6" + row.minion().name + " Minion, tier " + row.tier());
        lines.add("§7Made in a day:");
        row.items().forEach((item, amount) -> lines.add(" §f" + ItemValue.format(amount) + "x " + itemName(item)));
        lines.add("§7Collection in a day / 30 days:");
        row.collections().forEach((id, amount) -> lines.add(" §a" + ItemValue.format(amount) + " §7/ §a" + ItemValue.format(amount * 30) + " §f" + collectionName(id)));
        if (row.fuel() != MinionCalc.Fuel.NONE) {
            lines.add("§7Fuel: §f" + row.fuel().label + (row.fuelDay() > 0 ? " §c-" + ItemValue.format(row.fuelDay()) + " a day" : ""));
        }
        lines.add("§7Coins a day after fuel: §f" + signed(row.perDay()));
        lines.add("§7" + costText(row) + ": §c" + ItemValue.format(row.cost()) + (row.unpriced().isEmpty() ? "" : " +?"));
        if (row.mainCollection() != null) lines.add("§7" + collectionName(row.mainCollection()) + " collection maxed after: §f" + days(row.daysToMax()));
        lines.add("§7Full after (without compactor): §f" + fillTime(row.fullDays()));
        box(graphics, lines, mouseX, mouseY);
    }

    private static String signed(double coins) {
        return (coins > 0 ? "+" : coins < 0 ? "-" : "") + ItemValue.format(Math.abs(coins));
    }

    static String days(double days) {
        if (!Double.isFinite(days)) return "never";
        if (days >= 9999) return "9999+ days";
        return String.format(Locale.ROOT, days < 10 ? "%.1f days" : "%.0f days", days);
    }

    /** How long until a minion is full: in hours below a day */
    private static String fillTime(double days) {
        return days < 1 ? String.format(Locale.ROOT, "%.1f h", days * 24) : days(days);
    }

    private static String costHeader() {
        return count() > 1 ? "Cost (x" + count() + ")" : "Cost";
    }

    private static String costText(MinionCalc.Row row) {
        return "Cost of " + count() + (count() > 1 ? " minions" : " minion") + " up to tier " + row.tier();
    }

    /** The item the minion is known by, small enough for a line */
    private static void icon(GuiGraphicsExtractor graphics, MinionData.Minion minion, int x, int y) {
        drawItem(graphics, minion.icon, x, y - 2, 0.7f);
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
        lines.add("§7Full after (without compactor): §f" + fillTime(row.fullDays()));
        lines.add("§7" + costText(row) + ": §c" + ItemValue.format(row.cost()) + (row.unpriced().isEmpty() ? "" : " +?"));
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
        List<MinionCalc.Row> fuels = MinionCalc.fuels(row.minion(), settings(MinionCalc.Fuel.NONE), MinionCalcScreen::sellPrice, MinionCalcScreen::buyPrice);
        lines.add("§7Fuel compared with none, per day:");
        for (MinionCalc.Row other : fuels) {
            lines.add((other.gain() > 0 ? " §a" : " §c") + signed(other.gain()) + " §f" + other.fuel().label
                    + (other.fuel().temporary() ? "" : " §8(once " + ItemValue.format(buyPrice(other.fuel().item) * count()) + ")"));
        }

        box(graphics, lines, mouseX, mouseY);
    }

    private void box(GuiGraphicsExtractor graphics, List<String> lines, int mouseX, int mouseY) {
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
