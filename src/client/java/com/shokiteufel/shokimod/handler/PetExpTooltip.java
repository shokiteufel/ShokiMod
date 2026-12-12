package com.shokiteufel.shokimod.handler;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonSyntaxException;
import com.mojang.blaze3d.platform.InputConstants;
import com.shokiteufel.shokimod.data.FeatureGate;
import com.shokiteufel.shokimod.data.GameState;
import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.util.PetLevels;

import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Pet exp tooltip: If you hold Shift while pointing at a pet, its description shows how much experience it already has of level 100 (for pets that go up to 200,
 * afterwards of level 200) - the progress in percent, a bar and "experience/target".
 *
 * <p>Request from the user (3.12.): "bei einer Mod sollte es eine Anzeige geben, wie viel EXP das Pet hat von Lvl 100, sobald man über ein Pet hovert und Shift drückt (sollte SH einmal
 * selber überprüfen)". Looked up at SkyHanni ({@code features/pets/PetExpTooltip.kt}, read from the clone): There the mod hooks into the description of every pet and, with
 * Shift held (or always, with "Show always"), inserts two lines - "Progress to Level 100: 48.7%" and a bar with "experience/target" -, namely after the line
 * "MAX LEVEL" or the game's line "Progress to Level". The experience comes from the pet item's own data ({@code petInfo}). Adopted is the display, not the
 * code.
 *
 * <p><b>Unlike SkyHanni:</b> SkyHanni calculates for every rarity except Bingo with the numbers of a legendary pet (25,353,230 up to level 100); the experience up to level 100
 * is however different per rarity (a rare pet needs 12,626,665, a common one 5,624,785). Here the target comes from the mod's tables ({@link PetLevels}, from the
 * NotEnoughUpdates repository): exact per kind and rarity. For a pet that goes up to 200 (Golden, Jade, Rose Dragon), level 100 is the target first and afterwards level 200
 * - SkyHanni has its own setting for this ("Show Dragon Egg"), here it is the progression itself. A pet at its last level gets no lines.
 *
 * <p>Own feature, not one of the 26.3 migration ({@link FeatureGate#petExpTooltip()}), off by default. The tables load in the background: As long as they are not there, a pet
 * gets no lines, and they appear as soon as they are there. The data of an item is remembered per item (by identity), so that it is not read anew in every frame.
 */
public final class PetExpTooltip {

    /** The level up to which every pet goes; those that go further have their last level as the target afterwards */
    static final int LEVEL_100 = 100;
    /** This many characters the bar has */
    static final int BAR_WIDTH = 20;

    /** What the pet item knows about itself: kind ("GOLDEN_DRAGON"), rarity ("LEGENDARY") and the experience exact to the decimal place */
    record Info(String type, String tier, double exp) {
    }

    private static ItemStack lastStack = ItemStack.EMPTY;
    private static Info lastInfo = null;

    private PetExpTooltip() {
    }

    public static void register() {
        ItemTooltipCallback.EVENT.register((stack, context, flag, lines) -> onTooltip(stack, lines));
    }

    // ------------------------------------------------------------------ pure

    /** Pure: Kind, rarity and experience from the text of {@code petInfo}, or null if any of it is missing or the text is not Json */
    static Info parse(String petInfo) {
        if (petInfo == null || petInfo.isBlank()) return null;
        try {
            JsonElement root = JsonParser.parseString(petInfo);
            if (!root.isJsonObject()) return null;
            JsonObject o = root.getAsJsonObject();
            if (!o.has("type") || !o.has("tier") || !o.has("exp")) return null;
            String type = o.get("type").getAsString();
            String tier = o.get("tier").getAsString();
            double exp = o.get("exp").getAsDouble();
            if (type.isEmpty() || tier.isEmpty() || exp < 0 || Double.isNaN(exp) || Double.isInfinite(exp)) return null;
            return new Info(type, tier, exp);
        } catch (JsonSyntaxException | UnsupportedOperationException | IllegalStateException | NumberFormatException e) {
            return null;
        }
    }

    /**
     * Pure: Which level does the display aim for? 100 as long as the pet does not have it; if it has it and goes up to 200, 200; if it has that too, or does not go any further,
     * none (0). The level is at most the pet's last one - a pet that only goes up to 100 never aims further.
     */
    static int goalLevel(double exp, PetLevels.Table table) {
        int max = table.maxLevel();
        int first = Math.min(LEVEL_100, max);
        if (exp < table.totalTo(first)) return first;
        if (max > LEVEL_100 && exp < table.totalTo(max)) return max;
        return 0;
    }

    /** Pure: Share as text with one decimal place, rounded down - "100.0%" never appears as long as the target is not reached */
    static String percent(double ratio) {
        double clamped = Math.max(0.0, Math.min(ratio, 1.0));
        return String.format(Locale.ROOT, "%.1f%%", Math.floor(clamped * 1000.0) / 10.0);
    }

    /** Pure: The number of filled characters of the bar, rounded down, from 0 to {@link #BAR_WIDTH} */
    static int filled(double ratio) {
        return Math.max(0, Math.min(BAR_WIDTH, (int) Math.floor(ratio * BAR_WIDTH)));
    }

    /** Pure: A whole number with thousands comma ("12,345,678") */
    static String number(double value) {
        return String.format(Locale.ROOT, "%,d", Math.round(value));
    }

    /**
     * Pure: The lines that go into the description: the progress in percent, the bar with "experience/target", and an empty line after it. The bar is like the game's
     * (struck-through spaces: green the filled part, white the rest).
     *
     * @param exp     the pet's experience
     * @param level   the level the display aims for (100 or 200)
     * @param goalExp the experience that must have been collected in total up to this level
     */
    static List<String> linesFor(double exp, int level, double goalExp) {
        double ratio = goalExp <= 0 ? 0.0 : exp / goalExp;
        int full = filled(ratio);
        String bar = "§2§l§m" + " ".repeat(full) + "§f§l§m" + " ".repeat(BAR_WIDTH - full) + "§r";
        return List.of(
                "§7Progress to Level " + level + ": §e" + percent(ratio),
                bar + " §e" + number(exp) + "§6/§e" + number(goalExp),
                " ");
    }

    /**
     * Pure: Where the lines go in the description, or -1 if there is no point of reference: two lines after "MAX LEVEL", three after "Progress to Level" (there the
     * bar and an empty line are in between) - as with SkyHanni. May point beyond the end of the list; the caller truncates.
     */
    static int insertIndex(List<String> plain) {
        for (int i = 0; i < plain.size(); i++) {
            if (plain.get(i).contains("MAX LEVEL")) return i + 2;
        }
        for (int i = 0; i < plain.size(); i++) {
            if (plain.get(i).contains("Progress to Level")) return i + 3;
        }
        return -1;
    }

    // ------------------------------------------------------------------ reading

    private static boolean shiftDown() {
        return ShortcutHandler.isDown(InputConstants.KEY_LSHIFT) || ShortcutHandler.isDown(InputConstants.KEY_RSHIFT);
    }

    /** The data of the pet in the item, or null if it is not a pet; read once per item (by identity) */
    private static Info infoOf(ItemStack stack) {
        if (stack == lastStack) return lastInfo;
        lastStack = stack;
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        lastInfo = data == null ? null : parse(data.copyTag().getStringOr("petInfo", ""));
        return lastInfo;
    }

    private static void onTooltip(ItemStack stack, List<Component> lines) {
        if (lines == null || lines.isEmpty() || !FeatureGate.petExpTooltip() || !GameState.Server.isSkyblock()) return;
        if (!ModConfig.INSTANCE.inventory.pets.petExpTooltip.showAlways && !shiftDown()) return;
        Info info = infoOf(stack);
        if (info == null) return;
        // The tables load in the background; as long as they are missing, there is nothing to show
        PetLevels.Table table = PetLevels.tableFor(info.type(), info.tier());
        if (table == null) return;
        int goal = goalLevel(info.exp(), table);
        if (goal == 0) return;

        List<String> plain = new ArrayList<>(lines.size());
        for (Component line : lines) plain.add(line.getString());
        int at = insertIndex(plain);
        if (at < 0) return;
        List<Component> add = new ArrayList<>(3);
        for (String text : linesFor(info.exp(), goal, table.totalTo(goal))) add.add(Component.literal(text));
        lines.addAll(Math.min(at, lines.size()), add);
    }
}
