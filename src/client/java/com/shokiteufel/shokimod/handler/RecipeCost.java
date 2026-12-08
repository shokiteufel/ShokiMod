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
 * Recipe cost: liest das Rezept-Fenster und rechnet aus, was die Zutaten kosten; den Kasten über dem Fenster zeichnet {@code RecipeCostHud}.
 *
 * <p>Das Rezept-Fenster ist das, das SkyBlock zu einem Gegenstand öffnet (Rezeptbuch, {@code /viewrecipe}, Klick auf einen Gegenstand in einem Rezept): ein Fenster mit
 * sechs Reihen, die Zutaten im 3x3-Feld (Plätze 10-12, 19-21, 28-30), daneben auf Platz 23 der Handwerkstisch und auf Platz 25 das Ergebnis (Bild des Users, 28.11.:
 * "Blizzard in a Bottle Mixin"). Gelesen wird, was dort steht - die Kennung und die Anzahl jedes Stapels -, nicht eine Liste bestimmter Gegenstände: So gilt es für jedes
 * Rezept ("für alle Crafts, nicht nur der im Screen"). Das richtige Handwerkstisch-Fenster ("Craft Item") ist keines: dort liegt auf Platz 23 das Ergebnis, kein Tisch.
 *
 * <p>Die Preise kommen aus {@link CraftProfitData#buyPrice} - dieselben wie in der Craft-Profit-Liste: Insta Buy das gewichtete Mittel (man arbeitet sich durch mehrere
 * Angebote), Buy Order das höchste offene Gebot (das man überbieten muss) - wird in die Gebote nicht verkauft, der günstigere Weg aus Selbstherstellen und Sofortkauf
 * ({@link BuyOrderPrice}); wo der Basar nichts führt, das niedrigste BIN. Eigene Funktion, keine der 26.3-Umstellung:
 * gefragt wird nur der eigene Schalter ({@link FeatureGate#recipeCost()}). Gelesen wird beim Öffnen jeden Tick, bis die Plätze gefüllt sind, danach alle zehn Ticks.
 */
public final class RecipeCost {

    /** Die Plätze der Zutaten im 3x3-Feld, reihenweise */
    static final int[] GRID = {10, 11, 12, 19, 20, 21, 28, 29, 30};
    /** Auf diesem Platz liegt im Rezept-Fenster der Handwerkstisch */
    static final int TABLE_SLOT = 23;
    /** Und auf diesem das Ergebnis */
    static final int RESULT_SLOT = 25;
    /** Ein Fenster mit sechs Reihen: die Plätze 0-53 gehören dem Fenster, der Rest dem Inventar */
    static final int WINDOW_SLOTS = 54;

    private static final int TICKS_BETWEEN_READS = 10;
    private static final int TICKS_BETWEEN_PRICE_LOADS = 200;

    /** Eine Zutat, wie das Fenster sie zeigt: Kennung (kann fehlen), Name, Farbcode des Namens und Anzahl */
    public record Ingredient(String id, String name, String colour, int count) {
    }

    /** Das gelesene Rezept: Name des Gegenstands (der Titel des Fensters), die Zutaten, wie viele Stück das Ergebnis ergibt */
    public record Recipe(String title, List<Ingredient> ingredients, int yield) {
    }

    /** Eine Zeile der Rechnung: die Zutat, der Preis je Stück (0: keiner), der Preis des ganzen Stapels und woher der Preis stammt */
    public record Line(Ingredient ingredient, long unit, long total, BuyOrderPrice.Via via) {
        public Line(Ingredient ingredient, long unit, long total) {
            this(ingredient, unit, total, BuyOrderPrice.Via.MARKET);
        }

        public boolean priced() {
            return unit > 0;
        }
    }

    /** Das Ergebnis: die Zeilen, die Summe der bepreisten, und ob alle einen Preis hatten */
    public record Cost(List<Line> lines, long total, boolean complete, int yield) {
        /** Was ein Stück des Ergebnisses kostet - bei einem Rezept, das mehrere ergibt (Rundung nach oben: lieber einen Coin zu viel) */
        public long perItem() {
            return yield <= 1 ? total : (total + yield - 1) / yield;
        }
    }

    /** Woher der Preis kommt - zum Austauschen im Test */
    @FunctionalInterface
    interface Prices {
        /** Der Preis je Stück, 0 oder weniger: unbekannt */
        long unit(String id, boolean instantBuy);

        /** Der Preis je Stück samt Herkunft, wenn man {@code amount} Stück braucht */
        default BuyOrderPrice.Price buy(String id, boolean instantBuy, long amount) {
            return new BuyOrderPrice.Price(unit(id, instantBuy), BuyOrderPrice.Via.MARKET);
        }
    }

    /** Alle Kennungen, unter denen der Basar das Stück führen könnte, der Reihe nach - die erste mit einem Preis gilt */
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
    /** Das Fenster ist gefüllt und war kein Rezept: dann wird nur noch alle zehn Ticks nachgesehen statt in jedem */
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

    // ------------------------------------------------------------------ Fragen an den Zustand

    /** Ist gerade ein Rezept-Fenster mit gelesenen Zutaten offen? */
    public static boolean active() {
        return recipe != null;
    }

    /** Das Rezept des offenen Fensters, oder null */
    public static Recipe recipe() {
        return recipe;
    }

    // ------------------------------------------------------------------ Rechnen

    /**
     * Rein: Gleiche Zutaten zu einer zusammenzählen. Ein Rezept mit mehr als einem Stapel derselben Ware (acht Stapel Agarimoo Tongue zu je 64) steht im Fenster
     * auf acht Plätzen; im Kasten soll es eine Zeile sein: "512x Agarimoo Tongue" (Wunsch des Users, 28.11., am Bild des Rezepts "Agarimoo Artifact"). Gleich ist, was dieselbe
     * Kennung hat; ohne Kennung zählt der Name. Die Reihenfolge bleibt die des ersten Auftretens, Name und Farbe sind die des ersten Stapels. Eine Anzahl unter eins zählt
     * als eins, so wie die Rechnung sie ohnehin nimmt. Die Eingabe bleibt unverändert.
     */
    static List<Ingredient> merged(List<Ingredient> ingredients) {
        Map<String, Ingredient> byKey = new LinkedHashMap<>();
        for (Ingredient ingredient : ingredients) {
            // Kennung und Name tragen verschiedene Vorsilben: ein Stapel ohne Kennung wird nie mit einem mit Kennung zusammengezählt, der zufällig so heißt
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
     * Rein: Was die Zutaten kosten. Gleiche Zutaten werden vorher zusammengezählt ({@link #merged}). Eine Zutat ohne Kennung oder ohne Preis zählt nicht mit und macht die
     * Summe "unvollständig" - der Kasten schreibt dann ein Fragezeichen dazu, statt eine zu kleine Zahl als die ganze auszugeben.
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

    /** Die Rechnung zum offenen Fenster in der gewählten Preisart, oder null ohne Fenster */
    public static Cost cost() {
        Recipe current = recipe;
        if (current == null) return null;
        return compute(current, ModConfig.INSTANCE.inventory.bazaarAuction.recipeCost.mode != ModConfig.RecipeCostMode.BUY_ORDER, prices);
    }

    // ------------------------------------------------------------------ Erkennen

    /**
     * Rein: Ist das ein Rezept-Fenster? Ein Fenster mit sechs Reihen, auf Platz 23 der Handwerkstisch, auf Platz 25 ein Ergebnis und mindestens eine Zutat im 3x3-Feld.
     *
     * @param windowSlots     wie viele Plätze das Fenster selbst hat (ohne das Inventar)
     * @param tableOnSlot     ob auf Platz 23 ein Handwerkstisch liegt
     * @param resultOnSlot    ob auf Platz 25 etwas liegt
     * @param ingredientCount wie viele Plätze des 3x3-Felds belegt sind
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
        // Die Preislisten holen sich selbst nach, wenn sie alt sind; hier wird nur dafür gesorgt, dass sie angefragt werden (nur, solange ein Rezept offen ist)
        if (recipe != null && ++priceTicks >= TICKS_BETWEEN_PRICE_LOADS) {
            priceTicks = 0;
            // Die Rezepte gehören dazu (sie holen auch die Preise): Wo ein Kaufauftrag nicht bedient wird, zählt das Selbstherstellen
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

    // ------------------------------------------------------------------ Lesen

    private static void read(AbstractContainerScreen<?> screen, String title) {
        List<Slot> slots = screen.getMenu().slots;
        // Nur die Plätze des Fensters zählen, nicht die des Inventars; und ob sich schon etwas darin gefüllt hat (nach dem Öffnen kommen die Stapel erst nach und nach)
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

    /** Eine Zutat aus ihrem Stapel: die Kennung, der Name ohne Farbcodes, der Farbcode des Namens, die Anzahl */
    static Ingredient ingredientOf(ItemStack stack) {
        String id = SkyBlockItems.idOf(stack);
        String name = BazaarHelpers.clean(stack.getHoverName().getString());
        return new Ingredient(id, name, ShopValues.legacyColour(SkyBlockItems.nameColour(stack)), Math.max(1, stack.getCount()));
    }
}
