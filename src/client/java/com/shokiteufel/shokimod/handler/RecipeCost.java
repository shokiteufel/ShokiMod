package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.ShokiMod;
import com.shokiteufel.shokimod.data.FeatureGate;
import com.shokiteufel.shokimod.data.GameState;
import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.util.BuyOrderPrice;
import com.shokiteufel.shokimod.util.CraftProfitData;
import com.shokiteufel.shokimod.util.SkyBlockItems;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Recipe cost: reads the recipe window and works out what the ingredients cost; the box above the window is drawn by {@code RecipeCostHud}.
 *
 * <p>The recipe window is the one SkyBlock opens for an item (recipe book, {@code /viewrecipe}, a click on an item in a recipe): a window with
 * six rows, the ingredients in the 3x3 grid (slots 10-12, 19-21, 28-30), next to it the crafting table on slot 23 and the result on slot 25 (the user's picture, 28.11.:
 * "Blizzard in a Bottle Mixin"). What is read is what is there - the ID and the amount of each stack - not a list of particular items: so it works for every
 * recipe ("for all crafts, not just the one in the screen"). The real crafting table window ("Craft Item") is not one: there the result is on slot 23, not a table.
 *
 * <p>The prices come from {@link CraftProfitData#buyPrice} - the same as in the Craft Profit list: Insta Buy is the weighted average (you work your way through several
 * offers), Buy Order is the highest open bid (which you have to outbid) - if nothing is sold into the bids, the cheaper route of crafting it yourself and instant buying
 * ({@link BuyOrderPrice}); where the Bazaar has nothing, the lowest BIN. A feature of its own, not one of the 26.3 transition:
 * only its own switch is asked ({@link FeatureGate#recipeCost()}). On opening it is read every tick until the slots are filled, after that every ten ticks.
 */
public final class RecipeCost {

    /** The slots of the ingredients in the 3x3 grid, row by row */
    static final int[] GRID = {10, 11, 12, 19, 20, 21, 28, 29, 30};
    /** The crafting table is on this slot in the recipe window */
    static final int TABLE_SLOT = 23;
    /** And the result is on this one */
    static final int RESULT_SLOT = 25;
    /** A window with six rows: slots 0-53 belong to the window, the rest to the inventory */
    static final int WINDOW_SLOTS = 54;

    private static final int TICKS_BETWEEN_READS = 10;
    private static final int TICKS_BETWEEN_PRICE_LOADS = 200;

    /** An ingredient as the window shows it: ID (may be missing), name, colour code of the name and amount */
    public record Ingredient(String id, String name, String colour, int count) {
    }

    /** The recipe that was read: name of the item (the title of the window), the ingredients, how many pieces the result yields */
    public record Recipe(String title, List<Ingredient> ingredients, int yield) {
    }

    /** One line of the calculation: the ingredient, the price per piece (0: none), the price of the whole stack and where the price comes from */
    public record Line(Ingredient ingredient, long unit, long total, BuyOrderPrice.Via via) {
        public Line(Ingredient ingredient, long unit, long total) {
            this(ingredient, unit, total, BuyOrderPrice.Via.MARKET);
        }

        public boolean priced() {
            return unit > 0;
        }
    }

    /** The result: the lines, the sum of the priced ones, and whether all of them had a price */
    public record Cost(List<Line> lines, long total, boolean complete, int yield) {
        /** What one piece of the result costs - for a recipe that yields several (rounded up: better one coin too many) */
        public long perItem() {
            return yield <= 1 ? total : (total + yield - 1) / yield;
        }
    }

    /** Where the price comes from - for swapping out in tests */
    @FunctionalInterface
    interface Prices {
        /** The price per piece, 0 or less: unknown */
        long unit(String id, boolean instantBuy);

        /** The price per piece along with its source, when {@code amount} pieces are needed */
        default BuyOrderPrice.Price buy(String id, boolean instantBuy, long amount) {
            return new BuyOrderPrice.Price(unit(id, instantBuy), BuyOrderPrice.Via.MARKET);
        }
    }

    /** All IDs under which the Bazaar might carry the item, in order - the first one with a price counts */
    static Prices prices = new Prices() {
        @Override
        public long unit(String id, boolean instantBuy) {
            return buy(id, instantBuy, 1).unit();
        }

        @Override
        public BuyOrderPrice.Price buy(String id, boolean instantBuy, long amount) {
            for (String candidate : SkyBlockItems.priceCandidates(id)) {
                BuyOrderPrice.Price price = CraftProfitData.buy(candidate, instantBuy, amount);
                if (price.unit() > 0) return price;
            }
            return new BuyOrderPrice.Price(0L, BuyOrderPrice.Via.MARKET);
        }
    };

    private static Object openScreen = null;
    private static String openTitle = null;
    private static volatile Recipe recipe = null;
    /** The window is filled and was not a recipe: then it is only checked every ten ticks instead of every tick */
    private static boolean notARecipe = false;
    private static int ticks = TICKS_BETWEEN_READS;
    private static int priceTicks = 0;
    private static boolean logged = false;
    private static boolean failedOnce = false;

    private RecipeCost() {
    }

    public static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(RecipeCost::tick);
    }

    // ------------------------------------------------------------------ Questions about the state

    /** Is a recipe window with read ingredients open right now? */
    public static boolean active() {
        return recipe != null;
    }

    /** The recipe of the open window, or null */
    public static Recipe recipe() {
        return recipe;
    }

    // ------------------------------------------------------------------ Calculating

    /**
     * Pure: add up identical ingredients into one. A recipe with more than one stack of the same goods (eight stacks of Agarimoo Tongue of 64 each) takes up
     * eight slots in the window; in the box it should be one line: "512x Agarimoo Tongue" (the user's wish, 28.11., on the picture of the "Agarimoo Artifact" recipe). Identical means having the same
     * ID; without an ID the name counts. The order stays that of first appearance, name and colour are those of the first stack. An amount below one counts
     * as one, as the calculation takes it anyway. The input stays unchanged.
     */
    static List<Ingredient> merged(List<Ingredient> ingredients) {
        Map<String, Ingredient> byKey = new LinkedHashMap<>();
        for (Ingredient ingredient : ingredients) {
            // ID and name carry different prefixes: a stack without an ID is never added to one with an ID that happens to be called that
            String key = ingredient.id() != null ? "id:" + ingredient.id() : "name:" + ingredient.name();
            int count = Math.max(1, ingredient.count());
            Ingredient first = byKey.get(key);
            byKey.put(key, first == null
                    ? new Ingredient(ingredient.id(), ingredient.name(), ingredient.colour(), count)
                    : new Ingredient(first.id(), first.name(), first.colour(), first.count() + count));
        }
        return List.copyOf(byKey.values());
    }

    /**
     * Pure: what the ingredients cost. Identical ingredients are added up first ({@link #merged}). An ingredient without an ID or without a price does not count and makes the
     * sum "incomplete" - the box then adds a question mark instead of presenting a number that is too small as the whole one.
     */
    static Cost compute(Recipe recipe, boolean instantBuy, Prices source) {
        List<Ingredient> ingredients = merged(recipe.ingredients());
        List<Line> lines = new ArrayList<>(ingredients.size());
        long total = 0L;
        boolean complete = true;
        for (Ingredient ingredient : ingredients) {
            BuyOrderPrice.Price price = ingredient.id() == null ? new BuyOrderPrice.Price(0L, BuyOrderPrice.Via.MARKET)
                    : source.buy(ingredient.id(), instantBuy, Math.max(1, ingredient.count()));
            long unit = Math.max(0L, price.unit());
            long sum = unit * Math.max(1, ingredient.count());
            lines.add(new Line(ingredient, unit, sum, price.via()));
            if (unit > 0) total += sum;
            else complete = false;
        }
        return new Cost(List.copyOf(lines), total, complete, Math.max(1, recipe.yield()));
    }

    /** The calculation for the open window in the chosen price mode, or null without a window */
    public static Cost cost() {
        Recipe current = recipe;
        if (current == null) return null;
        return compute(current, ModConfig.INSTANCE.inventory.bazaarAuction.recipeCost.mode != ModConfig.RecipeCostMode.BUY_ORDER, prices);
    }

    // ------------------------------------------------------------------ Recognising

    /**
     * Pure: is this a recipe window? A window with six rows, the crafting table on slot 23, a result on slot 25 and at least one ingredient in the 3x3 grid.
     *
     * @param windowSlots     how many slots the window itself has (without the inventory)
     * @param tableOnSlot     whether there is a crafting table on slot 23
     * @param resultOnSlot    whether there is something on slot 25
     * @param ingredientCount how many slots of the 3x3 grid are occupied
     */
    static boolean isRecipeWindow(int windowSlots, boolean tableOnSlot, boolean resultOnSlot, int ingredientCount) {
        return windowSlots >= WINDOW_SLOTS && tableOnSlot && resultOnSlot && ingredientCount > 0;
    }

    // ------------------------------------------------------------------ Tick

    private static void tick(Minecraft client) {
        if (!FeatureGate.recipeCost() || client.player == null || !GameState.Server.isSkyblock()
                || !(client.gui.screen() instanceof AbstractContainerScreen<?> screen)) {
            leave();
            return;
        }
        String title = screen.getTitle().getString();
        if (screen != openScreen || !title.equals(openTitle)) {
            openScreen = screen;
            openTitle = title;
            recipe = null;
            notARecipe = false;
            logged = false;
            ticks = TICKS_BETWEEN_READS;
            priceTicks = 0;
        }
        // The price lists refresh themselves when they are old; here we only make sure they are requested (only while a recipe is open)
        if (recipe != null && ++priceTicks >= TICKS_BETWEEN_PRICE_LOADS) {
            priceTicks = 0;
            // The recipes belong to it (they also fetch the prices): where a buy order is not filled, crafting it yourself counts
            CraftProfitData.prefetch();
        }
        if ((recipe != null || notARecipe) && ++ticks < TICKS_BETWEEN_READS) return;
        ticks = 0;
        try {
            read(screen, title);
        } catch (RuntimeException e) {
            if (!failedOnce) {
                failedOnce = true;
                ShokiMod.LOGGER.warn("[RecipeCost] reading the recipe window failed: {}", e.toString());
            }
        }
    }

    private static void leave() {
        if (openScreen == null && recipe == null) return;
        openScreen = null;
        openTitle = null;
        recipe = null;
        notARecipe = false;
    }

    // ------------------------------------------------------------------ Reading

    private static void read(AbstractContainerScreen<?> screen, String title) {
        List<Slot> slots = screen.getMenu().slots;
        // Only the slots of the window count, not those of the inventory; and whether something has already appeared in it (after opening, the stacks only arrive bit by bit)
        int windowSlots = 0;
        int filled = 0;
        for (Slot slot : slots) {
            if (slot.container instanceof Inventory) continue;
            windowSlots++;
            if (!slot.getItem().isEmpty()) filled++;
        }
        if (filled == 0) {
            recipe = null;
            return;
        }
        if (windowSlots < WINDOW_SLOTS || slots.size() <= RESULT_SLOT) {
            recipe = null;
            notARecipe = true;
            return;
        }
        ItemStack table = slots.get(TABLE_SLOT).getItem();
        ItemStack result = slots.get(RESULT_SLOT).getItem();
        List<Ingredient> ingredients = new ArrayList<>(GRID.length);
        for (int index : GRID) {
            ItemStack stack = slots.get(index).getItem();
            if (stack.isEmpty()) continue;
            ingredients.add(ingredientOf(stack));
        }
        if (!isRecipeWindow(windowSlots, table.is(Items.CRAFTING_TABLE), !result.isEmpty(), ingredients.size())) {
            recipe = null;
            notARecipe = true;
            return;
        }
        notARecipe = false;
        boolean first = recipe == null;
        if (first) CraftProfitData.prefetch();
        recipe = new Recipe(BazaarHelpers.clean(title), List.copyOf(ingredients), Math.max(1, result.getCount()));
        if (!logged) {
            logged = true;
            ShokiMod.LOGGER.info("[RecipeCost] {}: {} ingredients, yield {}", openTitle, ingredients.size(), recipe.yield());
        }
    }

    /** An ingredient from its stack: the ID, the name without colour codes, the colour code of the name, the amount */
    static Ingredient ingredientOf(ItemStack stack) {
        String id = SkyBlockItems.idOf(stack);
        String name = BazaarHelpers.clean(stack.getHoverName().getString());
        return new Ingredient(id, name, ShopValues.legacyColour(SkyBlockItems.nameColour(stack)), Math.max(1, stack.getCount()));
    }
}
